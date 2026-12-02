# Phase 12: SES Docs - Research

**Researched:** 2026-12-02
**Domain:** Documentation only (Markdown): AWS SES setup guide, spec section 10.5, architecture.md, README. No code change, no library, no live send.
**Confidence:** HIGH for code facts, doc line numbers and AWS page content read today. MEDIUM-LOW for two IAM questions that no AWS page answers (see Assumptions Log).

## Summary

Every fact the docs need is available in the repo or on an AWS page read today (2026-12-02). The 26 error-type rows, the 4 fallback rows, the limits and the live status of each cell are already fixed in `11-LIVE-FINDINGS.md`; the planner only rewrites them into short "Confirmed: ..." / "WireMock only" cells. The README SES example compiles: a throwaway copy was compiled with `javac --release 17` against `morimail/target/classes` in the scratchpad and the account built (it failed only at the missing `info.pdf`, which is the expected `InvalidMailException`). No file was left in the repo.

Four things in CONTEXT.md need a correction or a caution before the plans are written: (1) D-13 says a campaign "can stall" on an exhausted daily quota; the sample does not stall, it records each row as failed after 3 retries and exits 1 (details below). (2) `.env.sample` tells the user to create the access key from "your user name (upper right) > Security credentials", while the AWS IAM page says IAM console > Users > user > Security credentials > Create access key; the guide and `.env.sample` should agree on the IAM path. (3) README line 113 (`morimail-html` 0.2.0) must also become 0.3.0, because all four modules share one version. (4) The AWS pages do not say whether the IAM policy needs the configuration-set ARN when the identity has a default set, nor which identity ARN SES checks for an address under a verified domain; both are `[ASSUMED]` and belong in "Not yet verified live".

**Primary recommendation:** Four plans as CONTEXT suggests (spec 10.5 + header, architecture.md, ses-setup.md, README), then one verify pass. Copy table content from `11-LIVE-FINDINGS.md`, never from memory, and keep every request id, account id and real address out of the docs.

<user_constraints>
## User Constraints (from CONTEXT.md)

### Locked Decisions

**Carried forward (settled before this discussion; do not re-ask)**
- REQUIREMENTS.md defaults 1-8 (2026-11-30). Default 5: `baseUrl` is not mentioned in `ses-setup.md`. Default 3: the daily-quota cost is documented in `ses-setup.md`.
- Owner decision A3 (2026-12-01): an unknown 401 or 403 is `AuthRequiredException`. It is now settled and no longer a "default to check".
- Live status per row is fixed by `.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md`: live-confirmed are `InvalidSignatureException`, `UnrecognizedClientException`, `MessageRejected`, `x-amzn-RequestId`, and the plain, umlaut, PDF and inline sends. Everything else is WireMock-only. Do not upgrade any row beyond that file.
- Phase 11 D-11/D-12: `example-campaign/account-ses.properties` and `dev-account-ses.properties` exist and are what the docs point at.
- Phase gates: only AWS documented example values (`AKIAIOSFODNN7EXAMPLE`, `123456789012`) and `example.com`/`example.org`. No real account ID, ARN, key or address.

**Spec placement (docs/spec.md)**
- **D-01:** SES goes into a new section **§10.5 "Milestone 7: Amazon SES transport, implemented in 0.3.0"**, following §10.3/§10.4. No renumbering: every existing §-reference (architecture.md, planning files) stays valid. Subsections cover options, body, limits, the error table and the setup guide.
- **D-02:** Rewrite the now-false older text **and refresh the title/header**. The title and status line name SES as a second built-in transport next to Graph. In §2, the out-of-scope list drops SES (SMTP and Gmail stay) and points to §10.5. The registry and dependency notes say SES is built in as a hand-signed SES v2 REST call with no SDK, and that the `morimail-ses` external-jar example is no longer the plan for SES (keep the general external-jar rule). The §2 in-scope bullets name SES where they name Graph. §9 gets a pointer to `docs/ses-setup.md`.
- **D-03:** No §9-style SES admin section. §10.5 has one short bullet list naming what `docs/ses-setup.md` covers (criterion 1 order). It does not repeat the guide.

**Error table form**
- **D-04:** The **full error table with its live-status column lives in spec §10.5 only**. `docs/architecture.md` gets an SES section with a short summary: the mapping rule (error type from `x-amzn-ErrorType`, then `__type`, then `code`, allow-listed; status class as fallback), the A3 deviation, the live-confirmed rows, and a link to the spec table. Same as the Graph precedent (§6.3 table plus the architecture "§6.3 (live results)" row). This deliberately reads criterion 2's "describe" by intent, not as "copy into both".
- **D-05:** **One row per error type** (26 types plus the 4 fallback rows: unknown 401/403, unknown 408/429/5xx, other unknown 4xx, dropped connection or timeout), in the order of `SesErrorMappingTest.errorTypeRows` / 11-LIVE-FINDINGS.md. Columns: error type, exception, live status. Live-status wording follows spec §6.3: "Confirmed: <short evidence>" or "WireMock only".
- **D-06:** A second, smaller spec table for **limits and response headers**, with the same live-status column: 40,000,000 bytes after base64 (WireMock only, plus a note that 29,980,000 bytes was accepted live), 50 recipients, 255/78/78 lengths (Java chars, unit unconfirmed), non-ASCII local part, blocked extensions (90, dated 2026-11-30), `x-amzn-RequestId` (confirmed), `Retry-After` (WireMock only).

