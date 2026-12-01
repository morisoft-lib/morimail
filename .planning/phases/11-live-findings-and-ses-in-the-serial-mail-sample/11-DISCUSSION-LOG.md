# Phase 11: Live Findings and SES in the Serial-Mail Sample - Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in CONTEXT.md — this log preserves the alternatives considered.

**Date:** 2026-12-01
**Phase:** 11-live-findings-and-ses-in-the-serial-mail-sample
**Areas discussed:** Live probes, Mixed keys

---

## Live probes

| Option | Description | Selected |
|--------|-------------|----------|
| No new probes | Unconfirmed rows stay "WireMock-only" in Phase 12's live-status column | ✓ |
| Add the 40 MB boundary probe | Optional env var enables a send just under 40,000,000 bytes | |
| Add boundary + AccessDenied probes | Both; AccessDenied needs a second IAM user without ses:SendEmail | |

**User's choice:** No new probes

---

## Mixed keys

| Option | Description | Selected |
|--------|-------------|----------|
| Ignore them | As today; a typo still fails as a missing required key | ✓ |
| Reject them in pre-flight | Exit 2 naming the foreign key; adds per-transport key lists | |

**User's choice:** Ignore them

---

## Claude's Discretion

Settled by Claude and shown to the owner before the questions: no mapping or limit change from the live run; record findings in a phase file; align SES-07 wording with A3; missing `transport` means `graph`, unknown value is exit 2; SES required keys; separate example and dev SES account files; `.env.sample` SES section; `SesEndToEndTest` modelled on `GraphEndToEndTest`; `--rate` default unchanged; journal unchanged.

## Deferred Ideas

- Live probes for the 40 MB boundary and AccessDenied.
- Rejecting the other transport's keys.
