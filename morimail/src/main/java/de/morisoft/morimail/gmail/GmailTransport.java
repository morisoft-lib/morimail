package de.morisoft.morimail.gmail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.PermanentMailException;
import de.morisoft.morimail.SenderRejectedException;
import de.morisoft.morimail.TokenProvider;
import de.morisoft.morimail.TransientMailException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sends one message through the Gmail {@code users.messages.send} call, as a media upload of the
 * finished RFC 5322 message. The configuration is fixed after construction and there is no other
 * state, so one instance with its one {@link HttpClient} is safe for concurrent use by several
 * threads. The transport never logs.
 *
 * <p>It sends once, except that an answer 401 makes it ask the token provider for a fresh token and
 * send the same bytes one more time. A failed answer becomes an exception by its HTTP status, the
 * {@code reason} of the first entry of {@code error.errors} and {@code error.status}; the free text
 * of the answer is never read, because it can name addresses.
 *
 * <ul>
 *   <li>429 and every 5xx status: transient, with the {@code Retry-After} seconds when the header
 *       has them.
 *   <li>403 with the reason {@code rateLimitExceeded}, {@code userRateLimitExceeded} or
 *       {@code dailyLimitExceeded}: transient, the same way.
 *   <li>Any other 403, and a 401 that comes again after the fresh token: auth-required.
 *   <li>400 with the reason {@code failedPrecondition} or the status {@code FAILED_PRECONDITION}:
 *       sender-rejected.
 *   <li>Everything else, 408 and redirects included: permanent. Redirects are never followed.
 *   <li>No answer (an I/O error or the timeout): transient.
 * </ul>
 */
final class GmailTransport implements MailTransport {

    static final String SCOPE = "https://www.googleapis.com/auth/gmail.send";
    /** The mailbox is the fixed {@code me}: the token decides which one that is. */
    static final String SEND_PATH = "/upload/gmail/v1/users/me/messages/send?uploadType=media";
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    /** Gmail takes at most this many recipients in to, cc and bcc together. */
    static final int MAX_RECIPIENTS = 500;
    /** The longest line RFC 5322 allows, counted here on the unencoded subject. */
    static final int MAX_SUBJECT = 998;
    /**
     * The most bytes the media upload of {@code users.messages.send} takes: 35 MiB, the {@code maxSize} of
     * that method in the Gmail discovery document, revision 20261201, read 2026-12-04. It is counted
     * against the encoded message, because that is what is uploaded.
     */
    static final long MAX_MESSAGE_BYTES = 36_700_160L;

