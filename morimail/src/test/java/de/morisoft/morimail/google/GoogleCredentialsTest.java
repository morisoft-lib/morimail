package de.morisoft.morimail.google;

import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

@WireMockTest
class GoogleCredentialsTest {

    static final String SCOPE = "https://www.googleapis.com/auth/gmail.send";
    static final String TOKEN_PATH = "/token";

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

    @Test
    void aTrailingSlashOfTheEndpointIsDropped(WireMockRuntimeInfo wm) throws Exception {
        stubToken();

        GoogleCredentials credentials = GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0")
                .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH + "/"));

        assertThat(credentials.accessToken(SCOPE)).isEqualTo("t1");
    }

    @Test
    void toStringShowsNoSecret() {
        String text = GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0").toString();

        assertThat(text).matches("de\\.morisoft\\.morimail\\.google\\.GoogleCredentials@[0-9a-f]+");
        assertThat(text).doesNotContain("secret-0").doesNotContain("refresh-0").doesNotContain("client-id-0");
    }
}
