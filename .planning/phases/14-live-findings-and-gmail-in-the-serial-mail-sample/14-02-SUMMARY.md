---
phase: 14-live-findings-and-gmail-in-the-serial-mail-sample
plan: 02
subsystem: sample-cli
tags: [serial-mail, send-loop, transient-stop, gmail, preflight-warning, wiremock]

requires:
  - phase: 14-01
    provides: transport=gmail account files and GmailEndToEndTest
provides:
  - a stop with exit 3 after 3 rows in a row that failed transiently, in the shared send loop (every transport)
  - send --help and the exit-code text that state the stop
  - Gmail retry (503 with Retry-After) and auth stop (403) proven end to end on WireMock
  - a pre-flight warning when a Gmail run or dry run has more than 500 rows to send
affects: [14-03, 14-06]

actuals:
  tokens: 8400
  tasks: 3
  commits: 3
plan_head_before: f7f2c7511179d0d2554842ae7c4171be778f3df1
plan_head_after: a13724c8fed9154f90177f5dc6b0dd4edca4d55b

tech-stack:
  added: []
  patterns:
    - "One counter in the shared send loop, no transport branch: accepted and permanently failed rows reset it, journal-skipped rows neither count nor reset"
    - "Help text written through the compile-time constant, so the number in the usage cannot drift from the code"

key-files:
  created: []
  modified:
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/FailureHandlingTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GmailEndToEndTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/PreflightTest.java

key-decisions:
  - "MAX_TRANSIENT_ROWS = 3 is a constant next to MAX_ATTEMPTS, with no flag"
  - "The Stopped line of the transient stop is fixed text built from the constant: no row, no address, no server text"
  - "The 500-row count is the first --limit rows minus journal-accepted rows in a real run; a dry run does not open the journal and counts the first --limit rows, with its own wording (a real run would send up to N rows)"
  - "GMAIL_WARNING_ROWS = 500; the warning never stops or prompts, and says Gmail may drop mail, not that it will"

requirements-completed: [CLI-25, CLI-23]

coverage:
  - id: D1
    description: "A Gmail run whose send path answers 503 for every request stops after the third row with exit 3, the Stopped line and the counts line; 12 sends, none for the fourth or fifth row; journal 9 transient and 3 failed"
    requirement: CLI-25
    verification:
      - kind: integration
        ref: "GmailEndToEndTest#threeRowsInARowThatFailTransientlyStopTheGmailRunWithExitThree"
        status: pass
    human_judgment: false
  - id: D2
    description: "The same stop over the recording transport; Graph and SES end-to-end tests unchanged and green"
    requirement: CLI-25
    verification:
      - kind: unit
        ref: "FailureHandlingTest#threeRowsInARowThatFailTransientlyStopTheRunWithExitThree"
        status: pass
      - kind: integration
        ref: "GraphEndToEndTest, SesEndToEndTest"
        status: pass
    human_judgment: false
  - id: D3
    description: "An accepted or permanently failed row starts the count again; a journal-skipped row neither counts nor resets; fewer than three transient rows never stop the run"
    requirement: CLI-25
    verification:
      - kind: unit
        ref: "FailureHandlingTest#anAcceptedOrPermanentlyFailedRowStartsTheCountAgain, rowsTheJournalSkipsNeitherCountNorResetTheStop, fewerThanThreeTransientRowsNeverStopTheRun"
        status: pass
    human_judgment: false
  - id: D4
    description: "send --help states the stop and the extended exit-code sentence; the old exit-3 wording is kept"
    requirement: CLI-25
    verification:
      - kind: unit
        ref: "SendCommandHelpTest#sendUsageStatesTheTransientRowStop, JournalTest#theHelpTextListsTheExitCodes"
        status: pass
    human_judgment: false
  - id: D5
    description: "Gmail 503 with Retry-After is retried after 7 s and accepted; a 403 PERMISSION_DENIED stops the run with exit 3 and Google's message text is in no output and not in the journal"
    requirement: CLI-25
    verification:
      - kind: integration
        ref: "GmailEndToEndTest#transientFailureIsRetriedAndThenAccepted, authFailureStopsTheRunWithExitThree"
        status: pass
    human_judgment: false
  - id: D6
    description: "A Gmail real run or dry run with more than 500 rows to send gets one warning and goes on; 500 rows, --limit, journal-accepted rows and other transports get none"
    requirement: CLI-23
    verification:
      - kind: unit
        ref: "PreflightTest#gmailRunWithMoreThan500RowsToSendIsWarnedAbout, aGmailDryRunWithMoreThan500RowsIsWarnedAbout, exactly500RowsToSendAreNotWarnedAbout, theLimitAndTheJournalLowerTheCount, otherTransportsAreNotWarnedAbout"
        status: pass
    human_judgment: false
  - id: D7
    description: "The wording of the 500-row warning and whether the count should be per run rather than per day"
    requirement: CLI-23
    verification: []
    human_judgment: true
    rationale: "The count rule and the warning text are recorded discretion, correctable by the owner; no test can say whether the wording is what the campaign author needs"

