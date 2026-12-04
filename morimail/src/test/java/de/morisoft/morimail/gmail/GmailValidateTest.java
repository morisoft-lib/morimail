package de.morisoft.morimail.gmail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.morisoft.morimail.Attachment;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.Mail;
import de.morisoft.morimail.MailAccount;
import de.morisoft.morimail.MailAddress;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.MailMessage;
import de.morisoft.morimail.Mailer;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Gmail limits in {@code validate}: each at its boundary and one step past it, all before a token request. */
class GmailValidateTest {

    private static final long LIMIT = 36_700_160L;
    private static final String GUARD_MESSAGE = "the message is more than " + LIMIT
            + " bytes after MIME encoding; Gmail takes at most " + LIMIT;

    @TempDir
    Path dir;

    private final StubTokenProvider stub = new StubTokenProvider("t1", "t2");
    private final GmailTransport transport = (GmailTransport) new GmailTransportProvider()
            .create(Map.<String, Object>of("baseUrl", "http://127.0.0.1:9"), stub);
    private final Mailer mailer = Mailer.of(MailAccount.builder("gmail-test").transport("gmail").auth(stub)
            .option("baseUrl", "http://127.0.0.1:9").build());

    private Path sparse(String name, long size) throws IOException {
        Path file = dir.resolve(name);
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "rw")) {
            raf.setLength(size);
        }
        return file;
    }

    private static List<MailAddress> addresses(String prefix, int count) {
        List<MailAddress> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(MailAddress.of(prefix + i + "@example.org"));
        }
        return list;
    }

    private static MailMessage message(List<MailAddress> to, List<MailAddress> cc, List<MailAddress> bcc,
            String subject, List<Attachment> attachments) {
        return new MailMessage(MailAddress.of("newsletter@example.com"), to, cc, bcc, null, subject, null,
                "Hi", attachments);
    }

    private static MailMessage withTo(MailAddress to) {
        return message(List.of(to), List.of(), List.of(), "Hello", List.of());
    }

    private static MailMessage withAttachment(Path file) {
        return message(List.of(MailAddress.of("anna@example.org")), List.of(), List.of(), "Hello",
                List.of(new Attachment("data.bin", "application/octet-stream", file, null)));
    }

    private static Mail mailOf(MailMessage m) throws InvalidMailException {
        Mail.Builder builder = Mail.using("gmail-test").from(m.from()).to(m.to().toArray(new MailAddress[0]))
                .cc(m.cc().toArray(new MailAddress[0])).bcc(m.bcc().toArray(new MailAddress[0]))
                .subject(m.subject()).text(m.text());
        for (Attachment attachment : m.attachments()) {
            builder.attach(attachment);
        }
        return builder.build();
    }

    /** Refused by validate with this exact text, which holds no address, and no token was asked for. */
    private void assertRefused(MailMessage m, String text) {
        assertThatThrownBy(() -> transport.validate(m))
                .isExactlyInstanceOf(InvalidMailException.class)
                .hasMessage(text);
        assertThat(stub.accessCalls()).isZero();
    }

    /** As above through Mailer.send, the way a consumer meets it. */
    private void assertRefusedBySend(MailMessage m, String text) throws MailException {
        Mail mail = mailOf(m);
        assertThatThrownBy(() -> mailer.send(mail))
                .isExactlyInstanceOf(InvalidMailException.class)
                .hasMessage(text)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("@"));
        assertThat(stub.accessCalls()).isZero();
        assertThat(stub.freshCalls()).isZero();
    }

    @Test
    void fiveHundredRecipientsPassAndFiveHundredAndOneFail() throws MailException {
        MailMessage ok = message(addresses("to", 200), addresses("cc", 200), addresses("bcc", 100), "Hello", List.of());
        MailMessage tooMany = message(addresses("to", 201), addresses("cc", 200), addresses("bcc", 100), "Hello",
                List.of());

        assertThatCode(() -> transport.validate(ok)).doesNotThrowAnyException();
        assertRefused(tooMany, "Gmail takes at most 500 recipients (to, cc and bcc) per message; this message has 501");
        assertRefusedBySend(tooMany, "Gmail takes at most 500 recipients (to, cc and bcc) per message; this message has 501");
    }

    @Test
    void aSubjectOf998CharactersPassesAnd999Fails() throws MailException {
        MailMessage ok = message(List.of(MailAddress.of("anna@example.org")), List.of(), List.of(), "x".repeat(998),
                List.of());
        MailMessage tooLong = message(List.of(MailAddress.of("anna@example.org")), List.of(), List.of(),
                "x".repeat(999), List.of());
        String text = "the subject has more than 998 characters, Gmail takes at most 998";

        assertThatCode(() -> transport.validate(ok)).doesNotThrowAnyException();
        assertRefused(tooLong, text);
        assertRefusedBySend(tooLong, text);
        assertThat(text).doesNotContain("@");
    }

    @Test
    void valuesTheWriterRefusesAreRefusedByNameWithoutTheValue() throws IOException {
        Path file = sparse("a.bin", 10);
        List<MailMessage> refused = List.of(
                message(List.of(MailAddress.of("anna@example.org")), List.of(), List.of(), "Hello",
                        List.of(new Attachment("x.txt", "text/plain; name=x", file, null))),
                withTo(MailAddress.of("anna\r\nBcc: evil@example.org")),
                withTo(MailAddress.of("änna@example.org")),
                message(List.of(MailAddress.of("anna@example.org")), List.of(), List.of(), "Hello",
                        List.of(new Attachment("ä".repeat(300) + ".txt", "text/plain", file, null))));

        for (MailMessage m : refused) {
            assertThatThrownBy(() -> transport.validate(m))
                    .isExactlyInstanceOf(InvalidMailException.class)
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain("@").doesNotContain("evil"));
        }
        assertThat(stub.accessCalls()).isZero();
    }

    @Test
    void anAttachmentThatCannotFitIsRefusedBeforeAnyFileIsRead() throws IOException, MailException {
        MailMessage big = withAttachment(sparse("big.bin", 27_000_000L));

        assertRefused(big, GUARD_MESSAGE);
        assertRefusedBySend(big, GUARD_MESSAGE);
    }

    /** The largest file size whose base64 body has at most this many bytes. */
    private static long sizeWithAtMost(long bodyBytes) {
        long low = 0;
        long high = bodyBytes;
        while (low < high) {
            long mid = (low + high + 1) / 2;
            if (MimeWriter.base64Length(mid) <= bodyBytes) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    private long writtenLengthWithEmptyAttachment() throws IOException, InvalidMailException {
        return MimeWriter.write(withAttachment(sparse("empty.bin", 0)), Instant.now()).length;
    }

    @Test
    void theExactEncodedLengthDecidesJustUnderTheLimit() throws IOException, InvalidMailException {
        long empty = writtenLengthWithEmptyAttachment();
        long size = sizeWithAtMost(LIMIT - empty - 20);
        MailMessage m = withAttachment(sparse("under.bin", size));

        long written = MimeWriter.write(m, Instant.now()).length;
        assertThat(LIMIT - written).isBetween(14L, 100L);
        assertThatCode(() -> transport.validate(m)).doesNotThrowAnyException();
        assertThat(stub.accessCalls()).isZero();
    }

    @Test
    void theExactEncodedLengthDecidesJustOverTheLimit() throws IOException, InvalidMailException {
        long empty = writtenLengthWithEmptyAttachment();
        long size = sizeWithAtMost(LIMIT - empty + 20) + 1;
        MailMessage m = withAttachment(sparse("over.bin", size));

        long written = MimeWriter.write(m, Instant.now()).length;
        assertThat(written - LIMIT).isBetween(1L, 200L);
        // The Date header can differ by a byte between the two writes, so the exact count is not asserted.
        assertThatThrownBy(() -> transport.validate(m))
                .isExactlyInstanceOf(InvalidMailException.class)
                .satisfies(e -> assertThat(e.getMessage())
                        .matches("the message is \\d+ bytes after MIME encoding; Gmail takes at most " + LIMIT)
                        .doesNotContain("@"));
        assertThat(stub.accessCalls()).isZero();
    }

    @Test
    void anAttachmentDeletedAfterBuildIsRefusedByName() throws IOException, MailException {
        Path file = dir.resolve("report.pdf");
        Files.write(file, new byte[] {1, 2, 3});
        Mail mail = Mail.using("gmail-test").from("newsletter@example.com").to("anna@example.org")
                .subject("Hello").text("Hi").attach(file).build();
        Files.delete(file);

        assertThatThrownBy(() -> mailer.send(mail))
                .isExactlyInstanceOf(InvalidMailException.class)
                .hasMessage("attachment report.pdf cannot be read");
        assertThat(stub.accessCalls()).isZero();
    }
}
