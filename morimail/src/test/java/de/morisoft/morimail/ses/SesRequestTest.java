package de.morisoft.morimail.ses;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import de.morisoft.morimail.Mail;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import java.net.URI;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@WireMockTest
class SesRequestTest {

    private static final String KEY_ID = "AKIAIOSFODNN7EXAMPLE";
    private static final String SECRET = "test-secret";
    private static final String TOKEN = "test-session-token+/=";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private static MailTransport transport(WireMockRuntimeInfo wm, String sessionToken) {
        Map<String, Object> options = new HashMap<>();
        options.put("region", "eu-central-1");
        options.put("accessKeyId", KEY_ID);
        options.put("secretAccessKey", SECRET);
        options.put("baseUrl", wm.getHttpBaseUrl());
        if (sessionToken != null) {
            options.put("sessionToken", sessionToken);
        }
        return new SesTransportProvider().create(options, null);
    }

    private static MailMessage textMail() throws Exception {
        return Mail.using("ses").from("newsletter@example.com").to("anna@example.org").subject("Hello")
                .text("Plain").build().message();
    }

    private static LoggedRequest sendOne(WireMockRuntimeInfo wm, String sessionToken) throws Exception {
        stubFor(post(urlEqualTo(SesTransport.SEND_PATH)).willReturn(aResponse().withStatus(200).withBody(
                "{\"MessageId\":\"0000000000000000-00000000-0000-0000-0000-000000000000-000000\"}")));
        transport(wm, sessionToken).send(textMail());
        var requests = findAll(postRequestedFor(urlEqualTo(SesTransport.SEND_PATH)));
        assertThat(requests).hasSize(1);
        return requests.get(0);
    }

    /** The Authorization value the signer gives for what actually arrived. */
    private static String recomputed(LoggedRequest request, String sessionToken) {
        Instant time = AMZ_DATE.parse(request.getHeader("X-Amz-Date"), Instant::from);
        return SigV4.sign("POST", SesTransport.SEND_PATH, request.getHeader("Host"), "application/json",
                request.getBody(), KEY_ID, SECRET, sessionToken, "eu-central-1", "ses", time).get("authorization");
    }

    @Test
    void plainTextMailIsOneSignedSendEmailPost(WireMockRuntimeInfo wm) throws Exception {
        LoggedRequest request = sendOne(wm, null);

        assertThat(request.getHeader("Content-Type")).isEqualTo("application/json");
        ObjectNode expected = MAPPER.createObjectNode();
        expected.put("FromEmailAddress", "newsletter@example.com");
        expected.putObject("Destination").putArray("ToAddresses").add("anna@example.org");
        ObjectNode simple = expected.putObject("Content").putObject("Simple");
        simple.putObject("Subject").put("Data", "Hello").put("Charset", "UTF-8");
        simple.putObject("Body").putObject("Text").put("Data", "Plain").put("Charset", "UTF-8");
        JsonNode body = MAPPER.readTree(request.getBody());
        assertThat(body).isEqualTo(expected);
        assertThat(request.getHeader("Host")).isEqualTo("localhost:" + wm.getHttpPort());
        assertThat(request.containsHeader("X-Amz-Security-Token")).isFalse();
        String authorization = request.getHeader("Authorization");
        assertThat(authorization).startsWith("AWS4-HMAC-SHA256 Credential=" + KEY_ID + "/");
        assertThat(authorization).contains("/eu-central-1/ses/aws4_request, SignedHeaders=content-type;host;x-amz-date,");
        assertThat(authorization).isEqualTo(recomputed(request, null));
    }

    @Test
    void sessionTokenIsSentAndSigned(WireMockRuntimeInfo wm) throws Exception {
        LoggedRequest request = sendOne(wm, TOKEN);

        assertThat(request.getHeader("X-Amz-Security-Token")).isEqualTo(TOKEN);
        assertThat(request.getHeader("Authorization")).contains(";x-amz-security-token,");
        assertThat(request.getHeader("Authorization")).isEqualTo(recomputed(request, TOKEN));
    }

    @Test
    void blankSessionTokenSendsNoTokenHeader(WireMockRuntimeInfo wm) throws Exception {
        LoggedRequest request = sendOne(wm, "   ");

        assertThat(request.containsHeader("X-Amz-Security-Token")).isFalse();
        assertThat(request.getHeader("Authorization")).doesNotContain("x-amz-security-token");
        assertThat(request.getHeader("Authorization")).isEqualTo(recomputed(request, null));
    }

    @ParameterizedTest
    @CsvSource({
        "https://email.eu-central-1.amazonaws.com:443, https://email.eu-central-1.amazonaws.com/v2/email/outbound-emails, email.eu-central-1.amazonaws.com",
        "http://localhost:80/, http://localhost/v2/email/outbound-emails, localhost",
        "http://localhost:8080, http://localhost:8080/v2/email/outbound-emails, localhost:8080",
        "https://example.org:8443/prefix, https://example.org:8443/prefix/v2/email/outbound-emails, example.org:8443"
    })
    void endpointDropsTheDefaultPortAndKeepsOthers(String baseUrl, String endpoint, String host) {
        URI uri = SesTransport.endpointOf(baseUrl);

        assertThat(uri).hasToString(endpoint);
        assertThat(SesTransport.hostOf(uri)).isEqualTo(host);
    }
}
