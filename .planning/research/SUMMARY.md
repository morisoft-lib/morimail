# Project Research Summary

**Project:** morimail, milestone v0.3.0 Amazon SES Support
**Domain:** Built-in Amazon SES v2 `SendEmail` transport (`ses`) with hand-written AWS Signature Version 4 on the JDK, plus sample CLI `transport=ses`
**Researched:** 2026-11-30
**Confidence:** MEDIUM overall (HIGH for the request shape, endpoint, signing name and limits; MEDIUM for the error mapping; real SES behaviour is unproven until the owner's live test)

## Executive Summary

Amazon SES v2 `SendEmail` is one JSON POST to `https://email.{region}.amazonaws.com/v2/email/outbound-emails`, authenticated with SigV4 under the signing name `ses`. The project's rules (Jackson is the only runtime dependency, no vendor SDK for a REST call) fit it well: the four researchers found no new dependency, no new build plugin and no version bump. The JDK provides HMAC-SHA256, SHA-256, `HttpClient` and `HexFormat`, and the signer is roughly 60 lines. The core needs no type changes; the only core edit is one line in `BuiltInTransports` and a generalised `ImportRulesTest` in the same commit.

The recommended approach is to mirror the Graph transport's shape (static signer with an injected `Instant`, one transport class, options map for credentials, `validate` for SES limits) with three deliberate differences. First, SES accepts HTML and text together as `multipart/alternative`, so no body is dropped. Second, the error mapping must read the error type (`X-Amzn-Errortype`, then `__type`, then `code`), not only the status, because SES returns `ThrottlingException` as HTTP 400. Third, the 40 MB message limit (after base64) and the 50-recipient cap are checked in `validate`, so the sample's pre-flight catches them before any send. Build the signer first and prove it against AWS's published SigV4 test vectors, then the transport against WireMock, then the sample, and stop at a checkpoint so the owner can run `LiveSesTest` before the error table and docs are frozen (the same precedent as Graph).

The main risks are all things offline tests cannot prove. A signature can pass every WireMock test and still fail against AWS (wrong signing name, a `host` value that differs from the wire, HTTP/2 behaviour). Several error rows are hypotheses: whether an unverified sender and an unverified sandbox recipient both arrive as `MessageRejected`, and whether `AccessDeniedException` should stop a campaign. Setup mistakes (region, sandbox, unverified identity) surface as send failures rather than configuration errors. Finally, SES error text names addresses and ARNs, so messages must carry only status, error type and request id, and a retry after a 5xx can send a second mail.

## Key Findings

### Recommended Stack (STACK.md)

No additions. Everything is in the JDK 17 or Jackson 2.23.0 (already the only runtime dependency):

- `java.net.http.HttpClient`: the POST, as in `GraphTransport`.
- `javax.crypto.Mac` (`HmacSHA256`) and `MessageDigest` (`SHA-256`): the signing key chain and payload hash. Both are mandatory in every Java SE implementation.
- `HexFormat` (lowercase hex), `DateTimeFormatter` with `Locale.ROOT` and UTC for `yyyyMMdd'T'HHmmss'Z'`.
- Jackson: build the body once to `byte[]`; `byte[]` attachment values serialise as plain base64 (no line breaks).

Verified request facts: method and path `POST /v2/email/outbound-emails`, no query string, `Content-Type: application/json`, signing name `ses` (not `email`, which is the endpoint prefix), region in the credential scope in lowercase, `x-amz-content-sha256` not needed (S3-only). Signed headers: `content-type;host;x-amz-date`, plus `x-amz-security-token` when a session token is given. Success is HTTP 200 with `{"MessageId": ...}`.

Test data: three cases from AWS's SigV4 test suite (`get-vanilla`, `post-x-www-form-urlencoded`, `post-sts-token/post-sts-header-before`) as inline known-answer values in JUnit. STACK.md's independent recomputation and PITFALLS.md's `curl --aws-sigv4` oracle agree on the values. No new test dependency; WireMock 3.13.2 stays.

### Expected Features (FEATURES.md)

**Must have (table stakes for v0.3.0):**
- `ses` `TransportProvider` registered in `BuiltInTransports`; rejects a non-null `TokenProvider` and never echoes option values.
- Options: `region` (required, validated as `[a-z0-9-]+`), `accessKeyId`, `secretAccessKey`, optional `sessionToken`, optional `baseUrl` (https, or http for loopback only).
- Body: `FromEmailAddress` with display name, `Destination` To/Cc/Bcc, `ReplyToAddresses`, `Content.Simple` with Subject, Html and Text, all `Charset: UTF-8`.
- Attachments: `ContentDisposition` `ATTACHMENT`, or `INLINE` with a bare `ContentId` when a content id is set; always `ContentTransferEncoding: BASE64`; explicit `ContentType`.
- Display-name formatter: bare address without a name; quoted string for ASCII names with specials; one RFC 2047 `=?UTF-8?B?...?=` word for non-ASCII names.
- `validate`: 40,000,000-byte estimate after base64, 50 recipients (To+Cc+Bcc), `FileName` at most 255, `ContentId` and `ContentType` at most 78, ASCII local parts and punycode domains; messages name files and limits, never addresses.
- Error mapping to the three categories (see Implications).
- Sample: `transport=ses` in `account.properties`, secrets by environment variable name, Graph files unchanged.
- `docs/ses-setup.md` (sandbox and identity first), owner-run `LiveSesTest` (tag `live`).

**Should have (differentiators):** HTML and text as multipart/alternative (free with SES, unlike Graph); attachments up to 40 MB (Graph is about 3 MiB each); pre-flight that rejects SES limits before the first send.

**Defer (v0.3.x or later):** `configurationSet` option (the same effect is available as an identity default, documented in the setup guide); display names on recipients (unverified for v2); reading `Retry-After` for SES (no documentation found); `FromEmailAddressIdentityArn`; credential chain, `AssumeRole`, token refresh; SMTP transport.

**Do not build:** `Content.Template`, `Raw` MIME, `SendBulkEmail`, custom `Headers`, `ListManagementOptions`, `EmailTags`, `ConfigurationOverrides`, `EndpointId` (needs SigV4a), local GetAccount or identity checks, retries inside the transport, a `TokenProvider` or any new interface for credentials, an SMTP fallback.

### Architecture Approach (ARCHITECTURE.md)

No core type changes: `MailTransport`, `MailMessage`, `Attachment`, `MailAddress`, `MailAccount`, `Mailer` and `TransportProvider` already carry what SES needs (`TokenProvider` is nullable by contract). The `ses` package is independent of `graph` and `entra`, and copies the small helpers (`Retry-After` seconds, https-or-loopback check, `clean`) rather than sharing them.

**Major components:**
1. `SesTransportProvider` (public final): parses and checks options, rejects non-null `auth`, returns a transport. Thread-safety sentence in Javadoc (`PublicTypesDocumentThreadSafetyTest` scans it).
2. `SesTransport` (package-private final): `validate`, JSON body, HTTP call, status and error-type mapping; no mutable state; no `toString`; not a record (a record would print the secret).
3. `SigV4` (package-private final, one static method): `sign(accessKeyId, secretKey, sessionToken, region, uri, body, Instant now)` returns the headers to set; the time is a parameter, so tests need no clock interface.
4. `BuiltInTransports` (one line) and `ImportRulesTest` / `TransportRegistryTest` (generalised in the same commit; the rule must be seen red once before it is trusted).
5. Sample: `AccountFile` (new `transport` key defaulting to `graph`, SES keys, per-transport required keys), `SerialMail.mailer` (branch on transport; `baseUrl` replaces `graphBaseUrl`); `SendCommand`, `Campaign` and `Journal` unchanged.

**Key patterns:** static signer with injected time; copy small lines instead of sharing code between transports; key-only configuration errors (name the option, never the value); sign per send (never cache a signature, since retries must re-sign with a fresh date).

### Critical Pitfalls (PITFALLS.md)

1. **Graph's status-class error table copied onto SES.** Throttling arrives as 400 `ThrottlingException`; 403 is not always a sender problem (signature and token errors are credential problems); 404 means a missing resource or wrong path, not a missing mailbox. *Avoid:* map by error type first, status class as fallback; one WireMock stub per table row.
2. **Signature valid in WireMock, rejected by AWS.** Traps: signing name `email` instead of `ses`; `host` signed without the `:port` the JDK sends; a hand-set `Host` header (throws); signing hop-by-hop headers; re-serialising the body between hash and send; wrong date format or locale. *Avoid:* published known-answer vectors plus a `curl --aws-sigv4` oracle, a wire-level assertion that the signed `host` equals the received `Host`, `BodyPublishers.ofByteArray` over the hashed array.
3. **Error text leaks.** Unverified-identity text lists sender and recipient addresses; IAM messages name ARNs and account ids; signature messages can quote the canonical request. *Avoid:* message carries status, cleaned error type and request id only; a test with an address, an ARN and a canonical-request look-alike in the stub body.
4. **Attachments and text encoding.** Omitting `ContentTransferEncoding: BASE64` risks corrupted binaries (the documented default is `SEVEN_BIT`); omitting `Charset: UTF-8` garbles umlauts and `€`; adding angle brackets to `ContentId` produces `<<id>>`. *Avoid:* always send BASE64 and UTF-8; bare content ids; tests with bytes above 0x7F.
5. **Throttling and retries.** Daily quota ("Daily message quota exceeded") does not clear in the sample's retry window; a 5xx or timeout after acceptance can send a duplicate with a new `MessageId` (SES has no idempotency token). *Avoid:* transient mapping by name; document at-least-once; no retries in the library.
6. **Sandbox, region and identity look like send failures.** New accounts can only send to verified addresses, at 200 per day and 1 per second; identities are verified per region; an unknown region gives a DNS failure that the sample would retry four times per row. *Avoid:* required and validated `region`; `ses-setup.md` leads with region, sandbox and identity, then IAM.

## Where the Research Disagrees (owner to resolve)

| Topic | What the files say | Recommendation |
|-------|--------------------|----------------|
| `AccessDeniedException` (403) | STACK and FEATURES: `AuthRequiredException`. ARCHITECTURE and PITFALLS: `SenderRejectedException` (the IAM grant on the identity is missing); PITFALLS calls it an owner decision. | `SenderRejectedException`: it names the missing grant on the identity and stops the run with the same exit code either way. Reversible after the live test. |
| `MessageRejected` (400) | ARCHITECTURE and STACK: always `PermanentMailException` (it also covers a sandbox recipient and a refused file type, so the run continues). FEATURES: `SenderRejectedException` for "not verified". PITFALLS: `SenderRejectedException` when the message contains "not verified". | Permanent by error name. Reading the message text to choose a category conflicts with the "never read the `message` field" rule in ARCHITECTURE and PITFALLS. Decide after the live test shows what SES returns for an unverified sender and an unverified recipient. |
| Daily-quota throttle | PITFALLS: classify the phrase "Daily message quota exceeded" as permanent so the sample stops early. FEATURES and ARCHITECTURE: transient for all throttles. | Transient by error name (no text matching); document the daily-quota cost in `ses-setup.md`. Owner decision. |
| Blocked attachment extensions in `validate` | FEATURES and PITFALLS: include the 90-extension list (case-insensitive, last extension); ARCHITECTURE: leave it out on Rule 0, let SES answer `MessageRejected`. | Include it: one constant, and it turns a per-recipient failure into one pre-flight failure. The list can go stale; keep it verbatim and dated. Owner decision (Rule 0 weighs against it). |
| `baseUrl` visibility | ARCHITECTURE: public option, like Graph's. PITFALLS: package-private or undocumented, never in `ses-setup.md`. The sample's end-to-end test lives in another module, which needs it to be public. | Public option with the Graph rule (https, or loopback http), not mentioned in `ses-setup.md`. A public `baseUrl` can send credentials to any https host, which is accepted for consistency with Graph. Owner decision. |
| HTTP/2 | STACK: keep the JDK default (ALPN falls back to HTTP/1.1). PITFALLS: force `HTTP_1_1` so the signed `host` matches the wire exactly. | Force `HTTP_1_1`: one line, costs nothing for one POST, removes an unverified variable. |
| Clock skew window | STACK: about 5 minutes (MEDIUM, from a search summary). ARCHITECTURE: about 15 minutes. PITFALLS: 15 minutes is the S3 value, not verified for SES. | Put no number in code or messages; say "check the system clock" in the hint and the setup guide. |
| Credentials in the sample file | ARCHITECTURE: `accessKeyId` as a literal in `account.properties`, only the secret by environment variable name. PITFALLS: all three credential values resolved from environment variables. | Literal key id (it is not secret, as with Entra's `clientId`), secret and token by variable name. Owner decision. |
| Request-id and error headers | ARCHITECTURE and PITFALLS: `x-amzn-RequestId`, `x-amzn-ErrorType` (MEDIUM). STACK: the same header by the restJson1 rule (HIGH). | Same header names (HTTP names are case-insensitive); keep the body fallback; confirm on the first live response. |
| Size estimate | ARCHITECTURE: base64 x 78/76 plus body plus allowance. PITFALLS: raw x 1.368 plus body. FEATURES: sum of base64 sizes plus body plus fixed allowance. | Use the FEATURES form (sum of base64 plus bodies plus allowance) against 40,000,000. It is the conservative reading and is probed in the live test. |

## Implications for Roadmap

Suggested phase structure (matches the ARCHITECTURE build order; the owner may merge phases 1 to 3 into one, as stated there):

### Phase 1: SigV4 signer
**Rationale:** no dependencies; everything else needs a correct signature, and the published vectors are the only offline oracle.
**Delivers:** `SigV4.sign` (static, time as parameter), unit tests with `get-vanilla`, POST-with-body and session-token vectors (Apache-2.0 AWS suite, values independently recomputed), a `curl --aws-sigv4` cross-check recorded in the phase notes, a test that blank or absent tokens add no header.
**Uses:** JDK `Mac`, `MessageDigest`, `HexFormat`, `DateTimeFormatter`.
**Avoids:** Pitfall 2 (signing faults), Pitfall 5 (token handling).

### Phase 2: Provider, options, registry, guard rails
**Rationale:** the registry line and the import-rule change must land together; `find("ses")` must work before the transport can be wired.
**Delivers:** `SesTransportProvider` with option checks (unknown key, wrong type, whitespace or control characters, region pattern, non-null `auth` rejected, no value in any message); `BuiltInTransports` line; `ImportRulesTest` and `TransportRegistryTest` generalised and seen red once; `PublicTypesDocumentThreadSafetyTest` satisfied.
**Avoids:** Pitfall 6 (region), Pitfall 16 (credential leak in messages).

### Phase 3: Transport (body, validate, errors, WireMock)
**Rationale:** the largest unit; error mapping and body rules are the new design work. Stop here at the checkpoint.
**Delivers:** `SesTransport`: JSON body (text and html together, `Charset: UTF-8`, attachments, inline images), display-name formatter, `validate` (limits, extensions if accepted), HTTP call with `HTTP_1_1` and the Graph timeouts, status and error-type mapping with a WireMock stub per table row, `Retry-After` seconds, no secret or address in any message; `LiveSesTest` written. Owner runs `LiveSesTest` here.
**Addresses:** all table-stakes features in FEATURES.md except the sample and docs.
**Avoids:** Pitfalls 1, 3, 4 (encoding), 5, 7, 8, 9, 11, 13 (both bodies), 14 (body shape).

### Phase 4: Sample CLI `transport=ses`
**Rationale:** depends on a working provider; the pre-flight already calls `validate` for every row, so limits come for free.
**Delivers:** `AccountFile` per-transport key rules (Graph files unchanged), `SerialMail.mailer` branch with environment variable reads and a missing-variable message naming the variable, example and dev account files, `.env.sample` entries, `SesEndToEndTest` (five rows, rerun sends nothing, 429 retried, 403 stops with exit 3, secret and key id absent from all output).
**Avoids:** Pitfall 17 (environment secrets).

### Phase 5: Docs, spec and live-status correction
**Rationale:** the error table and setup guide should be written from live behaviour, so this phase follows the owner's run.
**Delivers:** `docs/ses-setup.md` (region, sandbox and recipients, production access, then the minimal IAM policy with `123456789012`, clock-skew and at-least-once notes); spec section with a live-status column; `docs/architecture.md` rows noting differences from AWS documentation (as the project does for Entra and Graph); README snippet; corrections to the error table and limits from the live run; hygiene scan for real values.

### Phase Ordering Rationale
- The signer is first because every other test depends on a correct signature, and it has no dependencies.
- Registry and guard rails sit before the transport so the package boundary is enforced while the code is written.
- The checkpoint after Phase 3 follows the Graph precedent: the error table and the size estimate are cheap to correct before the docs are frozen.
- The sample follows the transport because it is only a wiring change plus pre-flight behaviour that already exists.

### Research Flags

Phases likely needing deeper research or a live check during planning:
- **Phase 3:** error rows (`MessageRejected` variants, `AccessDeniedException`), display-name handling for non-ASCII and `ContentId` length, inline rendering in mail clients. Most of this can only be settled by the owner's live run; plan for a correction pass.
- **Phase 5:** the minimal IAM policy resource format and action names (read the IAM actions page for SES when writing `ses-setup.md`; not retrieved in research).

Phases with standard, well-documented patterns (skip research-phase):
- **Phase 1:** AWS SigV4 test vectors and the algorithm are fully specified.
- **Phase 2:** mirrors `GraphTransportProvider` and the existing registry tests.
- **Phase 4:** mirrors the Graph sample path and existing `secretEnv` wording.

## Confidence Assessment

| Area | Confidence | Notes |
|------|------------|-------|
| Stack | HIGH | Endpoint, path, signing name, headers and JSON shape from AWS docs and two AWS-owned service models; signer values reproduced independently. Real AWS acceptance not yet seen. |
| Features | MEDIUM | Request shape and limits are HIGH; error-to-category mapping and inline rendering are MEDIUM (documented names, no live response). Blocked-extension behaviour undocumented. |
| Architecture | HIGH | Integration points read from the existing code; no core change needed. Error table is a hypothesis to correct after the live test. |
| Pitfalls | MEDIUM | SigV4 and encoding traps are HIGH (official docs and a local oracle); real SES response bodies, request-id header presence and the daily-quota error name are MEDIUM or unverified. |

**Overall confidence:** MEDIUM. The protocol facts are solid; the error table, size boundary and inline rendering are not proven until the owner runs `LiveSesTest`.

### Gaps to Address

- **`MessageRejected` sender versus recipient:** the live test sends to an unverified recipient in the sandbox and from an unverified sender, and records the error type and status of each; then fix the table.
- **`AccessDeniedException` category:** settled by the live test with a deliberately missing IAM grant (same test run).
- **Daily-quota error name in v2:** docs conflict (`TooManyRequestsException` 429 in SendEmail; `ThrottlingException` on the quotas page). Record which one the live account returns.
- **40 MB boundary:** decimal or binary, and whether the HTTP request has a smaller cap (`RequestEntityTooLargeException` 413). Probe just below and just above in the live test.
- **`ContentId` form for inline images:** bare or with angle brackets on the wire (docs silent). Confirm the image renders in Outlook and Gmail; one third-party test saw `Content-Disposition: attachment` on the image part.
- **Unicode in subject and display name:** `Charset: UTF-8` on the subject is probably right but the `Message` page says 7-bit; prove with an umlaut subject and a display name with an umlaut.
- **Display names on recipients:** unverified for v2; send bare recipient addresses until the live test says otherwise.
- **Unsupported extension list:** the AWS page was not retrievable in full by the researchers; take the list from the live AWS page when writing the constant, not from memory.
- **Clock-skew tolerance:** unknown for SES; no number in code.
- **HTTP/2 behaviour of the SES endpoint:** avoided by forcing HTTP/1.1; confirm nothing changes live.
- **IAM action and resource format:** read the SES IAM actions page when writing `ses-setup.md`.
- **Request-id and error-type headers:** confirm the names on the first live response; keep the body fallback.
- **Repository hygiene:** the example key id in docs must be AWS's documented example (`AKIAIOSFODNN7EXAMPLE` or `AKIDEXAMPLE`), never a real key; account ids `123456789012`.

### Owner decisions (with recommendation)

1. `AccessDeniedException` category: `SenderRejectedException` (recommended) or `AuthRequiredException`.
2. `MessageRejected` category: permanent by name (recommended, pending the live test), or split by reading the message text.
3. Daily-quota throttle: transient by name (recommended) or permanent by text match.
4. Blocked-extension list in `validate`: include (recommended) or leave out per Rule 0.
5. `baseUrl` visibility: public like Graph (recommended), or package-private.
6. HTTP/2: force `HTTP_1_1` (recommended) or keep the default.
7. `accessKeyId` in the sample file: literal (recommended) or environment variable.
8. Checkpoint after Phase 3 before docs and sample (recommended, as for Graph).
9. Credentials as opaque options, with no new interface (confirmed by the owner on 2026-11-30 and consistent with all four files).

### Live-test open questions (owner runs `LiveSesTest`)

1. Plain send: `MessageId` returned, mail arrives, HTML and text both present in the received message.
2. Umlaut subject and an umlaut display name in `FromEmailAddress`: how the client shows them.
3. Regular binary PDF attachment: opens correctly (checks `ContentTransferEncoding: BASE64`).
4. Inline image with a bare `ContentId`: renders inline in Outlook and in Gmail.
5. Error answers for: unverified sender; unverified recipient in the sandbox; wrong or missing IAM grant; wrong access key; expired session token (if a temporary credential is used); signature with a skewed clock if easy to produce.
6. Size boundary: a message just below and just above 40,000,000 bytes after base64.
7. Whether `Retry-After` and `x-amzn-RequestId` headers appear on any response.
8. Daily-quota and rate-limit error names (only if the test can reach them without a long wait; otherwise record as open).

## Sources

### Primary (HIGH confidence)
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html: method, path, body, response, error list
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html, API_Content.html, API_Destination.html, API_Message.html, API_Body.html: field constraints, charset, ASCII rules
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html: common error types and statuses
- https://docs.aws.amazon.com/ses/latest/dg/quotas.html: 40 MB after base64, 50 recipients, 500 MIME parts, sandbox limits
- https://docs.aws.amazon.com/ses/latest/dg/attachments.html: two-stage encoding, examples, unsupported extensions
- https://docs.aws.amazon.com/general/latest/gr/ses.html: endpoint hosts, FIPS and dual-stack forms
- https://docs.aws.amazon.com/ses/latest/dg/troubleshoot-error-messages.html, manage-sending-quotas-errors.html, request-production-access.html: error texts, quota errors, sandbox
- https://docs.aws.amazon.com/IAM/latest/UserGuide/create-signed-request.html, reference_sigv-troubleshooting.html: canonical request, session token rule, scope errors
- https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html: error type header, `__type`, `code`, sanitisation
- botocore `sesv2` and aws-sdk-java-v2 `sesv2` service models: signing name `ses`, endpoint prefix `email`, exception statuses
- AWS Signature Version 4 test suite (`get-vanilla`, `post-x-www-form-urlencoded`, `post-sts-token/post-sts-header-before`): values independently recomputed in research

### Secondary (MEDIUM confidence)
- Local experiments in research: JDK 21 `HttpClient` restricted `Host` header and port behaviour; `curl --aws-sigv4` against a local listener matching a hand-written signer
- https://dev.classmethod.jp/articles/ses-attachments-sending-apis/: `BASE64` in practice, inline part quirks (single third-party test, LOW as a source)
- https://aws.amazon.com/premiumsupport/knowledge-center/ses-554-400-message-rejected-error/: `MessageRejected` as 400

### Tertiary (LOW confidence, needs validation)
- Clock-skew figures (5 or 15 minutes) for SES: not on a page read in research
- Whether SES encodes raw UTF-8 display names itself: undocumented
- Whether `Retry-After` is ever sent by SES: undocumented

---
*Research completed: 2026-11-30*
*Ready for roadmap: yes, with the owner decisions above resolved or accepted as recommended*
