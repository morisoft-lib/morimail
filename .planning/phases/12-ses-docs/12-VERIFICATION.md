---
phase: 12-ses-docs
verified: 2026-12-04T09:30:00Z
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
covered_digest: "v4:sha256:ab18e1a2ef6e4ec55aef60d4e615ad96dc56e8c61fd2f915ddd8c6da8c3ee228"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: passed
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
**Verified:** 2026-12-04T09:30:00Z
**Status:** passed
**Re-verification:** Yes. The report written at `e8b526f` (status passed) went stale because quick task 261204-abq (`1f588b6`, `7e3cfdd`, `4f523fd`, HEAD `178007c`) touched covered files. It had no `gaps:` section, so every truth was checked again. The UAT results (`12-UAT.md`, complete, 3/3 passed) are taken as settled.

## What changed since the previous report

I diffed `e8b526f..HEAD` rather than trusting the quick-task summary.

- `docs/architecture.md`: two table cells only. "(CORE-02, owner decision)" became "(owner decision)", and the row label "G1 (timeouts)" became "§6 and §7 (timeouts)". The SES section, the error-mapping text and "Differences from the AWS documentation" are untouched.
- `docs/spec.md`, `docs/ses-setup.md`, `README.md`, `.env.sample`: no change since `e8b526f`.
- `SesTransport.java`: two comment edits (the error-table comment at line 82 and the Javadoc of `failure()` near line 400). I filtered the whole Java, XML and workflow diff for lines that are not comments: the only non-comment changed lines are two comment lines in `ci.yml` and `morimail-html/pom.xml`. No executable code changed.
- `SendCommand.java`, `HtmlImages.java`, `Campaign.java` and the tests: comment, Javadoc or string-in-comment edits only (same filter).

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | `docs/ses-setup.md` takes the owner from an empty AWS account to a campaign whose second run sends nothing, in the order region, identity, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set, daily-quota and at-least-once notes, with IAM actions from the current AWS page and only documented example values | VERIFIED | The guide is byte-identical to the version verified at `e8b526f`. Level-2 headings still in order: Before you start, 1 region, 2 identity, 3 sandbox and production access, 4 minimal IAM policy, 5 credentials, 6 default configuration set, 7 daily quota and at-least-once, 8 account-ses.properties, 9 verify with the sample, Not yet verified live. No TBD, FIXME, XXX or TODO in the guide, spec, architecture, README or `.env.sample`. No planning IDs (SES-0x, CORE-0x, CLI-xx, D-xx, G-xx) in README, guide, architecture or `.env.sample`; a repository grep outside `.planning/` and `docs/spec.md` found none in Java, XML or YAML either (IN-01 is fixed as `12-REVIEW-DISPOSITION.md` says). Live evidence: `12-UAT.md` tests 1 and 2 (owner walk-through from an empty AWS account, steps 1 to 9 including 9(c), 9(d), 9(e), and the default-configuration-set check) passed. I cannot repeat that walk-through (real account, real mail), so the UAT file is the evidence. |
| 2 | The spec and `docs/architecture.md` describe the SES transport (options, body, limits, error table with a live-status column from the Phase 11 findings), and both list each deviation from the AWS documentation | VERIFIED | Script over `SesTransport.java` and spec 10.5: 25 error types in the four `*_TYPES` sets, 25 rows in the table, no missing and no extra. Live-status "Confirmed" appears on exactly `UnrecognizedClientException`, `InvalidSignatureException`, `MessageRejected` and the `x-amzn-RequestId` header (the other "Confirmed" rows in the spec belong to the Graph table in section 6). This equals the "Live-confirmed on 2026-12-01" line in architecture. Architecture claims re-checked against code at HEAD: `x-amzn-ErrorType`, then `__type`, then `code` (lines 438 to 444); `x-amzn-RequestId` header only (line 469); `if (status == 401 || status == 403)` at line 430 (the A3 "one `if`"); `Retry-After` parsed with a seconds-only pattern (line 474); `MAX_MESSAGE_BYTES = 40_000_000L`; `MAX_WORD_BYTES = 45`; region pattern `[a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}` in `SesTransportProvider`; HTTP/1.1 and `Redirect.NEVER`; default port stripped before signing. The `SignatureDoesNotMatch` explanation in architecture matches the code comment at `SesTransport.java:88`. Architecture has "## SES transport" (line 46) and "## Differences from the AWS documentation" (line 95) with read dates. Spec 10.5 and the section 11 text have not changed since `e8b526f`. |
| 3 | The README describes the SES transport with a copyable account example that compiles as written, and its sample section shows `transport=ses` | VERIFIED | README unchanged since `e8b526f`. I extracted its four java blocks and compiled each with `javac --release 17` against `morimail/target/classes` and `morimail-html/target/classes`: `QuickStart`, `SesQuickStart`, `InlineImage`, `EmbedImages`, all rc 0. The relative links in README, guide, architecture and spec all resolve (script, none broken). |

