---
phase: 11
review: 11-REVIEW.md
titles: json
findings:
  - id: IN-01
    severity: info
    disposition: open
    title: "Speculative SES error names are kept \"as a precaution\""
  - id: IN-02
    severity: info
    disposition: open
    title: "The signature-name comment counts are hard to follow"
  - id: IN-03
    severity: info
    disposition: open
    title: "The `help` fields are written by picocli and never read"
  - id: WR-01
    severity: warning
    disposition: open
    title: "Unresolved `${NAME}` in a key of the \"other\" transport still fails pre-flight"
  - id: WR-02
    severity: warning
    disposition: open
    title: "A timeout or I/O error after SES received the request is retried, so a mail can go out twice"
open: 5
total: 5
recorded: 2026-12-02T07:19:01.455Z
---

# Phase 11: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| IN-01 | info | open | - |
| IN-02 | info | open | - |
| IN-03 | info | open | - |
| WR-01 | warning | open | - (not in the current review) |
| WR-02 | warning | open | - (not in the current review) |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
