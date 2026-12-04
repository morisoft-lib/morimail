# Phase 11: Live Findings and SES in the Serial-Mail Sample - Pattern Map

**Mapped:** 2026-12-01
**Files analyzed:** 12 (7 modified, 5 new)
**Analogs found:** 12 / 12

All analog paths are git-tracked (checked via `git ls-files` on the sample module and `.env.sample`).

## File Classification

| New/Modified File | Role | Data Flow | Closest Analog | Match |
|---|---|---|---|---|
| `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java` (modify) | model (record + parser) | transform / file-I/O | itself (extend) | exact |
| `.../sample/SerialMail.java` (modify) | factory / CLI | request-response | itself (`mailer(...)`, `unsetVariable`) | exact |
| `.../sample/SendCommand.java` (probably no change) | CLI command | batch | itself, lines ~160-225 (pre-flight) | exact |
| `morimail-sample-serial/src/test/java/.../SesEndToEndTest.java` (new) | test | request-response over WireMock | `GraphEndToEndTest.java` | exact |
| `.../AccountFileTest.java` (modify) | test | transform | itself | exact |
| `.../PreflightTest.java` (modify) | test | batch | itself | exact |
| `.../SampleFixtures.java` (maybe add an SES account constant) | test util | - | `SampleFixtures.ACCOUNT` | exact |
| `morimail-sample-serial/example-campaign/account-ses.properties` (new) | config | - | `example-campaign/account.properties` | exact |
| `morimail-sample-serial/dev-account-ses.properties` (new) | config | - | `dev-account-secret.properties` | exact |
| `.env.sample` (modify, root) | config | - | its own Entra section | exact |
| `.planning/phases/11-.../11-LIVE-FINDINGS.md` (new) | doc | - | `10-UAT.md` evidence plus `10-VERIFICATION.md` error-table rows | role-match |
| `.planning/REQUIREMENTS.md` (SES-07) and `ROADMAP.md` (Phase 10, criterion 4) (modify) | doc | - | wording edit, no analog needed | - |

## Pattern Assignments

### `AccountFile.java` (record, transform)

**Analog:** itself. Today it is a 7-component record, and `read(...)` branches nowhere.

**Current shape to extend** (lines 24-26, 58-84). Add components `transport`, `region`, `accessKeyId`, `secretAccessKeyEnv`, `sessionTokenEnv`. Every value goes through `value(...)`, which does the `${NAME}` expansion and treats blank as null:
```java
record AccountFile(String id, String tenantId, String clientId, String from,
        String certificatePath, String certificatePasswordEnv, String secretEnv) {
...
AccountFile account = new AccountFile(
        value(properties, "account.id", env, name, problems),
        value(properties, "tenantId", env, name, problems),
        ...
        value(properties, "secretEnv", env, name, problems));
boolean unresolved = problems.size() > before;
require(name, "account.id", account.id, problems);
...
return unresolved ? null : account;
```

**Core pattern for the new branch.** Read `transport` first. A null value means `graph`. Run the shared `require` for `account.id` and `from`, then branch:
```java
// graph: require tenantId, clientId, then the existing hasPath/hasPasswordEnv/hasSecret block (lines 74-84)
// ses:   require region, accessKeyId, secretAccessKeyEnv   (sessionTokenEnv optional)
// other: problems.add(name + ": key 'transport' must be 'graph' or 'ses'");   // names key and allowed values, no value echoed
```
D-08: ignore the other transport's keys. Do not add a check that rejects them. The existing `require(...)` helper (lines 114-118) already gives the message `"<file>: missing key '<key>'"`.

Note on D-06: the message must name the key and the allowed values. Echoing the bad value is allowed only if the project treats it as non-secret. The existing rule says "names a key, never a value", so keep it value-free.

**Javadoc:** the record's `@param` list is documented per component. Add one `@param` per new component, in the same style (`key {@code secretAccessKeyEnv}, the name of an environment variable, or null`).

