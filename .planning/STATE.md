---
gsd_state_version: "1.0"
milestone: v0.3.0
milestone_name: Amazon SES Support
current_phase: 10
current_phase_name: SES Transport
status: planning
stopped_at: Phase 10 context gathered
last_updated: "2026-11-30T15:03:28.775Z"
last_activity: 2026-11-30
last_activity_desc: v0.3.0 roadmap created (Phases 10-12, 18/18 requirements mapped)
state_head: fdccc0da20363464b1f958d668f7b2920c8dcd9c
progress:
  total_phases: 3
  completed_phases: 0
  total_plans: 0
  completed_plans: 0
  percent: 0
---

# Project State

## Project Reference

See: .planning/PROJECT.md (updated 2026-11-30 at v0.3.0 milestone start)

**Core value:** A consumer can send one templated mail with attachments through Microsoft Graph as an Entra app, using only the JDK and Jackson, and get back a clear error category (transient / permanent / auth-required) that tells them what to do next.
**Current focus:** Phase 10: SES Transport

## Current Position

Phase: 10 of 12 (SES Transport); v0.3.0 covers Phases 10-12
Plan: Not started
Status: Ready to plan
Last activity: 2026-11-30 — v0.3.0 roadmap created (Phases 10-12, 18/18 requirements mapped)

Progress: [░░░░░░░░░░] 0%

## Performance Metrics

**Velocity:**
- Total plans completed: 36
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

### Pending Todos

None yet.

### Blockers/Concerns

- [Checkpoint]: Hard stop after Phase 10. Phases 11 and 12 wait for the owner's `LiveSesTest` report (REQUIREMENTS.md default 8).
- [Phase 10]: The SES error table, the 40,000,000-byte boundary, non-ASCII display names, the inline content-ID form and the request-id and error-type header names are research hypotheses until the owner's live run.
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

Last session: 2026-11-30T15:03:28.740Z
Stopped at: Phase 10 context gathered
Resume file: .planning/phases/10-ses-transport/10-CONTEXT.md

## Operator Next Steps

- Approve the v0.3.0 roadmap, then discuss Phase 10 with `/gsd-discuss-phase 10`
