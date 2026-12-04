---
status: testing
phase: 13-gmail-transport-and-google-tokens
source: [13-VERIFICATION.md]
started: 2026-12-04T20:57:41Z
updated: 2026-12-04T20:57:41Z
---

## Current Test

number: 1
name: Push the commits after 3fac91c and confirm Temurin 17 CI is green
expected: |
  All three CI steps green (verify, scoped release build, offline build) on the pushed HEAD.
awaiting: user response

## Tests

### 1. Push the commits after 3fac91c and confirm Temurin 17 CI is green
expected: All three steps green. Run 47416551716 covered only 3fac91c (13-01 and 13-02 code); the gmail transport, its validate and error mapping, LiveGmailTest (compile only) and the tokenEndpoint fix have no Temurin 17 run yet.
result: [pending]

### 2. Owner runs LiveGmailTest for both auth modes
expected: One `live gmail <mode> <case>: <outcome>` line per case for service-account and refresh-token mode (plain, umlaut, attachment, inline, optional bcc, alias-from, foreign-from, size ladder, blocked type) and the error rows (wrong secret, wrong key, revoked token, missing delegation, foreign mailbox) each refused. Inline image shows inside the received mail; Bcc mailbox receives it and the To copy shows no Bcc header; Message-ID presence and who set it noted. Confirms or corrects: 400 failedPrecondition as sender-rejected, mixed > related > alternative nesting, Bcc as header, From as given, 36,700,160-byte limit vs 30 s timeout, Retry-After.
result: [pending]

## Summary

total: 2
passed: 0
issues: 0
pending: 2
skipped: 0
blocked: 0

## Gaps
