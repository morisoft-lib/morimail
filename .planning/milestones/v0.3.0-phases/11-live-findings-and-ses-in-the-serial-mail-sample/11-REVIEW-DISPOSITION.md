---
phase: 11
review: 11-REVIEW.md
titles: json
findings:
  - id: IN-01
    severity: info
    disposition: deferred
    title: "Parent POM comment lists the wrong users of WireMock"
  - id: IN-02
    severity: info
    disposition: deferred
    title: "Dropping `SignatureDoesNotMatch` changes behavior for non-401/403 statuses, and the docs say it does not"
  - id: IN-03
    severity: info
    disposition: fixed
    title: "The `help` fields are written by picocli and never read"
  - id: WR-01
    severity: warning
    disposition: skipped
    title: "Unresolved `${NAME}` in a key of the \"other\" transport still fails pre-flight"
  - id: WR-02
    severity: warning
    disposition: skipped
    title: "A timeout or I/O error after SES received the request is retried, so a mail can go out twice"
open: 0
total: 5
recorded: 2026-12-04T09:59:46.685Z
---

# Phase 11: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| IN-01 | info | deferred | deferred to v0.4.0 (2026-12-04): comment-only wording in pom.xml; found during the v0.3.0 close re-verification, after 0.3.0 shipped; fixing it now would re-stale the phase 10/11 verification; todo 2026-12-04-review-info-followups.md |
| IN-02 | info | deferred | deferred to v0.4.0 (2026-12-04): docs precision only, behaviour for 401/403 is unchanged and tested; decide then between a 400 test row with narrowed wording or keeping the name in the set; todo 2026-12-04-review-info-followups.md |
| IN-03 | info | fixed | fixed in 4a240e6: the SerialMail help field sits below the constants, and both help fields carry a comment that picocli sets them and nothing reads them (not in the current review) |
| WR-01 | warning | skipped | accepted: documented limitation; the AccountFile Javadoc states it, and docs/ses-setup.md step 8 says to start from account-ses.properties (not in the current review) |
| WR-02 | warning | skipped | accepted: documented at-least-once trade-off in docs/ses-setup.md step 7 and spec 10.5; the transport sends once and never retries (not in the current review) |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
