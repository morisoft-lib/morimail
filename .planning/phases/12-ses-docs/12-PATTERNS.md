# Phase 12: SES Docs - Pattern Map

**Mapped:** 2026-12-02
**Files analyzed:** 6 (all Markdown; docs-only phase)
**Analogs found:** 6 / 6

All analog paths are git-tracked (`git ls-files docs README.md` checked). Line numbers for the target edit points are in 12-RESEARCH.md Part 3; they are not repeated here.

## File Classification

| New/Modified File | Role | Data Flow | Closest Analog | Match |
|---|---|---|---|---|
| `docs/spec.md` (new §10.5, §2/title/§9/§13.2 edits) | spec milestone section | reference | `docs/spec.md` §10.3/§10.4 (heading and bullet style), §6.3 (table) | exact |
| `docs/architecture.md` (SES section, differences) | contracts and deviations doc | reference | its own "Deviations from the spec" table and "Differences from the AWS documentation" | exact |
| `docs/ses-setup.md` (new) | operator guide | step-by-step | `docs/entra-setup.md` | exact |
| `README.md` | consumer doc | example plus reference | its own Quick start, Serial-mail sample, "What morimail is not" | exact |
| `.env.sample` (access-key hint) | config hint | reference | its own SES section | exact |

## Pattern Assignments

### `docs/spec.md` §10.5 (heading and bullet style, from §10.3, `spec.md` 397-405)

```markdown
### 10.3 Milestone 6: inline images, implemented in 0.2.0

- Builder: `.inline(Path image, String contentId)`; ...
- Graph transport: send inline images as ... The property names are recorded in section 6.2 and in `docs/architecture.md`.
```
§10.4 style for a bold-led bullet: `- **Module and artifact.** A separate Maven module ...`. Use `### 10.5 Milestone 7: Amazon SES transport, implemented in 0.3.0`, an intro line with the owner date, then bold-led bullets (Options, Body, Limits, Error mapping, Setup guide). Insert after §10.4 and before `## 11.`. Spec uses "section 6.3" in prose, not "§".

### `docs/spec.md` §10.5 error table (model: §6.3, `spec.md` 229-243)

```markdown
Checked against real responses in the owner's live test on 2026-11-22, ... The last column says which rows were seen live.

| Response | Exception | Live status (2026-11-22) |
|---|---|---|
| 202 | none | Confirmed for the certificate flow and the secret flow |
| 429, 503, 504 | `TransientMailException`, with `Retry-After` when present | WireMock only |
| 403 | `SenderRejectedException` (...) | Confirmed: `ErrorAccessDenied`. Also seen for minutes after ... |
| 400, 413 | `PermanentMailException` | WireMock only. No 413 seen: attachments of 2,900,000 and 3,100,000 bytes were accepted |
```
Copy: three columns, backticked exception names, cell wording "Confirmed: <evidence>" or "WireMock only", date in the third header (use `Live status (2026-12-01)`). Follow with a short prose paragraph (as at 241-243) on the lookup rule and "The transport performs no other retries." Row content and order: 12-RESEARCH.md Part 4 (26 + 4 rows; only UnrecognizedClientException, InvalidSignatureException, MessageRejected are Confirmed). Add the second limits/headers table in the same 3-column form (Limit, Value, Live status). Never copy a request id.

### `docs/architecture.md` (SES section and differences)

Deviation table row format (3 columns `| Spec | morimail | Reason |`, model row `architecture.md` 34):

```markdown
| §6.3 (live results) | The error table in docs/spec.md has a live-status column from the live test of 2026-11-22: ... | The spec asks for the table to be corrected after the live test. The live answers matched the mapping, so only the text changed and the code did not. |
```
Add `| §10.5 (unknown 401/403) | ... AuthRequiredException ... | Owner decision A3, 2026-12-01 |` in the same style.

Differences-list bullet format (`architecture.md` 90-98): `- Topic: what the page says; what the library does. ...`, under `## Differences from the AWS documentation` with a "Read on <date>" opening sentence. Add a "Read on 2026-12-02" sentence and the 8 items of 12-RESEARCH.md 1.7. Rewrite the last bullet ("Plans 10-01 to 10-03 found no further difference"). Update the "Signature error names" bullet: InvalidSignatureException is now live-confirmed (it was "hypotheses (A1)"), SignatureDoesNotMatch still unseen; the "Subject charset" bullet already says "The live umlaut case settles it".

### `docs/ses-setup.md` (model: `docs/entra-setup.md`)

Skeleton to copy (entra-setup lines 1-18):

```markdown
# Setting up Microsoft Entra and Exchange Online for morimail

This guide takes you from an empty app registration ... to a serial mail whose second run sends nothing. It follows spec section 9. Follow the steps in order.

## Before you start

You need:

- ...
- JDK 17 and a checkout of this repository.

The repository is public. Every file this guide creates stays outside the repository: ... Create them in a directory of your own, for example `~/morimail-keys` and `~/morimail-campaigns`.

All values shown are examples: the zero GUID, `example.com` and `example.org`. Replace them with your own.

## 1. Register the app
```
Use numbered `## N. Title` headings. Replace the GUID wording with "`123456789012`, `AKIAIOSFODNN7EXAMPLE`, `example.com`, `example.org`"; intro points to spec section 10.5.

Key/value table pattern for "Fill in account.properties" (entra-setup 146-170):

