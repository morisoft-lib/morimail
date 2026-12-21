---
gsd_state_version: "1.0"
milestone: v0.4.0
milestone_name: Gmail Transport
current_phase: 14
current_phase_name: Live Findings and Gmail in the Serial-Mail Sample
status: executing
stopped_at: "14-04 Task 1 checkpoint: waiting for the owner's live Gmail report (13-UAT.md test 2); 14-05 and 14-06 wait on 14-04"
last_updated: "2026-12-21T09:29:32.653Z"
last_activity: 2026-12-21
last_activity_desc: Plans 14-01..14-03 done, CI green on 0df6247; paused at the 14-04 live-report checkpoint
state_head: c950abad8f77af45de33a0bfa8e0c157dc4f9649
progress:
  total_phases: 3
  completed_phases: 0
  total_plans: 10
  completed_plans: 7
  percent: 0
---

# Project State

## Project Reference

See: .planning/PROJECT.md (updated 2026-12-04 after starting the v0.4.0 milestone)

**Core value:** A consumer can send one templated mail with attachments through Microsoft Graph as an Entra app, through Amazon SES, or (from 0.4.0) through the Gmail API, using only the JDK and Jackson, and get back a clear error category (transient / permanent / auth-required) that tells them what to do next.
**Current focus:** Phase 14 — Live Findings and Gmail in the Serial-Mail Sample

## Current Position

Phase: 14 (Live Findings and Gmail in the Serial-Mail Sample) — EXECUTING
Plan: 4 of 6
Status: Paused at checkpoint (14-04 Task 1, owner live Gmail report)
Last activity: 2026-12-21 - Completed fast task: stop after three transient failures named in spec, entra-setup and README

Progress: [░░░░░░░░░░] 0%

## Performance Metrics

**Velocity:**
- Total plans completed: 46
- Average duration: -
- Total execution time: 0.0 hours

**By Phase:**

| Phase | Plans | Total | Avg/Plan |
|-------|-------|-------|----------|
| 01 | 7 | - | - |
| 02 | 4 | - | - |
| 03 | 6 | - | - |
| 04 | 5 | - | - |
| 05 | 2 | - | - |
| 06 | 2 | - | - |
| 07 | 4 | - | - |
| 08 | 3 | - | - |
| 09 | 3 | - | - |
| 10 | 4 | - | - |
| 11 | 3 | - | - |
| 12 | 3 | - | - |

**Recent Trend:**
- Last 5 plans: -
- Trend: -

*Updated after each plan completion*
**Per-Plan Metrics:**

