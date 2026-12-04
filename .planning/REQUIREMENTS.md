# Requirements: morimail

**Defined:** 2026-11-30
**Milestone:** v0.3.0 Amazon SES Support
**Core Value:** A consumer can send one templated mail with attachments through Microsoft Graph as an Entra app, using only the JDK and Jackson, and get back a clear error category (transient / permanent / auth-required) that tells them what to do next. v0.3.0 extends this to Amazon SES by changing only the account.

## v0.3.0 Requirements

Requirements for this milestone. Each maps to exactly one roadmap phase. Research: `.planning/research/SUMMARY.md`.

### Signing (SIGV)

- [x] **SIGV-01**: Every SES request is signed with AWS Signature V4 (signing name `ses`, the account's region) using JDK crypto only; the signer reproduces AWS's published SigV4 test-suite signatures offline
- [x] **SIGV-02**: A session token, when given, is sent and signed as `x-amz-security-token`; an absent or blank token adds no header
- [x] **SIGV-03**: The signed `host` equals the host and port the JDK `HttpClient` actually sends, proven against WireMock on a random port

### SES transport (SES)

- [x] **SES-01**: A consumer builds an account with transport `ses` and options `region`, `accessKeyId`, `secretAccessKey` and optional `sessionToken`, with no `TokenProvider`; `ses` resolves from the built-in list with no `ServiceLoader` entry
- [x] **SES-02**: Bad options (missing or unknown key, malformed region, non-null auth) fail at account build with a message naming the key, never its value
- [x] **SES-03**: A mail is sent as one SES v2 `SendEmail` call with the sender and its display name (RFC 2047 encoded-word for non-ASCII names), To, Cc, Bcc, Reply-To and a UTF-8 subject
- [x] **SES-04**: When a mail has both HTML and text, the recipient gets both as alternatives (not HTML only, unlike Graph)
- [x] **SES-05**: File attachments arrive intact (BASE64 `ATTACHMENT` parts); inline images arrive as `INLINE` parts whose bare content ID resolves the `cid:` references in the HTML
- [x] **SES-06**: `validate` rejects, before any request: an estimated size above 40,000,000 bytes after base64, more than 50 recipients (To+Cc+Bcc), a file name over 255 characters, a content ID or content type over 78 characters, a non-ASCII local part, and a file extension SES blocks; messages name the file and the limit, never an address
- [x] **SES-07**: Errors map by SES error type first (`x-amzn-ErrorType`, then `__type`, then `code`), status class as fallback: throttling, 5xx and network failures are transient (with `retryAfter` when SES sends `Retry-After`); bad or expired credentials, signature errors, sending paused and account suspended are auth-required; `AccessDeniedException` is sender-rejected; a 401 or 403 with no known error type is auth-required (owner decision A3 of 2026-12-01: such an answer means the credentials need attention); `MessageRejected` and any other 4xx are permanent
- [x] **SES-08**: Failure messages carry only the HTTP status, the cleaned error type and the request id; no secret, signature, address, ARN or account id
- [x] **SES-09**: The SES transport and provider are safe for concurrent use and say so in Javadoc; the core, `graph` and `entra` packages are unchanged apart from the built-in list line, the import-rule test and `TransportRegistryTest`, which checks the new built-in; `mvn verify` stays green offline

### Sample CLI (CLI)

- [x] **CLI-19**: An `account.properties` with `transport=ses` (`region`, literal `accessKeyId`, `secretAccessKeyEnv`, optional `sessionTokenEnv`) sends a campaign through SES; existing Graph account files work unchanged (no `transport` key means `graph`)
- [x] **CLI-20**: A missing environment variable or a bad SES key stops the run in pre-flight with exit 2, naming the key or variable and never a value; SES limit violations from `validate` are reported in pre-flight
- [x] **CLI-21**: An end-to-end WireMock test sends the example campaign through SES (rerun sends nothing, a transient failure is retried, an auth failure exits 3, no secret in any output); example and dev SES account files and `.env.sample` entries ship

### Docs (DOCS)

- [x] **DOCS-08**: `docs/ses-setup.md` takes the owner from an empty AWS account to a sent campaign: region, identity verification, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set on the identity, at-least-once note
- [x] **DOCS-09**: The spec, `docs/architecture.md` and the README describe the SES transport, including the error table with a live-status column and any deviations from the AWS documentation

### Live test (TEST)

- [x] **TEST-04**: The owner can run `LiveSesTest` (tag `live`, `-Plive`) covering a plain send, an umlaut subject and display name, a PDF attachment and an inline image; after the owner's run, the error table and limits are corrected from the live results

## Defaults settled at requirement time (correctable)

Recommended by research and accepted by the owner on 2026-11-30; all reversible after the live test:

1. `AccessDeniedException` maps to `SenderRejectedException`.
2. `MessageRejected` maps to permanent by error name; no message-text matching.
3. Throttling (including the daily quota) maps to transient by error name; the daily-quota cost is documented in `ses-setup.md`.
4. SES's blocked attachment extensions are checked in `validate` (one dated constant, taken from the live AWS page).
5. `baseUrl` is a public option like Graph's (https, or http for loopback only), not mentioned in `ses-setup.md`.
6. The SES `HttpClient` is forced to HTTP/1.1.
7. The sample's `accessKeyId` is a literal in `account.properties`; the secret and session token come from named environment variables.
8. Checkpoint: stop after the transport phase so the owner can run `LiveSesTest` before the sample and docs are written.

## Future Requirements

Deferred. Tracked but not in this roadmap.

- **SESF-01**: `configurationSet` option on the SES transport (today: set a default configuration set on the identity)
- **SESF-02**: Display names on SES recipient addresses (unverified for v2)
- **SESF-03**: AWS credential chain (environment, `~/.aws` profiles, SSO, EC2/ECS roles, AssumeRole with refresh)
- **LATER**: SMTP and Gmail transports

## Out of Scope

| Feature | Reason |
|---------|--------|
| AWS SDK, SES v1 API, SES SMTP endpoint | No new dependency; v2 REST with hand-written SigV4 does the job (spec §2) |
| `Raw` MIME content, `Template` content, `SendBulkEmail` | Simple content carries the whole model; the library sends one mail |
| Email tags, custom headers, list management, `ConfigurationOverrides`, `EndpointId` | Not asked for; `EndpointId` would need SigV4a |
| Retries inside the transport | Retries belong to the consumer (spec §1); the sample already retries |
| Local identity, sandbox or quota checks (`GetAccount`) | SES enforces them on the server, as Exchange does for Graph |
| A `TokenProvider` or new interface for AWS credentials | Rule 0: credentials travel in the opaque options map |

## Traceability

Which phases cover which requirements. Filled by the roadmapper.

| Requirement | Phase | Status |
|-------------|-------|--------|
| SIGV-01 | Phase 10 | Complete |
| SIGV-02 | Phase 10 | Complete |
| SIGV-03 | Phase 10 | Complete |
| SES-01 | Phase 10 | Complete |
| SES-02 | Phase 10 | Complete |
| SES-03 | Phase 10 | Complete |
| SES-04 | Phase 10 | Complete |
| SES-05 | Phase 10 | Complete |
| SES-06 | Phase 10 | Complete |
| SES-07 | Phase 10 | Complete |
| SES-08 | Phase 10 | Complete |
| SES-09 | Phase 10 | Complete |
| CLI-19 | Phase 11 | Complete |
| CLI-20 | Phase 11 | Complete |
| CLI-21 | Phase 11 | Complete |
| DOCS-08 | Phase 12 | Complete |
| DOCS-09 | Phase 12 | Complete |
| TEST-04 | Phase 11 | Complete |

**Coverage:**
- v0.3.0 requirements: 18 total (first counted as 17; the list holds 18 IDs)
- Mapped to phases: 18
- Unmapped: 0 ✓
- Phase 10: 12 (SIGV-01..03, SES-01..09); Phase 11: 4 (TEST-04, CLI-19..21); Phase 12: 2 (DOCS-08, DOCS-09)
- TEST-04 is closed in Phase 11, after the owner's live run; Phase 10 writes `LiveSesTest` for the hard stop

---
*Requirements defined: 2026-11-30*
*Last updated: 2026-11-30 after roadmap creation (traceability filled)*
