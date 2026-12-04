# Project Research Summary: morimail v0.4.0 Gmail Transport

**Researched:** 2026-12-04. **Confidence:** MEDIUM overall. Google endpoints, scopes, token fields and discovery-document facts are HIGH. Gmail's runtime behaviour (Bcc, From rewriting, size ceilings, several error answers) is not on any Google page and waits for the owner's live test.

## Executive Summary

morimail adds a third built-in transport, `gmail`. It builds the MIME message itself and POSTs it with a bearer token. Jackson stays the only runtime dependency. No new dependency, plugin or version bump is needed: `HttpClient`, `SHA256withRSA`, `PKCS8EncodedKeySpec` and the `Base64` encoders cover everything. Core types do not change; `TokenProvider` fits both Google flows.

Two new packages: `gmail` (transport, provider, package-private MIME writer) and `google` (one token class with two factories, modelled on `EntraClientCredentials`). Gmail always sends as `users/me`, so one `MailAccount` maps to one mailbox. The only scope is `gmail.send`. Every body and attachment is base64. Errors map on allow-listed `reason` and `status` fields, never on Google's free text.

Main risks: (1) the MIME writer is verified only by its author's assumptions, so it needs an independent parse check; (2) four behaviours (Bcc stripping, From rewriting, the real size ceiling, the meaning of 400 `failedPrecondition`) are not on any Google page and go to the live test, a hard stop before sample and docs; (3) setup traps (numeric client ID, 24-hour delegation propagation, refresh tokens dying after 7 days in "Testing"); (4) the public repo's `.gitignore` does not yet cover a service-account JSON key.

## Disagreements Between the Research Files

| # | Topic | Position A | Position B | Recommendation |
|---|-------|-----------|-----------|----------------|
| 1 | Request shape | STACK, FEATURES: `uploadType=media`, `message/rfc822`, 35 MiB ceiling, every send. | ARCHITECTURE, PITFALLS: JSON `{"raw": base64url}` as the owner's stated plan; media is the fallback. | Owner decision. Keep JSON `raw` as decided; URI and body in one method; conservative size constant until the live ladder; switch to media if a 20 MB probe fails. |
| 2 | Token classes | ARCHITECTURE, STACK: one `GoogleCredentials`, two factories. | Owner brief, PITFALLS: "two TokenProviders". | One class, two factories. Behaviourally two providers; tell the owner. |
| 3 | Shared helpers | FEATURES: shared RFC 2047 encoder and token-cache helper. | STACK, ARCHITECTURE, PITFALLS: copies (import rule). | Copies. Token cache is written once in `google`, which meets FEATURES' concern. Pin the two encoder copies with a test. |
| 4 | Body encoding | FEATURES: hand-written quoted-printable for text. | STACK, ARCHITECTURE, PITFALLS: base64 everywhere. | Base64 only; QP only if live shows spam folding. |
| 5 | 400 `failedPrecondition` | FEATURES: `AuthRequiredException`. | ARCHITECTURE, PITFALLS: `SenderRejectedException`. | `SenderRejectedException` (one account = one mailbox). LOW confidence; live row 6. |
| 6 | Blocked attachment types | STACK: reject 54 extensions in `validate` now. | FEATURES: probe live first. PITFALLS: static list. | Wait for probe L7, then decide. A local list can refuse mail the API accepts. |
| 7 | Size check | STACK, ARCHITECTURE: 25,000,000 bytes. | FEATURES: enforce 35 MiB, not 25 MB. PITFALLS: count real encoded size. | Count encoded size (CRLF plus JSON wrapper) against a named 25,000,000 constant; correct from the ladder. |
| 8 | Attachment filenames | STACK: RFC 2231 only, never plain beside it. | ARCHITECTURE: `filename*` with ASCII fallback. PITFALLS: both `filename*` and `name*`. | One form per name: plain quoted for ASCII-safe; `filename*` and `name*` only for non-ASCII. Check L6. |
| 9 | Token error text | STACK, FEATURES: keep cleaned `error_description`. | PITFALLS: never quote it; fixed hint per `error`. | Fixed hints per `error` value. |
| 10 | JWT timing | STACK, ARCHITECTURE: `exp` = `iat` + 600 (ARCH 10 min). | PITFALLS: `iat` = now − 30 s, `exp` = `iat` + 3300. | `iat` = now − 30 s, `exp` = `iat` + 600. |
| 11 | Org-policy name | FEATURES: `iam.disableServiceAccountKeyCreation`. | PITFALLS: `iam.managed.disableServiceAccountKeyCreation`. | Verify on the Google Cloud page before writing the guide. |
| 12 | Phase split | ARCHITECTURE: two phases. | FEATURES: three. | Two phases; FEATURES' provider split stays available. |
| 13 | MIME oracle | PITFALLS: committed Python strict-parse script per phase. | STACK, ARCHITECTURE: one-time manual check. | One-time check, recorded; commit the script only if owner wants it. |
| 14 | Test-scope parser (Angus Mail) | ARCHITECTURE, FEATURES: option needing approval. | STACK: no. | No; test-only reader plus one-time Python check. |