| Plan | Duration | Tasks | Files |
|------|----------|-------|-------|
| Phase 01 P01 | 20min | 2 tasks | 9 files |
| Phase 01 P02 | 5min | 2 tasks | 8 files |
| Phase 01 P03 | 2 min | 2 tasks | 14 files |
| Phase 01 P04 | 12min | 2 tasks | 12 files |
| Phase 01 P05 | 25 min | 3 tasks | 7 files |
| Phase 01 P06 | 5 min | 3 tasks | 10 files |
| Phase 01 P07 | 2 min | 1 tasks | 1 files |
| Phase 02 P01 | 15 min | 3 tasks | 10 files |
| Phase 02 P02 | 12 min | 3 tasks | 5 files |
| Phase 02 P03 | 5 min | 3 tasks | 5 files |
| Phase 02 P04 | 3 min | 2 tasks | 10 files |
| Phase 03 P01 | 25min | 2 tasks | 8 files |
| Phase 03 P02 | 25min | 3 tasks | 6 files |
| Phase 03 P03 | 20 min | 2 tasks | 5 files |
| Phase 03 P04 | 25min | 3 tasks | 2 files |
| Phase 03 P05 | 45min | 3 tasks | 8 files |
| Phase 03 P06 | 8 min | 3 tasks | 7 files |
| Phase 04 P01 | 12 min | 3 tasks | 7 files |
| Phase 04 P02 | 3 min | 1 tasks | 3 files |
| Phase 04 P03 | 6 min | 1 tasks | 1 files |
| Phase 04 P04 | 12 min | 2 tasks | 1 files |
| Phase 04 P05 | 5min | 1 tasks | 1 files |
| Phase 05 P01 | 6 min | 3 tasks | 6 files |
| Phase 05 P02 | 15 min | 2 tasks | 3 files |
| Phase 06 P01 | 22 min | 3 tasks | 5 files |
| Phase 06 P02 | 6 min | 2 tasks | 8 files |
| Phase 07 P01 | 12 min | 3 tasks | 7 files |
| Phase 07 P02 | 8 min | 2 tasks | 2 files |
| Phase 07 P03 | 5 min | 2 tasks | 3 files |
| Phase 07 P04 | 10 min | 2 tasks | 4 files |
| Phase 08 P01 | 3 min | 3 tasks | 5 files |
| Phase 08 P02 | 15 min | 2 tasks | 1 files |
| Phase 08 P03 | 12 min | 2 tasks | 1 files |
| Phase 09 P01 | 20 min | 3 tasks | 7 files |
| Phase 09 P02 | 15 min | 2 tasks | 3 files |
| Phase 09 P03 | about 15 min | 2 tasks | 5 files |
| Phase 11 P01 | 3 min | 2 tasks | 4 files |
| Phase 11 P02 | 4 min | 2 tasks | 8 files |
| Phase 11 P03 | 9 min | 3 tasks | 6 files |
| Phase 12 P01 | 5 min | 3 tasks | 2 files |
| Phase 12 P02 | 8 min | 2 tasks | 2 files |
| Phase 12 P03 | 7 min | 2 tasks | 1 files |
| Phase 13 P01 | 11 min | 3 tasks | 7 files |
| Phase 13 P02 | 10min | 2 tasks | 5 files |
| Phase 13 P03 | 14min | 3 tasks | 11 files |
| Phase 13 P04 | 14 min | 2 tasks | 3 files |
| Phase 14 P01 | 25 min | 2 tasks | 9 files |
| Phase 14 P02 | 8 min | 3 tasks | 6 files |
| Phase 14 P03 | 25 min | 2 tasks | 6 files |

## Accumulated Context

### Decisions

Decisions are logged in PROJECT.md Key Decisions table.
v0.1.0, v0.2.0 and v0.3.0 decisions are archived in milestones/v0.*-ROADMAP.md, the phase files in milestones/v0.*-phases/, and the PROJECT.md Key Decisions table. Ones that still affect future work:

