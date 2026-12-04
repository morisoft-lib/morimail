package de.morisoft.morimail.gmail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailMessage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A value of the mail model must never add a header line or a part to the written message, and a
 * value that cannot be written is refused with a message that names the field and not the value.
 */
class MimeSecurityTest {

    private static final String HOSTILE = "x\r\nBcc: evil@example.org";
    private static final List<MailAddress> TO = List.of(MailAddress.of("anna@example.org"));
    private static final Path UNUSED = Path.of("unused.bin");

    @TempDir
    Path dir;

    private static MailMessage message(MailAddress from, List<MailAddress> to, String subject, String html, String text,
            List<Attachment> attachments) {
        return new MailMessage(from, to, List.of(), List.of(MailAddress.of("dora@example.org")), null, subject, html,
                text, attachments);
    }

    @Test
    void hostileSubjectNameAndFileNameAddNeitherHeaderNorPart() throws Exception {
        Path file = Files.write(Files.createTempFile(dir, "attachment", ".bin"), new byte[] {1, 2, 3});
        MailMessage message = message(MailAddress.of("newsletter@example.com", HOSTILE),
                List.of(MailAddress.of("anna@example.org", HOSTILE)), HOSTILE, null, "Hello",
                List.of(new Attachment(HOSTILE, "application/pdf", file, null)));

        byte[] written = MimeWriter.write(message, MimeWriterTest.NOW);

        assertThat(MimeWriterTest.raw(written)).doesNotContain("\r\nBcc: evil");
        MimeReader.Part part = MimeReader.parse(written);
        assertThat(part.headerNames()).containsExactly("Date", "MIME-Version", "From", "To", "Bcc", "Subject",
                "Content-Type");
        assertThat(part.headers("Bcc")).containsExactly("dora@example.org");
        assertThat(part.children()).hasSize(2);
        assertThat(part.decoded("Subject")).isEqualTo(HOSTILE);
        assertThat(part.decoded("From")).isEqualTo(HOSTILE + " <newsletter@example.com>");
        assertThat(part.decoded("To")).isEqualTo(HOSTILE + " <anna@example.org>");
        MimeReader.Part attachment = part.children().get(1);
        assertThat(attachment.headerNames()).containsExactly("Content-Type", "Content-Disposition",
                "Content-Transfer-Encoding");
        assertThat(attachment.parameters()).containsEntry("filename", HOSTILE).containsEntry("name", HOSTILE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "a\tb", "a\u007fb", "a\u0085b", "a b"})
    void controlCharactersInTheSubjectAreEncoded(String subject) throws Exception {
        byte[] written = MimeWriter.write(message(MimeWriterTest.FROM, TO, subject, null, "Hello", List.of()),
                MimeWriterTest.NOW);

        MimeReader.Part part = MimeReader.parse(written);
        assertThat(part.header("Subject")).startsWith("=?UTF-8?B?");
        assertThat(part.decoded("Subject")).isEqualTo(subject);
    }

    @Test
    void aBodyLineThatLooksLikeADelimiterAddsNoPart() throws Exception {
        String body = "before\n--morimail-0000\n--morimail-0000--\nafter";

        MimeReader.Part part = MimeReader.parse(MimeWriter.write(
                message(MimeWriterTest.FROM, TO, "Hi", "<p>" + body + "</p>", body, List.of()), MimeWriterTest.NOW));

        assertThat(part.children()).hasSize(2);
        assertThat(part.children().get(0).text()).isEqualTo(body.replace("\n", "\r\n"));
    }

    record Case(String name, MailMessage message, String value) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static Attachment attachment(String name, String type, String id) {
        return new Attachment(name, type, UNUSED, id);
    }

    private static Case withAttachment(String name, Attachment attachment, String value) {
        return new Case(name, message(MimeWriterTest.FROM, TO, "Hi", null, "Hello", List.of(attachment)), value);
    }

    static Stream<Case> unwritable() {
        return Stream.of(
                new Case("email with a line break",
                        message(MimeWriterTest.FROM, List.of(MailAddress.of("a\r\nb@example.org")), "Hi", null,
                                "Hello", List.of()), "a\r\nb"),
                new Case("non-ASCII email",
                        message(MimeWriterTest.FROM, List.of(MailAddress.of("änna@example.org")), "Hi", null,
                                "Hello", List.of()), "änna"),
                new Case("email with two at signs",
                        message(MimeWriterTest.FROM, List.of(MailAddress.of("a@b@example.org")), "Hi", null,
                                "Hello", List.of()), "a@b@example.org"),
                new Case("sender with a space",
                        message(MailAddress.of("new sletter@example.com"), TO, "Hi", null, "Hello", List.of()),
                        "new sletter"),
                withAttachment("content type with a parameter", attachment("a.txt", "text/plain; name=x", null),
                        "name=x"),
                withAttachment("content type with a line break", attachment("a.txt", "text/plain\r\nBcc: x", null),
                        "Bcc: x"),
                withAttachment("content ID with NUL", attachment("a.png", "image/png", "a\u0000b"), "a\u0000b"),
                withAttachment("content ID with a space", attachment("a.png", "image/png", "a b"), "a b"),
                withAttachment("content ID with an angle bracket", attachment("a.png", "image/png", "a>b"), "a>b"),
                withAttachment("content ID of 251 characters", attachment("a.png", "image/png", "c".repeat(251)),
                        "c".repeat(251)),
                withAttachment("file name too long to write", attachment("ä".repeat(300), "text/plain", null),
                        "ä".repeat(300)),
                new Case("no text and no HTML",
                        message(MimeWriterTest.FROM, TO, "Hi", null, null, List.of()), ""));
    }

    @ParameterizedTest
    @MethodSource("unwritable")
    void unwritableValuesAreRefusedWithoutTheValue(Case unwritable) {
        InvalidMailException refused = assertThrows(InvalidMailException.class,
                () -> MimeWriter.checkWritable(unwritable.message()));

        assertThat(refused.getMessage()).isNotBlank().doesNotContain("@");
        if (!unwritable.value().isEmpty()) {
            assertThat(refused.getMessage()).doesNotContain(unwritable.value());
        }
        assertThatThrownBy(() -> MimeWriter.write(unwritable.message(), MimeWriterTest.NOW))
                .isInstanceOf(InvalidMailException.class).hasMessage(refused.getMessage());
    }
}
