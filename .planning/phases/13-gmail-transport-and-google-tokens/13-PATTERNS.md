# Phase 13: Gmail Transport and Google Tokens - Pattern Map

**Mapped:** 2026-12-04
**Files analyzed:** 27 new or modified
**Analogs found:** 25 / 27 (MIME writer and its test-only reader have no analog; the SES encoder is a partial one)

All analog paths are git-tracked source (checked with the file list from `git ls-files`). Paths are relative to `/home/coder/morimail`. Line numbers were read this session.

## File Classification

| New/Modified File | Role | Data Flow | Closest Analog | Match Quality |
|-------------------|------|-----------|----------------|---------------|
| `.gitignore` (modified) | config | n/a | existing secret block (`*.pfx`, `*.p12`, `*.key`, `*.pem`) | exact |
| `morimail/src/main/java/de/morisoft/morimail/gmail/MimeWriter.java` | utility | transform (message to bytes) | `ses/SesTransport.java` `fromEmailAddress` (lines 320-359) for RFC 2047 only | partial |
| `morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransport.java` | service (transport) | request-response | `graph/GraphTransport.java` (send, retry, token) plus `ses/SesTransport.java` (failure table) | exact |
| `morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransportProvider.java` | provider | request-response | `graph/GraphTransportProvider.java` plus `ses/SesTransportProvider.java` baseUrl check | exact |
| `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java` | service (token client) | request-response, cache | `entra/EntraClientCredentials.java` | exact |
| `morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java` (modified) | config | n/a | itself (line 26) | exact |
| `morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java` (modified) | test | n/a | itself (lines 35-42, 68-82) | exact |
| `morimail/src/test/java/de/morisoft/morimail/TransportRegistryTest.java` (modified) | test | n/a | itself (lines 214-240) | exact |
| `morimail/src/test/java/de/morisoft/morimail/gmail/MimeWriterTest.java` | test | transform | `ses/SesRequestTest.java` | role-match |
| `morimail/src/test/java/de/morisoft/morimail/gmail/MimeReader.java` (test-only) | test utility | transform | none | none |
| `morimail/src/test/java/de/morisoft/morimail/gmail/MimeSecurityTest.java` | test | transform | `ses/SesValidateTest.java` | role-match |
| `morimail/src/test/java/de/morisoft/morimail/gmail/GmailValidateTest.java` | test | request-response | `graph/GraphValidateTest.java`, `ses/SesValidateTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/gmail/GmailRequestTest.java` | test | request-response | `graph/GraphRequestTest.java`, `ses/SesRequestTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/gmail/GmailErrorMappingTest.java` | test | request-response | `ses/SesErrorMappingTest.java`, `graph/GraphErrorMappingTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/gmail/GmailAccountTest.java` | test | config | `ses/SesAccountTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/gmail/StubTokenProvider.java` | test utility | n/a | `graph/StubTokenProvider.java` (copy) | exact |
| `morimail/src/test/java/de/morisoft/morimail/google/GoogleCredentialsTest.java` | test | request-response | `entra/EntraClientCredentialsTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenCacheTest.java` | test | cache, concurrency | `entra/EntraTokenCacheTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenErrorsTest.java` | test | request-response | `entra/EntraTokenErrorsTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/test/EncodedWordCases.java` | test utility | transform | `test/RecordingTransport.java` (same shared test package) | role-match |
| `morimail/src/test/java/de/morisoft/morimail/SendThroughGmailTest.java` | test | request-response | `SendThroughGraphTest.java` | exact |
| `morimail/src/test/java/de/morisoft/morimail/LiveGmailTest.java` | test (live) | request-response | `LiveSesTest.java` (and `LiveGraphTest.java`) | exact |
| `.env.sample` (modified) | config | n/a | the "Amazon SES" block (lines 59-98) | exact |
| `docs/architecture.md` (modified) | doc | n/a | existing Graph/SES difference notes in the same file | role-match |

## Pattern Assignments

### `google/GoogleCredentials.java` (service, request-response with cache)

**Analog:** `morimail/src/main/java/de/morisoft/morimail/entra/EntraClientCredentials.java`. Copy the structure, not the code; `entra` and `google` must not import each other.

