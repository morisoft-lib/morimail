# Phase 14: Live Findings and Gmail in the Serial-Mail Sample - Pattern Map

**Mapped:** 2026-12-05
**Files analyzed:** 17 (new or modified)
**Analogs found:** 17 / 17 (all paths below are git-tracked)

Sample module root: `morimail-sample-serial/` (`S`). Package dir: `S/src/main/java/de/morisoft/morimail/sample/`. Test dir: `S/src/test/java/de/morisoft/morimail/sample/`. Library gmail dir: `morimail/src/main/java/de/morisoft/morimail/gmail/`.

## File Classification

| New/Modified File | Role | Data Flow | Closest Analog | Match |
|---|---|---|---|---|
| `S/.../sample/AccountFile.java` (modify: Gmail keys, `requireGmail`, transport message) | model/config reader | transform | itself: `requireGraph`, SES branch | exact |
| `S/.../sample/SerialMail.java` (modify: `mailer(...)` Gmail branch, `gmailMailer`) | factory | request-response | itself: `sesMailer`, `unsetVariable` | exact |
| `S/.../sample/SendCommand.java` (modify: 500-row warning, mailbox check, transient-stop counter, help text) | controller/CLI | batch | itself: send loop, auth stop | exact |
| `S/example-campaign/account-gmail.properties` (new) | config | n/a | `S/example-campaign/account-ses.properties` | exact |
| `S/dev-account-gmail-sa.properties` (new) | config | n/a | `S/dev-account-ses.properties` | exact |
| `S/dev-account-gmail-rt.properties` (new) | config | n/a | `S/dev-account-ses.properties` | exact |
| `.env.sample` (modify only if a dev-file variable is missing) | config | n/a | Gmail block lines 102-204 | exact |
| `S/src/test/.../GmailEndToEndTest.java` (new) | test | request-response | `SesEndToEndTest.java` | exact |
| `S/src/test/.../AccountFileTest.java` (modify) | test | transform | itself (SES tests, lines 126-175) | exact |
| `S/src/test/.../PreflightTest.java` (modify: mailbox, 500-row warning) | test | batch | itself | exact |
| `S/src/test/.../SendCommandHelpTest.java` (modify) | test | transform | itself, `sendUsageNamesTheSesTransport` | exact |
| `S/src/test/.../FailureHandlingTest.java` (modify: 3-transient stop) | test | batch | itself | exact |
| `S/src/test/.../ExampleCampaignTest.java` (check whether it lists account files) | test | file-I/O | itself | role-match |
| `.planning/phases/14-.../14-LIVE-FINDINGS.md` (new, TEST-06) | doc | n/a | `.planning/milestones/v0.3.0-phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md` | exact |
| `morimail/.../gmail/GmailTransport.java` (modify, TEST-06 only: `failure(...)`, `MAX_MESSAGE_BYTES`, `validate` Bcc) | service | request-response | itself | exact |
| `morimail/src/test/.../gmail/GmailErrorMappingTest.java`, `GmailValidateTest.java` (modify with TEST-06) | test | request-response | themselves | exact |
| `docs/architecture.md` Gmail lines (TEST-06 corrections only) | doc | n/a | existing "unconfirmed defaults" text | role-match |

## Pattern Assignments

### `AccountFile.java` (model, transform)

Analog: itself. `clientId` already exists as a record component (Graph); Gmail refresh-token mode reuses it. New components needed: `keyFile`, `mailbox`, `clientSecretEnv`, `refreshTokenEnv` (append to the record, extend `@param` Javadoc, extend the constructor call).

Constructor call to extend (lines 82-93):
```java
AccountFile account = new AccountFile(id, transport == null ? "graph" : transport,
        value(properties, "tenantId", env, name, problems),
        value(properties, "clientId", env, name, problems),
        ...
        value(properties, "sessionTokenEnv", env, name, problems));
boolean unresolved = problems.size() > before;
require(name, "account.id", account.id, problems);
```

Transport branch to extend with `gmail` (lines 95-107):
```java
if (account.transport.equals("ses")) {
    require(name, "from", account.from, problems);
    require(name, "region", account.region, problems);
    ...
} else if (account.transport.equals("graph")) {
    requireGraph(name, account, problems);
} else {
    require(name, "from", account.from, problems);
    problems.add(name + ": key 'transport' must be graph or ses");
}
```
Change the last message to list `graph, ses or gmail` and update the two `AccountFileTest` assertions (lines 162, 165, 175).

