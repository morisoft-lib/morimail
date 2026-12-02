---
phase: 12-ses-docs
verified: 2026-12-02T06:05:00Z
status: human_needed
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
covered_digest: "v4:sha256:66d7e3e5b579da71a983cc7c186c62a0613b1e18882deab9afe2d7338318ad38"
behavior_unverified: 0
overrides_applied: 0
re_verification: false
human_verification:
  - test: "Follow docs/ses-setup.md from an empty AWS account, steps 1 to 9, with a real domain, a real IAM user and the sandbox or production access"
    expected: "Each console path exists (labels may differ a little). The identity reaches Verified with DKIM Successful. The policy with only ses:SendEmail on the domain identity ARN lets newsletter@<your domain> send. Step 9(c) ends with 'accepted 1, skipped 0, failed 0' and the mail arrives. Step 9(d) sends the rest. Step 9(e), the identical command, prints 'accepted 0, skipped <rows>, failed 0' and sends nothing."
    why_human: "Needs a real AWS account and sends real mail; the project rule forbids both for Claude. The guide's own 'Not yet verified live' list names the open items: the domain-ARN-only policy, no configuration-set ARN needed under a default set, AccessDeniedException as the answer for a missing permission, temporary credentials, production access, and the console paths as a whole."
  - test: "Set a default configuration set on the identity (guide step 6), then repeat step 9(c)"
    expected: "The send still succeeds with the step 4 policy. If it fails with AccessDeniedException, the guide's advice to add the configuration-set ARN to the policy is right, and the 'not verified' note can be dropped."
    why_human: "AWS documents no rule for what a default configuration set needs in the policy; only a live send settles it."
  - test: "Read docs/ses-setup.md, spec 10.5 and the README SES section once as an operator"
    expected: "The wording is clear and the order is easy to follow. The 12-01 plan marks this as a human judgment item (D4)."
    why_human: "Gates check presence and consistency with the code, not whether the text reads well."
prohibitions_flagged:
  - statement: "Judgment-tier prohibitions of plans 12-01, 12-02 and 12-03 (no Confirmed beyond 11-LIVE-FINDINGS.md; no request id, account id, key, ARN or address copied into the public docs; no code, test or POM change; no wider IAM policy or root key; no secret on a command line or in a file; no tag, publish or push)"
    verdict: "Non-authoritative LLM-judge verdict: not violated in the files checked. unverified-prohibition: human review recommended."
---

# Phase 12: SES Docs Verification Report

**Phase Goal:** The owner can go from an empty AWS account to a sent SES campaign by following `docs/ses-setup.md`, and the spec, `docs/architecture.md` and the README describe the SES transport as it behaved live.
**Verified:** 2026-12-02T06:05:00Z
**Status:** human_needed
**Re-verification:** No, initial verification

## Goal Achievement