**Constants and state** (lines 68-98):
```java
private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
private static final Duration EXPIRY_MARGIN = Duration.ofMinutes(5);
private static final long MAX_EXPIRES_IN_SECONDS = 31_536_000L;
private static final Base64.Encoder BASE64URL = Base64.getUrlEncoder().withoutPadding();
private static final ObjectMapper MAPPER = new ObjectMapper();
private final ReentrantLock lock = new ReentrantLock();
private volatile Token cached;

private record Token(String scope, String value, Instant usableUntil) {
    @Override
    public String toString() {   // leaves the token value out
        return "Token[scope=" + scope + ", usableUntil=" + usableUntil + "]";
    }
}
```
Constructor (lines 100-114) builds `HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build()`. The Javadoc (lines 60-65) states thread safety; `PublicTypesDocumentThreadSafetyTest` needs the word "thread" or "immutable".

**Cache and single flight** (lines 273-324): copy as is.
```java
public String accessToken(String scope) throws MailException {
    Token token = cached;
    if (usable(token, scope)) { return token.value(); }
    lock.lock();
    try { return cachedOrFetch(scope); } finally { lock.unlock(); }
}
public String freshAccessToken(String scope, String rejectedToken) throws MailException {
    lock.lock();
    try {
        Token token = cached;
        if (token != null && token.value().equals(rejectedToken)) { cached = null; }
        return cachedOrFetch(scope);
    } finally { lock.unlock(); }
}
private boolean usable(Token token, String scope) {
    return token != null && token.scope().equals(scope) && clock.instant().isBefore(token.usableUntil());
}
```

**Fetch and status handling** (lines 326-368). Copy the request build, the I/O catch, the 2xx parse (token header-safe check, `expiresIn`), and the 429/5xx to `TransientMailException(message, retryAfter)`. Change only the last throw:
```java
// Entra (lines 366-367) - DO NOT copy: quotes error_description via clean()
throw new AuthRequiredException("Entra token request failed: HTTP " + status + ", error "
        + clean(text(json, "error")) + ", description: " + clean(text(json, "error_description")));
// Google: "Google token request failed: HTTP " + status + ", error " + allowListedError + ". " + FIXED_HINT
// Drop clean() and error_description entirely (GAUTH-04); allow-list and hint table are in RESEARCH Pattern 6.
```
Also copy `retryAfter` (370-373), `isHeaderSafe` (408-416), `expiresIn` (418-424), `form(...)` (454-465), and the static-factory plus package-private `forTest(Clock, Duration)` seam style (`withSecret`/`withCertificate`; `forTest` near line 253). `tokenEndpoint(URI)` and its https-or-loopback check copy `secureOrLoopback` (lines 240-250).

**JWT assembly** (lines 426-452). Same shape, three changes:
```java
header.put("alg", "PS256");  // Google: "RS256", plus "typ" "JWT", "kid" only when present and non-blank; no x5t#S256
claims.put("aud", audience); // Google: constant https://oauth2.googleapis.com/token, never the injected test endpoint
Signature signature = Signature.getInstance("RSASSA-PSS");
signature.setParameter(new PSSParameterSpec(...));  // Google: Signature.getInstance("SHA256withRSA"), no setParameter
// Google claims: iss=client_email, sub=mailbox, scope, aud, iat = now - 30 s, exp = iat + 600; no jti, no nbf
signature.initSign(privateKey);
signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
return signingInput + "." + BASE64URL.encodeToString(signature.sign());
```
Catch `GeneralSecurityException | IOException` and throw `AuthRequiredException("cannot sign ...", e)` (line 449-451).

**PEM key parse:** no analog (Entra loads PKCS12). Use RESEARCH Code Example 1 (`Base64.getMimeDecoder()` between the markers, `KeyFactory`, `PKCS8EncodedKeySpec`). Key-file read failure names the path, never the key text (as `withCertificate`, lines 180-186).

---

### `gmail/GmailTransportProvider.java` (provider, request-response)

**Analog:** `graph/GraphTransportProvider.java` (auth-required, `baseUrl` option) with the stricter `baseUrl` check from `ses/SesTransportProvider.java`.

**Auth-required check** (Graph lines 78-81):
```java
if (auth == null) {
    throw new IllegalArgumentException("the graph transport needs a TokenProvider (auth)");
}
return new GraphTransport(baseUrl, saveToSentItems, auth, GraphTransport.REQUEST_TIMEOUT);
```
Gmail: same text with "gmail"; default `baseUrl` `https://gmail.googleapis.com`.

**Option loop** (SES lines 79-114): `switch (option.getKey())` with `case "baseUrl" -> baseUrl = checkedBaseUrl(value);` and a `default -> throw new IllegalArgumentException("unknown option '" + key + "' for the gmail transport; known options: baseUrl")`. Messages name the key, never the value.

