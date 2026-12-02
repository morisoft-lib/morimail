package de.morisoft.morimail.ses;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import de.morisoft.morimail.Mail;
import de.morisoft.morimail.MailAccount;
import de.morisoft.morimail.Mailer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Builds ses accounts through {@link MailAccount}, where the option rules of the provider must show. */
@WireMockTest
class SesAccountTest {

    private static final String KEY_ID = "AKIAIOSFODNN7EXAMPLE";
    private static final String SECRET = "test-secret";

    private static MailAccount.Builder account() {
        return MailAccount.builder("ses-main").transport("ses")
                .option("region", "eu-central-1")
                .option("accessKeyId", KEY_ID)
                .option("secretAccessKey", SECRET);
    }

    private static MailAccount.Builder accountWithout(String key) {
        MailAccount.Builder builder = MailAccount.builder("ses-main").transport("ses");
        if (!key.equals("region")) {
            builder.option("region", "eu-central-1");
        }
        if (!key.equals("accessKeyId")) {
            builder.option("accessKeyId", KEY_ID);
        }
        if (!key.equals("secretAccessKey")) {
            builder.option("secretAccessKey", SECRET);
        }
        return builder;
    }

    /** The build fails with this exact message, and the message does not hold the value. */
    private static void assertRejected(MailAccount.Builder builder, String message, String value) {
        assertThatThrownBy(builder::build)
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage(message)
                .satisfies(e -> {
                    if (!value.isEmpty()) {
                        assertThat(e.getMessage()).doesNotContain(value);
                    }
                });
    }

    /** As {@link #assertRejected}, and the message holds no run of four characters of the value either. */
    private static void assertRejectedWithoutAnyPart(MailAccount.Builder builder, String message, String value) {
        assertRejected(builder, message, value);
        assertThatThrownBy(builder::build).satisfies(e -> {
            for (int i = 0; i + 4 <= value.length(); i++) {
                assertThat(e.getMessage()).doesNotContain(value.substring(i, i + 4));
            }
        });
    }

    @Test
    void sesAccountBuildsWithoutTokenProvider() {
        MailAccount built = account().build();

        assertThat(built.transport()).isInstanceOf(SesTransport.class);
        assertThat(((SesTransport) built.transport()).endpoint())
                .hasToString("https://email.eu-central-1.amazonaws.com/v2/email/outbound-emails");
    }

