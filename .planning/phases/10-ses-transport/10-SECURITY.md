---
phase: "10"
slug: "ses-transport"
status: verified
# threats_open = count of OPEN threats at or above workflow.security_block_on severity (the blocking gate)
threats_open: 0
asvs_level: 1
created: "2026-11-30"
---

# Phase 10 — Security

> Per-phase security contract: threat register, accepted risks, and audit trail.

---

## Trust Boundaries

| Boundary | Description | Data Crossing |
|----------|-------------|---------------|
| Account options to the ses provider | region, key id, secret, token and baseUrl come from the consumer's configuration | AWS credentials (secret) |
| Library to Amazon SES (or the configured baseUrl) | a signed request crosses the network | access key id, optional session token, mail content |
| Mail content to the SES request | names, addresses, subject, bodies and files become JSON fields and MIME headers | personal data |
| SES answer to the failure message | status, headers and body are untrusted network text | error type, request id, free text |
| Validate and failure messages to logs, journal and console | a message is printed and stored | must hold no address, ARN, account or credential |
| Owner's AWS credentials to LiveSesTest | read from `MORIMAIL_DEV_SES_*` environment variables on the owner's machine only | AWS credentials (secret) |
| Workspace to the public repository | sources, tests, docs and commits are public and permanent | must hold only documented example values |

---

## Threat Register

| Threat ID | Category | Component | Severity | Disposition | Mitigation | Status |
|-----------|----------|-----------|----------|-------------|------------|--------|
| T-10-01 | Information disclosure | SesTransportProvider messages, SesTransport toString | high | mitigate | No logger and no `toString` override in `ses/*.java`; `SesAccountTest` asserts no option value in any message (lines 57, 67) and no key id, secret or token in `toString` (line 193) | closed |
| T-10-02 | Tampering (header injection) | accessKeyId, sessionToken header values | medium | mitigate | `SesTransportProvider.java:133` rejects chars outside 0x21–0x7E; `SesAccountTest` cases with tab, newline, space and non-ASCII (lines 127, 134, 141) | closed |
| T-10-03 | Spoofing / Information disclosure | region building the default host | high | mitigate | `REGION` pattern `[a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}` (`SesTransportProvider.java:40`, checked at line 78); `SesAccountTest:114` rejects `x.example.org/` | closed |
| T-10-04 | Information disclosure | baseUrl option | medium | mitigate | https, or http only for localhost, 127.0.0.1, [::1] (`SesTransportProvider.java:173`); `SesAccountTest:164` rejects `http://example.org`. Residual risk logged as AR-10-01 | closed |
| T-10-05 | Information disclosure | redirects | medium | mitigate | `HttpClient.Redirect.NEVER` (`SesTransport.java:124`); `SesErrorMappingTest.redirectIsNotFollowed` | closed |
| T-10-06 | Spoofing (wrong signature or host) | SigV4, endpointOf, hostOf | medium | mitigate | `SigV4Test` (5 tests: known-answer vectors); `SesRequestTest` wire recompute and `endpointDropsTheDefaultPortAndKeepsOthers` | closed |
| T-10-07 | Elevation of privilege (package boundary) | ses, graph, entra | low | mitigate | `ImportRulesTest` covers the ses package in both directions (lines 24–34) | closed |
| T-10-08 | Information disclosure | validate messages | medium | mitigate | Shared assertion helper in `SesValidateTest:84` asserts every failing message has no `@` | closed |
| T-10-09 | Tampering (header injection via display name) | fromEmailAddress | medium | mitigate | Non-printable names become base64 encoded-words (`SesTransport.java:330–353`); specials quoted with backslash escapes (line 349); JSON built by Jackson (`writeValueAsBytes`, line 298) | closed |
| T-10-10 | Tampering (dangerous attachment) | BLOCKED_EXTENSIONS | low | mitigate | 90-entry list (`SesTransport.java:71`), case-insensitive last-extension check (lines 195–198); offline gate `SesValidateTest:89`; one-time live comparison recorded in 10-02-SUMMARY | closed |
| T-10-11 | Denial of service (memory) | body near 40 MB | low | accept | See AR-10-02 | closed |
| T-10-12 | Information disclosure | failure messages | high | mitigate | Only status, `ERROR_TYPE` and `REQUEST_ID` patterns reach the message (`SesTransport.java:96–97`); free-text field never read; `SesErrorMappingTest.hygieneStubLeavesNoAddressArnOrCanonicalRequest` | closed |
| T-10-13 | Repudiation / integrity (duplicate mail) | retries | medium | mitigate | No retry loop in the transport; `SesErrorMappingTest.assertOnePost` (line 75) used across rows and network failures | closed |
| T-10-14 | Information disclosure | redirects | medium | mitigate | Same control as T-10-05; `redirectIsNotFollowed` asserts no request to the Location | closed |
| T-10-15 | Spoofing (misclassification by endpoint) | error type header | low | accept | See AR-10-03 | closed |
| T-10-16 | Information disclosure | LiveSesTest print lines | high | mitigate | Single print site `LiveSesTest.line` (line 153) prints a fixed label plus exception class and the library's sanitised message; no credential variable is printed | closed |
| T-10-17 | Information disclosure | docs/architecture.md and fixtures | medium | mitigate | Repo scan 2026-11-30: no real key id, ARN account or home path outside `.planning`; only the AWS documented example ARN (`123456789012`) in the hygiene stub; AWS signing test data only in `SigV4Test` (owner-granted exception); addresses only `example.com` / `example.org` | closed |
| T-10-18 | Elevation of privilege / safety (Claude sends real mail) | executor build runs | high | mitigate | `LiveSesTest` is `@Tag("live")` (excluded by default) and skips itself when `MORIMAIL_DEV_SES_*` variables are missing | closed |
| T-10-SC | Tampering (supply chain) | Maven dependencies and plugins | low | accept | See AR-10-04 | closed |

