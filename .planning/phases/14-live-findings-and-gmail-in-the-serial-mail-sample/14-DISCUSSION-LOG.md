# Phase 14: Live Findings and Gmail in the Serial-Mail Sample - Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in CONTEXT.md — this log preserves the alternatives considered.

**Date:** 2026-12-05
**Phase:** 14-live-findings-and-gmail-in-the-serial-mail-sample
**Areas discussed:** Delegated mailbox, Account-file keys, Transient stop rule, Live-gap policy

Asked as one batch with a recommendation per question (owner's working rule). Noted up front: the owner's live report from the Phase 13 STOP does not exist yet.

---

## Delegated mailbox (CLI-24)

| Option | Description | Selected |
|--------|-------------|----------|
| Optional key, defaults to from | `mailbox` key; absent = from; set and different = exit 2, relaxed to a warning if live shows alias From kept | ✓ |
| No key, mailbox = from | Simplest; CLI-24 true by construction; no alias senders in SA mode | |
| Required key, strict check | Literal CLI-24; blocks aliases even if they work | |

**User's choice:** Optional key, defaults to from

## Account-file keys (CLI-22)

| Option | Description | Selected |
|--------|-------------|----------|
| Gmail-specific names | `keyFile`; `clientId`, `clientSecretEnv`, `refreshTokenEnv` | ✓ |
| Reuse Graph's secretEnv | `keyFile`, `clientId`, `secretEnv`, `refreshTokenEnv` | |

**User's choice:** Gmail-specific names

## Transient stop rule (CLI-25)

| Option | Description | Selected |
|--------|-------------|----------|
| Any other send result resets | Accepted or permanent resets; journal skips ignored; fixed at 3, no flag | ✓ |
| Only an accepted row resets | Permanent failure does not reset | |

**User's choice:** Any other send result resets

## Live-gap policy (TEST-06)

| Option | Description | Selected |
|--------|-------------|----------|
| Refuse in validate, defer the feature | Safe refusal or lower constant now; LATER item stays deferred | ✓ |
| Pull the feature into Phase 14 | About one plan each; delays sample and docs | |
| Decide when the report is in | TEST-06 plan stops and asks | |

**User's choice:** Refuse in validate, defer the feature

## Claude's Discretion

- 500-row warning counts rows this run would send; warning only, gmail only.
- Example account file in refresh-token mode; two dev files, one per mode.
- `GmailEndToEndTest` modelled on `SesEndToEndTest`; test base URL and token endpoint parameters in `SerialMail.mailer`.
- `--rate` default unchanged; help and comments mention `transport=gmail`.

## Deferred Ideas

- LATER-06/07/08 per the live-gap policy.
- A flag for the transient-stop threshold.
