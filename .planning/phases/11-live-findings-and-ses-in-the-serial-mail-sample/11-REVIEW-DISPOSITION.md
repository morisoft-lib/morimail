---
phase: 11
review: 11-REVIEW.md
titles: json
findings:
  - id: WR-01
    severity: warning
    disposition: open
    title: "Unresolved `${NAME}` in a key of the \"other\" transport still fails pre-flight"
  - id: WR-02
    severity: warning
    disposition: open
    title: "A timeout or I/O error after SES received the request is retried, so a mail can go out twice"
  - id: IN-01
    severity: info
    disposition: open
    title: "Source comments cite planning IDs that a public reader cannot resolve"
  - id: IN-02
    severity: info
    disposition: open
    title: "`runLimited` in `SesEndToEndTest` does not limit anything"
  - id: IN-03
    severity: info
    disposition: open
    title: "The hint for a secret pasted into `secretAccessKeyEnv` is missed when the secret looks like a variable name"
open: 5
total: 5
recorded: 2026-12-01T08:25:21.701Z
---

# Phase 11: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| WR-01 | warning | open | - |
| WR-02 | warning | open | - |
| IN-01 | info | open | - |
| IN-02 | info | open | - |
| IN-03 | info | open | - |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
