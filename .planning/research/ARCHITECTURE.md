# Architecture Patterns: Amazon SES transport (v0.3.0)

**Domain:** a built-in `ses` transport in an existing Java 17 mail library, plus the sample CLI that drives it
**Researched:** 2026-11-30
**Scope:** integration of the NEW feature only. Existing contracts are read from the code, not re-derived.
**Overall confidence:** HIGH for integration points (read from the code), MEDIUM for SES error codes and limits (AWS docs read today, nothing seen live yet).

## Verdict in one paragraph

The hypothesis holds: **no core type changes**. `MailTransport`, `MailMessage`, `Attachment`, `MailAddress`, `MailAccount`, `Mailer`, `TransportProvider` and `TokenProvider` already carry everything SES needs (`TokenProvider` is nullable by contract). The only edit outside the new `ses` package is one line in `BuiltInTransports.providers()`, which the spec already reserves for this, and one test, `ImportRulesTest`, that hard-codes `graph` as the only package the built-in list may name and must be generalised in the same commit or the build goes red. The sample needs a `transport` key and four SES keys in `AccountFile`, a branch in `SerialMail.mailer`, and nothing in `SendCommand`, `Campaign` or `Journal`.

## Recommended Architecture

```
consumer / sample
      |  MailAccount.builder("x").transport("ses")
      |      .option("region", ..).option("accessKeyId", ..)
      |      .option("secretAccessKey", ..)[.option("sessionToken", ..)]   // auth(...) stays unset
      v
 TransportRegistry --(BuiltInTransports.providers(): graph, ses)--> SesTransportProvider.create(options, null)
      |                                                                  checks keys/types, builds the transport
      v
 Mailer.send(mail) -> validate(message) -> SesTransport.send(message)
                                              1. build JSON (Jackson ObjectNode, like GraphTransport)
                                              2. SigV4.sign(creds, region, uri, body, Instant.now())
                                              3. HttpClient POST  {baseUrl}/v2/email/outbound-emails
                                              4. 2xx -> return; else status + error type -> exception
```

Nothing is shared with `graph` or `entra`: no common HTTP helper, no common signer base class. `ImportRulesTest` keeps the three packages apart, so the small lines both transports need (`Retry-After` as seconds, the https-or-loopback base-URL check) are written again in `ses`, as the project already does for `graph` and `entra`.

### Component Boundaries

| Component | New / modified | File | Responsibility | Talks to |
|-----------|----------------|------|----------------|----------|
| `SesTransportProvider` | **new**, public final | `morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java` | id `ses`; parses and checks the options; rejects a non-null `auth`; returns a `SesTransport` | core types only |
| `SesTransport` | **new**, package-private final | `.../ses/SesTransport.java` | `validate` (SES limits), JSON body, HTTP call, status/error-type mapping. No mutable state | `SigV4`, JDK `HttpClient`, Jackson |
| `SigV4` | **new**, package-private final, one static method | `.../ses/SigV4.java` | AWS Signature V4 for one fixed shape of request (POST, JSON, fixed path, no query). Returns the headers to set | JDK `javax.crypto.Mac`, `MessageDigest` |
| `BuiltInTransports` | **modified** (1 line + Javadoc) | `.../BuiltInTransports.java` | `List.of(new GraphTransportProvider(), new SesTransportProvider())` | `ses` package (the only core file allowed to) |
| `ImportRulesTest` | **modified** (test) | `morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java` | see "Guard rails" below | - |
| `TransportRegistryTest` | **modified** (test, small) | `.../TransportRegistryTest.java` | add `find("ses")` is a `SesTransportProvider` next to the existing `graph` line (214) | - |
| `AccountFile` | **modified** | `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java` | new record fields and per-transport required-key rules | - |
| `SerialMail` | **modified** | `.../sample/SerialMail.java` | `mailer(...)` branches on transport | library |
| `SendCommand`, `Campaign`, `Journal` | **unchanged** | - | dry run never calls the mailer factory; pre-flight already calls `mailer.validate` on every row | - |
| `LiveSesTest` | **new** (test, tag `live`) | `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java` | owner-run, mirrors `LiveGraphTest` | - |
| WireMock tests | **new** | `morimail/src/test/java/de/morisoft/morimail/ses/*Test.java`, `morimail-sample-serial/src/test/.../SesEndToEndTest.java` | see Build order | - |

