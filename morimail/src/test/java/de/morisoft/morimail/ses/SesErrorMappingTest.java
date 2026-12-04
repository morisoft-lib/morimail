package de.morisoft.morimail.ses;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.Mail;
import de.morisoft.morimail.MailAccount;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.Mailer;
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

/** The SES error table: the type decides first, the status class only when no known type is there. */
@WireMockTest
class SesErrorMappingTest {

    private static final String KEY_ID = "AKIAIOSFODNN7EXAMPLE";
    private static final String SECRET = "test-secret";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String ZERO_ID = "00000000-0000-0000-0000-000000000000";

    private static MailTransport transport(WireMockRuntimeInfo wm) {
        return new SesTransportProvider().create(Map.of("region", "eu-central-1", "accessKeyId", KEY_ID,
                "secretAccessKey", SECRET, "baseUrl", wm.getHttpBaseUrl()), null);
    }

    private static MailMessage mail() throws InvalidMailException {
        return Mail.using("ses-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Plain").build().message();
    }

    private static void stubAnswer(ResponseDefinitionBuilder answer) {
        stubFor(post(urlEqualTo(SesTransport.SEND_PATH)).willReturn(answer));
    }

    private static ResponseDefinitionBuilder typed(int status, String type) {
        return aResponse().withStatus(status).withHeader("x-amzn-ErrorType", type).withBody("{}");
    }

    private static ResponseDefinitionBuilder untyped(int status) {
        return aResponse().withStatus(status).withBody("{}");
    }

    private static Throwable sendFailure(WireMockRuntimeInfo wm) {
        return catchThrowable(() -> transport(wm).send(mail()));
    }

    private static void assertOnePost() {
        assertThat(findAll(postRequestedFor(urlEqualTo(SesTransport.SEND_PATH)))).hasSize(1);
    }

    private static String message(int status, String code) {
        return "SES SendEmail failed: HTTP " + status + ", code " + code + ", request-id -";
    }

    @Test
    void throttlingThroughMailerIsTransientWithRetryAfter(WireMockRuntimeInfo wm) throws Exception {
        stubAnswer(typed(400, "ThrottlingException").withHeader("x-amzn-RequestId", ZERO_ID)
                .withHeader("Retry-After", "7"));
        MailAccount account = MailAccount.builder("ses-main").transport("ses")
                .option("region", "eu-central-1")
                .option("accessKeyId", KEY_ID)
                .option("secretAccessKey", SECRET)
                .option("baseUrl", wm.getHttpBaseUrl())
                .build();

        Throwable thrown = catchThrowable(() -> Mailer.of(account).send(Mail.using("ses-main")
                .from("newsletter@example.com").to("anna@example.org").subject("Hello").text("Plain").build()));

        assertThat(thrown).isExactlyInstanceOf(TransientMailException.class)
                .hasMessage("SES SendEmail failed: HTTP 400, code ThrottlingException, request-id " + ZERO_ID);
        assertThat(((TransientMailException) thrown).retryAfter()).contains(Duration.ofSeconds(7));
        assertOnePost();
    }

    static Stream<Arguments> errorTypeRows() {
        Class<?> transientType = TransientMailException.class;
        Class<?> auth = AuthRequiredException.class;
        Class<?> sender = SenderRejectedException.class;
        Class<?> permanent = PermanentMailException.class;
        return Stream.of(
                Arguments.of("ThrottlingException", 400, transientType),
                Arguments.of("TooManyRequestsException", 429, transientType),
                Arguments.of("LimitExceededException", 400, transientType),
                Arguments.of("RequestTimeoutException", 408, transientType),
                Arguments.of("RequestAbortedException", 400, transientType),
                Arguments.of("InternalFailure", 500, transientType),
                Arguments.of("ServiceUnavailable", 503, transientType),
                Arguments.of("UnrecognizedClientException", 403, auth),
                Arguments.of("InvalidSignatureException", 403, auth),
                Arguments.of("SignatureDoesNotMatch", 400, auth),
                Arguments.of("IncompleteSignature", 403, auth),
                Arguments.of("IncompleteSignatureException", 403, auth),
                Arguments.of("ExpiredTokenException", 403, auth),
                Arguments.of("NotAuthorized", 401, auth),
                Arguments.of("OptInRequired", 403, auth),
                Arguments.of("SendingPausedException", 400, auth),
                Arguments.of("AccountSuspendedException", 400, auth),
                Arguments.of("AccessDeniedException", 403, sender),
                Arguments.of("MailFromDomainNotVerifiedException", 400, sender),
                Arguments.of("MessageRejected", 400, permanent),
                Arguments.of("BadRequestException", 400, permanent),
                Arguments.of("NotFoundException", 404, permanent),
                Arguments.of("ValidationError", 400, permanent),
                Arguments.of("RequestEntityTooLargeException", 413, permanent),
                Arguments.of("MalformedHttpRequestException", 400, permanent),
                Arguments.of("UnknownOperationException", 404, permanent));
    }

