---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
plan: 03
subsystem: serial-mail-sample
tags: [ses, example-files, env-sample, wiremock, retry, auth-stop]

requires:
  - phase: 11-live-findings-and-ses-in-the-serial-mail-sample
    provides: plan 11-02, transport=ses in account.properties, SES pre-flight checks and SesEndToEndTest
provides:
  - "example-campaign/account-ses.properties, the example SES account that sends the example campaign as shipped"
  - "dev-account-ses.properties reading MORIMAIL_DEV_SES_* (secret and session token by named variable)"
  - ".env.sample SES section: eight variables, empty active lines, hint per variable, six commented example lines"
  - "SesEndToEndTest: shipped-file send, 503 retry with Retry-After 7, 403 auth stop with exit 3, credential hygiene"
affects: [12-docs]

requirements-completed: [CLI-21]

actuals:
  tokens: 14000
  tasks: 3
  commits: 3
plan_head_before: 5323a2822bd8148b9b5660050c40dd419adb2cdf
plan_head_after: 4cd139db573356749e907bb0b23fe5649db7d719

key-files:
  created:
    - morimail-sample-serial/example-campaign/account-ses.properties
    - morimail-sample-serial/dev-account-ses.properties
  modified:
    - morimail-sample-serial/example-campaign/account.properties
    - .env.sample
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/ExampleCampaignTest.java

key-decisions:
  - "Both SES account files ship sessionTokenEnv commented out (a present key with an empty variable fails pre-flight by D-09); the comments say to remove the # for temporary credentials"
  - "D-13 read as: empty active lines in .env.sample, commented example lines for six variables, hint only for the secret and the session token"

duration: 9 min
completed: 2026-12-01
status: complete
---

# Phase 11 Plan 03: The shipped SES account files, the .env.sample entries, and the SES failure path end to end Summary

**The shipped `account-ses.properties` sends the example campaign through SES on WireMock as it is, a 503 with `Retry-After: 7` is retried after 7 s, a 403 `InvalidSignatureException` stops the run with exit 3, and neither the test secret nor the test session token reaches stdout, stderr or the journal.**

## Performance

- **Duration:** about 9 min (08:12 to 08:21Z)
- **Tasks:** 3
- **Files:** 6 (2 created, 4 modified); no main source change

## Accomplishments

- `example-campaign/account-ses.properties` holds exactly the six keys of D-11 plus the commented `# sessionTokenEnv=MAIL_SES_SESSION_TOKEN`. `account.properties` gained one comment line pointing at it and is otherwise unchanged.
- `SesEndToEndTest.shippedExampleAccountSendsTheExampleCampaignThroughSes`: the shipped file is passed as `--account` unchanged with only `MAIL_SES_SECRET_ACCESS_KEY` set; 5 POSTs signed for `AKIAIOSFODNN7EXAMPLE` in `eu-central-1`, no `x-amz-security-token` header, no journal in `example-campaign/`.
- `transientFailureIsRetriedAndThenAccepted`: first POST 503 `ServiceUnavailable`, `Retry-After: 7`; output `[1/5] anna@example.org transient, retry 1/3 in 7s` then accepted, waits 7, 3, 3, 3, 3 s, 6 POSTs, journal of 6 lines whose first has errorClass `TransientMailException` and the request-id message.
- `authFailureStopsTheRunWithExitThree`: 403 `InvalidSignatureException` for clara; exit 3, exact stdout and the single stderr line, the body text "Signature expired" appears nowhere, 3 POSTs, journal anna and ben accepted, clara failed with `AuthRequiredException`; david and emma get no request and no journal line.
- `dev-account-ses.properties` (D-12) and the `.env.sample` SES section (D-13): all eight `MORIMAIL_DEV_SES_*` variables with an empty active line each; six have a commented example line directly above (`eu-central-1`, `AKIAIOSFODNN7EXAMPLE`, `sender@example.com`, `recipient@example.org`, `unverified@example.com`, `1`); the secret and the session token have the hint only. The header names the new dev file.
- `ExampleCampaignTest`: `sesAccountFileHoldsOnlyExampleValues`, `devSesAccountFileReadsTheDevelopmentVariables`, `devSesAccountDryRunNamesEveryUnsetVariable` (exit 2, problems for from, region, accessKeyId in that order).

## Task Commits

1. Task 1 (tracer): ship the SES example account file: `f73f37d`
2. Task 2: prove SES retry, auth stop and credential hygiene end to end: `87c93e2`
3. Task 3: add the SES dev account file and .env.sample entries: `4cd139d`

All three authored and committed as Stephan Wald <stephan@morisoft.de>.

