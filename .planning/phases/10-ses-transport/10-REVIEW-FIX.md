---
phase: 10-ses-transport
fixed_at: 2026-12-02T06:40:00Z
review_path: .planning/phases/10-ses-transport/10-REVIEW.md
iteration: 1
findings_in_scope: 4
fixed: 4
skipped: 0
status: all_fixed
---

# Phase 10: Code Review Fix Report

**Fixed at:** 2026-12-02
**Source review:** .planning/phases/10-ses-transport/10-REVIEW.md
**Iteration:** 1

**Summary:**
- Findings in scope: 4 (fix scope `all`: one warning, three info)
- Fixed: 4
- Skipped: 0

Verification: `./mvnw -B -ntp -o -q -pl morimail verify` was green before each commit. It ran in the isolated review-fix worktree, which was checked out at the same commit and used the same offline Maven repository. After the fast-forward of `main`, the full `./mvnw -B -ntp -o verify` ran in the main checkout: BUILD SUCCESS, morimail 539 tests, morimail-html 71, morimail-sample-serial 209, no failures or skips. For WR-03 and IN-03 the new test rows were also seen to fail against a mutated check. The old `%`-only rule fails 3 of the 5 path rows. Changing the port check to `port >= 65535` or `port > 65536` fails one row each. The source was restored after each mutation run.

## Fixed Issues

### WR-03: The path rule refuses `%` only; other characters the server would encode on the second pass are still accepted

**Files modified:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java`, `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java`, `docs/spec.md`, `docs/architecture.md`
**Commit:** 87e6f5f
**Applied fix:** I used the review's one-line allow-list. `PLAIN_PATH = [A-Za-z0-9._~/-]*` must match the raw path in `secureOrLoopback`. The exception and message are the same as before and name the key, not the value. The class Javadoc, the `secureOrLoopback` Javadoc, the spec `baseUrl` line and architecture A8 now say "only ASCII letters, digits and `-._~/` in the path". I added "ASCII" so that a non-ASCII letter like `ä` is clearly excluded. The test `baseUrlPathMustHaveNoPercentSign` is renamed to `baseUrlPathMustBePlain`. Three rows are added: `https://example.org/a+b`, `https://example.org/a:b` and `https://example.org/ä`. The default endpoint has no path, so it is unaffected. Status: fixed, but it needs human review, because it changes which inputs are accepted (a logic condition).

### IN-01: `unverifiedSenderProbe` counts any failure as a pass

**Files modified:** `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java`
**Commit:** 44e39cf
**Applied fix:** After printing its line, the probe now asserts `PermanentMailException`. That is the category the spec error table records for `MessageRejected` (confirmed live 2026-12-01). `SenderRejectedException` is a subclass, so it also passes. The environment-variable Javadoc now names that exception and no longer says only "a refusal". The live test is excluded from `verify`, so the build proves only that it compiles. The assertion itself runs on the owner's next live run.

### IN-02: `ImportRulesTest` comment stripping also removes code after `//` inside string literals

**Files modified:** `morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java`
**Commit:** 0b8ac52
**Applied fix:** I added a Javadoc sentence instead of a scanner. Skipping string, char and text-block literals correctly would take more than a few lines. The sentence says that comments are removed by pattern, so a `//` or `/*` inside a string literal also drops the code after it, and a reference there goes unseen.

### IN-03: The new port tests cover only the refused side; the accepted edge (65535) and an empty port are unpinned

**Files modified:** `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java`
**Commit:** 8680f93
**Applied fix:** `baseUrlAcceptsHttpsAndLoopback` gains `https://example.org:65535` and `https://example.org:443/prefix`. `baseUrlPortMustBeInRange` gains `https://example.org:65536`. The absent port (-1) was already covered by the accepted `https://email-fips.us-east-1.api.aws` row.

---

_Fixed: 2026-12-02_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
