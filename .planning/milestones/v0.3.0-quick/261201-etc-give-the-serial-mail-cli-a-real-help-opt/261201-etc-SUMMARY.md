---
phase: quick-261201-etc
plan: 01
subsystem: morimail-sample-serial
tags: [cli, picocli, help]
status: complete
requirements: [D-01, D-02, D-03, D-04]
key-files:
  modified:
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
    - docs/spec.md
commits: 1
plan_head_before: aecc322fe354329294516d5d22693725d461c2a3
plan_head_after: e4159a7
actuals:
  tasks: 1
  commits: 1
---

# Quick 261201-etc: real -h/--help for serial-mail and send

`serial-mail --help` and `serial-mail send --help` (and `-h`) now print the usage to standard output and exit 0; before, they exited 2 with "Unknown option" and "Missing required options".

## What changed

- `SerialMail` and `SendCommand` each got one `@Option(names = {"-h", "--help"}, usageHelp = true, description = "Print this usage and exit.")`. No standard help mixin, so no empty `--version` (D-03).
- `SendCommandHelpTest` got `sendHelpPrintsTheUsageAndExitsZero` and `topLevelHelpPrintsTheUsageAndExitsZero`.
- `docs/spec.md` section 8.2 got one sentence naming `serial-mail --help` and `serial-mail send --help` (or `-h`).

## Red run (before the options existed)

Command: `./mvnw -B -ntp -q -o -pl morimail-sample-serial -am test -Dtest='SendCommandHelpTest' -Dsurefire.failIfNoSpecifiedTests=false`

Result: `Tests run: 4, Failures: 2`. Failing tests: `SendCommandHelpTest.sendHelpPrintsTheUsageAndExitsZero:45` and `SendCommandHelpTest.topLevelHelpPrintsTheUsageAndExitsZero:61`, both at the exit-code assertion ("expected: 0", actual 2). The two existing tests stayed green.

## Green run

- `./mvnw -B -ntp -q -o verify`: exit 0 on the final tree (only the existing INFO and SLF4J noise printed). The surefire report shows both new tests and `sendUsageNamesTheSesTransport` ran.
- Checks against the built jar `morimail-sample-serial-0.3.0-SNAPSHOT.jar`:
  - `send --help`: exit 0, contains `transport=ses`, no "Missing required".
  - `--help`: exit 0, lists `send`, no "Unknown option".
  - `send` without options: exit 2 (required checks intact).
  - `--version`: exit 2 (still an unknown option).
- I ran these checks one by one, not through the plan's single gate script, so the literal "help: ok" line was never printed. I did not run the exactly-one-`usageHelp`-per-file and spec-8.2 grep steps of that script. The diff shows one option in each file and the spec sentence in 8.2.

## Commit

`e4159a7`, `Stephan Wald <stephan@morisoft.de> / Stephan Wald <stephan@morisoft.de>`, four files: `SerialMail.java`, `SendCommand.java`, `SendCommandHelpTest.java`, `docs/spec.md`. Not pushed or tagged. The untracked `.planning/state.json` was left alone. The commit is on `main`, as the orchestrator dispatched.

## Deviations from Plan

None. The plan was executed as written, except that the gate was run in pieces (see above).

## Known Stubs

None.

## Self-Check: PASSED

Commit `e4159a7` exists on `main`; the four files are in it; the new tests ran and passed.
