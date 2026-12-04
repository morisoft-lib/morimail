---
phase: 12
review: 12-REVIEW.md
titles: json
findings:
  - id: IN-01
    severity: info
    disposition: fixed
    title: "Planning IDs left in public source comments"
  - id: IN-02
    severity: info
    disposition: fixed
    title: "Spec section 4 sentence lost a comma"
  - id: WR-01
    severity: warning
    disposition: fixed
    title: "Spec section 8 and architecture do not cover the SES account file"
  - id: WR-03
    severity: warning
    disposition: fixed
    title: "Error-type source order is not a plain fall-through"
  - id: IN-03
    severity: info
    disposition: fixed
    title: "Public architecture page cites internal planning IDs"
  - id: IN-04
    severity: info
    disposition: fixed
    title: "`AccountFile` javadoc contradicts the setup guide"
  - id: WR-02
    severity: warning
    disposition: skipped
    title: "README coordinates point at 0.3.0, which does not exist yet"
open: 0
total: 7
recorded: 2026-12-04T07:20:58.341Z
---

# Phase 12: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| IN-01 | info | fixed | 2026-12-04 review: planning IDs in Java comments. Fixed repo-wide in quick task 261204-abq: 1f588b6 (core and docs/architecture.md), 7e3cfdd (morimail-html and CI), 4f523fd (sample); spec references and the page-defined A1 to A8 labels of docs/architecture.md stay. (The id IN-01 earlier named a fixed docs finding, 6b2385c.) |
| IN-02 | info | fixed | 12-REVIEW-FIX.md (not in the current review) |
| WR-01 | warning | fixed | 12-REVIEW-FIX.md (not in the current review) |
| WR-03 | warning | fixed | 12-REVIEW-FIX.md (not in the current review) |
| IN-03 | info | fixed | 12-REVIEW-FIX.md (not in the current review) |
| IN-04 | info | fixed | 12-REVIEW-FIX.md (not in the current review) |
| WR-02 | warning | skipped | 12-REVIEW-FIX.md (not in the current review) |
| ID | Severity | Disposition | Reference |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
