package de.morisoft.morimail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Sends real mail through Amazon SES (the SES v2 SendEmail call), signed with an IAM access key.
 * The owner runs it; the default build excludes it by its {@code live} tag, so it never runs in
 * {@code verify} or in CI. It sends four mails to one recipient, one request with a wrong key that
 * must be refused, and two optional probes.
 *
 * <p>How to run it: copy the variables below into {@code .env}, then
 *
 * <pre>
 * set -a; . ./.env; set +a
 * ./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest
 * </pre>
 *
 * <p>Environment variables:
 *
 * <ul>
 *   <li>{@code MORIMAIL_DEV_SES_REGION} (required): the SES region of the sending identity, for
 *       example {@code eu-central-1}.
 *   <li>{@code MORIMAIL_DEV_SES_ACCESS_KEY_ID} and {@code MORIMAIL_DEV_SES_SECRET_ACCESS_KEY}
 *       (required): an IAM access key that may call {@code ses:SendEmail}.
 *   <li>{@code MORIMAIL_DEV_SES_SESSION_TOKEN} (optional): the session token, when the access key
 *       is temporary.
 *   <li>{@code MORIMAIL_DEV_SES_FROM} (required): a sender address that SES has verified.
 *   <li>{@code MORIMAIL_DEV_SES_TO} (required): the recipient; while the account is in the SES
 *       sandbox it must be verified too.
 *   <li>{@code MORIMAIL_DEV_SES_UNVERIFIED_FROM} (optional): an address SES has not verified;
 *       enables the unverified-sender probe, which expects a {@link PermanentMailException}.
 *   <li>{@code MORIMAIL_DEV_SES_SIZE_PROBE} (optional): any value enables the 30 MB probe, which
 *       sends one mail with a 29,980,000-byte attachment and prints the seconds it took.
 * </ul>
 *
 * <p>With none of the five required variables set, the whole class is skipped, so the documented
 * {@code -Plive} run for Microsoft Graph stays green without an SES account. With some but not all
 * set, the class fails before any network call and names every missing variable.
 *
 * <p>What the owner checks, case by case:
 *
 * <ul>
 *   <li>plain: the mail arrives with an HTML part and a text part.
 *   <li>umlaut: the subject shows its umlauts, and the sender name (68 UTF-8 bytes, sent as two
 *       encoded-words) shows as the one original name.
 *   <li>pdf: the attached PDF opens.
 *   <li>inline: the blue square shows inside the mail, not as a separate attachment, in Outlook and
 *       Gmail where available.
 *   <li>bad-signature: one line with the HTTP status, the error type and the request id.
 * </ul>
 *
 * <p>Every case prints exactly one line, {@code live ses <case>: accepted} or {@code live ses
 * <case>: <ExceptionClass>: <message>}. No line holds a key, a secret, a token, a signature, an
 * account id, an ARN or an address, so the output can go into a report as it is.
 *
 * <p>The SES sandbox allows 1 mail per second, so each case waits 1.1 seconds before it starts. Not
 * shared between threads.
 */
@Tag("live")
class LiveSesTest {

    private static String region;
    private static String accessKeyId;
    private static String secretAccessKey;
    private static String sessionToken;
    private static String from;
    private static String to;
    private static String unverifiedFrom;
    private static String sizeProbe;

