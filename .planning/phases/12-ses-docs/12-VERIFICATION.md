---
phase: 12-ses-docs
verified: 2026-12-04T08:00:00Z
status: passed
score: 3/3 must-haves verified
covered_files:
  - ".env.sample"
  - ".planning/phases/12-ses-docs/12-01-PLAN.md"
  - ".planning/phases/12-ses-docs/12-01-SUMMARY.md"
  - ".planning/phases/12-ses-docs/12-02-PLAN.md"
  - ".planning/phases/12-ses-docs/12-02-SUMMARY.md"
  - ".planning/phases/12-ses-docs/12-03-PLAN.md"
  - ".planning/phases/12-ses-docs/12-03-SUMMARY.md"
  - "README.md"
  - "docs/architecture.md"
  - "docs/ses-setup.md"
  - "docs/spec.md"
  - "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java"
  - "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java"
  - "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java"
  - "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
  - "morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java"
  - "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java"
covered_digest: "v4:sha256:f63a3fb361bd299ab2d472004cf87248c36468824c271c693e791e9a85b8a742"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: human_needed
  previous_score: 3/3
  gaps_closed: []
  gaps_remaining: []
  regressions: []
  human_items_settled: "12-UAT.md status complete, 3/3 passed (2026-12-04)"
prohibitions_flagged:
  - statement: "Judgment-tier prohibitions of plans 12-01, 12-02 and 12-03 (no Confirmed beyond 11-LIVE-FINDINGS.md; no request id, account id, key, ARN or address copied into the public docs; no code, test or POM change; no wider IAM policy or root key; no secret on a command line or in a file; no tag, publish or push)"
    verdict: "Non-authoritative LLM-judge verdict: not violated in the files checked. unverified-prohibition: human review recommended (advisory; the owner's live run of 2026-12-04 and the code review of the same day found nothing contrary)."
---

# Phase 12: SES Docs Verification Report

**Phase Goal:** The owner can go from an empty AWS account to a sent SES campaign by following `docs/ses-setup.md`, and the spec, `docs/architecture.md` and the README describe the SES transport as it behaved live.
**Verified:** 2026-12-04T08:00:00Z
**Status:** passed
**Re-verification:** Yes. The report of 2026-12-02 (status human_needed) went stale because covered files changed afterwards. It had no `gaps:` section, so every truth was checked again in full. The three human items it carried are now settled by `12-UAT.md`.

## What changed since the previous report

Commits after 2026-12-02 that touch covered files, each read in full:

- `ecd6ede`: `SignatureDoesNotMatch` removed from the SES auth-required names (`SesTransport`, `SesErrorMappingTest`, spec table, architecture page, guide). A 403 without a known type still gives `AuthRequiredException` with the same message, so no caller sees a change. The error table now has 25 type rows, not 26.
- `4a240e6`: guide wording (what a dry run skips, a sourced quote for the throttling sentence). Comment-only edits in `SendCommand` and `SerialMail`.
- `9ef96f8`: guide and architecture record what the owner's live run of 2026-12-04 confirmed (see Truth 1).

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | `docs/ses-setup.md` takes the owner from an empty AWS account to a campaign whose second run sends nothing, in the order region, identity, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set, daily-quota and at-least-once notes, with IAM actions from the current AWS page and only documented example values | VERIFIED (offline checks plus owner live run) | Level-2 headings in order: Before you start, 1 region, 2 identity, 3 sandbox and production access, 4 minimal IAM policy, 5 credentials, 6 default configuration set, 7 daily quota and at-least-once, 8 account-ses.properties, 9 verify with the sample, Not yet verified live. Hygiene grep over guide, spec, architecture, README and `.env.sample`: only `AKIAIOSFODNN7EXAMPLE`, `123456789012`, the zero GUID, example.com and example.org addresses and the maintainer identity. No TBD, FIXME, XXX or TODO. No leftover planning IDs (G-07, D-xx, SES-0x) in the docs. The guide's step 9(b) dry run, run by me against a copy of `example-campaign` with the secret variable unset and an isolated HOME: exit 0, "dry run: 5 mails written". **Live evidence:** `12-UAT.md` (status complete, 3/3 passed, 2026-12-04) records that the owner followed steps 1 to 9 from an empty AWS account, including the 9(c), 9(d) and 9(e) runs. The guide's "Not yet verified live" section now lists only the 40,000,000-byte boundary, `AccessDeniedException` for a missing permission, throttling and `Retry-After`, temporary credentials and an account with production access, and says what the 2026-12-04 run confirmed. That matches the UAT scope. I cannot re-run the live walk-through (it needs a real account and real mail, which are barred for Claude); the UAT file is the evidence. |
| 2 | The spec and `docs/architecture.md` describe the SES transport (options, body, limits, error table with a live-status column from the Phase 11 findings), and both list each deviation from the AWS documentation | VERIFIED | Spec 10.5 (line 430) has Options, Call and body, Limits and response headers, Error mapping, Setup guide, Differences from the AWS documentation; section 11 sits after it and is byte-identical to its text at `59f8bd7`. I parsed the error table against the four `*_TYPES` sets in `SesTransport.java` with a script: 25 types in code, 25 in the table, no missing or extra, every exception name equal. Exactly `UnrecognizedClientException`, `InvalidSignatureException` and `MessageRejected` read "Confirmed", plus `x-amzn-RequestId` in the limits table; this equals the live-confirmed rows of `11-LIVE-FINDINGS.md`. No stale "26" and no `SignatureDoesNotMatch` table row remain; spec line 536 and architecture line 103 explain why it has no row and match the code comment at `SesTransport.java:88`. The `baseUrl` rules in spec 10.5 and architecture A8 match `SesTransportProvider` (the review of 2026-12-04 traced them rule by rule). Architecture has "## SES transport" (line 46) and "## Differences from the AWS documentation" (line 95) with read dates; the IAM-resource note now says the live run confirmed the identity ARN is enough under a default configuration set, consistent with guide step 6. |
| 3 | The README describes the SES transport with a copyable account example that compiles as written, and its sample section shows `transport=ses` | VERIFIED | All four java blocks of `README.md` extracted and compiled with `javac --release 17` against `morimail/target/classes` and `morimail-html/target/classes`: `QuickStart`, `SesQuickStart`, `InlineImage`, `EmbedImages` all rc 0. "## Amazon SES" at line 74. The sample section shows the `transport=ses` account and states a file without a `transport` key sends through Graph (line 225). "Delivery semantics" says "The SES transport sends once and never retries." (line 278). All relative links in README, guide, architecture and spec resolve (script, none broken). |

**Score:** 3/3 truths verified.

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `docs/ses-setup.md` | Owner guide, steps in order | VERIFIED | Headings in order, no stub text; account file keys match step 8 |
| `docs/spec.md` | Section 10.5 after 10.4, before 11 | VERIFIED | Present; section 11 unchanged |
| `docs/architecture.md` | "## SES transport" and AWS differences | VERIFIED | Both present; links to spec 10.5 without a second table |
| `README.md` | "## Amazon SES", `transport=ses` sample run | VERIFIED | Present; code compiles |
| `.env.sample` | Access-key hint naming the guide | VERIFIED | AWS example key only |

### Key Link Verification

| From | To | Status | Details |
|------|----|--------|---------|
| spec 10.5 error table | `SesTransport` type sets | WIRED | 25 of 25, by script |
| spec 10.5 live status | `11-LIVE-FINDINGS.md` | WIRED | Three Confirmed types and the request-id header; nothing extra |
| guide step 6 and architecture IAM note | owner's live run of 2026-12-04 (`12-UAT.md` tests 1 and 2) | WIRED | Claims match the UAT scope |
| README, architecture | guide, spec 10.5 | WIRED | All relative links resolve |
| `ses-setup.md` | `account-ses.properties` in `example-campaign` | WIRED | Dry run passes |

### Data-Flow Trace (Level 4)