The documents exist, are substantive, agree with the code, and every offline-checkable claim held. The end-to-end claim "empty AWS account to sent campaign" can only be proven live, so it is listed under Human Verification and not counted as a failure.

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | `docs/ses-setup.md` goes from an empty AWS account to a campaign whose second run sends nothing, in the order region, identity, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set, at-least-once and daily-quota notes. The IAM actions and resource format come from the current AWS page. All example values are AWS documented examples or example.com | VERIFIED (offline) | The file has 262 lines. Its level-2 headings are, in order: Before you start; 1. Choose the region; 2. Verify the sending identity; 3. The sandbox and production access; 4. A minimal IAM policy, user and access key; 5. Credentials for the sample; 6. Optional: a default configuration set; 7. Daily quota and at-least-once delivery; 8. Fill in account-ses.properties; 9. Verify with the sample; Not yet verified live. The policy is `ses:SendEmail` on `arn:aws:ses:eu-central-1:123456789012:identity/example.com`. I fetched the AWS service-authorization page on 2026-12-02 and it still gives `arn:${Partition}:ses:${Region}:${Account}:identity/${IdentityName}`, as the guide quotes. Hygiene grep over the guide, spec, architecture, README and `.env.sample` found no AWS key or 12-digit number other than `AKIAIOSFODNN7EXAMPLE` and `123456789012`, no address outside example.com and example.org, and no request id. The guide's step 8 copy command and its step 9(b) dry run, run in an isolated HOME, exit 0 and write 5 mails. The strings the guide promises (`accepted N, skipped N, failed N`, `dry run:`), the 30 s wait and the three retries (`DEFAULT_RETRY_WAIT` 30 s, `MAX_ATTEMPTS = 4`), and the exit 3 on `SenderRejectedException` or `AuthRequiredException` match `SendCommand.java`. The live part, a real second run that sends nothing, is a human item. |
| 2 | The spec and `docs/architecture.md` describe the SES transport (options, body, limits, error table). The error table has a live-status column from the Phase 11 findings. Both list each deviation from the AWS documentation | VERIFIED | Spec section 10.5 has Options, Call and body, Limits and response headers, Error mapping, Setup guide and Differences from the AWS documentation. The error table has 26 type rows plus 4 fallback rows. I compared the rows with the sets in `SesTransport.java`: 7 transient, 10 auth-required, 2 sender-rejected, 7 permanent, all equal. Exactly `UnrecognizedClientException`, `InvalidSignatureException` and `MessageRejected` read "Confirmed", and `x-amzn-RequestId` is Confirmed in the limits table. That matches `11-LIVE-FINDINGS.md`, with no overclaim. The limits (40,000,000 bytes, 50 recipients, 255/78/78, 90 blocked extensions, timeouts 10 s and 30 s) match the constants in code. The error-type lookup text (first non-blank source decides; a non-identifier gives no type without falling through) matches `SesTransport.errorType`. `docs/architecture.md` has "## SES transport" (A2, A3, A4, A6, A7, A8) and a "Differences from the AWS documentation" list with read dates. Spec section 11 is byte-identical to its text at 59f8bd7. The spec title, status line and sections 1-4, 9 and 12 name SES. The `docs/spec.md` section 8 account-file text was added by the review fix. |
| 3 | The README describes the SES transport with a copyable account example that compiles as written, and its sample section shows `transport=ses` | VERIFIED | I extracted every java block of README.md and compiled them with `javac --release 17` against `morimail/target/classes` and `morimail-html/target/classes`. All four compile, `SesQuickStart` included. The "Amazon SES" section sets `transport("ses")` with `region`, `accessKeyId` and `secretAccessKey` and no `TokenProvider`. The sample section has the `account-ses.properties` dry run, which I ran: exit 0, 5 mails written. README links to `ses-setup.md` and spec 10.5 resolve. |

**Score:** 3/3 truths verified (the live walk-through is routed to Human Verification).

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `docs/ses-setup.md` | Owner guide, 11 level-2 headings in order | VERIFIED | 262 lines, headings in order, no stub text |
| `docs/spec.md` | Section 10.5 | VERIFIED | The heading "### 10.5 Milestone 7: Amazon SES transport, implemented in 0.3.0" sits after 10.4 and before section 11 |
| `docs/architecture.md` | "## SES transport" and AWS differences | VERIFIED | Present, 115 lines, links to spec 10.5 |
| `README.md` | "## Amazon SES", `transport=ses` sample run | VERIFIED | Present, compiles, dry run exits 0 |
| `.env.sample` | Access-key hint that names the guide | VERIFIED | Comment-only change, names `docs/ses-setup.md` step 4 |

### Key Link Verification

| From | To | Status | Details |
|------|----|--------|---------|
| spec 10.5 error table | `SesTransport` type sets | WIRED | All 26 types match, set by set |
| spec 10.5 live status | `11-LIVE-FINDINGS.md` | WIRED | The three Confirmed types and the header match the findings, with no extra Confirmed |
| `ses-setup.md` | `account-ses.properties` | WIRED | The file exists; its keys equal the table in step 8 |
| README | `ses-setup.md`, spec 10.5, architecture.md | WIRED | All relative links resolve (script over README, guide, architecture and spec) |
| architecture.md | spec 10.5 | WIRED | Link, no second copy of the table |
| `.env.sample` | `ses-setup.md` | WIRED | Names step 4 |

### Data-Flow Trace (Level 4)

