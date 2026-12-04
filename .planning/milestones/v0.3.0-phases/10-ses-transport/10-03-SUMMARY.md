---
phase: 10-ses-transport
plan: 03
subsystem: transport
tags: [ses, error-mapping, sendemail, wiremock, hygiene]

requires:
  - phase: 10-02
    provides: SesTransport with the full SendEmail body and validate, a status-only failure hook
provides:
  - "SesTransport.failure: the SES error table (type first, status class fallback) with four name sets"
  - "SesTransport.errorType and requestId: sanitised, allow-listed identifiers read from headers and body"
  - "SesErrorMappingTest: one WireMock stub per table row, the fallbacks, the hygiene stub and the network failures"
affects: [10-04 live test, docs/architecture.md, STOP report]

plan_head_before: 1e023a4369a6e5ab04488dfeb1b00b700b524193
plan_head_after: 3ab0e2a972d4bb5f478b82cca43ef17ea804754e

actuals:
  tokens: 5700    # chars/4 over the added lines of the two task commits (22,867 chars)
  tasks: 2
  commits: 2      # measured: git rev-list --count 1e023a4..3ab0e2a

tech-stack:
  added: []
  patterns:
    - "Error type read from header x-amzn-ErrorType, then body __type, then body code; cut at first colon, then after first hash; allow-list [A-Za-z][A-Za-z0-9]{0,63}"
    - "Failure message built per call from status, cleaned type and request id only; the free-text field is never read"

key-files:
  created:
    - morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java
  modified:
    - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java

key-decisions:
  - "A3 (correctable default): a 401 or 403 with no usable or no known error type is AuthRequiredException, not permanent. This deviates from the SES-07 wording 'any other 4xx are permanent' and is one if in SesTransport.failure"
  - "A type that fails the allow-list counts as no type; it does not fall through to the next source"
  - "IncompleteSignatureException is listed next to IncompleteSignature; InvalidSignatureException and SignatureDoesNotMatch stay hypotheses (10-RESEARCH A1)"
  - "Retry-After is read as whole seconds only ([0-9]{1,9}), copied from Graph so graph and ses do not import each other"

requirements-completed: [SES-07, SES-08]

coverage:
  - id: D1
    description: "Every error-table row (26 names, four categories) maps to its exception class with the fixed message and one POST"
    requirement: "SES-07"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java#errorTypeRowsMapToTheirCategory"
        status: pass
    human_judgment: false
  - id: D2
    description: "Type first (header, __type, code), status class fallback incl. A3, unknown type, sanitising, odd bodies, retryAfter as whole seconds"
    requirement: "SES-07"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java (statusFallbackWithoutType, unknownTypeFallsBackToStatus, typeIsReadFromHeaderThenTypeFieldThenCode, headerTypeIsSanitised, nonJsonBodiesFallBackToStatus, retryAfterIsReadAsSeconds)"
        status: pass
    human_judgment: false
  - id: D3
    description: "A hostile answer (address, ARN, canonical request, key id, secret in header and body) leaves none of it in the failure message"
    requirement: "SES-08"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java#hygieneStubLeavesNoAddressArnOrCanonicalRequest"
        status: pass
    human_judgment: false
  - id: D4
    description: "Dropped connection and timeout are transient, a 301 is not followed, every failure is one POST; through Mailer a throttled answer is Transient with retryAfter 7 s"
    requirement: "SES-07"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java (throttlingThroughMailerIsTransientWithRetryAfter, droppedConnectionIsTransient, timeoutIsTransient, redirectIsNotFollowed)"
        status: pass
    human_judgment: false
  - id: D5
    description: "The names and statuses SES really sends, and whether SES sends Retry-After or x-amzn-RequestId at all"
    verification: []
    human_judgment: true
    rationale: "Only the owner's live run (Plan 10-04) shows real answers; the interrupt branch is written like GraphTransport.post and reviewed, not tested"

duration: 20min
completed: 2026-11-30
status: complete
---

# Phase 10 Plan 03: The SES error table Summary

**A failed SES answer becomes a transient, auth-required, sender-rejected or permanent exception by its error type first (header, `__type`, `code`, sanitised and allow-listed) and by its status class only as fallback, with a message that holds the status, the type and the request id and nothing else.**

## Performance

- **Duration:** about 20 min
- **Tasks:** 2 (both committed)
- **Files:** 1 created, 1 modified
- **Commits:** 2, measured `1e023a4..3ab0e2a`
- **Test count:** morimail went from 474 to 522 tests (+48: `SesErrorMappingTest` has 48 invocations, of which 26 are error-table rows, 11 status-fallback rows and 11 single tests). Sample 71 and morimail-html 179 unchanged. `./mvnw -B -ntp -o verify` on JDK 21: BUILD SUCCESS after each commit.

## Accomplishments

