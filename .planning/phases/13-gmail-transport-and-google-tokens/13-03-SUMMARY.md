---
phase: 13-gmail-transport-and-google-tokens
plan: 03
subsystem: gmail-transport
tags: [gmail, media-upload, error-mapping, 401-retry, wiremock, import-rules]

requires:
  - phase: 13-gmail-transport-and-google-tokens
    provides: "13-01 MimeWriter (write, checkWritable, base64Length) and the test-only MimeReader"
  - phase: 13-gmail-transport-and-google-tokens
    provides: "13-02 GoogleCredentials (refresh-token and service-account TokenProvider)"
provides:
  - "gmail.GmailTransportProvider (public): id gmail, the one option baseUrl, a TokenProvider required"
  - "gmail.GmailTransport (package-private): validate limits, media-upload send, one 401 retry, error mapping"
  - "gmail in BuiltInTransports, ImportRulesTest and TransportRegistryTest"
affects: [13-04 LiveGmailTest, docs/architecture.md Google sections, owner live run]

actuals:
  tokens: 14730   # chars/4 over the added lines of the 11 files, git diff f690c43..HEAD
  tasks: 3
  commits: 3
plan_head_before: f690c434ba3fcdc72d8ab95afdcc985350fd8707
plan_head_after: ca9ca699aa681011589d8d7d5549a26c75833788
commits: 3

tech-stack:
  added: []
  patterns:
    - "Same transport shape as SES: provider with an option switch, package-private transport, one HttpClient (HTTP/1.1, 10 s connect, 30 s request, Redirect.NEVER)"
    - "Failure messages carry the HTTP status and two pattern-allow-listed identifiers; the free text of the answer is never read"
    - "validate measures the files with Files.size first (nothing is read), then compares the exact written length"

key-files:
  created:
    - morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransportProvider.java
    - morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransport.java
    - morimail/src/test/java/de/morisoft/morimail/SendThroughGmailTest.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/StubTokenProvider.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/GmailAccountTest.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/GmailValidateTest.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/GmailErrorMappingTest.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/GmailRequestTest.java
  modified:
    - morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java
    - morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java
    - morimail/src/test/java/de/morisoft/morimail/TransportRegistryTest.java

key-decisions:
  - "The one trailing slash of baseUrl is dropped in the provider (where the value is checked); the transport only appends the send path"
  - "validate refuses an oversized attachment set as soon as the running sum of base64Length passes the limit, so the sum cannot overflow and no later file is measured"
  - "The Task 3 error rows also cover an identifier of 65 characters, an error that is not a JSON object, and a Retry-After that is a date; all print or ignore as the table says"

requirements-completed: [GMAIL-01, GMAIL-02, GMAIL-03, GMAIL-04, GMAIL-05]

duration: 14min
completed: 2026-12-04
status: complete

