---
phase: quick-261201-etc
plan: 01
type: execute
wave: 1
depends_on: []
files_modified:
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - docs/spec.md
autonomous: true
requirements: [D-01, D-02, D-03, D-04]   # the items of the task description: D-01 `serial-mail --help` and `serial-mail send --help` print the usage and exit 0; D-02 a SendCommandHelpTest test for `send --help` (exit 0, usage with the transport=ses sentence), seen red first; D-03 no empty --version (picocli's standard mixin adds one that prints nothing here, so a plain usageHelp option instead); D-04 offline mvn verify green

estimate:
  tokens: 29000             # plan 7k + reads 5k (SerialMail 1-30, SendCommand 55-70, SendCommandHelpTest, spec 8.2) + edits 3k + red run 3k + verify gate output 4k + commit 1k + SUMMARY 3k + slack 3k
  raw_tokens: 29000         # factor 1: estimate-calibration has 0 samples
  tasks: 1
  confidence: low

must_haves:
  truths:
    - "D-01: `java -jar` on the sample jar with `send --help` prints the send usage, including the --account sentence that names transport=ses, to standard output and exits 0; no `Missing required options` line appears"
    - "D-01: `java -jar` on the sample jar with `--help` prints the serial-mail usage that lists the send command and exits 0; no `Unknown option` line appears"
    - "D-03: `--version` stays an unknown option (exit 2), because picocli's standard help mixin adds a --version that prints nothing when no version is declared (observed with picocli 4.7.7 during planning); both commands carry one `@Option(names = {\"-h\", \"--help\"}, usageHelp = true)` instead"
    - "The help option does not weaken argument checks: `send` without --account and --campaign still exits 2 with the missing-options message"
    - "D-02: SendCommandHelpTest has sendHelpPrintsTheUsageAndExitsZero and topLevelHelpPrintsTheUsageAndExitsZero; both were seen red (exit 2 where 0 was expected) before the options were added, and the SUMMARY records that run"
    - "docs/spec.md 8.2 names `serial-mail --help` and `serial-mail send --help` (planner choice, see the action), so the binding spec asks for the option the code now has"
    - "D-04: `./mvnw -B -ntp -o verify` is green; no new dependency; no mail is sent; the commit is authored and committed as Stephan Wald <stephan@morisoft.de>"
  artifacts:
    - path: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java"
      provides: "the top-level -h/--help usage option"
      contains: "usageHelp = true"
    - path: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java"
      provides: "the send -h/--help usage option"
      contains: "usageHelp = true"
    - path: "morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java"
      provides: "the two help-request tests"
      contains: "sendHelpPrintsTheUsageAndExitsZero"
    - path: "docs/spec.md"
      provides: "the help option in the command section 8.2"
      contains: "send --help"
  key_links:
    - from: "morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java"
      to: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java"
      via: "SerialMail.commandLine(...).execute(\"send\", \"--help\"), the same command tree and execute call that main uses"
      pattern: "execute\\(\"send\", \"--help\"\\)"
    - from: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java"
      to: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java"
      via: "addSubcommand(new SendCommand(...)); picocli does not inherit a usageHelp option, so each command declares its own"
      pattern: "usageHelp = true"
---

<objective>
Give the serial-mail sample CLI a real help option. Today `serial-mail send --help` prints the usage under "Missing required options: '--account=FILE', '--campaign=DIR'" and exits 2, and `serial-mail --help` says "Unknown option: '--help'" and exits 2, although README.md line 169 says "Run `send --help` for every option." (since phase 8, commit cccfdf2). Found during phase 11 UAT.

Purpose: the README promise works, and a user who asks for help gets exit 0 instead of an argument error.
Output: one `-h, --help` usage option on each of the two commands, two new tests in SendCommandHelpTest (seen red first), one sentence in docs/spec.md 8.2, one commit with `./mvnw -B -ntp -o verify` green.
</objective>

<execution_context>
@~/.claude-shared/dot-claude/gsd-core/workflows/execute-plan.md
@~/.claude-shared/dot-claude/gsd-core/templates/summary.md
</execution_context>

