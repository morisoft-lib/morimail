# Phase 7: HTML Image Helper Module - Pattern Map

**Mapped:** 2026-11-23
**Files analyzed:** 12 new/modified
**Analogs found:** 11 / 12

All analog paths were checked as git-tracked (`git ls-files`). No gitignored mirror paths are used.

## File Classification

| New/Modified File | Role | Data Flow | Closest Analog | Match Quality |
|-------------------|------|-----------|----------------|---------------|
| `pom.xml` (add `<module>morimail-html</module>`, fix release comment ~l.182) | config | n/a | `pom.xml` lines 42-43 (`<module>` list) | exact |
| `morimail-html/pom.xml` | config | n/a | `morimail-sample-serial/pom.xml` + `morimail/pom.xml` (jar plugin, release profile) | role-match |
| `morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java` | utility (static, stateless) | transform + file-I/O + request-response (download) | `morimail/.../Mail.java` (Builder: cid regex, type table, contentTypeOf) and `graph/GraphTransport.java` (HttpClient constants) | partial (no static helper class exists) |
| `.../html/package-info.java` (optional) | config | n/a | none (core has none) | none |
| `morimail-html/src/test/.../HtmlImagesTest.java` | test | file-I/O, transform | `morimail-sample-serial/.../CampaignTest.java` (`cidPatternAgreesWithTheCore`, `@TempDir`) | role-match |
| `.../HtmlImagesDownloadTest.java` | test | request-response (WireMock) | `morimail/src/test/.../graph/GraphErrorMappingTest.java` (WireMock status mapping, not read; use `@WireMockTest` per STACK notes) | role-match |
| `.../HtmlImagesDataUriTest.java` | test | transform | `CampaignTest.java` | role-match |
| `.../EmbedThroughRecordingTest.java` | test | request-response | `morimail/src/test/.../SendThroughRecordingTest.java` | exact |
| `.../ModuleRulesTest.java` | test | file-I/O (reads sources) | `morimail/src/test/.../ImportRulesTest.java` | exact |
| `.../PublicTypesDocumentThreadSafetyTest` copy (optional) | test | file-I/O | `morimail/src/test/.../PublicTypesDocumentThreadSafetyTest.java` | exact |
| `.github/workflows/ci.yml` (line 20) | config | n/a | itself | exact |
| `docs/architecture.md` (§10.1 row, line 26) | docs | n/a | itself | exact |

## Pattern Assignments

### `morimail-html/pom.xml` (config)

**Analogs:** `/home/coder/morimail/morimail-sample-serial/pom.xml`, `/home/coder/morimail/morimail/pom.xml`

**Header / parent** (sample pom lines 1-15):
```xml
<parent>
  <groupId>de.morisoft</groupId>
  <artifactId>morimail-parent</artifactId>
  <version>0.2.0-SNAPSHOT</version>
</parent>
<artifactId>morimail-html</artifactId>
<name>morimail-html</name>
<description>one sentence</description>   <!-- Central needs name + description -->
```

**Dependencies** (sample pom lines 26-60; versions come from parent dependencyManagement). Differences: `morimail` gets `<scope>provided</scope>`; drop jackson and picocli.
```xml
<dependency><groupId>de.morisoft</groupId><artifactId>morimail</artifactId><scope>provided</scope></dependency>
<dependency><groupId>de.morisoft</groupId><artifactId>morimail</artifactId><type>test-jar</type><scope>test</scope></dependency>
<dependency><groupId>org.junit.jupiter</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.assertj</groupId><artifactId>assertj-core</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.wiremock</groupId><artifactId>wiremock</artifactId><scope>test</scope></dependency>
```
Do NOT copy the sample's `maven.deploy.skip`/`gpg.skip`/`skipPublishing` properties: `morimail-html` is published.