coverage:
  - id: D1
    description: "gmail resolves from the built-in list; one token request and one media-upload POST with message/rfc822, Bearer token and the MimeWriter body, scope gmail.send"
    requirement: GMAIL-01
    verification:
      - kind: unit
        ref: "SendThroughGmailTest#textMailGoesOutAsOneMediaUpload, TransportRegistryTest#builtInGmailResolvesWithoutAServiceLoaderEntry, GmailRequestTest#aRichMailArrivesAsOneUploadThatTheReaderParses"
        status: pass
    human_judgment: false
  - id: D2
    description: "Account options: TokenProvider required, baseUrl the only option, https or loopback http, no query, fragment or user info, port range, one trailing slash dropped; messages name the key, never the value"
    requirement: GMAIL-01
    verification:
      - kind: unit
        ref: "GmailAccountTest (20 tests)"
        status: pass
    human_judgment: false
  - id: D3
    description: "Limits before any token request: 500 recipients, 998-character subject, writer refusals, files-only guard, exact encoded length (100 under passes, up to 200 over fails)"
    requirement: GMAIL-02
    verification:
      - kind: unit
        ref: "GmailValidateTest (7 tests); seen red with the exact-length threshold raised by 300 bytes"
        status: pass
    human_judgment: false
  - id: D4
    description: "A 401 gets one fresh token and the same bytes; a second 401 is auth-required"
    requirement: GMAIL-03
    verification:
      - kind: unit
        ref: "GmailRequestTest#a401IsRetriedOnceWithTheSameBytesAndTheFreshToken, GmailErrorMappingTest#aSecond401IsAuthRequiredAfterOneRetryWithAFreshToken"
        status: pass
    human_judgment: false
  - id: D5
    description: "Error table, one stub per row, exact messages, no address or token in any message (seen red with error.message appended: 25 of 27 rows failed)"
    requirement: GMAIL-04
    verification:
      - kind: unit
        ref: "GmailErrorMappingTest (23 table rows plus 401, redirect, dropped connection, timeout)"
        status: pass
    human_judgment: false
  - id: D6
    description: "Thread-safety Javadoc, no logging in gmail or google, import rule seen red twice, offline verify and scoped release build"
    requirement: GMAIL-05
    verification:
      - kind: unit
        ref: "ImportRulesTest, PublicTypesDocumentThreadSafetyTest"
        status: pass
      - kind: other
        ref: "./mvnw -B -ntp -o -q verify exit 0; ./mvnw -B -ntp -q -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am exit 0"
        status: pass
    human_judgment: false
  - id: D7
    description: "How Gmail answers the real calls: whether 400 failedPrecondition is what a bad delegation returns, whether Retry-After ever arrives, whether a 34 MB upload completes within the 30 s timeout, how Gmail parses the written Bcc header"
    verification: []
    human_judgment: true
    rationale: "Only the owner's live run against Gmail shows it; the error mapping for these rows is the documented guess"
---

# Phase 13 Plan 03: The gmail transport, end to end Summary

**The built-in `gmail` transport sends a `MimeWriter` message as one `message/rfc822` media upload with a bearer token (retrying a 401 once with a fresh token), refuses over-limit mail before any token request, and maps every Gmail answer to transient, permanent, sender-rejected or auth-required using only the HTTP status and two allow-listed identifiers; all of it is proven against WireMock through the real `GoogleCredentials`.**

## Performance

- **Duration:** about 14 min
- **Started:** 2026-12-04T20:15Z
- **Completed:** 2026-12-04T20:30Z
- **Tasks:** 3 (one tracer, two auto)
- **Files:** 11 (8 created, 3 modified)
- **Module tests after the plan:** 719 run, 0 failures, 0 errors, 0 skipped (657 after 13-02; new: 20 `GmailAccountTest`, 7 `GmailValidateTest`, 27 `GmailErrorMappingTest`, 5 `GmailRequestTest`, 1 `SendThroughGmailTest`, 2 `TransportRegistryTest`)

## Task Commits

1. **Task 1 (tracer): register gmail as a built-in transport** - `dbdd60f` (feat)
2. **Task 2: prove the account options and limits** - `bb06e36` (test)
3. **Task 3: map Gmail errors and retry a 401 once** - `ca9ca69` (feat)

The tracer gate (the tracer `<verify>` set plus the full offline verify) passed before Task 2 started, and `SendThroughGmailTest` runs again inside the Task 3 command.

## Google pages read before coding (2026-12-04)

Fetched raw with curl and read as text; Plan 13-04 moves the findings into `docs/architecture.md`.

