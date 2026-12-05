---
phase: 13-gmail-transport-and-google-tokens
verified: 2026-12-05T03:39:47Z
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
  - morimail/src/test/java/de/morisoft/morimail/google/GoogleCredentialsTest.java
  - morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenErrorsTest.java
covered_digest: "v4:sha256:0b47cbea2e51f61b5a7be901793cbbbfffb40a31286c0b91c802544c1c7ee584"
behavior_unverified: 0
overrides_applied: 0
re_verification:
  previous_status: human_needed
  previous_score: 5/5
  gaps_closed: []
  gaps_remaining: []
  regressions: []
human_verification:
  - test: "Owner runs LiveGmailTest for both auth modes: fill .env from .env.sample, then `set -a; . ./.env; set +a; ./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveGmailTest`"
    expected: "One `live gmail <mode> <case>: <outcome>` line per case for service-account and refresh-token mode (plain, umlaut, attachment, inline, optional bcc, alias-from, foreign-from, size ladder, blocked type) and the error rows (wrong secret, wrong key, revoked token, missing delegation, foreign mailbox) each refused. Inline image shows inside the received mail; Bcc mailbox receives it and the To copy shows no Bcc header; Message-ID presence and who set it noted."
    why_human: "Real Gmail and Google answers cannot be reached offline and Claude must not send real mail. Several defaults are recorded as unconfirmed: 400 failedPrecondition as sender-rejected, the mixed > related > alternative nesting in Gmail, Bcc written as a header, From written as given, the 36,700,160-byte limit against the 30 s timeout, Retry-After on Gmail answers. This is the roadmap's hard STOP; Phases 14 and 15 start from the owner's report."
  - test: "Owner pushes the commits after 3fac91c and reads the CI result on Temurin 17 (verify, scoped release build, offline build)"
    expected: "All three steps green. Run 47416551716 covered only 3fac91c (13-01 and 13-02 code). The gmail transport, its validate and error mapping, LiveGmailTest (compile only), the WR-01 fix and the IN-02 and IN-05 review fixes have no Temurin 17 run yet."
    why_human: "Only JDK 21 is installed locally and Claude never pushes. Only the owner's push can produce the runtime proof on JDK 17."
---

# Phase 13: Gmail Transport and Google Tokens Verification Report

**Phase Goal:** A Java developer can build an account with transport `gmail` and a Google token provider, in either auth mode, and send one templated mail through it, with HTML and text, attachments, inline images, Cc, Bcc and Reply-To. A failure comes back as transient, permanent, sender-rejected or auth-required. All of it is proven offline, and the owner has a live test ready.
**Verified:** 2026-12-05T03:39:47Z
**Status:** human_needed
**Re-verification:** Yes. The report of 2026-12-04T21:10:00Z was stale: review-fix commits `7362f4f` (IN-02, `expires_in` beyond a long is refused) and `90c8680` (IN-05, port comment) changed `GoogleCredentials.java` and `GmailTransportProvider.java` afterwards. The earlier fix `8c2f2c8` (WR-01) was already in that report's scope.

## Goal Achievement

The offline goal is achieved and still holds after the two review fixes. I re-ran the whole offline build on HEAD myself, re-ran the scoped release build, re-read the changed production code, and checked that the four files changed since the last report are the only ones that moved. What remains is not a gap: it is the owner's live run (the roadmap's hard STOP) and a Temurin 17 CI run for everything after `3fac91c`.

### What changed since the last report (and how I checked it)

`git diff 8c2f2c8~1 HEAD --stat -- . ':!.planning'` lists exactly four files: `GmailTransportProvider.java` (Javadoc only), `GoogleCredentials.java`, `GoogleCredentialsTest.java`, `GoogleTokenErrorsTest.java`. `MimeWriter`, `GmailTransport`, `BuiltInTransports`, `LiveGmailTest`, `.gitignore` and `.env.sample` are unchanged, so the earlier evidence for them stands (the independent Python MIME parse from the last report was not repeated, because `MimeWriter` did not change; `MimeWriterTest` and `MimeSecurityTest` were re-run in the full build and pass).