**Automatic-Module-Name** (`morimail/pom.xml` lines 41-54), change the value:
```xml
<plugin>
  <artifactId>maven-jar-plugin</artifactId>
  <executions>
    <execution>
      <id>default-jar</id>
      <configuration><archive><manifestEntries>
        <Automatic-Module-Name>de.morisoft.morimail.html</Automatic-Module-Name>
      </manifestEntries></archive></configuration>
    </execution>
  </executions>
</plugin>
```
No `test-jar` execution (the html module produces no test-jar).

**Release profile** (`morimail/pom.xml` lines 67-87 show the profile structure). Content here is new, per RESEARCH "Module wiring": unbind `default-testResources` (maven-resources-plugin), `default-testCompile` (maven-compiler-plugin), `default-test` (maven-surefire-plugin) with `<phase>none</phase>`, so `-Prelease ... -pl morimail,morimail-html -am` does not resolve the unattached test-jar. Fallback: a local test `TransportProvider`.

---

### `pom.xml` (parent, modify)

Module list (pom.xml lines 42-43):
```xml
<module>morimail</module>
<module>morimail-sample-serial</module>
```
Insert `<module>morimail-html</module>` after `morimail`. Update the comment at lines 180-184 (`-pl morimail -am` becomes `-pl morimail,morimail-html -am`). No dependencyManagement change needed.

### `.github/workflows/ci.yml` (modify, line 20)
```yaml
- run: ./mvnw -B -ntp -Prelease clean verify -Dgpg.skip -pl morimail -am
```
Change to `-pl morimail,morimail-html -am` and adjust the comment on line 19. Also change `docs/architecture.md` line 26 (§10.1 row, `-pl morimail -am`). `docs/release.md` belongs to Phase 8.

---

### `HtmlImages.java` (utility, transform + file-I/O + download)

**Analog:** `/home/coder/morimail/morimail/src/main/java/de/morisoft/morimail/Mail.java` (copied constants) and `graph/GraphTransport.java` (HTTP style). No static utility class exists; follow Rule 0 (one final class, private constructor, nested record `Result`).

**cid pattern to copy verbatim** (Mail.java lines 47-49), and pin by test:
```java
// A cid: reference in any case, not preceded by a letter or digit; its id ends at a quote, whitespace, ) or >
private static final Pattern CID_REFERENCE =
        Pattern.compile("(?i)(?<![\\p{L}\\p{N}])cid:([^\"'\\s)>]*)");
```
The sample already copies this (`Campaign.CID_REFERENCE`); the comment there says "keep both equal". Add the same note for the html copy.

**Content-type table to copy (image entries only)** (Mail.java lines 53-56):
```java
Map.entry("png", "image/png"),
Map.entry("jpg", "image/jpeg"),
Map.entry("jpeg", "image/jpeg"),
Map.entry("gif", "image/gif"),
```
**Resolution order** (Mail.java lines 535-553, `contentTypeOf`): lower-cased extension from table, then `Files.probeContentType`, falling through on `IOException`. The helper's variant returns null/non-image as "not an image" instead of `application/octet-stream`:
```java
int dot = filename.lastIndexOf('.');
if (dot >= 0) {
    String known = CONTENT_TYPES.get(filename.substring(dot + 1).toLowerCase(Locale.ROOT));
    if (known != null) { return known; }
}
try {
    String probed = Files.probeContentType(file);
    if (probed != null) { return probed; }
} catch (IOException e) {
    // Falls through
}
```

**HTTP constants/style** (GraphTransport.java lines 44-45, 71-74); keep the same names and values, but redirect policy is `NORMAL` here (D-14):
```java
static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
private static final long MAX = 3L * 1024 * 1024;   // same shape as MAX_ATTACHMENT_BYTES (line 48)
private static final System.Logger LOG = System.getLogger(GraphTransport.class.getName());
HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build();
```
Package-private ctor/variant taking a `Duration requestTimeout` for the stall test mirrors `GraphTransport(..., Duration requestTimeout)` (line 66).

**Regex, splice loop, body deadline, URI/path handling, data: parsing:** no codebase analog. Use the tested prototypes in `07-RESEARCH.md` Patterns 1-4 (IMG_SRC regex with possessive quantifiers, offset splice without `appendReplacement`, `CompletableFuture` body deadline with `close()`, `toRealPath` containment).

