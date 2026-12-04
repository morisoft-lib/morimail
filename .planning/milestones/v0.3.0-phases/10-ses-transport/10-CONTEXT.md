# Phase 10: SES Transport - Context

**Gathered:** 2026-11-30
**Status:** Ready for planning

<domain>
## Phase Boundary

This phase adds a second built-in transport, `ses`, in a new package `de.morisoft.morimail.ses`. It includes:
- an AWS Signature V4 signer that uses JDK crypto only and is proven against AWS's published test vectors
- credentials passed as opaque account options
- one SES v2 `SendEmail` call per mail, carrying HTML and text, attachments and inline images
- the SES limits, checked in `validate`
- the mapping of SES errors to transient, permanent, auth-required and sender-rejected
- `LiveSesTest` for the owner

Everything is proven offline against WireMock. The phase ends at a hard STOP so the owner can run the live test.

Not in this phase: the sample CLI (Phase 11), docs and `ses-setup.md` (Phase 12), and corrections from the live run (Phase 11 or an inserted 10.1). The scope is fixed by ROADMAP.md Phase 10 and requirements SIGV-01..03 and SES-01..09.

</domain>

<decisions>
## Implementation Decisions

### Carried forward (settled before this discussion; do not re-ask)
- The REQUIREMENTS.md defaults 1 to 8 from 2026-11-30 apply. Each can be corrected after the live test:
  - `AccessDeniedException` → `SenderRejectedException`
  - `MessageRejected` → permanent, by error name only, without reading the message text
  - throttling (the daily quota included) → transient, by error name
  - the blocked extensions are one dated constant in `validate`
  - `baseUrl` is a public option: https, or http for loopback only, the same as Graph
  - the `HttpClient` is forced to HTTP/1.1
  - the phase stops after the transport
- Credentials travel in the opaque options map (`region`, `accessKeyId`, `secretAccessKey`, optional `sessionToken`). There is no `TokenProvider` and no new interface, as confirmed by the owner on 2026-11-30.
- Recipients are sent as bare addresses. Display names on recipients are deferred (SESF-02).
- Live-only questions get no speculative fallback in code: the error rows, the non-ASCII display name, the wire form of the content ID and inline rendering.

### LiveSesTest scope
- **D-01:** `LiveSesTest` has tag `live` and runs with `-Plive`. Its environment variables follow LiveGraphTest's `MORIMAIL_DEV_*` naming, with an `SES_` infix (for example `MORIMAIL_DEV_SES_REGION`, `MORIMAIL_DEV_SES_ACCESS_KEY_ID`, `MORIMAIL_DEV_SES_SECRET_ACCESS_KEY`, `MORIMAIL_DEV_SES_SESSION_TOKEN`, `MORIMAIL_DEV_SES_FROM`, `MORIMAIL_DEV_SES_TO`). The exact names are the planner's choice and are documented in the test's Javadoc.
- **D-02:** It always runs the four send cases: a plain send; an umlaut subject and display name; a PDF attachment; an inline image.
- **D-03:** It always runs one negative case: a wrong secret key. The test changes the secret itself, so no extra setup is needed. The case asserts `AuthRequiredException` and records the status, error type and request id.
- **D-04:** Two negative cases are optional and run only when their environment variable is set. `MORIMAIL_DEV_SES_UNVERIFIED_FROM` sends from an unverified sender and records the category, status and error type. `MORIMAIL_DEV_SES_SIZE_PROBE` sends a mail just below the 40,000,000-byte estimate. This is the same pattern as LiveGraphTest's optional `OUT_OF_SCOPE_FROM` and `BIG_ATTACHMENT`.
- **D-05:** The test prints nothing secret, so its output can go straight into the owner's sanitised report. It prints no key, signature, account ID or ARN. Addresses appear only where the owner supplied them.

### Error types not named in SES-07
- **D-06:** These rows are mapped by meaning, as hypotheses the live test will correct:
  - `TooManyRequestsException` and `LimitExceededException` are throttling names, so transient, with `retryAfter` when SES sends `Retry-After`.
  - `MailFromDomainNotVerifiedException` is sender-rejected, because every mail from that sender would fail.
  - `NotFoundException`, `BadRequestException` and any other 4xx are permanent.
- **D-07:** Each of these rows gets its own WireMock stub, like the rows SES-07 names.

### Blocked-extension list
- **D-08:** The executor fetches the list of unsupported attachment extensions from the live AWS page (`https://docs.aws.amazon.com/ses/latest/dg/attachments.html`). It is stored as one constant, copied verbatim, dated and with a source comment. The check is case-insensitive on the last extension.
- **D-09:** If the page cannot be fetched or the list looks incomplete, the executor **stops and asks the owner** to paste the list. It does not ship a partial list and does not drop the check silently.

