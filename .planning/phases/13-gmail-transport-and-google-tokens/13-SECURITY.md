---
phase: "13"
slug: "gmail-transport-and-google-tokens"
status: verified
# threats_open = count of OPEN threats at or above workflow.security_block_on severity (the blocking gate)
threats_open: 0
asvs_level: 1
created: "2026-12-05"
---

# Phase 13 — Security

> Per-phase security contract: threat register, accepted risks, and audit trail.

---

## Trust Boundaries

| Boundary | Description | Data Crossing |
|----------|-------------|---------------|
| work tree to public git history | any file in the work tree can be committed and is public forever | Google key JSON files (secret) |
| mail model to MIME bytes | consumer values (and CSV rows in the sample) become header text Gmail parses | subject, names, addresses, file names, content types, IDs (untrusted) |
| library to Google token endpoint | client secret, refresh token or signed assertion leave over HTTPS; the answer is untrusted | credentials (secret), token response (untrusted) |
| consumer to key file | key file path and JSON are consumer input; the private key stays in memory | private key (secret) |
| library to exception messages | messages reach logs, the sample's stop line and live reports | status, allow-listed identifiers (public) |
| library to Gmail upload endpoint | bearer token and the whole mail leave the process; the answer may name users | bearer token (secret), mail (personal data) |
| consumer to account options | `baseUrl` decides where the token is sent | URL (untrusted) |
| owner's live run to the report | live test output is pasted into public files | test output (must be value-free) |
| `.env.sample` and docs to the public repo | sample values and docs are public forever | example values only |
| Claude's runs to real mail | the live test sends under the owner's identity | real mail (owner only) |

---

## Threat Register

