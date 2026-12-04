---
phase: 13-gmail-transport-and-google-tokens
verified: 2026-12-04T21:10:00Z
status: human_needed
score: 5/5 must-haves verified
covered_files:
  - .env.sample
  - .gitignore
  - .planning/phases/13-gmail-transport-and-google-tokens/13-01-PLAN.md
  - .planning/phases/13-gmail-transport-and-google-tokens/13-01-SUMMARY.md
  - .planning/phases/13-gmail-transport-and-google-tokens/13-02-PLAN.md
  - .planning/phases/13-gmail-transport-and-google-tokens/13-02-SUMMARY.md
  - .planning/phases/13-gmail-transport-and-google-tokens/13-03-PLAN.md
  - .planning/phases/13-gmail-transport-and-google-tokens/13-03-SUMMARY.md
  - .planning/phases/13-gmail-transport-and-google-tokens/13-04-PLAN.md
  - .planning/phases/13-gmail-transport-and-google-tokens/13-04-SUMMARY.md
  - docs/architecture.md
  - morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java
  - morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransport.java
  - morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransportProvider.java
  - morimail/src/main/java/de/morisoft/morimail/gmail/MimeWriter.java
  - morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java
  - morimail/src/test/java/de/morisoft/morimail/LiveGmailTest.java
covered_digest: "v4:sha256:baf96dc26a6cae7b39f185aa3a6a4979d52889eea571d8aff43f28a9f15e2ceb"
behavior_unverified: 0
overrides_applied: 0
human_verification:
  - test: "Owner runs LiveGmailTest for both auth modes: fill .env from .env.sample, then `set -a; . ./.env; set +a; ./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveGmailTest`"
    expected: "One `live gmail <mode> <case>: <outcome>` line per case for service-account and refresh-token mode (plain, umlaut, attachment, inline, optional bcc, alias-from, foreign-from, size ladder, blocked type) and the error rows (wrong secret, wrong key, revoked token, missing delegation, foreign mailbox) each refused. Inline image shows inside the received mail; Bcc mailbox receives it and the To copy shows no Bcc header; Message-ID presence and who set it noted."
    why_human: "Real Gmail and Google answers cannot be reached offline and Claude must not send real mail. Several defaults are recorded as unconfirmed: 400 failedPrecondition as sender-rejected, the mixed > related > alternative nesting in Gmail, Bcc written as a header, From written as given, the 36,700,160-byte limit against the 30 s timeout, Retry-After on Gmail answers. This is the roadmap's hard STOP; Phases 14 and 15 start from the owner's report."
  - test: "Owner pushes the commits after 3fac91c and reads the CI result on Temurin 17 (verify, scoped release build, offline build)"
    expected: "All three steps green. Run 47416551716 covered only 3fac91c (13-01 and 13-02 code). The gmail transport, its validate and error mapping, LiveGmailTest (compile only) and the WR-01 fix have no Temurin 17 run yet."
    why_human: "Only JDK 21 is installed locally and Claude never pushes. Only the owner's push can produce the runtime proof on JDK 17."
---

# Phase 13: Gmail Transport and Google Tokens Verification Report

**Phase Goal:** A Java developer can build an account with transport `gmail` and a Google token provider, in either auth mode, and send one templated mail through it, with HTML and text, attachments, inline images, Cc, Bcc and Reply-To. A failure comes back as transient, permanent, sender-rejected or auth-required. All of it is proven offline, and the owner has a live test ready.
**Verified:** 2026-12-04T21:10:00Z
**Status:** human_needed
**Re-verification:** No, initial verification

## Goal Achievement

