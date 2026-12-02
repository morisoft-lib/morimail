---
phase: quick-261202-awq
plan: 01
subsystem: ses
tags: [ses, error-mapping, docs, review-ledger]
requires: []
provides:
  - SES auth-required set without SignatureDoesNotMatch (25 named error types)
  - dry-run and throttling sentences in the SES guide
  - Phase 11 review ledger with no open finding
affects: [docs/ses-setup.md, docs/spec.md, docs/architecture.md]
actuals:
  tokens: 6000
  tasks: 3
  commits: 3
  # measured: git rev-list --count 4759eea..HEAD
plan_head_before: 4759eeaaaf12d0b48c59779a9e0c2d2fc80f670e
plan_head_after: 19d7080484d30080224e289e4fc4281390162167
tech-stack:
  added: []
  patterns: []
key-files:
  modified:
    - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
    - morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java
    - docs/spec.md
    - docs/architecture.md
    - docs/ses-setup.md
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
    - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW-DISPOSITION.md
    - .planning/STATE.md
key-decisions:
  - "SignatureDoesNotMatch dropped from AUTH_TYPES: AWS gives HTTP 403, the 401/403 status rule gives the same category and message"
  - "IncompleteSignatureException kept by name: the DynamoDB error page lists it under HTTP 400, which the status rule would make permanent"
  - "WR-01 and WR-02 recorded as skipped with a Source cell starting accepted:, so the GSD disposition gate keeps them"
requirements-completed: [D-01, D-02, D-03, D-04, D-05, D-06, D-07]
status: complete
---

# Phase quick-261202-awq Plan 01: v0.3.0 audit cleanup Summary

The SES error table now lists 25 named types, with SignatureDoesNotMatch covered by the 403 status rule. The SES guide says what a dry run skips and sources the throttling claim. All five Phase 11 review findings are triaged.

## Commits

| Task | Commit | Content |
|------|--------|---------|
| 1 | ecd6ede | `refactor(ses): drop SignatureDoesNotMatch from the auth-required names` (SesTransport, SesErrorMappingTest, spec 10.5, architecture A1, guide) |
| 2 | 4a240e6 | `docs(ses): say what a dry run skips, source the throttling sentence, comment the help fields` |
| 3 | 19d7080 | `docs(11): triage the five open review findings` (ledger only) |

All three commits are authored and committed as Stephan Wald <stephan@morisoft.de>. Nothing was pushed.

## IN-01 decision

- `SignatureDoesNotMatch` dropped. The IAM SigV4 troubleshooting page gives HTTP 403, so the 401/403 status rule in `SesTransport.failure()` gives AuthRequiredException with the same message. `SesErrorMappingTest.unknownTypeFallsBackToStatus` now sends a typed 403 SignatureDoesNotMatch answer and asserts that. This is a no-behaviour-change assertion; its planning-time red came from removing the 403 branch of the status rule (mutation, seen by the planner). I did not re-run that mutation.
- `IncompleteSignatureException` kept. The DynamoDB error page lists it under HTTP 400, which would map to permanent.

## Task 2 sentences (final text)

Step 9(b) of docs/ses-setup.md now says: "It does not check the SES rules either: whether `region` and `accessKeyId` are well-formed and whether each mail keeps the SES limits, such as the message size and the blocked attachment types, is checked only by a real run, before its first mail; a problem there stops the run with exit 2, and nothing is sent."

Step 7 now says: "morimail reports it as transient. SES does not send that mail and does not try it again on its own: the AWS page on sending-quota errors says SES "drops the message and doesn't attempt to redeliver it" (https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html, read 2026-12-02)." The next paragraph starts "The same page advises waiting up to 10 minutes before a retry."

## Verification

`./mvnw -B -ntp -o verify` ended with BUILD SUCCESS. Test counts per module: morimail 542, morimail-html 71, morimail-sample-serial 209, all with 0 failures, 0 errors, 0 skipped. The three task gates printed "in-01: ok", "docs+help: ok" and "ledger: ok". Gates 1 and 2 each ran a full offline verify. Live tests were not run, and no mail was sent.

## Deviations from Plan

The plan's Task 3 commits STATE.md together with the ledger. On the orchestrator's instruction, only the ledger was committed. STATE.md carries the refreshed Phase 11 bullet and is left uncommitted for the orchestrator.

## Known Stubs

None.

## Threat Flags

None.

## Self-Check: PASSED

The three commits are on main (ecd6ede, 4a240e6, 19d7080), and this SUMMARY exists.
