---
phase: 10-ses-transport
fixed_at: 2026-12-02T00:00:00Z
review_path: .planning/phases/10-ses-transport/10-REVIEW.md
iteration: 1
findings_in_scope: 2
fixed: 2
skipped: 0
status: all_fixed
---

# Phase 10: Code Review Fix Report

**Fixed at:** 2026-12-02
**Source review:** .planning/phases/10-ses-transport/10-REVIEW.md
**Iteration:** 1

**Summary:**
- Findings in scope: 2
- Fixed: 2
- Skipped: 0

IN-01 and IN-02 are out of scope for this round and remain open in REVIEW.md.

Verification: `./mvnw -B -ntp -o -q -pl morimail verify` was green before each commit. It ran in the isolated review-fix worktree (a checkout of the same commit with the same offline Maven repository), not in the main checkout.

## Fixed Issues

### WR-01: `baseUrl` with an out-of-range port builds an account, then `send` throws a raw `IllegalArgumentException`

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java`, `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java`, `docs/spec.md`, `docs/architecture.md`
**Commit:** 945aee2
**Applied fix:** `secureOrLoopback` now refuses a port of 0 or above 65535, with the same `IllegalArgumentException` and message as the other `baseUrl` rules. The Javadoc of the `baseUrl` option and the two places that list the rules (spec section for `baseUrl`, architecture A8) each got a short phrase. New test `baseUrlPortMustBeInRange` covers `https://example.org:99999` and `https://example.org:0`.

### WR-02: A percent-encoded `baseUrl` path prefix is rewritten on port 443 and signed single-encoded

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java`, `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java`, `docs/spec.md`, `docs/architecture.md`
**Commit:** 0a69bf7
**Applied fix:** Took the review's simplest option: `secureOrLoopback` refuses a `%` in the raw path, same exception and message. Javadoc, spec and architecture rule lists got a short phrase. New test `baseUrlPathMustHaveNoPercentSign` covers `https://example.org/a%20b` and `https://example.org:443/a%2Fb`. `SesTransport` and `SigV4` are unchanged.

Status note: both fixes are input-validation conditions, so the logic was checked only by the new test rows and the green build; a quick human look at the conditions is cheap.

---

_Fixed: 2026-12-02_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
