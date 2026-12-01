# Phase 11: Live Findings and SES in the Serial-Mail Sample - Context

**Gathered:** 2026-12-01
**Status:** Ready for planning

<domain>
## Phase Boundary

Two parts, fixed by ROADMAP.md Phase 11 and requirements TEST-04, CLI-19, CLI-20, CLI-21:

1. Apply the owner's live `LiveSesTest` run (2026-12-01, recorded in `10-UAT.md`) to the SES transport and record the findings, including what stayed unconfirmed, for Phase 12's live-status column.
2. Let the serial-mail sample send a campaign through SES: `transport=ses` in `account.properties`, the secret and the session token read from named environment variables, pre-flight checks, and an end-to-end WireMock test. Ship example and dev SES account files and `.env.sample` entries.

Not in this phase: `docs/ses-setup.md`, the spec, `docs/architecture.md` and the README (Phase 12). No new library features (SESF-01..03 stay deferred).

</domain>

<decisions>
## Implementation Decisions

### Carried forward (settled before this discussion; do not re-ask)
- REQUIREMENTS.md defaults 1-8 (2026-11-30). Default 7 governs this phase: `accessKeyId` is a literal in `account.properties` (a `${NAME}` reference works too, as for every value); the secret and the session token come from environment variables named by `secretAccessKeyEnv` and `sessionTokenEnv`.
- Owner decision A3 (10-UAT.md test 4, 2026-12-01): a 401 or 403 with an unknown error type maps to `AuthRequiredException`. Follow-up owed: align the SES-07 wording in REQUIREMENTS.md and ROADMAP.md Phase 10 criterion 4 with the code.
- Phase 10 D-01: the live test's variables are `MORIMAIL_DEV_SES_*` (REGION, ACCESS_KEY_ID, SECRET_ACCESS_KEY, SESSION_TOKEN, FROM, TO, UNVERIFIED_FROM, SIZE_PROBE).
- Exit codes are unchanged: 2 pre-flight or argument problem, 3 run stopped by auth-required or a rejected sender.

### Live findings (TEST-04)
- **D-01:** The live run needs no change to the error mapping or the limits. Observed and matching the code: wrong secret → HTTP 403 `InvalidSignatureException` → auth-required; unverified sender → HTTP 400 `MessageRejected` → permanent; request id read from `x-amzn-RequestId`; a 29,980,000-byte attachment accepted in about 1 s, so `MAX_MESSAGE_BYTES = 40_000_000` stays. Plain, umlaut (subject and multi-word RFC 2047 display name), PDF and inline sends accepted; the inline image renders through its bare cid in real clients.
- **D-02:** No new `LiveSesTest` probes (owner choice). `SignatureDoesNotMatch`, throttling (`ThrottlingException`, `TooManyRequestsException`, `LimitExceededException`), `AccessDeniedException`, `MailFromDomainNotVerifiedException`, sending paused / account suspended and the 40,000,000-byte boundary stay **WireMock-only**. Phase 12 marks them so in the live-status column.
- **D-03:** Record the findings in a phase file (for example `11-LIVE-FINDINGS.md`): one row per error-table row and limit, with status "live-confirmed" or "WireMock-only" and the evidence from 10-UAT.md. Phase 12 reads this file.
- **D-04:** Align the SES-07 text in REQUIREMENTS.md and Phase 10 criterion 4 in ROADMAP.md with A3 (unknown 401/403 → auth-required; other unknown 4xx → permanent). Wording only, no code change.
- **D-05:** Every error-table row keeps its WireMock test (already true after Phase 10; the planner re-checks, does not rewrite).

### Account file (CLI-19, CLI-20)
- **D-06:** A missing `transport` key means `graph`, so existing Graph files work unchanged. Values `graph` and `ses` are accepted; any other value is a pre-flight problem (exit 2) that names the key and the allowed values.
- **D-07:** Keys for `ses`: `account.id`, `from`, `region`, `accessKeyId`, `secretAccessKeyEnv` (required), `sessionTokenEnv` (optional). `tenantId` and `clientId` and the credential rule (certificate or secret) apply only to `graph`.
- **D-08:** Keys that belong to the other transport are **ignored**, as unknown keys are today (owner choice). A typo such as `secretEnv` in an SES file still fails as "missing key 'secretAccessKeyEnv'".
- **D-09:** A named variable that is unset or empty fails pre-flight with exit 2. The message names the key and the variable, never a value, and keeps the existing hint when the key's value is not a variable name (it may be the secret itself). A bad option (for example a malformed region) fails at account build through `SesTransportProvider` and reaches pre-flight as `account: ...`, as Graph's do today.
- **D-10:** SES limit violations from `mailer.validate` are reported in the same pre-flight pass that already runs `validate` for every built mail. No new code path beyond building an SES mailer.