    @TempDir
    Path tmp;

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? null : value;
    }

    @BeforeAll
    static void readEnvironment() {
        region = env("MORIMAIL_DEV_SES_REGION");
        accessKeyId = env("MORIMAIL_DEV_SES_ACCESS_KEY_ID");
        secretAccessKey = env("MORIMAIL_DEV_SES_SECRET_ACCESS_KEY");
        sessionToken = env("MORIMAIL_DEV_SES_SESSION_TOKEN");
        from = env("MORIMAIL_DEV_SES_FROM");
        to = env("MORIMAIL_DEV_SES_TO");
        unverifiedFrom = env("MORIMAIL_DEV_SES_UNVERIFIED_FROM");
        sizeProbe = env("MORIMAIL_DEV_SES_SIZE_PROBE");

        List<String> missing = new ArrayList<>();
        if (region == null) {
            missing.add("MORIMAIL_DEV_SES_REGION");
        }
        if (accessKeyId == null) {
            missing.add("MORIMAIL_DEV_SES_ACCESS_KEY_ID");
        }
        if (secretAccessKey == null) {
            missing.add("MORIMAIL_DEV_SES_SECRET_ACCESS_KEY");
        }
        if (from == null) {
            missing.add("MORIMAIL_DEV_SES_FROM");
        }
        if (to == null) {
            missing.add("MORIMAIL_DEV_SES_TO");
        }
        Assumptions.assumeTrue(missing.size() < 5,
                "MORIMAIL_DEV_SES_* is not set; the SES live test is skipped");
        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                    "Live SES test: missing environment variables: " + String.join(", ", missing));
        }
    }

    /** The SES sandbox allows 1 mail per second; a throttled send would fail a case for no code reason. */
    @BeforeEach
    void pace() throws InterruptedException {
        Thread.sleep(1_100);
    }

    private static Mailer mailer(String secretForRequest) {
        MailAccount.Builder account = MailAccount.builder("live-ses").transport("ses")
                .option("region", region)
                .option("accessKeyId", accessKeyId)
                .option("secretAccessKey", secretForRequest);
        if (sessionToken != null) {
            account.option("sessionToken", sessionToken);
        }
        return Mailer.of(account.build());
    }

    private static String describe(Exception e) {
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    private static void line(String caseName, String outcome) {
        System.out.println("live ses " + caseName + ": " + outcome);
    }

    /** Sends the mail with the real key and prints one line; a failure is printed and rethrown. */
    private static void sendAndReport(String caseName, Mail mail) throws MailException {
        try {
            mailer(secretAccessKey).send(mail);
        } catch (MailException | RuntimeException e) {
            line(caseName, describe(e));
            throw e;
        }
        line(caseName, "accepted");
    }

    private static byte[] tinyPng() throws IOException {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                image.setRGB(x, y, 0x2060c0);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    void sendsPlainMailWithHtmlAndText() throws MailException {
        Mail mail = Mail.using("live-ses").from(from).to(to)
                .subject("morimail SES live test, HTML and text")
                .html("<p>This is the <b>HTML</b> part of the morimail SES live test.</p>")
                .text("This is the text part of the morimail SES live test.").build();
        sendAndReport("plain", mail);
    }

    @Test
    void sendsUmlautSubjectAndDisplayName() throws MailException {
        MailAddress sender = MailAddress.of(from, "Jürgen Müller-Lüdenscheidt, morimail SES Grüße äöü ÄÖÜ ß");
        Mail mail = Mail.using("live-ses").from(sender).to(to)
                .subject("morimail SES Grüße: äöü ÄÖÜ ß")
                .text("Grüße aus dem morimail SES live test: äöü ÄÖÜ ß").build();
        sendAndReport("umlaut", mail);
    }

    @Test
    void sendsPdfAttachment() throws MailException {
        Path pdf = Path.of(System.getProperty("basedir", "."))
                .resolve("../morimail-sample-serial/example-campaign/attachments/info.pdf").normalize();
        Mail mail = Mail.using("live-ses").from(from).to(to)
                .subject("morimail SES live test, PDF attachment")
                .text("This mail carries a PDF attachment. Please open it.").attach(pdf).build();
        sendAndReport("pdf", mail);
    }

    @Test
    void sendsInlineImage() throws IOException, MailException {
        Path image = tmp.resolve("logo.png");
        Files.write(image, tinyPng());
        Mail mail = Mail.using("live-ses").from(from).to(to)
                .subject("morimail SES live test, inline image")
                .html("<p>The blue square below should show inside this mail, not as a separate attachment.</p>"
                        + "<p><img src=\"cid:logo\" alt=\"morimail test image\"></p>")
                .inline(image, "logo").build();
        sendAndReport("inline", mail);
    }

    @Test
    void wrongSecretIsAuthRequired() throws MailException {
        char last = secretAccessKey.charAt(secretAccessKey.length() - 1);
        String wrong = secretAccessKey.substring(0, secretAccessKey.length() - 1) + (last == 'x' ? 'y' : 'x');
        Mail mail = Mail.using("live-ses").from(from).to(to).subject("morimail SES live test")
                .text("This mail must be refused: its signature is wrong.").build();
        try {
            mailer(wrong).send(mail);
        } catch (MailException e) {
            line("bad-signature", describe(e));
            assertThat(e).isInstanceOf(AuthRequiredException.class);
            return;
        }
        line("bad-signature", "accepted");
        fail("SES accepted a request signed with a wrong key");
    }

    @Test
    void unverifiedSenderProbe() throws InvalidMailException {
        Assumptions.assumeTrue(unverifiedFrom != null, "MORIMAIL_DEV_SES_UNVERIFIED_FROM is not set");
        Mail mail = Mail.using("live-ses").from(unverifiedFrom).to(to).subject("morimail SES live test")
                .text("This mail must be refused: its sender is not verified.").build();
        try {
            mailer(secretAccessKey).send(mail);
        } catch (MailException | RuntimeException e) {
            line("unverified-from", describe(e));
            assertThat(e).isInstanceOf(PermanentMailException.class);
            return;
        }
        line("unverified-from", "accepted");
        fail("SES accepted an unverified sender");
    }

    @Test
    void sizeProbe() throws IOException, MailException {
        Assumptions.assumeTrue(sizeProbe != null, "MORIMAIL_DEV_SES_SIZE_PROBE is not set");
        byte[] bytes = new byte[29_980_000];
        new Random(42).nextBytes(bytes);
        Path file = tmp.resolve("probe.bin");
        Files.write(file, bytes);
        Mail mail = Mail.using("live-ses").from(from).to(to).subject("morimail SES live test, size probe")
                .text("This mail carries a 29,980,000-byte attachment.").attach(file).build();
        Mailer mailer = mailer(secretAccessKey);
        mailer.validate(mail);
        long start = System.nanoTime();
        String outcome = "accepted";
        Exception failure = null;
        try {
            mailer.send(mail);
        } catch (MailException | RuntimeException e) {
            outcome = describe(e);
            failure = e;
        }
        long seconds = (System.nanoTime() - start) / 1_000_000_000L;
        line("size-probe", "29980000 bytes, " + outcome + ", after " + seconds + " s");
        if (failure instanceof MailException e) {
            throw e;
        }
        if (failure instanceof RuntimeException e) {
            throw e;
        }
    }
}
