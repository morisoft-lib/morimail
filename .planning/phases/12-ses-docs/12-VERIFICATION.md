---
phase: 12-ses-docs
verified: 2026-12-02T07:45:00Z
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
  - "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
  - "morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java"
covered_digest: "v4:sha256:f35e2adb83d5766b7909f3ef3991af74c5aa2a3eaf079b70fb2271ae63f33922"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: human_needed
  previous_score: 3/3
  gaps_closed: []
  gaps_remaining: []
  regressions: []
human_verification:
  - test: "Follow docs/ses-setup.md from an empty AWS account, steps 1 to 9, with a real domain, a real IAM user and the sandbox or production access"
    expected: "Each console path exists (labels may differ a little). The identity reaches Verified with DKIM Successful. The policy with only ses:SendEmail on the domain identity ARN lets newsletter@<your domain> send. Step 9(c) ends with 'accepted 1, skipped 0, failed 0' and the mail arrives. Step 9(d) sends the rest. Step 9(e), the identical command, prints 'accepted 0, skipped <rows>, failed 0' and sends nothing."
    why_human: "Needs a real AWS account and sends real mail; the project rule forbids both for Claude. The guide's own 'Not yet verified live' list names the open items: the domain-ARN-only policy, no configuration-set ARN needed under a default set, AccessDeniedException as the answer for a missing permission, temporary credentials, production access, and the console paths as a whole."
    uat_result: "pending (12-UAT.md test 1)"
  - test: "Set a default configuration set on the identity (guide step 6), then repeat step 9(c)"
    expected: "The send still succeeds with the step 4 policy. If it fails with AccessDeniedException, the guide's advice to add the configuration-set ARN to the policy is right, and the 'not verified' note can be dropped."
    why_human: "AWS documents no rule for what a default configuration set needs in the policy; only a live send settles it."
    uat_result: "pending (12-UAT.md test 2)"
  - test: "Read docs/ses-setup.md, spec 10.5 and the README SES section once as an operator"
    expected: "The wording is clear and the order is easy to follow. The 12-01 plan marks this as a human judgment item (D4)."
    why_human: "Gates check presence and consistency with the code, not whether the text reads well."
    uat_result: "pending (12-UAT.md test 3)"
prohibitions_flagged:
  - statement: "Judgment-tier prohibitions of plans 12-01, 12-02 and 12-03 (no Confirmed beyond 11-LIVE-FINDINGS.md; no request id, account id, key, ARN or address copied into the public docs; no code, test or POM change; no wider IAM policy or root key; no secret on a command line or in a file; no tag, publish or push)"
    verdict: "Non-authoritative LLM-judge verdict: not violated in the files checked. unverified-prohibition: human review recommended."
---

# Phase 12: SES Docs Verification Report

**Phase Goal:** The owner can go from an empty AWS account to a sent SES campaign by following `docs/ses-setup.md`, and the spec, `docs/architecture.md` and the README describe the SES transport as it behaved live.
**Verified:** 2026-12-02T07:45:00Z
**Status:** human_needed
**Re-verification:** Yes. The earlier report (06:05Z) went stale because covered files changed afterwards. The earlier report had no `gaps:` section, so every truth was checked again in full, not as a quick regression pass.

## What changed since the previous report

Commits after that report that touch covered files:

- Phase 10 review fixes (945aee2, 0a69bf7, 87e6f5f, 787c7aa): `SesTransportProvider` now refuses a `baseUrl` port outside 1 to 65535, a percent sign or any character outside `[A-Za-z0-9._~/-]` in the path, a `//` and a `.` or `..` segment. These rules were added to spec 10.5 and architecture A8.
- The Phase 12 re-review (4bada67) found two Info items. They were fixed in 6b2385c (internal terms replaced in `docs/architecture.md`; the A8 sentence split so each rule has its own reason) and 024645f (spec and `SesTransportProvider` Javadoc: "no `//`, one trailing slash dropped" replaces "no empty segments"). Dispositions are in `12-REVIEW-DISPOSITION.md`.
- A comment-only edit to `SesTransport.java` (the origin of the four signature names), made in Phase 10.

I rechecked that the docs still match the code after all of these. They do (see Truth 2 and the Behavioral Spot-Checks).

## Goal Achievement