The offline goal is achieved. Every roadmap success criterion holds in the code, and I confirmed the build myself instead of relying on the SUMMARYs. What is left is not a gap: it is the owner's live run, which the roadmap defines as a hard STOP, and a Temurin 17 CI run for the commits made after the mid-phase CI check.

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | The phase's first commit makes git ignore Google key files by named patterns, not `*.json` | VERIFIED | `969d659 chore(13-01)` is the first commit after the planning commit `d1a1580`. `.gitignore` holds `*service-account*.json`, `*service_account*.json`, `client_secret*.json`, `*-sa-key*.json` and the 12-hex-digit pattern. I ran `git check-ignore --no-index`: five sample key names are ignored; `.planning/config.json` and `morimail/pom.xml` are not; no tracked `.json` matches. A dropped `my-service-account-x.json` appeared in neither `git status --porcelain --untracked-files=all` nor `git add -A --dry-run`. |
| 2 | `GoogleCredentials` gives an access token in both modes; RS256 JWT verifies; cache with 5-minute margin, single flight, `freshAccessToken`; fixed-hint auth-required, transient on 429/5xx/I/O; no secret in a message or `toString` | VERIFIED | `GoogleCredentials.java` (498 lines): `withRefreshToken`, `withServiceAccount`, `withServiceAccountKeyFile`; `SHA256withRSA` over `base64url(header).base64url(claims)`; `EXPIRY_MARGIN` 5 min; one `ReentrantLock` guards fetch; `freshAccessToken` drops only an equal token; `HINTS` map of 13 OAuth values; messages built from status, an allow-listed value and a fixed hint. Tests (all green in my run): `GoogleCredentialsTest#serviceAccountKeyFileBecomesAccessToken` checks header and 6 claims and verifies the signature with the matching key and fails with another; `GoogleTokenCacheTest` has `eightThreadsOnAnEmptyCacheMakeOneRequest`, `tokenExpiresFiveMinutesBeforeTheEnd`, `twoThreadsRejectingTheSameTokenCauseOneNewRequest`; `GoogleTokenErrorsTest` scans every message for secret, token, assertion, key text and server text; `GoogleCredentialsTest#toStringShowsNoSecret`. |
| 3 | The MIME message parses without defects in an independent parser; From/To/Cc/Bcc/Reply-To/Subject/Date/MIME-Version, CRLF, base64 lines of at most 76, multipart levels only where more than one child, RFC 2047 folded words, RFC 2231/8187 `filename*`, no injection | VERIFIED | `MimeWriter.java` read in full. I re-ran an independent check: a throwaway class in the scratchpad wrote a rich message (umlaut display name and subject, text and HTML, inline image, PDF, Cc, Bcc, Reply-To, two To) and Python `email` with raw-byte rules printed `OK, no defects`, tree `mixed > [related > [alternative > [text/plain, text/html], image/png <logo>], application/pdf]`, longest line 76, header order Date, MIME-Version, From, To, Cc, Bcc, Reply-To, Subject. Manual RFC 2047 decode of the From words gives the full name back. The 13-01 SUMMARY also records the one-time check for single-part, hostile and two broken copies. `MimeSecurityTest` (19 tests) and `MimeWriterTest` pass; `Mail.build()` already refuses CR/LF in a subject, and `checkWritable` guards hand-built messages. |
| 4 | `gmail` resolves from the built-in list; one `POST /upload/gmail/v1/users/me/messages/send?uploadType=media` with `message/rfc822` and bearer token; account build fails without a token provider or with an option other than `baseUrl`; `validate` limits before any token request; one 401 retry; one stub per error row | VERIFIED | `BuiltInTransports` lists `new GmailTransportProvider()`. `SendThroughGmailTest` sends through `Mailer`, `GoogleCredentials` and WireMock: one token request, one upload with the right headers. `GmailAccountTest` (no provider, unknown option, bad `baseUrl` rows). `GmailValidateTest`: 500 passes and 501 fails, subject 998/999, files-only guard before any file read, exact encoded length 100 under passes and 200 over fails, and the stub provider counts zero calls. `GmailRequestTest#a401IsRetriedOnceWithTheSameBytesAndTheFreshToken` and `GmailErrorMappingTest` (23 table rows plus second 401, redirect, dropped connection, timeout). I read `GmailTransport.failure`: `error.message` is never read; identifiers must match `[A-Za-z][A-Za-z0-9_]{0,63}`; quota 403s and 429/5xx are transient with `Retry-After` seconds; other 403 and a second 401 are auth-required; 400 `failedPrecondition` is sender-rejected; the rest are permanent. |
| 5 | Javadoc states concurrency safety; nothing logs a token, body or MIME; import-rule test keeps `gmail` and `google` apart; `./mvnw verify` green offline; `LiveGmailTest` ready and skipped without variables, with `.env.sample` | VERIFIED | `GmailTransportProvider`, `GmailTransport` and `GoogleCredentials` Javadoc say they are safe for concurrent use. `grep -E "Logger\|System\.(out\|err)"` over `gmail` and `google` main code finds nothing. `ImportRulesTest` lists `GOOGLE_PACKAGE` and `GMAIL_PACKAGE` in `SEPARATE_PACKAGES`. I ran `./mvnw -B -ntp -o verify` on HEAD: BUILD SUCCESS, exit 0, 724 + 71 + 209 tests, 0 failures, 0 skipped. I also ran `./mvnw -B -ntp -o -q -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am`: exit 0, javadoc and sources jars built. `LiveGmailTest` is `@Tag("live")`; the class files exist and no surefire report exists for it (default build sets `excludedGroups=live`, `-Plive` sets `groups=live`). `.env.sample` has 16 `MORIMAIL_DEV_GMAIL_*` variables, each with a source comment, empty values, `example.com`/`example.org` examples. |

