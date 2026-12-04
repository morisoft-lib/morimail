---
phase: 13-gmail-transport-and-google-tokens
fixed_at: 2026-12-04T20:55:00Z
review_path: .planning/phases/13-gmail-transport-and-google-tokens/13-REVIEW.md
iteration: 1
findings_in_scope: 1
fixed: 1
skipped: 0
status: all_fixed
---

# Phase 13: Code Review Fix Report

**Fixed at:** 2026-12-04T20:55:00Z
**Source review:** .planning/phases/13-gmail-transport-and-google-tokens/13-REVIEW.md
**Iteration:** 1

**Summary:**
- Findings in scope: 1
- Fixed: 1
- Skipped: 0

The four Info findings (IN-01 to IN-04, one of them a necessity finding) are out of scope for `critical_warning` and remain in REVIEW.md.

## Fixed Issues

### WR-01: `GoogleCredentials.tokenEndpoint` validates less than the sibling `baseUrl` check

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java`, `morimail/src/test/java/de/morisoft/morimail/google/GoogleCredentialsTest.java`
**Commit:** 8c2f2c8
**Applied fix:** `GoogleCredentials.secureOrLoopback` now also refuses a port of 0 or above 65535, a query, a fragment and user info, the same rule as the Gmail provider (kept as a copy, because `google` and `gmail` must not import each other). The Javadoc of `tokenEndpoint` and of the private check states the extra rules. A parameterized test with the five rows from the review (`https://example.com:70000/token`, `:0`, user info, query, fragment) expects `IllegalArgumentException` with the existing message. All five rows failed before the change and pass after it.

Status: fixed. This is a validation-logic change; the rule is copied from the existing Gmail check and covered by the new rows, but a quick human glance at the condition is still reasonable.

## Verification

- Where it ran: an isolated git worktree under `.claude/worktrees/`, then fast-forwarded into `main`; the worktree is removed. The gates are reproducible from the main checkout.
- Red first: `./mvnw -B -ntp -o -q -pl morimail test -Dtest=GoogleCredentialsTest` gave 5 failures (the new rows) before the fix and none after.
- Final: `./mvnw -B -ntp -o -q verify` exited 0 in the worktree before the commit.
- Commit identity checked: `Stephan Wald <stephan@morisoft.de>` for author and committer. Nothing was pushed. `.planning/state.json` was not touched.

---

_Fixed: 2026-12-04T20:55:00Z_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