Nothing changes in `morimail-html`, the POMs, `module` metadata (there is none; `Automatic-Module-Name` is on the jar) or the service-loader files. `ses` is picked up by the existing `src/main/java` tree.

### Hypothesis test: why the core needs nothing

| Core type | SES needs | Result |
|-----------|-----------|--------|
| `MailTransport` (`validate`, `send`) | same two calls | fits |
| `TransportProvider.create(Map<String,Object>, TokenProvider)` | options only, `auth == null` | fits; Javadoc already says "or `null` when the transport needs none" |
| `MailMessage` | `from`, `to`, `cc`, `bcc`, `replyTo`, `subject`, `html`, `text`, `attachments` map one to one onto `FromEmailAddress`, `Destination.*Addresses`, `ReplyToAddresses`, `Content.Simple` | fits. SES takes **both** body parts natively, so unlike Graph there is no "HTML only" rule and no INFO log |
| `Attachment(filename, contentType, file, contentId)` | `FileName`, `ContentType`, `RawContent` (base64), `ContentDisposition` `ATTACHMENT`/`INLINE`, `ContentId` | fits. `contentId` non-null selects `INLINE`; the core already stores the bare ID (no angle brackets) and checks the `cid:` references both ways |
| `MailAddress(email, displayName)` | SES takes `FromEmailAddress` and recipients as header-style strings (`Name <a@b>`) | fits, but the **transport** must quote or encode the display name. `MailAddress` Javadoc already says "a transport that builds MIME headers quotes or encodes it". See Pitfalls to carry |
| `MailAccount.Builder.option(String,Object)` | secrets as `String` options | fits. `MailAccount` has no `toString` and keeps no options after `build()` (it holds the transport only) |
| Error hierarchy | transient / permanent / sender-rejected / auth-required | fits, no new class |

## Credentials: options map, not a new type

**Recommendation: keep credentials in the opaque options map** (this is the owner decision of 2026-11-30, and the code supports it). Rejected alternatives: a `TokenProvider` that returns `"key:secret"` (abuses the SPI and would leak through `scope` strings), or a new `Credentials` record in the core (a third extension point and an AWS concept in the core; Rule 0 forbids it).

| Option key | Type | Required | Notes |
|------------|------|----------|-------|
| `region` | String | yes | Signing region and default host: `https://email.<region>.amazonaws.com`. Must match `[a-z0-9-]{1,30}` (it becomes part of the host, and the credentials go to that host) |
| `accessKeyId` | String | yes | Not secret by itself, like Entra's `clientId` |
| `secretAccessKey` | String | yes | Secret |
| `sessionToken` | String | no | Secret; sent as `x-amz-security-token` and signed |
| `baseUrl` | String | no | Same rule and the same message shape as `graph`: absolute https, http only for `localhost`, `127.0.0.1`, `[::1]`. For WireMock, VPC endpoints and the China partition (`.com.cn`). The signing region still comes from `region` |

Rules for `SesTransportProvider.create`, copied from the discipline in `GraphTransportProvider`:

1. Unknown key, wrong type, blank value, or a value with whitespace or a control character is an `IllegalArgumentException` that **names the key and never the value**. The whitespace check matters: a trailing newline from a secrets file is the commonest real-world failure, and the JDK would otherwise throw an exception that quotes the header (the same reason `GraphTransport.requireToken` exists).
2. A non-null `auth` is an `IllegalArgumentException` ("the ses transport takes no TokenProvider; credentials are options"). Cheap, and it stops someone wiring an Entra provider to SES and wondering why it is ignored.
3. `SesTransport` copies the four strings into `private final` fields. It holds **no** reference to the options map, defines **no** `toString`, is a class and not a record (a record would print the secret), and writes **no log record** (same as `entra`). Javadoc of the provider says the options map holds secrets and must not be logged.
4. `SesTransport` exception messages carry status, error type and request id only (below). Nothing from the request (addresses, subject, credentials, the `Authorization` header) is ever formatted into a message.

## HTTP client, timeouts, base URL (mirror of `GraphTransport`)

