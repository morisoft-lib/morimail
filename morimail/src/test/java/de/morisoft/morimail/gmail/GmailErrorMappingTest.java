package de.morisoft.morimail.gmail;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.Mail;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.PermanentMailException;
import de.morisoft.morimail.SenderRejectedException;
import de.morisoft.morimail.TransientMailException;
import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The Gmail error table: one stub per row, each checked for its exception, its exact message and no leak. */
@WireMockTest
class GmailErrorMappingTest {

    private static final String SEND_PATH = "/upload/gmail/v1/users/me/messages/send?uploadType=media";
    private static final String LEAK = "someone@example.org leak";

    private final StubTokenProvider stub = new StubTokenProvider("t1", "t2");

    private MailTransport transport(WireMockRuntimeInfo wm) {
        return new GmailTransportProvider().create(Map.of("baseUrl", wm.getHttpBaseUrl()), stub);
    }

    private static MailMessage mail() throws InvalidMailException {
        return Mail.using("gmail-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Plain").build().message();
    }

    private static void stubAnswer(ResponseDefinitionBuilder answer) {
        stubFor(post(urlEqualTo(SEND_PATH)).willReturn(answer));
    }

    /**
     * A Google error body. The free-text field is set to an address and a marker word, in the error and in
     * its first entry, so that a message built from it would show.
     */
    private static String body(int code, String reason, String status) {
        StringBuilder json = new StringBuilder("{\"error\":{\"code\":").append(code)
                .append(",\"message\":\"").append(LEAK).append("\"");
        if (reason != null) {
            json.append(",\"errors\":[{\"message\":\"").append(LEAK).append("\",\"domain\":\"global\",\"reason\":\"")
                    .append(reason).append("\"}]");
        }
        if (status != null) {
            json.append(",\"status\":\"").append(status).append("\"");
        }
        return json.append("}}").toString();
    }

    private static ResponseDefinitionBuilder answer(int status, String retryAfter, String body) {
        ResponseDefinitionBuilder builder = aResponse().withStatus(status).withBody(body);
        if (retryAfter != null) {
            builder.withHeader("Retry-After", retryAfter);
        }
        return builder;
    }

    private static String message(int status, String reason, String code) {
        return "Gmail send failed: HTTP " + status + ", reason " + reason + ", status " + code;
    }

    /** One row: the stubbed answer and what must come out. A null retry-after means none is expected. */
    private static Arguments row(String name, int status, String retryAfterHeader, String body, Class<?> type,
            String expectedMessage, Long expectedSeconds) {
        return Arguments.of(name, status, retryAfterHeader, body, type, expectedMessage, expectedSeconds);
    }