**Score:** 3/3 truths verified.

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `docs/ses-setup.md` | Owner guide, steps in order | VERIFIED | Headings in order, no stub text |
| `docs/spec.md` | Section 10.5 after 10.4, before 11 | VERIFIED | Unchanged since previous verification |
| `docs/architecture.md` | "## SES transport" and AWS differences | VERIFIED | Both present; claims match code at HEAD |
| `README.md` | "## Amazon SES", `transport=ses` sample | VERIFIED | Java blocks compile |
| `.env.sample` | Access-key hint naming the guide | VERIFIED | Unchanged |

### Key Link Verification

| From | To | Status | Details |
|------|----|--------|---------|
| spec 10.5 error table | `SesTransport` type sets | WIRED | 25 of 25, by script |
| spec 10.5 live status | `11-LIVE-FINDINGS.md` and architecture "Live-confirmed" line | WIRED | Three types plus the request-id header, nothing extra |
| architecture SES section | `SesTransport` and `SesTransportProvider` | WIRED | Each contract grep-confirmed above |
| guide steps 6 and 9, architecture IAM note | `12-UAT.md` tests 1 and 2 | WIRED | Claims match the UAT scope |
| README, architecture | guide, spec 10.5 | WIRED | All relative links resolve |

### Data-Flow Trace (Level 4)

Not applicable. The phase ships documentation only.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Offline build at HEAD | `./mvnw -B -ntp -o verify` (run by the orchestrator at `178007c`; I did not rerun it, per instruction) | BUILD SUCCESS, 822 tests, 0 failures (reported) | PASS (reported) |
| README java blocks compile | `javac --release 17` per block | 4 of 4 rc 0 | PASS |
| Error table equals code | script over `SesTransport.java` and spec 10.5 | 25 = 25, no difference | PASS |
| Only comments changed since the last report | filter of `git diff e8b526f HEAD` for non-comment lines | only two comment lines in `ci.yml` and `pom.xml` | PASS |
| Relative links | script over README, guide, architecture, spec | none broken | PASS |
| Repository stays clean | `git status --short` | only the untracked `.planning/state.json` (not mine) | PASS |

### Probe Execution

Step 7c: SKIPPED. The phase declares no probes.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| DOCS-08 | 12-02 | `docs/ses-setup.md` from an empty AWS account to a sent campaign | SATISFIED | Truth 1; owner live walk-through passed (`12-UAT.md` tests 1 and 2) |
| DOCS-09 | 12-01, 12-03 | Spec, architecture.md and README describe SES, with the error table, the live-status column and the AWS deviations | SATISFIED | Truths 2 and 3; operator read-through passed (`12-UAT.md` test 3) |

Both IDs appear in plan frontmatter (12-02 declares DOCS-08; 12-01 and 12-03 declare DOCS-09). `REQUIREMENTS.md` lines 37, 38, 98 and 99 map both to Phase 12 as Complete. No orphaned requirement.

### Anti-Patterns Found

None. Review finding IN-01 (planning IDs in Java comments) is fixed repo-wide by the quick task, and the earlier Info row is closed. The debt-marker scan (TBD, FIXME, XXX, TODO) over the guide, spec, architecture, README and `.env.sample` found nothing.

### Human Verification

None open. `12-UAT.md` is complete with 3 of 3 passed and 0 issues.

### Notes (not blockers)

- **README at 0.3.0 while the POM is 0.3.0-SNAPSHOT (WR-02).** Accepted by design; recorded as skipped in `12-REVIEW-DISPOSITION.md`.
- **Stale-docs risk.** No test reads the docs, so a later code change can make them stale unnoticed. Accepted in the plan. This pass re-checked the doc and code agreement at HEAD.
- **Judgment-tier prohibitions.** No violation found: no Confirmed beyond the findings, no request id, account id, key or address outside the allowed examples, no code change beyond comments in this re-verification window, nothing published or tagged. By project rule this is a non-authoritative judge verdict flagged `unverified-prohibition: human review recommended`; it is advisory and does not change the status.
- The build result is the orchestrator's report; I did not rerun `mvn verify`.
- **Uncommitted edits appeared in the working tree while I verified** (not mine): `docs/architecture.md` (the timeouts row label "§6 and §7 (timeouts)" became "Not in the spec (timeouts)", which is right: spec 6 and 7 state no timeout), `pom.xml` (one XML comment), `SesEndToEndTest.java` (one Javadoc line) and the Phase 10 and 11 VERIFICATION files. All are comment or label edits. `covered_digest` above was computed with these edits present, so commit them with this report; any further change to a covered file makes `verification.status` report `stale` again.

### Gaps Summary

No gaps. The earlier verdict holds. The quick task changed only comments and two table cells of `docs/architecture.md`, and the architecture page, the spec error table and the README still match the code at HEAD `178007c`.

---

_Verified: 2026-12-04T09:30:00Z_
_Verifier: Claude (gsd-verifier)_