    @ParameterizedTest(name = "{0} ({1})")
    @MethodSource("errorTypeRows")
    void errorTypeRowsMapToTheirCategory(String type, int status, Class<?> expected, WireMockRuntimeInfo wm) {
        stubAnswer(typed(status, type));

        Throwable thrown = sendFailure(wm);

        assertThat(thrown).isExactlyInstanceOf(expected).hasMessage(message(status, type));
        assertOnePost();
    }

    static Stream<Arguments> statusRows() {
        Class<?> transientType = TransientMailException.class;
        Class<?> auth = AuthRequiredException.class;
        Class<?> permanent = PermanentMailException.class;
        return Stream.of(
                Arguments.of(400, permanent), Arguments.of(404, permanent), Arguments.of(413, permanent),
                Arguments.of(401, auth), Arguments.of(403, auth),
                Arguments.of(408, transientType), Arguments.of(429, transientType), Arguments.of(500, transientType),
                Arguments.of(502, transientType), Arguments.of(503, transientType), Arguments.of(504, transientType));
    }

    @ParameterizedTest(name = "HTTP {0}")
    @MethodSource("statusRows")
    void statusFallbackWithoutType(int status, Class<?> expected, WireMockRuntimeInfo wm) {
        stubAnswer(untyped(status));

        Throwable thrown = sendFailure(wm);

        assertThat(thrown).isExactlyInstanceOf(expected).hasMessage(message(status, "-"));
        assertOnePost();
    }

    @Test
    void unknownTypeFallsBackToStatus(WireMockRuntimeInfo wm) {
        stubAnswer(typed(400, "SomethingNewException"));
        Throwable permanent = sendFailure(wm);
        stubAnswer(typed(503, "SomethingNewException"));
        Throwable transientFailure = sendFailure(wm);
        stubAnswer(typed(403, "SomethingNewException"));
        Throwable authRequired = sendFailure(wm);

        assertThat(permanent).isExactlyInstanceOf(PermanentMailException.class)
                .hasMessage(message(400, "SomethingNewException"));
        assertThat(transientFailure).isExactlyInstanceOf(TransientMailException.class)
                .hasMessage(message(503, "SomethingNewException"));
        assertThat(authRequired).isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage(message(403, "SomethingNewException"));
    }

    @Test
    void typeIsReadFromHeaderThenTypeFieldThenCode(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withStatus(400).withHeader("x-amzn-ErrorType", "ThrottlingException")
                .withBody("{\"__type\":\"MessageRejected\"}"));
        Throwable header = sendFailure(wm);

        stubAnswer(aResponse().withStatus(403)
                .withBody("{\"__type\":\"com.amazon.coral.service#AccessDeniedException\"}"));
        Throwable typeField = sendFailure(wm);

        stubAnswer(aResponse().withStatus(400).withBody("{\"code\":\"MessageRejected\"}"));
        Throwable codeField = sendFailure(wm);

        stubAnswer(aResponse().withStatus(400).withBody("{\"__type\":\"\",\"code\":\"MessageRejected\"}"));
        Throwable blankTypeField = sendFailure(wm);

