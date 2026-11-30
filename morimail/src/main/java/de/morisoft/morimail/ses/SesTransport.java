package de.morisoft.morimail.ses;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.PermanentMailException;
import de.morisoft.morimail.TransientMailException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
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
import java.util.Map;

/**
 * Sends one message through the Amazon SES v2 {@code SendEmail} call. Every field is final and
 * fixed after construction; one instance with its one {@link HttpClient} is safe for concurrent
 * use by several threads. Each send signs its own request with the current time and caches no
 * signature. The class writes no log record and has no {@code toString}, so the secret access key
 * cannot be printed by accident.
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

    private static final ObjectMapper MAPPER = new ObjectMapper();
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

    @Override
    public void validate(MailMessage m) throws InvalidMailException {
        // The SES limits are checked here from the next plan on.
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

    /** Maps a failed answer to its exception; the error table follows in the next plan. */
    private MailException failure(HttpResponse<byte[]> response) {
        return new PermanentMailException("SES SendEmail failed: HTTP " + response.statusCode());
    }
}
