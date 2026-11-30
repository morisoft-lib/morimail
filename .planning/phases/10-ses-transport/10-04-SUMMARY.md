---
phase: 10-ses-transport
plan: 04
subsystem: transport
tags: [ses, live-test, docs, phase-gate, stop-report]

requires:
  - phase: 10-03
    provides: SES error table, the status-class fallback and A3
provides:
  - "LiveSesTest: four send cases, the wrong-secret case and two optional probes, one non-secret line per case"
  - "docs/architecture.md: the SES defaults to check live, the AWS documentation differences, and the four Contracts bullets updated for ses"
  - "The STOP report for the owner's live run"
affects: [Phase 11 CLI, Phase 12 docs, docs/architecture.md]

plan_head_before: 07a7f06231e566fcc7d07b245ae2948a999001a4
plan_head_after: 7b93ffa4a1f77417370f68b0359d6daa6eefd1db

actuals:
  tokens: 4500    # chars/4 over the added lines of the two task commits (17,975 chars)
  tasks: 2
  commits: 2      # measured: git rev-list --count 07a7f06..7b93ffa

tech-stack:
  added: []
  patterns:
    - "Live test skips itself with no variable set (class-level assumption) and fails fast on a partial set"
    - "One helper prints the only output line, so a source gate can check every print for credential words"

key-files:
  created:
    - morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java
  modified:
    - docs/architecture.md

key-decisions:
  - "The size probe prints the seconds it took and rethrows a failure after printing, so the owner sees both the outcome and the timing"
  - "The wrong secret is the real secret with its last character swapped (x, or y when it already is x), so the request differs from a good one in the key only"

requirements-completed: [SES-09]

duration: 25min
completed: 2026-11-30
status: complete
---

# Phase 10 Plan 04: LiveSesTest, the AWS notes, the phase gate and the STOP report Summary

**The owner now has one command that runs the SES live test (four sends, a wrong-key refusal, two optional probes) and prints one report-safe line per case; the correctable defaults and the AWS documentation differences are written into docs/architecture.md; the phase gate is green on JDK 21.**

## Performance

- **Duration:** about 25 min (approximate)
- **Tasks:** 2 (both committed)
- **Files:** 1 created, 1 modified
- **Commits:** 2, measured `07a7f06..7b93ffa`: `78a89c7` (test), `7b93ffa` (docs)
- **Test count:** the morimail module has 522 tests (unchanged: `LiveSesTest` is compiled and excluded by its tag), morimail-sample-serial 71, morimail-html 179. 0 failures, 0 errors, 0 skipped in every module.

## Accomplishments

- `LiveSesTest` (package `de.morisoft.morimail`, tag `live`): `sendsPlainMailWithHtmlAndText`, `sendsUmlautSubjectAndDisplayName` (68-byte sender name, so two encoded-words), `sendsPdfAttachment` (the tracked sample PDF by path, no new binary), `sendsInlineImage` (generated 64 x 64 PNG, `cid:logo`), `wrongSecretIsAuthRequired`, `unverifiedSenderProbe` and `sizeProbe` (29,980,000 bytes from `Random(42)`, `validate` first, seconds printed).
- Start rule: none of the five required variables set aborts the class through an assumption, so `-Plive` for Graph stays green; a partial set throws `IllegalStateException` naming every missing variable before any network call.
- Every case prints exactly one line through one helper (`live ses <case>: accepted` or `live ses <case>: <ExceptionClass>: <message>`); the source gate found no print line naming a credential.
- docs/architecture.md: Registry, Imports, Logs and Server text bullets name `ses`; the new section "SES transport: defaults to check in the live test" lists A1 to A8, the 30 s timeout, the optimistic size estimate, the bare Reply-To and the HTTP/1.1 and redirect rules; the new section "Differences from the AWS documentation" lists the nine differences.

## Gates

