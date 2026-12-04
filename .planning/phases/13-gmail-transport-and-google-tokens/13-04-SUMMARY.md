---
phase: 13-gmail-transport-and-google-tokens
plan: 04
subsystem: gmail-live-test
tags: [live-test, gmail, env-sample, architecture-docs, phase-gate, stop-report]

requires:
  - phase: 13-gmail-transport-and-google-tokens
    provides: "13-03 gmail transport (built-in id gmail) and 13-02 GoogleCredentials, both used by the live test"
provides:
  - "LiveGmailTest: the owner's one-command live test for both auth modes (service account, refresh token), tag live"
  - ".env.sample Gmail block: 16 MORIMAIL_DEV_GMAIL_* variables, each with where its value comes from"
  - "docs/architecture.md: Gmail contracts, the section 'Gmail transport: defaults to check in the live test' and 'Differences from the Google documentation'"
affects: [owner live run (hard STOP), Phase 14 live findings, Phase 15 Gmail documentation]

actuals:
  tokens: 11120   # chars/4 over the added lines of the 3 files, git diff a387f04..HEAD (44,481 chars)
  tasks: 2
  commits: 2
plan_head_before: a387f0415473585377ebc54fead8a7b51255e6db
plan_head_after: 113f8efc386d236147c9232cf4d3a36793a94b9b
commits: 2

tech-stack:
  added: []
  patterns:
    - "Live test per auth mode: @ParameterizedTest over an enum, one requireMode() gate per case (skip when off, fail before the network when partly set)"
    - "Report-safe lines: category, library message, retry-after; a runtime exception prints its class name only"

key-files:
  created:
    - morimail/src/test/java/de/morisoft/morimail/LiveGmailTest.java
  modified:
    - .env.sample
    - docs/architecture.md

key-decisions:
  - "A RuntimeException inside a live case is rethrown as an AssertionError that carries only its class name (the key-file exceptions of GoogleCredentials name the file path)"
  - "The mode state (on, off, partial) is computed in @BeforeAll, which throws nothing; each case calls requireMode(mode) first"
  - ".env.sample states only Google console paths read on 2026-12-04 from Google pages (key creation, domain-wide delegation, Gmail send-as); the OAuth client and refresh token lines point to the Google pages"

requirements-completed: [TEST-05, GMAIL-05]

duration: 14min
completed: 2026-12-04
status: complete

coverage:
  - id: D1
    description: "LiveGmailTest compiles in the default build, is excluded by its live tag (class file present, no surefire report), and covers plain, umlaut, attachment, inline, bcc, alias-from, foreign-from, size ladder, blocked type and the five error rows for both modes"
    requirement: TEST-05
    verification:
      - kind: other
        ref: "./mvnw -B -ntp -o -q -pl morimail test with no MORIMAIL_DEV_ variable: exit 0, LiveGmailTest.class present, 0 LiveGmailTest surefire reports"
        status: pass
    human_judgment: false
  - id: D2
    description: ".env.sample has the 16 Gmail variables, all empty, each with its source, example.com or example.org examples only"
    requirement: TEST-05
    verification:
      - kind: other
        ref: "grep -cE '^MORIMAIL_DEV_GMAIL_[A-Z_]+=$' .env.sample prints 16; grep -cE '^MORIMAIL_DEV_GMAIL_[A-Z_]+=.+' prints 0"
        status: pass
    human_judgment: false
  - id: D3
    description: "docs/architecture.md holds the Gmail defaults to check (36,700,160 bytes with source and date) and the differences from the Google documentation"
    requirement: GMAIL-05
    verification:
      - kind: other
        ref: "grep counts: 1 heading each, 36,700,160 appears twice; scope gate ok; commit check ok"
        status: pass
    human_judgment: false
  - id: D4
    description: "Phase gate: scope gate, offline verify, scoped release build, phase-wide commit check"
    requirement: GMAIL-05
    verification:
      - kind: other
        ref: "see Phase gate outputs below"
        status: pass
    human_judgment: false
  - id: D5
    description: "The behaviour of LiveGmailTest itself (skip rules, case lines, error rows) and every Gmail answer it shows"
    verification: []
    human_judgment: true
    rationale: "The test was compiled but never run: Claude runs no live test and sends no real mail. Its skip logic has no offline run. The owner's run after the STOP is the proof"
---

# Phase 13 Plan 04: LiveGmailTest, the Google notes, the phase gate and the STOP report Summary

**`LiveGmailTest` gives the owner one command that runs every live Gmail case for the service-account and refresh-token modes and prints one report-safe line per case; `.env.sample` documents its 16 variables with their sources; `docs/architecture.md` records the Gmail defaults to check and every difference from Google's pages; the phase gate is green, and the run stops here for the owner's live test.**

## Performance

- **Duration:** about 14 min
- **Completed:** 2026-12-04T20:41Z
- **Tasks:** 2
- **Files:** 3 (1 created, 2 modified)
- **Module tests after the plan:** 719 run, 0 failures, 0 errors, 0 skipped (unchanged from 13-03, because the live test is excluded by tag)