**Score:** 5/5 truths verified (0 present, behavior-unverified)

### Plan-level must-haves not covered by the roadmap criteria

| Truth | Status | Evidence |
|-------|--------|----------|
| Encoded-word pin shared by SES and Gmail | VERIFIED | `test/EncodedWordCases.java` is used by `SesRequestTest` and `MimeWriterTest`; both green. |
| `MimeWriter.base64Length` equals the JDK encoder length | VERIFIED | `MimeWriterTest#base64LengthMatchesTheEncoder`; `GmailValidateTest` uses it for the exact threshold. |
| Early Temurin 17 round-trip after 13-02 | VERIFIED (partial scope) | `gh run view 47416551716`: conclusion success, `headSha` 3fac91c, all three build steps success. It covers 13-01 and 13-02 only; see human item 2. |
| `LiveGmailTest` per-mode skip and partial-set rules, one report-safe line per case | VERIFIED by reading | Source read in full: `readEnvironment` assumes any variable set, `classify` gives ON/OFF/PARTIAL, `requireMode` fails only the partial mode before any network call and names missing variables; `describe` prints status and identifiers only and class name for unexpected exceptions; no address, key or path is printed. It has never been run, which is expected. |
| Scope kept to the phase | VERIFIED | `git diff d1a1580 HEAD` outside `.planning` touches 25 files: no POM, README, spec, sample or html file; the only core file is `BuiltInTransports.java`; the only changed existing tests are `ImportRulesTest`, `TransportRegistryTest` and `SesRequestTest`. |
| Prohibitions (no secret, key, real address, planning ID outside `.planning`; no dependency; commit identity) | VERIFIED | Grep over the 25 changed files finds no key block fixture, no token, no non-`example.*` address, no planning ID. The AWS example key ID already existed. No POM change. Every commit since `d1a1580` has author and committer `Stephan Wald <stephan@morisoft.de>`. |
| Hard STOP respected | VERIFIED | `13-04-SUMMARY.md` ends with a STOP report; no Phase 14 or 15 commits; nothing sent or pushed by Claude in this phase. |

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `.gitignore` | Named key-file patterns | VERIFIED | Behavior checked with `git check-ignore`. |
| `gmail/MimeWriter.java` | write, encodedWords, checkWritable, base64Length | VERIFIED | 393 lines, substantive, called by `GmailTransport`. |
| `gmail/GmailTransport.java` | validate, send, 401 retry, mapping | VERIFIED | 227 lines; `MAX_MESSAGE_BYTES = 36_700_160L` with its discovery-document source. |
| `gmail/GmailTransportProvider.java` | id `gmail`, option `baseUrl` only | VERIFIED | Registered in `BuiltInTransports`. |
| `google/GoogleCredentials.java` | One public class, both modes | VERIFIED | 498 lines; implements `TokenProvider`. |
| `BuiltInTransports.java` | Lists gmail | VERIFIED | Diff read. |
| `LiveGmailTest.java` | Live test for both modes | VERIFIED | 536 lines, compiled, not run. Its sample PDF path (`morimail-sample-serial/example-campaign/attachments/info.pdf`) exists. |
| `.env.sample` | 16 Gmail variables with sources | VERIFIED | Counted with grep. |
| `docs/architecture.md` | Gmail defaults and differences sections | VERIFIED | Sections "Gmail transport: defaults to check in the live test" and "Differences from the Google documentation" are present and cite the 36,700,160 figure with its read date. |