**Error types:** `InvalidMailException(String)` / `TransientMailException(String)`; messages name the `src` as written, never payloads or recipient data.

**Javadoc:** class states "stateless, safe for concurrent use"; `Result` needs `@param template` / `@param images`; `private HtmlImages() {}` to avoid an undocumented public constructor (release profile uses doclint + failOnWarnings).

---

### `EmbedThroughRecordingTest.java` (test, request-response)

**Analog:** `/home/coder/morimail/morimail/src/test/java/de/morisoft/morimail/SendThroughRecordingTest.java`

**Imports and setup** (lines 1-17):
```java
import static org.assertj.core.api.Assertions.assertThat;
import de.morisoft.morimail.test.RecordingTransport;
import java.nio.file.Files; import java.nio.file.Path; import java.util.List; import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SendThroughRecordingTest {
    @TempDir Path tempDir;
```
Note: that test sits in package `de.morisoft.morimail`; the html test is in `de.morisoft.morimail.html`, so import `de.morisoft.morimail.*` types (`Mail`, `MailAccount`, `Mailer`, `MailTemplate`, `MailMessage`, `MailException`) explicitly.

**Core pattern** (lines 53-70):
```java
MailAccount account = MailAccount.builder("main")
        .transport("recording")
        .defaultFrom("newsletter@example.com")
        .build();
Path logo = tempDir.resolve("logo.png");
Files.write(logo, new byte[] {(byte) 0x89, 'P', 'N', 'G'});
Mail mail = Mail.using("main").to("reader@example.org")
        .template(new MailTemplate("Hello $$name$$", "<p>Hi $$name$$</p><img src=\"cid:logo\">", "Hi $$name$$"),
                Map.of("name", "Anna"))
        .inline(logo, "logo")
        .build();
Mailer.of(account).send(mail);
RecordingTransport transport = (RecordingTransport) account.transport();
// transport.sent() -> List<MailMessage>; .attachments() hold inline images with contentId
```
Adapt: `HtmlImages.Result r = HtmlImages.embed(template, tempDir)`, then `Mail.Builder b = Mail.using("main")...template(r.template(), data); r.images().forEach(b::attach);` (the `Mail.Builder.attach(Attachment)` is at Mail.java ~line 321). Tiny fake PNG bytes are enough.

---

### `ModuleRulesTest.java` (test, file-I/O over sources)

**Analog:** `/home/coder/morimail/morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java`

**Basedir + helpers to copy** (lines 31-47, 115-132): comment-stripping patterns, `IMPORT_LINE`, `javaFiles`, `withoutComments`, `relative`:
```java
private static final String CORE = "src/main/java/de/morisoft/morimail";
private static final Pattern BLOCK_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
private static final Pattern LINE_COMMENT = Pattern.compile("//[^\\n]*");
private static final Pattern IMPORT_LINE =
        Pattern.compile("^\\s*import\\s+(?:static\\s+)?([\\w.]+(?:\\.\\*)?)\\s*;", Pattern.MULTILINE);
private final Path module = Path.of(System.getProperty("basedir", ".")).toAbsolutePath().normalize();
```
**Rule to assert** (adapt `checkImports`, lines 78-88): allowed = `name.startsWith("java.") || name.startsWith("de.morisoft.morimail.")`; anything else (notably `com.fasterxml`) is a violation. Add a second check that `module.resolve("../morimail")` `pom.xml`, `src/main` and `src/test` contain no `morimail-html` (D-01).

---

### `PublicTypesDocumentThreadSafetyTest` equivalent (optional)

**Analog:** `/home/coder/morimail/morimail/src/test/java/de/morisoft/morimail/PublicTypesDocumentThreadSafetyTest.java` (not excerpted; read it and copy for `HtmlImages` and `Result`). RESEARCH Pitfall 9 requires the Javadoc statement.

---

### `HtmlImagesTest.java`, `HtmlImagesDataUriTest.java` (tests, transform)

