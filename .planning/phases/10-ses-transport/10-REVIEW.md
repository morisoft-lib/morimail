---
phase: 10-ses-transport
reviewed: 2026-12-02T00:00:00Z
depth: standard
files_reviewed: 6
files_reviewed_list:
  - docs/architecture.md
  - docs/spec.md
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java
  - morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java
  - morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java
findings:
  critical: 0
  warning: 1
  info: 3
  total: 4
  necessity: 0
status: issues_found
---

# Phase 10: Code Review Report

**Reviewed:** 2026-12-02
**Depth:** standard
**Files Reviewed:** 6
**Status:** issues_found

## Summary

Re-review of the two fixes since `c43654b`: the port range check (old WR-01, commit 945aee2) and the percent-sign refusal (old WR-02, commit 0a69bf7), with their tests and the matching lines in `docs/spec.md` and `docs/architecture.md`.

Both fixes are correct as written. I traced `secureOrLoopback` and ran the cases on the JDK:

- `URI.getPort()` returns -1 when no port is given, so `port == 0 || port > 65535` never fires on an absent port. `https://example.org:` and `https://example.org:/` give -1 and stay accepted.
- 0 and 65536+ are refused. `https://example.org:0000` gives 0 and is refused. `https://example.org:65535` is accepted. An explicit `:00443` gives 443 and still goes through the existing default-port strip in `endpointOf`.
- `uri.getRawPath()` is never null at that point, because a null host (opaque URIs) returns first. `%` in the raw path is refused, which closes the `:443` path rewrite in `endpointOf` for every input that reaches it. A malformed escape (`/a%zz`) is already refused earlier by `URI.create`.
- The error message is unchanged and still names the key and not the value. The new test rows go through `assertRejected`, which checks the exact message and that the value is absent.
- The Javadoc on the class, the Javadoc on `secureOrLoopback`, spec section 6 (`baseUrl`) and architecture A8 all state the same rule set (port 1 to 65535 if given, no `%` in the path, no query, fragment or user info). The Graph twin check in `GraphTransportProvider` is a separate transport and out of scope here.

I found one new warning: the percent-sign fix refuses one character of a wider class and states a rationale that the code does not fully enforce. Two earlier Info findings (IN-01, IN-02) are still present in the current source and are carried forward unchanged. One new Info item covers a missing positive boundary test.

No `<structural_findings>` block and no external reviewer evidence were provided. The necessity pass found nothing provable.

## Warnings

### WR-03: The path rule refuses `%` only; other characters the server would encode on the second pass are still accepted

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java:164-171` (reaching `SesTransport.java:369` and `SigV4.java:74`)
**Issue:** The new Javadoc says a `%` is refused "because the path is signed once as written, not encoded a second time". That reason applies to every character that SigV4 canonicalisation for non-S3 services would encode, not only to `%`. `SigV4.sign` uses `endpoint.getRawPath()` as the canonical URI unchanged, and the class Javadoc says "the path as given". I confirmed on the JDK that `URI.create` accepts and keeps these in the raw path, so `baseUrl` builds an account for each of them:
- `https://example.org/a+b`, `https://example.org/a:b`, `https://example.org/a,b;c=d@e` (reserved characters that a double-encoding verifier turns into `%2B`, `%3A`, and so on)
- `https://example.org/ä` (raw path `/ä`; the signer hashes the non-ASCII character as written, while the request line carries a different form)

A gateway that verifies the SigV4 signature then rejects the request with an auth error, which the A3 fallback maps to auth-required. That points the consumer at the credentials rather than at the path prefix. The default endpoint has no prefix and is unaffected, so this only hits gateway or proxy users. I could not run a signature check against a real verifier here, so the server side rests on the AWS rule for non-S3 services (each path segment URI-encoded twice). That is the reason this is a Warning and not a Blocker. The fix leaves the account-build contract (a bad option fails at build) half applied.
**Fix:** Replace the `%` test with an allow-list of what needs no encoding in a path segment, so the signed text and the encoded text are the same under any rule. Under Rule 0 this is one line in `secureOrLoopback`:
```java
private static final Pattern PLAIN_PATH = Pattern.compile("[A-Za-z0-9._~/-]*");
// ...
|| !PLAIN_PATH.matcher(uri.getRawPath()).matches()
```
Update the three rule lists (class Javadoc, spec `baseUrl`, architecture A8) from "no `%` in the path" to "only letters, digits and `-._~/` in the path", and add rows for `https://example.org/a+b` and `https://example.org/ä` to `baseUrlPathMustHaveNoPercentSign` (rename it to match). If the owner prefers to keep the narrower rule, change the Javadoc and docs to say only that `%` is refused and that other reserved characters in a prefix are unsupported.

## Info

### IN-01: `unverifiedSenderProbe` counts any failure as a pass

**File:** `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java:243-246`
**Issue:** Still present. The probe catches every `MailException | RuntimeException` and returns, so a bad key, a network drop or a throttle all print a failure line and pass. Its Javadoc says it "expects a refusal", but it checks nothing about which refusal. The owner reads the printed line, so this is a reliability issue of the probe and not a build issue (the test is excluded from `verify`).
**Fix:** Assert the expected category after printing the line, for example `assertThat(e).isInstanceOfAny(SenderRejectedException.class, PermanentMailException.class)`. If SES answers differently, the owner needs that result to correct the error table.

### IN-02: `ImportRulesTest` comment stripping also removes code after `//` inside string literals

**File:** `morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java:41-42, 135-139`
**Issue:** Still present. `LINE_COMMENT` (`//[^\n]*`) runs over raw source, so it cuts the rest of any line holding a URL string. `SesTransportProvider.java:124` (`"https://email." + region + ...`) is such a line. `BLOCK_COMMENT` likewise treats `/*` inside a string as a comment start and can swallow code up to the next `*/`. A forbidden reference placed after such a literal on the same line would go unseen. The class Javadoc admits it does not look at string contents, but it does not say that code after one can be dropped. No violation exists today.
**Fix:** Strip comments with a small scanner that skips string and char literals, or add one sentence to the Javadoc naming the limitation. Low priority.

### IN-03: The new port tests cover only the refused side; the accepted edge (65535) and an empty port are unpinned

**File:** `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java:154-158, 178-184`
**Issue:** `baseUrlPortMustBeInRange` covers 99999 and 0. `baseUrlAcceptsHttpsAndLoopback` has no port above 1 and no https port at all. A later change of `port > 65535` to `port >= 65535`, or a stricter `getPort() < 1` that also refuses the absent port (-1), would pass every test. The second slip would break every default account only if the test suite had an account without a port, which it has, but the explicit boundary stays unguarded.
**Fix:** Add `https://example.org:65535` and `https://example.org:443/prefix` to the accept list, and `https://example.org:65536` to the refused list.

---

_Reviewed: 2026-12-02_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