| Gate | Result |
|------|--------|
| Source gate (names, cases, no credential in a print line) | ok; `@Tag("live")` count 1, `MORIMAIL_DEV_SES_` count 23 |
| Live exclusion gate (`./mvnw -B -ntp -o -pl morimail test`, every `MORIMAIL_DEV_` variable unset) | ok: `LiveSesTest.class` exists, no `LiveSesTest` report |
| Docs gate | ok |
| Boundary gate against `a4fa324` (core, graph, entra, POMs, README, spec, html, sample; `BuiltInTransports` diff; history scan for AWS example secrets) | ok |
| `./mvnw -B -ntp -o verify` | BUILD SUCCESS (522 / 71 / 179); `ImportRulesTest` and `PublicTypesDocumentThreadSafetyTest` green |
| `./mvnw -B -ntp -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am` | BUILD SUCCESS, 0 `warning` lines |
| Commit gates (both commits) | ok: one file each, Stephan Wald identity, trailer, no foreign address, key id, ARN or home path |

No `-Plive` build ran, no real mail was sent, nothing was pushed.

## Deviations from Plan

None - plan executed as written. Minor choices inside the plan's discretion:

- `unverifiedSenderProbe` declares `throws InvalidMailException` because `Mail.Builder.build()` throws it (a first compile failed on this; fixed before the first commit).
- The "Differences" list has two bullets beyond the plan's list: the recipient count (50 over To, Cc and Bcc, same as the library) and the error-type reading rule of the restJson1 page. Both are in the 10-02 and 10-03 fetch notes.
- The skip rule of the class (all five variables unset) was reviewed in code and not run: running it needs `-Plive`, which the plan forbids.
- A `.env` file exists in the working tree now (it is gitignored); it was not read or touched.

## Known Stubs

None.

## Threat Flags

None. `LiveSesTest` reads credentials from the environment on the owner's machine only; T-10-16 to T-10-18 are covered by the print-line gate, the commit gates and the unset-variables rule for every build run here.

## Self-Check: PASSED

- `LiveSesTest.java` and `docs/architecture.md` exist; commits `78a89c7` and `7b93ffa` are ancestors of `HEAD`.

## STOP report (owner live test)

Phase 10 is built and proven offline. Claude has stopped here: it has not run `LiveSesTest`, has not sent mail, has not pushed and has not started Phase 11. Phases 11 and 12 start from your report.

### (a) Push and CI

1. `git push origin main` (12 local commits are ahead of `origin/main`).
2. Open the CI run of that push on GitHub Actions and confirm all three steps are green on Temurin 17: `./mvnw -B -ntp verify`, the scoped release build, and the offline build. The mid-phase run on `b4086e9` was green; this one covers the rest of the phase.

If CI is red on 17, the fix goes into Phase 11 or an inserted Phase 10.1.

### (b) Setup and run

Add these lines to your `.env` (the file is ignored by git). The class Javadoc of `LiveSesTest` has the same list.

```
MORIMAIL_DEV_SES_REGION=eu-central-1
MORIMAIL_DEV_SES_ACCESS_KEY_ID=<access key id of an IAM user allowed to call ses:SendEmail; IAM console, Users, Security credentials>
MORIMAIL_DEV_SES_SECRET_ACCESS_KEY=<the secret shown once when that access key was created>
MORIMAIL_DEV_SES_FROM=<an address or domain identity verified in SES, in the same region; SES console, Identities>
MORIMAIL_DEV_SES_TO=<your own mailbox; while the SES account is in the sandbox it must be a verified identity too>
```

`eu-central-1` is only the example region: use the region in which the sender identity is verified (SES console, top right). Optional lines:

```
MORIMAIL_DEV_SES_SESSION_TOKEN=<only for temporary credentials, from the same place as the key>
MORIMAIL_DEV_SES_UNVERIFIED_FROM=<an address that is not verified in SES>
MORIMAIL_DEV_SES_SIZE_PROBE=1
```

Run:

```
cd /home/coder/morimail
set -a; . ./.env; set +a
./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest
```

Expect lines starting with `live ses `. Without any `MORIMAIL_DEV_SES_` variable the class is skipped; with only some of the five required ones it fails and names the missing ones.

### (c) What to send back (sanitised: no key, account id, ARN or real address)