| Commit | Change | My check |
|--------|--------|----------|
| `7362f4f` IN-02 | `expiresIn`: `node.canConvertToLong() ? node.asLong() : Long.MAX_VALUE`, so a JSON number beyond a long is refused instead of truncated by `asLong()`; new row `expires_in` 18446744073709555216 (2^64 + 3600) in `anUnusableSuccessIsAuthRequired` | Read the line in `GoogleCredentials.java` (427-433); a fractional `3599.0` still passes (`canConvertToLong` is true for it). `GoogleTokenErrorsTest`: 54 tests, 0 failures in my full build. The fixer recorded the new row red against the old code. I did not repeat that red run. |
| `90c8680` IN-05 | Javadoc of `secureOrLoopback` in both classes now gives both reasons (above 65535 throws, 0 never connects); new row `https://example.com:65536/token` | Diff read: comment-only in `GmailTransportProvider`; one new `@ValueSource` row in `GoogleCredentialsTest` (17 tests, 0 failures). |

### Observable Truths (ROADMAP success criteria)

| # | Truth | Status | Evidence |
|---|-------|--------|----------|
| 1 | The phase's first commit makes git ignore Google key files by named patterns, not `*.json` | VERIFIED | `969d659 chore(13-01)` is the first commit after the planning commit `d1a1580`. Re-run today: `git check-ignore --no-index my-service-account-x.json client_secret_1.json` ignores both; `.planning/config.json` and `morimail/pom.xml` are not ignored. `.gitignore` is unchanged since the last report. |
| 2 | `GoogleCredentials` gives an access token in both modes; RS256 JWT verifies; cache with 5-minute margin, single flight, `freshAccessToken`; fixed-hint auth-required, transient on 429/5xx/I/O; no secret in a message or `toString` | VERIFIED | `GoogleCredentials.java` re-read around the changed region; `withRefreshToken`, `withServiceAccount`, `withServiceAccountKeyFile` present. Tests green in today's full build: `GoogleCredentialsTest` 17, `GoogleTokenErrorsTest` 54 (scans every message for secret, token, assertion, key text and server text), `GoogleTokenCacheTest` 10 (eight threads on an empty cache make one request, 5-minute margin, two rejecting threads cause one new request). The IN-02 change tightens the `expires_in` guard and does not touch the cache, JWT or message code. |
| 3 | The MIME message parses without defects in an independent parser; headers, CRLF, base64 lines of at most 76, multipart levels only where more than one child, RFC 2047 and RFC 2231/8187, no injection | VERIFIED | `MimeWriter.java` unchanged since the last report, in which I parsed a rich message with Python `email` (`OK, no defects`, tree `mixed > [related > [alternative > [text/plain, text/html], image/png], application/pdf]`, longest line 76). Today: `MimeWriterTest` 20 and `MimeSecurityTest` 19 pass in the full build. |
| 4 | `gmail` resolves from the built-in list; one `POST /upload/gmail/v1/users/me/messages/send?uploadType=media` with `message/rfc822` and bearer token; account build fails without a token provider or with an option other than `baseUrl`; `validate` limits before any token request; one 401 retry; one stub per error row | VERIFIED | `BuiltInTransports` lists `new GmailTransportProvider()`. Green today: `SendThroughGmailTest` (1), `GmailRequestTest` (5, includes the 401 retry with the same bytes and the fresh token), `GmailValidateTest` (7), `GmailErrorMappingTest` (27 tests), plus `GmailAccountTest`. `GmailTransportProvider` changed only in a Javadoc sentence; `secureOrLoopback` logic is as before. |
| 5 | Javadoc states concurrency safety; nothing logs a token, body or MIME; import-rule test keeps `gmail` and `google` apart; `./mvnw verify` green offline; `LiveGmailTest` ready and skipped without variables, with `.env.sample` | VERIFIED | `./mvnw -B -ntp -o verify` on HEAD: exit 0, BUILD SUCCESS, morimail 726 tests, morimail-html 71, morimail-sample-serial 209, 0 failures, 0 errors, 0 skipped (the 13-REVIEW-FIX run reported the same counts). `./mvnw -B -ntp -o -q -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am`: exit 0 (javadoc and sources jars). `grep -E "Logger\|System\.(out\|err)"` over `gmail` and `google` main code: no hit. `ImportRulesTest` passes. `LiveGmailTest` class files exist; no surefire report exists for it, so the default build did not run it (`excludedGroups=live`). Javadoc of the transport, provider and credentials classes says safe for concurrent use. |