- Release builds are scoped: `-Prelease ... -pl morimail,morimail-html -am` (D-20); the test-jar is reactor-only and never published.
- `docs/release.md` deploys are guarded against `-SNAPSHOT` POMs; `main` is at `0.4.0-SNAPSHOT` after the 0.3.0 release.
- Graph failure messages carry the HTTP status, code and request-id only; SES failure messages carry status, error type and request id only. Gmail follows the same rule (status and allow-listed reason only).
- Graph inline images use `isInline` plus a bare `contentId` (confirmed live, Phase 5 UAT).
- The `cid:` pattern lives in the core and is copied into the sample (`Campaign`) and the helper (`HtmlImages`); each copy is pinned equal by a `cidPatternAgreesWithTheCore` test. A `cid:` id ends at `<`.
- `morimail-html` depends on `morimail` in compile scope (G-07-2).
- No new dependency for SES: SigV4 on JDK crypto, explicit credentials only, credentials and region in the opaque options map; SES v1 and the SMTP endpoint stay out.
- SES 401/403 with no known error type maps to auth-required (decision A3); a type is dropped from a mapping set only with a cited source for its status.
- Sample account files: `transport=graph|ses` (exact, absent means graph); a present `sessionTokenEnv` naming an unset or empty variable fails pre-flight (accepted in the Phase 11 UAT). Phase 14 adds `gmail`.
- [v0.4.0 roadmap]: Gmail sends by media upload (`uploadType=media`, `message/rfc822`), as GMAIL-01 states; this replaces the research default of a JSON `raw` body. Both Google token modes are one public class `GoogleCredentials` in package `google`. 400 `failedPrecondition` maps to sender-rejected (low confidence, settled live).
- [Phase 13]: MimeWriter treats a blank text or HTML body as absent (same rule as Mail.build) and writes an empty attachment as headers plus the blank line, so base64Length(0) = 0 and written length minus empty-file length equals the sum of base64Length
- [Phase 13]: 13-02: expires_in above 31,536,000 is an unusable token answer (auth-required), not clamped
- [Phase 13]: 13-03: baseUrl trailing slash dropped in the provider; validate stops measuring files once the running base64 sum passes 36,700,160 bytes
- [Phase 13]: 13-04: a RuntimeException in a live Gmail case is rethrown as an AssertionError carrying only its class name, because GoogleCredentials key-file errors name the file path
- [Phase 14]: AccountFile stays one record (16 components); SerialMail.mailer takes gmailBaseUrl and googleTokenEndpoint, null in realMailer; service-account subject is mailbox else from; mailbox check lives in AccountFile; transport matched exactly (graph, ses, gmail)
- [Phase 14]: 14-02: a run stops with exit 3 after 3 rows in a row that failed transiently after all retries, in the shared send loop (every transport, fixed constant, no flag); Gmail 500-row warning counts first --limit rows minus journal-accepted rows, dry run counts without the journal
- [Phase 14]: Example Gmail account file is in refresh-token mode; two dev Gmail files (service account, refresh token) because keys of both modes in one file fail pre-flight

### Pending Todos

None yet.

### Blockers/Concerns

- [v0.4.0 roadmap]: HARD STOP after Phase 13. The owner runs `LiveGmailTest` for both auth modes; Phases 14 and 15 wait for the sanitised report (Bcc, From, size ladder, `Message-ID`, error rows). Bcc delivered as a header, a size-ladder failure or a blocked type refused by the API would each bring a future requirement forward (LATER-08, LATER-06, LATER-07), as an owner decision.
- [v0.4.0 roadmap]: CLI-26 asks for a dev Gmail account file that both ships and is git-ignored. Roadmap default (correctable): tracked with `${NAME}` references only, like the existing dev files; `.gitignore` covers the Google JSON key files. Owner to confirm, then align CLI-26's wording.
- [v0.4.0 roadmap]: `LiveGmailTest` (TEST-05) has no blocked-attachment-type case, so LATER-07 would have no evidence. Recommendation: one optional case behind its own variable.
- [Phase 12]: UAT 3/3 passed on 2026-12-04 (owner followed docs/ses-setup.md live from an empty AWS account). Re-review IN-01 (planning IDs in public comments) fixed repo-wide in quick task 261204-abq. Still unconfirmed live for SES: 40,000,000-byte boundary, AccessDeniedException, throttling and Retry-After, temporary credentials, production access.
- [Phase 11]: Review findings triaged on 2026-12-02 in quick task 261202-awq (11-REVIEW-DISPOSITION.md): IN-01 to IN-03 fixed; WR-01 (a `${NAME}` in a key of the other transport still fails pre-flight) and WR-02 (a timeout after SES received the request is retried, so a mail can go out twice) accepted as documented. Security audit done (11-SECURITY.md: verified, 0 open threats).
- [Phase 10]: Owner's `LiveSesTest` run on 2026-12-01 (the hard-stop report, now delivered; details in 10-UAT.md): plain, umlaut, PDF and inline sends accepted; wrong secret -> 403 `InvalidSignatureException` -> auth-required; unverified sender -> 400 `MessageRejected` -> permanent; request id arrives in `x-amzn-RequestId`; a 29,980,000-byte attachment was accepted in about 1 s. Still unconfirmed live: `SignatureDoesNotMatch`, throttling, the 40,000,000-byte boundary, `AccessDeniedException`. Applied in Phase 11 (recorded in 11-LIVE-FINDINGS.md; SES-07 aligned with decision A3); the unconfirmed rows feed Phase 12's live-status column.
- [Phase 3]: Live test done: PS256 accepted, 403/404 rows confirmed, size limits are binary MiB. Still unverified live: `from` display name, shared mailbox as sender, out-of-scope RBAC, `MailboxNotEnabledForRESTAPI`, mailbox 401 (WireMock-covered only).
- [Checkpoint]: Owner confirmed `LICENSE` holder, `SECURITY.md` contact, `Co-Authored-By` trailer and the 20/min rate (Phase 3 UAT). The `saveToSentItems` default in the sample is still unconfirmed.
- [Phase 02]: The journal has no exclusive lock, so two concurrent runs on one campaign can double-send (review IN-06, left out under Rule 0); `attachments/` skips only dot-files, so `Thumbs.db`/`desktop.ini` are still attached. Phase 6 applied the same rule to `inline/` (dot-files skipped); `Thumbs.db` in `inline/` fails pre-flight as a non-image file.

