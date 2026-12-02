---
phase: 12-ses-docs
reviewed: 2026-12-02T00:00:00Z
depth: standard
files_reviewed: 5
files_reviewed_list:
  - docs/spec.md
  - docs/architecture.md
  - docs/ses-setup.md
  - README.md
  - .env.sample
findings:
  critical: 0
  warning: 3
  info: 4
  total: 7
  necessity: 0
status: issues_found
---

# Phase 12: Code Review Report

**Reviewed:** 2026-12-02
**Depth:** standard
**Files Reviewed:** 5
**Status:** issues_found

## Summary

Documentation-only phase. I reviewed the diff since 59f8bd7 and checked the claims against `SesTransport`, `SesTransportProvider`, `MailAccount`, and the sample (`AccountFile`, `SerialMail`, `SendCommand`) plus the example and dev account files and `LiveSesTest`.

Verified as correct:
- Option keys and their rules.
- Error-type sets and the status fallback, including the 401/403 to `AuthRequiredException` rule.
- The 40,000,000-byte, 50-recipient, 255/78/78-char and 90-extension limits.
- Retry behaviour: 30 s wait, three retries, about 90 s per row.
- Exit codes.
- The `--rate` default.
- Env var names (`MORIMAIL_DEV_SES_*`, `MAIL_SES_*`) and account-file keys.
- Relative links.
- The README SES snippet: it compiles against the `MailAccount` builder, and the `Map.copyOf` NPE note is right.

Public-repo hygiene is clean. The only account id and key id are `123456789012` and `AKIAIOSFODNN7EXAMPLE`, and the only addresses are `example.com` and `example.org`.

No blockers. The defects are places where the binding spec and architecture page were not brought up to date with the SES sample behaviour, a README coordinate that cannot resolve yet, and a few wording problems.

## Warnings

### WR-01: Spec section 8 and architecture section 8.1 do not cover the SES account file, and say "two" development account files

**File:** `docs/spec.md:287-306` (section 8.1, 8.3 step 1); `docs/architecture.md:43`
**Issue:** The sample now accepts `transport=ses` with the keys `region`, `accessKeyId`, `secretAccessKeyEnv` and `sessionTokenEnv` (`AccountFile.java`, `SerialMail.sesMailer`). It also ships `example-campaign/account-ses.properties` and `dev-account-ses.properties`. The spec is declared binding, and the diff touched sections 1 to 4, 9 and 10.5 but not 8. These problems remain:
- Section 8.1 still documents only the Graph keys, shows an Entra-only example, and says the `${NAME}` development files are `dev-account.properties` and `dev-account-secret.properties`.
- Section 8.3 step 1 still says "build the token provider".
- Architecture row §8.1 (`${NAME}`) still states "The sample has two committed development account files". There are now three.
- Architecture row §8.1 (secretEnv hint) names only `secretEnv` and `certificate.passwordEnv`. `unsetVariable` in `SerialMail` applies the same hint to `secretAccessKeyEnv` and `sessionTokenEnv`.
- The only description of the SES keys is the table in `ses-setup.md` step 8. The spec and architecture page contradict the code where they say "two files".

**Fix:** In spec 8.1, add one short paragraph:
- the optional `transport` key (`graph` by default, or `ses`);
- the SES keys, with `secretAccessKeyEnv` and `sessionTokenEnv` as environment variable names;
- `dev-account-ses.properties`.

Change 8.3 step 1 to "build the account and the `Mailer`". In architecture, change "two" to "three, adding `dev-account-ses.properties` for SES" and add `secretAccessKeyEnv` and `sessionTokenEnv` to the hint row.

### WR-02: README coordinates point at 0.3.0, which does not exist yet