- `failure` reads the type with `errorType(HttpHeaders, byte[])` and the request id with `requestId(HttpHeaders)`, builds `SES SendEmail failed: HTTP <status>, code <type or ->, request-id <id or ->` and picks the exception from four name sets (7 transient, 10 auth-required, 2 sender-rejected, 7 permanent). No type or an unknown type: 429, 408 and 5xx transient with `retryAfter`, 401 and 403 auth-required (A3), anything else permanent.
- The body is parsed only for `__type` and `code` as text nodes, inside a catch for `IOException` and `RuntimeException`; the free-text field is never read and the class has no logger and no mutable field.
- Through `Mailer`, the tracer answer (400, `ThrottlingException`, request id of zeros, `Retry-After: 7`) is a `TransientMailException` with `retryAfter` 7 s and the exact message after one POST.
- The hygiene stub (address, ARN of account 123456789012, canonical-request look-alike, example key id and secret in body and request-id header) gives `SES SendEmail failed: HTTP 400, code MessageRejected, request-id -`.

## AWS documentation fetch

**Task 1 step 1, 2026-11-30, `curl`, all HTTP 200:** `CommonErrors.html` (16,062 bytes), `API_SendEmail.html` (38,014 bytes) and the restJson1 protocol page at smithy.io (78,711 bytes).

- CommonErrors lists AccessDeniedException 403, ExpiredTokenException 403, IncompleteSignature 403, InternalFailure 500, MalformedHttpRequestException 400, NotAuthorized 401, OptInRequired 403, RequestAbortedException 400, RequestEntityTooLargeException 413, RequestTimeoutException 408, ServiceUnavailable 503, ThrottlingException 400, UnknownOperationException 404, UnrecognizedClientException 403 and ValidationError 400.
- The SendEmail Errors section lists AccountSuspendedException 400, BadRequestException 400, LimitExceededException 400, MailFromDomainNotVerifiedException 400, MessageRejected 400, NotFoundException 404, SendingPausedException 400 and TooManyRequestsException 429.
- The Smithy page says clients MUST accept any one of the header `X-Amzn-Errortype`, a body field `__type` or a body field `code`, and sanitise by taking the part before the first colon, then the part after the first hash sign.

### Differences from the AWS documentation

None. Every name and status equals 10-RESEARCH.md "Mapping", so no row moved and 10-04 has nothing to copy into `docs/architecture.md` from the fetch. `InvalidSignatureException`, `SignatureDoesNotMatch` and `IncompleteSignatureException` are on neither the SES page nor the common errors page (hypotheses A1, they stay in the auth-required set); a wrong secret lands on auth-required either way through the 403 fallback.

## Task Commits

1. **Task 1: map SES errors to the three categories** - `47f85e7` (feat)
2. **Task 2: keep server text out of SES failure messages** - `3ab0e2a` (test)

TDD evidence: Task 1 red was 40 failures and 1 error of 41 invocations (everything was permanent or a status-only message), green on the first run after the implementation. Task 2's tests passed on Task 1's code; as the plan's guard mutation, the body text was temporarily appended to the message and `hygieneStubLeavesNoAddressArnOrCanonicalRequest` failed, then the change was reverted (not committed). Task 2 only added the class Javadoc sentence to `SesTransport`.

## Deviations from Plan

None - plan executed as written. Minor choices inside the plan's discretion:

- The plan's table-row test is one method with 26 invocations; the status fallback has 11 rows and one test method. `retryAfterIsReadAsSeconds` is one method with five sequential stubs instead of a parameterized one (same cases, fewer lines).
- `failure` became `private static` (it used no instance state).
- Task 2's `redirectIsNotFollowed` checks `/elsewhere` for both GET and POST.
- Fixed `{@link #failure}` to `{@code failure}` in the class Javadoc because `failure` is private.

## A3 for the STOP report (correctable default)

A 401 or 403 with no known error type is `AuthRequiredException`, not permanent. Reason: every documented 401 and 403 error is a credential or permission problem, so a stray 403 stops a run instead of failing one mail. It deviates from the SES-07 wording "other 4xx are permanent" and is the single `if (status == 401 || status == 403)` in `SesTransport.failure`. Plan 10-04 records it in `docs/architecture.md`.

## Known Stubs

None.

## Threat Flags

None beyond the plan's threat model. T-10-12 is proven by the hygiene stub and its mutation check, T-10-13 by one POST asserted for every row, fallback and network failure, T-10-14 by `redirectIsNotFollowed`. The interrupt branch (flag set again, message `SES SendEmail failed: interrupted`) is unchanged from 10-01 and written like `GraphTransport.post`; it is reviewed, not tested (backstop in the plan).

## Self-Check: PASSED

- Created and modified files exist: `SesErrorMappingTest.java`, `SesTransport.java`.
- Commits `47f85e7` and `3ab0e2a` are ancestors of `HEAD`; both carry the maintainer identity and the Co-Authored-By trailer.
- `SesTransport.java` has no `"message"` string and no logger.
