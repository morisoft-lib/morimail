package de.morisoft.morimail.sample;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import de.morisoft.morimail.Mailer;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
 * The sample sends the example campaign through a Gmail account in both auth modes, with WireMock
 * as Gmail and as Google's token endpoint.
 */
@WireMockTest
class GmailEndToEndTest {

    private static final String SEND_PATH = "/upload/gmail/v1/users/me/messages/send?uploadType=media";
    private static final String TOKEN_PATH = "/token";
    private static final String SCOPE = "https://www.googleapis.com/auth/gmail.send";
    private static final String ACCESS_TOKEN = "e2e-gmail-token";
    private static final String CLIENT_ID = "0000000000-example.apps.googleusercontent.com";
    private static final String CLIENT_SECRET = "Sentinel-client-secret-5b2d";
    private static final String REFRESH_TOKEN = "Sentinel-refresh-token-5b2d";
    private static final String KEY_ID = "Sentinel-key-id-5b2d";
    private static final String SERVICE_EMAIL = "svc@example.com";
    private static final String[] ADDRESSES = {"anna@example.org", "ben@example.org",
            "clara@example.org", "david@example.org", "emma@example.org"};
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String RT_ACCOUNT = String.join("\n",
            "account.id=gmail-main",
            "transport=gmail",
            "from=newsletter@example.com",
            "clientId=" + CLIENT_ID,
            "clientSecretEnv=MAIL_GMAIL_CLIENT_SECRET",
            "refreshTokenEnv=MAIL_GMAIL_REFRESH_TOKEN") + "\n";

    /** A throwaway key made at run time; nothing of it is stored anywhere but in the temp directory. */
    private static final KeyPair KEYS = newKeys();
    private static final String PRIVATE_KEY_LINE = pemBody(KEYS).substring(0, 64);

    @TempDir
    Path root;