---

### `SerialMail.java` (factory, request-response)

**Analog:** itself, `mailer(...)` (lines 71-95) and `unsetVariable(...)` (lines 101-107).

**Signature to change.** `realMailer` passes `GRAPH_BASE_URL`. Add `SES_BASE_URL` as a parameter next to it. A real run uses null, so the SES provider derives the regional endpoint. Tests pass the WireMock URL:
```java
static Mailer realMailer(AccountFile account) {
    return mailer(account, System::getenv, AUTHORITY, GRAPH_BASE_URL);   // add , null for the SES base URL
}
static Mailer mailer(AccountFile account, Function<String, String> env, URI authority, String graphBaseUrl)
```
The existing callers are `GraphEndToEndTest.factory` (line 76) and any other test calling `SerialMail.mailer(...)`. Run `grep -rn "SerialMail.mailer" morimail-sample-serial/src/test` to find them. They must be updated with the new parameter.

**Env lookup and error pattern to copy** (lines 73-78). Use `unsetVariable("secretAccessKeyEnv", account.secretAccessKeyEnv(), "secret")`, so the "names an environment variable, it does not hold the secret itself" hint comes for free. For the session token, use `"session token"` as `holds`. It is optional: only when `sessionTokenEnv` is set and the variable is unset or empty does it throw (D-09).
```java
String secret = env.apply(account.secretEnv());
if (secret == null || secret.isEmpty()) {
    throw unsetVariable("secretEnv", account.secretEnv(), "secret");
}
```

**Account build.** Graph uses `.transport("graph").auth(...).option("baseUrl", ...)`. The SES branch has no `auth(...)` (the provider rejects a token provider):
```java
MailAccount.builder(account.id()).transport("ses")
    .option("region", account.region())
    .option("accessKeyId", account.accessKeyId())
    .option("secretAccessKey", secret)
    // .option("sessionToken", token)   only when sessionTokenEnv is set
    // .option("baseUrl", sesBaseUrl)   only when not null
    .build();
return Mailer.of(mailAccount);
```
Option names are fixed in `SesTransportProvider.create` (switch at lines 76-105): `region`, `accessKeyId`, `secretAccessKey`, `sessionToken`, `baseUrl`. Anything else throws `IllegalArgumentException` and the message never contains the value. The provider's `baseUrl` must be an https URL, with http allowed only for localhost, which WireMock's `http://localhost:port` satisfies.

**Error handling.** `SendCommand` already catches `IllegalStateException | IllegalArgumentException` from the factory and reports `account: <message>` (lines ~190-196). No change is needed there. D-10 is also already covered: `mailer.validate(...)` runs for every built mail (lines ~198-214).

Keep Rule 0: branch with an `if (account.transport...)` inside `mailer(...)`, or extract two private methods. Do not add a class hierarchy.

---

### `SesEndToEndTest.java` (test, request-response over WireMock)

**Analog:** `morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java`.

**Skeleton to copy** (lines 44-83, 118-203, 216-243). Everything is already package-private and reusable:
```java
@WireMockTest
class SesEndToEndTest {
    @TempDir Path root;
    private String baseUrl;
    @BeforeEach void setUp(WireMockRuntimeInfo wm) { baseUrl = wm.getHttpBaseUrl(); }   // no key store needed

    private Function<AccountFile, Mailer> factory(Map<String, String> env) {
        return a -> SerialMail.mailer(a, env::get, URI.create(baseUrl), baseUrl + "/v1.0" /*graph*/, baseUrl /*ses*/);
    }
```
Run helpers, to be reused unchanged: `SampleFixtures.run(factory, waits, args)`, `SampleFixtures.writeAccount(root, text)` (writes `root/account.properties`), `SampleFixtures.journalLines(path)`, and `SampleFixtures.Run` with `exit()`, `out()`, `err()`, `outLines()`, `errLines()`.