**docs/architecture.md (Claude's discretion, from 11-LIVE-FINDINGS.md follow-ups)**
- **D-07:** Replace the section "SES transport: defaults to check in the live test" with an SES section: the settled contracts (A2 request id, A4 encoded-words, A6 30 s timeout, A7 default port, A8 region pattern, HTTP/1.1 with no redirects, bare recipients), A3 listed as a settled deviation, and the D-04 summary. Update "Differences from the AWS documentation": A1 is now partly live (InvalidSignatureException confirmed, SignatureDoesNotMatch still unseen), and A5 (UTF-8 subject) is settled by the live umlaut send. Add any difference found while re-reading the AWS pages for the guide.

**Setup guide (docs/ses-setup.md)**
- **D-08:** **Domain identity with Easy DKIM is the main path.** A short side note says a single verified email address is enough to try the sandbox (recipients must be verified too). Recommend sending from a domain, as entra-setup does.
- **D-09:** **Credentials:** an IAM user with only the minimal policy and one access key. `accessKeyId` is literal in `account.properties`, and the secret goes in the variable named by `secretAccessKeyEnv`. One paragraph covers temporary credentials (key id `ASIA…` plus `sessionTokenEnv`; the `#` must be removed in the shipped file) and warns that they expire during a long campaign. The sample has no refresh, so a rerun with fresh credentials resumes from the journal. The credential chain (SESF-03) stays deferred.
- **D-10:** **Console only**, with exact console paths (for example "Amazon SES console > Configuration > Identities > Create identity"). No AWS CLI commands. The IAM policy is a JSON block to paste. The IAM actions and the resource ARN format come from the current AWS page (criterion 1), with `123456789012` and `example.com` in the ARN.
- **D-11:** The **default configuration set is an optional step**: what it gives (event publishing for bounces and complaints, reputation metrics), how to create one and set it as the identity's default, and the fact that morimail sends no `ConfigurationSetName` (SESF-01 deferred). A campaign works without it.
- **D-12:** Structure mirrors `docs/entra-setup.md`: a "Before you start" section (files with real values stay outside the repository), numbered steps, a "Verify with the sample" step (dry run, then a real send to verified test recipients, then a rerun that sends nothing), and a closing "Not yet verified live" section listed from 11-LIVE-FINDINGS.md.
- **D-13:** The at-least-once note covers a timeout after SES received the request (A6, open review item WR-02). The daily-quota note says that throttling, including the exhausted daily quota, is transient by name, so the sample retries and a campaign can stall until the quota resets. Sandbox limits (verified recipients only, sending rate, daily quota) must be taken from the current AWS quotas page with a read date, not from memory.

**README**
- **D-14:** **Written as 0.3.0 now:** coordinates show 0.3.0, and the release line reads "0.3.0 adds the Amazon SES transport". The README is correct on release day; the owner releases next. Same as how 0.2.0 was prepared.
- **D-15:** **Neutral intro plus an SES section:** the intro names both built-in transports (Graph as an Entra app; Amazon SES with an access key) and links both setup guides. The Quick start stays Graph. A new "Amazon SES" section has a copyable `MailAccount.builder(...).transport("ses").option(...)` example with no `auth(...)`, which must compile as written (verify by compiling it, for example in a scratch class or a test, not by reading). It also says what differs: both HTML and text are sent, the 40 MB / 50-recipient limits, credentials in options with no `TokenProvider`. The serial-mail sample section adds a `transport=ses` run with `example-campaign/account-ses.properties` (dry run) and the dev file `dev-account-ses.properties`. The development setup mentions the SES variables and `LiveSesTest`.
- **D-16:** **Per-transport bullets** in "What morimail is not": the existing Graph-only bullets are marked as Graph (3 MiB, one body, Exchange rates). SES bullets: 40 MB and 50 recipients; sandbox restrictions (values from the AWS page, D-13); the daily quota leading to transient errors. "Delivery semantics" names both transports.

### Claude's Discretion
- Exact headings and wording, and how §10.5 is split into subsections.
- Whether the README "Amazon SES" section sits before or after "Inline images".
- How architecture.md's "Deviations from the spec" table gets SES rows (for example a §10.5 row for A3) versus prose in the SES section.
- Plan split. Suggested: (1) spec §10.5 + §2/title, (2) architecture.md, (3) ses-setup.md, (4) README, with one verify pass at the end (compile the README example, grep for non-example values, `./mvnw verify` green, Javadoc untouched).

### Deferred Ideas (OUT OF SCOPE)
- Adding a README-version step to `docs/release.md` (not needed while the README is written ahead of each release, D-14; re-open if a release ships with a stale README). Size: fast.
- AWS CLI variants of the setup steps (owner chose console only; re-open if someone asks for scripted setup). Size: quick task.
- SESF-01..03 stay in REQUIREMENTS.md Future Requirements.
</user_constraints>

<phase_requirements>
## Phase Requirements

| ID | Description | Research Support |
|----|-------------|------------------|
| DOCS-08 | `docs/ses-setup.md` takes the owner from an empty AWS account to a sent campaign: region, identity verification, sandbox and production access, minimal IAM policy, credentials for the sample, default configuration set on the identity, at-least-once note | Part 1 (AWS pages read 2026-12-02: console paths, sandbox numbers, IAM action and ARN, config set behaviour), Part 2 (sample keys, retry behaviour), outline in "Architecture Patterns" |
| DOCS-09 | The spec, `docs/architecture.md` and the README describe the SES transport, including the error table with a live-status column and any deviations from the AWS documentation | Part 2 (code facts with quotes), Part 3 (line numbers), Part 4 (table content), new differences list in Part 1 |
</phase_requirements>

## Project Constraints (from CLAUDE.md)

From `/home/coder/morimail/CLAUDE.md` and `.claude/CLAUDE.md` (same authority as locked decisions):
- Rule 0: build the simplest thing; no feature, option or doc structure beyond what the spec asks. Docs here follow the existing entra-setup / spec pattern; add no new doc type.
- Public repo: never write a secret, tenant ID, real mail address, internal host or customer name into any file. Examples use `example.com`, `example.org`, zero GUIDs, and for AWS `AKIAIOSFODNN7EXAMPLE` and `123456789012`. The ROADMAP gate also bars the AWS example secret `wJalrXUtnFEMI...` from docs (it is allowed only in `SigV4Test` and `.planning`); use the environment variable name in docs and README.
- Commit as `Stephan Wald <stephan@morisoft.de>`; never publish, tag or deploy; never send real mail.
- Before coding against a Graph/token endpoint read current docs; where it differs from the spec follow the documentation and note it in `docs/architecture.md` (done for AWS below).
- `mvn verify` must pass offline; commit each unit of work green. Javadoc untouched in this phase.
- Spec wins over `CLAUDE.md` where they disagree. The spec edits below do not touch section 11 (the CLAUDE.md copy).
- GSD workflow enforcement: edits go through the GSD plan/execute flow.

## Architectural Responsibility Map

Not applicable in the usual sense: documentation-only phase, no runtime tiers. For orientation only:

| Capability | Primary owner | Rationale |
|------------|---------------|-----------|
| Error table with live status | `docs/spec.md` 10.5 | D-04, Graph precedent (spec 6.3) |
| Contracts, deviations, vendor differences with read dates | `docs/architecture.md` | existing role of the file |
| Owner-facing AWS walk-through | `docs/ses-setup.md` | mirrors `docs/entra-setup.md` |
| Consumer-facing example and limits | `README.md` | Graph quick start precedent |

## Standard Stack

No packages are installed in this phase. No `## Package Legitimacy Audit` needed (nothing to install). The only tooling is the repo's own wrapper and the JDK.

| Tool | Version | Purpose |
|------|---------|---------|
| `./mvnw` (Maven wrapper) | repo-pinned | `./mvnw -B -ntp -o verify` offline gate |
| JDK | 21 locally (Temurin 21.0.13.1), `--release 17` | compile-check of the README example with `javac --release 17` [VERIFIED: `java -version` run this session] |

## Part 1: Live AWS documentation (read 2026-12-02)

All pages fetched with WebFetch on 2026-12-02. Tag `[CITED: url]` below means read from that page today.

### 1.1 IAM action and resource format
Source: https://docs.aws.amazon.com/service-authorization/latest/reference/list_amazonsimpleemailservicev2.html (page text 106,195 characters; the resource-types table was read in full from offset 98,000).

- Action: `ses:SendEmail`, "Grants permission to send an email message", access level Write. Resource types: `identity*` (the only one marked required), `configuration-set` (optional), `template` (optional). [CITED]
- Identity ARN, verbatim: `arn:${Partition}:ses:${Region}:${Account}:identity/${IdentityName}` [CITED]
- Config set ARN, verbatim: `arn:${Partition}:ses:${Region}:${Account}:configuration-set/${ConfigurationSetName}` [CITED]
- Developer-guide IAM page (https://docs.aws.amazon.com/ses/latest/dg/control-user-access.html): for `ses:SendEmail` "To allow the user to send from any identity in your AWS account, set `Resource` to \*" and "To restrict the identities that a user is allowed to send from, set `Resource` to the ARNs of the identities". Its JSON examples use `"Version":"2012-10-17"` and `"Resource":"*"`. [CITED]
- No page read says whether the policy also needs the configuration-set ARN when the identity has a default configuration set, nor which identity (address or domain) SES evaluates for `newsletter@example.com` when only `example.com` is verified. Two web searches found nothing. Both stay `[ASSUMED]` (A1, A2 below).

**Minimal policy to paste (domain identity, placeholders chosen as real values):**
```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ses:SendEmail",
      "Resource": "arn:aws:ses:eu-central-1:123456789012:identity/example.com"
    }
  ]
}
```
`Version` string is the one the AWS page uses [CITED]. The region in the ARN must equal the `region` account option; say so in the guide. Console steps for it [CITED: https://docs.aws.amazon.com/IAM/latest/UserGuide/access_policies_create-console.html]: IAM console > Policies > Create policy > Policy editor "JSON" > paste > Next > Policy name > Create policy.

### 1.2 Quotas and sandbox
Sources: https://docs.aws.amazon.com/ses/latest/dg/quotas.html, https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html, https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas.html, https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html

- Sandbox, verbatim from the production-access page: "You can only send mail **to** verified email addresses and domains, or to [the Amazon SES mailbox simulator]", "You can send a maximum of 200 messages per 24-hour period", "You can send a maximum of 1 message per second". The quotas page repeats 200 per 24 hours and 1 per second. [CITED]
- Production: "you can send email to any recipient, regardless of whether the recipient's address or domain is verified. However, you still have to verify all identities that you use as 'From', 'Source', 'Sender', or 'Return-Path' addresses." The out-of-sandbox quota and rate "vary based on your specific use case" (no fixed number). [CITED]
- Quotas are per Region; sandbox status is per Region ("unique per each AWS Region"). Quotas "are based on the number of recipients, rather than on the number of messages." The 24-hour window "is calculated on a rolling time period." [CITED]
- Message size: SES v2 API "40 MB per message (after base64 encoding)", not adjustable (v1 API: 10 MB). Recipients: "50 recipients per message. A recipient is any 'To', 'CC', or 'BCC' address." Not adjustable. Messages over 10 MB "are subject to bandwidth throttling". [CITED]
- Errors when a quota is hit (API): `ThrottlingException`, with message `Daily message quota exceeded` or `Maximum sending rate exceeded`; SES "drops the message and doesn't attempt to redeliver it"; AWS advice: "wait for an interval of up to 10 minutes, and then retry". [CITED]
- Console: Account dashboard shows "Sending Limits" and "Daily email usage" (https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-monitor.html). [CITED]
- Request production access (console), verbatim steps: Amazon SES console > navigation panel "Account dashboard" > in the warning box "Your Amazon SES account is in the sandbox" choose "View Get set up page" then "Request production access" > pick "Marketing" or "Transactional" (the one describing the majority of mail) > "Website URL" > "Additional contacts" (up to 4 comma-separated addresses) > "Preferred contact language" (English or Japanese) > "Acknowledgement" check box > "Submit request". AWS Support "provides an initial response ... within 96 hours". There is no free-text use-case field on this page. A tip says verifying a domain first helps approval. [CITED]
- Sample default `--rate 20` is 0.33 mail per second, below the sandbox 1 per second. [derived from `SendCommand.java:91` `defaultValue = "20"` and the page]

### 1.3 Identities and Easy DKIM
Source: https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html

- Console path, verbatim: "In the navigation pane, under **Configuration**, choose **Identities**. ... Choose **Create identity**." Domain: "select **Domain**", enter the domain (not `www.`), Easy DKIM is the default ("SES default setting which uses Easy DKIM with a 2048 bit signing length"), "Choose **Create identity**". Then identity details page > **Authentication** tab > "Publish DNS records" > copy the three CNAME records to the DNS provider. Up to 72 hours for DNS propagation; status becomes "Verified" and DKIM configuration "Successful". If DNS is Route 53, SES can publish the records itself. [CITED]
- Email address identity: choose **Email address**, enter it, Create identity; "You should receive a verification email within five minutes"; click the link (expires after 24 hours; sender `no-reply-aws@amazon.com` or `no-reply-aws@verification.amazonses.com`). "Email addresses *are* case sensitive." [CITED] (Do not print those two AWS sender addresses in the docs unless the verify grep allow-lists `amazon.com` and `amazonses.com`.)
- Identities are per Region: "To send email from the same domain or email address in more than one AWS Region, you must create and verify a separate identity for each Region." Easy DKIM records differ per Region. [CITED] (also https://docs.aws.amazon.com/ses/latest/dg/regions.html)
- Domain verification covers every address on it: "you can send email from any subdomain or email address of the verified domain without having to verify each one individually." [CITED]

### 1.4 Configuration sets and default configuration set
Sources: https://docs.aws.amazon.com/ses/latest/dg/using-configuration-sets.html, .../creating-configuration-sets.html, .../managing-configuration-sets.html, .../edit-verified-domain.html, .../monitor-sending-activity.html

- What it gives: "Event destinations" (publish sends, deliveries, opens, clicks, bounces, complaints to other AWS services such as Amazon SNS or Firehose) and "IP pool management". "Reputation metrics" option "track bounce and complaint metrics in CloudWatch for emails sent using this configuration set. (Additional charges apply...)". Account-wide reputation is visible without a configuration set on the console Reputation metrics page and Account dashboard. [CITED]
- Create: Amazon SES console > under **Configuration**, **Configuration sets** > **Create set** > Configuration set name (up to 64 letters, digits, hyphens, underscores) > Create set. Event destinations are added afterwards (Events destination tab). [CITED]
- Assign as default at identity creation: optional checkbox "Assign a default configuration set" on the Create identity page. For an existing identity: Configuration > identity list > select the identity > tab **Configuration set** > **Edit** in the "Default configuration set" container > choose the set > Save changes. [CITED]
- Rules, verbatim: "Amazon SES only defaults to the assigned configuration set when no other set is specified at the time of sending." morimail sends no `ConfigurationSetName`, so the default applies. "A default configuration set at the email address level overrides a default configuration set at the domain level." "Default configuration sets will only be applied if the identity is verified." "If you delete a configuration set that's designated as the default ... your call to Amazon SES fails with a 'bad request' error." (maps to `BadRequestException`, permanent, so the sample records every mail as failed and continues; it does not stop). [CITED; mapping derived from `SesTransport.java:94-96`]
- Caveat to state in the guide: the identity page says an email address that only inherits verification from its domain "is limited to straightforward email sending" and names configuration sets under "advanced sending", while the identity-settings paragraph says mail from an unverified address under a verified domain "will use the settings for example.com". Safe wording: set the default on the identity that is verified and matches the From address (the domain identity). [CITED; the conflict is AWS's own]

### 1.5 SendEmail and common errors (re-checked today)
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html lists exactly these errors: `AccountSuspendedException` 400, `BadRequestException` 400, `LimitExceededException` 400, `MailFromDomainNotVerifiedException` 400, `MessageRejected` 400, `NotFoundException` 404, `SendingPausedException` 400, `TooManyRequestsException` 429. `FromEmailAddress`: "has to be verified". Success returns `MessageId`, and "It's possible for Amazon SES to accept a message without sending it" (virus attachment). [CITED]
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html lists: `AccessDeniedException` 403, `ExpiredTokenException` 403, `IncompleteSignature` 403, `InternalFailure` 500, `MalformedHttpRequestException` 400, `NotAuthorized` 401, `OptInRequired` 403, `RequestAbortedException` 400, `RequestEntityTooLargeException` 413, `RequestTimeoutException` 408, `ServiceUnavailable` 503, `ThrottlingException` 400, `UnknownOperationException` 404, `UnrecognizedClientException` 403, `ValidationError` 400. `InvalidSignatureException`, `SignatureDoesNotMatch` and `IncompleteSignatureException` are not on it. [CITED] All 15 plus the 8 above, minus the overlap, equal the library's sets except the three signature names, so architecture.md's "Differences" bullet on signature names stays true.

### 1.6 IAM user and access key (console, for step "credentials")
- Create user: IAM console > **Users** > **Create user** > User name > Next > permissions > Create user (https://docs.aws.amazon.com/IAM/latest/UserGuide/getting-started-workloads.html). The AWS example attaches the broad `PowerUserAccess` through a group; the guide must instead attach the customer managed policy from 1.1 (Set permissions > "Attach policies directly" is the standard option name; that exact label is not on the page, so write "attach the policy from step N to the user, directly or through a group" and do not quote a label). [CITED, label part ASSUMED]
- Create key: IAM console > **Users** > user name > **Security credentials** tab > **Access keys** section > **Create access key** > on "Access key best practices & alternatives" choose **Other** > **Next** > optional description tag > **Create access key** > on "Retrieve access key" choose **Show** or **Download .csv file**; "This is your only time to view or download the newly created access key". Each IAM user can have two access keys. [CITED: https://docs.aws.amazon.com/IAM/latest/UserGuide/access-keys-admin-managed.html]
- AWS recommends temporary credentials or IAM Identity Center over long-term user keys (same pages). One sentence of caveat in the guide, with the link; D-09 stays (IAM user, owner decision).

### 1.7 Differences found today (feed these into architecture.md "Differences from the AWS documentation", read 2026-12-02)
1. Console label: the create-identity page says Configuration > **Identities**; the edit-identity page says Configuration > **Verified identities**. The guide uses "Identities" (create page and `.env.sample`) and notes the list may be titled "Verified identities".
2. Throttling name: the SendEmail page lists `TooManyRequestsException` (429), the quotas-errors page says an exceeded daily quota or send rate raises `ThrottlingException` (CommonErrors, 400). Both are transient in the library; neither message text is read, so the sample cannot tell "daily quota" from "rate".
3. IAM resources: the service-authorization page marks `configuration-set` optional for `ses:SendEmail`; the developer-guide IAM page shows `"Resource":"*"`; nothing says what a default configuration set needs. Library sends none (A2 below).
4. Production-access form: Marketing/Transactional, website URL, up to 4 contacts, language, acknowledgement; no use-case text field; initial answer within 96 hours.
5. Default configuration set: deleted default set makes sends fail "bad request"; not applied for delegate senders; address-level overrides domain-level.
6. Quotas page re-read: 40 MB after base64 (v2), 50 recipients, sandbox 200 per 24 h and 1 per second. Equal to the code constants and to the existing architecture bullets "Size limit", "Recipients"; no change.
7. Message size after MIME: the manage-sending-quotas page says a 5 MB attachment becomes "~6.85 MB (about 137% of the original file size)" after MIME encoding. This agrees with the architecture note that the estimate is about 2.6% optimistic (base64 without line breaks).
8. Retry-After: no SES page read today names `Retry-After`. Absence of mention only; keep the bullet "WireMock only, SES not known to send it" (`[ASSUMED]`).

## Part 2: Code facts the docs must match

All read this session. Quotes are verbatim.

### 2.1 Transport options (SesTransportProvider.java)
- Provider id: `return "ses";` (line 53). Options, all `String` values (class Javadoc lines 18-29): `region` (required), `accessKeyId` (required), `secretAccessKey` (required), `sessionToken` (optional, blank counts as absent), `baseUrl` (optional; https, http for loopback only; default `https://email.<region>.amazonaws.com`, line 123: `baseUrl = "https://email." + region + ".amazonaws.com";`).
- Region rule, line 40: `Pattern.compile("[a-z]{2,5}(-[a-z]+)+-[0-9]{1,2}")`; message line 79: `"option region must be a region name such as eu-central-1"`.
- Unknown key message, lines 105-107: `"unknown option '" + option.getKey() + "' for the ses transport; known options: region, accessKeyId, secretAccessKey, sessionToken, baseUrl"`.
- No `TokenProvider`: line 120 `"the ses transport takes no TokenProvider (auth)"`; any non-null `auth` fails at account build.
- There are no timeout options. Fixed constants (SesTransport.java:55-56): `CONNECT_TIMEOUT = Duration.ofSeconds(10)`, `REQUEST_TIMEOUT = Duration.ofSeconds(30)`. Client is HTTP/1.1, no redirects (lines 122-126).
- Send path (line 57): `SEND_PATH = "/v2/email/outbound-emails"`.
- Option check is `IllegalArgumentException` naming the key, never the value (class Javadoc lines 31-34). `MailAccount.Builder.option` with a null value gives `NullPointerException` at `build()` (MailAccount.java Javadoc `@throws NullPointerException if an option key or value is {@code null}`): in the README example an unset secret variable makes `build()` throw NPE, so the example comment must say to set the variable first.

### 2.2 Body and call (SesTransport.java)
- One `Content.Simple` call (class Javadoc lines 47-51): "The HTML and the text body are both sent, as alternatives. Every attachment is a BASE64 part, and an attachment with a content ID is an INLINE part with that bare ID. The sender's display name is sent ... recipients and the reply-to address are sent as bare addresses".
- `requestBody` lines 257-303: `FromEmailAddress`, `Destination` (`ToAddresses`, `CcAddresses`, `BccAddresses`), `ReplyToAddresses`, `Content.Simple` with `Subject`, `Body.Html`, `Body.Text` (each `Data` + `Charset` `"UTF-8"`, lines 357-360), `Attachments` with `FileName`, `ContentType`, `ContentDisposition` (`"INLINE"` or `"ATTACHMENT"`), `ContentId`, `ContentTransferEncoding` `"BASE64"`, `RawContent`. No `ConfigurationSetName` is ever written (grep of requestBody: absent), so SESF-01 stays deferred. [VERIFIED: SesTransport.java:257-303]
- Display name rule (lines 316-355): bare address; `Name <address>` for plain ASCII; quoted string for other printable ASCII; RFC 2047 encoded-words of at most `MAX_WORD_BYTES = 45` UTF-8 bytes each (line 102) joined by a single space.
- Success is any 2xx, `send` returns nothing (lines 383-386).

### 2.3 Limits (SesTransport.java:55-78)
```
static final long MAX_MESSAGE_BYTES = 40_000_000L;      // line 60
static final int MAX_RECIPIENTS = 50;                    // line 62
static final int MAX_FILE_NAME = 255;                    // line 63
static final int MAX_TYPE_OR_ID = 78;                    // line 65
static final long JSON_ALLOWANCE = 16L * 1024;           // line 67
```
- Blocked extensions: 90 entries, comment lines 69-70: "Source: https://docs.aws.amazon.com/ses/latest/dg/attachments.html#mime-types, section 'SES unsupported attachment types', fetched 2026-11-30 (90 entries)". Count of quoted entries in lines 71-78 is 90 [VERIFIED: grep count run this session]. Compared case-insensitively on the text after the last dot (lines 196-203).
- `validate` order (Javadoc lines 164-174): recipient count, ASCII local parts, then per attachment file name length, extension, content type length, content ID length, size, then the estimated size. Non-ASCII local part check is on the part before the last `@` (lines 246-255); a non-ASCII domain is left to SES. Messages "name the field (to[2]), the file and the limit, never an address, the subject or a body". The estimate counts the 16 KiB allowance, attachments as base64 without line breaks and the escaped UTF-8 JSON length of the bodies; "about 2.6 percent more for line breaks, so a mail close to the limit can still be refused by SES". Lengths are Java chars.

### 2.4 Error mapping (SesTransport.java:82-97, 402-430)
Four sets (verbatim names; 7 + 10 + 2 + 7 = 26, the 26 the Context speaks of):
- `TRANSIENT_TYPES`: ThrottlingException, TooManyRequestsException, LimitExceededException, RequestTimeoutException, RequestAbortedException, InternalFailure, ServiceUnavailable.
- `AUTH_TYPES`: UnrecognizedClientException, InvalidSignatureException, SignatureDoesNotMatch, IncompleteSignature, IncompleteSignatureException, ExpiredTokenException, NotAuthorized, OptInRequired, SendingPausedException, AccountSuspendedException.
- `SENDER_TYPES`: AccessDeniedException, MailFromDomainNotVerifiedException.
- `PERMANENT_TYPES`: MessageRejected, BadRequestException, NotFoundException, ValidationError, RequestEntityTooLargeException, MalformedHttpRequestException, UnknownOperationException.

Rule (lines 391-401, code 423-429): type from header `x-amzn-ErrorType`, else body `__type`, else body `code`; cut before the first colon, then after the first `#`; kept only if `[A-Za-z][A-Za-z0-9]{0,63}` (line 97). Known type decides. With no known type: 429, 408 and 5xx transient; 401 and 403 `AuthRequiredException`; anything else permanent. Message text: `"SES SendEmail failed: HTTP " + status + ", code " + (type == null ? "-" : type) + ", request-id " + (requestId == null ? "-" : requestId)` (lines 407-408). `Retry-After` read as whole seconds only (lines 469-472). I/O error: `TransientMailException("SES SendEmail failed: no response (" + ...)` (lines 377-378).

Exception names for the table: transient = `TransientMailException`, auth = `AuthRequiredException`, sender = `SenderRejectedException`, permanent = `PermanentMailException`. Row order of `SesErrorMappingTest.errorTypeRows` (lines 108-133) is exactly the order in 11-LIVE-FINDINGS.md and in the sets above read top to bottom by category: Throttling, TooManyRequests, LimitExceeded, RequestTimeout, RequestAborted, InternalFailure, ServiceUnavailable, UnrecognizedClient, InvalidSignature, SignatureDoesNotMatch, IncompleteSignature, IncompleteSignatureException, ExpiredToken, NotAuthorized, OptInRequired, SendingPaused, AccountSuspended, AccessDenied, MailFromDomainNotVerified, MessageRejected, BadRequest, NotFound, ValidationError, RequestEntityTooLarge, MalformedHttpRequest, UnknownOperation. [VERIFIED: SesErrorMappingTest.java:108-133, `statusRows` 147-155]

### 2.5 Environment variables (LiveSesTest.java:38-51 Javadoc, 98-105)
`MORIMAIL_DEV_SES_REGION` (required), `MORIMAIL_DEV_SES_ACCESS_KEY_ID` and `MORIMAIL_DEV_SES_SECRET_ACCESS_KEY` (required), `MORIMAIL_DEV_SES_SESSION_TOKEN` (optional), `MORIMAIL_DEV_SES_FROM` (required), `MORIMAIL_DEV_SES_TO` (required; must be verified in the sandbox), `MORIMAIL_DEV_SES_UNVERIFIED_FROM` (optional probe), `MORIMAIL_DEV_SES_SIZE_PROBE` (optional, "sends one mail with a 29,980,000-byte attachment"). Run: `set -a; . ./.env; set +a` then `./mvnw -B -ntp -Plive test -pl morimail -Dtest=LiveSesTest`. Test class tag `live` (line 76). Unset variables make the test skip (line 124 message).

### 2.6 Sample account files
`example-campaign/account-ses.properties` keys: `account.id=ses-main`, `transport=ses`, `from=newsletter@example.com`, `region=eu-central-1`, `accessKeyId=AKIAIOSFODNN7EXAMPLE`, `secretAccessKeyEnv=MAIL_SES_SECRET_ACCESS_KEY`, commented `# sessionTokenEnv=MAIL_SES_SESSION_TOKEN`. `dev-account-ses.properties`: `account.id=ses-dev`, `transport=ses`, `region=${MORIMAIL_DEV_SES_REGION}`, `accessKeyId=${MORIMAIL_DEV_SES_ACCESS_KEY_ID}`, `from=${MORIMAIL_DEV_SES_FROM}`, `secretAccessKeyEnv=MORIMAIL_DEV_SES_SECRET_ACCESS_KEY`, commented `# sessionTokenEnv=MORIMAIL_DEV_SES_SESSION_TOKEN`. [VERIFIED: files read, same session]
- `AccountFile.java:94-98`: for `ses` the required keys are `from`, `region`, `accessKeyId`, `secretAccessKeyEnv`; `transport` absent or blank means `graph`; any other value stops pre-flight with "key 'transport' must be graph or ses" (line 103). `sessionTokenEnv` present but naming an unset variable fails pre-flight (STATE.md Phase 11 decision), so it ships commented out.
- Observed today: the dry run of the example campaign with `account-ses.properties` and `MAIL_SES_SECRET_ACCESS_KEY` unset exits 0 and writes 5 mails ("dry run: 5 mails written to ..."), so the guide can say the dry run needs no environment variable for the example file. [VERIFIED: ran `java -jar morimail-sample-serial/target/morimail-sample-serial-0.3.0-SNAPSHOT.jar send ... --dry-run`, output to the scratchpad]. The dev file's dry run needs the `${...}` variables (11-UAT test 5).
- `.env.sample` SES section (lines 59-100 of the file): path hints "AWS console > your user name (upper right) > Security credentials > Access keys > Create access key" (differs from AWS IAM page, see 1.6; also in an empty account the signed-in principal is the root user, so this shortcut would create a root key: `[ASSUMED]`) and "Amazon SES console > Configuration > Identities > Create identity" (agrees with 1.3). The sandbox hint for `MORIMAIL_DEV_SES_TO` agrees with 1.2. Recommendation: correct the access-key hint in `.env.sample` to the IAM path in the same plan as the guide (CONTEXT: "or the planner corrects both").

### 2.7 Retry behaviour that D-13 must describe correctly (SendCommand.java)
- `DEFAULT_RETRY_WAIT = Duration.ofSeconds(30)`, `MAX_RETRY_WAIT = Duration.ofMinutes(5)`, `MAX_ATTEMPTS = 4` ("One attempt plus three retries") (lines 99-104). A `TransientMailException` is retried up to 3 times with `retryAfter` or 30 s (capped at 5 min, never below the `--rate` spacing); on the 4th failure the row is journaled `failed`, the run continues with the next row (lines 394-419) and the exit code is 1 when any row failed (line 428). `SenderRejectedException` and `AuthRequiredException` stop the run with exit 3 (lines 387-396). The journal skips only keys recorded `accepted` (Journal.java:79-81), so failed rows are sent again on the next run.
- Consequence for the daily quota: an exhausted quota (`ThrottlingException`, transient) does not stall the run forever. Each remaining row waits about 90 s (three 30 s waits, SES sends no `Retry-After` that anyone has seen) and ends `failed`; the run ends with exit 1; a rerun after the 24-hour window has room sends exactly those rows. AWS suggests waiting up to 10 minutes between retries, longer than the sample's 30 s. Write this plainly; replace the CONTEXT wording "can stall".
- At-least-once (open review item WR-02, `.planning/.../11-REVIEW.md`): `send` maps every `IOException` including a timeout to `TransientMailException` (SesTransport.java:377-378), so a timeout after SES accepted the request is retried and can deliver twice; the journal records only the last outcome of the attempts. State the behaviour in the guide and in "Delivery semantics" without citing "WR-02" (a public reader cannot resolve planning IDs; review item IN-01 already complains about that). The decision on a fix is the owner's and open; docs describe the current behaviour.
- Retries also do not distinguish the A6 30 s timeout: a body near 40 MB needs about 11 Mbit/s upload (architecture.md line 54).

## Part 3: Doc structure facts (line numbers at 2026-12-02, HEAD 59f8bd7)

### docs/spec.md (532 lines)
| Lines | Content | Needed change |
|-------|---------|---------------|
| 1-8 | title `# Spec: morimail - Java mail library MVP with a serial-mail sample (Microsoft Graph, Entra app-only)`, Status line 3 `draft for implementation with Claude Code, lean revision`, Date 4 | D-02 refresh title/status to name SES as second built-in transport |
| 10-19 | 1. Goal; line 14 "The MVP ships one transport: Microsoft Graph" | rewrite for two built-in transports (leave the MVP completion sentence on line 17 as the MVP definition) |
| 21-32 | 2. Scope, In scope; line 28 "Graph is the first built-in transport", line 29 Entra client | name SES next to Graph (D-02) |
| 34-52 | Out of scope; line 38 `- SMTP, SES, Gmail transports.`; line 41-42 "Sending HTML and text as two alternative parts (section 6.1)" is a Graph limit | drop SES from line 38, point to 10.5; mark line 42 as Graph-only |
| 54-69 | Registry and dependency requirements; line 63 "Expected later: ... SES through its SMTP endpoint or a hand-signed HTTP call. Check these when they are built"; line 64 `morimail-ses` external-jar example, "None is built in the MVP"; line 66 "(SES and password SMTP will not use one)" | rewrite 63, 64, 66 per D-02 (SES is a hand-signed SES v2 REST call; keep the general external-jar rule) |
| 71-85 | 3. Technology table | line 77 HTTP "Graph and token endpoint" and line 79 "Token and JWT" can gain "and SES SendEmail" / "SigV4 signing on JDK crypto"; optional but cheap |
| 87-112 | 4. Layout; ses package missing between lines 93-94; docs list lines 98-101 | add `de.morisoft.morimail.ses   SES transport (SigV4 signer included)` and `ses-setup.md` ; import rules lines 109-112 name only `graph` and `entra`: add `ses` (architecture.md line 14 already does) |
| 229-245 | 6.3 Error mapping: 3-column table `| Response | Exception | Live status (2026-11-22) |`; wording "Confirmed ...", "WireMock only", "Not provoked live (WireMock only)" | the model for 10.5 tables |
| 341-361 | 9. Admin setup guide (`docs/entra-setup.md`) | add a short pointer line to `docs/ses-setup.md` and 10.5 (D-02) |
| 363-395 | 10. Testing and milestones; 10.1 Tests (line 377 "Live test: one JUnit test tagged `live`"); 10.2 milestone table 385-391 (rows 1-5) | optional one-line mention of `LiveSesTest` in 10.1 or only inside 10.5 |
| 397-405 | 10.3 Milestone 6: inline images, implemented in 0.2.0 | pattern for 10.5 heading |
| 407-420 | 10.4 Milestone 6, continued | 10.5 goes after line 420, before `## 11.` at line 422 |
| 449-461 | 12. Open decisions table; line 456 "HTML plus text both supplied on Graph" | add "(Graph)" so it does not read as global; SES sends both |
| 476-484 | 13.2 Coordinates; line 481 "Later external transports follow the pattern `morimail-<transport>`, for example `morimail-ses`." | change the example (D-02) |
| 509-532 | Bibliography (Microsoft/Sonatype entries) | do not add AWS entries; cite AWS pages inline by URL plus read date as architecture.md does (discretion) |

### docs/architecture.md (99 lines)
- Line 3 intro: "...every difference from the Microsoft documentation" -> add "and the AWS documentation".
- Contracts, lines 5-16: line 9 already says registry `graph`, `ses`; line 11 "The Graph transport sends once and retries only a 401" -> add that `ses` sends once and never retries; lines 14-16 already name `ses`.
- "Deviations from the spec" table, lines 18-44: 3 columns `| Spec | morimail | Reason |`. Rows to add (discretion): `§10.5 (unknown 401/403)` for A3; `§10.5 (error table)` for the live status; the `§6.3 (live results)` row (line 34) is the model.
- "SES transport: defaults to check in the live test", lines 46-60: A3, A1, A2, Retry-After, A6, size estimate, A4, bare recipients, HTTP/1.1, A7, A8. Replace per D-07; intro line 48 says "The full description ... follows in Phase 12".
- "Differences from the Microsoft documentation", lines 62-84 (leave).
- "Differences from the AWS documentation", lines 86-99: "Read on 2026-11-30 (Plans 10-01 to 10-03)"; bullets: Subject charset (A5), Unsupported attachment types, Transfer encoding, ContentType, Signature error names (line 94: A1 hypotheses), Size limit, Length limits, Recipients, Error types, last bullet "Plans 10-01 to 10-03 found no further difference" (line 99, must be rewritten when today's differences are added).

### docs/entra-setup.md (240 lines) skeleton to mirror
`# Setting up ...` (1), intro paragraph (3), `## Before you start` (5; bullets, then "The repository is public..." paragraph at 16, "All values shown are examples" at 18), steps `## 1. Register the app` (20), `## 2. Create a certificate` (29), `## 3. Grant Mail.Send` (69), `## 4. The union trap` (108), `## 5. The delay` (121), `## 6. Required roles` (129), `## 7. The sending mailbox` (134), `## 8. Fill in account.properties` (146; a key/value table at 156-164), `## 9. Verify with the sample` (172; steps (a) build, (b) dry run, (c) one real mail with `--limit 1`, (d) the campaign, (e) the same command again, then an Exit codes table at 212-217 and "What to do for exit 3" list), `## Not yet verified live` (231). Commands use `java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account ... --campaign ... [--dry-run --out ...|--limit 1]`. Entra guide copies the campaign to `~/morimail-campaigns/first-test` outside the repo.

### README.md (232 lines)
| Lines | Content | Change |
|-------|---------|--------|
| 3 | intro: "The built-in transport is Microsoft Graph, authenticated as an Entra app..." | name both transports (D-15) |
| 5 | "Setup is in docs/entra-setup.md. The contracts and the deviations from the Microsoft documentation ... architecture.md" | link `docs/ses-setup.md`; "Microsoft and AWS documentation" |
| 7-9 | Status | unchanged |
| 11-21 | Coordinates; line 17 `<version>0.2.0</version>`; line 21 "0.2.0 is the current release on Maven Central. It adds inline images and the `morimail-html` helper." | 0.3.0 and "0.3.0 adds the Amazon SES transport." (D-14) |
| 23-72 | Quick start (Graph, `MailAccount.builder("entra-main")`...) | stays |
| 74-103 | Inline images; line 103 Graph attachment limits | SES section may go before or after (discretion) |
| 105-153 | morimail-html; line 113 `<version>0.2.0</version>` | **also 0.3.0** (one version for all modules, spec 13.2 and release.md step 8 "four versions") |
| 155-182 | Serial-mail sample; dry-run commands lines 173-178; line 180 "For a real send, follow docs/entra-setup.md. The sample sends no `saveToSentItems`..." | add SES dry run with `morimail-sample-serial/example-campaign/account-ses.properties` and `dev-account-ses.properties`; "For a real send ... or docs/ses-setup.md" |
| 184-207 | Development setup ("test tenant and a test app registration"; live test `./mvnw -B -ntp -Plive test -pl morimail`; dev account files) | add `MORIMAIL_DEV_SES_*` and `LiveSesTest`; add "or a test AWS account" |
| 209-214 | What morimail is not; line 212 Exchange limits; 213 3 MiB; 214 "One body per mail on Graph" | prefix the Graph bullets "On Graph"; add SES bullets (D-16) |
| 216-220 | Delivery semantics | name both transports (SES sends once, no retry) |
| 222-224 | Tests (throwaway keystore) | unchanged |

### README SES example (compile-verified)
Scratch file `/tmp/claude-1000/-home-coder-morimail/f08a1a2c-217c-49ae-b3ed-cec86a639c47/scratchpad/readme-ses/src/SesQuickStart.java`, compiled with `javac --release 17 -d out -cp /home/coder/morimail/morimail/target/classes src/SesQuickStart.java` (printed COMPILED) and run with Jackson 2.23.0 on the classpath: `MailAccount.builder(...).build()` succeeded and the run stopped only at `attachments[0]: file info.pdf not found` from `Mail.build()`. [VERIFIED: commands run this session]. Use this body (it mirrors the Graph quick start; `auth(...)` removed, options added):
```java
MailAccount account = MailAccount.builder("ses-main")
    .transport("ses")
    .option("region", "eu-central-1")
    .option("accessKeyId", "AKIAIOSFODNN7EXAMPLE")
    .option("secretAccessKey", System.getenv("MAIL_SES_SECRET_ACCESS_KEY"))
    .defaultFrom("newsletter@example.com")
    .build();
Mailer mailer = Mailer.of(account);
```
inside a `public class` with `import de.morisoft.morimail.*; import java.nio.file.Path; import java.util.Map;` and `throws MailException`. Use only `System.getenv(...)` for the secret; never the AWS example secret string. The README sentence must say the variable has to be set (a null makes `build()` throw `NullPointerException`).

Cheap re-check for the plan (leaves nothing in the repo): extract the final README snippet to a scratch dir outside the repo and run `javac --release 17 -d OUT -cp morimail/target/classes File.java` (needs `./mvnw -B -ntp -o -DskipTests package -pl morimail` first if `morimail/target/classes` is stale; it exists today).

## Part 4: Live-status source summary (for the spec tables)

Source: `.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-LIVE-FINDINGS.md` (read in full this session). Live run: owner, 2026-12-01, `LiveSesTest`, 7 tests, 0 failures; the `UnrecognizedClientException` row from the Phase 11 UAT test 4 on 2026-12-01 (sample sent a real request signed with the AWS example key; HTTP 403; sample exit 3).

**Error table (26 + 4 rows). Only these 3 error-type rows are live-confirmed; the other 23 are "WireMock only".**

| # | Error type | Exception | Status code in test | Draft live-status cell |
|---|---|---|---|---|
| 1-7 | ThrottlingException (400), TooManyRequestsException (429), LimitExceededException (400), RequestTimeoutException (408), RequestAbortedException (400), InternalFailure (500), ServiceUnavailable (503) | `TransientMailException`, with `Retry-After` when present (seconds only) | as shown | WireMock only |
| 8 | UnrecognizedClientException (403) | `AuthRequiredException` | | Confirmed: HTTP 403 for an access key id AWS does not know (the AWS example key), sample stopped with exit 3 (2026-12-01) |
| 9 | InvalidSignatureException (403) | `AuthRequiredException` | | Confirmed: HTTP 403 for a wrong secret (2026-12-01). Not on the AWS CommonErrors page (read 2026-12-02) |
| 10-17 | SignatureDoesNotMatch (403), IncompleteSignature (403), IncompleteSignatureException (403), ExpiredTokenException (403), NotAuthorized (401), OptInRequired (403), SendingPausedException (400), AccountSuspendedException (400) | `AuthRequiredException` | | WireMock only (add for SignatureDoesNotMatch: "not seen live; the live wrong-secret case answered InvalidSignatureException") |
| 18-19 | AccessDeniedException (403), MailFromDomainNotVerifiedException (400) | `SenderRejectedException` | | WireMock only |
| 20 | MessageRejected (400) | `PermanentMailException` | | Confirmed: HTTP 400 for a sender SES had not verified (2026-12-01) |
| 21-26 | BadRequestException (400), NotFoundException (404), ValidationError (400), RequestEntityTooLargeException (413), MalformedHttpRequestException (400), UnknownOperationException (404) | `PermanentMailException` | | WireMock only |
| 27 | no known type, 401 or 403 | `AuthRequiredException` | statusRows | WireMock only; owner decision A3 of 2026-12-01 |
| 28 | no known type, 408, 429 or 5xx | `TransientMailException` | statusRows | WireMock only |
| 29 | no known type, any other 4xx | `PermanentMailException` | statusRows | WireMock only |
| 30 | dropped connection or timeout | `TransientMailException` | droppedConnectionIsTransient, timeoutIsTransient | WireMock only |

Never copy the request id from 11-LIVE-FINDINGS.md or 11-UAT.md (a real id, public-repo hygiene); write "request id present".

**Response headers (D-06 second table):** `x-amzn-RequestId` live-confirmed (present in both live error lines; read only from this header). Error type names seen live: InvalidSignatureException, MessageRejected (10-UAT) and UnrecognizedClientException (11-UAT). `x-amzn-ErrorType` as the source of the type: WireMock only (not reported live whether SES sent the type in this header or in the body). `Retry-After`: WireMock only.

**Limits (D-06):**
| Limit | Value | Status |
|---|---|---|
| Message size after base64 | 40,000,000 bytes (estimate) | WireMock only; live: a 29,980,000-byte attachment was accepted in about 1 s; boundary never sent live (probe deferred by the owner) |
| Recipients across To, Cc, Bcc | 50 | WireMock only |
| File name | 255 | WireMock only; counted in Java chars; AWS states no unit |
| Content type | 78 | WireMock only; Java chars |
| Content ID | 78 | WireMock only; Java chars |
| Non-ASCII local part | rejected | WireMock only |
| Blocked extensions | 90 entries, dated 2026-11-30 | WireMock only |

**Live send cases:** SigV4 accepted (four sends), plain HTML plus text, umlaut subject and multi-word RFC 2047 sender name (displays correctly), PDF attachment, inline image through bare cid (shows in the HTML body): all live-confirmed ("accepted"; for plain and PDF it was not reported that both alternatives were seen or that the PDF opens: keep the evidence wording "accepted"). Session token header: WireMock only.

**Follow-ups from 11-LIVE-FINDINGS.md / 10-UAT.md / architecture.md (A1-A8):**
- A1 signature error names: `InvalidSignatureException` confirmed live; `SignatureDoesNotMatch` not seen; both absent from AWS CommonErrors (re-read 2026-12-02).
- A2 request id: confirmed, `x-amzn-RequestId` only. A3: settled, owner 2026-12-01 (unknown 401/403 = `AuthRequiredException`; SES-07 wording already aligned in REQUIREMENTS). A4 encoded-words: live umlaut case displayed correctly. A5 UTF-8 subject: settled by the live umlaut send. A6 30 s timeout: unchanged, not probed. A7 default port stripped before signing. A8 region pattern.
- Deferred (owner 2026-12-01): live probes for the 40,000,000-byte boundary and `AccessDeniedException`; re-open if a live failure shows a mapping or limit wrong.
- WR-02 (at-least-once after I/O error) open in `11-REVIEW-DISPOSITION.md`; WR-01 (`${NAME}` in keys of the other transport still expanded) open: the guide's "Fill in account.properties" must not tell users to copy a Graph file and flip `transport` (it can fail pre-flight on an ignored key).
- CI on Temurin 17 was green for Phase 10 code (10-UAT test 5, run 46590870012).

## Architecture Patterns

### Recommended content structure (documents, not code)

**`docs/ses-setup.md`** (mirror entra-setup; criterion 1 order). Console paths in parts 1.2-1.6.
1. Title, one-paragraph intro ("from an empty AWS account to a serial mail whose second run sends nothing"), pointer to spec 10.5.
2. Before you start: AWS account with permission to use SES and IAM; a domain whose DNS you control (for DKIM); JDK 17 and a checkout; files with real values stay outside the repo (`~/morimail-keys`-style directory); examples use `123456789012`, `example.com`, `example.org`, the AWS example key.
3. Step 1 Region (identities, sandbox, quotas, DKIM are per Region; `region` option must match; the regex).
4. Step 2 Identity (domain + Easy DKIM main path; three CNAMEs; up to 72 hours; side note single email address, case-sensitive, recipients need verifying too in the sandbox).
5. Step 3 Sandbox and production (sandbox numbers with the 2026-12-02 read date; verify recipient identities; request production access steps; 96 hours).
6. Step 4 Minimal IAM policy + user + access key (policy from 1.1, console paths 1.6; one sentence AWS caveat about long-term keys).
7. Step 5 Credentials for the sample (literal `accessKeyId`, secret via `read -rs MAIL_SES_SECRET_ACCESS_KEY && export MAIL_SES_SECRET_ACCESS_KEY` (same pattern as entra-setup line 36), temporary credentials paragraph D-09).
8. Step 6 Optional default configuration set (1.4; morimail sends none; deleted default set fails mails; add the config-set ARN to the policy if `AccessDeniedException` follows `[ASSUMED]`).
9. Step 7 Quotas and delivery notes (daily quota 2.7 wording, at-least-once, "accepted is not delivered" with the `MessageId` quote from 1.5).
10. Step 8 Fill in `account.properties` (key table like entra-setup 156-164: `account.id`, `transport` = `ses`, `from`, `region`, `accessKeyId`, `secretAccessKeyEnv`, `sessionTokenEnv`; copy `example-campaign/account-ses.properties`; not `baseUrl`, per default 5).
11. Step 9 Verify with the sample: (a) build, (b) dry run (no env var needed for the example file), (c) `--limit 1` to a verified recipient, (d) the campaign, (e) rerun prints `accepted 0, skipped <rows>, failed 0`; exit-code table incl. exit 3 causes for SES (`UnrecognizedClientException`, `InvalidSignatureException`, `ExpiredTokenException`, `SendingPausedException`, `AccessDeniedException` -> check policy resource ARN and Region), exit 1 for failed rows (quota, throttling), exit 2 pre-flight.
12. Not yet verified live (list below).

**`docs/spec.md` 10.5** (discretion on split; suggested): 10.5.1 Options (the five account options, no `TokenProvider`, fixed timeouts 10 s / 30 s, `baseUrl` as public option); 10.5.2 Call and body (endpoint `POST https://email.<region>.amazonaws.com/v2/email/outbound-emails`, SigV4 service `ses`, `Content.Simple`, both bodies, attachment/inline parts, bare recipients, display name encoding); 10.5.3 Limits and headers table; 10.5.4 Error mapping table (26 + 4 rows); 10.5.5 Setup guide bullet list (D-03); closing line pointing to architecture.md for deviations. Use the 6.3 lead sentence style: "Checked against real responses in the owner's live test on 2026-12-01; the last column says which rows were seen live."

**Pattern for table cells:** `Confirmed: <one short evidence phrase and date>` or `WireMock only`.

### Anti-Patterns to Avoid
- Copying numbers from research notes or memory: take sandbox numbers only from today's page (1.2) with the read date.
- Quoting planning IDs (WR-02, A3, D-13, "Phase 11") in public docs without saying what they are; the guide describes behaviour, architecture.md may use A1-A8 (it already does).
- Mentioning `baseUrl` in `ses-setup.md` (default 5). Spec 10.5 and architecture may mention it.
- Writing `ASIA` examples as full 20-character keys; write `ASIA...` prose only.
- Telling users to copy a Graph `account.properties` and add `transport=ses` (WR-01).

## Don't Hand-Roll
| Problem | Don't build | Use instead | Why |
|---------|-------------|-------------|-----|
| Checking the README snippet | a new test class in the repo | scratch file in the scratchpad + `javac --release 17 -cp morimail/target/classes` | no file left in the repo; proves "compiles as written" |
| Live-status wording | new evidence | 11-LIVE-FINDINGS.md rows | owner decision: do not upgrade any row |
| IAM/ARN/console wording | memory | the URLs above, with read date | criterion 1 |

## Common Pitfalls
1. **Stale README versions.** README has two `0.2.0` dependency blocks (lines 17 and 113) plus the release sentence (line 21). Change all three (D-14).
2. **Hygiene regex false alarms.** A naive `\b[0-9]{12}\b` hits the zero GUID (`000000000000`). Use the boundary-safe command in "Verification" (tested). AWS verification sender addresses (`no-reply-aws@...`) trip an address check; do not print them or allow-list `amazon.com`/`amazonses.com`.
3. **Real request id leakage.** 11-LIVE-FINDINGS.md holds a real request id; do not copy it.
4. **Overstating live status.** "Accepted" is all that was reported for plain and PDF sends; do not write "both alternatives arrived" or "PDF opens".
5. **IAM overclaims.** State the identity-ARN policy as the documented format, and list the two unconfirmed questions under "Not yet verified live". `AccessDeniedException` is `SenderRejectedException` in morimail, exit 3.
6. **Sandbox rate vs the sample.** Default `--rate 20` is below 1/s; a `--rate 120` or more would exceed the sandbox 1 per second and give transient `ThrottlingException` ("Maximum sending rate exceeded").
7. **Region mismatch.** Identity region, IAM ARN region and the `region` option must match; `MessageRejected` (unverified From) and `AccessDeniedException` are the symptoms. [derived from 1.3 and 1.1]
8. **Per-recipient quota counting.** A mail with 5 recipients counts 5 against the 200 (AWS). The sample sends one recipient per mail.
9. **`option(key, null)` NPE** if the secret variable is unset in the README example (see 2.1).
10. **`sessionTokenEnv` ships commented out**; temporary credentials need the `#` removed and the variable set, else pre-flight exit 2.

## Code Examples
See "README SES example (compile-verified)" in Part 3 and the policy JSON in 1.1. The README account example above mirrors the Graph quick start at README lines 39-44 (builder, `defaultFrom`, `build()`); the `Mail.using("ses-main")...` part is identical to the Graph quick start with the account id changed.

## State of the Art
| Old approach | Current | Impact |
|--------------|---------|--------|
| Spec 2: "SES through its SMTP endpoint or a hand-signed HTTP call. Check these when they are built" | Built in 0.3.0 as hand-signed SES v2 REST, no SDK, proven live on 2026-12-01 | rewrite per D-02 |
| `morimail-ses` external jar example (spec 2, 13.2) | not the plan for SES | keep the general rule, change the example |
| architecture "defaults to check in the live test" | settled by the owner's run | replace per D-07 |

## Runtime State Inventory
Not applicable (documentation phase, no rename or migration).

## Assumptions Log
| # | Claim | Section | Risk if Wrong |
|---|-------|---------|---------------|
| A1 | A policy with only the identity ARN is enough for `ses:SendEmail` from `newsletter@example.com` when only the domain `example.com` is verified | 1.1 | `AccessDeniedException` (exit 3) on first real send; fix is a wider `Resource`. List under "Not yet verified live". The owner's live run used a policy of unknown shape |
| A2 | No configuration-set ARN is needed in the policy when the identity has a default configuration set and morimail sends none | 1.4, step 6 | `AccessDeniedException` after step 6; guide states the fix (add `arn:aws:ses:eu-central-1:123456789012:configuration-set/<name>`). Unverified |
| A3 | The IAM console label "Attach policies directly" on the create-user permissions page | 1.6 | wording only; avoid quoting it |
| A4 | The upper-right "Security credentials" shortcut would create a root key in an empty account | 2.6 | only affects the `.env.sample` correction rationale; the IAM path itself is [CITED] |
| A5 | SES sends no `Retry-After` (no page read names it; none seen live) | 1.7 item 8 | wording only: say "WireMock only" |
| A6 | Choosing "Marketing" vs "Transactional" for a serial mail | 1.2 | wording only; guide says "the one that describes most of your mail" |

## Open Questions (RESOLVED)
1. **IAM resource for the domain case (A1) and the default configuration set (A2).** What we know: the AWS pages give the ARN format and mark `configuration-set` optional. Unclear: the exact evaluation. Recommendation: document the identity ARN, list both in "Not yet verified live", ask the owner to confirm with the first real run. Not blocking. RESOLVED: Plan 12-02 Task 1 puts the identity ARN in the step 4 policy, gives the configuration-set ARN as the fix for an `AccessDeniedException` in step 6, and lists both questions under "Not yet verified live"; the owner's UAT after the phase (the first real run) answers them.
2. **WR-02 owner decision.** Docs describe today's behaviour (timeout retried, possible duplicate); if the owner changes the mapping later, the guide and "Delivery semantics" change with it. Not blocking. RESOLVED: the docs describe today's behaviour: Plan 12-01 Task 1 (spec 10.5 "Call and body": a timeout after SES received the request is transient and a retry can deliver twice), Plan 12-01 Task 3 (A6 and the contract "The SES transport sends once and never retries."), Plan 12-02 Task 1 (guide step 7, at-least-once note) and Plan 12-03 Task 2 (README "Delivery semantics"). WR-02 itself stays an open review item for the owner; changing the mapping later re-opens these four places.
3. **Which sentence goes in `docs/release.md`.** Deferred (CONTEXT). No action. RESOLVED: deferred in 12-CONTEXT.md "Deferred Ideas" (size: fast; re-open if a release ships with a stale README); no plan in this phase touches `docs/release.md`.

## Environment Availability
| Dependency | Required by | Available | Version | Fallback |
|------------|-------------|-----------|---------|----------|
| JDK | README compile check, `mvnw` | yes | Temurin 21.0.13.1 (`--release 17`) | none needed |
| `morimail/target/classes` | README compile check | yes (exists) | 0.3.0-SNAPSHOT | `./mvnw -B -ntp -o -DskipTests package -pl morimail` |
| Sample jar `morimail-sample-serial/target/morimail-sample-serial-0.3.0-SNAPSHOT.jar` | dry-run check of the guide commands | yes | 0.3.0-SNAPSHOT | `./mvnw -B -ntp -o -DskipTests package -pl morimail-sample-serial -am` |
| Maven wrapper offline repository | `./mvnw -B -ntp -o verify` | yes (`~/.m2` populated, Jackson 2.23.0 present) | | none |
| AWS account / network to AWS | not needed | n/a | | docs only; the plans must not call AWS or send mail |

## Validation Architecture
Skipped: `workflow.nyquist_validation` is `false` in `.planning/config.json` (read this session). Verification approach for the plans:

**Per plan (cheap, repo-local), shell note:** the agent shell defines `grep` as a function; start every command with `unset -f grep 2>/dev/null;` as Phase 11 did (11-01-PLAN.md line 133).

1. Non-example values, on the four changed files `F="docs/ses-setup.md docs/spec.md docs/architecture.md README.md"` (baseline on the current files is empty for keys, 12-digit numbers and ARNs; tested):
   - Access keys: `grep -ohE '(AKIA|ASIA)[A-Z0-9]{16}' $F | grep -vx AKIAIOSFODNN7EXAMPLE` expects no output.
   - Account ids: `grep -ohE '(^|[^0-9A-Za-z-])[0-9]{12}([^0-9A-Za-z-]|$)' $F | grep -vE '123456789012'` expects no output (self-tested: it flags `:210987654321:` and ignores the zero GUID).
   - ARNs: `grep -ohE 'arn:aws[^ "`]*' $F | grep -vE ':(123456789012|\$\{Account\})[:/]'` expects no output (the `${Account}` form allows quoting AWS's own format).
   - Secrets: `grep -c 'wJalr' $F` expects 0 for each file (ROADMAP gate: example secret only in SigV4Test and `.planning`).
   - Request ids and GUIDs: `grep -ohE '[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' $F | grep -vx 00000000-0000-0000-0000-000000000000` expects no output (current files contain only the zero GUID).
   - Addresses: `git diff -U0 | grep '^+' | grep -v '^+++' | grep -oE '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]+' | grep -vE '@example\.(com|org)$'` expects no output for the added lines (the spec legitimately holds `stephan@morisoft.de`, so check added lines only, as 11-01-PLAN did). Run it on `docs/ses-setup.md` whole (a new file) with `grep -oE` directly.
   - Hosts: `grep -ohE 'https?://[^/ )>"`]+' docs/ses-setup.md | sort -u` must show only `docs.aws.amazon.com`, `console.aws.amazon.com`, `aws.amazon.com` and `github.com`/`example.com`/`example.org` (current baseline hosts in other docs: central.sonatype.*, github.com, graph/login/learn.microsoft*, maven.apache.org, learning.postman.com).
   - Home paths: `grep -nF '/home/' $F` expects no output.
2. Table consistency: the 26 error types in the spec 10.5 table equal the set in `SesTransport.java` (reuse the extraction from 11-01-PLAN.md line 165: `sed -n '/TRANSIENT_TYPES = Set.of(/,/"UnknownOperationException");/p' ... | grep -oE '"[A-Za-z]+"'` gives 26 names), each present as a table row; exactly three rows say `Confirmed` (`UnrecognizedClientException`, `InvalidSignatureException`, `MessageRejected`) and the rest `WireMock only`.
3. README example: compile with `javac --release 17` against `morimail/target/classes` from a scratch directory (Part 3). Re-run after any edit of that snippet.
4. Guide commands: the dry-run command with `morimail-sample-serial/example-campaign/account-ses.properties` run into a scratch `--out` directory, expecting `dry run: 5 mails written to` and exit 0 (observed today).
5. Offline build: `unset -f grep 2>/dev/null; for v in $(env | cut -d= -f1 | grep '^MORIMAIL_DEV_'); do unset "$v"; done; ./mvnw -B -ntp -o verify` expects BUILD SUCCESS (as in 11-01-PLAN.md line 171). Docs-only phase, so Javadoc and code stay untouched: `git diff --stat` must list only `docs/`, `README.md`, optionally `.env.sample`, and `.planning/`.
6. Commit identity: `git log -1 --format='%an <%ae>, %cn <%ce>'` expects `Stephan Wald <stephan@morisoft.de>, Stephan Wald <stephan@morisoft.de>`, plus the Co-Authored-By trailer given in the invocation.
7. No test in the repo reads the docs (grep of `*.java`, `pom.xml`, workflows for README/architecture/spec: no dependency), so a doc edit cannot break the build.

## Security Domain
`security_enforcement` is absent in config (treated as enabled). A docs-only phase touches no runtime code, so ASVS V2-V6 do not apply to the change. The relevant controls are repo-hygiene controls:

| Concern | Applies | Control |
|---------|---------|---------|
| Secrets or real identifiers in a public repo (information disclosure) | yes | AWS documented examples only; greps in Verification item 1; secret via environment variable, never in a file or on a command line (the guide uses `read -rs`, like entra-setup) |
| Least privilege in the guide | yes | IAM policy with one action and one identity ARN; IAM user with only that policy; one access key; delete the key after testing (AWS advice, 1.6) |
| Long-term keys | yes | one-sentence caveat and link; temporary credentials paragraph (D-09) |
| Key hygiene instructions | yes | key files and `account.properties` with real ids live outside the repository (D-12) |

## Sources

### Primary (HIGH confidence, read 2026-12-02)
- https://docs.aws.amazon.com/service-authorization/latest/reference/list_amazonsimpleemailservicev2.html (SendEmail action, resource ARNs)
- https://docs.aws.amazon.com/ses/latest/dg/control-user-access.html (IAM for SES, example policies)
- https://docs.aws.amazon.com/ses/latest/dg/quotas.html (limits)
- https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html (sandbox, production access steps)
- https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas.html, .../manage-sending-quotas-monitor.html, .../manage-sending-quotas-errors.html (daily quota, rate, errors)
- https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html, .../regions.html, .../edit-verified-domain.html (identities, Easy DKIM, per-Region)
- https://docs.aws.amazon.com/ses/latest/dg/using-configuration-sets.html, .../creating-configuration-sets.html, .../managing-configuration-sets.html, .../monitor-sending-activity.html (configuration sets)
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html, .../CommonErrors.html (errors, request shape)
- https://docs.aws.amazon.com/IAM/latest/UserGuide/access-keys-admin-managed.html, .../getting-started-workloads.html, .../access_policies_create-console.html, .../id_users_create.html (IAM user, key, policy)
- Repo files read: SesTransport.java, SesTransportProvider.java, SesErrorMappingTest.java (rows), LiveSesTest.java (Javadoc), AccountFile.java, SendCommand.java, Journal.java (grep), MailAccount.java, example and dev SES account files, `.env.sample`, docs/spec.md, docs/architecture.md, docs/entra-setup.md, README.md, 11-LIVE-FINDINGS.md, 10-UAT.md, 11-UAT.md, 11-REVIEW.md and its disposition, REQUIREMENTS.md, ROADMAP.md (grep), STATE.md (grep).

### Secondary / tertiary
- Two web searches on default configuration set and IAM resource: no authoritative answer (LOW; recorded as A1, A2).

## Metadata
**Confidence breakdown:**
- Code facts and doc line numbers: HIGH (read this session; commands run).
- AWS console paths, sandbox numbers, IAM action and ARN: HIGH (pages read today). Page wording can change; re-read dates are in the docs.
- Two IAM evaluation questions: LOW (assumed, flagged).
- Retry/quota behaviour: HIGH (read from `SendCommand.java`); not run live.

**Research date:** 2026-12-02
**Valid until:** about 2026-12-31 for AWS console wording (AWS reorganizes console labels often; the guide carries its read date); code facts stay valid until Phase 12 ends.