### Key Link Verification

| From | To | Via | Status |
|------|----|-----|--------|
| `BuiltInTransports` | `GmailTransportProvider` | `new GmailTransportProvider()` | WIRED |
| `GmailTransport` | `MimeWriter` | `write`, `checkWritable`, `base64Length` in `validate` and `send` | WIRED |
| `SendThroughGmailTest` | `GoogleCredentials` | `withRefreshToken(...).tokenEndpoint(...)` as the account's auth | WIRED |
| `GmailTransport` | core `TokenProvider` only | `auth.accessToken` and `auth.freshAccessToken`; no `google` import | WIRED (ImportRulesTest) |
| `LiveGmailTest` | provider | `.transport("gmail")` plus `GoogleCredentials` | WIRED |
| `pom.xml` | `LiveGmailTest` | `excludedGroups live` by default, `groups live` under `-Plive` | WIRED |

### Data-Flow Trace (Level 4)

| Artifact | Data | Source | Real data | Status |
|----------|------|--------|-----------|--------|
| `GmailTransport.send` | body bytes | `MimeWriter.write(m, now)` from the `MailMessage` | Yes: `GmailRequestTest` parses the bytes WireMock received and compares attachment bytes | FLOWING |
| `GmailTransport.send` | bearer token | `auth.accessToken(SCOPE)` from `GoogleCredentials`, which reads the WireMock token endpoint | Yes: `SendThroughGmailTest` | FLOWING |

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Whole offline build | `./mvnw -B -ntp -o verify` | BUILD SUCCESS, 1004 tests, 0 failures | PASS |
| Scoped release build and Javadoc | `./mvnw -B -ntp -o -q -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am` | exit 0 | PASS |
| Independent MIME parse of a rich message | scratchpad probe plus Python `email` with raw-byte rules | `OK, no defects`, max line 76 | PASS |
| Key-file ignore | `git check-ignore --no-index`, `git status`, `git add -A --dry-run` | as required | PASS |
| Temurin 17 CI on 3fac91c | `gh run view 47416551716` | success in all three steps | PASS (13-01 and 13-02 code only) |
| Live test not run in default build | class files present, no surefire report for `LiveGmailTest` | as required | PASS |

### Probe Execution

Step 7c: SKIPPED. No probe scripts are declared in the plans or exist under `scripts/*/tests/`.

### Requirements Coverage

All 15 IDs from the roadmap appear in the plan frontmatter and in REQUIREMENTS.md (marked complete and mapped to Phase 13). No orphaned requirement.

| Requirement | Description | Status | Evidence |
|-------------|-------------|--------|----------|
| GAUTH-01 | Service-account key or key file plus `sub`; RS256 JWT | SATISFIED | `withServiceAccount`, `withServiceAccountKeyFile`; JWT test with signature check |
| GAUTH-02 | Refresh-token provider, no consent flow | SATISFIED | `withRefreshToken`; request body test |
| GAUTH-03 | 5-minute margin, single flight, `freshAccessToken` | SATISFIED | `GoogleTokenCacheTest` |
| GAUTH-04 | Token errors auth-required with fixed hint or transient; no secret or Google text | SATISFIED | `GoogleTokenErrorsTest`. Note IN-01: non-2xx answers outside 4xx (a 3xx) also map to auth-required; the requirement text says 4xx. |
| GAUTH-05 | One public class in `google`, no cross-package import, safe `toString` | SATISFIED | `ImportRulesTest`, `toStringShowsNoSecret` |
| MIME-01 | RFC 5322 header block, CRLF | SATISFIED | `MimeWriterTest`, independent parse |
| MIME-02 | alternative/related/mixed only with more than one child; base64 lines of at most 76 | SATISFIED | `MimeWriter.content`; independent parse tree |
| MIME-03 | RFC 2047 folded words, RFC 2231/8187 file names | SATISFIED | `encodedWords`, `parameter`, `fold`; pin rows |
| MIME-04 | No header or boundary injection; one independent parse check | SATISFIED | `MimeSecurityTest`, 13-01 SUMMARY outputs, my re-run |
| GMAIL-01 | Built-in `gmail`, media upload, bearer, `baseUrl` only, provider required | SATISFIED | `GmailTransportProvider`, `SendThroughGmailTest`, `GmailAccountTest` |
| GMAIL-02 | `validate` limits before any token request, no address in messages | SATISFIED | `GmailValidateTest`. Note IN-03: attachment file names and an I/O cause can appear in a `validate` message; file names are not addresses. |
| GMAIL-03 | 401 retried once with fresh token | SATISFIED | `GmailRequestTest`, `GmailErrorMappingTest` |
| GMAIL-04 | Error mapping by reason, status, HTTP status | SATISFIED offline | `GmailErrorMappingTest`. The `failedPrecondition` row is low confidence until the live run. |
| GMAIL-05 | Concurrency safe, nothing logged, offline verify green | SATISFIED | Javadoc, grep, my verify run |
| TEST-05 | `LiveGmailTest` ready, one safe line per case, both modes | SATISFIED as "ready"; unrun | Source read; compile and skip proven; the live outcome is the owner's |

