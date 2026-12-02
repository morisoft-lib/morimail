---
phase: 10-ses-transport
reviewed: 2026-12-02T00:00:00Z
depth: standard
files_reviewed: 6
files_reviewed_list:
  - docs/architecture.md
  - docs/spec.md
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java
  - morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java
  - morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java
findings:
  critical: 0
  warning: 1
  info: 1
  total: 2
  necessity: 0
status: issues_found
---

# Phase 10: Code Review Report

**Reviewed:** 2026-12-02
**Depth:** standard (incremental, `git diff f903a28 HEAD` for the listed files)
**Files Reviewed:** 6
**Status:** issues_found

## Summary

This round checked the fixes for WR-03, IN-01, IN-02 and IN-03. `SesAccountTest` and `ImportRulesTest` pass offline (`./mvnw -o -pl morimail test -Dtest='SesAccountTest,ImportRulesTest'`). `LiveSesTest` is live-only and was not run.

- **IN-03 (port boundary):** correct and complete. The code uses `port == 0 || port > 65535`, so 65535 is accepted and 65536 is rejected. Both sides are now pinned (65535 accepted, 65536 rejected, 0 rejected). Negative ports cannot parse, and -1 means "no port".
- **IN-01 (unverified-sender probe):** correct. The assertion sits inside the catch block. An `AssertionError` is not a `MailException` or `RuntimeException`, so it is not swallowed. `MessageRejected` is mapped to `PermanentMailException` (spec.md:499, architecture.md:67), which matches what the probe now asserts. `PermanentMailException` is in the test's own package, so it needs no import.
- **IN-02 (Javadoc):** the statement is accurate for the case it names, but it understates the limit. See IN-01 below.
- **WR-03 (baseUrl path whitelist):** the whitelist `[A-Za-z0-9._~/-]*` is applied to `getRawPath()` after the `host == null` short-circuit, so an opaque URI cannot cause an NPE. An empty path matches. The new tests (`+`, `:`, `ä`, `%`) are rejected and pass. The fix is incomplete against its own stated invariant. See WR-01.

## Warnings

### WR-01: baseUrl path whitelist still lets `.`/`..` segments and `//` through, so the signed path can differ from the path SES evaluates

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java:43, 173`
**Issue:** The Javadoc (line 166) and the spec justify the whitelist as "the characters that no encoding changes", so that the path "is signed once as written". The whitelist includes `.` and `/`, so these paths are accepted:

- `https://example.org/a/../b`
- `https://example.org/./a`
- `https://example.org/a//b`

`SesTransport.endpointOf` appends `/v2/email/outbound-emails` and `SigV4.sign` signs `endpoint.getRawPath()` verbatim (SesTransport.java:369, SigV4.java:74). For non-S3 services, SigV4 canonicalization normalizes the URI per RFC 3986, removing `.`/`..` and redundant slashes. A server or gateway that normalizes will compute a different canonical path from the one signed. The send then fails with `InvalidSignatureException` (403), which the transport maps to `AuthRequiredException`. That sends the consumer after their credentials when the cause is the `baseUrl`. This is the same class of defect as the `%` case WR-03 set out to close, and the stated invariant ("no encoding changes it") is not the same as "signed path equals evaluated path". The case is an edge one, because it needs a proxy or gateway `baseUrl` with such a path. It is still a configuration that passes validation and fails only at first send, with a misleading category.

**Fix:** Reject empty and dot-only segments in the same check. For example, add to the condition in `secureOrLoopback`:

```java
String path = uri.getRawPath();
... || !PLAIN_PATH.matcher(path).matches() || path.contains("//")
        || path.matches(".*(^|/)\\.{1,2}(/|$).*")
```

Then add `"https://example.org/a/../b"`, `"https://example.org/./a"` and `"https://example.org/a//b"` to `baseUrlPathMustBePlain`. Update the Javadoc, the spec.md `baseUrl` bullet and the architecture A8 bullet by a few words ("no empty or dot segments"). If the owner prefers to keep Rule 0 minimal and accept the edge case, the alternative is to document the limitation in A8. The code comment's claim "no encoding changes" must then not be read as a guarantee of equivalence.

## Info

### IN-01: The new ImportRulesTest Javadoc names only the string-literal hazard; the pattern also misfires on line comments that contain `/*`

**File:** `morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java:20-22, 43-44, 139-140`
**Issue:** `BLOCK_COMMENT` runs before `LINE_COMMENT`. A `//` line comment whose text contains `/*` (for example a glob such as `src/**/*.java`, or a pointer to a `/*` token) therefore opens a "block comment" that swallows all code up to the next `*/`, which can include imports. This needs no string literal, and a real comment is likelier than a string to contain such text. The new Javadoc says the limit applies to "a `//` or `/*` inside a string literal". The wording is accurate but incomplete. It is a test-reliability concern only: the test can miss a forbidden import.
**Fix:** Widen the sentence by a few words, for example: "...so a `//` or `/*` inside a string literal, or a `/*` inside a line comment, also drops the code after it...". No code change is needed under Rule 0.

---

_Reviewed: 2026-12-02_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