Mixed/missing-mode rule to mirror in `requireGmail` (lines 110-125, `requireGraph`):
```java
boolean hasSecret = account.secretEnv != null;
if (hasSecret && (hasPath || hasPasswordEnv)) {
    problems.add(name + ": use either certificate.path with certificate.passwordEnv, "
            + "or secretEnv, not both");
} else if (!hasSecret && !hasPath && !hasPasswordEnv) {
    problems.add(name + ": no credential: set ...");
} else if (!hasSecret && hasPath != hasPasswordEnv) {
    problems.add(name + ": certificate.path and certificate.passwordEnv must be set together");
}
```
For Gmail: service-account = `keyFile` (+ optional `mailbox`); refresh-token = `clientId` + `clientSecretEnv` + `refreshTokenEnv`. Both sets present, none present, or a partial refresh-token set each add one message naming keys only. Always `require(name, "from", ...)` and `account.id`. Note `mailbox` alone (no `keyFile`) belongs to the "mixed" or "no credential" case; decide in the plan. Messages use `name + ": ..."`, never a value.

Keep `value(...)` unchanged: it already expands `${NAME}` and nulls blanks.

### `SerialMail.java` (factory, request-response)

Analog: itself. Current signature `mailer(account, env, authority, graphBaseUrl, sesBaseUrl)` (lines 75-100). Add a Gmail base URL and a token-endpoint URI parameter; update callers `realMailer` (line 65: `mailer(account, System::getenv, AUTHORITY, GRAPH_BASE_URL, null)`), `SesEndToEndTest.factory`, `GraphEndToEndTest.factory` and any other test caller (grep `SerialMail.mailer(`).

Branch pattern (lines 77-79) and builder pattern (lines 102-123):
```java
if ("ses".equals(account.transport())) {
    return sesMailer(account, env, sesBaseUrl);
}
...
private static Mailer sesMailer(AccountFile account, Function<String, String> env, String baseUrl) {
    String secret = env.apply(account.secretAccessKeyEnv());
    if (secret == null || secret.isEmpty()) {
        throw unsetVariable("secretAccessKeyEnv", account.secretAccessKeyEnv(), "secret");
    }
    MailAccount.Builder builder = MailAccount.builder(account.id())
            .transport("ses")
            .option("region", account.region());
    ...
    if (baseUrl != null) {
        builder.option("baseUrl", baseUrl);
    }
    return Mailer.of(builder.build());
}
```
Gmail: `.transport("gmail").auth(credentials)`, `baseUrl` option only when non-null (null lets `GmailTransportProvider` use its default host). Credentials: `GoogleCredentials.withServiceAccountKeyFile(path, subject)` (subject = `mailbox` or `from`) or `GoogleCredentials.withRefreshToken(clientId, secret, token)`; apply `.tokenEndpoint(uri)` when the test URI is non-null (`GoogleCredentials.java:263`, https or loopback http only).

Unset variable messages reuse `unsetVariable(key, value, holds)` (lines 129-135) for `clientSecretEnv` ("client secret") and `refreshTokenEnv` ("refresh token").

Key file errors: copy `certificateCredentials` (lines 141-158): catch `InvalidPathException`, check `Files.isRegularFile`, catch `IllegalArgumentException`, and throw fixed-text `IllegalStateException("keyFile: ...")`. Do not forward the library message, because `GoogleCredentials.withServiceAccountKeyFile` messages name the file path (`"service-account key file " + keyFile`), which is a value from `account.properties`. `SendCommand` turns the exception into `account: <message>` (SendCommand line 216).

### `SendCommand.java` (CLI, batch)

Analog: itself.

Pre-flight pass where the mailbox check and the 500-row warning go (lines 190-262). Existing warning channel: `List<String> warnings` printed as `err.println("warning: " + warning)` at the end of pre-flight (lines 241, 258-260). Add the 500-row warning there; it only applies when `account.transport()` is `gmail`, counts rows after `--limit` minus rows `journal.isAccepted(Journal.key(id, email))`, and must be computed after `Journal.open`. Mailbox mismatch (D-01, exit 2) goes in `problems`, not warnings; compare addresses case-insensitively, display name ignored (parse the address part of `from`).

