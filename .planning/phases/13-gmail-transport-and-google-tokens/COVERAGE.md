# API Coverage — Gmail API and the Google OAuth 2.0 token endpoint (Phase 13)

> Full coverage by default. Opt-outs are explicit, reasoned decisions. Sources: REQUIREMENTS.md (v0.4.0 requirements, Out of Scope, Future Requirements LATER-06 to LATER-08), 13-CONTEXT.md, the spec's Rule 0 (the library sends one mail; batching, campaigns, storage and setup belong to the consumer or the owner).

| capability | decision | reason |
|---|---|---|
| users.messages.send, simple media upload (message/rfc822, path me) | INTEGRATE | uploadType=media with a bearer token for scope gmail.send |
| users.messages.send error answers mapped to the four categories | INTEGRATE | errors[].reason, then error.status, then the HTTP status; Retry-After in seconds |
| OAuth token endpoint, JWT bearer grant (service account, sub, RS256) | INTEGRATE | domain-wide delegation; key or JSON key file |
| OAuth token endpoint, refresh_token grant (client ID, secret, token) | INTEGRATE | the consumer brings all three |
| OAuth token error answers mapped to auth-required or transient | INTEGRATE | allow-listed error value with a fixed hint |
| users.messages.send metadata path with a JSON raw body | OPT-OUT | explicitly replaced by media upload (roadmap decision for GMAIL-01): one request shape only |
| users.messages.send multipart and resumable upload | OPT-OUT | not needed yet: resumable upload is LATER-06, taken up only if the owner's live size ladder fails |
| users.drafts (create, send, list, get, update, delete) | OPT-OUT | explicitly out of scope (REQUIREMENTS): drafts are not sending one mail |
| users.messages list, get, insert, import, modify, trash, delete, batch | OPT-OUT | explicitly out of scope (REQUIREMENTS): read and mailbox scopes are not needed to send one mail |
| users.messages.attachments.get | OPT-OUT | explicitly out of scope (REQUIREMENTS): read scope |
| users.threads and threading headers | OPT-OUT | explicitly out of scope (REQUIREMENTS): threading |
| users.labels | OPT-OUT | explicitly out of scope (REQUIREMENTS): labels |
| users.history, users.watch, users.stop | OPT-OUT | explicitly out of scope (REQUIREMENTS): push notifications |
| users.getProfile | OPT-OUT | not needed: the token decides the mailbox and the path is the fixed me |
| users.settings (sendAs, filters, forwarding, vacation, delegates, S/MIME) | OPT-OUT | explicitly out of scope (REQUIREMENTS): sendAs.list needs an extra scope and Gmail checks the sender itself |
| batch requests | OPT-OUT | explicitly out of scope (REQUIREMENTS): the library sends one mail per call |
| OAuth authorization-code consent flow, token storage, token rotation | OPT-OUT | explicitly out of scope (REQUIREMENTS): the consumer brings the refresh token and stores it |
| OAuth token revocation and tokeninfo endpoints | OPT-OUT | not needed: the library stores no token and never revokes one |
| Keyless service-account auth (metadata server, workload identity) | OPT-OUT | explicitly out of scope (REQUIREMENTS): needs environment-specific credential discovery |
| DPoP-bound tokens | OPT-OUT | not needed: no requirement asks for DPoP; its two error values only get a fixed hint |
