---
phase: 10-ses-transport
verified: 2026-12-02T11:00:00Z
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
covered_digest: "v4:sha256:028ac605c4535613fbf73627c0d6c0ab8e91afcdbf3dfe45001ed15dc4b65280"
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
**Re-verification:** Yes. The earlier report (written 2026-12-02 06:25) went stale because review fixes WR-01 (787c7aa), WR-03 (87e6f5f) and the info fixes (96faec6, 0b8ac52, 8680f93, 44e39cf) changed `SesTransportProvider.java`, `SesAccountTest.java`, `ImportRulesTest.java`, `LiveSesTest.java`, `docs/spec.md` and `docs/architecture.md`. This pass re-read the code instead of relying on the earlier report or on any SUMMARY.

No gap, no regression. The five live items were closed by the owner in `10-UAT.md` (complete, 5 of 5 pass). The changes since then are offline input checks, covered by tests I ran.

## What changed since the previous report, and what I checked

Command: `git diff 853acbd HEAD -- morimail docs` (7 files, 54 insertions, 14 deletions; `morimail-sample-serial` and `morimail-html` untouched).

| Change | Check | Result |
|--------|-------|--------|
| `SesTransportProvider.secureOrLoopback` (lines 172-185): host not null, port not 0 and not above 65535, no query, fragment or user info, path matches `[A-Za-z0-9._~/-]*`, and path does not match `//\|(^\|/)\.{1,2}(/\|$)` | Read the code. `URI.getRawPath()` is never null for a URI with a host. `...` and `a.b` segments are accepted (a literal name), `//`, `/./`, `/../`, a trailing `/..` or `/.` are refused. A trailing single `/` is stripped later by `endpointOf`. All refusals throw the one fixed message `option baseUrl must be an absolute https URL (http only for localhost)`, which never echoes the value (SES-02). | Sound. |
| `SesAccountTest` (52 tests, was 42) | Read the new rows: `baseUrlPortMustBeInRange` (99999, 65536, 0), `baseUrlAcceptsHttpsAndLoopback` (includes the accepted edge 65535 and `:443/prefix`), `baseUrlPathMustBePlain` (`%20`, `%2F`, `+`, `:`, `ä`, `/a/../b`, `/./a`, `/a//b`, `/a/..`). Ran them: all pass. | Tests exercise both sides of each boundary. |
| `docs/spec.md` line 441, `docs/architecture.md` A8 line 56, provider Javadoc | The three texts carry the same rule words ("a port from 1 to 65535 if one is given, only ASCII letters, digits and `-._~/` in the path (no empty and no `.` or `..` segments), no query, fragment or user info") and match the code. | Consistent. |
| `ImportRulesTest` Javadoc (IN-01, IN-02) | Diff is Javadoc only. The test itself passes. | Comment only. |
| `LiveSesTest` | Diff: one Javadoc phrase, plus `assertThat(e).isInstanceOf(PermanentMailException.class)` in the unverified-sender probe. The owner's live run of 2026-12-01 printed `PermanentMailException ... HTTP 400, code MessageRejected` for this probe, so the assertion matches the observed live result. It was not run live since. | Info only (see Human Verification). |
| `SesTransport.java` since 853acbd | Comment lines only (3a266c4). I read the whole file at HEAD: the code of `validate`, `requestBody`, `fromEmailAddress`, `send` and `failure` is what the earlier report described. | No behavior change. |

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | The signer reproduces AWS test-suite signatures on the JDK only. A session token is sent and signed, a blank one adds no header. The signed `host` equals the `Host` header the JDK sent. | VERIFIED | `SigV4.java` read in full: JDK `Mac`, `MessageDigest`, `HexFormat` only; canonical headers `content-type`, `host`, `x-amz-date`, `x-amz-security-token` in that order; token header only when non-blank. `SigV4Test` (8 tests, cases get-vanilla, post-x-www-form-urlencoded, post-sts-header-before and the SES-shaped vectors) and `SesRequestTest` (28 tests, host recomputed from the received `Host` header on a random WireMock port) pass in this run. `SesTransport.send` hashes and sends the same `byte[]`. `endpointOf`/`hostOf` drop a default port so signed and sent host agree. Live: SES accepted the signature in 10-UAT test 1. |
| 2 | An account with transport `ses` builds from `region`, `accessKeyId`, `secretAccessKey`, optional `sessionToken`, with no `TokenProvider`. `ses` resolves from the built-in list. Missing key, unknown key, malformed region and non-null auth each fail naming the key, never the value. | VERIFIED | `SesTransportProvider.create` (read in full): switch over keys, `default` throws "unknown option '<key>'", required keys checked after the loop, `auth != null` refused, messages built from fixed text and the key only. `BuiltInTransports.providers()` returns `List.of(new GraphTransportProvider(), new SesTransportProvider())`. `SesAccountTest` 52 and `TransportRegistryTest` 16 pass. |
| 3 | Through `Mailer` to WireMock, a mail within the limits is one SES v2 `SendEmail` POST with display name (RFC 2047), To, Cc, Bcc, Reply-To, UTF-8 subject, HTML and text alternatives, BASE64 `ATTACHMENT` parts and `INLINE` parts with bare content IDs. A mail outside the limits is rejected by `validate` before any request. | VERIFIED | `SesTransport.requestBody` builds `FromEmailAddress`, `Destination`, `ReplyToAddresses`, `Content.Simple` with `Subject`, `Body.Html`, `Body.Text`, and `Attachments` with `ContentDisposition` ATTACHMENT or INLINE, `ContentId` bare, `ContentTransferEncoding` BASE64, `RawContent` from the file bytes (Jackson writes a `byte[]` as base64). `validate` checks recipient count, ASCII local parts, file name, extension (90-entry blocklist), content type and content ID length, and the size estimate. `SesRequestTest` 28 and `SesValidateTest` 31 pass, including `mailerRejectsBeforeAnyRequest`. Live: plain, umlaut, PDF, inline and a 29,980,000-byte send were accepted. |
| 4 | One stub per error-table row proves the mapping: error type first (`x-amzn-ErrorType`, `__type`, `code`), status class as fallback. Transient comes with `retryAfter`. Address, ARN and canonical request in a stub body leave no trace in the message. | VERIFIED | `SesTransport.failure` and `errorType` read in full. The message is built only from status, a type that matched `[A-Za-z][A-Za-z0-9]{0,63}` and a request id that matched `[A-Za-z0-9-]{1,64}`; the body free text is never read. Known types map to Transient, Auth, SenderRejected, Permanent; with no known type: 429, 408, 5xx transient, 401 and 403 auth-required (owner decision A3, now in SES-07 and ROADMAP), others permanent. `SesErrorMappingTest` 48 tests pass. Live: wrong secret gave `AuthRequiredException` (`InvalidSignatureException`), unverified sender gave `PermanentMailException` (`MessageRejected`). |
| 5 | Provider and transport Javadoc state thread safety. Core, `graph`, `entra` unchanged except the built-in list line and the import-rule test. `ImportRulesTest` keeps `ses` apart. `./mvnw verify` green offline. `LiveSesTest` is skipped by default and covers the four cases. | VERIFIED | Provider Javadoc: "This class is stateless and thread-safe." Transport Javadoc: "safe for concurrent use by several threads", no log record, no `toString`. `git diff` of `morimail/src/main` outside `ses/` shows only `BuiltInTransports.java`. `ImportRulesTest` passes. `LiveSesTest` has `@Tag("live")`, skips through an assumption when no variable is set, and has the plain, umlaut, PDF and inline cases plus the wrong-secret, unverified-sender and size probes. The orchestrator's `./mvnw -o -B -ntp verify` on HEAD: BUILD SUCCESS, 823 tests (543 + 71 + 209), 0 failures, 0 skipped. |