## Task Commits

1. **Task 1: the live Gmail test and the .env.sample block** - `c500d6e` (test)
2. **Task 2: the Gmail defaults and the differences from the Google documentation** - `113f8ef` (docs)

## What was built

- `LiveGmailTest` (package `de.morisoft.morimail`, `@Tag("live")`): one `@ParameterizedTest` over `Mode` per case, so each case runs once per configured mode. `@BeforeAll` throws nothing; it skips the class when no `MORIMAIL_DEV_GMAIL_*` variable is set and otherwise records per mode on, off or partial. Every case starts with `requireMode(mode)`: off is an assumption failure, partial is an `IllegalStateException` naming every missing variable of that mode before any network call. Cases: plain, umlaut (sender name of 57 UTF-8 bytes, so two encoded-words), attachment ("Übersicht Q3.pdf"), inline (generated 64 x 64 PNG as `cid:logo`), and each behind its own variable bcc, alias-from, foreign-from, size ladder (5, 15, 25, 34 and 36 MB encoded, raw = target x 57 / 78, random bytes in 1 MiB chunks, outcome and seconds per step, a last "largest accepted" line), blocked type (extension must match `[A-Za-z0-9]{1,10}`). Error rows: wrong-secret, wrong-key (throwaway 2048-bit RSA key under the real client email and key id), and optional revoked-refresh-token, undelegated-service-account, foreign-subject; a row that is accepted fails the test.
- Report lines: `live gmail <mode> <case>: <outcome>`. The outcome is `accepted`, `accepted (check the received copy: ...)`, or the category (`transient`, `sender-rejected`, `invalid`, `permanent`, `auth-required`), the library message and, for transient, `retry-after <n>s` or `retry-after none`. A runtime exception prints `error: <ClassName>` only.
- `.env.sample`: Gmail block after the SES block, 16 empty variables, example lines with `example.com`/`example.org` only. Console paths are written only where a Google page read on 2026-12-04 shows them (service-account key: Service accounts > Keys > Add key > Create new key > JSON; domain-wide delegation: Admin console > Security > Access and data control > API controls > Manage Domain Wide Delegation > Add new; send-as alias: Gmail settings > Accounts and import > "Send mail as"). The OAuth client and refresh token lines point to the Google pages.
- `docs/architecture.md`: intro names the Google documentation; Contracts bullets (Registry, Two extension points, Accepted not delivered, Imports, Logs and messages, Server text in messages) mention `gmail` and `google`; new section "Gmail transport: defaults to check in the live test" (including 36,700,160 bytes, discovery document revision 20261201, read 2026-12-04); new last section "Differences from the Google documentation" with every row of the research table plus the DPoP header and the `unsupported_grant_type` note from 13-02.

## Phase gate outputs

