---
phase: 10
review: 10-REVIEW.md
titles: json
findings:
  - id: WR-01
    severity: warning
    disposition: fixed
    title: "`baseUrl` with an out-of-range port builds an account, then `send` throws a raw `IllegalArgumentException`"
  - id: WR-02
    severity: warning
    disposition: fixed
    title: "A percent-encoded `baseUrl` path prefix is rewritten on port 443 and signed single-encoded"
  - id: IN-01
    severity: info
    disposition: open
    title: "`unverifiedSenderProbe` counts any failure as a pass"
  - id: IN-02
    severity: info
    disposition: open
    title: "`ImportRulesTest` comment stripping also removes code after `//` inside string literals"
open: 2
total: 4
recorded: 2026-12-02T06:24:00.885Z
---

# Phase 10: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| WR-01 | warning | fixed | 10-REVIEW-FIX.md |
| WR-02 | warning | fixed | 10-REVIEW-FIX.md |
| IN-01 | info | open | - |
| IN-02 | info | open | - |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