**Score:** 5/5 truths verified, 0 behavior-unverified. The concurrency invariant is exercised by `eightThreadsSendThroughOneMailer` in the SES tests.

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `morimail/.../ses/SigV4.java` | JDK-only signer | VERIFIED | 112 lines, called from `SesTransport.send`. |
| `morimail/.../ses/SesTransport.java` | Body, validate, send, error mapping | VERIFIED | 476 lines, substantive, wired from the provider. |
| `morimail/.../ses/SesTransportProvider.java` | Public provider with option checks | VERIFIED | 186 lines; `baseUrl` rules as in spec and architecture. |
| `morimail/.../BuiltInTransports.java` | `ses` in the built-in list | VERIFIED | Line 24. |
| `ImportRulesTest.java` | `ses` kept apart | VERIFIED | Passes. |
| `LiveSesTest.java` | Owner's live test, skipped by default | VERIFIED | Run live by the owner on 2026-12-01 (7 tests green). |
| `docs/architecture.md`, `docs/spec.md` | Option rules and differences | VERIFIED | Match the code. |

### Key Link Verification

| From | To | Via | Status |
|------|----|-----|--------|
| `BuiltInTransports.providers()` | `SesTransportProvider` | `List.of(...)`; `TransportRegistryTest` | WIRED |
| `SesTransportProvider.create` | `checkedBaseUrl` then `secureOrLoopback` | `case "baseUrl"`; failure throws before `new SesTransport` | WIRED |
| `SesTransportProvider.create` | `SesTransport` constructor | direct call with checked options | WIRED |
| `SesTransport.send` | `SigV4.sign` | same `byte[]` hashed and posted | WIRED |
| `SesTransport.send` | `failure(response)` | any status outside 200-299 | WIRED |
| `Mailer` | `SesTransport.validate` | `SesValidateTest.mailerRejectsBeforeAnyRequest` | WIRED |

### Data-Flow Trace (Level 4)

