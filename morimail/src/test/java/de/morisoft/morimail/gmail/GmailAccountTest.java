package de.morisoft.morimail.gmail;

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

/** Builds gmail accounts through {@link MailAccount}, where the option rules of the provider must show. */
@WireMockTest
class GmailAccountTest {

    private static final String BASE_URL_PROBLEM = "option baseUrl must be an absolute https URL"
            + " (http only for localhost) without query, fragment or user info";

    private static MailAccount.Builder account() {
        return MailAccount.builder("gmail-main").transport("gmail").auth(new StubTokenProvider("t1", "t2"));
    }

    @Test
    void accountBuildsWithoutOptionsAndWithBaseUrl() {
        assertThat(account().build().transport()).isInstanceOf(GmailTransport.class);
        assertThat(account().option("baseUrl", "https://mail.example.com").build().transport())
                .isInstanceOf(GmailTransport.class);
    }

    @Test
    void theTransportNeedsATokenProvider() {
        MailAccount.Builder builder = MailAccount.builder("gmail-main").transport("gmail");

        assertThatThrownBy(builder::build)
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("the gmail transport needs a TokenProvider (auth)");
    }

    @Test
    void anUnknownOptionIsNamedWithTheKnownOnes() {
        MailAccount.Builder builder = account().option("region", "eu-central-1");

        assertThatThrownBy(builder::build)
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("unknown option 'region' for the gmail transport; known options: baseUrl")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("eu-central-1"));
    }

    @Test
    void thereIsNoUserIdOption() {
        MailAccount.Builder builder = account().option("userId", "someone@example.org");

        assertThatThrownBy(builder::build)
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("unknown option 'userId' for the gmail transport; known options: baseUrl");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ftp://mail.example.com",
        "http://mail.example.com",
        "https://mail.example.com/x?a=1",
        "https://mail.example.com/#f",
        "https://user@example.com",
        "https://mail.example.com:70000",
        "https://mail.example.com:0",
        "relative/path",
        "https:///nohost",
        "https://bad host.example.com"})
    void aBadBaseUrlIsRefusedWithoutItsValue(String value) {
        MailAccount.Builder builder = account().option("baseUrl", value);

        assertThatThrownBy(builder::build)
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage(BASE_URL_PROBLEM);
    }

    @Test
    void aBaseUrlThatIsNotATextIsRefused() {
        MailAccount.Builder builder = account().option("baseUrl", 1);

        assertThatThrownBy(builder::build)
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage(BASE_URL_PROBLEM);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://mail.example.com",
        "http://localhost:8080",
        "http://127.0.0.1:8080",
        "http://[::1]:8080"})
    void aGoodBaseUrlIsAccepted(String value) {
        assertThatCode(() -> account().option("baseUrl", value).build()).doesNotThrowAnyException();
    }

    @Test
    void oneTrailingSlashIsDropped(WireMockRuntimeInfo wm) throws Exception {
        String sendPath = "/upload/gmail/v1/users/me/messages/send?uploadType=media";
        stubFor(post(urlEqualTo(sendPath)).willReturn(aResponse().withStatus(200).withBody("{}")));
        MailAccount account = account().option("baseUrl", wm.getHttpBaseUrl() + "/").build();

        Mailer.of(account).send(Mail.using("gmail-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Hi").build());

        assertThat(findAll(postRequestedFor(urlEqualTo(sendPath)))).hasSize(1);
    }
}