1. The four cases, each as the printed line plus what you saw:
   - plain: `accepted`, and the mail has both an HTML part and a text part.
   - umlaut: `accepted`, how the subject (`morimail SES Grüße: äöü ÄÖÜ ß`) shows, and how the sender name shows (see A4 below).
   - pdf: `accepted`, and the PDF opens.
   - inline: `accepted`, and the blue square shows inside the mail (not as an attachment) in Outlook and Gmail where you have them.
2. The `bad-signature` line: it holds the HTTP status, the error type (`code ...`) and the request id (`request-id ...`, or `-` when the header was absent). The test passes only if SES answers with an auth-required exception.
3. The library exposes no request id and no header of a successful send (`send` returns nothing, and each success line prints only `accepted`). So the request-id and error-type headers are reported from the error cases only: the `bad-signature` line and any optional error line. Also say whether a `Retry-After` was ever seen (it can only show on a throttled or 5xx answer).
4. The optional lines, where easy to produce: `unverified-from` (the exception class and message; the test fails if SES accepts it) and `size-probe` (the line holds the outcome and the seconds it took; this answers A6).
5. Only where easy, one re-run each with changed variables, to see the status and error type of: an unverified recipient in the sandbox (point `MORIMAIL_DEV_SES_TO` at an address that is not verified; the `plain` case then prints the line), a missing IAM grant (the access key pair of an IAM user without `ses:SendEmail`), and a wrong access key id (change `MORIMAIL_DEV_SES_ACCESS_KEY_ID`).
6. Anything that differed from the AWS documentation (docs/architecture.md, section "Differences from the AWS documentation", lists what is known).

### (d) Correctable defaults to confirm, A3 first

Each is a choice made without a live answer; each is a small change. The full text is in docs/architecture.md, section "SES transport: defaults to check in the live test".

- **A3:** a 401 or 403 without a known error type is `AuthRequiredException` (it stops a run), not permanent as the requirement wording "other 4xx are permanent" says. Change: the single `if (status == 401 || status == 403)` in `SesTransport.failure`. Please confirm or reverse; this is your decision point.
- **A1:** `InvalidSignatureException` and `SignatureDoesNotMatch` are hypotheses for a bad signature. The `bad-signature` line shows the real name. Change: one name in the auth-required set.
- **A2:** the request id header is `x-amzn-RequestId`. `request-id -` in a line means it was absent or named differently. Change: one header name.
- **A4:** the sender name in the umlaut case went out as two encoded-words of at most 75 characters each. The split itself is your decision of 2026-11-30 (`SesRequestTest.longNonAsciiNameIsSplitIntoEncodedWords` locks it). The only question: does your mail client show it as the one original name, `Jürgen Müller-Lüdenscheidt, morimail SES Grüße äöü ÄÖÜ ß`, with no stray space or raw `=?UTF-8?B?...?=`?
- **A5:** the subject goes as UTF-8 with `Charset UTF-8`, although the Message page says 7-bit ASCII with encoded-words. The umlaut subject shows whether it holds.
- **A6:** the 30 s request timeout needs about 11 Mbit/s of upload for a body near 40 MB. The size-probe seconds show it; a timeout is transient. Change: one constant.
- **A7:** the signed `Host` drops the default port 80 and 443. Proven for 80 on JDK 21; the real https call proves 443.
- **A8:** the region pattern `[a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}` is enough for your region; an exotic one is reached through `baseUrl`.
- **Reply-To:** recipients and Reply-To go out as bare addresses (SESF-02). Please confirm that nobody expects a display name on Reply-To.
- **Units:** whether SES counts 40 MB as decimal, and its length limits as chars or bytes, is open (the library uses 40,000,000 bytes and Java chars). The size probe is the one live check.

### (e) No MessageId

The library returns no MessageId. A normal return from `send` means SES answered 2xx; the mail is accepted, not delivered.

### (f) What happens next

Phases 11 (CLI) and 12 (docs) start from your report. A rejected signature, or a large correction, becomes an inserted Phase 10.1. The orchestrator owns STATE.md, ROADMAP.md and REQUIREMENTS.md; this plan changed none of them.
