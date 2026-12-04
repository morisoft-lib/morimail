package de.morisoft.morimail.gmail;

import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.PermanentMailException;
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
import java.util.regex.Pattern;

/**
 * Sends one message through the Gmail {@code users.messages.send} call, as a media upload of the
 * finished RFC 5322 message. The configuration is fixed after construction and there is no other
 * state, so one instance with its one {@link HttpClient} is safe for concurrent use by several
 * threads. The transport sends once and never logs.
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

    private static MailException failure(HttpResponse<byte[]> r) {
        int status = r.statusCode();
        String message = "Gmail send failed: HTTP " + status;
        if (status == 429 || status >= 500 && status <= 599) {
            return new TransientMailException(message, retryAfter(r.headers()));
        }
        if (status == 401 || status == 403) {
            return new AuthRequiredException(message);
        }
        return new PermanentMailException(message);
    }

    /** The {@code Retry-After} header as a delay in seconds, or null when absent or not a number of seconds. */
    private static Duration retryAfter(HttpHeaders headers) {
        String value = headers.firstValue("Retry-After").map(String::trim).orElse("");
        return SECONDS.matcher(value).matches() ? Duration.ofSeconds(Long.parseLong(value)) : null;
    }
}
