---
phase: 10-ses-transport
verified: 2026-11-30T17:30:00Z
status: human_needed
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
covered_digest: "v4:sha256:8434743ac59765236aec4657258ab482fcd389c041c9d3e52bec46c37b4394ab"
behavior_unverified: 0
overrides_applied: 0
human_verification:
  - test: "Run LiveSesTest with -Plive (owner only) against a sandbox SES account: plain send, umlaut subject and display name, PDF attachment, inline image"
    expected: "SES accepts the SigV4 signature (HTTP 200, MessageId) for each case; the signature has only been proven against AWS's published vectors and WireMock, never against real SES"
    why_human: "Project rules forbid Claude from sending real mail or calling AWS. This is the phase STOP checkpoint."
  - test: "Open the live umlaut mail and the inline-image mail in real mail clients"
    expected: "The multi-word RFC 2047 sender name (joined by single spaces) and the UTF-8 subject display correctly; the inline image shows in the HTML body through its bare cid"
    why_human: "Client rendering of encoded-words and cid resolution cannot be observed offline (assumptions A4 and A5)."
  - test: "Read the error-type names from the owner's live run (wrong secret, unverified sender, size probe)"
    expected: "Confirms or corrects A1 (InvalidSignatureException and SignatureDoesNotMatch are not on the AWS CommonErrors page, listed as hypotheses) and A2 (request id arrives in x-amzn-RequestId)"
    why_human: "Real SES error names are only observable live. Phase 11 starts from this report."
  - test: "Owner decision A3: an unknown 401 or 403 (no known error type) maps to AuthRequiredException"
    expected: "Owner accepts this, or asks for permanent. SES-07 and ROADMAP criterion 4 say 'any other 4xx are permanent'; the code and docs/architecture.md deviate on purpose for 401 and 403 only (one if in SesTransport.failure)"
    why_human: "A recorded design deviation from requirement wording that needs the owner's decision."
  - test: "Push commits after b4086e9 and watch the Temurin 17 CI run"
    expected: "CI green on JDK 17 (signer HexFormat, HMAC and SHA-256, WireMock tests)"
    why_human: "Only JDK 21 is installed locally. CI on 17 was green on b4086e9 (plan 10-01) but the later commits have not been pushed or checked on 17."
---

# Phase 10: SES Transport Verification Report

**Phase Goal:** A Java developer can build an account with transport `ses` and send one templated mail through it, with HTML and text, attachments and inline images. The request is signed with AWS Signature V4 on the JDK, and a failure comes back as transient, permanent or auth-required. All of it is proven offline.
**Verified:** 2026-11-30
**Status:** human_needed
**Re-verification:** No, initial verification

