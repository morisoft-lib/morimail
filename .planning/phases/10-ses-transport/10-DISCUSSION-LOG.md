# Phase 10: SES Transport - Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in CONTEXT.md. This log keeps the alternatives that were considered.

**Date:** 2026-11-30
**Phase:** 10-ses-transport
**Areas discussed:** LiveSesTest scope, error types not named in SES-07, blocked-extension fallback

---

## LiveSesTest scope

| Option | Description | Selected |
|--------|-------------|----------|
| Optional negatives | A wrong secret is always tried. An unverified sender and the 40 MB probe run only when their env vars are set | ✓ |
| Send cases only | Only the four required cases; the owner produces the errors by hand | |
| All negatives always | Every negative case runs each time; needs sandbox setup and uses quota | |

**User's choice:** Optional negatives

---

## Error types not named in SES-07

| Option | Description | Selected |
|--------|-------------|----------|
| Map by meaning | TooManyRequests and LimitExceeded are transient; MailFromDomainNotVerified is sender-rejected; NotFound, BadRequest and other 4xx are permanent | ✓ |
| Only the named rows | Everything else falls back to the status class | |

**User's choice:** Map by meaning

---

## Blocked-extension fallback

| Option | Description | Selected |
|--------|-------------|----------|
| Stop and ask me | The executor pauses and the owner pastes the list | ✓ |
| Ship without the check | Leave it out and record a TODO | |
| Use the partial list | Ship what was retrieved and mark it incomplete | |

**User's choice:** Stop and ask me

---

## Claude's Discretion

The signer class layout, the size-estimate method (built like Graph's), the region pattern, timeouts and redirects (the same as Graph, plus HTTP/1.1), and the build order.

## Deferred Ideas

None new. SESF-01..03 are already tracked.
