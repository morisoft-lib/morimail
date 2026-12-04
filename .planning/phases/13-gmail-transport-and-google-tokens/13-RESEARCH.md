# Phase 13: Gmail Transport and Google Tokens - Research

**Researched:** 2026-12-04
**Domain:** Hand-written RFC 5322/MIME message, Google OAuth 2.0 token client (service-account JWT bearer and refresh token), Gmail `users.messages.send` media upload, all on the JDK plus Jackson, proven offline with WireMock
**Confidence:** HIGH for Google endpoints, claims, scope, size figure, error shapes and the JDK crypto/MIME mechanics (read raw this session and run here); MEDIUM for Gmail runtime behaviour (Bcc, From, size ceiling, `failedPrecondition`), which only the owner's live run can settle

The milestone research in `.planning/research/` (SUMMARY, STACK, ARCHITECTURE, PITFALLS, FEATURES) is taken as the base and not repeated. This file verifies the Google pages again today, reads the code that must be mirrored, names exact files, and records the points where this session's reading sharpens or contradicts that research.

<user_constraints>
## User Constraints (from CONTEXT.md)

### Locked Decisions

**Carried forward (settled before this discussion; do not re-ask)**
- Request shape: media upload, `POST /upload/gmail/v1/users/me/messages/send?uploadType=media`, `Content-Type: message/rfc822` (GMAIL-01). The research default of a JSON `raw` body is dropped.
- One public class, `GoogleCredentials`, in package `google`, with two factory families. Package `google` imports no other transport or auth package, and `gmail` does not import `google`.
- Every body part is base64 (no quoted-printable).
- The RFC 2047 encoder is a separate copy in `gmail` (the import rule forbids sharing it with `ses`). It folds with `CRLF SP`, and a test pins the encoded words of both copies equal.
- 400 `failedPrecondition` maps to sender-rejected (low confidence, settled live).
- The token endpoint is a constant (`https://oauth2.googleapis.com/token`), and the key file's `token_uri` is ignored. JWT `iat` = now - 30 s, `exp` = `iat` + 600 s. The JWT is RS256 (`SHA256withRSA`), not PS256.
- ASCII-safe file names are written as plain quoted strings. Only non-ASCII names use RFC 2231 `filename*`.
- The independent MIME parse check is a one-time run that is recorded (Python `email` strict parse). No script is committed.
- `LiveGmailTest` gets one optional blocked-attachment-type case behind its own variable, so LATER-07 has evidence.
- Live-only questions get no speculative fallback in code: Bcc stripping, From rewriting, the real size ceiling, `Message-ID` and the meaning of `failedPrecondition`.
- Order (research): `.gitignore` first. Then the MIME writer with a test-only reader. Then `GoogleCredentials`, with the import-rule test extended in the commit that creates `google`. Then the provider and transport, with the built-in list line, `TransportRegistryTest` and the import-rule test in one commit. `LiveGmailTest`, the `.env.sample` block and the phase gate come last.

**Live test: cases and auth modes**
- D-01: `LiveGmailTest` runs the full case set once per configured auth mode: service account (Workspace) and refresh token (personal @gmail.com). A mode whose variables are not set is skipped. The other mode still runs.
- D-02: The case set per mode: plain; umlaut subject and display name; attachment; inline image; Bcc to a second mailbox; foreign From; the size ladder (optional, D-04); a blocked attachment type (optional); the error rows (D-05, D-06).
- D-03: The test prints one report-safe line per case and mode: the mode, the case, the outcome category, and the status and reason where relevant. It prints no key, client ID, project ID, token or assertion. Addresses appear only where the owner supplied them. Same rule as LiveSesTest D-05.

**Size constant and ladder**
- D-04: The `validate` size constant is the media-upload limit from the current Google page (expected 35 MB). The executor copies the exact figure and unit from the page and cites it with a date. It is checked against the encoded message bytes, which is what is actually uploaded. The live ladder corrects it in Phase 14. If the page gives no clear figure, the executor stops and asks the owner instead of guessing.
- D-04a: An optional ladder variable sends mails of roughly 5, 15, 25 and 34 MB (encoded) in each mode. Each step is reported, and the line names the largest size accepted. A rejected step does not stop the remaining cases.

**Error rows**
- D-05: Always run (the test produces them itself): refresh-token mode: a wrong client secret; service-account mode: a private key that does not match the key id or client email (the test generates a throwaway key).
- D-06: Optional, each behind its own variable: a revoked refresh token, a service account without domain-wide delegation, and a mailbox (`sub`) outside the domain. Each line records the category, HTTP status, OAuth `error` or Gmail `reason`/`status`, and whether `Retry-After` was present.

**Test accounts and variables**
- D-07: The owner has a Workspace domain for the service account, a personal @gmail.com account for the refresh token, a second mailbox for Bcc, and a verified send-as alias as well as an unrelated address for the From cases. The From case therefore runs two sends when both variables are set: alias From and foreign From. Each reports kept, rewritten or refused.
- D-08: Variable names follow the `MORIMAIL_DEV_*` convention with a `GMAIL_` infix (for example `MORIMAIL_DEV_GMAIL_SA_KEY_FILE`, `MORIMAIL_DEV_GMAIL_SA_SUBJECT`, `MORIMAIL_DEV_GMAIL_RT_CLIENT_ID`, `MORIMAIL_DEV_GMAIL_RT_CLIENT_SECRET`, `MORIMAIL_DEV_GMAIL_RT_REFRESH_TOKEN`, `MORIMAIL_DEV_GMAIL_TO`, `MORIMAIL_DEV_GMAIL_BCC`, `MORIMAIL_DEV_GMAIL_ALIAS_FROM`, `MORIMAIL_DEV_GMAIL_FOREIGN_FROM`, `MORIMAIL_DEV_GMAIL_SIZE_LADDER`, `MORIMAIL_DEV_GMAIL_BLOCKED_TYPE`, and the optional error-row variables). The planner chooses the exact names. In `.env.sample`, each variable gets a comment saying where its value comes from, with empty values and `example.com`/`example.org` examples only.

### Claude's Discretion (mechanics; recorded as correctable)
- Recipient display names (To, Cc, Reply-To) are written like From's: RFC 2047 encoded when non-ASCII, and quoted when they hold specials. `MailAddress` already carries `displayName`.
- Subject limit in `validate`: 998 characters on the unencoded subject, with a message that names the limit only.
- JSON key file: reject at construction a `type` other than `service_account`, or a missing `client_email`/`private_key`. The message names the field, never its value.
- HTTP client settings follow SES: 10 s to connect, 30 s per request, `Redirect.NEVER`, HTTP/1.1. `baseUrl` follows the Graph/SES rule (https, or http for loopback only).
- Test keys are generated in `@TempDir`. No PEM fixture is committed.
- `.gitignore` patterns are named: for example `*service-account*.json`, `client_secret*.json` and a `*-sa-key.json`-style pattern, chosen by the planner. Not `*.json`. The patterns are proven with `git check-ignore` and `git add -A --dry-run`.

### Deferred Ideas (OUT OF SCOPE)
None. The discussion stayed within the phase scope. LATER-06/07/08 stay owner decisions after the live report. (Sample integration is Phase 14, docs Phase 15; not part of this phase.)
</user_constraints>

<phase_requirements>
## Phase Requirements