**Score:** 5/5 truths verified (0 present, behavior-unverified)

### Plan-level must-haves not covered by the roadmap criteria

| Truth | Status | Evidence |
|-------|--------|----------|
| Encoded-word pin shared by SES and Gmail | VERIFIED | `EncodedWordCases` used by `SesRequestTest` and `MimeWriterTest`; both green in today's build. |
| `MimeWriter.base64Length` equals the JDK encoder length | VERIFIED | `MimeWriterTest#base64LengthMatchesTheEncoder` green; used by `GmailValidateTest`. |
| Early Temurin 17 round-trip after 13-02 | VERIFIED (partial scope) | `gh run view 47416551716` in the earlier report: success on `3fac91c`, covering 13-01 and 13-02 only. I did not re-query it; see human item 2. |
| `LiveGmailTest` per-mode skip and partial-set rules, one report-safe line per case | VERIFIED by reading (earlier report) | File unchanged since; class compiled; absent from surefire reports. Never run, as expected. |
| Scope kept to the phase | VERIFIED | Outside `.planning`, the review fixes touched only the four files listed above; nothing in a POM, README, spec, sample or html module. |
| Prohibitions (no secret or real address in files; no dependency; commit identity) | VERIFIED | `git log --format='%an <%ae> | %cn <%ce>' d1a1580..HEAD`: all 27 commits are `Stephan Wald <stephan@morisoft.de>` for author and committer. No POM change. `TBD`, `FIXME`, `XXX` grep over the phase's code, docs and `.env.sample`: no hit. |
| Hard STOP respected | VERIFIED | No Phase 14 or 15 commits; `git status` shows only the untracked `.planning/state.json`, which I left alone. |

### Required Artifacts

| Artifact | Expected | Status | Details |
|----------|----------|--------|---------|
| `.gitignore` | Named key-file patterns | VERIFIED | `git check-ignore` behavior rechecked. |
| `gmail/MimeWriter.java` | write, encodedWords, checkWritable, base64Length | VERIFIED | Unchanged; called by `GmailTransport`. |
| `gmail/GmailTransport.java` | validate, send, 401 retry, mapping | VERIFIED | Unchanged. |
| `gmail/GmailTransportProvider.java` | id `gmail`, option `baseUrl` only | VERIFIED | Registered; Javadoc-only change since last report. |
| `google/GoogleCredentials.java` | One public class, both modes | VERIFIED | `expiresIn` guard now range-safe; no other change. |
| `BuiltInTransports.java` | Lists gmail | VERIFIED | Unchanged. |
| `LiveGmailTest.java` | Live test for both modes | VERIFIED | Compiled, tagged `live`, not run. |
| `.env.sample` | 16 Gmail variables with sources | VERIFIED | Unchanged. |
| `docs/architecture.md` | Gmail defaults and differences sections | VERIFIED | Unchanged. |

### Key Link Verification

| From | To | Via | Status |
|------|----|-----|--------|
| `BuiltInTransports` | `GmailTransportProvider` | `new GmailTransportProvider()` | WIRED |
| `GmailTransport` | `MimeWriter` | `write`, `checkWritable`, `base64Length` | WIRED |
| `SendThroughGmailTest` | `GoogleCredentials` | `withRefreshToken(...).tokenEndpoint(...)` as the account's auth | WIRED |
| `GmailTransport` | core `TokenProvider` only | `accessToken` and `freshAccessToken`; no `google` import | WIRED (`ImportRulesTest`) |
| `LiveGmailTest` | provider | `.transport("gmail")` plus `GoogleCredentials` | WIRED |
| `pom.xml` | `LiveGmailTest` | `excludedGroups live` by default, `groups live` under `-Plive` | WIRED |