| Aspect | Graph today | SES |
|--------|-------------|-----|
| Client | one `HttpClient` per transport, `followRedirects(NEVER)`, connect timeout 10 s | identical |
| Request timeout | 30 s constant, passed through a package-private constructor so a test can shorten it | identical |
| Base URL | `baseUrl` option, trailing `/` stripped | `baseUrl` option, same; default built from `region` |
| Request | `POST {base}/users/{from}/sendMail` | `POST {base}/v2/email/outbound-emails`, `Content-Type: application/json` |
| Auth | bearer token, one retry after 401 | none to refresh. Static credentials, so **no retry loop at all**: one POST, one answer |
| Test seam | `baseUrl` = WireMock | `baseUrl` = WireMock (`wm.getHttpBaseUrl()`), same constructor trick for the timeout |
| Body | Jackson `ObjectNode`, `writeValueAsBytes` | identical; the byte array is signed and sent as the same array |

### SigV4 in one class

`SigV4.sign(accessKeyId, secretKey, sessionToken, region, uri, body, Instant now)` returns three headers (`x-amz-date`, `x-amz-security-token` when present, `Authorization`). It is **static and takes the time as a parameter**: deterministic tests need no clock field, no interface and no injection framework.

- Service name `ses`, scope `<yyyyMMdd>/<region>/ses/aws4_request`.
- Signed headers: `content-type;host;x-amz-date` plus `x-amz-security-token` when a session token is set. The payload hash goes into the canonical request (it does not need the S3-only `x-amz-content-sha256` header).
- **Host:** the JDK `HttpClient` refuses a user-set `Host` header and sends `host[:port]` itself, so the signer must use `uri.getHost()` plus `:port` when the URL has an explicit port. This is exactly the WireMock case (`localhost:<random port>`) and the one place a hand-written signer breaks only in tests or only in production.
- Canonical URI is `uri.getRawPath()`; the path is the constant `/v2/email/outbound-emails` (unreserved characters only, so single and double encoding agree). No query string. State this limit in the class Javadoc; the signer is deliberately not general.
- Verification, mirroring how PS256 was proven: (a) one unit test against the published AWS example (known canonical request, string to sign and signature), (b) one hand cross-check with `curl --aws-sigv4` against a local WireMock or an echo server, recorded in the phase notes. SES itself is the final judge in the owner's live test.

## Limits checked in `SesTransport.validate` (all `InvalidMailException`, no addresses in messages)

| Rule | Source | Notes |
|------|--------|-------|
| at most 50 recipients (to + cc + bcc) | SES quotas page, "not adjustable" | read today |
| message size at most 40 MB after base64 | SES quotas page, v2 API | estimate like Graph: base64 of attachments x 78/76 (line breaks) + body JSON bytes + allowance. Use the decimal reading (40,000,000) as the conservative one; probe it once live like Graph's big-attachment probe. Whether the JSON request itself has a lower HTTP cap is not documented: LOW, probe |
| `contentId` at most 78 characters | `Attachment` API page | the core checks the characters but **not the length**, so this is not redundant |
| `filename` at most 255, `contentType` at most 78 | same page | |
| display name encodable | see Pitfalls to carry | |

Not done, on purpose (Rule 0): the list of file extensions SES refuses. SES answers `MessageRejected`, which maps to a permanent error; `docs/ses-setup.md` links the AWS list.

## Error mapping (proposal, goes into spec as a table with a live-status column)

The message format is `SES SendEmail failed: HTTP <status>, code <errorType>, request-id <id>`. **Never read the JSON `message` field**: SES texts such as the unverified-identity answer name addresses, which is the same failure that led to G-03-2 for Graph. The error type comes from the `x-amzn-ErrorType` header (value may carry a `:http://...` suffix; cut at the first `:`), falling back to a body `__type`/`code` field; the request id from `x-amzn-RequestId`. Both are whitelisted with `[A-Za-z0-9._-]{1,100}`, else `-`. That replaces the 30-line `clean()` of Graph with one regex, because there is no free text to scrub. (MEDIUM: header names are the restJson1 convention, confirm against the first live response and keep the body fallback.)

