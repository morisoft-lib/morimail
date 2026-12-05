---
phase: 14-live-findings-and-gmail-in-the-serial-mail-sample
plan: 01
subsystem: sample-cli
tags: [gmail, google-oauth, service-account, refresh-token, account-file, preflight, wiremock]

requires:
  - phase: 13
    provides: GmailTransport and GoogleCredentials in the library
provides:
  - transport=gmail in account.properties, in both Google token modes
  - Gmail pre-flight checks (one mode per file, mailbox must be the from address, unset variables, unusable key files)
  - GmailEndToEndTest, the example campaign through Gmail on WireMock
affects: [14-02, 14-03, 14-06]

actuals:
  tokens: 21000
  tasks: 2
  commits: 2
plan_head_before: f939f0dd17536669f1b97138262002a32ece3806
plan_head_after: f513abd033327256fb7731e64532f0f19093240d

tech-stack:
  added: []
  patterns:
    - "Fixed-text key-file failures with no exception cause, because the library message names the path"
    - "Secrets read from named environment variables; the message names the key, never the value"

key-files:
  created:
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GmailEndToEndTest.java
  modified:
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/AccountFileTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendRunTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java

key-decisions:
  - "AccountFile stays one record, now 16 components (keyFile, mailbox, clientSecretEnv, refreshTokenEnv appended); no new main class"
  - "SerialMail.mailer gains gmailBaseUrl and googleTokenEndpoint; realMailer passes null so Google's own hosts are used"
  - "Service-account subject is the mailbox key when present, otherwise the from address"
  - "The mailbox check lives in AccountFile, so it also runs in a dry run and before any key file is read"
  - "transport values are matched exactly: graph, ses, gmail"

requirements-completed: [CLI-22, CLI-24]

coverage:
  - id: D1
    description: "An account file with transport=gmail and a refresh token sends the example campaign through Gmail on WireMock with one token request, and a rerun sends nothing"
    requirement: CLI-22
    verification:
      - kind: integration
        ref: "GmailEndToEndTest#exampleCampaignIsSentThroughGmailWithARefreshTokenOnceAndARerunSendsNothing"
        status: pass
    human_judgment: false
  - id: D2
    description: "An account file with a service-account key file sends the example campaign as the from mailbox (JWT sub is the from address)"
    requirement: CLI-22
    verification:
      - kind: integration
        ref: "GmailEndToEndTest#serviceAccountKeyFileSendsTheExampleCampaignAsTheFromMailbox"
        status: pass
    human_judgment: false
  - id: D3
    description: "Mixed, missing or no Gmail credential keys stop pre-flight with exit 2 naming the key, never a value"
    requirement: CLI-22
    verification:
      - kind: unit
        ref: "AccountFileTest#gmailKeysOfBothModesAreOneProblem, gmailWithoutCredentialIsOneProblem, mailboxWithoutKeyFileNamesKeyFile, missingGmailRefreshTokenKeyIsAProblem, missingGmailServiceAccountKeyIsAProblem, gmailProblemsNeverEchoAValueFromTheFile"
        status: pass
    human_judgment: false
  - id: D4
    description: "A service-account from address that is not the mailbox stops pre-flight; a case-only difference sends and the mailbox as written is the JWT sub"
    requirement: CLI-24
    verification:
      - kind: unit
        ref: "AccountFileTest#mailboxMustBeTheFromAddressIgnoringCase"
        status: pass
      - kind: integration
        ref: "GmailEndToEndTest#mailboxThatIsNotTheFromAddressStopsPreflight, mailboxThatDiffersOnlyInCaseIsTheTokenSubject"
        status: pass
    human_judgment: false
  - id: D5
    description: "Unset or empty secret and token variables, a missing key file and an unusable key file stop pre-flight without the value or the path"
    requirement: CLI-22
    verification:
      - kind: integration
        ref: "GmailEndToEndTest#missingClientSecretIsAPreflightProblem, missingRefreshTokenIsAPreflightProblem, secretValueInClientSecretEnvGetsAHint, tokenValueInRefreshTokenEnvGetsAHint, missingKeyFileIsAPreflightProblemWithoutThePath, unusableKeyFileIsAPreflightProblemWithoutPathOrContent"
        status: pass
    human_judgment: false
  - id: D6
    description: "Graph and SES account files work unchanged; --help names transport=gmail"
    verification:
      - kind: integration
        ref: "GraphEndToEndTest, SesEndToEndTest, SendRunTest, AccountFileTest#otherTransportsIgnoreTheGmailKeys, SendCommandHelpTest#sendUsageNamesTheGmailTransport"
        status: pass
    human_judgment: false

duration: 25min
completed: 2026-12-05
status: complete
---

# Phase 14 Plan 01: A serial mail through a Gmail account file, with the Gmail pre-flight checks Summary

**`transport=gmail` in account.properties sends the example campaign through Gmail in refresh-token and service-account mode (proven on WireMock), with pre-flight checks for mixed or missing keys, the delegated mailbox, unset variables and unusable key files, none of which print a value.**

## Performance

- **Duration:** about 25 min
- **Completed:** 2026-12-05T10:54Z
- **Tasks:** 2
- **Files modified:** 9 (1 new test class, 2 main files plus SendCommand, 6 existing test files)
- **Sample module tests:** 239, all green (library 726 and 71 in the other modules unchanged)

## Accomplishments

