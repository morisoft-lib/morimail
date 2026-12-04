---
phase: 12
review: 12-REVIEW.md
titles: json
findings:
  - id: WR-01
    severity: warning
    disposition: deferred
    title: "\"Nothing changes for a caller\" for the dropped `SignatureDoesNotMatch` holds only for HTTP 401/403"
  - id: IN-01
    severity: info
    disposition: deferred
    title: "Parent POM comment says WireMock is for \"library tests\", but three modules declare it"
  - id: IN-02
    severity: info
    disposition: fixed
    title: "Spec section 4 sentence lost a comma"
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
recorded: 2026-12-04T10:02:37.918Z
---

# Phase 12: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| WR-01 | warning | deferred | deferred to v0.4.0 (2026-12-04): same substance as phase 11 IN-02; code follows the sourced IAM page (HTTP 403), a 400 answer is unobserved; decide then between restoring SignatureDoesNotMatch in AUTH_TYPES or narrowing the wording with a 400 test row; todo 2026-12-04-review-info-followups.md |
| IN-01 | info | deferred | deferred to v0.4.0 (2026-12-04): same as phase 11 IN-01, comment-only wording in pom.xml; todo 2026-12-04-review-info-followups.md |
| IN-02 | info | fixed | 12-REVIEW-FIX.md (not in the current review) |
| WR-03 | warning | fixed | 12-REVIEW-FIX.md (not in the current review) |
| IN-03 | info | fixed | 12-REVIEW-FIX.md (not in the current review) |
| IN-04 | info | fixed | 12-REVIEW-FIX.md (not in the current review) |
| WR-02 | warning | skipped | 12-REVIEW-FIX.md (not in the current review) |
| ID | Severity | Disposition | Reference |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
