package de.morisoft.morimail.google;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.TokenProvider;
import de.morisoft.morimail.TransientMailException;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gets access tokens for Google APIs in one of two modes.
 *
 * <ul>
 *   <li>A refresh token, from {@link #withRefreshToken(String, String, String)}: the library
 *       exchanges a refresh token that the consumer already holds for access tokens. It runs no
 *       consent flow and has no browser or redirect handling; a refresh token comes from a consent
 *       the consumer ran outside this library. The request is a form POST with the client ID, the
 *       client secret, the refresh token and {@code grant_type=refresh_token}. The scope is not
 *       sent; it is only the key under which the token is cached.
 *   <li>A service account with domain-wide delegation, from
 *       {@link #withServiceAccount(String, PrivateKey, String, String)} or
 *       {@link #withServiceAccountKeyFile(Path, String)}: the library signs a JWT (RS256) that
 *       names the mailbox to act for and exchanges it with the JWT bearer grant. Only RSA keys are
 *       supported. The JWT is valid for 10 minutes and its issue time is set 30 seconds back, to
 *       allow for a clock that runs ahead of Google's.
 * </ul>
 *
 * <p>Tokens are kept in memory only, never written anywhere. The token endpoint is
 * {@code https://oauth2.googleapis.com/token} unless {@link #tokenEndpoint(URI)} returns a copy
 * that uses another one; the audience of a JWT is always that Google address, and the
 * {@code token_uri} field of a key file is ignored.
 *
 * <p>A failure message holds the HTTP status, an OAuth {@code error} value only if it is one of a
 * fixed list, and a fixed hint written in this library. Text from Google's answer, such as an
 * error description, is never put into a message, and nothing is logged.
 *
 * <p>The configuration is fixed after construction; the token cache is guarded by a lock, so an
 * instance is safe for concurrent use by several threads. An instance makes one token request at a
 * time, reuses a token until five minutes before it expires, and never caches a failure. While
 * the token endpoint does not answer, callers are served one after another, each with its own
 * request of up to 10 seconds to connect and 30 seconds to answer, and a thread that waits for
 * its turn cannot be interrupted. Redirects are never followed.
 */
public final class GoogleCredentials implements TokenProvider {

    static final URI TOKEN_ENDPOINT = URI.create("https://oauth2.googleapis.com/token");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration EXPIRY_MARGIN = Duration.ofMinutes(5);
    private static final long MAX_EXPIRES_IN_SECONDS = 31_536_000L;
    private static final long ASSERTION_BACKDATE_SECONDS = 30;
    private static final long ASSERTION_LIFETIME_SECONDS = 600;
    private static final String JWT_BEARER = "urn:ietf:params:oauth:grant-type:jwt-bearer";
    private static final String PEM_BEGIN = "-----BEGIN PRIVATE KEY-----";
    private static final String PEM_END = "-----END PRIVATE KEY-----";
    private static final Base64.Encoder BASE64URL = Base64.getUrlEncoder().withoutPadding();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String DPOP_HINT =
            "the client requires DPoP-bound tokens, which this library does not send";
    private static final String GENERIC_HINT = "check the credentials and the consent of this account";
    /** The OAuth error values Google documents, each with the one hint this library prints for it. */
    private static final Map<String, String> HINTS = Map.ofEntries(
            Map.entry("invalid_grant", "for a service account check the mailbox (sub), the key and the system "
                    + "clock; a refresh token was revoked or has expired, get a new one"),
            Map.entry("unauthorized_client", "the service account is not authorised for this scope: check "
                    + "domain-wide delegation (numeric client ID, scope gmail.send, up to 24 hours to take effect)"),
            Map.entry("invalid_client", "the client ID or client secret is wrong, or the client was deleted"),
            Map.entry("access_denied", "a requested scope is not authorised for this account in the Admin console"),
            Map.entry("admin_policy_enforced", "a Google Workspace policy blocks this scope"),
            Map.entry("invalid_scope", "the scope is not valid for this client"),
            Map.entry("disabled_client", "the OAuth client or the service account key is disabled"),
            Map.entry("deleted_client", "the OAuth client or the service account was deleted"),
            Map.entry("org_internal", "the OAuth client is limited to users of its own organisation"),
            Map.entry("invalid_request", "the token request was refused as malformed; check the client ID "
                    + "and the refresh token"),
            Map.entry("unsupported_grant_type", "the token endpoint does not accept this grant type"),
            Map.entry("invalid_dpop_proof", DPOP_HINT),
            Map.entry("use_dpop_nonce", DPOP_HINT));

    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private final String clientEmail;
    private final PrivateKey privateKey;
    private final String privateKeyId;
    private final String subject;
    private final URI tokenEndpoint;
    private final Clock clock;
    private final Duration requestTimeout;
    private final HttpClient http;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile Token cached;

    private record Token(String scope, String value, Instant usableUntil) {
        /** Leaves the token value out, so no log line or dump can show it. */
        @Override
        public String toString() {
            return "Token[scope=" + scope + ", usableUntil=" + usableUntil + "]";
        }
    }

    private GoogleCredentials(String clientId, String clientSecret, String refreshToken, String clientEmail,
            PrivateKey privateKey, String privateKeyId, String subject, URI tokenEndpoint, Clock clock,
            Duration requestTimeout) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.refreshToken = refreshToken;
        this.clientEmail = clientEmail;
        this.privateKey = privateKey;
        this.privateKeyId = privateKeyId;
        this.subject = subject;
        this.tokenEndpoint = tokenEndpoint;
        this.clock = clock;
        this.requestTimeout = requestTimeout;
        this.http = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * Creates credentials that exchange a refresh token for access tokens. All three values come
     * from a consent the consumer ran outside this library; the library does not run one.
     *
     * @param clientId the OAuth client ID
     * @param clientSecret the OAuth client secret
     * @param refreshToken the refresh token of the account that gave consent
     * @return new credentials for Google's token endpoint
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if an argument is blank; the message names the argument and
     *         never its value
     */
    public static GoogleCredentials withRefreshToken(String clientId, String clientSecret, String refreshToken) {
        requireText(clientId, "clientId");
        requireText(clientSecret, "clientSecret");
        requireText(refreshToken, "refreshToken");
        return new GoogleCredentials(clientId, clientSecret, refreshToken, null, null, null, null,
                TOKEN_ENDPOINT, Clock.systemUTC(), REQUEST_TIMEOUT);
    }

    /**
     * Creates credentials for a service account that acts for one mailbox (domain-wide
     * delegation). Every token request carries a new JWT signed with the private key.
     *
     * @param clientEmail the service account's e-mail address, the JWT issuer
     * @param privateKey the RSA private key of the service account
     * @param privateKeyId the ID of that key, put into the JWT header; {@code null} or blank leaves
     *        it out
     * @param subject the e-mail address of the mailbox to act for
     * @return new credentials for Google's token endpoint
     * @throws NullPointerException if the client email, the key or the subject is {@code null}
     * @throws IllegalArgumentException if the client email or the subject is blank, or the key is
     *         not an RSA key; the message names the argument and never its value
     */
    public static GoogleCredentials withServiceAccount(String clientEmail, PrivateKey privateKey,
            String privateKeyId, String subject) {
        requireText(clientEmail, "clientEmail");
        Objects.requireNonNull(privateKey, "privateKey");
        requireText(subject, "subject");
        if (!"RSA".equals(privateKey.getAlgorithm())) {
            throw new IllegalArgumentException("privateKey must be an RSA private key");
        }
        return new GoogleCredentials(null, null, null, clientEmail, privateKey, privateKeyId, subject,
                TOKEN_ENDPOINT, Clock.systemUTC(), REQUEST_TIMEOUT);
    }

    /**
     * Creates credentials for a service account from the JSON key file that Google issues. The file
     * is read once, here. Its {@code type} must be {@code service_account}; {@code client_email}
     * and {@code private_key} must be present, and the private key must be a PKCS#8 PEM block
     * ({@code BEGIN PRIVATE KEY}). {@code private_key_id} is used when present; every other field,
     * {@code token_uri} included, is ignored.
     *
     * @param keyFile the JSON key file
     * @param subject the e-mail address of the mailbox to act for
     * @return new credentials for Google's token endpoint
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the subject is blank or the file cannot be used; the
     *         message names the file or the field and never the content
     */
    public static GoogleCredentials withServiceAccountKeyFile(Path keyFile, String subject) {
        Objects.requireNonNull(keyFile, "keyFile");
        requireText(subject, "subject");
        String where = "service-account key file " + keyFile + ": ";
        JsonNode json;
        try {
            json = MAPPER.readTree(Files.readAllBytes(keyFile));
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read the " + where + "the file cannot be read or is not JSON");
        }
        if (!"service_account".equals(text(json, "type"))) {
            throw new IllegalArgumentException(where + "the field type must be service_account");
        }
        String clientEmail = requiredField(json, "client_email", where);
        String privateKey = requiredField(json, "private_key", where);
        return withServiceAccount(clientEmail, parsePem(privateKey), text(json, "private_key_id"), subject);
    }

    private static String requiredField(JsonNode json, String field, String where) {
        String value = text(json, field);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(where + "the field " + field + " is missing");
        }
        return value;
    }

    /** Turns the {@code private_key} text of a key file into a key. The messages never carry key text. */
    private static PrivateKey parsePem(String pem) {
        int begin = pem.indexOf(PEM_BEGIN);
        int end = pem.indexOf(PEM_END);
        if (begin < 0 || end < begin) {
            throw new IllegalArgumentException(
                    "the key file's private_key is not a PKCS#8 PEM block (BEGIN PRIVATE KEY)");
        }
        try {
            byte[] der = Base64.getMimeDecoder().decode(pem.substring(begin + PEM_BEGIN.length(), end));
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // No cause is attached: a JDK message must never be able to carry key bytes.
            throw new IllegalArgumentException("the key file's private_key is not a usable RSA key");
        }
    }

    /**
     * Returns a copy of these credentials that gets tokens from another endpoint, for example a
     * test server.
     *
     * @param endpoint an absolute https URI with a host, or an http URI for {@code localhost},
     *        {@code 127.0.0.1} or {@code [::1]}, so a secret never travels in cleartext over a
     *        network; a port outside 1 to 65535, a query, a fragment and user info are refused; one
     *        trailing slash is dropped
     * @return a new instance with the same credentials and the given endpoint
     * @throws NullPointerException if the endpoint is {@code null}
     * @throws IllegalArgumentException if the endpoint is not an absolute https URI (or an http URI
     *         for localhost)
     */
    public GoogleCredentials tokenEndpoint(URI endpoint) {
        Objects.requireNonNull(endpoint, "endpoint");
        if (!secureOrLoopback(endpoint)) {
            throw new IllegalArgumentException("tokenEndpoint must be an absolute https URI (http only for localhost)");
        }
        String text = endpoint.toString();
        if (text.endsWith("/")) {
            text = text.substring(0, text.length() - 1);
        }
        return new GoogleCredentials(clientId, clientSecret, refreshToken, clientEmail, privateKey, privateKeyId,
                subject, URI.create(text), clock, requestTimeout);
    }

    /**
     * True for https, and for http only when the host is this machine (a test server). A query, a
     * fragment or user info is refused, because the library would ignore them while the secret
     * travels. A port outside 1 to 65535 can never work: above 65535 the HTTP client throws an
     * unchecked exception on the first send, and 0 can never connect.
     */
    private static boolean secureOrLoopback(URI uri) {
        String host = uri.getHost();
        int port = uri.getPort();
        if (host == null || port == 0 || port > 65535 || uri.getRawQuery() != null || uri.getRawFragment() != null
                || uri.getRawUserInfo() != null) {
            return false;
        }
        if ("https".equalsIgnoreCase(uri.getScheme())) {
            return true;
        }
        return "http".equalsIgnoreCase(uri.getScheme())
                && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]"));
    }

    /** Test seam: a copy with another clock and request timeout. Used by same-package tests only. */
    GoogleCredentials forTest(Clock clock, Duration requestTimeout) {
        return new GoogleCredentials(clientId, clientSecret, refreshToken, clientEmail, privateKey, privateKeyId,
                subject, tokenEndpoint, clock, requestTimeout);
    }

    /**
     * Returns an access token for the scope. A cached token is reused until five minutes before it
     * expires; otherwise one request at a time goes to the token endpoint, and the other callers
     * wait for its result.
     *
     * @param scope the scope the token is for; it is the cache key
     * @return the access token
     * @throws TransientMailException if the endpoint cannot be reached or answers 429 or 5xx
     * @throws AuthRequiredException if the endpoint rejects the credentials
     */
    @Override
    public String accessToken(String scope) throws MailException {
        Token token = cached;
        if (usable(token, scope)) {
            return token.value();
        }
        lock.lock();
        try {
            return cachedOrFetch(scope);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns a token after the service rejected {@code rejectedToken}. The cached token is dropped
     * only when it equals {@code rejectedToken}; with any other cached token that newer token is
     * returned without a request. Callers that reject the same token share one new request.
     *
     * @param scope the scope the token is for
     * @param rejectedToken the token the service rejected
     * @return a token for the scope
     * @throws TransientMailException if the endpoint cannot be reached or answers 429 or 5xx
     * @throws AuthRequiredException if the endpoint rejects the credentials
     */
    @Override
    public String freshAccessToken(String scope, String rejectedToken) throws MailException {
        lock.lock();
        try {
            Token token = cached;
            if (token != null && token.value().equals(rejectedToken)) {
                cached = null;
            }
            return cachedOrFetch(scope);
        } finally {
            lock.unlock();
        }
    }

    private String cachedOrFetch(String scope) throws MailException {
        Token token = cached;
        if (usable(token, scope)) {
            return token.value();
        }
        token = fetch(scope);
        cached = token;
        return token.value();
    }

    private boolean usable(Token token, String scope) {
        return token != null && token.scope().equals(scope) && clock.instant().isBefore(token.usableUntil());
    }

    private Token fetch(String scope) throws MailException {
        String form = privateKey == null
                ? form("client_id", clientId, "client_secret", clientSecret,
                        "refresh_token", refreshToken, "grant_type", "refresh_token")
                : form("grant_type", JWT_BEARER, "assertion", assertion(scope));
        HttpRequest request = HttpRequest.newBuilder(tokenEndpoint)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(requestTimeout)
                .POST(BodyPublishers.ofString(form))
                .build();
        HttpResponse<byte[]> response;
        try {
            response = http.send(request, BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new TransientMailException("Google token request failed: no response ("
                    + e.getClass().getSimpleName() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransientMailException("Google token request failed: interrupted", e);
        }
        int status = response.statusCode();
        JsonNode json = parse(response.body());
        if (status >= 200 && status <= 299) {
            String token = text(json, "access_token");
            long expiresIn = expiresIn(json);
            if (token == null || expiresIn <= 0) {
                throw new AuthRequiredException("Google token response is not usable: HTTP " + status
                        + " without access_token and expires_in");
            }
            if (!isHeaderSafe(token)) {
                throw new AuthRequiredException("Google token response is not usable: HTTP " + status
                        + " with an access_token that is not a valid header value");
            }
            return new Token(scope, token, clock.instant().plusSeconds(expiresIn).minus(EXPIRY_MARGIN));
        }
        if (status == 429 || status >= 500 && status <= 599) {
            throw new TransientMailException("Google token request failed: HTTP " + status,
                    retryAfter(response.headers()));
        }
        String error = text(json, "error");
        String hint = error == null ? null : HINTS.get(error);
        throw new AuthRequiredException("Google token request failed: HTTP " + status + ", error "
                + (hint == null ? "-" : error) + ". " + (hint == null ? GENERIC_HINT : hint));
    }

    private static Duration retryAfter(HttpHeaders headers) {
        String value = headers.firstValue("Retry-After").map(String::trim).orElse("");
        return value.matches("\\d{1,9}") ? Duration.ofSeconds(Long.parseLong(value)) : null;
    }

    /** True when the token has only printable ASCII, so it can go into an Authorization header. */
    private static boolean isHeaderSafe(String token) {
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c <= ' ' || c > '~') {
                return false;
            }
        }
        return true;
    }

    private static long expiresIn(JsonNode json) {
        JsonNode node = json == null ? null : json.get("expires_in");
        if (node != null && node.isNumber()) {
            // A number that does not fit in a long would be cut down by asLong(), so it is refused here.
            long seconds = node.canConvertToLong() ? node.asLong() : Long.MAX_VALUE;
            return seconds > MAX_EXPIRES_IN_SECONDS ? -1 : seconds;
        }
        return 0;
    }

    private String assertion(String scope) throws AuthRequiredException {
        try {
            Map<String, Object> header = new LinkedHashMap<>();
            header.put("alg", "RS256");
            header.put("typ", "JWT");
            if (privateKeyId != null && !privateKeyId.isBlank()) {
                header.put("kid", privateKeyId);
            }
            long issuedAt = clock.instant().getEpochSecond() - ASSERTION_BACKDATE_SECONDS;
            Map<String, Object> claims = new LinkedHashMap<>();
            claims.put("iss", clientEmail);
            claims.put("sub", subject);
            claims.put("scope", scope);
            claims.put("aud", TOKEN_ENDPOINT.toString());
            claims.put("iat", issuedAt);
            claims.put("exp", issuedAt + ASSERTION_LIFETIME_SECONDS);
            String signingInput = BASE64URL.encodeToString(MAPPER.writeValueAsBytes(header)) + "."
                    + BASE64URL.encodeToString(MAPPER.writeValueAsBytes(claims));
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + BASE64URL.encodeToString(signature.sign());
        } catch (GeneralSecurityException | IOException e) {
            throw new AuthRequiredException("cannot sign the Google token assertion ("
                    + e.getClass().getSimpleName() + ")", e);
        }
    }

    private static String form(String... namesAndValues) {
        StringBuilder form = new StringBuilder();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            if (i > 0) {
                form.append('&');
            }
            form.append(URLEncoder.encode(namesAndValues[i], StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(namesAndValues[i + 1], StandardCharsets.UTF_8));
        }
        return form.toString();
    }

    private static JsonNode parse(byte[] body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            return null;
        }
    }

    private static String text(JsonNode json, String field) {
        if (json == null || !json.hasNonNull(field) || !json.get(field).isTextual()) {
            return null;
        }
        String value = json.get(field).asText();
        return value.isEmpty() ? null : value;
    }

    private static void requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}
