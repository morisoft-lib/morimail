---
phase: 10-ses-transport
fixed_at: 2026-11-30T00:00:00Z
review_path: .planning/phases/10-ses-transport/10-REVIEW.md
iteration: 1
findings_in_scope: 3
fixed: 3
skipped: 0
status: all_fixed
---

# Phase 10: Code Review Fix Report

**Fixed at:** 2026-11-30
**Source review:** .planning/phases/10-ses-transport/10-REVIEW.md
**Iteration:** 1

**Summary:**
- Findings in scope: 3 (WR-01, WR-02, IN-01, as selected by the caller)
- Fixed: 3
- Skipped: 0

Out of scope by instruction and untouched: IN-02 (deferred) and IN-03 (kept, required by SES-07 and D-07).

Verification ran in the main checkout (no isolated worktree; the caller named the main checkout and nothing else was running): `./mvnw -B -ntp -o verify` is green, BUILD SUCCESS, 529 tests in `morimail`, 71 in `morimail-html`, 179 in `morimail-sample-serial`, no failures or skips. The live test was not run and no request went to AWS.

## Fixed Issues

### WR-01: `baseUrl` with a query, fragment or encoded path yields a wrong endpoint

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java`, `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java`, `docs/architecture.md`
**Commit:** d2264f2 (code, test, architecture sentence), fc4431b (Javadoc line for the option)
**Applied fix:** `secureOrLoopback` now also refuses a URL with a query, a fragment or user info, so the account build fails with the existing key-only `baseUrl` message. New `SesAccountTest` rows for `https://example.org?x=1`, `https://example.org#a` and `https://user:pw@example.org` were seen failing before the fix. The architecture note next to A8 states the accepted form. Status: fixed. The percent-encoded path prefix part of the finding was not changed: the default endpoint has no prefix, and the finding only asked for the three rejections.

### IN-01: `secretAccessKey` is not checked for whitespace or control characters

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java`, `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java`
**Commit:** 3dd26c4
**Applied fix:** `secretAccessKey` now uses the same `printable` rule as `accessKeyId`. The message is `option secretAccessKey must be a non-blank printable ASCII text` and holds no value. The test was renamed to `secretAccessKeyMustBePrintableAscii` and gained rows for a trailing newline, a trailing space, a tab and a non-ASCII letter; the new rows failed before the fix. The Javadoc option list is updated. `LiveSesTest.env` was not changed, because the finding's fix names the provider.

### WR-02: `LiveSesTest` sends mails back to back

**Files modified:** `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java`
**Commit:** c5305f1
**Applied fix:** A `@BeforeEach` sleeps 1.1 s before every case, so no two sends fall in the same second. A skipped class (no variables set) never sleeps. The class Javadoc states the pacing. Compiled only; the live test was not run.

---

_Fixed: 2026-11-30_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
