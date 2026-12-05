---
phase: 14-live-findings-and-gmail-in-the-serial-mail-sample
plan: 03
subsystem: sample-cli
tags: [gmail, account-file, example-campaign, dev-account, env-sample, wiremock]

requires:
  - phase: 14-01
    provides: transport=gmail in account.properties, both Google token modes, GmailEndToEndTest
  - phase: 14-02
    provides: transient-row stop and the 500-row warning (GmailEndToEndTest changed)
provides:
  - example-campaign/account-gmail.properties, refresh-token mode, sends the example campaign on WireMock as shipped
  - dev-account-gmail-sa.properties and dev-account-gmail-rt.properties, tracked, with ${NAME} references and variable names only
  - .env.sample names the two Gmail dev files (no variable added)
affects: [14-06]

actuals:
  tokens: 3500
  tasks: 2
  commits: 2
plan_head_before: 37cb1954110a3cbc1800ff936283f7baa8ca0155
plan_head_after: 333a1a840b4bb08cb817cd112ce7c56298329e78

tech-stack:
  added: []
  patterns:
    - "One dev account file per auth mode, because keys of both modes in one file fail pre-flight"
    - "Dev account files hold only ${NAME} references and *Env variable names; real values live in .env"

key-files:
  created:
    - morimail-sample-serial/example-campaign/account-gmail.properties
    - morimail-sample-serial/dev-account-gmail-sa.properties
    - morimail-sample-serial/dev-account-gmail-rt.properties
  modified:
    - .env.sample
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/ExampleCampaignTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GmailEndToEndTest.java

key-decisions:
  - "The example Gmail file is in refresh-token mode so it sends on WireMock with two environment variables; the service-account keys are shown as comments"
  - "Two dev files (service account, refresh token); the service-account file reuses MORIMAIL_DEV_GMAIL_SA_SUBJECT as from and leaves mailbox as a comment, so .env.sample needs no new variable"

requirements-completed: [CLI-26]

coverage:
  - id: D1
    description: "The shipped example-campaign/account-gmail.properties sends the example campaign through Gmail on WireMock: five accepted, one token request with the fake client ID, no example-campaign journal, empty stderr, exit 0"
    requirement: CLI-26
    verification:
      - kind: integration
        ref: "GmailEndToEndTest#shippedExampleAccountSendsTheExampleCampaignThroughGmail"
        status: pass
    human_judgment: false
  - id: D2
    description: "The example Gmail file holds only example values and no service-account key is active"
    requirement: CLI-26
    verification:
      - kind: unit
        ref: "ExampleCampaignTest#gmailAccountFileHoldsOnlyExampleValues"
        status: pass
    human_judgment: false
  - id: D3
    description: "Both Gmail dev account files read cleanly with the development variables, and a dry run without them names every unset variable in order"
    requirement: CLI-26
    verification:
      - kind: unit
        ref: "ExampleCampaignTest#devGmailServiceAccountFileReadsTheDevelopmentVariables"
        status: pass
      - kind: unit
        ref: "ExampleCampaignTest#devGmailRefreshTokenFileReadsTheDevelopmentVariables"
        status: pass
      - kind: unit
        ref: "ExampleCampaignTest#devGmailServiceAccountDryRunNamesEveryUnsetVariable"
        status: pass
      - kind: unit
        ref: "ExampleCampaignTest#devGmailRefreshTokenDryRunNamesEveryUnsetVariable"
        status: pass
      - kind: unit
        ref: "ExampleCampaignTest#devGmailAccountDryRunsUseTheDevelopmentVariables"
        status: pass
    human_judgment: false
  - id: D4
    description: ".env.sample names the two Gmail dev files, keeps its 16 empty Gmail variable lines, and .gitignore still covers Google key files"
    requirement: CLI-26
    verification:
      - kind: other
        ref: "plan Task 2 dev-files gate and ignore-patterns gate (shell, both printed ok)"
        status: pass
    human_judgment: false

duration: 25min
completed: 2026-12-05
status: complete
---

# Phase 14 Plan 03: The example and development Gmail account files Summary

**An example Gmail account file (refresh-token mode) that sends the example campaign on WireMock exactly as shipped, plus one tracked development account file per Gmail mode with `${NAME}` references only, named in `.env.sample`.**

## Performance

