---
phase: 10-ses-transport
verified: 2026-12-02T09:00:00Z
status: passed
score: 5/5 must-haves verified
covered_files:
  - ".planning/phases/10-ses-transport/10-01-PLAN.md"
  - ".planning/phases/10-ses-transport/10-01-SUMMARY.md"
  - ".planning/phases/10-ses-transport/10-02-PLAN.md"
  - ".planning/phases/10-ses-transport/10-02-SUMMARY.md"
  - ".planning/phases/10-ses-transport/10-03-PLAN.md"
  - ".planning/phases/10-ses-transport/10-03-SUMMARY.md"
  - ".planning/phases/10-ses-transport/10-04-PLAN.md"
  - ".planning/phases/10-ses-transport/10-04-SUMMARY.md"
  - "docs/architecture.md"
  - "morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java"
  - "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
  - "morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java"
  - "morimail/src/main/java/de/morisoft/morimail/ses/SigV4.java"
  - "morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java"
  - "morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java"
  - "morimail/src/test/java/de/morisoft/morimail/TransportRegistryTest.java"
  - "morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java"
  - "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java"
  - "morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java"
  - "morimail/src/test/java/de/morisoft/morimail/ses/SesValidateTest.java"
  - "morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java"
covered_digest: "v4:sha256:bf8dede75346eed55a89e74d2bced3dc4ab4f484de52ffbecfa8af741997f74a"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: passed
  previous_score: 5/5
  gaps_closed: []
  gaps_remaining: []
  regressions: []
---

# Phase 10: SES Transport Verification Report

**Phase Goal:** A Java developer can build an account with transport `ses` and send one templated mail through it, with HTML and text, attachments and inline images. The request is signed with AWS Signature V4 on the JDK, and a failure comes back as transient, permanent or auth-required. All of it is proven offline.
**Verified:** 2026-12-02
**Status:** passed
**Re-verification:** Yes. The earlier report went stale because phases 11 and 12 changed two covered files (`SesTransport.java` and `docs/architecture.md`) and SES-07 was reworded. Every truth was re-checked against the current code, not carried over.

The phase goal is met. This pass found no gaps and no regression. The five human items of the earlier report are all closed by the owner's `10-UAT.md` (status complete, 5/5 pass, live run on 2026-12-01), so nothing needs a human now.

## What changed since the last report, and what I checked

| Change | Commit | Check | Result |
|--------|--------|-------|--------|
| `SesTransport.java`: two comments and the Javadoc of `failure` now cite owner decision A3 and the live run | 807adf9 | `git show 807adf9 -- morimail/src/main` shows comments only, no code line changed. Read `failure()` (lines 402-430) against the current SES-07 text. | Code matches SES-07 (details under truth 4). |
| `REQUIREMENTS.md` SES-07 reworded: a 401 or 403 with no known error type is auth-required; `MessageRejected` and any other 4xx are permanent | 807adf9 | Compared word by word with the code and the tests. | Matches. |
| `docs/architecture.md`: SES section and AWS differences settled in phase 12 | 9eb594d, 6d1d9be, fb7b362, d4b5e3d | Read lines 46-70 and 97-114 against the code. | Every claim I checked holds (see Documentation below). |
| Source since the last SES change | `git diff e6d995d HEAD --stat -- morimail/src` | 5 insertions and 4 deletions in `SesTransport.java`, nothing else in main or test. | No other drift. |

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | The signer reproduces AWS test-suite signatures on the JDK only. A session token is sent and signed, and a blank one adds no header. The signed `host` equals the `Host` header the JDK sent. | VERIFIED | `SigV4.java` (112 lines) is unchanged since the phase. `SigV4Test` ran again: 8 tests, 0 failures. `SesRequestTest` ran again (28 tests, 0 failures); it re-signs with the `Host` header WireMock received on a random port and compares it with the sent Authorization. The earlier independent Python recomputation of both SES-shaped vectors stays valid because the signer and its test constants have not changed. The live run of 2026-12-01 added real evidence: SES accepted the signature for plain, umlaut, PDF and inline sends (10-UAT test 1), and rejected a wrong secret as `InvalidSignatureException`. |
| 2 | An account with transport `ses` builds with `region`, `accessKeyId`, `secretAccessKey` and optional `sessionToken`, with no `TokenProvider`. `ses` resolves from the built-in list. A missing key, unknown key, malformed region and non-null auth each fail naming the key and never the value. | VERIFIED | `SesAccountTest` 38 tests and `TransportRegistryTest` 16 tests, 0 failures. `BuiltInTransports.java` is unchanged since the phase (6 lines added against the base commit 2fa5523). |
| 3 | Through `Mailer` to WireMock, a mail within the limits goes out as one SES v2 `SendEmail` POST with display name (RFC 2047), To, Cc, Bcc, Reply-To, a UTF-8 subject, HTML and text alternatives, BASE64 `ATTACHMENT` parts and `INLINE` parts with bare content IDs. A mail outside the limits is rejected by `validate` before any request. | VERIFIED | `SesRequestTest` 28 and `SesValidateTest` 31 tests, 0 failures, rerun now. The request-building and validate code was not touched since the phase. The owner's live run accepted the plain, umlaut, PDF and inline mails and a 29,980,000-byte attachment, and showed the umlaut and inline mails correctly in real mail clients (10-UAT tests 1 and 2). |
| 4 | One stub per error-table row proves the mapping, with the error type first (header, `__type`, `code`) and the status class as fallback. Transient comes with `retryAfter`. A body holding an address, ARN and canonical request leaves none of them in the message. | VERIFIED | `SesErrorMappingTest` 48 tests, 0 failures, rerun now. `SesTransport.failure` checks the type sets first (`TRANSIENT_TYPES`, `AUTH_TYPES`, `SENDER_TYPES`, `PERMANENT_TYPES`) and only then the status: 429, 408 and 5xx transient with `retryAfter`, 401 and 403 auth-required, anything else permanent. This matches the current SES-07 text on every point: transient for throttling, 5xx and network failures; auth-required for bad or expired credentials, signature errors, sending paused and account suspended (all in `AUTH_TYPES`); `AccessDeniedException` sender-rejected; unknown 401 or 403 auth-required; `MessageRejected` and other 4xx permanent. The test `statusRows` pins 401 and 403 to auth-required and 400, 404 and 413 to permanent. The message is built from the status, the cleaned type and the request id only, so no free text reaches it. |
| 5 | The provider and transport Javadoc state thread safety. The core, `graph` and `entra` are unchanged except the built-in list line and the import-rule test. `ImportRulesTest` keeps `ses` apart and was seen red. `./mvnw verify` is green offline. `LiveSesTest` is skipped by default and covers the four cases. | VERIFIED | `git diff 2fa5523 HEAD --stat -- morimail/src/main` lists only `BuiltInTransports.java` (6 lines) and the three `ses` files, so the core, `graph` and `entra` are untouched through phases 11 and 12. `ImportRulesTest` passes. The orchestrator's `./mvnw -B -ntp -o verify` was BUILD SUCCESS (529 + 71 + 209 tests, 0 failures, 0 skipped). I ran the seven SES-related test classes myself offline: 170 tests, 0 failures, BUILD SUCCESS. `LiveSesTest` is unchanged and was run by the owner with `-Plive` (7 tests, 0 failures). CI on Temurin 17 was green on 2026-12-01 (run 46590870012, `verify`, `release verify` and the offline verify; 10-UAT test 5). |

