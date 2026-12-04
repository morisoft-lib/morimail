---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
reviewed: 2026-12-04T00:00:00Z
depth: standard
files_reviewed: 22
files_reviewed_list:
  - .github/workflows/ci.yml
  - docs/architecture.md
  - docs/ses-setup.md
  - docs/spec.md
  - morimail-html/pom.xml
  - morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesDataUriTest.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesTest.java
  - morimail-sample-serial/pom.xml
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/Campaign.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  - morimail/pom.xml
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java
  - morimail/src/test/java/de/morisoft/morimail/MailBuilderTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java
  - pom.xml
findings:
  critical: 0
  warning: 0
  info: 2
  total: 2
status: issues_found
---

# Phase 11: Code Review Report

**Reviewed:** 2026-12-04
**Depth:** standard
**Files Reviewed:** 22
**Status:** issues_found

## Summary

The changes since d5a9ebe are nearly all comments and documentation (planning IDs removed from source comments, doc wording, the 0.4.0-SNAPSHOT bump). Two changes touch behavior or contract text, and I checked both against the code.

- **SesTransport error table.** `SignatureDoesNotMatch` was dropped from `AUTH_TYPES`. A 401 or 403 still maps to `AuthRequiredException` through the status rule in `failure()`, and the new test row covers the 403 case.
- **Help text and docs.** The dry-run help text and `docs/ses-setup.md` match the code in `SendCommand`. A dry run builds no mailer (`accountOk && !dryRun`), and a real run builds the mailer and calls `mailer.validate` in pre-flight, which exits 2. The `baseUrl` text in `SesTransportProvider`, `docs/spec.md` and `docs/architecture.md` also matches the code. The regex refuses `//` and `.` or `..` segments, and `SesTransport.endpointOf` drops one trailing slash. The sample's account file really has no `baseUrl` key.

I found no bugs or security issues. A grep over source, POM and doc files for leftover planning IDs (D-nn, CLI-nn, SES-nn, WR-nn) found none. The `A1`..`A8` labels in `docs/architecture.md` are defined on that page, so they are fine. I could not check the claims that rest on external AWS pages or the owner's live run (2026-12-04). Those need no review here.

## Info

### IN-01: Parent POM comment lists the wrong users of WireMock

**File:** `pom.xml:86`
**Issue:** The new comment says WireMock is declared "only by the modules that use them (WireMock: library tests, picocli: sample)". `wiremock` is declared in three modules: `morimail`, `morimail-html` and `morimail-sample-serial` (`GraphEndToEndTest` and `SesEndToEndTest` use it). The comment is inaccurate in a rewrite whose purpose was to make it correct.
**Fix:** Say "WireMock: the module tests, picocli: the sample", or drop the parenthesis.

### IN-02: Dropping `SignatureDoesNotMatch` changes behavior for non-401/403 statuses, and the docs say it does not

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:90-95` (also `docs/architecture.md:103`, `docs/spec.md` error table note)
**Issue:** The comment and docs say a 403 without a known type is auth-required "with the same message, so nothing changes for a caller". That holds only when the status is 401 or 403. If an intermediary or a regional endpoint answers `SignatureDoesNotMatch` with HTTP 400 (the situation the entry for `IncompleteSignatureException` is kept for), `failure()` now returns `PermanentMailException`. Before this change it returned `AuthRequiredException`. A caller that stops on `AuthRequiredException` would then keep retrying with a bad secret. `SesErrorMappingTest` pins only the 403 case. The change rests on one doc page and was never seen live.
**Fix:** Either keep the name in `AUTH_TYPES` as the earlier precaution (one string, no cost), or add a test row `typed(400, "SignatureDoesNotMatch")` that pins the intended permanent result. State "for HTTP 401 and 403" in the comment and docs instead of "nothing changes".

---

_Reviewed: 2026-12-04_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
