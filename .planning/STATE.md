---
gsd_state_version: "1.0"
milestone: v0.3.0
milestone_name: Amazon SES Support
current_phase: 12
status: completed
stopped_at: Phase 12 complete — all phases complete
last_updated: "2026-12-04T10:02:15.457Z"
last_activity: 2026-12-04
last_activity_desc: Phase 12 complete
state_head: e21f1c297f74b181655dd94050876d8baf781211
progress:
  total_phases: 3
  completed_phases: 3
  total_plans: 10
  completed_plans: 10
  percent: 100
---

# Project State

## Project Reference

See: .planning/PROJECT.md (updated 2026-12-04 after Phase 12)

**Core value:** A consumer can send one templated mail with attachments through Microsoft Graph as an Entra app, using only the JDK and Jackson, and get back a clear error category (transient / permanent / auth-required) that tells them what to do next.
**Current focus:** v0.3.0 complete — milestone close

## Current Position

Phase: 12
Plan: Not started
Status: All phases complete
Last activity: 2026-12-04 - Completed quick task 261204-c3k: Dry-run help names what a dry run skips; SES-09 names TransportRegistryTest; baseUrl in the SES guide

Progress: [██████████] 100%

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

## Accumulated Context

### Decisions

Decisions are logged in PROJECT.md Key Decisions table.
v0.1.0 and v0.2.0 decisions are archived in milestones/v0.1.0-ROADMAP.md, milestones/v0.2.0-ROADMAP.md, the phase files in milestones/v0.1.0-phases/ and milestones/v0.2.0-phases/, and the PROJECT.md Key Decisions table. Ones that still affect future work:

- Release builds are scoped: `-Prelease ... -pl morimail,morimail-html -am` (D-20); the test-jar is reactor-only and never published.
- Graph failure messages carry the HTTP status, code and request-id only.
- Graph inline images use `isInline` plus a bare `contentId` (confirmed live, Phase 5 UAT).
- The `cid:` pattern lives in the core and is copied into the sample (`Campaign`) and the helper (`HtmlImages`); each copy is pinned equal by a `cidPatternAgreesWithTheCore` test. A `cid:` id ends at `<`.
- `morimail-html` depends on `morimail` in compile scope (G-07-2).
- `docs/release.md` deploys are guarded against `-SNAPSHOT` POMs; `main` is at `0.3.0-SNAPSHOT` and Phase 9 work ships with 0.3.0.
- [v0.3.0 start]: No new dependency (no AWS SDK, no Angus Mail). Credentials are explicit only and travel with the region in the opaque transport options map (no `TokenProvider`, no new interface). SES v1 and the SES SMTP endpoint stay out.
- [v0.3.0 requirements]: REQUIREMENTS.md defaults 1-8 accepted by the owner on 2026-11-30, all correctable after the live test (AccessDenied → sender-rejected, MessageRejected → permanent by name, throttling → transient by name, blocked extensions in `validate`, public `baseUrl`, HTTP/1.1 forced, literal `accessKeyId` in the sample with secrets by environment variable name, hard stop after the transport phase).
- [v0.3.0 roadmap]: Three phases (coarse). The research's signer, provider and transport phases are merged into Phase 10. TEST-04 closes in Phase 11 after the live run. Phase 10 writes `LiveSesTest`.
- [Phase 11]: 11-01: the live SES run needs no mapping or limit change; findings recorded row by row in 11-LIVE-FINDINGS.md, SES-07 aligned with A3, SesTransport changed in comments only
- [Phase 11]: 11-02: sessionTokenEnv key absent means no token; key present but naming an unset or empty variable fails pre-flight (open for the owner to confirm)
- [Phase 11]: 11-02: transport values matched exactly (graph, ses); anything else, including SES in capitals, stops pre-flight with a value-free message
- [Phase 11]: 11-03: both SES account files ship sessionTokenEnv commented out (a present key with an empty variable fails pre-flight); alternative: empty token variable counts as no token (one line in SerialMail.sesMailer)
- [Phase 11]: 11-03: .env.sample SES lines are empty, six commented example lines, hint only for the secret and the session token (D-13 reading, owner may correct)
- [Phase 12]: 12-01: SES in spec 10.5 uses #### subheadings; the full error table lives in the spec only and architecture.md links to it; deviations from the AWS docs are a one-line list in 10.5 plus evidence in architecture.md
- [Phase 12]: 12-02: The SES guide works on the shipped account-ses.properties (not a Graph account.properties with transport changed); --rate 60 equals the sandbox rate of 1 message per second
- [Phase 12]: README: ## Amazon SES sits after Quick start; SesQuickStart is a full class compiled with javac --release 17; morimail-html block also at 0.3.0

### Pending Todos

None yet.

### Blockers/Concerns