The documents exist, are substantive, agree with the code, and every offline-checkable claim held. The end-to-end claim "empty AWS account to sent campaign" can only be proven live, so it stays under Human Verification. It is not a failure.

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | `docs/ses-setup.md` goes from an empty AWS account to a campaign whose second run sends nothing, in the order region, identity, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set, daily-quota and at-least-once notes. IAM actions and resource format come from the current AWS page. Every example value is an AWS documented example or example.com | VERIFIED (offline) | I read the whole 262-line guide. The level-2 headings, in order: Before you start; 1. Choose the region; 2. Verify the sending identity; 3. The sandbox and production access; 4. A minimal IAM policy, user and access key; 5. Credentials for the sample; 6. Optional: a default configuration set; 7. Daily quota and at-least-once delivery; 8. Fill in account-ses.properties; 9. Verify with the sample; Not yet verified live. The policy is `ses:SendEmail` on `arn:aws:ses:eu-central-1:123456789012:identity/example.com`, the format is quoted from the AWS service-authorization page with URL and read date 2026-12-02, with no wildcard resource and no root key. The secret is read with `read -rs` into `MAIL_SES_SECRET_ACCESS_KEY`, never on a command line or in a file. Hygiene grep over guide, spec, architecture, README and `.env.sample`: the only AWS key is `AKIAIOSFODNN7EXAMPLE`, the only 12-digit numbers are `123456789012` and the zero placeholder `000000000000`, the only addresses are example.com and example.org plus the maintainer identity, no request id or other UUID. Strings the guide promises match `SendCommand.java`: `accepted N, skipped N, failed N` (line 145), `dry run: N mails written to` (line 343), `DEFAULT_RETRY_WAIT` 30 s (line 100), `MAX_ATTEMPTS = 4` (line 104). The step 8 copy command and step 9(b) dry run, run against a copy of the example campaign with the secret variable unset and an isolated HOME, exit 0 and write 5 mails. The live part (a real second run that sends nothing) is a human item. |
| 2 | The spec and `docs/architecture.md` describe the SES transport (options, body, limits, error table). The error table has a live-status column from the Phase 11 findings. Both list each deviation from the AWS documentation | VERIFIED | Spec 10.5 has Options, Call and body, Limits and response headers, Error mapping, Setup guide, and Differences from the AWS documentation. I parsed the error table against the four `*_TYPES` sets in `SesTransport.java` with a script: 26 types in the code, 26 in the table, none missing, none extra, every exception name equal. Exactly `UnrecognizedClientException`, `InvalidSignatureException` and `MessageRejected` read "Confirmed", and `x-amzn-RequestId` is Confirmed in the limits table. That equals the live-confirmed rows of `11-LIVE-FINDINGS.md` with no overclaim. Limits match the code constants: `MAX_MESSAGE_BYTES` 40,000,000, `MAX_RECIPIENTS` 50, `MAX_FILE_NAME` 255, `MAX_TYPE_OR_ID` 78, 90 blocked extensions, connect timeout 10 s, request timeout 30 s. **The new `baseUrl` rules** in spec 10.5 (line 441) and architecture A8 match `SesTransportProvider.secureOrLoopback`: port `0` or above `65535` refused, path limited to `[A-Za-z0-9._~/-]`, `//` and `.` or `..` segments refused, query, fragment and user info refused, http for `localhost`, `127.0.0.1` and `[::1]` only. "One trailing slash is dropped" matches `SesTransport.endpointOf`. The reason sentences in A8 match the Javadoc of `secureOrLoopback` (port range: the JDK client would fail on the first send; path rules: the signed path must equal the wire path). I confirmed the behavior by building accounts: port 70000 refused, `https://example.org/a/` accepted, `https://example.org/a//b` refused, a null secret gives `NullPointerException`. The error-type lookup text (first non-blank source decides, no fall-through after a non-identifier) matches the review's reading of `SesTransport.errorType`. Spec 8.1 and 8.3 and architecture 8.1 on the SES account file match `AccountFile` (`transport` defaults to `graph` when absent or blank; for `ses` `account.id`, `from`, `region`, `accessKeyId`, `secretAccessKeyEnv` are required and `sessionTokenEnv` is optional; any other value is a pre-flight problem). The `AccountFile` Javadoc now agrees with guide step 8. Architecture has "## SES transport" (A2, A4, A6, A7, A8, HTTP/1.1, bare recipients, `Retry-After`, the size estimate, A3, mapping rule, link to spec 10.5 without a second table) and "## Differences from the AWS documentation" with read dates (A1 partly live, A5 settled, plus the findings of 2026-12-02). Spec 10.5's "Differences" list is shorter than the architecture list: it carries the Phase 10 and 11 deviations and points to the architecture page for evidence, as the criterion asks ("found in Phases 10 and 11"). Spec section 11 is byte-identical to its text at 59f8bd7. |
| 3 | The README describes the SES transport with a copyable account example that compiles as written, and its sample section shows `transport=ses` | VERIFIED | I extracted all four java blocks of README.md and compiled each with `javac --release 17` against `morimail/target/classes` and `morimail-html/target/classes`: all four, `SesQuickStart` included, exit 0. `SesQuickStart` sets `transport("ses")` with `region`, `accessKeyId` and `secretAccessKey` (from `MAIL_SES_SECRET_ACCESS_KEY`) and no `TokenProvider`. I ran the account-building part with a dummy secret (no network): it builds a `Mailer`. The README intro names both transports and both guides. "## Amazon SES" exists. The sample section shows the `account-ses.properties` dry run (exit 0, 5 mails, run by me). "What morimail is not" has 3 "On Graph" and 3 "On SES" bullets. "Delivery semantics" says "The SES transport sends once and never retries." Version is 0.3.0 in both dependency blocks and no older number is left. All relative links in README, guide, architecture and spec resolve (script). |

