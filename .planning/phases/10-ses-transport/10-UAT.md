---
status: testing
phase: 10-ses-transport
source: [10-VERIFICATION.md]
started: 2026-11-30T00:00:00Z
updated: 2026-11-30T00:00:00Z
---

## Current Test

number: 1
name: Run LiveSesTest with -Plive (owner only) against a sandbox SES account: plain send, umlaut subject and display name, PDF attachment, inline image
expected: |
  SES accepts the SigV4 signature (HTTP 200, MessageId) for each case; the signature has only been proven against AWS's published vectors and WireMock, never against real SES
awaiting: user response

## Tests

### 1. Run LiveSesTest with -Plive (owner only) against a sandbox SES account: plain send, umlaut subject and display name, PDF attachment, inline image
expected: SES accepts the SigV4 signature (HTTP 200, MessageId) for each case; the signature has only been proven against AWS's published vectors and WireMock, never against real SES
result: [pending]

### 2. Open the live umlaut mail and the inline-image mail in real mail clients
expected: The multi-word RFC 2047 sender name (joined by single spaces) and the UTF-8 subject display correctly; the inline image shows in the HTML body through its bare cid
result: [pending]

### 3. Read the error-type names from the owner's live run (wrong secret, unverified sender, size probe)
expected: Confirms or corrects A1 (InvalidSignatureException and SignatureDoesNotMatch are not on the AWS CommonErrors page, listed as hypotheses) and A2 (request id arrives in x-amzn-RequestId)
result: [pending]

### 4. Owner decision A3: an unknown 401 or 403 (no known error type) maps to AuthRequiredException
expected: Owner accepts this, or asks for permanent. SES-07 and ROADMAP criterion 4 say 'any other 4xx are permanent'; the code and docs/architecture.md deviate on purpose for 401 and 403 only (one if in SesTransport.failure)
result: [pending]

### 5. Push commits after b4086e9 and watch the Temurin 17 CI run
expected: CI green on JDK 17 (signer HexFormat, HMAC and SHA-256, WireMock tests)
result: [pending]

## Summary

total: 5
passed: 0
issues: 0
pending: 5
skipped: 0
blocked: 0

## Gaps