    @Test
    void sendsThroughMailerWithTheBuiltInSesTransport(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlEqualTo(SesTransport.SEND_PATH)).willReturn(aResponse().withStatus(200)
                .withBody("{\"MessageId\":\"0000000000000000-00000000-0000-0000-0000-000000000000-000000\"}")));
        MailAccount built = account().option("baseUrl", wm.getHttpBaseUrl()).build();

        Mailer.of(built).send(Mail.using("ses-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Plain").build());

        var requests = findAll(postRequestedFor(urlEqualTo(SesTransport.SEND_PATH)));
        assertThat(requests).hasSize(1);
        assertThat(requests.get(0).getHeader("Authorization")).startsWith("AWS4-HMAC-SHA256 Credential=" + KEY_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"region", "accessKeyId", "secretAccessKey"})
    void missingRequiredOptionIsNamed(String key) {
        assertRejected(accountWithout(key), "the ses transport needs option " + key, "");
    }

    @Test
    void noOptionsAtAllNamesRegion() {
        assertRejected(MailAccount.builder("ses-main").transport("ses"), "the ses transport needs option region", "");
    }

    @Test
    void unknownOptionListsTheKnownOptions() {
        assertRejected(account().option("regoin", "eu-central-1"),
                "unknown option 'regoin' for the ses transport; known options: region, accessKeyId,"
                        + " secretAccessKey, sessionToken, baseUrl", "");
    }

    @ParameterizedTest
    @ValueSource(strings = {"EU-CENTRAL-1", "eu-central", "x.example.org/", ""})
    void malformedRegionIsRejectedWithoutItsValue(String region) {
        MailAccount.Builder builder = MailAccount.builder("ses-main").transport("ses")
                .option("region", region)
                .option("accessKeyId", KEY_ID)
                .option("secretAccessKey", SECRET);

        // The fixed text itself names eu-central-1, so a value that is part of it cannot be told apart.
        String message = "option region must be a region name such as eu-central-1";
        assertRejected(builder, message, message.contains(region) ? "" : region);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "AKIA EXAMPLE", "AKIA\tEXAMPLE", "AKIAÉXAMPLE"})
    void accessKeyIdMustBePrintableAscii(String value) {
        assertRejectedWithoutAnyPart(account().option("accessKeyId", value),
                "option accessKeyId must be a non-blank printable ASCII text", value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "test-secret\n", "test-secret ", "test\tsecret", "test-sécret"})
    void secretAccessKeyMustBePrintableAscii(String value) {
        assertRejected(account().option("secretAccessKey", value),
                "option secretAccessKey must be a non-blank printable ASCII text", value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc def", "abc\ndef"})
    void sessionTokenMustBePrintableAscii(String value) {
        assertRejectedWithoutAnyPart(account().option("sessionToken", value),
                "option sessionToken must be printable ASCII text without spaces", value);
    }

    @Test
    void blankSessionTokenIsAbsent() {
        assertThatCode(() -> account().option("sessionToken", "   ").build()).doesNotThrowAnyException();
    }

    @Test
    void nonStringValueIsRejectedByKey() {
        assertRejected(account().option("region", 1), "option region must be a region name such as eu-central-1", "");
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://email-fips.us-east-1.api.aws", "http://localhost:1", "http://127.0.0.1:1",
        "https://example.org:65535", "https://example.org:443/prefix"})
    void baseUrlAcceptsHttpsAndLoopback(String url) {
        assertThatCode(() -> account().option("baseUrl", url).build()).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://example.org", "ftp://example.org", "not a url"})
    void baseUrlMustBeHttpsOrLoopback(String url) {
        assertRejected(account().option("baseUrl", url),
                "option baseUrl must be an absolute https URL (http only for localhost)", url);
    }

    /** A query, a fragment or user info would make the signed path differ from the path on the wire. */
    @ParameterizedTest
    @ValueSource(strings = {"https://example.org?x=1", "https://example.org#a", "https://user:pw@example.org"})
    void baseUrlMustHaveNoQueryFragmentOrUserInfo(String url) {
        assertRejected(account().option("baseUrl", url),
                "option baseUrl must be an absolute https URL (http only for localhost)", url);
    }

    /** The JDK client accepts such a port at parse time and throws an unchecked exception on send. */
    @ParameterizedTest
    @ValueSource(strings = {"https://example.org:99999", "https://example.org:65536", "https://example.org:0"})
    void baseUrlPortMustBeInRange(String url) {
        assertRejected(account().option("baseUrl", url),
                "option baseUrl must be an absolute https URL (http only for localhost)", url);
    }

    /**
     * A path character that an encoding changes, or an empty or dot segment that a server normalizes
     * away, would make the signed path differ from the evaluated one.
     */
    @ParameterizedTest
    @ValueSource(strings = {"https://example.org/a%20b", "https://example.org:443/a%2Fb", "https://example.org/a+b",
        "https://example.org/a:b", "https://example.org/ä", "https://example.org/a/../b", "https://example.org/./a",
        "https://example.org/a//b", "https://example.org/a/.."})
    void baseUrlPathMustBePlain(String url) {
        assertRejected(account().option("baseUrl", url),
                "option baseUrl must be an absolute https URL (http only for localhost)", url);
    }

    @Test
    void baseUrlMustBeAString() {
        assertRejected(account().option("baseUrl", 8080),
                "option baseUrl must be an absolute https URL (http only for localhost)", "");
    }

    @Test
    void tokenProviderIsRejected() {
        assertRejected(account().auth(scope -> "t"), "the ses transport takes no TokenProvider (auth)", "");
    }

    @Test
    void transportToStringHoldsNoCredential() {
        String text = account().option("sessionToken", "test-session-token+/=").build().transport().toString();

        assertThat(text).doesNotContain(KEY_ID).doesNotContain(SECRET).doesNotContain("test-session-token");
    }
}
