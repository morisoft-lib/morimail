# Phase 11: SES live findings

Source: the owner's LiveSesTest run on 2026-12-01 with `./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest` (7 tests, 0 failures), recorded in `.planning/phases/10-ses-transport/10-UAT.md`, tests 1 to 4. One more row (`UnrecognizedClientException`) comes from the Phase 11 UAT on 2026-12-01 (`11-UAT.md` test 4): the serial-mail sample sent a real SES request signed with the AWS documentation example key `AKIAIOSFODNN7EXAMPLE`; no mail could be delivered.

Purpose: Phase 12 fills the live-status column of the SES error table in docs/spec.md and docs/architecture.md from this file. It also rewrites the docs/architecture.md section "SES transport: defaults to check in the live test", which this file supersedes.

## Outcome

The live answers matched the code, so the error mapping and the limits stay as they are (D-01). Plan 11-01 Task 2 changes only the two code comments that called the signature names hypotheses, and aligns the SES-07 wording with decision A3. There are no new live probes (D-02). Every error-type row keeps its WireMock test (D-05).

## Status values

**live-confirmed** means real SES answered this way, in the owner's run or in the Phase 11 UAT run with the example key. **WireMock-only** means only the offline tests prove it (a WireMock stub, or validate before any request) and it was not seen live.

## Error table

Rows follow the order of `SesErrorMappingTest.errorTypeRows`. The stub status is the HTTP status that row sends in the test.

| Error type | Stub status | Category | Status | Evidence |
|---|---|---|---|---|
| `ThrottlingException` | 400 | transient | WireMock-only | errorTypeRows; no live probe by owner choice (D-02) |
| `TooManyRequestsException` | 429 | transient | WireMock-only | errorTypeRows; no live probe by owner choice (D-02) |
| `LimitExceededException` | 400 | transient | WireMock-only | errorTypeRows; no live probe by owner choice (D-02) |
| `RequestTimeoutException` | 408 | transient | WireMock-only | errorTypeRows |
| `RequestAbortedException` | 400 | transient | WireMock-only | errorTypeRows |
| `InternalFailure` | 500 | transient | WireMock-only | errorTypeRows |
| `ServiceUnavailable` | 503 | transient | WireMock-only | errorTypeRows |
| `UnrecognizedClientException` | 403 | auth-required | live-confirmed | 11-UAT test 4 unknown key id (AWS example key): HTTP 403, code UnrecognizedClientException, request-id 57513ba1-d554-446f-8191-855b4b0aa7cb, sample CLI exit 3 (run stopped); WireMock: errorTypeRows |
| `InvalidSignatureException` | 403 | auth-required | live-confirmed | 10-UAT test 1 bad-signature: HTTP 403, code InvalidSignatureException, request-id (present); test 3 A1 confirmed; WireMock: errorTypeRows |
| `SignatureDoesNotMatch` | 403 | auth-required | WireMock-only | errorTypeRows; not observed live (10-UAT test 3); no live probe by owner choice (D-02) |
| `IncompleteSignature` | 403 | auth-required | WireMock-only | errorTypeRows |
| `IncompleteSignatureException` | 403 | auth-required | WireMock-only | errorTypeRows |
| `ExpiredTokenException` | 403 | auth-required | WireMock-only | errorTypeRows |
| `NotAuthorized` | 401 | auth-required | WireMock-only | errorTypeRows |
| `OptInRequired` | 403 | auth-required | WireMock-only | errorTypeRows |
| `SendingPausedException` | 400 | auth-required | WireMock-only | errorTypeRows; no live probe by owner choice (D-02) |
| `AccountSuspendedException` | 400 | auth-required | WireMock-only | errorTypeRows; no live probe by owner choice (D-02) |
| `AccessDeniedException` | 403 | sender-rejected | WireMock-only | errorTypeRows; no live probe by owner choice (D-02); re-open trigger: a live failure that shows the mapping is wrong |
| `MailFromDomainNotVerifiedException` | 400 | sender-rejected | WireMock-only | errorTypeRows; no live probe by owner choice (D-02) |
| `MessageRejected` | 400 | permanent | live-confirmed | 10-UAT test 1 unverified-from: HTTP 400, code MessageRejected, request-id (present); WireMock: errorTypeRows |
| `BadRequestException` | 400 | permanent | WireMock-only | errorTypeRows |
| `NotFoundException` | 404 | permanent | WireMock-only | errorTypeRows |
| `ValidationError` | 400 | permanent | WireMock-only | errorTypeRows |
| `RequestEntityTooLargeException` | 413 | permanent | WireMock-only | errorTypeRows |
| `MalformedHttpRequestException` | 400 | permanent | WireMock-only | errorTypeRows |
| `UnknownOperationException` | 404 | permanent | WireMock-only | errorTypeRows |
| no known type, 401 or 403 | - | auth-required | WireMock-only | statusRows; owner decision A3 of 2026-12-01 (10-UAT test 4) |
| no known type, 408, 429 or 5xx | - | transient | WireMock-only | statusRows |
| no known type, any other 4xx | - | permanent | WireMock-only | statusRows |
| dropped connection or timeout | - | transient | WireMock-only | droppedConnectionIsTransient and timeoutIsTransient |

