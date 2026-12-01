---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
verified: 2026-12-01T08:45:00Z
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
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
covered_digest: "v4:sha256:dadbcc18689fc64e4ed3fbe215378feaa168148f7fb53d85379a2639981680ce"
behavior_unverified: 0
overrides_applied: 0
---

# Phase 11: Live Findings and SES in the Serial-Mail Sample Verification Report

**Phase Goal:** The SES transport behaves the way real SES answered in the owner's live run, and a campaign author can send a serial mail through SES by pointing `account.properties` at an SES account.
**Verified:** 2026-12-01
**Status:** passed
**Re-verification:** No, initial verification

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | Live findings applied: mapping and limits match the real responses, every error-table row keeps a WireMock test, findings recorded with what stayed unconfirmed, `LiveSesTest` still covers the four send cases | VERIFIED | `11-LIVE-FINDINGS.md` has 26 error-type rows (one per type in `TRANSIENT_/AUTH_/SENDER_/PERMANENT_TYPES` = 7+10+2+7), 4 status-fallback rows, response headers, 7 limits and 6 send cases, each marked live-confirmed or WireMock-only with evidence. `git diff 980d60c -- morimail/src/main` shows only comments changed in `SesTransport.java` (type sets and limit constants untouched, consistent with D-01: live run matched the code). No diff in `morimail/src/test`, so `LiveSesTest` still has `sendsPlainMailWithHtmlAndText`, `sendsUmlautSubjectAndDisplayName`, `sendsPdfAttachment`, `sendsInlineImage` (+ 3 probes). SES-07 (REQUIREMENTS.md:25) and ROADMAP Phase 10 criterion (line 88) now state decision A3 (unknown 401/403 = auth-required). |
| 2 | `transport=ses` account file sends the example campaign through SES on WireMock; rerun sends nothing; transient failure retried; auth failure exits 3; Graph file without `transport` unchanged | VERIFIED | `AccountFile.read` defaults a missing transport to `graph` and branches the required-key checks. `SerialMail.mailer` dispatches to `sesMailer` (region, accessKeyId, secret and optional token from the named variables, no `auth`). `SesEndToEndTest` (ran in my `verify`): first run 5 accepted, rerun "skipped (journal)" x5 with zero WireMock serve events; 503 with `Retry-After: 7` retried (wait 7 s, then accepted, 6 POSTs); 403 `InvalidSignatureException` on row 3 gives exit 3 and stops (3 POSTs, david/emma never sent). Authorization header asserted as SigV4 `eu-central-1/ses`. `GraphEndToEndTest` uses an account file without a `transport` key and passes unchanged apart from the extra factory argument. |
| 3 | Pre-flight exit 2 when a named variable is missing or an SES key is bad, naming key/variable and never a value; a `validate` limit violation reported in the same pre-flight | VERIFIED | `SesEndToEndTest`: unset and empty `secretAccessKeyEnv` and `sessionTokenEnv` (exit 2, exact message, no WireMock traffic, no journal); the "value pasted into *Env" hint with the sentinel absent from output; malformed region fails at account build and surfaces as `account: option region must be ...` without the value; `.bat` attachment reported as `mailer.validate rejected the mail ... (all 3 rows)`. `AccountFileTest` covers missing SES keys, unknown/exact-match transport value, `${NAME}` in `accessKeyId`. `SendCommand` already runs `mailer.validate` for every built mail and wraps factory exceptions as `account: ...`. |
| 4 | No secret or session token in any output of the end-to-end run; example and dev SES files and `.env.sample` entries ship with AWS example values only | VERIFIED | `assertNoCredentials` searches stdout, stderr and the journal for `test-secret` and `test-session-token+/=` in every run test. Shipped: `example-campaign/account-ses.properties` (AKIAIOSFODNN7EXAMPLE, example.com, env names only), `dev-account-ses.properties` (`${MORIMAIL_DEV_SES_*}` and env-name keys), `.env.sample` SES block. Variable set matches `LiveSesTest` names; `shippedExampleAccountSendsTheExampleCampaignThroughSes` runs the shipped file. `git grep` finds no `AKIA...` other than the EXAMPLE key. |

**Score:** 4/4 truths verified (0 present, behavior-unverified). The retry, rerun and exit-3 truths are behavior-dependent and are exercised by passing named tests, not by presence alone.

### Required Artifacts