    static Stream<Arguments> rows() {
        Class<?> transientType = TransientMailException.class;
        Class<?> auth = AuthRequiredException.class;
        Class<?> sender = SenderRejectedException.class;
        Class<?> permanent = PermanentMailException.class;
        return Stream.of(
                row("429 with Retry-After", 429, "7", body(429, null, null), transientType,
                        message(429, "-", "-"), 7L),
                row("429 without Retry-After", 429, null, body(429, null, "RESOURCE_EXHAUSTED"), transientType,
                        message(429, "-", "RESOURCE_EXHAUSTED"), null),
                row("500 backendError", 500, null, body(500, "backendError", null), transientType,
                        message(500, "backendError", "-"), null),
                row("502", 502, null, "", transientType, message(502, "-", "-"), null),
                row("503", 503, null, "", transientType, message(503, "-", "-"), null),
                row("504", 504, null, "", transientType, message(504, "-", "-"), null),
                row("403 rateLimitExceeded with Retry-After", 403, "3", body(403, "rateLimitExceeded", null),
                        transientType, message(403, "rateLimitExceeded", "-"), 3L),
                row("403 userRateLimitExceeded", 403, null, body(403, "userRateLimitExceeded", null), transientType,
                        message(403, "userRateLimitExceeded", "-"), null),
                row("403 dailyLimitExceeded", 403, null, body(403, "dailyLimitExceeded", null), transientType,
                        message(403, "dailyLimitExceeded", "-"), null),
                row("403 insufficientPermissions", 403, null, body(403, "insufficientPermissions", null), auth,
                        message(403, "insufficientPermissions", "-"), null),
                row("403 domainPolicy", 403, null, body(403, "domainPolicy", "PERMISSION_DENIED"), auth,
                        message(403, "domainPolicy", "PERMISSION_DENIED"), null),
                row("403 empty body", 403, null, "", auth, message(403, "-", "-"), null),
                row("400 failedPrecondition by reason", 400, null, body(400, "failedPrecondition", null), sender,
                        message(400, "failedPrecondition", "-"), null),
                row("400 FAILED_PRECONDITION by status", 400, null, body(400, null, "FAILED_PRECONDITION"), sender,
                        message(400, "-", "FAILED_PRECONDITION"), null),
                row("400 badRequest", 400, null, body(400, "badRequest", "INVALID_ARGUMENT"), permanent,
                        message(400, "badRequest", "INVALID_ARGUMENT"), null),
                row("404", 404, null, body(404, null, "NOT_FOUND"), permanent,
                        message(404, "-", "NOT_FOUND"), null),
                row("408 ignores Retry-After", 408, "5", body(408, null, null), permanent,
                        message(408, "-", "-"), null),
                row("413", 413, null, body(413, null, null), permanent, message(413, "-", "-"), null),
                row("identifiers that do not match print as a dash", 400, null,
                        body(400, "<x>", "a b"), permanent, message(400, "-", "-"), null),
                row("an identifier of 65 characters prints as a dash", 400, null,
                        body(400, "a".repeat(65), "A".repeat(64)), permanent,
                        message(400, "-", "A".repeat(64)), null),
                row("a body that is not JSON", 400, null, "<html>" + LEAK + "</html>", permanent,
                        message(400, "-", "-"), null),
                row("an error that is not an object", 400, null, "{\"error\":\"" + LEAK + "\"}", permanent,
                        message(400, "-", "-"), null),
                row("Retry-After that is not seconds", 429, "Wed, 21 Oct 2026 07:28:00 GMT", body(429, null, null),
                        transientType, message(429, "-", "-"), null));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void everyRowMapsToItsCategory(String name, int status, String retryAfter, String body, Class<?> type,
            String expectedMessage, Long expectedSeconds, WireMockRuntimeInfo wm) {
        stubAnswer(answer(status, retryAfter, body));

        Throwable thrown = catchThrowable(() -> transport(wm).send(mail()));

        assertThat(thrown).isExactlyInstanceOf(type).hasMessage(expectedMessage);
        assertThat(thrown.getMessage()).doesNotContain("someone@example.org").doesNotContain("leak")
                .doesNotContain("t1").doesNotContain("t2");
        if (thrown instanceof TransientMailException transientFailure) {
            if (expectedSeconds == null) {
                assertThat(transientFailure.retryAfter()).isEmpty();
            } else {
                assertThat(transientFailure.retryAfter()).contains(Duration.ofSeconds(expectedSeconds));
            }
        }
        assertThat(findAll(postRequestedFor(urlEqualTo(SEND_PATH)))).hasSize(1);
        assertThat(stub.freshCalls()).isZero();
    }

    @Test
    void aSecond401IsAuthRequiredAfterOneRetryWithAFreshToken(WireMockRuntimeInfo wm) {
        stubAnswer(answer(401, null, body(401, "authError", "UNAUTHENTICATED")));

        Throwable thrown = catchThrowable(() -> transport(wm).send(mail()));

        assertThat(thrown).isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage(message(401, "authError", "UNAUTHENTICATED"));
        assertThat(thrown.getMessage()).doesNotContain("someone@example.org").doesNotContain("leak")
                .doesNotContain("t1").doesNotContain("t2");
        assertThat(stub.freshCalls()).isEqualTo(1);
        assertThat(stub.rejectedTokens()).containsExactly("t1");
        assertThat(findAll(postRequestedFor(urlEqualTo(SEND_PATH)))).hasSize(2);
        assertThat(findAll(postRequestedFor(urlEqualTo(SEND_PATH))).get(1).getHeader("Authorization"))
                .isEqualTo("Bearer t2");
    }

    @Test
    void aRedirectIsNotFollowed(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withStatus(302).withHeader("Location", wm.getHttpBaseUrl() + "/elsewhere"));

        Throwable thrown = catchThrowable(() -> transport(wm).send(mail()));

        assertThat(thrown).isExactlyInstanceOf(PermanentMailException.class).hasMessage(message(302, "-", "-"));
        assertThat(findAll(postRequestedFor(urlEqualTo(SEND_PATH)))).hasSize(1);
        assertThat(findAll(getRequestedFor(urlEqualTo("/elsewhere")))).isEmpty();
        assertThat(findAll(postRequestedFor(urlEqualTo("/elsewhere")))).isEmpty();
    }

    @Test
    void aDroppedConnectionIsTransient(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

        Throwable thrown = catchThrowable(() -> transport(wm).send(mail()));

        assertThat(thrown).isExactlyInstanceOf(TransientMailException.class).hasCauseInstanceOf(IOException.class);
        assertThat(thrown.getMessage()).isEqualTo("Gmail send failed: no response ("
                + thrown.getCause().getClass().getSimpleName() + ")");
        assertThat(findAll(postRequestedFor(urlEqualTo(SEND_PATH)))).hasSize(1);
    }

    @Test
    @Timeout(10)
    void aTimeoutIsTransient(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withStatus(200).withFixedDelay(2000));
        GmailTransport quick = new GmailTransport(wm.getHttpBaseUrl(), stub, Duration.ofMillis(300));

        Throwable thrown = catchThrowable(() -> quick.send(mail()));

        assertThat(thrown).isExactlyInstanceOf(TransientMailException.class)
                .hasCauseInstanceOf(HttpTimeoutException.class)
                .hasMessage("Gmail send failed: no response (HttpTimeoutException)");
    }
}