**Score:** 5/5 truths verified, 0 behavior-unverified. The one behavior-dependent invariant, safe concurrent use, is exercised by `eightThreadsSendThroughOneMailer` (part of the green `SesRequestTest` run).

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `morimail/.../ses/SigV4.java` | JDK-only SigV4 signer | VERIFIED | Exists, substantive, called from `SesTransport.send`. |
| `morimail/.../ses/SesTransport.java` | Body, validate, send, error mapping | VERIFIED | Exists, substantive, no debt markers, built by the provider. |
| `morimail/.../ses/SesTransportProvider.java` | Public provider, option checks | VERIFIED | Wired from `BuiltInTransports`. |
| `morimail/.../BuiltInTransports.java` | `ses` in the built-in list | VERIFIED | Only list line and import changed. |
| `ImportRulesTest.java` | `ses` kept apart | VERIFIED | Passes; seen red in the first verification. |
| `LiveSesTest.java` | Owner's live test | VERIFIED | Run live by the owner, 7 tests green. |
| `docs/architecture.md` | Defaults and differences | VERIFIED | Matches the code (below). |

### Key Link Verification

| From | To | Via | Status |
|------|----|-----|--------|
| `BuiltInTransports.providers()` | `SesTransportProvider` | `List.of(...)`, `TransportRegistryTest` | WIRED |
| `SesTransportProvider.create` | `SesTransport` constructor | direct call with checked options | WIRED |
| `SesTransport.send` | `SigV4.sign` | the same byte array is hashed and sent | WIRED |
| `SesTransport.send` | `failure(response)` | any status outside 200-299 (line 387) | WIRED |
| `Mailer` | `SesTransport.validate` | `SesValidateTest.mailerRejectsBeforeAnyRequest` | WIRED |

### Data-Flow Trace (Level 4)

| Artifact | Data | Source | Real Data | Status |
|----------|------|--------|-----------|--------|
| `SesTransport.requestBody` | attachment bytes, HTML, text, subject, addresses | `MailMessage` and the attachment files; the tests decode the posted JSON back | Yes | FLOWING |
| `SesTransport.failure` | status, type, request id | the `HttpResponse` | Yes, and seen with real SES answers on 2026-12-01 | FLOWING |

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| SES tests offline | `./mvnw -B -ntp -o test -pl morimail -Dtest='SigV4Test,SesAccountTest,SesRequestTest,SesValidateTest,SesErrorMappingTest,ImportRulesTest,TransportRegistryTest'` | 170 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS | PASS |
| Full offline build | `./mvnw -B -ntp -o verify` (run by the orchestrator) | BUILD SUCCESS, 529 + 71 + 209 tests, 0 failures | PASS |
| Last SES source change is comments only | `git show 807adf9 -- morimail/src/main` | Only comment and Javadoc lines differ | PASS |
| Core, `graph`, `entra` untouched | `git diff 2fa5523 HEAD --stat -- morimail/src/main` | Only `BuiltInTransports.java` and the `ses` files | PASS |