### Data-Flow Trace (Level 4)

| Artifact | Data | Source | Real data | Status |
|----------|------|--------|-----------|--------|
| `GmailTransport.send` | body bytes | `MimeWriter.write(m, now)` from the `MailMessage` | Yes: `GmailRequestTest` parses the bytes WireMock received | FLOWING |
| `GmailTransport.send` | bearer token | `GoogleCredentials` reading the WireMock token endpoint | Yes: `SendThroughGmailTest` | FLOWING |
| `GoogleCredentials` token cache | expiry | `expires_in` from the token response, now range-checked | Yes: `GoogleTokenCacheTest`, `GoogleTokenErrorsTest` | FLOWING |

### Behavioral Spot-Checks

| Behavior | Command | Result | Status |
|----------|---------|--------|--------|
| Whole offline build | `./mvnw -B -ntp -o verify` | BUILD SUCCESS, 726 + 71 + 209 tests, 0 failures | PASS |
| Scoped release build and Javadoc | `./mvnw -B -ntp -o -q -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am` | exit 0 | PASS |
| Key-file ignore | `git check-ignore --no-index` on two key names and two tracked names | 2 ignored, 0 of the tracked ignored | PASS |
| Live test not run in default build | no `LiveGmailTest` surefire report, class files present | as required | PASS |
| Temurin 17 CI | not re-run | covers `3fac91c` only | see human item 2 |

### Probe Execution

Step 7c: SKIPPED. No probe scripts are declared in the plans or exist under `scripts/*/tests/`.

### Requirements Coverage

All 15 IDs are declared in the plan frontmatter: 13-01 `MIME-01..04`; 13-02 `GAUTH-01..05, GMAIL-05`; 13-03 `GMAIL-01..05`; 13-04 `TEST-05, GMAIL-05`. Each has a `[x]` line in REQUIREMENTS.md and a `Phase 13 | Complete` row in its traceability table. No ID is missing and none is orphaned.

| Requirement | Source Plan | Description | Status | Evidence |
|-------------|-------------|-------------|--------|----------|
| GAUTH-01 | 13-02 | Service-account key or key file plus `sub`; RS256 JWT | SATISFIED | `withServiceAccount`, `withServiceAccountKeyFile`; JWT test with signature check |
| GAUTH-02 | 13-02 | Refresh-token provider, no consent flow | SATISFIED | `withRefreshToken`; request body test |
| GAUTH-03 | 13-02 | 5-minute margin, single flight, `freshAccessToken` | SATISFIED | `GoogleTokenCacheTest` (10, green) |
| GAUTH-04 | 13-02 | Token errors auth-required with fixed hint or transient; no secret or Google text | SATISFIED | `GoogleTokenErrorsTest` (54, green). IN-01 stays open as a judgment call: a 3xx or unusable 2xx also maps to auth-required; same rule as the Entra client. |
| GAUTH-05 | 13-02 | One public class in `google`, no cross-package import, safe `toString` | SATISFIED | `ImportRulesTest`, `toStringShowsNoSecret` |
| MIME-01 | 13-01 | RFC 5322 header block, CRLF | SATISFIED | `MimeWriterTest`, independent parse |
| MIME-02 | 13-01 | alternative/related/mixed only with more than one child; base64 lines of at most 76 | SATISFIED | `MimeWriter.content`; independent parse tree |
| MIME-03 | 13-01 | RFC 2047 folded words, RFC 2231/8187 file names | SATISFIED | pin rows green |
| MIME-04 | 13-01 | No header or boundary injection; one independent parse check | SATISFIED | `MimeSecurityTest`, 13-01 SUMMARY, earlier re-run |
| GMAIL-01 | 13-03 | Built-in `gmail`, media upload, bearer, `baseUrl` only, provider required | SATISFIED | `SendThroughGmailTest`, `GmailAccountTest` |
| GMAIL-02 | 13-03 | `validate` limits before any token request, no address in messages | SATISFIED | `GmailValidateTest`. IN-03 open (file name and I/O cause in a `validate` message; not an address). |
| GMAIL-03 | 13-03 | 401 retried once with fresh token | SATISFIED | `GmailRequestTest`, `GmailErrorMappingTest` |
| GMAIL-04 | 13-03 | Error mapping by reason, status, HTTP status | SATISFIED offline | `GmailErrorMappingTest` (27). The `failedPrecondition` row stays low confidence until the live run. |
| GMAIL-05 | 13-02, 13-03, 13-04 | Concurrency safe, nothing logged, offline verify green | SATISFIED | Javadoc, grep, my verify run |
| TEST-05 | 13-04 | `LiveGmailTest` ready, one safe line per case, both modes | SATISFIED as "ready"; unrun | compile and skip proven; the live outcome is the owner's |

