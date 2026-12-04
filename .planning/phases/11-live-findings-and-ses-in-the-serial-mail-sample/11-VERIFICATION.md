---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
verified: 2026-12-04T13:00:00Z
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
covered_digest: "v4:sha256:3a80ba5b09fd334d1b4a7ac8c918ae08a4ba9306f5c0faca7e8448d7235e26d6"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: passed
  previous_score: 4/4
  gaps_closed: []
  gaps_remaining: []
  regressions: []
advisory:
  - finding: "Dropping SignatureDoesNotMatch from AUTH_TYPES (ecd6ede) keeps 401/403 auth-required, but a hypothetical HTTP 400 answer with that type would now be permanent, not auth-required. The comment and docs say 'nothing changes'. Deferred to v0.4.0 as review finding IN-02."
    category: other
    reason: "Not a success criterion: SignatureDoesNotMatch was never seen live, the IAM page documents it as HTTP 403, and the 403 case is pinned by SesErrorMappingTest.unknownTypeFallsBackToStatus. Recorded so the earlier report's 'None on behavior' is not read as covering this edge."
    evidence_status: "review finding, no failing test"
---

# Phase 11: Live Findings and SES in the Serial-Mail Sample Verification Report

**Phase Goal:** The SES transport behaves the way real SES answered in the owner's live run, and a campaign author can send a serial mail through SES by pointing `account.properties` at an SES account.
**Verified:** 2026-12-04
**Status:** passed
**Re-verification:** Yes. The earlier report (passed, same day, HEAD `178007c`) went stale because quick task 261204-c3k changed the `--dry-run` help text in `SendCommand.java` and its test `SendCommandHelpTest.java`. It had no `gaps:` to close. I re-checked every must-have against HEAD `15c0c97`. The POMs read `0.4.0-SNAPSHOT` after the 0.3.0 release, which is intended.

## What changed since the previous verification

I diffed `69c5d2e` (the first verified commit) to HEAD over `morimail/src/main`, `morimail-sample-serial/src/main`, the example and dev account files, and `.env.sample`, and filtered out comment lines. These non-comment lines remain:

| Commit | File | Change | Effect on the goal |
|--------|------|--------|--------------------|
| `ec4fd3c` (quick task 261204-c3k) | `SendCommand.java` | The `--dry-run` option description gains the sentence "A dry run needs no secret and does not check the transport's options or limits; a real run checks them in pre-flight, before its first mail, and stops with exit 2 on a problem." | Help text only, no logic. Checked against the code below. |
| `ec4fd3c` | `SendCommandHelpTest.java` | One new assertion that the flattened usage contains that sentence | Test only. |
| `4a240e6` | `SendCommand.java`, `SerialMail.java` | `help` field moved, comment added | None. |
| `ecd6ede` | `SesTransport.java` | `SignatureDoesNotMatch` dropped from `AUTH_TYPES` | See the advisory below. |

All other differences are comments, Javadoc and doc wording (quick tasks 261204-abq and 261204-c3k, the 0.4.0 POM bump). Nothing under `morimail-sample-serial/src/main` or `.env.sample` changed in logic, and the limit constants are unchanged: `MAX_MESSAGE_BYTES` 40,000,000, `MAX_RECIPIENTS` 50, `MAX_FILE_NAME` 255, `MAX_TYPE_OR_ID` 78.

**Is the new help sentence true?** I read `SendCommand.send` at HEAD.
- The mailer is built only under `if (accountOk && !dryRun)`, and `mailer.validate` runs only when a mailer exists. So a dry run does not check the transport options (region format, which `SesTransportProvider` checks at account build) or limits.
- The secret variable (`secretAccessKeyEnv`) is read in `SerialMail.sesMailer` (line 103). That runs inside the mailer factory, so a dry run needs no secret. A dry run does still resolve `${NAME}` references in the account file. `11-UAT.md` item 5 already covers this: unset `MORIMAIL_DEV_SES_*` variables are named and exit 2 in a dry run.
- In a real run, a problem from the factory or from `validate` is added to `problems`, and a non-empty `problems` list returns 2 before the journal is opened, so no mail is sent first.
- The sentence matches the code.

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | Live findings applied: mapping and limits match the real responses, every error-table row keeps a WireMock test, findings recorded with what stayed unconfirmed, `LiveSesTest` still covers the four send cases | VERIFIED | `11-LIVE-FINDINGS.md` is the record of the 2026-12-01 run, with a status per row. Its `SignatureDoesNotMatch` row is a record of a WireMock-only entry (not observed live). The current code removed that name from the set on purpose (`ecd6ede`; see the advisory). `SesErrorMappingTest` (47 tests) and `SesValidateTest` (31 tests) pass in my run, and the limit constants above are unchanged. `LiveSesTest` (`morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java`) still has `sendsPlainMailWithHtmlAndText`, `sendsUmlautSubjectAndDisplayName`, `sendsPdfAttachment` and `sendsInlineImage`, and has not changed since `69c5d2e`. |
| 2 | `transport=ses` account file sends the example campaign through SES on WireMock; rerun sends nothing; transient failure retried; auth failure exits 3; Graph file without `transport` unchanged | VERIFIED | `SesEndToEndTest` (12 tests) and `GraphEndToEndTest` (11 tests, account files with no `transport` key) pass in my run. `AccountFile.java` and the `SerialMail.mailer` branch on `account.transport()` are logically unchanged. |
| 3 | Pre-flight exit 2 when a named variable is missing or an SES key is bad, naming key/variable and never a value; a `validate` limit violation reported in the same pre-flight | VERIFIED | `AccountFileTest` (39 tests) and `SesEndToEndTest` pass. They cover unset secret and token variables, the pasted-value hint, malformed region, unknown transport, missing SES keys, and the `.bat` attachment reported through `mailer.validate`. `SendCommand.send` at HEAD calls `mailer.validate` for every built mail before the journal opens and returns 2 on any problem. |
| 4 | No secret or session token in any output of the end-to-end run; example and dev SES files and `.env.sample` ship with AWS example values only | VERIFIED | `SesEndToEndTest.assertNoCredentials` (stdout, stderr, journal) passes. `ExampleCampaignTest` (14 tests) passes, including the shipped SES file checks. `git grep` for `AKIA[A-Z0-9]{12,}` outside Markdown finds only `AKIAIOSFODNN7EXAMPLE`. All three shipped files exist. |