| Threat ID | Category | Component | Severity | Disposition | Mitigation | Status |
|-----------|----------|-----------|----------|-------------|------------|--------|
| T-13-01 | Information disclosure | `.gitignore`, Google key JSON | high | mitigate | Named key-file patterns in `.gitignore:48-54`; `git ls-files '*.json' '*.pem' '*.p8'` outside `.planning` prints nothing | closed |
| T-13-02 | Tampering | `MimeWriter` header fold, file parameters | high | mitigate | RFC 2047 encoded-words and RFC 8187 encoding (`MimeWriter.java:26,45,89`); `MimeSecurityTest` | closed |
| T-13-03 | Tampering | `MimeWriter.checkWritable` | high | mitigate | `write` calls `checkWritable` itself (`MimeWriter.java:67-68,117`), refuses with `InvalidMailException` | closed |
| T-13-04 | Tampering | multipart boundaries | medium | mitigate | `morimail-` + UUID boundaries, base64-only bodies (`MimeWriter.java`) | closed |
| T-13-05 | Information disclosure | MIME bytes and bodies | low | mitigate | No logger and no `toString` in `gmail`/`google` main code (grep) | closed |
| T-13-06 | Information disclosure | `GoogleCredentials` messages, `Token.toString` | high | mitigate | `error_description` never read in `google`; value-free `Token.toString` (`GoogleCredentials.java:119-125`); `GoogleTokenErrorsTest` | closed |
| T-13-07 | Spoofing | token endpoint selection | high | mitigate | `TOKEN_ENDPOINT` constant, `token_uri` ignored, `Redirect.NEVER` (`GoogleCredentials.java:71,143,198`) | closed |
| T-13-08 | Spoofing | JWT audience and clock | medium | mitigate | `aud` = constant, `iat` backdated 30 s, `exp` + 600 s (`GoogleCredentials.java:76-77,449-451`) | closed |
| T-13-09 | Tampering | access token in HTTP header | medium | mitigate | Header-unsafe token refused (`GoogleCredentials.java:419`) | closed |
| T-13-10 | Information disclosure | key file and parsing errors | high | mitigate | Messages name field or path only; tests write keys only to `@TempDir`; no key file tracked | closed |
| T-13-11 | Denial of service | token requests under concurrency | low | mitigate | `ReentrantLock` and 5-minute `EXPIRY_MARGIN` (`GoogleCredentials.java:74,117`); `GoogleTokenCacheTest` | closed |
| T-13-12 | Information disclosure | `GmailTransport.failure` messages | high | mitigate | Only `reason`/`status`, allow-listed by pattern (`GmailTransport.java:196-219`); `GmailErrorMappingTest` | closed |
| T-13-13 | Spoofing | `GmailTransportProvider` `baseUrl` | high | mitigate | https, or http on loopback only; query, fragment, user info and port checked (`GmailTransportProvider.java:95-107`); `Redirect.NEVER` (`GmailTransport.java:89`) | closed |
| T-13-14 | Tampering | bearer token from the provider | medium | mitigate | `requireToken` refuses empty or header-unsafe token (`GmailTransport.java:135-156`) | closed |
| T-13-15 | Denial of service | memory and upload size | medium | mitigate | `Files.size` precheck against 36,700,160 bytes before any read (`GmailTransport.java:69,116`); `GmailValidateTest` | closed |
| T-13-16 | Repudiation | send that timed out after Gmail accepted it | low | accept | At-least-once documented (`MailTransport.java:23`); see Accepted Risks | closed |
| T-13-17 | Elevation of privilege | OAuth scope and mailbox | medium | mitigate | `SCOPE` = `gmail.send`, fixed path `users/me` (`GmailTransport.java:54,56`) | closed |
| T-13-18 | Information disclosure | `validate` messages | medium | mitigate | Field-and-limit messages; refusal tests assert no `@` (`GmailValidateTest`) | closed |
| T-13-19 | Information disclosure | `LiveGmailTest` output lines | high | mitigate | Runtime exceptions print class name only (`LiveGmailTest.java:253,266`) | closed |
| T-13-20 | Information disclosure | `.env.sample`, docs/architecture.md | high | mitigate | Gmail values commented out, `example.com`/`example.org` and zero IDs only | closed |
| T-13-21 | Spoofing | real mail under the owner's accounts | high | mitigate | `@Tag("live")` (`LiveGmailTest.java:114`), excluded by default; owner runs `-Plive` | closed |
| T-13-22 | Tampering | scope creep across the phase | medium | mitigate | Changed files since planning are all in the phase list; no POM changed | closed |
| T-13-SC | Tampering | npm/pip/cargo installs and Maven dependencies | high | mitigate | No POM changed since the 13-01 planning commit (`git diff --name-only -- '*pom.xml'` empty) | closed |

*Status: open · closed · open — below high threshold (non-blocking)*
*Severity: critical > high > medium > low — only open threats at or above workflow.security_block_on count toward threats_open*
*Disposition: mitigate (implementation required) · accept (documented risk) · transfer (third-party)*

---

## Accepted Risks Log

| Risk ID | Threat Ref | Rationale | Accepted By | Date |
|---------|------------|-----------|-------------|------|
| AR-13-01 | T-13-16 | Delivery is at-least-once, as documented in `MailTransport`. The transport retries only a 401, once; a timeout is reported as transient and the consumer decides (the sample's journal prevents a double send on rerun). | owner (approved plan 13-03) | 2026-12-05 |

*Accepted risks do not resurface in future audit runs.*

---

## Security Audit Trail

| Audit Date | Threats Total | Closed | Open | Run By |
|------------|---------------|--------|------|--------|
| 2026-12-05 | 22 | 22 | 0 | gsd-secure-phase (L1 grep-depth, auditor skipped by short-circuit rule) |

---

## Sign-Off

- [x] All threats have a disposition (mitigate / accept / transfer)
- [x] Accepted risks documented in Accepted Risks Log
- [x] `threats_open: 0` confirmed
- [x] `status: verified` set in frontmatter

**Approval:** verified 2026-12-05
