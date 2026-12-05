package de.morisoft.morimail.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

/** Checks the usage text of the commands and that a help request prints it and exits 0. */
class SendCommandHelpTest {

    @Test
    void sendUsageNamesTheCampaignFilesAndTheInlineRules() {
        String usage = SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null)
                .getSubcommands().get("send").getUsageMessage(CommandLine.Help.Ansi.OFF);
        // picocli wraps long text, so compare with the line breaks and indentation collapsed.
        String flat = usage.replaceAll("\\s+", " ");

        assertThat(flat).contains("recipients.csv", "attachments/", "cid:NAME");
        assertThat(flat).contains("copies each inline image once into inline/ under --out");
        assertThat(flat).contains("sent mails keep cid:");
        assertThat(flat).contains("A dry run needs no secret and does not check the transport's options or limits; "
                + "a real run checks them in pre-flight, before its first mail, "
                + "and stops with exit 2 on a problem.");
        assertThat(usage).doesNotContain("%");
    }

    @Test
    void sendUsageNamesTheSesTransport() {
        String usage = SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null)
                .getSubcommands().get("send").getUsageMessage(CommandLine.Help.Ansi.OFF);
        String flat = usage.replaceAll("\\s+", " ");

        assertThat(flat).contains("transport=ses", "Amazon SES", "Microsoft Graph");
    }

    @Test
    void sendUsageNamesTheGmailTransport() {
        String usage = SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null)
                .getSubcommands().get("send").getUsageMessage(CommandLine.Help.Ansi.OFF);
        String flat = usage.replaceAll("\\s+", " ");

        assertThat(flat).contains("transport=gmail", "Gmail API");
        assertThat(flat).contains("transport=ses", "Amazon SES", "Microsoft Graph");
    }

    @Test
    void sendUsageStatesTheTransientRowStop() {
        String usage = SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null)
                .getSubcommands().get("send").getUsageMessage(CommandLine.Help.Ansi.OFF);
        String flat = usage.replaceAll("\\s+", " ");

        assertThat(flat).contains("A run stops with exit 3 after 3 rows in a row that failed "
                + "transiently after all retries");
        assertThat(flat).contains("an accepted or permanently failed row starts the count again");
        assertThat(flat).contains("a row the journal skips does not count");
        assertThat(flat).contains("3 the run was stopped by a rejected sender or required "
                + "authentication, or after 3 rows in a row that failed transiently after all retries");
    }

    @Test
    void sendHelpPrintsTheUsageAndExitsZero() {
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        CommandLine cli = SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null);
        cli.setOut(new PrintWriter(out));
        cli.setErr(new PrintWriter(err));

        int exit = cli.execute("send", "--help");

        assertThat(exit).isEqualTo(0);
        assertThat(out.toString().replaceAll("\\s+", " "))
                .contains("transport=ses", "Amazon SES", "Exit codes:");
        assertThat(err.toString()).isEmpty();
    }

    @Test
    void topLevelHelpPrintsTheUsageAndExitsZero() {
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        CommandLine cli = SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null);
        cli.setOut(new PrintWriter(out));
        cli.setErr(new PrintWriter(err));

        int exit = cli.execute("--help");

        assertThat(exit).isEqualTo(0);
        assertThat(out.toString().replaceAll("\\s+", " "))
                .contains("Sends one templated mail per CSV row", "send");
        assertThat(err.toString()).isEmpty();
    }
}
