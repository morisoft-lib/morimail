package de.morisoft.morimail.gmail;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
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
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.Mail;
import de.morisoft.morimail.MailAccount;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.Mailer;
import de.morisoft.morimail.TokenProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What leaves the process: the request shape, read back through the independent test reader. */
@WireMockTest
class GmailRequestTest {

    private static final String SEND_PATH = "/upload/gmail/v1/users/me/messages/send?uploadType=media";

    @TempDir
    Path dir;

    private final StubTokenProvider stub = new StubTokenProvider("t1", "t2");

    private Mailer mailer(WireMockRuntimeInfo wm, TokenProvider auth) {
        return Mailer.of(MailAccount.builder("gmail-main").transport("gmail").auth(auth)
                .option("baseUrl", wm.getHttpBaseUrl()).build());
    }

    private static List<LoggedRequest> uploads() {
        return findAll(postRequestedFor(urlEqualTo(SEND_PATH)));
    }

    private static Mail.Builder base() {
        return Mail.using("gmail-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Hi");
    }

    @Test
    void aRichMailArrivesAsOneUploadThatTheReaderParses(WireMockRuntimeInfo wm) throws IOException, MailException {
        stubFor(post(urlEqualTo(SEND_PATH))
                .withHeader("Content-Type", equalTo("message/rfc822"))
                .withHeader("Authorization", equalTo("Bearer t1"))
                .willReturn(aResponse().withStatus(200).withBody("{\"id\":\"x\"}")));
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
        byte[] pdf = new byte[5000];
        for (int i = 0; i < pdf.length; i++) {
            pdf[i] = (byte) (i * 31);
        }
        Path logo = dir.resolve("logo.png");
        Path agenda = dir.resolve("agenda.pdf");
        Files.write(logo, png);
        Files.write(agenda, pdf);
        Mail mail = Mail.using("gmail-main")
                .from(MailAddress.of("newsletter@example.com", "Jürgen Newsletter"))
                .to("anna@example.org")
                .cc("cc@example.org")
                .bcc("bcc@example.org")
                .replyTo("reply@example.org")
                .subject("Grüße aus München")
                .text("Hallo Anna")
                .html("<p>Hallo Anna</p><img src=\"cid:logo\">")
                .inline(logo, "logo")
                .attach(agenda)
                .build();

        mailer(wm, stub).send(mail);

        assertThat(uploads()).hasSize(1);
        assertThat(stub.scopes()).containsOnly("https://www.googleapis.com/auth/gmail.send");
        MimeReader.Part mixed = MimeReader.parse(uploads().get(0).getBody());
        assertThat(mixed.decoded("Subject")).isEqualTo("Grüße aus München");
        assertThat(mixed.decoded("From")).isEqualTo("Jürgen Newsletter <newsletter@example.com>");
        assertThat(mixed.header("To")).isEqualTo("anna@example.org");
        assertThat(mixed.header("Cc")).isEqualTo("cc@example.org");
        assertThat(mixed.header("Bcc")).isEqualTo("bcc@example.org");
        assertThat(mixed.header("Reply-To")).isEqualTo("reply@example.org");
        assertThat(mixed.contentType()).isEqualTo("multipart/mixed");
        assertThat(mixed.children()).hasSize(2);
        MimeReader.Part related = mixed.children().get(0);
        assertThat(related.contentType()).isEqualTo("multipart/related");
        MimeReader.Part alternative = related.children().get(0);
        assertThat(alternative.children()).extracting(MimeReader.Part::contentType)
                .containsExactly("text/plain", "text/html");
        assertThat(alternative.children().get(0).text()).isEqualTo("Hallo Anna");
        assertThat(alternative.children().get(1).text()).isEqualTo("<p>Hallo Anna</p><img src=\"cid:logo\">");
        MimeReader.Part image = related.children().get(1);
        assertThat(image.contentType()).isEqualTo("image/png");
        assertThat(image.header("Content-ID")).isEqualTo("<logo>");
        assertThat(image.body()).isEqualTo(png);
        MimeReader.Part attachment = mixed.children().get(1);
        assertThat(attachment.contentType()).isEqualTo("application/pdf");
        assertThat(attachment.parameters()).containsEntry("filename", "agenda.pdf");
        assertThat(attachment.body()).isEqualTo(pdf);
    }

    @Test
    void a401IsRetriedOnceWithTheSameBytesAndTheFreshToken(WireMockRuntimeInfo wm) throws MailException {
        stubFor(post(urlEqualTo(SEND_PATH)).inScenario("auth").whenScenarioStateIs(Scenario.STARTED)
                .withHeader("Authorization", equalTo("Bearer t1"))
                .willReturn(aResponse().withStatus(401)).willSetStateTo("fresh"));
        stubFor(post(urlEqualTo(SEND_PATH)).inScenario("auth").whenScenarioStateIs("fresh")
                .withHeader("Authorization", equalTo("Bearer t2"))
                .willReturn(aResponse().withStatus(200).withBody("{}")));

        mailer(wm, stub).send(base().build());

        List<LoggedRequest> sent = uploads();
        assertThat(sent).hasSize(2);
        assertThat(sent.get(0).getHeader("Authorization")).isEqualTo("Bearer t1");
        assertThat(sent.get(1).getHeader("Authorization")).isEqualTo("Bearer t2");
        assertThat(sent.get(1).getBody()).isEqualTo(sent.get(0).getBody());
        assertThat(stub.rejectedTokens()).containsExactly("t1");
    }

    @Test
    void aFailingTokenProviderCausesNoUpload(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(SEND_PATH)).willReturn(aResponse().withStatus(200)));
        TokenProvider failing = scope -> {
            throw new AuthRequiredException("sign in again");
        };

        assertThatThrownBy(() -> mailer(wm, failing).send(base().build()))
                .isExactlyInstanceOf(AuthRequiredException.class);
        assertThat(uploads()).isEmpty();
    }

    @Test
    void aTokenThatCannotBeAHeaderValueCausesNoUpload(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(SEND_PATH)).willReturn(aResponse().withStatus(200)));
        TokenProvider crlf = scope -> "abc\r\nX-Evil: 1";

        assertThatThrownBy(() -> mailer(wm, crlf).send(base().build()))
                .isExactlyInstanceOf(AuthRequiredException.class)
                .hasMessage("the token provider returned an access token that is not a valid header value");
        assertThat(uploads()).isEmpty();
    }

    @Test
    void anEmptyTokenCausesNoUpload(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(SEND_PATH)).willReturn(aResponse().withStatus(200)));

        assertThatThrownBy(() -> mailer(wm, scope -> "").send(base().build()))
                .isExactlyInstanceOf(AuthRequiredException.class);
        assertThat(uploads()).isEmpty();
        assertThatCode(() -> mailer(wm, stub).send(base().build())).doesNotThrowAnyException();
        assertThat(uploads()).hasSize(1);
    }
}