### Quick Tasks Completed

| # | Description | Date | Commit | Directory |
|---|-------------|------|--------|-----------|
| 261204-h99 | Fix the two deferred review items: restore SignatureDoesNotMatch in SES AUTH_TYPES; reword WireMock POM comment | 2026-12-04 | cd0d02b | [261204-h99-fix-the-two-deferred-review-items-restor](./quick/261204-h99-fix-the-two-deferred-review-items-restor/) |
| 261221-bn6 | Admin setup manual for the Google and Microsoft portals; README table of transports and auth methods | 2026-12-21 | 6ae9a4a | [261221-bn6-admin-setup-manual-for-google-and-micros](./quick/261221-bn6-admin-setup-manual-for-google-and-micros/) |
| 261221-c2r | Add Amazon SES to the admin setup manual | 2026-12-21 | 668af11 | [261221-c2r-add-amazon-ses-to-the-admin-setup-manual](./quick/261221-c2r-add-amazon-ses-to-the-admin-setup-manual/) |
| 4 | Fix the exit codes in docs/ses-setup.md and add the 0.4.0 Gmail reminder to docs/release.md | 2026-12-21 | 6d1ca16 | — |
| 5 | Name the stop after three transient failures in docs/spec.md, docs/entra-setup.md and README | 2026-12-21 | c950aba | — |

### Roadmap Evolution

- Phase 7 added: HTML Image Helper Module (morimail-html, spec §10.4), owner request 2026-11-22; former Phase 7 Docs and Release Readiness renumbered to 8
- Phase 9 added: v0.2.0 tech debt cleanup (gaps from the v0.2.0 milestone audit)
- v0.3.0 roadmap created 2026-11-30: Phase 10 SES Transport, Phase 11 Live Findings and SES in the Serial-Mail Sample, Phase 12 SES Docs; hard stop after Phase 10
- v0.4.0 roadmap created 2026-12-04: Phase 13 Gmail Transport and Google Tokens, Phase 14 Live Findings and Gmail in the Serial-Mail Sample, Phase 15 Gmail Docs; hard stop after Phase 13

## Deferred Items

Items acknowledged and deferred at milestone close, most recent first:

| Category | Item | Status | Deferred At | Milestone |
|----------|------|--------|-------------|-----------|
| verification_gaps | Phases 5-9 VERIFICATION.md stale (covered files changed after verification) | passed, stale | 2026-11-24 | v0.2.0 |
| verification_gaps | Phases 1-4 VERIFICATION.md stale (covered files changed after verification) | passed, stale | 2026-11-22 | v0.1.0 |

## Session Continuity

Last session: 2026-12-05T11:07:57.336Z
Stopped at: Completed 14-03-PLAN.md
Resume file: None

## Operator Next Steps

- Approve the v0.4.0 roadmap, then start Phase 13 with /gsd-discuss-phase 13