### Anti-Patterns Found

| File | Line | Pattern | Severity | Impact |
|------|------|---------|----------|--------|
| all 25 changed files | - | `TBD`, `FIXME`, `XXX` | none found | - |
| `GoogleCredentials.java` | 399-407 | Non-2xx other than 429/5xx (3xx, 408) maps to auth-required (review IN-01) | Info | Misleading hint for a proxy or wrong URL; deliberate and pinned by tests; same as the Entra copy |
| `GoogleCredentials.java` | 426-433 | `expires_in` integer beyond `long` wraps (IN-02) | Info | Harmless; value comes from Google over TLS |
| `GmailTransport.java` | 116-119 | `validate` attaches the I/O cause and names the raw file name (IN-03) | Info | Possible path in an exception cause; no address; not a must-have breach |
| `GmailTransport.java` | 109-112 | 998-character subject limit guards a state the writer cannot produce (IN-04) | Info | GMAIL-02 asks for a subject-length limit explicitly, so it stays |

None of the four open review items blocks a truth. WR-01 is fixed in `8c2f2c8`; the condition in `GoogleCredentials.secureOrLoopback` is the same as in the Gmail provider and has five test rows.

Observation, not a defect: Python's `email.policy.default` shows an extra space inside a display name when two adjacent encoded-words are used ("Grö ßenprüfung"). The bytes follow RFC 2047 section 6.2 and decode correctly with `email.header` and by hand. The `umlaut` case of `LiveGmailTest` uses a sender name long enough for two words, so Gmail's own parser is checked live.

### Human Verification Required

#### 1. The owner's live run (the roadmap's hard STOP)

**Test:** Fill `.env` from `.env.sample` for at least one mode, then `set -a; . ./.env; set +a; ./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveGmailTest`. Check the received mails with "Show original".
**Expected:** The `live gmail ...` lines described in the STOP report in `13-04-SUMMARY.md`: every success case accepted, every error row refused, Bcc in the Bcc mailbox and absent from the To copy, inline image shown inline, `Message-ID` noted, largest accepted size noted.
**Why human:** Real Gmail cannot be reached offline and Claude sends no real mail. Unconfirmed defaults: `failedPrecondition` as sender-rejected, the MIME nesting in Gmail, Bcc as a header, From as given, the 36,700,160-byte limit under the 30 s timeout, `Retry-After`.

#### 2. Temurin 17 CI for the later commits

**Test:** Push `main` and read the CI run.
**Expected:** `./mvnw -B -ntp verify`, the scoped release build and the offline build are green on Temurin 17.
**Why human:** Only the owner pushes. The green run 47416551716 is on `3fac91c`; the Gmail transport, its tests, `LiveGmailTest` and the WR-01 fix came after it. Risk is low (the same JDK APIs as before, and `LiveGmailTest` is compile-only), but it has not been observed.

### Gaps Summary

No gaps. All five roadmap success criteria and the plan-level must-haves are met in the code and proven by a green offline build that I ran myself, a green scoped release build, and an independent MIME parse that I repeated. The status is `human_needed` only because two things cannot be done here: the owner's live Gmail run (by design the next step before Phase 14) and a Temurin 17 CI run for the commits after `3fac91c`. Four info-level review items remain open and are recorded in `13-REVIEW-DISPOSITION.md`.

---

_Verified: 2026-12-04T21:10:00Z_
_Verifier: Claude (gsd-verifier)_
