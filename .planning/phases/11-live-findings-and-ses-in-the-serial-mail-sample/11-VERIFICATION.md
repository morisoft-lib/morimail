---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
verified: 2026-12-02T08:00:00Z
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
covered_digest: "v4:sha256:4e32e5e25c60458eaac79a0685440977adec3dc8af1ddcb46e55b8ce15712cca"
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
**Verified:** 2026-12-02
**Status:** passed
**Re-verification:** Yes. The earlier report (passed, 2026-12-01) went stale because covered files changed afterwards. There were no `gaps:` to close. The report is regenerated and the changes since the earlier verification (`bc2a668`) are checked for regressions.

## What changed since the previous verification

`git diff bc2a668 HEAD` over the covered files shows only these changes, none of which touches mapping, limits or send logic:

| Commit | File | Change | Effect on the goal |
|--------|------|--------|--------------------|
| f7fa8d2 | `.env.sample` | One comment line: access-key hint now points to the IAM console and `docs/ses-setup.md` step 4 | None. `docs/ses-setup.md` exists and its step 4 covers the IAM user (b) and access key (c), so the reference resolves. |
| 3a266c4 | `SesTransport.java` | Comment-only: where each of the four signature error names comes from | None. Type sets, limit constants and `BLOCKED_EXTENSIONS` are unchanged (checked by diff against `980d60c`; the only non-comment lines changed are two Javadoc lines wording decision A3). |
| e4159a7 | `SerialMail.java`, `SendCommand.java` | Added a picocli `-h`/`--help` option (`usageHelp = true`) | Additive. `SendCommandHelpTest` (4 tests) passes. It also still asserts that the `--account` help names `transport=ses`. |
| 86d5b29 | `AccountFile.java` | Javadoc only: says that `${NAME}` references of the other transport's keys are still expanded | None. Matches the code in `read` (every key goes through `value(...)`). |
| e59f1dd | `11-LIVE-FINDINGS.md` | `UnrecognizedClientException` row marked live-confirmed from the Phase 11 UAT, with source line and status definition updated | Strengthens truth 1. Evidence is `11-UAT.md` test 4 plus the mapping in `AUTH_TYPES`. |

Phase 10 review fixes (`SesTransportProvider`, `SesAccountTest`, `ImportRulesTest`, `LiveSesTest`) were committed after the earlier verification. They are not Phase 11 artifacts, but they sit under the same SES path, so the tests were rerun (see spot-checks). `LiveSesTest` changed by one line. The four send-case tests are still present (`sendsPlainMailWithHtmlAndText`, `sendsUmlautSubjectAndDisplayName`, `sendsPdfAttachment`, `sendsInlineImage`).

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | Live findings applied: mapping and limits match the real responses, every error-table row keeps a WireMock test, findings recorded with what stayed unconfirmed, `LiveSesTest` still covers the four send cases | VERIFIED | `11-LIVE-FINDINGS.md` carries a status per row (live-confirmed or WireMock-only), now including `UnrecognizedClientException` (live-confirmed, `11-UAT` test 4, HTTP 403, exit 3). `SesTransport.java` against `980d60c`: only comment lines and two Javadoc wording lines changed; `TRANSIENT_/AUTH_/SENDER_/PERMANENT_TYPES` and `MAX_MESSAGE_BYTES` (40,000,000), `MAX_RECIPIENTS` (50), `MAX_FILE_NAME` (255), `MAX_TYPE_OR_ID` (78) unchanged, consistent with D-01 (live matched the code). `SesErrorMappingTest` (48 tests) and `SesValidateTest` (31 tests) pass in my run. `SesErrorMappingTest` and `SesValidateTest` are not changed against `980d60c`. `LiveSesTest` keeps its four send-case tests plus probes. SES-07 and the ROADMAP Phase 10 criterion state decision A3. |
| 2 | `transport=ses` account file sends the example campaign through SES on WireMock; rerun sends nothing; transient failure retried; auth failure exits 3; Graph file without `transport` unchanged | VERIFIED | `AccountFile.read` defaults a missing or blank transport to `graph`, branches the required keys on `ses`/`graph`, and rejects any other value. `SerialMail.mailer` (line 76-77) dispatches `"ses".equals(account.transport())` to `sesMailer`, which builds `MailAccount.builder(...).transport("ses")`. `SesEndToEndTest` (12 tests) passes in my run, and covers send plus rerun (zero requests), 503 `Retry-After: 7` retried, and 403 `InvalidSignatureException` giving exit 3 with later rows unsent. `GraphEndToEndTest` (11 tests, account file with no `transport` key) passes. |
| 3 | Pre-flight exit 2 when a named variable is missing or an SES key is bad, naming key/variable and never a value; a `validate` limit violation reported in the same pre-flight | VERIFIED | `SesEndToEndTest` and `AccountFileTest` (39 tests) pass. They cover unset/empty `secretAccessKeyEnv` and `sessionTokenEnv`, the pasted-value hint, malformed region, unknown transport value, missing SES keys, and the `.bat` attachment reported through `mailer.validate`. `SendCommand` is unchanged apart from the help option, and the pre-flight path still reuses `mailer.validate`. |
| 4 | No secret or session token in any output of the end-to-end run; example and dev SES files and `.env.sample` entries ship with AWS example values only | VERIFIED | `SesEndToEndTest.assertNoCredentials` (stdout, stderr, journal) passes. Shipped: `example-campaign/account-ses.properties`, `dev-account-ses.properties`, `.env.sample` SES block (all eight `MORIMAIL_DEV_SES_*` variables, empty active lines; the access-key hint was reworded in f7fa8d2 and the active line is still empty). `git grep` for `AKIA[A-Z0-9]{12,}` outside Markdown finds only the `EXAMPLE` key. `ExampleCampaignTest` (14 tests) passes, including the shipped SES file checks. |

