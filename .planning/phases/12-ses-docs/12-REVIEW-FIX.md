---
phase: 12-ses-docs
fixed_at: 2026-12-02T00:00:00Z
review_path: .planning/phases/12-ses-docs/12-REVIEW.md
iteration: 1
findings_in_scope: 7
fixed: 6
skipped: 1
status: partial
---

# Phase 12: Code Review Fix Report

**Fixed at:** 2026-12-02
**Source review:** .planning/phases/12-ses-docs/12-REVIEW.md
**Iteration:** 1

**Summary:**
- Findings in scope: 7 (WR-01, WR-02, WR-03, IN-01 to IN-04; WR-02 was excluded by the caller's instruction)
- Fixed: 6
- Skipped: 1

**Verification:** `./mvnw -B -ntp -o verify -q` ran green (exit 0) in the isolated worktree after the last Java edit (IN-04) and again after the report was committed. Every other fix is documentation only. The release-profile Javadoc build was not run; `AccountFile` is a package-private record, so the default Javadoc run does not document it.

## Fixed Issues

### WR-01: Spec section 8 and architecture do not cover the SES account file

**Files modified:** `docs/spec.md`, `docs/architecture.md`
**Commit:** 6d1d9be
**Applied fix:** Spec 8.1 now describes the optional `transport` key (`graph` by default, or `ses`), the SES keys (`region`, `accessKeyId`, `secretAccessKeyEnv`, `sessionTokenEnv`, the last two as environment variable names) and the example file, and names `dev-account-ses.properties` next to the two Graph development files. Spec 8.3 step 1 reads "build the account and the `Mailer` (for Graph with a token provider)". Architecture now says "three" development account files and the hint row also names `secretAccessKeyEnv` and `sessionTokenEnv`. Checked against `AccountFile.read` and `SerialMail.sesMailer`/`unsetVariable`. Spec section 11 is untouched.

### WR-03: Error-type source order is not a plain fall-through

**Files modified:** `docs/spec.md`, `docs/architecture.md`
**Commit:** fb7b362
**Applied fix:** Spec 10.5 and the architecture "Error mapping" paragraph now say that only a blank or missing source falls through to the next, that the first non-blank source is the one used, and that if it is not an identifier after cutting, the answer has no known type and the status decides. This is worded from `SesTransport.errorType`, which filters a blank header and a blank `__type` and `code`, but does not fall through on a non-blank value that fails the identifier pattern. (The review's example of a header holding only a URL is a non-blank value, which gives status-class mapping; a header that is blank does fall through to the body.)

### IN-01: `ses-setup.md` step 8 `cp -r` nests the folder when the target exists

**Files modified:** `docs/ses-setup.md`
**Commit:** 4d1f9c5
**Applied fix:** The command now has `test ! -e ~/morimail-campaigns/first-test &&` before `cp -r`, and a paragraph explains that the target must not exist yet and what to do otherwise. The same command in `docs/entra-setup.md:151` has the same weakness; it is outside this finding and was left unchanged.

### IN-02: Spec section 4 sentence lost a comma

**Files modified:** `docs/spec.md`
**Commit:** 8a69779
**Applied fix:** "...its own Maven module and artifact in this repository, depends on `morimail`, and registers through `ServiceLoader`."

### IN-03: Public architecture page cites internal planning IDs

**Files modified:** `docs/architecture.md`
**Commit:** d4b5e3d
**Applied fix:** "requirement SES-07 was aligned with it" became "the written requirement that other 4xx statuses are permanent was changed to match"; "(Plans 10-01 to 10-03)" became "(the first research pass for the SES transport)". Two older IDs of the same kind on the same page were also replaced: "This narrows GRAPH-08" became "This narrows the earlier requirement that the message carry Graph's error text", and "(D-02)" was dropped. `SESF-02` does not appear in `docs/`. The A1 to A8 labels stay, since the page explains them. `SES-07` also remains in two Java comments in `SesTransport.java`; the instruction limited this fix to `docs/architecture.md`.

### IN-04: `AccountFile` javadoc contradicts the setup guide

**Files modified:** `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java`
**Commit:** 86d5b29
**Applied fix:** Javadoc only. It now says keys of the other transport are not used, but their `${NAME}` references are still expanded, so an unset variable there is still a problem. Confirmed against `AccountFile.value`, which expands every key, and against `read`, which returns null on an unresolved reference. No behavior changed.

## Skipped Issues

### WR-02: README coordinates point at 0.3.0, which does not exist yet

**File:** `README.md:17`, `README.md:156`, `README.md:20`
**Reason:** by design. Decision D-14 in `12-CONTEXT.md`: the README is written as 0.3.0 ahead of the release, and the owner releases next. README coordinates were not changed.
**Original issue:** The root POM is `0.3.0-SNAPSHOT`, so the README snippets name an artifact that does not resolve until the owner releases, and no sentence says 0.3.0 is unreleased.

---

_Fixed: 2026-12-02_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
