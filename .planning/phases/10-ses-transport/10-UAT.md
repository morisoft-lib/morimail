---
status: complete
phase: 10-ses-transport
source: [10-VERIFICATION.md]
started: 2026-11-30T00:00:00Z
updated: 2026-12-01T06:31:21.157Z
---

## Current Test

[testing complete]

## Tests

### 1. Run LiveSesTest with -Plive (owner only) against a sandbox SES account: plain send, umlaut subject and display name, PDF attachment, inline image
expected: SES accepts the SigV4 signature (HTTP 200, MessageId) for each case; the signature has only been proven against AWS's published vectors and WireMock, never against real SES
result: pass
evidence: |
  Owner ran `./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest` on 2026-12-01: 7 tests, 0 failures.
  live ses plain: accepted
  live ses umlaut: accepted
  live ses pdf: accepted
  live ses inline: accepted
  live ses bad-signature: AuthRequiredException: SES SendEmail failed: HTTP 403, code InvalidSignatureException, request-id (present)
  live ses unverified-from: PermanentMailException: SES SendEmail failed: HTTP 400, code MessageRejected, request-id (present)
  live ses size-probe: 29980000 bytes, accepted, after 1 s

### 2. Open the live umlaut mail and the inline-image mail in real mail clients
expected: The multi-word RFC 2047 sender name (joined by single spaces) and the UTF-8 subject display correctly; the inline image shows in the HTML body through its bare cid
result: pass

### 3. Read the error-type names from the owner's live run (wrong secret, unverified sender, size probe)
expected: Confirms or corrects A1 (InvalidSignatureException and SignatureDoesNotMatch are not on the AWS CommonErrors page, listed as hypotheses) and A2 (request id arrives in x-amzn-RequestId)
result: pass
evidence: "A1 confirmed: wrong secret -> HTTP 403 InvalidSignatureException -> AuthRequiredException; SignatureDoesNotMatch not observed. A2 confirmed: request id present, read only from x-amzn-RequestId. Unverified sender -> HTTP 400 MessageRejected -> PermanentMailException. 29,980,000-byte attachment accepted in about 1 s."

### 4. Owner decision A3: an unknown 401 or 403 (no known error type) maps to AuthRequiredException
expected: Owner accepts this, or asks for permanent. SES-07 and ROADMAP criterion 4 say 'any other 4xx are permanent'; the code and docs/architecture.md deviate on purpose for 401 and 403 only (one if in SesTransport.failure)
result: pass
decision: "Owner keeps AuthRequiredException for unknown 401/403 (2026-12-01). Follow-up: align SES-07 and ROADMAP criterion 4 wording with the code."

### 5. Push commits after b4086e9 and watch the Temurin 17 CI run
expected: CI green on JDK 17 (signer HexFormat, HMAC and SHA-256, WireMock tests)
result: pass
evidence: "Pushed b4086e9..e6d995d on 2026-12-01; CI run 46590870012 success, every step green: verify, release verify, offline verify without network (529 + 71 + 179 tests, 0 failures)."

## Summary

total: 5
passed: 5
issues: 0
pending: 0
skipped: 0
blocked: 0

## Gaps