| Page | Read for | Result |
|------|----------|--------|
| `https://gmail.googleapis.com/$discovery/rest?version=v1` (revision 20261201) | `users.messages.send` `mediaUpload`, `rootUrl` | `"maxSize": "36700160"`, `"accept": ["message/*"]`, simple upload path `/upload/gmail/v1/users/{userId}/messages/send`, `rootUrl` `https://gmail.googleapis.com/`; scopes listed: `mail.google.com`, `gmail.addons.current.action.compose`, `gmail.compose`, `gmail.modify`, `gmail.send`, `gmail.send.self`. `maxSize` is the expected 36700160, so the constant was coded without asking |
| `.../gmail/api/reference/rest/v1/users.messages/send` | upload URI, size and types | Prints "Upload URI, for media upload requests: POST https://gmail.googleapis.com/upload/gmail/v1/users/{userId}/messages/send" and no maximum size or accepted types, as RESEARCH found |
| `.../gmail/api/guides/uploads` | upload types, host | `uploadType=media` described as "for quick transfer of smaller files, for example, 5 MB or less"; its example uses host `www.googleapis.com`, which the reference page and `rootUrl` do not |
| `.../gmail/api/guides/handle-errors` | reasons, retry | `dailyLimitExceeded`, `rateLimitExceeded`, `userRateLimitExceeded` shown as `errors[].reason`; mail-sending and bandwidth limits answer "with a retry time"; no `Retry-After` header is named |
| `.../gmail/api/reference/quota` | quota | Fetched (HTTP 200); no value in this plan comes from it |

Differences from RESEARCH's table: none new. Rows 1 (no size on the reference page, discovery document used), 2 (host `gmail.googleapis.com`), 3 (guide says 5 MB for media), 8 (`failedPrecondition` is not on the errors page), 9 (no `Retry-After` named) and 11 (discovery lists two more scopes than the reference page) all still hold as written. The code follows them: host `https://gmail.googleapis.com`, scope `gmail.send` only.

## Task 1 proof: `ImportRulesTest`, four runs

1. Red, after `BuiltInTransports` imported the gmail provider and before `ImportRulesTest` knew the package:
   `Expecting empty but was: ["src/main/java/de/morisoft/morimail/BuiltInTransports.java: imports de.morisoft.morimail.gmail.GmailTransportProvider"]`
2. Green, after `GMAIL_PACKAGE` was added to `BUILT_IN_PACKAGES` and `SEPARATE_PACKAGES` and the Javadoc bullets were updated.
3. Red, with a temporary `PROBE` constant naming `de.morisoft.morimail.google.GoogleCredentials` in `GmailTransport`:
   `Expecting empty but was: ["src/main/java/de/morisoft/morimail/gmail/GmailTransport.java: mentions de.morisoft.morimail.google"]`
4. Green, probe removed (`grep -c PROBE` prints 0).

Other red checks (seen, then reverted): raising the exact-length threshold by 300 bytes made `theExactEncodedLengthDecidesJustOverTheLimit` fail; appending `error.message` to the failure message made 25 of the 27 error-mapping tests fail.

## Gates

- `grep -c 'new GmailTransportProvider()'` in `BuiltInTransports.java`: 1; `grep -c '36_700_160L'` in `GmailTransport.java`: 1.
- Imports of `google|graph|entra|ses` or `PROBE` in the two gmail main files: 0 and 0.
- No logging: `grep -rlE 'System\.Logger|getLogger|System\.(out|err)'` over `gmail` and `google` prints nothing.
- `grep -c '"message"'` in `GmailTransport.java`: 0 (a path lookup by the quoted name turns it to 1, seen in the mutation).
- `failedPrecondition|FAILED_PRECONDITION` in `GmailTransport.java`: 2 lines.
- Commit check from the plan: `commit check: ok` for all three task commits.
- No POM is in the diff (`git diff f690c43..HEAD --stat -- '*pom.xml'` prints nothing), so no dependency was added.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 1 - Bug] NullPointerException on a 403 without a reason**
- **Found during:** Task 3 (the row "403 empty body")
- **Issue:** `Set.of(...).contains(null)` throws, so a 403 answer with no `errors[0].reason` crashed `failure` instead of giving auth-required.
- **Fix:** the quota check reads `reason != null && QUOTA_REASONS.contains(reason)`.
- **Files modified:** `morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransport.java`
- **Commit:** `ca9ca69` (the row stays in `GmailErrorMappingTest`)