## Tests

- Offline `./mvnw -B -ntp -o verify` after each task: `BUILD SUCCESS`. Counts after Task 3: library 529, 71, sample 207, 0 failures (sample was 201 before this plan: +1 shipped-file, +2 failure path, +1 example file, +2 dev file, which gives 207).
- Tracer gate: shipped file sent through SES on WireMock, the example file gate, the Graph example unchanged (`accountFileHoldsOnlyExampleValues` untouched and green).
- Shipped files gate (.env.sample and dev file), commit gates (exact files, identity, trailer, no foreign address, key id, 12-digit number, look-alike string or home path in added lines): all ok. Counts on `.env.sample`: 8 SES variables, 8 empty active lines, 6 commented example lines, 0 AWS secret or token look-alikes.
- No `-Plive` build, no real mail, no push.

## Console paths written into .env.sample

Checked on 2026-12-01 against the current AWS pages:

- "Amazon SES console > Configuration > Identities > Create identity": confirmed on https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html ("In the navigation pane, under Configuration, choose Identities. Choose Create identity.").
- "AWS console > your user name (upper right) > Security credentials > Access keys > Create access key", and that AWS shows the secret only once (Show, or Download .csv file): confirmed on https://docs.aws.amazon.com/IAM/latest/UserGuide/access-key-self-managed.html. The page describes a user creating their own key; the plan's "IAM console > Users" path was not on the page and was not written.
- The region hint names no console path (none firmly known).

## Seeded defects (owner rule: a gate seen red)

1. **Task 1.** Mutation: removed the `# ` before `sessionTokenEnv` in `example-campaign/account-ses.properties`. Result: only `SesEndToEndTest.shippedExampleAccountSendsTheExampleCampaignThroughSes` failed (10 tests run, 1 failure), at its `err()` is empty assertion: `Expecting empty but was: "account: sessionTokenEnv: the environment variable it names is not set or is empty / Pre-flight failed with 1 problem(s); nothing was sent."` Restored by `sed`; the example file gate (exact commented line) passed before the commit.
2. **Task 2.** Mutation: commented out `line.put("errorClass", error.getClass().getSimpleName());` in `Journal.append`. Result: exactly `transientFailureIsRetriedAndThenAccepted` and `authFailureStopsTheRunWithExitThree` failed (12 run, 2 failures), first as a NullPointerException on the missing field, then, after the test used `path(...)` instead of `get(...)`, as `expected: "TransientMailException" but was: ""` and `expected: "AuthRequiredException" but was: ""`. Restored with `git checkout -- Journal.java`; `git diff --quiet` on it was clean, and the commit does not touch it.

## Deviations from Plan

1. **[Minor] `path(...)` instead of `get(...)` for errorClass and errorMessage in the two new tests.** The first red run showed a NullPointerException, which says nothing about the missing field. Switching to `path(...)` turns it into a readable assertion failure; the seeded run was repeated with that form. File: SesEndToEndTest.java, commit 87c93e2.
2. **[Minor] `REQUEST_ID` constant added in Task 2** (the 11-02 summary had deferred it to this plan, as noted in the dispatch).

No Rule 1 to 3 fixes were needed. **Total deviations:** 2 minor, no impact on behaviour.

## Authentication Gates

None.

## Open for the owner (orchestrator choices at plan check, correctable)

- **D-13 reading:** "example values only" means no real value may appear. The active `.env.sample` SES lines are empty (so LiveSesTest skips itself without an SES account, and `set -a; . ./.env` ignores the commented examples), six variables have a commented example line, and the secret and the session token have only their hint. Alternative: pre-filled active lines, which would make a Graph-only `-Plive` run fail.
- **Session token line:** `dev-account-ses.properties` (and the example file) ship `sessionTokenEnv` commented out so a long-term IAM key needs no edit. Alternative: an empty token variable counts as no token, a one-line change in `SerialMail.sesMailer`, after which the line could ship active.

## Known Stubs

None.

## Threat Flags

None. Only AWS documented example values, example.com and example.org appear in the three commits; no new endpoint or trust boundary.

## Next Phase Readiness

Plan 11-03 is the last plan of Phase 11. Phase 12 (documentation, live-status column) can start once the phase is verified.

## Self-Check: PASSED

- FOUND: account-ses.properties, dev-account-ses.properties, .env.sample, SesEndToEndTest.java, ExampleCampaignTest.java
- FOUND commits: f73f37d, 87c93e2, 4cd139d
- `./mvnw -B -ntp -o verify`: BUILD SUCCESS (529 + 71 + 207 tests, 0 failures)