`mailer.validate` loop (lines 221-237) already reports Gmail limits; nothing to add there.

Auth stop output shape (lines 109-117) to copy for the transient stop:
```java
} catch (SenderRejectedException | AuthRequiredException e) {
    journal.append(key, email, "failed", e);
    failed++;
    out.println(prefix + " failed: " + describe(e));
    err.println("Stopped: " + describe(e));
    out.println(counts(accepted, skipped, failed));
    out.flush();
    err.flush();
    return 3;
```
Exhausted-transient branch where D-03's counter increments (lines 118-124):
```java
} catch (TransientMailException e) {
    if (attempt == MAX_ATTEMPTS) {
        journal.append(key, email, "failed", e);
        failed++;
        out.println(prefix + " failed: " + describe(e));
        break;
    }
```
Plan: add `int transientRows = 0;` next to `accepted/skipped/failed` (lines 82-85); increment in this branch and, when it reaches 3, print `err.println("Stopped: ...")` (name the rule, 3 rows in a row, no addresses), the counts line, flush, `return 3`. Reset to 0 after `accepted++` (line 106) and in the permanent `catch (MailException e)` branch (lines 133-138). The journal-skip `continue` (line 92-96) neither counts nor resets. Add a named constant next to `MAX_ATTEMPTS` (line 100-101 style: Javadoc'd `static final int`).

Help text: extend `footer` entries (lines 41-52, exit codes sentence must say exit 3 also covers "3 rows in a row that failed transiently") and the `--account` option description (lines 70-73, "With transport=ses it sends through Amazon SES; without a transport key it sends through Microsoft Graph.") to mention `transport=gmail`.

### Example and dev account files (config)

Analog for `S/example-campaign/account-gmail.properties`: `S/example-campaign/account-ses.properties`:
```
# An example Amazon SES account for the serial-mail sample (transport=ses).
# Every value is an example: ... never a real key or address.
# Secrets are never written here; the keys ending in Env name environment variables.
account.id=ses-main
transport=ses
from=newsletter@example.com
region=eu-central-1
accessKeyId=AKIAIOSFODNN7EXAMPLE
secretAccessKeyEnv=MAIL_SES_SECRET_ACCESS_KEY
# sessionTokenEnv=MAIL_SES_SESSION_TOKEN
```
Gmail version: refresh-token mode live (`account.id`, `transport=gmail`, `from=newsletter@example.com`, `clientId=0000000000-example.apps.googleusercontent.com`, `clientSecretEnv=MAIL_GMAIL_CLIENT_SECRET`, `refreshTokenEnv=MAIL_GMAIL_REFRESH_TOKEN`), service-account keys (`keyFile`, `mailbox`) as `#` comments, plus a comment that mixing both modes fails.

Analog for the two dev files: `S/dev-account-ses.properties` (comment header pointing at `.env.sample`, `set -a; . ./.env; set +a`, `${NAME}` for values, `...Env=NAME` for secrets):
```
account.id=ses-dev
transport=ses
region=${MORIMAIL_DEV_SES_REGION}
accessKeyId=${MORIMAIL_DEV_SES_ACCESS_KEY_ID}
from=${MORIMAIL_DEV_SES_FROM}
secretAccessKeyEnv=MORIMAIL_DEV_SES_SECRET_ACCESS_KEY
```
- `dev-account-gmail-sa.properties`: `keyFile=${MORIMAIL_DEV_GMAIL_SA_KEY_FILE}`, `mailbox=${MORIMAIL_DEV_GMAIL_SA_SUBJECT}`, `from=${MORIMAIL_DEV_GMAIL_SA_SUBJECT}`. (`.env.sample` has no `..._SA_FROM`; reuse `SA_SUBJECT`, or omit `mailbox`, so no `.env.sample` change is needed.)
- `dev-account-gmail-rt.properties`: `clientId=${MORIMAIL_DEV_GMAIL_RT_CLIENT_ID}`, `from=${MORIMAIL_DEV_GMAIL_RT_FROM}`, `clientSecretEnv=MORIMAIL_DEV_GMAIL_RT_CLIENT_SECRET`, `refreshTokenEnv=MORIMAIL_DEV_GMAIL_RT_REFRESH_TOKEN`.

These existing variables are in `.env.sample` lines 123-186. Dev files hold only `${NAME}` references, no literal addresses. Check `ExampleCampaignTest.java` for any list of example files that needs the new one added.

### `GmailEndToEndTest.java` (test, request-response)

Analog: `SesEndToEndTest.java` (read in full). Copy:
- Class shell: `@WireMockTest`, `@TempDir Path root`, `@BeforeEach setUp(WireMockRuntimeInfo wm) { baseUrl = wm.getHttpBaseUrl(); }`.
- `factory(env)`: `a -> SerialMail.mailer(a, env::get, URI.create(baseUrl), baseUrl + "/v1.0", baseUrl)`; extend with the Gmail base URL and token endpoint (e.g. `URI.create(baseUrl + "/token")`).
- Stubs: `stubFor(post(urlEqualTo(SEND_PATH)).atPriority(5).willReturn(aResponse().withStatus(200)...))` with `SEND_PATH = "/upload/gmail/v1/users/me/messages/send?uploadType=media"` (`GmailTransport.SEND_PATH`) plus a token stub (`/token`, JSON `access_token`, `expires_in`).
- Tests to port one to one: example campaign sent once and rerun sends nothing (`first.outLines()` and `waits` assertions, `WireMock.getAllServeEvents()` empty on rerun); shipped example account sends (`runLimited(Path.of("example-campaign","account-gmail.properties"), ...)`); transient failure retried (`Scenario.STARTED` to `"recovered"`, 503 with `Retry-After: 7`, waits `[7s, 3s...]`); auth failure exits 3 (stub 403 for one recipient, `errLines()` is `"Stopped: " + message`, journal has no response text); missing/empty env variable is a pre-flight problem (`@ParameterizedTest @NullSource @ValueSource(strings = "")`, `assertPreflight`); hint test for a secret pasted into `clientSecretEnv`.
- New: three exhausted-transient rows in a row stop with exit 3 (stub 503 for all; waits recorded by `SampleFixtures.run`); a service-account run using a key generated in `@TempDir` (see `GoogleCredentials` key file tests for the JSON shape).
- `assertNoCredentials(run, journal)`: use distinctive placeholders for client secret, refresh token and private key (e.g. `Sentinel...`) and check `run.out()`, `run.err()` and the journal file.
- Wait values: the SES test expects `Duration.ofSeconds(3)` spacing at the default `--rate 20`; Gmail is the same.

Helpers to reuse from `SampleFixtures` (`run`, `writeAccount`, `writeCampaign`, `journalLines`, `THREE_ROWS`, `Run.out/err/outLines/errLines/exit`).

### Test modifications

- `AccountFileTest.java`: follow `sesFormIsEnough` (line 126), `missingSesKeyIsAProblem` (143, parameterised over keys), `unknownTransportStopsPreflightWithoutItsValue` (151), `transportValuesAreMatchedExactly` (172), `otherTransportKeysAreIgnored` (179), `problemsNeverEchoAValueFromTheFile` (252). Add Gmail equivalents: each mode accepted; both modes, no credential, partial refresh-token set; `from` missing; messages never echo values.
- `PreflightTest.java`: add the mailbox mismatch (exit 2, key named, no address in message) and 500-row warning cases; shape per `limitProblemOfEveryRowIsOneLine` (line 105).
- `SendCommandHelpTest.java`: copy `sendUsageNamesTheSesTransport` (line 30) with `transport=gmail`, "Gmail", and the new stop rule text.
- `FailureHandlingTest.java` / `GraphEndToEndTest.java` / `SesEndToEndTest.java`: D-03 requires naming any test changed. Grep for tests that have 3 or more consecutive rows failing transiently (4 attempts each) and would now exit 3 instead of 1.

### `14-LIVE-FINDINGS.md` (doc, TEST-06)

Analog: `.planning/milestones/v0.3.0-phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md`. Copy the structure: title, `Source:` paragraph (owner's `LiveGmailTest` run, recorded in `13-UAT.md` test 2), `Purpose:` (Phase 15 fills the live-status column), `## Outcome`, `## Status values` (live-confirmed / WireMock-only definitions), then tables:
- `## Error table` with columns `| Error row | Stub status | Category | Status | Evidence |` in the order of `GmailErrorMappingTest` rows (the `everyRowMapsToItsCategory` parameter source, line 143).
- `## Response headers` (`Retry-After`, reason and status identifiers) and `## Limits` (500 recipients, 998 subject, 36,700,160 bytes ladder, Bcc, `Message-ID`, inline nesting, non-ASCII names, blocked type) with `| Limit | Value | Status | Evidence |`.
- `## Live send cases` per mode, including From kept/rewritten/refused.
Evidence lines are sanitised (only `example.*` addresses, no IDs). D-05, D-06: every error row keeps its WireMock test.

### Gmail library, TEST-06 only (modify after live report)

`GmailTransport.java`:
- Error mapping: `failure(HttpResponse)` lines 187-216, the single place for category rules. `failedPrecondition` remap goes at line 211:
```java
if (status == 400 && ("failedPrecondition".equals(reason) || "FAILED_PRECONDITION".equals(code))) {
    return new SenderRejectedException(message);
}
```
  Update the class Javadoc list (lines 40-52) with any change.
- Size constant, line 69: `static final long MAX_MESSAGE_BYTES = 36_700_160L;` with the Javadoc citing the discovery document revision. Lower it to the largest accepted ladder step if live shows rejection below it; keep the "revision, read date" provenance wording.
- `validate` (lines 102-130): Bcc refusal (D-04) goes beside the recipient-count check, using the same style: `throw new InvalidMailException("...")` naming the field and the limit, never an address. `InvalidMailException` becomes pre-flight exit 2 via `mailer.validate` (permanent).
- `GoogleCredentials.TOKEN_ENDPOINT` (line 71) is the constant; `tokenEndpoint(URI)` at line 263 is the test hook the sample uses.
Tests to adjust: `GmailErrorMappingTest.everyRowMapsToItsCategory` (line 143), `GmailValidateTest`.

Deferred features LATER-06/07/08 get a re-open trigger in REQUIREMENTS.md or the findings file, not code.

## Shared Patterns

### Messages name keys, never values
**Source:** `AccountFile.java` `value()` lines 128-146 and `SerialMail.unsetVariable` lines 129-135.
**Apply to:** `AccountFile.requireGmail`, `SerialMail.gmailMailer`, mailbox check, `keyFile` errors.
```java
problems.add(name + ": key '" + key + "' uses " + match.group()
        + ", which is not set or is blank");
...
String message = key + ": the environment variable it names is not set or is empty";
if (!value.matches(AccountFile.VARIABLE_NAME)) {
    message += "; " + key + " names an environment variable, it does not hold the " + holds + " itself";
}
```

### Pre-flight exit 2 / run stop exit 3
**Source:** `SendCommand.java` lines 247-256 (pre-flight) and 109-117 (stop).
**Apply to:** mailbox mismatch (exit 2), transient-row stop (exit 3).
```java
err.println("Pre-flight failed with " + problems.size() + " problem(s); nothing was sent.");
return 2;
```

### Test assertions for no secret leakage and no-send pre-flight
**Source:** `SesEndToEndTest.assertNoCredentials` and `assertPreflight`.
**Apply to:** `GmailEndToEndTest`, any new Gmail pre-flight test (assert `WireMock.getAllServeEvents()` is empty and the journal does not exist).

### Public-repo hygiene
All new files use `example.com`/`example.org`, zero or obviously fake IDs (`0000000000-example.apps.googleusercontent.com`), distinctive `Sentinel...` strings for secrets, no real key material (generate the RSA key in `@TempDir`). Javadoc on new package-private and public members states thread safety where the type is public; the sample's types are package-private records and a final command class.

## No Analog Found

| File | Role | Data Flow | Reason |
|---|---|---|---|
| (none) | | | Every file has a Phase 11 SES analog. Two spots have no direct code analog: the 500-row warning counter (extend the existing `warnings` list in `SendCommand`) and the service-account key fixture for `GmailEndToEndTest` (look at how `morimail/src/test/java/de/morisoft/morimail/google/` tests build a key file, if present, before writing a new one). |

## Metadata

**Analog search scope:** `morimail-sample-serial/`, `morimail/src/main/java/de/morisoft/morimail/{gmail,google}`, `morimail/src/test/.../gmail`, `.env.sample`, Phase 11 milestone folder.
**Files scanned:** about 20 read or grepped.
**Pattern extraction date:** 2026-12-05
