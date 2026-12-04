---
phase: 12-ses-docs
verified: 2026-12-04T11:00:00Z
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
covered_digest: "v4:sha256:bffb071c0a26fc584adda7daf4ba916307b25b59392bf117b53ceca29c49adcf"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: passed
  previous_score: 3/3
  gaps_closed: []
  gaps_remaining: []
  regressions: []
  human_items_settled: "12-UAT.md status complete, 3/3 passed (2026-12-04), kept as recorded"
advisory:
  - finding: "WR-01 (deferred to v0.4.0 in 12-REVIEW-DISPOSITION.md): docs/architecture.md line 103 says that after dropping SignatureDoesNotMatch from the auth set 'nothing changes for a caller'. That holds when SES answers HTTP 401 or 403, the status the IAM SigV4 page gives the error. A 400 answer with that type would be permanent, not auth-required. No live run saw the type."
    category: other
    reason: "The sentence is conditioned on the 403 the cited IAM page gives, and the spec 10.5 note (line 536) and the code comment (SesTransport.java:88) say the same, so the docs describe the code as it is. It does not contradict any must-have (those ask that the docs match live behaviour and the code, and the code and docs agree). The decision (restore the type in AUTH_TYPES, or narrow the wording and add a 400 test row) is for v0.4.0."
    evidence_status: "none provided (no live 400 observed); tracked in todo 2026-12-04-review-info-followups.md"
prohibitions_flagged:
  - statement: "Judgment-tier prohibitions of plans 12-01, 12-02 and 12-03 (no Confirmed beyond 11-LIVE-FINDINGS.md; no request id, account id, key, ARN or address copied into the public docs; no code, test or POM change; no wider IAM policy or root key; no secret on a command line or in a file; no tag, publish or push)"
    verdict: "Non-authoritative LLM-judge verdict: not violated in the files checked. unverified-prohibition: human review recommended (advisory; the owner's live run of 2026-12-04 and the code review of the same day found nothing contrary)."
---

# Phase 12: SES Docs Verification Report

**Phase Goal:** The owner can go from an empty AWS account to a sent SES campaign by following `docs/ses-setup.md`, and the spec, `docs/architecture.md` and the README describe the SES transport as it behaved live.
**Verified:** 2026-12-04T11:00:00Z
**Status:** passed
**Re-verification:** Yes. The previous report (status passed, no `gaps:` section, HEAD `178007c`) went stale because quick task 261204-c3k (`a0f05b8`, `ec4fd3c`, `0c9ba6f`) added a `baseUrl` paragraph to `docs/ses-setup.md` and a sentence to the `--dry-run` help text in `SendCommand.java`. Every truth was checked again at HEAD `7419b4d`. The UAT results (`12-UAT.md`, complete, 3/3 passed) are taken as settled.

## What changed since the previous report

I diffed `178007c..HEAD` over the covered files instead of trusting the quick-task summary.

- `docs/ses-setup.md`: one paragraph added after the account-file key list in step 8 (the `baseUrl` paragraph). Nothing else.
- `docs/architecture.md`: one table cell, the row label "§6 and §7 (timeouts)" became "Not in the spec (timeouts)". The SES section, the error-mapping text and "Differences from the AWS documentation" are untouched.
- `SendCommand.java`: only the `--dry-run` help description string grew by three lines of text. No logic change. `SendCommandHelpTest` gained the matching assertion.
- `docs/spec.md`, `README.md`, `.env.sample`, `morimail/src/` (the `ses` package and the error-mapping test): no change since `178007c` (empty diff stat).
- POM version lines moved to `0.4.0-SNAPSHOT` (release bump, intended). README still names 0.3.0 by design.
- Working tree: only the untracked `.planning/state.json`. No uncommitted edits to covered files.

