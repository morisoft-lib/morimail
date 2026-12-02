---
phase: 10-ses-transport
reviewed: 2026-12-02T00:00:00Z
depth: standard
files_reviewed: 12
files_reviewed_list:
  - morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SigV4.java
  - morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java
  - morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java
  - morimail/src/test/java/de/morisoft/morimail/TransportRegistryTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesValidateTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java
findings:
  critical: 0
  warning: 2
  info: 2
  total: 4
  necessity: 0
status: issues_found
---

# Phase 10: Code Review Report

**Reviewed:** 2026-12-02
**Depth:** standard
**Files Reviewed:** 12
**Status:** issues_found

## Summary

Re-review of the SES transport after phases 11 and 12. The three fixes from `10-REVIEW-FIX.md` (query/fragment/user-info refusal in `secureOrLoopback`, printable rule for `secretAccessKey`, 1.1 s pacing in `LiveSesTest`) are in place and correct. The new `SesAccountTest` rows match the provider code, and the pacing `@BeforeEach` never runs for a skipped class. They did not introduce new defects. SigV4 signing, the canonical request layout, the error-type cleaning order (colon, then hash), the A3 fallback (401/403 with no known type is auth-required), the validate limits and their boundary arithmetic (checked: 29,987,709 bytes gives exactly 40,000,000) and the RFC 2047 splitting all hold up. The 68-byte display-name claim in `LiveSesTest` is correct (computed). The two warnings are both gaps in `baseUrl` handling. The earlier WR-01 fix closed the query/fragment/user-info part but left two adjacent holes that I reproduced on the JDK. The necessity pass found nothing provable: the unseen signature error names in `AUTH_TYPES` read network data, so they fall under the trust-boundary exclusion.

No `<structural_findings>` block and no external reviewer evidence were provided.

## Warnings

### WR-01: `baseUrl` with an out-of-range port builds an account, then `send` throws a raw `IllegalArgumentException`

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java:163-174` (reaching `SesTransport.java:378`)
**Issue:** `secureOrLoopback` checks scheme, host, query, fragment and user info, but not the port. `URI.create("https://example.org:99999")` parses with port 99999 (reproduced). The account builds without error. On the first `send`, `HttpClient.send` throws `java.lang.IllegalArgumentException: port out of range:99999` (reproduced against the JDK client). `send` only catches `IOException` and `InterruptedException`, so the unchecked exception escapes a method declared `throws MailException`. A consumer that handles `MailException` categories (transient, permanent, auth-required) sees none of them. Rule 0 and SES-02 both say a bad option should fail at account build with a message naming the key. The same call also reports nothing for `https://example.org:0`.
**Fix:** Reject it where the other `baseUrl` rules live:
```java
int port = uri.getPort();
if (host == null || port > 65535 || port == 0 || uri.getRawQuery() != null
        || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
    return false;
}
```
Add `https://example.org:99999` to `baseUrlMustHaveNoQueryFragmentOrUserInfo` (or a sibling test).

### WR-02: A percent-encoded `baseUrl` path prefix is rewritten on port 443 and signed single-encoded

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:137-152` and `:369`
**Issue:** Two related problems with a path prefix that contains `%`.
1. `endpointOf` rebuilds the URI with the seven-argument constructor when the port is an explicit default (443 or 80). That constructor takes the decoded `getPath()`, so `https://example.org:443/a%2Fb/...` becomes `/a/b/...` (reproduced: `/a%2Fb%20c/v2/...` turns into `/a/b%20c/v2/...`). Without the explicit port the raw path is kept. The same prefix therefore gives different request paths depending on whether `:443` is written.
2. `send` signs `endpoint.getRawPath()` once. For non-S3 services SigV4 requires the canonical URI to be URI-encoded a second time (`%20` signs as `%2520`). A prefix with encoded characters would therefore fail signature checks at any gateway that verifies it.

The default endpoint has no prefix and is unaffected, and the prior fix deliberately left the encoded-prefix case alone. The `:443` rewrite is a new, provable inconsistency in code that claims "the host the signer sees is the host the JDK sends".
**Fix:** The simplest option under Rule 0 is to refuse a `%` in the path in `secureOrLoopback` (`uri.getRawPath().indexOf('%') >= 0`) and state it in the Javadoc next to the other `baseUrl` rules. Alternatively, in `endpointOf`, drop the explicit port by string replacement instead of the decoded multi-argument constructor, and double-encode the path in `SigV4.sign`. Add a `SesAccountTest` row for `https://example.org/a%20b`.

## Info

### IN-01: `unverifiedSenderProbe` counts any failure as a pass

**File:** `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java:243-246`
**Issue:** The probe catches every `MailException | RuntimeException` and returns, so a bad key, a network drop or a throttle all print a failure line and pass. Its Javadoc says it "expects a refusal". It checks nothing about which refusal. The owner reads the printed line, so this is a reliability issue of the probe rather than a build issue (the test is excluded from `verify`).
**Fix:** Assert the expected category, for example `assertThat(e).isInstanceOfAny(SenderRejectedException.class, PermanentMailException.class)`, after printing the line. If SES answers differently, the owner needs that result to correct the table.

### IN-02: `ImportRulesTest` comment stripping also removes code after `//` inside string literals

**File:** `morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java:41-42, 135-139`
**Issue:** `LINE_COMMENT` (`//[^\n]*`) runs over raw source, so it cuts the rest of any line holding a URL string. `SesTransportProvider.java:123` (`"https://email." + region + ...`) is such a line. `BLOCK_COMMENT` likewise treats `/*` inside a string as a comment start and can swallow code up to the next `*/`. A forbidden reference placed after such a literal on the same line would go unseen. The class Javadoc admits it does not look at string contents, but it does not mention that code after one can be dropped. No violation exists today.
**Fix:** Strip comments with a small scanner that skips string and char literals, or add a sentence to the Javadoc naming the limitation. Low priority.

---

_Reviewed: 2026-12-02_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
