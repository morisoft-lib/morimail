# API Coverage — Gmail API and the Google OAuth 2.0 token endpoint (Phase 14)

> Full coverage by default. Opt-outs are explicit, reasoned decisions. Phase 14 adds no new Gmail or Google API surface: it wires the Phase 13 transport into the serial-mail sample and corrects it from the owner's live run. Sources: REQUIREMENTS.md (TEST-06, CLI-22 to CLI-26, Out of Scope, LATER-06 to LATER-08), 14-CONTEXT.md, Phase 13 COVERAGE.md, the spec's Rule 0 (the library sends one mail).

| capability | decision | reason |
|---|---|---|
| users.messages.send, simple media upload (message/rfc822, path me) | INTEGRATE | the sample sends each campaign row through the existing gmail transport (Plans 14-01 to 14-03) |
| users.messages.send error answers mapped to the four categories | INTEGRATE | mapping re-checked from the live report (Plan 14-04) and corrected test first, every row keeps its WireMock test (Plan 14-05) |
| OAuth token endpoint, JWT bearer grant (service account, sub) | INTEGRATE | sample keyFile mode; sub is mailbox or from (Plan 14-01) |
| OAuth token endpoint, refresh_token grant (client ID, secret, token) | INTEGRATE | sample refresh-token mode; secrets from named environment variables (Plan 14-01) |
| OAuth token error answers mapped to auth-required or transient | INTEGRATE | live rows recorded in 14-LIVE-FINDINGS.md (Plan 14-04); an OAuth error value a live line printed as "-" is added to the allow-list test first once the owner reports it (Plan 14-05); no other mapping change without a live line |
| users.messages.send resumable upload | OPT-OUT | deferred as LATER-06; taken up only if the live size ladder fails and a consumer needs it |
| users.messages.send metadata path with a JSON raw body | OPT-OUT | replaced by media upload in Phase 13 (GMAIL-01): one request shape only |
| users.settings.sendAs (list, verify aliases) | OPT-OUT | explicitly out of scope: the sample compares from with the mailbox locally; sendAs.list needs an extra scope |
| users.drafts, users.messages read and modify, users.threads, users.labels | OPT-OUT | explicitly out of scope (REQUIREMENTS): the library sends one mail |
| users.history, users.watch, users.stop | OPT-OUT | explicitly out of scope (REQUIREMENTS): push notifications |
| batch requests | OPT-OUT | explicitly out of scope: the sample sends one mail per row, paced by --rate |
| sending quota or usage lookup | OPT-OUT | no Google API reports the daily sending count; the sample warns above 500 rows instead (CLI-23) |
| OAuth authorization-code consent flow, token storage, revocation | OPT-OUT | explicitly out of scope (REQUIREMENTS): the owner brings the refresh token |