### Claude's Discretion (mechanics; recorded as correctable)
- **Signer:** a package-private static class (for example `SigV4`) in `de.morisoft.morimail.ses`, taking an injected `Instant` like the Graph JWT code. A separate class is justified because the known-answer vectors test it on its own. No interface.
- **Size estimate:** built like Graph's `validate`. Every attachment and inline image counts as base64, the text and HTML bodies count in full, and a fixed allowance covers headers and JSON. The total is checked against 40,000,000 bytes. The message names the limit and the file, never an address.
- **Region check:** a plain pattern for standard region names (for example `eu-central-1`). FIPS and dual-stack hosts are reachable through `baseUrl`, not through the region.
- **Timeouts and redirects:** the same as Graph (10 s to connect, 30 s per request, `Redirect.NEVER`), plus `HTTP_1_1`.
- **Order (from research):** the signer first, as the tracer. Then the built-in list line together with the import-rule test, which must be seen red once before it is trusted. Then the body, `validate` and the error table. `LiveSesTest` and the gate come last.

</decisions>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Scope and requirements
- `.planning/ROADMAP.md` § Phase 10: the goal, the 5 success criteria, planning notes and the STOP checkpoint contents
- `.planning/REQUIREMENTS.md`: SIGV-01..03, SES-01..09, "Defaults settled at requirement time" 1-8, Out of Scope
- `docs/spec.md`: the binding spec; section 11 holds the working rules (Rule 0, the public-repo hygiene, no live sends)
- `CLAUDE.md`, `.claude/CLAUDE.md`: project rules (thread-safety Javadoc, logging limits, identity, `mvn verify` offline)

### Research (v0.3.0)
- `.planning/research/SUMMARY.md`: recommended approach, gaps, owner decisions, live-test open questions, AWS doc URLs
- `.planning/research/ARCHITECTURE.md`: integration points and build order
- `.planning/research/PITFALLS.md`: SigV4 and encoding traps, `Host` header behaviour of the JDK `HttpClient`, error sanitisation
- `.planning/research/STACK.md`, `.planning/research/FEATURES.md`: request shape, limits, error statuses

### External (read the live page before coding against it; CLAUDE.md rule)
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html and the linked Content/Attachment/Destination/Message pages
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html
- https://docs.aws.amazon.com/ses/latest/dg/quotas.html and https://docs.aws.amazon.com/ses/latest/dg/attachments.html (the blocked-extension list, D-08/D-09)
- https://docs.aws.amazon.com/IAM/latest/UserGuide/create-signed-request.html and the AWS SigV4 test suite (`get-vanilla`, `post-x-www-form-urlencoded`, `post-sts-token/post-sts-header-before`)
- Any difference from the spec is noted in `docs/architecture.md`, as the CLAUDE.md rule requires

</canonical_refs>

<code_context>
## Existing Code Insights

### Reusable Assets
- `morimail/src/main/java/de/morisoft/morimail/graph/GraphTransport.java`: the model for the transport. It shows the `HttpClient` builder with timeouts and `Redirect.NEVER`, `validate` with the base64 size estimate (`base64Size`, `JSON_ALLOWANCE`), `retryAfter(HttpHeaders)`, the bounded and cleaned error text (`MAX_ERROR_TEXT`, `MAX_CLEAN_INPUT`), and how a failure is turned into an exception.
- `morimail/src/main/java/de/morisoft/morimail/graph/GraphTransportProvider.java`: the model for option parsing. It switches on the key, rejects an unknown key with a "known options: ..." message, and checks `baseUrl` with `checkedBaseUrl` (https, or http for localhost).
- `morimail/src/test/java/de/morisoft/morimail/LiveGraphTest.java`: the model for `LiveSesTest`, with the `env()` helper, the `MORIMAIL_DEV_*` names and the optional cases.
- `morimail/src/test/java/de/morisoft/morimail/SendThroughGraphTest.java` and `graph/` tests: the model for the WireMock tests.

### Established Patterns
- The exception hierarchy lives in core: `TransientMailException` (with `retryAfter`), `PermanentMailException`, `AuthRequiredException`, `SenderRejectedException` and `InvalidMailException` (thrown by `validate`).
- `PublicTypesDocumentThreadSafetyTest` enforces the thread-safety Javadoc on public types.
- `ImportRulesTest` enforces the package boundaries. Here it is generalised so `ses` stays apart from `graph` and `entra`.

### Integration Points
- `morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java`: add `new SesTransportProvider()` to `providers()`. This is the only core change besides the import-rule test.

</code_context>

<specifics>
## Specific Ideas

- Use AWS's documented example values only (`AKIDEXAMPLE` / `AKIAIOSFODNN7EXAMPLE`, account `123456789012`). Never use real keys, ARNs or addresses in fixtures.
- The STOP report contents are listed in ROADMAP.md Phase 10. `LiveSesTest` output should map onto that list directly.

</specifics>

<deferred>
## Deferred Ideas

- SESF-01 `configurationSet` option, SESF-02 recipient display names, SESF-03 AWS credential chain (already tracked in REQUIREMENTS.md Future Requirements).
- Live-test corrections to the error table, the limits, the content-ID form and the display-name encoding go to Phase 11 (or an inserted 10.1).

</deferred>

---

*Phase: 10-ses-transport*
*Context gathered: 2026-11-30*
