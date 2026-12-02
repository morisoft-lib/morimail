---
phase: 10-ses-transport
verified: 2026-12-02T10:00:00Z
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
covered_digest: "v4:sha256:ef53d61a1df34dc22888d67a1bd0496a2e0866d20f36728121b38bfe19c095d1"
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
**Re-verification:** Yes. The report of commit 853acbd went stale because of later commits (listed below). Its findings are kept. This pass checked whether any of the later commits changes a verdict. None does.

The phase goal is met. No gap and no regression. Nothing needs a human: the five live items were closed by the owner's `10-UAT.md` (complete, 5 of 5 pass), and the later changes are offline input checks that the tests cover.

## What changed since the 853acbd report, and what I checked

Command used: `git diff 853acbd HEAD -- morimail docs sample` (35 insertions, 11 deletions in 5 files; the sample directory is untouched).

| Change | Commit | Check | Result |
|--------|--------|-------|--------|
| `SesTransport.java`: the comment above the type sets lists where each signature error name comes from | 3a266c4 | Diff shows only `//` lines. | Comment only. No code line changed. |
| `SesTransportProvider.secureOrLoopback` refuses a port of 0 or above 65535 | 945aee2 | Read the method in full (lines 157-178). `URI.getPort()` is -1 when no port is given, so only an explicit port 0 or above 65535 is refused. Same `IllegalArgumentException` and the same message as the other `baseUrl` rules, and the value is not echoed. | Consistent with the existing rules (SES-02). |
| `secureOrLoopback` refuses a `%` in the raw path | 0a69bf7 | Same method: `uri.getRawPath().indexOf('%') >= 0`. `getRawPath()` is never null for a URI with a host, so no null risk. The signer signs the path once as written (`SigV4` unchanged), and `endpointOf` rebuilds the URI through the decoding constructor on port 443 or 80, so a `%` path would be rewritten there. Refusing it at account build closes that. | Sound, and it needs no change in `SesTransport` or `SigV4`. |
| Javadoc re-wrap and one phrase each in the `baseUrl` Javadoc, `docs/spec.md` (SES options, line 441) and `docs/architecture.md` (A8, line 56) | 945aee2, 0a69bf7, 86f4203 | The three texts say the same thing and match the code: port 1 to 65535 if given, no `%` in the path, no query, fragment or user info, https (http for loopback only). | Spec, architecture and code agree. |
| `SesAccountTest`: two new parameterised tests, 4 rows (`baseUrlPortMustBeInRange`, `baseUrlPathMustHaveNoPercentSign`) | 945aee2, 0a69bf7 | Read the rows. They assert the exact existing message. The orchestrator ran the 4 rows against the pre-fix provider and all 4 failed, so they test the fix. | Tests are real. |

### Does anything rely on a `%` in the path or an odd port?

I looked for it and found nothing.