| Answer | Exception | Why |
|--------|-----------|-----|
| 2xx | return | |
| 408, 429, 5xx; 400 with `ThrottlingException` or `TooManyRequestsException` | `TransientMailException` (+ `Retry-After` seconds if present) | SES reports some throttling as 400 (Common Errors page), so status alone is not enough |
| 403/401 with `UnrecognizedClientException`, `InvalidClientTokenId`, `ExpiredTokenException`, `IncompleteSignature`, `InvalidSignatureException`, `SignatureDoesNotMatch`, `MissingAuthenticationToken`, `OptInRequired`, `NotAuthorized` | `AuthRequiredException` | the credentials or the account are unusable; a skewed local clock also lands here |
| 400 `AccountSuspendedException`, `SendingPausedException` | `AuthRequiredException` | whole account cannot send; the spec's meaning of "auth required" is "pause the account". Stops the sample at once instead of failing every row |
| 400 `MailFromDomainNotVerifiedException`; 403 `AccessDeniedException` | `SenderRejectedException` | sender identity or the IAM scope on it (the documented minimal policy is scoped to the identity ARN). Cannot be told apart from a missing `ses:SendEmail` without free text |
| 400 `MessageRejected`, `BadRequestException`, `LimitExceededException`, 413, all other 4xx and 1xx/3xx | `PermanentMailException` | one rule, as for Graph. `MessageRejected` also covers an unverified recipient in the sandbox and a refused file type: that is per-recipient, so the run continues |

Treat the table as a hypothesis to correct, exactly as spec §6.3 was after the Graph live test. Two rows are known to be ambiguous without reading `message` (unverified sender versus unverified recipient under `MessageRejected`); the live test should record what SES really returns for each and the table is fixed afterwards.

## Sample CLI changes

`account.properties` gains one optional key and four SES keys; Graph files stay valid unchanged.

```properties
transport=ses                         # absent means graph, so every existing file keeps working
account.id=ses-main
from=newsletter@example.com
region=eu-central-1
accessKeyId=AKIAIOSFODNN7EXAMPLE      # AWS's documented example ID; not a secret, may use ${NAME}
secretAccessKeyEnv=MAIL_AWS_SECRET    # names an environment variable, as secretEnv does
# sessionTokenEnv=MAIL_AWS_SESSION_TOKEN   # optional; if the key is present the variable must be set
```