**Score:** 4/4 truths verified (0 present, behavior-unverified). The retry, rerun and exit-3 truths are behavior-dependent. Each is exercised by a named test that passed in my own run.

### Required Artifacts

| Artifact | Status | Details |
|----------|--------|---------|
| `AccountFile.java` | VERIFIED | `transport` plus SES keys in the one record; branch on transport; Javadoc now accurate about `${NAME}` expansion |
| `SerialMail.java` | VERIFIED | `sesMailer` wired; `-h/--help` added, field unread by design (picocli) |
| `SendCommand.java` | VERIFIED | `--account` description names `transport=ses`; `-h/--help` added |
| `SesEndToEndTest.java` | VERIFIED | 12 tests, all pass |
| `account-ses.properties`, `dev-account-ses.properties`, `.env.sample` | VERIFIED | Present, example values only |
| `11-LIVE-FINDINGS.md` | VERIFIED | Rows complete; `UnrecognizedClientException` updated to live-confirmed with source |
| `SesTransport.java` | VERIFIED | Comment-only drift since the earlier verification; sets and limits unchanged |

### Key Link Verification

| From | To | Status |
|------|----|--------|
| `SendCommand` -> `mailerFactory` -> `SerialMail.realMailer` -> `sesMailer` -> `MailAccount.builder().transport("ses")` -> built-in `ses` provider | WIRED (still exercised end to end by `SesEndToEndTest`) |
| `account.properties` `${NAME}` / `*Env` keys -> `env` function -> options | WIRED |
| `.env.sample` names -> `LiveSesTest` / dev file | WIRED |
| `.env.sample` hint -> `docs/ses-setup.md` step 4 | WIRED (file and section exist) |

### Data-Flow Trace (Level 4)

CSV rows flow into the SES POST body (`ToAddresses`, `FromEmailAddress`, attachments, `ContentId`), asserted by decoding each request in `SesEndToEndTest`. Real data, not static.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Phase 11 tests and SES mapping/limit tests | `./mvnw -B -ntp -o test -Dtest='SesEndToEndTest,AccountFileTest,SendCommandHelpTest,ExampleCampaignTest,GraphEndToEndTest,SesErrorMappingTest,SesValidateTest'` (run by me, 2026-12-02) | BUILD SUCCESS; library 79 tests, sample 80 tests, 0 failures, 0 errors, 0 skipped | PASS |
| Whole offline build | `./mvnw -B -ntp -o verify` (orchestrator evidence, run this session, not rerun by me) | BUILD SUCCESS; 543 + 71 + 209 tests, 0 failures, 0 errors | PASS (cited) |

`-Plive` was not run and no real mail was sent.

### Probe Execution

No probes declared. Step 7c: SKIPPED.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| TEST-04 | 11-01 | Live findings applied; `LiveSesTest` covers four cases | SATISFIED | Truth 1 |
| CLI-19 | 11-02 | `transport=ses` sends a campaign; Graph files unchanged | SATISFIED | Truth 2 |
| CLI-20 | 11-02 | Pre-flight exit 2 for missing variable / bad key; validate in pre-flight | SATISFIED | Truth 3 |
| CLI-21 | 11-03 | End-to-end WireMock test; example and dev files; `.env.sample` | SATISFIED | Truths 2 and 4 |

All four IDs are in REQUIREMENTS.md (checked, mapped to Phase 11, Complete). No orphaned requirements for Phase 11.

### Anti-Patterns Found

No `TBD`/`FIXME`/`XXX` markers in the SES-related main sources, shipped properties files or `.env.sample`. No stubs. No blockers.

### Code Review Findings (11-REVIEW.md and 11-REVIEW-DISPOSITION.md, all `open`)

The incremental review of d5a9ebe found 0 critical, 0 warning, 3 info. The disposition file also still lists two older warnings as `open`.

| Finding | Effect on phase goal | Judgement |
|---------|----------------------|-----------|
| WR-01 `${NAME}` in the other transport's keys still fails pre-flight | The behavior is unchanged, and 86d5b29 corrected the Javadoc so it is stated rather than hidden (confirmed in `AccountFile.java` and in the review). No effect on the four criteria. | Documented limitation. Fixing the code is an optional quick task. |
| WR-02 I/O error or timeout after SES got the request is retried as transient, so a mail can be sent twice | Not introduced by this phase. `docs/ses-setup.md` lines 155 and 245 state the at-least-once behavior (per the review). The journal guarantee holds for completed outcomes. | Documented trade-off. Owner decision, not a gate for 11. |
| IN-01 `SignatureDoesNotMatch` and `IncompleteSignatureException` kept "as a precaution" with no live evidence | None. Rule 0 argues for dropping them or confirming them live. | INFO |
| IN-02 comment counts of signature names are hard to follow | Cosmetic | INFO |
| IN-03 `help` fields are written by picocli and never read | Cosmetic; picocli pattern | INFO |

None of these defeats the phase goal. All five remain `open` in the disposition file and need triage by the owner.

### Human Verification Required

None. The success criteria are WireMock-level by definition, and live SES sends are owner-only. `11-UAT.md` records 6 of 6 passed, and the `UnrecognizedClientException` evidence in test 4 came from a real SES request with the AWS example key, so no mail was delivered.

### Gaps Summary

No gaps. The goal still holds after the later commits: the changes are comments, Javadoc, a hint line, a findings update and an additive `--help` option. The SES mapping and limits are unchanged, and the targeted tests that exercise criteria 1 to 4 passed in my own run.

---

_Verified: 2026-12-02_
_Verifier: Claude (gsd-verifier)_
