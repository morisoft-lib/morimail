# Phase 12: SES Docs - Context

**Gathered:** 2026-12-02
**Status:** Ready for planning

<domain>
## Phase Boundary

Documentation only, fixed by ROADMAP.md Phase 12 and requirements DOCS-08 and DOCS-09:

1. `docs/ses-setup.md`: from an empty AWS account to a campaign whose second run sends nothing. In order: region, identity verification, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set on the identity, at-least-once and daily-quota notes.
2. `docs/spec.md` and `docs/architecture.md` describe the SES transport (options, body, limits, error table with a live-status column, deviations from the AWS documentation found in Phases 10 and 11).
3. `README.md` describes the SES transport with a copyable account example that compiles as written, and the sample section shows `transport=ses`.

No code change, no new option, no live send. SESF-01..03 stay deferred.

</domain>

<decisions>
## Implementation Decisions

### Carried forward (settled before this discussion; do not re-ask)
- REQUIREMENTS.md defaults 1-8 (2026-11-30). Default 5: `baseUrl` is not mentioned in `ses-setup.md`. Default 3: the daily-quota cost is documented in `ses-setup.md`.
- Owner decision A3 (2026-12-01): an unknown 401 or 403 is `AuthRequiredException`. It is now settled and no longer a "default to check".
- Live status per row is fixed by `.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md`: live-confirmed are `InvalidSignatureException`, `UnrecognizedClientException`, `MessageRejected`, `x-amzn-RequestId`, and the plain, umlaut, PDF and inline sends. Everything else is WireMock-only. Do not upgrade any row beyond that file.
- Phase 11 D-11/D-12: `example-campaign/account-ses.properties` and `dev-account-ses.properties` exist and are what the docs point at.
- Phase gates: only AWS documented example values (`AKIAIOSFODNN7EXAMPLE`, `123456789012`) and `example.com`/`example.org`. No real account ID, ARN, key or address.

### Spec placement (docs/spec.md)
- **D-01:** SES goes into a new section **§10.5 "Milestone 7: Amazon SES transport, implemented in 0.3.0"**, following §10.3/§10.4. No renumbering: every existing §-reference (architecture.md, planning files) stays valid. Subsections cover options, body, limits, the error table and the setup guide.
- **D-02:** Rewrite the now-false older text **and refresh the title/header**. The title and status line name SES as a second built-in transport next to Graph. In §2, the out-of-scope list drops SES (SMTP and Gmail stay) and points to §10.5. The registry and dependency notes say SES is built in as a hand-signed SES v2 REST call with no SDK, and that the `morimail-ses` external-jar example is no longer the plan for SES (keep the general external-jar rule). The §2 in-scope bullets name SES where they name Graph. §9 gets a pointer to `docs/ses-setup.md`.
- **D-03:** No §9-style SES admin section. §10.5 has one short bullet list naming what `docs/ses-setup.md` covers (criterion 1 order). It does not repeat the guide.

### Error table form
- **D-04:** The **full error table with its live-status column lives in spec §10.5 only**. `docs/architecture.md` gets an SES section with a short summary: the mapping rule (error type from `x-amzn-ErrorType`, then `__type`, then `code`, allow-listed; status class as fallback), the A3 deviation, the live-confirmed rows, and a link to the spec table. Same as the Graph precedent (§6.3 table plus the architecture "§6.3 (live results)" row). This deliberately reads criterion 2's "describe" by intent, not as "copy into both".
- **D-05:** **One row per error type** (26 types plus the 4 fallback rows: unknown 401/403, unknown 408/429/5xx, other unknown 4xx, dropped connection or timeout), in the order of `SesErrorMappingTest.errorTypeRows` / 11-LIVE-FINDINGS.md. Columns: error type, exception, live status. Live-status wording follows spec §6.3: "Confirmed: <short evidence>" or "WireMock only".
- **D-06:** A second, smaller spec table for **limits and response headers**, with the same live-status column: 40,000,000 bytes after base64 (WireMock only, plus a note that 29,980,000 bytes was accepted live), 50 recipients, 255/78/78 lengths (Java chars, unit unconfirmed), non-ASCII local part, blocked extensions (90, dated 2026-11-30), `x-amzn-RequestId` (confirmed), `Retry-After` (WireMock only).

