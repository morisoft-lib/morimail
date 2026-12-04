# Phase 10: SES Transport - Pattern Map

**Mapped:** 2026-11-30
**Files analyzed:** 15 (9 new test files incl. live, 3 new main files, 3 modified)
**Analogs found:** 14 / 15 (SigV4 has no analog; RESEARCH.md vectors and Pattern 1 apply)

All analog paths are git-tracked (checked with `git ls-files`); none is a mirror. Paths are relative to `/home/coder/morimail/morimail/`.

## File Classification

| New/Modified File | Role | Data Flow | Closest Analog | Match |
|---|---|---|---|---|
| `src/main/java/de/morisoft/morimail/ses/SesTransport.java` (new, package-private final) | service (transport) | request-response | `src/main/java/de/morisoft/morimail/graph/GraphTransport.java` | exact |
| `src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java` (new, public final) | provider | request-response (option parsing) | `src/main/java/de/morisoft/morimail/graph/GraphTransportProvider.java` | exact |
| `src/main/java/de/morisoft/morimail/ses/SigV4.java` (new, package-private static) | utility | transform | none in repo (closest in spirit: JWT code in `entra/EntraClientCredentials.java`, injected `Instant`) | no analog |
| `src/main/java/de/morisoft/morimail/BuiltInTransports.java` (modify, 1 line + import + Javadoc) | config | n/a | itself | exact |
| `src/test/java/de/morisoft/morimail/ImportRulesTest.java` (modify) | test | batch (source scan) | itself | exact |
| `src/test/java/de/morisoft/morimail/TransportRegistryTest.java` (modify lines 215, 221, 237 + 2 new tests) | test | request-response | itself, lines 212-238 | exact |
| `src/test/java/de/morisoft/morimail/ses/SigV4Test.java` | test | transform | no analog (vectors from RESEARCH.md) | none |
| `src/test/java/de/morisoft/morimail/ses/SesOptionsTest.java` | test | request-response | `graph/GraphTransportProvider` option tests (grep `src/test/.../graph` and `MailAccountTest`) | role-match |
| `src/test/java/de/morisoft/morimail/ses/SesRequestTest.java` | test | request-response | `src/test/java/de/morisoft/morimail/graph/GraphRequestTest.java` | exact |
| `src/test/java/de/morisoft/morimail/ses/SesValidateTest.java` | test | transform | `src/test/java/de/morisoft/morimail/graph/GraphValidateTest.java` | exact |
| `src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java` | test | request-response | `src/test/java/de/morisoft/morimail/graph/GraphErrorMappingTest.java` | exact |
| `src/test/java/de/morisoft/morimail/LiveSesTest.java` | test (live) | request-response | `src/test/java/de/morisoft/morimail/LiveGraphTest.java` | exact |

(No `StubTokenProvider` equivalent is needed: SES takes `auth == null`.)

## Pattern Assignments

### `ses/SesTransportProvider.java` (provider)

**Analog:** `graph/GraphTransportProvider.java`

**Imports + class Javadoc** (lines 1-31): Javadoc lists options, states "key never value", ends with `This class is stateless and thread-safe.` (required by `PublicTypesDocumentThreadSafetyTest`).
```java
import de.morisoft.morimail.MailTransport;
import de.morisoft.morimail.TokenProvider;
import de.morisoft.morimail.TransportProvider;
import java.net.URI;
import java.util.Map;
public final class GraphTransportProvider implements TransportProvider {
    public GraphTransportProvider() { }
    @Override public String id() { return "graph"; }
```

**Option switch and unknown-key message** (lines 62-82), copy and extend to `region, accessKeyId, secretAccessKey, sessionToken, baseUrl`; invert the auth check (reject `auth != null` with `the ses transport takes no TokenProvider (auth)`):
```java
for (Map.Entry<String, Object> option : options.entrySet()) {
    switch (option.getKey()) {
        case "baseUrl" -> baseUrl = checkedBaseUrl(option.getValue());
        case "saveToSentItems" -> {
            if (!(option.getValue() instanceof Boolean flag)) {
                throw new IllegalArgumentException("option saveToSentItems must be a Boolean");
            }
            saveToSentItems = flag;
        }
        default -> throw new IllegalArgumentException("unknown option '" + option.getKey()
                + "' for the graph transport; known options: baseUrl, saveToSentItems");
    }
}
```

