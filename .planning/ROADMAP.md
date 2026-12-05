# Roadmap: morimail

## Milestones

- ✅ **v0.1.0 MVP**: Phases 1-4, shipped 2026-11-22. Full details are in [milestones/v0.1.0-ROADMAP.md](milestones/v0.1.0-ROADMAP.md).
- ✅ **v0.2.0 Inline Images**: Phases 5-9, shipped 2026-11-24 (released as 0.2.0 by the owner; the Phase 9 fixes shipped with 0.3.0). Full details are in [milestones/v0.2.0-ROADMAP.md](milestones/v0.2.0-ROADMAP.md).
- ✅ **v0.3.0 Amazon SES Support**: Phases 10-12, shipped 2026-12-04 (released as 0.3.0 by the owner, tag `v0.3.0`). Full details are in [milestones/v0.3.0-ROADMAP.md](milestones/v0.3.0-ROADMAP.md).
- 🚧 **v0.4.0 Gmail Transport**: Phases 13-15, in progress.

## Overview

v0.4.0 adds a third built-in transport, `gmail`, so a consumer can send the same templated mail through the Gmail API by changing only the account. The work comes in three slices, the same shape as v0.3.0:

- Phase 13 does all the library work: the two Google token providers (service account with domain-wide delegation, and a refresh token the consumer brings), a hand-written MIME message, the `gmail` transport with its limits and error mapping, and the owner's `LiveGmailTest`. All of it is proven offline against WireMock. The phase ends at a hard stop.
- Phase 14 starts from the owner's live findings and makes the mapping, limits and Bcc handling match them. Then the serial-mail sample can send a campaign through a Gmail account, and every transport stops a run after three rows in a row that failed transiently.
- Phase 15 writes `docs/gmail-setup.md` and updates the spec, `docs/architecture.md` and the README, with the live status of each error row.

## Phases

**Phase Numbering:**
- Integer phases (13, 14, 15): planned milestone work, continuing from v0.3.0
- Decimal phases (for example 13.1): urgent insertions (marked with INSERTED), such as a correction after the owner's live test that is too large for Phase 14

Decimal phases appear between their surrounding integers in numeric order.

<details>
<summary>✅ v0.1.0 MVP (Phases 1-4), shipped 2026-11-22</summary>

- [x] Phase 1: Library Core (7/7 plans), completed 2026-11-21
- [x] Phase 2: Serial-Mail Sample (4/4 plans), completed 2026-11-22
- [x] Phase 3: Graph and Entra (6/6 plans), completed 2026-11-22
- [x] Phase 4: Docs and Release Readiness (5/5 plans), completed 2026-11-22

</details>

<details>
<summary>✅ v0.2.0 Inline Images (Phases 5-9), shipped 2026-11-24</summary>

- [x] Phase 5: Inline Images in Core and Graph (2/2 plans), completed 2026-11-23
- [x] Phase 6: Inline Images in the Serial-Mail Sample (2/2 plans), completed 2026-11-23
- [x] Phase 7: HTML Image Helper Module (4/4 plans), completed 2026-11-23
- [x] Phase 8: Docs and Release Readiness (3/3 plans), completed 2026-11-23
- [x] Phase 9: v0.2.0 tech debt cleanup (3/3 plans), completed 2026-11-24

</details>

<details>
<summary>✅ v0.3.0 Amazon SES Support (Phases 10-12), shipped 2026-12-04</summary>

- [x] Phase 10: SES Transport (4/4 plans), completed 2026-12-01
- [x] Phase 11: Live Findings and SES in the Serial-Mail Sample (3/3 plans), completed 2026-12-01, re-verified 2026-12-04
- [x] Phase 12: SES Docs (3/3 plans), completed 2026-12-04, re-verified 2026-12-04

</details>

### 🚧 v0.4.0 Gmail Transport (In Progress)

**Milestone Goal:** A consumer can send the same templated mail through the Gmail API, as a Google Workspace service account or with a refresh token they supply, and gets the same transient / permanent / auth-required error categories back as with Graph and SES.

- [ ] **Phase 13: Gmail Transport and Google Tokens** - Built-in `gmail` transport: Google token providers (service account and refresh token), hand-written MIME message, Gmail limits in `validate` and the error mapping, all proven offline. Ships `LiveGmailTest` and ends at the owner's live-test STOP.
- [ ] **Phase 14: Live Findings and Gmail in the Serial-Mail Sample** - Mapping, limits and Bcc handling corrected from the owner's live run, then `transport=gmail` in `account.properties` for both auth modes, Gmail pre-flight checks, and a stop after three transient rows in a row for every transport
- [ ] **Phase 15: Gmail Docs** - `docs/gmail-setup.md` from an empty Google Cloud project to a sent campaign for both auth modes, and the spec, `docs/architecture.md` and README describing the Gmail transport with a live-status column