```markdown
Copy the example campaign to a directory outside the repository. Run this from the repository root:

```bash
mkdir -p ~/morimail-campaigns && cp -r morimail-sample-serial/example-campaign ~/morimail-campaigns/first-test
```
| Key | Value |
|-----|-------|
| `account.id` | Any short id for this account, for example `entra-main`. |
| `secretEnv` | The name of the environment variable that holds a client secret: `MAIL_CLIENT_SECRET`. ... |

The file holds the names of environment variables, never a secret. ...
```
For SES: copy `account-ses.properties` into the campaign copy and then edit it. Do not tell users to copy a Graph file and flip `transport` (WR-01, 12-RESEARCH.md 2.6). Keys: `account.id`, `transport` = `ses`, `from`, `region`, `accessKeyId`, `secretAccessKeyEnv`, `sessionTokenEnv`.

"Verify with the sample" step: mirror entra-setup 172-228 (a build, b dry run, c `--limit 1`, d campaign, e identical rerun sends nothing, then the Exit codes table and "What to do for exit 3"). Use `--account ~/morimail-campaigns/first-test/account.properties`. Read the exact commands and the exit-code table from entra-setup 172-228 when writing; they are not repeated here.

Closing section pattern (entra-setup 231-240):

```markdown
## Not yet verified live

These are the items that no live run has confirmed. The first live test of 2026-11-22 used path A only.

- Path B (...) as a whole: ...
```
For SES, list from 11-LIVE-FINDINGS.md: 40,000,000-byte boundary, AccessDeniedException, SignatureDoesNotMatch, session token, production-access mode, and the two IAM unknowns (default config set and the identity ARN for an address under a domain, 12-RESEARCH.md assumptions).

Secret entry (entra-setup line 36 pattern, cited at 12-RESEARCH.md 349+): `read -rs MAIL_SES_SECRET_ACCESS_KEY && export MAIL_SES_SECRET_ACCESS_KEY`. Never print the AWS example secret string.

### `README.md`

Sample-section pattern to extend (`README.md` 173-180): fenced `bash` block with `java -jar morimail-sample-serial/target/morimail-sample-serial-*.jar send --account <file> --campaign morimail-sample-serial/example-campaign --dry-run --out out`, with a `# or, with the client secret:` comment line before the alternate account. Add `# or, with Amazon SES:` and `morimail-sample-serial/example-campaign/account-ses.properties`. The text after reads "This writes the rendered mails to `out/` and needs no secrets. For a real send, follow [docs/entra-setup.md](docs/entra-setup.md)." Add "or [docs/ses-setup.md](docs/ses-setup.md)".

Bullet pattern for "What morimail is not" (`README.md` 211-214): `- Not for large attachments. Attachments must stay under 3 MiB ...` and `- One body per mail on Graph. ...`. Prefix Graph bullets "On Graph"; add SES bullets in the same single-sentence-per-fact style (40 MB, 50 recipients, sandbox numbers with read date 2026-12-02, daily quota is transient).

Delivery semantics (`README.md` 216-220): keep "A normal return from send means the service accepted the mail, not that it was delivered." and the at-least-once paragraph; add that `ses` sends once, no retry.

SES quick example (compile-verified in 12-RESEARCH.md Part 3, lines 285-299): copy that body verbatim, with `System.getenv("MAIL_SES_SECRET_ACCESS_KEY")`, and say the variable must be set (null gives `NullPointerException` at `build()`). Re-verify the final snippet by compiling it outside the repo with `javac --release 17`.

Version edits: README lines 17, 21 and 113 become 0.3.0.

### `.env.sample` (SES section)
Fix the access-key hint to "IAM console > Users > <user> > Security credentials > Create access key" so it agrees with the guide (12-RESEARCH.md 2.6, 1.6).

## Shared Patterns

### Live-status wording
**Source:** `docs/spec.md` 229-243. Apply to every SES table and architecture summary. Only "Confirmed: ..." and "WireMock only"; never upgrade beyond 11-LIVE-FINDINGS.md; evidence wording for plain/PDF sends is "accepted".

### Read-date convention
**Source:** `docs/architecture.md` 88 ("Read on 2026-11-30 ..."), README line 212 ("read 2026-11-22"). Every AWS number (sandbox 200 per 24 h, 1 per second, 40 MB, 50 recipients, IAM ARN format) carries "read 2026-12-02".

### Public-repo hygiene
**Source:** entra-setup line 16-18 sentence ("The repository is public ... stays outside the repository ... All values shown are examples"). Apply to ses-setup.md. Allowed values: `AKIAIOSFODNN7EXAMPLE`, `123456789012`, `example.com`, `example.org`. Not the AWS example secret, no request id, no AWS verification sender addresses.

### Cross-links
spec §2 and §9 point to §10.5 and `docs/ses-setup.md`; README links `docs/ses-setup.md`, `docs/architecture.md`, spec §10.5; architecture's SES section links the spec §10.5 table (D-04).

## No Analog Found

| File | Reason |
|---|---|
| IAM policy JSON block in `ses-setup.md` | No JSON policy exists in any repo doc; use the block in 12-RESEARCH.md 1.1. Entra guide's code blocks (bash) are the only format precedent. |

## Metadata

**Analog search scope:** `docs/`, `README.md`, `.planning/phases/12-ses-docs/`
**Files read:** CONTEXT.md, RESEARCH.md (lines 1-359), excerpts of spec.md, architecture.md, entra-setup.md, README.md
**Pattern extraction date:** 2026-12-02