| Artifact | Data | Source | Real Data | Status |
|----------|------|--------|-----------|--------|
| `SesTransport.requestBody` | attachment bytes, bodies, subject, addresses | `MailMessage` and `Files.readAllBytes`; tests decode the posted JSON back | Yes | FLOWING |
| `SesTransport.failure` | status, type, request id | the `HttpResponse`; seen with real SES answers on 2026-12-01 | Yes | FLOWING |

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| SES-related tests offline | `./mvnw -B -ntp -o test -pl morimail -Dtest='SigV4Test,SesAccountTest,SesRequestTest,SesValidateTest,SesErrorMappingTest,ImportRulesTest,TransportRegistryTest'` | 184 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS (SigV4Test 8, SesValidateTest 31, SesErrorMappingTest 48, SesAccountTest 52, SesRequestTest 28, ImportRulesTest 1, TransportRegistryTest 16) | PASS |
| Full offline build | `./mvnw -o -B -ntp verify` (run by the orchestrator on HEAD; I did not repeat it) | BUILD SUCCESS, 823 tests, 0 failures, 0 skipped | PASS (reported) |

### Probe Execution

The phase declares no probes. Skipped.

### Requirements Coverage

The plan frontmatter declares: 10-01: SIGV-01, SIGV-02, SIGV-03, SES-01, SES-02, SES-09; 10-02: SES-03, SES-04, SES-05, SES-06; 10-03: SES-07, SES-08; 10-04: SES-09. That is all 12 IDs of the task. All are in REQUIREMENTS.md, marked `[x]`, and mapped to Phase 10 as Complete there. No further ID is mapped to Phase 10, so there are no orphans.

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| SIGV-01 | 10-01 | SigV4 on JDK crypto, reproduces AWS vectors | SATISFIED | `SigV4.java`, `SigV4Test`; live acceptance by SES |
| SIGV-02 | 10-01 | Session token sent and signed, blank adds no header | SATISFIED | `SigV4.sign` (`token` flag), `SigV4Test`, `SesRequestTest` |
| SIGV-03 | 10-01 | Signed host equals the host the JDK sends | SATISFIED | `endpointOf`, `hostOf`, `SesRequestTest` on a random port |
| SES-01 | 10-01 | Account with `ses`, four options, no `TokenProvider`, built-in resolve | SATISFIED | `SesTransportProvider`, `BuiltInTransports`, `SesAccountTest`, `TransportRegistryTest` |
| SES-02 | 10-01 | Bad options fail naming the key, not the value | SATISFIED | fixed messages in `create`; `SesAccountTest` incl. the `baseUrl` rows |
| SES-03 | 10-02 | One `SendEmail` call, display name (RFC 2047), To, Cc, Bcc, Reply-To, UTF-8 subject | SATISFIED | `requestBody`, `fromEmailAddress`, `SesRequestTest`; live umlaut send |
| SES-04 | 10-02 | HTML and text both sent | SATISFIED | `Body.Html` and `Body.Text` in `requestBody`; `SesRequestTest` |
| SES-05 | 10-02 | BASE64 `ATTACHMENT` and `INLINE` parts, bare content ID | SATISFIED | `requestBody`; `SesRequestTest`; live PDF and inline sends |
| SES-06 | 10-02 | `validate` limits; messages name file and limit, no address | SATISFIED | `validate`; `SesValidateTest` |
| SES-07 | 10-03 | Error mapping, including 401/403 rule | SATISFIED | `failure`; `SesErrorMappingTest`; live wrong-secret and unverified-sender results |
| SES-08 | 10-03 | Failure messages carry only status, cleaned type, request id | SATISFIED | `failure` builds the message from the three cleaned values; hygiene tests in `SesErrorMappingTest` |
| SES-09 | 10-01, 10-04 | Thread safety stated, other packages unchanged, offline verify green | SATISFIED | Javadoc, `git diff`, `ImportRulesTest`, green build |

### Anti-Patterns Found

| File | Line | Pattern | Severity | Impact |
|------|------|---------|----------|--------|
| (all files of this phase) | - | grep for TBD, FIXME, XXX, TODO, HACK: no match | - | none |

No stubs, no empty implementations and no placeholder returns in the SES main files.

### Human Verification Required

None blocking. The live checks (SigV4 acceptance, mail client display, error type names, owner decision A3, CI on Temurin 17) were done by the owner and are recorded as 5 of 5 pass in `10-UAT.md`.

Info, not a gate: the one-line assertion added to `LiveSesTest.unverifiedSenderProbe` (the refusal must be a `PermanentMailException`) has not been run live since it was added. It agrees with what the owner's live run printed (HTTP 400, `MessageRejected`, `PermanentMailException`). If the owner reruns `./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest` for another reason, the probe will show it. Claude does not run it (never send real mail).

### Gaps Summary

No gaps. Every ROADMAP success criterion is backed by code I read at HEAD and by tests I ran offline. The `baseUrl` restrictions added by review (port 1 to 65535, path of `[A-Za-z0-9._~/-]` with no empty, `.` or `..` segment) are implemented as the spec, architecture page and Javadoc describe, and both sides of each boundary are pinned by tests.

---

_Verified: 2026-12-02_
_Verifier: Claude (gsd-verifier)_
