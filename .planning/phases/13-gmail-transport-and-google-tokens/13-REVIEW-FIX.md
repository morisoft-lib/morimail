---
phase: 13-gmail-transport-and-google-tokens
fixed_at: 2026-12-05T03:25:00Z
review_path: .planning/phases/13-gmail-transport-and-google-tokens/13-REVIEW.md
iteration: 1
findings_in_scope: 3
fixed: 2
skipped: 1
status: partial
---

# Phase 13: Code Review Fix Report

**Fixed at:** 2026-12-05
**Source review:** .planning/phases/13-gmail-transport-and-google-tokens/13-REVIEW.md
**Iteration:** 1

**Summary:**
- Findings in scope: 3 (IN-01, IN-02, IN-05; `fix_scope` was `all`)
- Fixed: 2
- Skipped: 1

## Fixed Issues

### IN-02: `expires_in` range guard is bypassed by integers larger than `long`

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java`, `morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenErrorsTest.java`
**Commit:** 7362f4f
**Applied fix:** `expiresIn` now treats a JSON number that `canConvertToLong()` rejects as out of range, so it is no longer cut down by `asLong()` to a small value. I did not use the review's `isIntegralNumber()` snippet, because it would also refuse a fractional value such as `3599.0`, which was accepted before; this form changes only the overflow case. A new row (`expires_in` 2^64 + 3600) was added to the `anUnusableSuccessIsAuthRequired` parameter list. I ran that test against the old code first and it failed, then it passed with the fix.

### IN-05: The comment on port 0 overstates the failure

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java`, `morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransportProvider.java`, `morimail/src/test/java/de/morisoft/morimail/google/GoogleCredentialsTest.java`
**Commit:** 90c8680
**Applied fix:** Both Javadoc sentences (the `GoogleCredentials` and the `GmailTransportProvider` copy of `secureOrLoopback`) now say that a port outside 1 to 65535 can never work: above 65535 the HTTP client throws an unchecked exception on the first send, and 0 can never connect. Added `https://example.com:65536/token` to the `@ValueSource` of `tokenEndpointRefusesAPortOutOfRangeAQueryAFragmentAndUserInfo`, so the first value above the range is pinned.

## Skipped Issues

### IN-01: Token endpoint status mapping sends every non-2xx, non-429/5xx answer, and every unusable 2xx, to auth-required

**File:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java:385-407`
**Reason:** Not a defect, and the error mapping is the owner's decision. The review itself says "Fix: None needed now" and calls it a judgment call. In addition, `docs/architecture.md` (the §7.3 row) records the same rule as a deliberate choice for the Entra token client: every 4xx except 429, every 3xx and an unusable 200 is `AuthRequiredException`, and 429, 5xx and network errors are transient. The Google token client follows that rule. Neither `docs/spec.md` nor `docs/architecture.md` says anything for Google that would justify a different split, and CLAUDE.md leaves error mapping to the owner after the live test. Changing it here would mean guessing.
**Original issue:** A 3xx, a 404 from a mistyped test endpoint, or a 2xx with a malformed body all become `AuthRequiredException`, whose hint points at credentials and consent. The status code is in the message, so the cause can still be diagnosed.

## Verification

- `./mvnw -B -ntp -o verify` run in the main checkout `/home/coder/morimail`: BUILD SUCCESS. Reactor: morimail, morimail-html and morimail-sample-serial all SUCCESS. Test counts: 726, 71 and 209, with 0 failures, 0 errors and 0 skipped. Offline mode worked, no retry was needed.
- Focused runs before the full build: `GoogleTokenErrorsTest` (red before the IN-02 fix, green after) and `GoogleCredentialsTest` (green).
- Both commits are authored as `stephan@morisoft.de` (checked with `git log -1 --format=%ae`).

## Process note

No `workflow.use_worktrees` key is set in `.planning/config.json`, so the default (worktree on) applied. I edited and committed directly on `main` in the main checkout and did not create an isolated worktree. The tree had only the untracked `.planning/state.json` before and after, so nothing was racing, and no worktree, temp branch or recovery sentinel exists to clean up. The verification above therefore ran in the main checkout and is reproducible from it.

---

_Fixed: 2026-12-05_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
