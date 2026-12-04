package de.morisoft.morimail;

import static org.junit.jupiter.api.Assertions.fail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.morisoft.morimail.google.GoogleCredentials;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Sends real mail through Gmail (the {@code users.messages.send} call), once for each of two ways
 * to log in: a Google Workspace service account with domain-wide delegation ("service-account")
 * and a refresh token for a personal Google account ("refresh-token"). The owner runs it; the
 * default build excludes it by its {@code live} tag, so it never runs in {@code verify} or in CI.
 *
 * <p>How to run it: copy the variables below into {@code .env}, then
 *
 * <pre>
 * set -a; . ./.env; set +a
 * ./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveGmailTest
 * </pre>
 *
 * <p>Environment variables (docs in {@code .env.sample} say where each value comes from):
 *
 * <ul>
 *   <li>{@code MORIMAIL_DEV_GMAIL_TO} (required for both modes): the recipient of every mail.
 *   <li>Service-account mode: {@code MORIMAIL_DEV_GMAIL_SA_KEY_FILE} (required): the JSON key file
 *       of the service account, kept outside this repository; {@code MORIMAIL_DEV_GMAIL_SA_SUBJECT}
 *       (required): the mailbox of the domain the service account acts for, and the sender;
 *       {@code MORIMAIL_DEV_GMAIL_SA_ALIAS_FROM} (optional): a send-as alias of that mailbox.
 *   <li>Refresh-token mode: {@code MORIMAIL_DEV_GMAIL_RT_CLIENT_ID}, {@code
 *       MORIMAIL_DEV_GMAIL_RT_CLIENT_SECRET} and {@code MORIMAIL_DEV_GMAIL_RT_REFRESH_TOKEN}
 *       (required): the OAuth client and the refresh token that the owner got with the scope
 *       {@code gmail.send}; {@code MORIMAIL_DEV_GMAIL_RT_FROM} (required): the address of that
 *       account, the sender (a token does not say which account it belongs to); {@code
 *       MORIMAIL_DEV_GMAIL_RT_ALIAS_FROM} (optional): a send-as alias of that account.
 *   <li>Optional, for both modes: {@code MORIMAIL_DEV_GMAIL_BCC} (a second mailbox for the Bcc
 *       case), {@code MORIMAIL_DEV_GMAIL_FOREIGN_FROM} (an address that is not the sender's),
 *       {@code MORIMAIL_DEV_GMAIL_SIZE_LADDER} (any value enables the size ladder) and {@code
 *       MORIMAIL_DEV_GMAIL_BLOCKED_TYPE} (a file extension such as {@code exe}).
 *   <li>Optional error rows: {@code MORIMAIL_DEV_GMAIL_RT_REVOKED_REFRESH_TOKEN} (a refresh token
 *       that was revoked), {@code MORIMAIL_DEV_GMAIL_SA_UNDELEGATED_KEY_FILE} (the key file of a
 *       service account without domain-wide delegation) and {@code
 *       MORIMAIL_DEV_GMAIL_SA_FOREIGN_SUBJECT} (a mailbox outside the domain).
 * </ul>
 *
 * <p>Skip rules: with no Gmail variable set at all, the whole class is skipped, so a {@code -Plive}
 * run for Microsoft Graph or SES stays green. A mode whose required variables are all unset is
 * skipped and the other mode still runs. A mode with some but not all of its required variables
 * set (the recipient counts) fails only its own cases, each before any network call, and names
 * every missing variable of that mode.
 *
 * <p>Cases, per mode: plain (HTML and text), umlaut (subject and a sender name long enough for two
 * encoded-words), attachment (the sample PDF as "Übersicht Q3.pdf"), inline (a generated 64 x 64
 * PNG as {@code cid:logo}), and, each behind its own variable, bcc, alias-from, foreign-from, the
 * size ladder and the blocked type. The error rows always run per mode: a changed client secret
 * (refresh token) and a throwaway private key under the real client email and key id (service
 * account); the revoked token, the missing delegation and the foreign mailbox run when their
 * variables are set.
 *
 * <p>What the owner checks. The {@code gmail.send} scope cannot read mail, so {@code accepted}
 * means only that Gmail answered with a 2xx: it says nothing about delivery, about what Gmail did
 * with a Bcc header or with the From line, or about the {@code Message-ID}. Where a case needs a
 * look, its line says what to check in the received copy ("Show original" in Gmail):
 *
 * <ul>
 *   <li>plain: HTML and text part arrive; the {@code Message-ID} is there and who set it.
 *   <li>umlaut: subject and sender name show their umlauts.
 *   <li>attachment: the PDF opens and keeps its file name with the umlaut.
 *   <li>inline: the blue square shows inside the mail, not as an attachment.
 *   <li>bcc: the Bcc mailbox received it, and the To copy has no Bcc header.
 *   <li>alias-from, foreign-from: the From line is kept, rewritten to the account address, or the
 *       send is refused (the line then says so). These cases never fail on Gmail's answer.
 *   <li>size ladder: five mails of about 5, 15, 25, 34 and 36 MB after encoding, all below the
 *       local limit of 36,700,160 bytes, so Gmail decides. Each step prints its outcome and the
 *       seconds it took; a failed step does not stop the next; the last line names the largest
 *       size accepted. The request timeout is 30 seconds, so the 36 MB step needs about 10 Mbit/s
 *       of upload; a timeout shows as {@code no response (HttpTimeoutException)}. The largest step
 *       holds about 100 MB in memory. Each step sends a real mail with a large attachment.
 *   <li>blocked type: a 1,024-byte file with the given extension; the outcome is printed and the
 *       case never fails on Gmail's answer.
 *   <li>error rows: one line with the category, the library's message (HTTP status, OAuth error
 *       or Gmail reason and status) and, for a transient answer, whether {@code Retry-After}
 *       came. For an auth-required answer the line says nothing about it, because the library
 *       reads that header only on transient answers. A row that Gmail accepts fails the test.
 * </ul>
 *
 * <p>Every case prints exactly one line, {@code live gmail <mode> <case>: <outcome>}, the size
 * ladder one per step and one last summary line. No line holds a key, a client ID, a project ID, a
 * token, an assertion, a secret, a file path or an address; an unexpected runtime exception prints
 * its class name only. The output can go into a report as it is. Not shared between threads.
 */