**2. [Rule 3 - Blocking] The plan's commit check rejected the plan's own test input**
- **Found during:** Task 3 (running the commit check on all three commits)
- **Issue:** the plan names `https://user@mail.example.com` as a baseUrl with user info; the check's address pattern accepts only `@example.com` and `@example.org` exactly, so it flagged that line in the Task 2 commit.
- **Fix:** the input is `https://user@example.com` (same rule tested). The Task 2 commit was amended with a fixup and an autosquash rebase over the two unpushed task commits (hashes changed from `37cc777` and `ea775e3` to `bb06e36` and `ca9ca69`); nothing was on a remote, the tree was clean apart from the orchestrator's `.planning/state.json`, and the full verify was re-run afterwards.
- **Files modified:** `morimail/src/test/java/de/morisoft/morimail/gmail/GmailAccountTest.java`
- **Commit:** `bb06e36`

**3. [Plan-expected edit] `TransportRegistryTest`** (test-only, forced by the built-in list line): two new tests (`builtInGmailResolvesWithoutAServiceLoaderEntry`, `externalGmailIsRejectedAsDuplicateOfTheBuiltIn`) and three changed expectations (`containsExactly("graph", "ses", "gmail")`, `doesNotContain("graph", "ses", "gmail")`, the Available text `gmail, graph, recording, ses`). `ImportRulesTest` changed as the plan said.

### Choices that differ in detail from the plan text (not behaviour)

- The plan's redirect and "token never leaves" ideas are covered by one test, `aRedirectIsNotFollowed` (one request, no request to the `Location` target); a second test with the same assertions was dropped under Rule 0.
- The files-only guard stops at the first file that takes the running sum over the limit; the plan said "the sum over all attachment files". Same outcome, no overflow, fewer `Files.size` calls.
- The sizes in the exactness tests are chosen by a small binary search over `MimeWriter.base64Length`; the written length is asserted to be 14 to 100 bytes under and 1 to 200 bytes over the limit, so a one-byte `Date` difference between the two writes cannot flip the result.
- The file-size guard test uses the sparse 27,000,000-byte file only; a multi-gigabyte file to prove that nothing is read was left out because `setLength` is not sparse on every filesystem.

**Total deviations:** 2 auto-fixed (1 Rule 1, 1 Rule 3), 1 plan-expected test edit. **Impact:** none on behaviour beyond the bug fix.

## Known Stubs

None.

## Threat Flags

None. The surface added (bearer token to a configurable `baseUrl`, error text, upload size) is the one the plan's register covers: answer text is never read, `baseUrl` is restricted and redirects are not followed, an empty or header-unsafe token causes no request, oversized files are refused from `Files.size`, the scope is `gmail.send` and the path is the fixed `me`.

## Issues Encountered

None beyond the two deviations.

## Open for the live run (13-04 and the owner)

- Whether Gmail answers a bad delegation with 400 `failedPrecondition` (low-confidence row, accepts both `errors[0].reason` and `error.status`).
- Whether a `Retry-After` header ever arrives on 429 and the quota 403s.
- Whether a message near 34 MB uploads within the 30 s request timeout (`uploadType=media` is documented for 5 MB or less).
- How Gmail handles the written `Bcc` header, inline images and empty attachments (carried over from 13-01).

## Next Phase Readiness

Ready for 13-04: `LiveGmailTest`, the `.env.sample` Gmail block, the `docs/architecture.md` Google sections (this summary's page table above is the input) and the STOP report. The core changed only by one list entry.

## Self-Check: PASSED

- Files exist: both main classes, `SendThroughGmailTest`, `StubTokenProvider`, `GmailAccountTest`, `GmailValidateTest`, `GmailErrorMappingTest`, `GmailRequestTest` (all FOUND).
- Commits `dbdd60f`, `bb06e36`, `ca9ca69` are ancestors of HEAD; `git rev-list --count f690c43..HEAD` printed 3 before this summary.
- The plan's commit check printed `commit check: ok`; `./mvnw -B -ntp -o -q verify` and the scoped release build exit 0.