- Every `baseUrl` the SES tests use is `wm.getHttpBaseUrl()` (`http://localhost:<random port>`, a port of 1024 or more) in `SesRequestTest`, `SesErrorMappingTest` and `SesValidateTest`. The sample's `SesEndToEndTest` does the same. `PreflightTest` uses `http://localhost:1/v1.0`, which is a Graph account and a valid port 1.
- The `endpointDropsTheDefaultPortAndKeepsOthers` rows in `SesRequestTest` (ports 443, 80, 8080, 8443 and the prefix `/prefix`) call `SesTransport.endpointOf` directly, not the provider, and none of them has a `%`. The path-prefix case (`https://example.org:8443/prefix`) is still accepted by the provider, since the new rule only refuses `%`.
- The sample builds an SES account with a `baseUrl` only in tests (`sesBaseUrl`, null in production). `docs/ses-setup.md` does not mention `baseUrl` (REQUIREMENTS default 5), and the README does not either. No doc or requirement promises a `%` path or a port outside 1 to 65535.
- Graph's `baseUrl` check is a separate copy, deliberately (the packages must not import each other, `ImportRulesTest`). The SES check is now a little stricter than Graph's. That is allowed: SES-02 only demands a clear refusal at account build, and `docs/spec.md` and `docs/architecture.md` say what SES refuses. The Graph section of the spec and architecture row §6.1 are unchanged and still true for Graph. `ImportRulesTest` passes.
- Spec section 8 (the sample) is unaffected: it has no `baseUrl` setting in `account.properties`.
- Requirement text: SES-01 and SES-02 do not enumerate the `baseUrl` rules (they are in `docs/spec.md` and ROADMAP as "https, or http for loopback only"). The new refusals narrow what builds and do not contradict that wording.

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | The signer reproduces AWS test-suite signatures on the JDK only. A session token is sent and signed, and a blank one adds no header. The signed `host` equals the `Host` header the JDK sent. | VERIFIED | `SigV4.java` is unchanged. `SigV4Test` 8 tests and `SesRequestTest` 28 tests, 0 failures, re-run in this pass. Live: SES accepted the signature for plain, umlaut, PDF and inline sends (10-UAT test 1) and rejected a wrong secret. |
| 2 | An account with transport `ses` builds with `region`, `accessKeyId`, `secretAccessKey` and optional `sessionToken`, with no `TokenProvider`. `ses` resolves from the built-in list. A missing key, unknown key, malformed region and non-null auth each fail naming the key and never the value. | VERIFIED | `SesAccountTest` now 42 tests (was 38, plus the 4 new rows) and `TransportRegistryTest` 16 tests, 0 failures. The new `baseUrl` refusals throw the same message as the existing ones and name the key only. |
| 3 | Through `Mailer` to WireMock, a mail within the limits goes out as one SES v2 `SendEmail` POST with display name (RFC 2047), To, Cc, Bcc, Reply-To, a UTF-8 subject, HTML and text alternatives, BASE64 `ATTACHMENT` parts and `INLINE` parts with bare content IDs. A mail outside the limits is rejected by `validate` before any request. | VERIFIED | `SesRequestTest` 28 and `SesValidateTest` 31 tests, 0 failures. Request building and validate code are untouched by the later commits. Live run accepted plain, umlaut, PDF, inline and a 29,980,000-byte attachment. |
| 4 | One stub per error-table row proves the mapping, with the error type first and the status class as fallback. Transient comes with `retryAfter`. A body holding an address, ARN and canonical request leaves none of them in the message. | VERIFIED | `SesErrorMappingTest` 48 tests, 0 failures. The only `SesTransport` change is comments (3a266c4); the code of `failure` is the same as the one checked on 2026-12-02 against the reworded SES-07 (401 and 403 with no known type auth-required, `MessageRejected` and other 4xx permanent). |
| 5 | The provider and transport Javadoc state thread safety. The core, `graph` and `entra` are unchanged except the built-in list line and the import-rule test. `ImportRulesTest` keeps `ses` apart. `./mvnw verify` is green offline. `LiveSesTest` is skipped by default and covers the four cases. | VERIFIED | The changed main files since 853acbd are `SesTransport.java` and `SesTransportProvider.java` only, both in `ses`. `ImportRulesTest` passes. The orchestrator's `./mvnw -B -ntp -o verify` gave BUILD SUCCESS with 533 + 71 + 209 tests, 0 failures. I re-ran the seven SES-related test classes offline: 174 tests, 0 failures. Provider Javadoc still states thread safety (class Javadoc untouched). `LiveSesTest` is unchanged. CI on Temurin 17 was green on 2026-12-01 and covers the earlier state; the later change is plain `java.net.URI` API available since Java 1.4, so no JDK 17 difference is plausible. |

**Score:** 5/5 truths verified, 0 behavior-unverified. The concurrency invariant is still exercised by `eightThreadsSendThroughOneMailer`.

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `morimail/.../ses/SigV4.java` | JDK-only SigV4 signer | VERIFIED | Unchanged, called from `SesTransport.send`. |
| `morimail/.../ses/SesTransport.java` | Body, validate, send, error mapping | VERIFIED | Substantive, no debt markers; later change is comments only. |
| `morimail/.../ses/SesTransportProvider.java` | Public provider, option checks | VERIFIED | `baseUrl` check now also refuses a bad port and a `%` path; wired from `BuiltInTransports`. |
| `morimail/.../BuiltInTransports.java` | `ses` in the built-in list | VERIFIED | Unchanged. |
| `ImportRulesTest.java` | `ses` kept apart | VERIFIED | Passes. |
| `LiveSesTest.java` | Owner's live test | VERIFIED | Run live by the owner, 7 tests green; unchanged. |
| `docs/architecture.md`, `docs/spec.md` | Option rules and differences | VERIFIED | Match the code, including the two new phrases. |

### Key Link Verification

| From | To | Via | Status |
|------|----|-----|--------|
| `BuiltInTransports.providers()` | `SesTransportProvider` | `List.of(...)`, `TransportRegistryTest` | WIRED |
| `SesTransportProvider.create` | `checkedBaseUrl` then `secureOrLoopback` | called in the `baseUrl` case; failure throws before `new SesTransport` | WIRED |
| `SesTransportProvider.create` | `SesTransport` constructor | direct call with checked options | WIRED |
| `SesTransport.send` | `SigV4.sign` | the same byte array is hashed and sent | WIRED |
| `SesTransport.send` | `failure(response)` | any status outside 200-299 | WIRED |
| `Mailer` | `SesTransport.validate` | `SesValidateTest.mailerRejectsBeforeAnyRequest` | WIRED |

### Data-Flow Trace (Level 4)

