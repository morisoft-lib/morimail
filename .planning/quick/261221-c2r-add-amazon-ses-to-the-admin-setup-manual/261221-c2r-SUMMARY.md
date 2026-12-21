---
phase: quick-261221-c2r
plan: 01
subsystem: docs
tags: [docs, amazon-ses, admin-manual]
status: complete
requires: []
provides:
  - "docs/admin-setup.md: section Amazon SES with steps A1 to A8"
affects: [README.md, docs/ses-setup.md]
key-files:
  modified:
    - docs/admin-setup.md
    - docs/ses-setup.md
    - README.md
decisions: []
metrics:
  completed: 2026-12-21
actuals:
  tokens: 3500     # chars/4 over the changed lines of the three files (14179 chars)
  tasks: 2
  commits: 2
plan_head_before: 241b37467e0fb7e3aff1c9176678183fb07b44f9
plan_head_after: 668af11de175b1dce2bd7efb73af9cdd233f70ea
---

# Phase quick-261221-c2r Plan 01: Amazon SES in the admin manual Summary

Amazon SES path in docs/admin-setup.md (Region, domain, production access, policy, user, access key, hand-over table, error table), with title, intro, status, path table, First test, Not confirmed yet and Sources updated, and links from README and docs/ses-setup.md.

## Tasks

| Task | Commit | What |
|------|--------|------|
| 1 | e66b2aa | Section `## Amazon SES` (A1 to A8) between Microsoft 365 and First test; one line in docs/ses-setup.md; README `ses` row links to the section |
| 2 | 668af11 | Title, intro, status list, path table, First test, Not confirmed yet, 12 AWS sources; README line 5, Amazon SES section and sample section |

## Checks

`verify-ses path` after Task 1 and `verify-ses all` after Task 2: links, public, keys, hints, ses and build all ok (build green on the first, parallel try).

## Not confirmed yet (Amazon SES items left in the manual)

- The live run of 2026-12-04 followed docs/ses-setup.md, not the wording of the manual; link to "Not yet verified live".
- A2: the 72 hours for the DNS records (from a reading of 2026-12-02; the pages of 2026-12-21 name no time).
- A4, A5, A6: the way to the account ID, the label **Attach policies directly** and the steps to withdraw a key come from AWS pages only.
- "What this grants": the condition key `ses:FromAddress`, not tried with morimail.
- Last item: the manual was written from the official pages and, for Amazon SES, from docs/ses-setup.md; no person walked through the portals with it.

## Deviations from Plan

None - plan executed exactly as written.

## Known Stubs

None.

## Threat Flags

None.

## Self-Check: PASSED

Files changed outside .planning: README.md, docs/admin-setup.md, docs/ses-setup.md. Commits e66b2aa and 668af11 exist on main, authored and committed by Stephan Wald. Nothing pushed.