Not applicable. This phase ships documentation only.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| README java blocks compile | `javac --release 17 -cp morimail/target/classes:morimail-html/target/classes` over the 4 extracted blocks | no errors | PASS |
| README SES dry run | `java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account .../account-ses.properties --campaign .../example-campaign --dry-run --out <scratch>` | exit 0, "dry run: 5 mails written" | PASS |
| Guide step 8 and 9(b) in an empty HOME | the guide's `cp -r` and dry-run commands | exit 0, 5 mails | PASS |
| Offline build | `./mvnw -B -ntp -o verify` | BUILD SUCCESS, 209 tests in the sample module, 0 failures | PASS |

### Probe Execution

Step 7c: SKIPPED. The phase declares no probes.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| DOCS-08 | 12-02 | `docs/ses-setup.md` from an empty AWS account to a sent campaign | SATISFIED offline, live walk-through is a human item | Truth 1 |
| DOCS-09 | 12-01, 12-03 | Spec, architecture.md and README describe SES, with the error table and live-status column and the AWS deviations | SATISFIED | Truths 2 and 3 |

Both phase IDs appear in the plan frontmatter. In `REQUIREMENTS.md` they map to Phase 12. There are no orphaned requirements.

### Anti-Patterns Found

| File | Line | Pattern | Severity | Impact |
|------|------|---------|----------|--------|
| none | - | The debt-marker scan (TBD, FIXME, XXX, TODO) over the guide, spec, architecture and README found nothing | - | - |

### Notes and Warnings (not blockers)

- **README at 0.3.0 while the POM is 0.3.0-SNAPSHOT (WR-02).** The dependency blocks name a version that is not on Maven Central until the owner releases. Accepted by design in D-14 and recorded in `12-REVIEW-DISPOSITION.md`. No ROADMAP criterion constrains the version number.
- **One Java file changed in the phase.** The review fix IN-04 (commit 86d5b29) edited the Javadoc of `AccountFile.java`, a comment-only change that corrects a statement about keys of the other transport. The plan prohibition "MUST NOT change code, tests or POMs" was written for the plans' own tasks, and this edit came later from the review. The diff touches only the comment, and `./mvnw -o verify` is green. I list it here for the owner's information.
- **Judgment-tier prohibitions.** I found no violation (no Confirmed beyond the findings, no request id, account id, key or address outside the allowed examples, no wildcard IAM resource, no root key, no secret on a command line or in a file, section 11 unchanged, no tag or publish). By the project's rule this is a non-authoritative judge verdict, flagged `unverified-prohibition: human review recommended`.
- **Stale-docs risk.** No test reads the docs, so a later code change can make them stale unnoticed. The plan flagged this itself (12-01 assumption). It is accepted.

### Human Verification Required

#### 1. Follow `docs/ses-setup.md` end to end in a real AWS account

**Test:** Starting from an empty AWS account, follow steps 1 to 9. Use a domain you control and a test recipient. Run the guide's own commands from the repository root.
**Expected:** The console paths exist. The identity reaches Verified and DKIM Successful. Step 9(c) prints `accepted 1, skipped 0, failed 0` and the mail arrives. Step 9(d) sends the rest. Step 9(e) prints `accepted 0, skipped <rows>, failed 0` and sends nothing.
**Why human:** It needs a real AWS account and real mail, which Claude must not use.

#### 2. Default configuration set and the IAM policy

**Test:** Do guide step 6, then repeat the single send of step 9(c) with the step 4 policy unchanged.
**Expected:** The send succeeds. If it ends with `AccessDeniedException`, add the configuration-set ARN as the guide says and correct the "not verified" line.
**Why human:** AWS documents no rule for it. The guide lists it under "Not yet verified live".

#### 3. Read the three documents as an operator

**Test:** Read `docs/ses-setup.md`, spec section 10.5 and the README "Amazon SES" section.
**Expected:** The wording is clear and the order is easy to follow.
**Why human:** Presence and consistency are checked here; readability is not.

### Gaps Summary

No gaps. Every must-have that can be checked offline holds against the code, and the offline build is green. The remaining uncertainty is the live walk-through from an empty AWS account, which only the owner can run.

---

_Verified: 2026-12-02T06:05:00Z_
_Verifier: Claude (gsd-verifier)_