Not applicable. The phase ships documentation only.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Offline build | `./mvnw -B -ntp -o verify` at HEAD 40bf20e | BUILD SUCCESS; 542 + 71 + 209 = 822 tests, 0 failures, 0 errors, 0 skipped | PASS |
| README java blocks compile | `javac --release 17 -cp morimail/target/classes:morimail-html/target/classes` per block | 4 of 4 rc 0 | PASS |
| Error table equals code | script over `SesTransport.java` and spec 10.5 | 25 = 25, no difference | PASS |
| SES dry run as in README and guide step 9(b) | `java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account <copy>/account-ses.properties --campaign <copy> --dry-run --out <scratch>`, secret unset | exit 0, "dry run: 5 mails written" | PASS |
| Section 11 of the spec unchanged | diff against `59f8bd7` | identical | PASS |
| Relative links | script over README, guide, architecture, spec | none broken | PASS |
| Repository stays clean | `git status --short` | only the untracked `.planning/state.json` (not mine) | PASS |

### Probe Execution

Step 7c: SKIPPED. The phase declares no probes.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| DOCS-08 | 12-02 | `docs/ses-setup.md` from an empty AWS account to a sent campaign | SATISFIED | Truth 1; owner live walk-through passed (`12-UAT.md` tests 1 and 2) |
| DOCS-09 | 12-01, 12-03 | Spec, architecture.md and README describe SES, with the error table, the live-status column and the AWS deviations | SATISFIED | Truths 2 and 3; operator read-through passed (`12-UAT.md` test 3) |

Both IDs appear in plan frontmatter (12-02; 12-01 and 12-03) and `REQUIREMENTS.md` (lines 37, 38, 98, 99) maps both to Phase 12 as Complete. No orphaned requirement.

### Anti-Patterns Found

| File | Line | Pattern | Severity | Impact |
|------|------|---------|----------|--------|
| `SesTransport.java` | 82, 401 | Planning IDs (`SES-07`, `D-06`) in Java comments; `SendCommand.java:315` has `CLI-17` | Info | Code-review finding IN-01 (2026-12-04). Deferred in `12-REVIEW-DISPOSITION.md` as one repo-wide quick task because the pattern runs through other phases. No behaviour impact; not a goal gap |

The debt-marker scan (TBD, FIXME, XXX, TODO) over guide, spec, architecture, README and `.env.sample` found nothing.

### Human Verification

None open. The three items of the earlier report are settled by `12-UAT.md` (status complete, 3 total, 3 passed, 0 issues):

1. Guide steps 1 to 9 from an empty AWS account, including 9(c), 9(d) and 9(e): pass.
2. Default configuration set with the step 4 policy, then the single send: pass (the send succeeds without the configuration-set ARN; the guide and architecture now say so).
3. Operator read-through of the guide, spec 10.5 and the README SES section: pass.

### Notes (not blockers)

- **README at 0.3.0 while the POM is 0.3.0-SNAPSHOT (WR-02).** Accepted by design (D-14); recorded as skipped in `12-REVIEW-DISPOSITION.md`.
- **Comment-only Java edits.** Phase 12 review fixes and `4a240e6` changed only comments in `AccountFile`, `SesTransportProvider`, `SendCommand` and `SerialMail`. `ecd6ede` (a code change to the SES name set) came from review findings of Phase 11 and is covered by `SesErrorMappingTest` and a green build; it is not a Phase 12 task.
- **Stale-docs risk.** No test reads the docs, so a later code change can make them stale unnoticed. The plan flagged the assumption and it is accepted. The code review of 2026-12-04 (0 critical, 0 warning, 1 info) checked the doc/code agreement for the latest changes.
- **Judgment-tier prohibitions.** No violation found (no Confirmed beyond the findings, no request id, account id, key or address outside the allowed examples, no wildcard IAM resource, no root key, no secret on a command line or in a file, section 11 unchanged, commits authored as Stephan Wald). By project rule this is a non-authoritative judge verdict, flagged `unverified-prohibition: human review recommended`; it is advisory and does not change the status.

### Gaps Summary

No gaps. Every must-have holds against the code at HEAD 40bf20e. The offline build is green with 822 tests. The live walk-through that was the only open uncertainty has been done by the owner and recorded as passed in `12-UAT.md`.

---

_Verified: 2026-12-04T08:00:00Z_
_Verifier: Claude (gsd-verifier)_
