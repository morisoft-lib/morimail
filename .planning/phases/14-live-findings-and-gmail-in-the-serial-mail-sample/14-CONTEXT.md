# Phase 14: Live Findings and Gmail in the Serial-Mail Sample - Context

**Gathered:** 2026-12-05
**Status:** Ready for planning (TEST-06 execution waits for the owner's live report)

<domain>
## Phase Boundary

Two parts, fixed by ROADMAP.md Phase 14 and requirements TEST-06, CLI-22..26:

1. Apply the owner's live `LiveGmailTest` run (Phase 13 hard STOP, recorded in `13-UAT.md` test 2) to the Gmail transport, and record the findings row by row (live-confirmed or WireMock-only) for Phase 15's live-status column.
2. Let the serial-mail sample send a campaign through Gmail: `transport=gmail` in `account.properties`, in service-account or refresh-token mode, with pre-flight checks (500-row warning, delegated-mailbox check), a stop after 3 consecutive exhausted transient rows for every transport, an end-to-end WireMock test, and example and dev Gmail account files.

**Gate (as of 2026-12-05):** the owner's live report does not exist yet. `13-UAT.md` test 1 (Temurin 17 CI) is evidenced green by run 47489017243 on `f595127`; test 2 (the live run) is pending. The TEST-06 plan cannot execute until the report is in. The sample plans do not depend on the findings (see D-01) and may run first if the owner says so.

Not in this phase: `docs/gmail-setup.md`, spec section 10.6, `docs/architecture.md` Gmail text beyond what TEST-06 corrects, and the README (Phase 15). No LATER-06/07/08 features (D-04).

</domain>

<decisions>
## Implementation Decisions

### Carried forward (settled before this discussion; do not re-ask)
- Phase 11 pattern for a transport in the sample (D-06..D-10, D-14 there): a missing `transport` key means `graph`; keys of other transports are ignored; an unset or empty named variable fails pre-flight with exit 2 naming the key and the variable, never a value, with the "names a variable" hint; transport limit violations come from `mailer.validate` in the existing pre-flight pass; `AccountFile` stays one record; `SerialMail.mailer(...)` branches on the transport and takes a base-URL parameter for tests; no `baseUrl` key in `account.properties`.
- ROADMAP Phase 14 note (2026-12-04): the dev Gmail account file is tracked and holds only `${NAME}` references, like the existing dev files; the `.gitignore` part of CLI-26 is the JSON key-file patterns already added in Phase 13.
- Phase 13: `GoogleCredentials.withServiceAccountKeyFile(Path, subject)` and `withRefreshToken(clientId, clientSecret, refreshToken)`; the key file's `type` is checked at construction; the token endpoint is a constant; live-only questions get no speculative fallback in code.
- Exit codes are unchanged in meaning: 2 pre-flight or argument problem, 3 run stopped.

### Delegated mailbox (CLI-24)
- **D-01:** Service-account mode has an optional `mailbox` key, the mailbox the service account acts for (the JWT `sub`). When absent, the mailbox is the `from` address, so nothing can mismatch. When set and different from `from`, pre-flight fails with exit 2 (CLI-24). If the live report shows Gmail keeps a verified alias From in service-account mode, TEST-06 relaxes this to a pre-flight warning and aligns the CLI-24 wording. The comparison is on the address only (case-insensitive), not the display name.

### Account-file keys (CLI-22)
- **D-02:** Gmail keys: service account `keyFile` (path to the JSON key file) plus optional `mailbox` (D-01); refresh token `clientId` (literal, `${NAME}` works as for every value), `clientSecretEnv`, `refreshTokenEnv` (names of environment variables). `from` and `account.id` are required in both modes. Keys of both modes in one file, or a mode with a key missing, fail pre-flight with exit 2 and name the key, never a value (same shape as Graph's certificate-or-secret rule). A `keyFile` that cannot be read or has the wrong `type` reaches pre-flight as `account: ...` with no file content in the message. `transport` accepts `graph`, `ses`, `gmail`; the error message lists all three.

### Stop after transient rows (CLI-25)
- **D-03:** A counter in the send loop counts rows that failed transiently after all retries. Any other send result for a row (accepted, permanent failure) resets it to 0; rows skipped because the journal shows them accepted neither count nor reset. At 3 the run stops with exit 3, a `Stopped:` line on stderr and the counts line, like the auth stop. The threshold is fixed at 3, no flag (Rule 0). `send --help` states the rule. Applies to every transport; the Graph and SES end-to-end tests stay green, and any test changed to fit the new stop is named in the plan.

### Live findings (TEST-06)
- **D-04:** Policy for a live gap that would need new code: make the library safe in Phase 14 and defer the feature. Examples: Gmail delivers the Bcc header → `validate` refuses Bcc on Gmail (permanent, message names no address) and LATER-08 stays deferred with a re-open trigger; the size ladder fails below 36,700,160 bytes → the constant drops to the largest accepted step and LATER-06 stays deferred; a blocked type is refused by the API → mapping only, LATER-07 stays deferred. Findings that only change a mapping or a constant are fixed directly. `failedPrecondition` is remapped if the live answer shows another meaning.
- **D-05:** Record the findings in `14-LIVE-FINDINGS.md`: one row per error-table row, limit and behaviour (Bcc, From kept/rewritten/refused per mode, size ceiling, `Message-ID`, inline nesting, non-ASCII names, blocked type), with status "live-confirmed" or "WireMock-only" and the evidence line from the owner's report. Phase 15 reads this file. Report lines are sanitised before they are written (no addresses beyond `example.*`, no IDs).
- **D-06:** Every error-table row keeps its WireMock test; the planner re-checks, does not rewrite.

### Claude's Discretion (mechanics; recorded as correctable)
- The 500-row warning (CLI-23) counts the rows this run would send: after `--limit`, minus rows the journal already shows as accepted. It is a warning on stderr, the run continues; only for `gmail`.
- Shipped files: `example-campaign/account-gmail.properties` in refresh-token mode (so it sends on WireMock as it is, with env variable names only and `example.com` addresses), with the service-account keys shown as comments. Two dev files, one per mode, because mixed keys fail: `dev-account-gmail-sa.properties` and `dev-account-gmail-rt.properties`, reading the existing `MORIMAIL_DEV_GMAIL_SA_*` / `MORIMAIL_DEV_GMAIL_RT_*` variables via `${...}` or as env names. `.env.sample` already has the Gmail block from Phase 13; add only what the dev files need that is missing.
- `GmailEndToEndTest` modelled on `SesEndToEndTest`: both modes on WireMock (token and Gmail endpoints), rerun sends nothing, a transient failure is retried, an auth failure exits 3, the 3-transient stop exits 3, and the client secret, refresh token and private key (distinctive placeholder strings) appear in no output stream and not in the journal. The service-account key is generated in `@TempDir`.
- `SerialMail.mailer(...)` gets a Gmail base URL and a token-endpoint URI parameter for tests (via `GoogleCredentials.tokenEndpoint(URI)`).
- `--rate` default stays 20 per minute (under Gmail's about 60 per minute per mailbox).
- `--help` and the account-file comments mention `transport=gmail`; full docs wait for Phase 15.
- Plan order (owner decision 2026-12-05): the sample plans (CLI-22..26) come first; the TEST-06 plan comes last and waits at a checkpoint for the owner's live report. TEST-06 may still relax the D-01 mailbox check afterwards.

</decisions>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Scope and requirements
- `.planning/ROADMAP.md` § Phase 14: goal, 5 success criteria, notes for planning
- `.planning/REQUIREMENTS.md`: TEST-06, CLI-22..26, LATER-06/07/08 (deferral targets for D-04)
- `docs/spec.md`: binding spec; section 8 (sample, account file, `${NAME}` rule, exit codes), section 11 (working rules)
- `CLAUDE.md`, `.claude/CLAUDE.md`: Rule 0, public-repo hygiene, no live sends, logging limits
- `.planning/research/SUMMARY.md`: Gmail limits, sending rate, delegation and alias notes

### Live findings
- `.planning/phases/13-gmail-transport-and-google-tokens/13-UAT.md`: where the owner's live results land (test 2)
- `.planning/phases/13-gmail-transport-and-google-tokens/13-CONTEXT.md`: Phase 13 decisions (D-01..D-10, size constant D-04b)
- `.planning/phases/13-gmail-transport-and-google-tokens/13-VERIFICATION.md`: error-table rows and their WireMock tests
- `docs/architecture.md`: Gmail defaults recorded as unconfirmed
- `.planning/milestones/v0.3.0-phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-CONTEXT.md` and its `11-LIVE-FINDINGS.md`: the pattern this phase copies

### Code
- `morimail/src/main/java/de/morisoft/morimail/gmail/`: transport, provider, size constant, error mapping
- `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java`: factories, `tokenEndpoint(URI)`
- `morimail/src/test/java/de/morisoft/morimail/LiveGmailTest.java`: case names and env variables
- `.env.sample`: existing `MORIMAIL_DEV_GMAIL_*` block

</canonical_refs>

<code_context>
## Existing Code Insights

### Reusable Assets
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/AccountFile.java`: record, `read(...)` with `${NAME}` expansion, `require(...)`, transport branch, and `requireGraph` (the mixed/missing-mode check to mirror for Gmail).
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java`: `mailer(account, env, authority, graphBaseUrl, sesBaseUrl)`, `sesMailer`, `unsetVariable(...)`.
- `morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java` lines ~360-433: the send loop; the exhausted-transient branch (`attempt == MAX_ATTEMPTS`) is where D-03's counter goes; the auth stop shows the exit-3 output shape.
- `SesEndToEndTest`, `GraphEndToEndTest`, `FailureHandlingTest`, `PreflightTest`, `AccountFileTest`, `SendCommandHelpTest`: models for the new tests.

### Established Patterns
- Messages name keys and variables, never values; secrets read only from named environment variables.
- Example files use `example.com`/`example.org` and placeholder IDs only.

### Integration Points
- `MailAccount.builder(id).transport("gmail").auth(GoogleCredentials...).option("baseUrl", ...)`.
- `morimail-sample-serial/example-campaign/`, `morimail-sample-serial/dev-account-*.properties`, root `.env.sample`.

</code_context>

<specifics>
## Specific Ideas

- The no-secret check uses distinctive placeholder strings for the client secret and refresh token, and searches stdout, stderr and the journal file, as in `SesEndToEndTest`.

</specifics>

<deferred>
## Deferred Ideas

- LATER-06 (resumable upload), LATER-07 (local blocked-type list), LATER-08 (one send per Bcc) stay deferred per D-04; re-open trigger: the live report shows the gap and a consumer needs the feature. Size: one plan each.
- A flag for the transient-stop threshold (D-03 keeps it fixed at 3). Re-open if a user needs a different value. Size: quick task.

</deferred>

---

*Phase: 14-live-findings-and-gmail-in-the-serial-mail-sample*
*Context gathered: 2026-12-05*