### docs/architecture.md (Claude's discretion, from 11-LIVE-FINDINGS.md follow-ups)
- **D-07:** Replace the section "SES transport: defaults to check in the live test" with an SES section: the settled contracts (A2 request id, A4 encoded-words, A6 30 s timeout, A7 default port, A8 region pattern, HTTP/1.1 with no redirects, bare recipients), A3 listed as a settled deviation, and the D-04 summary. Update "Differences from the AWS documentation": A1 is now partly live (InvalidSignatureException confirmed, SignatureDoesNotMatch still unseen), and A5 (UTF-8 subject) is settled by the live umlaut send. Add any difference found while re-reading the AWS pages for the guide.

### Setup guide (docs/ses-setup.md)
- **D-08:** **Domain identity with Easy DKIM is the main path.** A short side note says a single verified email address is enough to try the sandbox (recipients must be verified too). Recommend sending from a domain, as entra-setup does.
- **D-09:** **Credentials:** an IAM user with only the minimal policy and one access key. `accessKeyId` is literal in `account.properties`, and the secret goes in the variable named by `secretAccessKeyEnv`. One paragraph covers temporary credentials (key id `ASIA…` plus `sessionTokenEnv`; the `#` must be removed in the shipped file) and warns that they expire during a long campaign. The sample has no refresh, so a rerun with fresh credentials resumes from the journal. The credential chain (SESF-03) stays deferred.
- **D-10:** **Console only**, with exact console paths (for example "Amazon SES console > Configuration > Identities > Create identity"). No AWS CLI commands. The IAM policy is a JSON block to paste. The IAM actions and the resource ARN format come from the current AWS page (criterion 1), with `123456789012` and `example.com` in the ARN.
- **D-11:** The **default configuration set is an optional step**: what it gives (event publishing for bounces and complaints, reputation metrics), how to create one and set it as the identity's default, and the fact that morimail sends no `ConfigurationSetName` (SESF-01 deferred). A campaign works without it.
- **D-12:** Structure mirrors `docs/entra-setup.md`: a "Before you start" section (files with real values stay outside the repository), numbered steps, a "Verify with the sample" step (dry run, then a real send to verified test recipients, then a rerun that sends nothing), and a closing "Not yet verified live" section listed from 11-LIVE-FINDINGS.md.
- **D-13:** The at-least-once note covers a timeout after SES received the request (A6, open review item WR-02). The daily-quota note says that throttling, including the exhausted daily quota, is transient by name, so the sample retries and a campaign can stall until the quota resets. *Amended 2026-12-02 during planning (research correction, code read in `SendCommand.java`): the sample does not stall. It retries a transient failure up to 3 times, journals the row as failed, continues with the next row and exits 1; a rerun after the quota resets sends the failed rows. The guide and README describe this behaviour; the intent (document the daily-quota cost) is unchanged.* Sandbox limits (verified recipients only, sending rate, daily quota) must be taken from the current AWS quotas page with a read date, not from memory.

### README
- **D-14:** **Written as 0.3.0 now:** coordinates show 0.3.0, and the release line reads "0.3.0 adds the Amazon SES transport". The README is correct on release day; the owner releases next. Same as how 0.2.0 was prepared.
- **D-15:** **Neutral intro plus an SES section:** the intro names both built-in transports (Graph as an Entra app; Amazon SES with an access key) and links both setup guides. The Quick start stays Graph. A new "Amazon SES" section has a copyable `MailAccount.builder(...).transport("ses").option(...)` example with no `auth(...)`, which must compile as written (verify by compiling it, for example in a scratch class or a test, not by reading). It also says what differs: both HTML and text are sent, the 40 MB / 50-recipient limits, credentials in options with no `TokenProvider`. The serial-mail sample section adds a `transport=ses` run with `example-campaign/account-ses.properties` (dry run) and the dev file `dev-account-ses.properties`. The development setup mentions the SES variables and `LiveSesTest`.
- **D-16:** **Per-transport bullets** in "What morimail is not": the existing Graph-only bullets are marked as Graph (3 MiB, one body, Exchange rates). SES bullets: 40 MB and 50 recipients; sandbox restrictions (values from the AWS page, D-13); the daily quota leading to transient errors. "Delivery semantics" names both transports.