**baseUrl check, copy verbatim** (lines 84-112; ses may not import graph, so write the lines twice): `checkedBaseUrl` and `secureOrLoopback` (https, or http for `localhost`, `127.0.0.1`, `[::1]`).

Default endpoint is `https://email.{region}.amazonaws.com` (derived after the loop, since region is a sibling option). Option rules table: RESEARCH.md "Option rules".

---

### `ses/SesTransport.java` (transport, request-response)

**Analog:** `graph/GraphTransport.java`

**Imports** (lines 3-34): Jackson `JsonNode/ObjectMapper/ArrayNode/ObjectNode`; core `Attachment, AuthRequiredException, InvalidMailException, MailAddress, MailException, MailMessage, MailTransport, PermanentMailException, SenderRejectedException, TransientMailException` (drop `TokenProvider`); `java.net.http.*`, `Files`, `Duration`, `Locale`.

**Constants, class Javadoc with thread-safety, HttpClient** (lines 36-75):
```java
static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
static final long JSON_ALLOWANCE = 16L * 1024;
private static final ObjectMapper MAPPER = new ObjectMapper();
this.http = HttpClient.newBuilder()
        .connectTimeout(CONNECT_TIMEOUT)
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();   // SES: add .version(HttpClient.Version.HTTP_1_1)
```
SES is a plain final class with no `toString` and no `System.Logger` (no log record).

**validate** (lines 85-130): loop over `m.attachments()`, `Files.size` with `InvalidMailException("attachment " + filename + " cannot be read", e)`, `base64Size(size) = (size + 2) / 3 * 4` (line 81), body size via `MAPPER.writeValueAsBytes(content).length - 2` (line 121), then `estimate > MAX` -> `InvalidMailException`. SES: count html AND text, limit 40_000_000, plus 50 recipients, filename 255, contentType/contentId 78, blocked extension, non-ASCII local part (messages name field and index, never an address). Constants: RESEARCH.md "Blocked-extension constant" (90 entries, re-fetch and compare per D-08/D-09).

**Body build, built once as byte[]** (lines 136-186): `MAPPER.createObjectNode()`, `putObject/putArray`, skip-blank rule (line 132-134 `usesHtml`), attachment loop reading `Files.readAllBytes` with the same IOException -> `InvalidMailException`, `contentId() != null` selects inline, `catch (IOException e) -> PermanentMailException("... the request body cannot be built", e)`. SES difference: `node.put("RawContent", byte[])` (BinaryNode, plain base64) instead of `Base64.getEncoder().encodeToString`. JSON shape: RESEARCH.md Pattern 4. Display-name formatter: RESEARCH.md table.

**send / post** (lines 207-256), copy with signing added:
```java
HttpRequest request = HttpRequest.newBuilder(uri)
        .header("Content-Type", "application/json")
        .timeout(requestTimeout)
        .POST(BodyPublishers.ofByteArray(body))
        .build();
try {
    return http.send(request, BodyHandlers.ofByteArray());
} catch (IOException e) {
    throw new TransientMailException("... failed: no response (" + e.getClass().getSimpleName() + ")", e);
} catch (InterruptedException e) {
    Thread.currentThread().interrupt();
    throw new TransientMailException("... failed: interrupted", e);
}
```
Then `signed.forEach(request::header)` from `SigV4.sign(...)`, `Instant.now()` per attempt. No 401 retry in SES (no token to refresh). 2xx returns; else `throw failure(response)`.

**failure + retryAfter** (lines 271-308). Structure to copy: read id from header, parse JSON in `try/catch (IOException | RuntimeException)` leaving fields empty, build `"... failed: HTTP " + status + ", code " + code + ", request-id " + id`, then return the exception by type. `retryAfter` verbatim (write twice, graph/ses must not import each other):
```java
private static Duration retryAfter(HttpHeaders headers) {
    String value = headers.firstValue("Retry-After").map(String::trim).orElse("");
    return value.matches("[0-9]{1,9}") ? Duration.ofSeconds(Long.parseLong(value)) : null;
}
```
and `new TransientMailException(message, retryAfter)`. Do NOT copy `clean()` (lines 324-351); use the allow-list regexes from RESEARCH.md "How to read the error". Never read the JSON `message` field. Mapping table: RESEARCH.md "Mapping".

---

### `ses/SigV4.java` (utility, transform) - no analog