| ID | Description | Research Support |
|----|-------------|------------------|
| GAUTH-01 | Service-account provider from key (client email, PKCS#8 key, key id) or JSON key file plus `sub`; RS256 JWT bearer | "JDK PKCS#8 and RS256" and Code Example 1 (run here, verified by OpenSSL); claims and grant verified on the Google service-account page; key-file shape verified on the IAM keys page |
| GAUTH-02 | Provider from client ID, client secret, refresh token; no consent flow, no store | Refresh request fields verified on the web-server page ("Refresh an access token"); `client_secret` is "Optional" on Google's page, required by this library |
| GAUTH-03 | 5-minute margin cache, single flight, `freshAccessToken` | Mirror `EntraClientCredentials` lines 273-324 (quoted below); concurrency test pattern in `EntraTokenCacheTest` |
| GAUTH-04 | Token 4xx auth-required with fixed hint per OAuth `error`; 429/5xx/I/O transient; no secret or free text | Verified `error` value list and meanings (service-account page "JWT error codes", web-server page errors); fixed-hint table below |
| GAUTH-05 | One public class `GoogleCredentials` in package `google`; `toString` reveals no secret | Import-rule edits listed exactly; `PublicTypesDocumentThreadSafetyTest` needs "thread" or "immutable" in the Javadoc |
| MIME-01 | RFC 5322 message, CRLF, From (display name), To, Cc, Bcc, Reply-To, Subject, Date, MIME-Version | MIME writer design; `Date` pattern run here |
| MIME-02 | alternative/related/mixed only with more than one child; base64 bodies, 76-char lines, bracketed Content-ID | Nesting table, JDK MIME encoder layout run here, RFC 2045 base64 alphabet check |
| MIME-03 | RFC 2047 words folded with `CRLF SP`; folded recipient lists; RFC 2231 `filename*` for non-ASCII names | RFC 2047 s2 and RFC 8187 attr-char quoted from the RFCs fetched this session; `SesTransport` encoder to copy |
| MIME-04 | No value can inject a header or boundary; independent parse check | Header-safety rules (what `Mail.build()` does and does not check); the Python check script, run here with two negative controls |
| GMAIL-01 | Built-in `gmail`, media upload POST, bearer token, scope `gmail.send`, option `baseUrl` only, auth required | Upload URL and `accept: message/*` verified in Google's discovery document; scope verified on the send reference page |
| GMAIL-02 | `validate` before any token request: 500 recipients, encoded size constant, subject length | 500 verified on the quota page; size constant finding (Open Question 1) |
| GMAIL-03 | 401 retried once with `freshAccessToken` | Mirror `GraphTransport.send` |
| GMAIL-04 | Error mapping by `reason`, then `status`, then HTTP status | Error shapes verified (handle-errors page and Google's API error model); mapping table and stub list below |
| GMAIL-05 | Thread safety Javadoc; nothing logged; `mvn verify` offline | Test checks named; no logging in transport |
| TEST-05 | `LiveGmailTest`, tag `live`, one report-safe line per case and mode | `LiveSesTest` structure; observability limits of the `gmail.send` scope noted |
</phase_requirements>

## Summary

The phase is a clean mirror of two existing patterns: `EntraClientCredentials` (token client: lock, cache, margin, `freshAccessToken`, status mapping, JWT assembly) becomes `google.GoogleCredentials`, and `SesTransport` plus `SesTransportProvider` (options check, `validate`, hand-built payload, allow-listed error identifiers, no free text) becomes `gmail.GmailTransport` plus `gmail.GmailTransportProvider`. The one genuinely new piece of code is the MIME writer, which has no precedent in the repository, no permitted library, and is the riskiest part. Everything else is copy-and-adapt. No new dependency, plugin or version is needed (Rule 0 kept).

Google's pages were re-read raw today and agree with the milestone research on endpoint, scope, JWT claims, grant types and the error list, with six differences worth a note in `docs/architecture.md` (section "Differences from the Google documentation to add", below). Two of them matter for planning. First, **the Gmail `users.messages.send` reference page no longer prints an upload size or accepted media types**, so D-04's "copy the figure from the page" cannot be done literally; the only authoritative figure is Google's own machine-readable discovery document (revision 20261201): `"maxSize": "36700160"` (exactly 35 MiB), `"accept": ["message/*"]`. D-04 says to stop and ask when the page gives no clear figure, so this is Open Question 1 (low-stakes, recommended answer given). Second, Gmail's own 25 MB limit is stated "before encoding", and 25 MB of raw data encodes to about 34.2 MB, so the 35 MiB media ceiling and the 25 MB mail limit nearly coincide; the planned ladder step at 34 MB encoded cannot tell them apart (see Open Question 3).

The independent MIME check is feasible offline on this box: Python 3.14.4 is installed and its `email` package is a real independent parser. A check script was written and run here against a good message and two deliberately broken ones (bare LF; missing closing boundary); it passes the good one and fails both bad ones. It lives in the scratchpad, is not committed, and the executor re-creates it from Code Example 5.

**Primary recommendation:** Build in four plans in the CONTEXT order (gitignore + MIME writer; `GoogleCredentials`; provider + transport + registration; `LiveGmailTest` + `.env.sample` + gate), copy the Entra and SES code shapes literally, nest MIME as mixed > related > alternative, estimate the encoded size with the exact base64 formula and prove the estimate against the real writer output, and settle the size constant (36,700,160 from the discovery document) with the owner in the first plan.

## Project Constraints (from CLAUDE.md)

Extracted from `/home/coder/morimail/CLAUDE.md` and `/home/coder/morimail/.claude/CLAUDE.md` (same authority as locked decisions):

- Rule 0: simplest code; only two extension points (`TransportProvider`, `TokenProvider`); no further interface, SPI, factory, strategy or abstract base class; no reflection, DI, frameworks; no option or flag the spec does not ask for; prefer one class over several forwarding classes.
- Library jar dependency: Jackson only. No vendor SDK, no Angus/Jakarta Mail even in test scope. Ask before adding any dependency.
- Public repo, permanent history: no secret, tenant ID, real address, internal host, customer name, real Google client/project/key ID in any file, fixture, commit message. Use `example.com`, `example.org`, zero GUIDs. No PEM or Google key-file fixture is committed (tests generate keys in `@TempDir`).
- Commit as `Stephan Wald <stephan@morisoft.de>`; verify after each commit with `git log -1 --format='%an <%ae> / %cn <%ce>'`.
- Never publish, deploy or tag. Never send real mail; the live test is run by the owner only.
- Read the current Microsoft/Google documentation page before coding against an endpoint; where it differs from the spec, follow the page and note the difference in `docs/architecture.md`.
- Public types get Javadoc stating thread safety; `Mailer`, transports and token providers are safe for concurrent use.
- Do not log tokens, secrets, assertions or full bodies; recipients at DEBUG only. Failure messages carry fixed text plus the HTTP status and allow-listed identifiers, never Google's free text, an address, a token, a key or an option value.
- `./mvnw verify` green offline for every unit of work; Javadoc doclint-clean; the scoped release build `./mvnw -Prelease verify -Dgpg.skip -pl morimail,morimail-html -am` stays green.
- Architecture: the core package imports only the JDK; `graph`, `entra`, `ses` (now also `gmail`, `google`) do not import each other.
- Checkpoint: HARD STOP after this phase for the owner's live test. No Phase 14 or 15 work.
- Global rules that apply: explain every internal ID in plain words; size proposals in GSD terms; script repeated procedures; run every check yourself and show the evidence; never accept a gate not seen red (the import-rule test must be seen red once).

## Architectural Responsibility Map

This is a library, not a tiered web app. The "tiers" are the library's own layers.

| Capability | Primary Tier | Secondary Tier | Rationale |
|------------|-------------|----------------|-----------|
| Limits check (`validate`) | `gmail` transport | core `Mailer` (calls it) | Spec 5: limits are checked in the transport's `validate`; the core knows no Gmail |
| MIME message bytes | `gmail` (package-private `MimeWriter`) | — | Only the Gmail transport needs it; sharing is forbidden by the import rule |
| HTTP send, 401 retry, error mapping | `gmail` transport | `TokenProvider` (core interface) | Same split as `GraphTransport` |
| Access tokens, cache, single flight, JWT, key parsing | `google` (`GoogleCredentials`) | — | Implements the core `TokenProvider`; knows nothing of Gmail except the constant scope passed in |
| Option validation, auth-required check | `gmail` `GmailTransportProvider` | core `MailAccount.build()` | As `GraphTransportProvider` |
| Built-in registration | core `BuiltInTransports` | — | The one core file allowed to name a transport package |
| Secrets hygiene | `.gitignore`, test-key generation, redacted `toString` | — | Public repo |
| Live verification of Gmail behaviour | owner (`LiveGmailTest`) | — | Claude sends no real mail |

## Standard Stack

### Core

No new libraries. Everything is already on the build or in the JDK.

| Library | Version | Purpose | Why Standard |
|---------|---------|---------|--------------|
| JDK `java.net.http.HttpClient` | JDK 17 API (`--release 17`) | Token request and send | Existing pattern in all three transports |
| JDK `Signature` `SHA256withRSA` | JDK 17 | RS256 JWT signature | Google accepts only RS256 [CITED: developers.google.com/identity/protocols/oauth2/service-account, "Algorithm is mandatory, and has only one value: "alg": "RS256""] |
| JDK `KeyFactory` + `PKCS8EncodedKeySpec` | JDK 17 | Key from the key file's `private_key` | Run here: parsed an OpenSSL PKCS#8 key and signed; `openssl dgst -sha256 -verify` printed `Verified OK` |
| JDK `Base64` (url, MIME) | JDK 17 | JWT parts (url, no padding); MIME parts (MIME, 76, CRLF) | Layout run here (below) |
| Jackson databind | 2.23.0 (unchanged, from the parent BOM) | Key file, token JSON, error JSON, JWT header and claims | Only runtime dependency |

### Supporting (test scope, all existing)

| Library | Version | Purpose | When to Use |
|---------|---------|---------|-------------|
| JUnit Jupiter | 6.1.3 | Tests, `@Tag("live")`, `@TempDir`, `@ParameterizedTest` | all tests |
| AssertJ | 3.27.7 | Assertions | all tests |
| WireMock `org.wiremock:wiremock` | 3.13.2 | Fake token and Gmail endpoints | `@WireMockTest` as in `SesRequestTest` |

Versions are the project pins from `.claude/CLAUDE.md` (STACK table, checked on Central 2026-11-21 and re-checked 2026-12-04 in `.planning/research/STACK.md`). Nothing is installed, so no registry check applies.

### Alternatives Considered

| Instead of | Could Use | Tradeoff |
|------------|-----------|----------|
| Hand-written MIME | Angus/Jakarta Mail | Forbidden (Rule 0, dependency ban); tied to a future SMTP transport |
| Python `email` as the one-time oracle | Angus Mail in test scope | Needs owner approval; not needed since Python is installed. No Java MIME parser exists in `~/.m2` (checked: only `jakarta.activation` and `jakarta.xml`) |
| Exact size by building the message in `validate` | Arithmetic estimate pinned to the writer | Building reads and encodes every attachment twice per send (`Mailer.send` calls `validate` then `send`); estimate is cheap and testable (see Architecture Patterns) |

**Installation:** none.

**Version verification:** not applicable (no external package is added). `./mvnw -B -ntp -o -q -pl morimail test -Dtest='ImportRulesTest,TransportRegistryTest'` ran green offline in 4.5 s on this box (JDK Temurin 21.0.13, Maven wrapper), so the fast feedback loop for the two edited tests exists.

## Package Legitimacy Audit

No external package is installed or added by this phase. Nothing was run through `package-legitimacy`.

| Package | Registry | Age | Downloads | Source Repo | Verdict | Disposition |
|---------|----------|-----|-----------|-------------|---------|-------------|
| (none) | — | — | — | — | — | — |

**Packages removed due to [SLOP] verdict:** none
**Packages flagged as suspicious [SUS]:** none

## Architecture Patterns

### System Architecture Diagram

```
consumer                    GoogleCredentials  (package google, implements core TokenProvider)
  |  .withServiceAccountKeyFile(path, sub)   -- Jackson reads JSON --> KeyFactory/PKCS#8 --> PrivateKey
  |  .withServiceAccount(email, key, keyId, sub)
  |  .withRefreshToken(clientId, secret, refreshToken)
  |  .tokenEndpoint(URI)  (tests only: https, or http for loopback)
  v
MailAccount.builder("g").transport("gmail").auth(credentials)[.option("baseUrl", ...)].build()
  v   core TransportRegistry <-- BuiltInTransports.providers(): graph, ses, gmail
GmailTransportProvider.create(options, auth)   (unknown key / bad baseUrl / auth == null -> IllegalArgumentException)
  v
Mailer.send(mail) --> prepare(): default From --> GmailTransport.validate(message)   [no network, no token]
  v
GmailTransport.send(message)
   1. bytes  = MimeWriter.write(message, Instant.now())        (reads attachment files; one byte[] reused for the retry)
   2. token  = auth.accessToken("https://www.googleapis.com/auth/gmail.send")
   3. POST {baseUrl}/upload/gmail/v1/users/me/messages/send?uploadType=media
          Authorization: Bearer <token>   Content-Type: message/rfc822   body = bytes
   4. 401 --> token = auth.freshAccessToken(scope, token); POST once more; second 401 --> AuthRequiredException
   5. 2xx --> return;  otherwise failure(response) --> Transient | AuthRequired | SenderRejected | Permanent
        message = "Gmail send failed: HTTP <status>, reason <allow-listed|->, status <allow-listed|->"

GoogleCredentials.accessToken(scope)
   cache hit (same scope, now < usableUntil)  --> return
   else lock --> POST https://oauth2.googleapis.com/token (form):
        service account: grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer & assertion=<RS256 JWT>
        refresh token:   grant_type=refresh_token & client_id & client_secret & refresh_token   (scope NOT sent)
      2xx --> Token(scope, value, now + expires_in - 5 min);  429/5xx/I/O --> Transient;  other --> AuthRequired(fixed hint)
```

### Recommended Project Structure

```
morimail/src/main/java/de/morisoft/morimail/
├── BuiltInTransports.java                 # +1 provider (modified)
├── gmail/
│   ├── GmailTransportProvider.java        # public, option baseUrl only, auth required
│   ├── GmailTransport.java                # package-private: validate, send, failure
│   └── MimeWriter.java                    # package-private: byte[] write(MailMessage, Instant), incl. RFC 2047 + RFC 2231 helpers
└── google/
    └── GoogleCredentials.java             # public final, implements TokenProvider
morimail/src/test/java/de/morisoft/morimail/
├── gmail/  MimeWriterTest, MimeReader (test-only), MimeSecurityTest (injection), GmailValidateTest,
│           GmailRequestTest, GmailErrorMappingTest, GmailAccountTest, StubTokenProvider (copy, as graph has one)
├── google/ GoogleCredentialsTest (JWT, forms, key file), GoogleTokenCacheTest, GoogleTokenErrorsTest
├── test/   EncodedWordCases (shared golden table for the 2047 pin test; package already exists)
├── SendThroughGmailTest.java, LiveGmailTest.java
├── ImportRulesTest.java, TransportRegistryTest.java   # edited
.gitignore, .env.sample                                   # edited
docs/architecture.md                                      # + "Differences from the Google documentation" section
```

One `MimeWriter` class (Rule 0: no `HeaderEncoder`/`Multipart`/`Boundary` split). Roughly 250 lines.

### Pattern 1: Token client = copy of `EntraClientCredentials`, adapted

**What:** copy the structure, not the code; nothing may be shared (`entra` and `google` stay apart).
**Exact things to copy** (all read this session):
- Constants, `EntraClientCredentials.java:68-78`: `CONNECT_TIMEOUT = Duration.ofSeconds(10)`, `REQUEST_TIMEOUT = Duration.ofSeconds(30)`, `EXPIRY_MARGIN = Duration.ofMinutes(5)`, `MAX_EXPIRES_IN_SECONDS = 31_536_000L`, `BASE64URL = Base64.getUrlEncoder().withoutPadding()`.
- `private record Token(String scope, String value, Instant usableUntil)` whose `toString` omits the value (`:92-98`).
- `private final ReentrantLock lock`, `private volatile Token cached` (`:89-90`).
- `accessToken` (`:273-285`): lock-free fast path, then lock + `cachedOrFetch`. `freshAccessToken` (`:298-310`): lock; drop `cached` only if `token.value().equals(rejectedToken)`; `cachedOrFetch`.
- `usable(token, scope)` (`:322-324`): same scope and `clock.instant().isBefore(token.usableUntil())`.
- `fetch` status handling (`:347-367`): 2xx parse `access_token`/`expires_in`, reject empty or header-unsafe token with `AuthRequiredException`; `429` or `5xx` to `TransientMailException(message, retryAfter)`; every other status to `AuthRequiredException`.
- `retryAfter(headers)` (`:370-373`), `isHeaderSafe` (`:408-416`), `expiresIn` (`:418-424`), `form(...)` with `URLEncoder` (`:454-465`), `secureOrLoopback` (`:240-250`), the package-private `forTest(Clock, Duration)` seam (`:253-256`).
**What changes:**
- Drop `clean(...)` and `error_description` entirely. The Entra message `"...HTTP " + status + ", error " + clean(text(json, "error")) + ", description: " + clean(...)` (`:366-367`) becomes `"Google token request failed: HTTP " + status + ", error " + allowListed(error) + ". " + FIXED_HINT[error]`. Google's `error_description` is never read (GAUTH-04).
- Algorithm: `Signature.getInstance("SHA256withRSA")`, no `PSSParameterSpec`, no `x5t#S256`.
- `aud` in the JWT is the **constant** `https://oauth2.googleapis.com/token` even when `tokenEndpoint(URI)` points the POST at WireMock (Entra uses the token URI as audience; Google's page says the value "is always https://oauth2.googleapis.com/token"). A test asserts the claim equals the constant while the POST goes to the stub.
- Claims: `iss` = `client_email`, `sub` = mailbox (required, non-blank, checked at construction), `scope`, `aud`, `iat` = now - 30 s, `exp` = `iat` + 600. Header: `alg` `RS256`, `typ` `JWT`, `kid` = `private_key_id` only when present and non-blank.
- The refresh flow does not send `scope`; the `scope` argument is still the cache key. Ignore any `refresh_token` and `scope` in the response.

### Pattern 2: Provider and transport = copy of the SES pair

- `SesTransportProvider.create` switch-over-option-keys style (`:79-114`), error messages naming the key and never the value; Gmail accepts only `baseUrl` and throws for `auth == null` (the reverse of SES's `auth != null` check at `:124-126`): `"the gmail transport needs a TokenProvider (auth)"` (as `GraphTransportProvider.java:78-80`).
- `baseUrl` check: copy the Graph variant (`GraphTransportProvider.java:84-112`), plus refuse query, fragment and user info as the SES variant does (`SesTransportProvider.java:176-177`), because the path `/upload/gmail/v1/users/me/messages/send?uploadType=media` is appended to the text. Default `https://gmail.googleapis.com`. Written again, not shared.
- Transport constructor with a `Duration requestTimeout` for tests, `HttpClient.newBuilder().version(HTTP_1_1).connectTimeout(CONNECT_TIMEOUT).followRedirects(NEVER)` (`SesTransport.java:126-130`), no logging, no `toString`, final fields.
- `send` shape from `GraphTransport.java:207-223`: build the body once, token via `requireToken` (`:225-238`, header-safety check), `post(...)`, on 401 `freshAccessToken(SCOPE, token)` and post once more, 2xx returns, else `throw failure(response)`. Reuse the same `byte[]` for the retry.

### Pattern 3: MIME writer

**Structure (bottom-up, one wrap per level, a level only when it has more than one child):**

| Mail has | Result |
|----------|--------|
| text only | single part `text/plain; charset=UTF-8`, base64, headers directly in the message header |
| HTML only | single part `text/html; charset=UTF-8` |
| text + HTML | `multipart/alternative` [text, html] (text first, HTML last) |
| any of the above + inline images | `multipart/related` [body, image parts] (inline images need an HTML body: `Mail.build()` enforces that every inline image is referenced by the HTML) |
| any of the above + attachments | `multipart/mixed` [body, attachment parts] |

So the full case is `mixed > related > alternative`. The ARCHITECTURE file nests `alternative [text, related [html, images]]` instead; both are valid MIME. This file recommends the first because it is one uniform wrap order (simplest code) and matches STACK and PITFALLS 4. The owner's inline-image live case is the arbiter (Open Question 2).

**Headers written (fixed order):** `Date`, `MIME-Version: 1.0`, `From`, `To`, `Cc` (only when non-empty), `Bcc` (only when non-empty), `Reply-To` (only when non-null), `Subject`, then `Content-Type` (and `Content-Transfer-Encoding` for a single-part message). No `Message-ID`, no `Content-Length` (Pitfall 25, 18).
**Date:** `DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss xx", Locale.ENGLISH)` on `ZonedDateTime.ofInstant(now, ZoneOffset.UTC)` gives `Fri, 4 Dec 2026 09:05:00 +0000` and is unchanged under `Locale.setDefault(GERMANY)` (run here). `RFC_1123_DATE_TIME` gives `GMT` for a zero offset (obsolete zone in RFC 5322); prefer `xx`. The `Instant` is a parameter so tests are deterministic.
**Bodies:** UTF-8 bytes, newlines normalised to CRLF first (RFC 2045 s6.5 speaks of "the canonical form of the data" with CRLF for text; one `replaceAll("\r\n|\r|\n", "\r\n")`, low-stakes), then `Base64.getMimeEncoder(76, CRLF)`. That encoder adds **no CRLF after the last line** and gives an empty string for an empty array (both run here), so the writer appends one CRLF before every boundary line itself; edge sizes 0, 1, 2, 3, 56, 57, 58, 76-boundary and 100,000 bytes get a test.
**Boundaries:** fixed prefix plus `UUID`, quoted in the header. Base64 output cannot contain `-`: RFC 2045 s6.8 says the alphabet excludes "characters with particular significance to SMTP (e.g., ".", CR, LF) and to the multipart boundary delimiters defined in RFC 2046 (e.g., "-")" [VERIFIED: rfc2045.txt L1330-1334, fetched this session]. So no boundary collision check is needed.
**One header writer for every value that can come from the mail model** (this is the MIME-04 core; see Pitfall 1):
- Subject, display names: if every char is 0x20-0x7E (and the text has no `=?`) write literally (names: bare when only letters, digits, space and atext specials, else quoted with `\` and `"` escaped; this is `SesTransport.fromEmailAddress`, `:329-355`); otherwise RFC 2047 words. Treat any char below 0x20 or above 0x7E (tab, NUL, DEL, U+0085, U+2028) as "needs encoding": encoded-word base64 cannot carry CR/LF out of the header.
- A long ASCII subject (header line over 78 columns) also goes through encoded words, so one code path folds it.
- Encoded-words: at most 45 UTF-8 bytes each, split at code point boundaries (copy `SesTransport.java:105-106`, `:336-347`, `:357-359`: `MAX_WORD_BYTES = 45`, `"=?UTF-8?B?" + Base64.getEncoder().encodeToString(...) + "?="`), joined with `"\r\n "` (SES joins with `" "`, `:347`). 45 bytes give a 60-char payload and a 72-char word, under the 75 of RFC 2047 s2 ("An 'encoded-word' may not be more than 75 characters long ... multiple 'encoded-word's (separated by CRLF SPACE)", and each line of a header with encoded-words is limited to 76) [VERIFIED: rfc2047.txt L206-214].
- Address lists (To, Cc, Bcc): fold between addresses with `",\r\n "` when the next address would push the line past 76; 500 recipients exceed 998 characters on one line (RFC 5322 s2.1.1: "MUST be no more than 998 characters, and SHOULD be no more than 78") [VERIFIED: rfc5322.txt L361-364]. A name with several encoded words puts each on its own folded line.
- Attachment parameters: `Content-Disposition: attachment;\r\n filename="x.pdf"` and `Content-Type: application/pdf;\r\n name="x.pdf"`. ASCII-safe name (all chars 0x20-0x7E): quoted string with `\` and `"` escaped, one form only. Otherwise `filename*=UTF-8''<pct>` and `name*=UTF-8''<pct>`, with a **hand percent-encoder** that keeps `A-Za-z0-9` and ``!#$&+-.^_`|~`` (the RFC 8187 attr-char set, quoted below) and writes `%XX` for every other UTF-8 byte. `URLEncoder` is wrong (form encoding: space as `+`, `*` kept, `~` escaped; shown in STACK.md). An RFC 2231 value cannot be folded without continuations, so cap the encoded parameter in `validate` (900 characters recommended; 3 characters per non-ASCII byte means about 300 bytes) instead of writing continuations.
- Inline parts: `Content-Type: image/png`, `Content-Disposition: inline; filename=...`, `Content-ID: <id>` with the brackets added in the header only (the core stores the bare id).
- Header-injection guards that `validate` must add because `Mail.build()` does not (see "What the core checks"): addresses printable ASCII with none of the forbidden characters (a `MailMessage` can be built directly with no check), content type `token/token` without parameters, content ID printable ASCII and bounded length.

### Pattern 4: Provider-level and validate-level checks (the order)

`validate(MailMessage)`, in this order, each message naming the field and the limit, never an address, subject, body or option value:
1. recipients: `to + cc + bcc` greater than 500 -> `InvalidMailException` (limit verified, see Google facts).
2. addresses (from, to[i], cc[i], bcc[i], replyTo): printable ASCII, no whitespace or any of `,;<>()[]\":`, exactly one `@` (re-check, the model may be hand-built).
3. subject: `length() > 998` -> message names only the limit (Claude's Discretion in CONTEXT).
4. per attachment: file name parameter length cap, content type shape, content ID shape and length; `Files.size` (IOException -> `InvalidMailException("attachment <name> cannot be read")`, as `SesTransport.java:216-220`).
5. size: estimate of the encoded message against the constant (Open Question 1).

**Size estimate (recommended):** `ALLOWANCE (16 KiB) + 160 bytes per recipient + sum over files of mimeBase64(size) + sum over bodies of mimeBase64(utf8 length after CRLF normalisation)`, where `mimeBase64(n) = n == 0 ? 0 : e + 2*((e-1)/76)` with `e = (n+2)/3*4`, plus per-part header allowance. Add a test that, for several mixes, asserts `estimate >= writer(message).length` and `estimate - actual < 1 MiB`, so the formula is pinned to the real writer. This replaces SES's "2.6 percent too low" admission (`SesTransport.java:176-178`) with a checked property.

### Pattern 5: Error mapping table (prescriptive; every row gets one WireMock stub)

Read `error.errors[0].reason` and `error.status`; keep each only if it matches `[A-Za-z][A-Za-z0-9_]{0,63}`; never read `error.message`.

| Answer | Exception | Source of the row |
|--------|-----------|-------------------|
| I/O error, timeout, interrupted | `TransientMailException` ("no response (ClassSimpleName)") | `SesTransport.java:380-385` |
| 429, any 5xx (408 is permanent per GMAIL-04; superseded 2026-12-04, see 13-03) | `TransientMailException`, `Retry-After` seconds if a header of 1-9 digits is present | handle-errors page: 429 and 500/502/503/504 (retry with backoff) [VERIFIED] |
| 403 with `reason` `rateLimitExceeded`, `userRateLimitExceeded` or `dailyLimitExceeded` | `TransientMailException`, `Retry-After` if present | GMAIL-04; reasons verified on handle-errors page |
| 401 | one retry with `freshAccessToken`; second 401 -> `AuthRequiredException` | GMAIL-03; handle-errors `authError` |
| 403 any other reason (`insufficientPermissions`, `accessNotConfigured`, `domainPolicy`, unknown, none) | `AuthRequiredException` | GMAIL-04 |
| 400 with `reason` `failedPrecondition` **or** `status` `FAILED_PRECONDITION` | `SenderRejectedException` | CONTEXT (low confidence, settled live) |
| other 4xx and 3xx | `PermanentMailException` | class rule |

Two shapes must both be tested for `failedPrecondition`: `{"error":{"code":400,"message":"x","errors":[{"reason":"failedPrecondition"}]}}` and `{"error":{"code":400,"message":"x","status":"FAILED_PRECONDITION"}}`. Reason: Gmail's handle-errors page shows only the camelCase `errors[].reason`; Google's general API error body carries the enum name in `error.status` (`"status": "NOT_FOUND"`, `"status": "RESOURCE_EXHAUSTED"` in the examples) [CITED: cloud.google.com/apis/design/errors], and `FAILED_PRECONDITION = 9` maps to HTTP 400 [CITED: github.com/googleapis/googleapis/blob/master/google/rpc/code.proto]. Neither page documents which of the two Gmail actually emits for the delegation failure, so the mapping accepts both. A body that is not JSON, or has no `error` object, yields `reason -` and `status -`.
Message format (copy of the SES shape, `SesTransport.java:411-412`): `"Gmail send failed: HTTP " + status + ", reason " + r + ", status " + s`.

### Pattern 6: Token error hints (fixed text per allow-listed OAuth `error`)

Allow-list (every value seen on the two Google pages today): `invalid_grant`, `unauthorized_client`, `invalid_client`, `access_denied`, `admin_policy_enforced`, `invalid_scope`, `disabled_client`, `deleted_client`, `org_internal`, `invalid_request`, `unsupported_grant_type`, `invalid_dpop_proof`, `use_dpop_nonce`. Anything else (or not matching the identifier pattern) prints `error -` and the generic hint. Hints (fixed strings, written by the executor; meanings from Google):

| `error` | Meaning on Google's pages | Hint to write (no free text from the response) |
|---------|---------------------------|--------------------------------------------------|
| `invalid_grant` | SA: bad `sub` ("Invalid email or User ID"), bad signature or deleted/disabled key, `iat`/`exp` or clock off. Refresh: token revoked, expired, user changed password, or app in Testing (7 days) | "invalid_grant: for a service account check the mailbox (sub), the key and the system clock; for a refresh token it was revoked or has expired, get a new one" |
| `unauthorized_client` | SA not authorised for the domain/scope (client email used instead of numeric client ID; up to 24 hours) | "the service account is not authorised for this scope: check domain-wide delegation (numeric client ID, scope gmail.send, up to 24 hours)" |
| `invalid_client` | Wrong or unknown client (wrong secret on refresh) | "client ID or client secret is wrong, or the client was deleted" |
| `access_denied` | A scope is not authorised in the Admin console | "a requested scope is not authorised for this account in the Admin console" |
| `admin_policy_enforced` | Workspace admin policy blocks the scope | "a Google Workspace policy blocks this scope" |
| `disabled_client` / `deleted_client` / `org_internal` | Key or client disabled, deleted, org-internal only | one short fixed hint each |

Status interplay: any non-2xx that is not 429/5xx is `AuthRequiredException`; the status is printed (Google sends 400 for `invalid_grant`; 401 for `invalid_client` is expected but only seen on the live run, tag A3).

### Anti-Patterns to Avoid

- **A `userId` option or building the URL from `From`:** the path is the fixed `me`; the token decides the mailbox. One `GoogleCredentials` per mailbox, one `MailAccount` per mailbox.
- **Quoting `error_description` or `error.message`:** both can name users or projects; fixed hints only.
- **Joining encoded-words with a space and no fold** (SES's way): breaks the 76/998 limits for Gmail subjects.
- **`URLEncoder` for `filename*`:** wrong encoding.
- **Reading a key file path or its content into a message:** message names the field, not the value; the file read failure names the file path as `EntraClientCredentials.withCertificate(..., Path, ...)` does (`:180-186`), never the key text.
- **A committed PEM or Google key JSON:** generate with `KeyPairGenerator` in `@TempDir`.
- **Sharing the RFC 2047 helper with `ses` or `clean()` with `graph`:** forbidden by the import rule; the copy is pinned by a test instead.

## Don't Hand-Roll

| Problem | Don't Build | Use Instead | Why |
|---------|-------------|-------------|-----|
| PEM/ASN.1 key parsing | A DER parser or BouncyCastle | `Base64.getMimeDecoder()` on the text between the markers + `KeyFactory` + `PKCS8EncodedKeySpec` | Run here; the key file's header is `-----BEGIN PRIVATE KEY-----` [VERIFIED: docs.cloud.google.com/iam/docs/keys-create-delete, example JSON]; a PKCS#1 `BEGIN RSA PRIVATE KEY` key gets a clear named error |
| RS256 | Manual RSA/PKCS#1 padding | `Signature.getInstance("SHA256withRSA")` | Interop proven by OpenSSL |
| JWT assembly | A JWT library | two Jackson maps + base64url + `Signature` | About 15 lines, copy of `EntraClientCredentials.assertion` (`:426-452`) |
| Base64 body lines | A line-wrapping loop | `Base64.getMimeEncoder(76, "\r\n".getBytes(US_ASCII))` | Layout verified (76-char lines, CRLF, no trailing CRLF) |
| Form encoding of token requests | Manual escaping | `URLEncoder.encode(..., UTF_8)` for form values | Correct for `application/x-www-form-urlencoded` (Entra's `form(...)`) |
| JSON | String concatenation | Jackson | Token JSON, key JSON, JWT parts |
| Date header | Manual formatting | `DateTimeFormatter` pattern with `Locale.ENGLISH` | Locale-independent, run here |
| Boundaries, Content-IDs | Counters | `UUID.randomUUID()` | No collision check needed |

**Must hand-roll (no JDK or permitted-library equivalent):** the RFC 2047 encoded-word splitter/folder (copy SES's, change the join), the RFC 8187/2231 percent-encoder (about 10 lines), the multipart assembler. These are the three places the test-only reader and the one-time Python check exist to catch.

**Key insight:** every piece of JDK crypto, encoding and HTTP needed here exists and was exercised on this machine; the risk is concentrated in about 250 lines of MIME assembly, so the effort goes into tests of that class, not into more abstraction.

## Common Pitfalls

### Pitfall 1: `Mail.build()` is not a security boundary for MIME headers
**What goes wrong:** header injection or a malformed header through values the core lets through.
**Why it happens:** read this session: `MailAddress.invalidReason` rejects `c <= ' ' || c == 0x7f || ",;<>()[]\\\":".indexOf(c) >= 0` in the email but checks the **display name for line breaks only** (`hasLineBreak`, `MailAddress.java:59, 63-65, 69-71`); `Mail.build()` checks the subject and file name for CR/LF only and the content type for CR/LF plus `indexOf('/') < 1` (`Mail.java:475-481`), the content ID for whitespace, quotes, parentheses, angle brackets and CR/LF (`:512-513`). Tab, NUL, DEL, U+2028, parameters in a content type (`text/plain; boundary=x`), non-ASCII emails and content IDs all pass. `MailMessage` can also be constructed directly with nothing checked (`MailMessage.java:8-10`).
**How to avoid:** the single header writer above, plus the `validate` rules. Test with hostile values: `"a\r\nBcc: x@example.com"` in subject, display name, file name, content type, content ID, email; a content type `text/plain; name="x"`; a file name with `"` and `\`; NUL and tab in subject; assert no extra header line appears in the parsed result and no line starts unexpectedly.
**Warning signs:** a parsed message with an extra header or an extra part.

### Pitfall 2: RFC 2047 copied from SES
**What goes wrong:** one long header line over 998, words joined by a space (SES `String.join(" ", words)`, `:347`).
**How to avoid:** join with `CRLF SP`; encode the whole display name; surrogate-pair test (emoji split at code point boundary); the pin test (below).
**Pin test (decided in CONTEXT):** put the table of (name, expected word list) in one test-only class `de.morisoft.morimail.test.EncodedWordCases` (the `test` package already exists and is scanned by neither import rule nor the shipped jar). `SesRequestTest`/a new SES test and `MimeWriterTest` both assert against the same literals; neither main class has to expose its private encoder. SES's helper is package-private (`SesTransport.fromEmailAddress`), the Gmail one will be too, so a test in either package cannot call both.

### Pitfall 3: Base64 line layout and empty parts
**What goes wrong:** missing CRLF before the boundary; 77+ char lines; an empty attachment producing a part with no body line.
**How to avoid:** test edge sizes; the Python check script re-verifies 76-char lines and boundaries on a rich message.

### Pitfall 4: The token endpoint audience and clock
**What goes wrong:** `aud` copied from the injected test endpoint; `exp` more than 1 hour after `iat` ("more than 65 mins in the future from the iat value" gives `invalid_grant`, quoted on the service-account page).
**How to avoid:** `aud` constant; `iat` now - 30 s, `exp` `iat` + 600; both from the injected `Clock` so tests assert exact numbers.

### Pitfall 5: Unknown media upload size
**What goes wrong:** D-04's "figure on the page" does not exist on the reference page today (see Open Question 1); guessing wrongly rejects valid mail or accepts mail Google refuses.
**How to avoid:** use the discovery-document figure after the owner agrees, cite it with the date, note that Gmail's 25 MB mail limit is "before encoding" and has its own place in the live ladder.

### Pitfall 6: 30 s request timeout against a 34 MB body
**What goes wrong:** a 34 MB upload needs about 9 Mbit/s uplink to finish in 30 s (34,000,000 bytes x 8 / 30 s = 9.1 Mbit/s, computed here); a ladder step that times out looks like a Google rejection.
**How to avoid:** the transport message already says `no response (HttpTimeoutException)`, which differs from a status line; the ladder line also prints elapsed seconds (as `LiveSesTest.sizeProbe` does). No timeout option (Rule 0). Note it in the live-test Javadoc.

### Pitfall 7: Import-rule test hole
**What goes wrong:** `ImportRulesTest` asserts every listed package is non-empty (`assertThat(files).as(segment + " files").isNotEmpty()`, line 76) and `BuiltInTransports` may only import listed built-in packages (lines 38-39, 93). Registering `gmail` without editing the test goes red; editing it before the package exists also goes red (that is the one "seen red" run required by the phase gate).
**How to avoid:** exact edits listed in "Edits to existing tests" below, each in the commit that creates the package it names.

### Pitfall 8: What only the live run can show
**What goes wrong:** the test claims "Bcc stripped" or "From kept" from a 200.
**Why:** the `gmail.send` scope cannot read the sent or received message, so `LiveGmailTest` sees only "accepted" or a failure. Kept, rewritten, stripped, `Message-ID`: the owner reads "Show original". The report line for those cases must say `accepted (check the received copy: ...)`, not a conclusion.

## Code Examples

### 1. PEM `private_key` to `PrivateKey`, RS256 (run here; `openssl dgst -sha256 -verify` printed `Verified OK`)

```java
// Source: run in this session with a throwaway openssl key; JDK API only
static PrivateKey parse(String pem) throws GeneralSecurityException {
    String begin = "-----BEGIN PRIVATE KEY-----", end = "-----END PRIVATE KEY-----";
    int b = pem.indexOf(begin), e = pem.indexOf(end);
    if (b < 0 || e < b) {
        throw new IllegalArgumentException("private_key is not a PKCS#8 PEM block (BEGIN PRIVATE KEY)");
    }
    byte[] der = Base64.getMimeDecoder().decode(pem.substring(b + begin.length(), e));
    return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
}
Signature s = Signature.getInstance("SHA256withRSA");
s.initSign(key);
s.update(signingInput.getBytes(StandardCharsets.US_ASCII));       // base64url(header) + "." + base64url(claims)
String jwt = signingInput + "." + BASE64URL.encodeToString(s.sign());
```
Run results: PKCS#8 key parsed (`algorithm=RSA`), CRLF-separated and trailing-whitespace-trimmed PEM parsed, a PKCS#1 (`BEGIN RSA PRIVATE KEY`) key was rejected by the marker check. Jackson turns the `\n` escapes of the JSON `private_key` into real newlines; the MIME decoder ignores them anyway. In tests: `KeyPairGenerator.getInstance("RSA")`, 2048 bits in `@BeforeAll`; `key.getEncoded()` is PKCS#8; write `"-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der) + "\n-----END PRIVATE KEY-----\n"` into a Jackson-written JSON file in `@TempDir`; verify the JWT with `SHA256withRSA` and the public key.

### 2. Token request bodies (form fields verified on Google's pages)

```text
service account:  grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=<jwt>     POST https://oauth2.googleapis.com/token
refresh token:    client_id=..&client_secret=..&refresh_token=..&grant_type=refresh_token
```
Both `Content-Type: application/x-www-form-urlencoded`, built with the `form(...)` helper. The success body has `access_token`, `expires_in` (3600 in Google's examples), `token_type` `Bearer`.

### 3. WireMock stubs (the pattern already used by `SesRequestTest`/`SesErrorMappingTest`)

```java
stubFor(post(urlEqualTo("/upload/gmail/v1/users/me/messages/send?uploadType=media"))
        .withHeader("Content-Type", equalTo("message/rfc822"))
        .withHeader("Authorization", equalTo("Bearer t1"))
        .willReturn(okJson("{\"id\":\"x\",\"threadId\":\"y\"}")));
// error rows: aResponse().withStatus(403).withHeader("Retry-After", "7")
//   .withBody("{\"error\":{\"code\":403,\"message\":\"x\",\"errors\":[{\"reason\":\"rateLimitExceeded\"}]}}")
// 401 then 200: WireMock scenario state, as EntraTokenCacheTest.stubTwoTokens does
// body bytes: findAll(postRequestedFor(...)).get(0).getBody() -> the MIME bytes; feed them to MimeReader
```

### 4. Fixed header output the writer should produce (hand-written golden strings for tests)

```text
Subject: =?UTF-8?B?R3LDvMOfZSDDpMO2w7wgw4TDlsOcIMOf?=
 =?UTF-8?B?LCBlaW4gbGFuZ2VyIEJldHJlZmY=?=
To: =?UTF-8?B?SsO8cmdlbg==?= <a@example.org>,
 "Doe, Jane" <b@example.org>
Content-Disposition: attachment;
 filename*=UTF-8''%C3%9Cbersicht%20Q3%20%2Afinal%2A~.pdf
```
(The last form comes from STACK.md, where the hand encoder's output was decoded back by Python to the original name. The golden strings in the tests are written by hand from RFC 2047 and RFC 8187, not generated by the writer.)

### 5. One-time independent check (not committed; written to the scratchpad, run with `python3 -I check_mime.py message.eml`)

```python
# run here against a good message (OK) and two bad ones: bare LF -> "bare CR or LF" (exit 1);
# missing closing boundary -> CloseBoundaryNotFoundDefect (exit 1)
import sys, re, base64, email.policy
from email.parser import BytesParser
raw = open(sys.argv[1], 'rb').read()
problems = []
if re.search(rb'(?<!\r)\n', raw) or re.search(rb'\r(?!\n)', raw): problems.append('bare CR or LF')
if any(b > 0x7e or (b < 0x20 and b not in (0x0d, 0x0a, 0x09)) for b in raw): problems.append('non-ASCII or control byte')
for i, line in enumerate(raw.split(b'\r\n'), 1):
    if len(line) > 998: problems.append(f'line {i} longer than 998')
msg = BytesParser(policy=email.policy.default).parsebytes(raw)
def walk(part, depth=0):
    for d in part.defects: problems.append(f'defect {type(d).__name__} in {part.get_content_type()}')
    print('  ' * depth + part.get_content_type(), part.get_filename() or '', part['Content-ID'] or '')
    if part.is_multipart():
        if len(part.get_payload()) < 2: problems.append(f'{part.get_content_type()} with fewer than 2 children')
        for child in part.iter_parts(): walk(child, depth + 1)
    elif part.get('Content-Transfer-Encoding', '').lower() == 'base64':
        for l in part.get_payload(decode=False).split('\n'):
            if len(l.rstrip('\r')) > 76: problems.append('base64 line longer than 76')
walk(msg)
for h in ('From', 'To', 'Cc', 'Bcc', 'Reply-To', 'Subject', 'Date', 'MIME-Version'): print(h + ':', msg[h])
print('PROBLEMS:' if problems else 'OK, no defects', *problems, sep='\n'); sys.exit(1 if problems else 0)
```
How the executor produces the `.eml`: a throwaway JUnit test or `jshell` run in the scratchpad (not committed) that writes `MimeWriter.write(message, fixedInstant)` for one rich message (non-ASCII subject and display name, both bodies, an inline image, an attachment with an umlaut name, 60 recipients, a 100,000-byte attachment) to a file. Record the output in the plan SUMMARY. The script with the single-part case and a hostile-value case should also be run once. Python's `policy.default` is lenient in places; the raw-byte rules above compensate, and Gmail's own parser at the live run is the real oracle.

### 6. Edits to existing tests (exact lines read this session)

`TransportRegistryTest.java`:
- line 216 `containsExactly("graph", "ses")` becomes `containsExactly("graph", "ses", "gmail")` (if `BuiltInTransports` lists them in that order, `List.of(new GraphTransportProvider(), new SesTransportProvider(), new GmailTransportProvider())`, today's line is `return List.of(new GraphTransportProvider(), new SesTransportProvider());`, `BuiltInTransports.java:26`);
- line 222 `doesNotContain("graph", "ses")` gains `"gmail"`;
- line 252 `"Available: graph, recording, ses"` becomes `"Available: gmail, graph, recording, ses"` (the registry sorts, `TreeMap`);
- add `builtInGmailResolvesWithoutAServiceLoaderEntry` and `externalGmailIsRejectedAsDuplicateOfTheBuiltIn` next to the SES twins (lines 225-237).
`ImportRulesTest.java` (constants at lines 35-42):
- add `GMAIL_PACKAGE` and `GOOGLE_PACKAGE`; `BUILT_IN_PACKAGES = List.of(GRAPH_PACKAGE, SES_PACKAGE, GMAIL_PACKAGE)`; `SEPARATE_PACKAGES = List.of(GRAPH_PACKAGE, ENTRA_PACKAGE, SES_PACKAGE, GMAIL_PACKAGE, GOOGLE_PACKAGE)`; line 71 `checkMentions(file, code, ENTRA_PACKAGE, true, violations)` gains the same call for `GOOGLE_PACKAGE`; update the class Javadoc bullets.
- The `google` edit goes into the commit that creates the first `google` file, the `gmail` edit into the transport commit. Seen red once: edit the test first, run it (red: the new package has no files), then add the file (green). Record both runs.
`BuiltInTransports` Javadoc (lines 19-24) names the providers; add Gmail.

## State of the Art: differences found against the Google pages (for `docs/architecture.md`, new section "Differences from the Google documentation")

All read raw on 2026-12-04.

| # | Spec / research / roadmap says | Google's pages say | Handling |
|---|-------------------------------|--------------------|----------|
| 1 | D-04: take the media-upload size from the reference page | `users.messages.send` reference page (updated page, fetched today) prints the Upload URI and the scopes but **no maximum size and no accepted types**; the uploads guide tells the reader to look them up "on the reference page for any method" | Discovery document revision 20261201 (`https://gmail.googleapis.com/$discovery/rest?version=v1`): `"mediaUpload": {"maxSize": "36700160", "accept": ["message/*"], ...}` [VERIFIED]. 36,700,160 = 35 x 1024 x 1024. Open Question 1 |
| 2 | Upload host | Reference page: `POST https://gmail.googleapis.com/upload/gmail/v1/users/{userId}/messages/send`. Uploads guide example: `POST https://www.googleapis.com/upload/gmail/v1/users/userId/messages/send?uploadType=media` with `Host: www.googleapis.com`. Discovery `rootUrl`: `https://gmail.googleapis.com/` | Use `https://gmail.googleapis.com` (the reference page and the discovery `rootUrl`) |
| 3 | `uploadType=media` for large mail | The uploads guide describes simple upload as "For quick transfer of smaller files, for example, 5 MB or less" and says use it when "the file is small enough to upload again in its entirety if the connection fails" | The library never retries a send, so the stated reason does not apply; the live ladder decides (LATER-06 if it fails) |
| 4 | 25 MB / size | Workspace sending-limits page: attachment limit 25 MB for Business and Education, Enterprise Standard; "These values are the limits on the total size of the message content and attachments before encoding." 25 MB raw encodes to about 34.2 MB with 76-char lines | The 35 MiB media ceiling is almost the same as Gmail's own limit; ladder step choice (Open Question 3) |
| 5 | JWT `aud` | Page says `aud` "is always https://oauth2.googleapis.com/token", but the sample raw-HTTP assertion on the same page decodes to `"aud":"https://accounts.google.com/o/oauth2/token"` (decoded here). Key file `token_uri` is `https://accounts.google.com/o/oauth2/token` in the console example and `https://oauth2.googleapis.com/token` in the gcloud example (IAM keys page) | Constant `https://oauth2.googleapis.com/token` for POST and `aud`; ignore `token_uri` |
| 6 | Base64url padding | The page's sample header is padded (`...In0=`) but the error table says the assertion "must be Base64-encoded, without newlines or padding equal signs" | No padding |
| 7 | `client_secret` | "Optional" on the refresh-token request on the web-server page | This library requires it (consumer supplies all three; relaxing later is not a break) |
| 8 | Error identifiers | handle-errors page lists `errors[].reason` (camelCase) only: `badRequest`, `authError`, `dailyLimitExceeded`, `domainPolicy`, `rateLimitExceeded`, `userRateLimitExceeded`, `backendError`. `failedPrecondition` is **not** on that page. Google's general error model adds `error.status` (UPPER_SNAKE enum) | Mapping reads `reason` then `status`; `failedPrecondition` stays low confidence until the live run |
| 9 | `Retry-After` | handle-errors page: 429 returns "with a retry time" for mail-sending and bandwidth limits; it does not say a `Retry-After` header is sent | The library reads only the header; the live run records whether it ever appears (L9). The text is never parsed (out of scope) |
| 10 | 200 means sent | handle-errors page: "You can't assume that a 200 response means the email was successfully sent" (quota pipeline can lag by several minutes) | Docs (Phase 15) |
| 11 | Scopes accepted | Reference page lists four (`mail.google.com`, `gmail.modify`, `gmail.compose`, `gmail.send`); the discovery document also lists `gmail.addons.current.action.compose` and `gmail.send.self` | `gmail.send` only; scopes page lists it under Sensitive |
| 12 | Org-policy name (research disagreement 11) | IAM keys page names the constraint `iam.disableServiceAccountKeyCreation` (and a "disableServiceAccountKeyCreation" tag exemption); the `iam.managed.` spelling is not on the page; the page also says the constraint is enforced for organizations created on or after May 3, 2024 | For Phase 15's guide |

## Assumptions Log

| # | Claim | Section | Risk if Wrong |
|---|-------|---------|---------------|
| A1 | `mixed > related > alternative` is what Gmail's own web composer produces and renders fine in mainstream clients (the alternative nesting `alternative [text, related [html, images]]` is the Outlook/Apple shape) [ASSUMED] | Pattern 3 | Inline image shows as an attachment in some client; the live inline case catches it; one-method change |
| A2 | The Cloud console names a downloaded service-account key `<project>-<12 hex>.json` (the IAM page only says "You can move and rename this file however you like") [ASSUMED] | .gitignore patterns | An optional 12-hex pattern would miss differently named files; owner keeps keys outside the repo anyway |
| A3 | A wrong client secret on the refresh grant returns HTTP 401 with `invalid_client`; `invalid_grant` returns 400 [ASSUMED, community behaviour; the pages list the `error` values but not the statuses] | Pattern 6 | None for mapping (every 4xx is auth-required); only the printed status in hint text differs |
| A4 | Gmail emits `errors[0].reason` and/or `error.status` for `failedPrecondition` on the send call [ASSUMED] | Pattern 5 | If neither appears, the row degrades to permanent (HTTP 400); live run corrects |
| A5 | 36,700,160 bytes applies to the encoded upload body of `uploadType=media` for `message/rfc822` [ASSUMED from `mediaUpload.maxSize` semantics] | Open Question 1 | Constant wrong in either direction; the live ladder corrects (Phase 14) |
| A6 | JDK 17 behaves like JDK 21 for `SHA256withRSA`, PKCS#8 parsing, `Base64` MIME encoder and the date pattern (only 21 installed; CI on Temurin 17 is the proof) [ASSUMED] | Code Examples | A CI-only failure; low risk, APIs exist since Java 8 |
| A7 | Python's `email` package is a sufficient independent parser for the one-time check; its default policy is lenient, so the raw-byte rules in the script are part of the oracle [ASSUMED] | Code Example 5 | A defect a stricter parser would flag goes unseen until the owner's live run |
| A8 | Normalising text and HTML bodies to CRLF before base64 is harmless and slightly more correct [ASSUMED; RFC 2045 s6.5 mentions canonical CRLF form for text] | Pattern 3 | None found; remove if a test shows a problem |
| A9 | A 34 MB body sent over HTTP/1.1 with the JDK client under a 30 s request timeout needs about 9 Mbit/s uplink (computed) | Pitfall 6 | A slow uplink gives false ladder failures; the line shows `HttpTimeoutException` |

## Open Questions (RESOLVED)

All five were closed before planning (owner answers of 2026-12-04, recorded in 13-CONTEXT.md under "Settled after research") or by a planning choice; each item names what closed it.

1. **D-04 size constant: the "page" gives no figure.** RESOLVED by CONTEXT D-04b: `MAX_MESSAGE_BYTES = 36,700,160` (35 MiB) from the discovery document, revision 20261201, cited in the code and in `docs/architecture.md` (Plans 13-03 and 13-04).
   - What we know: the send reference page has no size; the discovery document says `maxSize` `36700160` and `accept` `["message/*"]`. Gmail's own mail limit is 25 MB before encoding (Workspace page).
   - What's unclear: whether the owner accepts the discovery document as "the current Google page" for D-04. D-04 itself says to stop and ask when the page is unclear.
   - Recommendation: ask once at plan approval, batched with the other open items, with the recommended answer **"use `MAX_MESSAGE_BYTES = 36_700_160L` (35 MiB), comment cites the discovery document and 2026-12-04"**. Low stakes, reversible; the live ladder corrects it in Phase 14. If the owner prefers 25 MB, the plan changes one constant and the ladder text.

2. **MIME nesting for text + HTML + inline images.** RESOLVED by CONTEXT D-09: `multipart/mixed` > `multipart/related` > `multipart/alternative`, a level only with more than one child (Plan 13-01).
   - What we know: both nestings are valid; research files disagree (STACK/PITFALLS: related wraps alternative; ARCHITECTURE: alternative wraps related).
   - Recommendation: `mixed > related > alternative` (uniform bottom-up wrap, simplest). The inline-image live case is the arbiter; correct in Phase 14 if a client misrenders. One method.

3. **Ladder steps (D-04a) cannot separate the two limits.** RESOLVED by CONTEXT D-04c: one more optional step at about 36 MB encoded (Plan 13-04).
   - What we know: 25 MB raw is about 34.2 MB encoded, so the 34 MB step lands just under both Gmail's 25 MB and the 35 MiB media ceiling.
   - Recommendation: keep 5, 15, 25, 34 and add one step at about 36 MB encoded (about 26.3 MB raw, above Gmail's 25 MB but under 35 MiB; 36,000,000 is below the 36,700,160 constant so `validate` lets it through). An accept or reject at 36 MB tells the owner which limit binds. Low stakes; the executor can add it without asking.

4. **Does `LiveGmailTest` need a timeout seam for the ladder?** RESOLVED by the Rule 0 choice in Plan 13-04: no timeout seam or option; each ladder line prints the elapsed seconds and a timeout shows as `no response (HttpTimeoutException)`.
   - Recommendation: no (Rule 0). The line prints elapsed seconds and the exception name, so a timeout is recognisable.

5. **File-name cap in `validate`.** RESOLVED by CONTEXT D-10: a written file-name parameter over 900 characters is refused as permanent, no RFC 2231 continuations (Plan 13-01 `checkWritable`, reached from `validate` in Plan 13-03).
   - What we know: an RFC 2231 value cannot be folded without continuations; 255 non-ASCII characters can percent-encode to more than 998 characters.
   - Recommendation: reject when the written parameter value would exceed 900 characters; name the file and the limit in the message.

## Environment Availability

| Dependency | Required By | Available | Version | Fallback |
|------------|------------|-----------|---------|----------|
| JDK | build and tests | yes | Temurin 21.0.13 (`--release 17` is the target) | CI on Temurin 17 (`.github/workflows/ci.yml`, `java-version: '17'`) |
| Maven wrapper offline | `./mvnw -o` | yes | wrapper (3.10.1); two named tests ran green in 4.5 s | — |
| Python 3 | one-time MIME parse check | yes | 3.14.4 (`email` package) | — (no Java MIME parser is in `~/.m2`) |
| OpenSSL | optional RS256 cross-check | yes | 3.5.5 | JDK round trip alone |
| Network to Google docs | doc reading | yes (used) | — | not needed at build or test time |

**Missing dependencies with no fallback:** none.
**Missing dependencies with fallback:** none. Only JDK 21 is installed locally (per the phase gate), so RS256 and PKCS#8 are proven on 17 by CI only; the plan should leave a push to CI as the owner's follow-up (pushing is not done by Claude without the repo's go).

## Security Domain

`security_enforcement` is enabled (absent or true), ASVS level 1, block on high (`.planning/config.json`). Nyquist validation is disabled, so no Validation Architecture section.

### Applicable ASVS Categories

| ASVS Category | Applies | Standard Control |
|---------------|---------|-----------------|
| V2 Authentication | yes | OAuth tokens only from Google's endpoint over https; token header-safety check; wrong credentials surface as `AuthRequiredException` with a fixed hint |
| V3 Session Management | no | no sessions; tokens cached in memory only, never stored or logged |
| V4 Access Control | yes | scope `gmail.send` only; `me` mailbox fixed; `sub` required so a token always has a mailbox |
| V5 Input Validation | yes | single MIME header writer, `validate` rules, key-file field checks, `baseUrl` check (https, or loopback http), identifier allow-lists on error fields |
| V6 Cryptography | yes | JDK `SHA256withRSA` and `KeyFactory`; no hand-rolled crypto; keys never leave memory |
| V7 Logging and error handling | yes | no logging in transport or credentials; messages carry status and allow-listed identifiers only |
| V8 Data protection | yes | private key, secret, refresh token, assertion never in `toString`, messages or logs; `Token.toString` omits the value; no Google key file committed (named `.gitignore` patterns) |
| V14 Configuration | yes | `Redirect.NEVER`, fixed timeouts, test-only `tokenEndpoint(URI)` and `baseUrl` restricted to https or loopback |

### Known Threat Patterns for this stack

| Pattern | STRIDE | Standard Mitigation |
|---------|--------|---------------------|
| Header or part injection through name, subject, file name, content type, content ID, address | Tampering | one header writer, encoded-words for anything outside printable ASCII, `validate` token/ASCII rules, hostile-value tests |
| Secret leakage through exceptions, `toString`, logs, test output, live-test lines | Information disclosure | fixed messages, allow-listed identifiers, redacted `toString`, report-safe lines, test asserting no secret substring in any message |
| Key file committed to a public repo | Information disclosure | named `.gitignore` patterns proven with `git check-ignore` and `git add -A --dry-run` (a scratch-repo test here: `client_secret*.json`, `*service-account*.json`, `*service_account*.json`, `*-sa-key*.json` and a 12-hex pattern all matched; `.planning/config.json` and `package.json` stayed tracked); tests generate keys in `@TempDir` |
| Token or secret sent to an attacker-chosen host | Spoofing / Information disclosure | `tokenEndpoint` and `baseUrl` accept https, or http only for `localhost`, `127.0.0.1`, `[::1]`; redirects never followed |
| JWT audience or clock confusion | Spoofing | constant `aud`, `iat` - 30 s, `exp` `iat` + 600 |
| Memory exhaustion from large attachments | Denial of service | `validate` caps encoded size at the named constant before any read into memory; peak is roughly raw + encoded + message buffer (about 100 MB at the ceiling), accepted and noted |
| Double delivery after a timed-out send | Repudiation / data | documented at-least-once (`MailTransport.send` Javadoc); library never retries except the single 401 retry |

## Validation notes (no Nyquist section; test checks the planner should name)

- Quick loop per unit: `./mvnw -B -ntp -o -q -pl morimail test -Dtest='<Class>'` (about 5 s for existing classes).
- Per-commit gate: `./mvnw -B -ntp -o verify` offline; at the phase end also `./mvnw -B -ntp -Prelease verify -Dgpg.skip -pl morimail,morimail-html -am` (Javadoc strictness) and the offline `unshare --net` form from `.github/workflows/ci.yml` if the executor can run it.
- Existing tests that will notice this phase: `ImportRulesTest`, `TransportRegistryTest`, `PublicTypesDocumentThreadSafetyTest` (each public type's Javadoc needs "thread" or "immutable"; `GoogleCredentials` and `GmailTransportProvider` are the new public types).
- Evidence the phase must record: the red run of `ImportRulesTest` for each new package; the one-time Python check output (good message passes; add one hostile-value message); `git check-ignore -v` and `git add -A --dry-run` output for the key-file patterns; `git log -1 --format='%an <%ae> / %cn <%ce>'` after each commit.

## Sources

### Primary (HIGH confidence, read raw this session)
- https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/send (fetched 2026-12-04): Upload URI `https://gmail.googleapis.com/upload/gmail/v1/users/{userId}/messages/send`, metadata URI, scopes (four), `me`, "recipients in the To, Cc, and Bcc headers"; no size or accepted types
- https://gmail.googleapis.com/$discovery/rest?version=v1 (revision 20261201): `mediaUpload.maxSize` `"36700160"`, `accept` `["message/*"]`, simple path `/upload/gmail/v1/users/{userId}/messages/send`, `rootUrl` `https://gmail.googleapis.com/`, six scopes for `send`
- https://developers.google.com/workspace/gmail/api/guides/uploads: `uploadType=media`, `Content-Type: message/rfc822`, "5 MB or less" guidance, `www.googleapis.com` example host
- https://developers.google.com/workspace/gmail/api/guides/handle-errors: 400 `badRequest`; 401 `authError`; 403 `dailyLimitExceeded`, `domainPolicy`, `rateLimitExceeded`, `userRateLimitExceeded`; 429 text; 500/502/503/504 `backendError`; "You can't assume that a 200 response means the email was successfully sent"
- https://developers.google.com/identity/protocols/oauth2/service-account: RS256 only, claims `iss` `scope` `aud` `exp` `iat` `sub`, `exp` at most 1 hour after `iat`, grant `urn:ietf:params:oauth:grant-type:jwt-bearer`, `assertion`, JWT error table (`unauthorized_client`, `access_denied`, `admin_policy_enforced`, `invalid_client`, `deleted_client`, `invalid_grant` x3, `invalid_scope`, `disabled_client`, `org_internal`), delegation steps and "up to 24 hours"
- https://developers.google.com/identity/protocols/oauth2/web-server ("Refresh an access token"): fields `client_id`, `client_secret` (Optional), `grant_type=refresh_token`, `refresh_token`; response fields; errors `invalid_client`, `invalid_grant`, `deleted_client`, `org_internal`, `invalid_request`, DPoP errors
- https://docs.cloud.google.com/iam/docs/keys-create-delete: key file JSON shape (`type` `service_account`, `private_key_id`, `private_key` with `-----BEGIN PRIVATE KEY-----`, `client_email`, `client_id`, `token_uri` two spellings), constraint `iam.disableServiceAccountKeyCreation`
- https://developers.google.com/workspace/gmail/api/reference/quota: "limit of 500 recipients per email message"; `messages.send` quota 100
- https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace: 500 recipients for the Gmail API, 25 MB attachments "before encoding"
- https://developers.google.com/workspace/gmail/api/auth/scopes: `gmail.send` "Send email on your behalf" (Sensitive section)
- https://cloud.google.com/apis/design/errors and https://github.com/googleapis/googleapis (`google/rpc/code.proto`): `error.status` enum names; `FAILED_PRECONDITION = 9`, "HTTP Mapping: 400 Bad Request"
- RFCs fetched from rfc-editor.org: RFC 2045 (s6.5 canonical CRLF, s6.8 base64 alphabet), RFC 2047 (encoded-word 75 chars, CRLF SPACE), RFC 5322 s2.1.1 (998 / 78), RFC 8187 (`attr-char`)
- Repository files read this session, with line references in the text: `EntraClientCredentials.java`, `SesTransport.java`, `SesTransportProvider.java`, `GraphTransport.java`, `GraphTransportProvider.java`, `BuiltInTransports.java`, `ImportRulesTest.java`, `TransportRegistryTest.java`, `LiveSesTest.java`, `Mail.java`, `MailAddress.java`, `MailMessage.java`, `Attachment.java`, `TokenProvider.java`, `MailTransport.java`, `PublicTypesDocumentThreadSafetyTest.java`, `.gitignore`, `.env.sample`, `.github/workflows/ci.yml`
- Run here: JDK PKCS#8 parse and RS256 signature verified by OpenSSL 3.5.5; JDK `Base64` MIME encoder layout; `Date` pattern under a German default locale; Python MIME check with two negative controls; scratch-repo `.gitignore` pattern test; baseline offline Maven run

### Secondary (MEDIUM confidence)
- `.planning/research/SUMMARY.md`, `STACK.md`, `ARCHITECTURE.md`, `PITFALLS.md`, `FEATURES.md` (2026-12-04): milestone research, accepted as the base; points re-verified above are cited individually

### Tertiary (LOW confidence)
- Community-reported Gmail behaviour carried over from the milestone research (Bcc stripping, From rewriting, `failedPrecondition`, blocked types, 413 on the JSON path); all are live-test rows and are marked as assumptions, not facts

Provider note: no `research-plan`/`research-store` seam calls were made. The facts came from Google's raw pages and RFCs fetched with `curl` (authoritative sources), and nothing was cached, to avoid adding tracked files under `.planning/research/.cache/`.

## Metadata

**Confidence breakdown:**
- Standard stack: HIGH, no new dependency; every JDK mechanism run here.
- Architecture: HIGH, copies of code read this session; MEDIUM only on MIME nesting choice.
- Google facts: HIGH, raw pages and discovery document today. The one gap is the human-readable upload size (Open Question 1).
- Pitfalls: HIGH for what the core does and does not validate (read from source); MEDIUM for Gmail runtime behaviour (live-only).

**Research date:** 2026-12-04
**Valid until:** 2026-12-18 for Google page details (Google edits these pages; the reference page changed since the first milestone research), longer for the code-reading findings.