**baseUrl check** (Graph lines 84-112; SES lines 146-186). Copy the SES `secureOrLoopback` condition (line 176-177) because the upload path with `?uploadType=media` is appended to the text:
```java
if (host == null || port == 0 || port > 65535 || uri.getRawQuery() != null || uri.getRawFragment() != null
        || uri.getRawUserInfo() != null ...) { return false; }
if ("https".equalsIgnoreCase(uri.getScheme())) { return true; }
return "http".equalsIgnoreCase(uri.getScheme())
        && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]"));
```
Keep the comment "Written twice on purpose: the ses and graph packages must not import each other." (SES line 145). Drop the `PLAIN_PATH` and `EMPTY_OR_DOT_SEGMENT` rules (they exist for SigV4 signing, which Gmail does not do).

---

### `gmail/GmailTransport.java` (transport, request-response)

**Analogs:** `graph/GraphTransport.java` for `send`, token and retry; `ses/SesTransport.java` for the failure table, I/O catch and size/attachment validation.

**Imports** (Graph lines 3-34): Jackson `JsonNode`/`ObjectMapper`, core types (`AuthRequiredException`, `InvalidMailException`, `MailException`, `MailMessage`, `MailTransport`, `PermanentMailException`, `SenderRejectedException`, `TokenProvider`, `TransientMailException`), `java.net.http.*`. Gmail imports nothing from `google`, `graph` or `ses`.

**Class header and constants** (Graph lines 36-57):
```java
final class GraphTransport implements MailTransport {
    static final String SCOPE = "https://graph.microsoft.com/.default";
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    static final long MAX_REQUEST_BYTES = 4L * 1024 * 1024;   // Gmail: MAX_MESSAGE_BYTES = 36_700_160L, cite discovery doc rev 20261201 (D-04b)
```
Client builder copy from `SesTransport.java:126-130`: `HttpClient.newBuilder().version(HTTP_1_1).connectTimeout(CONNECT_TIMEOUT).followRedirects(NEVER)`. Thread-safety Javadoc on the class (Graph lines 36-40). No logging, no `toString`.

**send with the one 401 retry** (Graph lines 207-223), reuse the same `byte[]` for the retry:
```java
public void send(MailMessage m) throws MailException {
    byte[] json = requestBody(m);
    String token = requireToken(auth.accessToken(SCOPE));
    HttpResponse<byte[]> response = post(uri, token, json);
    if (response.statusCode() == 401) {
        token = requireToken(auth.freshAccessToken(SCOPE, token));
        response = post(uri, token, json);
    }
    int status = response.statusCode();
    if (status >= 200 && status <= 299) { return; }
    throw failure(response);
}
```
Gmail: body = `MimeWriter.write(m, Instant.now())`, `SCOPE = "https://www.googleapis.com/auth/gmail.send"`, URL `baseUrl + "/upload/gmail/v1/users/me/messages/send?uploadType=media"`, header `Content-Type: message/rfc822`.

**requireToken and post** (Graph lines 225-254): copy verbatim (header-safe loop; `post` with `.timeout(requestTimeout)`, `BodyPublishers.ofByteArray`, `IOException` to `TransientMailException("... no response (" + e.getClass().getSimpleName() + ")", e)`, `InterruptedException` re-interrupts and throws `TransientMailException("... interrupted", e)`). Change the message prefix to "Gmail send failed".

**failure(...) shape** (SES lines 406-429): message built from status plus allow-listed identifiers only, then branches; copy that structure and the `retryAfter(headers)` helper:
```java
String message = "SES SendEmail failed: HTTP " + status + ", code " + (type == null ? "-" : type) ...
if (status == 429 || status == 408 || status >= 500 && status <= 599) {
    return new TransientMailException(message, retryAfter(headers));
}
```
Gmail message: `"Gmail send failed: HTTP " + status + ", reason " + r + ", status " + s` with `reason` read from `error.errors[0].reason` and `status` from `error.status`, each kept only if it matches `[A-Za-z][A-Za-z0-9_]{0,63}`; never read `error.message`. Table is RESEARCH Pattern 5 (403 rate reasons transient, other 403 auth-required, 400 `failedPrecondition` or `FAILED_PRECONDITION` sender-rejected).

**validate** (SES `SesTransport.java` around lines 176-220 for size estimate and the unreadable-attachment `InvalidMailException("attachment <name> cannot be read")`). Order is RESEARCH Pattern 4. Replace SES's "2.6 percent too low" estimate with the exact base64 formula plus a test pinned to `MimeWriter` output. Messages name the field and the limit, never an address, subject or option value.

