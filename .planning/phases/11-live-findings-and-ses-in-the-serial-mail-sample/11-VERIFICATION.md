---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
verified: 2026-12-04T12:00:00Z
status: passed
score: 4/4 must-haves verified
covered_files:
  - .env.sample
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-01-PLAN.md
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-01-SUMMARY.md
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-02-PLAN.md
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-02-SUMMARY.md
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-03-PLAN.md
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-03-SUMMARY.md
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md
  - morimail-sample-serial/dev-account-ses.properties
  - morimail-sample-serial/example-campaign/account-ses.properties
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/AccountFileTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
covered_digest: "v4:sha256:e6282b47618abdfd013863f1d69fc0f7178a5eaf3a5af47cfb33882206d089ed"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: passed
  previous_score: 4/4
  gaps_closed: []
  gaps_remaining: []
  regressions: []
---

# Phase 11: Live Findings and SES in the Serial-Mail Sample Verification Report

**Phase Goal:** The SES transport behaves the way real SES answered in the owner's live run, and a campaign author can send a serial mail through SES by pointing `account.properties` at an SES account.
**Verified:** 2026-12-04
**Status:** passed
**Re-verification:** Yes. The earlier report (passed, 2026-12-02, commit `69c5d2e`) went stale because covered files changed afterwards. It had no `gaps:` to close. I re-checked the earlier verdict against the current code at HEAD `178007c`.

## What changed since the previous verification

`git diff 69c5d2e HEAD` over the covered files and the sample sources shows these changes:

| Commit | File | Change | Effect on the goal |
|--------|------|--------|--------------------|
| `ecd6ede` | `SesTransport.java`, `SesErrorMappingTest.java` | `SignatureDoesNotMatch` removed from `AUTH_TYPES`. The signature-name comment rewritten. | None on behavior. `failure()` still maps a 403 with no known type to `AuthRequiredException` with the same message. Pinned by `SesErrorMappingTest.unknownTypeFallsBackToStatus`, which sends a typed 403 `SignatureDoesNotMatch` and asserts the exception and message (lines 174 to 182). It passes in my run. |
| `4a240e6` | `SerialMail.java`, `SendCommand.java` | The `help` field moved below the constants, and a comment says picocli sets it. | None. `SendCommandHelpTest` (4 tests) passes. |
| `1f588b6`, `7e3cfdd`, `4f523fd`, `178007c` (quick task 261204-abq) | `SesTransport.java`, `SendCommand.java`, `Campaign.java`, `GraphEndToEndTest.java`, `SesEndToEndTest.java` | Comments and Javadoc only. Internal planning IDs replaced by plain wording. | None. I read the whole diff, and there is no non-comment line in it. |
| `19d7080`, `54174f5` | `11-REVIEW-DISPOSITION.md` | The five review findings triaged: IN-01, IN-02, IN-03 fixed, WR-01 and WR-02 skipped as accepted, documented trade-offs. | Closes the "open" items the earlier report mentioned. None affects a success criterion. |
| Phase 12 work (docs only) | outside the covered files | Reviewed and verified separately in `12-VERIFICATION.md`. | Not re-examined here. |

The limits are unchanged: `MAX_MESSAGE_BYTES` (40,000,000), `MAX_RECIPIENTS` (50), `MAX_FILE_NAME` (255), `MAX_TYPE_OR_ID` (78) and `BLOCKED_EXTENSIONS` are still in `SesTransport.java`. `SesValidateTest` is untouched since `980d60c`. `SesErrorMappingTest` changed since `980d60c` only by the 4 added and 1 changed lines for `SignatureDoesNotMatch`.

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | Live findings applied: mapping and limits match the real responses, every error-table row keeps a WireMock test, findings recorded with what stayed unconfirmed, `LiveSesTest` still covers the four send cases | VERIFIED | `11-LIVE-FINDINGS.md` still carries a status per row. It stays the record of the 2026-12-01 run, so its `SignatureDoesNotMatch` row (line 30, WireMock-only, "not observed live") is a record and not a live claim. The row is correct as a record and does not match the current 25-type code table. `ecd6ede` is a documented, intended change (`11-REVIEW-DISPOSITION.md` IN-01). Phase 12 verified that spec and code tables agree. The type sets and limit constants are unchanged in substance (see above). `SesErrorMappingTest` (47 tests) and `SesValidateTest` (31 tests) pass in my run. `LiveSesTest` was not touched by the later commits. |
| 2 | `transport=ses` account file sends the example campaign through SES on WireMock; rerun sends nothing; transient failure retried; auth failure exits 3; Graph file without `transport` unchanged | VERIFIED | `SesEndToEndTest` (12 tests) and `GraphEndToEndTest` (11 tests, account file with no `transport` key) pass in my run. The later commits do not change `AccountFile.java` logic, the `SerialMail.mailer` dispatch or the retry and exit paths. Their only diff lines are comments and the `help` field placement. |
| 3 | Pre-flight exit 2 when a named variable is missing or an SES key is bad, naming key/variable and never a value; a `validate` limit violation reported in the same pre-flight | VERIFIED | `AccountFileTest` (39 tests) and `SesEndToEndTest` pass. They cover unset secret and token variables, the pasted-value hint, malformed region, unknown transport, missing SES keys, and the `.bat` attachment reported through `mailer.validate`. |
| 4 | No secret or session token in any output of the end-to-end run; example and dev SES files and `.env.sample` ship with AWS example values only | VERIFIED | `SesEndToEndTest.assertNoCredentials` (stdout, stderr, journal) passes. `ExampleCampaignTest` (14 tests) passes, including the shipped SES file checks. `git grep` for `AKIA[A-Z0-9]{12,}` outside Markdown finds only `AKIAIOSFODNN7EXAMPLE` (the `.env.sample` comment, `example-campaign/account-ses.properties` and tests). |

