---
phase: 10-ses-transport
verified: 2026-12-04T09:00:00Z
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
  - "docs/spec.md"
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
covered_digest: "v4:sha256:5d19bfed5086dea9d23c01faa20856302b09feced5ff91e5ae939bf60e8477f7"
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
**Verified:** 2026-12-04
**Status:** passed
**Re-verification:** Yes. The earlier report (2026-12-02, commit 0da6761) went stale because covered files changed afterwards. This pass re-read the code at HEAD 178007c and re-ran the SES tests. It does not rely on any SUMMARY.

No gap and no regression. The five owner items stay settled as recorded in `10-UAT.md` (status complete, 5 of 5 pass, none reopened).

## What changed since the previous report, and what I checked

Command: `git diff 0da6761 HEAD -- morimail/src/main` shows two main files touched, both in `ses/`: `SesTransport.java` and `SesTransportProvider.java`. No other main file (core, `graph`, `entra`, `BuiltInTransports.java`) changed.

| Change | Check | Result |
|--------|-------|--------|
| ecd6ede (2026-12-02): `SignatureDoesNotMatch` dropped from `AUTH_TYPES` in `SesTransport` | This is the only non-comment code change since the last report. I read `failure()` at HEAD. With no known type, 401 and 403 give `AuthRequiredException`, so a 403 `SignatureDoesNotMatch` is still auth-required with the same message. The test removed the row from the typed table and added a status-rule row, `typed(403, "SignatureDoesNotMatch")`, which asserts `AuthRequiredException` and `message(403, "SignatureDoesNotMatch")`. `SesErrorMappingTest` ran green (47 tests, was 48 minus the dropped row). `InvalidSignatureException`, the type the owner saw live, is still in the set. | Sound. The category claimed by criterion 4 holds for the AWS-documented status (403). |
| 024645f (2026-12-02): `SesTransportProvider` Javadoc and `docs/spec.md` reword the `baseUrl` segment rule | Javadoc only. The wording now reads "no `//` and no `.` or `..` segment; one trailing slash is dropped", which matches the `secureOrLoopback` regex I read in the previous pass and the `baseUrlPathMustBePlain` rows. | Comment only. |
| 1f588b6, 4f523fd, 7e3cfdd (2026-12-04, quick task 261204-abq): planning IDs replaced by plain wording | `git show 1f588b6` for the SES files: comment and Javadoc lines in `SesTransport.java` (the `failure` Javadoc and the error-table comment) and `SigV4Test.java` Javadoc, plus `SesErrorMappingTest` already counted above. `git diff 0da6761 HEAD` on `SesTransport.java` with comment lines filtered out leaves only the ecd6ede `AUTH_TYPES` lines. The `morimail-html` and sample commits touch comments and one `pom.xml` line outside this phase. | Comments only, no behavior change. |
| Docs commits (`docs/architecture.md`, `docs/spec.md`, `docs/ses-setup.md`) | `docs/ses-setup.md` is not a phase 10 deliverable and is not in the covered list. The architecture and spec edits are wording (planning IDs, the signature name, the `baseUrl` rule). | No contradiction with the code found. |

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | The signer reproduces AWS test-suite signatures on the JDK only. A session token is sent and signed, a blank one adds no header. The signed `host` equals the `Host` header the JDK sent. | VERIFIED | `SigV4.java` is unchanged since the last report (not in the diff). `SigV4Test` (8 tests; get-vanilla, post-x-www-form-urlencoded, post-sts-header-before and SES-shaped vectors) and `SesRequestTest` (28 tests, host compared with the received `Host` header on a random WireMock port) pass in this run. Live: SES accepted the signature (10-UAT test 1). |
| 2 | An account with transport `ses` builds from `region`, `accessKeyId`, `secretAccessKey`, optional `sessionToken`, no `TokenProvider`. `ses` resolves from the built-in list. Missing key, unknown key, malformed region and non-null auth each fail naming the key, never the value. | VERIFIED | `BuiltInTransports.java` unchanged, `SesAccountTest` (52) and `TransportRegistryTest` (16) pass. The provider diff since the last report is Javadoc only. |
| 3 | Through `Mailer` to WireMock a mail within the limits is one SES v2 `SendEmail` POST (display name RFC 2047, To, Cc, Bcc, Reply-To, UTF-8 subject, HTML and text, BASE64 `ATTACHMENT` and `INLINE` parts with bare content IDs). A mail outside the limits is rejected by `validate` before any request. | VERIFIED | `requestBody` and `validate` are unchanged in code since the last report. `SesRequestTest` (28) and `SesValidateTest` (31) pass, including `mailerRejectsBeforeAnyRequest`. Live: plain, umlaut, PDF, inline and a 29,980,000-byte send accepted. |
| 4 | One stub per error-table row proves the mapping. Error type first (`x-amzn-ErrorType`, `__type`, `code`), status class as fallback. Throttling, 5xx and network failures are transient with `retryAfter`; bad credentials, signature errors, paused and suspended are auth-required; unknown 401 and 403 are auth-required (owner decision A3, 2026-12-01); `AccessDeniedException` is sender-rejected; `MessageRejected` and other 4xx are permanent. Messages carry only status, cleaned type and request id. | VERIFIED | `failure()` and `errorType()` read in full at HEAD (lines 395-476). The message is built from the status, a type that matched the identifier pattern and a request id that matched the id pattern; the body free text is never read. Type sets, then the status fallback (429, 408, 5xx transient; 401, 403 auth-required; else permanent), match the criterion. `SesErrorMappingTest` 47 tests pass. Live: wrong secret gave `AuthRequiredException` (HTTP 403, `InvalidSignatureException`); unverified sender gave `PermanentMailException` (HTTP 400, `MessageRejected`). One note, not a gap: `SignatureDoesNotMatch` now maps by status only, so it is auth-required at 401 or 403 (the documented 403) and permanent at another 4xx. The owner has never seen that name live, and the criterion is met for the documented status. |
| 5 | Provider and transport Javadoc state thread safety. Core, `graph` and `entra` unchanged except the built-in list line and the import-rule test. `ImportRulesTest` keeps `ses` apart. `./mvnw verify` is green offline. `LiveSesTest` is skipped by default and covers the four cases. | VERIFIED | Provider Javadoc "stateless and thread-safe" and transport Javadoc "safe for concurrent use" are still present. `git diff 0da6761 HEAD -- morimail/src/main` touches only the two `ses/` files. `ImportRulesTest` passes. `LiveSesTest` carries `@Tag("live")` and `-Plive` instructions (lines 32, 76); the live probes (plain, umlaut, PDF, inline, bad signature, unverified sender, size) are as recorded. Orchestrator-reported `./mvnw -B -ntp -o verify` on HEAD 178007c: 822 tests, 0 failures. I did not repeat the full build. |