**Score:** 4/4 truths verified (0 present, behavior-unverified). The retry, rerun and exit-3 truths are behavior-dependent. Each is exercised by a named test that passed in my own run.

### Required Artifacts

| Artifact | Status | Details |
|----------|--------|---------|
| `AccountFile.java` | VERIFIED | `transport` plus SES keys in one record (`secretAccessKeyEnv`, `sessionTokenEnv`, `region`, `accessKeyId`); required-key checks per transport. |
| `SerialMail.java`, `SendCommand.java` | VERIFIED | `sesMailer` wired; secret read from the named variable; `-h/--help` present; dry-run help sentence matches the code. |
| `SesEndToEndTest.java`, `AccountFileTest.java`, `SendCommandHelpTest.java` | VERIFIED | All pass. |
| `example-campaign/account-ses.properties`, `dev-account-ses.properties`, `.env.sample` | VERIFIED | Present, example values only. |
| `11-LIVE-FINDINGS.md` | VERIFIED | Present, a status per row. |
| `SesTransport.java` | VERIFIED | Type sets and limits as before, minus the redundant `SignatureDoesNotMatch` name. |

### Key Link Verification

| From | To | Status |
|------|----|--------|
| `SendCommand` -> `SerialMail.realMailer` -> `sesMailer` -> `MailAccount.builder().transport("ses")` -> built-in `ses` provider | WIRED (exercised end to end by `SesEndToEndTest`) |
| `account.properties` `${NAME}` / `*Env` keys -> env function -> options | WIRED |
| `mailerFactory` result -> `mailer.validate` -> pre-flight `problems` -> exit 2 | WIRED (`SendCommand.java` lines 212 to 236) |
| 403 with no known type -> `failure()` status rule -> `AuthRequiredException` | WIRED (pinned by `unknownTypeFallsBackToStatus`) |

### Data-Flow Trace (Level 4)

CSV rows flow into the SES POST body (`ToAddresses`, `FromEmailAddress`, attachments, `ContentId`). `SesEndToEndTest` decodes each request and asserts that. FLOWING, unchanged.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Phase 11 tests and SES mapping/limit tests | `./mvnw -B -ntp -o test -Dtest='SesEndToEndTest,AccountFileTest,SendCommandHelpTest,ExampleCampaignTest,GraphEndToEndTest,SesErrorMappingTest,SesValidateTest'` (run by me at HEAD `15c0c97`, 2026-12-04) | BUILD SUCCESS; library 78 tests, sample 80 tests, 0 failures, 0 errors, 0 skipped | PASS |
| Whole offline build | `./mvnw -B -ntp verify` at HEAD `15c0c97` (orchestrator evidence, 542 + 71 + 209 tests, 0 failures; not rerun by me) | PASS (cited) |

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

The PLAN frontmatter lists exactly these four IDs (11-01: TEST-04; 11-02: CLI-19, CLI-20, CLI-21; 11-03: CLI-21). REQUIREMENTS.md marks all four `[x]` and Complete for Phase 11. No orphaned requirements.

### Anti-Patterns Found

No `TBD`/`FIXME`/`XXX` markers in `.env.sample`, the SES properties files, the sample main sources or `SesTransport.java`. No stubs. No blockers.

### Advisory (Not Blocking)

| # | Finding | Category | Why advisory |
|---|---------|----------|--------------|
| 1 | The comment at `SesTransport.java:88` and the docs say dropping `SignatureDoesNotMatch` changes nothing for a caller. That is exact for HTTP 401 and 403 only. An HTTP 400 answer with that type would now be `PermanentMailException`. | other | This is review finding IN-02, deferred to v0.4.0 (`11-REVIEW-DISPOSITION.md`). The name was never seen live, the IAM page gives it HTTP 403, and no success criterion depends on the 400 case. The earlier report said "None on behavior" for `ecd6ede`. That holds for the pinned 403 case but not for this edge. I record it here so the two reports do not contradict each other. |

### Code Review Findings

`11-REVIEW-DISPOSITION.md` lists five findings, `open: 0`: IN-01 and IN-02 deferred to v0.4.0, IN-03 fixed in `4a240e6`, WR-01 and WR-02 skipped as documented trade-offs. None touches a success criterion.

### Human Verification Required

None. The success criteria are WireMock-level by definition, and live SES sends are owner-only. `11-UAT.md` records `status: complete`, 6 of 6 passed, 0 issues. I keep those results as recorded. The one change after the UAT that a user could see, the `--dry-run` help sentence, is covered by `SendCommandHelpTest` and checked against the code above.

### Gaps Summary

No gaps. The earlier verdict holds against HEAD `15c0c97`. The change that made the report stale is a help-text sentence plus its test assertion. It is accurate against the pre-flight code and its test passes.

---

_Verified: 2026-12-04_
_Verifier: Claude (gsd-verifier)_
