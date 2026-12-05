package de.morisoft.morimail.sample;

import static de.morisoft.morimail.sample.SampleFixtures.ACCOUNT;
import static de.morisoft.morimail.sample.SampleFixtures.THREE_ROWS;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import de.morisoft.morimail.AuthRequiredException;
import de.morisoft.morimail.InvalidMailException;
import de.morisoft.morimail.MailAccount;
import de.morisoft.morimail.MailException;
import de.morisoft.morimail.Mailer;
import de.morisoft.morimail.PermanentMailException;
import de.morisoft.morimail.SenderRejectedException;
import de.morisoft.morimail.TransientMailException;
import de.morisoft.morimail.test.RecordingTransport;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class FailureHandlingTest {

    private static final String FOUR_ROWS = String.join("\n",
            "email,firstName,city",
            "anna@example.org,Anna,Berlin",
            "ben@example.org,Ben,Hamburg",
            "clara@example.org,Clara,Köln",
            "dora@example.org,Dora,Bonn") + "\n";

    private static final String FIVE_ROWS = String.join("\n",
            "email,firstName,city",
            "anna@example.org,Anna,Berlin",
            "ben@example.org,Ben,Hamburg",
            "clara@example.org,Clara,Köln",
            "david@example.org,David,Bonn",
            "emma@example.org,Emma,Essen") + "\n";

    @TempDir
    Path root;

    private String[] args(Path account, Path campaign) {
        return new String[] {"send", "--account", account.toString(), "--campaign", campaign.toString()};
    }

    @Test
    void transientFailuresAreRetriedThenAccepted() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        RecordingTransport rec = (RecordingTransport) recording.transport();
        rec.failNext(new TransientMailException("busy", Duration.ofSeconds(7)),
                new TransientMailException("busy again"));
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), waits,
                args(account, campaign));

        assertThat(run.exit()).isZero();
        assertThat(run.outLines()).containsExactly(
                "[1/3] anna@example.org transient, retry 1/3 in 7s",
                "[1/3] anna@example.org transient, retry 2/3 in 30s",
                "[1/3] anna@example.org accepted",
                "[2/3] ben@example.org accepted",
                "[3/3] clara@example.org accepted",
                "accepted 3, skipped 0, failed 0");
        assertThat(waits).containsExactly(Duration.ofSeconds(7), Duration.ofSeconds(30),
                Duration.ofSeconds(3), Duration.ofSeconds(3));
        List<JsonNode> journal = SampleFixtures.journalLines(campaign.resolve("journal.jsonl"));
        assertThat(journal).extracting(l -> l.get("outcome").asText())
                .containsExactly("transient", "transient", "accepted", "accepted", "accepted");
        assertThat(journal.get(0).get("errorClass").asText()).isEqualTo("TransientMailException");
        assertThat(journal.get(0).get("errorMessage").asText()).isEqualTo("busy");
        assertThat(journal.get(1).get("errorClass").asText()).isEqualTo("TransientMailException");
        assertThat(journal.get(1).get("errorMessage").asText()).isEqualTo("busy again");
        assertThat(rec.attempts()).isEqualTo(5);
    }

    static List<Arguments> retryWaits() {
        return List.of(
                Arguments.of(Duration.ofMinutes(10), Duration.ofMinutes(5), 300),
                Arguments.of(Duration.ofMinutes(5), Duration.ofMinutes(5), 300),
                Arguments.of(Duration.ofSeconds(299), Duration.ofSeconds(299), 299),
                Arguments.of(Duration.ofSeconds(2), Duration.ofSeconds(3), 3),
                Arguments.of(Duration.ZERO, Duration.ofSeconds(3), 3));
    }

    @ParameterizedTest
    @MethodSource("retryWaits")
    void retryWaitIsCappedAndNeverShorterThanTheSpacing(Duration retryAfter, Duration expected,
            int printedSeconds) throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        ((RecordingTransport) recording.transport())
                .failNext(new TransientMailException("busy", retryAfter));
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), waits,
                args(account, campaign));

        assertThat(run.exit()).isZero();
        assertThat(waits.get(0)).isEqualTo(expected);
        assertThat(run.outLines().get(0))
                .isEqualTo("[1/3] anna@example.org transient, retry 1/3 in " + printedSeconds + "s");
    }

    @Test
    void fourTransientAttemptsEndAsFailedAndTheRunGoesOn() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        RecordingTransport rec = (RecordingTransport) recording.transport();
        rec.failNext(new TransientMailException("busy"), new TransientMailException("busy"),
                new TransientMailException("busy"), new TransientMailException("busy"));
        List<Duration> waits = new ArrayList<>();

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), waits,
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(1);
        assertThat(run.outLines()).containsExactly(
                "[1/3] anna@example.org transient, retry 1/3 in 30s",
                "[1/3] anna@example.org transient, retry 2/3 in 30s",
                "[1/3] anna@example.org transient, retry 3/3 in 30s",
                "[1/3] anna@example.org failed: TransientMailException: busy",
                "[2/3] ben@example.org accepted",
                "[3/3] clara@example.org accepted",
                "accepted 2, skipped 0, failed 1");
        List<JsonNode> journal = SampleFixtures.journalLines(campaign.resolve("journal.jsonl"));
        assertThat(journal.subList(0, 4)).extracting(l -> l.get("outcome").asText())
                .containsExactly("transient", "transient", "transient", "failed");
        assertThat(journal.subList(0, 4)).extracting(l -> l.get("email").asText())
                .containsOnly("anna@example.org");
        assertThat(journal).hasSize(6);
        assertThat(rec.attempts()).isEqualTo(6);
        assertThat(waits).containsExactly(Duration.ofSeconds(30), Duration.ofSeconds(30),
                Duration.ofSeconds(30), Duration.ofSeconds(3), Duration.ofSeconds(3));
    }

    @Test
    void threeRowsInARowThatFailTransientlyStopTheRunWithExitThree() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, FOUR_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        RecordingTransport rec = (RecordingTransport) recording.transport();
        MailException[] busy = new MailException[12];
        Arrays.setAll(busy, i -> new TransientMailException("busy"));
        rec.failNext(busy);

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(3);
        List<String> expected = new ArrayList<>();
        for (String name : List.of("anna", "ben", "clara")) {
            String prefix = "[" + (expected.size() / 4 + 1) + "/4] " + name + "@example.org";
            for (int retry = 1; retry <= 3; retry++) {
                expected.add(prefix + " transient, retry " + retry + "/3 in 30s");
            }
            expected.add(prefix + " failed: TransientMailException: busy");
        }
        expected.add("accepted 0, skipped 0, failed 3");
        assertThat(run.outLines()).containsExactlyElementsOf(expected);
        assertThat(run.errLines()).containsExactly("Stopped: 3 rows in a row failed transiently "
                + "after all retries; a rerun sends them again");
        assertThat(rec.attempts()).isEqualTo(12);
        List<JsonNode> journal = SampleFixtures.journalLines(campaign.resolve("journal.jsonl"));
        assertThat(journal).hasSize(12);
        assertThat(journal).extracting(l -> l.get("email").asText()).doesNotContain("dora@example.org");
    }

    /** The four stdout lines of a row that fails transiently on every attempt. */
    private static List<String> transientRow(int row, int total, String email) {
        String prefix = "[" + row + "/" + total + "] " + email;
        return List.of(prefix + " transient, retry 1/3 in 30s",
                prefix + " transient, retry 2/3 in 30s",
                prefix + " transient, retry 3/3 in 30s",
                prefix + " failed: TransientMailException: busy");
    }

    private static void failTransiently(RecordingTransport rec, String... emails) {
        for (String email : emails) {
            rec.failFor(email, new TransientMailException("busy"));
        }
    }

    /** Writes one accepted journal line per address, under the key of the campaign named campaign. */
    private static void writeAccepted(Path file, String... emails) throws IOException {
        StringBuilder lines = new StringBuilder();
        for (String email : emails) {
            lines.append("{\"key\":\"").append(Journal.key("campaign", email)).append("\",\"email\":\"")
                    .append(email).append("\",\"timestamp\":\"2026-01-01T00:00:00Z\","
                            + "\"outcome\":\"accepted\"}\n");
        }
        Files.writeString(file, lines.toString());
    }

    static List<Arguments> rowsThatStartTheCountAgain() {
        return List.of(
                Arguments.of(null, "accepted", "accepted 1, skipped 0, failed 4"),
                Arguments.of(new PermanentMailException("no such recipient"),
                        "failed: PermanentMailException: no such recipient",
                        "accepted 0, skipped 0, failed 5"));
    }

    @ParameterizedTest
    @MethodSource("rowsThatStartTheCountAgain")
    void anAcceptedOrPermanentlyFailedRowStartsTheCountAgain(MailException clara, String claraLine,
            String counts) throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, FIVE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        RecordingTransport rec = (RecordingTransport) recording.transport();
        failTransiently(rec, "anna@example.org", "ben@example.org", "david@example.org",
                "emma@example.org");
        if (clara != null) {
            rec.failFor("clara@example.org", clara);
        }

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(1);
        List<String> expected = new ArrayList<>();
        expected.addAll(transientRow(1, 5, "anna@example.org"));
        expected.addAll(transientRow(2, 5, "ben@example.org"));
        expected.add("[3/5] clara@example.org " + claraLine);
        expected.addAll(transientRow(4, 5, "david@example.org"));
        expected.addAll(transientRow(5, 5, "emma@example.org"));
        expected.add(counts);
        assertThat(run.outLines()).containsExactlyElementsOf(expected);
        assertThat(run.errLines()).isEmpty();
    }

    @Test
    void rowsTheJournalSkipsNeitherCountNorResetTheStop() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, FIVE_ROWS);
        writeAccepted(campaign.resolve("journal.jsonl"), "clara@example.org");
        MailAccount recording = SampleFixtures.recordingAccount();
        RecordingTransport rec = (RecordingTransport) recording.transport();
        failTransiently(rec, "anna@example.org", "ben@example.org", "david@example.org",
                "emma@example.org");

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(3);
        List<String> expected = new ArrayList<>();
        expected.addAll(transientRow(1, 5, "anna@example.org"));
        expected.addAll(transientRow(2, 5, "ben@example.org"));
        expected.add("[3/5] clara@example.org skipped (journal)");
        expected.addAll(transientRow(4, 5, "david@example.org"));
        expected.add("accepted 0, skipped 1, failed 3");
        assertThat(run.outLines()).containsExactlyElementsOf(expected);
        assertThat(run.errLines()).containsExactly("Stopped: 3 rows in a row failed transiently "
                + "after all retries; a rerun sends them again");
        assertThat(rec.attempts()).isEqualTo(12);
        assertThat(SampleFixtures.journalLines(campaign.resolve("journal.jsonl")))
                .extracting(l -> l.get("email").asText()).doesNotContain("emma@example.org");
    }

    @Test
    void fewerThanThreeTransientRowsNeverStopTheRun() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        failTransiently((RecordingTransport) recording.transport(), "anna@example.org",
                "ben@example.org", "clara@example.org");
        List<String> expected = new ArrayList<>();
        expected.addAll(transientRow(1, 2, "anna@example.org"));
        expected.addAll(transientRow(2, 2, "ben@example.org"));
        expected.add("accepted 0, skipped 0, failed 2");

        // Three rows with --limit 2: only two rows are to be sent.
        SampleFixtures.Run limited = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                "send", "--account", account.toString(), "--campaign", campaign.toString(),
                "--journal", root.resolve("limited.jsonl").toString(), "--limit", "2");
        assertThat(limited.exit()).isEqualTo(1);
        assertThat(limited.outLines()).containsExactlyElementsOf(expected);
        assertThat(limited.errLines()).isEmpty();

        // A campaign of two rows.
        Path twoRows = SampleFixtures.writeCampaign(root.resolve("two"), String.join("\n",
                "email,firstName,city",
                "anna@example.org,Anna,Berlin",
                "ben@example.org,Ben,Hamburg") + "\n");
        SampleFixtures.Run two = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                "send", "--account", account.toString(), "--campaign", twoRows.toString(),
                "--journal", root.resolve("two.jsonl").toString());
        assertThat(two.exit()).isEqualTo(1);
        assertThat(two.outLines()).containsExactlyElementsOf(expected);
        assertThat(two.errLines()).isEmpty();

        // A run in which the journal skips every row has nothing to count.
        Path journal = root.resolve("all.jsonl");
        writeAccepted(journal, "anna@example.org", "ben@example.org", "clara@example.org");
        SampleFixtures.Run skipped = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                "send", "--account", account.toString(), "--campaign", campaign.toString(),
                "--journal", journal.toString());
        assertThat(skipped.exit()).isZero();
        assertThat(skipped.outLines()).endsWith("accepted 0, skipped 3, failed 0");
        assertThat(skipped.errLines()).isEmpty();
    }

    static List<MailException> permanentFailures() {
        return List.of(new PermanentMailException("no such recipient"),
                new InvalidMailException("too large"));
    }

    @ParameterizedTest
    @MethodSource("permanentFailures")
    void permanentFailuresAreRecordedAndTheRunGoesOn(MailException failure) throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        ((RecordingTransport) recording.transport()).failFor("ben@example.org", failure);

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(1);
        assertThat(run.outLines()).containsExactly(
                "[1/3] anna@example.org accepted",
                "[2/3] ben@example.org failed: " + failure.getClass().getSimpleName() + ": "
                        + failure.getMessage(),
                "[3/3] clara@example.org accepted",
                "accepted 2, skipped 0, failed 1");
    }

    static List<MailException> stoppingFailures() {
        return List.of(new SenderRejectedException("mailbox not allowed"),
                new AuthRequiredException("consent missing"));
    }

    @ParameterizedTest
    @MethodSource("stoppingFailures")
    void senderRejectedOrAuthRequiredStopsTheRun(MailException failure) throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        RecordingTransport rec = (RecordingTransport) recording.transport();
        rec.failFor("ben@example.org", failure);
        String name = failure.getClass().getSimpleName();

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(3);
        assertThat(run.outLines()).containsExactly(
                "[1/3] anna@example.org accepted",
                "[2/3] ben@example.org failed: " + name + ": " + failure.getMessage(),
                "accepted 1, skipped 0, failed 1");
        assertThat(run.errLines()).contains("Stopped: " + name + ": " + failure.getMessage());
        assertThat(rec.attempts()).isEqualTo(2);
        List<JsonNode> journal = SampleFixtures.journalLines(campaign.resolve("journal.jsonl"));
        assertThat(journal).extracting(l -> l.get("email").asText() + " " + l.get("outcome").asText())
                .containsExactly("anna@example.org accepted", "ben@example.org failed");
    }

    @Test
    void authRequiredDuringRetriesStopsAtOnce() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        RecordingTransport rec = (RecordingTransport) recording.transport();
        rec.failNext(new TransientMailException("busy"), new AuthRequiredException("token rejected"));

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(3);
        assertThat(run.outLines()).containsExactly(
                "[1/3] anna@example.org transient, retry 1/3 in 30s",
                "[1/3] anna@example.org failed: AuthRequiredException: token rejected",
                "accepted 0, skipped 0, failed 1");
        assertThat(rec.attempts()).isEqualTo(2);
    }

    @Test
    void aStoppedRunResumesWithTheFailedRow() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount first = SampleFixtures.recordingAccount();
        ((RecordingTransport) first.transport())
                .failFor("ben@example.org", new AuthRequiredException("consent missing"));
        String[] args = args(account, campaign);
        assertThat(SampleFixtures.run(a -> Mailer.of(first), new ArrayList<>(), args).exit())
                .isEqualTo(3);

        MailAccount second = SampleFixtures.recordingAccount();
        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(second), new ArrayList<>(), args);

        assertThat(run.exit()).isZero();
        assertThat(run.outLines()).containsExactly(
                "[1/3] anna@example.org skipped (journal)",
                "[2/3] ben@example.org accepted",
                "[3/3] clara@example.org accepted",
                "accepted 2, skipped 1, failed 0");
    }

    @Test
    void anUnexpectedRuntimeExceptionStopsTheRunWithCountsAndExitOne() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        // The sleep before the second mail fails, as an interrupted wait does.
        List<Duration> waits = new ArrayList<>() {
            @Override
            public boolean add(Duration wait) {
                throw new IllegalStateException("Interrupted while waiting");
            }
        };

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), waits,
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(1);
        assertThat(run.outLines()).containsExactly(
                "[1/3] anna@example.org accepted",
                "accepted 1, skipped 0, failed 0");
        assertThat(run.errLines()).containsExactly("Stopped: unexpected IllegalStateException: "
                + "Interrupted while waiting. The last mail may have been sent; "
                + "a rerun sends it again.");
        assertThat(SampleFixtures.journalLines(campaign.resolve("journal.jsonl"))).hasSize(1);
    }

    @Test
    void aFailureWithoutMessageIsShownWithoutNull() throws IOException {
        Path account = SampleFixtures.writeAccount(root, ACCOUNT);
        Path campaign = SampleFixtures.writeCampaign(root, THREE_ROWS);
        MailAccount recording = SampleFixtures.recordingAccount();
        ((RecordingTransport) recording.transport()).failNext(new PermanentMailException(null));

        SampleFixtures.Run run = SampleFixtures.run(a -> Mailer.of(recording), new ArrayList<>(),
                args(account, campaign));

        assertThat(run.exit()).isEqualTo(1);
        assertThat(run.outLines()).contains("[1/3] anna@example.org failed: PermanentMailException");
        assertThat(run.out()).doesNotContain("null");
    }
}
