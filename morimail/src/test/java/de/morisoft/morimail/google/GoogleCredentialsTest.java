package de.morisoft.morimail.google;

import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@WireMockTest
class GoogleCredentialsTest {

    static final String SCOPE = "https://www.googleapis.com/auth/gmail.send";
    static final String TOKEN_PATH = "/token";
    static final String EMAIL = "svc@example.com";
    static final String SUBJECT = "mailbox@example.com";
    static final String KEY_ID = "0".repeat(40);
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T09:00:00Z"), ZoneOffset.UTC);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Throwaway keys made at run time; nothing of them is stored anywhere. */
    static final KeyPair KEYS = newPair("RSA", 2048);
    static final KeyPair OTHER_KEYS = newPair("RSA", 2048);

    static KeyPair newPair(String algorithm, int bits) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(algorithm);
            generator.initialize(bits);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String pem(String label, byte[] der) {
        return "-----BEGIN " + label + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der)
                + "\n-----END " + label + "-----\n";
    }

    /** Writes a key file as Google issues it, lets the caller change it, and returns its path. */
    static Path keyFile(Path dir, Consumer<ObjectNode> change) throws Exception {
        ObjectNode json = MAPPER.createObjectNode();
        json.put("type", "service_account");
        json.put("project_id", "example-project");
        json.put("private_key_id", KEY_ID);
        json.put("private_key", pem("PRIVATE KEY", KEYS.getPrivate().getEncoded()));
        json.put("client_email", EMAIL);
        json.put("client_id", "0".repeat(21));
        json.put("token_uri", "https://example.org/elsewhere");
        change.accept(json);
        return Files.writeString(dir.resolve("key.json"), MAPPER.writeValueAsString(json));
    }

    static GoogleCredentials serviceAccount(WireMockRuntimeInfo wm, Clock clock) {
        return GoogleCredentials.withServiceAccount(EMAIL, KEYS.getPrivate(), KEY_ID, SUBJECT)
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH))
                .forTest(clock, Duration.ofSeconds(5));
    }

    private static boolean verifies(String signingInput, String signature, KeyPair keys) throws Exception {
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(keys.getPublic());
        verifier.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        return verifier.verify(Base64.getUrlDecoder().decode(signature));
    }

    private static String assertionSent() {
        List<LoggedRequest> requests = findAll(postRequestedFor(urlEqualTo(TOKEN_PATH)));
        assertThat(requests).hasSize(1);
        Map<String, String> form = form(requests.get(0));
        assertThat(form).containsOnlyKeys("grant_type", "assertion");
        assertThat(form.get("grant_type")).isEqualTo("urn:ietf:params:oauth:grant-type:jwt-bearer");
        return form.get("assertion");
    }

    static void stubToken() {
        stubFor(post(urlEqualTo(TOKEN_PATH))
                .willReturn(okJson("{\"access_token\":\"t1\",\"expires_in\":3600,\"token_type\":\"Bearer\"}")));
    }

    static Map<String, String> form(LoggedRequest request) {
        Map<String, String> form = new LinkedHashMap<>();
        for (String pair : request.getBodyAsString().split("&")) {
            int eq = pair.indexOf('=');
            form.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return form;
    }

    private static GoogleCredentials refresh(WireMockRuntimeInfo wm) {
        return GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0")
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH));
    }

    @Test
    void refreshTokenBecomesAccessToken(WireMockRuntimeInfo wm) throws Exception {
        stubToken();

        assertThat(refresh(wm).accessToken(SCOPE)).isEqualTo("t1");

        List<LoggedRequest> requests = findAll(postRequestedFor(urlEqualTo(TOKEN_PATH)));
        assertThat(requests).hasSize(1);
        assertThat(requests.get(0).getHeader("Content-Type")).isEqualTo("application/x-www-form-urlencoded");
        Map<String, String> form = form(requests.get(0));
        assertThat(form).containsOnlyKeys("client_id", "client_secret", "refresh_token", "grant_type");
        assertThat(form.get("client_id")).isEqualTo("client-id-0");
        assertThat(form.get("client_secret")).isEqualTo("secret-0");
        assertThat(form.get("refresh_token")).isEqualTo("refresh-0");
        assertThat(form.get("grant_type")).isEqualTo("refresh_token");
    }

    @Test
    void blankOrNullArgumentsAreRefusedByName() {
        assertThatThrownBy(() -> GoogleCredentials.withRefreshToken(null, "secret-0", "refresh-0"))
                .isExactlyInstanceOf(NullPointerException.class).hasMessage("clientId");
        assertThatThrownBy(() -> GoogleCredentials.withRefreshToken("client-id-0", null, "refresh-0"))
                .isExactlyInstanceOf(NullPointerException.class).hasMessage("clientSecret");
        assertThatThrownBy(() -> GoogleCredentials.withRefreshToken("client-id-0", "secret-0", null))
                .isExactlyInstanceOf(NullPointerException.class).hasMessage("refreshToken");
        assertThatThrownBy(() -> GoogleCredentials.withRefreshToken(" ", "secret-0", "refresh-0"))
                .isExactlyInstanceOf(IllegalArgumentException.class).hasMessage("clientId must not be blank");
        assertThatThrownBy(() -> GoogleCredentials.withRefreshToken("client-id-0", "", "refresh-0"))
                .isExactlyInstanceOf(IllegalArgumentException.class).hasMessage("clientSecret must not be blank");
        assertThatThrownBy(() -> GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "\t"))
                .isExactlyInstanceOf(IllegalArgumentException.class).hasMessage("refreshToken must not be blank");
    }

    @Test
    void tokenEndpointAcceptsHttpsAndLoopbackOnly() {
        GoogleCredentials credentials = GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0");

        assertThatThrownBy(() -> credentials.tokenEndpoint(URI.create("http://example.com/token")))
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("tokenEndpoint must be an absolute https URI (http only for localhost)")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("example.com"));
        assertThatThrownBy(() -> credentials.tokenEndpoint(URI.create("token")))
                .isExactlyInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> credentials.tokenEndpoint(URI.create("https:///token")))
                .isExactlyInstanceOf(IllegalArgumentException.class);
        assertThat(credentials.tokenEndpoint(URI.create("http://localhost:1/token"))).isNotNull();
        assertThat(credentials.tokenEndpoint(URI.create("http://127.0.0.1:1/token"))).isNotNull();
        assertThat(credentials.tokenEndpoint(URI.create("http://[::1]:1/token"))).isNotNull();
        assertThat(credentials.tokenEndpoint(URI.create("https://example.com/token"))).isNotNull();
        assertThatThrownBy(() -> credentials.tokenEndpoint(null)).isExactlyInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example.com:65536/token",
            "https://example.com:70000/token",
            "https://example.com:0/token",
            "https://u@example.com/token",
            "https://example.com/token?a=b",
            "https://example.com/token#f"})
    void tokenEndpointRefusesAPortOutOfRangeAQueryAFragmentAndUserInfo(String endpoint) {
        GoogleCredentials credentials = GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0");

        assertThatThrownBy(() -> credentials.tokenEndpoint(URI.create(endpoint)))
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("tokenEndpoint must be an absolute https URI (http only for localhost)");
    }

    @Test
    void aTrailingSlashOfTheEndpointIsDropped(WireMockRuntimeInfo wm) throws Exception {
        stubToken();

        GoogleCredentials credentials = GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0")
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH + "/"));

        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t1");
    }

    @Test
    void serviceAccountKeyFileBecomesAccessToken(@TempDir Path dir, WireMockRuntimeInfo wm) throws Exception {
        stubToken();
        GoogleCredentials credentials = GoogleCredentials.withServiceAccountKeyFile(keyFile(dir, json -> { }), SUBJECT)
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH))
                .forTest(CLOCK, Duration.ofSeconds(5));

        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t1");

        String assertion = assertionSent();
        assertThat(assertion).doesNotContain("=");
        String[] parts = assertion.split("\\.");
        assertThat(parts).hasSize(3);
        for (String part : parts) {
            assertThat(part).matches("[A-Za-z0-9_-]+");
        }
        JsonNode header = MAPPER.readTree(Base64.getUrlDecoder().decode(parts[0]));
        JsonNode claims = MAPPER.readTree(Base64.getUrlDecoder().decode(parts[1]));
        assertThat(header.size()).isEqualTo(3);
        assertThat(header.get("alg").asText()).isEqualTo("RS256");
        assertThat(header.get("typ").asText()).isEqualTo("JWT");
        assertThat(header.get("kid").asText()).isEqualTo(KEY_ID);
        long issuedAt = CLOCK.instant().getEpochSecond() - 30;
        assertThat(claims.size()).isEqualTo(6);
        assertThat(claims.get("iss").asText()).isEqualTo(EMAIL);
        assertThat(claims.get("sub").asText()).isEqualTo(SUBJECT);
        assertThat(claims.get("scope").asText()).isEqualTo(SCOPE);
        assertThat(claims.get("aud").asText()).isEqualTo("https://oauth2.googleapis.com/token");
        assertThat(claims.get("iat").asLong()).isEqualTo(issuedAt);
        assertThat(claims.get("exp").asLong()).isEqualTo(issuedAt + 600);
        String signingInput = parts[0] + "." + parts[1];
        assertThat(verifies(signingInput, parts[2], KEYS)).isTrue();
        assertThat(verifies(signingInput, parts[2], OTHER_KEYS)).isFalse();
    }

    @Test
    void noKidWithoutAKeyId(WireMockRuntimeInfo wm) throws Exception {
        stubToken();
        GoogleCredentials.withServiceAccount(EMAIL, KEYS.getPrivate(), null, SUBJECT)
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH)).accessToken(SCOPE);
        GoogleCredentials.withServiceAccount(EMAIL, KEYS.getPrivate(), " ", SUBJECT)
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH)).accessToken(SCOPE);

        List<LoggedRequest> requests = findAll(postRequestedFor(urlEqualTo(TOKEN_PATH)));
        assertThat(requests).hasSize(2);
        for (LoggedRequest request : requests) {
            String assertion = form(request).get("assertion");
            JsonNode header = MAPPER.readTree(Base64.getUrlDecoder().decode(assertion.split("\\.")[0]));
            assertThat(header.has("kid")).isFalse();
            assertThat(header.get("alg").asText()).isEqualTo("RS256");
        }
    }

    @Test
    void keyFileWithoutKeyIdWorks(@TempDir Path dir, WireMockRuntimeInfo wm) throws Exception {
        stubToken();

        GoogleCredentials.withServiceAccountKeyFile(keyFile(dir, json -> json.remove("private_key_id")), SUBJECT)
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH)).accessToken(SCOPE);

        String assertion = assertionSent();
        assertThat(MAPPER.readTree(Base64.getUrlDecoder().decode(assertion.split("\\.")[0])).has("kid")).isFalse();
    }

    private static void assertRefused(Path file, String expectedPart) {
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccountKeyFile(file, SUBJECT))
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(expectedPart)
                .hasNoCause()
                .satisfies(e -> assertThat(e.getMessage())
                        .doesNotContain(EMAIL).doesNotContain("-----").doesNotContain("MII").doesNotContain("garbage")
                        .doesNotContain(KEY_ID));
    }

    @Test
    void keyFileRefusalsNameTheFieldOrThePathOnly(@TempDir Path dir) throws Exception {
        assertRefused(keyFile(dir, json -> json.put("type", "authorized_user")), "field type");
        assertRefused(keyFile(dir, json -> json.remove("type")), "field type");
        assertRefused(keyFile(dir, json -> json.remove("client_email")), "field client_email");
        assertRefused(keyFile(dir, json -> json.put("client_email", " ")), "field client_email");
        assertRefused(keyFile(dir, json -> json.remove("private_key")), "field private_key");
        assertRefused(keyFile(dir, json -> json.put("private_key",
                pem("RSA PRIVATE KEY", KEYS.getPrivate().getEncoded()))), "PKCS#8 PEM block");
        assertRefused(keyFile(dir, json -> json.put("private_key",
                "-----BEGIN PRIVATE KEY-----\ngarbage!!!\n-----END PRIVATE KEY-----\n")), "not a usable RSA key");
        assertRefused(keyFile(dir, json -> json.put("private_key",
                pem("PRIVATE KEY", newPair("EC", 256).getPrivate().getEncoded()))), "not a usable RSA key");
        Files.writeString(dir.resolve("key.json"), "this is not json " + EMAIL);
        assertRefused(dir.resolve("key.json"), "key.json");
    }

    @Test
    void aMissingKeyFileNamesThePath(@TempDir Path dir) {
        Path missing = dir.resolve("missing-key.json");

        assertThatThrownBy(() -> GoogleCredentials.withServiceAccountKeyFile(missing, SUBJECT))
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(missing.toString())
                .hasNoCause();
    }

    @Test
    void serviceAccountArgumentsAreChecked(@TempDir Path dir) throws Exception {
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccount(EMAIL, newPair("EC", 256).getPrivate(), null, SUBJECT))
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("privateKey must be an RSA private key");
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccount(EMAIL, KEYS.getPrivate(), KEY_ID, " "))
                .isExactlyInstanceOf(IllegalArgumentException.class).hasMessage("subject must not be blank");
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccount(EMAIL, KEYS.getPrivate(), KEY_ID, null))
                .isExactlyInstanceOf(NullPointerException.class).hasMessage("subject");
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccount("", KEYS.getPrivate(), KEY_ID, SUBJECT))
                .isExactlyInstanceOf(IllegalArgumentException.class).hasMessage("clientEmail must not be blank");
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccount(EMAIL, null, KEY_ID, SUBJECT))
                .isExactlyInstanceOf(NullPointerException.class).hasMessage("privateKey");
        Path file = keyFile(dir, json -> { });
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccountKeyFile(file, ""))
                .isExactlyInstanceOf(IllegalArgumentException.class).hasMessage("subject must not be blank");
        assertThatThrownBy(() -> GoogleCredentials.withServiceAccountKeyFile(null, SUBJECT))
                .isExactlyInstanceOf(NullPointerException.class).hasMessage("keyFile");
    }

    @Test
    void toStringShowsNoSecret() {
        String text = GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0").toString();

        assertThat(text).matches("de\\.morisoft\\.morimail\\.google\\.GoogleCredentials@[0-9a-f]+");
        assertThat(text).doesNotContain("secret-0").doesNotContain("refresh-0").doesNotContain("client-id-0");
        String account = GoogleCredentials.withServiceAccount(EMAIL, KEYS.getPrivate(), KEY_ID, SUBJECT).toString();
        assertThat(account).matches("de\\.morisoft\\.morimail\\.google\\.GoogleCredentials@[0-9a-f]+");
    }
}