<context>
@.planning/STATE.md
@CLAUDE.md
@.claude/CLAUDE.md
@morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
@morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java

Facts established while planning (2026-12-01, HEAD a8cd1f2; observed by running, not by reading):
- Sample jar at HEAD: `send --help` exit 2 "Missing required options"; `--help` exit 2 "Unknown option: '--help'"; `send` alone exit 2; `--version` exit 2 "Unknown option: '--version'"; no arguments exit 2 "Missing required subcommand".
- picocli 4.7.7 probe: a command with `mixinStandardHelpOptions = true` and no `version` attribute answers `--version` with no output and exit 0. A plain `@Option(names = {"-h", "--help"}, usageHelp = true)` makes `execute` print the usage to the command's out writer and return 0, skips the required-option check only when help is requested, and a parent command that is neither Runnable nor Callable still returns 0 for `--help`.
- `CommandLine.setOut`/`setErr` on the top-level CommandLine reach the send subcommand when called after `SerialMail.commandLine(...)` returns (picocli applies them to the subcommands registered at that moment).
- The whole change below was rehearsed on a `git archive HEAD` copy: the two new tests failed with "expected: 0" (actual 2), then passed after the two options; the full offline verify took about 40 s and the task's gate printed "help: ok". On the real tree at HEAD the same gate exits 1 with "the report shows no run of sendHelpPrintsTheUsageAndExitsZero".
- SendCommand already imports `picocli.CommandLine.Option`; SerialMail imports only `picocli.CommandLine` and `picocli.CommandLine.Command`.
</context>

<tasks>

<task type="tracer" tdd="true">
  <name>Task 1: -h/--help on serial-mail and send, test first, spec sentence, one commit</name>
  <files>morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java, morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java, morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java, docs/spec.md</files>
  <behavior>
    - sendHelpPrintsTheUsageAndExitsZero: `execute("send", "--help")` on the tree from `SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null)` returns 0; the out writer, whitespace collapsed to single spaces, contains "transport=ses", "Amazon SES" and "Exit codes:"; the err writer is empty (so no "Missing required options").
    - topLevelHelpPrintsTheUsageAndExitsZero: `execute("--help")` on the same kind of tree returns 0; the collapsed out text contains "Sends one templated mail per CSV row" and "send"; the err writer is empty (so no "Unknown option").
    - The two existing tests (sendUsageNamesTheCampaignFilesAndTheInlineRules, sendUsageNamesTheSesTransport) stay unchanged and green, including their check that the usage holds no "%".
  </behavior>
  <action>
RED first (owner rule: a new test is seen red before the fix). In SendCommandHelpTest add the two tests from the behavior block, per D-02. Build each tree with the existing call `SerialMail.commandLine(SerialMail::realMailer, sleep -> { }, name -> null)`; create a StringWriter for out and one for err, wrap each in a PrintWriter and call `setOut` and `setErr` on the returned top-level CommandLine before `execute` (that reaches the send subcommand). Assert on the exit code, on the out text after `replaceAll("\\s+", " ")` (as the existing tests do, because picocli wraps long lines), and on `err.toString()` being empty. Assert on description and footer text only, not on option names or "Usage:" lines, so ANSI styling can never matter. Update the class Javadoc to one sentence that covers usage text and help requests. Rule 0: no helper class, no parameterized test; inline the four setup lines in each test. Then run `./mvnw -B -ntp -q -o -pl morimail-sample-serial -am test -Dtest='SendCommandHelpTest' -Dsurefire.failIfNoSpecifiedTests=false` and confirm it fails with both new tests at the exit-code assertion ("expected: 0", actual 2). Keep that failure output (test names and the assertion line) for the SUMMARY. Do not commit the red state: the project rule is that every commit has `mvn verify` green.

