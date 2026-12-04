package de.morisoft.morimail;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.exactly;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import de.morisoft.morimail.google.GoogleCredentials;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** One mail through Mailer, the built-in gmail transport and the Google token provider to a fake Gmail. */
@WireMockTest
class SendThroughGmailTest {

    private static final String SEND_PATH = "/upload/gmail/v1/users/me/messages/send?uploadType=media";

    @Test
    void textMailGoesOutAsOneMediaUpload(WireMockRuntimeInfo wm) throws MailException {
        stubFor(post(urlEqualTo("/token"))
                .willReturn(okJson("{\"access_token\":\"t1\",\"expires_in\":3600,\"token_type\":\"Bearer\"}")));
        stubFor(post(urlEqualTo(SEND_PATH))
                .withHeader("Content-Type", equalTo("message/rfc822"))
                .withHeader("Authorization", equalTo("Bearer t1"))
                .willReturn(okJson("{\"id\":\"x\",\"threadId\":\"y\",\"labelIds\":[\"SENT\"]}")));
        MailAccount account = MailAccount.builder("gmail-test")
                .transport("gmail")
                .auth(GoogleCredentials.withRefreshToken("client-id-0", "secret-0", "refresh-0")
                        .tokenEndpoint(URI.create(wm.getHttpBaseUrl() + "/token")))
                .option("baseUrl", wm.getHttpBaseUrl())
                .build();
        Mail mail = Mail.using("gmail-test").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello Anna").text("Plain text body").build();

        Mailer.of(account).send(mail);

        verify(exactly(1), postRequestedFor(urlEqualTo("/token")));
        List<LoggedRequest> uploads = findAll(postRequestedFor(urlEqualTo(SEND_PATH)));
        assertThat(uploads).hasSize(1);
        String body = new String(uploads.get(0).getBody(), StandardCharsets.US_ASCII);
        assertThat(body).startsWith("Date: ")
                .contains("\r\nTo: anna@example.org\r\n")
                .contains("\r\nSubject: Hello Anna\r\n");
        assertThat(account.transport().getClass().getName())
                .isEqualTo("de.morisoft.morimail.gmail.GmailTransport");
    }
}
