---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
plan: 01
subsystem: ses-transport
tags: [ses, live-findings, error-mapping, requirements-wording]

requires:
  - phase: 10-ses-transport
    provides: SesTransport, its WireMock error table, and the owner's live run in 10-UAT.md
provides:
  - 11-LIVE-FINDINGS.md, one status row per SES error type, fallback, header, limit and live send case
  - SES-07 and ROADMAP Phase 10 criterion 4 aligned with owner decision A3
  - SesTransport comments that cite the live run of 2026-12-01
affects: [12-docs, ses-docs, live-status-column]

actuals:
  tokens: 3000
  tasks: 2
  commits: 2
plan_head_before: 9e4dc9aa06cc2297dde4ecf2631f1c1e58a6136a
plan_head_after: 807adf9f2f63ffe77112fe8c27c6e7662be3ae4b

tech-stack:
  added: []
  patterns: []

key-files:
  created:
    - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md
  modified:
    - .planning/REQUIREMENTS.md
    - .planning/ROADMAP.md
    - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java

key-decisions:
  - "D-01 holds: the live run changes no error mapping and no limit; SesTransport changes in comment lines only"
  - "The SesTransport comment says IncompleteSignature is on the AWS pages (not seen live), where the plan text would have listed it as off the pages"

patterns-established: []

requirements-completed: [TEST-04]

duration: 3 min
completed: 2026-12-01
status: complete
---

# Phase 11 Plan 01: The SES live findings, recorded for Phase 12, and SES-07 aligned with decision A3 Summary

**The owner's live SES run is written down row by row (9 live-confirmed rows, 38 WireMock-only rows) for Phase 12, with no mapping or limit change, and SES-07 now states the 401/403 rule of decision A3.**

## Performance

- **Duration:** 3 min
- **Started:** 2026-12-01T08:06:47Z
- **Completed:** 2026-12-01T08:09:21Z
- **Tasks:** 2
- **Files modified:** 4 (1 created, 3 modified)

## Accomplishments

- `11-LIVE-FINDINGS.md` holds 26 error-type rows in `errorTypeRows` order (2 live-confirmed: `InvalidSignatureException`, `MessageRejected`; 24 WireMock-only), 4 fallback rows, 4 header rows, 7 limit rows and 6 send-case rows. Where the owner reported nothing (both mail alternatives, the PDF opening, session token use, the source of the error type) the evidence says "not reported". The 39,989,720-byte estimate is cited from 10-04-PLAN.md, not from the live run.
- SES-07 in REQUIREMENTS.md and criterion 4 of ROADMAP Phase 10 name the rule that a 401 or 403 with no known type is auth-required (decision A3). SES-07 stays checked.
- Two SesTransport comments (the block above the type sets and the Javadoc of `failure`) cite the live run. The diff against dce6fb1 is comment lines only.
- The SES mapping and limit tests re-ran unchanged and green. `SesErrorMappingTest`, `SesValidateTest` and `LiveSesTest` are unchanged against dce6fb1.

## Counts

- live-confirmed rows: 9 (2 error types, `x-amzn-RequestId`, error type names seen live, 5 send cases).
- WireMock-only rows: 38 (24 error types, 4 fallback rows, `x-amzn-ErrorType` source, `Retry-After`, 7 limits, session token).

## Task Commits

1. Task 1: record the SES live findings: `d27b09c` (docs)
2. Task 2: align SES-07 with owner decision A3: `807adf9` (docs)

## Gate results

- Findings gate: ok. D-05 rows: ok (error-type rows, status fallback and the six limit-boundary tests ran).
- Wording gate: ok (comment-only SesTransport diff).
- `./mvnw -B -ntp -o verify`: BUILD SUCCESS before each commit; 529 + 71 + 179 tests, 0 failures, 0 errors, 0 skipped.
- Commit gates: ok for both (exact file sets, maintainer identity, Co-Authored-By trailer, hygiene).
- No `-Plive` build was run and no mail was sent. Nothing was pushed.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 1 - Accuracy] Comment wording for IncompleteSignature**
- **Found during:** Task 2
- **Issue:** The plan asked for a comment saying SignatureDoesNotMatch, IncompleteSignature and IncompleteSignatureException are not on the AWS pages. The existing comment named only three names as off the pages, and `IncompleteSignature` was not among them. The project rule is no facts that are not firmly known.
- **Fix:** The comment says SignatureDoesNotMatch and IncompleteSignatureException are not on the pages and were not seen live, and that IncompleteSignature is on the pages and was not seen live. All three are still "not seen live", which is what the plan intends.
- **Files modified:** morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
- **Commit:** 807adf9

**Total deviations:** 1 (wording only). **Impact:** none on behaviour or gates.

## Authentication Gates

None.

## Issues Encountered

None.

## Next Phase Readiness

Ready for Plan 11-02 (SES in the serial-mail sample). Phase 12 reads 11-LIVE-FINDINGS.md for its live-status column and must record A3 in docs/architecture.md as a settled deviation (noted in the findings file; docs/spec.md has no SES error table yet).

## Self-Check: PASSED

- FOUND: 11-LIVE-FINDINGS.md, REQUIREMENTS.md, ROADMAP.md, SesTransport.java
- FOUND commits: d27b09c, 807adf9