GREEN, per D-01 and D-03. In SerialMail add a package-private field `boolean help;` annotated `@Option(names = {"-h", "--help"}, usageHelp = true, description = "Print this usage and exit.")`, placed first in the class body above the AUTHORITY constant, and add the import `picocli.CommandLine.Option`. In SendCommand add the same annotated field directly above the `--account` option (the Option import exists). Use exactly that description text in both places. Do not use picocli's standard help mixin on either command: its --version option would print nothing here, and D-03 asks to keep --version out in that case; no version provider and no version attribute either. Do not touch `required = true` on --account or --campaign, `main`, the exit-code mapping or anything else: picocli's `execute` already returns 0 for a usage-help request, so no exit-code code is needed. Rerun the targeted test command above; all four tests pass.

Spec sentence (planner choice, low-stakes and reversible: project Rule 0 forbids options the spec does not ask for, and docs/spec.md wins over README, so the binding spec gets the option too). In docs/spec.md section 8.2, after the closing fence of the `serial-mail send` code block and before the "### 8.3 Behaviour" heading, add one paragraph, separated by blank lines, with exactly this text: `serial-mail --help` and `serial-mail send --help` (or `-h`) print the usage and exit with 0. Keep the backticks around the two commands and around -h. Leave the code block itself, README.md and docs/architecture.md unchanged (README already says "Run `send --help` for every option."; this is no deviation from the spec, so no architecture row).

Then run the gate from the verify block; it ends with "help: ok". It runs the full offline `./mvnw -B -ntp -q -o verify`, which rebuilds the sample jar it then calls. If a SLF4J or GraphTransport INFO line appears, that is existing test noise, not a failure.

