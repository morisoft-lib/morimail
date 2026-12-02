---
phase: 10
review: 10-REVIEW.md
titles: json
findings:
  - id: WR-01
    severity: warning
    disposition: fixed
    title: "baseUrl path whitelist still lets `.`/`..` segments and `//` through, so the signed path can differ from the path SES evaluates"
  - id: IN-01
    severity: info
    disposition: fixed
    title: "The new ImportRulesTest Javadoc names only the string-literal hazard; the pattern also misfires on line comments that contain `/*`"
  - id: WR-03
    severity: warning
    disposition: fixed
    title: "The path rule refuses `%` only; other characters the server would encode on the second pass are still accepted"
  - id: IN-02
    severity: info
    disposition: fixed
    title: "`ImportRulesTest` comment stripping also removes code after `//` inside string literals"
  - id: IN-03
    severity: info
    disposition: fixed
    title: "The new port tests cover only the refused side; the accepted edge (65535) and an empty port are unpinned"
  - id: WR-02
    severity: warning
    disposition: fixed
    title: "A percent-encoded `baseUrl` path prefix is rewritten on port 443 and signed single-encoded"
open: 0
total: 6
recorded: 2026-12-02T07:13:08.339Z
---

# Phase 10: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| WR-01 | warning | fixed | 10-REVIEW-FIX.md |
| IN-01 | info | fixed | 10-REVIEW-FIX.md |
| WR-03 | warning | fixed | 10-REVIEW-FIX.md (not in the current review) |
| IN-02 | info | fixed | 10-REVIEW-FIX.md (not in the current review) |
| IN-03 | info | fixed | 10-REVIEW-FIX.md (not in the current review) |
| WR-02 | warning | fixed | 10-REVIEW-FIX.md (not in the current review) |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