**File:** `README.md:17`, `README.md:156` (and `README.md:20`)
**Issue:** The root POM is `0.3.0-SNAPSHOT` (`pom.xml:10`). The README replaced both `0.2.0` dependency snippets with `0.3.0` and dropped the sentence "0.2.0 is the current release on Maven Central". Until the owner releases, a reader who copies the snippet gets an unresolvable artifact. No sentence says that 0.3.0 is unreleased, and the README now has no statement of the latest released version. The CLAUDE.md rule says the owner releases and the agent never publishes. The docs should be correct at the time they are read, and the commit lands before the release.
**Fix:** Either keep `0.2.0` as the released coordinate and say "the Amazon SES transport arrives in 0.3.0, not yet released", or have the owner bump the README in the release commit. At minimum add "(not yet released)" to line 20.

### WR-03: Spec and architecture describe the error-type source order as a plain fall-through, but the code does not fall through on an invalid header

**File:** `docs/spec.md` (10.5, paragraph after the error table); `docs/architecture.md` ("Error mapping"); `SesTransport.java:433-455`
**Issue:** Spec 10.5 and architecture say the type is taken "from the header `x-amzn-ErrorType`, else from the body field `__type`, else from the body field `code`". The code takes the first non-blank header value and only then looks at the body. If that header value is not an identifier after cleaning, `errorType` returns null. The same applies to a non-blank `__type` that fails the pattern: it does not fall through to `code`. The `failure` javadoc says this; the spec and architecture, which are the stated contract, do not. A reader writing a WireMock test or interpreting a live answer from the docs would predict the wrong category. For example, a header such as `x-amzn-ErrorType: ` followed by only a URL gives status-class mapping, not body mapping.
**Fix:** Add one sentence to spec 10.5 and to the architecture "Error mapping" paragraph: "The first non-blank of these sources is used; if it is not an identifier after cutting, the answer has no known type and the status decides."

## Info

### IN-01: `ses-setup.md` step 8 `cp -r` nests the folder when the target exists

**File:** `docs/ses-setup.md:162`
**Issue:** `mkdir -p ~/morimail-campaigns && cp -r morimail-sample-serial/example-campaign ~/morimail-campaigns/first-test` creates `first-test/example-campaign/...` if `first-test` already exists (for example after the Graph guide used the same name or a rerun). Every later command uses `~/morimail-campaigns/first-test` as the campaign directory, so `account-ses.properties` would not be found.
**Fix:** Use a fresh name check, or say "the target directory must not exist yet". For example: `test ! -e ~/morimail-campaigns/first-test && cp -r ...`.

### IN-02: Spec section 4 sentence lost a comma and is now ungrammatical

**File:** `docs/spec.md:65`
**Issue:** The line now reads "it becomes its own Maven module and artifact in this repository depends on `morimail`, and registers through `ServiceLoader`." The removed "(for example `morimail-ses`), " left "in this repository depends on", which is a broken sentence.
**Fix:** "...it becomes its own Maven module and artifact in this repository, depends on `morimail`, and registers through `ServiceLoader`."

### IN-03: Public architecture page cites internal planning IDs

**File:** `docs/architecture.md` ("SES transport" intro, A3 bullet; "Differences from the AWS documentation": "Plans 10-01 to 10-03", "requirement SES-07")
**Issue:** The page explains the labels A1 to A8 but not `SES-07`, `SESF-02` or "Plans 10-01 to 10-03". These point to `.planning/` files that an outside reader of the public repository would not know. Under the global communication rule, an unexplained ID is a defect.
**Fix:** Replace them with plain words ("the requirement that other 4xx statuses are permanent", "the first SES research pass") or add a short gloss on first use.

### IN-04: `AccountFile` javadoc contradicts the setup guide on keys of the other transport

**File:** `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java:20` against `docs/ses-setup.md:165`
**Issue:** The javadoc says "keys of the other transport are ignored". The guide correctly warns that they are still read, because `value()` expands `${NAME}` for every key and an unset variable becomes a pre-flight problem. The guide is right and the source comment is misleading.
**Fix:** Change the javadoc to "keys of the other transport are not used, but their `${NAME}` references are still expanded".

---

_Reviewed: 2026-12-02_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