**Score:** 4/4 truths verified (0 present, behavior-unverified). The retry, rerun and exit-3 truths are behavior-dependent. Each is exercised by a named test that passed in my own run.

### Required Artifacts

| Artifact | Status | Details |
|----------|--------|---------|
| `AccountFile.java` | VERIFIED | `transport` plus SES keys in one record; branch on transport. Unchanged since the previous verification. |
| `SerialMail.java`, `SendCommand.java` | VERIFIED | `sesMailer` wired; `-h/--help` present; only comment and field-order changes since the previous verification. |
| `SesEndToEndTest.java`, `AccountFileTest.java`, `SendCommandHelpTest.java` | VERIFIED | All pass. |
| `account-ses.properties`, `dev-account-ses.properties`, `.env.sample` | VERIFIED | Present, example values only. |
| `11-LIVE-FINDINGS.md` | VERIFIED | All rows complete, each with a status. |
| `SesTransport.java` | VERIFIED | Sets and limits as before, minus the redundant `SignatureDoesNotMatch` name. |

### Key Link Verification

| From | To | Status |
|------|----|--------|
| `SendCommand` -> `SerialMail.realMailer` -> `sesMailer` -> `MailAccount.builder().transport("ses")` -> built-in `ses` provider | WIRED (exercised end to end by `SesEndToEndTest`) |
| `account.properties` `${NAME}` / `*Env` keys -> env function -> options | WIRED |
| `.env.sample` names -> `LiveSesTest` / dev file | WIRED |
| `.env.sample` hint -> `docs/ses-setup.md` | WIRED (file exists) |
| 403 with no known type -> `failure()` status rule -> `AuthRequiredException` | WIRED (pinned by `unknownTypeFallsBackToStatus`) |

### Data-Flow Trace (Level 4)

CSV rows flow into the SES POST body (`ToAddresses`, `FromEmailAddress`, attachments, `ContentId`). `SesEndToEndTest` decodes each request and asserts that, so the data is real and not static. Unchanged.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Phase 11 tests and SES mapping/limit tests | `./mvnw -B -ntp -o test -Dtest='SesEndToEndTest,AccountFileTest,SendCommandHelpTest,ExampleCampaignTest,GraphEndToEndTest,SesErrorMappingTest,SesValidateTest'` (run by me, 2026-12-04) | BUILD SUCCESS; library 78 tests, sample 80 tests, 0 failures, 0 errors, 0 skipped | PASS |
| Whole offline build | `./mvnw -B -ntp -o verify` at HEAD `178007c` (orchestrator evidence, not rerun by me) | 822 tests, 0 failures | PASS (cited) |

`-Plive` was not run and no real mail was sent.

### Probe Execution

No probes declared. Step 7c: SKIPPED.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| TEST-04 | 11-01 | Live findings applied; `LiveSesTest` covers four cases | SATISFIED | Truth 1 |
| CLI-19 | 11-02 | `transport=ses` sends a campaign; Graph files unchanged | SATISFIED | Truth 2 |
| CLI-20 | 11-02 | Pre-flight exit 2 for missing variable or bad key; validate in pre-flight | SATISFIED | Truth 3 |
| CLI-21 | 11-02, 11-03 | End-to-end WireMock test; example and dev files; `.env.sample` | SATISFIED | Truths 2 and 4 |

The PLAN frontmatter lists exactly these four IDs (11-01: TEST-04; 11-02: CLI-19, CLI-20, CLI-21; 11-03: CLI-21). All four are checked and marked Complete for Phase 11 in REQUIREMENTS.md, and ROADMAP lists the same four. No orphaned requirements.

### Anti-Patterns Found

No `TBD`/`FIXME`/`XXX` markers in `.env.sample`, the SES properties files, `AccountFile.java`, `SendCommand.java`, `SerialMail.java` or `SesTransport.java`. No stubs. No blockers.

### Code Review Findings

All five findings in `11-REVIEW-DISPOSITION.md` are now triaged (open: 0).

| Finding | Disposition | Effect on goal |
|---------|-------------|----------------|
| IN-01, IN-02 | fixed in `ecd6ede` | None. Behavior kept, verified above. |
| IN-03 | fixed in `4a240e6` | None. |
| WR-01 | skipped, accepted: documented limitation (`AccountFile` Javadoc, `docs/ses-setup.md` step 8) | Does not touch a success criterion. |
| WR-02 | skipped, accepted: documented at-least-once trade-off (`docs/ses-setup.md` step 7, spec 10.5) | Does not touch a success criterion. |

### Human Verification Required

None. The success criteria are WireMock-level by definition, and live SES sends are owner-only. `11-UAT.md` records `status: complete`, 6 of 6 passed, 0 issues. Those items stay settled. No change since then touches what the UAT exercised, apart from comments and the `SignatureDoesNotMatch` rename, which is covered by an automated test.

### Gaps Summary

No gaps. The earlier verdict holds against the current code. The changes since the previous verification are comments and Javadoc, one redundant error name dropped with the same behavior pinned by a test, and the triage of the review findings.

---

_Verified: 2026-12-04_
_Verifier: Claude (gsd-verifier)_