**Analog:** `/home/coder/morimail/morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/CampaignTest.java`, `cidPatternAgreesWithTheCore` (lines 426-457). Copy this pin shape for the helper's cid pattern and for the D-12 type-table pin: run snippets through the helper's pattern and through core `Mail.using("main").to(..).subject("s").html(..).inline(file, id).build()`:
```java
for (Map.Entry<String, Set<String>> entry : cases) {
    Set<String> found = new HashSet<>();
    Matcher matcher = CID_REFERENCE.matcher(entry.getKey());
    while (matcher.find()) { if (!matcher.group(1).isEmpty()) { found.add(matcher.group(1)); } }
    assertThat(found).as(entry.getKey()).isEqualTo(entry.getValue());
    Mail.Builder builder = Mail.using("main").to("anna@example.org").subject("s").html(entry.getKey());
    for (String id : entry.getValue()) { builder.inline(root.resolve(id + ".png"), id); }
    builder.build();
}
```
The core pattern field is private, so pin by behaviour, never by reflection. For the type pin, build an `Attachment` with `contentType == null` (core resolves it when null) and compare with the helper's resolved type for png/jpg/jpeg/gif and one non-image; do not assert on `webp`/`svg`/`bmp` (machine dependent).

### `HtmlImagesDownloadTest.java` (test, request-response)

No tracked WireMock-with-`@WireMockTest` file was read for this map. Existing WireMock users: `morimail/src/test/java/de/morisoft/morimail/graph/GraphErrorMappingTest.java` and `SendThroughGraphTest.java` (planner: read one for the `@WireMockTest` / `WireMockRuntimeInfo` shape). Cases from RESEARCH: 2xx, 404 (Invalid), 500/429 (Transient), redirect, non-image Content-Type, 3 MiB and 3 MiB+1 with and without Content-Length, stalled body with a 1 s package-private timeout.

## Shared Patterns

### Dependency rule (D-01/D-02)
**Source:** `morimail/.../ImportRulesTest.java` pattern (above).
**Apply to:** `ModuleRulesTest`, `morimail-html/pom.xml`. Main code imports `java.*` and `de.morisoft.morimail.*` only; `morimail` never mentions `morimail-html`.

### Exceptions
**Source:** `InvalidMailException`, `TransientMailException` in `morimail/src/main/java/de/morisoft/morimail/` (public ctors `(String)` and `(String, Throwable)`).
**Apply to:** all `HtmlImages` failure paths. Invalid = template wrong, Transient = retry may help (D-13).

### Logging
**Source:** `GraphTransport.java` line 52: `System.getLogger(X.class.getName())`.
**Apply to:** `HtmlImages`. Remote URLs at DEBUG only; never log bytes or base64.

### Copied-pattern pinning
**Source:** `Mail.java` line 47 comment "The serial mail sample copies this pattern (Campaign.CID_REFERENCE); keep both equal." plus `CampaignTest.cidPatternAgreesWithTheCore`.
**Apply to:** the cid pattern and the 4-entry type table copied into `HtmlImages`. Per D-01 do not edit `Mail.java`, even to extend that comment.

## No Analog Found

| File | Role | Data Flow | Reason |
|------|------|-----------|--------|
| `HtmlImages` regex splice, body-deadline download, URI/path containment, `data:` parsing | utility | transform / download | No such code exists in the repo; use `07-RESEARCH.md` Patterns 1-4 (prototype-tested) |
| `package-info.java` | config | n/a | Core has none; optional |
| Release-profile test-phase unbinding in `morimail-html/pom.xml` | config | n/a | New technique; use RESEARCH "Module wiring" (tested in a scratch copy) |

## Metadata

**Analog search scope:** whole tracked tree (`git ls-files`), poms, `morimail` main/test, sample main/test, CI workflow, docs/architecture.md.
**Files read:** about 8 (poms, ImportRulesTest, SendThroughRecordingTest, targeted Mail.java / GraphTransport / CampaignTest / ci.yml ranges).
**Pattern extraction date:** 2026-11-23
