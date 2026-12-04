package de.morisoft.morimail.gmail;

import static org.assertj.core.api.Assertions.assertThat;

import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.test.EncodedWordCases;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** Writes messages with {@link MimeWriter} and reads them back with the strict, independent {@link MimeReader}. */
class MimeWriterTest {

    static final Instant NOW = Instant.parse("2026-12-04T09:05:00Z");
    static final MailAddress FROM = MailAddress.of("newsletter@example.com", "Newsletter Team");

    static MailMessage message(List<MailAddress> to, String subject, String html, String text) {
        return new MailMessage(FROM, to, List.of(), List.of(), null, subject, html, text, List.of());
    }

    static MailMessage message(String subject, String html, String text) {
        return message(List.of(MailAddress.of("anna@example.org")), subject, html, text);
    }

    static String raw(byte[] written) {
        return new String(written, StandardCharsets.US_ASCII);
    }

    /** The header lines of a written message, up to the first empty line. */
    static List<String> headerLines(byte[] written) {
        List<String> lines = new ArrayList<>();
        for (String line : raw(written).split("\r\n", -1)) {
            if (line.isEmpty()) {
                break;
            }
            lines.add(line);
        }
        return lines;
    }

    @Test
    void tracerTextMailRoundTrips() throws Exception {
        MailMessage message = new MailMessage(FROM,
                List.of(MailAddress.of("anna@example.org"), MailAddress.of("ben@example.org", "Doe, Jane")),
                List.of(MailAddress.of("carl@example.org")), List.of(MailAddress.of("dora@example.org")),
                MailAddress.of("reply@example.com"), "Hello Anna", null, "Line 1\nLine 2", List.of());

        byte[] written = MimeWriter.write(message, NOW);
        MimeReader.Part part = MimeReader.parse(written);

        assertThat(part.headerNames()).containsExactly("Date", "MIME-Version", "From", "To", "Cc", "Bcc",
                "Reply-To", "Subject", "Content-Type", "Content-Transfer-Encoding");
        assertThat(part.header("Date")).isEqualTo("Fri, 4 Dec 2026 09:05:00 +0000");
        assertThat(part.header("MIME-Version")).isEqualTo("1.0");
        assertThat(part.header("From")).isEqualTo("Newsletter Team <newsletter@example.com>");
        assertThat(part.header("To")).isEqualTo("anna@example.org, \"Doe, Jane\" <ben@example.org>");
        assertThat(part.header("Cc")).isEqualTo("carl@example.org");
        assertThat(part.header("Bcc")).isEqualTo("dora@example.org");
        assertThat(part.header("Reply-To")).isEqualTo("reply@example.com");
        assertThat(part.header("Subject")).isEqualTo("Hello Anna");
        assertThat(part.header("Content-Type")).isEqualTo("text/plain; charset=UTF-8");
        assertThat(part.header("Content-Transfer-Encoding")).isEqualTo("base64");
        assertThat(part.text()).isEqualTo("Line 1\r\nLine 2");
        assertThat(part.header("Message-ID")).isNull();
        assertThat(part.header("Content-Length")).isNull();
    }

