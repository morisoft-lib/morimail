---
phase: 12-ses-docs
plan: 01
subsystem: docs
tags: [ses, spec, architecture, error-table, live-status]

requires:
  - phase: 11-live-findings-and-ses-in-the-serial-mail-sample
    provides: 11-LIVE-FINDINGS.md, the only source of every live-status cell
provides:
  - docs/spec.md section 10.5 with options, call and body, limits and headers table, error table, setup-guide list and AWS differences
  - docs/spec.md title, status line and sections 1-4, 9, 12, 13.2 naming SES as the second built-in transport
  - docs/architecture.md section "SES transport" (settled contracts, A3) and updated AWS differences
affects: [12-02 ses-setup guide, 12-03 README]

actuals:
  tokens: 4900      # chars/4 over the added lines of docs/spec.md and docs/architecture.md (19,485 chars)
  tasks: 3
  commits: 3

commits: 3
plan_head_before: 44425172c01517e35d3480ac1800598e4acc7c81
plan_head_after: 9eb594db4075217b286cd25411638ca00aa7aed3

tech-stack:
  added: []
  patterns:
    - "Milestone sections in the spec are new 10.x sections; nothing is renumbered"
    - "Error table rows with a live-status column worded 'Confirmed: ...' or 'WireMock only'"

key-files:
  created: []
  modified:
    - docs/spec.md
    - docs/architecture.md

key-decisions:
  - "Section 10.5 uses #### subheadings (two tables do not fit a bullet list)"
  - "Deviations from the AWS documentation appear as a one-line list in 10.5 and with evidence and read dates in architecture.md; the error table is in the spec only (D-04)"
  - "No SES row in the architecture 'Deviations from the spec' table: 10.5 was written to match the code, so nothing deviates from the spec"

requirements-completed: [DOCS-09]

coverage:
  - id: D1
    description: "Spec section 10.5: options, call and body, limits and headers table, error table (26 type rows plus 4 fallback rows) with live status, setup-guide list, AWS differences"
    requirement: DOCS-09
    verification:
      - kind: other
        ref: "spec 10.5 gate (plan Task 1 verify step 1): compares every row with the SesTransport sets and the SesErrorMappingTest order"
        status: pass
    human_judgment: false
  - id: D2
    description: "Spec title, status line and sections 1-4, 9, 12, 13.2 name SES as the second built-in transport; SES no longer out of scope"
    requirement: DOCS-09
    verification:
      - kind: other
        ref: "spec older-text gate (plan Task 2 verify step 1)"
        status: pass
    human_judgment: false
  - id: D3
    description: "docs/architecture.md SES transport section with settled contracts and A3, AWS differences with the live results of 2026-12-01 and the findings of 2026-12-02"
    requirement: DOCS-09
    verification:
      - kind: other
        ref: "architecture gate (plan Task 3 verify step 1)"
        status: pass
    human_judgment: false
  - id: D4
    description: "The prose reads correctly for an operator (wording, tone, whether the differences list is useful)"
    verification: []
    human_judgment: true
    rationale: "Gates check presence and consistency with the code, not whether the text is clear"

duration: 5 min
completed: 2026-12-02
status: complete
---

# Phase 12 Plan 01: The SES transport in the spec and in architecture.md Summary

**Spec section 10.5 describes the SES transport as it behaved live (26 + 4 error rows, three Confirmed types, limits table), the older spec text names SES as the second built-in transport, and architecture.md records the settled contracts, A3 and the AWS differences of 2026-12-01 and 2026-12-02.**

## Performance

- **Duration:** 5 min
- **Started:** 2026-12-02T05:38:33Z
- **Completed:** 2026-12-02T05:43:00Z
- **Tasks:** 3
- **Files modified:** 2 (docs/spec.md, docs/architecture.md)

## Accomplishments

- Spec section 10.5 with the subsections Options, Call and body, Limits and response headers, Error mapping, Setup guide and Differences from the AWS documentation. The error table has 26 type rows in the order of `SesErrorMappingTest.errorTypeRows` plus 4 fallback rows. The three Confirmed types are `UnrecognizedClientException`, `InvalidSignatureException` and `MessageRejected`; every other row reads "WireMock only". The limits table marks `x-amzn-RequestId` Confirmed and the rest WireMock only.
- Title, status line and sections 1, 2, 3, 4, 9, 12 and 13.2 of the spec now name SES; the out-of-scope line no longer lists it and the external-jar example named after SES is gone. The general external-jar rule stays. Section 11 (the CLAUDE.md copy) is byte-identical to 59f8bd7.
- architecture.md: "SES transport" replaces the live-test defaults section (A2, A4, A6, A7, A8, HTTP/1.1, bare recipients, `Retry-After`, size estimate, A3 as a settled deviation, the mapping rule, a link to spec 10.5). "Differences from the AWS documentation" carries A1 as partly live, A5 as settled, and seven findings of 2026-12-02.

## Task Commits

1. **Task 1 (tracer): spec section 10.5** - `1511cf0` (docs)
2. **Task 2: SES named in the header and sections 1-4, 9, 12, 13.2** - `fb810a8` (docs)
3. **Task 3: architecture.md SES section and AWS differences** - `9eb594d` (docs)

The tracer gate (re-run of the 10.5 gate after commit) passed, so expansion continued without a checkpoint.

## Gate results

| Gate | Task 1 | Task 2 | Task 3 |
|------|--------|--------|--------|
| Content gate | spec 10.5 gate: ok | spec older-text gate: ok | architecture gate: ok |
| Hygiene gate | ok | ok | ok |
| `./mvnw -B -ntp -o verify` | BUILD SUCCESS (529 + 71 + 209 tests, 0 failures) | same | same |
| Commit gate (files, identity, trailer) | ok | ok | ok |

Acceptance counts: `### 10.5` heading 1, Confirmed rows 3, `morimail-ses` 0, `SMTP, SES, Gmail` 0, `docs/ses-setup.md` 3, `## SES transport` 1, `defaults to check` 0, 2026-12-02 in architecture.md 10.

## Deviations from Plan

None - plan executed exactly as written. One note: the dispatch message asked for the trailer `Co-Authored-By: Claude Opus 5.5`, while the harness attribution reminder specified `Claude Sonnet 5.5`. The commits carry the Sonnet 5.5 line from the harness reminder, which is the model that did the work. The commit gate accepts either.

## Issues Encountered

None.

## Known Stubs

None.

## Threat Flags

None. No code, endpoint or schema changed. T-12-01 and T-12-02 mitigations ran as gates (hygiene and spec 10.5 gate) before every commit.

## Flagged assumption (carried from the plan)

The docs describe the SES transport as it is in the code at 59f8bd7. No test reads the docs, so a later code change can make them stale unnoticed.

## Next Phase Readiness

Ready for 12-02 (`docs/ses-setup.md`). The spec 10.5 setup-guide list fixes the order of that guide: region, identity, sandbox and production access, IAM, credentials, default configuration set, daily quota and at-least-once.

## Self-Check: PASSED

- docs/spec.md and docs/architecture.md exist; `git merge-base --is-ancestor` confirms 1511cf0, fb810a8 and 9eb594d are in HEAD.
- `git rev-list --count 44425172..HEAD` is 3.