Commit only the four files (leave the untracked .planning/state.json alone) as one commit, message subject `fix(quick-261201-etc): real -h/--help for serial-mail and send`, a body of one or two plain sentences, ending with the line `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Afterwards check `git log -1 --format='%an <%ae> / %cn <%ce>'` shows `Stephan Wald <stephan@morisoft.de> / Stephan Wald <stephan@morisoft.de>` (D-04; the container may inject a different address, the repo's local config and pre-commit hook force the right one). Never run -Plive, never send mail, never push or tag.

SUMMARY: record the red run (command, the two failing test names, the "expected: 0" assertion), the green run, the gate output line "help: ok", and the commit hash and identity line.
  </action>
  <verify>
    <automated>R=morimail-sample-serial/target/surefire-reports/TEST-de.morisoft.morimail.sample.SendCommandHelpTest.xml; rm -f "$R"; ./mvnw -B -ntp -q -o verify || { echo "offline verify failed"; exit 1; }; for t in sendHelpPrintsTheUsageAndExitsZero topLevelHelpPrintsTheUsageAndExitsZero sendUsageNamesTheSesTransport; do grep -qF "testcase name=\"$t\"" "$R" || { echo "the report shows no run of $t"; exit 1; }; done; for f in SerialMail SendCommand; do test "$(grep -v '^ *//' morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/$f.java | grep -cF 'usageHelp = true')" -eq 1 || { echo "$f does not have exactly one usageHelp option"; exit 1; }; done; test "$(sed -n '/^### 8.2 /,/^### 8.3 /p' docs/spec.md | grep -cF 'send --help')" -ge 1 || { echo "spec 8.2 does not name send --help"; exit 1; }; J=$(ls morimail-sample-serial/target/morimail-sample-serial-*.jar | grep -vE -- '-(sources|javadoc|tests)\.jar$'); test "$(printf '%s\n' "$J" | grep -c .)" -eq 1 || { echo "not exactly one sample jar"; exit 1; }; O=$(java -jar "$J" send --help 2>&1); s=$?; test "$s" -eq 0 || { echo "send --help exited $s"; exit 1; }; printf '%s' "$O" | grep -qF 'transport=ses' || { echo "send --help lacks the transport=ses sentence"; exit 1; }; printf '%s' "$O" | grep -qF 'Missing required' && { echo "send --help still reports missing options"; exit 1; }; O=$(java -jar "$J" --help 2>&1); s=$?; test "$s" -eq 0 || { echo "--help exited $s"; exit 1; }; printf '%s' "$O" | grep -qF 'Unknown option' && { echo "--help is still an unknown option"; exit 1; }; printf '%s' "$O" | grep -qF 'send' || { echo "--help does not list send"; exit 1; }; java -jar "$J" send >/dev/null 2>&1; s=$?; test "$s" -eq 2 || { echo "send without options exited $s, expected 2"; exit 1; }; java -jar "$J" --version >/dev/null 2>&1; s=$?; test "$s" -eq 2 || { echo "--version exited $s, expected 2"; exit 1; }; echo "help: ok" # [HEAD=1 EXPECT==0 @a8cd1f2] (exit status); at HEAD it prints "the report shows no run of sendHelpPrintsTheUsageAndExitsZero" (run on the real tree); usageHelp per file [HEAD=0 EXPECT==1]; spec 8.2 'send --help' [HEAD=0 EXPECT>=1]; jar `send --help` exit [HEAD=2 EXPECT==0]; jar `--help` exit [HEAD=2 EXPECT==0]; jar `send` exit [HEAD=2 EXPECT==2 GUARD MUTATION: dropping required = true from --account and --campaign makes it 1 (NullPointerException on campaignDir), seen]; jar `--version` exit [HEAD=2 EXPECT==2 GUARD MUTATION: mixinStandardHelpOptions = true on SerialMail makes it 0, seen]. Whole gate rehearsed on an archive copy with the planned code: "help: ok"</automated>
  </verify>
  <done>Both new tests were seen failing with exit 2 before the fix and pass after it; `serial-mail --help` and `serial-mail send --help` print the usage and exit 0 from the built jar; `send` without options and `--version` still exit 2; spec 8.2 has the help sentence; the gate prints "help: ok"; one commit by Stephan Wald <stephan@morisoft.de> holds exactly the four files; the SUMMARY records the red run.</done>
</task>

</tasks>

<threat_model>
## Trust Boundaries

| Boundary | Description |
|----------|-------------|
| command-line arguments -> picocli parser of the sample | anything a user types reaches the parser, and help output goes to the terminal and its logs |

## STRIDE Threat Register

| Threat ID | Category | Component | Severity | Disposition | Mitigation Plan |
|-----------|----------|-----------|----------|-------------|-----------------|
| T-etc-01 | Information disclosure | usage text printed for -h/--help | low | accept | The usage is static annotation text; picocli prints it before SendCommand.call runs, so the account file and the environment are never read on a help request and no secret, address or value can appear. The new tests pass an environment that returns null and show the help path never needs it |
| T-etc-02 | Tampering (weakened argument checks) | required --account and --campaign | low | mitigate | usageHelp skips the required check only when help is requested; the gate runs `send` without options and expects exit 2, a check seen red when `required = true` was dropped |
| T-etc-SC | Tampering | npm/pip/cargo/Maven installs | low | accept | No package install and no new dependency; picocli 4.7.7 is already pinned in the sample module |
</threat_model>

<verification>
- The Task 1 gate prints "help: ok" (it includes the full offline `./mvnw -B -ntp -q -o verify`).
- `git show --stat HEAD` lists exactly the four files of `files_modified`.
- `git log -1 --format='%an <%ae> / %cn <%ce>'` prints `Stephan Wald <stephan@morisoft.de> / Stephan Wald <stephan@morisoft.de>`.
- `git status --porcelain` shows nothing but the pre-existing untracked `.planning/state.json` and the planning files the quick workflow writes.
</verification>

<success_criteria>
- A user who runs the sample with `--help` or `send --help` (or `-h`) gets the usage on standard output and exit code 0, as README.md already promises.
- `--version` is not offered, because it would print nothing.
- The red-then-green evidence for the two new tests is in the SUMMARY.
- `./mvnw -B -ntp -o verify` is green on the committed state.
</success_criteria>

<output>
Create `.planning/quick/261201-etc-give-the-serial-mail-cli-a-real-help-opt/261201-etc-SUMMARY.md` when done
</output>
