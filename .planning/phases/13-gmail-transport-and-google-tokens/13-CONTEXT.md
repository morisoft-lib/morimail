# Phase 13: Gmail Transport and Google Tokens - Context

**Gathered:** 2026-12-04
**Status:** Ready for planning

<domain>
## Phase Boundary

This phase covers the library work for the `gmail` transport: a hand-written MIME message, `GoogleCredentials` (one public class in package `google` with two factory families: a service account with domain-wide delegation, and a refresh token the consumer supplies), and the `gmail` transport. The transport covers limits in `validate`, the error mapping and the 401 retry. All of it is proven offline against WireMock. The phase also ships `LiveGmailTest` with its `.env.sample` block and makes git ignore Google JSON key files in its first commit. It ends at a HARD STOP for the owner's live test (see ROADMAP.md, Phase 13 STOP checkpoint). Sample integration (Phase 14) and docs (Phase 15) are not part of this phase.

Requirements: GAUTH-01..05, MIME-01..04, GMAIL-01..05, TEST-05.

</domain>

<decisions>
## Implementation Decisions

### Carried forward (settled before this discussion; do not re-ask)
These come from the ROADMAP.md Phase 13 "Notes for planning", STATE.md and the research SUMMARY. Each can be corrected after the live test:
- Request shape: media upload, `POST /upload/gmail/v1/users/me/messages/send?uploadType=media`, `Content-Type: message/rfc822` (GMAIL-01). The research default of a JSON `raw` body is dropped.
- One public class, `GoogleCredentials`, in package `google`, with two factory families. Package `google` imports no other transport or auth package, and `gmail` does not import `google`.
- Every body part is base64 (no quoted-printable).
- The RFC 2047 encoder is a separate copy in `gmail` (the import rule forbids sharing it with `ses`). It folds with `CRLF SP`, and a test pins the encoded words of both copies equal.
- 400 `failedPrecondition` maps to sender-rejected (low confidence, settled live).
- The token endpoint is a constant (`https://oauth2.googleapis.com/token`), and the key file's `token_uri` is ignored. JWT `iat` = now − 30 s, `exp` = `iat` + 600 s. The JWT is RS256 (`SHA256withRSA`), not PS256.
- ASCII-safe file names are written as plain quoted strings. Only non-ASCII names use RFC 2231 `filename*`.
- The independent MIME parse check is a one-time run that is recorded (Python `email` strict parse). No script is committed.
- `LiveGmailTest` gets one optional blocked-attachment-type case behind its own variable, so LATER-07 has evidence.
- Live-only questions get no speculative fallback in code: Bcc stripping, From rewriting, the real size ceiling, `Message-ID` and the meaning of `failedPrecondition`.
- Order (research): `.gitignore` first. Then the MIME writer with a test-only reader. Then `GoogleCredentials`, with the import-rule test extended in the commit that creates `google`. Then the provider and transport, with the built-in list line, `TransportRegistryTest` and the import-rule test in one commit. `LiveGmailTest`, the `.env.sample` block and the phase gate come last.

### Live test: cases and auth modes
- **D-01:** `LiveGmailTest` runs the full case set once per configured auth mode: service account (Workspace) and refresh token (personal @gmail.com). A mode whose variables are not set is skipped. The other mode still runs. The reason: Bcc and From handling may differ between Workspace and consumer Gmail, so both answers feed Phase 14.
- **D-02:** The case set per mode: plain; umlaut subject and display name; attachment; inline image; Bcc to a second mailbox; foreign From; the size ladder (optional, D-04); a blocked attachment type (optional); the error rows (D-05, D-06).
- **D-03:** The test prints one report-safe line per case and mode. The line holds the mode, the case, the outcome category, and the status and reason where relevant. It prints no key, client ID, project ID, token or assertion. Addresses appear only where the owner supplied them. This is the same rule as LiveSesTest D-05.