The offline goal is met. Nothing here is a gap. The open items need the owner: the live run, client rendering, one owner decision and the Java 17 CI round-trip.

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | The signer reproduces AWS test-suite signatures on the JDK only. A session token is sent and signed, and a blank one adds no header. The signed `host` equals the `Host` header the JDK sent. | VERIFIED | `SigV4.java` uses `MessageDigest`, `Mac(HmacSHA256)` and `HexFormat` only. `SigV4Test` (8 tests) asserts get-vanilla `5fa00fa3...`, post-x-www-form-urlencoded and post-sts-header-before. I recomputed both SES-shaped vectors independently in Python (`975374ea...`, `82f0e719...`) and they match the test constants. `SesRequestTest.plainTextMailIsOneSignedSendEmailPost` re-signs with the `Host` header WireMock received (`localhost:<random port>`) and asserts equality with the sent Authorization. The token test and the blank-token test (null, empty and spaces) pass. `endpointDropsTheDefaultPortAndKeepsOthers` covers port normalisation. |
| 2 | An account with transport `ses` builds with `region`, `accessKeyId`, `secretAccessKey` and optional `sessionToken`, with no `TokenProvider`. `ses` resolves from the built-in list. A missing key, unknown key, malformed region and non-null auth each fail naming the key and never the value. | VERIFIED | `SesTransportProvider.create` has a switch over known keys; the messages are fixed texts with the key. `BuiltInTransports` returns `List.of(graph, ses)`. `TransportRegistryTest` asserts the list is exactly graph and ses, that the ServiceLoader ids do not include ses, and that `find("ses")` returns `SesTransportProvider`. `SesAccountTest` has 38 tests, including `assertRejectedWithoutAnyPart` for secret values, and the review-fix rows for baseUrl query, fragment and user info. |
| 3 | Through `Mailer` to WireMock, a mail within the limits goes out as one SES v2 `SendEmail` POST with display name (RFC 2047), To, Cc, Bcc, Reply-To, a UTF-8 subject, HTML and text alternatives, BASE64 `ATTACHMENT` parts (bytes above 0x7F intact) and `INLINE` parts with bare content IDs. A mail outside the limits is rejected by `validate` before any request. | VERIFIED | `SesTransport.requestBody` builds `Content.Simple` with `Html` and `Text` both sent, and `ContentTransferEncoding=BASE64` always. `SesRequestTest.fullMailArrivesAsTheDocumentedJson` checks the full JSON, and `attachmentBytesAboveSevenBitDecodeIntact` sends all 256 byte values and decodes them. The inline test checks `INLINE` with `ContentId` `logo` and `cid:logo` in the HTML. Name tests cover plain, quoted and encoded forms, and long names split at code points into words of at most 75 characters. `SesValidateTest` (31 tests) checks 50/51 recipients, file name 255/256, content type and content ID 78/79, blocked extensions, non-ASCII local part by field and index, and the size estimate with an exact boundary. `mailerRejectsBeforeAnyRequest` checks that no request is made. Messages name the field or file and the limit, never an address. |
| 4 | One stub per error-table row proves the mapping, with the error type first (header, `__type`, `code`) and the status class as fallback. Transient comes with `retryAfter`. A body holding an address, ARN and canonical request leaves none of them in the message. | VERIFIED | `SesErrorMappingTest` has 48 tests. `errorTypeRows` has 26 rows over transient, auth, sender-rejected and permanent types. `statusRows` covers the fallback. `typeIsReadFromHeaderThenTypeFieldThenCode`, `retryAfterIsReadAsSeconds` and `droppedConnectionIsTransient` are included. A timeout is transient. A redirect is not followed. `hygieneStubLeavesNoAddressArnOrCanonicalRequest` asserts the exact message `SES SendEmail failed: HTTP 400, code MessageRejected, request-id -`. See human item A3 for the deliberate 401/403 fallback. |
| 5 | The provider and transport Javadoc state thread safety. The core, `graph` and `entra` are unchanged except the built-in list line and the import-rule test. `ImportRulesTest` keeps `ses` apart and was seen red. `./mvnw verify` is green offline. `LiveSesTest` is skipped by default and covers the four cases. | VERIFIED | Both classes state concurrent-use safety in Javadoc. `git diff 2fa5523 HEAD` on `src/main` touches only `BuiltInTransports.java` (+6/-2) and the three `ses` files. `eightThreadsSendThroughOneMailer` runs 40 sends from 8 threads. I ran the red check in a throw-away copy outside the repo: an `import ...ses.SesTransportProvider` line in `GraphTransportProvider` fails `ImportRulesTest` with `mentions de.morisoft.morimail.ses`. I ran `./mvnw -B -ntp -o verify` at HEAD and got BUILD SUCCESS with 179 tests in the sample module. The scoped release build (`-Prelease verify -Dgpg.skip -pl morimail,morimail-html -am`) is also green and built the Javadoc jar. `LiveSesTest` has `@Tag("live")`, produces no surefire report in the default build, and has four send cases (plain, umlaut, PDF, inline) plus probes. |

