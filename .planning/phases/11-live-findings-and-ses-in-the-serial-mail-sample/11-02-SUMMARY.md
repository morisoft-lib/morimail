---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
plan: 02
subsystem: serial-mail-sample
tags: [ses, account-file, pre-flight, wiremock, sigv4]

requires:
  - phase: 10-ses-transport
    provides: SesTransportProvider (options region, accessKeyId, secretAccessKey, sessionToken, baseUrl) and SesTransport.validate
  - phase: 11-live-findings-and-ses-in-the-serial-mail-sample
    provides: plan 11-01, the recorded live findings (no mapping or limit change)
provides:
  - "account.properties key transport (graph or ses; absent or blank means graph) and the SES keys region, accessKeyId, secretAccessKeyEnv, sessionTokenEnv"
  - "SerialMail.mailer SES branch (private sesMailer) with secrets read from named environment variables"
  - "SesEndToEndTest: the example campaign through SES on WireMock, rerun, and the SES pre-flight cases"
  - "--account help names transport=ses"
affects: [11-03, 12-docs]

actuals:
  tokens: 5700
  tasks: 2
  commits: 2
plan_head_before: 535e8db498fbefab7657a8e794c42808673a7120
plan_head_after: 2745bfb111c5b5c27f3885751a52d272d7d07e27

tech-stack:
  added: []
  patterns: ["one flat AccountFile record with required-key checks per transport; keys of the other transport ignored"]

key-files:
  created:
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  modified:
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/AccountFileTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendRunTest.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java

key-decisions:
  - "sessionTokenEnv rule (orchestrator choice at plan check, OPEN for the owner to confirm): the key absent means no token and no x-amz-security-token header; the key present but naming an unset or empty variable fails pre-flight (D-09 as written). The alternative, an empty variable counting as no token, is a one-line change in SerialMail.sesMailer"
  - "transport values are matched exactly: SES in capitals is an unknown value and stops pre-flight (correctable to case-insensitive in one line)"
  - "Unknown transport message is fixed text naming the key and the allowed values, never the value; an unknown transport also requires from, so the problem order is account.id, from, transport"

requirements-completed: [CLI-19, CLI-20]

duration: 4 min
completed: 2026-12-01
status: complete
---

# Phase 11 Plan 02: A serial mail through an SES account file, with SES pre-flight checks Summary

**`transport=ses` in account.properties sends the example campaign through SES (five SigV4-signed SendEmail POSTs on WireMock, session token header, inline logo with ContentId), a rerun sends nothing, and every SES account problem stops pre-flight with exit 2 naming a key or variable and never a value.**

## Performance

- **Duration:** 4 min (2026-12-01T08:10:39Z to 08:14:32Z)
- **Tasks:** 2
- **Files:** 8 (1 created, 7 modified)

## Accomplishments

- `AccountFile` is one record with 12 components. `transport` is normalised (absent or blank becomes `graph`). Graph problems keep today's order; SES requires account.id, from, region, accessKeyId, secretAccessKeyEnv; any other transport value yields `<file>: key 'transport' must be graph or ses`.
- `SerialMail.mailer` gained one parameter, `sesBaseUrl` (null in `realMailer`, so the SES provider derives `https://email.<region>.amazonaws.com`) and a private `sesMailer`. There is no `baseUrl` key in account.properties and the sample main sources are still five files.
- `SesEndToEndTest.exampleCampaignIsSentThroughSesOnceAndARerunSendsNothing`: 5 POSTs on `/v2/email/outbound-emails`, one per recipient, `Credential=AKIAIOSFODNN7EXAMPLE/.../eu-central-1/ses/aws4_request`, `x-amz-security-token` equal to the session token, Html and Text bodies, info.pdf and sample.png as ATTACHMENT, logo.png as INLINE with ContentId logo. The rerun prints `skipped (journal)` five times and sends nothing. `test-secret` and `test-session-token+/=` appear in neither stdout, stderr nor the journal, after both runs.
- Pre-flight cases (all exit 2, one problem line plus the summary, no request, no journal): unset or empty secret variable, unset or empty token variable, the "names an environment variable, it does not hold the secret/session token itself" hints with sentinels never printed, a malformed region (`account: option region must be a region name such as eu-central-1`), and a `setup.bat` attachment (`mailer.validate rejected the mail: attachment setup.bat: SES does not accept the file extension .bat (AWS list of unsupported attachment types) (all 3 rows)`). SendCommand needed no code path for it.
- `--account` help: "With transport=ses it sends through Amazon SES; without a transport key it sends through Microsoft Graph."