- **Duration:** about 25 min
- **Completed:** 2026-12-05T11:07Z
- **Tasks:** 2
- **Files modified:** 6 (3 created, 3 modified)

## Accomplishments

- `example-campaign/account-gmail.properties`: `account.id=gmail-main`, `transport=gmail`, an example.com sender, the fake client ID `0000000000-example.apps.googleusercontent.com`, `clientSecretEnv=MAIL_GMAIL_CLIENT_SECRET`, `refreshTokenEnv=MAIL_GMAIL_REFRESH_TOKEN`; `keyFile` and `mailbox` only as comments, with a note that keys of both modes in one file stop the run in pre-flight.
- `GmailEndToEndTest.shippedExampleAccountSendsTheExampleCampaignThroughGmail` sends the example campaign through the file as shipped: five accepted lines, `accepted 5, skipped 0, failed 0`, exit 0, empty stderr, five sends, one token request with the fake client ID, and no `example-campaign/journal.jsonl` (the journal goes to a temp directory).
- `dev-account-gmail-sa.properties` (`from=${MORIMAIL_DEV_GMAIL_SA_SUBJECT}`, `keyFile=${MORIMAIL_DEV_GMAIL_SA_KEY_FILE}`) and `dev-account-gmail-rt.properties` (`clientId`, `from` as references, `clientSecretEnv` and `refreshTokenEnv` as variable names), both tracked and ASCII only.
- `.env.sample`: comment text only, in the header paragraph and the Gmail block. No variable added: 16 empty `MORIMAIL_DEV_GMAIL_` lines before and after, none with a value.
- `.gitignore` re-checked with the Phase 13 command: five Google key file names ignored; `.planning/config.json`, `morimail/pom.xml` and a research cache JSON not ignored.

## Task Commits

1. **Task 1: example Gmail account file, proven end to end** - `2325c9f` (feat)
2. **Task 2: Gmail development account files and .env.sample mention** - `333a1a8` (feat)

**Plan metadata:** the docs commit that follows this summary.

## Test results

- Sample module test count: 260 after this plan (253 before Task 1, 255 after Task 1, 260 after Task 2); library 726 and 71 in the other module, `./mvnw -B -ntp -o verify` BUILD SUCCESS after each task.
- Red before the files existed (Task 1, run before the properties file was written): `ExampleCampaignTest.gmailAccountFileHoldsOnlyExampleValues` and `GmailEndToEndTest.shippedExampleAccountSendsTheExampleCampaignThroughGmail`, both failing, then green after the file was added.
- Task 2: the five new dev-file tests were written before the two files, but I did not run them red first; I created the files and ran the suite once, which was green. The plan only asked for red-first in Task 1.
- Gate results: example file gate ok, shipped example ok, dev files gate ok, ignore patterns ok, dev file tests ok, offline verify ok (twice), commit gate ok for both commits (maintainer identity, trailer, no non-example address, no key or token material, no planning ID, no home path).

## Files Created/Modified

- `morimail-sample-serial/example-campaign/account-gmail.properties` - the example Gmail account, refresh-token mode
- `morimail-sample-serial/dev-account-gmail-sa.properties` - Gmail dev account, service-account mode
- `morimail-sample-serial/dev-account-gmail-rt.properties` - Gmail dev account, refresh-token mode
- `.env.sample` - comment text naming the two dev files
- `morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/ExampleCampaignTest.java` - example-values, dev-file read and dev-file dry-run tests
- `morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GmailEndToEndTest.java` - the shipped-file end-to-end test

## Decisions Made

- Refresh-token mode for the example file so it runs on WireMock with two environment variables; service-account keys are comments.
- Two dev files, one per mode; the service-account file leaves `mailbox` as a comment (it defaults to `from`), so no new `.env.sample` variable is needed.

## Deviations from Plan

None - plan executed exactly as written.

## Issues Encountered

None.

## User Setup Required

None - no external service configuration required. To use the dev files, fill the `MORIMAIL_DEV_GMAIL_*` lines in your own `.env` (see `.env.sample`).

## Next Phase Readiness

Plan 14-06 can refer to the three Gmail account files. No blockers.

## Self-Check: PASSED

- FOUND: the three created properties files and the three modified files.
- FOUND: commits 2325c9f and 333a1a8 on main (maintainer identity); `commits: 2` measured from the plan ledger.
