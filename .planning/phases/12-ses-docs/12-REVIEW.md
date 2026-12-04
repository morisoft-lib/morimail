---
phase: 12-ses-docs
reviewed: 2026-12-04T00:00:00Z
depth: standard
files_reviewed: 18
files_reviewed_list:
  - .github/workflows/ci.yml
  - docs/architecture.md
  - docs/ses-setup.md
  - morimail-html/pom.xml
  - morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesDataUriTest.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesTest.java
  - morimail-sample-serial/pom.xml
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/Campaign.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  - morimail/pom.xml
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
  - morimail/src/test/java/de/morisoft/morimail/MailBuilderTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java
  - pom.xml
findings:
  critical: 0
  warning: 1
  info: 1
  total: 2
  necessity: 0
status: issues_found
---

# Phase 12: Code Review Report

**Reviewed:** 2026-12-04T00:00:00Z
**Depth:** standard
**Files Reviewed:** 18
**Status:** issues_found

## Summary

Scope is the diff `a937d59..HEAD` (non-planning files). The changes are comment and Javadoc rewrites that replace internal planning IDs with plain wording, the 0.4.0-SNAPSHOT version bumps, a new `--dry-run` help sentence, a `baseUrl` paragraph in the SES guide, and the live-run results moved from "not verified" to "confirmed". No executable logic changed apart from the help string.

Checked and found correct:

- The new `--dry-run` help text matches `SendCommand.call()`. `mailerFactory` and `mailer.validate` run only when `!dryRun` (lines 212 and 225-240), and a real run returns exit 2 on a pre-flight problem. `SendCommandHelpTest` asserts the exact sentence.
- The `baseUrl` paragraph in `docs/ses-setup.md` matches `SesTransportProvider` (lines 23-28, 127-128, 185) and `docs/spec.md:441`. The sample's `AccountFile` does not read a `baseUrl` key and silently ignores one, as the guide says.
- The `ci.yml` comment edit does not touch the commands.
- All module POMs are consistently at 0.4.0-SNAPSHOT. `README.md` still names 0.3.0, which is correct for the release.
- A grep of `docs/`, `morimail*/src`, the POMs and `.github` found no leftover planning IDs in code comments. The `A1` to `A8` labels in `docs/architecture.md` are explained at line 48 of that page.
- No secrets or real addresses were introduced.

Two findings remain. Both were already recorded and deferred against phase 11 for these same changes. I confirmed both against the current files, and they apply to this phase's scope as well.

## Warnings

### WR-01: "Nothing changes for a caller" for the dropped `SignatureDoesNotMatch` holds only for HTTP 401/403

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:88-89`
**Also:** `docs/architecture.md:103`, `docs/spec.md:536`
**Issue:** `SignatureDoesNotMatch` was removed from `AUTH_TYPES` on 2026-12-02. The comment says "the status rule makes a 403 auth-required with the same message". `docs/architecture.md:103` ends with "so nothing changes for a caller". `docs/spec.md:536` says `SignatureDoesNotMatch` "is auth-required without a known type". All of these hold only if SES answers with 401 or 403. They rest on a single source, the IAM SigV4 troubleshooting page. That page is not the SES v2 CommonErrors page, and `architecture.md` itself says no live run saw this error.

The same section documents that the DynamoDB error page gives `IncompleteSignature` as HTTP 400. That is the reason `IncompleteSignatureException` was kept by name. If SES (or a proxy or FIPS endpoint) returns `SignatureDoesNotMatch` with 400, `failure()` now returns `PermanentMailException`. Before the removal it returned `AuthRequiredException`.

The practical effect is that a bad signature, which is a credential problem, no longer stops a sample run (auth-required means stop) and instead fails one mail at a time. The claim "nothing changes" is therefore overstated. The code has the same weakness: `SesErrorMappingTest.unknownTypeFallsBackToStatus` (lines 168-184) covers only `403 SignatureDoesNotMatch`. No test pins the 400 case, so the behaviour for 400 is undocumented as well as untested.

The earlier phase 11 disposition recorded this as Info. I rate it Warning here because it is a factual claim in the spec and the public docs, and the wrong case ends a run differently.

**Fix:** Either restore the name in `AUTH_TYPES` (one entry, consistent with the existing by-name handling of `IncompleteSignatureException`), or narrow the wording and add a test for the 400 case. For the wording:
```
SignatureDoesNotMatch was dropped from the set on 2026-12-02. The IAM SigV4 troubleshooting page gives it HTTP 403, so it is auth-required through the status rule. If an endpoint ever answers it with HTTP 400, the mail is permanent. No live run saw this error.
```
Make the same change in the `SesTransport.java:88-89` comment and in `docs/spec.md:536`. Add `typed(400, "SignatureDoesNotMatch")` to the test with the expected exception stated.

## Info

### IN-01: Parent POM comment says WireMock is for "library tests", but three modules declare it

**File:** `pom.xml:85`
**Issue:** The rewritten comment reads `managed here, declared only by the modules that use them (WireMock: library tests, picocli: sample)`. WireMock is declared with test scope in `morimail/pom.xml:33`, `morimail-html/pom.xml:40` and `morimail-sample-serial/pom.xml:56`. The sample module also uses it, as `GraphEndToEndTest` and `SesEndToEndTest` show. "Library tests" is read as the `morimail` module only, so the comment is inaccurate. It was introduced when the old phase-number wording was replaced. This was already recorded as Info against phase 11 and deferred to v0.4.0.
**Fix:**
```xml
<!-- managed here, declared only by the modules that use them (WireMock: the tests of all three modules, picocli: sample) -->
```

---

_Reviewed: 2026-12-04T00:00:00Z_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