| Artifact | Data | Source | Real Data | Status |
|----------|------|--------|-----------|--------|
| `SesTransport.requestBody` | attachment bytes, HTML, text, subject, addresses | `MailMessage` and the attachment files; tests decode the posted JSON back | Yes | FLOWING |
| `SesTransport.failure` | status, type, request id | the `HttpResponse`; seen with real SES answers on 2026-12-01 | Yes | FLOWING |

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| SES tests offline | `./mvnw -B -ntp -o test -pl morimail -Dtest='SigV4Test,SesAccountTest,SesRequestTest,SesValidateTest,SesErrorMappingTest,ImportRulesTest,TransportRegistryTest'` | 174 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS (SesAccountTest 42, SesErrorMappingTest 48, SesRequestTest 28, SesValidateTest 31, TransportRegistryTest 16, SigV4Test 8, ImportRulesTest 1) | PASS |
| Full offline build | `./mvnw -B -ntp -o verify` (run by the orchestrator) | BUILD SUCCESS, 533 + 71 + 209 tests, 0 failures | PASS |
| New rows test the fix | the 4 new `SesAccountTest` rows against the pre-fix provider (run by the orchestrator) | all 4 fail before the fix | PASS |
| No use of `%` or an odd port in baseUrl | grep of `baseUrl` in `morimail/src/test`, `morimail-sample-serial/src`, `docs`, `README.md` | only random WireMock ports, port 1, 80, 443, 8080, 8443 and a plain `/prefix`; the only `%` is in the new refusal rows | PASS |

### Probe Execution

The phase declares no probes. Skipped.

### Requirements Coverage

All 12 IDs in the plan frontmatter (10-01 to 10-04) are in REQUIREMENTS.md, marked `[x]` and Complete, and no further ID is mapped to Phase 10. No orphans.

| Requirement | Description | Status | Evidence |
|-------------|-------------|--------|----------|
| SIGV-01 | SigV4 on JDK crypto, reproduces AWS vectors | SATISFIED | `SigV4Test`; live acceptance by SES |
| SIGV-02 | Session token sent and signed, blank adds no header | SATISFIED | `SigV4Test`, `SesRequestTest` |
| SIGV-03 | Signed host equals the host the JDK sends | SATISFIED | `SesRequestTest` on a random WireMock port |
| SES-01 | Account with `ses`, four options, no `TokenProvider`, built-in resolve | SATISFIED | `SesAccountTest`, `TransportRegistryTest` |
| SES-02 | Bad options fail naming the key, not the value | SATISFIED | `SesAccountTest`, including the 4 new rows |
| SES-03 | One `SendEmail` call with display name (RFC 2047), To, Cc, Bcc, Reply-To, UTF-8 subject | SATISFIED | `SesRequestTest`; live umlaut send |
| SES-04 | HTML and text both sent | SATISFIED | `SesRequestTest` |
| SES-05 | BASE64 `ATTACHMENT` and `INLINE` parts with bare content ID | SATISFIED | `SesRequestTest`; live PDF and inline sends |
| SES-06 | `validate` limits, messages name the file and limit, never an address | SATISFIED | `SesValidateTest` |
| SES-07 | Error mapping, including the rule for 401 and 403 | SATISFIED | `SesTransport.failure`, `SesErrorMappingTest` |
| SES-08 | Failure messages carry only status, cleaned type and request id | SATISFIED | `SesErrorMappingTest` hygiene tests |
| SES-09 | Thread safety stated in Javadoc, other packages unchanged, offline verify green | SATISFIED | Javadoc, git diff, green build |

### Documentation

`docs/spec.md` (SES options, line 441), `docs/architecture.md` (A8, line 56) and the provider Javadoc carry the same `baseUrl` rule text. The rest of the architecture page was checked in the earlier report and its code is unchanged except comments.

### Anti-Patterns Found

No `TODO`, `FIXME`, `XXX` or `TBD` in the `ses` package or `BuiltInTransports.java`. No stubs.

| File | Pattern | Severity | Impact |
|------|---------|----------|--------|
| `LiveSesTest` `unverifiedSenderProbe` (review IN-01, open) | Counts any failure as a pass | Info | Live test only, skipped by default; not part of the offline proof. |
| `ImportRulesTest.java` comment stripping (review IN-02, open) | `//` or `/*` inside string literals could hide a mention on that line | Info | No violation is hidden today. |
| `SesTransport.PERMANENT_TYPES` (review IN-03, kept by design) | Repeats the status-class fallback for 4xx | Info | One stub per table row, as SES-07 asks. |

The two earlier warnings from the review, WR-01 and WR-02, are fixed and recorded in `10-REVIEW-DISPOSITION.md`. The wording problem noted in the earlier report about the type-set comment was addressed by 3a266c4.

One note from the fixer is worth a second look: the `secureOrLoopback` conditions were checked by the new rows and the green build, not by an independent reader. I read them: the conditions are correct (`port == 0 || port > 65535`, `-1` when absent, raw path checked for `%`), and an unparseable port such as `:99999999999` gives a null host, which was already refused.

### Human Verification Required

None. The earlier items are closed by `/home/coder/morimail/.planning/phases/10-ses-transport/10-UAT.md` (complete, 5 of 5 pass). The new checks are deterministic input validation, covered by tests that were seen red against the old code.

### Gaps Summary

No gaps. The four later commits tighten `baseUrl` validation at account build and fix a comment. Nothing in the tests, the sample or the docs relies on a `%` in a `baseUrl` path or an out-of-range port. The new refusals use the existing exception and message, are written in the spec, the architecture page and the Javadoc, and leave the signer and the error mapping untouched. All five roadmap criteria and all twelve requirement IDs hold. Phase 10 is ready.

---

_Verified: 2026-12-02_
_Verifier: Claude (gsd-verifier)_
