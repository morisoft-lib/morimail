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
import de.morisoft.morimail.MailAccount;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.Mailer;
import de.morisoft.morimail.test.EncodedWordCases;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@WireMockTest
class SesRequestTest {

    @TempDir
    Path dir;

    private static final String KEY_ID = "AKIAIOSFODNN7EXAMPLE";
    private static final String SECRET = "test-secret";
    private static final String TOKEN = "test-session-token+/=";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String OK = "{\"MessageId\":\"0000000000000000-00000000-0000-0000-0000-000000000000-000000\"}";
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

    private Mailer mailer(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(SesTransport.SEND_PATH)).willReturn(aResponse().withStatus(200).withBody(OK)));
        return Mailer.of(MailAccount.builder("ses-main").transport("ses")
                .option("region", "eu-central-1")
                .option("accessKeyId", KEY_ID)
                .option("secretAccessKey", SECRET)
                .option("baseUrl", wm.getHttpBaseUrl())
                .build());
    }

    private static List<LoggedRequest> requests() {
        return findAll(postRequestedFor(urlEqualTo(SesTransport.SEND_PATH)));
    }

    private static byte[] allBytes() {
        byte[] bytes = new byte[256];
        for (int i = 0; i < 256; i++) {
            bytes[i] = (byte) i;
        }
        return bytes;
    }

    private static final byte[] LOGO = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, (byte) 0xFF, (byte) 0x80};

    /** The tracer mail of the plan: display names, all recipient kinds, both bodies, a file and an inline image. */
    private Mail tracerMail() throws Exception {
        Path data = Files.write(dir.resolve("data.bin"), allBytes());
        Path logo = Files.write(dir.resolve("logo.png"), LOGO);
        return Mail.using("ses-main")
                .from(MailAddress.of("newsletter@example.com", "Newsletter Team"))
                .to(MailAddress.of("anna@example.org", "Anna"))
                .cc("ben@example.org")
                .bcc("clara@example.org")
                .replyTo(MailAddress.of("reply@example.com", "Replies"))
                .subject("Grüße")
                .html("<p>Hi <img src=\"cid:logo\"></p>")
                .text("Hi")
                .attach(data, "application/octet-stream")
                .inline(logo, "logo")
                .build();
    }

    private static ObjectNode attachment(String name, String type, String disposition, String contentId, byte[] bytes) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("FileName", name);
        node.put("ContentType", type);
        node.put("ContentDisposition", disposition);
        if (contentId != null) {
            node.put("ContentId", contentId);
        }
        node.put("ContentTransferEncoding", "BASE64");
        node.put("RawContent", Base64.getEncoder().encodeToString(bytes));
        return node;
    }

    @Test
    void fullMailArrivesAsTheDocumentedJson(WireMockRuntimeInfo wm) throws Exception {
        mailer(wm).send(tracerMail());

        assertThat(requests()).hasSize(1);
        LoggedRequest request = requests().get(0);
        ObjectNode expected = MAPPER.createObjectNode();
        expected.put("FromEmailAddress", "Newsletter Team <newsletter@example.com>");
        ObjectNode destination = expected.putObject("Destination");
        destination.putArray("ToAddresses").add("anna@example.org");
        destination.putArray("CcAddresses").add("ben@example.org");
        destination.putArray("BccAddresses").add("clara@example.org");
        expected.putArray("ReplyToAddresses").add("reply@example.com");
        ObjectNode simple = expected.putObject("Content").putObject("Simple");
        simple.putObject("Subject").put("Data", "Grüße").put("Charset", "UTF-8");
        ObjectNode body = simple.putObject("Body");
        body.putObject("Html").put("Data", "<p>Hi <img src=\"cid:logo\"></p>").put("Charset", "UTF-8");
        body.putObject("Text").put("Data", "Hi").put("Charset", "UTF-8");
        simple.putArray("Attachments")
                .add(attachment("data.bin", "application/octet-stream", "ATTACHMENT", null, allBytes()))
                .add(attachment("logo.png", "image/png", "INLINE", "logo", LOGO));

        assertThat(MAPPER.readTree(request.getBody())).isEqualTo(expected);
        assertThat(request.getHeader("Authorization")).isEqualTo(recomputed(request, null));
    }

    @Test
    void attachmentBytesAboveSevenBitDecodeIntact(WireMockRuntimeInfo wm) throws Exception {
        mailer(wm).send(tracerMail());

        JsonNode parts = MAPPER.readTree(requests().get(0).getBody()).at("/Content/Simple/Attachments");
        assertThat(Base64.getDecoder().decode(parts.get(0).get("RawContent").asText())).isEqualTo(allBytes());
        assertThat(Base64.getDecoder().decode(parts.get(1).get("RawContent").asText())).isEqualTo(LOGO);
    }

    @Test
    void inlineImageIsAnInlinePartWithTheBareContentId(WireMockRuntimeInfo wm) throws Exception {
        mailer(wm).send(tracerMail());

        JsonNode root = MAPPER.readTree(requests().get(0).getBody());
        JsonNode parts = root.at("/Content/Simple/Attachments");
        assertThat(parts.get(1).get("ContentDisposition").asText()).isEqualTo("INLINE");
        assertThat(parts.get(1).get("ContentId").asText()).isEqualTo("logo");
        assertThat(parts.get(0).get("ContentDisposition").asText()).isEqualTo("ATTACHMENT");
        assertThat(parts.get(0).has("ContentId")).isFalse();
        assertThat(root.at("/Content/Simple/Body/Html/Data").asText()).contains("cid:logo");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "Newsletter Team", "Smith, John", "J. Smith", "Say \"hi\" \\ now", "Name!#$%&'*+-/=?^_`{|}~",
        "Jürgen Müller"})
    void fromDisplayNameIsFormatted(String name) {
        String actual = SesTransport.fromEmailAddress(MailAddress.of("newsletter@example.com", name));

        String expected = switch (name == null ? "" : name) {
            case "" -> "newsletter@example.com";
            case "Newsletter Team" -> "Newsletter Team <newsletter@example.com>";
            case "Smith, John" -> "\"Smith, John\" <newsletter@example.com>";
            case "J. Smith" -> "\"J. Smith\" <newsletter@example.com>";
            case "Say \"hi\" \\ now" -> "\"Say \\\"hi\\\" \\\\ now\" <newsletter@example.com>";
            case "Name!#$%&'*+-/=?^_`{|}~" -> "Name!#$%&'*+-/=?^_`{|}~ <newsletter@example.com>";
            default -> "=?UTF-8?B?SsO8cmdlbiBNw7xsbGVy?= <newsletter@example.com>";
        };
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void encodedWordsMatchTheSharedCases() {
        for (EncodedWordCases.Row row : EncodedWordCases.ROWS) {
            String actual = SesTransport.fromEmailAddress(MailAddress.of("newsletter@example.com", row.text()));

            assertThat(actual).isEqualTo(String.join(" ", row.words()) + " <newsletter@example.com>");
        }
    }

    static Stream<Arguments> longNames() {
        return Stream.of(
                Arguments.of("ä".repeat(30), new int[] {72, 36}),
                Arguments.of("ä".repeat(21) + "😀" + "x", new int[] {68, 20}));
    }

    @ParameterizedTest
    @MethodSource("longNames")
    void longNonAsciiNameIsSplitIntoEncodedWords(String name, int[] lengths) throws Exception {
        String value = SesTransport.fromEmailAddress(MailAddress.of("newsletter@example.com", name));

        assertThat(value).endsWith(" <newsletter@example.com>").doesNotContain("\r").doesNotContain("\n");
        String[] words = value.substring(0, value.length() - " <newsletter@example.com>".length()).split(" ", -1);
        assertThat(words).hasSize(2);
        Pattern word = Pattern.compile("=\\?UTF-8\\?B\\?[A-Za-z0-9+/=]+\\?=");
        StringBuilder decoded = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            assertThat(words[i]).matches(word);
            assertThat(words[i].length()).isEqualTo(lengths[i]).isLessThanOrEqualTo(75);
            String base64 = words[i].substring("=?UTF-8?B?".length(), words[i].length() - 2);
            byte[] bytes = Base64.getDecoder().decode(base64);
            try {
                decoded.append(StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)));
            } catch (CharacterCodingException e) {
                throw new AssertionError("word " + i + " cuts a UTF-8 sequence", e);
            }
        }
        assertThat(decoded.toString()).isEqualTo(name);
    }

    @Test
    void recipientsAndReplyToAreBareAddresses(WireMockRuntimeInfo wm) throws Exception {
        mailer(wm).send(Mail.using("ses-main").from("newsletter@example.com")
                .to(MailAddress.of("anna@example.org", "Anna"))
                .replyTo(MailAddress.of("reply@example.com", "Replies"))
                .subject("Hello").text("Plain").build());
        mailer(wm).send(Mail.using("ses-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Plain").build());

        List<LoggedRequest> sent = requests();
        assertThat(sent).hasSize(2);
        JsonNode first = MAPPER.readTree(sent.get(0).getBody());
        assertThat(first.at("/Destination/ToAddresses/0").asText()).isEqualTo("anna@example.org");
        assertThat(first.at("/ReplyToAddresses/0").asText()).isEqualTo("reply@example.com");
        JsonNode second = MAPPER.readTree(sent.get(1).getBody());
        assertThat(second.has("ReplyToAddresses")).isFalse();
        assertThat(second.get("Destination").has("CcAddresses")).isFalse();
        assertThat(second.get("Destination").has("BccAddresses")).isFalse();
        assertThat(second.at("/Content/Simple").has("Attachments")).isFalse();
    }

    static Stream<Arguments> bodies() {
        return Stream.of(
                Arguments.of("<p>h</p>", null, true, false),
                Arguments.of(null, "t", false, true),
                Arguments.of("<p>h</p>", "t", true, true),
                Arguments.of("   ", "t", false, true),
                Arguments.of("<p>h</p>", " \n", true, false));
    }

    @ParameterizedTest
    @MethodSource("bodies")
    void bodiesAreSentAsTheyAre(String html, String text, boolean hasHtml, boolean hasText, WireMockRuntimeInfo wm)
            throws Exception {
        stubFor(post(urlEqualTo(SesTransport.SEND_PATH)).willReturn(aResponse().withStatus(200).withBody(OK)));
        MailMessage message = new MailMessage(MailAddress.of("newsletter@example.com"),
                List.of(MailAddress.of("anna@example.org")), List.of(), List.of(), null, "Hello", html, text, List.of());

        transport(wm, null).send(message);

        JsonNode body = MAPPER.readTree(requests().get(0).getBody()).at("/Content/Simple/Body");
        assertThat(body.has("Html")).isEqualTo(hasHtml);
        assertThat(body.has("Text")).isEqualTo(hasText);
        if (hasHtml) {
            assertThat(body.at("/Html/Data").asText()).isEqualTo(html);
            assertThat(body.at("/Html/Charset").asText()).isEqualTo("UTF-8");
        }
        if (hasText) {
            assertThat(body.at("/Text/Data").asText()).isEqualTo(text);
            assertThat(body.at("/Text/Charset").asText()).isEqualTo("UTF-8");
        }
    }

    @Test
    void unicodeSubjectAndBodiesRoundTrip(WireMockRuntimeInfo wm) throws Exception {
        mailer(wm).send(Mail.using("ses-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Grüße 😀").text("äöü ß 😀")
                .html("<p>Grüße 😀</p>").build());

        JsonNode simple = MAPPER.readTree(requests().get(0).getBody()).at("/Content/Simple");
        assertThat(simple.at("/Subject/Data").asText()).isEqualTo("Grüße 😀");
        assertThat(simple.at("/Subject/Charset").asText()).isEqualTo("UTF-8");
        assertThat(simple.at("/Body/Text/Data").asText()).isEqualTo("äöü ß 😀");
        assertThat(simple.at("/Body/Html/Data").asText()).isEqualTo("<p>Grüße 😀</p>");
    }

    @Test
    void eightThreadsSendThroughOneMailer(WireMockRuntimeInfo wm) throws Exception {
        Mailer mailer = mailer(wm);
        byte[] bytes = new byte[1024];
        new java.util.Random(7).nextBytes(bytes);
        Path file = Files.write(dir.resolve("blob.bin"), bytes);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                int thread = t;
                results.add(pool.submit(() -> {
                    for (int i = 0; i < 5; i++) {
                        mailer.send(Mail.using("ses-main").from("newsletter@example.com").to("anna@example.org")
                                .subject("Mail " + thread + "-" + i).text("Plain").attach(file).build());
                    }
                    return null;
                }));
            }
            for (Future<?> result : results) {
                result.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        List<LoggedRequest> sent = requests();
        assertThat(sent).hasSize(40);
        for (LoggedRequest request : sent) {
            assertThat(request.getHeader("Authorization")).isEqualTo(recomputed(request, null));
            JsonNode part = MAPPER.readTree(request.getBody()).at("/Content/Simple/Attachments/0");
            assertThat(Base64.getDecoder().decode(part.get("RawContent").asText())).isEqualTo(bytes);
        }
    }
}