### Size constant and ladder
- **D-04:** The `validate` size constant is the media-upload limit from the current Google page (expected 35 MB). The executor copies the exact figure and unit from the page and cites it with a date. It is checked against the encoded message bytes, which is what is actually uploaded. The live ladder corrects it in Phase 14. If the page gives no clear figure, the executor stops and asks the owner instead of guessing.
- **D-04a:** An optional ladder variable sends mails of roughly 5, 15, 25 and 34 MB (encoded) in each mode. Each step is reported, and the line names the largest size accepted. A rejected step does not stop the remaining cases.

### Error rows
- **D-05:** Always run (the test produces them itself, so no setup is needed):
  - refresh-token mode: a wrong client secret
  - service-account mode: a private key that does not match the key id or client email (the test generates a throwaway key)
- **D-06:** Optional, each behind its own variable because the owner has to set it up: a revoked refresh token, a service account without domain-wide delegation, and a mailbox (`sub`) outside the domain. Each line records the category, HTTP status, OAuth `error` or Gmail `reason`/`status`, and whether `Retry-After` was present.

### Test accounts and variables
- **D-07:** The owner has a Workspace domain for the service account, a personal @gmail.com account for the refresh token, a second mailbox for Bcc, and a verified send-as alias as well as an unrelated address for the From cases. The From case therefore runs two sends when both variables are set: alias From and foreign From. Each reports kept, rewritten or refused.
- **D-08:** Variable names follow the `MORIMAIL_DEV_*` convention with a `GMAIL_` infix (for example `MORIMAIL_DEV_GMAIL_SA_KEY_FILE`, `MORIMAIL_DEV_GMAIL_SA_SUBJECT`, `MORIMAIL_DEV_GMAIL_RT_CLIENT_ID`, `MORIMAIL_DEV_GMAIL_RT_CLIENT_SECRET`, `MORIMAIL_DEV_GMAIL_RT_REFRESH_TOKEN`, `MORIMAIL_DEV_GMAIL_TO`, `MORIMAIL_DEV_GMAIL_BCC`, `MORIMAIL_DEV_GMAIL_ALIAS_FROM`, `MORIMAIL_DEV_GMAIL_FOREIGN_FROM`, `MORIMAIL_DEV_GMAIL_SIZE_LADDER`, `MORIMAIL_DEV_GMAIL_BLOCKED_TYPE`, and the optional error-row variables). The planner chooses the exact names. In `.env.sample`, each variable gets a comment saying where its value comes from (per the owner's operator-doc rule), with empty values and `example.com`/`example.org` examples only.

### Settled after research (2026-12-04, owner answers; correctable after the live test)
- **D-04b:** The `validate` size constant is 36,700,160 bytes (35 MiB), the `maxSize` of `users.messages.send` media upload in Google's discovery document, revision 20261201. The reference page gives no figure. Cite the discovery document and its date in the code and in `docs/architecture.md`. This answers D-04's stop-and-ask.
- **D-04c:** The live size ladder gets one more optional step at about 36 MB encoded, so the 25 MB Gmail limit (about 34.2 MB encoded) and the 35 MiB media ceiling can be told apart. That step is sent past the local size check.
- **D-09:** MIME nesting is `multipart/mixed` > `multipart/related` > `multipart/alternative` (text, html), with inline images in `related` and attachments in `mixed`. A level is written only where it has more than one child. The inline-image live case confirms it.
- **D-10:** `validate` rejects a written file-name parameter longer than 900 characters as permanent. The writer never emits RFC 2231 continuations (`filename*0*`).

### Claude's Discretion (mechanics; recorded as correctable)
- Recipient display names (To, Cc, Reply-To) are written like From's: RFC 2047 encoded when non-ASCII, and quoted when they hold specials. `MailAddress` already carries `displayName`.
- Subject limit in `validate`: 998 characters on the unencoded subject, with a message that names the limit only.
- JSON key file: reject at construction a `type` other than `service_account`, or a missing `client_email`/`private_key`. The message names the field, never its value.
- HTTP client settings follow SES: 10 s to connect, 30 s per request, `Redirect.NEVER`, HTTP/1.1. `baseUrl` follows the Graph/SES rule (https, or http for loopback only).
- Test keys are generated in `@TempDir`. No PEM fixture is committed.
- `.gitignore` patterns are named: for example `*service-account*.json`, `client_secret*.json` and a `*-sa-key.json`-style pattern, chosen by the planner. Not `*.json`. The patterns are proven with `git check-ignore` and `git add -A --dry-run`.

</decisions>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Scope and requirements
- `.planning/ROADMAP.md` (Phase 13 section: success criteria, notes for planning, STOP checkpoint): the binding phase boundary and the settled defaults
- `.planning/REQUIREMENTS.md`: GAUTH-01..05, MIME-01..04, GMAIL-01..05, TEST-05, the out-of-scope table, and LATER-06..08
- `.planning/research/SUMMARY.md`: the disagreements table, the error mapping table, the pitfalls and the live gaps L1..L9
- `.planning/research/STACK.md`, `.planning/research/ARCHITECTURE.md`, `.planning/research/PITFALLS.md`, `.planning/research/FEATURES.md`: details behind the summary
- `docs/spec.md` §5 (core contracts), §10.1 (tests), §10.5 (the SES transport as the closest pattern) and §11 (working rules)

### Prior phase pattern (SES, v0.3.0)
- `.planning/milestones/v0.3.0-phases/10-ses-transport/10-CONTEXT.md`: the live-test pattern (always and optional cases, report-safe lines) and the executor-stops-if-the-page-is-unclear rule

### External docs (read the current page before coding, per CLAUDE.md)
- Gmail `users.messages.send` reference and the media upload guide: the endpoint, `uploadType=media` and the size limit (D-04)
- Gmail error handling page: the `reason` values
- Google OAuth 2.0 for service accounts (JWT bearer, `sub`), and the OAuth web-server flow (refresh-token request)
- Google Workspace domain-wide delegation (Admin) page

</canonical_refs>

<code_context>
## Existing Code Insights

### Reusable Assets
- `morimail/src/main/java/de/morisoft/morimail/entra/EntraClientCredentials.java`: the model for `GoogleCredentials`. It has static factories (`withSecret`, `withCertificate`), a package-private `forTest(Clock, Duration)`, an in-memory cache with a 5-minute margin, single-flight, `freshAccessToken`, and error mapping.
- `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java` and `SesTransportProvider.java`: the model for the transport and provider (options, `validate`, the error table, the HTTP client settings, the RFC 2047 encoder that the `gmail` copy is pinned against).
- `morimail/src/main/java/de/morisoft/morimail/MailAddress.java`: a record with `email` and `displayName`.

### Established Patterns
- `BuiltInTransports.java` is the explicit built-in list. `gmail` is added in the same commit as `TransportRegistryTest` and `ImportRulesTest`.
- `ImportRulesTest.java` must be seen red once for the new packages.
- `LiveGraphTest.java` and `LiveSesTest.java` (in `morimail/src/test/java/de/morisoft/morimail/`) show the live-test shape: tag `live`, `-Plive`, skipped without variables, optional cases behind variables.
- `.env.sample` holds `MORIMAIL_DEV_*` blocks with a comment for each value.
- Failure messages carry the status and an allow-listed code only, never the vendor's free text.

### Integration Points
- `TokenProvider` (core) is implemented by `GoogleCredentials`. No core change is needed.
- `.gitignore` already covers `*.p12`, `*.pem`, `*.key` and `*.p8`, but no JSON key files yet.

</code_context>

<specifics>
## Specific Ideas

- The owner will run every case against a real Workspace domain and a real personal Gmail account. Report lines must be pasteable into the hard-stop report without editing.
- A size-ladder step that fails must not stop the rest of the run.

</specifics>

<deferred>
## Deferred Ideas

None. The discussion stayed within the phase scope. LATER-06/07/08 stay owner decisions after the live report.

</deferred>

---

*Phase: 13-gmail-transport-and-google-tokens*
*Context gathered: 2026-12-04*