**Score:** 5/5 truths verified, 0 behavior-unverified. The one behavior-dependent invariant, safety under concurrent use, has a passing test.

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `morimail/.../ses/SigV4.java` (112 lines) | JDK-only SigV4 signer | VERIFIED | Substantive and wired from `SesTransport.send`. |
| `morimail/.../ses/SesTransport.java` (472 lines) | Request body, validate, send, error mapping | VERIFIED | Substantive, no stubs, wired from the provider. |
| `morimail/.../ses/SesTransportProvider.java` (175 lines) | Public provider, option checks | VERIFIED | Wired from `BuiltInTransports`. |
| `BuiltInTransports.java` | `ses` in the built-in list | VERIFIED | One list line and one import. |
| `ImportRulesTest.java` | `ses` kept apart from `graph` and `entra` | VERIFIED | Seen red in a copy. |
| `LiveSesTest.java` | Owner's live test | VERIFIED | Tagged `live`, skipped by default, paced at 1.1 s per case after review fix WR-02. |
| `docs/architecture.md` | Defaults and differences from the AWS docs | VERIFIED | Records A1 to A8 and the doc differences. |

### Key Link Verification

| From | To | Via | Status |
|------|----|-----|--------|
| `BuiltInTransports.providers()` | `SesTransportProvider` | `List.of(...)` | WIRED |
| `SesTransportProvider.create` | `SesTransport` constructor | direct call with checked options | WIRED |
| `SesTransport.send` | `SigV4.sign` | the same `byte[]` body is hashed and sent | WIRED |
| `SesTransport.send` | `failure(response)` | non-2xx status | WIRED |
| `Mailer` | `SesTransport.validate` | `SesValidateTest.mailerRejectsBeforeAnyRequest` | WIRED |

### Data-Flow Trace (Level 4)

| Artifact | Data | Source | Real Data | Status |
|----------|------|--------|-----------|--------|
| `SesTransport.requestBody` | attachment `RawContent` | `Files.readAllBytes(attachment.file())`, round-trip decoded in the tests | Yes | FLOWING |
| `SesTransport.requestBody` | HTML, text, subject, addresses | `MailMessage` | Yes | FLOWING |
| `SesTransport.failure` | status, type, request id | `HttpResponse` | Yes | FLOWING |

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Full offline build | `./mvnw -B -ntp -o verify` | BUILD SUCCESS. 179 tests in the sample module. SES classes: SigV4Test 8, SesAccountTest 38, SesRequestTest 28, SesValidateTest 31, SesErrorMappingTest 48, ImportRulesTest 1, all with 0 failures. | PASS |
| Independent SigV4 recomputation | `python3 -I sig.py` (HMAC-SHA256 chain, my own code) | Both SES-shaped signatures equal the test constants | PASS |
| Import rule goes red on a violation | `ImportRulesTest` on a copy with a `ses` import added to `graph` | Fails with the expected violation | PASS |
| Release/Javadoc build | `./mvnw -B -ntp -o -Prelease verify -Dgpg.skip -DskipTests -pl morimail,morimail-html -am` | BUILD SUCCESS | PASS |
| Commit identity | `git log --format=...` over the phase range | 29 commits, all Stephan Wald `<stephan@morisoft.de>` | PASS |

### Probe Execution

No probes declared by the phase. Skipped.

### Requirements Coverage

All 12 phase IDs appear in REQUIREMENTS.md, marked Complete in the traceability table. No orphaned IDs.

| Requirement | Description | Status | Evidence |
|-------------|-------------|--------|----------|
| SIGV-01 | SigV4 on JDK crypto, reproduces AWS vectors | SATISFIED | `SigV4Test` plus my independent recomputation |
| SIGV-02 | Session token sent and signed, blank adds no header | SATISFIED | `sessionTokenIsSentAndSigned`, `blankSessionTokenSendsNoTokenHeader`, `blankOrMissingTokenAddsNoHeader` |
| SIGV-03 | Signed host equals the host the JDK sends, on a random WireMock port | SATISFIED | `plainTextMailIsOneSignedSendEmailPost`, `endpointDropsTheDefaultPortAndKeepsOthers` |
| SES-01 | Account with `ses`, four options, no `TokenProvider`, built-in resolve | SATISFIED | `SesAccountTest`, `TransportRegistryTest` |
| SES-02 | Bad options fail naming the key, not the value | SATISFIED | `SesAccountTest` |
| SES-03 | One `SendEmail` call with sender display name (RFC 2047), To, Cc, Bcc, Reply-To, UTF-8 subject | SATISFIED | `SesRequestTest` |
| SES-04 | HTML and text both sent as alternatives | SATISFIED | `bodiesAreSentAsTheyAre`, `fullMailArrivesAsTheDocumentedJson` |
| SES-05 | BASE64 `ATTACHMENT` and `INLINE` parts with bare content ID | SATISFIED | `SesRequestTest` |
| SES-06 | `validate` limits, with messages that name the file and limit and never an address | SATISFIED | `SesValidateTest` |
| SES-07 | Error mapping, type first, status as fallback | SATISFIED, one decision open | `SesErrorMappingTest`. The unknown-401/403 fallback deviates from "other 4xx permanent" on purpose (A3, human item). |
| SES-08 | Failure messages carry only status, cleaned type and request id | SATISFIED | `hygieneStubLeavesNoAddressArnOrCanonicalRequest`, `headerTypeIsSanitised`, `unusableTypeOrRequestIdShowsDash` |
| SES-09 | Thread safety stated in Javadoc, other packages unchanged, offline verify green | SATISFIED | Javadoc, `git diff`, the build above |

