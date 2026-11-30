package de.morisoft.morimail.ses;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.Mail;
import de.morisoft.morimail.MailAccount;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.Mailer;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The SES limits in {@code validate}: each at its boundary and one step past it. */
@WireMockTest
class SesValidateTest {

    /** A file of this size gives, with a 16 KiB allowance, exactly 40,000,000 bytes with a 4-character text. */
    private static final long FILE_FOR_THE_LIMIT = 29_987_709L;

    @TempDir
    Path dir;

    private final SesTransport transport = (SesTransport) new SesTransportProvider().create(
            Map.<String, Object>of("region", "eu-central-1", "accessKeyId", "AKIAIOSFODNN7EXAMPLE",
                    "secretAccessKey", "test-secret"), null);

    private Path sparse(String name, long size) throws IOException {
        Path file = dir.resolve(name);
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "rw")) {
            raf.setLength(size);
        }
        return file;
    }

    private static MailMessage message(List<MailAddress> to, List<MailAddress> cc, List<MailAddress> bcc,
            MailAddress from, MailAddress replyTo, String html, String text, List<Attachment> attachments) {
        return new MailMessage(from, to, cc, bcc, replyTo, "Hello", html, text, attachments);
    }

    private static MailMessage withAttachments(String html, String text, Attachment... attachments) {
        return message(List.of(MailAddress.of("anna@example.org")), List.of(), List.of(),
                MailAddress.of("newsletter@example.com"), null, html, text, List.of(attachments));
    }

    private static Attachment file(String name, String type, Path path) {
        return new Attachment(name, type, path, null);
    }

    private static List<MailAddress> addresses(String prefix, int count) {
        List<MailAddress> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(MailAddress.of(prefix + i + "@example.org"));
        }
        return list;
    }

    /** Rejected with exactly this text, and the text holds no address. */
    private void assertRejected(MailMessage message, String text) {
        assertThatThrownBy(() -> transport.validate(message))
                .isExactlyInstanceOf(InvalidMailException.class)
                .hasMessage(text)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("@"));
    }

    @Test
    void blockedExtensionListMatchesTheAwsPage() {
        assertThat(SesTransport.BLOCKED_EXTENSIONS).hasSize(90).contains("exe", "js", "vsmacros", "msh2xml");
    }

    @Test
    void estimateAtTheLimitPassesAndOneByteMoreFails() throws Exception {
        Attachment data = file("data.bin", "application/octet-stream", sparse("data.bin", FILE_FOR_THE_LIMIT));

        assertThatCode(() -> transport.validate(withAttachments(null, "abcd", data))).doesNotThrowAnyException();
        assertRejected(withAttachments(null, "abcde", data),
                "estimated message size 40000001 bytes is above the SES limit of 40000000 bytes after base64"
                        + " (attachments: data.bin)");
    }

    @Test
    void htmlAndTextBothCount() throws Exception {
        Attachment data = file("data.bin", "application/octet-stream", sparse("data.bin", FILE_FOR_THE_LIMIT));

        assertThatCode(() -> transport.validate(withAttachments("ab", "ab", data))).doesNotThrowAnyException();
        assertRejected(withAttachments("abc", "ab", data),
                "estimated message size 40000001 bytes is above the SES limit of 40000000 bytes after base64"
                        + " (attachments: data.bin)");
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "1, 4", "2, 4", "3, 4", "4, 8", "30000000000, 40000000000"})
    void base64SizeIsExactInLongArithmetic(long size, long expected) {
        assertThat(SesTransport.base64Size(size)).isEqualTo(expected);
    }

    @Test
    void fiftyRecipientsPassAndFiftyOneFail() {
        MailAddress from = MailAddress.of("newsletter@example.com");
        MailMessage fifty = message(addresses("t", 20), addresses("c", 20), addresses("b", 10), from, null, null, "x",
                List.of());
        MailMessage fiftyOne = message(addresses("t", 20), addresses("c", 20), addresses("b", 11), from, null, null,
                "x", List.of());

        assertThatCode(() -> transport.validate(fifty)).doesNotThrowAnyException();
        assertRejected(fiftyOne,
                "SES takes at most 50 recipients per message (To, Cc and Bcc together); this mail has 51");
    }

    @Test
    void fileNameOf255PassesAnd256Fails() throws Exception {
        Path path = sparse("f.bin", 3);
        String ok = "a".repeat(251) + ".txt";
        String tooLong = "a".repeat(252) + ".txt";

        assertThatCode(() -> transport.validate(withAttachments(null, "x", file(ok, "text/plain", path))))
                .doesNotThrowAnyException();
        assertRejected(withAttachments(null, "x", file(tooLong, "text/plain", path)),
                "attachment " + tooLong + ": the file name has 256 characters; SES takes at most 255");
    }

    @Test
    void contentTypeOf78PassesAnd79Fails() throws Exception {
        Path path = sparse("f.bin", 3);
        String ok = "application/" + "x".repeat(66);
        String tooLong = "application/" + "x".repeat(67);

        assertThatCode(() -> transport.validate(withAttachments(null, "x", file("f.bin", ok, path))))
                .doesNotThrowAnyException();
        assertRejected(withAttachments(null, "x", file("f.bin", tooLong, path)),
                "attachment f.bin: the content type has 79 characters; SES takes at most 78");
    }

    @Test
    void contentIdOf78PassesAnd79Fails() throws Exception {
        Path path = sparse("logo.png", 3);

        assertThatCode(() -> transport.validate(withAttachments("<img src=\"cid:x\">", "x",
                new Attachment("logo.png", "image/png", path, "x".repeat(78))))).doesNotThrowAnyException();
        assertRejected(withAttachments("<img src=\"cid:x\">", "x",
                new Attachment("logo.png", "image/png", path, "x".repeat(79))),
                "attachment logo.png: the content ID has 79 characters; SES takes at most 78");
    }

    @ParameterizedTest
    @CsvSource({"virus.exe, exe", "SCRIPT.JS, js", "report.final.Ps1, ps1", "macro.vsmacros, vsmacros"})
    void blockedExtensionIsRejected(String name, String extension) throws Exception {
        Path path = sparse("f.bin", 3);

        assertRejected(withAttachments(null, "x", file(name, "application/octet-stream", path)),
                "attachment " + name + ": SES does not accept the file extension ." + extension
                        + " (AWS list of unsupported attachment types)");
    }

    @ParameterizedTest
    @ValueSource(strings = {"report.pdf", "README", "trailing.", "archive.exe.txt", ".gitignore.txt"})
    void allowedNamesPass(String name) throws Exception {
        Path path = sparse("f.bin", 0);

        assertThatCode(() -> transport.validate(withAttachments(null, "x", file(name, "text/plain", path))))
                .doesNotThrowAnyException();
    }

    @Test
    void mailWithoutAttachmentsPasses() {
        assertThatCode(() -> transport.validate(withAttachments("<p>hi</p>", "hi"))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({"from, from", "to, to[1]", "cc, cc[0]", "bcc, bcc[0]", "replyTo, replyTo"})
    void nonAsciiLocalPartIsRejectedByFieldAndIndex(String where, String field) {
        MailAddress bad = MailAddress.of("jürgen@example.org");
        MailAddress good = MailAddress.of("anna@example.org");
        MailAddress from = where.equals("from") ? bad : MailAddress.of("newsletter@example.com");
        List<MailAddress> to = where.equals("to") ? List.of(good, bad) : List.of(good);
        List<MailAddress> cc = where.equals("cc") ? List.of(bad) : List.of();
        List<MailAddress> bcc = where.equals("bcc") ? List.of(bad) : List.of();
        MailAddress replyTo = where.equals("replyTo") ? bad : null;

        assertRejected(message(to, cc, bcc, from, replyTo, null, "x", List.of()),
                field + ": SES takes only ASCII characters in the local part of an address");
        assertThatThrownBy(() -> transport.validate(message(to, cc, bcc, from, replyTo, null, "x", List.of())))
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("jürgen"));
    }

    @Test
    void nonAsciiDomainIsLeftToSes() {
        MailMessage message = message(List.of(MailAddress.of("anna@bücher.example.org")), List.of(), List.of(),
                MailAddress.of("newsletter@example.com"), null, null, "x", List.of());

        assertThatCode(() -> transport.validate(message)).doesNotThrowAnyException();
    }

    @Test
    void unreadableFileIsNamed() throws Exception {
        Path path = sparse("data.bin", 3);
        Attachment data = file("data.bin", "application/octet-stream", path);
        Files.delete(path);

        assertRejected(withAttachments(null, "x", data), "attachment data.bin cannot be read");
    }

    @Test
    void mailerRejectsBeforeAnyRequest(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlMatching(".*")).willReturn(aResponse().withStatus(200)));
        Mailer mailer = Mailer.of(MailAccount.builder("ses-main").transport("ses")
                .option("region", "eu-central-1")
                .option("accessKeyId", "AKIAIOSFODNN7EXAMPLE")
                .option("secretAccessKey", "test-secret")
                .option("baseUrl", wm.getHttpBaseUrl())
                .build());
        Path exe = Files.write(dir.resolve("virus.exe"), new byte[] {1, 2, 3});
        Mail mail = Mail.using("ses-main").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Plain").attach(exe, "application/octet-stream").build();

        assertThatThrownBy(() -> mailer.send(mail)).isInstanceOf(InvalidMailException.class)
                .hasMessageContaining("virus.exe");
        assertThat(findAll(postRequestedFor(urlMatching(".*")))).isEmpty();
    }
}
