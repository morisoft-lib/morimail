---
phase: "11"
slug: "live-findings-and-ses-in-the-serial-mail-sample"
status: verified
# threats_open = count of OPEN threats at or above workflow.security_block_on severity (the blocking gate)
threats_open: 0
asvs_level: 1
created: "2026-12-01"
---

# Phase 11 — Security

> Per-phase security contract: threat register, accepted risks, and audit trail.

---

## Trust Boundaries

| Boundary | Description | Data Crossing |
|----------|-------------|---------------|
| Owner's sanitised live report to the public repository | 10-UAT.md evidence is copied into the committed 11-LIVE-FINDINGS.md | live-run evidence; must hold only sanitised values |
| Library source to the 0.3.0 release | SesTransport.java ships in the library jar | error mapping and limits behaviour |
| account.properties to AccountFile | operator-written text, including a mistyped transport or a secret pasted into an Env key | configuration, possibly a misplaced secret |
| Process environment to SerialMail to the SES transport options | the only path by which credentials reach the library | AWS secret access key, session token |
| Sample output (stdout, stderr, journal) to terminals, logs and shared reports | everything printed or journaled may be copied elsewhere | must hold no credential or server body text |
| Shipped example/dev files and .env.sample to the public repository | copied by users and permanent in git history | must hold only documented example values |
| A developer's filled-in .env to the repository | .env holds real secrets on the developer's machine only | AWS credentials (secret) |

---

## Threat Register

| Threat ID | Category | Component | Severity | Disposition | Mitigation | Status |
|-----------|----------|-----------|----------|-------------|------------|--------|
| T-11-01 | Information disclosure | 11-LIVE-FINDINGS.md | medium | mitigate | Evidence quotes only sanitised lines ("request-id (present)", lines 29 and 40); grep finds no address outside example.com/example.org, no access key id, no GUID and no home path | closed |
| T-11-02 | Tampering | SesTransport.java (error mapping and limits) | medium | mitigate | `git diff dce6fb1` on SesTransport.java changes comment lines only; SesErrorMappingTest and SesValidateTest unchanged since dce6fb1 and green (48 + 31 tests, 2026-12-01) | closed |
| T-11-03 | Information disclosure | SerialMail.sesMailer and unsetVariable | high | mitigate | `SerialMail.java:124` message names key and variable only, adds a hint when the value is not a variable name, never the value; SesEndToEndTest `secretValueInSecretAccessKeyEnvGetsAHint` and `tokenValueInSessionTokenEnvGetsAHint` assert absence in stdout and stderr | closed |
| T-11-04 | Information disclosure | AccountFile unknown-transport problem | medium | mitigate | Fixed text "key 'transport' must be graph or ses" (`AccountFile.java:103`); `AccountFileTest.unknownTransportStopsPreflightWithoutItsValue` asserts sentinel absent in stdout and stderr | closed |
| T-11-05 | Spoofing / misrouting | AccountFile transport selection | medium | mitigate | Exact `equals("ses")` / `equals("graph")`, absent or blank means graph, anything else is a pre-flight problem (`AccountFile.java:80-103`); `transportValuesAreMatchedExactly`, `transportAbsentOrBlankMeansGraph` | closed |
| T-11-06 | Information disclosure | SesTransportProvider build errors | medium | mitigate | Provider messages name the option key only (`SesTransportProvider.java:79-120`); sample prefixes `account: ` (`SendCommand.java:209`); `SesEndToEndTest.badRegionIsAPreflightProblemWithoutTheValue` asserts the region sentinel is absent | closed |
| T-11-07 | Information disclosure | Journal and stdout of a successful SES run | high | mitigate | `SesEndToEndTest.assertNoCredentials` (line 89) checks stdout, stderr and journal for secret and token after the first run and the rerun (lines 170, 186) | closed |
| T-11-08 | Information disclosure | account-ses.properties, dev-account-ses.properties, .env.sample | high | mitigate | Only AKIAIOSFODNN7EXAMPLE, eu-central-1, example.com/example.org and variable names; every active SES line in .env.sample is empty, examples in comments only; EXAMPLEKEY, AKIDEXAMPLE, IQoJb3JpZ2lu and AQoDYXdz appear outside .planning only in SigV4Test | closed |
| T-11-09 | Information disclosure | Journal, stdout and stderr on the retry and auth-stop paths | high | mitigate | `assertNoCredentials` after the shipped-file, retry and auth-stop runs (lines 215, 256, 302); `authFailureStopsTheRunWithExitThree` asserts "Signature expired" absent from stdout, stderr and journal (lines 284-295) | closed |
| T-11-10 | Repudiation / integrity (double send) | Journal after an auth stop | medium | mitigate | `authFailureStopsTheRunWithExitThree` asserts 3 journal rows (attempted only) and 3 send requests, none for the unsent rows; rerun skip proven by `exampleCampaignIsSentThroughSesOnceAndARerunSendsNothing` | closed |
| T-11-11 | Information disclosure | A developer's .env | medium | accept | See AR-11-01 | closed |
| T-11-SC | Tampering | Maven dependencies and plugins | low | accept | See AR-11-02 | closed |

*Status: open · closed · open — below high threshold (non-blocking)*
*Severity: critical > high > medium > low — only open threats at or above workflow.security_block_on count toward threats_open*
*Disposition: mitigate (implementation required) · accept (documented risk) · transfer (third-party)*

---

## Accepted Risks Log

| Risk ID | Threat Ref | Rationale | Accepted By | Date |
|---------|------------|-----------|-------------|------|
| AR-11-01 | T-11-11 | .env is git-ignored (`.gitignore:45`, confirmed with `git check-ignore`); the .env.sample header says "keep it private (chmod 600 .env)"; protecting the developer's machine is outside the repository | plan 11-03 threat model | 2026-12-01 |
| AR-11-02 | T-11-SC | No package, plugin or version added or changed in this phase; offline verify uses the cached repository | plans 11-01 to 11-03 threat models | 2026-12-01 |

*Accepted risks do not resurface in future audit runs.*

---

## Security Audit Trail

| Audit Date | Threats Total | Closed | Open | Run By |
|------------|---------------|--------|------|--------|
| 2026-12-01 | 12 | 12 | 0 | /gsd-secure-phase (orchestrator, ASVS L1 grep-level plus a run of the four mitigation test classes; auditor skipped per short-circuit rule) |

---

## Sign-Off

- [x] All threats have a disposition (mitigate / accept / transfer)
- [x] Accepted risks documented in Accepted Risks Log
- [x] `threats_open: 0` confirmed
- [x] `status: verified` set in frontmatter

**Approval:** verified 2026-12-01