Use RESEARCH.md Pattern 1 (static `sign(...)` with injected `Instant`) and the vector tables. Only convention to copy: package-private final class, no interface, JDK crypto only (`Mac`, `MessageDigest`, `HexFormat`), no `Locale`-dependent formatting (`DateTimeFormatter` with `ZoneOffset.UTC`). Host rule: strip default port from the URI before signing and sending (Pattern 5).

---

### `BuiltInTransports.java` (modify)

Current (lines 3, 19-25):
```java
import de.morisoft.morimail.graph.GraphTransportProvider;
...
 * Returns the built-in providers: the Microsoft Graph transport, id {@code graph}.
static List<TransportProvider> providers() {
    return List.of(new GraphTransportProvider());
}
```
Change to add `import de.morisoft.morimail.ses.SesTransportProvider;`, `List.of(new GraphTransportProvider(), new SesTransportProvider())`, and the Javadoc sentence.

---

### `ImportRulesTest.java` (modify)

**Hard-coded parts to generalise** (lines 31-34, 56-72, 82-83, 96-97):
```java
private static final String GRAPH_PACKAGE = "de.morisoft.morimail.graph";
private static final String ENTRA_PACKAGE = "de.morisoft.morimail.entra";
...
checkMentions(file, code, GRAPH_PACKAGE, !builtIn, violations);
checkMentions(file, code, ENTRA_PACKAGE, true, violations);
...
boolean allowed = name.startsWith("java.") || (builtIn && name.startsWith(GRAPH_PACKAGE + "."));
```
Add `SES_PACKAGE`; allow it for `builtIn` in `checkImports` and `checkQualifiedNames`; `checkMentions(file, code, SES_PACKAGE, !builtIn, violations)` for core files; replace the two per-package loops (lines 63-72) with one loop over the three packages (each file may not mention the other two), keeping `javaFiles(...).isNotEmpty()` for `ses` (lines 65-66 pattern). Update class Javadoc bullets (lines 22-27). Must be seen red once (RESEARCH.md Pattern 3).

---

### `TransportRegistryTest.java` (modify)

Lines to edit (212-238):
```java
assertThat(BuiltInTransports.providers()).hasSize(1);                       // -> 2
assertThat(serviceLoaderIds).contains("recording").doesNotContain("graph"); // -> .doesNotContain("graph", "ses")
.hasMessageEndingWith("Available: graph, recording");                       // -> "Available: graph, recording, ses"
```
New tests: copy `externalGraphIsRejectedAsDuplicateOfTheBuiltIn` (lines 224-231, uses `FirstProvider("graph")`) for `"ses"` with `SesTransportProvider.class.getName()`, and `builtInGraphResolvesWithoutAServiceLoaderEntry` (lines 212-222) for `ses`.

---

### `ses/SesRequestTest.java`, `SesErrorMappingTest.java`, `SesValidateTest.java` (tests)

**Analogs:** `graph/GraphRequestTest.java`, `graph/GraphErrorMappingTest.java`, `graph/GraphValidateTest.java` (same package layout, `src/test/java/de/morisoft/morimail/ses/`).

**WireMock scaffolding** (GraphRequestTest 45-80, GraphErrorMappingTest 56-89):
```java
@WireMockTest
class GraphRequestTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    @TempDir Path dir;
    private MailTransport transport(WireMockRuntimeInfo wm, Map<String, Object> extra) {
        Map<String, Object> options = new java.util.HashMap<>(extra);
        options.put("baseUrl", wm.getHttpBaseUrl() + "/v1.0");
        return new GraphTransportProvider().create(options, stub);
    }
    private static void stubSend() {
        stubFor(post(urlMatching("...")).willReturn(aResponse().withStatus(202)));
    }
    private static List<LoggedRequest> sends() { return findAll(postRequestedFor(urlEqualTo(SEND_PATH))); }
    private static JsonNode bodyOf(LoggedRequest request) throws IOException { return MAPPER.readTree(request.getBody()); }
    private static Mail.Builder base() { return Mail.using("main").from("newsletter@example.com").to("anna@example.org").subject("Hello"); }
```
SES version: `create(Map.of("region","eu-central-1","accessKeyId","AKIAIOSFODNN7EXAMPLE","secretAccessKey","test-secret","baseUrl", wm.getHttpBaseUrl()), null)` (AWS signing test data such as `AKIDEXAMPLE` and the example secrets stays in `SigV4Test`, ROADMAP Phase Gates); path `/v2/email/outbound-emails`; no token stub. Error tests: one stub per row via `aResponse().withStatus(s).withHeader("x-amzn-ErrorType", t).withBody(...)`; assert exception class, message shape and `retryAfter`; use `catchThrowable` and `Fault` as imported in GraphErrorMappingTest (lines 3-19). Use `example.com`/`example.org`, AWS example key values, account `123456789012` only.

