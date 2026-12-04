# Phase 13: Gmail Transport and Google Tokens - Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in CONTEXT.md — this log preserves the alternatives considered.

**Date:** 2026-12-04
**Phase:** 13-gmail-transport-and-google-tokens
**Areas discussed:** Live test cases × modes, Size ladder + constant, Error rows to provoke, Test accounts

---

## Live test: cases × modes

| Option | Description | Selected |
|--------|-------------|----------|
| Full set in both | Every case once per configured mode; Bcc/From may differ between Workspace and personal Gmail | ✓ |
| Full SA, smoke RT | Refresh-token mode only plain, umlaut and its error rows | |
| You choose per run | One variable selects the cases | |

**User's choice:** Full set in both (recommended)

## Size ladder + constant

| Option | Description | Selected |
|--------|-------------|----------|
| 35 MB page value + ladder | Constant from the current Google page on encoded bytes; optional ladder ~5/15/25/34 MB | ✓ |
| 25,000,000 conservative + ladder | Safer start; may refuse mail Gmail accepts | |
| Single probe only | One send just below the constant | |

**User's choice:** 35 MB page value + ladder (recommended)

## Error rows to provoke

| Option | Description | Selected |
|--------|-------------|----------|
| Mangled always, rest optional | Wrong secret / mismatched key always; revoked token, no delegation, foreign mailbox behind variables | ✓ |
| All optional | No negative case unless asked | |
| All always | Every row each run | |

**User's choice:** Mangled always, rest optional (recommended)

## Test accounts

| Option | Description | Selected |
|--------|-------------|----------|
| Workspace domain (SA) | Domain with delegation | ✓ |
| Personal @gmail.com (RT) | Consumer account, OAuth app In production | ✓ |
| Second mailbox for Bcc | Readable separate mailbox | ✓ |
| Alias / foreign From | Verified alias and/or unrelated address | ✓ |

**User's choice:** All four available

## Claude's Discretion

Recipient display names, 998-character subject limit, JSON key file checks, HTTP client settings, test keys in `@TempDir`, and the exact `.gitignore` patterns.

## Deferred Ideas

None.