- [Phase 12]: UAT 3/3 passed on 2026-12-04 (owner followed docs/ses-setup.md live from an empty AWS account). Re-review IN-01 (planning IDs in public comments) fixed repo-wide in quick task 261204-abq. Still unconfirmed live for SES: 40,000,000-byte boundary, AccessDeniedException, throttling and Retry-After, temporary credentials, production access.
- [Phase 11]: Review findings triaged on 2026-12-02 in quick task 261202-awq (11-REVIEW-DISPOSITION.md): IN-01 to IN-03 fixed; WR-01 (a `${NAME}` in a key of the other transport still fails pre-flight) and WR-02 (a timeout after SES received the request is retried, so a mail can go out twice) accepted as documented. Security audit done (11-SECURITY.md: verified, 0 open threats).
- [Phase 10]: Owner's `LiveSesTest` run on 2026-12-01 (the hard-stop report, now delivered; details in 10-UAT.md): plain, umlaut, PDF and inline sends accepted; wrong secret -> 403 `InvalidSignatureException` -> auth-required; unverified sender -> 400 `MessageRejected` -> permanent; request id arrives in `x-amzn-RequestId`; a 29,980,000-byte attachment was accepted in about 1 s. Still unconfirmed live: `SignatureDoesNotMatch`, throttling, the 40,000,000-byte boundary, `AccessDeniedException`. Applied in Phase 11 (recorded in 11-LIVE-FINDINGS.md; SES-07 aligned with decision A3); the unconfirmed rows feed Phase 12's live-status column.
- [Phase 3]: Live test done: PS256 accepted, 403/404 rows confirmed, size limits are binary MiB. Still unverified live: `from` display name, shared mailbox as sender, out-of-scope RBAC, `MailboxNotEnabledForRESTAPI`, mailbox 401 (WireMock-covered only).
- [Checkpoint]: Owner confirmed `LICENSE` holder, `SECURITY.md` contact, `Co-Authored-By` trailer and the 20/min rate (Phase 3 UAT). The `saveToSentItems` default in the sample is still unconfirmed.
- [Phase 02]: The journal has no exclusive lock, so two concurrent runs on one campaign can double-send (review IN-06, left out under Rule 0); `attachments/` skips only dot-files, so `Thumbs.db`/`desktop.ini` are still attached. Phase 6 applied the same rule to `inline/` (dot-files skipped); `Thumbs.db` in `inline/` fails pre-flight as a non-image file.

### Quick Tasks Completed

| # | Description | Date | Commit | Directory |
|---|-------------|------|--------|-----------|
| 261124-hfx | Development .env for the samples and the live test (MORIMAIL_DEV_*) | 2026-11-24 | 24e8847 | [261124-hfx-development-env-for-the-samples-and-the-](./quick/261124-hfx-development-env-for-the-samples-and-the-/) |
| 2 | Hints in .env.sample on where to find or create each MORIMAIL_DEV_* value | 2026-11-24 | a87f771 | — |
| 3 | Build the morimail test-jar even with -Dmaven.test.skip=true, so a fresh clone builds | 2026-11-24 | 940d6d0 | — |
| 261124-my2 | Two dev account files (certificate, secret) instead of a toggle, plus a hint when secretEnv holds a value | 2026-11-24 | b49dc7a | [261124-my2-dev-account-files-without-toggles-plus-a](./quick/261124-my2-dev-account-files-without-toggles-plus-a/) |
| 261201-etc | Give the serial-mail CLI a real --help option (found in phase 11 UAT) | 2026-12-01 | e4159a7 | [261201-etc-give-the-serial-mail-cli-a-real-help-opt](./quick/261201-etc-give-the-serial-mail-cli-a-real-help-opt/) |
| 6 | Mark UnrecognizedClientException live-confirmed in 11-LIVE-FINDINGS.md (phase 11 UAT run, example key) | 2026-12-02 | e59f1dd | — |
| 7 | Reword the signature-name comment in the SesTransport error table | 2026-12-02 | 3a266c4 | — |
| 261202-awq | v0.3.0 audit cleanup: dry-run note, sourced throttling line, Phase 11 review triage | 2026-12-02 | 19d7080 | [261202-awq-v0-3-0-audit-cleanup](./quick/261202-awq-v0-3-0-audit-cleanup/) |
| 9 | docs(ses): record what the 2026-12-04 live run of the SES setup guide confirmed | 2026-12-04 | 9ef96f8 | — |
| 261204-abq | Replace internal planning IDs in Java comments and docs with plain wording | 2026-12-04 | 2b50b6f | [261204-abq-replace-internal-planning-ids-in-java-co](./quick/261204-abq-replace-internal-planning-ids-in-java-co/) |
| 261204-c3k | Dry-run help names what a dry run skips; SES-09 names TransportRegistryTest; baseUrl in the SES guide | 2026-12-04 | e84567b | [261204-c3k-dry-run-checks-ses-options-reword-ses-09](./quick/261204-c3k-dry-run-checks-ses-options-reword-ses-09/) |

### Roadmap Evolution

- Phase 7 added: HTML Image Helper Module (morimail-html, spec §10.4), owner request 2026-11-22; former Phase 7 Docs and Release Readiness renumbered to 8
- Phase 9 added: v0.2.0 tech debt cleanup (gaps from the v0.2.0 milestone audit)
- v0.3.0 roadmap created 2026-11-30: Phase 10 SES Transport, Phase 11 Live Findings and SES in the Serial-Mail Sample, Phase 12 SES Docs; hard stop after Phase 10

## Deferred Items

Items acknowledged and deferred at milestone close, most recent first:

| Category | Item | Status | Deferred At | Milestone |
|----------|------|--------|-------------|-----------|
| verification_gaps | Phases 5-9 VERIFICATION.md stale (covered files changed after verification) | passed, stale | 2026-11-24 | v0.2.0 |
| verification_gaps | Phases 1-4 VERIFICATION.md stale (covered files changed after verification) | passed, stale | 2026-11-22 | v0.1.0 |

## Session Continuity

Last session: 2026-12-04
Stopped at: Phase 12 complete — all phases complete
Resume file: None

## Operator Next Steps

- Close v0.3.0 with `/gsd-complete-milestone` (the milestone audit from 2026-12-02 predates the Phase 12 UAT; re-run `/gsd-audit-milestone` first if a fresh audit is wanted).