duration: 8min
completed: 2026-12-05
status: complete
---

# Phase 14 Plan 02: Stop after three transient rows in a row, the Gmail failure paths, and the 500-row warning Summary

**The shared send loop stops every run with exit 3 after three rows in a row that failed transiently after all retries (proven on Gmail over WireMock and on the recording transport, stated in `send --help`), the Gmail retry and auth-stop paths are proven end to end, and a Gmail run or dry run with more than 500 rows to send gets one pre-flight warning.**

## Performance

- **Duration:** about 8 min
- **Started:** 2026-12-05T10:55:06Z
- **Completed:** 2026-12-05T11:03Z
- **Tasks:** 3
- **Files modified:** 6 (2 main, 4 test; no new file)
- **Sample module tests:** 253 (was 239), all green; library 726 and the other modules 71 unchanged
- **Diff:** 479 insertions, 2 deletions over three commits

## Accomplishments

- `SendCommand.send` counts rows that end `failed` after the fourth transient attempt. At `MAX_TRANSIENT_ROWS = 3` it prints the third row's `failed:` line, the stderr line `Stopped: 3 rows in a row failed transiently after all retries; a rerun sends them again`, the counts line, flushes both streams and returns 3. There is no transport branch, so Graph, SES and Gmail share it.
- An accepted row and a permanently failed row set the counter to 0. A row the journal skips is a `continue` before the counter and so neither counts nor resets.
- `send --help` has a new footer entry for the stop and the exit-code sentence now ends "3 the run was stopped by a rejected sender or required authentication, or after 3 rows in a row that failed transiently after all retries"; `SerialMail.main` Javadoc says the same.
- GmailEndToEndTest now shows the retry (503 with `Retry-After: 7`, waits 7, 3, 3, 3, 3, six sends), the auth stop (403, reason forbidden, status PERMISSION_DENIED; "Delegation denied" in no output and not in the journal) and the transient stop (12 sends, journal 9 transient and 3 failed, waits 30, 30, 30, 3, ...).
- Pre-flight counts the Gmail rows to send and warns above `GMAIL_WARNING_ROWS = 500`, in a real run (`this run has 501 rows to send through Gmail, more than 500; ...`) and in a dry run (`a real run would send up to 501 rows through Gmail, more than 500 (a dry run does not read the journal); ...`).

## Task Commits

1. **Task 1: stop a run after three rows in a row that failed transiently (tracer)** - `bc1cc5e` (feat)
2. **Task 2: state the transient-row stop in send --help and prove its rules** - `e5a2eeb` (feat)
3. **Task 3: warn when a Gmail run has more than 500 rows to send** - `a13724c` (feat)

**Plan metadata:** the docs commit that holds this SUMMARY, STATE.md and ROADMAP.md.

## Files Created/Modified

- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java` - `MAX_TRANSIENT_ROWS`, `GMAIL_WARNING_ROWS`, the counter and stop, two help footer changes, the pre-flight count and warning
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java` - exit 3 in the `main` Javadoc
- `.../FailureHandlingTest.java` - `FOUR_ROWS`, `FIVE_ROWS`, helpers, four stop tests (one parameterized, two cases)
- `.../GmailEndToEndTest.java` - the stop, retry and auth-stop tests
- `.../SendCommandHelpTest.java` - `sendUsageStatesTheTransientRowStop`
- `.../PreflightTest.java` - `GMAIL_ACCOUNT`, `rows(int)`, five warning tests

## Red before green