### Anti-Patterns Found

None blocking. There are no `TODO`, `FIXME`, `XXX` or `TBD` markers in the `ses` package. No real AWS key pattern appears anywhere besides `AKIAIOSFODNN7EXAMPLE`.

| File | Pattern | Severity | Impact |
|------|---------|----------|--------|
| `ImportRulesTest.java` comment stripping (review IN-02, deferred) | `//` and `/*` inside string literals can hide a mention on that line or region | Info | No violation is hidden today. Deferred by the owner. |
| `SesTransport.PERMANENT_TYPES` (review IN-03, kept by design) | Repeats the status-class fallback for 4xx | Info | Required by SES-07 (one stub per row). |
| `LiveSesTest.env` | Only tests `isBlank()` on the secret, while the provider now rejects whitespace | Info | The provider catches a trailing newline when the account is built. |

### Review Findings

WR-01 (baseUrl with query, fragment or user info), WR-02 (live-test pacing) and IN-01 (secret printable check) were fixed in d2264f2, fc4431b, 3dd26c4 and c5305f1. I confirmed each in the code: `secureOrLoopback` rejects query, fragment and user info, the secret uses `printable`, and `LiveSesTest` has a `@BeforeEach` that sleeps 1.1 s. The matching tests pass. IN-02 is deferred and IN-03 is kept. One part of WR-01 was left on purpose: a percent-encoded path prefix in `baseUrl` is not rejected. The default endpoint has no prefix, so only an unusual `baseUrl` is affected.

### Human Verification Required

1. **Live SES run (STOP checkpoint, owner only).**
   Test: run `LiveSesTest` with `-Plive` against a sandbox account.
   Expected: SES accepts the signature for the plain, umlaut, PDF and inline cases.
   Why human: no real AWS call or real mail is allowed for Claude, and the signature is proven only against published vectors and WireMock.
2. **Client rendering.**
   Test: open the umlaut mail and the inline-image mail in real clients.
   Expected: the multi-word encoded sender name and subject display correctly, and the inline image shows through its cid (A4 and A5).
   Why human: this is only visible in a real client.
3. **Error-type names from the live run.**
   Expected: A1 (signature error names, not on the AWS CommonErrors page) and A2 (`x-amzn-RequestId`) are confirmed or corrected.
   Why human: only real SES shows the names. Phase 11 starts from this.
4. **Owner decision A3.**
   Expected: the owner accepts or rejects mapping an unknown 401/403 to auth-required. The requirement wording says other 4xx are permanent. It is one `if` in `SesTransport.failure`.
5. **Java 17 CI.**
   Expected: the commits after b4086e9 pass on Temurin 17. Only JDK 21 is installed here.

### Gaps Summary

No gaps. All five roadmap criteria and all twelve requirement IDs are met offline, and I confirmed the evidence by running the build and checking the code. The status is `human_needed` because of the live-test checkpoint, the rendering and error-name checks, the A3 decision and the Java 17 CI check. The phase ends at the hard stop in ROADMAP.md before Phase 11.

---

_Verified: 2026-11-30_
_Verifier: Claude (gsd-verifier)_