**Score:** 3/3 truths verified (the live walk-through is routed to Human Verification).

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `docs/ses-setup.md` | Owner guide, 11 level-2 headings in order | VERIFIED | 262 lines, headings in order, no stub text |
| `docs/spec.md` | Section 10.5 after 10.4 and before 11 | VERIFIED | Heading at line 430, section 11 at line 542 |
| `docs/architecture.md` | "## SES transport" and the AWS differences | VERIFIED | Both present; links to spec 10.5 |
| `README.md` | "## Amazon SES", `transport=ses` sample run | VERIFIED | Present, compiles, dry run exits 0 |
| `.env.sample` | Access-key hint naming the guide | VERIFIED | Comment-only change; AWS example key only |

### Key Link Verification

| From | To | Status | Details |
|------|----|--------|---------|
| spec 10.5 error table | `SesTransport` type sets | WIRED | 26 of 26, by script |
| spec 10.5 live status | `11-LIVE-FINDINGS.md` | WIRED | Three Confirmed types and the header; nothing extra |
| spec 10.5 and architecture A8 `baseUrl` rules | `SesTransportProvider.secureOrLoopback`, `SesTransport.endpointOf` | WIRED | Rule by rule, plus behavior check |
| spec 8.1/8.3, architecture 8.1, guide step 8 | `AccountFile`, `SerialMail` | WIRED | Keys, defaults and required keys equal |
| `ses-setup.md` | `account-ses.properties` | WIRED | The file exists; its keys equal the step 8 table; dry run passes |
| README | guide, spec 10.5, architecture | WIRED | All relative links resolve |
| architecture | spec 10.5 | WIRED | Link, no second copy of the table |
| `.env.sample` | guide | WIRED | Names step 4 |

### Data-Flow Trace (Level 4)

Not applicable. The phase ships documentation only.

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Offline build | `./mvnw -B -ntp -q -o verify` | exit 0 (about 36 s) | PASS |
| README java blocks compile | `javac --release 17 -cp morimail/target/classes:morimail-html/target/classes` over the 4 blocks | rc 0 for each | PASS |
| SES account from the README builds; documented `baseUrl` rules | scratch class against `morimail/target/classes`, dummy secret, no network | builds; null secret gives NPE; port 70000 refused; trailing slash accepted; `//` refused | PASS |
| SES dry run as in README and guide step 9(b) | `java -jar morimail-sample-serial/target/morimail-sample-serial-0.3.0-SNAPSHOT.jar send --account <copy>/account-ses.properties --campaign <copy> --dry-run --out <scratch>` with the secret variable unset | exit 0, "dry run: 5 mails written" | PASS |
| Error table equals code | script over `SesTransport.java` and spec 10.5 | 26 = 26, no difference | PASS |
| Section 11 of the spec unchanged | diff against `59f8bd7` | identical | PASS |
| Repository stays clean | `git status` after the checks | only the untracked `.planning/state.json` (not mine) | PASS |

### Probe Execution

Step 7c: SKIPPED. The phase declares no probes.

