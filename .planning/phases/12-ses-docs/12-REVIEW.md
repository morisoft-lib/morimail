---
phase: 12-ses-docs
reviewed: 2026-12-04T00:00:00Z
depth: standard
files_reviewed: 8
files_reviewed_list:
  - docs/architecture.md
  - docs/ses-setup.md
  - docs/spec.md
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java
findings:
  critical: 0
  warning: 0
  info: 1
  total: 1
  necessity: 0
status: issues_found
---

# Phase 12: Code Review Report

**Reviewed:** 2026-12-04
**Depth:** standard (incremental, `git diff 4bada67 HEAD` on the eight files, with the surrounding code read)
**Files Reviewed:** 8
**Status:** issues_found

## Summary

The changes since 4bada67 are small: `SignatureDoesNotMatch` is dropped from the SES auth-required set (code, test, spec table, architecture page, setup guide), the `baseUrl` rule is reworded precisely, the dry-run limits and the throttling source are documented, and the unused `help` fields get a comment. I traced each claim against the code and found no bug and no doc/code mismatch.

- **Dropping `SignatureDoesNotMatch`:** `SesTransport.failure()` (lines 406-433) falls through to the status rule for a type that is in no set. A 403 therefore gives `AuthRequiredException` with the message `HTTP 403, code SignatureDoesNotMatch, ...`, the same as before. The new assertion in `SesErrorMappingTest.unknownTypeFallsBackToStatus` pins exactly that, including the message. The docs now say the same thing (spec table row removed, spec note at line 536, architecture line 103, the "not confirmed live" bullet removed from `ses-setup.md`). A grep finds no stale mention outside `.planning/`.
- **`baseUrl` wording:** "no `//`, no `.` or `..` segment, one trailing slash dropped, port 1 to 65535 checked when the account is built" matches `EMPTY_OR_DOT_SEGMENT` (`//|(^|/)\.{1,2}(/|$)`), `endpointOf()` (one trailing slash dropped) and `secureOrLoopback()` (`port == 0 || port > 65535`). `SesTransportProvider` Javadoc, spec and architecture page agree.
- **Dry-run paragraph in `ses-setup.md`:** `SendCommand` builds the mailer and runs `mailer.validate` only under `accountOk && !dryRun` (lines 209 and 222). A problem there goes into `problems` and ends with exit 2 before any send (lines 247-253). The new paragraph is accurate.
- **`help` field comments:** comment-only changes, and moving the field below the constants in `SerialMail` changes no behaviour.

One thing I could not check here: the quotation from the AWS sending-quota page ("drops the message and doesn't attempt to redeliver it") and the "read 2026-12-02" claims cannot be checked offline. I took them as written.

## Info

### IN-01: Planning IDs left in public source comments

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:82` (also `:401`; `morimail-sample-serial/.../SendCommand.java:315` has `CLI-17`)
**Issue:** The comments cite `SES-07`, `D-06` and `CLI-17` without saying what they are. The previous review round replaced these terms in `docs/architecture.md` with plain wording, but the Java comments still carry them. A reader of the public repository cannot resolve them, because they point into `.planning/`. This is a quality issue only; no behaviour is affected.
**Fix:** Say what the ID stands for, or drop it. For example, in `SesTransport.java:82`: "The error table of the SES transport (spec section on SES error mapping)." In line 401, "SES-07 names this exception..." becomes "the spec's SES error mapping names this exception...".

---

_Reviewed: 2026-12-04_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
