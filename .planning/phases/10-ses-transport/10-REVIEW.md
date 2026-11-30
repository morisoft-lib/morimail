---
phase: 10-ses-transport
reviewed: 2026-11-30T00:00:00Z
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
  info: 3
  total: 5
  necessity: 1
status: issues_found
---

# Phase 10: Code Review Report

**Reviewed:** 2026-11-30
**Depth:** standard
**Files Reviewed:** 12
**Status:** issues_found

## Summary

I reviewed the SES transport (signer, transport, provider), the one-line built-in list change, the generalised import-rule test, the registry test edits, the five SES unit-test classes and `LiveSesTest`. I read the files in full, except `TransportRegistryTest`. For that file I read only the SES-related tests (lines 205-254) and a grep of its SES lines. I did not run the build, the tests or the live test, and I sent no network request.

The code follows the intended design in 10-RESEARCH.md and CLAUDE.md:
- The signer is a single static function with an injected `Instant`, and it is covered by the AWS suite vectors plus the two SES-shaped vectors.
- The signed host and the sent host are normalised together.
- The same `byte[]` is hashed and sent.
- Error messages carry only the status, an allow-listed type and an allow-listed request id.
- No credential, token or body is logged, and `SesTransport` has no `toString`.
- The public type carries thread-safety Javadoc.
- The core boundary is limited to one list line and the import test.

I found no security vulnerability and no data-loss bug. The remaining defects are a misconfiguration path that is reported with the wrong error category, a live-test pacing problem, and a few robustness and guard-test gaps.

## Warnings

### WR-01: `baseUrl` with a query, fragment or encoded path yields a wrong endpoint, and the failure is reported as bad credentials

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java:139-153`, `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:133-148`
**Issue:** `checkedBaseUrl` accepts any parseable absolute URL with a host. It does not reject a query, a fragment or user info. `endpointOf` then appends the send path to the raw text. For `https://email.eu-central-1.amazonaws.com?x=1`, the result is `...amazonaws.com?x=1/v2/email/outbound-emails`. In that URI the path is empty and everything after `?` is the query.
- The JDK sends `POST /?x=1/v2/email/outbound-emails`.
- `send` signs `endpoint.getRawPath()`, which is `""`, with an empty canonical query.
- The wire request and the signed request therefore disagree.
- SES answers 403 `SignatureDoesNotMatch` or a similar type, which maps to `AuthRequiredException`.
- The consumer is told to fix credentials when the real fault is a malformed option.

A fragment (`...amazonaws.com#a`) behaves the same way. It posts to `/` and signs an empty path.

A related case is a path prefix that contains percent-encoded or special characters. It is signed as given (`getRawPath()`), but AWS canonicalisation for non-S3 services encodes each path segment a second time. The default endpoint has no prefix, so only `baseUrl` users are affected.

**Fix:** Reject these in the provider so the failure is a key-only message at account build:
```java
private static boolean secureOrLoopback(URI uri) {
    if (uri.getHost() == null || uri.getRawQuery() != null || uri.getRawFragment() != null
            || uri.getRawUserInfo() != null) {
        return false;
    }
    ...
}
```
Add a `SesAccountTest` row for `https://example.org?x=1`, `https://example.org#a` and `https://u:p@example.org`. `SesAccountTest` already has the parameterised `baseUrlMustBeHttpsOrLoopback`.

### WR-02: `LiveSesTest` sends four mails back to back, which can breach the sandbox rate of 1 mail per second

**File:** `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java:170-208` (and `227-270`)
**Issue:** The research (quotas table, 10-RESEARCH.md "Limits") records the SES sandbox limit as 200 mails per 24 h and 1 mail per second. The live class runs the plain, umlaut, pdf and inline sends one after the other with no pause, plus the optional probes. A 100-300 ms round trip to SES means consecutive sends can land inside the same second. SES then answers with a throttling type, which this transport maps to `TransientMailException` by design. `sendAndReport` rethrows that exception, so a test run can fail for a reason that has nothing to do with the code under test. It would also pollute the owner's sanitised report with a spurious `ThrottlingException` row, and the owner uses that report to correct the error table.

**Fix:** Add a short pacing step before each real send in the test helper, for example:
```java
private static void pace() throws InterruptedException { Thread.sleep(1_100); }
```
Call it at the start of `sendAndReport` and of the probes that send. The test already declares broad `throws`. Alternatively, document the rate in the Javadoc and have the owner run the cases individually.

## Info

### IN-01: `secretAccessKey` is not checked for whitespace or control characters

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java:89-94`
**Issue:** `accessKeyId` and `sessionToken` are rejected at account build if they contain whitespace or control characters. `secretAccessKey` only has to be non-blank. A secret read from an environment variable or file with a trailing newline or space is accepted. It then produces a valid-looking but wrong signature, and the first send fails with a 403 that is reported as `AuthRequiredException`. `LiveSesTest.env` (line 88-91) has the same gap, because it only tests `isBlank()`. This is the most common way a pasted secret goes wrong, and the build-time check is cheap.
**Fix:** Apply the same `printable(text)` rule to `secretAccessKey` and extend the message ("option secretAccessKey must be a non-blank printable ASCII text"). Update the exact-message assertion in `SesAccountTest.secretAccessKeyMustNotBeBlank`.

### IN-02: `ImportRulesTest` comment stripping can hide a violation on the same line or file region

**File:** `morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java:41-42, 135-139`
**Issue:** `LINE_COMMENT` (`//[^\n]*`) also matches the `//` inside a string such as `"https://..."`, so it removes the rest of that line, including any package mention after the literal. `BLOCK_COMMENT` is lazy and starts at any `/*`, including one inside a string such as `"text/*"`, so it can swallow code up to the next `*/`. The Javadoc already says the test "does not look at ... string contents", but the stripping goes further and hides code. The new `ses` files contain `"https://email."` literals, which makes the case realistic. This is a pre-existing weakness, and the new SES line makes it easier to trigger. No violation is hidden today.
**Fix:** Either remove comments with a small scanner that skips string literals, or document the limit next to the two patterns. The current red check (a throw-away import line) only proves the plain-import path.

### IN-03: Already-defended-elsewhere: `PERMANENT_TYPES` repeats the status-class fallback

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:93-95, 418-420`
**Category:** necessity
**Issue:** Every entry in `PERMANENT_TYPES` is documented with HTTP 400, 404 or 413 (see the status column in `SesErrorMappingTest.errorTypeRows`, lines 127-133). For those statuses the fallback at lines 425-428 already returns `PermanentMailException` with the same message, so the set changes behaviour only for a permanent type delivered with 401, 403, 408, 429 or 5xx. That is unlikely but not shown to be impossible. Hence Info, not Warning. The rows are required by SES-07 and D-07 (one stub per row), so I do not recommend removing them without the owner. They are a readable record of intent.
**Fix:** Either keep the set and add a comment that it only documents names (the status fallback gives the same result), or drop it after the live test shows that no permanent type arrives with a non-4xx status. Record the decision in `docs/architecture.md`.

---

_Reviewed: 2026-11-30_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