| File | Change |
|------|--------|
| `AccountFile.java` | Add record fields `transport`, `region`, `accessKeyId`, `secretAccessKeyEnv`, `sessionTokenEnv`. `read`: `transport` defaults to `graph`; any other value than `graph` or `ses` is one pre-flight problem listing both. `tenantId` and `clientId` are required only for `graph`; for `ses` require `region`, `accessKeyId`, `secretAccessKeyEnv`. The existing certificate/secret rules run for `graph` only. Keys of the other transport are ignored (the file format already ignores unknown keys). `${NAME}` expansion needs no change: it runs inside `value(...)` for every key. The only constructor call is inside `read`, so no test constructs the record directly |
| `SerialMail.java` | In `mailer(...)`, branch on `account.transport()`. `ses`: read the secret (and token) with `env.apply(...)`, fail with the existing `unsetVariable(key, value, "secret")` message (it already names the key, never the value, and adds the "names an environment variable, it does not hold the secret itself" hint), then `MailAccount.builder(id).transport("ses").option(...)...build()`. Rename the last parameter from `graphBaseUrl` to `baseUrl`: tests pass `wm + "/v1.0"` for graph and `wm` for ses; `authority` is ignored for ses. `realMailer` passes `GRAPH_BASE_URL` for graph and `null` for ses (no `baseUrl` option, so the library default from `region` applies; `Map` options may not hold null, so skip the option rather than set it) |
| `SendCommand`, `Campaign`, `Journal` | none. Pre-flight already runs `mailer.validate` on every row, so the 50-recipient and size rules are reported with the existing grouped output; rate default 20 per minute is under the sandbox cap of 1 per second |
| `example-campaign/account-ses.properties` | **new**, example values only (`example.com`, AWS's documented example key ID, variable names). Keep `account.properties` as it is so `ExampleCampaignTest` is untouched |
| `dev-account-ses.properties` + root `.env.sample` | **new**, same pattern as the two existing dev files: `${MORIMAIL_DEV_SES_REGION}`, `${MORIMAIL_DEV_SES_ACCESS_KEY_ID}`, `secretAccessKeyEnv=MORIMAIL_DEV_SES_SECRET_ACCESS_KEY`, commented `sessionTokenEnv`. The same variables drive `LiveSesTest` |

Secrets stay out of everything the sample prints: the journal, the stop line and the pre-flight lines use library messages (keys only) and the new `SesEndToEndTest` asserts that neither the secret nor the key ID appears in stdout, stderr or the journal.

## Data flow

1. Sample: `AccountFile.read` expands `${NAME}`, checks keys per transport, returns the record. Dry run stops here and never touches credentials.
2. `SerialMail.mailer` reads the named variables and builds the account through the registry.
3. For every row `Mail.using(...).template(...).attach(...).inline(...).build()` (core checks, unchanged), then `mailer.validate` (SES limits) in pre-flight.
4. `Mailer.send` applies `defaultFrom`, calls `validate` again, then `SesTransport.send`: build JSON, sign, POST, map the answer. A 200 carries `MessageId`; it is not read (accepted, not delivered; at-least-once, as for Graph).
5. `SendCommand` handles the exception classes exactly as today: transient retried 3 times, permanent recorded, sender/auth stop the run with exit 3.

## Patterns to Follow

### Pattern 1: static signer with injected time
**What:** `SigV4.sign(..., Instant now)`; transport calls it with `Instant.now()`.
**When:** always; it makes signature tests exact without a clock abstraction.

### Pattern 2: one transport, copy the small lines
**What:** `ses` re-implements `Retry-After` seconds parsing and the https-or-loopback check (about 20 lines) rather than importing from `graph`. Say so in the Javadoc and in `docs/architecture.md`, as is done for `graph`/`entra`.

### Pattern 3: key-only configuration errors
**What:** `IllegalArgumentException("option secretAccessKey must be a non-blank string without whitespace")`. Key named, value never.

## Anti-Patterns to Avoid

| Anti-pattern | Why bad | Instead |
|--------------|---------|---------|
| A `SigV4Signer` interface, a credentials provider chain, a `Clock` field | Rule 0; a second implementation does not exist | static method, explicit options |
| A shared `http` package used by `graph` and `ses` | breaks the "packages do not import each other" rule and couples release risk | duplicate the 20 lines |
| Reading SES's `message` text for better errors | names addresses; failed this way for Graph | status, error type, request id |
| Sending Raw MIME to get attachments | needs a MIME builder in a library whose rule is no extra layers | `Content.Simple` with `Attachments` (documented, supports `INLINE` and `ContentId`) |
| A mutable credential holder or a record for credentials | a record prints the secret; mutability needs locking | final String fields in a final class |
| Core type for "credentials" or AWS limits in `Mail.build()` | spec: no transport assumptions in the core; limits live in `validate` | options + `SesTransport.validate` |

## Guard rails: tests that must change with the code

`ImportRulesTest` (verified by reading it) currently allows a core import of `de.morisoft.morimail.graph.` in `BuiltInTransports.java` only, forbids any core file but that one to mention the graph package, and checks `graph` against `entra` only. Adding `new SesTransportProvider()` makes it fail on `checkImports`, `checkQualifiedNames` and `checkMentions`. Generalise it in the **same commit** as the registry change:

- `BuiltInTransports` may name `graph` and `ses`; every other core file may name neither (and not `entra`).
- `ses` files may not mention `graph` or `entra`; `graph` and `entra` files may not mention `ses`.
- Assert the `ses` file list is non-empty, like the existing lists, so the test cannot pass by finding nothing.
- Per the project rule, make the new rule go red once (temporarily import `graph` in a `ses` file) before trusting it.

`PublicTypesDocumentThreadSafetyTest` scans the source tree, so `SesTransportProvider` needs the thread-safety sentence in its Javadoc; the Javadoc build is strict, so `SesTransport` and `SigV4` (package-private) still get class comments but need no public docs.

## Suggested Build Order

Dependencies: `SigV4` has none; the transport needs it; the registry entry and the guard-rail test must land together; the sample needs the registered `ses`; docs and the live test need real behaviour.

| # | Unit | Contents | Done when |
|---|------|----------|-----------|
| 1 | **Signer** (plan 1 of phase "library") | `SigV4` + unit test against the published AWS example; session-token variant; `curl --aws-sigv4` cross-check noted | test green, no other file touched |
| 2 | **Provider, options, registry, guard rails** | `SesTransportProvider` with option checks and tests (unknown key, wrong type, whitespace, region pattern, `auth != null`, no value in any message); `BuiltInTransports` line; `ImportRulesTest` and `TransportRegistryTest` generalised and seen red once | `find("ses")` works; `mvn verify` green |
| 3 | **Transport** | `SesTransport`: JSON body (text+html, attachments, inline `INLINE`+`ContentId`, display-name encoding), `validate`, POST, error mapping; WireMock tests for request shape (path, `Authorization` scope, signed headers incl. `host:port`, body fields), each error row, `Retry-After`, timeout, no secret in any message or log record | all rows in the mapping table have a WireMock test; `LiveSesTest` written |
| 4 | **Sample** (phase "sample") | `AccountFile`, `SerialMail`, example and dev account files, `.env.sample`; `SesEndToEndTest` modelled on `GraphEndToEndTest` (5 rows, rerun sends nothing, 429 retried, `AccessDeniedException` stops with exit 3, secret absent from all output) | `mvn verify` green offline |
| 5 | **Docs and checkpoint** (phase "docs") | `docs/ses-setup.md`, spec and `docs/architecture.md` rows (deviations and "differences from the AWS documentation"), README snippet; owner runs `LiveSesTest`, the mapping table gets its live-status column, any wrong row is corrected in code | owner accepts |

Steps 1 to 3 are one phase of roughly two or three plans; 4 and 5 are one phase each, or 4 and 5 together if the owner prefers fewer phases. The Graph precedent says to stop after step 3 so the owner can run the live test **before** the docs and the table are frozen; that stop is the cheap, reversible choice and is recommended. It is the owner's call whether to keep it.

## Pitfalls to carry into the roadmap (details belong in PITFALLS.md)

- **Display names.** `FromEmailAddress` and recipients are header strings. A name with a comma, quote or non-ASCII character needs RFC 5322 quoting or RFC 2047 encoding, which the core leaves to the transport. Smallest honest version: bare address when there is no name, quoted-string with `"` and `\` escaped for ASCII names, one `=?UTF-8?B?...?=` word for non-ASCII names, `InvalidMailException` in `validate` when that word would exceed 75 characters. The sample uses bare addresses, so this is library-only work.
- **Subject and body charset.** The AWS `Message` page says the subject is 7-bit ASCII unless RFC 2047 encoded, but `Content` has a `Charset` field. Send `"Charset":"UTF-8"` on subject, HTML and text and confirm an umlaut and an emoji subject in the live test before documenting it as supported (LOW until seen).
- **Sandbox and identities.** In the sandbox only verified recipients work and the rate is 1 per second. This is an account-state failure that surfaces as `MessageRejected`; `docs/ses-setup.md` must lead with it.
- **Clock skew.** A signature older than about 15 minutes is refused with a 403 that maps to `AuthRequiredException`; say so in the docs so nobody rotates a good key.

## Scalability Considerations

| Concern | One consumer, serial | Many threads | Notes |
|---------|----------------------|--------------|-------|
| Shared state | none | transport is immutable; `HttpClient` is thread-safe; each send signs with its own timestamp | no locks needed |
| Memory | attachments are read fully, base64-encoded, then JSON-wrapped: roughly three copies | same per concurrent send | acceptable at SES's size limit; do not add streaming (Rule 0) |
| Rate | sample at 20 per minute stays under the sandbox cap of 1 per second | consumer's concern | no throttle code in the library |

## Sources

- Existing code read today: `MailTransport`, `TransportProvider`, `TokenProvider`, `BuiltInTransports`, `TransportRegistry`, `MailAccount`, `Mailer`, `MailMessage`, `Attachment`, `MailAddress`, `Mail` (content ID checks), `graph/GraphTransport`, `graph/GraphTransportProvider`, `ImportRulesTest`, `TransportRegistryTest`, `AccountFile`, `SerialMail`, `SendCommand`, `GraphEndToEndTest`, `docs/architecture.md`, `docs/spec.md` §2 and §8. HIGH.
- AWS SES API v2 `SendEmail` (request syntax, error list): https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html. HIGH (official).
- AWS SES API v2 `Message` and `Attachment` (fields, `INLINE`, `ContentId` max 78, `FileName` max 255, `ContentType` max 78, subject ASCII note): https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Message.html and https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html. HIGH (official).
- AWS SES quotas (40 MB after base64 for v2, 50 recipients, sandbox 1 per second and 200 per day): https://docs.aws.amazon.com/ses/latest/dg/quotas.html. HIGH (official).
- AWS common error types (403 signature and token errors, 400 `ThrottlingException`): https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html. HIGH (official).
- SigV4 signing steps: https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv4-create-signed-request.html. The fetch returned only a summary from general knowledge, so the exact canonical-request rules are MEDIUM until the published AWS example passes in step 1.
- Not verified here: the `x-amzn-ErrorType` / `x-amzn-RequestId` header names for SES v2 (restJson1 convention, MEDIUM), the real answers for an unverified sender versus recipient (LOW until the live test), the HTTP request-body cap versus the 40 MB message cap (LOW).
