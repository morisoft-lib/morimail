package de.morisoft.morimail.ses;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.PermanentMailException;
import de.morisoft.morimail.SenderRejectedException;
import de.morisoft.morimail.TransientMailException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sends one message through the Amazon SES v2 {@code SendEmail} call. Every field is final and
 * fixed after construction; one instance with its one {@link HttpClient} is safe for concurrent
 * use by several threads. Each send signs its own request with the current time and caches no
 * signature. The class writes no log record and has no {@code toString}, so the secret access key
 * cannot be printed by accident. A failure message carries the HTTP status, the cleaned error type and
 * the request id only, never text from the answer (see {@code failure}).
 *
 * <p>The whole mail is one {@code Content.Simple} call, so SES builds the MIME message. The HTML and
 * the text body are both sent, as alternatives. Every attachment is a BASE64 part, and an attachment
 * with a content ID is an INLINE part with that bare ID. The sender's display name is sent (see
 * {@link #fromEmailAddress}); recipients and the reply-to address are sent as bare addresses,
 * because display names on recipients are not supported yet.
 */
final class SesTransport implements MailTransport {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    static final String SEND_PATH = "/v2/email/outbound-emails";

    /** SES takes at most 40 MB per message after base64 (quotas page, read 2026-11-30; read as 40,000,000 bytes). */
    static final long MAX_MESSAGE_BYTES = 40_000_000L;
    /** SES takes at most 50 recipients per message, To, Cc and Bcc together (quotas page, read 2026-11-30). */
    static final int MAX_RECIPIENTS = 50;
    static final int MAX_FILE_NAME = 255;
    /** The longest content type and content ID of an attachment (SES Attachment API page, read 2026-11-30). */
    static final int MAX_TYPE_OR_ID = 78;
    /** Room for subject, addresses and JSON syntax in the size estimate. */
    static final long JSON_ALLOWANCE = 16L * 1024;

    // Source: https://docs.aws.amazon.com/ses/latest/dg/attachments.html#mime-types, section "SES unsupported
    // attachment types", fetched 2026-11-30 (90 entries). Copied verbatim without the leading dots, in page order.
    static final Set<String> BLOCKED_EXTENSIONS = Set.of(
        "ade", "adp", "app", "asp", "bas", "bat", "cer", "chm", "cmd", "com", "cpl", "crt", "csh", "der", "exe",
        "fxp", "gadget", "hlp", "hta", "inf", "ins", "isp", "its", "js", "jse", "ksh", "lib", "lnk", "mad", "maf",
        "mag", "mam", "maq", "mar", "mas", "mat", "mau", "mav", "maw", "mda", "mdb", "mde", "mdt", "mdw", "mdz",
        "msc", "msh", "msh1", "msh2", "mshxml", "msh1xml", "msh2xml", "msi", "msp", "mst", "ops", "pcd", "pif", "plg",
        "prf", "prg", "reg", "scf", "scr", "sct", "shb", "shs", "sys", "ps1", "ps1xml", "ps2", "ps2xml", "psc1",
        "psc2", "tmp", "url", "vb", "vbe", "vbs", "vps", "vsmacros", "vss", "vst", "vsw", "vxd", "ws", "wsc", "wsf",
        "wsh", "xnk");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // The error table of spec 10.5. The names come from the SES v2 SendEmail and CommonErrors pages
    // (read 2026-11-30), plus three signature names that are not on them:
    //   InvalidSignatureException    - seen in the owner's live run of 2026-12-01 (HTTP 403 for a wrong secret).
    //   SignatureDoesNotMatch        - the IAM SigV4 troubleshooting page gives it HTTP 403; not seen live. It
    //                                  stays by name so that it is auth-required whatever the status.
    //   IncompleteSignatureException - quoted on the IAM SigV4 troubleshooting page; the DynamoDB error page
    //                                  lists it under HTTP 400, where the status rule in failure() would give
    //                                  permanent, so it stays by name.
    private static final Set<String> TRANSIENT_TYPES = Set.of("ThrottlingException", "TooManyRequestsException",
        "LimitExceededException", "RequestTimeoutException", "RequestAbortedException", "InternalFailure",
        "ServiceUnavailable");
    private static final Set<String> AUTH_TYPES = Set.of("UnrecognizedClientException", "InvalidSignatureException",
        "SignatureDoesNotMatch", "IncompleteSignature", "IncompleteSignatureException", "ExpiredTokenException",
        "NotAuthorized", "OptInRequired", "SendingPausedException", "AccountSuspendedException");
    private static final Set<String> SENDER_TYPES = Set.of("AccessDeniedException",
        "MailFromDomainNotVerifiedException");
    private static final Set<String> PERMANENT_TYPES = Set.of("MessageRejected", "BadRequestException",
        "NotFoundException", "ValidationError", "RequestEntityTooLargeException", "MalformedHttpRequestException",
        "UnknownOperationException");
    private static final Pattern ERROR_TYPE = Pattern.compile("[A-Za-z][A-Za-z0-9]{0,63}");
    private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");
    private static final Pattern SECONDS = Pattern.compile("[0-9]{1,9}");
    private static final String ATEXT_SPECIALS = "!#$%&'*+-/=?^_`{|}~";
    /** 45 UTF-8 bytes give 60 base64 characters, so an encoded-word of 72 characters, below the 75 of RFC 2047. */
    private static final int MAX_WORD_BYTES = 45;

    private final URI endpoint;
    private final String host;
    private final String region;
    private final String accessKeyId;
    private final String secretAccessKey;
    private final String sessionToken;
    private final Duration requestTimeout;
    private final HttpClient http;

    SesTransport(String baseUrl, String region, String accessKeyId, String secretAccessKey, String sessionToken,
            Duration requestTimeout) {
        this.endpoint = endpointOf(baseUrl);
        this.host = hostOf(endpoint);
        this.region = region;
        this.accessKeyId = accessKeyId;
        this.secretAccessKey = secretAccessKey;
        this.sessionToken = sessionToken;
        this.requestTimeout = requestTimeout;
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * The send URI for a base URL: one trailing slash dropped, the SendEmail path appended, and an
     * explicit default port (443 for https, 80 for http) removed, so that the host the signer sees
     * is the host the JDK sends.
     */
    static URI endpointOf(String baseUrl) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        URI uri = URI.create(base + SEND_PATH);
        int port = uri.getPort();
        boolean defaultPort = port == 443 && "https".equalsIgnoreCase(uri.getScheme())
                || port == 80 && "http".equalsIgnoreCase(uri.getScheme());
        if (!defaultPort) {
            return uri;
        }
        try {
            return new URI(uri.getScheme(), uri.getUserInfo(), uri.getHost(), -1, uri.getPath(), uri.getQuery(),
                    uri.getFragment());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("option baseUrl cannot be used as an endpoint");
        }
    }

    /** The host as the JDK writes it into the {@code Host} header: the host, plus the port when it is not -1. */
    static String hostOf(URI uri) {
        return uri.getPort() == -1 ? uri.getHost() : uri.getHost() + ":" + uri.getPort();
    }

    URI endpoint() {
        return endpoint;
    }

    static long base64Size(long size) {
        return (size + 2) / 3 * 4;
    }

    /**
     * Checks the SES limits before any request, in this order: the recipient count, the ASCII local
     * parts, then for each attachment its file name length, its extension, its content type length, its
     * content ID length and its size, and last the estimated message size. Messages name the field
     * (to[2]), the file and the limit, never an address, the subject or a body. The limits are readings
     * of the AWS pages of 2026-11-30. The size is an estimate (16 KiB allowance, the attachments as
     * base64, the HTML and text bodies that are sent); SES counts the assembled MIME message, about 2.6
     * percent more for line breaks, so a mail close to the limit can still be refused by SES. A file that
     * grows after this check is not checked again. Lengths are Java chars; AWS states no unit. The method
     * keeps no state.
     */
    @Override
    public void validate(MailMessage m) throws InvalidMailException {
        int recipients = m.to().size() + m.cc().size() + m.bcc().size();
        if (recipients > MAX_RECIPIENTS) {
            throw new InvalidMailException("SES takes at most " + MAX_RECIPIENTS
                    + " recipients per message (To, Cc and Bcc together); this mail has " + recipients);
        }
        checkLocalPart("from", m.from());
        checkLocalParts("to", m.to());
        checkLocalParts("cc", m.cc());
        checkLocalParts("bcc", m.bcc());
        checkLocalPart("replyTo", m.replyTo());
        long estimate = JSON_ALLOWANCE;
        List<String> names = new ArrayList<>();
        for (Attachment attachment : m.attachments()) {
            String name = attachment.filename();
            String where = "attachment " + name + ": ";
            if (name.length() > MAX_FILE_NAME) {
                throw new InvalidMailException(where + "the file name has " + name.length()
                        + " characters; SES takes at most " + MAX_FILE_NAME);
            }
            int dot = name.lastIndexOf('.');
            if (dot >= 0 && dot < name.length() - 1) {
                String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (BLOCKED_EXTENSIONS.contains(extension)) {
                    throw new InvalidMailException(where + "SES does not accept the file extension ." + extension
                            + " (AWS list of unsupported attachment types)");
                }
            }
            if (attachment.contentType().length() > MAX_TYPE_OR_ID) {
                throw new InvalidMailException(where + "the content type has " + attachment.contentType().length()
                        + " characters; SES takes at most " + MAX_TYPE_OR_ID);
            }
            if (attachment.contentId() != null && attachment.contentId().length() > MAX_TYPE_OR_ID) {
                throw new InvalidMailException(where + "the content ID has " + attachment.contentId().length()
                        + " characters; SES takes at most " + MAX_TYPE_OR_ID);
            }
            try {
                estimate += base64Size(Files.size(attachment.file()));
            } catch (IOException e) {
                throw new InvalidMailException("attachment " + name + " cannot be read", e);
            }
            names.add(name);
        }
        estimate += jsonLength(m.html()) + jsonLength(m.text());
        if (estimate > MAX_MESSAGE_BYTES) {
            throw new InvalidMailException("estimated message size " + estimate + " bytes is above the SES limit of "
                    + MAX_MESSAGE_BYTES + " bytes after base64"
                    + (names.isEmpty() ? "" : " (attachments: " + String.join(", ", names) + ")"));
        }
    }

    /** The escaped UTF-8 JSON length of a body that is sent, without its two quotes; 0 for a blank one. */
    private static long jsonLength(String body) throws InvalidMailException {
        if (body == null || body.isBlank()) {
            return 0;
        }
        try {
            return MAPPER.writeValueAsBytes(body).length - 2;
        } catch (IOException e) {
            throw new InvalidMailException("the mail body cannot be written as JSON", e);
        }
    }

    private static void checkLocalParts(String field, List<MailAddress> addresses) throws InvalidMailException {
        for (int i = 0; i < addresses.size(); i++) {
            checkLocalPart(field + "[" + i + "]", addresses.get(i));
        }
    }

    /** SES takes only 7-bit ASCII before the last @; a non-ASCII domain is left to SES. */
    private static void checkLocalPart(String field, MailAddress address) throws InvalidMailException {
        if (address == null) {
            return;
        }
        String email = address.email();
        String local = email.substring(0, Math.max(email.lastIndexOf('@'), 0));
        if (local.chars().anyMatch(c -> c > 0x7F)) {
            throw new InvalidMailException(field + ": SES takes only ASCII characters in the local part of an address");
        }
    }

    private static byte[] requestBody(MailMessage m) throws MailException {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("FromEmailAddress", fromEmailAddress(m.from()));
        ObjectNode destination = root.putObject("Destination");
        addresses(destination, "ToAddresses", m.to());
        addresses(destination, "CcAddresses", m.cc());
        addresses(destination, "BccAddresses", m.bcc());
        if (m.replyTo() != null) {
            addresses(root, "ReplyToAddresses", List.of(m.replyTo()));
        }
        ObjectNode simple = root.putObject("Content").putObject("Simple");
        data(simple.putObject("Subject"), m.subject());
        ObjectNode body = simple.putObject("Body");
        if (m.html() != null && !m.html().isBlank()) {
            data(body.putObject("Html"), m.html());
        }
        if (m.text() != null && !m.text().isBlank()) {
            data(body.putObject("Text"), m.text());
        }
        if (!m.attachments().isEmpty()) {
            ArrayNode attachments = simple.putArray("Attachments");
            for (Attachment attachment : m.attachments()) {
                byte[] content;
                try {
                    content = Files.readAllBytes(attachment.file());
                } catch (IOException e) {
                    throw new InvalidMailException("attachment " + attachment.filename() + " cannot be read", e);
                }
                ObjectNode part = attachments.addObject();
                part.put("FileName", attachment.filename());
                part.put("ContentType", attachment.contentType());
                part.put("ContentDisposition", attachment.contentId() != null ? "INLINE" : "ATTACHMENT");
                if (attachment.contentId() != null) {
                    part.put("ContentId", attachment.contentId());
                }
                // BASE64 always: the SES default is SEVEN_BIT, which would corrupt a binary file.
                part.put("ContentTransferEncoding", "BASE64");
                // A byte[] is written by Jackson as plain base64, without a second copy as a String.
                part.put("RawContent", content);
            }
        }
        try {
            return MAPPER.writeValueAsBytes(root);
        } catch (IOException e) {
            throw new PermanentMailException("SES SendEmail failed: the request body cannot be built", e);
        }
    }

    /** Writes the bare addresses under {@code key}; nothing when the list is empty. */
    private static void addresses(ObjectNode parent, String key, List<MailAddress> list) {
        if (list.isEmpty()) {
            return;
        }
        ArrayNode array = parent.putArray(key);
        for (MailAddress address : list) {
            array.add(address.email());
        }
    }

    /**
     * The value of {@code FromEmailAddress}: the bare address for no display name, {@code Name <address>}
     * when the name is only ASCII letters, digits, spaces and the RFC 5322 atext specials, a quoted
     * string when it holds other printable ASCII, and RFC 2047 encoded-words when it holds any other
     * character. RFC 2047 limits an encoded-word to 75 characters, so a longer non-ASCII name becomes
     * several words, split at code point boundaries (no UTF-8 sequence and no surrogate pair is cut)
     * and joined by a single space, which mail clients drop between adjacent encoded-words when they
     * display the name (RFC 2047 section 6.2). There is no header folding.
     */
    static String fromEmailAddress(MailAddress address) {
        String name = address.displayName();
        if (name == null || name.isEmpty()) {
            return address.email();
        }
        String suffix = " <" + address.email() + ">";
        if (name.chars().anyMatch(c -> c < 0x20 || c > 0x7E)) {
            List<String> words = new ArrayList<>();
            ByteArrayOutputStream chunk = new ByteArrayOutputStream();
            for (int codePoint : name.codePoints().toArray()) {
                byte[] bytes = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8);
                if (chunk.size() + bytes.length > MAX_WORD_BYTES) {
                    words.add(encodedWord(chunk));
                    chunk.reset();
                }
                chunk.writeBytes(bytes);
            }
            words.add(encodedWord(chunk));
            return String.join(" ", words) + suffix;
        }
        boolean plain = name.chars().allMatch(c -> c == ' ' || c >= '0' && c <= '9' || c >= 'A' && c <= 'Z'
                || c >= 'a' && c <= 'z' || ATEXT_SPECIALS.indexOf(c) >= 0);
        if (plain) {
            return name + suffix;
        }
        return "\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" + suffix;
    }

    private static String encodedWord(ByteArrayOutputStream bytes) {
        return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(bytes.toByteArray()) + "?=";
    }

    private static void data(ObjectNode node, String text) {
        node.put("Data", text);
        node.put("Charset", "UTF-8");
    }

    @Override
    public void send(MailMessage m) throws MailException {
        // The same bytes are hashed for the signature and sent; never serialise twice.
        byte[] body = requestBody(m);
        Map<String, String> signed = SigV4.sign("POST", endpoint.getRawPath(), host, "application/json", body,
                accessKeyId, secretAccessKey, sessionToken, region, "ses", Instant.now());
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
                .header("Content-Type", "application/json")
                .timeout(requestTimeout)
                .POST(BodyPublishers.ofByteArray(body));
        signed.forEach(builder::header);
        HttpResponse<byte[]> response;
        try {
            response = http.send(builder.build(), BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new TransientMailException("SES SendEmail failed: no response ("
                    + e.getClass().getSimpleName() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransientMailException("SES SendEmail failed: interrupted", e);
        }
        int status = response.statusCode();
        if (status >= 200 && status <= 299) {
            return;
        }
        throw failure(response);
    }

    /**
     * Maps a failed answer to its exception. The error type decides first: the first non-blank of the
     * header {@code x-amzn-ErrorType}, the body field {@code __type} and the body field {@code code}
     * (the restJson1 rules of Smithy), cut before the first colon, then after the first hash sign, and
     * kept only when it is an identifier of at most 64 letters and digits. A value that fails this counts
     * as no type; it does not fall through to the next source. Only when there is no known type does the
     * status class decide: 429, 408 and 5xx are transient, 401 and 403 are auth-required (owner decision
     * of 2026-12-01, an exception to the rule that any other 4xx is permanent; see spec 10.5), anything else
     * is permanent. The message holds the status, the cleaned type and the request id (letters, digits
     * and hyphens, at most 64) and nothing else: the free text of an SES answer names addresses and ARNs
     * and is never read.
     */
    private static MailException failure(HttpResponse<byte[]> response) {
        int status = response.statusCode();
        HttpHeaders headers = response.headers();
        String type = errorType(headers, response.body());
        String requestId = requestId(headers);
        String message = "SES SendEmail failed: HTTP " + status + ", code " + (type == null ? "-" : type)
                + ", request-id " + (requestId == null ? "-" : requestId);
        if (type != null) {
            if (TRANSIENT_TYPES.contains(type)) {
                return new TransientMailException(message, retryAfter(headers));
            }
            if (AUTH_TYPES.contains(type)) {
                return new AuthRequiredException(message);
            }
            if (SENDER_TYPES.contains(type)) {
                return new SenderRejectedException(message);
            }
            if (PERMANENT_TYPES.contains(type)) {
                return new PermanentMailException(message);
            }
        }
        if (status == 429 || status == 408 || status >= 500 && status <= 599) {
            return new TransientMailException(message, retryAfter(headers));
        }
        if (status == 401 || status == 403) {
            return new AuthRequiredException(message);
        }
        return new PermanentMailException(message);
    }

    /** The cleaned error type of an answer, or null when there is none or it is not an identifier. */
    static String errorType(HttpHeaders headers, byte[] body) {
        String raw = headers.firstValue("x-amzn-ErrorType").filter(v -> !v.isBlank()).orElse(null);
        if (raw == null) {
            try {
                JsonNode root = MAPPER.readTree(body);
                raw = textOf(root, "__type");
                if (raw == null) {
                    raw = textOf(root, "code");
                }
            } catch (IOException | RuntimeException e) {
                // Not JSON, or not the expected shape: there is no type in the body.
            }
        }
        if (raw == null) {
            return null;
        }
        int colon = raw.indexOf(':');
        if (colon >= 0) {
            raw = raw.substring(0, colon);
        }
        raw = raw.substring(raw.indexOf('#') + 1).trim();
        return ERROR_TYPE.matcher(raw).matches() ? raw : null;
    }

    /** The text of a non-blank string field of a JSON object, or null. */
    private static String textOf(JsonNode root, String field) {
        JsonNode node = root == null ? null : root.get(field);
        return node != null && node.isTextual() && !node.asText().isBlank() ? node.asText() : null;
    }

    /** The request id header when it is letters, digits and hyphens (1 to 64), else null. */
    static String requestId(HttpHeaders headers) {
        return headers.firstValue("x-amzn-RequestId").filter(v -> REQUEST_ID.matcher(v).matches()).orElse(null);
    }

    /** The {@code Retry-After} header as a delay in seconds, or null when absent or not a number of seconds. */
    private static Duration retryAfter(HttpHeaders headers) {
        String value = headers.firstValue("Retry-After").map(String::trim).orElse("");
        return SECONDS.matcher(value).matches() ? Duration.ofSeconds(Long.parseLong(value)) : null;
    }
}