    @Test
    void dateIgnoresTheDefaultLocale() throws Exception {
        Locale saved = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            MimeReader.Part part = MimeReader.parse(MimeWriter.write(message("Hi", null, "x"), NOW));

            assertThat(part.header("Date")).isEqualTo("Fri, 4 Dec 2026 09:05:00 +0000");
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void htmlOnlyIsOneHtmlPart() throws Exception {
        MimeReader.Part part = MimeReader.parse(MimeWriter.write(message("Hi", "<p>Hello</p>", null), NOW));

        assertThat(part.contentType()).isEqualTo("text/html");
        assertThat(part.header("Content-Type")).isEqualTo("text/html; charset=UTF-8");
        assertThat(part.children()).isEmpty();
        assertThat(part.text()).isEqualTo("<p>Hello</p>");
    }

    @Test
    void textAndHtmlBecomeAlternative() throws Exception {
        byte[] written = MimeWriter.write(message("Hi", "<p>Hello</p>", "Hello"), NOW);
        MimeReader.Part part = MimeReader.parse(written);

        assertThat(part.contentType()).isEqualTo("multipart/alternative");
        assertThat(part.children()).hasSize(2);
        assertThat(part.children().get(0).contentType()).isEqualTo("text/plain");
        assertThat(part.children().get(0).text()).isEqualTo("Hello");
        assertThat(part.children().get(1).contentType()).isEqualTo("text/html");
        assertThat(part.children().get(1).text()).isEqualTo("<p>Hello</p>");
        assertThat(headerLines(written)).contains("Content-Type: multipart/alternative;")
                .anyMatch(line -> line.matches(" boundary=\"morimail-[0-9a-f-]{36}\""));
    }

    @Test
    void bodySizesAtTheBase64Edges() throws Exception {
        for (int size : new int[] {1, 2, 3, 56, 57, 58, 100_000}) {
            StringBuilder body = new StringBuilder();
            for (int i = 0; i < size; i++) {
                body.append((char) ('a' + i % 26));
            }

            MimeReader.Part part = MimeReader.parse(MimeWriter.write(message("Hi", null, body.toString()), NOW));

            assertThat(part.text()).as("size %d", size).isEqualTo(body.toString());
        }
    }

    @Test
    void nonAsciiSubjectIsFoldedEncodedWords() throws Exception {
        EncodedWordCases.Row row = EncodedWordCases.ROWS.get(3);
        byte[] written = MimeWriter.write(message(row.text(), null, "x"), NOW);

        List<String> lines = headerLines(written);
        int at = lines.indexOf("Subject:");
        assertThat(at).isPositive();
        assertThat(lines.get(at + 1)).isEqualTo(" " + row.words().get(0));
        assertThat(lines.get(at + 2)).isEqualTo(" " + row.words().get(1));
        assertThat(lines.get(at + 3)).startsWith("Content-Type:");
        assertThat(MimeReader.parse(written).decoded("Subject")).isEqualTo(row.text());
    }

    @Test
    void recipientDisplayNameIsEncodedLikeFrom() throws Exception {
        MailMessage message = message(List.of(MailAddress.of("anna@example.org", "Jürgen")), "Hi", null, "x");

        MimeReader.Part part = MimeReader.parse(MimeWriter.write(message, NOW));

        assertThat(part.header("To")).isEqualTo("=?UTF-8?B?SsO8cmdlbg==?= <anna@example.org>");
        assertThat(part.decoded("To")).isEqualTo("Jürgen <anna@example.org>");
    }

    @Test
    void fiveHundredRecipientsFoldWithinTheLimit() throws Exception {
        List<MailAddress> to = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            to.add(MailAddress.of("recipient" + i + "@example.org"));
        }

        byte[] written = MimeWriter.write(message(to, "Hi", null, "x"), NOW);

        assertThat(headerLines(written)).allMatch(line -> line.length() <= 76);
        String value = MimeReader.parse(written).header("To");
        assertThat(value.split(", ")).hasSize(500);
        assertThat(value).startsWith("recipient0@example.org, recipient1@example.org,");
    }

    @Test
    void asciiTextThatLooksEncodedIsEncoded() throws Exception {
        byte[] written = MimeWriter.write(message("=?UTF-8?B?SGk=?=", null, "x"), NOW);

        MimeReader.Part part = MimeReader.parse(written);

        assertThat(part.header("Subject")).doesNotContain("=?UTF-8?B?SGk=?=");
        assertThat(part.decoded("Subject")).isEqualTo("=?UTF-8?B?SGk=?=");
    }

    @Test
    void longAsciiSubjectFoldsAtSpaces() throws Exception {
        StringBuilder subject = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            subject.append(i == 0 ? "" : " ").append("word").append(i);
        }

        byte[] written = MimeWriter.write(message(subject.toString(), null, "x"), NOW);

        assertThat(headerLines(written)).allMatch(line -> line.length() <= 76);
        assertThat(headerLines(written).stream().filter(line -> line.startsWith(" word")).count()).isGreaterThan(1);
        assertThat(MimeReader.parse(written).header("Subject")).isEqualTo(subject.toString());
    }

    @Test
    void oneVeryLongWordSubjectIsEncoded() throws Exception {
        String subject = "a".repeat(998);

        byte[] written = MimeWriter.write(message(subject, null, "x"), NOW);

        assertThat(headerLines(written)).allMatch(line -> line.length() <= 76);
        assertThat(MimeReader.parse(written).decoded("Subject")).isEqualTo(subject);
    }

    @Test
    void encodedWordsMatchTheSharedCases() throws Exception {
        for (EncodedWordCases.Row row : EncodedWordCases.ROWS) {
            assertThat(MimeWriter.encodedWords(row.text())).isEqualTo(row.words());
        }
        assertThat(MimeWriter.encodedWords("")).isEmpty();
    }
}