**Args and the rerun assertion** (GraphEndToEndTest lines 124-141, 188-203): `send --account <file> --campaign example-campaign --journal <journal>`. The first run prints `[n/5] <addr> accepted` ... `accepted 5, skipped 0, failed 0`, and the waits are 4 x `Duration.ofSeconds(3)` (the default rate of 20 per minute). A rerun with `WireMock.resetAllRequests()` prints `skipped (journal)` and makes no HTTP request: `assertThat(WireMock.getAllServeEvents()).isEmpty()`.

**SES stub shapes.** These come from the library's SES tests, `morimail/src/test/java/de/morisoft/morimail/ses/`. The path is `/v2/email/outbound-emails`. `SesTransport.SEND_PATH` is package-private in another module, so use the literal string in the sample test.
- Success (`SesAccountTest` lines 83-84, `SesRequestTest` line 64):
```java
stubFor(post(urlEqualTo("/v2/email/outbound-emails")).willReturn(aResponse().withStatus(200)
    .withBody("{\"MessageId\":\"0000000000000000-00000000-0000-0000-0000-000000000000-000000\"}")));
```
- Error (`SesErrorMappingTest` lines 62-68): the error type travels in the header `x-amzn-ErrorType`, with a `{}` body:
```java
aResponse().withStatus(403).withHeader("x-amzn-ErrorType", "InvalidSignatureException").withBody("{}")
```
  Add `.withHeader("x-amzn-RequestId", "00000000-0000-0000-0000-000000000000")` to get a request id in the message. Without it the message shows `request-id -`.
- Transient with wait (`SesErrorMappingTest` lines 210, 222): `typed(400, "ThrottlingException").withHeader("Retry-After", "7")` or an untyped `503` with `Retry-After`.
- Expected library message form: `"SES SendEmail failed: HTTP 403, code InvalidSignatureException, request-id -"`.

**Retry test (D-14).** `SendCommand` retries `TransientMailException` (line ~389) and waits `retryAfter` or `DEFAULT_RETRY_WAIT` (30 s), capped at `MAX_RETRY_WAIT` and never below the spacing. Use WireMock scenarios, or a stub with `.inScenario(...)`, to return 503 first and then 200. Assert on the recorded `waits` list (the sleep is injected, so there is no real delay). Check the exact retry limit in `SendCommand` lines ~380-410 before asserting counts. This is a read-only note for the planner, and `FailureHandlingTest.java` is the closer analog for the retry assertions.

**Auth stop (exit 3).** Copy `aRejectedMailboxStopsTheRunWithExitThree` (lines 244-end): a priority-1 stub on the third recipient, asserting `run.exit() == 3`, `out` has the `[3/5] ... failed: AuthRequiredException: ` line, the `Stopped: ...` line is on stderr, and the journal has 3 lines with `errorClass`. Change the class name to `AuthRequiredException`. `SenderRejectedException` is for a different type (`AccessDeniedException`).

**No-secret assertion (D-14, specifics).** Use `test-secret` and `test-session-token+/=`. Search `run.out()`, `run.err()` and `Files.readString(journal)`. Follow the style of lines 230-243: `assertThat(run.err()).doesNotContain(...)`.

**Header check for SigV4.** The sent requests contain `Authorization: AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/...` and `x-amz-security-token`. Assert with `findAll(postRequestedFor(urlEqualTo(...)))` and `getHeader("x-amz-security-token")` (checking the exact header name in `SesTransport` first).

**Pre-flight cases for the SES account file** (use the `assertPreflight` helper at lines 210-221, and `runLimited` at 203-208). Copy these, parameterised for `secretAccessKeyEnv`:
- `missingSecretIsAPreflightProblem` (lines 273-286): `@NullSource @ValueSource(strings = "")`, expecting `"account: secretAccessKeyEnv: the environment variable it names is not set or is empty"`.
- `secretValueInSecretEnvGetsAHint` (lines 288-299): the `; secretAccessKeyEnv names an environment variable, it does not hold the secret itself` suffix, and the sentinel must be absent from the output.
- The same for `sessionTokenEnv`.