- Scope gate (plan command, since the planning commit): `scope: ok`; 25 files changed outside `.planning`, all on the phase list.
- `./mvnw -B -ntp -o -q verify`: exit 0 (run before the Task 1 commit and again before the Task 2 commit).
- Scoped release build `./mvnw -B -ntp -q -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am`: exit 0.
- Offline namespace build (the CI's form): **not run**. `sudo -n true` succeeds, but `sudo ... unshare --net ...` printed `unshare: unshare failed: Operation not permitted`, so this container cannot create a network namespace. `./mvnw -o verify` itself ran offline and green; only the "no network at all" proof is missing here. The pushed Temurin 17 CI runs that form.
- Commit check, `13-04` and the widened `13-0[1-4]` pattern: `commit check: ok` for both (every task commit of the phase has the right identity, the Co-Authored-By trailer, no address outside example.com and example.org, no key or token material and no planning ID in a public file).
- Default build left no LiveGmailTest report: `ls morimail/target/surefire-reports | grep -c LiveGmail` prints 0; the class file is present.
- No `MORIMAIL_DEV_` variable was set in any shell used; no `-Plive` build was run; no mail was sent.

## Deviations from Plan

### Auto-fixed Issues

None.

### Choices that differ in detail from the plan text (not behaviour)

- A `RuntimeException` in a case that must succeed is printed as `error: <ClassName>` and rethrown as an `AssertionError` that carries the class name only, instead of rethrowing the exception itself. `GoogleCredentials` key-file errors name the file path, and the plan forbids a path in the output.
- The first draft of the `.env.sample` text named three console paths that no page read in this task shows (a test-user rule of the consent screen, a "third-party access" list, a Gmail alias menu without its page). The first two were removed and the third replaced by the path from Google's send-as page, per the plan's "never a guessed menu path" rule.
- The Differences section does not carry three items that are not differences from a Google page (the pinned RFC 2047 copy, Gmail's own parser, JDK 17); the first is already in the Contracts bullets and the other two are in the STOP report.

**Total deviations:** 0 auto-fixed. **Impact:** none.

## Known Stubs

None.

## Threat Flags

None. The live test only calls the existing transport; no new endpoint, auth path or schema was added. Its output rules (class name only for runtime exceptions, no variable value, no path) are the mitigation for the output-disclosure risk in the plan's register.

## Issues Encountered

The offline namespace build could not run here (above). Nothing else.

## Self-Check: PASSED

- Files exist: `LiveGmailTest.java`, `.env.sample`, `docs/architecture.md` (all FOUND).
- Commits `c500d6e` and `113f8ef` are ancestors of HEAD; `git rev-list --count a387f04..HEAD` printed 2 before this summary.
- Acceptance greps: Gmail variable names in the test 31 (>= 16), `requireMode(` 15 (>= 10), filled-in Gmail values in `.env.sample` 0, empty Gmail variables 16, `36,700,160|36700160` in `docs/architecture.md` 2, both new headings 1.
- `./mvnw -B -ntp -o -q verify` and the scoped release build exit 0 on the final code.

## STOP report

This is the hard STOP of Phase 13. Claude does not run `LiveGmailTest`, sends no mail, pushes nothing and starts neither Phase 14 nor Phase 15.

**State of the repository.** `origin/main` is at `3fac91c`, and the Temurin 17 CI run 47416551716 on `3fac91c` was green in all three steps (verify, scoped release build, offline build). Everything after it is local only and has had no CI run: `f690c43`, the 13-03 commits (`dbdd60f`, `bb06e36`, `ca9ca69`, `a387f04`) and the 13-04 commits (`c500d6e`, `113f8ef`, and the plan's summary commit). That includes the whole `gmail` transport and the live test.

1. **Push and CI.** Push `main`, then confirm the Temurin 17 CI run is green in all three steps. This is the first check of the Gmail transport on Java 17 and the first time the offline-namespace build (not runnable in the development container) covers it.
2. **Fill `.env` and run.** Copy the Gmail block of `.env.sample` into `.env`, for one or both modes. Names (all `MORIMAIL_DEV_GMAIL_...`):
   - Both modes: `TO` (required), optional `BCC`, `FOREIGN_FROM`, `SIZE_LADDER`, `BLOCKED_TYPE` (for example `exe`).
   - Service account: `SA_KEY_FILE`, `SA_SUBJECT` (required); optional `SA_ALIAS_FROM`, `SA_UNDELEGATED_KEY_FILE`, `SA_FOREIGN_SUBJECT`.
   - Refresh token: `RT_CLIENT_ID`, `RT_CLIENT_SECRET`, `RT_REFRESH_TOKEN`, `RT_FROM` (required); optional `RT_ALIAS_FROM`, `RT_REVOKED_REFRESH_TOKEN`.

   Then, in the repository root:

   ```
   set -a; . ./.env; set +a
   ./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveGmailTest
   ```

   A mode with no variable set is skipped; a mode with some set fails only its own cases and names the missing variables. The size ladder sends five large mails per mode and needs about 10 Mbit/s of upload for its last step.
3. **Report back, sanitised (no key, client ID, project ID, token or real address).** Paste the `live gmail ...` lines as they are, and add what the received copies show ("Show original" in Gmail):
   - each case per mode: plain, umlaut subject and sender name, attachment and its file name, inline image shown inline (not as an attachment), Bcc (received by the Bcc mailbox and absent from "Show original" of the To copy), alias From and foreign From (kept, rewritten or refused), the largest ladder size accepted and the seconds of each step, the blocked type;
   - whether the received mail has a `Message-ID` and who set it;
   - for the error rows you provoked (wrong secret, wrong key, revoked token, missing delegation, foreign mailbox): the HTTP status, the OAuth `error` or Gmail `reason` and `status` in the lines, and whether `Retry-After` ever appeared (only transient lines show it);
   - anything that differed from the Google pages.
4. **Defaults to confirm or correct, first two first.**
   - 400 `failedPrecondition` as sender-rejected (low confidence; no Google page names it; both `errors[0].reason` and `error.status` are read).
   - The MIME nesting mixed > related > alternative (the inline case is the check).
   - Whether a bad delegation answers with a status the mapping treats as auth-required.
   - Bcc written as a header and From written as given, with no fallback in code.
   - The size limit of 36,700,160 bytes on the encoded message, against Gmail's 25 MB before encoding.
   - The 30 s request timeout against the 36 MB step (about 10 Mbit/s of upload).
   - No `Message-ID` written by the library.
   - `Retry-After` read in whole seconds only, on transient answers only.
5. **Three findings would bring a future requirement forward, each an owner decision.** Bcc delivered as a header (LATER-08, one send per Bcc recipient); a ladder step failing below its target (LATER-06, resumable upload); a blocked type refused by the API (LATER-07, local blocked-type list).
6. **Next.** Phases 14 and 15 wait for the report. A correction too large for Phase 14 becomes an inserted Phase 13.1.

Also open from the earlier plans (live-only, no fallback in code): how Gmail handles an inline image, an empty attachment and the written `Bcc` header (13-01); whether a 34 MB upload completes within the 30 s timeout (13-03). The test was compiled and the default build proves it is skipped, but it was never run, so its skip rules and line formats are confirmed by reading only; a defect in the test itself shows up on the owner's first run.