**Score:** 5/5 truths verified, 0 behavior-unverified. The concurrency invariant is exercised by `eightThreadsSendThroughOneMailer` in the SES tests (unchanged).

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `morimail/.../ses/SigV4.java` | JDK-only signer | VERIFIED | Unchanged since last report; called from `SesTransport.send`. |
| `morimail/.../ses/SesTransport.java` | Body, validate, send, error mapping | VERIFIED | Substantive and wired from the provider; only `AUTH_TYPES` and comments changed. |
| `morimail/.../ses/SesTransportProvider.java` | Public provider with option checks | VERIFIED | Javadoc only changed. |
| `morimail/.../BuiltInTransports.java` | `ses` in the built-in list | VERIFIED | Unchanged. |
| `ImportRulesTest.java` | `ses` kept apart | VERIFIED | Passes. |
| `LiveSesTest.java` | Owner's live test, skipped by default | VERIFIED | Tagged `live`; run by the owner on 2026-12-01 (7 tests green). |
| `docs/architecture.md`, `docs/spec.md` | Option rules and differences | VERIFIED | Wording matches the code. |

### Key Link Verification

| From | To | Via | Status |
|------|----|-----|--------|
| `BuiltInTransports.providers()` | `SesTransportProvider` | `List.of(...)`; `TransportRegistryTest` | WIRED |
| `SesTransportProvider.create` | `secureOrLoopback` and `SesTransport` constructor | `case "baseUrl"`, then direct call | WIRED |
| `SesTransport.send` | `SigV4.sign` | same `byte[]` hashed and posted | WIRED |
| `SesTransport.send` | `failure(response)` | any status outside 200-299 | WIRED |
| `Mailer` | `SesTransport.validate` | `SesValidateTest.mailerRejectsBeforeAnyRequest` | WIRED |

### Data-Flow Trace (Level 4)

