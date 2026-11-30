package de.morisoft.morimail.ses;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Known-answer tests for {@link SigV4}.
 *
 * <p>Sources: the AWS Signature V4 test suite, cases get-vanilla, post-x-www-form-urlencoded and
 * post-sts-token/post-sts-header-before, read from the botocore copy under the Apache-2.0 licence;
 * and two SES-shaped vectors computed for this repository and reproduced with
 * {@code curl --aws-sigv4} (10-RESEARCH.md of phase 10). The suite key id, secret and session
 * token are AWS's published test data; the SES-shaped vectors use AWS's documented example secret
 * and a made-up token that contains EXAMPLE. No other test may use these values (ROADMAP Phase
 * Gates, owner-granted exception).
 */
class SigV4Test {

    private static final String SUITE_KEY_ID = "AKIDEXAMPLE";
    private static final String SUITE_SECRET = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
    private static final String SUITE_TOKEN = "AQoDYXdzEPT//////////wEXAMPLEtc764bNrC9SAPBSM22wDOk4x4HIZ8j4FZTwdQWLWsKWHGBuFqwAeMicRXmxfpSPfIeoIYRqTflfKD8YUuwthAx7mSEI/qkPpKPi/kMcGdQrmGdeehM4IC1NtBmUpp2wUE8phUZampKsburEDy0KPkyQDYwT7WZ0wq5VSXDvp75YU9HFvlRd8Tx6q6fE8YQcHNVXAkiY9q6d+xo0rKwT38xVqr7ZD0u0iPPkUL64lIZbqBAz+scqKmlzm8FDrypNC9Yjc8fPOLn9FX9KSYvKTr4rvx3iSIlTJabIQwj2ICCR/oLxBA==";
    private static final Instant SUITE_TIME = Instant.parse("2015-08-30T12:36:00Z");

    private static final String SES_SECRET = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY";
    private static final String SES_TOKEN = "IQoJb3JpZ2luX2VjEXAMPLEtoken+/=";
    private static final byte[] SES_BODY =
            "{\"Content\":{\"Simple\":{\"Subject\":{\"Data\":\"Hi\"}}}}".getBytes(StandardCharsets.UTF_8);
    private static final Instant SES_TIME = Instant.parse("2026-01-01T00:00:00Z");
    private static final String SES_PATH = "/v2/email/outbound-emails";
    private static final String SES_HOST = "email.eu-central-1.amazonaws.com";

    private static final String SES_NO_TOKEN_AUTHORIZATION =
            "AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20260101/eu-central-1/ses/aws4_request,"
                    + " SignedHeaders=content-type;host;x-amz-date,"
                    + " Signature=975374eabe2130893463a439adee6dd8eae567c5bdbfd1fb809782dbcbbc8488";

    private static Map<String, String> signSes(String token) {
        return SigV4.sign("POST", SES_PATH, SES_HOST, "application/json", SES_BODY, SUITE_KEY_ID, SES_SECRET,
                token, "eu-central-1", "ses", SES_TIME);
    }

    @Test
    void getVanillaMatchesTheAwsSuite() {
        Map<String, String> headers = SigV4.sign("GET", "/", "example.amazonaws.com", null, new byte[0],
                SUITE_KEY_ID, SUITE_SECRET, null, "us-east-1", "service", SUITE_TIME);

        assertThat(headers.keySet()).containsExactly("x-amz-date", "authorization");
        assertThat(headers.get("x-amz-date")).isEqualTo("20150830T123600Z");
        assertThat(headers.get("authorization")).isEqualTo(
                "AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20150830/us-east-1/service/aws4_request,"
                        + " SignedHeaders=host;x-amz-date,"
                        + " Signature=5fa00fa31553b73ebf1942676e86291e8372ff2a2260956d9b8aae1d763fbf31");
    }

    @Test
    void postFormUrlencodedMatchesTheAwsSuite() {
        Map<String, String> headers = SigV4.sign("POST", "/", "example.amazonaws.com",
                "application/x-www-form-urlencoded", "Param1=value1".getBytes(StandardCharsets.US_ASCII),
                SUITE_KEY_ID, SUITE_SECRET, null, "us-east-1", "service", SUITE_TIME);

        assertThat(headers.get("authorization")).isEqualTo(
                "AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20150830/us-east-1/service/aws4_request,"
                        + " SignedHeaders=content-type;host;x-amz-date,"
                        + " Signature=ff11897932ad3f4e8b18135d722051e5ac45fc38421b1da7b9d196a0fe09473a");
    }

    @Test
    void postStsHeaderBeforeMatchesTheAwsSuite() {
        Map<String, String> headers = SigV4.sign("POST", "/", "example.amazonaws.com", null, new byte[0],
                SUITE_KEY_ID, SUITE_SECRET, SUITE_TOKEN, "us-east-1", "service", SUITE_TIME);

        assertThat(headers.get("x-amz-security-token")).isEqualTo(SUITE_TOKEN);
        assertThat(headers.get("authorization")).isEqualTo(
                "AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20150830/us-east-1/service/aws4_request,"
                        + " SignedHeaders=host;x-amz-date;x-amz-security-token,"
                        + " Signature=85d96828115b5dc0cfc3bd16ad9e210dd772bbebba041836c64533a82be05ead");
    }

    @Test
    void sesShapedRequestWithoutToken() {
        Map<String, String> headers = signSes(null);

        assertThat(headers.keySet()).containsExactly("x-amz-date", "authorization");
        assertThat(headers.get("x-amz-date")).isEqualTo("20260101T000000Z");
        assertThat(headers.get("authorization")).isEqualTo(SES_NO_TOKEN_AUTHORIZATION);
    }

    @Test
    void sesShapedRequestWithToken() {
        Map<String, String> headers = signSes(SES_TOKEN);

        assertThat(headers.keySet()).containsExactly("x-amz-date", "authorization", "x-amz-security-token");
        assertThat(headers.get("x-amz-security-token")).isEqualTo(SES_TOKEN);
        assertThat(headers.get("authorization")).isEqualTo(
                "AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20260101/eu-central-1/ses/aws4_request,"
                        + " SignedHeaders=content-type;host;x-amz-date;x-amz-security-token,"
                        + " Signature=82f0e719c6e3974247f86b8e35b04a86113574a59c9bc667977dfd3c2606257b");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void blankOrMissingTokenAddsNoHeader(String token) {
        Map<String, String> headers = signSes(token);

        assertThat(List.copyOf(headers.keySet())).containsExactly("x-amz-date", "authorization");
        assertThat(headers.get("authorization")).isEqualTo(SES_NO_TOKEN_AUTHORIZATION);
    }
}
