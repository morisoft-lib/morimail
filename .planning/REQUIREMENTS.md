# Requirements: morimail v0.4.0 Gmail Transport

**Defined:** 2026-12-04
**Core Value:** A consumer can send one templated mail with attachments through Microsoft Graph as an Entra app, through Amazon SES, or (from 0.4.0) through the Gmail API, using only the JDK and Jackson, and get back a clear error category (transient / permanent / auth-required) that tells them what to do next.

Research: `.planning/research/SUMMARY.md` (2026-12-04). Gmail behaviour marked "live" below is not documented by Google and is settled by the owner's live test at the hard stop.

## v0.4.0 Requirements

### Google token providers (GAUTH)

- [x] **GAUTH-01**: Consumer can create a Google token provider from a service-account key (client email, PKCS#8 private key, key id) or from a service-account JSON key file, naming the mailbox to act for (`sub`, required); the provider gets an access token with an RS256 JWT bearer assertion signed on the JDK
- [x] **GAUTH-02**: Consumer can create a Google token provider from a client ID, client secret and refresh token they obtained elsewhere; the library runs no consent flow and stores no token
- [x] **GAUTH-03**: Both providers cache the access token with a 5-minute margin, fetch it single-flight under concurrent use, and `freshAccessToken` drops the cached token
- [x] **GAUTH-04**: Token endpoint failures map to auth-required (4xx, with a fixed hint per OAuth `error` value such as `invalid_grant`, `unauthorized_client`, `invalid_client`) or transient (429, 5xx, I/O), and no message contains a secret, assertion, token, private key or Google's free text
- [x] **GAUTH-05**: Both providers are one public class (`GoogleCredentials`, two factory families) in package `google`, which imports no other transport or auth package; `toString` reveals no secret

### MIME message (MIME)

- [x] **MIME-01**: The Gmail transport turns a `MailMessage` into an RFC 5322 message with CRLF line ends: From (with display name), To, Cc, Bcc, Reply-To, Subject, Date, MIME-Version
- [x] **MIME-02**: Text and HTML become `multipart/alternative`, inline images `multipart/related` with bracketed `Content-ID`, attachments `multipart/mixed`; each multipart level appears only when it has more than one child; every body part is base64 with lines of at most 76 characters
- [x] **MIME-03**: Non-ASCII subjects and display names become RFC 2047 encoded-words folded with `CRLF SP` so no line exceeds the limits; long recipient lists are folded; non-ASCII attachment names use RFC 2231 `filename*`
- [x] **MIME-04**: No mail-model value can inject a header or boundary (CR/LF and other unsafe values are encoded or refused in `build()`/`validate`), and the generated message parses without defects in an independent MIME parser (one recorded check)

### Gmail transport (GMAIL)

- [x] **GMAIL-01**: `gmail` is a built-in transport that sends the MIME message with `POST /upload/gmail/v1/users/me/messages/send?uploadType=media` (`Content-Type: message/rfc822`) and a bearer token for scope `gmail.send`; option `baseUrl` only; account build fails without a token provider
- [x] **GMAIL-02**: `validate` rejects, before any token request, a mail over Gmail's limits (500 recipients, the encoded message size against a named constant, subject length), with messages that never name an address
- [x] **GMAIL-03**: A 401 is retried once with `freshAccessToken`; a second 401 is auth-required
- [x] **GMAIL-04**: Gmail error answers map by allow-listed `reason`, then `status`, then HTTP status: 429, 5xx and the quota 403s (`rateLimitExceeded`, `userRateLimitExceeded`, `dailyLimitExceeded`) to transient (with `Retry-After` seconds when present); other 403s to auth-required; 400 `failedPrecondition` to sender-rejected; other 4xx to permanent; failure messages carry status, reason and nothing from `error.message`
- [x] **GMAIL-05**: Transport and providers are safe for concurrent use, with Javadoc that says so; no token, body or MIME is logged; `mvn verify` passes offline against WireMock fakes of the token and Gmail endpoints

### Live test (TEST)

- [x] **TEST-05**: The owner has one command (`LiveGmailTest`, tag `live`, skipped without variables) that sends through both auth modes and prints one report-safe line per case: plain, umlaut, attachment, inline image, Bcc, a foreign From, a size ladder, an optional blocked attachment type (behind its own variable), and the error rows the owner can provoke (wrong secret, revoked refresh token, missing delegation)
- [ ] **TEST-06**: The live findings (Bcc stripped or not, From kept or rewritten, real size ceiling, `Message-ID`, error rows) are recorded and the mapping, limits and Bcc handling corrected; the live-findings plans start after the owner's live report, the sample plans may run first (owner decision 2026-12-05), and the docs phase follows the findings

### Serial-mail sample (CLI)

- [x] **CLI-22**: `transport=gmail` in `account.properties` sends a campaign through Gmail in either auth mode (service-account key file path, or client ID with secret and refresh token read from named environment variables); mixed or missing keys fail pre-flight naming the key, never a value
- [x] **CLI-23**: Pre-flight warns when a Gmail campaign has more than 500 rows (Gmail may accept and later drop mail over the daily quota)
- [ ] **CLI-24**: Pre-flight fails in service-account mode when the account's from-address differs from the delegated mailbox
- [x] **CLI-25**: A `send` run, for any transport, stops with exit 3 after 3 consecutive rows that failed transiently after all retries
- [x] **CLI-26**: Example and dev Gmail account files ship, `.env.sample` has the Gmail variables, the dev file holds only `${NAME}` references and is tracked like the existing dev files, and `.gitignore` covers service-account and OAuth-client JSON key files (added before any such file can exist)

### Docs (DOCS)

- [ ] **DOCS-10**: `docs/gmail-setup.md` takes the owner from an empty Google Cloud project to a sent campaign and a rerun that sends nothing, for both modes: API enablement, the key-creation org policy, domain-wide delegation with the numeric client ID and up to 24 hours of propagation, the OAuth app "In production" step (7-day refresh-token expiry in Testing), sending limits, and what a 200 means
- [ ] **DOCS-11**: The spec (new section 10.6 with a live-status column per error row), `docs/architecture.md` (Gmail differences from Google's docs) and README describe the Gmail transport; README snippet compiles as written

## Future Requirements

- **LATER-06**: Resumable upload for messages near the size ceiling, if the live size ladder shows simple media upload fails
- **LATER-07**: A local list of attachment types Gmail blocks, if the live probe shows the API refuses them
- **LATER-08**: One send per Bcc recipient, if the live test shows Gmail delivers the Bcc header

## Out of Scope

| Feature | Reason |
|---------|--------|
| Interactive OAuth consent, token store, refresh-token rotation | The consumer brings a refresh token; storage is their concern |
| Threading, labels, drafts, batch requests, push notifications, read scopes | Not sending one mail (Rule 0) |
| Google API client libraries, Angus/Jakarta Mail | Rule 0: REST call plus JDK; Angus stays tied to a future SMTP transport |
| Keyless service-account auth (workload identity, metadata server) | Needs environment-specific credential discovery; revisit on real need |
| Local check of verified send-as aliases (`sendAs.list`) | Needs an extra scope; Gmail decides server-side |
| Quoted-printable bodies | Base64 is correct everywhere; revisit only if live shows a problem |
| `Message-ID` generation by the library | Gmail sets one; revisit if live shows otherwise |

## Traceability

Which phases cover which requirements. Updated during roadmap creation.

| Requirement | Phase | Status |
|-------------|-------|--------|
| GAUTH-01 | Phase 13 | Complete |
| GAUTH-02 | Phase 13 | Complete |
| GAUTH-03 | Phase 13 | Complete |
| GAUTH-04 | Phase 13 | Complete |
| GAUTH-05 | Phase 13 | Complete |
| MIME-01 | Phase 13 | Complete |
| MIME-02 | Phase 13 | Complete |
| MIME-03 | Phase 13 | Complete |
| MIME-04 | Phase 13 | Complete |
| GMAIL-01 | Phase 13 | Complete |
| GMAIL-02 | Phase 13 | Complete |
| GMAIL-03 | Phase 13 | Complete |
| GMAIL-04 | Phase 13 | Complete |
| GMAIL-05 | Phase 13 | Complete |
| TEST-05 | Phase 13 | Complete |
| TEST-06 | Phase 14 | Pending |
| CLI-22 | Phase 14 | Complete |
| CLI-23 | Phase 14 | Complete |
| CLI-24 | Phase 14 | Pending |
| CLI-25 | Phase 14 | Complete |
| CLI-26 | Phase 14 | Complete |
| DOCS-10 | Phase 15 | Pending |
| DOCS-11 | Phase 15 | Pending |

CLI-26 is closed in Phase 14, but its `.gitignore` part lands in Phase 13's first commit (before any key file can exist), and the `.env.sample` variables for `LiveGmailTest` land in Phase 13 with the live test.

**Coverage:**
- v0.4.0 requirements: 23 total
- Mapped to phases: 23
- Unmapped: 0 ✓

---
*Requirements defined: 2026-12-04*
*Last updated: 2026-12-04 after roadmap creation (traceability filled)*
