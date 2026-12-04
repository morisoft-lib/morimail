---
phase: 13-gmail-transport-and-google-tokens
plan: 02
subsystem: google-tokens
tags: [oauth2, jwt, rs256, refresh-token, service-account, token-cache, wiremock]

requires:
  - phase: 13-gmail-transport-and-google-tokens
    provides: "13-01 MIME writer (the Temurin 17 round-trip in Task 3 covers it too)"
provides:
  - "google.GoogleCredentials: the one public class of package google, a TokenProvider for refresh-token and service-account mode"
  - "ImportRulesTest keeps google apart from the core and from graph, entra and ses"
affects: [13-03 GmailTransport tests (use withServiceAccount / withRefreshToken against WireMock), 13-04 LiveGmailTest]

actuals:
  tokens: 16633   # chars/4 over the added lines of the 5 files, git diff e29807e..d4c8594
  tasks: 2        # of 3; Task 3 (owner push and Temurin 17 CI) is pending
  commits: 2
plan_head_before: e29807e580b5beae050b788bffb32f1f86c8a7c3
plan_head_after: d4c8594030f3b5b3b0775e38310deff72186e3de
commits: 2

tech-stack:
  added: []
  patterns:
    - "One lock, one volatile cached token, usable until expires_in minus 5 minutes; failures never cached"
    - "Fixed-hint error messages: HTTP status, allow-listed OAuth error, hint written in the library; server text never read"
    - "Key-file parse errors carry no cause, so no JDK message can hold key bytes"

key-files:
  created:
    - morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java
    - morimail/src/test/java/de/morisoft/morimail/google/GoogleCredentialsTest.java
    - morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenCacheTest.java
    - morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenErrorsTest.java
  modified:
    - morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java

key-decisions:
  - "An expires_in above 31,536,000 is an unusable answer (auth-required), not clamped as in the Entra copy; the plan's range 1 to 31,536,000 is exact"
  - "Test keys are static final fields of GoogleCredentialsTest (made at class load) instead of @BeforeAll, so the cache and error tests can share them without a helper class"
  - "No toString override on GoogleCredentials; a test pins the identity string"

requirements-completed: [GAUTH-01, GAUTH-02, GAUTH-03, GAUTH-04, GAUTH-05]

duration: 10min (Tasks 1-2; the Task 3 wait is not counted)
completed: 2026-12-04
status: partial   # Tasks 1-2 done and committed; Task 3 (owner push, Temurin 17 CI) pending

coverage:
  - id: D1
    description: "Refresh-token mode: form fields exactly client_id, client_secret, refresh_token, grant_type, no scope; Content-Type form-urlencoded"
    requirement: GAUTH-02
    verification:
      - kind: unit
        ref: "GoogleCredentialsTest#refreshTokenBecomesAccessToken, #blankOrNullArgumentsAreRefusedByName"
        status: pass
    human_judgment: false
  - id: D2
    description: "Service-account mode: RS256 JWT header and claims, constant audience, iat minus 30 s, exp plus 600 s, signature verifies with the matching key only, key-file checks"
    requirement: GAUTH-01
    verification:
      - kind: unit
        ref: "GoogleCredentialsTest#serviceAccountKeyFileBecomesAccessToken, #noKidWithoutAKeyId, #keyFileWithoutKeyIdWorks, #keyFileRefusalsNameTheFieldOrThePathOnly, #aMissingKeyFileNamesThePath, #serviceAccountArgumentsAreChecked"
        status: pass
    human_judgment: false
  - id: D3
    description: "Cache per scope with a 5-minute margin, one request for 8 concurrent callers, freshAccessToken drops only the rejected token"
    requirement: GAUTH-03
    verification:
      - kind: unit
        ref: "GoogleTokenCacheTest (10 tests, service-account case included)"
        status: pass
    human_judgment: false
  - id: D4
    description: "Status rule, fixed hints for all 13 listed errors, Retry-After, unusable answers, no secret or server text in any message (seen red with error_description added to the message)"
    requirement: GAUTH-04
    verification:
      - kind: unit
        ref: "GoogleTokenErrorsTest#noMessageHoldsASecretOrServerText and the parameterized rows"
        status: pass
    human_judgment: false
  - id: D5
    description: "google stays apart from core, entra, graph and ses (seen red first); Javadoc states thread safety; scoped release build green"
    requirement: GAUTH-05
    verification:
      - kind: unit
        ref: "ImportRulesTest, PublicTypesDocumentThreadSafetyTest"
        status: pass
      - kind: other
        ref: "./mvnw -B -ntp -q -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am exit 0"
        status: pass
    human_judgment: false
  - id: D6
    description: "Temurin 17 behaviour of RS256 signing, PKCS#8 parsing and the MIME writer"
    verification: []
    human_judgment: true
    rationale: "Only JDK 21 is installed here; the owner's push and the CI run of it are the proof (Task 3, pending)"