- Refresh-token mode: clientId plus two named environment variables (client secret, refresh token) become `GoogleCredentials.withRefreshToken`; one token request per run.
- Service-account mode: `keyFile` is read once through `GoogleCredentials.withServiceAccountKeyFile`; the JWT subject is `mailbox` when present, otherwise `from`.
- The example campaign goes out as five POSTs to the Gmail media-upload path in both modes (message/rfc822, bearer token, From line, one To per mail, info.pdf, sample.png, inline logo with Content-ID); a rerun prints "skipped (journal)" five times and makes no request at all.
- Pre-flight: one mode per file (mixed keys and no credential are one problem each), mailbox alone names `keyFile`, a mailbox that is not the from address (whole address, ignoring case) stops with exit 2 and names neither address.
- Unset or empty secret/token variables, a missing key file and three shapes of unusable key file give fixed lines with no value and no path.
- `--account` help names `transport=gmail` and the Gmail API; the unknown-transport text lists all three transports.

## Task Commits

1. **Task 1: send a serial mail through a Gmail account file (tracer)** - `744cb32` (feat)
2. **Task 2: check Gmail account files in pre-flight** - `f513abd` (feat)

**Plan metadata:** the docs commit that holds this SUMMARY, STATE.md and ROADMAP.md.

## Files Created/Modified

- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java` - four new components, `requireGmail`, transport text
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java` - gmail branch (`gmailMailer`, `serviceAccountCredentials`), two new `mailer` parameters
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java` - `--account` description
- `morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GmailEndToEndTest.java` - new, 14 test runs, both modes, rerun, pre-flight cases
- `AccountFileTest.java`, `SendCommandHelpTest.java` - new Gmail cases, two transport-text expectations changed
- `GraphEndToEndTest.java`, `SesEndToEndTest.java`, `SendRunTest.java` - two `null` arguments added to the `SerialMail.mailer` call

## Decisions Made

- One record, no new main class (Rule 0): the sample main sources are still five files.
- The mailbox check sits in `AccountFile`, so a dry run and a run with a missing key file both report it before any key file is read.
- Key-file failures carry no exception cause, because the library message names the path from account.properties.
- Flagged assumptions from the plan kept as written: the mailbox check is only for service-account mode; `transport` is matched exactly; parallel runs on one campaign can still double-send (journal has no lock, unchanged).

## Seeded defect (a gate seen red)

- **Mutation:** in `SerialMail.serviceAccountCredentials`, the subject line `account.mailbox() != null ? account.mailbox() : account.from()` was replaced by `account.id()`.
- **First failure line:** `GmailEndToEndTest.serviceAccountKeyFileSendsTheExampleCampaignAsTheFromMailbox:272` with `expected: "newsletter@example.com"` and `but was: "gmail-sa"` (the sub assertion). The refresh-token test stayed green.
- **Restored** before the commit; the offline verify afterwards was green.
- A second mutation in Task 2 (`equalsIgnoreCase` changed to `equals`) failed `AccountFileTest.mailboxMustBeTheFromAddressIgnoringCase` and `GmailEndToEndTest.mailboxThatDiffersOnlyInCaseIsTheTokenSubject`; restored.

## Task 2 red-before-green

Before the implementation step these nine cases failed: `AccountFileTest.gmailKeysOfBothModesAreOneProblem`, `gmailWithoutCredentialIsOneProblem`, `mailboxWithoutKeyFileNamesKeyFile`, `mailboxMustBeTheFromAddressIgnoringCase`, `gmailProblemsNeverEchoAValueFromTheFile`, `unknownTransportStopsPreflightWithoutItsValue`, `transportValuesAreMatchedExactly`, `GmailEndToEndTest.mailboxThatIsNotTheFromAddressStopsPreflight` and `SendCommandHelpTest.sendUsageNamesTheGmailTransport`.

The following already passed after Task 1 and are regression guards: the missing-key cases (`missingGmail*KeyIsAProblem`), the unset/empty variable and hint cases, the key-file cases, `mailboxThatDiffersOnlyInCaseIsTheTokenSubject`, `gmailRefreshTokenFormIsEnough`, `gmailServiceAccountFormIsEnough`, `otherTransportsIgnoreTheGmailKeys`.

## Deviations from Plan

### Auto-fixed Issues

None - no rule 1 to 3 deviations.

### Small departures (no behaviour change)

- `runLimited` and `assertPreflight` were added to `GmailEndToEndTest` in Task 2, where they are first used, instead of Task 1 (they would have been unused in Task 1).
- The plan's note that dropping the `equalsIgnoreCase` check fails `mailboxThatIsNotTheFromAddressStopsPreflight` is not what happens (that case fails on a different address, not on case). The gate that goes red under the `equals` mutation is the case-insensitive pair named above. The checks are all in place; only the planning note was imprecise.

**Total deviations:** 0 auto-fixed. **Impact on plan:** none.

## Issues Encountered

None. The tracer tests passed on the first run.

## Authentication Gates

None. All Gmail and token requests went to WireMock; no real mail was sent and `LiveGmailTest` was not run.

## Known Stubs

None.

## Threat Flags

None. The new surface (account-file keys, key file read, environment variables) is the one in the plan's threat model.

## User Setup Required

None - no external service configuration required.

## Next Phase Readiness

Plan 14-02 (stop after three transient rows, 500-row warning) can build on the same sample module; it does not touch the Gmail keys. Plan 14-03 can ship the Gmail example and dev account files against these keys; problem order for `${NAME}` references follows the record order (keyFile after sessionTokenEnv, clientId before from).

## Self-Check: PASSED

- GmailEndToEndTest.java, AccountFile.java and SerialMail.java exist.
- Commits 744cb32 and f513abd are on the branch; both authored and committed as the maintainer identity; both commit gates ok.
- Offline `./mvnw -B -ntp -o verify` green (726, 71, 239 tests) before each commit.

---
*Phase: 14-live-findings-and-gmail-in-the-serial-mail-sample*
*Completed: 2026-12-05*
