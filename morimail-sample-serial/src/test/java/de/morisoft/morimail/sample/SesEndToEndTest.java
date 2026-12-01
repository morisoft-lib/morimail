package de.morisoft.morimail.sample;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import de.morisoft.morimail.Mailer;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CLI-19 to CLI-21: the sample sends the example campaign through an SES account, with WireMock as
 * SES.
 */
@WireMockTest
class SesEndToEndTest {

    private static final String SEND_PATH = "/v2/email/outbound-emails";
    private static final String SECRET = "test-secret";
    private static final String TOKEN = "test-session-token+/=";
    private static final String REQUEST_ID = "00000000-0000-0000-0000-000000000000";
    private static final String[] ADDRESSES = {"anna@example.org", "ben@example.org",
            "clara@example.org", "david@example.org", "emma@example.org"};
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SES_ACCOUNT = String.join("\n",
            "account.id=ses-main",
            "transport=ses",
            "from=newsletter@example.com",
            "region=eu-central-1",
            "accessKeyId=AKIAIOSFODNN7EXAMPLE",
            "secretAccessKeyEnv=MAIL_SES_SECRET_ACCESS_KEY",
            "sessionTokenEnv=MAIL_SES_SESSION_TOKEN") + "\n";

    @TempDir
    Path root;

