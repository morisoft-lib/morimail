# Phase 10: SES Transport - Research

**Researched:** 2026-11-30
**Domain:** Amazon SES v2 `SendEmail` over REST, hand-written AWS Signature V4 on the JDK, WireMock-proven, Java 17 library
**Confidence:** HIGH for signer, request shape, limits, extension list and repo integration points; MEDIUM for the error table and wire behaviour (only the owner's live run settles those, by design)

<user_constraints>
## User Constraints (from CONTEXT.md)

### Locked Decisions

**Carried forward (settled before this discussion; do not re-ask)**
- The REQUIREMENTS.md defaults 1 to 8 from 2026-11-30 apply. Each can be corrected after the live test:
  - `AccessDeniedException` → `SenderRejectedException`
  - `MessageRejected` → permanent, by error name only, without reading the message text
  - throttling (the daily quota included) → transient, by error name
  - the blocked extensions are one dated constant in `validate`
  - `baseUrl` is a public option: https, or http for loopback only, the same as Graph
  - the `HttpClient` is forced to HTTP/1.1
  - the phase stops after the transport
- Credentials travel in the opaque options map (`region`, `accessKeyId`, `secretAccessKey`, optional `sessionToken`). There is no `TokenProvider` and no new interface, as confirmed by the owner on 2026-11-30.
- Recipients are sent as bare addresses. Display names on recipients are deferred (SESF-02).
- Live-only questions get no speculative fallback in code: the error rows, the non-ASCII display name, the wire form of the content ID and inline rendering.

**LiveSesTest scope**
- **D-01:** `LiveSesTest` has tag `live` and runs with `-Plive`. Its environment variables follow LiveGraphTest's `MORIMAIL_DEV_*` naming, with an `SES_` infix (for example `MORIMAIL_DEV_SES_REGION`, `MORIMAIL_DEV_SES_ACCESS_KEY_ID`, `MORIMAIL_DEV_SES_SECRET_ACCESS_KEY`, `MORIMAIL_DEV_SES_SESSION_TOKEN`, `MORIMAIL_DEV_SES_FROM`, `MORIMAIL_DEV_SES_TO`). The exact names are the planner's choice and are documented in the test's Javadoc.
- **D-02:** It always runs the four send cases: a plain send; an umlaut subject and display name; a PDF attachment; an inline image.
- **D-03:** It always runs one negative case: a wrong secret key. The test changes the secret itself, so no extra setup is needed. The case asserts `AuthRequiredException` and records the status, error type and request id.
- **D-04:** Two negative cases are optional and run only when their environment variable is set. `MORIMAIL_DEV_SES_UNVERIFIED_FROM` sends from an unverified sender and records the category, status and error type. `MORIMAIL_DEV_SES_SIZE_PROBE` sends a mail just below the 40,000,000-byte estimate. This is the same pattern as LiveGraphTest's optional `OUT_OF_SCOPE_FROM` and `BIG_ATTACHMENT`.
- **D-05:** The test prints nothing secret, so its output can go straight into the owner's sanitised report. It prints no key, signature, account ID or ARN. Addresses appear only where the owner supplied them.

**Error types not named in SES-07**
- **D-06:** These rows are mapped by meaning, as hypotheses the live test will correct:
  - `TooManyRequestsException` and `LimitExceededException` are throttling names, so transient, with `retryAfter` when SES sends `Retry-After`.
  - `MailFromDomainNotVerifiedException` is sender-rejected, because every mail from that sender would fail.
  - `NotFoundException`, `BadRequestException` and any other 4xx are permanent.
- **D-07:** Each of these rows gets its own WireMock stub, like the rows SES-07 names.

**Blocked-extension list**
- **D-08:** The executor fetches the list of unsupported attachment extensions from the live AWS page (`https://docs.aws.amazon.com/ses/latest/dg/attachments.html`). It is stored as one constant, copied verbatim, dated and with a source comment. The check is case-insensitive on the last extension.
- **D-09:** If the page cannot be fetched or the list looks incomplete, the executor **stops and asks the owner** to paste the list. It does not ship a partial list and does not drop the check silently.

### Claude's Discretion (mechanics; recorded as correctable)
- **Signer:** a package-private static class (for example `SigV4`) in `de.morisoft.morimail.ses`, taking an injected `Instant` like the Graph JWT code. A separate class is justified because the known-answer vectors test it on its own. No interface.
- **Size estimate:** built like Graph's `validate`. Every attachment and inline image counts as base64, the text and HTML bodies count in full, and a fixed allowance covers headers and JSON. The total is checked against 40,000,000 bytes. The message names the limit and the file, never an address.
- **Region check:** a plain pattern for standard region names (for example `eu-central-1`). FIPS and dual-stack hosts are reachable through `baseUrl`, not through the region.
- **Timeouts and redirects:** the same as Graph (10 s to connect, 30 s per request, `Redirect.NEVER`), plus `HTTP_1_1`.
- **Order (from research):** the signer first, as the tracer. Then the built-in list line together with the import-rule test, which must be seen red once before it is trusted. Then the body, `validate` and the error table. `LiveSesTest` and the gate come last.

### Deferred Ideas (OUT OF SCOPE)
- SESF-01 `configurationSet` option, SESF-02 recipient display names, SESF-03 AWS credential chain (already tracked in REQUIREMENTS.md Future Requirements).
- Live-test corrections to the error table, the limits, the content-ID form and the display-name encoding go to Phase 11 (or an inserted 10.1).
</user_constraints>

<phase_requirements>
## Phase Requirements

| ID | Description | Research Support |
|----|-------------|------------------|
| SIGV-01 | SigV4, signing name `ses`, JDK crypto, reproduces AWS test-suite signatures offline | Three suite vectors re-fetched and independently recomputed (see "SigV4 known-answer vectors"); two SES-shaped vectors cross-checked with `curl --aws-sigv4`; algorithm from the IAM "create signed request" page |
| SIGV-02 | Session token sent and signed as `x-amz-security-token`; blank adds no header | Vector 3 (`post-sts-header-before`) proves the signed form; provider treats a blank `sessionToken` as absent |
| SIGV-03 | Signed `host` equals the host and port the JDK sends | Verified on JDK 21.0.13: a non-default port is sent in `Host`, an explicit default port is dropped. Normalise the URI (strip default port) before signing |
| SES-01 | Account `ses` with 3 options plus optional `sessionToken`, no `TokenProvider`; resolves from built-in list | `BuiltInTransports.providers()` one-line change; `TransportProvider.create` accepts null auth (spec line 66); `TransportRegistryTest` needs 3 edits |
| SES-02 | Bad options fail at account build naming the key, never the value | Mirror `GraphTransportProvider.create` switch; option rules in "Option rules" below |
| SES-03 | One `SendEmail` call, From with display name (RFC 2047 for non-ASCII), To/Cc/Bcc, Reply-To, UTF-8 subject | Request JSON from the live `SendEmail` and `Content` pages; display-name formatter spec below |
| SES-04 | HTML and text both sent as alternatives | `Body.Html` and `Body.Text` are both optional siblings (Body page) |
| SES-05 | BASE64 ATTACHMENT parts; INLINE parts with bare content ID | Attachment page and the attachments guide example (`"ContentId": "logo123"` with `cid:logo123`) |
| SES-06 | `validate` limits | Quotas page values re-read; blocked-extension list extracted from the raw HTML (90 entries) |
| SES-07 | Error table by type then status | Error names and statuses from SendEmail and CommonErrors pages; restJson1 header and sanitising rules from smithy.io |
| SES-08 | Messages carry only status, cleaned type, request id | Allow-list regex instead of copying Graph's `clean()` (stronger, shorter) |
| SES-09 | Thread-safety Javadoc; core/graph/entra unchanged apart from list line and import test; `mvn verify` green offline | Baseline: 374 tests green offline in 17 s on this box; test edits enumerated below |
</phase_requirements>

## Summary

The phase adds one package, `de.morisoft.morimail.ses`, with three files: `SigV4` (static signer, package-private), `SesTransport` (package-private final, mirrors `GraphTransport`), and `SesTransportProvider` (public final, mirrors `GraphTransportProvider`). The core changes are exactly one line in `BuiltInTransports` and edits to two existing tests (`ImportRulesTest`, `TransportRegistryTest`). No dependency, plugin or version changes. Everything the research phase concluded about the request shape, endpoint, signing name and limits was re-read this session from the live AWS pages and still holds. Four things were found that the earlier research did not have, and the plan should use them:

1. The blocked-extension list is on `https://docs.aws.amazon.com/ses/latest/dg/attachments.html#mime-types` (the old `mime-types.html` URL linked from the Attachment API page is now only a redirect stub to `Welcome.html`). The page HTML was fetched raw and the list extracted programmatically: **90 extensions, all distinct**, in a 4-column table. A ready-to-paste constant is below. D-09 (stop and ask) therefore should not trigger, but the executor still re-fetches and compares the count.
2. **JDK trap verified:** with `http://127.0.0.1:80/x` the JDK `HttpClient` sends `Host: 127.0.0.1` (default port dropped) although `URI.getPort()` returns 80. A signer that appends `":" + port` whenever `getPort() != -1` signs the wrong host for any explicit default port. Normalise once, sign and send the same URI.
3. The SES documentation contradicts itself on subjects: the `Message` page says the subject "can only contain 7-bit ASCII characters ... use encoded-word syntax, as described in RFC 2047", while the `Content` page says to set `Charset` for non-ASCII text. SES-03 and D-02 already choose `Charset: UTF-8`; the umlaut-subject case in `LiveSesTest` is what settles it. Record the contradiction in `docs/architecture.md`.
4. Two SES-shaped signature vectors (with and without session token) were computed in Python and independently reproduced by `curl --aws-sigv4`. They close the gap that the three generic suite vectors use service `service` and a form body, not `ses` and JSON.

**Primary recommendation:** Build `SigV4.sign(...)` first as a pure static function and prove it against the three suite vectors plus the two SES-shaped vectors in this document; then wire `ses` into the built-in list together with the generalised import-rule test (seen red once); then write the body, `validate` and the error table with one WireMock stub per row; finish with `LiveSesTest` and the gate. Whitelist error type and request id with a regex rather than copying Graph's `clean()`.

## Architectural Responsibility Map

This is a client library, not a tiered web app; the tiers are the components of the library and the one external service.

| Capability | Primary Tier | Secondary Tier | Rationale |
|------------|-------------|----------------|-----------|
| Option parsing, credential/region checks, rejecting non-null auth | `ses` provider (`SesTransportProvider`) | core `MailAccount.Builder` (calls `create`) | Same split as `graph`; options are opaque to the core |
| Signing (canonical request, key chain, headers) | `ses` signer (`SigV4`) | — | Pure function with injected `Instant`; testable alone with known-answer vectors |
| Request body JSON, display-name encoding | `ses` transport (`SesTransport`) | — | SES-specific wire shape; the core has no knowledge of it |
| Size/recipient/filename/extension limits | `ses` transport `validate` | core `Mailer.prepare` (calls it before every send) | CLAUDE.md: "Limits are checked in the transport's `validate`" |
| Error mapping and message hygiene | `ses` transport | core exception types | Core owns the exception classes; transport owns the mapping |
| Built-in registration | core `BuiltInTransports` | `ImportRulesTest` (guards the boundary) | The one place in the core allowed to name a transport package |
| Accepting the mail, quotas, sandbox, identity checks | Amazon SES (external) | — | Server-side; not duplicated locally (REQUIREMENTS Out of Scope) |

## Standard Stack

### Core
| Library | Version | Purpose | Why Standard |
|---------|---------|---------|--------------|
| JDK `java.net.http.HttpClient` | Java 17 API (`--release 17`) | The POST | Already used by `GraphTransport`; Rule 0 forbids a vendor SDK for a REST call |
| JDK `javax.crypto.Mac` (`HmacSHA256`), `MessageDigest` (`SHA-256`), `HexFormat` | Java 17 | Signing key chain, payload hash, lowercase hex | Mandatory in every Java SE implementation; signer is about 60 lines |
| `jackson-databind` | 2.23.0 (managed by `jackson-bom` in the parent pom; unchanged) | Build the JSON once to `byte[]`, read error bodies | Already the only runtime dependency |

### Supporting (test scope, all already present)
| Library | Version | Purpose | When to Use |
|---------|---------|---------|-------------|
| JUnit Jupiter | 6.1.3 (via BOM) | Tests, `@Tag("live")` | All tests |
| AssertJ | 3.27.7 | Assertions | All tests |
| WireMock `org.wiremock:wiremock` | 3.13.2 | Fake SES endpoint on a random port | Request, error-row and host-header tests |

Versions are taken from `.claude/CLAUDE.md` (project Technology Stack section, snapshot dated 2026-11-21) and the parent pom property `<jackson.version>2.23.0</jackson.version>` (read at `pom.xml:53`); nothing is added or bumped, so no registry check is needed. [VERIFIED: /home/coder/morimail/pom.xml:53]

### Alternatives Considered
| Instead of | Could Use | Tradeoff |
|------------|-----------|----------|
| Hand-written SigV4 | AWS SDK v2 `sesv2` | Violates "Jackson only"; CONTEXT locks no SDK |
| `Content.Simple` with `Attachments` | `Content.Raw` MIME | Raw needs a MIME builder (more code); out of scope per REQUIREMENTS |
| Copying Graph's 30-line `clean()` | One allow-list regex for type and request id | SES error type and request id are identifiers, not free text; the regex is shorter and stricter (recommended) |

**Installation:** none. No `pom.xml` dependency or plugin change. **Package Legitimacy Audit:** not applicable; this phase installs no external package (package legitimacy gate not run). Packages removed: none. Packages flagged: none.

## Architecture Patterns

### System Architecture Diagram

```
Mail.using("acct")...build()  ->  Mailer.send(mail)
                                     |
                                     v
                      Mailer.prepare: lookup account, default from,
                      transport.validate(message)  ---- InvalidMailException (before any request)
                                     |
                                     v
                      SesTransport.send(message)
                        1. body bytes = Jackson(ObjectNode)  (built ONCE)        [Content.Simple, Destination, From, ReplyTo]
                        2. uri = baseUrl + /v2/email/outbound-emails  (default port stripped)
                        3. host = uri.getHost() [+ ":" + port if non-default]
                        4. headers = SigV4.sign(POST, path, host, "application/json", body,
                                                keyId, secret, token?, region, "ses", Instant.now())
                        5. HttpClient (HTTP/1.1, 10 s connect, 30 s request, Redirect.NEVER)
                           POST BodyPublishers.ofByteArray(body) + Content-Type + x-amz-date
                           + Authorization [+ x-amz-security-token]
                                     |
                         +-----------+-------------+------------------+
                         v                         v                  v
                    2xx: return            IOException / timeout    non-2xx: failure(response)
                    (MessageId unused)     -> TransientMailException     type = x-amzn-ErrorType | __type | code
                                                                          (sanitise ':' and '#', allow-list)
                                                                      table by type, then status class
                                                                      -> Transient(+Retry-After) | AuthRequired
                                                                         | SenderRejected | Permanent
                                                                      message = "SES SendEmail failed: HTTP s, code t, request-id r"
```

### Recommended Project Structure
```
morimail/src/main/java/de/morisoft/morimail/
├── BuiltInTransports.java            # +1 line: new SesTransportProvider()
├── ses/
│   ├── SesTransportProvider.java     # public final; options; thread-safety Javadoc
│   ├── SesTransport.java             # package-private final; validate, body, send, failure
│   └── SigV4.java                    # package-private final; one static method (+ helpers)
morimail/src/test/java/de/morisoft/morimail/
├── ImportRulesTest.java              # generalised (see Pattern 3)
├── TransportRegistryTest.java        # 3 edits (lines 215, 221, 237)
├── LiveSesTest.java                  # @Tag("live"), next to LiveGraphTest
└── ses/
    ├── SigV4Test.java                # 3 suite vectors + 2 SES-shaped vectors + token/blank rules
    ├── SesOptionsTest.java           # provider option rules, no value in any message
    ├── SesRequestTest.java           # WireMock: body shape, headers, Host == signed host, binary bytes intact
    ├── SesValidateTest.java          # every limit, no address in any message
    └── SesErrorMappingTest.java      # one stub per table row, sanitising, Retry-After
```
`PublicTypesDocumentThreadSafetyTest` scans `src/main/java` recursively, so every `public` type in `ses` needs a Javadoc containing "thread" or "immutable". Only `SesTransportProvider` is public (package-private types are not matched by its regex, which requires `public`). [VERIFIED: morimail/src/test/java/de/morisoft/morimail/PublicTypesDocumentThreadSafetyTest.java:25-28, regex `^[ \t]*public\s+(?:...)*(?:class|interface|record|enum)\s+(\w+)`]

### Pattern 1: Signer as one static function with injected time
**What:** `static Map<String,String> sign(String method, String path, String host, String contentType, byte[] body, String accessKeyId, String secretKey, String sessionToken, String region, String service, Instant now)` returning the headers to add (`x-amz-date`, `authorization`, and `x-amz-security-token` only when the token is non-null and non-blank). Signed headers are always the alphabetical subset of `content-type` (only when `contentType != null`), `host`, `x-amz-date`, `x-amz-security-token` (only with a token). No query string support (the SES path has none), no path normalisation.
**When to use:** always; the three suite vectors call it with service `service`, method `GET`/`POST`, path `/`, content type `null` or the form type; production passes `ses`, `POST`, `/v2/email/outbound-emails`, `application/json`.
**Example:**
```java
// Source: algorithm per https://docs.aws.amazon.com/IAM/latest/UserGuide/create-signed-request.html
// (canonical request = METHOD\nURI\nQUERY\nCANONICAL_HEADERS\n\nSIGNED_HEADERS\nHEX(SHA256(body)));
// vectors verified against the AWS test suite and curl --aws-sigv4 on 2026-11-30.
static Map<String, String> sign(String method, String path, String host, String contentType, byte[] body,
        String accessKeyId, String secretKey, String sessionToken, String region, String service, Instant now) {
    String amzDate = AMZ_DATE.format(now);             // DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    String day = amzDate.substring(0, 8);
    boolean token = sessionToken != null && !sessionToken.isBlank();
    StringBuilder headers = new StringBuilder();       // canonical headers, already sorted: content-type, host, x-amz-date, x-amz-security-token
    StringBuilder names = new StringBuilder();
    if (contentType != null) { headers.append("content-type:").append(contentType.strip()).append('\n'); names.append("content-type;"); }
    headers.append("host:").append(host).append('\n').append("x-amz-date:").append(amzDate).append('\n');
    names.append("host;x-amz-date");
    if (token) { headers.append("x-amz-security-token:").append(sessionToken.strip()).append('\n'); names.append(";x-amz-security-token"); }
    String canonical = method + "\n" + path + "\n\n" + headers + "\n" + names + "\n" + hex(sha256(body));
    String scope = day + "/" + region + "/" + service + "/aws4_request";
    String toSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n" + hex(sha256(canonical.getBytes(UTF_8)));
    byte[] k = hmac(("AWS4" + secretKey).getBytes(UTF_8), day);
    k = hmac(k, region); k = hmac(k, service); k = hmac(k, "aws4_request");
    String signature = hex(hmac(k, toSign));
    // return x-amz-date, authorization = "AWS4-HMAC-SHA256 Credential=" + keyId + "/" + scope
    //   + ", SignedHeaders=" + names + ", Signature=" + signature, and x-amz-security-token when token
}
```

### Pattern 2: Provider mirrors `GraphTransportProvider`
`create` iterates `options.entrySet()` with a `switch` on the key and throws `IllegalArgumentException` naming the key (never the value) for an unknown key, wrong type, or missing required key; the "known options" list in the unknown-key message. `auth != null` is rejected. `baseUrl` check is copied from `GraphTransportProvider.checkedBaseUrl` / `secureOrLoopback` (the two packages must not import each other, so the lines are written twice, as `docs/architecture.md` already records for `Retry-After` and `clean`). [VERIFIED: GraphTransportProvider.java — `case "baseUrl" -> baseUrl = checkedBaseUrl(option.getValue());` and the default branch `"unknown option '" + option.getKey() + "' for the graph transport; known options: baseUrl, saveToSentItems"`]

#### Option rules (recommended, all in `SesTransportProvider`)
| Option | Rule | Message form (key only) |
|--------|------|--------------------------|
| `region` | required `String`, matches `[a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}` (covers `eu-central-1`, `us-gov-west-1`, `ap-southeast-7`) | `option region must be a region name such as eu-central-1` |
| `accessKeyId` | required `String`, non-blank, printable ASCII without space (it goes into the `Authorization` header; a control character would make the JDK throw with the value quoted, see `GraphTransport.requireToken` comment) | `option accessKeyId must be a non-blank printable ASCII text` |
| `secretAccessKey` | required `String`, non-blank (used only as the HMAC key; no header) | `option secretAccessKey must be a non-blank text` |
| `sessionToken` | optional `String`; blank means absent; if non-blank, printable ASCII without space (it is a header value) | `option sessionToken must be printable ASCII` |
| `baseUrl` | optional; absolute https URL, or http for `localhost`, `127.0.0.1`, `[::1]`; default `https://email.{region}.amazonaws.com` | `option baseUrl must be an absolute https URL (http only for localhost)` |
| `auth` (the `TokenProvider`) | must be `null` | `the ses transport takes no TokenProvider (auth)` |
| anything else | rejected | `unknown option 'x' for the ses transport; known options: region, accessKeyId, secretAccessKey, sessionToken, baseUrl` (an unknown key name may be echoed: Graph does; it is a key, not a value) |

The default endpoint host is `email.{region}.amazonaws.com`. [VERIFIED: https://docs.aws.amazon.com/general/latest/gr/ses.html, fetched 2026-11-30: hosts such as `email.us-east-1.amazonaws.com`, `email.eu-central-1.amazonaws.com`; 34 regions extracted, none of the form `email.<region>.amazonaws.com.cn`] FIPS and dual-stack hosts (`email-fips.us-east-1.api.aws`, `email.af-south-1.api.aws`) are reached through `baseUrl`; the credential-scope region still comes from the `region` option.

### Pattern 3: Generalise `ImportRulesTest` and `TransportRegistryTest` in the same commit as the list line
`ImportRulesTest` today hard-codes `GRAPH_PACKAGE`, `ENTRA_PACKAGE` and `BUILT_IN`:
```
31:    private static final String CORE = "src/main/java/de/morisoft/morimail";
32:    private static final String GRAPH_PACKAGE = "de.morisoft.morimail.graph";
33:    private static final String ENTRA_PACKAGE = "de.morisoft.morimail.entra";
34:    private static final String BUILT_IN = "BuiltInTransports.java";
```
[VERIFIED: morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java:31-34]. Today `BuiltInTransports` may import and name `graph` only (`allowed = name.startsWith("java.") || (builtIn && name.startsWith(GRAPH_PACKAGE + "."))`), every core file is forbidden to mention `entra`, and graph/entra files may not mention each other. Required generalisation (prescriptive, minimal):
- Add `SES_PACKAGE = "de.morisoft.morimail.ses"`. In `checkImports` and `checkQualifiedNames` allow `builtIn && (startsWith(GRAPH_PACKAGE + ".") || startsWith(SES_PACKAGE + "."))`.
- `checkMentions(file, code, SES_PACKAGE, !builtIn, violations)` for core files.
- Replace the two hand-written loops by a loop over the three transport packages (`graph`, `entra`, `ses`): files of package P must not mention any other transport package. Keep the `isNotEmpty()` assertion for each package's file list (lines 65-66 do it for graph and entra) so the rule cannot pass vacuously once `ses` exists.
- **Seen red once (required by the roadmap):** add a throw-away line to a `ses` file, for example `import de.morisoft.morimail.graph.GraphTransportProvider;` (and separately a core non-builtIn file mentioning `de.morisoft.morimail.ses`), run `./mvnw -o -B -ntp -pl morimail test -Dtest=ImportRulesTest`, confirm the failure text names the file, then remove the line and re-run green. Record both outputs in the summary.

`TransportRegistryTest` edits: line 215 `hasSize(1)` becomes `hasSize(2)`; line 221 `.doesNotContain("graph")` becomes `.doesNotContain("graph", "ses")`; line 237 `Available: graph, recording` becomes `Available: graph, recording, ses` (the registry sorts ids). Add a `builtInSesResolvesWithoutAServiceLoaderEntry` test and an external-`ses`-is-rejected-as-duplicate test mirroring `externalGraphIsRejectedAsDuplicateOfTheBuiltIn`. [VERIFIED: TransportRegistryTest.java:215, :221, :237 — `assertThat(BuiltInTransports.providers()).hasSize(1);`, `.doesNotContain("graph");`, `.hasMessageEndingWith("Available: graph, recording");`] A grep of the repository found no other test that names the built-in list (the only other hits are archived planning files). [VERIFIED: grep over `*.java` and `*.md` outside `.planning/research`]

### Pattern 4: JSON body (Jackson `ObjectNode`, built once, hashed and sent as the same `byte[]`)
Shape confirmed against the live SendEmail, Attachment, Content, Destination and Body pages and the attachments guide:
```json
{
  "FromEmailAddress": "Sender Name <sender@example.com>",
  "Destination": { "ToAddresses": ["a@example.org"], "CcAddresses": ["b@example.org"], "BccAddresses": ["c@example.org"] },
  "ReplyToAddresses": ["reply@example.com"],
  "Content": { "Simple": {
    "Subject": { "Data": "Grüße", "Charset": "UTF-8" },
    "Body": { "Html": { "Data": "<p>..</p>", "Charset": "UTF-8" }, "Text": { "Data": "...", "Charset": "UTF-8" } },
    "Attachments": [
      { "FileName": "info.pdf", "ContentType": "application/pdf", "ContentDisposition": "ATTACHMENT",
        "ContentTransferEncoding": "BASE64", "RawContent": "<base64>" },
      { "FileName": "logo.png", "ContentType": "image/png", "ContentDisposition": "INLINE",
        "ContentId": "logo", "ContentTransferEncoding": "BASE64", "RawContent": "<base64>" }
    ] } }
}
```
Rules:
- Omit `Cc`/`Bcc`/`ReplyToAddresses`/`Html`/`Text`/`Attachments` when empty or blank (same skip-blank rule as `GraphTransport.usesHtml`). `Destination` keys are only written for non-empty lists.
- `Attachments` array only when there is at least one; `ContentId` only when `attachment.contentId() != null` (that also selects `INLINE`; all others `ATTACHMENT`). Always `ContentTransferEncoding: BASE64` (the attachments guide says the default is `SEVEN_BIT`, which risks corrupting binaries; sending BASE64 explicitly is the guide's own example) and always an explicit `ContentType` (the core always resolves one).
- Attachment bytes: `node.put("RawContent", byte[])` produces a `BinaryNode`; verified on Jackson 2.23.0 that this serialises as plain base64 with no line breaks, byte-identical to `Base64.getEncoder()`, and avoids a 40 MB intermediate `String`. Non-BMP characters are written as surrogate-escape pairs (`😀`), `ä` stays raw UTF-8 (verified in this session by running Jackson 2.23.0).
- `FromEmailAddress` and every recipient are plain `String`s; Reply-To is sent as a bare address too (SESF-02 defers display names for recipients; `MailMessage.replyTo()` display name is dropped, say so in Javadoc).
- Hash and send the same `byte[]` (`BodyPublishers.ofByteArray(body)`); never serialise twice.

#### Display-name formatter for `FromEmailAddress` (one small private static method)
| Name | Output |
|------|--------|
| `null` or empty | bare `address` |
| ASCII, all characters letters/digits/space or `!#$%&'*+-/=?^_`{|}~` | `Name <address>` |
| ASCII with any other special character (comma, quote, parentheses, `<>@:;.[]\`) | `"Name with \"quotes\" and \\ escaped" <address>` |
| contains a non-ASCII character | one or more encoded-words `=?UTF-8?B?<base64 of at most 45 UTF-8 bytes>?=`, joined by a single space, then ` <address>` (owner decision 2026-11-30) |
Core already rejects line breaks in display names (`MailAddress.invalidReason`). An encoded-word is limited to 75 characters by RFC 2047, i.e. 45 UTF-8 bytes per word (60 base64 characters, a word of 72). Owner decision 2026-11-30: a longer name is split at code point boundaries (no UTF-8 sequence or surrogate pair cut) into several words joined by a single space, which clients drop between adjacent encoded-words when displaying (RFC 2047 section 6.2); about ten lines, no general folding code (see Open Question 2). [CITED: https://docs.aws.amazon.com/ses/latest/dg/send-email-raw.html shows both Q and B encodings with `=?utf-8?...?=`]

### Pattern 5: Host and URI normalisation (SIGV-03)
Build the request `URI` from `baseUrl` once. If `uri.getPort()` equals the scheme default (443 for https, 80 for http) rebuild it with port `-1`. Then `host = uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort())` is exactly what the JDK sends. Test (SIGV-03): stub on WireMock (random port), send, read the logged request's `Host` and `X-Amz-Date` headers, rebuild the expected `Authorization` with `SigV4.sign(...)` using that exact `Host` value, `Instant` parsed from `X-Amz-Date`, and the logged body bytes, and assert equality. No clock interface is needed.

### Anti-Patterns to Avoid
- **Mapping by status class alone:** SES returns `ThrottlingException` as HTTP 400 (CommonErrors page), and 403 covers credential errors; a Graph-style status table would call throttling permanent.
- **Reading the JSON `message` field:** SES texts name addresses, ARNs and account ids (research PITFALLS); never read it, not even to classify (CONTEXT: `MessageRejected` by name only).
- **Re-serialising the body between hash and send, caching a signature, or setting a `Host` header** (the JDK throws on a restricted header; do not use `-Djdk.httpclient.allowRestrictedHeaders`).
- **A record or `toString` for the transport:** a record would print the secret; use a final class with no `toString`.
- **Logging:** the SES transport writes no log record at all (no both-bodies notice is needed because both are sent).
- **Sharing code with `graph` or `entra`:** forbidden by `ImportRulesTest`; the small lines are written twice (`retryAfter`, the loopback check).

## Don't Hand-Roll

| Problem | Don't Build | Use Instead | Why |
|---------|-------------|-------------|-----|
| HMAC-SHA256, SHA-256, hex | Own digest code | `javax.crypto.Mac("HmacSHA256")`, `MessageDigest("SHA-256")`, `HexFormat.of()` | Mandatory JDK algorithms |
| Base64 of attachments | Own encoder, or `Base64.getMimeEncoder()` (inserts line breaks) | `ObjectNode.put(name, byte[])` (Jackson) | Verified: plain base64, no breaks, streams without a second copy |
| JSON string escaping | String concatenation | Jackson `ObjectNode` | Subject, names, HTML can contain any character |
| MIME assembly | `multipart/alternative` and `multipart/related` builder | `Content.Simple` with `Body.Html` + `Body.Text` + `Attachments` | SES builds the MIME message |
| Date formatting | Manual padding | `DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")` with `ZoneOffset.UTC` | Locale-safe digits |
| Test oracle for the signer | Self-consistency tests | AWS suite vectors below, plus `curl --aws-sigv4` for new SES-shaped values | A signer tested only against itself proves nothing |

**Key insight:** the only genuinely hand-written logic is the 60-line signer, the display-name formatter, the error table and `validate`. Everything else is a JDK or Jackson call.

## Runtime State Inventory

Not applicable. This is a greenfield addition (new package, new built-in id); nothing is renamed or migrated. Verified: no stored data, service config, OS registration, secret or build artifact carries a name that changes. None found in any of the five categories.

## SigV4 known-answer vectors (embed as test constants)

Source: the AWS Signature V4 test suite. Files re-fetched on 2026-11-30 from the botocore copy (`https://raw.githubusercontent.com/boto/botocore/develop/tests/unit/auth/aws4_testsuite/`, directories `get-vanilla`, `post-x-www-form-urlencoded`, `post-sts-token/post-sts-header-before`; Apache-2.0 licence, same files as the Bazel mirror used by the earlier research). The `.sts` and `.authz` values were then **independently recomputed in Python from the algorithm on the IAM page and matched exactly** [VERIFIED: tool run this session]. The AWS docs page for the suite itself (`docs.aws.amazon.com/general/latest/gr/signature-v4-test-suite.html`) returned no content in the previous research, so name the botocore copy and the AWS suite in the test comment.

Common inputs for the three suite vectors: access key `AKIDEXAMPLE`; secret `wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY` (note the `+`); region `us-east-1`; service `service`; time `2015-08-30T12:36:00Z` (`20150830T123600Z`); host `example.amazonaws.com`; path `/`; empty query.

| Case | Method / content type / body | Session token | Canonical request hash (`.sts` line 4) | Expected `Authorization` |
|------|------------------------------|---------------|-----------------------------------------|--------------------------|
| `get-vanilla` | `GET`, none, empty body | none | `bb579772317eb040ac9ed261061d46c1f17a8133879d6129b6e1c25292927e63` | `AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20150830/us-east-1/service/aws4_request, SignedHeaders=host;x-amz-date, Signature=5fa00fa31553b73ebf1942676e86291e8372ff2a2260956d9b8aae1d763fbf31` |
| `post-x-www-form-urlencoded` | `POST`, `application/x-www-form-urlencoded`, body `Param1=value1` (payload hash `9095672bbd1f56dfc5b65f3e153adc8731a4a654192329106275f4c7b24d0b6e` is the `.creq` last line) | none | `42a5e5bb34198acb3e84da4f085bb7927f2bc277ca766e6d19c73c2154021281` | `... SignedHeaders=content-type;host;x-amz-date, Signature=ff11897932ad3f4e8b18135d722051e5ac45fc38421b1da7b9d196a0fe09473a` |
| `post-sts-header-before` | `POST`, none, empty body | `AQoDYXdzEPT//////////wEXAMPLEtc764bNrC9SAPBSM22wDOk4x4HIZ8j4FZTwdQWLWsKWHGBuFqwAeMicRXmxfpSPfIeoIYRqTflfKD8YUuwthAx7mSEI/qkPpKPi/kMcGdQrmGdeehM4IC1NtBmUpp2wUE8phUZampKsburEDy0KPkyQDYwT7WZ0wq5VSXDvp75YU9HFvlRd8Tx6q6fE8YQcHNVXAkiY9q6d+xo0rKwT38xVqr7ZD0u0iPPkUL64lIZbqBAz+scqKmlzm8FDrypNC9Yjc8fPOLn9FX9KSYvKTr4rvx3iSIlTJabIQwj2ICCR/oLxBA==` | `c237e1b440d4c63c32ca95b5b99481081cb7b13c7e40434868e71567c1a882f6` | `... SignedHeaders=host;x-amz-date;x-amz-security-token, Signature=85d96828115b5dc0cfc3bd16ad9e210dd772bbebba041836c64533a82be05ead` |

The full `Authorization` value starts `AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20150830/us-east-1/service/aws4_request, ` for all three. The first-line `Credential` value and comma-plus-space separators matter: the suite's `.authz` uses exactly that format.

**Two SES-shaped vectors (not in the AWS suite; computed in Python and reproduced by `curl 8.18.0 --aws-sigv4 "aws:amz:eu-central-1:ses"` against a local socket on 2026-11-30; curl's Authorization matched the Python value to the last digit for both)** [VERIFIED: tool run this session]. They prove signing name `ses`, a non-us-east-1 region, `content-type;host;x-amz-date` with a JSON body, and the token variant in the SES shape. Inputs: access key `AKIDEXAMPLE`; secret `wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY` (AWS's documented example secret, with `/`); region `eu-central-1`; service `ses`; time `2026-01-01T00:00:00Z`; method `POST`; path `/v2/email/outbound-emails`; host `email.eu-central-1.amazonaws.com`; content type `application/json`; body (exactly these 48 bytes, SHA-256 `2e94a445aad7872483ca5952486624e832b727b5c09e43ebb577a1e425747ea6`): `{"Content":{"Simple":{"Subject":{"Data":"Hi"}}}}`.

| Vector | Canonical request hash | Expected signature |
|--------|------------------------|--------------------|
| SES, no token (`SignedHeaders=content-type;host;x-amz-date`) | `e6f6343edb1843470fe3d2148213dfa5d02fe11e099faaf70e2e71a84ebb4d0d` | `975374eabe2130893463a439adee6dd8eae567c5bdbfd1fb809782dbcbbc8488` |
| SES, token `IQoJb3JpZ2luX2VjEXAMPLEtoken+/=` (`SignedHeaders=content-type;host;x-amz-date;x-amz-security-token`) | (not recorded; derived the same way) | `82f0e719c6e3974247f86b8e35b04a86113574a59c9bc667977dfd3c2606257b` |

Cross-check recipe for the plan (optional, not part of the build): `curl -X POST --aws-sigv4 "aws:amz:eu-central-1:ses" --user "AKIDEXAMPLE:<secret>" -H "Content-Type: application/json" -H "X-Amz-Date: 20260101T000000Z" -H "Host: email.eu-central-1.amazonaws.com" --data-binary @body.json http://127.0.0.1:<port>/v2/email/outbound-emails` against a one-shot local listener that prints the request.

## Limits and constants (all re-read from live AWS pages on 2026-11-30)

| Item | Value | Source |
|------|-------|--------|
| Max message size, v2 API | `40 MB per message (after base64 encoding).` Unit (decimal vs binary) is not stated; CONTEXT fixes the safe reading 40,000,000 | https://docs.aws.amazon.com/ses/latest/dg/quotas.html (message quotas table) |
| Max recipients | `50 recipients per message.` `A recipient is any "To", "CC", or "BCC" address.` | same page, "Sender and recipient quotas" |
| MIME parts | 500 (not checked, Rule 0) | same page |
| `FileName` | required, max length 255 | https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html |
| `ContentId` | min 1, max 78 | same page |
| `ContentType` | min 1, max 78; optional (the attachments guide says SES derives a type from the `FileName` extension if absent; send it explicitly anyway) | same page; https://docs.aws.amazon.com/ses/latest/dg/attachments.html |
| `ContentTransferEncoding` | `BASE64 \| QUOTED_PRINTABLE \| SEVEN_BIT`; default `SEVEN_BIT` per the guide | Attachment page; attachments guide |
| `ContentDisposition` | `ATTACHMENT \| INLINE`; default `ATTACHMENT` per the guide | same |
| Local part of recipient | 7-bit ASCII only (no SMTPUTF8); non-ASCII domain must be Punycode | https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Destination.html |
| Sandbox | 200 mails per 24 h, 1 per second, verified recipients only | quotas page |
| Messages over 10 MB | subject to bandwidth throttling | quotas page |

### Blocked-extension constant (D-08/D-09)
Source: `https://docs.aws.amazon.com/ses/latest/dg/attachments.html`, section "SES unsupported attachment types" (anchor `#mime-types`), page text "Amazon SES accepts all file attachment types *except* for attachments with the file extensions in the following list." Accessed 2026-11-30. The table was parsed from the raw page HTML (each entry is a `<p>.ext</p>`); result: **90 entries, 90 distinct**, column-major order as on the page. The Attachment API page links to `https://docs.aws.amazon.com/ses/latest/dg/mime-types.html`, which now returns a 2,433-byte stub with `<meta http-equiv="refresh" content="0;URL=Welcome.html">`; cite `attachments.html#mime-types` in the source comment instead. [VERIFIED: raw HTML fetched with curl, HTTP 200, 30,729 bytes; extraction script run this session]

```java
// Source: https://docs.aws.amazon.com/ses/latest/dg/attachments.html#mime-types, accessed 2026-11-30. Copied verbatim, order as on the page.
private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
    "ade", "adp", "app", "asp", "bas", "bat", "cer", "chm", "cmd", "com", "cpl", "crt", "csh", "der", "exe", "fxp", "gadget", "hlp",
    "hta", "inf", "ins", "isp", "its", "js", "jse", "ksh", "lib", "lnk", "mad", "maf", "mag", "mam", "maq", "mar", "mas", "mat",
    "mau", "mav", "maw", "mda", "mdb", "mde", "mdt", "mdw", "mdz", "msc", "msh", "msh1", "msh2", "mshxml", "msh1xml", "msh2xml", "msi", "msp",
    "mst", "ops", "pcd", "pif", "plg", "prf", "prg", "reg", "scf", "scr", "sct", "shb", "shs", "sys", "ps1", "ps1xml", "ps2", "ps2xml",
    "psc1", "psc2", "tmp", "url", "vb", "vbe", "vbs", "vps", "vsmacros", "vss", "vst", "vsw", "vxd", "ws", "wsc", "wsf", "wsh", "xnk");
```
(The page shows each with a leading dot; the constant stores them without it and the check lower-cases the text after the last `.` of the file name with `Locale.ROOT`. `Set.of` throws on a duplicate at class load, which doubles as a duplicate check.) The executor must re-fetch the page, extract the list the same way, and compare: the count must be 90 and the entries identical. If the page is unreachable or the count differs, D-09 applies: stop and ask. A test asserts `BLOCKED_EXTENSIONS.size() == 90`. A file without an extension, or ending in `.`, is not blocked.

### Size estimate (Claude's discretion, built like Graph)
`estimate = ALLOWANCE + sum(base64Size(Files.size(file)) for every attachment and inline image) + UTF-8 JSON length of html (without quotes) + same for text`, checked `estimate > 40_000_000` -> `InvalidMailException`. Reuse the exact helper shape of `GraphTransport` (`base64Size(size) = (size + 2) / 3 * 4`, JSON length via `MAPPER.writeValueAsBytes(content).length - 2`) written again in `ses`. `ALLOWANCE` for SES can stay 16 KiB like Graph. [VERIFIED: GraphTransport.java:52 `static final long JSON_ALLOWANCE = 16L * 1024;` and :81 `static long base64Size(long size) {` ] Known optimism: the real MIME message wraps base64 at 76 characters with CRLF (about +2.6%), and SES counts the assembled message; a mail estimated at 39.7 MB could still be refused. That is exactly what `MORIMAIL_DEV_SES_SIZE_PROBE` records; no fallback in code (CONTEXT).

### Other `validate` checks
- Recipients: `to.size() + cc.size() + bcc.size() > 50` -> message `SES takes at most 50 recipients per message (To, Cc and Bcc together); this mail has N` (count, no address).
- Per attachment (regular and inline): `filename().length() > 255` -> names the file; `contentType().length() > 78`; for inline `contentId().length() > 78`; blocked extension -> names file and extension.
- Non-ASCII local part: for `from`, every To/Cc/Bcc address and `replyTo`, any `char > 0x7F` before the `@` -> message names the field and index (`to[2]`), never the address. A non-ASCII domain is left to SES (document; it needs Punycode, SES answers with an error that maps to permanent).
- File unreadable -> `InvalidMailException("attachment <name> cannot be read", e)` as in Graph.
- Messages name the limit and the file, never an address, never the subject or body.

## Error table (SES-07, D-06, D-07)

### How to read the error
1. **Type** (all comparisons exact, case-sensitive): first non-empty of response header `x-amzn-ErrorType`, body field `__type`, body field `code`. [CITED: https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html, "Operation error serialization": "Clients MUST accept any one of the following: an additional header with the name X-Amzn-Errortype, a body field with the name __type, or a body field named code."] HTTP header names are case-insensitive, so `x-amzn-ErrorType` works with the JDK's `HttpHeaders.firstValue`.
2. **Sanitise** (same page): "If a `:` character is present, then take only the contents before the first `:` character in the value. If a `#` character is present, then take only the contents after the first `#` character." Apply the colon rule first, then the hash rule. Real values include `com.amazon.coral.service#IncompleteSignatureException` (quoted on the IAM troubleshooting page) and `FooError:http://internal.amazon.com/coral/com.amazon.coral.validate/` (smithy page).
3. **Allow-list**: the sanitised type must match `[A-Za-z][A-Za-z0-9]{0,63}`, else it is treated as absent and shown as `-`. The request id (header `x-amzn-RequestId`, fallback: none) must match `[A-Za-z0-9-]{1,64}`, else `-`. This replaces Graph's 30-line `clean()`, because both fields are identifiers; ARN, address or canonical-request text can never pass the allow-list. (ARCHITECTURE.md recommends the same idea with `[A-Za-z0-9._-]{1,100}`; the stricter type pattern is this research's refinement.)
4. **Never read the JSON `message` field.** Body parsing is only for `__type`/`code`; wrap in try/catch for non-JSON bodies (an HTML 502, an empty 403).
5. **Message format** (fixed): `SES SendEmail failed: HTTP <status>, code <type|->, request-id <id|->` (Graph's wording was `Graph sendMail failed: HTTP s, code c, request-id r`). [VERIFIED: GraphTransport.java failure(): `"Graph sendMail failed: HTTP " + status + ", code " + clean(code) + ", request-id " + clean(requestId)`]

### Mapping (recommended; rows marked H are hypotheses the live test corrects)
| Error type (HTTP status in docs) | Exception | Basis |
|----------------------------------|-----------|-------|
| `ThrottlingException` (400), `TooManyRequestsException` (429), `LimitExceededException` (400), `RequestTimeoutException` (408), `RequestAbortedException` (400), `InternalFailure` (500), `ServiceUnavailable` (503) | `TransientMailException`, `retryAfter` from `Retry-After` seconds if present | SES-07, D-06; names and statuses from the SendEmail and CommonErrors pages |
| `UnrecognizedClientException` (403), `InvalidSignatureException`, `SignatureDoesNotMatch` (403 per IAM page), `IncompleteSignature` (403), `ExpiredTokenException` (403), `NotAuthorized` (401), `OptInRequired` (403), `SendingPausedException` (400), `AccountSuspendedException` (400) | `AuthRequiredException` | SES-07 (bad or expired credentials, signature errors, sending paused, account suspended). `InvalidSignatureException` and `SignatureDoesNotMatch` are not on the CommonErrors page; both appear in AWS material, include both (H) |
| `AccessDeniedException` (403), `MailFromDomainNotVerifiedException` (400) | `SenderRejectedException` | REQUIREMENTS default 1, D-06 |
| `MessageRejected` (400), `BadRequestException` (400), `NotFoundException` (404), `ValidationError` (400), `RequestEntityTooLargeException` (413), `MalformedHttpRequestException` (400), `UnknownOperationException` (404), any other 4xx | `PermanentMailException` | REQUIREMENTS default 2, D-06 |
| No usable type, or an unknown type: status class | 429, 408 and 5xx: transient; 401: auth-required; 403: auth-required (recommended, see A3); other 4xx and anything else: permanent | status-class fallback of SES-07 |
| Network failure (`IOException`, `HttpTimeoutException`), interrupt | `TransientMailException` (interrupt re-sets the flag), message `SES SendEmail failed: no response (<ExceptionClass simple name>)` | as `GraphTransport.post` |

A 2xx is success; the `MessageId` in the body is not used (nothing in the core takes it). `Retry-After` is read as whole seconds only (`[0-9]{1,9}`), anything else gives none; SES is not known to send it at all (research found no documentation), so the stub with and without the header both get a test. [VERIFIED: GraphTransport.java `retryAfter` matches `"[0-9]{1,9}"`]

One WireMock stub (and one assertion on exception class, message shape and `retryAfter`) per row above (D-07), plus: a header with the `:http://...` suffix, a body `__type` with `#`, a body `code` fallback, an empty 403 body, an HTML 502, an unparseable body, and the hygiene stub: body holding an address, an ARN (`arn:aws:ses:eu-central-1:123456789012:identity/example.com`) and a canonical-request look-alike (`POST\n/v2/email/outbound-emails\n...`) in `message`, plus the same strings in a header value that fails the allow-list; assert none of them appear in the exception message.

## Common Pitfalls

### Pitfall 1: Signed `Host` differs from the wire (verified)
**What goes wrong:** every WireMock test passes or fails confusingly, and real AWS answers 403 `SignatureDoesNotMatch`.
**Why it happens:** `URI.getPort()` returns an explicit default port (80/443), but the JDK drops it from `Host`. Verified on Temurin 21.0.13: `http://127.0.0.1:80/x` sent `Host: 127.0.0.1`. A non-default port is sent (`Host: 127.0.0.1:44895`, from the earlier research).
**How to avoid:** Pattern 5 (strip the default port from the URI before signing and sending); a WireMock test asserts signed host equals the received `Host`.
**Warning signs:** a `baseUrl` ending `:443` works in no live run.

### Pitfall 2: Status-only error mapping
**What goes wrong:** throttling treated as permanent; credential errors treated as sender problems.
**How to avoid:** type first (above); status class only as fallback; one stub per row.

### Pitfall 3: Error text leaks addresses, ARNs, canonical requests
**How to avoid:** never read `message`; allow-list regex on type and request id; hygiene stub (above). Do not add `getMessage()` of an IOException cause to the message (Graph uses only the class simple name).

### Pitfall 4: Attachments and text encoding
**How to avoid:** always `ContentTransferEncoding: BASE64`, always `Charset: UTF-8` on Subject, Html and Text, bare `ContentId`; a test with bytes above 0x7F (decode `RawContent` from the logged body and compare bytes) and an umlaut subject/body (parse the logged body with Jackson and compare strings).

### Pitfall 5: Credentials in messages, headers or `toString`
`accessKeyId` and `sessionToken` go into headers; a control character makes the JDK throw an `IllegalArgumentException` that quotes the value. Validate in the provider (Option rules) so the failure is a key-only message at account build. `SesTransport` is a plain final class with no `toString`; test that `transport.toString()` contains neither the secret nor the key id (default `Object.toString` does not).

### Pitfall 6: Generalised import rule that passes vacuously
Once `ses` exists the rule must assert the `ses` file list is non-empty and must be seen red (Pattern 3).

### Pitfall 7: Request timeout versus a 40 MB upload (new)
**What goes wrong:** the JDK request timeout (30 s per CONTEXT) covers sending the body. A 30 MB attachment (about 40 MB base64 JSON) needs roughly 11 Mbit/s uplink to finish in 30 s; on a slower line the send fails with `HttpTimeoutException`, maps to transient, and a retry may duplicate a mail SES already accepted. **How to avoid:** keep the CONTEXT value (same constants as Graph) and say so in the STOP report if `SIZE_PROBE` times out; correcting it is a one-line change in Phase 11. Flagged as Open Question 3. [ASSUMED: arithmetic only; no live data]

### Pitfall 8: The size estimate is slightly optimistic
See "Size estimate". Not a defect; the live probe records where SES refuses.

### Pitfall 9: Extension check on the wrong string
Check the **file name that goes to SES** (`attachment.filename()`, which `Mail.build` has already defaulted from the path), take the text after the last `.`, lower-case with `Locale.ROOT`. Check inline images as well (they are `Attachment`s too).

## Code Examples

### Provider wiring (single list line)
```java
// Source: BuiltInTransports.java:24 currently reads: return List.of(new GraphTransportProvider());
static List<TransportProvider> providers() {
    return List.of(new GraphTransportProvider(), new SesTransportProvider());
}
```
(plus `import de.morisoft.morimail.ses.SesTransportProvider;` and the Javadoc sentence "the Microsoft Graph transport, id graph" extended with "and the Amazon SES transport, id ses"). [VERIFIED: morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java:24 `return List.of(new GraphTransportProvider());`]

### HTTP call (mirrors `GraphTransport.post`, plus version and signed headers)
```java
// Source: pattern of GraphTransport.post (HttpClient built with CONNECT_TIMEOUT 10 s, Redirect.NEVER)
this.http = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)            // CONTEXT: forced HTTP/1.1
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();
...
Map<String, String> signed = SigV4.sign("POST", uri.getRawPath(), host, "application/json", body,
        accessKeyId, secretAccessKey, sessionToken, region, "ses", Instant.now());
HttpRequest.Builder request = HttpRequest.newBuilder(uri)
        .header("Content-Type", "application/json")
        .timeout(REQUEST_TIMEOUT)
        .POST(BodyPublishers.ofByteArray(body));
signed.forEach(request::header);                        // x-amz-date, authorization, [x-amz-security-token]
```
Sign per attempt with `Instant.now()`; never cache. The path is the constant `/v2/email/outbound-emails` (plus the `baseUrl` path prefix if one is configured; the tests use a WireMock base URL with no prefix; keep `baseUrl` path handling simple and sign `uri.getRawPath()`).

### LiveSesTest skeleton (model: `LiveGraphTest`)
Same structure as `LiveGraphTest`: `@Tag("live")`, `env()` helper, `@BeforeAll` listing every missing required variable, one `System.out.println("live <case>: ...")` per test with `describe(e)`. Required: `MORIMAIL_DEV_SES_REGION`, `..._ACCESS_KEY_ID`, `..._SECRET_ACCESS_KEY`, `..._FROM`, `..._TO`; optional `..._SESSION_TOKEN`, `..._UNVERIFIED_FROM`, `..._SIZE_PROBE`. Cases: plain; umlaut subject and display name (`Mail.from(...)` needs the display-name form; check the `Mail.Builder` `from(String, String)` overload when writing it); PDF attachment (generate bytes with values above 0x7F, or reuse `morimail-sample-serial/example-campaign/attachments/info.pdf` by path); inline image (copy `LiveGraphTest.tinyPng`); always-run wrong-secret case asserting `AuthRequiredException` and printing the message; optional unverified-sender case printing the category and message; optional size probe. The `.env.sample` SES block belongs to Phase 11 (CLI-21); Phase 10 documents names in the class Javadoc only (D-01). The default build excludes the tag (`<excludedGroups>live</excludedGroups>`), `-Plive` runs only that tag. [VERIFIED: /home/coder/morimail/pom.xml:60-61 `<excludedGroups>live</excludedGroups>`, :174-177 `<id>live</id> ... <groups>live</groups>`] Print nothing secret (D-05): not the key, secret, signature or `Authorization` header.

## State of the Art

| Old Approach | Current Approach | When Changed | Impact |
|--------------|------------------|--------------|--------|
| SES v1 `SendRawEmail`, hand-built MIME, 10 MB limit | SES v2 `SendEmail` with `Content.Simple` and `Attachments`, 40 MB (after base64) | v2 attachments added to Simple/Template content (attachments guide, current) | No MIME builder needed |
| Unsupported-type list at `.../dg/mime-types.html` | Same list at `.../dg/attachments.html#mime-types` | page restructure (observed 2026-11-30) | Cite the new URL |
| `Raw` required for attachments | `Simple.Attachments` with `INLINE` + `ContentId` | current guide | Inline images need no raw MIME |

**Deprecated/outdated:** the `mime-types.html` URL (stub redirecting to the guide's welcome page).

## Assumptions Log

| # | Claim | Section | Risk if Wrong |
|---|-------|---------|---------------|
| A1 | `InvalidSignatureException` and `SignatureDoesNotMatch` are both names SES v2 may return for a bad signature or secret (neither is on the SES CommonErrors page; the IAM troubleshooting page names `SignatureDoesNotMatch` as HTTP 403) | Error table | A wrong secret falls to the 403 status fallback, which the table also maps to auth-required, so the live "wrong secret" case still passes; low |
| A2 | The request-id header is `x-amzn-RequestId` | Error table | Message shows `request-id -`; the live report reveals the real name; low |
| A3 | A 403 with no usable type is auth-required rather than permanent. CONTEXT/REQUIREMENTS say "any other 4xx are permanent"; the documented 401/403 common errors are all credential or permission problems | Error table | If the owner wants strict "other 4xx permanent", change one `if`; a stray 403 would then fail one mail instead of stopping a run. Confirm in the plan (low stakes, reversible) |
| A4 | A long non-ASCII display name split into several RFC 2047 encoded-words (each at most 75 characters, joined by a space; owner decision 2026-11-30) is displayed by mail clients as the original name | Display-name formatter | A long sender name may render with a stray space or as raw encoded-words; the live umlaut case sends a 68-byte name (two words) and reveals it |
| A5 | `Charset: UTF-8` on `Subject` yields a correctly encoded umlaut subject although the Message page says 7-bit ASCII plus RFC 2047 | Pattern 4 | Garbled subject; settled by the live umlaut case; no code fallback per CONTEXT |
| A6 | A 30 s request timeout is too short for a body near 40 MB on a slow uplink | Pitfall 7 | Only affects the optional size probe or slow lines; one-line correction later |
| A7 | The JDK also drops an explicit `:443` from `Host` for https (verified for http `:80` only, on JDK 21.0.13) | Pitfall 1 | Pattern 5 strips both defaults anyway, so the code is right either way; the https case is covered by the stripping rule rather than a test |
| A8 | The SES region pattern `[a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}` covers every AWS region the owner will use | Option rules | A valid but exotic region name is rejected at account build; use `baseUrl` or widen the regex |

## Open Questions (RESOLVED)

All four were resolved in planning (2026-11-30) by adopting the recommendation as a correctable default. The owner's live run (STOP checkpoint) can still change each of them.

1. **Does the plan accept A3 (401/403 fallback to auth-required)?**
   - What we know: SES-07 lists named types; the status fallback for unnamed ones is unspecified except "any other 4xx permanent".
   - Recommendation: auth-required for 401 and 403 without a known type, permanent for other 4xx; state it in the plan as a correctable default.
   - **RESOLVED:** adopted. A 401 or 403 with no usable or no known error type is `AuthRequiredException`; every other 4xx without a known type is permanent. Implemented in Plan 10-03 Task 1 (`failure`, test `statusFallbackWithoutType`), written down in docs/architecture.md by Plan 10-04 Task 2, and listed first among the correctable defaults in the STOP report.
2. **Display names over about 45 UTF-8 bytes.**
   - What we know: requirement says one encoded-word; RFC 2047 caps a word at 75 characters.
   - Recommendation: one word, document the limit in the Javadoc of the formatter; no folding code (Rule 0). Revisit only if the owner has long names.
   - **RESOLVED (owner decision 2026-11-30, replaces the earlier one-word choice):** split into words. The name is emitted as one or more encoded-words, each at most 75 characters, split at code point boundaries so no UTF-8 sequence is cut, joined by a single space; about ten lines, no folding library. Implemented in Plan 10-02 Task 1 (`fromEmailAddress`, test `longNonAsciiNameIsSplitIntoEncodedWords`: every word at most 75 characters and the decoded words concatenated equal the name, for 30 times ä and for a name with a 4-byte emoji at the split point), written down by Plan 10-04 Task 2; the STOP report asks the owner only how clients display the split name of the live umlaut case (A4).
3. **Request timeout for large bodies.**
   - Recommendation: keep 30 s (CONTEXT); mention in the STOP report that the size probe may hit it.
   - **RESOLVED:** adopted. `REQUEST_TIMEOUT` stays 30 s (Plan 10-01 Task 1); Plan 10-04 writes the A6 note into docs/architecture.md, and the STOP report asks for the size probe's duration.
4. **`Reply-To` display name.** Sent as a bare address with the recipients' rule; confirm nobody expects the name.
   - **RESOLVED:** adopted. Reply-To is sent as a bare address, like the recipients (SESF-02). Implemented in Plan 10-02 Task 1 (test `recipientsAndReplyToAreBareAddresses`, SesTransport Javadoc), written down by Plan 10-04 Task 2, and the STOP report asks the owner to confirm that nobody expects the name.

## Environment Availability

| Dependency | Required By | Available | Version | Fallback |
|------------|------------|-----------|---------|----------|
| JDK | build | yes | Temurin 21.0.13.1 (`--release 17` enforced by the pom) | CI runs Java 17 |
| Maven wrapper `./mvnw` | build, offline | yes | wrapper present; `./mvnw -o -B -ntp -pl morimail test` ran green: 374 tests, 17 s | none needed |
| WireMock 3.13.2 and Jackson 2.23.0 in `~/.m2` | tests | yes (offline run passed) | as pinned | none |
| Python 3, curl 8.18.0 | optional vector cross-check, not part of the build | yes | python3 stdlib; curl 8.18.0 with `--aws-sigv4` | skip; the vectors are already in this document |
| Network to `docs.aws.amazon.com` | executor re-fetch of the extension list (D-08) | yes (HTTP 200 on 2026-11-30) | — | D-09: stop and ask the owner |
| AWS account / real SES | `LiveSesTest` | not used by Claude | — | owner runs it (hard STOP) |

**Missing dependencies with no fallback:** none. **With fallback:** none.

## Security Domain

`security_enforcement` is enabled (absent flag means enabled; config shows `true`, ASVS level 1).

### Applicable ASVS Categories
| ASVS Category | Applies | Standard Control |
|---------------|---------|------------------|
| V2 Authentication | partly (service credentials, not users) | SigV4 with the account's access key; secret used only as HMAC key, never sent or logged |
| V3 Session Management | no | — |
| V4 Access Control | no (enforced by IAM on AWS) | `AccessDeniedException` surfaced as `SenderRejectedException` |
| V5 Input Validation | yes | Option checks at account build (region regex, header-safe key id and token, `baseUrl` scheme rule); `validate` for mail limits; allow-list regex on error type and request id |
| V6 Cryptography | yes | JDK `Mac`/`MessageDigest` only, algorithm exactly as AWS specifies, checked against published vectors; no hand-rolled primitives |
| V7 Error Handling and Logging | yes | Fixed-format messages; no `message` field, no ARN, address, signature or secret; no log records from `ses` |
| V9 Communication | yes | https required except loopback http; `Redirect.NEVER`; HTTP/1.1 |

### Known Threat Patterns
| Pattern | STRIDE | Standard Mitigation |
|---------|--------|---------------------|
| Secret or session token in an exception message, `toString` or log | Information disclosure | Messages name the key only; no `toString`; no logging; tests assert absence |
| Header injection through CR/LF in access key id or session token | Tampering | Provider rejects non-printable-ASCII values at account build |
| Request redirected to another host via the `region` option (`x.example.org/`) | Spoofing / information disclosure | Strict region regex; default endpoint built from the validated region only |
| Signed request and session token sent to a hostile `baseUrl` | Information disclosure | https-or-loopback rule (accepted risk shared with Graph's `baseUrl`; not documented in the future `ses-setup.md` per REQUIREMENTS default 5) |
| Redirect that carries the signed headers to another host | Information disclosure | `Redirect.NEVER` |
| Server error text with addresses/ARNs reaching logs, journals or the console | Information disclosure | Never read `message`; allow-list type and id |
| Replay of a captured signed request | Replay | TLS; fresh `x-amz-date` per send; signature never cached (AWS enforces a short validity window, number not stated here) |
| Duplicate mail after a timeout that SES already accepted | Integrity | Documented at-least-once (as for Graph); no retries in the library |

## Project Constraints (from CLAUDE.md)

Extracted from `/home/coder/morimail/CLAUDE.md` and `/home/coder/morimail/.claude/CLAUDE.md`; treat as locked:
- Rule 0: simplest code; only two extension points (`TransportProvider`, `TokenProvider`); no new interface, SPI, factory, strategy, abstract base class; no frameworks, DI, annotation processing, reflection; no dependency beyond Jackson in the library jar; ask before adding any dependency; no feature or option the spec does not ask for.
- The core package imports only the JDK (its one outside reference is the built-in list); `graph`, `entra`, `ses` do not import each other; no Graph assumptions in the core; limits are checked in the transport's `validate`.
- Public repo: never write a secret, tenant ID, real mail address, internal host or customer name into any file, fixture, commit message or issue text. Use `example.com`, `example.org`, AWS's documented example key id `AKIAIOSFODNN7EXAMPLE` and account `123456789012`. Owner-granted exception (2026-11-30, ROADMAP Phase Gates): `AKIDEXAMPLE`, the example secret and its variants, the SigV4 test-suite session token and the SES-shaped vectors may appear in `SigV4Test` and in `.planning` docs only.
- Commit as `Stephan Wald <stephan@morisoft.de>`; check `git log -1 --format=%ae` before committing. Never publish, deploy or tag; never send real mail; live tests are run by the owner only.
- Before coding against an endpoint, read the current vendor page; note differences in `docs/architecture.md`.
- Public types get Javadoc that states thread safety. `Mailer`, transports and token providers must be safe for concurrent use. Javadoc must build cleanly.
- Do not log tokens, secrets, assertions or full mail bodies; recipient addresses at DEBUG only.
- `mvn verify` must pass offline; finish and commit each unit of work with it green.
- Hard stop after this phase (STOP checkpoint, ROADMAP Phase 10): report to the owner; do not start Phase 11.
- Global rules relevant here: explain internal IDs in plain words; run every check yourself and show evidence; seen-red rule for new guards ("Never accept a guarantee or gate you haven't seen go red").

## Suggested plan slicing (for the planner; sizes are guidance)

1. **Plan A, signer tracer (small):** `SigV4` plus `SigV4Test` with the three suite vectors, the two SES-shaped vectors, blank/absent token adds no header, and a test that a `null` content type omits `content-type`. Gate: `./mvnw -o -B -ntp -pl morimail test -Dtest=SigV4Test`.
2. **Plan B, provider, built-in list, import rule (small):** `SesTransportProvider` (options, thread-safety Javadoc), a stub `SesTransport` constructor sufficient to compile, `BuiltInTransports` line, `ImportRulesTest` and `TransportRegistryTest` edits in one commit, red-then-green evidence, `SesOptionsTest`.
3. **Plan C, body, validate, send, errors (largest):** `SesTransport` body builder, display-name formatter, `validate` with the extension constant (re-fetched and compared per D-08), HTTP call, Host/URI normalisation, error mapping; tests `SesRequestTest`, `SesValidateTest`, `SesErrorMappingTest` including the SIGV-03 host test and a `Mailer`-level concurrency test (copy the shape of `MailerConcurrencyTest` / `GraphValidateTest` executor use).
4. **Plan D, live test and gate (small):** `LiveSesTest`, a short SES section in `docs/architecture.md` listing the differences found here (A5 subject contradiction, extension-list URL change, `SEVEN_BIT` default vs BASE64 sent, `ContentType` optional vs sent explicitly, signature error names absent from CommonErrors, Host default-port behaviour), `./mvnw -o -B -ntp verify` green, then the STOP report with the contents ROADMAP lists.

Validation Architecture section omitted: `workflow.nyquist_validation` is `false` in `.planning/config.json`. Test infrastructure already present: JUnit 6.1.3, AssertJ, WireMock; quick command `./mvnw -o -B -ntp -pl morimail test -Dtest=<Class>`; full `./mvnw -o -B -ntp verify` (baseline 374 tests, about 17 s for the module).

## Sources

### Primary (HIGH confidence; fetched or run this session, 2026-11-30)
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html - request syntax, fields, errors with statuses
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html - attachment fields and constraints
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Content.html, API_Body.html, API_Message.html, API_Destination.html - charset, body alternatives, subject note, ASCII local part
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html - common error names and statuses
- https://docs.aws.amazon.com/ses/latest/dg/quotas.html - 40 MB after base64, 50 recipients, 500 MIME parts, sandbox
- https://docs.aws.amazon.com/ses/latest/dg/attachments.html - attachment guide, defaults, inline example, the 90-extension list (raw HTML parsed)
- https://docs.aws.amazon.com/general/latest/gr/ses.html - endpoint hosts
- https://docs.aws.amazon.com/IAM/latest/UserGuide/create-signed-request.html - canonical request and signing steps; session token rule
- https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-troubleshooting.html - `SignatureDoesNotMatch` 403, error text, `IncompleteSignatureException` example
- https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html - error type header/field and sanitising rules
- https://raw.githubusercontent.com/boto/botocore/develop/tests/unit/auth/aws4_testsuite/ (`get-vanilla`, `post-x-www-form-urlencoded`, `post-sts-token/post-sts-header-before`) - `.req`, `.creq`, `.sts`, `.authz`; recomputed in Python (matches)
- Local runs: Python signer, `curl --aws-sigv4` oracle, JDK 21.0.13 `HttpClient` Host probe, Jackson 2.23.0 `BinaryNode` probe, `./mvnw -o` baseline
- Repo files read this session: `GraphTransport.java`, `GraphTransportProvider.java`, `BuiltInTransports.java`, `Mail.java` (build and attachment resolution), `Mailer.java`, `MailMessage`, `Attachment`, `MailAddress`, `MailAccount`, `TransportProvider`, `ImportRulesTest`, `TransportRegistryTest`, `PublicTypesDocumentThreadSafetyTest`, `LiveGraphTest`, `GraphErrorMappingTest`, `GraphValidateTest`, `docs/architecture.md`, parent and module `pom.xml`

### Secondary (MEDIUM confidence)
- https://docs.aws.amazon.com/ses/latest/dg/send-email-raw.html - Q and B encoded-word examples
- https://github.com/anymail/django-anymail/issues/444 - third-party report that SES v2 `SendEmail` handles display names (tentative) while `SendBulkEmail` mangles them; used only as a hint for the live test
- `.planning/research/{SUMMARY,STACK,FEATURES,ARCHITECTURE,PITFALLS}.md` - milestone research (built on, not redone)

### Tertiary (LOW confidence, needs the owner's live run)
- Real SES response bodies and headers, error names for an unverified sender or recipient, `Retry-After` presence, inline-image rendering, the exact 40 MB boundary, clock-skew window (no number used anywhere)

## Metadata

**Confidence breakdown:**
- Standard stack: HIGH - nothing added; versions are the repo's own pins.
- Signer and vectors: HIGH - suite files re-fetched, three signatures recomputed independently, two SES-shaped values reproduced by curl.
- Request shape and limits: HIGH - re-read from the live pages this session.
- Architecture and test edits: HIGH - existing code read line by line; baseline suite run.
- Error table: MEDIUM - names and statuses are documented, real answers are not seen until `LiveSesTest`.
- Pitfalls: HIGH for the Host trap (reproduced), MEDIUM for the timeout and size-estimate notes (arithmetic).

**Research date:** 2026-11-30
**Valid until:** 2026-12-30 for AWS page content (the blocked-extension list is re-fetched at execution anyway); the signer vectors do not expire.