**Graph without `transport`:** `GraphEndToEndTest` already runs `CERT_ACCOUNT` with no `transport` key, so the unchanged-behaviour assertion exists. Per D-14, add an assertion only if the SES change touches it. An `AccountFileTest` assertion `read(...).transport()` is `graph` or null (the planner decides whether to normalise to `"graph"` in the record) is cheap.

---

### `AccountFileTest.java` and `PreflightTest.java` (modify)

**Analog:** themselves (312 and 389 lines). Before writing, read the existing test method shapes with `grep -n "void " <file>` and copy the closest one. For `AccountFileTest`, the cases are: transport absent means graph, `ses` with all keys, `ses` with each key missing (`missing key 'region'`), an invalid `transport` value, and other-transport keys ignored (D-08, including the `secretEnv` typo that still reports `missing key 'secretAccessKeyEnv'`). The `${NAME}` expansion test for `accessKeyId=${MORIMAIL_DEV_SES_ACCESS_KEY_ID}` follows the existing expansion tests. `PreflightTest` gets one case per D-09 and D-10 (an SES limit violation reported by `mailer.validate`, for example more than 50 recipients cannot occur with one `to`, so use a long attachment name over 255 characters or an oversized total, whichever `SesValidateTest` in the library uses).

---

### Config files (new)

**`example-campaign/account-ses.properties`.** Analog `example-campaign/account.properties` (comment header, then keys):
```properties
# An example account for the serial-mail sample.
# Every value is an example: example.com addresses and all-zero GUIDs, never a real tenant.
# Secrets are never written here; the keys ending in Env name environment variables.
```
Adapt to: `transport=ses`, `account.id=ses-main`, `from=newsletter@example.com`, `region=eu-central-1`, `accessKeyId=AKIAIOSFODNN7EXAMPLE`, `secretAccessKeyEnv=MAIL_SES_SECRET_ACCESS_KEY`, and a commented `# sessionTokenEnv=MAIL_SES_SESSION_TOKEN` (for temporary credentials). Check that `ExampleCampaignTest.java` does not enumerate the files in `example-campaign/` before adding a file there.

**`dev-account-ses.properties`.** Analog `dev-account-secret.properties`: the same comment block (swap the Entra wording for SES), then:
```properties
account.id=ses-dev
transport=ses
region=${MORIMAIL_DEV_SES_REGION}
accessKeyId=${MORIMAIL_DEV_SES_ACCESS_KEY_ID}
from=${MORIMAIL_DEV_SES_FROM}
secretAccessKeyEnv=MORIMAIL_DEV_SES_SECRET_ACCESS_KEY
sessionTokenEnv=MORIMAIL_DEV_SES_SESSION_TOKEN
```
Caveat: an empty `MORIMAIL_DEV_SES_SESSION_TOKEN` is "set but empty". Per D-09, a named variable that is unset or empty fails pre-flight. The planner must decide: either document that the line has to be removed when no token is used, or treat an empty session-token variable as "no token" (this is a conflict between D-09 and the optional nature of `sessionTokenEnv`, so flag it and recommend: an empty or unset `sessionTokenEnv` variable fails only when the key is present in the file, and the dev file therefore ships the key commented out).

**`.env.sample`.** Analog: its own Entra section. Pattern per variable is a comment hint (console path), then `NAME=example`, a blank line between entries, and a header paragraph about who reads the file. Add an SES section naming every variable `LiveSesTest` reads (list in `LiveSesTest` Javadoc lines 38-49): `MORIMAIL_DEV_SES_REGION`, `_ACCESS_KEY_ID`, `_SECRET_ACCESS_KEY`, `_SESSION_TOKEN` (optional), `_FROM`, `_TO`, `_UNVERIFIED_FROM` (optional), `_SIZE_PROBE` (optional, any value enables the 30 MB probe). Also update the header paragraph (lines 6-9) that says only the certificate or secret dev files are read by the sample. Examples: `AKIAIOSFODNN7EXAMPLE`, `example.com` and `example.org`, region `eu-central-1`. Note `.env` itself is git-ignored and `.env.sample` is tracked.