## Response headers

| Header or value | Status | Evidence |
|---|---|---|
| `x-amzn-RequestId` | live-confirmed | 10-UAT test 3 A2: the request id was present in both live error lines and is read only from this header |
| error type names seen live | live-confirmed | InvalidSignatureException and MessageRejected appear in the two live error lines (10-UAT test 1 bad-signature and unverified-from; test 3 A1); UnrecognizedClientException in 11-UAT test 4 |
| `x-amzn-ErrorType` as the source of the type | WireMock-only | source not reported live: 10-UAT.md records only the type names, not whether SES sent them in this header or in the body; typeIsReadFromHeaderThenTypeFieldThenCode covers all three sources |
| `Retry-After` | WireMock-only | no throttling happened live and the header was never reported; retryAfterIsReadAsSeconds |

## Limits

| Limit | Value | Status | Evidence |
|---|---|---|---|
| Message size after base64 | 40,000,000 bytes (estimate) | WireMock-only | the boundary was never sent live (deferred probe, D-02); live: a 29,980,000-byte attachment was accepted in about 1 s (10-UAT test 1 size-probe); its estimate of 39,989,720 bytes plus the text is computed in .planning/phases/10-ses-transport/10-04-PLAN.md, not reported live; estimateAtTheLimitPassesAndOneByteMoreFails, base64SizeIsExactInLongArithmetic |
| Recipients across To, Cc and Bcc | 50 | WireMock-only | fiftyRecipientsPassAndFiftyOneFail |
| File name | 255 | WireMock-only | fileNameOf255PassesAnd256Fails; counted in Java chars because AWS states no unit; the unit stays unconfirmed live |
| Content type | 78 | WireMock-only | contentTypeOf78PassesAnd79Fails; counted in Java chars because AWS states no unit; the unit stays unconfirmed live |
| Content ID | 78 | WireMock-only | contentIdOf78PassesAnd79Fails; counted in Java chars because AWS states no unit; the unit stays unconfirmed live |
| Non-ASCII local part | rejected | WireMock-only | nonAsciiLocalPartIsRejectedByFieldAndIndex |
| Blocked extensions | 90 entries, dated 2026-11-30 | WireMock-only | blockedExtensionIsRejected and blockedExtensionListMatchesTheAwsPage |

validate rejects these before any request (mailerRejectsBeforeAnyRequest on WireMock), and the serial-mail sample reports them in pre-flight (Plan 11-02).

## Live send cases

| Case | Status | Evidence |
|---|---|---|
| SigV4 signature accepted | live-confirmed | 10-UAT test 1: four sends accepted (plain, umlaut, pdf, inline) |
| Plain HTML and text | live-confirmed | accepted (10-UAT test 1); that the recipient saw both alternatives was not reported |
| Umlaut subject and multi-word RFC 2047 sender name | live-confirmed | accepted (10-UAT test 1); both display correctly (10-UAT test 2) |
| PDF attachment | live-confirmed | accepted (10-UAT test 1); that the PDF opens was not reported |
| Inline image through its bare cid | live-confirmed | accepted (10-UAT test 1); shows in the HTML body (10-UAT test 2) |
| Session token (`x-amz-security-token`) | WireMock-only | whether the owner's run used temporary credentials was not reported; SigV4Test and SesRequestTest cover the header |

## Decisions and follow-ups

- A3: an unknown 401 or 403 stays AuthRequiredException (owner, 2026-12-01). The SES-07 and ROADMAP Phase 10 criterion 4 wording is aligned in Plan 11-01 Task 2 (D-04).
- Deferred (owner, 2026-12-01): live probes for the 40,000,000-byte boundary and AccessDeniedException. This is a quick task; re-open it if a live failure shows a mapping or a limit is wrong.
- CI on Temurin 17 was green for the Phase 10 code (10-UAT test 5).
- Phase 12 follow-up: record A3 in docs/architecture.md as a settled deviation. That file still lists A3 as a live-test default that deviates from the old SES-07 wording (aligned in Plan 11-01 Task 2), and docs/spec.md has no SES error table yet. This phase edits neither doc.