**Host/SigV4 test (SIGV-03):** read logged `Host` and `X-Amz-Date`, recompute with `SigV4.sign(...)` (RESEARCH.md Pattern 5).

---

### `ses/SigV4Test.java` (test) - no analog

Plain JUnit/AssertJ; embed the three AWS suite vectors and two SES vectors from RESEARCH.md "SigV4 known-answer vectors" as constants, plus token/blank-token cases.

---

### `LiveSesTest.java` (live test)

**Analog:** `LiveGraphTest.java`

**Header/structure** (lines 21-124): class Javadoc documenting env vars and "prints nothing secret"; `@Tag("live")`; static fields; `env()` helper; `@BeforeAll` collects all missing required variables then throws `IllegalStateException`; `@TempDir Path tmp`; `describe(e)`.
```java
private static String env(String name) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? null : value;
}
...
if (!missing.isEmpty()) {
    throw new IllegalStateException("Live test: missing environment variables: " + String.join(", ", missing));
}
private static Mailer mailer() {
    return Mailer.of(MailAccount.builder("live").transport("graph").auth(credentials).build());
}
private static String describe(Exception e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
```
SES: `MailAccount.builder("live").transport("ses").option(...)` (confirm builder option method name in `MailAccount.java`), no `.auth`.

**Send case with print and rethrow** (lines 126-139):
```java
try {
    mailer().send(mail);
} catch (MailException | RuntimeException e) {
    System.out.println("live main: flow " + flow() + ", " + describe(e));
    throw e;
}
System.out.println("live main: flow " + flow() + ", accepted");
```
**Inline image** (lines 141-168): copy `tinyPng()` and `Mail.using("live")...html("<img src=\"cid:logo\">").inline(image, "logo")`.
**Optional case** (line ~170): `Assumptions.assumeTrue(outOfScopeFrom != null, "MORIMAIL_DEV_OUT_OF_SCOPE_FROM is not set")` pattern for `UNVERIFIED_FROM` and `SIZE_PROBE`. Always-run wrong-secret case asserts `AuthRequiredException`. Env names `MORIMAIL_DEV_SES_*` per D-01. Umlaut display-name case: check `Mail.Builder.from(...)` overload for display names.

## Shared Patterns

### Thread-safety Javadoc
**Source:** `GraphTransportProvider.java:29`, `GraphTransport.java:36-40`, enforced by `PublicTypesDocumentThreadSafetyTest` (regex requires "thread" or "immutable" in the Javadoc of every `public` type). Applies to `SesTransportProvider` (only public type in `ses`); still document thread-safety on package-private `SesTransport`.

### Error text hygiene
**Source:** `GraphTransport.failure` (lines 271-302): message holds status, code and request id only, never raw body or server free text. SES strengthens it with allow-list regex instead of `clean()`.

### Option errors name the key, never the value
**Source:** `GraphTransportProvider.java:70, 74-75, 85`.

### Header-value safety
**Source:** `GraphTransport.requireToken` (lines 225-238): reject chars `<= ' '` or `> '~'` because the JDK quotes the value in its exception. Apply to `accessKeyId` and non-blank `sessionToken` in the provider (key-only message).

### Package boundary
`ses` imports only core public types, Jackson and JDK; never `graph` or `entra` (enforced by generalised `ImportRulesTest`).

## No Analog Found

| File | Role | Data Flow | Reason |
|---|---|---|---|
| `ses/SigV4.java` | utility | transform | No signer in repo; use RESEARCH.md Pattern 1 |
| `ses/SigV4Test.java` | test | transform | Known-answer vectors come from RESEARCH.md |

## Metadata

**Analog search scope:** `morimail/src/main`, `morimail/src/test` (graph, entra, core)
**Files read:** GraphTransport, GraphTransportProvider, BuiltInTransports, ImportRulesTest, TransportRegistryTest (212-238), GraphRequestTest (1-80), GraphErrorMappingTest (1-90), LiveGraphTest (1-175), StubTokenProvider (head)
**Pattern extraction date:** 2026-11-30