---

### `gmail/MimeWriter.java` (utility, transform)

**Analog:** none for the multipart assembler, boundaries, folding, RFC 8187 encoder. Use RESEARCH Pattern 3 and the decisions D-09 (nesting `mixed > related > alternative`, a level only with more than one child) and D-10 (no `filename*0*` continuations).

**Partial analog for RFC 2047** (`ses/SesTransport.java` lines 329-359, written as a separate copy; change only the join):
```java
List<String> words = new ArrayList<>();
ByteArrayOutputStream chunk = new ByteArrayOutputStream();
for (int codePoint : name.codePoints().toArray()) {
    byte[] bytes = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8);
    if (chunk.size() + bytes.length > MAX_WORD_BYTES) {     // MAX_WORD_BYTES = 45
        words.add(encodedWord(chunk));
        chunk.reset();
    }
    chunk.writeBytes(bytes);
}
words.add(encodedWord(chunk));
return String.join(" ", words) + suffix;                    // Gmail: String.join("\r\n ", words)
...
private static String encodedWord(ByteArrayOutputStream bytes) {
    return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(bytes.toByteArray()) + "?=";
}
```
Quoted-name branch to copy for specials (lines 349-354): bare name when only letters, digits, space and `ATEXT_SPECIALS`, else `"\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\""`. Gmail must also treat any char below 0x20 or above 0x7E as "needs encoding" (line 335 already does) and apply it to Subject and every recipient display name, not only From.

Core guards that `Mail.build()` does not give (Pitfall 1): `MailAddress` checks display name for line breaks only; hand-built `MailMessage` is unchecked. One header writer for every model-derived value.

---

### `BuiltInTransports.java` (modified)

Current (lines 3-4, 19-27):
```java
import de.morisoft.morimail.graph.GraphTransportProvider;
import de.morisoft.morimail.ses.SesTransportProvider;
...
     * Returns the built-in providers: the Microsoft Graph transport, id {@code graph}, and the Amazon SES
     * transport, id {@code ses}.
static List<TransportProvider> providers() {
    return List.of(new GraphTransportProvider(), new SesTransportProvider());
}
```
Add the `gmail.GmailTransportProvider` import (keep imports sorted), append `new GmailTransportProvider()` to the list, and add Gmail to the Javadoc. Same commit as the two test edits below.

---

### `ImportRulesTest.java` (modified)

Constants (lines 35-42) and loops (lines 68-82) to extend:
```java
private static final String SES_PACKAGE = "de.morisoft.morimail.ses";
private static final List<String> BUILT_IN_PACKAGES = List.of(GRAPH_PACKAGE, SES_PACKAGE);
private static final List<String> SEPARATE_PACKAGES = List.of(GRAPH_PACKAGE, ENTRA_PACKAGE, SES_PACKAGE);
...
checkMentions(file, code, ENTRA_PACKAGE, true, violations);   // line 71: add the same call for GOOGLE_PACKAGE
...
assertThat(files).as(segment + " files").isNotEmpty();         // line 76: this is why the test is red before the package exists
```
Add `GMAIL_PACKAGE` and `GOOGLE_PACKAGE`; `BUILT_IN_PACKAGES` gains `GMAIL_PACKAGE` only; `SEPARATE_PACKAGES` gains both; update the class Javadoc bullets (lines 28-29). The `google` edit goes in the commit that creates the first `google` file, the `gmail` edit in the transport commit. Run once red (test edited, package absent), then green; record both runs (phase gate).

### `TransportRegistryTest.java` (modified)

Lines 214-237 show the pattern to extend and clone:
```java
assertThat(BuiltInTransports.providers()).extracting(TransportProvider::id).containsExactly("graph", "ses");  // add "gmail" (order of the list)
assertThat(serviceLoaderIds).contains("recording").doesNotContain("graph", "ses");                            // add "gmail"
void builtInSesResolvesWithoutAServiceLoaderEntry() { assertThat(TransportRegistry.load().find("ses")).isInstanceOf(SesTransportProvider.class); }
void externalSesIsRejectedAsDuplicateOfTheBuiltIn() {
    assertThatThrownBy(() -> TransportRegistry.of(BuiltInTransports.providers(), List.of(new FirstProvider("ses"))))
            .isExactlyInstanceOf(IllegalStateException.class)
            .hasMessageContaining(SesTransportProvider.class.getName())
            .hasMessageEndingWith("(built-in)");
}
```
Add the two Gmail twins. Also the "Available: graph, recording, ses" string (about line 252) becomes `"Available: gmail, graph, recording, ses"` (registry sorts).