    private String baseUrl;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        baseUrl = wm.getHttpBaseUrl();
    }

    private static KeyPair newKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String pemBody(KeyPair keys) {
        return Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(keys.getPrivate().getEncoded());
    }

    private Function<AccountFile, Mailer> factory(Map<String, String> env) {
        return a -> SerialMail.mailer(a, env::get, URI.create(baseUrl), baseUrl + "/v1.0", baseUrl, baseUrl,
                URI.create(baseUrl + TOKEN_PATH));
    }

    private static Map<String, String> secrets() {
        return Map.of("MAIL_GMAIL_CLIENT_SECRET", CLIENT_SECRET, "MAIL_GMAIL_REFRESH_TOKEN", REFRESH_TOKEN);
    }

    /** Writes root/keys/key.json as Google issues it and returns its path. */
    private Path writeKeyFile() throws IOException {
        ObjectNode json = MAPPER.createObjectNode();
        json.put("type", "service_account");
        json.put("project_id", "example-project");
        json.put("private_key_id", KEY_ID);
        json.put("private_key", "-----BEGIN PRIVATE KEY-----\n" + pemBody(KEYS) + "\n-----END PRIVATE KEY-----\n");
        json.put("client_email", SERVICE_EMAIL);
        json.put("client_id", "0".repeat(21));
        json.put("token_uri", "https://example.org/elsewhere");
        Path file = root.resolve("keys").resolve("key.json");
        Files.createDirectories(file.getParent());
        return Files.writeString(file, MAPPER.writeValueAsString(json));
    }

    private static String saAccount(Path keyFile, String... extraLines) {
        List<String> lines = new ArrayList<>(List.of(
                "account.id=gmail-sa",
                "transport=gmail",
                "from=newsletter@example.com",
                "keyFile=" + keyFile.toString().replace('\\', '/')));
        lines.addAll(List.of(extraLines));
        return String.join("\n", lines) + "\n";
    }

    private static void stubToken() {
        stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"access_token\":\"" + ACCESS_TOKEN + "\",\"expires_in\":3600,\"token_type\":\"Bearer\"}")));
    }

    private static void stubSend() {
        stubFor(post(urlEqualTo(SEND_PATH)).withHeader("Authorization", equalTo("Bearer " + ACCESS_TOKEN))
                .atPriority(5).willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"0\",\"threadId\":\"0\",\"labelIds\":[\"SENT\"]}")));
    }

    private static List<LoggedRequest> sendRequests() {
        return findAll(postRequestedFor(urlEqualTo(SEND_PATH)));
    }

    private static List<LoggedRequest> tokenRequests() {
        return findAll(postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    private static Map<String, String> form(LoggedRequest request) {
        Map<String, String> form = new LinkedHashMap<>();
        for (String pair : request.getBodyAsString().split("&")) {
            int eq = pair.indexOf('=');
            form.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return form;
    }

    private static JsonNode jwtPayload(String assertion) throws IOException {
        String payload = assertion.split("\\.")[1];
        return MAPPER.readTree(Base64.getUrlDecoder().decode(payload));
    }

    private static void assertNoCredentials(SampleFixtures.Run run, Path journal) throws IOException {
        for (String secret : List.of(CLIENT_SECRET, REFRESH_TOKEN, KEY_ID, PRIVATE_KEY_LINE)) {
            assertThat(run.out()).doesNotContain(secret);
            assertThat(run.err()).doesNotContain(secret);
            if (Files.exists(journal)) {
                assertThat(Files.readString(journal)).doesNotContain(secret);
            }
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

    private static final List<String> ACCEPTED = List.of(
            "[1/5] anna@example.org accepted",
            "[2/5] ben@example.org accepted",
            "[3/5] clara@example.org accepted",
            "[4/5] david@example.org accepted",
            "[5/5] emma@example.org accepted",
            "accepted 5, skipped 0, failed 0");

    private static void assertFiveGmailSends() {
        List<LoggedRequest> sends = sendRequests();
        assertThat(sends).hasSize(5);
        List<String> bodies = new ArrayList<>();
        for (LoggedRequest send : sends) {
            assertThat(send.getHeader("Content-Type")).isEqualTo("message/rfc822");
            assertThat(send.getHeader("Authorization")).isEqualTo("Bearer " + ACCESS_TOKEN);
            String body = send.getBodyAsString();
            assertThat(body).contains("\r\nFrom: newsletter@example.com\r\n")
                    .contains("filename=\"info.pdf\"")
                    .contains("filename=\"sample.png\"")
                    .contains("Content-ID: <logo>");
            bodies.add(body);
        }
        for (String address : ADDRESSES) {
            assertThat(bodies.stream().filter(b -> b.contains("\r\nTo: " + address + "\r\n")).count())
                    .as(address).isEqualTo(1);
        }
    }

    @Test
    void exampleCampaignIsSentThroughGmailWithARefreshTokenOnceAndARerunSendsNothing() throws IOException {
        stubToken();
        stubSend();
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT);
        Path journal = root.resolve("journal.jsonl");
        Path campaign = Path.of("example-campaign");
        String[] args = {"send", "--account", account.toString(), "--campaign", campaign.toString(),
                "--journal", journal.toString()};
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run first = SampleFixtures.run(factory(secrets()), waits, args);

        assertThat(first.err()).isEmpty();
        assertThat(first.exit()).isZero();
        assertThat(first.outLines()).containsExactlyElementsOf(ACCEPTED);
        assertThat(waits).containsExactly(Duration.ofSeconds(3), Duration.ofSeconds(3),
                Duration.ofSeconds(3), Duration.ofSeconds(3));
        assertFiveGmailSends();
        List<LoggedRequest> tokens = tokenRequests();
        assertThat(tokens).hasSize(1);
        assertThat(form(tokens.get(0))).containsEntry("grant_type", "refresh_token")
                .containsEntry("client_id", CLIENT_ID)
                .containsEntry("client_secret", CLIENT_SECRET)
                .containsEntry("refresh_token", REFRESH_TOKEN);
        assertThat(SampleFixtures.journalLines(journal)).hasSize(5)
                .allMatch(line -> line.get("outcome").asText().equals("accepted"));
        assertNoCredentials(first, journal);

        WireMock.resetAllRequests();
        SampleFixtures.Run second = SampleFixtures.run(factory(secrets()), new ArrayList<>(), args);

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
    void shippedExampleAccountSendsTheExampleCampaignThroughGmail() throws IOException {
        stubToken();
        stubSend();
        Path journal = root.resolve("journal.jsonl");

        SampleFixtures.Run run = runLimited(Path.of("example-campaign", "account-gmail.properties"), journal,
                secrets());

        assertThat(run.err()).isEmpty();
        assertThat(run.exit()).isZero();
        assertThat(run.outLines()).containsExactlyElementsOf(ACCEPTED);
        assertFiveGmailSends();
        List<LoggedRequest> tokens = tokenRequests();
        assertThat(tokens).hasSize(1);
        assertThat(form(tokens.get(0))).containsEntry("client_id", CLIENT_ID);
        assertThat(Path.of("example-campaign", "journal.jsonl")).doesNotExist();
        assertNoCredentials(run, journal);
    }

    @Test
    void threeRowsInARowThatFailTransientlyStopTheGmailRunWithExitThree() throws IOException {
        stubToken();
        stubSend();
        stubFor(post(urlEqualTo(SEND_PATH)).atPriority(1)
                .willReturn(aResponse().withStatus(503).withBody("")));
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT);
        Path journal = root.resolve("journal.jsonl");
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run run = SampleFixtures.run(factory(secrets()), waits,
                "send", "--account", account.toString(), "--campaign",
                Path.of("example-campaign").toString(), "--journal", journal.toString());

        assertThat(run.exit()).isEqualTo(3);
        List<String> expected = new ArrayList<>();
        for (int row = 1; row <= 3; row++) {
            String prefix = "[" + row + "/5] " + ADDRESSES[row - 1];
            for (int retry = 1; retry <= 3; retry++) {
                expected.add(prefix + " transient, retry " + retry + "/3 in 30s");
            }
            expected.add(prefix + " failed: TransientMailException: "
                    + "Gmail send failed: HTTP 503, reason -, status -");
        }
        expected.add("accepted 0, skipped 0, failed 3");
        assertThat(run.outLines()).containsExactlyElementsOf(expected);
        assertThat(run.errLines()).containsExactly("Stopped: 3 rows in a row failed transiently "
                + "after all retries; a rerun sends them again");
        assertThat(waits).extracting(Duration::toSeconds).containsExactly(30L, 30L, 30L, 3L, 30L, 30L,
                30L, 3L, 30L, 30L, 30L);
        List<LoggedRequest> sends = sendRequests();
        assertThat(sends).hasSize(12);
        for (LoggedRequest send : sends) {
            assertThat(send.getBodyAsString()).doesNotContain("david@example.org")
                    .doesNotContain("emma@example.org");
        }
        List<JsonNode> lines = SampleFixtures.journalLines(journal);
        assertThat(lines).hasSize(12);
        assertThat(lines).extracting(l -> l.get("outcome").asText()).containsExactly(
                "transient", "transient", "transient", "failed",
                "transient", "transient", "transient", "failed",
                "transient", "transient", "transient", "failed");
        assertThat(lines).extracting(l -> l.get("email").asText())
                .doesNotContain("david@example.org", "emma@example.org");
        assertNoCredentials(run, journal);
    }

    @Test
    void transientFailureIsRetriedAndThenAccepted() throws IOException {
        stubToken();
        stubSend();
        stubFor(post(urlEqualTo(SEND_PATH)).atPriority(1)
                .inScenario("retry").whenScenarioStateIs(Scenario.STARTED).willSetStateTo("recovered")
                .willReturn(aResponse().withStatus(503).withHeader("Retry-After", "7").withBody("")));
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT);
        Path journal = root.resolve("journal.jsonl");
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run run = SampleFixtures.run(factory(secrets()), waits,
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
        assertThat(lines.get(0).path("errorMessage").asText())
                .isEqualTo("Gmail send failed: HTTP 503, reason -, status -");
        assertThat(lines.subList(1, 6)).allMatch(line -> line.get("outcome").asText().equals("accepted"));
        assertNoCredentials(run, journal);
    }

    @Test
    void authFailureStopsTheRunWithExitThree() throws IOException {
        stubToken();
        stubSend();
        stubFor(post(urlEqualTo(SEND_PATH)).atPriority(1)
                .withRequestBody(containing("\r\nTo: clara@example.org\r\n"))
                .willReturn(aResponse().withStatus(403)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":{\"code\":403,\"message\":\"Delegation denied for "
                                + "newsletter@example.com\",\"errors\":[{\"reason\":\"forbidden\"}],"
                                + "\"status\":\"PERMISSION_DENIED\"}}")));
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT);
        Path journal = root.resolve("journal.jsonl");
        String message = "AuthRequiredException: Gmail send failed: HTTP 403, reason forbidden, "
                + "status PERMISSION_DENIED";

        SampleFixtures.Run run = SampleFixtures.run(factory(secrets()), new ArrayList<>(),
                "send", "--account", account.toString(), "--campaign",
                Path.of("example-campaign").toString(), "--journal", journal.toString());

        assertThat(run.exit()).isEqualTo(3);
        assertThat(run.outLines()).containsExactly(
                "[1/5] anna@example.org accepted",
                "[2/5] ben@example.org accepted",
                "[3/5] clara@example.org failed: " + message,
                "accepted 2, skipped 0, failed 1");
        assertThat(run.errLines()).containsExactly("Stopped: " + message);
        assertThat(run.out()).doesNotContain("Delegation denied");
        assertThat(run.err()).doesNotContain("Delegation denied");
        List<JsonNode> lines = SampleFixtures.journalLines(journal);
        assertThat(lines).hasSize(3);
        assertThat(lines.get(2).get("email").asText()).isEqualTo("clara@example.org");
        assertThat(lines.get(2).get("outcome").asText()).isEqualTo("failed");
        assertThat(lines.get(2).path("errorClass").asText()).isEqualTo("AuthRequiredException");
        assertThat(Files.readString(journal)).doesNotContain("Delegation denied");
        List<LoggedRequest> sends = sendRequests();
        assertThat(sends).hasSize(3);
        for (LoggedRequest send : sends) {
            assertThat(send.getBodyAsString()).doesNotContain("david@example.org")
                    .doesNotContain("emma@example.org");
        }
        assertNoCredentials(run, journal);
    }

    @Test
    void serviceAccountKeyFileSendsTheExampleCampaignAsTheFromMailbox() throws IOException {
        stubToken();
        stubSend();
        Path keyFile = writeKeyFile();
        Path account = SampleFixtures.writeAccount(root, saAccount(keyFile));
        Path journal = root.resolve("journal.jsonl");

        SampleFixtures.Run run = SampleFixtures.run(factory(Map.of()), new ArrayList<>(),
                "send", "--account", account.toString(), "--campaign",
                Path.of("example-campaign").toString(), "--journal", journal.toString());

        assertThat(run.err()).isEmpty();
        assertThat(run.exit()).isZero();
        assertThat(run.outLines()).containsExactlyElementsOf(ACCEPTED);
        assertFiveGmailSends();
        List<LoggedRequest> tokens = tokenRequests();
        assertThat(tokens).hasSize(1);
        Map<String, String> form = form(tokens.get(0));
        assertThat(form).containsOnlyKeys("grant_type", "assertion");
        assertThat(form.get("grant_type")).isEqualTo("urn:ietf:params:oauth:grant-type:jwt-bearer");
        JsonNode payload = jwtPayload(form.get("assertion"));
        assertThat(payload.get("iss").asText()).isEqualTo(SERVICE_EMAIL);
        assertThat(payload.get("sub").asText()).isEqualTo("newsletter@example.com");
        assertThat(payload.get("scope").asText()).isEqualTo(SCOPE);
        assertNoCredentials(run, journal);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "")
    void missingClientSecretIsAPreflightProblem(String value) throws IOException {
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT);
        Map<String, String> env = new HashMap<>();
        env.put("MAIL_GMAIL_CLIENT_SECRET", value);
        env.put("MAIL_GMAIL_REFRESH_TOKEN", REFRESH_TOKEN);

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), env);

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: clientSecretEnv: the environment variable it names is not set or is empty");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "")
    void missingRefreshTokenIsAPreflightProblem(String value) throws IOException {
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT);
        Map<String, String> env = new HashMap<>();
        env.put("MAIL_GMAIL_CLIENT_SECRET", CLIENT_SECRET);
        env.put("MAIL_GMAIL_REFRESH_TOKEN", value);

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), env);

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: refreshTokenEnv: the environment variable it names is not set or is empty");
    }

    @Test
    void secretValueInClientSecretEnvGetsAHint() throws IOException {
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT.replace(
                "clientSecretEnv=MAIL_GMAIL_CLIENT_SECRET", "clientSecretEnv=Sentinel/secret+9c1e"));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), Map.of());

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: clientSecretEnv: the environment variable it names is not set or is empty; "
                        + "clientSecretEnv names an environment variable, it does not hold the client secret itself",
                "Sentinel/secret+9c1e");
    }

    @Test
    void tokenValueInRefreshTokenEnvGetsAHint() throws IOException {
        Path account = SampleFixtures.writeAccount(root, RT_ACCOUNT.replace(
                "refreshTokenEnv=MAIL_GMAIL_REFRESH_TOKEN", "refreshTokenEnv=Sentinel/token+9c1e"));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"),
                Map.of("MAIL_GMAIL_CLIENT_SECRET", CLIENT_SECRET));

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: refreshTokenEnv: the environment variable it names is not set or is empty; "
                        + "refreshTokenEnv names an environment variable, it does not hold the refresh token itself",
                "Sentinel/token+9c1e");
    }

    @Test
    void missingKeyFileIsAPreflightProblemWithoutThePath() throws IOException {
        Path account = SampleFixtures.writeAccount(root, saAccount(root.resolve("Sentinel-missing-5b2d.json")));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), Map.of());

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: keyFile: the file does not exist or is not a regular file",
                "Sentinel-missing-5b2d");
    }

    @ParameterizedTest
    @ValueSource(strings = {"plain", "authorized_user", "bad_key"})
    void unusableKeyFileIsAPreflightProblemWithoutPathOrContent(String shape) throws IOException {
        String content;
        if (shape.equals("plain")) {
            content = "Sentinel-content-5b2d";
        } else if (shape.equals("authorized_user")) {
            content = "{\"type\":\"authorized_user\",\"client_secret\":\"Sentinel-content-5b2d\"}";
        } else {
            ObjectNode json = (ObjectNode) MAPPER.readTree(Files.readString(writeKeyFile()));
            json.put("private_key",
                    "-----BEGIN PRIVATE KEY-----\nSentinel-content-5b2d\n-----END PRIVATE KEY-----\n");
            content = MAPPER.writeValueAsString(json);
        }
        Path keyFile = root.resolve("keys").resolve("Sentinel-path-5b2d.json");
        Files.createDirectories(keyFile.getParent());
        Files.writeString(keyFile, content);
        Path account = SampleFixtures.writeAccount(root, saAccount(keyFile));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), Map.of());

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account: keyFile: the file is not a usable service-account key "
                        + "(JSON of type service_account with client_email and an RSA private_key)",
                "Sentinel-path-5b2d", "Sentinel-content-5b2d");
    }

    @Test
    void mailboxThatIsNotTheFromAddressStopsPreflight() throws IOException {
        Path keyFile = writeKeyFile();
        Path account = SampleFixtures.writeAccount(root, saAccount(keyFile, "mailbox=sentinel-7f3a@example.org"));

        SampleFixtures.Run run = runLimited(account, root.resolve("journal.jsonl"), Map.of());

        assertPreflight(run, root.resolve("journal.jsonl"),
                "account.properties: key 'from' must be the address in key 'mailbox', "
                        + "the mailbox the service account acts for",
                "sentinel-7f3a@example.org", "newsletter@example.com");
    }

    @Test
    void mailboxThatDiffersOnlyInCaseIsTheTokenSubject() throws IOException {
        stubToken();
        stubSend();
        Path keyFile = writeKeyFile();
        Path account = SampleFixtures.writeAccount(root, saAccount(keyFile, "mailbox=NewsLetter@example.com"));
        Path journal = root.resolve("journal.jsonl");

        SampleFixtures.Run run = runLimited(account, journal, Map.of());

        assertThat(run.err()).isEmpty();
        assertThat(run.exit()).isZero();
        assertThat(run.outLines()).containsExactlyElementsOf(ACCEPTED);
        List<LoggedRequest> tokens = tokenRequests();
        assertThat(tokens).hasSize(1);
        assertThat(jwtPayload(form(tokens.get(0)).get("assertion")).get("sub").asText())
                .isEqualTo("NewsLetter@example.com");
        assertNoCredentials(run, journal);
    }
}
