---
phase: 13
review: 13-REVIEW.md
titles: json
findings:
  - id: IN-02
    severity: info
    disposition: fixed
    title: "`expires_in` range guard is bypassed by integers larger than `long`"
  - id: IN-01
    severity: info
    disposition: skipped
    title: "Token endpoint status mapping sends every non-2xx, non-429/5xx answer, and every unusable 2xx, to auth-required"
  - id: IN-05
    severity: info
    disposition: fixed
    title: "The comment on port 0 overstates the failure"
  - id: WR-01
    severity: warning
    disposition: fixed
    title: "`GoogleCredentials.tokenEndpoint` validates less than the sibling `baseUrl` check; a bad port escapes as an unchecked exception at send time"
  - id: IN-03
    severity: info
    disposition: open
    title: "`validate` puts the raw attachment file name and the I/O cause into `InvalidMailException`, unlike the MIME writer"
  - id: IN-04
    severity: info
    disposition: open
    title: "Necessity (phantom requirement): the 998-character subject limit guards a state the writer cannot produce"
open: 2
total: 6
recorded: 2026-12-05T03:22:51.845Z
---

# Phase 13: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| IN-02 | info | fixed | 13-REVIEW-FIX.md |
| IN-01 | info | skipped | 13-REVIEW-FIX.md |
| IN-05 | info | fixed | 13-REVIEW-FIX.md |
| WR-01 | warning | fixed | fixed in 8c2f2c8 (see 13-REVIEW-FIX.md) (not in the current review) |
| IN-03 | info | open | - (not in the current review) |
| IN-04 | info | open | - (not in the current review) |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