## Goal Achievement

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | `docs/ses-setup.md` takes the owner from an empty AWS account to a campaign whose second run sends nothing, in the order region, identity, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set, daily-quota and at-least-once notes, with IAM actions from the current AWS page and only documented example values | VERIFIED | Level-2 headings at HEAD, in order: Before you start, 1 region, 2 identity, 3 sandbox and production access, 4 minimal IAM policy, 5 credentials, 6 default configuration set, 7 daily quota and at-least-once, 8 account-ses.properties, 9 verify with the sample, Not yet verified live. No TBD, FIXME, XXX or TODO in the guide, spec, architecture, README or `.env.sample` (grep). No planning IDs (SES-0x, CORE-0x, CLI-xx, DOCS-xx, D-xx) in the guide, architecture, README or `.env.sample` (grep). The new `baseUrl` paragraph is accurate against the code: `SesTransportProvider` accepts `baseUrl` as optional (lines 23 to 28, 109), requires https except `localhost`, `127.0.0.1` and `[::1]` (line 185), and defaults to `https://email.` plus region plus `.amazonaws.com` (line 128); spec 10.5 line 441 holds the "full rules" the paragraph points to, and the link resolves. The claim that the sample "does not read such a line" holds: `AccountFile` has no `baseUrl` key, and `SerialMail.realMailer` passes `null` as `sesBaseUrl` (line 65), so `sesMailer` never sets the option in a real run and the provider derives the endpoint. The paragraph does not disturb the step order and sits inside step 8 before the `recipients.csv` text. Live evidence: `12-UAT.md` tests 1 and 2 (owner walk-through from an empty AWS account, steps 1 to 9 including 9(c), 9(d), 9(e), and the default-configuration-set check) passed. I cannot repeat that walk-through (real account, real mail), so the UAT file is the evidence for it. The paragraph was added after the walk-through, but it describes an optional key that the walk-through does not use, and it is checked against the code above. |
| 2 | The spec and `docs/architecture.md` describe the SES transport (options, body, limits, error table with a live-status column from the Phase 11 findings), and both list each deviation from the AWS documentation | VERIFIED | `morimail/src/main/java/.../ses/` and spec 10.5 are unchanged since the previous report. Script over `SesTransport.java` and spec 10.5 at HEAD: 25 error types in the four `*_TYPES` sets (`TRANSIENT_TYPES`, `AUTH_TYPES`, `SENDER_TYPES`, `PERMANENT_TYPES`), 25 rows in the table, none missing and none extra. Live-status "Confirmed" stays on `UnrecognizedClientException`, `InvalidSignatureException`, `MessageRejected` and the `x-amzn-RequestId` header, as in the previous report and the architecture "Live-confirmed" line. Architecture has "## SES transport" and "## Differences from the AWS documentation". The `SignatureDoesNotMatch` explanation in architecture (line 103) and spec (line 536) matches the code comment at `SesTransport.java:88`. The one architecture cell that changed this round ("Not in the spec (timeouts)") is correct: spec 6 and 7 state no timeout, and the row still describes the fixed 10 s and 30 s constants. |
| 3 | The README describes the SES transport with a copyable account example that compiles as written, and its sample section shows `transport=ses` | VERIFIED | README is unchanged since the previous report. I extracted its four java blocks and compiled each with `javac --release 17` against `morimail/target/classes` and `morimail-html/target/classes`: `QuickStart`, `SesQuickStart`, `InlineImage`, `EmbedImages`, all rc 0. README names 0.3.0 (lines 17, 21, 156); the `v0.3.0` tag exists and the POMs are at 0.4.0-SNAPSHOT, which is intended. Relative links in README, guide, architecture and spec all resolve (script, none broken). |

**Score:** 3/3 truths verified.

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `docs/ses-setup.md` | Owner guide, steps in order | VERIFIED | Headings in order, no stub text, `baseUrl` paragraph matches code |
| `docs/spec.md` | Section 10.5 after 10.4, before 11 | VERIFIED | Unchanged since previous verification |
| `docs/architecture.md` | "## SES transport" and AWS differences | VERIFIED | Both present; claims match code at HEAD |
| `README.md` | "## Amazon SES", `transport=ses` sample | VERIFIED | Java blocks compile |
| `.env.sample` | Access-key hint naming the guide | VERIFIED | Unchanged |

### Key Link Verification

| From | To | Status | Details |
|------|----|--------|---------|
| guide step 8 `baseUrl` paragraph | spec 10.5 `baseUrl` rules, `SesTransportProvider` | WIRED | Rules at spec line 441 and provider lines 23 to 28, 109, 128, 185 |
| guide step 8 "sample does not read `baseUrl`" | `AccountFile`, `SerialMail.realMailer` | WIRED | No `baseUrl` key in `AccountFile`; `realMailer` passes `null` |
| spec 10.5 error table | `SesTransport` type sets | WIRED | 25 of 25, by script |
| spec 10.5 live status | `11-LIVE-FINDINGS.md` and architecture "Live-confirmed" line | WIRED | Three types plus the request-id header, nothing extra |
| `--dry-run` help text | `SendCommand.run` flow | WIRED | See spot-checks |
| README, architecture | guide, spec 10.5 | WIRED | All relative links resolve |

