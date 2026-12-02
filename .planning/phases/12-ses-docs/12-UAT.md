---
status: testing
phase: 12-ses-docs
source: [12-VERIFICATION.md]
started: 2026-12-02T05:59:26Z
updated: 2026-12-02T05:59:26Z
---

## Current Test

number: 1
name: Follow docs/ses-setup.md from an empty AWS account, steps 1 to 9
expected: |
  Each console path exists (labels may differ a little). The identity reaches Verified with DKIM Successful. The policy with only ses:SendEmail on the domain identity ARN lets newsletter@<your domain> send. Step 9(c) ends with 'accepted 1, skipped 0, failed 0' and the mail arrives. Step 9(d) sends the rest. Step 9(e), the identical command, prints 'accepted 0, skipped <rows>, failed 0' and sends nothing.
awaiting: user response

## Tests

### 1. Follow docs/ses-setup.md from an empty AWS account, steps 1 to 9
expected: Each console path exists (labels may differ a little). The identity reaches Verified with DKIM Successful. The policy with only ses:SendEmail on the domain identity ARN lets newsletter@<your domain> send. Step 9(c) ends with 'accepted 1, skipped 0, failed 0' and the mail arrives. Step 9(d) sends the rest. Step 9(e), the identical command, prints 'accepted 0, skipped <rows>, failed 0' and sends nothing.
result: [pending]

### 2. Set a default configuration set on the identity (guide step 6), then repeat step 9(c)
expected: The send still succeeds with the step 4 policy. If it fails with AccessDeniedException, the guide's advice to add the configuration-set ARN to the policy is right, and the 'not verified' note can be dropped.
result: [pending]

### 3. Read docs/ses-setup.md, spec 10.5 and the README SES section once as an operator
expected: The wording is clear and the order is easy to follow.
result: [pending]

## Summary

total: 3
passed: 0
issues: 0
pending: 3
skipped: 0
blocked: 0

## Gaps
