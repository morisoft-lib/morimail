---
phase: 11
review: 11-REVIEW.md
titles: json
findings:
  - id: IN-01
    severity: info
    disposition: fixed
    title: "Speculative SES error names are kept \"as a precaution\""
  - id: IN-02
    severity: info
    disposition: fixed
    title: "The signature-name comment counts are hard to follow"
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
recorded: 2026-12-02T07:19:01.455Z
---

# Phase 11: Code Review Disposition

| Finding | Severity | Disposition | Source |
|---------|----------|-------------|--------|
| IN-01 | info | fixed | fixed in ecd6ede: SignatureDoesNotMatch dropped from the auth-required set (the IAM SigV4 troubleshooting page gives it HTTP 403, so the 401/403 status rule keeps the category and the message); IncompleteSignatureException kept by name (the DynamoDB error page lists it under HTTP 400, which the status rule would make permanent); 11-LIVE-FINDINGS.md keeps its 26 rows as the record of 2026-12-01 |
| IN-02 | info | fixed | fixed in ecd6ede: the SesTransport comment names the two signature names that are not on the AWS pages, once |
| IN-03 | info | fixed | fixed in 4a240e6: the SerialMail help field sits below the constants, and both help fields carry a comment that picocli sets them and nothing reads them |
| WR-01 | warning | skipped | accepted: documented limitation; the AccountFile Javadoc states it, and docs/ses-setup.md step 8 says to start from account-ses.properties (not in the current review) |
| WR-02 | warning | skipped | accepted: documented at-least-once trade-off in docs/ses-setup.md step 7 and spec 10.5; the transport sends once and never retries (not in the current review) |

Dispositions: `open` (recorded, not yet triaged), `fixed`, `skipped`, `deferred`.
Set `deferred` by hand and put the reason in the Source cell; both are preserved. A `|` in the reason is kept as prose and escaped on the next run.
Re-running the gate keeps every row it can. A row the current review no longer reports is kept and its Source cell flagged, so a finding does not leave this record silently. ONE exception: when a finding id is REUSED by a different finding, the earlier decision cannot keep a row — the id is taken — and it is dropped. A RECORDED decision (anything but `open`) is named on the console when that happens; a row still at `open` is replaced silently, because `open` records no decision to lose.