---

### `11-LIVE-FINDINGS.md` (doc)

**Analog:** `10-UAT.md` (frontmatter and the `evidence:` blocks) and the error-table rows in `10-VERIFICATION.md` (read it for the row list). One table row per error-table row and limit: `Row | Status (live-confirmed or WireMock-only) | Evidence`. Evidence from 10-UAT.md test 1:
- live-confirmed: plain, umlaut, PDF and inline sends accepted; wrong secret gives 403 `InvalidSignatureException` and `AuthRequiredException`; unverified sender gives 400 `MessageRejected` and `PermanentMailException`; `x-amzn-RequestId` read (request id present); 29,980,000 bytes accepted after about 1 s; the inline image renders via bare cid.
- WireMock-only (D-02): `SignatureDoesNotMatch`, `ThrottlingException`, `TooManyRequestsException`, `LimitExceededException`, `AccessDeniedException`, `MailFromDomainNotVerifiedException`, sending paused, account suspended, and the 40,000,000-byte boundary.
- Mention decision A3 (unknown 401/403 maps to auth-required) as owner-decided, with the D-04 wording follow-up.

**D-04 wording edits.** The current SES-07 text (REQUIREMENTS.md line 25) says "`MessageRejected` and other 4xx are permanent". Add that an unknown 401 or 403 is auth-required. Do the same for ROADMAP.md Phase 10 criterion 4. Wording only.

---

## Shared Patterns

### No secret or value in any message
**Source:** `SerialMail.unsetVariable` (lines 101-107) and `AccountFile.value` (lines 98-111): messages name file, key and variable, never a value.
**Apply to:** every new problem string in `AccountFile` and `SerialMail`, and every new test, which asserts the sentinel is absent from `out`, `err` and the journal.

### Pre-flight reporting
**Source:** `SendCommand` lines ~189-196: the factory's `IllegalStateException`/`IllegalArgumentException` becomes `account: <message>`, then `Pre-flight failed with N problem(s); nothing was sent.` and exit 2 (asserted in `GraphEndToEndTest.assertPreflight`).
**Apply to:** missing env variable, bad region, and an invalid `transport` value from the provider path.

### Env injection in tests
**Source:** `SampleFixtures.run(factory, waits, args)` plus the `Map.of(...)::get` lambda in `GraphEndToEndTest.factory`.
**Apply to:** `SesEndToEndTest`, and any new `PreflightTest` case that builds a real SES mailer.

### Public repo hygiene
Only `AKIAIOSFODNN7EXAMPLE`, account `123456789012`, `example.com`/`example.org`, zero GUIDs, `test-secret` and `test-session-token+/=`.

## No Analog Found

None. The nearest thing to a gap is the retry-then-succeed test (a WireMock scenario). Check `FailureHandlingTest.java` for how the sample's existing tests produce a transient failure and borrow from it.

## Metadata

**Analog search scope:** `morimail-sample-serial/` (main, test, config), `morimail/src/main/.../ses/`, `morimail/src/test/.../ses/`, `LiveSesTest.java`, root `.env.sample`, `10-UAT.md`, REQUIREMENTS.md.
**Files read in full or in relevant ranges:** AccountFile, SerialMail, GraphEndToEndTest, SampleFixtures, SendCommand (pre-flight and retry parts), SesErrorMappingTest (head), dev and example properties, `.env.sample`.
**Not read (planner should read before editing):** AccountFileTest, PreflightTest, FailureHandlingTest, ExampleCampaignTest, 10-VERIFICATION.md.
**Pattern extraction date:** 2026-12-01