### Claude's Discretion
- Exact headings and wording, and how §10.5 is split into subsections.
- Whether the README "Amazon SES" section sits before or after "Inline images".
- How architecture.md's "Deviations from the spec" table gets SES rows (for example a §10.5 row for A3) versus prose in the SES section.
- Plan split. Suggested: (1) spec §10.5 + §2/title, (2) architecture.md, (3) ses-setup.md, (4) README, with one verify pass at the end (compile the README example, grep for non-example values, `./mvnw verify` green, Javadoc untouched).

</decisions>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Scope and requirements
- `.planning/ROADMAP.md` § Phase 12: goal and the 3 success criteria
- `.planning/REQUIREMENTS.md`: DOCS-08, DOCS-09, SES-01..09 (what the transport does), defaults 1-8, Future Requirements SESF-01..03
- `CLAUDE.md`, `.claude/CLAUDE.md`: public-repo hygiene, no live sends, Rule 0

### Live findings (source of every live-status cell)
- `.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md`: one row per error type, limit, header and send case, with status and evidence
- `.planning/phases/10-ses-transport/10-UAT.md`: the owner's live run and decision A3
- `.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-UAT.md`: the UnrecognizedClientException row
- `.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW.md`: WR-02 (at-least-once after an I/O error)

### Docs to change, and their models
- `docs/spec.md` §2, §6.3 (Graph error-table format with live column), §9, §10.3/§10.4 (the milestone-section pattern)
- `docs/architecture.md`: sections "SES transport: defaults to check in the live test" (to replace) and "Differences from the AWS documentation" (to update)
- `docs/entra-setup.md`: the structure model for `docs/ses-setup.md`
- `README.md`

### Code the docs must match
- `morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java`, `SesTransportProvider.java`: option names, limits, error sets, blocked-extension list
- `morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java`: row order of the error table
- `morimail/src/test/java/de/morisoft/morimail/LiveSesTest.java`: `MORIMAIL_DEV_SES_*` variables
- `morimail-sample-serial/example-campaign/account-ses.properties`, `morimail-sample-serial/dev-account-ses.properties`, `.env.sample` (SES section): keys and console-path hints the guide must agree with

### External (read live before writing; record the read date)
- AWS SES v2 `SendEmail`, SES quotas (sandbox and production limits), "Request production access", identity verification / Easy DKIM, configuration sets, and the IAM actions and resource types for SES v2 (the ARN format for the minimal policy)

</canonical_refs>

<code_context>
## Existing Code Insights

### Reusable Assets
- `docs/entra-setup.md`: section skeleton (Before you start, numbered steps, fill in account.properties, verify with the sample, not yet verified live).
- Spec §6.3 table: column format and live-status wording to copy.
- 11-LIVE-FINDINGS.md tables: are nearly the final spec tables. Reword the evidence column into short "Confirmed: …" cells.
- `.env.sample` SES section: console paths already written. The guide must agree with them, or the planner corrects both.

### Established Patterns
- Milestone additions to the spec are new §10.x sections; nothing is renumbered.
- architecture.md records every deviation (spec and vendor docs) with a read date.
- README keeps the Graph quick start as the primary example.

### Integration Points
- README links: `docs/ses-setup.md`, `docs/architecture.md`, spec §10.5.
- spec §2 and §9 point to §10.5 and `docs/ses-setup.md`.

</code_context>

<specifics>
## Specific Ideas

- The README SES example must be verified by compiling it, not by reading it (criterion 3: "compiles as written").
- Before the commit, grep the changed docs for anything that looks like a real key (`AKIA` other than the example), a 12-digit account ID other than `123456789012`, or a non-example domain.
- Sandbox limit numbers and the IAM resource format must come from the live AWS pages with a read date. Do not copy them from research notes or memory.

</specifics>

<deferred>
## Deferred Ideas

- Adding a README-version step to `docs/release.md` (not needed while the README is written ahead of each release, D-14; re-open if a release ships with a stale README). Size: fast.
- AWS CLI variants of the setup steps (owner chose console only; re-open if someone asks for scripted setup). Size: quick task.
- SESF-01..03 stay in REQUIREMENTS.md Future Requirements.

</deferred>

---

*Phase: 12-ses-docs*
*Context gathered: 2026-12-02*
