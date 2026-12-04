# Roadmap: morimail

## Milestones

- ✅ **v0.1.0 MVP**: Phases 1-4, shipped 2026-11-22. Full details are in [milestones/v0.1.0-ROADMAP.md](milestones/v0.1.0-ROADMAP.md).
- ✅ **v0.2.0 Inline Images**: Phases 5-9, shipped 2026-11-24 (released as 0.2.0 by the owner; the Phase 9 fixes ship with 0.3.0). Full details are in [milestones/v0.2.0-ROADMAP.md](milestones/v0.2.0-ROADMAP.md).
- 🚧 **v0.3.0 Amazon SES Support**: Phases 10-12, in progress.

## Overview

v0.3.0 adds a second built-in transport, `ses`, so that a consumer can send the same templated mail through Amazon SES by changing only the account. The work comes in three slices. Phase 10 does all the library work:
- AWS Signature V4 on the JDK
- the `ses` provider in the built-in list
- the SES v2 `SendEmail` body with HTML and text, attachments and inline images
- the SES limits in `validate`
- the mapping of SES errors to the three categories

All of it is proven offline against AWS's published signing test vectors and WireMock. Phase 10 also ships the owner's `LiveSesTest` and ends at a hard stop. Phase 11 starts from the owner's live findings and makes the error mapping and limits match them. Then it lets the serial-mail sample send a campaign through an SES account. Phase 12 writes `docs/ses-setup.md` and updates the spec, `docs/architecture.md` and the README, including the live status of each error row.

## Phases

**Phase Numbering:**
- Integer phases (10, 11, 12): Planned milestone work, continuing from v0.2.0
- Decimal phases (for example 10.1): Urgent insertions (marked with INSERTED), such as a signing or error-mapping correction after the owner's live test that is too large for Phase 11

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

### 🚧 v0.3.0 Amazon SES Support (In Progress)

**Milestone Goal:** A consumer can send the same templated mail (attachments and inline images included) through Amazon SES instead of Graph by changing only the account, and gets the same transient / permanent / auth-required error categories back.

- [x] **Phase 10: SES Transport** - Built-in `ses` transport: SigV4 signing on the JDK, account options, the SES v2 `SendEmail` body (HTML and text, attachments, inline images), SES limits in `validate` and the error mapping, all proven offline. Ships `LiveSesTest` and ends at the owner's live-test STOP. (completed 2026-12-01)
- [x] **Phase 11: Live Findings and SES in the Serial-Mail Sample** - Error mapping and limits corrected from the owner's live run, then `transport=ses` in `account.properties` with secrets read from named environment variables, proven end to end against WireMock (completed 2026-12-01)
- [x] **Phase 12: SES Docs** - `docs/ses-setup.md` from an empty AWS account to a sent campaign, and the spec, `docs/architecture.md` and README describing the SES transport with a live-status column (completed 2026-12-04)

> **HARD STOP between Phase 10 and Phase 11 (owner live test, REQUIREMENTS.md default 8).** When Phase 10 is verified and committed, report to the owner and stop. Claude does not run the live test and sends no real mail. The owner runs `LiveSesTest` with `-Plive` and reports sanitised results. Phases 11 and 12 do not start before that report. See the checkpoint block under Phase 10.

## Phase Gates

These apply to every phase. They come from the binding spec (§11, §13.4) and carry over from v0.2.0.