### Requirements Coverage

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| DOCS-08 | 12-02 | `docs/ses-setup.md` from an empty AWS account to a sent campaign | SATISFIED offline; the live walk-through is a human item | Truth 1 |
| DOCS-09 | 12-01, 12-03 | Spec, architecture.md and README describe SES, with the error table, the live-status column and the AWS deviations | SATISFIED | Truths 2 and 3 |

Both IDs appear in the plan frontmatter (12-02 and 12-01, 12-03) and `REQUIREMENTS.md` maps both to Phase 12 (marked complete). No orphaned requirement.

### Anti-Patterns Found

| File | Line | Pattern | Severity | Impact |
|------|------|---------|----------|--------|
| none | - | The scan for TBD, FIXME, XXX and TODO over guide, spec, architecture, README and `.env.sample` found nothing. A scan for leftover internal IDs (`G-07`, "STOP report", `D-0x`, `SES-0x`, "Plans 10-") found nothing, so the two re-review Info items are fixed in the files. | - | - |

### Notes and Warnings (not blockers)

- **README at 0.3.0 while the POM is 0.3.0-SNAPSHOT (WR-02).** The dependency blocks name a version that is not on Maven Central until the owner releases it. Accepted by design (D-14); recorded in `12-REVIEW-DISPOSITION.md`.
- **Two comment-only Java edits came from Phase 12 review fixes.** 86d5b29 changed the Javadoc of `AccountFile.java`, and 024645f the Javadoc of `SesTransportProvider.java`. The plan prohibition "MUST NOT change code, tests or POMs" was written for the plans' own tasks. I read both diffs: comments only, and the offline build is green. For the owner's information. The other code and test changes since 59f8bd7 belong to Phase 10 review fixes, not to this phase.
- **Judgment-tier prohibitions.** I found no violation: no Confirmed beyond the findings, no request id, account id, key or address outside the allowed examples, no wildcard IAM resource, no root key, no secret on a command line or in a file, section 11 unchanged, no tag or publish, commits authored as Stephan Wald. By project rule this is a non-authoritative judge verdict, flagged `unverified-prohibition: human review recommended`.
- **Stale-docs risk.** No test reads the docs, so a later code change can make them stale unnoticed. This very re-verification exists because it happened once. The plan flagged the assumption itself and it is accepted.

### Human Verification Required

These items are carried over unchanged from the previous report and from `12-UAT.md` (status testing, 3 tests, all `[pending]`; none was run, so nothing is dropped and nothing is marked passed).

#### 1. Follow `docs/ses-setup.md` end to end in a real AWS account (UAT test 1)

**Test:** Starting from an empty AWS account, follow steps 1 to 9 with a domain you control and a test recipient. Run the guide's own commands from the repository root.
**Expected:** The console paths exist. The identity reaches Verified and DKIM Successful. The `ses:SendEmail`-only policy on the domain identity ARN lets `newsletter@<your domain>` send. Step 9(c) prints `accepted 1, skipped 0, failed 0` and the mail arrives. Step 9(d) sends the rest. Step 9(e) prints `accepted 0, skipped <rows>, failed 0` and sends nothing.
**Why human:** It needs a real AWS account and real mail, which Claude must not use. The guide's "Not yet verified live" section lists the open items.

#### 2. Default configuration set and the IAM policy (UAT test 2)

**Test:** Do guide step 6, then repeat the single send of step 9(c) with the step 4 policy unchanged.
**Expected:** The send succeeds. If it ends with `AccessDeniedException`, add the configuration-set ARN as the guide says and drop the "not verified" line.
**Why human:** AWS documents no rule for it; only a live send settles it.

#### 3. Read the three documents as an operator (UAT test 3)

**Test:** Read `docs/ses-setup.md`, spec section 10.5 and the README "Amazon SES" section.
**Expected:** The wording is clear and the order is easy to follow.
**Why human:** Presence and consistency are checked here; readability is not. The text was also changed after the last operator read (the review fixes IN-01 and IN-02 reworded A8 and two architecture rows), so a fresh read is worthwhile.

### Gaps Summary

No gaps. Every must-have that can be checked offline holds against the code at the current HEAD, including the `baseUrl` validation rules added after the earlier report, the SES account-file keys and the error table. The offline build is green. The remaining uncertainty is the live walk-through from an empty AWS account, which only the owner can run.

---

_Verified: 2026-12-02T07:45:00Z_
_Verifier: Claude (gsd-verifier)_
