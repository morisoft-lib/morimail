# Architecture Patterns: Gmail transport (v0.4.0)

**Domain:** a built-in `gmail` transport plus Google token providers in an existing Java 17 mail library, and the sample CLI that drives it
**Researched:** 2026-12-04
**Scope:** integration of the NEW features only. Existing contracts were read from the code (`TokenProvider`, `TransportProvider`, `MailTransport`, `MailAccount`, `Mailer`, `GraphTransport`, `SesTransport`, `EntraClientCredentials`, `ImportRulesTest`, the sample's `AccountFile` and `SerialMail`), not re-derived.
**Overall confidence:** HIGH for the integration points (read from the code), MEDIUM for Gmail error rows, From/Bcc behaviour and size limits (Google pages read today, nothing seen live yet).

## Verdict in one paragraph

Same result as SES: **no core type changes.** `MailMessage` already carries both bodies, the attachments and the inline-image `contentId`, which is all a MIME transport needs. `TokenProvider` fits a service-account provider and a refresh-token provider unchanged. The core edit is one line in `BuiltInTransports.providers()`. Two packages are new: `gmail` (transport, provider, MIME writer) and `google` (one token class, the analogue of `entra`). Two existing tests must be edited in the same commits or the build goes red (`ImportRulesTest`, `TransportRegistryTest`). The mailbox is not an option and not the from-address: the transport always calls `users/me`, and the token provider decides whose mailbox that is. This is the one real difference from Graph, and it drives the sample's account file.

## Recommended Architecture

```
consumer / sample
   |  GoogleCredentials.withServiceAccountKeyFile(path, "sender@example.com")   // or withRefreshToken(id, secret, token)
   |  MailAccount.builder("g").transport("gmail").auth(credentials)[.option("baseUrl", ..)].defaultFrom(..)
   v
TransportRegistry --(BuiltInTransports.providers(): graph, ses, gmail)--> GmailTransportProvider.create(options, auth)
   |                                                                       (checks keys/types, auth != null)
   v
Mailer.send(mail) -> validate(message) -> GmailTransport.send(message)
                                            1. MimeWriter.write(message, Instant.now()) -> byte[] RFC 5322 message
                                            2. token = auth.accessToken("https://www.googleapis.com/auth/gmail.send")
                                            3. POST {baseUrl}/gmail/v1/users/me/messages/send
                                               Authorization: Bearer ..., body {"raw": base64url(mime)}
                                            4. 401 -> auth.freshAccessToken(scope, token), one retry
                                            5. 2xx -> return; else status + error.status/reason -> exception

GoogleCredentials (package google, implements TokenProvider)
   service account:  RS256 JWT {iss=client_email, sub=mailbox, scope, aud=token URI, iat, exp}
                     -> POST https://oauth2.googleapis.com/token  grant_type=jwt-bearer&assertion=..
   refresh token:    POST https://oauth2.googleapis.com/token  grant_type=refresh_token&client_id&client_secret&refresh_token
   both:             parse access_token + expires_in, cache until 5 min before expiry, one request at a time
```

`gmail` and `google` import only the JDK, Jackson and core types; they do not import each other or `graph`, `entra`, `ses`. Nothing is shared with those packages: the lines that both need are written again, as the project already does (spec 5, `docs/architecture.md` "Imports").

### Component Boundaries

| Component | New / modified | Responsibility | Communicates With |
|-----------|----------------|----------------|-------------------|
| `gmail/GmailTransportProvider` (public, about 90 lines) | NEW | id `gmail`; option `baseUrl` only; `auth` must not be null; messages name keys, never values | core `TransportProvider`, `GmailTransport` |
| `gmail/GmailTransport` (package-private, about 250 lines) | NEW | `validate` (limits), `send` (POST, one 401 retry), `failure` (error mapping), size and header-safety checks | `MimeWriter`, `TokenProvider` (core), JDK `HttpClient`, Jackson |
| `gmail/MimeWriter` (package-private, about 250 lines) | NEW | Builds the RFC 5322 / MIME bytes from a `MailMessage`; RFC 2047 encoded-words, header folding, base64 parts, nested multiparts | `GmailTransport` only |
| `google/GoogleCredentials` (public, about 320 lines) | NEW | `TokenProvider` for both Google flows: key-file parsing (PKCS#8 PEM), RS256 JWT, form POST, response parsing, cache, lock, error mapping | core `TokenProvider`, JDK, Jackson |
| `BuiltInTransports.providers()` | MODIFIED (+1 line, Javadoc) | add `new GmailTransportProvider()` | `gmail` package (the one core file allowed to name it) |
| `ImportRulesTest` | MODIFIED | `gmail` joins the built-in packages; `gmail` and `google` join the "keep apart" list; `google` is forbidden in core files like `entra` | the source text of all packages |
| `TransportRegistryTest` | MODIFIED | `containsExactly("graph","ses")` and `"Available: graph, recording, ses"` become `gmail, graph, ses` and `gmail, graph, recording, ses` (TreeMap order) | `BuiltInTransports` |
| Core: `TokenProvider`, `TransportProvider`, `MailTransport`, `MailMessage`, `Attachment`, `MailAddress`, `Mailer`, `MailAccount`, errors | UNCHANGED | | |
| Sample `AccountFile`, `SerialMail`, `SendCommand` (help text), example and dev account files, `.env.sample` | MODIFIED (phase after the stop) | `transport=gmail`, key rules, mailer branch | `gmail`, `google` through the public API only |

## Decisions (each with the tradeoff and one recommendation)

### D1. Package layout: `gmail` plus `google`, not one package
**Recommendation: two packages, `gmail` for transport + provider + MIME writer, `google` for the token class.**
- Precedent: `graph` / `entra` are split the same way, and `ImportRulesTest` already enforces that a transport and its token client do not import each other. The token class speaks Google OAuth, not Gmail: it is reusable for any later Google API, and a Gmail transport can be paired with a consumer's own `TokenProvider` (a lambda, a vault client). Keeping them apart keeps that property tested.
- One package would save one directory and one `ImportRulesTest` entry, but then nothing stops the transport from reaching into the credentials class, and the test that proves the `TokenProvider` seam is clean would be gone.
- Cost of the split: one more line in `ImportRulesTest` (`GOOGLE_PACKAGE`), and a second `checkMentions(..., GOOGLE_PACKAGE, true, ...)` for core files, as for `ENTRA_PACKAGE`. Low stakes, reversible.

### D2. The MIME writer lives in `gmail`, package-private
**Recommendation: yes, in `gmail`, as a package-private final class with one static `write` method.**
- It has exactly one user. The planned SMTP transport will use Angus Mail (spec section 2, "Angus Mail will join the list when the SMTP transport is built"), so it will not reuse a hand-written writer. A shared `mime` package would be a premature abstraction, and the import rule would forbid `ses` and `graph` from using it anyway without a public core API.
- Keep it one class, not `MimeWriter` + `HeaderEncoder` + `Multipart` + `Boundary` (Rule 0: "prefer one clear class over several small ones that only forward calls"). It is a pure function `byte[] write(MailMessage, Instant now)`, so it is unit-testable without HTTP.
- Revisit trigger: if the SMTP transport is built with a hand-written writer too (it is not planned), that is the "two real implementations" moment. Not before.

### D3. The mailbox: always `users/me`; no `userId` option; the token provider decides
**Recommendation: `userId` is the fixed path segment `me`. Neither the from-address nor an option feeds the URL.**
- A Gmail access token is already bound to one mailbox: for a service account it is the `sub` claim of the JWT, for a refresh token it is the user who consented. Calling `users/other@example.com/messages/send` with a token for another user fails (delegation denied, 403), so a `userId` option could only ever equal what the token already says. `me` is the documented way to say "the token's user" (send reference: "the special value `me` refers to the authenticated user").
- Consequence the docs must state: **the from-address does not select the mailbox.** `From` goes into the MIME header only. Gmail sends as the token's user; a `From` that is not that user's primary address or one of their verified send-as aliases is replaced by Gmail (behaviour known from practice, not stated on the pages read: MEDIUM, test in the live run). The library does not check it locally (existing Out of Scope: "Local check of allowed from-addresses").
- Consequence for `sub`: **one `GoogleCredentials` instance per mailbox, therefore one `MailAccount` per mailbox.** `TokenProvider.accessToken(String scope)` has no user parameter and should not get one (spec 7.3, and Rule 0). A consumer with three sending mailboxes builds three accounts; `Mail.using(accountId)` picks. The key file is parsed three times, which costs nothing. Do not add a `forSubject(String)` copy method until someone asks.
- Contrast with Graph, where the mailbox is in the URL and one credential serves many mailboxes. This asymmetry is inherent to Gmail, not a design choice to fix.

### D4. `TokenProvider` fits both Google flows unchanged
**Recommendation: no change to the interface, no new default method.**
- `accessToken(scope)`: for the service account the scope goes into the JWT `scope` claim (`https://www.googleapis.com/auth/gmail.send`, which the transport passes). For the refresh token the scope was fixed at consent, so the provider **ignores the argument for the request** (it does not send `scope`) but still uses it as the cache key, as `EntraClientCredentials` does. A refresh token consented without `gmail.send` makes Gmail answer 403 insufficient scope, which the transport maps to auth-required.
- `freshAccessToken(scope, rejectedToken)`: the existing override pattern applies as is. Drop the cached token only if it equals `rejectedToken`, then fetch (or return a newer cached one). It is exactly what the Gmail 401 retry needs.
- Refresh-token rotation: Google does not rotate the refresh token on refresh, and the response has no new one to store. This is why "no token store" holds. If a response ever carries a `refresh_token`, ignore it. A revoked or expired refresh token is HTTP 400 `invalid_grant`, which maps to `AuthRequiredException` like Entra's 4xx rule. The reasons it can die (revoked, unused six months, password change with Gmail scopes, "Testing" publishing status gives 7 days, 100-token limit per client and user, admin restriction) are for `docs/gmail-setup.md`; the code cannot tell them apart.

### D5. One class `GoogleCredentials` with two factories, not two classes
**Recommendation: one public final class, mirroring `EntraClientCredentials` (which already holds a secret flow and a certificate flow in one class with nullable fields).**
- The owner decision says "two Google TokenProviders". Two factories on one class are two providers in behaviour. Two classes would either duplicate the cache, lock, form POST, response parsing and error mapping (about 150 lines), or need a shared package-private helper or base class. A base class is exactly what Rule 0 forbids; a helper class that only both providers call is a "class that forwards". One class with a nullable `privateKey` (null = refresh flow) is the plain version and has precedent.
- Factories (names mirror `withSecret` / `withCertificate`):
  - `withServiceAccount(String clientEmail, PrivateKey key, String subject)`: the primitive, easy to test with a generated key.
  - `withServiceAccountKeyFile(Path jsonKeyFile, String subject)`: reads `client_email` and `private_key` (PKCS#8 PEM) with Jackson, builds the key with `KeyFactory.getInstance("RSA")` and `PKCS8EncodedKeySpec`. Ignore `token_uri` from the file: Google's own page shows two different values for it (`https://accounts.google.com/o/oauth2/token` in the Console example, `https://oauth2.googleapis.com/token` in the gcloud example) and the JWT `aud` must be the current token endpoint. Use the constant, overridable by the test copy method.
  - `withRefreshToken(String clientId, String clientSecret, String refreshToken)`: require all three non-blank (Google calls `client_secret` optional for some client types; requiring it is simpler and relaxing later is not a break).
  - `tokenEndpoint(URI)`: copy method like `EntraClientCredentials.authority(URI)`, https or loopback only, for WireMock.
  - Package-private `forTest(Clock, Duration)` seam as in Entra.
- The class name is cosmetic and reversible; `GoogleCredentials` is chosen because Entra's is `EntraClientCredentials`. If the owner prefers two classes for readability, the cost is about 150 duplicated lines, still no base class.

### D6. JWT / key code: copy the shape, share nothing with `entra`
**Recommendation: write it again in `google`.**
- What is the same as `EntraClientCredentials.assertion`: base64url without padding, a header map and a claim map through Jackson, `signingInput.getBytes(US_ASCII)`, `Signature.initSign`, `signingInput + "." + b64url(sig)`. About 15 lines.
- What differs: algorithm `SHA256withRSA` (RS256, plain PKCS#1 v1.5, no `PSSParameterSpec`, no `x5t#S256`), header `{"alg":"RS256","typ":"JWT"}`, claims `iss`, `sub`, `scope`, `aud`, `iat`, `exp` (Google: `exp` at most 1 hour after `iat`; use 10 minutes like Entra), key from a PKCS#8 PEM string, not from a PKCS12 store. The shared part is smaller than the different part, so an extracted helper would save nothing, and `entra` <-> `google` imports are forbidden anyway.
- What to copy as structure, not code to share: the `Token` record whose `toString` hides the value, the `ReentrantLock` single-flight, `usable()`, `cachedOrFetch()`, `fetch()` status mapping (429, 5xx, I/O: transient; every other 4xx, 3xx and an unusable 200: auth-required), `isHeaderSafe`, `clean`, `retryAfter` (seconds only), and the EntraTokenCacheTest / EntraTokenErrorsTest designs for tests.
- Known cost: `clean` (address scrub, 1000/300 cut) is now written a fourth time (`graph`, `entra`, `google`; `gmail` avoids it, see D8). Sharing needs a public core helper, which is a new public API for the owner to decide. Defer; note it in tech debt.

### D7. Options map: only `baseUrl`
**Recommendation: `gmail` accepts exactly one option, `baseUrl`.**
- `baseUrl`: absolute https URL with a host (http only for `localhost`, `127.0.0.1`, `[::1]`), default `https://gmail.googleapis.com`; the transport appends `/gmail/v1/users/me/messages/send`. It exists for WireMock and for the sample's end-to-end tests, as in `graph` and `ses`. Same copy of `checkedBaseUrl` / `secureOrLoopback` as in `graph` (the simpler variant; the `ses` path-signing rules do not apply, nothing is signed).
- Not options: `userId` (D3), `saveToSentItems` (Gmail always keeps a copy in Sent), scope (fixed constant `https://www.googleapis.com/auth/gmail.send`, the narrowest of the four scopes the send reference accepts), size limits, timeouts (fixed constants 10 s connect and 30 s request as in the other transports).
- `create` throws `IllegalArgumentException` for an unknown key, a non-String or invalid `baseUrl`, and `auth == null` ("the gmail transport needs a TokenProvider (auth)"). Messages name keys, never values.

### D8. Error mapping shape: SES-style identifiers, Graph-style 401 retry
**Recommendation: build the message from the HTTP status and allow-listed identifiers only; never read Google's free-text `error.message`.**
- Google's error body is `{"error":{"code":403,"message":"...","errors":[{"domain":"..","reason":"rateLimitExceeded",...}],"status":"PERMISSION_DENIED"}}` (the Gmail errors page shows `code`, `message`, `errors[].reason`; the `status` field is the standard Google API error model, not shown on that page: MEDIUM). `message` can name the user (for example "Delegation denied for user@..."), so, as with Graph's 404 finding, it stays out of exception messages. Read `errors[0].reason` and `error.status`, keep each only if it matches `[A-Za-z][A-Za-z0-9_]{0,63}` (SES `ERROR_TYPE` idea), print `HTTP <status>, reason <r>, status <s>`. This also means `gmail` needs no address-scrubbing `clean()`.
- Proposed table (all rows WireMock-only until the live run; the checkpoint exists to correct them):

| Answer | Exception | Basis |
|--------|-----------|-------|
| I/O error, timeout | `TransientMailException` | as Graph and SES |
| 429; any 5xx | `TransientMailException` (`Retry-After` seconds if present) | Gmail errors page: 429 and 500/503 retry with backoff |
| 403 with reason `rateLimitExceeded` or `userRateLimitExceeded` (also `dailyLimitExceeded`) | `TransientMailException` | page says backoff for the first two; `dailyLimitExceeded` is "raise the quota", but a stray stop-the-run is worse than a retry and SES did the same for its daily quota (MEDIUM, owner may prefer auth-required) |
| 401 | one retry with `freshAccessToken`; second 401 is `AuthRequiredException` | spec 6.3 pattern, Gmail page: "refresh the access token" |
| 403 any other reason (scope insufficient, delegation denied, API not enabled) | `AuthRequiredException` | all are "fix the credentials, the consent or the admin grant"; same reasoning as SES decision A3 |
| 400 with `status`/reason `failedPrecondition` | `SenderRejectedException` | the answer a service-account call without delegation, or a user without Gmail, gets ("Precondition check failed", "Mail service not enabled"); analogue of Graph's 404 `ErrorInvalidUser` (LOW to MEDIUM: from practice, not from a page; verify live) |
| other 4xx, 1xx, 3xx (400 invalid argument, 404, 413) | `PermanentMailException` | class rule as Graph; redirects never followed |

## Data Flow

1. `Mailer.send` finds the account, applies `defaultFrom`, calls `GmailTransport.validate` then `send`.
2. `validate` (no network, no token): see "Limits in `validate`" below.
3. `send`: `MimeWriter.write` reads each attachment file again (a file that vanished is `InvalidMailException` naming the file, never its content, as in the other transports), returns bytes. `raw` = `Base64.getUrlEncoder().encodeToString(bytes)`. JSON `{"raw": raw}` via Jackson `ObjectNode`.
4. Token from the provider, POST, one 401 retry, map the answer.
5. Success is HTTP 2xx; the response `Message` (id, threadId) is ignored (Graph's 202 and SES's response are ignored the same way).

**Endpoint choice, flagged:** the JSON `raw` endpoint (`/gmail/v1/users/me/messages/send`) is chosen because every Google example uses it. The media-upload endpoint (`/upload/gmail/v1/users/me/messages/send?uploadType=media`, `Content-Type: message/rfc822`, body = the MIME bytes) is also officially documented, sends no JSON and no base64url (about 25 percent less data) and is the better route for big mail. The pages read today state no size limit for either (the send reference points to a guide, the guide and the upload guide say nothing). Start with `raw`, keep the URI and body in one private method, and let the opt-in big-attachment probe of the live test decide whether to switch. Reversible, one method.

### MIME structure (what `MimeWriter` produces)

```
no attachments, one body kind            text/plain  or  text/html                    (single part)
both bodies, nothing else                multipart/alternative  [text, html]
inline images (html required)            multipart/related  [html, image/...; Content-ID: <id>; inline]
both bodies + inline images              multipart/alternative [text, multipart/related [html, images]]
regular attachments                      multipart/mixed [ <the above>, attachment parts; Content-Disposition: attachment ]
```

- Wrappers appear only when needed, so a plain mail is a single part.
- Every body and attachment is `Content-Transfer-Encoding: base64` with `Base64.getMimeEncoder(76, "\r\n")`. One code path, no quoted-printable, no 8-bit questions, and **a boundary can never occur inside a part** (the base64 alphabet has no `_` or `-`, no line starts with `--`), so no boundary collision check is needed. Boundary: `=_morimail_` + random UUID. Cost: text bodies grow by a third, irrelevant here.
- Headers: `From`, `To`, `Cc`, `Bcc`, `Reply-To`, `Subject`, `Date` (RFC 1123 from the passed `Instant`, which makes tests deterministic), `MIME-Version: 1.0`. No `Message-ID` (Gmail generates one; MEDIUM, confirm live). `Bcc` is written because the send reference says the message goes to the recipients in the `To`, `Cc` and `Bcc` headers; whether Gmail strips the `Bcc` header from the delivered copy is not stated on the pages read: live check, and the test must prove the writer writes it exactly once.
- Non-ASCII in `Subject` and in display names: RFC 2047 `=?UTF-8?B?...?=`, words of at most 45 UTF-8 bytes split at code point boundaries (the same rule `SesTransport.fromEmailAddress` uses; written again, `ses` and `gmail` must not import each other), joined by CRLF + space. Address lists are folded between addresses (500 recipients exceed the 998-character line limit). Quoted display names escape `\` and `"`.
- Attachment names: `Content-Type: <type>; name=...` and `Content-Disposition: ...; filename=...`; non-ASCII names go as RFC 2231 `filename*=UTF-8''...` with an ASCII fallback. This is the one MIME detail to settle by experiment in the phase (see Pitfalls); both forms are widely accepted.

### Limits in `validate` (all in `GmailTransport.validate`, none in core)

- Recipients: To + Cc + Bcc at most 500 (Workspace page lists 500 for the Gmail API; 2,000 for a standard message, so 500 is the binding one). MEDIUM.
- Total size: sum of attachment file sizes plus body bytes at most 25,000,000 bytes before encoding (Workspace page: 25 MB "before encoding"; the unit is not stated, so decimal and conservative like SES's 40,000,000). The writer is deterministic, so no JSON-allowance estimate is needed, but the check stays an input-size check, not a MIME-size check. MEDIUM; the live probe corrects it.
- Header safety that the core does not give: attachment `contentType` must be `token/token` without parameters (the core only checks for a `/` and no line break, and the writer appends `; name=`), a content ID must be printable ASCII (a `Content-ID` header cannot be RFC 2047 encoded), and an address with a non-ASCII character is refused with a message that names the field and says "use an ASCII address" (SES refuses a non-ASCII local part; Gmail's handling of 8-bit headers is untested, refusing is the cheap and safe answer). The subject and display names are already free of line breaks in `build()`.
- Not checked: Gmail's blocked attachment types (executables and scripts). SES got a 90-entry list because it said so on a documented page; for Gmail the pages read today do not give a list and the failure mode is unknown. Map whatever the 400 is to permanent, probe once in the live test (attach a harmless file named `x.exe`), add a list only if the answer is unclear.

## Patterns to Follow

### Pattern 1: Provider checks options, transport holds final fields
**What:** `GmailTransportProvider.create` is a switch over option keys that throws `IllegalArgumentException` naming the key; `GmailTransport` has only final fields, one `HttpClient` (`followRedirects(NEVER)`), no per-send state, no logging. Same as `GraphTransportProvider` and `SesTransportProvider`.
**When:** always, for built-in transports. Gives thread safety by construction, which the Javadoc must state (`PublicTypesDocumentThreadSafetyTest` fails otherwise).

### Pattern 2: Cache plus single-flight in the token class
**What:** copy of `EntraClientCredentials`: volatile `Token` record, `ReentrantLock`, 5-minute margin, `freshAccessToken` drops the cached token only if it is the rejected one, a failure is never cached.
**Example:**
```java
@Override
public String freshAccessToken(String scope, String rejectedToken) throws MailException {
    lock.lock();
    try {
        Token token = cached;
        if (token != null && token.value().equals(rejectedToken)) {
            cached = null;
        }
        return cachedOrFetch(scope);
    } finally {
        lock.unlock();
    }
}
```

### Pattern 3: Deterministic seams for tests
**What:** `MimeWriter.write(message, Instant now)` and `GoogleCredentials.forTest(Clock, Duration)`: time is a parameter, so tests assert exact `Date` headers and token expiry without sleeping.

## Anti-Patterns to Avoid

### Anti-Pattern 1: A `userId` option, or building the URL from `from`
**Why bad:** it suggests the from-address selects the mailbox. It does not; with a mismatched token Gmail answers 403 or silently rewrites `From`. **Instead:** `me`, and document D3.

### Anti-Pattern 2: A `MimeBuilder` interface or an abstract `HttpTransport` base with `Gmail`, `Graph`, `Ses` subclasses
**Why bad:** Rule 0 (two extension points only), and the import rule forbids the sharing. **Instead:** three packages, three honest copies of the 10-line helpers.

### Anti-Pattern 3: Per-user `sub` through the `TokenProvider` signature
**Why bad:** widens a published interface and breaks lambda use (spec 7.3). **Instead:** one provider instance per mailbox (D3).

### Anti-Pattern 4: Reading `error.message` into exceptions
**Why bad:** Google's text can name the delegated user; the sample prints exception messages into stop lines and the journal. **Instead:** status plus allow-listed `reason` and `status` (D8).

### Anti-Pattern 5: Committing a service-account key or a PEM
**Why bad:** public repo, permanent history, and secret scanners flag a PEM block. **Instead:** tests generate an RSA key pair with `KeyPairGenerator` and write the JSON key file into a `@TempDir`. The throwaway PKCS12 exception in CLAUDE.md does not extend to PEM files.

## Sample (`morimail-sample-serial`) changes

New work after the stop; touches the same three files SES touched.

**`AccountFile`** (record gains three components, `transport` accepts `gmail`):
- New keys: `serviceAccount.keyFile` (path to the JSON key), `serviceAccount.subject` (the mailbox to impersonate), `refreshTokenEnv` (name of an environment variable). Reused existing keys: `clientId` (the OAuth client id in refresh mode) and `secretEnv` (name of the variable holding the OAuth client secret). Reuse means no new env-hint logic: the "names an environment variable, it does not hold the secret itself" hint already covers `secretEnv`, and must be extended to `refreshTokenEnv`.
- Mode is chosen by which keys are present, like `requireGraph`: `serviceAccount.keyFile` + `serviceAccount.subject` (service account), or `clientId` + `secretEnv` + `refreshTokenEnv` (refresh token); a mix, or neither, is one pre-flight line naming the keys. `from` is required for gmail.
- `serviceAccount.subject` is required and explicit, not defaulted from `from`. Tradeoff: one more key in the common case where they are equal, versus hiding the concept that makes the most common setup error (a sender alias that is not the mailbox). Adding a default later is not a break; removing one is. Low stakes.
- `${NAME}` expansion already applies to every value, so `serviceAccount.keyFile=${MAIL_GMAIL_KEY_FILE}` works.
- The existing message "key 'transport' must be graph or ses" and the `--account` help text change to include gmail.

**`SerialMail.mailer`**: a `"gmail".equals(account.transport())` branch next to the `ses` one. Service-account mode: `GoogleCredentials.withServiceAccountKeyFile(Path.of(keyFile), subject)`, catching `IllegalArgumentException` and rethrowing a fixed text that names the key `serviceAccount.keyFile`, never the path or the library message (the existing `certificateCredentials` precedent). Refresh mode: the two env lookups through the existing `unsetVariable(...)` helper. Then `MailAccount.builder(id).transport("gmail").auth(credentials.tokenEndpoint(..)).option("baseUrl", ..)`. The signature gains two test-seam parameters (token endpoint, Gmail base URL); there are four callers (`SerialMail.realMailer`, `SendRunTest`, `GraphEndToEndTest`, `SesEndToEndTest`), so add the parameters rather than introduce an `Endpoints` record (Rule 0). Revisit at the next transport.

**Example account files (all values are examples, per the public-repo rule):**

```properties
# example-campaign/account-gmail.properties : Google Workspace service account (domain-wide delegation)
account.id=gmail-main
transport=gmail
from=newsletter@example.com
serviceAccount.keyFile=/path/to/service-account-key.json
serviceAccount.subject=newsletter@example.com
```

```properties
# example-campaign/account-gmail-refresh.properties : a refresh token you obtained elsewhere
account.id=gmail-main
transport=gmail
from=sender@example.com
clientId=000000000000-example.apps.googleusercontent.com
secretEnv=MAIL_GOOGLE_CLIENT_SECRET
refreshTokenEnv=MAIL_GOOGLE_REFRESH_TOKEN
```

The service-account key file is a path, like `certificate.path`: it is a secret file, not a secret value, and the guide tells the owner to keep it outside the repository. Dev files `dev-account-gmail.properties` (and a refresh variant) read `${MORIMAIL_DEV_GMAIL_*}` and the `.env.sample` gets a Gmail block with the same "leave empty to skip" convention as SES, so a Graph-only live run stays green.

**Not changed:** `Campaign`, `Journal`, `SendCommand` logic, rate limit, retry loop. The sample retries transient errors three times and stops on sender and auth errors, so the D8 table decides what the sample does without any sample code. `--dry-run` does not check Gmail options or limits (same documented gap as SES); do not widen it.

## Test strategy (no new dependency on the recommended path)

| Test | What it proves | How |
|------|----------------|-----|
| `MimeWriterTest` (unit, no HTTP) | structure per case in the MIME table, headers, folding, encoded-words, CRLF, line lengths | write bytes, parse back with a small test-only reader, plus raw-byte assertions |
| `GmailValidateTest` | each limit, each refusal, messages never contain addresses, subject or body | direct `validate` calls, as `SesValidateTest` |
| `GmailRequestTest` | one POST to `/gmail/v1/users/me/messages/send`, `Authorization: Bearer`, JSON `{"raw": ...}`, base64url decodes to the writer's bytes, `baseUrl` with and without trailing slash | WireMock + stub provider; read `findAll(postRequestedFor(...))` |
| `GmailErrorMappingTest` | each row of the D8 table, `Retry-After` seconds, 401 retry once then auth-required, message holds no free text | WireMock stubs with scenario state for the 401 case |
| `GmailAccountTest` | unknown key, bad `baseUrl`, null auth, secret never in a message | `MailAccount.builder`, as `SesAccountTest` |
| `GoogleCredentials*Test` (3 classes like `Entra*Test`) | JWT header and claims; RS256 signature verified with the generated public key; form fields for both flows; cache margin; single flight with parallel callers; `freshAccessToken`; 400 `invalid_grant`, 429, 5xx, I/O, unusable 200; message holds no address | WireMock `POST /token`, injected `Clock` |
| `SendThroughGmailTest` | the whole path through `Mailer` for both credential kinds, token fetched once for two mails | WireMock for both endpoints |
| `ImportRulesTest`, `TransportRegistryTest`, `PublicTypesDocumentThreadSafetyTest` | package separation, registry list, Javadoc | existing tests, edited |
| `LiveGmailTest` (tag `live`, run by the owner with `-Plive`) | real Gmail accepts the MIME; error rows; From rewrite; Bcc; inline rendering; non-ASCII; big attachment probe; blocked-type probe | one class, skips itself when its variables are empty (`LiveSesTest` pattern), prints one line per probe |
| Sample `GmailEndToEndTest`, `AccountFileTest`, `PreflightTest` additions | key rules, pre-flight lines, a campaign through the sample for both modes, rerun sends nothing | WireMock, injected env map (`SesEndToEndTest` pattern) |

**Parsing the MIME back without Jakarta Mail (the owner's question).** The JDK has no MIME parser, and a test dependency needs the owner's approval (CLAUDE.md). Recommendation: **no new dependency.**
1. Write a test-only `MimeReader` in `src/test/java/.../gmail/` (about 80 lines): unfold headers, read `Content-Type` and its `boundary`, split on `--boundary` lines, recurse for nested multiparts, decode `base64` with `Base64.getMimeDecoder()`, decode `=?UTF-8?B?...?=` words with one regex. It returns a small tree the tests assert on.
2. Because a self-written writer tested by a self-written reader can share a misreading of the RFC, add assertions that do not use the reader, on the raw bytes: every line ends in CRLF and no bare LF or CR occurs, no line is longer than 998 and no base64 line longer than 76, all header bytes are ASCII, the boundary appears only as delimiter lines, the closing boundary is present.
3. Once, by hand, in the phase: dump one rich message (non-ASCII subject and name, both bodies, inline image, attachment, 60 recipients) and parse it with Python 3 `email` (`python3` is installed on this machine). Record the result in the phase summary. This mirrors the OpenSSL cross-check used for PS256 in v0.1.0. It is not part of `mvn verify`.
4. The owner's live run is the real oracle: Gmail's own parser and the mail client's rendering.

Alternative needing owner approval: `org.eclipse.angus:angus-mail` in **test** scope as an independent parser. Tradeoff: a real oracle in the build, versus a new (test-only) dependency with four jars, which the SMTP milestone will bring in anyway. It would not touch the library jar or the Jackson-only rule. Reversible. I recommend asking at the phase start only if the owner wants it; the plan above does not depend on it.

JWT tests need no committed key: `KeyPairGenerator.getInstance("RSA")` with 2048 bits (a second per test class; use `@BeforeAll`), PKCS#8 PEM from `key.getEncoded()` and `Base64.getMimeEncoder(64, "\n")`, JSON key file in `@TempDir`, signature verified with `SHA256withRSA` and the public key. The one-time `openssl dgst -sha256 -verify` cross-check is cheap insurance, but RS256 is plain PKCS#1 v1.5 and much lower risk than the PS256 case.

## Build order and the hard stop

Sizing in GSD terms: this is one milestone with two phases; the first is about as large as Phase 10 (SES transport), the second as Phases 11 and 12 together. Phase numbering continues at 13.

**Phase 13: Gmail transport and Google tokens (library only). Ends at the hard stop.**
1. `MimeWriter` + `MimeWriterTest` + the test-only `MimeReader`. Pure function, highest risk, no dependency on anything else, so it goes first and proves the riskiest part offline.
2. `google/GoogleCredentials`: refresh flow, cache, errors first (small), then the service-account flow (key file parse, RS256). In the same commit as the first file in `google`, edit `ImportRulesTest`, or its "files are not empty" and package rules go red or silently skip the new package. Independent of step 1; plans 1 and 2 can run in parallel (disjoint files).
3. `gmail/GmailTransportProvider` + `GmailTransport` (validate, send, failure) + one line in `BuiltInTransports` + `TransportRegistryTest` and `ImportRulesTest` edits, in one commit (the same trap as SES: the registry test lists the ids).
4. `SendThroughGmailTest` through `Mailer` for both credential kinds; `LiveGmailTest` and the `.env.sample` Gmail block. Spec section 10.6 stub (options, error table with a live-status column left empty) so the owner has the table to correct.
5. `mvn verify` offline green, `-Prelease verify -Dgpg.skip` scoped as in `docs/release.md` still green (no new dependency, so nothing should change; run it once because Javadoc strictness bit before).
6. **HARD STOP. Report to the owner.** The owner runs `LiveGmailTest` against a Workspace service account and against a refresh token and answers: (a) accepted by Gmail, (b) From rewrite with a non-alias, (c) Bcc stripped from the delivered copy, (d) inline image renders, (e) non-ASCII subject, name and file name display correctly, (f) the 403/400 rows (delegation not granted, wrong scope, no mailbox, revoked refresh token), (g) 25 MB limit and the JSON `raw` size behaviour, (h) a blocked attachment type. The error table and the limits are corrected from these, as after Graph and SES.

**Phase 14: Sample and docs (after the stop).**
1. `AccountFile`, `SerialMail`, `SendCommand` help, example and dev files, `.env.sample`, tests (`GmailEndToEndTest`).
2. `docs/gmail-setup.md` (both modes), spec 10.6 and its live column, `docs/architecture.md` "Gmail transport" and "Differences from the Google documentation", README.
3. Release is the owner's.

Why this order: the writer and the token class are leaves with no dependency on each other; the transport is glue over both; the registration line goes last because it makes every other test see the new transport. The sample comes after the stop because its account keys and pre-flight text depend on what the live run teaches (as `transport=ses` did).

## Scalability Considerations

| Concern | One mailbox (sample) | 10 mailboxes in one `Mailer` | High volume |
|---------|----------------------|------------------------------|-------------|
| Tokens | one cached token, one request per hour | 10 accounts, 10 `GoogleCredentials`, 10 cached tokens | unchanged; Google token endpoint is not the limit |
| Request size | JSON `raw` is 1.78 times the file bytes (base64 of base64url) | same | switch to the upload endpoint (D-flag above) |
| Quota | Workspace: 2,000 messages and 10,000 recipients per user per day, 1,500 for mail merge (Google page, Workspace plans) | per mailbox | consumer's job (spec 2: batching and scheduling are the consumer's); the sample's default 20 mails/minute is far below |

## Sources

- Gmail `users.messages.send` reference: https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/send (read 2026-12-04; endpoints, scopes, `me`, To/Cc/Bcc sentence). HIGH.
- Gmail sending guide: https://developers.google.com/workspace/gmail/api/guides/sending (read 2026-12-04; `raw` is base64url RFC 2822; no size, From or Bcc statements). HIGH for what it says, silent on the rest.
- Gmail error handling: https://developers.google.com/workspace/gmail/api/guides/handle-errors (read 2026-12-04; status and reason table, error body shape). HIGH.
- Google service-account OAuth: https://developers.google.com/identity/protocols/oauth2/service-account (read 2026-12-04; RS256 only, claims, `exp` at most 1 hour, `aud`, token request and the `unauthorized_client` / `invalid_grant` examples, admin console delegation steps and propagation up to 24 hours). HIGH.
- Google OAuth web-server flow, refresh section: https://developers.google.com/identity/protocols/oauth2/web-server (read 2026-12-04; refresh request fields, `client_secret` listed as optional). HIGH.
- Refresh token expiry reasons: https://developers.google.com/identity/protocols/oauth2#expiration (read 2026-12-04). HIGH.
- Service account key file fields and the key-creation org policy: https://docs.cloud.google.com/iam/docs/keys-create-delete (read 2026-12-04; fields, `token_uri` inconsistency, `iam.disableServiceAccountKeyCreation` enforced by default for organizations created on or after 2024-05-03). HIGH.
- Gmail sending limits in Workspace: https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace (read 2026-12-04; 25 MB before encoding, 500 recipients through the Gmail API, daily limits). MEDIUM (Workspace only; unit of MB not stated; no consumer-account figures).
- Upload guide: https://developers.google.com/workspace/gmail/api/guides/uploads (read 2026-12-04; simple upload with `message/rfc822`, no size stated). HIGH for the mechanism, silent on limits.
- The repository itself: `TokenProvider`, `TransportProvider`, `MailTransport`, `MailAccount`, `Mailer`, `MailMessage`, `MailAddress`, `BuiltInTransports`, `TransportRegistry`, `GraphTransport`, `GraphTransportProvider`, `SesTransport`, `SesTransportProvider`, `EntraClientCredentials`, `ImportRulesTest`, `TransportRegistryTest`, `PublicTypesDocumentThreadSafetyTest`, sample `AccountFile` and `SerialMail`, `docs/architecture.md`, `docs/spec.md` section 2. HIGH.
- Not from a page, from practice (flagged MEDIUM or LOW above): Gmail replaces a `From` that is not an alias of the token's user; Gmail adds `Message-ID`; the 400 `failedPrecondition` answer for a call without delegation or without a mailbox; Gmail's behaviour on a blocked attachment type; the size behaviour of the JSON `raw` endpoint. Each is a live-run question.