- A phase is done only when `./mvnw verify` is green with no network access and the work is committed. Author and committer of every commit is Stephan Wald <stephan@morisoft.de>. Check this after each commit with `git log -1 --format='%an <%ae> / %cn <%ce>'`.
- Javadoc stays doclint-clean, and every new or changed public type states its thread safety. The scoped release build (`./mvnw -Prelease verify -Dgpg.skip -pl morimail,morimail-html -am`) stays green (D-20: release builds are scoped and the test-jar stays reactor-only). Only JDK 21 is installed locally, so plan an early CI round-trip on Temurin 17 for each phase that touches Javadoc or runtime-sensitive code (the signer's JDK crypto counts).
- No file, fixture or commit contains a secret, a real access key, a real AWS account ID, a tenant ID, a real address or an internal host. Use only `example.com`/`example.org`, zero GUIDs, AWS's documented example key ID `AKIAIOSFODNN7EXAMPLE` and the example account ID `123456789012`. Owner-granted exception (2026-11-30), a third one next to the test keystore and the maintainer identity: AWS's published example and test-suite values are public test data and may appear in `SigV4Test` and in `.planning` docs. These are `AKIDEXAMPLE`, the example secret `wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY` and its variants, the SigV4 test-suite session token, and the SES-shaped vectors derived from them. Every other test uses `AKIAIOSFODNN7EXAMPLE` with the placeholders `test-secret` and `test-session-token+/=`. Git history (commit cbe37bb, the v0.3.0 research docs) stays as it is.
- Never send real mail, publish, deploy or tag. The owner runs the live test and the release.
- Rule 0: only the two extension points, and no new dependency (no AWS SDK, no Angus Mail). Credentials travel in the opaque options map. Add no option or hook that the requirements do not ask for. Failure messages carry fixed texts plus the status, the cleaned error type and the request id. They never echo an option value, an address, an ARN or an account ID.
- Before coding against SES or SigV4, read the current AWS pages: SES v2 `SendEmail`, `Attachment`, common errors, SES quotas and the SigV4 signing guide. Where they differ from the spec or the research, follow the AWS docs and note the difference in `docs/architecture.md`.

## Phase Details

### Phase 10: SES Transport

**Goal**: A Java developer can build an account with transport `ses` and send one templated mail through it, with HTML and text, attachments and inline images. The request is signed with AWS Signature V4 on the JDK, and a failure comes back as transient, permanent or auth-required. All of it is proven offline.
**Depends on**: Phase 9 (v0.2.0 shipped)
**Requirements**: SIGV-01, SIGV-02, SIGV-03, SES-01, SES-02, SES-03, SES-04, SES-05, SES-06, SES-07, SES-08, SES-09
**Success Criteria** (what must be TRUE):
  1. Using JDK crypto only, with signing name `ses` and the account's region, the signer reproduces AWS's published SigV4 test-suite signatures offline. Research picked `get-vanilla`, `post-x-www-form-urlencoded` and `post-sts-token/post-sts-header-before`. A session token is sent and signed as `x-amz-security-token`, and an absent or blank token adds no header. Against WireMock on a random port, the signed `host` equals the `Host` header that the JDK `HttpClient` actually sent.
  2. A developer builds an account with transport `ses`, the options `region`, `accessKeyId`, `secretAccessKey` and an optional `sessionToken`, and no `TokenProvider`. `ses` resolves from the built-in list without a `ServiceLoader` entry. Each of these fails at account build with a message that names the key and never its value: a missing key, an unknown key, a malformed region, a non-null auth.
  3. Sent through `Mailer` to WireMock, a mail within the SES limits goes out as one SES v2 `SendEmail` POST. A mail outside them is rejected by `validate` before any request.
     - The POST carries the sender with its display name (one or more RFC 2047 encoded-words for a non-ASCII name, each at most 75 characters; owner decision 2026-11-30), To, Cc, Bcc, Reply-To and a UTF-8 subject.
     - A mail with both HTML and text carries both as alternatives.
     - Each file attachment is a BASE64 `ATTACHMENT` part, and its bytes, including bytes above 0x7F, decode intact. Each inline image is an `INLINE` part whose bare content ID matches the `cid:` references in the HTML.
     - `validate` rejects each of these: an estimated size above 40,000,000 bytes after base64, more than 50 recipients across To, Cc and Bcc, a file name over 255 characters, a content ID or content type over 78 characters, a non-ASCII local part, a file extension that SES blocks. The message names the file and the limit, never an address.
  4. One WireMock stub per error-table row proves the mapping. The SES error type decides first (`x-amzn-ErrorType`, then `__type`, then `code`), and the status class is the fallback:
     - throttling, 5xx and network failures are transient, with `retryAfter` when SES sends `Retry-After`
     - bad or expired credentials, signature errors, sending paused and account suspended are auth-required
     - a 401 or 403 with no known error type is auth-required too (owner decision A3 of 2026-12-01)
     - `AccessDeniedException` is sender-rejected
     - `MessageRejected` and any other 4xx are permanent

     A stub body that holds an address, an ARN and something that looks like a canonical request leaves none of them in the failure message. The message carries only the HTTP status, the cleaned error type and the request id.
  5. The Javadoc of the SES provider and the SES transport states that they are safe for concurrent use. The core, `graph` and `entra` packages are unchanged except for the built-in list line, the import-rule test and `TransportRegistryTest`, which checks the new built-in. The import-rule test now also keeps `ses` apart from `graph` and `entra`, and it was seen red once before being trusted. `./mvnw verify` is green offline. `LiveSesTest` (tag `live`, run with `-Plive`, configured through environment variables) is skipped by default and ready for the owner. It covers a plain send, an umlaut subject and display name, a PDF attachment and an inline image.
**Plans**: 4/4 plans complete

Plans:
**Wave 1**
- [x] 10-01-PLAN.md — Signed SES send end to end (SigV4 proven by the AWS vectors), `ses` in the built-in list, import rule seen red; early Temurin 17 CI round-trip (owner pushes)

**Wave 2** *(blocked on Wave 1 completion)*
- [x] 10-02-PLAN.md — Full SendEmail body (display name, Cc, Bcc, Reply-To, HTML and text, attachments, inline images) and the SES limits in `validate` with the dated extension list

**Wave 3** *(blocked on Wave 2 completion)*
- [x] 10-03-PLAN.md — SES error table (type first, status-class fallback, one stub per row) and no server text in failure messages

**Wave 4** *(blocked on Wave 3 completion)*
- [x] 10-04-PLAN.md — `LiveSesTest` for the owner, SES notes in docs/architecture.md, phase gate and STOP report

**Cross-cutting constraints:** <!-- gsd:generated -->
- `./mvnw -B -ntp -o verify` passes after both commits; each commit carries the maintainer identity and the Co-Authored-By trailer

**UI hint**: no

**Notes for planning:**
- Suggested order (research): the signer first, as the tracer, proven by the known-answer vectors. Then the built-in list line and the generalised import-rule test in one commit. Then the body, `validate` and the error table. `LiveSesTest` and the phase gate come last.
- REQUIREMENTS.md defaults 1 to 6 apply, and each can be corrected after the live test:
  - `AccessDeniedException` maps to sender-rejected.
  - `MessageRejected` maps to permanent by its error name.
  - Throttling maps to transient by its error name.
  - The blocked extensions are one dated constant in `validate`, copied from the live AWS page.
  - `baseUrl` is a public option (https, or http for loopback only).
  - The `HttpClient` is forced to HTTP/1.1.
- Recipients are sent as bare addresses. Display names on recipients are deferred (SESF-02).
- Research flag: only the live run can settle the error rows, the non-ASCII display name, the content-ID form on the wire and inline rendering. Plan no speculative fallback for them.

**STOP checkpoint (hard stop after this phase, REQUIREMENTS.md default 8):** When Phase 10 is verified and committed, report to the owner and stop. Claude does not run the live test and sends no real mail. The owner runs `LiveSesTest` with `-Plive` and reports sanitised results, with no key, account ID, ARN or real address:
- The four `LiveSesTest` cases:
  - the plain send returns normally (a normal return means SES answered 2xx; the library does not return the `MessageId`), and the mail arrives with both HTML and text
  - how the mail client shows the umlaut subject and display name
  - the PDF opens
  - the inline image shows inline in the mail client (Outlook and Gmail where available)
- The request-id and error-type headers seen on the responses, and whether `Retry-After` ever appears.
- Only where they are easy to produce:
  - the error type and status for an unverified sender, an unverified recipient in the sandbox, a missing IAM grant and a wrong access key
  - a library send just below the 40,000,000-byte estimate
- Anything that differed from the AWS docs read in Phase 10.

Phases 11 and 12 start from this report. A rejected signature, or a correction too large for Phase 11, becomes an inserted Phase 10.1.

### Phase 11: Live Findings and SES in the Serial-Mail Sample

**Goal**: The SES transport behaves the way real SES answered in the owner's live run, and a campaign author can send a serial mail through SES by pointing `account.properties` at an SES account.
**Depends on**: Phase 10 and the owner's live-test report (STOP checkpoint)
**Requirements**: TEST-04, CLI-19, CLI-20, CLI-21
**Success Criteria** (what must be TRUE):
  1. The owner's sanitised live findings are applied. The SES error mapping and the limits in code match the real responses, and every error-table row still has its WireMock test. The findings are recorded in the phase files, including what stayed unconfirmed, for Phase 12's live-status column. `LiveSesTest` still covers the plain send, the umlaut subject and display name, the PDF attachment and the inline image.
  2. An `account.properties` with `transport=ses`, `region`, a literal `accessKeyId`, `secretAccessKeyEnv` and an optional `sessionTokenEnv` sends the example campaign through SES against WireMock. A rerun sends nothing, a transient failure is retried, and an auth failure stops the run with exit 3. An existing Graph account file without a `transport` key works unchanged.
  3. Pre-flight stops with exit 2 when a named environment variable is missing or an SES key is bad. The message names the key or the variable and never a value. A row that breaks an SES limit from `validate` is reported in the same pre-flight.
  4. No secret and no session token appears in any output of the end-to-end run. The example and dev SES account files and the `.env.sample` entries ship. They use AWS's documented example key ID and contain no real value.
**Plans**: 3/3 plans complete

Plans:
**Wave 1**
- [x] 11-01-PLAN.md — SES live findings recorded row by row for Phase 12 (live-confirmed or WireMock-only), SES-07 and Phase 10 criterion 4 aligned with decision A3, stale SesTransport comments updated (TEST-04)

**Wave 2** *(blocked on 11-01: shared build directory and git index)*
- [x] 11-02-PLAN.md — `transport=ses` in the sample's account file: the example campaign through SES on WireMock with rerun, then the SES pre-flight checks and `--help` (CLI-19, CLI-20)

**Wave 3** *(blocked on 11-02)*
- [x] 11-03-PLAN.md — Shipped `account-ses.properties`, `dev-account-ses.properties` and `.env.sample` SES entries; retry, auth stop (exit 3) and credential hygiene end to end (CLI-21)

**UI hint**: no

### Phase 12: SES Docs

**Goal**: The owner can go from an empty AWS account to a sent SES campaign by following `docs/ses-setup.md`, and the spec, `docs/architecture.md` and the README describe the SES transport as it behaved live.
**Depends on**: Phase 11
**Requirements**: DOCS-08, DOCS-09
**Success Criteria** (what must be TRUE):
  1. `docs/ses-setup.md` takes the owner from an empty AWS account to a campaign whose second run sends nothing. It covers, in order: the region, identity verification, the sandbox and production access, a minimal IAM policy, credentials for the sample, a default configuration set on the identity, and the at-least-once and daily-quota notes. The IAM actions and the resource format come from the current AWS page. Every example value is an AWS documented example (`AKIAIOSFODNN7EXAMPLE`, `123456789012`) or uses `example.com`.
  2. The spec and `docs/architecture.md` describe the SES transport: options, body, limits and error table. The error table has a live-status column filled from the Phase 11 findings. Both documents list each deviation from the AWS documentation found in Phases 10 and 11.
  3. The README describes the SES transport with a copyable account example that compiles as written, and its sample section shows `transport=ses`.
**Plans**: 3/3 plans complete

Plans:
**Wave 1**
- [x] 12-01-PLAN.md — Spec section 10.5 (options, call and body, limits and error tables with live status, setup-guide list, AWS differences) and SES named in the spec header and sections 1-4, 9, 12, 13.2; architecture.md SES section and AWS differences (DOCS-09)

**Wave 2** *(blocked on 12-01: shared working tree, git index and build directory)*
- [x] 12-02-PLAN.md — `docs/ses-setup.md` from an empty AWS account to a rerun that sends nothing, plus the `.env.sample` access-key hint (DOCS-08)

**Wave 3** *(blocked on 12-02)*
- [x] 12-03-PLAN.md — README: Amazon SES section with a compiling account example, `transport=ses` sample run, both transports, 0.3.0, per-transport limits; phase-wide hygiene, link and scope gate (DOCS-09)
**UI hint**: no

## Coverage

| Phase | Requirements | Count |
|-------|--------------|-------|
| 10. SES Transport | SIGV-01..03, SES-01..09 | 12 |
| 11. Live Findings and SES in the Serial-Mail Sample | TEST-04, CLI-19..21 | 4 |
| 12. SES Docs | DOCS-08, DOCS-09 | 2 |

Mapped: 18/18 v0.3.0 requirements. No orphans, no duplicates. REQUIREMENTS.md first counted 17. The list holds 18 IDs, and the count there is corrected.

TEST-04 is mapped to Phase 11, where it is closed. Phase 10 writes `LiveSesTest` (criterion 5) because the hard stop needs it. Phase 11 completes the requirement by bringing the code in line with the live results.

## Progress

**Execution Order:**
Phases execute in numeric order: 10 → STOP (owner runs `LiveSesTest`) → 11 → 12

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
| 10. SES Transport | v0.3.0 | 4/4 | Complete    | 2026-12-01 |
| 11. Live Findings and SES in the Serial-Mail Sample | v0.3.0 | 3/3 | Complete    | 2026-12-01 |
| 12. SES Docs | v0.3.0 | 3/3 | Complete    | 2026-12-04 |