### Probe Execution

The phase declares no probes. Skipped.

### Requirements Coverage

All 12 IDs in the phase's plan frontmatter (plans 10-01 to 10-04) appear in REQUIREMENTS.md, are marked `[x]` and Complete in the traceability table, and no further ID is mapped to Phase 10. No orphans.

| Requirement | Description | Status | Evidence |
|-------------|-------------|--------|----------|
| SIGV-01 | SigV4 on JDK crypto, reproduces AWS vectors | SATISFIED | `SigV4Test`; live acceptance by SES |
| SIGV-02 | Session token sent and signed, blank adds no header | SATISFIED | `SigV4Test` and `SesRequestTest` token cases |
| SIGV-03 | Signed host equals the host the JDK sends | SATISFIED | `SesRequestTest` on a random WireMock port |
| SES-01 | Account with `ses`, four options, no `TokenProvider`, built-in resolve | SATISFIED | `SesAccountTest`, `TransportRegistryTest` |
| SES-02 | Bad options fail naming the key, not the value | SATISFIED | `SesAccountTest` |
| SES-03 | One `SendEmail` call with display name (RFC 2047), To, Cc, Bcc, Reply-To, UTF-8 subject | SATISFIED | `SesRequestTest`; live umlaut send |
| SES-04 | HTML and text both sent | SATISFIED | `SesRequestTest` |
| SES-05 | BASE64 `ATTACHMENT` and `INLINE` parts with bare content ID | SATISFIED | `SesRequestTest`; live PDF and inline sends |
| SES-06 | `validate` limits, messages name the file and limit, never an address | SATISFIED | `SesValidateTest` |
| SES-07 | Error mapping in the current wording, including the A3 rule for 401 and 403 | SATISFIED | `SesTransport.failure` and `SesErrorMappingTest`; the code matches the reworded text, so no deviation remains |
| SES-08 | Failure messages carry only status, cleaned type and request id | SATISFIED | `SesErrorMappingTest` hygiene tests |
| SES-09 | Thread safety stated in Javadoc, other packages unchanged, offline verify green | SATISFIED | Javadoc, `git diff`, the green build |

### Documentation (`docs/architecture.md` after phase 12)

I read the SES section and the AWS differences against the code. The claims that I checked hold: the type order and the "first non-blank source, no fall-through when invalid" rule (`errorType` and the `failure` Javadoc), the status rules and A3 (`failure`), A2 (request id read only from `x-amzn-RequestId`), A4 (45-byte words, `MAX_WORD_BYTES`), A7 (default port stripped before signing), A8 (region pattern and `baseUrl` rule), HTTP/1.1 with no redirects, and "sends once and never retries". The live-confirmed list (`InvalidSignatureException`, `UnrecognizedClientException`, `MessageRejected`, `x-amzn-RequestId`) has a source for each item: 10-UAT tests 1 and 3, and the Phase 11 UAT for the unknown key id (spec.md line 487 and 11-LIVE-FINDINGS.md). I did not re-run any live check.

### Anti-Patterns Found

No `TODO`, `FIXME`, `XXX` or `TBD` marker in the `ses` package or `BuiltInTransports.java`. No stubs.

| File | Pattern | Severity | Impact |
|------|---------|----------|--------|
| `ImportRulesTest.java` comment stripping (review IN-02, deferred by the owner) | `//` and `/*` inside string literals could hide a mention on that line | Info | No violation is hidden today. |
| `SesTransport.PERMANENT_TYPES` (review IN-03, kept by design) | Repeats the status-class fallback for 4xx | Info | Gives one stub per table row, as SES-07 asks. |
| `SesTransport` comment on the type sets | Says `IncompleteSignature` was not seen live, and lists it next to the names not on the AWS pages, in a sentence that is a little hard to read | Info | Wording only; the sets are right. |

### Human Verification Required

None. The five items of the earlier report (live send, client rendering, live error names, owner decision A3, Java 17 CI) are recorded as pass in `/home/coder/morimail/.planning/phases/10-ses-transport/10-UAT.md` (status complete, 5 passed, 0 issues). The A3 follow-up that UAT asked for, aligning the SES-07 and ROADMAP wording with the code, is done in 807adf9 and I confirmed it against the code.

### Gaps Summary

No gaps. All five roadmap criteria and all twelve requirement IDs hold against the current code, and the seven SES-related test classes pass again offline. The code, the reworded SES-07 and the architecture page agree. Phase 10 is ready.

---

_Verified: 2026-12-02_
_Verifier: Claude (gsd-verifier)_