---

# Phase 13 Plan 02: GoogleCredentials for both Google auth modes Summary

**One public class, `google.GoogleCredentials`, gets Google access tokens from a refresh token or as a service account with an RS256 JWT and the JSON key file, caches them per scope (single flight under concurrency), and turns every failure into auth-required with a fixed hint or transient, with no secret and no Google text in any message; Tasks 1 and 2 are committed, Task 3 (the owner's push and the Temurin 17 CI run) is pending.**

## Performance

- **Duration:** about 10 min for Tasks 1-2
- **Started:** 2026-12-04T18:14Z
- **Completed (Tasks 1-2):** 2026-12-04T18:24Z
- **Tasks:** 2 of 3 done; Task 3 is a human-action checkpoint
- **Files:** 5 (4 created, 1 modified)

## Accomplishments

- `GoogleCredentials` works in both modes against WireMock with the request shapes Google documents; the RS256 signature is checked with the matching public key and fails with another key.
- Cache, margin, single flight and `freshAccessToken` behave as in `EntraClientCredentials` (structure copied, nothing imported).
- Module test count after the plan: 657 run, 0 failures, 0 errors, 0 skipped (the module was 584 after 13-01).
- `./mvnw -B -ntp -o -q verify` exits 0; the scoped release build (`-Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am`, Javadoc strictness included) exits 0.

## Task Commits

1. **Task 1 (tracer): refresh token to access token, import rule** - `06c192e` (feat)
2. **Task 2: service-account mode, key file, cache and error proofs** - `d4c8594` (feat)
3. **Task 3: owner push and Temurin 17 CI** - pending (human action)

The tracer gate (re-run of the tracer `<verify>` plus the full offline verify) passed before Task 2 started.

## Task 1 proof: `ImportRulesTest`, red then green

Red, after adding `GOOGLE_PACKAGE` and before the class existed (`./mvnw -B -ntp -o -q -pl morimail test -Dtest=ImportRulesTest`):

```
java.lang.AssertionError:
[google files]
Expecting actual not to be empty
	at de.morisoft.morimail.ImportRulesTest.coreImportsOnlyTheJdkAndKeepsTransportPackagesApart(ImportRulesTest.java:78)
[ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0
```

Green after `GoogleCredentials` and `GoogleCredentialsTest` existed: the command `-Dtest='GoogleCredentialsTest,ImportRulesTest'` exited 0.

Second red check (Task 2): with `error_description` temporarily appended to the token failure message, `GoogleTokenErrorsTest#noMessageHoldsASecretOrServerText` failed on "...get a new one Bad for someone@example.org, leak, secret-0, refresh-0"; the change was reverted (`grep -c 'error_description")'` on the class prints 0).

## Google pages read before coding (2026-12-04)

| Page | Read for | Result |
|------|----------|--------|
| https://developers.google.com/identity/protocols/oauth2/web-server ("Refresh an access token") | refresh request fields, DPoP, error values | Fields `client_id`, `client_secret` (marked Optional), `grant_type=refresh_token`, `refresh_token`, as in RESEARCH. No difference from RESEARCH |
| https://developers.google.com/identity/protocols/oauth2/service-account | claims, RS256, `aud`, the `exp` limit, grant type, JWT error table | `alg` RS256, `typ` JWT, optional `kid`; `aud` "is always https://oauth2.googleapis.com/token"; `exp` maximum 1 hour after `iat`; the "more than 65 mins" clock case; grant type `urn:ietf:params:oauth:grant-type:jwt-bearer`; the signature must be "without newlines or padding equal signs". No difference from RESEARCH |

Two notes for the Plan 13-04 move into `docs/architecture.md`, neither a change of behaviour:

- Of the 13 allow-listed error values, `unsupported_grant_type` appears on neither of the two pages today (it is the standard OAuth value and stays in the list as the plan specified). The other 12 were found: the web-server page names `invalid_grant`, `invalid_client`, `access_denied`, `admin_policy_enforced`, `org_internal`, `deleted_client`, `invalid_request`, `invalid_dpop_proof`, `use_dpop_nonce`; the service-account page adds `unauthorized_client`, `invalid_scope` and `disabled_client`.
- The refresh request page now documents an optional `DPoP` header for DPoP-bound refresh tokens. The library does not send one; `invalid_dpop_proof` and `use_dpop_nonce` get a fixed hint saying so.

## Public signatures (Plans 13-03 and 13-04 use these)

`package de.morisoft.morimail.google; public final class GoogleCredentials implements TokenProvider`

```java
public static GoogleCredentials withRefreshToken(String clientId, String clientSecret, String refreshToken)
public static GoogleCredentials withServiceAccount(String clientEmail, PrivateKey privateKey, String privateKeyId, String subject)
public static GoogleCredentials withServiceAccountKeyFile(Path keyFile, String subject)
public GoogleCredentials tokenEndpoint(URI endpoint)   // https, or http for localhost, 127.0.0.1, [::1]
@Override public String accessToken(String scope) throws MailException
@Override public String freshAccessToken(String scope, String rejectedToken) throws MailException
```

Package-private, for same-package tests only: `static final URI TOKEN_ENDPOINT`, `GoogleCredentials forTest(Clock clock, Duration requestTimeout)`. Tests in other packages (`gmail`) reach the class through `tokenEndpoint(URI)` and a real `HttpClient` against WireMock, with `Clock.systemUTC()` and the 30 s request timeout; the 13-03 plan has its own `StubTokenProvider` for the transport tests.

## Deviations from Plan

### Auto-fixed Issues

None in the delivered code. Two of my own test assertions were too strict on first run and were corrected before the Task 2 commit: the key-file refusal test forbade the words `service_account` and `BEGIN` in messages, but the fixed message texts name the expected type and the `BEGIN PRIVATE KEY` marker; it now forbids the dashed PEM marker, the base64 start `MII`, the e-mail address and the key id instead. A cache test used 3299 s as "still inside the margin" where the margin ends exactly at 3299 s for `expires_in` 3599; it now uses 3298 s.

### Choices that differ in detail from the plan text (not behaviour)

- `expires_in` above 31,536,000 is rejected as unusable instead of being clamped, so the range in the plan (1 to 31,536,000) holds exactly (the Entra copy clamps).
- Test keys are `static final` fields of `GoogleCredentialsTest` rather than `@BeforeAll` fields, so `GoogleTokenCacheTest` and `GoogleTokenErrorsTest` can use them when run alone.
- Plan 13-02 touches no POM and adds no dependency.

**Total deviations:** 0 auto-fixed in code. **Impact:** none.

## Known Stubs

None.

## Threat Flags

None. The new surface (token endpoint, key file, assertion) is the one the plan's threat register covers (disclosure, endpoint spoofing, audience and clock, header-unsafe token, key file, concurrency). No key, key JSON, secret or token is committed: `git ls-files -- '*.json' '*.pem' '*.p8' ':(exclude).planning'` prints nothing, and the tests write key JSON only into `@TempDir`.

## Task 3: Temurin 17 round-trip

Status: pending. The owner pushes `main` (22 commits ahead of `origin/main` at the time of writing; the 13-01 and 13-02 commits and the summaries are among them) and the CI run of that push must be green in all three steps.

Temurin 17 CI (mid-phase, 13-02 Task 3): pending (to be replaced by `green on SHORT_SHA (verify, scoped release build, offline build)` after the owner's push; the owner may instead waive it and leave the check to the Plan 13-04 STOP report)

## Issues Encountered

None.

## Next Phase Readiness

13-03 (`GmailTransport`) can start once the Task 3 line above says green or the owner waives it (ROADMAP Phase Gates). The code is ready: `GoogleCredentials` has no open question other than runtime behaviour on JDK 17.

## Self-Check: PASSED

- Files exist: `GoogleCredentials.java`, `GoogleCredentialsTest.java`, `GoogleTokenCacheTest.java`, `GoogleTokenErrorsTest.java`, `ImportRulesTest.java` (all FOUND).
- Commits `06c192e` and `d4c8594` are ancestors of HEAD; `git rev-list --count e29807e..HEAD` printed 2 before this summary.
- The plan's commit check printed `commit check: ok`; acceptance greps: `GOOGLE_PACKAGE` count 3, `SHA256withRSA` count 1, `PSSParameterSpec|RSASSA-PSS` count 0, imports of `entra|graph|ses|gmail` count 0, tracked key fixtures none.
- `./mvnw -B -ntp -o -q verify` exits 0 on the final state; the scoped release build exits 0.