---

### Gmail and Google tests

- **`gmail/GmailErrorMappingTest.java`**: analog `ses/SesErrorMappingTest.java` lines 1-60 (`@WireMockTest`, `transport(WireMockRuntimeInfo wm)` built through the provider with `baseUrl` = `wm.getHttpBaseUrl()`, `mail()` through `Mail.using(...).from("newsletter@example.com").to("anna@example.org")`, `stubAnswer(ResponseDefinitionBuilder)` with `stubFor(post(urlEqualTo(PATH)).willReturn(answer))`, `@ParameterizedTest` with `@MethodSource`, `catchThrowable`, `Fault` for I/O rows). One stub per row of RESEARCH Pattern 5, both `failedPrecondition` shapes.
- **`gmail/GmailRequestTest.java`**: analogs `graph/GraphRequestTest.java`, `ses/SesRequestTest.java`; verify with `findAll(postRequestedFor(...)).get(0).getBody()` and feed the bytes to the test-only `MimeReader`. 401-then-200 uses a WireMock scenario as `EntraTokenCacheTest.stubTwoTokens` does.
- **`gmail/StubTokenProvider.java`**: copy `graph/StubTokenProvider.java` (graph has its own copy; packages stay apart).
- **`gmail/GmailValidateTest.java`**: analogs `graph/GraphValidateTest.java`, `ses/SesValidateTest.java`.
- **`gmail/GmailAccountTest.java`**: analog `ses/SesAccountTest.java` (provider option errors, auth required).
- **`google/GoogleCredentialsTest.java`, `GoogleTokenCacheTest.java`, `GoogleTokenErrorsTest.java`**: analogs `entra/EntraClientCredentialsTest.java`, `EntraTokenCacheTest.java` (concurrency, `forTest(Clock, Duration)`), `EntraTokenErrorsTest.java`. Keys come from `KeyPairGenerator` in `@TempDir`; the JWT is verified with `SHA256withRSA` and the public key; assert `aud` equals the constant while the POST goes to the stub.
- **`SendThroughGmailTest.java`**: analog `SendThroughGraphTest.java`.
- **`test/EncodedWordCases.java`**: shared golden table for the pin test (SES test and `MimeWriterTest` both assert against it). Same package as `test/RecordingTransport.java`.

---

### `LiveGmailTest.java` (live test)

**Analog:** `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java`.

**Shape** (lines 20-58, 76-135): `@Tag("live")`, class Javadoc with the `set -a; . ./.env; set +a` and `./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest` recipe, a variable list, and the one-line-per-case rule.
```java
private static String env(String name) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? null : value;
}
@BeforeAll static void readEnvironment() {
    ... missing list ...
    Assumptions.assumeTrue(missing.size() < 5, "MORIMAIL_DEV_SES_* is not set; the SES live test is skipped");
    if (!missing.isEmpty()) { throw new IllegalStateException("Live SES test: missing environment variables: " + String.join(", ", missing)); }
}
@TempDir Path tmp;
```
Differences for Gmail (D-01..D-08): run the case set once per configured auth mode (service account, refresh token), skip a mode whose variables are unset instead of failing the class, `MORIMAIL_DEV_GMAIL_*` names, printed line `live gmail <mode> <case>: accepted (check the received copy: ...)` or `<category>: HTTP <status> reason/status` with no key, ID, token, assertion, or address not supplied by the owner. A failing ladder step must not stop later cases. `LiveSesTest` paces 1.1 s per case in `@BeforeEach`; Gmail needs no such pacing. Print elapsed seconds on ladder steps (SES `sizeProbe` does).

### `.env.sample` (modified)

Copy the SES block layout (lines 59-98): a section heading, a paragraph stating what the variables serve and that empty means skip, then per variable a comment saying where the value comes from, a `# NAME=example` line with `example.com`/`example.org`, and the empty `NAME=` line.
```
# The recipient of the live test mails. While the account is in the SES sandbox, it must be a
# verified identity too (same Identities page).
# MORIMAIL_DEV_SES_TO=recipient@example.org
MORIMAIL_DEV_SES_TO=
```
Names: `MORIMAIL_DEV_GMAIL_SA_KEY_FILE`, `..._SA_SUBJECT`, `..._RT_CLIENT_ID`, `..._RT_CLIENT_SECRET`, `..._RT_REFRESH_TOKEN`, `..._TO`, `..._BCC`, `..._ALIAS_FROM`, `..._FOREIGN_FROM`, `..._SIZE_LADDER`, `..._BLOCKED_TYPE`, and the optional error-row variables (planner fixes exact names).

