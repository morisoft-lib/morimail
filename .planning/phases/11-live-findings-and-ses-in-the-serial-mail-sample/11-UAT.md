---
status: complete
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
source: [11-01-SUMMARY.md, 11-02-SUMMARY.md, 11-03-SUMMARY.md]
started: 2026-12-01T08:31:17Z
updated: 2026-12-01T10:39:42.791Z
---

## Current Test

[testing complete]

## Tests

### 1. SES live findings recorded and SES-07 aligned with decision A3
expected: 11-LIVE-FINDINGS.md lists every SES error type, fallback, header, limit and send case with a status (live-confirmed or WireMock-only); only InvalidSignatureException and MessageRejected are live-confirmed among error types; no mapping or limit changed. SES-07 in REQUIREMENTS.md says a 401 or 403 with no known error type is auth-required (decision A3).
result: pass

### 2. Serial mail through an SES account file, rerun sends nothing
expected: With transport=ses in account.properties, the example campaign goes out as five SigV4-signed SendEmail requests (one per recipient, inline logo with ContentId, attachments). A rerun prints "skipped (journal)" five times and sends nothing. The secret and session token never appear in output or journal.
result: pass

### 3. SES pre-flight stops bad account files without leaking values
expected: An unset secret variable, a malformed region, an unknown transport value or a .bat attachment stops the run before any request with exit 2 and one problem line naming the key or variable, never its value.
result: pass

### 4. Shipped example SES account file works as shipped; retry and auth stop
expected: example-campaign/account-ses.properties sends the example campaign unchanged with only MAIL_SES_SECRET_ACCESS_KEY set. A 503 with Retry-After 7 is retried after 7 s and then accepted. A 403 InvalidSignatureException stops the run with exit 3 and the remaining recipients get no request.
result: pass

### 5. SES dev account file and .env.sample entries
expected: dev-account-ses.properties reads the MORIMAIL_DEV_SES_* variables; .env.sample has an SES section with all eight variables as empty active lines, example values only, and a hint per variable. A dry run with the variables unset names every missing one and exits 2.
result: pass

### 6. --account help names the SES transport
expected: "send --help" says that with transport=ses it sends through Amazon SES, and without a transport key through Microsoft Graph.
result: pass

## Summary

total: 6
passed: 6
issues: 0
pending: 0
skipped: 0
blocked: 0

## Gaps

[none yet]
