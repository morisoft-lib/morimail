---
phase: 10-ses-transport
plan: 01
subsystem: transport
tags: [ses, sigv4, aws, jdk-crypto, wiremock, import-rules]

requires:
  - phase: 09
    provides: TransportProvider / MailTransport extension point, built-in list, Graph transport as the model
provides:
  - "SigV4: AWS Signature V4 as one static function on JDK crypto with an injected Instant"
  - "SesTransportProvider (public, id ses): option rules region, accessKeyId, secretAccessKey, sessionToken, baseUrl; key-only messages"
  - "SesTransport: signed SendEmail POST over an HTTP/1.1 client, endpoint and Host normalisation"
  - "ses registered in BuiltInTransports; ImportRulesTest generalised over graph, entra and ses"
affects: [10-02 body and SES limits, 10-03 error table, 10-04 live test and phase gate]

plan_head_before: df21a7e96d0dd893e39b0a7b3d3ac6b3f64c24e2
plan_head_after: b4086e98730a73769598262c766da0225e100428

actuals:
  tokens: 11000   # chars/4 over the added lines of the two task commits (44,090 chars)
  tasks: 3
  commits: 2      # measured: git rev-list --count df21a7e..b4086e9

tech-stack:
  added: []
  patterns:
    - "Signer as a static function with injected time; the same byte[] is hashed and posted"
    - "Credentials as opaque account options, no TokenProvider for AWS"
    - "Import rule as one loop over the separate transport packages"

key-files:
  created:
    - morimail/src/main/java/de/morisoft/morimail/ses/SigV4.java
    - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
    - morimail/src/main/java/de/morisoft/morimail/ses/SesTransportProvider.java
    - morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java
    - morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java
    - morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java
  modified:
    - morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java
    - morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java
    - morimail/src/test/java/de/morisoft/morimail/TransportRegistryTest.java

key-decisions:
  - "SesTransport.validate is empty after this plan; 10-02 Task 2 fills it with the SES limits (SES-06)"
  - "A non-2xx answer is a PermanentMailException with the status only until 10-03 Task 1 adds the error table (SES-07)"
  - "Account-build tests live in SesAccountTest (not SesOptionsTest) because SES-02 says the failure appears at MailAccount build"
  - "Region is checked with the plain pattern [a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}; FIPS and dual-stack hosts go through baseUrl"
  - "HttpClient is HTTP/1.1, 10 s connect timeout, Redirect.NEVER, 30 s request timeout; each send signs with Instant.now() and caches nothing"

requirements-completed: [SIGV-01, SIGV-02, SIGV-03, SES-01, SES-02, SES-09]

coverage:
  - id: D1
    description: "SigV4 reproduces the five known-answer vectors; a blank or missing token adds no header"
    requirement: "SIGV-01"
    verification:
      - kind: unit
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java (8 tests)"
        status: pass
    human_judgment: false
  - id: D2
    description: "One plain text mail reaches WireMock as one signed SendEmail POST; the signature recomputed from the received Host, date and bytes matches; the session token is sent and signed; default ports are dropped"
    requirement: "SIGV-03"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java (7 tests)"
        status: pass
    human_judgment: false
  - id: D3
    description: "ses resolves from the built-in list; every bad option fails at account build naming the key, never the value; one send through Mailer"
    requirement: "SES-02"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java (31 tests); TransportRegistryTest (16 tests)"
        status: pass
    human_judgment: false
  - id: D4
    description: "ImportRulesTest covers graph, entra and ses and was seen red twice"
    requirement: "SES-09"
    verification:
      - kind: unit
        ref: "morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java#coreImportsOnlyTheJdkAndKeepsTransportPackagesApart"
        status: pass
    human_judgment: false
  - id: D5
    description: "The signer's JDK crypto and the new public type's Javadoc run on Temurin 17 CI"
    verification: []
    human_judgment: true
    rationale: "Only JDK 21 is installed locally; the owner confirmed the Temurin 17 CI run of the pushed commits (Task 3)"

duration: 35min
completed: 2026-11-30
status: complete
---

# Phase 10 Plan 01: A signed SES send end to end, registered as the built-in `ses` Summary

**AWS Signature V4 on JDK crypto (five known-answer vectors plus a wire recompute) signs a SendEmail POST over HTTP/1.1 to a fake SES endpoint, and `ses` is a built-in transport that builds from account options alone with key-only failure messages.**

## Performance

