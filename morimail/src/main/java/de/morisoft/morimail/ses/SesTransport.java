package de.morisoft.morimail.ses;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.PermanentMailException;
import de.morisoft.morimail.TransientMailException;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Sends one message through the Amazon SES v2 {@code SendEmail} call. Every field is final and
 * fixed after construction; one instance with its one {@link HttpClient} is safe for concurrent
 * use by several threads. Each send signs its own request with the current time and caches no
 * signature. The class writes no log record and has no {@code toString}, so the secret access key
 * cannot be printed by accident.
 */
final class SesTransport implements MailTransport {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    static final String SEND_PATH = "/v2/email/outbound-emails";

    private static final ObjectMapper MAPPER = new ObjectMapper();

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
        root.put("FromEmailAddress", m.from().email());
        ArrayNode to = root.putObject("Destination").putArray("ToAddresses");
        for (MailAddress address : m.to()) {
            to.add(address.email());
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
        try {
            return MAPPER.writeValueAsBytes(root);
        } catch (IOException e) {
            throw new PermanentMailException("SES SendEmail failed: the request body cannot be built", e);
        }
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
