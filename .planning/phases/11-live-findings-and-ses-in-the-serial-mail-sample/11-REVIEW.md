---
phase: 11-live-findings-and-ses-in-the-serial-mail-sample
reviewed: 2026-12-01T00:00:00Z
depth: standard
files_reviewed: 14
files_reviewed_list:
  - .env.sample
  - morimail-sample-serial/dev-account-ses.properties
  - morimail-sample-serial/example-campaign/account-ses.properties
  - morimail-sample-serial/example-campaign/account.properties
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/AccountFileTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/ExampleCampaignTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendRunTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
findings:
  critical: 0
  warning: 2
  info: 3
  total: 5
  necessity: 0
status: issues_found
---

# Phase 11: Code Review Report

**Reviewed:** 2026-12-01
**Depth:** standard
**Files Reviewed:** 14
**Status:** issues_found

## Summary

The diff since 980d60c adds an SES account form to the serial-mail sample (transport key, four new
account keys, `sesMailer`), the shipped example and dev SES account files, the `.env.sample` SES
block, and a comment-only change in `SesTransport`. No secrets, real addresses or tenant IDs were
found: the access key id is the AWS documented example, addresses are example.com or example.org, and
secrets are only ever named through `*Env` keys. Error messages for unset variables and bad regions
never echo file or environment values, and the end-to-end tests assert this. The `.env.sample`
variable names match the ones `LiveSesTest` reads exactly. `SesTransport` has no behavior change.

No blockers. Two warnings: a documented behavior ("keys of the other transport are ignored") that is
only partly true, and an automatic-retry path that can double-send after an ambiguous network failure.

## Warnings

### WR-01: Unresolved `${NAME}` in a key of the "other" transport still fails pre-flight

**File:** `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java:79-98`
**Issue:** The record Javadoc (line 18) and `AccountFileTest.otherTransportKeysAreIgnored` say keys of
the other transport are ignored. They are only ignored for the required-key checks. `read` calls
`value(...)` for every key, and `value` expands `${NAME}` and adds a problem when the variable is
unset. `unresolved` is then true and `read` returns null. A realistic case is someone who copies
`dev-account.properties` (which has `tenantId=${MORIMAIL_DEV_TENANT_ID}` and the other Graph
variables), sets `transport=ses`, and has only the `MORIMAIL_DEV_SES_*` variables loaded. The run is
refused with "key 'tenantId' uses ${MORIMAIL_DEV_TENANT_ID}, which is not set" for a key the file's
own Javadoc says is ignored. The test only covers literal values in the other transport's keys, so it
does not catch this.
**Fix:** Either read only the keys of the selected transport (decide the transport first, then call
`value` for that transport's keys, passing null for the rest), or correct the Javadoc to say that
`${NAME}` references are resolved in every key. Add a test: SES file with `tenantId=${UNSET}` and
`name -> null`, expecting no problems if the first option is chosen.

### WR-02: A timeout or I/O error after SES received the request is retried, so a mail can go out twice

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:365-370`, used by
`morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java` (retry loop on
`TransientMailException`)
**Issue:** `send` maps every `IOException` (including `HttpTimeoutException` and a connection reset
after the request body was written) to `TransientMailException("... no response")`. The sample
retries a transient failure up to three more times and journals only the final outcome. SES SendEmail
has no idempotency token here, so if SES accepted the mail and only the response was lost, the retry
sends the same mail again. This conflicts with the sample's promise that a rerun never sends twice.
This phase makes the path newly reachable through the sample (the SES e2e tests exercise the retry
loop only with a 503). The Graph transport also catches `IOException` in many places, so this is
probably a shared design question rather than an SES-only defect; I did not trace the Graph mapping.
**Fix:** Decide deliberately. Options: keep the mapping and document in the sample help and the
transport Javadoc that a lost response can lead to a duplicate; or classify an I/O failure after the
request was written differently from a connect failure (for example, retry only `ConnectException`
and `HttpConnectTimeoutException`, treat the rest as a non-retried failure the owner can rerun after
checking). Either way add a test for the chosen behavior.

## Info

### IN-01: Source comments cite planning IDs that a public reader cannot resolve

**File:** `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java:82-86` and `395-397`
**Issue:** The comments say "owner decision A3 of 2026-12-01", "SES-07 and D-06". These IDs live in
`.planning/` and are meaningless in the public repository. The new comment at lines 82-86 is also
hard to follow: it says `IncompleteSignatureException` was not seen live, then adds that
`IncompleteSignature` "is on the pages and was not seen live".
**Fix:** Say the rule in words, for example: "A 401 or 403 whose type is unknown is treated as
auth-required, a deliberate exception to 'any other 4xx is permanent'." For the type list, one line
per source: documented on the AWS pages, seen live, or neither.

### IN-02: `runLimited` in `SesEndToEndTest` does not limit anything

**File:** `morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java:111-117`
**Issue:** The helper name suggests `--limit`, but it only passes extra arguments (none of the callers
pass any). Several tests also repeat the same `"send", "--account", ..., "--journal", ...` argument
list by hand instead of using the helper.
**Fix:** Rename it to `runExample` (or drop the unused `more` parameter) and use it in the retry and
auth-failure tests.

### IN-03: The hint for a secret pasted into `secretAccessKeyEnv` is missed when the secret looks like a variable name

**File:** `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java:117-123`
**Issue:** `unsetVariable` adds the "names an environment variable, it does not hold the secret
itself" hint only when the value does not match `VARIABLE_NAME`. A 40-character AWS secret key made of
letters and digits only, starting with a letter, matches that pattern, so a user who pasted the secret
gets the plain "not set or is empty" message with no hint. About one in four random AWS secrets has
this form. Nothing leaks; the user just does not get the pointer to the mistake. The same holds for
`secretEnv` in the Graph path (pre-existing).
**Fix:** Also add the hint when the value is longer than a plausible variable name (for example more
than 40 characters is not a name, but exactly 40 is the AWS secret length), or always append "(this key
names an environment variable)" to the message.

---

_Reviewed: 2026-12-01_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