## Task Commits

1. Task 1 (tracer): send a serial mail through an SES account file: `c928b09`
2. Task 2: check SES account files in pre-flight: `2745bfb`

## Tests

- Sample module: 201 tests (was 180 before this plan), 0 failures. Full offline verify after Task 2: library 529, 71, sample 201, `BUILD SUCCESS`. After Task 1: 529 + 71 + 180, `BUILD SUCCESS`.
- Task 2 tests red before the implementation step: `AccountFileTest.unknownTransportStopsPreflightWithoutItsValue`, `AccountFileTest.transportValuesAreMatchedExactly` (an extra case added by this run) and `SendCommandHelpTest.sendUsageNamesTheSesTransport`. 50 tests ran in that red run (AccountFileTest 39, SendCommandHelpTest 2, SesEndToEndTest the rest), 3 failures.
- Regression guards (green before the implementation step, because Task 1 already built them): `transportAbsentOrBlankMeansGraph`, `sesFormIsEnough`, `missingSesKeyIsAProblem`, `otherTransportKeysAreIgnored`, `secretEnvTypoInAnSesFileNamesTheSesKey`, `accessKeyIdReferenceIsExpanded` and the six SES pre-flight cases in SesEndToEndTest.

## Seeded defect (owner rule: a gate seen red)

- Mutation: in `SendCommand.send`, `if (journal.isAccepted(key))` became `if (false && journal.isAccepted(key))`.
- Result: `SesEndToEndTest.exampleCampaignIsSentThroughSesOnceAndARerunSendsNothing` failed at SesEndToEndTest.java line 149, the rerun's `outLines` assertion, after all first-run checks had passed. Failure message began: `Expecting actual: ["[1/5] anna@example.org accepted", ... "accepted 5, skipped 0, failed 0"] to contain exactly (and in same order): ["[1/5] anna@example.org skipped (journal)", ...`.
- Restored before the commit: `git diff --quiet -- SendCommand.java` was clean. The final Task 1 commit does not touch SendCommand.java.

## Deviations from Plan

1. **[Scope, minor] Extra test `transportValuesAreMatchedExactly`.** The plan lists the exact-match rule (SES in capitals is unknown) as a flagged assumption but names no test. One test pins it. Files: AccountFileTest.java. Commit 2745bfb.
2. **[Plan detail not used] `REQUEST_ID` constant in SesEndToEndTest.** The plan lists it among the constants, but no test in this plan uses it (it belongs to the failure-path tests of Plan 11-03), so it was left out rather than add an unused constant.

No Rule 1 to 3 fixes were needed. **Total deviations:** 2 minor, no impact on behaviour.

## Authentication Gates

None.

## Open for the owner

- **sessionTokenEnv rule** (orchestrator choice at plan check): key absent means no token; key present but naming an unset or empty variable fails pre-flight. Plan 11-03 ships the dev file with the key commented out so a long-term IAM key works. The alternative (empty variable counts as no token) is a one-line change in `SerialMail.sesMailer`.
- `transport` matching is exact and case-sensitive (flagged assumption, one-line change).
- Parallel runs on one campaign can still double-send, as with Graph (journal has no lock; unchanged, untested).

## Known Stubs

None.

## Threat Flags

None. No new network endpoint or trust boundary beyond the plan's threat model (T-11-03 to T-11-07 are covered by the sentinel and no-credential tests).

## Next Phase Readiness

Ready for Plan 11-03 (shipped example and dev SES account files, `.env.sample`, retry and auth-stop tests for CLI-21). No `-Plive` build was run, no real mail was sent, nothing was pushed.

## Self-Check: PASSED

- FOUND: SesEndToEndTest.java, AccountFile.java, SerialMail.java, SendCommand.java, AccountFileTest.java, SendCommandHelpTest.java
- FOUND commits: c928b09, 2745bfb
- `./mvnw -B -ntp -o verify`: BUILD SUCCESS (529 + 71 + 201 tests, 0 failures)