*Status: open · closed · open — below high threshold (non-blocking)*
*Severity: critical > high > medium > low — only open threats at or above workflow.security_block_on count toward threats_open*
*Disposition: mitigate (implementation required) · accept (documented risk) · transfer (third-party)*

---

## Accepted Risks Log

| Risk ID | Threat Ref | Rationale | Accepted By | Date |
|---------|------------|-----------|-------------|------|
| AR-10-01 | T-10-04 | A consumer may point baseUrl at any https host they choose; same residual risk as Graph's baseUrl (REQUIREMENTS default 5) | plan 10-01 threat model | 2026-11-30 |
| AR-10-02 | T-10-11 | Peak memory about twice the request (≤ ~80 MB) for a body near 40 MB; one byte[] for the JSON, no String copy; the consumer sends one mail at a time | plan 10-02 threat model | 2026-11-30 |
| AR-10-03 | T-10-15 | Only the trusted endpoint (SES or the consumer's own https/loopback baseUrl) chooses the error type; worst case is a wrong category for one mail | plan 10-03 threat model | 2026-11-30 |
| AR-10-04 | T-10-SC | No package, plugin or version added or changed in this phase; offline verify uses the cached repository | plans 10-01 to 10-04 threat models | 2026-11-30 |

*Accepted risks do not resurface in future audit runs.*

---

## Security Audit Trail

| Audit Date | Threats Total | Closed | Open | Run By |
|------------|---------------|--------|------|--------|
| 2026-11-30 | 19 | 19 | 0 | /gsd-secure-phase (orchestrator, ASVS L1 grep-level; auditor skipped per short-circuit rule) |

---

## Sign-Off

- [x] All threats have a disposition (mitigate / accept / transfer)
- [x] Accepted risks documented in Accepted Risks Log
- [x] `threats_open: 0` confirmed
- [x] `status: verified` set in frontmatter

**Approval:** verified 2026-11-30