Owner should see items 1, 5, 6 and the Phase 14 stop rule before the roadmap is fixed.

## Key Findings

**Stack.** `HttpClient` for token and send; `SHA256withRSA` for RS256 (not PSS as in Entra); `KeyFactory` with `PKCS8EncodedKeySpec` for the PEM key, decoded with `Base64.getMimeDecoder()`; Jackson for key file and JSON; `RFC_1123_DATE_TIME` for `Date`. Scope `https://www.googleapis.com/auth/gmail.send` only. Token endpoint `https://oauth2.googleapis.com/token` (ignore the key file's `token_uri`). Service account requires `sub` at construction. Refresh request needs `client_id`, `client_secret`, `refresh_token`; ignore the response's scope and any new refresh token. Maven wrapper stays on 3.10.1 (3.10.2 upgrade is separate).

**Features.** Table stakes: the `gmail` id in `BuiltInTransports`; `users/me/messages/send`; one 401 retry through `freshAccessToken`; MIME with alternative, related and mixed levels (each only when it has more than one child), CRLF, base64 bodies; RFC 2047 words of at most 45 bytes joined with `CRLF SP`; address folding; inline images with bracketed `Content-ID`; `validate` for 500 recipients, size, subject at most 998 characters, header safety; the two providers with a 5-minute margin and single flight; sample `transport=gmail` after the stop; `docs/gmail-setup.md`. Differentiators: sample warning above 500 rows; pre-flight check that `from` equals the delegated mailbox; live status per mapping row. Defer or skip: threading, labels, drafts, batch, read scopes, push, bounce handling, resumable upload (unless a 20 MB probe fails), `sendAs.list`, consent flow and token store, keyless auth, a public MIME interface, `Message-ID` generation, 429 text parsing, quota counting.

**Architecture.** No core change. `gmail` and `google` must not import each other or `graph`, `entra`, `ses`. Update `ImportRulesTest` and `TransportRegistryTest` in the commit that creates the packages.
- `GmailTransportProvider`: option `baseUrl` only; `auth != null`; errors at account build.
- `GmailTransport`: `validate`, `send`, `failure`; final fields; no logging.
- `MimeWriter`: `byte[] write(MailMessage, Instant)`; deterministic, testable.
- `GoogleCredentials`: `withServiceAccount`, `withServiceAccountKeyFile`, `withRefreshToken`; `tokenEndpoint(URI)` for tests; `forTest(Clock, Duration)`.
- Sample: `AccountFile` modes chosen by present keys; `SerialMail` branch; two test-seam parameters.

Error mapping (WireMock-only until live):

| Answer | Exception |
|---|---|
| I/O, timeout | Transient |
| 429, 5xx, 408 | Transient; `Retry-After` seconds if present |
| 403 `rateLimitExceeded`, `userRateLimitExceeded`, `dailyLimitExceeded` | Transient, no `retryAfter` |
| 401 | One retry with `freshAccessToken`; second 401 auth-required |
| 403 other (`insufficientPermissions`, `accessNotConfigured`, `domainPolicy`, unknown) | Auth-required |
| 400 `failedPrecondition` | SenderRejected (disagreement 5) |
| 400 `badRequest`/`invalidArgument`, 404, 413, other 4xx | Permanent |
| Token 4xx | Auth-required, fixed hint per `error` |
| Token 429, 5xx, I/O | Transient |

Read `errors[0].reason`, then `error.status`, then HTTP status; allow-list identifiers; never copy `error.message`.

**Critical pitfalls.**
1. Header injection and unvalidated values. Encode or quote every name, file name and subject in one header writer; validate content type as a token pair without parameters; content ID as printable ASCII; refuse non-ASCII addresses.
2. RFC 2047 copied from SES (space join, no folding) breaks the 76 and 998 limits. Join with `CRLF SP`, encode whole display names, fold recipient lists, keep surrogate tests.
3. `raw` must be base64url in a `String` (`Base64.getUrlEncoder()`), not a Jackson `byte[]`. Test with `+` and `/` bytes.
4. Bcc and From are unknowns. Live check Bcc in both mailboxes via "Show original" before claiming privacy; docs say one account per mailbox with `From` equal to it or a verified alias.
5. Graph-style error table fails on Gmail's 403 variants. Key on reason.

Also: the 500-recipient limit; about 60 sends a minute per mailbox; refresh tokens expire after 7 days in Testing; delegation takes up to 24 hours; secret hygiene (`.gitignore`, no PEM fixtures, redacted `toString`).

## Implications for Roadmap

**Phase 13: Gmail transport and Google tokens (library only; ends at hard stop).**
1. `.gitignore` for service-account and OAuth-client JSON files and the dev Gmail account file, before any such file exists.
2. `MimeWriter` plus a test-only reader; table-driven nesting tests; byte checks (CRLF, line limits, boundaries); edge sizes 0, 1, 2, 3, 56, 57, 58, 100,000 bytes; one recorded Python `email` strict-parse check.
3. `GoogleCredentials`: refresh flow, cache, errors first; then JWT and PKCS#8 parse. Generated keys in `@TempDir`. Extend `ImportRulesTest` in the same commit as the first `google` file.
4. `GmailTransportProvider` and `GmailTransport` with `validate`, `send`, mapping; `BuiltInTransports` line and registry and import tests in one commit.
5. `SendThroughGmailTest`, `LiveGmailTest` (tag `live`, skips without variables), `.env.sample` block, spec 10.6 stub with empty live column.
6. `mvn verify` green; `-Prelease verify -Dgpg.skip` once.

**HARD STOP.** Owner runs `LiveGmailTest` for both modes and answers: send accepted (media and JSON; 1 MB and 20 MB); size ceiling; From kept, rewritten or refused; Bcc received and absent from To copy; `Message-ID`; inline images; non-ASCII names; blocked `.exe` and `.js`; error rows for missing delegation, wrong scope, no mailbox, disabled API, revoked or expired refresh token, wrong secret.

**Phase 14: Sample and docs (after live results).**
1. `AccountFile`, `SerialMail`, help text, example and dev files, `.env.sample`, `GmailEndToEndTest` for both modes, mixed-key error, rerun sends nothing.
2. Pre-flight: 500-row warning, `from` versus delegated mailbox, key file readable and `type` checked, numeric client IDs printed (not committed).
3. `docs/gmail-setup.md`: API enablement; org-policy check; delegation with numeric client ID, scope and up to 24 hours; "no output yet" section; refresh-token "In production" step and 7-day warning; limits (Workspace 2,000 a day, consumer about 500); 200 means accepted; at-least-once after timeout.
4. Spec 10.6 live column, `docs/architecture.md`, README.

Owner decision here: stop the run after N consecutive exhausted transient rows (small counter in `SendCommand`); default is no change.

**Ordering rationale.** Writer first (riskiest, no dependencies); `.gitignore` first (keys can appear at any time); registration last in Phase 13; sample and docs wait for live results.

## Confidence Assessment

| Area | Confidence | Notes |
|---|---|---|
| Stack | HIGH | No new dependency; JDK parts run on JDK 21 with `--release 17`; JDK 17 proven only by CI. |
| Features | MEDIUM | Quota and limits from Google pages, several summary-only; Bcc, From, `failedPrecondition` are community reports (LOW). |
| Architecture | HIGH for integration, MEDIUM for Gmail behaviour | Read from existing code; From and Message-ID unverified. |
| Pitfalls | HIGH for Google facts, MEDIUM for MIME and community behaviour | RFC 2047 re-read; RFC 5322, 2045, 2231, 2392 from memory. |

**Gaps.** L1 Bcc stripping (fallback is one send per Bcc recipient, owner decision). L2 From rewriting. L3 padded `raw`. L4 size ladder and whether base64 overhead counts against 25 MB. L5 `Message-ID` and `Date`. L6 non-ASCII names. L7 blocked types. L8 error rows if cheap to provoke. L9 `Retry-After` on rate limits. `failedPrecondition` meaning. Org-policy constraint name. Sample stop rule. Pre-flight check for `from`.

## Sources

Google primary pages read 2026-12-04: Gmail discovery document (revision 20261201), `users.messages.send` reference, sending guide, handle-errors, quota, scopes, service-account OAuth, web-server refresh, OAuth expiry, OAuth audience (Testing status), domain-wide delegation (Admin), Workspace sending limits, consumer limits, attachment size, blocked types, send-as, service-account key fields, secure-by-default organisations. RFC 2047 sections 2 and 5. Repository code for `TokenProvider`, `EntraClientCredentials`, `SesTransport`, `ImportRulesTest`, `TransportRegistryTest`, the sample, `.gitignore`, `docs/spec.md`. Local runs: PKCS#8 parse, `SHA256withRSA` checked by `openssl dgst`, MIME layout parsed by Python `email` with no defects, RFC 2231 round trip. LOW: community and vendor reports (413 above about 5 MB on JSON, `FAILED_PRECONDITION`, `Delegation denied`, From rewriting, Bcc stripping, `400 Invalid Attachment`).

---
*Research completed: 2026-12-04. Ready for roadmap once owner answers disagreements 1, 5, 6 and the Phase 14 stop rule, or accepts the defaults.*
