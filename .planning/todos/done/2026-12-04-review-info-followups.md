---
created: 2026-12-04T10:30:00Z
title: Review follow-ups from the v0.3.0 close (SignatureDoesNotMatch wording, WireMock comment)
area: ses
severity: minor
files:
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:88-89
  - docs/architecture.md:103
  - docs/spec.md:536
  - morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java
  - pom.xml:85-86
---

## Problem

The re-verification reviews of phases 11 and 12 at the v0.3.0 close (2026-12-04) raised two items, deferred so the fresh verifications would not go stale again. Records: `milestones/v0.3.0-phases/11-*/11-REVIEW-DISPOSITION.md` (IN-01, IN-02) and `milestones/v0.3.0-phases/12-ses-docs/12-REVIEW-DISPOSITION.md` (WR-01, IN-01).

1. `SignatureDoesNotMatch` was dropped from `AUTH_TYPES` in `SesTransport` (commit ecd6ede). The code comment, `docs/architecture.md` and spec 10.5 say this changes nothing for callers. That holds only for HTTP 401 and 403, where the status rule in `failure()` gives auth-required. If SES ever answered it with 400, the result would now be permanent (one mail fails) where it used to be auth-required (the run stops). The cited IAM SigV4 page gives 403; a 400 was never observed. `SesErrorMappingTest` covers only the 403 case.
2. The parent `pom.xml` comment near line 86 says WireMock is for "library tests", but `morimail`, `morimail-html` and `morimail-sample-serial` all declare it.

## Solution

1. Pick one (owner preference, both one-liners): restore `SignatureDoesNotMatch` in `AUTH_TYPES` (safest, matches the old behaviour for any status), or keep it out, narrow the wording in the three places to "for HTTP 401 and 403" and add a 400 row to `SesErrorMappingTest`. Recommendation: restore it by name; it costs one set entry and removes the conditional claim.
2. Reword the comment to "the tests of all three modules".

Ship with 0.4.0. `mvn verify` green, then the usual review.