### Anti-Patterns Found

| File | Line | Pattern | Severity | Impact |
|------|------|---------|----------|--------|
| phase code, docs, `.env.sample` | - | `TBD`, `FIXME`, `XXX` | none found | - |
| `GoogleCredentials.java` | 385-407 | Non-2xx other than 429/5xx (3xx, 408) and an unusable 2xx map to auth-required (IN-01, skipped by design) | Info | Misleading hint for a proxy or wrong URL; pinned by tests; same rule as the Entra copy; the owner may refine it after the live run |
| `GmailTransport.java` | 116-119 | `validate` attaches the I/O cause and names the raw file name (IN-03, open) | Info | Possible path in an exception cause; no address |
| `GmailTransport.java` | 109-112 | 998-character subject limit guards a state the writer cannot produce (IN-04, open) | Info | GMAIL-02 asks for a subject-length limit, so it stays |

IN-02 and IN-05 were open in `13-REVIEW.md` and are now fixed; WR-01 is fixed. The three info items still open (IN-01, IN-03, IN-04) block no truth.

### Human Verification Required

#### 1. The owner's live run (the roadmap's hard STOP)

**Test:** Fill `.env` from `.env.sample` for at least one mode, then `set -a; . ./.env; set +a; ./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveGmailTest`. Check the received mails with "Show original".
**Expected:** The `live gmail ...` lines described in the STOP report in `13-04-SUMMARY.md`: every success case accepted, every error row refused, Bcc in the Bcc mailbox and absent from the To copy, inline image shown inline, `Message-ID` noted, largest accepted size noted.
**Why human:** Real Gmail cannot be reached offline and Claude sends no real mail. Unconfirmed defaults: `failedPrecondition` as sender-rejected, the MIME nesting in Gmail, Bcc as a header, From as given, the 36,700,160-byte limit under the 30 s timeout, `Retry-After`.

#### 2. Temurin 17 CI for the later commits

**Test:** Push `main` and read the CI run.
**Expected:** `./mvnw -B -ntp verify`, the scoped release build and the offline build are green on Temurin 17.
**Why human:** Only the owner pushes. The green run 47416551716 is on `3fac91c`; the Gmail transport, its tests, `LiveGmailTest`, WR-01, IN-02 and IN-05 came after it. Risk is low (the IN-02 fix uses `JsonNode.canConvertToLong`, a Jackson API already on the classpath, and IN-05 is a comment), but it has not been observed.

### Gaps Summary

No gaps. All five roadmap success criteria and the plan-level must-haves hold on HEAD, proven by an offline build I ran myself (BUILD SUCCESS, 1006 tests, 0 failures) and a green scoped release build. The two review fixes since the last report are small, correct and covered by new test rows. The status stays `human_needed` only because two things cannot be done here: the owner's live Gmail run (by design the next step before Phase 14) and a Temurin 17 CI run for the commits after `3fac91c`.

---

_Verified: 2026-12-05T03:39:47Z_
_Verifier: Claude (gsd-verifier)_