| Artifact | Status | Details |
|----------|--------|---------|
| `AccountFile.java` | VERIFIED | `transport` plus SES fields in the one record; branch on transport; no new hierarchy (Rule 0) |
| `SerialMail.java` | VERIFIED | `mailer(...)` takes an `sesBaseUrl`; `sesMailer` wired from `realMailer` (null URL, provider derives endpoint) |
| `SendCommand.java` | VERIFIED | Option description mentions `transport=ses`; pre-flight path unchanged and reused (D-10) |
| `SesEndToEndTest.java` | VERIFIED | 395 lines, substantive, covers D-14 |
| `account-ses.properties`, `dev-account-ses.properties`, `.env.sample` | VERIFIED | Present, example values only |
| `11-LIVE-FINDINGS.md` | VERIFIED | All rows present, Phase 12 can fill the live-status column from it |

### Key Link Verification

| From | To | Status |
|------|----|--------|
| `SendCommand` -> `mailerFactory` -> `SerialMail.realMailer` -> `sesMailer` -> `MailAccount.builder().transport("ses")` -> built-in `ses` provider | WIRED |
| `account.properties` `${NAME}` / `*Env` keys -> `env` function -> options | WIRED (tests inject env) |
| `.env.sample` names -> `LiveSesTest` / dev file | WIRED (names match) |

### Data-Flow Trace (Level 4)

Recipient rows flow from CSV to the SES POST body; the test decodes each request JSON (`ToAddresses[0]`, `FromEmailAddress`, `Attachments`, `ContentId`). Real data, not static.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Whole offline build | `./mvnw -B -ntp -o verify` (run by me, 2026-12-01) | BUILD SUCCESS; Tests run 529 / 71 / 207, 0 failures, 0 errors, 0 skipped | PASS |

`-Plive` was not run and no real mail was sent.

### Probe Execution

No probes declared. Step 7c: SKIPPED.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| TEST-04 | 11-01 | Live findings applied; LiveSesTest covers four cases | SATISFIED | Truth 1 |
| CLI-19 | 11-02 | `transport=ses` sends a campaign; Graph files unchanged | SATISFIED | Truth 2 |
| CLI-20 | 11-02 | Pre-flight exit 2 for missing variable / bad key; validate in pre-flight | SATISFIED | Truth 3 |
| CLI-21 | 11-03 | End-to-end WireMock test; example and dev files; `.env.sample` | SATISFIED | Truths 2 and 4 |

All four IDs appear in REQUIREMENTS.md (marked Complete, mapped to Phase 11). No orphaned requirements.

### Anti-Patterns Found

No TBD/FIXME/XXX debt markers or stub patterns in the new SES code or files. No blockers.

### Code Review Findings (11-REVIEW.md, all `open`)

| Finding | Effect on phase goal | Judgement |
|---------|----------------------|-----------|
| WR-01 `${NAME}` in the other transport's keys still fails pre-flight (`AccountFile.value` expands every key; Javadoc and D-08 say these keys are ignored) | None for the four success criteria. A user who copies `dev-account.properties`, sets `transport=ses` and has unset Graph variables gets a refusal naming a key the docs call ignored. Confirmed by reading `AccountFile.read` (lines 79-98). | WARNING. Does not defeat the goal. Cheapest fix: expand only the selected transport's keys, or correct the Javadoc; add a test. Quick task. |
| WR-02 I/O error or timeout after SES got the request is `TransientMailException`, so the sample retries and a mail can be sent twice | Not introduced by this phase (Phase 10 mapping, same shape as Graph's), and the live run did not contradict it. The "rerun never sends twice" journal guarantee holds for completed outcomes. | WARNING. Needs an owner decision (document, or narrow retries to connect failures). Not a blocker for 11. |
| IN-01 planning IDs (A3, SES-07, D-06) in public source comments | Cosmetic | INFO |
| IN-02 `runLimited` helper misnamed in test | Cosmetic | INFO |
| IN-03 hint missed when a pasted 40-character secret looks like a variable name | Nothing leaks; only a missing hint | INFO |

None of the five defeats the phase goal.

### Human Verification Required

None. Success criteria are WireMock-level by definition, and live SES sends are owner-only. The shipped `dev-account-ses.properties` against real SES is an owner-run convenience, not a criterion.

### Gaps Summary

No gaps. Every roadmap success criterion is backed by code and by tests that passed in my own `verify` run. The two code-review warnings are recorded for triage (WR-01 as a quick fix, WR-02 as an owner decision) and should stay visible in `11-REVIEW-DISPOSITION.md`.

---

_Verified: 2026-12-01_
_Verifier: Claude (gsd-verifier)_