        assertThat(header).isExactlyInstanceOf(TransientMailException.class)
                .hasMessage(message(400, "ThrottlingException"));
        assertThat(typeField).isExactlyInstanceOf(SenderRejectedException.class)
                .hasMessage(message(403, "AccessDeniedException"));
        assertThat(codeField).isExactlyInstanceOf(PermanentMailException.class)
                .hasMessage(message(400, "MessageRejected"));
        assertThat(blankTypeField).isExactlyInstanceOf(PermanentMailException.class)
                .hasMessage(message(400, "MessageRejected"));
    }

    @Test
    void retryAfterIsReadAsSeconds(WireMockRuntimeInfo wm) {
        stubAnswer(typed(400, "ThrottlingException").withHeader("Retry-After", "7"));
        assertThat(((TransientMailException) sendFailure(wm)).retryAfter()).contains(Duration.ofSeconds(7));

        stubAnswer(typed(400, "ThrottlingException"));
        assertThat(((TransientMailException) sendFailure(wm)).retryAfter()).isEmpty();

        stubAnswer(typed(400, "ThrottlingException").withHeader("Retry-After", "Wed, 21 Oct 2015 07:28:00 GMT"));
        assertThat(((TransientMailException) sendFailure(wm)).retryAfter()).isEmpty();

        stubAnswer(typed(400, "ThrottlingException").withHeader("Retry-After", "-1"));
        assertThat(((TransientMailException) sendFailure(wm)).retryAfter()).isEmpty();

        stubAnswer(untyped(503).withHeader("Retry-After", "12"));
        assertThat(((TransientMailException) sendFailure(wm)).retryAfter()).contains(Duration.ofSeconds(12));
    }

    @Test
    void headerTypeIsSanitised(WireMockRuntimeInfo wm) {
        stubAnswer(typed(400, "ThrottlingException:http://internal.example.com/coral/com.amazon.coral.validate/"));
        Throwable colon = sendFailure(wm);

        stubAnswer(typed(400, "aws.protocoltests.restjson#MessageRejected"));
        Throwable hash = sendFailure(wm);

        assertThat(colon).isExactlyInstanceOf(TransientMailException.class)
                .hasMessage(message(400, "ThrottlingException"));
        assertThat(hash).isExactlyInstanceOf(PermanentMailException.class)
                .hasMessage(message(400, "MessageRejected"));
    }

    @Test
    void unusableTypeOrRequestIdShowsDash(WireMockRuntimeInfo wm) {
        stubAnswer(typed(400, "anna@example.org POST /v2"));
        Throwable badType = sendFailure(wm);

        stubAnswer(typed(400, "MessageRejected").withHeader("x-amzn-RequestId", "two words"));
        Throwable spaceInId = sendFailure(wm);

        stubAnswer(typed(400, "MessageRejected").withHeader("x-amzn-RequestId", "a".repeat(65)));
        Throwable longId = sendFailure(wm);

        assertThat(badType).isExactlyInstanceOf(PermanentMailException.class).hasMessage(message(400, "-"));
        assertThat(spaceInId).hasMessage(message(400, "MessageRejected"));
        assertThat(longId).hasMessage(message(400, "MessageRejected"));
    }

    @Test
    void nonJsonBodiesFallBackToStatus(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withStatus(403));
        Throwable empty = sendFailure(wm);

        stubAnswer(aResponse().withStatus(502).withBody("<html><body>Bad Gateway</body></html>"));
        Throwable html = sendFailure(wm);

        stubAnswer(aResponse().withStatus(400).withBody("{"));
        Throwable broken = sendFailure(wm);

        assertThat(empty).isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage("SES SendEmail failed: HTTP 403, code -, request-id -");
        assertThat(html).isExactlyInstanceOf(TransientMailException.class).hasMessage(message(502, "-"));
        assertThat(broken).isExactlyInstanceOf(PermanentMailException.class).hasMessage(message(400, "-"));
    }

    @Test
    void hygieneStubLeavesNoAddressArnOrCanonicalRequest(WireMockRuntimeInfo wm) throws Exception {
        String freeText = "Email address is not verified. The following identities failed the check in region "
                + "EU-CENTRAL-1: anna@example.org, arn:aws:ses:eu-central-1:123456789012:identity/example.com, "
                + "POST\n/v2/email/outbound-emails\ncontent-type:application/json "
                + "AWS4-HMAC-SHA256 Credential=" + KEY_ID + "/20260101/eu-central-1/ses/aws4_request " + SECRET;
        String body = MAPPER.writeValueAsString(Map.of("__type", "MessageRejected", "message", freeText));
        stubAnswer(aResponse().withStatus(400).withHeader("x-amzn-ErrorType", "MessageRejected")
                .withHeader("x-amzn-RequestId", "anna@example.org").withBody(body));

        Throwable thrown = sendFailure(wm);

        assertThat(thrown).isExactlyInstanceOf(PermanentMailException.class)
                .hasMessage("SES SendEmail failed: HTTP 400, code MessageRejected, request-id -");
        assertThat(thrown.getMessage()).doesNotContain("@", "arn:", "123456789012", "outbound-emails", KEY_ID,
                SECRET);
    }

    @Test
    void droppedConnectionIsTransient(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

        Throwable thrown = sendFailure(wm);

        assertThat(thrown).isExactlyInstanceOf(TransientMailException.class).hasCauseInstanceOf(IOException.class);
        assertThat(thrown.getMessage()).isEqualTo("SES SendEmail failed: no response ("
                + thrown.getCause().getClass().getSimpleName() + ")");
        assertOnePost();
    }

    @Test
    @Timeout(10)
    void timeoutIsTransient(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withStatus(202).withFixedDelay(2000));
        SesTransport quick = new SesTransport(wm.getHttpBaseUrl(), "eu-central-1", KEY_ID, SECRET, null,
                Duration.ofMillis(500));

        Throwable thrown = catchThrowable(() -> quick.send(mail()));

        assertThat(thrown).isExactlyInstanceOf(TransientMailException.class)
                .hasCauseInstanceOf(HttpTimeoutException.class)
                .hasMessage("SES SendEmail failed: no response (HttpTimeoutException)");
        assertOnePost();
    }

    @Test
    void redirectIsNotFollowed(WireMockRuntimeInfo wm) {
        stubAnswer(aResponse().withStatus(301).withHeader("Location", wm.getHttpBaseUrl() + "/elsewhere"));

        Throwable thrown = sendFailure(wm);

        assertThat(thrown).isExactlyInstanceOf(PermanentMailException.class).hasMessage(message(301, "-"));
        assertOnePost();
        assertThat(findAll(getRequestedFor(urlEqualTo("/elsewhere")))).isEmpty();
        assertThat(findAll(postRequestedFor(urlEqualTo("/elsewhere")))).isEmpty();
    }
}
