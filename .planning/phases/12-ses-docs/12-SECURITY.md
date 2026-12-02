---
phase: "12"
slug: "ses-docs"
status: verified
# threats_open = count of OPEN threats at or above workflow.security_block_on severity (the blocking gate)
threats_open: 0
asvs_level: 1
created: "2026-12-02"
---

# Phase 12 — Security

> Per-phase security contract: threat register, accepted risks, and audit trail.

---

## Trust Boundaries

| Boundary | Description | Data Crossing |
|----------|-------------|---------------|
| planning files to the public repository | evidence from 11-LIVE-FINDINGS.md (holds one real request id) is reworded into permanent public docs | live-test evidence (request id: sensitive, must not cross) |
| docs to operators | operators act on the error table (stop, retry, fix credentials) | operator guidance (integrity) |
| guide to the owner's AWS account | the owner creates IAM users, keys and policies by following the guide | IAM policy scope |
| owner's secrets to the shell and files | the guide says where the secret access key and session token go | AWS secret access key, session token (secret) |
| guide / README to the public repository and consumers | permanent public files; readers copy the example's credential handling | example values only |

---

## Threat Register

| Threat ID | Category | Component | Severity | Disposition | Mitigation | Status |
|-----------|----------|-----------|----------|-------------|------------|--------|
| T-12-01 | Information disclosure | docs/spec.md, docs/architecture.md | high | mitigate | No request id value in either file (only the header name `x-amzn-RequestId`); hygiene grep finds no non-zero GUID, foreign key id, 12-digit number other than placeholders, foreign ARN, secret, outside address or home path | closed |
| T-12-02 | Tampering | spec 10.5 error table | medium | mitigate | Exactly three SES types read Confirmed (spec.md:485, 486, 497: `UnrecognizedClientException`, `InvalidSignatureException`, `MessageRejected`), matching `AUTH_TYPES` / `PERMANENT_TYPES` in SesTransport.java:92, 97 | closed |
| T-12-03 | Information disclosure | secret handling in docs/ses-setup.md | high | mitigate | `read -rs MAIL_SES_SECRET_ACCESS_KEY && export ...` (ses-setup.md:120); session token read the same way (:125); "the secret access key is never written into any file", files with real values stay outside the repository (:13, :111, :183) | closed |
| T-12-04 | Elevation of privilege | IAM policy and user in docs/ses-setup.md | medium | mitigate | Policy grants only `ses:SendEmail` on one identity ARN (ses-setup.md:86-87); no wildcard resource or action; delete-key instruction (:111) | closed |
| T-12-05 | Information disclosure | docs/ses-setup.md, .env.sample | high | mitigate | Hygiene grep clean on both files; only hosts in the guide are docs.aws.amazon.com; .env.sample secret, key and token variables are empty (example key id only in a comment) | closed |
| T-12-06 | Spoofing | long-term IAM user key | low | accept | See accepted risks AR-12-01 | closed |
| T-12-07 | Information disclosure | README.md and the four other changed files | high | mitigate | README example reads the secret via `System.getenv` (README.md:89), holds only `AKIAIOSFODNN7EXAMPLE` (:88); hygiene grep clean over all five files | closed |
| T-12-08 | Information disclosure | consumer code copied from README | medium | mitigate | No hard-coded secret; README.md:108 says to set the variable first and names the `NullPointerException` an unset variable causes | closed |
| T-12-09 | Repudiation | README states 0.3.0 before release | low | accept | See accepted risks AR-12-02 | closed |
| T-12-SC | Tampering | npm/pip/cargo/Maven installs | low | accept | See accepted risks AR-12-03 | closed |

*Status: open · closed · open — below high threshold (non-blocking)*
*Severity: critical > high > medium > low — only open threats at or above workflow.security_block_on count toward threats_open*
*Disposition: mitigate (implementation required) · accept (documented risk) · transfer (third-party)*

---

## Accepted Risks Log

| Risk ID | Threat Ref | Rationale | Accepted By | Date |
|---------|------------|-----------|-------------|------|
| AR-12-01 | T-12-06 | Owner decision D-09: the guide uses a long-term IAM user key; it states AWS's recommendation of temporary credentials, explains how to use them with the sample, and says to delete the key when no longer needed | owner (D-09) | 2026-12-02 |
| AR-12-02 | T-12-09 | Owner decision D-14: the README names 0.3.0 so it is correct on release day, as for 0.2.0; the phase tagged, deployed and pushed nothing | owner (D-14) | 2026-12-02 |
| AR-12-03 | T-12-SC | No package, plugin or version was added or changed in this docs-only phase | plan-time disposition | 2026-12-02 |

*Accepted risks do not resurface in future audit runs.*

---

## Security Audit Trail

| Audit Date | Threats Total | Closed | Open | Run By |
|------------|---------------|--------|------|--------|
| 2026-12-02 | 10 | 10 | 0 | /gsd-secure-phase (L1 grep verification, auditor skipped by short-circuit rule) |

---

## Sign-Off

- [x] All threats have a disposition (mitigate / accept / transfer)
- [x] Accepted risks documented in Accepted Risks Log
- [x] `threats_open: 0` confirmed
- [x] `status: verified` set in frontmatter

**Approval:** verified 2026-12-02