- **Task 1 (tracer):** before the counter, both `GmailEndToEndTest.threeRowsInARowThatFailTransientlyStopTheGmailRunWithExitThree` and `FailureHandlingTest.threeRowsInARowThatFailTransientlyStopTheRunWithExitThree` failed on `expected: 3` (the exit code; the run went on to the fourth row and exited 1).
- **Task 2:** only `SendCommandHelpTest.sendUsageStatesTheTransientRowStop` was red before the help edit. The reset, skip and short-campaign cases and the two new Gmail cases passed after Task 1 and are regression guards, as the plan expected.
- **Task 3:** before the pre-flight change exactly two cases failed: `gmailRunWithMoreThan500RowsToSendIsWarnedAbout` and `aGmailDryRunWithMoreThan500RowsIsWarnedAbout`. The 500, `--limit`, journal and other-transport cases passed (no warning existed) and guard the boundary.

## Seeded defect (a gate seen red)

- **Mutation:** removed `transientRows = 0;` after `accepted++` in `SendCommand.send`.
- **First failure line:** `FailureHandlingTest.anAcceptedOrPermanentlyFailedRowStartsTheCountAgain(MailException, String, String)[1]` at `FailureHandlingTest.java:232`, `expected: 1 but was: 3` (the accepted case; the run stopped at the fourth row instead of going on). The permanent case stayed green.
- **Restored** before the commit (`grep -c 'transientRows = 0'` is 3 again) and offline verify green afterwards.

## Gate results

| Gate | Task 1 | Task 2 | Task 3 |
|------|--------|--------|--------|
| Targeted tests ("stop tracer", "stop rules", "warning tests") | ok | ok | ok |
| `./mvnw -B -ntp -o verify` (library 726, other modules 71, sample) | 241 | 248 | 253 |
| Commit gate (files by path, identity, trailer, hygiene) | ok | ok | ok |

Tests changed to fit the transient stop: none. Graph, SES, SendRun and Journal tests ran unchanged and green after the stop went in; `JournalTest.theHelpTextListsTheExitCodes` stayed green because the exit-3 sentence keeps its old words and only adds the stop.

## Decisions Made

- The constant `MAX_TRANSIENT_ROWS = 3` has no flag (the threshold is fixed); the help text writes the number through the constant.
- The stop text names no row, address or error, because each row's `failed:` line on stdout already shows its error and Gmail's message text is never echoed.
- The 500-row count runs on every pre-flight pass without a problem; a real run excludes journal-accepted rows, a dry run counts the first `--limit` rows and says so. Correctable discretion, recorded in the plan.

## Deviations from Plan

None - plan executed exactly as written.

Small departures with no behaviour change:

- `FIVE_ROWS`, `transientRow`, `failTransiently` and `writeAccepted` live in `FailureHandlingTest` as small private helpers (the plan named the constants; the helpers keep the long expected-line lists short).
- `fewerThanThreeTransientRowsNeverStopTheRun` is one test with three runs on separate journals (two rows, three rows with `--limit 2`, and every row skipped by the journal) instead of a parameterized one, because the third case (all rows skipped, exit 0) has different expectations.
- The 500-row warning is built from one expression with the real-run and dry-run wording selected by `dryRun`; the texts are exactly those of the plan.

**Total deviations:** 0 auto-fixed. **Impact on plan:** none.

## Issues Encountered

None.

## Authentication Gates

None. All Gmail and token requests went to WireMock; no real mail was sent and `LiveGmailTest` was not run.

## Known Stubs

None.

## Threat Flags

None. The threat model's mitigations are in place and tested: T-14-07 (the stop at three transient rows, 12 attempts at most), T-14-08 (fixed Stopped text), T-14-09 (Gmail message text asserted absent in stdout, stderr and journal), T-14-10 (no accepted journal line for failed or later rows; stop tests assert the journal row by row).

## User Setup Required

None - no external service configuration required.

## Next Phase Readiness

Plan 14-03 (the Gmail example and dev account files, `.env.sample` mention) builds on the Gmail keys from 14-01 and does not touch the send loop. Plan 14-06's help or doc text can cite the stop as shipped: three rows in a row, every transport, exit 3, rerun sends the failed rows again.

## Self-Check: PASSED

- The six modified files exist and carry the new code (`MAX_TRANSIENT_ROWS = 3`, `GMAIL_WARNING_ROWS = 500`, the new test names).
- Commits `bc1cc5e`, `e5a2eeb` and `a13724c` are on the branch; `git rev-list --count f7f2c75..HEAD` was 3 at SUMMARY time; all authored and committed as the maintainer identity; all three commit gates ok.
- Offline `./mvnw -B -ntp -o verify` green (726, 71, 253 tests) before each commit.

---
*Phase: 14-live-findings-and-gmail-in-the-serial-mail-sample*
*Completed: 2026-12-05*