### `.gitignore` (modified, first commit)

Existing block (about lines 29-40) holds `*.pfx`, `*.p12`, `*.key`, `*.pem`, `*.cer`, `*.crt`, `*.csr` and the `account.properties` rule with a `!` exception. Add named JSON patterns after it, with a comment: `*service-account*.json`, `*service_account*.json`, `client_secret*.json`, `*-sa-key*.json`. Not `*.json`. Prove with `git check-ignore -v` and `git add -A --dry-run`; `.planning/config.json` must stay tracked.

## Shared Patterns

### Failure messages carry status and allow-listed identifiers only
**Sources:** `ses/SesTransport.java:406-429`; `graph/GraphTransport.java:250-254`
**Apply to:** `GmailTransport`, `GoogleCredentials`
Fixed text plus HTTP status plus identifiers matching a strict pattern. Never vendor free text, address, token, key or option value.

### Transient/auth/permanent class rule
**Source:** `ses/SesTransport.java:427-429` and the Graph equivalent
**Apply to:** `GmailTransport.failure`, `GoogleCredentials.fetch`
429, 408 and 5xx to `TransientMailException(message, retryAfter(headers))`; `retryAfter` reads only a 1-9 digit `Retry-After` header (`EntraClientCredentials.java:370-373`).

### Token header-safety check
**Source:** `graph/GraphTransport.java:225-238`, `entra/EntraClientCredentials.java:408-416`
**Apply to:** `GmailTransport` (requireToken), `GoogleCredentials` (response token)
Characters at or below space or above `~` make the token unusable and raise `AuthRequiredException`.

### https-or-loopback URL rule, written once per package
**Source:** `graph/GraphTransportProvider.java:84-112`, `ses/SesTransportProvider.java:146-186`, `entra/EntraClientCredentials.java:240-250`
**Apply to:** `GmailTransportProvider` (`baseUrl`), `GoogleCredentials` (`tokenEndpoint`)

### Package separation
**Source:** `ImportRulesTest.java`
**Apply to:** every file in `gmail` and `google`
`gmail` and `google` import only `java.*`, Jackson and core public types. They name no other transport or auth package. Duplicated helpers are pinned by tests, not shared.

### Thread-safety Javadoc and no logging of secrets
**Source:** `GraphTransport.java:36-40`, `EntraClientCredentials.java:60-65`, `PublicTypesDocumentThreadSafetyTest`
**Apply to:** `GoogleCredentials`, `GmailTransportProvider` (public types; Javadoc must contain "thread" or "immutable"). No `toString` that reveals a key, secret, refresh token or assertion.

## No Analog Found

| File | Role | Data Flow | Reason |
|------|------|-----------|--------|
| `gmail/MimeWriter.java` (multipart assembly, boundaries, header folding, RFC 8187 percent-encoder, base64 CRLF layout) | utility | transform | The repo has never built a MIME message. Only the RFC 2047 splitter has a partial analog (SES). Use RESEARCH Pattern 3 and Code Examples 4-5. |
| `gmail/MimeReader.java` (test-only parser) | test utility | transform | No Java MIME parser exists in the repo or `~/.m2`. Use RESEARCH Pattern 3 output rules; the one-time Python check (Code Example 5) is the independent oracle and is not committed. |
| PEM PKCS#8 key parsing in `GoogleCredentials` | utility | transform | Entra loads PKCS12 only. Use RESEARCH Code Example 1. |

## Metadata

**Analog search scope:** `morimail/src/main/java/de/morisoft/morimail/{,entra,graph,ses}`, matching test packages, `.gitignore`, `.env.sample`
**Files read for excerpts:** `EntraClientCredentials.java` (lines 60-120, 265-465), `GraphTransport.java` (1-60, 195-255), `GraphTransportProvider.java` (70-114), `SesTransport.java` (320-430), `SesTransportProvider.java` (60-188), `BuiltInTransports.java`, `ImportRulesTest.java` (28-103), `TransportRegistryTest.java` (214-240), `LiveSesTest.java` (1-140), `SesErrorMappingTest.java` (1-60), `.env.sample`, `.gitignore`
**Pattern extraction date:** 2026-12-04