> **HARD STOP between Phase 13 and Phase 14 (owner live test).** When Phase 13 is verified and committed, report to the owner and stop. Claude does not run the live test and sends no real mail. The owner runs `LiveGmailTest` with `-Plive` for both auth modes and reports sanitised results. Phase 14's live-findings plans and Phase 15 do not start before that report; Phase 14's sample plans may run first (owner decision 2026-12-05). See the STOP checkpoint block under Phase 13.

## Phase Gates

These apply to every phase. They come from the binding spec (§11, §13.4) and carry over from v0.3.0.

- A phase is done only when `./mvnw verify` is green with no network access and the work is committed. Author and committer of every commit is Stephan Wald <stephan@morisoft.de>. Check this after each commit with `git log -1 --format='%an <%ae> / %cn <%ce>'`.
- Javadoc stays doclint-clean, and every new or changed public type states its thread safety. The scoped release build (`./mvnw -Prelease verify -Dgpg.skip -pl morimail,morimail-html -am`) stays green (D-20, the rule that release builds are scoped and the test-jar stays reactor-only). Only JDK 21 is installed locally, so plan an early CI round-trip on Temurin 17 for each phase that touches Javadoc or runtime-sensitive code (RS256 signing and PKCS#8 key parsing count).
- No file, fixture or commit contains a secret, a private key, a refresh or access token, a real Google client ID, project ID or key ID, a tenant ID, a real address or an internal host. Use only `example.com`/`example.org` and zero or obviously fake IDs. Tests generate their RSA keys at run time and write any key-file JSON into a temporary directory; no Google key-file fixture is committed (GitHub secret scanning flags them). The existing exceptions stay: the throwaway test keystore, the maintainer identity, and AWS's published SigV4 test values (owner grant of 2026-11-30).
- Never send real mail, publish, deploy or tag. The owner runs the live test and the release.
- Rule 0: only the two extension points, and no new dependency (no Google client library, no Angus or Jakarta Mail, not even in test scope). Add no option or hook that the requirements do not ask for. Failure messages carry fixed texts plus the HTTP status and allow-listed identifiers (Gmail `reason` and `status`, OAuth `error`). They never echo Google's free text, an address, a token, a key or an option value.
- Before coding against Google, read the current Google pages: Gmail `users.messages.send` and the upload guide, Gmail error handling and quotas, the service-account OAuth flow, the refresh-token flow. Where they differ from the spec or the research, follow Google's pages and note the difference in `docs/architecture.md`.

## Phase Details

### Phase 13: Gmail Transport and Google Tokens

**Goal**: A Java developer can build an account with transport `gmail` and a Google token provider, in either auth mode, and send one templated mail through it, with HTML and text, attachments, inline images, Cc, Bcc and Reply-To. A failure comes back as transient, permanent, sender-rejected or auth-required. All of it is proven offline, and the owner has a live test ready.
**Depends on**: Phase 12
**Requirements**: GAUTH-01, GAUTH-02, GAUTH-03, GAUTH-04, GAUTH-05, MIME-01, MIME-02, MIME-03, MIME-04, GMAIL-01, GMAIL-02, GMAIL-03, GMAIL-04, GMAIL-05, TEST-05
**Success Criteria** (what must be TRUE):
  1. The phase's first commit makes git ignore Google service-account and OAuth-client JSON key files, before any such file can exist. It uses named patterns, not every `*.json`, since `.planning/config.json` is tracked. A key file dropped into the working tree shows up neither as untracked nor in `git add -A`.
  2. `GoogleCredentials` (one public class in package `google`) gets an access token from a WireMock token endpoint in both modes. Service account: a key or its JSON key file plus the mailbox to act for, with an RS256 JWT signed on the JDK that verifies with the matching public key. Refresh token: client ID, client secret and a refresh token the consumer brings. The token is cached with a 5-minute margin, fetched once under concurrent callers and dropped by `freshAccessToken`. Token 4xx answers are auth-required with a fixed hint per OAuth `error` value; 429, 5xx and I/O are transient. No message and no `toString` holds a secret, assertion, token, private key or Google's free text.
  3. The MIME message the transport writes parses without defects in an independent MIME parser (one recorded check). It has From with display name, To, Cc, Bcc, Reply-To, Subject, Date and MIME-Version, CRLF line ends, base64 bodies in lines of at most 76 characters, and an alternative, related or mixed level only where it has more than one child. Non-ASCII subjects and names become folded RFC 2047 encoded-words, and non-ASCII file names use RFC 2231 `filename*`. No value in a mail can add a header or end a part early.
  4. `gmail` resolves from the built-in list. Sent through `Mailer` to WireMock, a mail goes out as one `POST /upload/gmail/v1/users/me/messages/send?uploadType=media` with `Content-Type: message/rfc822` and a bearer token. Account build fails without a token provider or with an option other than `baseUrl`. `validate` rejects more than 500 recipients, a message over the size constant and a too-long subject before any token request, never naming an address. A 401 is retried once with a fresh token. One WireMock stub per error row proves the mapping: quota 403s, 429 and 5xx are transient (with `Retry-After` seconds when sent); other 403s and a second 401 are auth-required; 400 `failedPrecondition` is sender-rejected; other 4xx are permanent. Messages carry the status and reason only.
  5. The Javadoc of the transport and `GoogleCredentials` states they are safe for concurrent use, and nothing logs a token, body or MIME. The import-rule test, seen red once, keeps `gmail` and `google` apart from each other and from `graph`, `entra` and `ses`. `./mvnw verify` is green offline. `LiveGmailTest` (tag `live`, run with `-Plive`, skipped without its variables, which `.env.sample` lists with where each value comes from) is ready for the owner and prints one report-safe line per case for both auth modes.
**Plans**: 4/4 plans executed

Plans:
**Wave 1**
- [x] 13-01-PLAN.md — Git-ignore Google key files (the first commit), then the MIME writer with a strict test-only reader, the encoded-word pin, injection refusals and the size estimate

**Wave 2** *(blocked on Wave 1 completion)*
- [x] 13-02-PLAN.md — GoogleCredentials for both auth modes (refresh-token tracer, service-account RS256 JWT), cache and error proofs, early Temurin 17 CI round-trip (owner push)

**Wave 3** *(blocked on Wave 2 completion)*
- [x] 13-03-PLAN.md — gmail provider and transport registered as built-in (end-to-end tracer), options and limits before any token request, error mapping and the one 401 retry

**Wave 4** *(blocked on Wave 3 completion)*
- [x] 13-04-PLAN.md — LiveGmailTest and the .env.sample block for both modes, the Google notes in docs/architecture.md, the phase gate and the STOP report
**UI hint**: no

**Notes for planning:**
- Suggested order (research): `.gitignore` first; the MIME writer next (riskiest, no dependencies) with a test-only reader; `GoogleCredentials` (refresh flow, cache and errors, then JWT and PKCS#8 parsing), with the import-rule test extended in the commit that creates `google`; then the provider and transport, with the built-in list line, `TransportRegistryTest` and the import-rule test in one commit; `LiveGmailTest`, the `.env.sample` live-test block and the phase gate last.
- The request shape is media upload (GMAIL-01). This replaces the research default of a JSON `raw` body.
- Settled defaults, each correctable after the live test: one class with two factory families; base64 for every body (no quoted-printable); the RFC 2047 encoder is its own copy in `gmail` (the import rule forbids sharing with `ses`), folds with `CRLF SP` where the SES copy joins with a space, and a test pins the encoded words of both copies equal; 400 `failedPrecondition` is sender-rejected (low confidence); the size constant counts the encoded bytes and its value comes from the current Google page; the token endpoint is a constant and the key file's `token_uri` is ignored; JWT `iat` is now minus 30 s and `exp` is `iat` plus 600 s; ASCII file names are plain quoted and only non-ASCII names use `filename*`; the independent parse check is a one-time recorded run, with no committed script.
- Settled 2026-12-04 (correctable): `LiveGmailTest` gets one optional blocked-attachment-type case behind its own variable, like the SES size probe, so LATER-07 (local blocked-type list) has evidence.
- Research flag: only the live run can settle Bcc stripping, From rewriting, the real size ceiling, `Message-ID`, the meaning of `failedPrecondition` and the other error rows. Plan no speculative fallback for them.

**STOP checkpoint (hard stop after this phase):** When Phase 13 is verified and committed, report to the owner and stop. Claude does not run the live test and sends no real mail. The owner runs `LiveGmailTest` with `-Plive` for both auth modes and reports sanitised results, with no key, client ID, project ID, token or real address:
- Each case: plain, umlaut subject and display name, attachment, inline image (shown inline in the mail client), Bcc (received by the Bcc mailbox, and absent from the To copy under "Show original"), a foreign From (kept, rewritten or refused), and the size ladder (largest size accepted).
- Whether the received mail has a `Message-ID` and who set it.
- The status, `reason` and `status` field for the error rows the owner can provoke: wrong secret, revoked refresh token, missing delegation. Whether `Retry-After` ever appears.
- Anything that differed from the Google pages read in Phase 13.

Phases 14 and 15 start from this report. Three findings would bring a future requirement forward, each an owner decision: Bcc delivered as a header (LATER-08, one send per Bcc recipient), a size-ladder failure below the target (LATER-06, resumable upload), and a blocked type refused by the API (LATER-07, local blocked-type list). A correction too large for Phase 14 becomes an inserted Phase 13.1.

### Phase 14: Live Findings and Gmail in the Serial-Mail Sample

**Goal**: The Gmail transport behaves the way Gmail answered in the owner's live run, and a campaign author can send a serial mail through Gmail by pointing `account.properties` at a Gmail account in either auth mode. The live-findings plans start only after the owner's live-test report from the Phase 13 STOP checkpoint; the sample plans may run first (owner decision 2026-12-05).
**Depends on**: Phase 13
**Requirements**: TEST-06, CLI-22, CLI-23, CLI-24, CLI-25, CLI-26
**Success Criteria** (what must be TRUE):
  1. The owner's sanitised live findings are recorded row by row (live-confirmed or WireMock-only) for Phase 15's live-status column. The error mapping, the size constant and the Bcc handling in code match them, and every error row still has its WireMock test.
  2. An `account.properties` with `transport=gmail` sends the example campaign through Gmail on WireMock in both modes: a service-account key file path, or a client ID with secret and refresh token read from named environment variables. A rerun sends nothing. Mixed or missing keys fail pre-flight with exit 2, naming the key and never a value. Graph and SES account files work unchanged.
  3. Pre-flight warns when a Gmail campaign has more than 500 rows, and fails in service-account mode when the account's from-address is not the delegated mailbox.
  4. A `send` run through any transport stops with exit 3 after 3 rows in a row that failed transiently after all retries, and `send --help` says so.
  5. The example and dev Gmail account files and the `.env.sample` Gmail entries ship with placeholders only, and the example Gmail account file sends the example campaign on WireMock as it is. No secret, refresh token or private key appears in stdout, stderr or the journal of an end-to-end run.
**Plans**: 2/6 plans executed

Plans (owner decision 2026-12-05: the sample plans first, the live-findings plans last):
**Wave 1**
- [x] 14-01-PLAN.md — `transport=gmail` in an account file sends the example campaign on WireMock in both modes (tracer), then the Gmail pre-flight checks: one mode per file, the delegated mailbox (CLI-24), unset variables, unusable key files

**Wave 2** *(blocked on Wave 1 completion)*
- [x] 14-02-PLAN.md — Stop after 3 rows in a row that failed transiently, for every transport, with `--help`, the Gmail retry and auth stop, and the 500-row Gmail warning

**Wave 3** *(blocked on Wave 2 completion)*
- [ ] 14-03-PLAN.md — The example Gmail account file sends as shipped (tracer); the two Gmail dev account files and their mention in `.env.sample`

**Wave 4** *(blocked on Wave 3 completion; starts with a blocking checkpoint for the owner's live report)*
- [ ] 14-04-PLAN.md — The live report recorded in 13-UAT.md, and 14-LIVE-FINDINGS.md row by row with one decision line each for the mapping, size limit, Bcc, token errors, blocked type and mailbox check (the owner decides what D-04 does not settle, at a declared checkpoint)

**Wave 5** *(blocked on Wave 4 completion)*
- [ ] 14-05-PLAN.md — The current Google pages read first, then the error mapping, token allow-list, size limit and Bcc handling aligned with the findings, each correction test first, every error row keeping its WireMock test

**Wave 6** *(blocked on Wave 5 completion)*
- [ ] 14-06-PLAN.md — The delegated-mailbox rule as the live run decided it, the corrected architecture notes with the Google page differences, the phase gate, and the owner's push checked on Temurin 17 CI step by step
**UI hint**: no

**Notes for planning:**
- Plan order (owner decision 2026-12-05, recorded in 14-CONTEXT.md): the sample plans (CLI-22 to CLI-26) come first, because they do not depend on the live report. The live-findings plans (TEST-06) come last and start with a blocking checkpoint for the owner's report. They may still relax the delegated-mailbox check in criterion 3 to a warning; if they do, criterion 3 and CLI-24 are reworded in the same commit.
- CLI-26 asks for a dev Gmail account file that both ships and is git-ignored. The existing dev files (`dev-account.properties`, `dev-account-ses.properties`) are tracked and hold only `${NAME}` references, so nothing secret is in them. Settled 2026-12-04 (correctable): the dev Gmail account file follows the same pattern (tracked, `${NAME}` references only, no ignore entry); the `.gitignore` part of CLI-26 is the JSON key files from Phase 13. CLI-26's wording is aligned.
- The stop after 3 transient rows in a row (CLI-25) touches the shared send loop, so the Graph and SES end-to-end tests must stay green; any test changed to fit the new stop is named in the plan.

### Phase 15: Gmail Docs

**Goal**: The owner can go from an empty Google Cloud project to a sent Gmail campaign, in either auth mode, by following `docs/gmail-setup.md`, and the spec, `docs/architecture.md` and the README describe the Gmail transport as it behaved live.
**Depends on**: Phase 14
**Requirements**: DOCS-10, DOCS-11
**Success Criteria** (what must be TRUE):
  1. `docs/gmail-setup.md` takes the owner, for both modes, from an empty Google Cloud project to a campaign whose second run sends nothing. It covers API enablement, the key-creation org policy (name checked on the current Google page), domain-wide delegation with the numeric client ID and up to 24 hours of propagation, the OAuth app "In production" step (refresh tokens expire after 7 days in Testing), the sending limits, and what a 200 answer means. Every example value uses `example.com` or an obviously fake ID.
  2. The spec has a new section 10.6 for the Gmail transport (options, request, limits, error table), and its error table has a live-status column filled from the Phase 14 findings. `docs/architecture.md` lists each difference from Google's documentation found in Phases 13 and 14.
  3. The README describes the Gmail transport with an account example that compiles as written, and its sample section shows `transport=gmail`.
**Plans**: TBD
**UI hint**: no

## Coverage

| Phase | Requirements | Count |
|-------|--------------|-------|
| 13. Gmail Transport and Google Tokens | GAUTH-01..05, MIME-01..04, GMAIL-01..05, TEST-05 | 15 |
| 14. Live Findings and Gmail in the Serial-Mail Sample | TEST-06, CLI-22..26 | 6 |
| 15. Gmail Docs | DOCS-10, DOCS-11 | 2 |

Mapped: 23/23 v0.4.0 requirements. No orphans, no duplicates.

Two requirements are closed in Phase 14 but have one part delivered early in Phase 13, as TEST-04 did in v0.3.0:
- CLI-26 (Gmail account files, `.env.sample` entries and `.gitignore`) maps to Phase 14, where the account files can be tested against the sample's new `transport=gmail`. Its `.gitignore` part lands in Phase 13's first commit (criterion 1), because key files may appear as soon as the owner prepares the live test. The `.env.sample` variables for `LiveGmailTest` also land in Phase 13 (criterion 5), since the owner needs them at the hard stop.
- TEST-05 (`LiveGmailTest`) maps to Phase 13, because the hard stop needs it. TEST-06 (live findings applied) maps to Phase 14.

## Progress

**Execution Order:**
Phases execute in numeric order: 13 → STOP (owner runs `LiveGmailTest`) → 14 → 15

| Phase | Milestone | Plans Complete | Status | Completed |
|-------|-----------|----------------|--------|-----------|
| 1. Library Core | v0.1.0 | 7/7 | Complete | 2026-11-21 |
| 2. Serial-Mail Sample | v0.1.0 | 4/4 | Complete | 2026-11-22 |
| 3. Graph and Entra | v0.1.0 | 6/6 | Complete | 2026-11-22 |
| 4. Docs and Release Readiness | v0.1.0 | 5/5 | Complete | 2026-11-22 |
| 5. Inline Images in Core and Graph | v0.2.0 | 2/2 | Complete | 2026-11-23 |
| 6. Inline Images in the Serial-Mail Sample | v0.2.0 | 2/2 | Complete | 2026-11-23 |
| 7. HTML Image Helper Module | v0.2.0 | 4/4 | Complete | 2026-11-23 |
| 8. Docs and Release Readiness | v0.2.0 | 3/3 | Complete | 2026-11-23 |
| 9. v0.2.0 tech debt cleanup | v0.2.0 | 3/3 | Complete | 2026-11-24 |
| 10. SES Transport | v0.3.0 | 4/4 | Complete | 2026-12-01 |
| 11. Live Findings and SES in the Serial-Mail Sample | v0.3.0 | 3/3 | Complete | 2026-12-01 |
| 12. SES Docs | v0.3.0 | 3/3 | Complete | 2026-12-04 |
| 13. Gmail Transport and Google Tokens | v0.4.0 | 4/4 | In Progress | - |
| 14. Live Findings and Gmail in the Serial-Mail Sample | v0.4.0 | 2/6 | In Progress | - |
| 15. Gmail Docs | v0.4.0 | 0/TBD | Not started | - |
