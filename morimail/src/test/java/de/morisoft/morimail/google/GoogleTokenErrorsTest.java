package de.morisoft.morimail.google;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.removeStub;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.stubbing.StubMapping;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.TransientMailException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@WireMockTest
class GoogleTokenErrorsTest {

    private static final String SCOPE = GoogleCredentialsTest.SCOPE;
    private static final String TOKEN_PATH = GoogleCredentialsTest.TOKEN_PATH;
    private static final String OK = "{\"access_token\":\"good-token\",\"token_type\":\"Bearer\",\"expires_in\":3599}";
    private static final String PREFIX = "Google token request failed: HTTP ";
    private static final String GENERIC_HINT = "check the credentials and the consent of this account";

    private enum Mode { REFRESH_TOKEN, SERVICE_ACCOUNT }

    private static GoogleCredentials credentials(Mode mode, WireMockRuntimeInfo wm, Duration timeout) {
        return switch (mode) {
            case REFRESH_TOKEN -> GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0")
                    .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + TOKEN_PATH))
                    .forTest(GoogleCredentialsTest.CLOCK, timeout);
            case SERVICE_ACCOUNT -> GoogleCredentialsTest.serviceAccount(wm, GoogleCredentialsTest.CLOCK)
                    .forTest(GoogleCredentialsTest.CLOCK, timeout);
        };
    }

    private static GoogleCredentials credentials(Mode mode, WireMockRuntimeInfo wm) {
        return credentials(mode, wm, Duration.ofSeconds(5));
    }

    private static StubMapping stubStatus(int status, String body) {
        return stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(status).withBody(body)));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void invalidGrantNeverQuotesTheDescription(Mode mode, WireMockRuntimeInfo wm) {
        stubStatus(400, "{\"error\":\"invalid_grant\",\"error_description\":\"Bad grant for someone@example.org, "
                + "leak\"}");

        assertThatThrownBy(() -> credentials(mode, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage(PREFIX + "400, error invalid_grant. for a service account check the mailbox (sub), "
                        + "the key and the system clock; a refresh token was revoked or has expired, get a new one");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "400|invalid_grant|for a service account check the mailbox (sub), the key and the system clock; a refresh "
                + "token was revoked or has expired, get a new one",
        "401|unauthorized_client|the service account is not authorised for this scope: check domain-wide delegation "
                + "(numeric client ID, scope gmail.send, up to 24 hours to take effect)",
        "401|invalid_client|the client ID or client secret is wrong, or the client was deleted",
        "403|access_denied|a requested scope is not authorised for this account in the Admin console",
        "403|admin_policy_enforced|a Google Workspace policy blocks this scope",
        "400|invalid_scope|the scope is not valid for this client",
        "400|disabled_client|the OAuth client or the service account key is disabled",
        "400|deleted_client|the OAuth client or the service account was deleted",
        "403|org_internal|the OAuth client is limited to users of its own organisation",
        "400|invalid_request|the token request was refused as malformed; check the client ID and the refresh token",
        "400|unsupported_grant_type|the token endpoint does not accept this grant type",
        "400|invalid_dpop_proof|the client requires DPoP-bound tokens, which this library does not send",
        "400|use_dpop_nonce|the client requires DPoP-bound tokens, which this library does not send"})
    void everyListedErrorGetsItsFixedHint(int status, String error, String hint, WireMockRuntimeInfo wm) {
        stubStatus(status, "{\"error\":\"" + error + "\",\"error_description\":\"free text from the server\"}");

        assertThatThrownBy(() -> credentials(Mode.REFRESH_TOKEN, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage(PREFIX + status + ", error " + error + ". " + hint);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"error\":\"some_new_error\",\"error_description\":\"free text\"}",
        "{\"error\":\"<x>\"}",
        "{\"error\":{\"code\":400,\"message\":\"free text\"}}",
        "{\"error_description\":\"free text\"}",
        "<html>free text</html>",
        ""})
    void anUnknownOrMissingErrorPrintsADashAndTheGenericHint(String body, WireMockRuntimeInfo wm) {
        stubStatus(400, body);

        assertThatThrownBy(() -> credentials(Mode.SERVICE_ACCOUNT, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage(PREFIX + "400, error -. " + GENERIC_HINT);
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404, 302})
    void otherStatusesAreAuthRequired(int status, WireMockRuntimeInfo wm) {
        stubStatus(status, "<html>no json</html>");

        assertThatThrownBy(() -> credentials(Mode.REFRESH_TOKEN, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage(PREFIX + status + ", error -. " + GENERIC_HINT);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "429|7|PT7S",
        "429|0|PT0S",
        "429|123456789|PT123456789S",
        "429|1234567890|-",
        "429|Thu, 01 Jan 2026 00:02:00 GMT|-",
        "429|soon|-",
        "429|-|-",
        "503|30|PT30S",
        "500|-|-"})
    void transientStatusesCarryRetryAfter(int status, String header, String expected, WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(header == null
                ? aResponse().withStatus(status)
                : aResponse().withStatus(status).withHeader("Retry-After", header)));

        assertThatThrownBy(() -> credentials(Mode.REFRESH_TOKEN, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(TransientMailException.class)
                .hasMessage(PREFIX + status)
                .satisfies(e -> assertThat(((TransientMailException) e).retryAfter())
                        .isEqualTo(expected == null ? Optional.empty() : Optional.of(Duration.parse(expected))));
    }

    @Test
    void redirectIsNotFollowed(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(302)
                .withHeader("Location", wm.getHttpBaseUrl() + "/elsewhere")));
        stubFor(get(urlEqualTo("/elsewhere")).willReturn(okJson(OK)));
        stubFor(post(urlEqualTo("/elsewhere")).willReturn(okJson(OK)));

        assertThatThrownBy(() -> credentials(Mode.REFRESH_TOKEN, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessageContaining("HTTP 302");
        assertThat(findAll(getRequestedFor(urlEqualTo("/elsewhere")))).isEmpty();
        assertThat(findAll(postRequestedFor(urlEqualTo("/elsewhere")))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not json",
        "[]",
        "{\"token_type\":\"Bearer\",\"expires_in\":3599}",
        "{\"access_token\":\"\",\"expires_in\":3599}",
        "{\"access_token\":\"x\",\"token_type\":\"Bearer\"}",
        "{\"access_token\":\"x\",\"expires_in\":0}",
        "{\"access_token\":\"x\",\"expires_in\":-5}",
        "{\"access_token\":\"x\",\"expires_in\":31536001}",
        "{\"access_token\":\"x\",\"expires_in\":18446744073709555216}",
        "{\"access_token\":\"x\",\"expires_in\":\"3599\"}"})
    void anUnusableSuccessIsAuthRequired(String body, WireMockRuntimeInfo wm) {
        stubStatus(200, body);

        assertThatThrownBy(() -> credentials(Mode.REFRESH_TOKEN, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage("Google token response is not usable: HTTP 200 without access_token and expires_in");
    }

    @Test
    void theLargestAllowedLifetimeIsAccepted(WireMockRuntimeInfo wm) throws MailException {
        stubStatus(200, "{\"access_token\":\"long\",\"expires_in\":31536000}");

        assertThat(credentials(Mode.REFRESH_TOKEN, wm).accessToken(SCOPE)).isEqualTo("long");
    }

    @ParameterizedTest
    @ValueSource(strings = {"secret token", "secret\\r\\nInjected: x", "secret\\u00e4"})
    void anAccessTokenThatIsNoHeaderValueIsAuthRequiredAndNeverQuoted(String token, WireMockRuntimeInfo wm) {
        stubStatus(200, "{\"access_token\":\"" + token + "\",\"expires_in\":3599}");

        assertThatThrownBy(() -> credentials(Mode.SERVICE_ACCOUNT, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessageContaining("not a valid header value")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("secret"));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aConnectionResetIsTransientWithTheIoCause(Mode mode, WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        assertThatThrownBy(() -> credentials(mode, wm).accessToken(SCOPE))
                .isExactlyInstanceOf(TransientMailException.class)
                .hasCauseInstanceOf(IOException.class)
                .satisfies(e -> assertThat(e.getMessage()).isEqualTo(
                        "Google token request failed: no response (" + e.getCause().getClass().getSimpleName() + ")"));
    }

    @Test
    void aSlowResponseTimesOutAndTheLockIsReleased(WireMockRuntimeInfo wm) throws MailException {
        StubMapping slow = stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(okJson(OK).withFixedDelay(1500)));
        GoogleCredentials credentials = credentials(Mode.REFRESH_TOKEN, wm, Duration.ofMillis(200));

        assertThatThrownBy(() -> credentials.accessToken(SCOPE))
                .isExactlyInstanceOf(TransientMailException.class)
                .hasCauseInstanceOf(HttpTimeoutException.class)
                .hasMessage("Google token request failed: no response (HttpTimeoutException)");

        removeStub(slow);
        stubStatus(200, OK);
        assertThat(credentials.accessToken(SCOPE)).isEqualTo("good-token");
    }

    @Test
    void anInterruptedThreadGetsATransientErrorAndKeepsItsFlag(WireMockRuntimeInfo wm) throws MailException {
        stubStatus(200, OK);
        GoogleCredentials credentials = credentials(Mode.REFRESH_TOKEN, wm);

        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> credentials.accessToken(SCOPE)).isExactlyInstanceOf(TransientMailException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }

        assertThat(credentials.accessToken(SCOPE)).isEqualTo("good-token");
    }

    private record Row(int status, String body, String retryAfter) { }

    private static List<String> messages(Mode mode, WireMockRuntimeInfo wm, List<Row> rows) {
        List<String> messages = new ArrayList<>();
        for (Row row : rows) {
            stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(row.retryAfter() == null
                    ? aResponse().withStatus(row.status()).withBody(row.body())
                    : aResponse().withStatus(row.status()).withBody(row.body())
                            .withHeader("Retry-After", row.retryAfter())));
            try {
                credentials(mode, wm).accessToken(SCOPE);
                throw new AssertionError("expected a failure for status " + row.status() + " " + row.body());
            } catch (MailException e) {
                messages.add(e.getMessage());
            }
        }
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        try {
            credentials(mode, wm).accessToken(SCOPE);
        } catch (MailException e) {
            messages.add(e.getMessage());
        }
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(okJson(OK).withFixedDelay(1500)));
        try {
            credentials(mode, wm, Duration.ofMillis(200)).accessToken(SCOPE);
        } catch (MailException e) {
            messages.add(e.getMessage());
        }
        return messages;
    }

    @Test
    void noMessageHoldsASecretOrServerText(WireMockRuntimeInfo wm) {
        String description = "\"error_description\":\"Bad for someone@example.org, leak, secret-0, refresh-0\"";
        List<Row> rows = List.of(
                new Row(400, "{\"error\":\"invalid_grant\"," + description + "}", null),
                new Row(401, "{\"error\":\"invalid_client\"," + description + "}", null),
                new Row(403, "{\"error\":\"access_denied\"," + description + "}", null),
                new Row(400, "{\"error\":\"made_up\"," + description + "}", null),
                new Row(400, "{\"error\":\"<x>\"," + description + "}", null),
                new Row(400, "leak: svc@example.com mailbox@example.com BEGIN PRIVATE KEY", null),
                new Row(429, "leak", "7"),
                new Row(500, "leak", null),
                new Row(503, "leak", null),
                new Row(200, "leak", null),
                new Row(200, "{\"access_token\":\"leak-token\"}", null),
                new Row(200, "{\"access_token\":\"leak token\",\"expires_in\":3599}", null),
                new Row(200, "{\"access_token\":\"leak\\r\\nX: y\",\"expires_in\":3599}", null),
                new Row(200, "{\"access_token\":\"leak-token\",\"expires_in\":0}", null),
                new Row(200, "{\"access_token\":\"leak-token\",\"expires_in\":31536001}", null));

        for (Mode mode : Mode.values()) {
            List<String> messages = messages(mode, wm, rows);

            List<String> forbidden = new ArrayList<>(List.of("secret-0", "refresh-0", "client-id-0",
                    "svc@example.com", "mailbox@example.com", "someone@example.org", "leak", "BEGIN", "good-token"));
            for (LoggedRequest request : findAll(postRequestedFor(urlEqualTo(TOKEN_PATH)))) {
                String assertion = GoogleCredentialsTest.form(request).get("assertion");
                if (assertion != null) {
                    forbidden.add(assertion);
                    forbidden.add(assertion.split("\\.")[2]);
                }
            }
            assertThat(messages).hasSize(rows.size() + 2);
            for (String message : messages) {
                for (String text : forbidden) {
                    assertThat(message).doesNotContain(text);
                }
            }
        }
    }
}