@Tag("live")
class LiveGmailTest {

    private enum Mode {
        SERVICE_ACCOUNT("service-account"),
        REFRESH_TOKEN("refresh-token");

        final String label;

        Mode(String label) {
            this.label = label;
        }
    }

    private enum State { ON, OFF, PARTIAL }

    private static final String TO = "MORIMAIL_DEV_GMAIL_TO";
    private static final String BCC = "MORIMAIL_DEV_GMAIL_BCC";
    private static final String SA_KEY_FILE = "MORIMAIL_DEV_GMAIL_SA_KEY_FILE";
    private static final String SA_SUBJECT = "MORIMAIL_DEV_GMAIL_SA_SUBJECT";
    private static final String SA_ALIAS_FROM = "MORIMAIL_DEV_GMAIL_SA_ALIAS_FROM";
    private static final String RT_CLIENT_ID = "MORIMAIL_DEV_GMAIL_RT_CLIENT_ID";
    private static final String RT_CLIENT_SECRET = "MORIMAIL_DEV_GMAIL_RT_CLIENT_SECRET";
    private static final String RT_REFRESH_TOKEN = "MORIMAIL_DEV_GMAIL_RT_REFRESH_TOKEN";
    private static final String RT_FROM = "MORIMAIL_DEV_GMAIL_RT_FROM";
    private static final String RT_ALIAS_FROM = "MORIMAIL_DEV_GMAIL_RT_ALIAS_FROM";
    private static final String FOREIGN_FROM = "MORIMAIL_DEV_GMAIL_FOREIGN_FROM";
    private static final String SIZE_LADDER = "MORIMAIL_DEV_GMAIL_SIZE_LADDER";
    private static final String BLOCKED_TYPE = "MORIMAIL_DEV_GMAIL_BLOCKED_TYPE";
    private static final String RT_REVOKED_REFRESH_TOKEN = "MORIMAIL_DEV_GMAIL_RT_REVOKED_REFRESH_TOKEN";
    private static final String SA_UNDELEGATED_KEY_FILE = "MORIMAIL_DEV_GMAIL_SA_UNDELEGATED_KEY_FILE";
    private static final String SA_FOREIGN_SUBJECT = "MORIMAIL_DEV_GMAIL_SA_FOREIGN_SUBJECT";