### Shipped files and test (CLI-21)
- **D-11:** `morimail-sample-serial/example-campaign/account-ses.properties` (AWS example key `AKIAIOSFODNN7EXAMPLE`, `example.com` sender, a standard region, env variable names only). The existing `account.properties` stays the Graph example.
- **D-12:** `morimail-sample-serial/dev-account-ses.properties` reading `MORIMAIL_DEV_SES_REGION`, `MORIMAIL_DEV_SES_ACCESS_KEY_ID` (via `${...}`), `MORIMAIL_DEV_SES_FROM`, and naming `MORIMAIL_DEV_SES_SECRET_ACCESS_KEY` / `MORIMAIL_DEV_SES_SESSION_TOKEN` as env keys, in the style of the two Graph dev files.
- **D-13:** `.env.sample` gets an SES section with every `MORIMAIL_DEV_SES_*` variable `LiveSesTest` and the dev file use, each with a hint on where the value comes from (AWS console path), example values only. It has none today.
- **D-14:** An `SesEndToEndTest` modelled on `GraphEndToEndTest`: sends the example campaign through SES on WireMock; rerun sends nothing; a transient failure (for example 429 or 503) is retried; an auth failure (403 `InvalidSignatureException`) exits 3; neither the secret nor the session token appears in stdout, stderr or the journal. A Graph account file without `transport` still runs unchanged (existing tests cover it; add one assertion if none does).

### Claude's Discretion (mechanics; recorded as correctable)
- `AccountFile` grows a `transport` field and the SES fields in the same record; required-key checks branch on the transport. No new class hierarchy (Rule 0).
- `SerialMail.mailer(...)` branches on the transport and takes an SES base URL parameter next to the Graph one, so tests point it at WireMock. No `baseUrl` key in `account.properties`.
- `--rate` default stays 20 per minute (well under the SES sandbox's 1 per second).
- The journal key is campaign id plus address, independent of the account, so moving a campaign from Graph to SES does not resend. No change.
- `--help` text and the `account.properties` comments mention `transport=ses`; full docs wait for Phase 12.

</decisions>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Scope and requirements
- `.planning/ROADMAP.md` § Phase 11: goal and 4 success criteria
- `.planning/REQUIREMENTS.md`: TEST-04, CLI-19..21, defaults 1-8, SES-07 (wording to align, D-04)
- `docs/spec.md`: binding spec; section 8 (sample, account file, `${NAME}` rule, exit codes), section 11 (working rules)
- `CLAUDE.md`, `.claude/CLAUDE.md`: Rule 0, public-repo hygiene, no live sends, logging limits

### Live findings
- `.planning/phases/10-ses-transport/10-UAT.md`: the owner's live results and decision A3
- `.planning/phases/10-ses-transport/10-CONTEXT.md`: Phase 10 decisions (D-01 env names, D-06 hypothesis rows)
- `.planning/phases/10-ses-transport/10-VERIFICATION.md`: error-table rows and their WireMock tests

### Code
- `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java`, `SesTransportProvider.java`: option names, error sets, limits
- `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java`: env variable names and Javadoc

</canonical_refs>

<code_context>
## Existing Code Insights

### Reusable Assets
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java`: record + `read(...)` with `${NAME}` expansion, `require(...)`, problems list. Extend here.
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java`: `mailer(account, env, authority, graphBaseUrl)` and `unsetVariable(...)` (key-only messages with the "names a variable" hint). Add the SES branch here.
- `SendCommand.java` lines ~170-225: pre-flight already turns `IllegalStateException`/`IllegalArgumentException` from the mailer factory into `account: ...` and runs `mailer.validate` on every mail.
- `morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java`: model for `SesEndToEndTest` (WireMock, injected env, factory lambda).
- `AccountFileTest`, `PreflightTest`: models for the new key and variable checks.

### Integration Points
- `MailAccount.builder(id).transport("ses").option("region", ...).option("accessKeyId", ...).option("secretAccessKey", ...).option("sessionToken", ...).option("baseUrl", ...)` with no `auth(...)`.
- Root `.env.sample`, `morimail-sample-serial/dev-account*.properties`, `morimail-sample-serial/example-campaign/`.

</code_context>

<specifics>
## Specific Ideas

- Example values only: `AKIAIOSFODNN7EXAMPLE`, account `123456789012`, `example.com`/`example.org`; test secrets `test-secret` and `test-session-token+/=` (phase gates).
- The no-secret check in the end-to-end test should use those distinctive placeholder strings and search every output stream and the journal file.

</specifics>

<deferred>
## Deferred Ideas

- Optional live probes for the 40,000,000-byte boundary and `AccessDeniedException` (owner declined 2026-12-01; re-open if a live failure shows a mapping or limit is wrong). Size: quick task.
- Rejecting the other transport's keys in an account file (owner chose ignore; re-open if users report confusion). Size: quick task.
- SESF-01..03 stay in REQUIREMENTS.md Future Requirements.

</deferred>

---

*Phase: 11-live-findings-and-ses-in-the-serial-mail-sample*
*Context gathered: 2026-12-01*