- **Duration:** about 35 min (approximate; the start time was not recorded to the second)
- **Tasks:** 3 (2 committed, 1 owner checkpoint)
- **Files:** 6 created, 3 modified
- **Commits:** 2 task commits (`e4728d3`, `b4086e9`), measured from the plan ledger `df21a7e..b4086e9`
- **Test count:** the morimail module went from 374 to 422 tests (+48: `SigV4Test` 8, `SesRequestTest` 7, `SesAccountTest` 31, `TransportRegistryTest` 2); the sample module has 71 and morimail-html 179, unchanged

## Accomplishments

- `SigV4` reproduces the AWS test-suite cases get-vanilla, post-x-www-form-urlencoded and post-sts-header-before and the two SES-shaped vectors (eu-central-1, service `ses`, JSON body, with and without a session token) on the first run, using `javax.crypto.Mac`, `MessageDigest` and `HexFormat` only. Blank, empty or null tokens add no header and give the no-token signature.
- The tracer: a plain text mail through `new SesTransportProvider().create(options, null)` reaches WireMock as exactly one POST to `/v2/email/outbound-emails`. The body has `FromEmailAddress`, `Destination.ToAddresses`, `Content.Simple.Subject` and `Body.Text`, each with Data and Charset UTF-8. The `Authorization` header equals `SigV4.sign` recomputed from the received `Host` (`localhost:<port>`), `X-Amz-Date` and body bytes.
- `SesTransport.endpointOf` drops an explicit default port (https 443, http 80) and keeps others; `hostOf` returns host or host:port to match.
- `ses` is in `BuiltInTransports` (graph, ses, in that order); an external provider with id `ses` fails as a duplicate of the built-in; the unknown-id message ends `Available: graph, recording, ses`.
- `SesTransportProvider` option rules are covered at `MailAccount.build()`: a missing key, an unknown key, a non-String value, a malformed region, a bad `baseUrl`, a blank or non-printable key id, secret or token, and a non-null `TokenProvider` all fail naming the key and never the value. A blank `sessionToken` counts as absent. `toString` of the transport holds no credential.
- `ImportRulesTest` is one loop over graph, entra and ses with a non-empty file list assertion per package.

## AWS documentation fetch (Task 1 step 1)

Fetched on **2026-11-30** with `curl` (WebFetch is not available to the executor); both pages returned HTTP 200.

- **IAM, Create a signed AWS API request** (`https://docs.aws.amazon.com/IAM/latest/UserGuide/create-signed-request.html`): confirmed. Canonical request is method, canonical URI, canonical query string, canonical headers, signed headers, hashed payload, joined by LF. Content-Type is signed when present, host is always signed, `x-amz-security-token` goes into the canonical headers. Key chain is `HMAC("AWS4"+secret, date)`, region, service, `aws4_request`. String to sign is `AWS4-HMAC-SHA256`, amz date, scope, hex hash of the canonical request.
- **SES v2 SendEmail** (`https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html`): confirmed. Request line `POST /v2/email/outbound-emails` with `Content-type: application/json`. Body keys `FromEmailAddress`, `Destination.ToAddresses`, `Content.Simple.Subject` and `Body.Text/Html` with `Data` and `Charset`, and `ReplyToAddresses`.

### Differences from the AWS documentation

None. Both pages match 10-RESEARCH.md, so Plan 10-04 has nothing to copy into `docs/architecture.md` from this plan.

## Import rule seen red

Each time the forbidden line was added, `./mvnw -B -ntp -o -pl morimail test -Dtest=ImportRulesTest` failed, the line was removed, `git diff --quiet` on `Mailer.java` and `SesTransport.java` exited 0, and the test was green again.

A, graph import added to `ses/SesTransport.java`:

```
Expecting empty but was: ["src/main/java/de/morisoft/morimail/ses/SesTransport.java: mentions de.morisoft.morimail.graph"]
```

B, ses import added to `Mailer.java`:

```
Expecting empty but was: ["src/main/java/de/morisoft/morimail/Mailer.java: imports de.morisoft.morimail.ses.SesTransportProvider",
    "src/main/java/de/morisoft/morimail/Mailer.java: mentions de.morisoft.morimail.ses"]
```

## Task Commits

1. **Task 1 (tracer): sign and send one SES SendEmail call** - `e4728d3` (feat)
2. **Task 2 (tdd): register ses as a built-in transport** - `b4086e9` (feat)
3. **Task 3 (checkpoint:human-action, blocking-human): owner pushes and confirms Temurin 17 CI** - no commit; owner action