    private static final Pattern SECONDS = Pattern.compile("[0-9]{1,9}");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,63}");
    private static final Set<String> QUOTA_REASONS =
            Set.of("rateLimitExceeded", "userRateLimitExceeded", "dailyLimitExceeded");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final URI uri;
    private final TokenProvider auth;
    private final Duration requestTimeout;
    private final HttpClient http;

    GmailTransport(String baseUrl, TokenProvider auth, Duration requestTimeout) {
        this.uri = URI.create(baseUrl + SEND_PATH);
        this.auth = auth;
        this.requestTimeout = requestTimeout;
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * Checks the limits of Gmail before any token is requested: at most 500 recipients, a subject of at
     * most 998 characters, every value the MIME writer refuses, and a message of at most 36,700,160
     * bytes after MIME encoding. The size is checked in two steps. The files alone are measured with
     * {@code Files.size} first, so a file that cannot fit is never read into memory; then the message is
     * written once and its exact length compared. A message therefore passes or fails on the bytes
     * that would be uploaded. The messages name the field and the limit, never an address.
     */
    @Override
    public void validate(MailMessage m) throws InvalidMailException {
        int recipients = m.to().size() + m.cc().size() + m.bcc().size();
        if (recipients > MAX_RECIPIENTS) {
            throw new InvalidMailException("Gmail takes at most " + MAX_RECIPIENTS
                    + " recipients (to, cc and bcc) per message; this message has " + recipients);
        }
        MimeWriter.checkWritable(m);
        if (m.subject() != null && m.subject().length() > MAX_SUBJECT) {
            throw new InvalidMailException("the subject has more than " + MAX_SUBJECT
                    + " characters, Gmail takes at most " + MAX_SUBJECT);
        }
        long filesOnly = 0;
        for (Attachment attachment : m.attachments()) {
            try {
                filesOnly += MimeWriter.base64Length(Files.size(attachment.file()));
            } catch (IOException e) {
                throw new InvalidMailException("attachment " + attachment.filename() + " cannot be read", e);
            }
            if (filesOnly > MAX_MESSAGE_BYTES) {
                throw new InvalidMailException("the message is more than " + MAX_MESSAGE_BYTES
                        + " bytes after MIME encoding; Gmail takes at most " + MAX_MESSAGE_BYTES);
            }
        }
        int length = MimeWriter.write(m, Instant.now()).length;
        if (length > MAX_MESSAGE_BYTES) {
            throw new InvalidMailException("the message is " + length + " bytes after MIME encoding; Gmail takes at most "
                    + MAX_MESSAGE_BYTES);
        }
    }

    @Override
    public void send(MailMessage m) throws MailException {
        byte[] body = MimeWriter.write(m, Instant.now());
        String token = requireToken(auth.accessToken(SCOPE));
        HttpResponse<byte[]> response = post(token, body);
        if (response.statusCode() == 401) {
            // The one retry the library makes: the token may have expired or been revoked.
            token = requireToken(auth.freshAccessToken(SCOPE, token));
            response = post(token, body);
        }
        int status = response.statusCode();
        if (status >= 200 && status <= 299) {
            return;
        }
        throw failure(response);
    }

    private static String requireToken(String token) throws AuthRequiredException {
        if (token == null || token.isEmpty()) {
            throw new AuthRequiredException("the token provider returned no access token");
        }
        // A control character or blank would make the JDK throw an exception that quotes the whole header.
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c <= ' ' || c > '~') {
                throw new AuthRequiredException(
                        "the token provider returned an access token that is not a valid header value");
            }
        }
        return token;
    }

    private HttpResponse<byte[]> post(String token, byte[] body) throws TransientMailException {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "message/rfc822")
                .timeout(requestTimeout)
                .POST(BodyPublishers.ofByteArray(body))
                .build();
        try {
            return http.send(request, BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new TransientMailException("Gmail send failed: no response ("
                    + e.getClass().getSimpleName() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransientMailException("Gmail send failed: interrupted", e);
        }
    }

    /**
     * Maps the answer of a failed call (a 401 reaches this only after the one retry). The message holds
     * the HTTP status and the two identifiers only, each kept when it is letters, digits and
     * underscores (at most 64, starting with a letter) and shown as "-" otherwise.
     */
    private static MailException failure(HttpResponse<byte[]> r) {
        int status = r.statusCode();
        String reason = null;
        String code = null;
        try {
            JsonNode error = MAPPER.readTree(r.body()).get("error");
            if (error != null && error.isObject()) {
                JsonNode errors = error.get("errors");
                if (errors != null && errors.isArray() && !errors.isEmpty()) {
                    reason = identifier(errors.get(0).get("reason"));
                }
                code = identifier(error.get("status"));
            }
        } catch (IOException | RuntimeException e) {
            // Not JSON, or not the expected shape: the identifiers stay empty.
        }
        String message = "Gmail send failed: HTTP " + status + ", reason " + (reason == null ? "-" : reason)
                + ", status " + (code == null ? "-" : code);
        if (status == 429 || status >= 500 && status <= 599 || status == 403 && reason != null && QUOTA_REASONS.contains(reason)) {
            return new TransientMailException(message, retryAfter(r.headers()));
        }
        if (status == 401 || status == 403) {
            return new AuthRequiredException(message);
        }
        if (status == 400 && ("failedPrecondition".equals(reason) || "FAILED_PRECONDITION".equals(code))) {
            return new SenderRejectedException(message);
        }
        return new PermanentMailException(message);
    }

    /** The text of a JSON string that is an identifier, or null. */
    private static String identifier(JsonNode node) {
        return node != null && node.isTextual() && IDENTIFIER.matcher(node.asText()).matches() ? node.asText() : null;
    }

    /** The {@code Retry-After} header as a delay in seconds, or null when absent or not a number of seconds. */
    private static Duration retryAfter(HttpHeaders headers) {
        String value = headers.firstValue("Retry-After").map(String::trim).orElse("");
        return SECONDS.matcher(value).matches() ? Duration.ofSeconds(Long.parseLong(value)) : null;
    }
}
