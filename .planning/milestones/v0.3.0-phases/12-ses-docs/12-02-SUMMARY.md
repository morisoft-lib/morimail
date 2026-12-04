---
phase: 12-ses-docs
plan: 02
subsystem: docs
tags: [ses, setup-guide, iam, sandbox, env-sample]

requires:
  - phase: 12-ses-docs
    provides: spec 10.5 (12-01), which fixes the order of the setup guide
provides:
  - docs/ses-setup.md, the owner guide from an empty AWS account to an SES campaign whose second run sends nothing
  - .env.sample access-key hint that names the same IAM console path as the guide
affects: [12-03 README]

actuals:
  tokens: 4200      # chars/4 over the added lines (16,738 chars guide plus one comment line)
  tasks: 2
  commits: 2

commits: 2
plan_head_before: b91f577a7d65d6bec0b824c561ca7384d70f0604
plan_head_after: f7fa8d2edf6925583c63061b1209ee68e5b0af26

tech-stack:
  added: []
  patterns:
    - "Setup guides mirror docs/entra-setup.md: Before you start, numbered steps, Verify with the sample, Not yet verified live"

key-files:
  created:
    - docs/ses-setup.md
  modified:
    - .env.sample

key-decisions:
  - "The guide works on the shipped account-ses.properties in the campaign copy, not on a Graph account.properties with transport changed"
  - "Invented example names morimail-ses-send (policy), morimail-ses (IAM user) and morimail-events (configuration set)"
  - "Sandbox rate: --rate 60 equals 1 message per second (research pitfall 6 said 120, corrected)"

requirements-completed: [DOCS-08]

coverage:
  - id: D1
    description: "docs/ses-setup.md with the eleven level-2 headings in the criterion-1 order, the IAM policy and ARN format with source and read date, sandbox numbers, credentials, optional configuration set, quota and at-least-once notes, verify step, open items"
    requirement: DOCS-08
    verification:
      - kind: other
        ref: "guide gate (plan Task 1 verify step 1)"
        status: pass
    human_judgment: false
  - id: D2
    description: "The guide's dry-run command writes 5 mails on the shipped SES account file with no secret set"
    requirement: DOCS-08
    verification:
      - kind: other
        ref: "dry-run gate (plan Task 1 verify step 2)"
        status: pass
    human_judgment: false
  - id: D3
    description: ".env.sample access-key hint names IAM console > Users > ... > Security credentials > Create access key, comment lines only"
    requirement: DOCS-08
    verification:
      - kind: other
        ref: "env hint gate (plan Task 2 verify step 1)"
        status: pass
    human_judgment: false
  - id: D4
    description: "An owner can follow the guide in a real AWS account: console paths, policy, rerun that sends nothing"
    verification: []
    human_judgment: true
    rationale: "Claude calls no AWS API and sends no mail; the walk-through is the owner's UAT"

duration: 8 min
completed: 2026-12-02
status: complete
---

# Phase 12 Plan 02: docs/ses-setup.md Summary

**An owner guide from an empty AWS account to an SES campaign whose second run sends nothing: domain identity with Easy DKIM, sandbox numbers read 2026-12-02, a one-action IAM policy on one identity ARN, secrets only through `read -rs`, and an honest list of what is not yet verified live.**

## Performance

- **Duration:** 8 min
- **Tasks:** 2
- **Files:** 2 (docs/ses-setup.md created, .env.sample one comment line)

## Accomplishments

- `docs/ses-setup.md` has the eleven level-2 headings in the criterion-1 order (Before you start, steps 1 to 9, Not yet verified live). The IAM policy is a JSON block with `ses:SendEmail` on `arn:aws:ses:eu-central-1:123456789012:identity/example.com`, and the ARN format is quoted from the AWS service authorization page with its URL and the read date 2026-12-02. Every step is a console path, with no AWS CLI command.
- The daily-quota step says what the sample really does: `ThrottlingException` is transient, the sample retries three times after 30 s, records the row as failed, goes on, ends with exit 1, and a rerun sends the failed rows. The at-least-once note covers a timeout after SES received the request.
- Step 3 says `--rate 60` equals the sandbox rate of 1 message per second. Step 1 states the one-Region rule verbatim with the mismatch symptoms. Step 8 says `sessionTokenEnv` stays commented out without temporary credentials.
- The guide never names the custom-endpoint option (REQUIREMENTS default 5).
- `.env.sample`: the access-key hint now reads "IAM console > Users > the user from docs/ses-setup.md step 4 > Security credentials > Create access key."; no variable line changed.

## Task Commits

1. **Task 1 (tracer): docs/ses-setup.md** - `9a895d7` (docs)
2. **Task 2: .env.sample access-key hint** - `f7fa8d2` (docs)

The tracer gate (guide gate and dry run re-run after the commit) passed, so expansion to Task 2 continued without a checkpoint.

## Gate results

| Gate | Task 1 | Task 2 |
|------|--------|--------|
| Content gate | guide gate: ok | env hint gate: ok |
| Dry-run gate | guide dry run: ok | n/a |
| Hygiene gate | ok | ok |
| `./mvnw -B -ntp -o verify` | BUILD SUCCESS (529 + 71 + 209 tests, 0 failures) | same |
| Commit gate (files, identity, trailer) | ok | ok |

Dry-run output line (temporary directory replaced): `dry run: 5 mails written to <tmp>`, exit 0, with `MAIL_SES_SECRET_ACCESS_KEY` and `MAIL_SES_SESSION_TOKEN` unset.

Acceptance counts: level-2 headings 11, `baseUrl` 0, `"Action": "ses:SendEmail"` 1, `IAM console > Users > ` in .env.sample 1, old account-menu hint 0.

## Deviations from Plan

None - plan executed exactly as written.

The AWS pages were not re-read during execution; the console paths, numbers and read date 2026-12-02 come from the plan's interfaces block (12-RESEARCH.md Part 1, read the same day), as the plan directs.

## Issues Encountered

None.

## Known Stubs

None.

## Threat Flags

None. No code, endpoint or schema changed. T-12-03 to T-12-05 ran as gates: the `read -rs` line, the wildcard-resource check, the host allow-list and the hygiene gate on both files before each commit.

## Next Phase Readiness

Ready for 12-03 (README). It links `docs/ses-setup.md` and can point to the `example-campaign/account-ses.properties` run shape that the guide's dry run proved.

## Self-Check: PASSED

- docs/ses-setup.md exists; `.env.sample` carries the new hint.
- `git merge-base --is-ancestor` confirms 9a895d7 and f7fa8d2 are in HEAD.
- `git rev-list --count b91f577..HEAD` is 2.