TDD evidence for Task 2: before the list line, `SesAccountTest` failed 31 of 31 and the new registry expectations failed; after it, all green. Task 1 RED was a compile failure of `SigV4Test` (no `SigV4`), then green.

## Verification

- `./mvnw -B -ntp -o verify` on JDK 21: BUILD SUCCESS (422 / 71 / 179 tests, 0 failures).
- `./mvnw -B -ntp -Prelease clean verify -Dgpg.skip -pl morimail,morimail-html -am` on JDK 21: BUILD SUCCESS, no `warning` line.
- Both commit gates passed, including the history scan: no AWS example secret, `AKIDEXAMPLE` or session-token look-alike outside `SigV4Test.java`.
- Core boundary against `a4fa324`: the only changed main file outside `ses/` is `BuiltInTransports.java` (one import, the list line, one Javadoc sentence). No POM changed.

Temurin 17 CI (mid-phase, 10-01 Task 3): green on b4086e9 (verify, scoped release build, offline build)

CI run 46466887074 on `b4086e9` completed with success; every step was success (`./mvnw -B -ntp verify`, the scoped release build, and the offline `unshare --net ... ./mvnw -B -ntp -o verify`). The orchestrator verified this read-only after the owner's "push done": `origin/main` is `b4086e9` and the `feat(10-01): register ses as a built-in transport` commit is an ancestor of it.

## Deviations from Plan

### Plan-prescribed deviation

**1. TransportRegistryTest edits beyond the ROADMAP criterion 5 wording**
- **Found during:** Task 2
- **Issue:** ROADMAP criterion 5 says the core tests stay "unchanged except for the built-in list line and the import-rule test". The existing registry tests assert the built-in ids and the `Available:` list, so the list line forces edits there.
- **Change (test-only):** two new tests (`builtInSesResolvesWithoutAServiceLoaderEntry`, `externalSesIsRejectedAsDuplicateOfTheBuiltIn`) and three changed expectations (`hasSize(1)` became `containsExactly("graph", "ses")`, `doesNotContain("graph")` became `doesNotContain("graph", "ses")`, `Available: graph, recording` became `Available: graph, recording, ses`).
- **Commit:** `b4086e9`

### Auto-fixed Issues

**2. [Rule 1 - Bug, test-only] Region test could not assert "message does not contain the value" for `eu-central`**
- **Found during:** Task 2
- **Issue:** the plan's behaviour block says the message does not contain a non-empty malformed region value. The fixed message "option region must be a region name such as eu-central-1" itself contains `eu-central`, so that check can never hold for it.
- **Fix:** `SesAccountTest.malformedRegionIsRejectedWithoutItsValue` skips the not-contained check only when the fixed text already contains the value. The exact-message check still runs for all four values.
- **Files modified:** `morimail/src/test/java/de/morisoft/morimail/ses/SesAccountTest.java`
- **Commit:** `b4086e9`

**Total deviations:** 2 (1 plan-prescribed, 1 test-only Rule 1). **Impact:** none on production code.

## Housekeeping

- At the checkpoint `main` was ahead of `origin/main` by 3 commits, not the 2 the plan text says. The third was `df21a7e docs(10): create phase plan`, pushed together with the two `feat(10-01)` commits.
- `.planning/STATE.md` and `.planning/state.json` were already dirty before the plan started and are left to the orchestrator.

## Known Stubs

None in the sense of unwired data. Two intentional hooks, both named in the plan:
- `SesTransport.validate` has an empty body; Plan 10-02 Task 2 fills it with the SES limits (SES-06).
- `SesTransport.failure` maps every non-2xx answer to `PermanentMailException("SES SendEmail failed: HTTP <status>")`; Plan 10-03 Task 1 adds the error table (SES-07).

## Threat Flags

None beyond the plan's threat model. The new network path (signed POST to the configured `baseUrl`) is the one T-10-04 and T-10-05 describe.

## Next Phase Readiness

Ready for 10-02 (full body: display name, cc/bcc, reply-to, attachments, and the SES limits in `validate`). The Temurin 17 round-trip was done early, so the signer's JDK crypto and the public type's Javadoc are already proven on 17.

## Self-Check: PASSED

- Created files exist: `SigV4.java`, `SesTransport.java`, `SesTransportProvider.java`, `SigV4Test.java`, `SesRequestTest.java`, `SesAccountTest.java`.
- Commits `e4728d3` and `b4086e9` are ancestors of `HEAD`, and `b4086e9` is `origin/main`.
