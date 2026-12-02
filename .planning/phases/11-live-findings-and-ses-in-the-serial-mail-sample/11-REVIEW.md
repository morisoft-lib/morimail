---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
reviewed: 2026-12-02T00:00:00Z
depth: standard
files_reviewed: 5
files_reviewed_list:
  - .env.sample
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
findings:
  critical: 0
  warning: 0
  info: 3
  total: 3
  necessity: 1
status: issues_found
---

# Phase 11: Code Review Report

**Reviewed:** 2026-12-02
**Depth:** standard
**Files Reviewed:** 5
**Status:** issues_found

## Summary

Incremental re-review of the change since 6f7d8b5 (16 insertions, 5 deletions), with each file read in full. The change adds `-h/--help` (`usageHelp = true`) to `SerialMail` and `SendCommand`, rewrites the SES error-table comment, adjusts the `AccountFile` Javadoc and changes one `.env.sample` hint. Every code path in the diff checks out:

- **Help options:** picocli skips required-option validation for `usageHelp` options, so `send --help` works without `--account` and `--campaign`. `SendCommandHelpTest` covers both `send --help` and `--help` (exit 0, usage on stdout, stderr empty). `-h` clashes with no existing option.
- **`.env.sample` hint:** `docs/ses-setup.md` exists, and its step 4 covers the IAM user and the access key (sub-steps (b) and (c)). The reference resolves.
- **`AccountFile` Javadoc:** it now matches the code. `read` calls `value(...)` for every key, so `${NAME}` references of the other transport are still expanded, and an unset variable still returns null. This closes the documentation half of the earlier WR-01. The behavior is unchanged and is now stated, not hidden.
- **`SesTransport`:** the diff is comment-only. The error sets are unchanged and still match `SesErrorMappingTest`.
- **Earlier WR-02 (SES retry after an ambiguous network failure):** the code is unchanged (`SesTransport.java:379-381` still reports an I/O failure as transient). `docs/ses-setup.md:155` and `:245` now state the at-least-once behavior. I treat it as a documented trade-off and raise nothing new.

No bugs, security issues or secrets found. Three minor items remain.

## Info

### IN-01: Speculative SES error names are kept "as a precaution"

**Category:** necessity
**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:87-93`
**Issue:** The new comment says `SignatureDoesNotMatch` and `IncompleteSignatureException` are not on the AWS pages and were not seen live, and that they are "kept as a precaution". That means there is no evidence either name is ever returned by SES. The repo shows no live occurrence either: the only observed signature error is `InvalidSignatureException`, from the 2026-12-01 live run. A wrong secret is already mapped to auth-required through that name, and an unknown name presumably falls through to a default mapping, so removing the two names would not lose the main case. This rests on judgment. `SignatureDoesNotMatch` is a real SigV4 error name in other AWS services, so it may be harmless. Rule 0 ("build less") argues for dropping names with no evidence, or for confirming them in the owner's next live run.
**Fix:** Keep the names only if the owner wants the precaution. Otherwise delete the two entries from `AUTH_TYPES` together with their `Arguments.of` rows at `SesErrorMappingTest.java:117,119`.

### IN-02: The signature-name comment counts are hard to follow

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:82-88`
**Issue:** The comment says "except for three signature names" and then "Where the four signature names come from". Both counts are correct (four names, three of them off-page), but a reader has to work this out. The comment also holds dated facts (live run of 2026-12-01) that will go stale.
**Fix:** Say it once, for example: "Four signature names are in the table; only IncompleteSignature is on the AWS pages."

### IN-03: The `help` fields are written by picocli and never read

**File:** `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java:26-27`, `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java:60-61`
**Issue:** `boolean help` exists only so picocli has a field to bind. In `SerialMail` it sits above the static constants, which breaks the usual order of constants, then fields. Both fields are package-private and unread, so a lint pass may flag them. This is picocli's documented pattern, so it is not a defect.
**Fix:** Optional: move the `SerialMail` field below the constants and add a short comment such as `// set by picocli for --help; never read`.

---

_Reviewed: 2026-12-02_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