    private static final List<String> ALL_NAMES = List.of(TO, BCC, SA_KEY_FILE, SA_SUBJECT, SA_ALIAS_FROM,
            RT_CLIENT_ID, RT_CLIENT_SECRET, RT_REFRESH_TOKEN, RT_FROM, RT_ALIAS_FROM, FOREIGN_FROM, SIZE_LADDER,
            BLOCKED_TYPE, RT_REVOKED_REFRESH_TOKEN, SA_UNDELEGATED_KEY_FILE, SA_FOREIGN_SUBJECT);

    /** Encoded sizes of the ladder steps; the raw size is the target times 57 / 78 (base64 with CRLF lines). */
    private static final long[] LADDER_TARGETS = {5_000_000L, 15_000_000L, 25_000_000L, 34_000_000L, 36_000_000L};

    private static final Map<Mode, State> STATES = new EnumMap<>(Mode.class);
    private static final Map<Mode, List<String>> MISSING = new EnumMap<>(Mode.class);

    @TempDir
    Path tmp;

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? null : value;
    }

    /** Records, per mode, whether it is on, off or partly set. It throws nothing. */
    @BeforeAll
    static void readEnvironment() {
        boolean anySet = false;
        for (String name : ALL_NAMES) {
            anySet |= env(name) != null;
        }
        Assumptions.assumeTrue(anySet, "MORIMAIL_DEV_GMAIL_* is not set; the Gmail live test is skipped");
        classify(Mode.SERVICE_ACCOUNT, List.of(SA_KEY_FILE, SA_SUBJECT));
        classify(Mode.REFRESH_TOKEN, List.of(RT_CLIENT_ID, RT_CLIENT_SECRET, RT_REFRESH_TOKEN, RT_FROM));
    }

    private static void classify(Mode mode, List<String> required) {
        List<String> missing = new ArrayList<>();
        for (String name : required) {
            if (env(name) == null) {
                missing.add(name);
            }
        }
        if (missing.size() == required.size()) {
            STATES.put(mode, State.OFF);
            return;
        }
        if (env(TO) == null) {
            missing.add(TO);
        }
        MISSING.put(mode, missing);
        STATES.put(mode, missing.isEmpty() ? State.ON : State.PARTIAL);
    }

    /** Skips the case when the mode is off; fails it, before any network call, when the mode is partly set. */
    private static void requireMode(Mode mode) {
        State state = STATES.get(mode);
        Assumptions.assumeTrue(state != State.OFF, mode.label + " variables are not set");
        if (state == State.PARTIAL) {
            throw new IllegalStateException("Live Gmail test, " + mode.label
                    + ": missing environment variables: " + String.join(", ", MISSING.get(mode)));
        }
    }

    private static void assumeSet(String variable) {
        Assumptions.assumeTrue(env(variable) != null, variable + " is not set");
    }

    private static String account(Mode mode) {
        return "live-gmail-" + mode.label;
    }

    private static String sender(Mode mode) {
        return env(mode == Mode.SERVICE_ACCOUNT ? SA_SUBJECT : RT_FROM);
    }

    private static String aliasVariable(Mode mode) {
        return mode == Mode.SERVICE_ACCOUNT ? SA_ALIAS_FROM : RT_ALIAS_FROM;
    }

    private static GoogleCredentials credentials(Mode mode) {
        if (mode == Mode.SERVICE_ACCOUNT) {
            return GoogleCredentials.withServiceAccountKeyFile(Path.of(env(SA_KEY_FILE)), env(SA_SUBJECT));
        }
        return GoogleCredentials.withRefreshToken(env(RT_CLIENT_ID), env(RT_CLIENT_SECRET), env(RT_REFRESH_TOKEN));
    }

    private static Mailer mailer(Mode mode, TokenProvider auth) {
        return Mailer.of(MailAccount.builder(account(mode)).transport("gmail").auth(auth).build());
    }

    private static Mail.Builder mail(Mode mode, String from, String subject) {
        return Mail.using(account(mode)).from(from).to(env(TO)).subject(subject);
    }

    private static String describe(Exception e) {
        if (e instanceof TransientMailException t) {
            return "transient: " + t.getMessage() + " retry-after "
                    + t.retryAfter().map(d -> d.toSeconds() + "s").orElse("none");
        }
        if (e instanceof SenderRejectedException) {
            return "sender-rejected: " + e.getMessage();
        }
        if (e instanceof InvalidMailException) {
            return "invalid: " + e.getMessage();
        }
        if (e instanceof PermanentMailException) {
            return "permanent: " + e.getMessage();
        }
        if (e instanceof AuthRequiredException) {
            return "auth-required: " + e.getMessage();
        }
        return "error: " + e.getClass().getSimpleName();
    }

    private static String accepted(String check) {
        return check == null ? "accepted" : "accepted (check the received copy: " + check + ")";
    }

    private static void line(Mode mode, String caseName, String outcome) {
        System.out.println("live gmail " + mode.label + " " + caseName + ": " + outcome);
    }

    /** A runtime exception may hold a file path in its message, so the failure carries its class name only. */
    private static AssertionError stopped(RuntimeException e) {
        return new AssertionError("the Gmail live test stopped with " + e.getClass().getSimpleName()
                + "; the line above says which case");
    }

    /** Sends the mail and prints one line; a failure is printed and rethrown. */
    private static void sendAndReport(Mode mode, String caseName, Mail mail, String check) throws MailException {
        try {
            mailer(mode, credentials(mode)).send(mail);
        } catch (MailException e) {
            line(mode, caseName, describe(e));
            throw e;
        } catch (RuntimeException e) {
            line(mode, caseName, describe(e));
            throw stopped(e);
        }
        line(mode, caseName, accepted(check));
    }

    /** Sends the mail and returns the outcome, whatever Gmail answers. */
    private static String attempt(Mode mode, Mail mail, String check) {
        try {
            mailer(mode, credentials(mode)).send(mail);
        } catch (MailException | RuntimeException e) {
            return describe(e);
        }
        return accepted(check);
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

    private static void writeRandomBytes(Path file, long bytes) throws IOException {
        Random random = new Random(42);
        byte[] chunk = new byte[1 << 20];
        try (OutputStream out = Files.newOutputStream(file)) {
            long left = bytes;
            while (left > 0) {
                random.nextBytes(chunk);
                int n = (int) Math.min(chunk.length, left);
                out.write(chunk, 0, n);
                left -= n;
            }
        }
    }

    private static JsonNode readKeyFile(Path file) {
        try {
            return new ObjectMapper().readTree(Files.readAllBytes(file));
        } catch (IOException e) {
            throw new IllegalStateException("a service-account key file cannot be read");
        }
    }

    // ---- cases that must succeed ----

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sendsPlainMailWithHtmlAndText(Mode mode) throws Exception {
        requireMode(mode);
        Mail mail = mail(mode, sender(mode), "morimail Gmail live test, HTML and text")
                .html("<p>This is the <b>HTML</b> part of the morimail Gmail live test.</p>")
                .text("This is the text part of the morimail Gmail live test.").build();
        sendAndReport(mode, "plain", mail, "HTML and text part arrive; Message-ID present, and who set it");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sendsUmlautSubjectAndDisplayName(Mode mode) throws Exception {
        requireMode(mode);
        MailAddress from = MailAddress.of(sender(mode), "Jürgen Müller-Lüdenscheidt, Abteilung Größenprüfung");
        Mail mail = Mail.using(account(mode)).from(from).to(env(TO)).subject("Grüße aus morimail: äöü ÄÖÜ ß")
                .text("Grüße aus dem morimail Gmail live test: äöü ÄÖÜ ß").build();
        sendAndReport(mode, "umlaut", mail, "subject and sender name show their umlauts");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sendsPdfAttachmentWithUmlautName(Mode mode) throws Exception {
        requireMode(mode);
        Path pdf = Path.of(System.getProperty("basedir", "."))
                .resolve("../morimail-sample-serial/example-campaign/attachments/info.pdf").normalize();
        Mail mail = mail(mode, sender(mode), "morimail Gmail live test, PDF attachment")
                .text("This mail carries a PDF attachment. Please open it.")
                .attach(new Attachment("Übersicht Q3.pdf", "application/pdf", pdf, null)).build();
        sendAndReport(mode, "attachment", mail, "the PDF opens and keeps its file name with the umlaut");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sendsInlineImage(Mode mode) throws Exception {
        requireMode(mode);
        Path image = tmp.resolve("logo.png");
        Files.write(image, tinyPng());
        Mail mail = mail(mode, sender(mode), "morimail Gmail live test, inline image")
                .text("The blue square should show inside this mail.")
                .html("<p>The blue square below should show inside this mail, not as a separate attachment.</p>"
                        + "<p><img src=\"cid:logo\" alt=\"morimail test image\"></p>")
                .inline(image, "logo").build();
        sendAndReport(mode, "inline", mail, "the blue square shows inside the mail, not as an attachment");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sendsWithBcc(Mode mode) throws Exception {
        requireMode(mode);
        assumeSet(BCC);
        Mail mail = mail(mode, sender(mode), "morimail Gmail live test, Bcc")
                .bcc(env(BCC))
                .text("This mail has a second recipient in Bcc.").build();
        sendAndReport(mode, "bcc", mail,
                "the Bcc mailbox received it, and Show original of the To copy has no Bcc header");
    }

    // ---- finding cases: every outcome is printed, none fails on Gmail's answer ----

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sendsFromAnAlias(Mode mode) throws Exception {
        requireMode(mode);
        assumeSet(aliasVariable(mode));
        fromCase(mode, "alias-from", env(aliasVariable(mode)));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sendsFromAForeignAddress(Mode mode) throws Exception {
        requireMode(mode);
        assumeSet(FOREIGN_FROM);
        fromCase(mode, "foreign-from", env(FOREIGN_FROM));
    }

    private static void fromCase(Mode mode, String caseName, String from) throws Exception {
        Mail mail = mail(mode, from, "morimail Gmail live test, From as given")
                .text("This mail was sent with a From address that is not the account's own.").build();
        line(mode, caseName, attempt(mode, mail,
                "the From line is kept as given or rewritten to the account address"));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void sizeLadder(Mode mode) throws Exception {
        requireMode(mode);
        assumeSet(SIZE_LADDER);
        Mailer mailer;
        try {
            mailer = mailer(mode, credentials(mode));
        } catch (RuntimeException e) {
            line(mode, "size-ladder", describe(e));
            throw stopped(e);
        }
        long largest = 0;
        for (long target : LADDER_TARGETS) {
            long megabytes = target / 1_000_000L;
            String name = "size-" + megabytes + "MB";
            Path file = tmp.resolve("ladder-" + megabytes + ".bin");
            writeRandomBytes(file, target * 57 / 78);
            Mail mail = mail(mode, sender(mode), "morimail Gmail live test, " + name)
                    .text("This mail carries an attachment, about " + megabytes + " MB after encoding.")
                    .attach(file, "application/octet-stream").build();
            long start = System.nanoTime();
            String outcome;
            try {
                mailer.validate(mail);
                mailer.send(mail);
                outcome = "accepted";
                largest = Math.max(largest, megabytes);
            } catch (MailException | RuntimeException e) {
                outcome = describe(e);
            }
            double seconds = (System.nanoTime() - start) / 1e9;
            line(mode, name, outcome + " in " + String.format(Locale.ROOT, "%.1f", seconds) + " s");
            Files.delete(file);
        }
        line(mode, "size-ladder", largest == 0 ? "none accepted" : "largest accepted " + largest + " MB");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void blockedTypeProbe(Mode mode) throws Exception {
        requireMode(mode);
        assumeSet(BLOCKED_TYPE);
        String type = env(BLOCKED_TYPE);
        if (!type.matches("[A-Za-z0-9]{1,10}")) {
            throw new IllegalStateException(BLOCKED_TYPE + " must be a file extension of 1 to 10 letters or digits");
        }
        Path file = tmp.resolve("probe." + type);
        Files.write(file, new byte[1024]);
        Mail mail = mail(mode, sender(mode), "morimail Gmail live test, blocked type probe")
                .text("This mail carries a 1,024-byte file with the extension of the probe.")
                .attach(file, "application/octet-stream").build();
        line(mode, "blocked-type", attempt(mode, mail,
                "the file arrived, or Gmail removed it, or Gmail refused the mail"));
    }

    // ---- error rows: Gmail or Google must refuse; a row that is accepted fails ----

    @Test
    void wrongClientSecretIsRefused() throws Exception {
        requireMode(Mode.REFRESH_TOKEN);
        String secret = env(RT_CLIENT_SECRET);
        char last = secret.charAt(secret.length() - 1);
        String wrong = secret.substring(0, secret.length() - 1) + (last == 'x' ? 'y' : 'x');
        errorRow(Mode.REFRESH_TOKEN, "wrong-secret",
                () -> GoogleCredentials.withRefreshToken(env(RT_CLIENT_ID), wrong, env(RT_REFRESH_TOKEN)));
    }

    @Test
    void wrongPrivateKeyIsRefused() throws Exception {
        requireMode(Mode.SERVICE_ACCOUNT);
        JsonNode key = readKeyFile(Path.of(env(SA_KEY_FILE)));
        String clientEmail = key.path("client_email").asText("");
        String keyId = key.path("private_key_id").asText("");
        if (clientEmail.isBlank()) {
            throw new IllegalStateException("the service-account key file has no client_email");
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var throwaway = generator.generateKeyPair().getPrivate();
        errorRow(Mode.SERVICE_ACCOUNT, "wrong-key",
                () -> GoogleCredentials.withServiceAccount(clientEmail, throwaway, keyId, env(SA_SUBJECT)));
    }

    @Test
    void revokedRefreshTokenIsRefused() throws Exception {
        requireMode(Mode.REFRESH_TOKEN);
        assumeSet(RT_REVOKED_REFRESH_TOKEN);
        errorRow(Mode.REFRESH_TOKEN, "revoked-refresh-token", () -> GoogleCredentials.withRefreshToken(
                env(RT_CLIENT_ID), env(RT_CLIENT_SECRET), env(RT_REVOKED_REFRESH_TOKEN)));
    }

    @Test
    void serviceAccountWithoutDelegationIsRefused() throws Exception {
        requireMode(Mode.SERVICE_ACCOUNT);
        assumeSet(SA_UNDELEGATED_KEY_FILE);
        errorRow(Mode.SERVICE_ACCOUNT, "undelegated-service-account", () -> GoogleCredentials
                .withServiceAccountKeyFile(Path.of(env(SA_UNDELEGATED_KEY_FILE)), env(SA_SUBJECT)));
    }

    @Test
    void mailboxOutsideTheDomainIsRefused() throws Exception {
        requireMode(Mode.SERVICE_ACCOUNT);
        assumeSet(SA_FOREIGN_SUBJECT);
        errorRow(Mode.SERVICE_ACCOUNT, "foreign-subject", () -> GoogleCredentials
                .withServiceAccountKeyFile(Path.of(env(SA_KEY_FILE)), env(SA_FOREIGN_SUBJECT)));
    }

    private static void errorRow(Mode mode, String caseName, Supplier<TokenProvider> auth) throws Exception {
        Mail mail = mail(mode, sender(mode), "morimail Gmail live test, error row")
                .text("This mail must be refused: its credentials are wrong on purpose.").build();
        try {
            mailer(mode, auth.get()).send(mail);
        } catch (MailException e) {
            line(mode, caseName, describe(e));
            return;
        } catch (RuntimeException e) {
            line(mode, caseName, describe(e));
            throw stopped(e);
        }
        line(mode, caseName, "accepted");
        fail("Google or Gmail accepted a request that must be refused (" + caseName + ")");
    }
}