| Artifact | Data | Source | Real Data | Status |
|----------|------|--------|-----------|--------|
| `SesTransport.requestBody` | attachment bytes, bodies, subject, addresses | `MailMessage` and file bytes; tests decode the posted JSON back | Yes | FLOWING |
| `SesTransport.failure` | status, type, request id | the `HttpResponse`; real SES answers seen on 2026-12-01 | Yes | FLOWING |

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| SES tests offline | `./mvnw -B -ntp -o test -pl morimail -Dtest='SigV4Test,SesAccountTest,SesRequestTest,SesValidateTest,SesErrorMappingTest,ImportRulesTest,TransportRegistryTest'` | 183 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS (SigV4Test 8, SesValidateTest 31, SesErrorMappingTest 47, SesAccountTest 52, SesRequestTest 28, ImportRulesTest 1, TransportRegistryTest 16) | PASS |
| Full offline build | `./mvnw -B -ntp -o verify` (run by the orchestrator at HEAD 178007c; not repeated) | 822 tests, 0 failures | PASS (reported) |

### Probe Execution

The phase declares no probes. Skipped.

### Requirements Coverage

Plan frontmatter: 10-01: SIGV-01, SIGV-02, SIGV-03, SES-01, SES-02, SES-09; 10-02: SES-03, SES-04, SES-05, SES-06; 10-03: SES-07, SES-08; 10-04: SES-09. That is all 12 IDs of the ROADMAP phase line. Each is in REQUIREMENTS.md, marked `[x]` and mapped to Phase 10 as Complete. No further ID is mapped to Phase 10, so there are no orphans.

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| SIGV-01 | 10-01 | SigV4 on JDK crypto, reproduces AWS vectors | SATISFIED | `SigV4.java`, `SigV4Test`; live acceptance |
| SIGV-02 | 10-01 | Session token sent and signed, blank adds no header | SATISFIED | `SigV4Test`, `SesRequestTest` |
| SIGV-03 | 10-01 | Signed host equals host the JDK sends | SATISFIED | `SesRequestTest` on a random port |
| SES-01 | 10-01 | Account with `ses`, four options, no `TokenProvider`, built-in resolve | SATISFIED | `SesTransportProvider`, `BuiltInTransports`, `SesAccountTest`, `TransportRegistryTest` |
| SES-02 | 10-01 | Bad options fail naming the key, not the value | SATISFIED | `SesAccountTest` |
| SES-03 | 10-02 | One `SendEmail` call, display name, To, Cc, Bcc, Reply-To, UTF-8 subject | SATISFIED | `SesRequestTest`; live umlaut send |
| SES-04 | 10-02 | HTML and text both sent | SATISFIED | `SesRequestTest` |
| SES-05 | 10-02 | BASE64 `ATTACHMENT` and `INLINE` parts, bare content ID | SATISFIED | `SesRequestTest`; live PDF and inline sends |
| SES-06 | 10-02 | `validate` limits; messages name file and limit, no address | SATISFIED | `SesValidateTest` |
| SES-07 | 10-03 | Error mapping including the 401/403 rule | SATISFIED | `failure()`; `SesErrorMappingTest`; live wrong-secret and unverified-sender |
| SES-08 | 10-03 | Messages carry only status, cleaned type, request id | SATISFIED | `failure()`; hygiene tests in `SesErrorMappingTest` |
| SES-09 | 10-01, 10-04 | Thread safety stated, other packages unchanged, offline verify green | SATISFIED | Javadoc, `git diff`, `ImportRulesTest`, reported green build |

### Anti-Patterns Found

| File | Line | Pattern | Severity | Impact |
|------|------|---------|----------|--------|
| `ses/*.java` (main and test), `LiveSesTest.java` | - | grep for TBD, FIXME, XXX, TODO, HACK: no match | - | none |

No stubs, empty implementations or placeholder returns in the SES main files.

### Human Verification Required

None. The owner's five items are settled in `10-UAT.md` (5 of 5 pass) and are kept as settled. Info, not a gate: the `LiveSesTest.unverifiedSenderProbe` assertion for `PermanentMailException` and the `SignatureDoesNotMatch`-by-status path have not been run live since they were added. The first agrees with the owner's live output (HTTP 400, `MessageRejected`). Claude does not run live tests.

### Gaps Summary

No gaps. Every ROADMAP success criterion is backed by code I read at HEAD and by tests I ran offline. The only code change since the last verified state is the removal of one redundant name from the auth-required set, and the status rule still gives the same result for the documented 403. Everything else is comments, Javadoc and docs.

---

_Verified: 2026-12-04_
_Verifier: Claude (gsd-verifier)_