    private String baseUrl;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        baseUrl = wm.getHttpBaseUrl();
    }

    private Function<AccountFile, Mailer> factory(Map<String, String> env) {
        return a -> SerialMail.mailer(a, env::get, URI.create(baseUrl), baseUrl + "/v1.0", baseUrl);
    }

    private static Map<String, String> credentials() {
        return Map.of("MAIL_SES_SECRET_ACCESS_KEY", SECRET, "MAIL_SES_SESSION_TOKEN", TOKEN);
    }

    private static void stubSend() {
        stubFor(post(urlEqualTo(SEND_PATH)).atPriority(5).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"MessageId\":\"0000000000000000-00000000-0000-0000-0000-000000000000-000000\"}")));
    }

    private static List<LoggedRequest> sendRequests() {
        return findAll(postRequestedFor(urlEqualTo(SEND_PATH)));
    }

    private static void assertNoCredentials(SampleFixtures.Run run, Path journal) throws IOException {
        assertThat(run.out()).doesNotContain(SECRET).doesNotContain(TOKEN);
        assertThat(run.err()).doesNotContain(SECRET).doesNotContain(TOKEN);
        if (Files.exists(journal)) {
            assertThat(Files.readString(journal)).doesNotContain(SECRET).doesNotContain(TOKEN);
        }
    }

    private SampleFixtures.Run runLimited(Path account, Path journal, Map<String, String> env, String... more) {
        List<String> args = new ArrayList<>(List.of("send", "--account", account.toString(),
                "--campaign", Path.of("example-campaign").toString(), "--journal", journal.toString()));
        args.addAll(List.of(more));
        return SampleFixtures.run(factory(env), new ArrayList<>(), args.toArray(new String[0]));
    }

    private void assertPreflight(SampleFixtures.Run run, Path journal, String problem, String... absent) {
        assertThat(run.exit()).isEqualTo(2);
        assertThat(run.errLines()).containsExactly(problem,
                "Pre-flight failed with 1 problem(s); nothing was sent.");
        for (String value : absent) {
            assertThat(run.err()).doesNotContain(value);
            assertThat(run.out()).doesNotContain(value);
        }
        assertThat(WireMock.getAllServeEvents()).isEmpty();
        assertThat(journal).doesNotExist();
    }

    @Test
    void exampleCampaignIsSentThroughSesOnceAndARerunSendsNothing() throws IOException {
        stubSend();
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT);
        Path journal = root.resolve("journal.jsonl");
        Path campaign = Path.of("example-campaign");
        String[] args = {"send", "--account", account.toString(), "--campaign", campaign.toString(),
                "--journal", journal.toString()};
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run first = SampleFixtures.run(factory(credentials()), waits, args);

        assertThat(first.err()).isEmpty();
        assertThat(first.exit()).isZero();
        assertThat(first.outLines()).containsExactly(
                "[1/5] anna@example.org accepted",
                "[2/5] ben@example.org accepted",
                "[3/5] clara@example.org accepted",
                "[4/5] david@example.org accepted",
                "[5/5] emma@example.org accepted",
                "accepted 5, skipped 0, failed 0");
        assertThat(waits).containsExactly(Duration.ofSeconds(3), Duration.ofSeconds(3),
                Duration.ofSeconds(3), Duration.ofSeconds(3));

        List<LoggedRequest> sends = sendRequests();
        assertThat(sends).hasSize(5);
        List<String> recipients = new ArrayList<>();
        for (LoggedRequest send : sends) {
            JsonNode request = MAPPER.readTree(send.getBodyAsString());
            recipients.add(request.get("Destination").get("ToAddresses").get(0).asText());
            assertThat(request.get("FromEmailAddress").asText()).isEqualTo("newsletter@example.com");
            JsonNode simple = request.get("Content").get("Simple");
            assertThat(simple.get("Body").has("Html")).isTrue();
            assertThat(simple.get("Body").has("Text")).isTrue();
            List<String> names = new ArrayList<>();
            for (JsonNode attachment : simple.get("Attachments")) {
                names.add(attachment.get("FileName").asText());
            }
            assertThat(names).containsExactly("info.pdf", "sample.png", "logo.png");
            JsonNode logo = simple.get("Attachments").get(2);
            assertThat(logo.get("ContentDisposition").asText()).isEqualTo("INLINE");
            assertThat(logo.get("ContentId").asText()).isEqualTo("logo");
            for (int i = 0; i < 2; i++) {
                assertThat(simple.get("Attachments").get(i).get("ContentDisposition").asText())
                        .isEqualTo("ATTACHMENT");
            }
            assertThat(send.getHeader("authorization"))
                    .startsWith("AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/")
                    .contains("/eu-central-1/ses/aws4_request");
            assertThat(send.getHeader("x-amz-security-token")).isEqualTo(TOKEN);
        }
        assertThat(recipients).containsExactlyInAnyOrder(ADDRESSES);
        assertThat(SampleFixtures.journalLines(journal)).hasSize(5)
                .allMatch(line -> line.get("outcome").asText().equals("accepted"));
        assertNoCredentials(first, journal);

        WireMock.resetAllRequests();
        SampleFixtures.Run second = SampleFixtures.run(factory(credentials()), new ArrayList<>(), args);

        assertThat(second.exit()).isZero();
        assertThat(second.outLines()).containsExactly(
                "[1/5] anna@example.org skipped (journal)",
                "[2/5] ben@example.org skipped (journal)",
                "[3/5] clara@example.org skipped (journal)",
                "[4/5] david@example.org skipped (journal)",
                "[5/5] emma@example.org skipped (journal)",
                "accepted 0, skipped 5, failed 0");
        assertThat(WireMock.getAllServeEvents()).isEmpty();
        assertThat(SampleFixtures.journalLines(journal)).hasSize(5);
        assertThat(campaign.resolve("journal.jsonl")).doesNotExist();
        assertNoCredentials(second, journal);
    }

    @Test
    void shippedExampleAccountSendsTheExampleCampaignThroughSes() throws IOException {
        stubSend();
        Path journal = root.resolve("journal.jsonl");

        SampleFixtures.Run run = runLimited(Path.of("example-campaign", "account-ses.properties"), journal,
                Map.of("MAIL_SES_SECRET_ACCESS_KEY", SECRET));

        assertThat(run.err()).isEmpty();
        assertThat(run.exit()).isZero();
        assertThat(run.outLines()).containsExactly(
                "[1/5] anna@example.org accepted",
                "[2/5] ben@example.org accepted",
                "[3/5] clara@example.org accepted",
                "[4/5] david@example.org accepted",
                "[5/5] emma@example.org accepted",
                "accepted 5, skipped 0, failed 0");
        List<LoggedRequest> sends = sendRequests();
        assertThat(sends).hasSize(5);
        for (LoggedRequest send : sends) {
            assertThat(send.getHeader("authorization"))
                    .startsWith("AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/")
                    .contains("/eu-central-1/ses/aws4_request");
            assertThat(send.containsHeader("x-amz-security-token")).isFalse();
        }
        assertThat(Path.of("example-campaign", "journal.jsonl")).doesNotExist();
        assertNoCredentials(run, journal);
    }

    @Test
    void transientFailureIsRetriedAndThenAccepted() throws IOException {
        stubSend();
        stubFor(post(urlEqualTo(SEND_PATH)).atPriority(1)
                .inScenario("retry").whenScenarioStateIs(Scenario.STARTED).willSetStateTo("recovered")
                .willReturn(aResponse().withStatus(503)
                        .withHeader("x-amzn-ErrorType", "ServiceUnavailable")
                        .withHeader("Retry-After", "7")
                        .withHeader("x-amzn-RequestId", REQUEST_ID)
                        .withBody("{}")));
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT);
        Path journal = root.resolve("journal.jsonl");
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run run = SampleFixtures.run(factory(credentials()), waits,
                "send", "--account", account.toString(), "--campaign",
                Path.of("example-campaign").toString(), "--journal", journal.toString());

        assertThat(run.err()).isEmpty();
        assertThat(run.exit()).isZero();
        assertThat(run.outLines()).containsExactly(
                "[1/5] anna@example.org transient, retry 1/3 in 7s",
                "[1/5] anna@example.org accepted",
                "[2/5] ben@example.org accepted",
                "[3/5] clara@example.org accepted",
                "[4/5] david@example.org accepted",
                "[5/5] emma@example.org accepted",
                "accepted 5, skipped 0, failed 0");
        assertThat(waits).containsExactly(Duration.ofSeconds(7), Duration.ofSeconds(3),
                Duration.ofSeconds(3), Duration.ofSeconds(3), Duration.ofSeconds(3));
        assertThat(sendRequests()).hasSize(6);
        List<JsonNode> lines = SampleFixtures.journalLines(journal);
        assertThat(lines).hasSize(6);
        assertThat(lines.get(0).get("outcome").asText()).isEqualTo("transient");
        assertThat(lines.get(0).path("errorClass").asText()).isEqualTo("TransientMailException");
        assertThat(lines.get(0).path("errorMessage").asText()).isEqualTo(
                "SES SendEmail failed: HTTP 503, code ServiceUnavailable, request-id " + REQUEST_ID);
        assertThat(lines.subList(1, 6)).allMatch(line -> line.get("outcome").asText().equals("accepted"));
        assertNoCredentials(run, journal);
    }

    @Test
    void authFailureStopsTheRunWithExitThree() throws IOException {
        stubSend();
        stubFor(post(urlEqualTo(SEND_PATH)).atPriority(1)
                .withRequestBody(matchingJsonPath("$.Destination.ToAddresses[0]", equalTo("clara@example.org")))
                .willReturn(aResponse().withStatus(403)
                        .withHeader("x-amzn-ErrorType", "InvalidSignatureException")
                        .withHeader("x-amzn-RequestId", REQUEST_ID)
                        .withBody("{\"message\":\"Signature expired for newsletter@example.com\"}")));
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT);
        Path journal = root.resolve("rejected.jsonl");
        String message = "AuthRequiredException: SES SendEmail failed: HTTP 403, "
                + "code InvalidSignatureException, request-id " + REQUEST_ID;

        SampleFixtures.Run run = SampleFixtures.run(factory(credentials()), new ArrayList<>(),
                "send", "--account", account.toString(), "--campaign",
                Path.of("example-campaign").toString(), "--journal", journal.toString());

        assertThat(run.exit()).isEqualTo(3);
        assertThat(run.outLines()).containsExactly(
                "[1/5] anna@example.org accepted",
                "[2/5] ben@example.org accepted",
                "[3/5] clara@example.org failed: " + message,
                "accepted 2, skipped 0, failed 1");
        assertThat(run.errLines()).containsExactly("Stopped: " + message);
        assertThat(run.out()).doesNotContain("Signature expired");
        assertThat(run.err()).doesNotContain("Signature expired");
        List<JsonNode> lines = SampleFixtures.journalLines(journal);
        assertThat(lines).hasSize(3);
        assertThat(lines.get(0).get("email").asText()).isEqualTo("anna@example.org");
        assertThat(lines.get(0).get("outcome").asText()).isEqualTo("accepted");
        assertThat(lines.get(1).get("email").asText()).isEqualTo("ben@example.org");
        assertThat(lines.get(1).get("outcome").asText()).isEqualTo("accepted");
        assertThat(lines.get(2).get("email").asText()).isEqualTo("clara@example.org");
        assertThat(lines.get(2).get("outcome").asText()).isEqualTo("failed");
        assertThat(lines.get(2).path("errorClass").asText()).isEqualTo("AuthRequiredException");
        assertThat(Files.readString(journal)).doesNotContain("Signature expired");
        List<LoggedRequest> sends = sendRequests();
        assertThat(sends).hasSize(3);
        for (LoggedRequest send : sends) {
            assertThat(send.getBodyAsString()).doesNotContain("david@example.org")
                    .doesNotContain("emma@example.org");
        }
        assertNoCredentials(run, journal);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "")
    void missingSecretIsAPreflightProblem(String value) throws IOException {
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT);
        Map<String, String> env = new HashMap<>();
        env.put("MAIL_SES_SECRET_ACCESS_KEY", value);
        env.put("MAIL_SES_SESSION_TOKEN", TOKEN);

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), env);

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: secretAccessKeyEnv: the environment variable it names is not set or is empty");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "")
    void missingSessionTokenIsAPreflightProblem(String value) throws IOException {
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT);
        Map<String, String> env = new HashMap<>();
        env.put("MAIL_SES_SECRET_ACCESS_KEY", SECRET);
        env.put("MAIL_SES_SESSION_TOKEN", value);

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), env);

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: sessionTokenEnv: the environment variable it names is not set or is empty");
    }

    @Test
    void secretValueInSecretAccessKeyEnvGetsAHint() throws IOException {
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT
                .replace("sessionTokenEnv=MAIL_SES_SESSION_TOKEN\n", "")
                .replace("secretAccessKeyEnv=MAIL_SES_SECRET_ACCESS_KEY",
                        "secretAccessKeyEnv=Sentinel/secret+9c1e"));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), Map.of());

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: secretAccessKeyEnv: the environment variable it names is not set or is empty; "
                        + "secretAccessKeyEnv names an environment variable, it does not hold the secret itself",
                "Sentinel/secret+9c1e");
    }

    @Test
    void tokenValueInSessionTokenEnvGetsAHint() throws IOException {
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT.replace(
                "sessionTokenEnv=MAIL_SES_SESSION_TOKEN", "sessionTokenEnv=Sentinel/token+9c1e"));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"),
                Map.of("MAIL_SES_SECRET_ACCESS_KEY", SECRET));

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: sessionTokenEnv: the environment variable it names is not set or is empty; "
                        + "sessionTokenEnv names an environment variable, it does not hold the session token itself",
                "Sentinel/token+9c1e");
    }

    @Test
    void badRegionIsAPreflightProblemWithoutTheValue() throws IOException {
        Path account = SampleFixtures.writeAccount(root,
                SES_ACCOUNT.replace("region=eu-central-1", "region=Sentinel.region.9c1e"));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), credentials());

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: option region must be a region name such as eu-central-1",
                "Sentinel.region.9c1e");
    }

    @Test
    void sesLimitViolationIsReportedInPreflight() throws IOException {
        Path campaign = SampleFixtures.writeCampaign(root, SampleFixtures.THREE_ROWS);
        Files.writeString(campaign.resolve("attachments").resolve("setup.bat"), "echo example");
        Path account = SampleFixtures.writeAccount(root, SES_ACCOUNT);
        Path journal = root.resolve("journal.jsonl");

        SampleFixtures.Run run = SampleFixtures.run(factory(credentials()), new ArrayList<>(),
                "send", "--account", account.toString(), "--campaign", campaign.toString(),
                "--journal", journal.toString());

        assertThat(run.exit()).isEqualTo(2);
        assertThat(run.errLines()).containsExactly(
                "mailer.validate rejected the mail: attachment setup.bat: SES does not accept the file "
                        + "extension .bat (AWS list of unsupported attachment types) (all 3 rows)",
                "Pre-flight failed with 1 problem(s); nothing was sent.");
        assertThat(WireMock.getAllServeEvents()).isEmpty();
        assertThat(journal).doesNotExist();
    }
}