### Data-Flow Trace (Level 4)

Not applicable. The phase ships documentation only.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Full build at HEAD | `./mvnw -B -ntp verify` (run by the orchestrator today; I did not rerun it, per instruction) | passed, 542 + 71 + 209 tests, 0 failures (reported) | PASS (reported) |
| README java blocks compile | `javac --release 17` per block | 4 of 4 rc 0 | PASS |
| Error table equals code | script over `SesTransport.java` and spec 10.5 | 25 = 25, no difference | PASS |
| New dry-run help sentence matches behaviour | read `SendCommand.java` lines 205 to 265 | In a dry run `mailerFactory` is not called (`accountOk && !dryRun`), so no secret is read and `mailer.validate` (the options and limits check) is skipped. In a real run a factory problem ("account: ...") or a `validate` rejection goes into `problems` and the method returns 2 before the first mail. The sentence is true. | PASS |
| Relative links | script over README, guide, architecture, spec | none broken | PASS |
| Only the named files changed | `git diff 178007c..HEAD --stat` over `morimail/src`, spec, README, `.env.sample` | empty | PASS |

### Probe Execution

Step 7c: SKIPPED. The phase declares no probes.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| DOCS-08 | 12-02 | `docs/ses-setup.md` from an empty AWS account to a sent campaign | SATISFIED | Truth 1; owner live walk-through passed (`12-UAT.md` tests 1 and 2) |
| DOCS-09 | 12-01, 12-03 | Spec, architecture.md and README describe SES, with the error table, the live-status column and the AWS deviations | SATISFIED | Truths 2 and 3; operator read-through passed (`12-UAT.md` test 3) |

Both IDs appear in plan frontmatter (12-02 declares DOCS-08; 12-01 and 12-03 declare DOCS-09). `REQUIREMENTS.md` lines 37, 38, 98 and 99 map both to Phase 12 as Complete. No orphaned requirement.

### Anti-Patterns Found

None. The debt-marker scan (TBD, FIXME, XXX, TODO) over the guide, spec, architecture, README and `.env.sample` found nothing. Review findings WR-01 and IN-01 are deferred to v0.4.0 with a recorded reason (`12-REVIEW-DISPOSITION.md`, 0 open); neither is a debt marker in a phase file.

### Advisory

| # | Finding | Category | Why Advisory |
|---|---------|----------|--------------|
| 1 | WR-01: architecture.md line 103 says dropping `SignatureDoesNotMatch` changes nothing for a caller. True for HTTP 401 and 403 (the IAM page's status), not for a 400, which would map to permanent. | other | Deferred to v0.4.0 by the owner. The sentence is conditioned on the cited 403, and the spec note and the code comment agree with it, so it does not contradict a must-have. No live run saw the type. |

### Human Verification

None open. `12-UAT.md` is complete with 3 of 3 passed and 0 issues; the items are kept as recorded.

### Notes (not blockers)

- **README names 0.3.0, POMs are at 0.4.0-SNAPSHOT.** By design after the 0.3.0 release (tag `v0.3.0`); recorded as skipped (WR-02) in `12-REVIEW-DISPOSITION.md`.
- **Stale-docs risk.** No test reads the docs, so a later code change can make them stale unnoticed. Accepted in the plan. This pass re-checked doc and code agreement at HEAD.
- **Judgment-tier prohibitions.** No violation found: no Confirmed beyond the findings, no request id, account id, key or address outside the allowed examples, no code change in this window beyond one help-text string, nothing published or tagged by this verification. By project rule this is a non-authoritative judge verdict flagged `unverified-prohibition: human review recommended`; it is advisory and does not change the status.
- The build result is the orchestrator's report; I did not rerun `mvn verify`.
- `covered_digest` above was computed at HEAD `7419b4d` with a clean tree (apart from the untracked `.planning/state.json`). Any further change to a covered file makes `verification.status` report `stale` again.

### Gaps Summary

No gaps. The quick task added one accurate `baseUrl` paragraph to the guide and one accurate sentence to the `--dry-run` help; both were checked against the code. The spec error table, architecture page and README still match the code at HEAD. The WR-01 wording issue is recorded as an advisory and tracked for v0.4.0.

---

_Verified: 2026-12-04T11:00:00Z_
_Verifier: Claude (gsd-verifier)_
