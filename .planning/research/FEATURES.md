# Feature Research: Gmail API transport (v0.4.0)

**Domain:** Sending one mail at a time through the Gmail API (`users.messages.send`) from a Jackson-only Java 17 library, as a Google Workspace service account or with a consumer-supplied refresh token
**Researched:** 2026-12-04 (every Google page below was read on this date)
**Overall confidence:** MEDIUM. The `classify-confidence` seam rates the providers I could use (WebFetch, WebSearch) as LOW, or MEDIUM when cross-checked, so nothing here is HIGH. Where a claim rests on a machine-readable Google artifact (the Gmail discovery document, parsed locally) or on two official pages, I mark it **MEDIUM (verified)**. Where it rests on community posts only I mark it **LOW** and put it on the owner's live-test list (last section). The Context7 and Ref documentation servers do not cover Google Workspace APIs, so they were not used.

Scope: only what is new in v0.4.0. The mail model, `TemplateRenderer`, `Mailer`, registry, exception hierarchy, Entra, Graph and SES are existing and are referred to as dependencies.

## How a Gmail send works (the short version)

1. Build a complete RFC 5322 / MIME message yourself: all headers (`From`, `To`, `Cc`, `Bcc`, `Reply-To`, `Subject`, `Date`, `MIME-Version`) and all body parts. Gmail takes the recipients from the `To`, `Cc` and `Bcc` headers; there is no separate envelope or recipient list. Google: "Sends the specified message to the recipients in the `To`, `Cc`, and `Bcc` headers." MEDIUM (verified: discovery document revision 20261201 and the reference page).
2. POST it. Two ways exist:
   - JSON endpoint `POST https://gmail.googleapis.com/gmail/v1/users/{userId}/messages/send` with `{"raw": "<base64url of the MIME>"}`. Google's sending guide shows this. The request body grows by 4/3 and, in community reports, large bodies fail with 413 around 5 MB (LOW).
   - Media-upload endpoint `POST https://gmail.googleapis.com/upload/gmail/v1/users/{userId}/messages/send?uploadType=media` with `Content-Type: message/rfc822` and the raw MIME bytes as the body (no base64url, no JSON). The discovery document says `"accept": ["message/*"]` and `"maxSize": "36700160"` (exactly 35 MiB, 35 x 1,048,576). The uploads guide shows this call with `Content-Type: message/rfc822`. MEDIUM (verified).
   - **Recommendation: always use the media-upload endpoint.** One code path, no base64url layer, no JSON, the documented 35 MiB ceiling applies to the raw MIME. Tradeoff: Google's uploads guide recommends simple upload for files "5 MB or less" and the resumable protocol (two requests) for larger ones. The discovery document lists `maxSize` for both protocols, so simple upload should work up to 35 MiB, but nobody documents it explicitly. Low-stakes and reversible: if the owner's live test of a 20 MB mail fails, add the resumable route in a quick task. Not building it now (Rule 0).
3. Success is HTTP 200 with a `Message` resource: `id`, `threadId`, `labelIds` (a sent mail carries `SENT`). The library's `send` returns nothing, so the id is not surfaced. MEDIUM (verified: Message schema in the discovery document; the `SENT` label value is from general Gmail behaviour, LOW).
4. 200 means accepted, not delivered. Google adds: after the daily sending limit is passed, "there can be a delay of several minutes before the API begins returning 429 error responses. You can't assume that a 200 response means the email was successfully sent." MEDIUM (verified: handle-errors page, read twice). Consequence for the sample: a campaign larger than the daily limit can journal a few rows as sent that Gmail then bounces. See the sample section.

### The `userId` path parameter

Google: "The user's email address. The special value `me` can be used to indicate the authenticated user." MEDIUM (verified).

| Auth mode | Whose mailbox sends | Use in URL | Why |
|---|---|---|---|
| Service account, domain-wide delegation | The user named in the JWT `sub` claim (the "delegated user") | `me` | The token already fixes the mailbox. `me` also works when the message's From is a send-as alias of that user, and it needs no extra string kept in sync with `sub`. |
| Refresh token | The Google account that gave consent | `me` | The library cannot know the address of the consenting account without another API call. |

**Recommendation: `me` in both modes.** This differs from Graph, where the mailbox is the From address in the URL. Consequence for the design: one Gmail account in morimail is one mailbox. The existing contract `TokenProvider.accessToken(String scope)` carries no per-mail subject, so the service-account provider is built with one fixed `sub`. A consumer who wants to send as three mailboxes builds three `MailAccount`s. This is a documentation point, not a code feature.

Scope to request: `https://www.googleapis.com/auth/gmail.send` ("Send email on your behalf", classified Sensitive, not Restricted; read from the scopes page). `https://mail.google.com/` is Restricted and far broader. The discovery document also lists a `gmail.send.self` scope for this method that appears on no Google scopes page I could find, so ignore it (LOW).

## What the transport does with each mail-model field

| Model field | MIME / Gmail behaviour | Notes and confidence |
|---|---|---|
| `from` with display name | `From:` header. Display name: bare address when none; plain ASCII name as `Name <addr>`; other printable ASCII as a quoted string; anything else as RFC 2047 encoded-words (`=?UTF-8?B?...?=`). | SES already has this exact sender encoder (`SesTransport`, 45 UTF-8 bytes per encoded-word). Gmail needs it for every address header, so it should be shared (see Dependencies). |
| Does Gmail rewrite From? Is a send-as alias required? | The mailbox that sends is fixed by the token. A From address other than that mailbox must be a **verified send-as alias** of it (`users.settings.sendAs`, `verificationStatus: accepted`). Google documents the alias resource but **does not document what `messages.send` does with an unlisted From**. Community reports say Gmail silently replaces it with the authenticated address and may lose the display name. | LOW for the rewrite. Do **not** check aliases locally: that needs `sendAs.list` and an extra scope (gmail.readonly or settings.basic), which defeats the narrow `gmail.send` scope. Send the From as given. Live-test three cases: own address with a display name, a verified alias, an unlisted address. Graph's alias send is also still unverified live (project state), so this is the same open question. Workspace aliases and addresses the user owns keep working; Gmail's help page says "Send as" for third-party addresses (such as yahoo.com or outlook.com) ends in January 2027 (read 2026-12-04, MEDIUM (verified)), which only matters for the docs. |
| `to`, `cc` | `To:` and `Cc:` headers, with display names when present, comma-separated, **folded** (one address per folded line). | Table stakes. A 500-recipient list is about 15 KB on one logical line; RFC 5322 caps a line at 998 characters, so folding is mandatory, not cosmetic. Google's header limits page exempts To and Cc from the 32 KB single-header limit but counts them in the 500 KB total (MEDIUM (verified)). |
| `bcc` | A `Bcc:` header **must be in the raw MIME**, because the header is the only recipient channel. Gmail removes it from the delivered message (and, per a community report, from the Sent copy too). | Official: Bcc is a recipient source (MEDIUM (verified)). Stripping is observed behaviour from a vendor sample and forum posts, LOW. **Privacy-critical, live-test it:** check that a To recipient's copy has no Bcc header and the Bcc recipient received the mail. Do not work around by sending one mail per Bcc recipient. |
| `replyTo` | `Reply-To:` header with the same address encoder. | LOW complexity, standard RFC 5322. |
| `subject` | `Subject:` header, RFC 2047 encoded-words when non-ASCII, folded at about 75 characters per encoded-word. | Gmail limit: 998 characters after the colon (MEDIUM (verified), header limits page). The core already replaces line breaks in subject values. The transport still rejects CR/LF in any header value (header injection). |
| `html` + `text` | Both: `multipart/alternative` with `text/plain` first, `text/html` last. Only one: that single part, no wrapper. | Table stakes. Unlike Graph (HTML only), Gmail can send both, as SES does. Charset UTF-8. |
| Body transfer encoding | Quoted-printable for the text parts, base64 for attachments. | **Recommendation: hand-written quoted-printable (about 30 lines)** because base64-encoded text parts carry a small spam-score penalty in common filters (general knowledge, LOW) and a QP body stays readable in test failures. Tradeoff: more code than base64 only, which the JDK provides (`Base64.getMimeEncoder`). Low-stakes and reversible. 8bit is not an option: the media endpoint takes raw bytes, but line-length and 7-bit-clean transport are safest. |
| Attachments | `multipart/mixed` wrapping the body; each file a part with `Content-Type`, `Content-Transfer-Encoding: base64` (76-character CRLF lines), `Content-Disposition: attachment; filename=...`. | Non-ASCII file names: RFC 2231 `filename*=UTF-8''...` (LOW: live-check with a name containing an umlaut). |
| Inline images (`contentId`) | `multipart/related` holding the HTML part and the image parts, itself placed in the HTML slot of the `alternative` (or in `mixed` when there is no text part). Image part: `Content-Type: image/png`, `Content-ID: <id>` **with angle brackets**, `Content-Disposition: inline; filename=...`, base64. The HTML keeps `cid:<id>` without brackets. | RFC 2387 structure, MEDIUM. The bracket rule is the one difference to Graph and SES (both take the bare id). Final structure: `mixed > [ alternative > [ text, related > [ html, images... ] ], attachments... ]`, dropping any wrapper with one child. |
| Other headers | `MIME-Version: 1.0`, `Date:` (RFC 5322 format). `Message-ID` left out. | Recommendation: do not generate `Message-ID`; Gmail is widely reported to assign one when absent (LOW; live-check in the received headers). |
| Boundaries | Random UUID-based boundary per multipart level. | Collisions are negligible; no scanning of content needed. |
| Line endings | CRLF throughout, in all headers and body encodings. | Table stakes; a bare LF is the classic hand-written-MIME bug. |

## Limits (checked in `validate`, before any request)

| Limit | Value | Source and confidence | Proposal |
|---|---|---|---|
| Raw MIME size via media upload | 36,700,160 bytes (35 MiB) | Discovery document `maxSize` (MEDIUM (verified)) | Reject in `validate` with the estimate above this. Message names the limit and file, never address or subject, as in Graph and SES. |
| Gmail's own message size | 25 MB for personal accounts and Business/Education/Enterprise Standard; Enterprise Plus up to 50 MB "only in the web version of Gmail" | Workspace limits page and Gmail help (MEDIUM (verified)). The Workspace page says the limit applies to content "before encoding"; the personal-account page does not say. | **Do not enforce 25 MB locally.** Whether the API limit is 25 MB of files or 25 MB of encoded message is unclear, and a wrong local check rejects valid mail. Enforce the documented 35 MiB and let the live test (a 22 MB and a 26 MB attachment) show where Gmail really stops and what status it returns. Then tighten `validate`, as was done for Graph. |
| Base64 overhead | A file of n bytes becomes about 4n/3 plus 2 line-break bytes per 76 characters (about 1.37x). A 35 MiB MIME therefore holds about 25.6 MiB of files, which matches the 25 MB story. | Arithmetic | Estimate = headers + body parts (QP, worst case 3x for non-ASCII) + sum of attachment sizes x 1.37 + a fixed slack. An estimate is enough (SES precedent); building the exact MIME in `validate` is also possible and simpler to get right, at the cost of holding 35 MiB twice. Decide in planning. |
| Recipients per message | 500 across To, Cc and Bcc for the Gmail API | Quota page: "there's a limit of 500 recipients per email message"; Workspace page lists "Gmail API: 500" (MEDIUM (verified), two pages) | Reject more than 500 in `validate`. |
| Subject | 998 characters | Header limits page (MEDIUM (verified)) | Reject longer, after encoding is unnecessary to count. |
| Single header value | 32 KB, except To, Cc, References; all headers 500 KB; 5,000 headers | Header limits page (MEDIUM (verified)) | Not checked locally; unreachable with the 500-recipient limit. |
| Attachment file types | Gmail blocks executable-type attachments (about 50 extensions, e.g. `.exe .js .jar .bat .msi .vbs .iso`), also inside archives, "This message was blocked because its content presents a potential security issue" | Gmail help page 6590 (MEDIUM (verified)) | **Do not copy the list now.** The error page says an invalid attachment is a 400 `badRequest`, which already maps to permanent. Probe once live with a tiny `test.exe`; add an early `InvalidMailException` check as a quick task only if the live answer is unclear. |

### Sending limits (per sender, not per library)

| Account type | Limit | Source |
|---|---|---|
| Google Workspace | 2,000 messages per day per user (500 for trial accounts, rising after the domain has paid at least USD 100); 10,000 total recipients per day; 3,000 unique recipients; 2,000 unique external recipients; rolling 24 hours; the user is blocked "for up to 24 hours" when exceeded. Aliases, delegated users and the vacation responder count. The limits can change without notice. | Workspace "Gmail sending limits" page (MEDIUM (verified)) |
| Consumer gmail.com | About 500 messages per day and 500 recipients per message; blocked "within 1 to 24 hours" after exceeding | Gmail help 22839 (MEDIUM (verified)); the page states the threshold as "more than 500" |
| API request rate | `messages.send` costs 100 quota units; the per-user quota is 6,000 units per minute, so about 60 sends per minute per user; the per-project quota is 1,200,000 units per minute. Exceeding gives "403: User rate limit exceeded". | Quota page, read via raw HTML (MEDIUM (verified)). The existing sample default of 20 mails per minute is under it. |

The daily limits are shared by all clients of that mailbox (web, IMAP, SMTP, API) and are what a serial mail actually hits first. Google: these limits "are per-user and are shared by all of the user's clients". MEDIUM (verified).

## Error mapping (proposal)

Existing categories: `TransientMailException` (retry later, optional `retryAfter`), `PermanentMailException` (and its two children `InvalidMailException`, the mail itself is wrong, and `SenderRejectedException`, this one mailbox is unusable), `AuthRequiredException` (the whole account's credential is unusable). Patterns followed: Graph spec 6.3 (status decides, one retry after 401 with a fresh token), SES spec 10.5 (error type decides when known; unknown 401/403 are auth-required by owner decision A3, meaning "fix credentials is the useful answer"; unknown 408/429/5xx transient; other 4xx permanent; free text of the answer is never read).

Gmail's error body is Google's standard JSON: `error.code`, `error.message`, `error.errors[].reason` (e.g. `rateLimitExceeded`), `error.status` (e.g. `FAILED_PRECONDITION`) and sometimes `error.details[].reason` (e.g. `ACCESS_TOKEN_SCOPE_INSUFFICIENT`). The handle-errors page documents the `reason` strings. It uses `badRequest` for 400, not `invalidArgument`; `invalidArgument` and `insufficientPermissions` are the `status` / `reason` values seen in practice. The mapping should read `errors[0].reason` first, then `status`, then fall back to the HTTP status. Failure messages carry status and reason only, never `error.message` (it can name an address), matching the Graph and SES rule.

### `messages.send` answers

| HTTP | Reason (field) | Category | Evidence | Provocable in the owner's live run? |
|---|---|---|---|---|
| 200 | none | success | MEDIUM (verified) | yes |
| 400 | `badRequest`, status `INVALID_ARGUMENT` (bad header, invalid attachment, malformed MIME, missing recipient) | `PermanentMailException` (not `InvalidMailException`: the transport cannot say which part is wrong, same as Graph) | handle-errors: "A required field or parameter is missing. A supplied value or combination of fields is invalid. The attachment is invalid." (MEDIUM (verified)) | yes: tiny `.exe`, or a malformed header |
| 400 | `failedPrecondition`, status `FAILED_PRECONDITION`, message "Precondition check failed" or "Mail service not enabled" | `AuthRequiredException` (the delegated user has no usable mailbox, or delegation is missing, so every mail of the account fails) | Only forum and vendor posts (LOW). Not on Google's error page. | yes: set `sub` to a user without a Gmail licence |
| 401 | `authError`, "Invalid Credentials" | One retry through `freshAccessToken(scope, rejectedToken)`, then `AuthRequiredException` | handle-errors (MEDIUM (verified)); same flow as Graph 401 | no (WireMock only) |
| 403 | `insufficientPermissions`, status `PERMISSION_DENIED`, detail `ACCESS_TOKEN_SCOPE_INSUFFICIENT` ("Request had insufficient authentication scopes") | `AuthRequiredException` | Forum and vendor posts (LOW); the handle-errors page does not list it | yes: token minted with a read-only scope |
| 403 | `accessNotConfigured` or detail `SERVICE_DISABLED` (Gmail API not enabled in the Cloud project) | `AuthRequiredException` | General Google API behaviour, not on the Gmail page (LOW) | yes: new project without the API enabled |
| 403 | `domainPolicy`, "The domain administrators have disabled Gmail apps." | `AuthRequiredException` | handle-errors: tell the user the domain blocks the app, contact the admin (MEDIUM (verified)) | only with a domain that blocks it |
| 403 | `rateLimitExceeded`, `userRateLimitExceeded` | `TransientMailException` | handle-errors: use exponential backoff (MEDIUM (verified)) | no |
| 403 | `dailyLimitExceeded` ("Daily Limit Exceeded", the Cloud project's own quota cap) | `TransientMailException`, no `retryAfter` | handle-errors: "raise the quota in the Google Cloud project" (MEDIUM (verified)). It also clears at the daily reset, hence transient, consistent with SES `LimitExceededException`. Alternative: `AuthRequiredException` to pause the account; pick transient and revisit if a queue worker would hammer it. Reversible, low-stakes. | no |
| 403 | any other or unknown reason | `AuthRequiredException` | Same rule as SES owner decision A3 (unknown 401/403 means credentials or permissions) | n/a |
| 404 | any | `PermanentMailException` | With `userId=me` there is no mailbox in the URL, so 404 is unexpected | no |
| 413 | any | `PermanentMailException` | Seen in community reports for large JSON `raw` bodies (LOW); mapped like Graph's 413 | via the size probe |
| 429 | none given; text "Too many requests: User-rate limit exceeded (Mail sending)" and also bandwidth and "too many concurrent requests for user" | `TransientMailException`, `retryAfter` from the `Retry-After` header (whole seconds) when present | handle-errors: daily mail-sending limits, bandwidth, concurrency; "You can't increase per-user limits"; "with a retry time"; the wait can be "multiple hours" (MEDIUM (verified)). Whether the retry time is in a header or only in the message text is not documented. | no (needs hundreds of sends) |
| 500 | `backendError` | `TransientMailException` | handle-errors: retry with backoff (MEDIUM (verified)) | no |
| 502, 503, 504 | none | `TransientMailException` | handle-errors lists them with the 500s ("unexpected server error") (MEDIUM (verified)) | no |
| any other 4xx | any | `PermanentMailException` | SES pattern | n/a |
| any other 5xx, 408 | any | `TransientMailException` | SES pattern | n/a |
| I/O error, timeout, interrupted | none | `TransientMailException`. A timeout after Gmail got the request can duplicate the mail on retry; `messages.send` has no idempotency key. Document as for SES. | | n/a |

`SenderRejectedException`: **no documented Gmail response means "this mailbox is unusable but the account is fine".** The nearest cases (unlisted From, user without a mailbox) are either silently rewritten or account-level. Recommendation: map nothing to `SenderRejectedException` in 0.4.0 and say so in the mapping table, then fill the row if the live test shows a distinct answer. The category stays in the contract for the other transports.

### Token endpoint (`https://oauth2.googleapis.com/token`) answers

Both providers post form-encoded to this endpoint. Google's OAuth error body is `{"error": "...", "error_description": "..."}`. Follow Entra spec 7.3: 4xx is `AuthRequiredException`, 429 / 5xx / I/O is `TransientMailException`. The OAuth `error` code is a fixed token and safe in the message; `error_description` is a fixed phrase per cause on Google's pages and is the only thing that tells the causes below apart, so keep it (cleaned, length-capped) as Entra does. Owner call: Graph dropped Graph's free text because it could name an address; the Google descriptions in the table below do not.

| HTTP | `error` | Typical cause | Category | Evidence |
|---|---|---|---|---|
| 400 | `invalid_grant`, "Invalid JWT Signature" | Service-account key deleted, disabled or expired; assertion encoded wrongly | `AuthRequiredException` | Service-account page (MEDIUM (verified)) |
| 400 | `invalid_grant`, "Not a valid email" / "Invalid email or User ID" | The `sub` user does not exist | `AuthRequiredException` | Service-account page |
| 400 | `invalid_grant`, JWT timing ("short-lived token") | System clock wrong, or `exp` more than 1 hour after `iat` | `AuthRequiredException` (fix the clock; not worth a retry) | Service-account page |
| 400 | `invalid_grant` on a refresh | Refresh token revoked, not used for six months, password changed while the token holds Gmail scopes, 100-token cap per account per client, time-based consent ended, **or the app is in "Testing" status, where the token expires after 7 days** | `AuthRequiredException` | OAuth overview "Refresh token expiration" (MEDIUM (verified)) |
| 400 / 401 | `unauthorized_client`, "Unauthorized client or scope in request" | Domain-wide delegation not authorised for this client ID, scope or `sub` in the Admin console; may also be propagation delay ("a few minutes ... up to 24 hours") | `AuthRequiredException` | Service-account page (MEDIUM (verified)) |
| 400 / 401 | `unauthorized_client`, "Client is unauthorized to retrieve access tokens using this method" | Admin console entry used the email instead of the numeric client ID, or a Google Group | `AuthRequiredException` | Service-account page |
| 401 | `invalid_client` ("The OAuth client secret is incorrect" in Google's text) | Wrong client ID or secret, or the OAuth client was deleted | `AuthRequiredException` | Web-server OAuth page; the HTTP status of this error was not shown on any page I read (LOW for the status) |
| 400 | `invalid_scope` ("Invalid OAuth scope or ID token audience provided") | Scope string empty or comma-separated | `AuthRequiredException` | Service-account page |
| 400 | `admin_policy_enforced` | Admin restricted the service | `AuthRequiredException` | OAuth overview |
| 429, 5xx | any | Google outage or throttling | `TransientMailException` (`retryAfter` from `Retry-After` seconds) | Entra precedent; Google documents no token-endpoint 429 |
| I/O error | none | Network | `TransientMailException` | Entra precedent |

## Feature landscape

### Table stakes (a Gmail transport without these is not a Gmail transport)

| Feature | Why expected | Complexity | Notes |
|---|---|---|---|
| Built-in `gmail` transport id, registered in the explicit built-in list, options map, `validate` and `send` | Same shape as `graph` and `ses` | LOW | One new package `de.morisoft.morimail.gmail`. Options: probably only an optional `baseUrl` for WireMock tests, as SES has. No `userId` option (see above). |
| `users.messages.send` via the media-upload endpoint, `message/rfc822`, bearer token | The documented send path | LOW | Content-Length known, so no chunking. `HttpClient`, HTTP/1.1, no redirects, fixed timeouts as in SES. |
| MIME writer: headers, alternative, related, mixed, CRLF, boundaries | Hand-written MIME is the milestone | MEDIUM-HIGH | The riskiest code in the milestone: nesting rules, folding, CRLF, quoted-printable. Needs byte-level tests and a round trip through a real parser. A parser is not allowed in the jar; use `jakarta.mail` or `javax.mail` as a **test-scope** check only if the owner approves (ask before adding any dependency). Cheaper alternative: assert on exact output and let the live test render it. |
| RFC 2047 encoded-words for Subject and display names, RFC 2231 for non-ASCII file names | German-language users (`morisoft.de`): umlauts in names and subjects are the normal case | MEDIUM | Reuse SES's encoder logic. |
| Header folding and CR/LF rejection in every header value | 500-recipient lists exceed 998 characters; header injection from CSV data | LOW-MEDIUM | |
| Bcc as a header | Only recipient channel; privacy-critical | LOW | Live-test the stripping. |
| Inline images with bracketed `Content-ID` | v0.2.0 feature must keep working on the new transport | LOW | Core already validates `cid:` both ways. |
| Limits in `validate`: raw size (35 MiB), 500 recipients, 998-character subject | Core Value: clear error before the call | LOW | Size estimate formula needed. |
| Error mapping tables above, status plus reason, no free text | Core Value: three categories | MEDIUM | Reason parsing is new (Graph and SES read other fields). |
| One retry after 401 using `freshAccessToken` | Same as Graph | LOW | The interface default exists; the providers override it. |
| Service-account `TokenProvider`: RS256 JWT, `iss` = `client_email`, `sub` = delegated user, `scope`, `aud` = token URI, `iat`, `exp` at most 1 hour, `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer` | Workspace auth mode | MEDIUM | `SHA256withRSA` on the JDK. Google JSON key file: read `client_email`, `private_key` (PKCS#8 PEM, `-----BEGIN PRIVATE KEY-----`, load with `PKCS8EncodedKeySpec`), `token_uri`; Jackson is already there. Different algorithm than Entra's PS256. |
| Convenience loader for the Google JSON key file | That file is how Google hands the key out | LOW | A second factory taking explicit email and key objects, mirroring `EntraClientCredentials`' PKCS12 loader. |
| Cached token with 5-minute margin, single-flight, safe for concurrent use | Same as Entra; Google tokens last 3,600 seconds | LOW-MEDIUM | Same logic now needed three times (Entra, Google service account, Google refresh token). |
| Refresh-token `TokenProvider`: `grant_type=refresh_token` with client ID, client secret and refresh token, all supplied by the consumer | Personal gmail.com has no service-account option; Google's OAuth client is the only way | LOW | No rotation of refresh tokens is expected on refresh (LOW; ignore any new one). No consent flow, no store, per the owner. |
| `gmail.send` scope as the default and only requested scope | Narrowest scope that sends | LOW | Sensitive, so apps in production need Google verification when public; a personal-use app in "Production" status works with the unverified-app screen (not read on a Google page today, LOW, check when writing the guide). |
| Sample: `transport=gmail`, secrets from named environment variables, pre-flight checks, example account file | Follows how `ses` was added | MEDIUM | See Dependencies. |
| `docs/gmail-setup.md` for both auth modes, plus spec, `docs/architecture.md` and README | Every transport so far ships its setup guide | MEDIUM | See the content list below. |

### Differentiators (worth doing because they serve the Core Value, in priority order)

| Feature | Value | Complexity | Notes |
|---|---|---|---|
| `retryAfter` from the 429 text "Retry after <timestamp>" when no `Retry-After` header exists | The one realistic failure of a bulk send is the daily mail-sending limit, where the right wait is hours, not seconds | LOW | Reads free text, which the project avoids elsewhere. The Google text is a timestamp, not an address. Cannot be provoked cheaply, and its exact format is only in community sources (LOW). **Defer**; ship plain transient and add if the owner ever hits it. |
| Sample pre-flight **warning** (not failure) when the CSV has more rows than the conservative daily limit (500) for `transport=gmail` | Google says a 200 can precede a silent drop after the quota; the journal would then claim rows as sent | LOW | Recommend P2, one `if`. Tradeoff: guessing the limit (500 consumer, 2,000 Workspace) is wrong for some accounts, hence a warning with the numbers. |
| Documented live status per mapping row, as in spec 6.3 and 10.5 | The owner's live test corrects the tables | LOW | Process, not code. |
| One MIME builder behind a package-private class used only by `gmail` | Keeps the transport readable | LOW | Not an interface. Two real users would justify sharing (see below). |
| Token fetch at sample pre-flight to prove credentials before the first send | Catches `invalid_grant` and `unauthorized_client` early | LOW | The sample already stops on auth errors (exit 3) at the first mail, so the gain is small. **Do not build.** |

### Anti-features (do not build; Rule 0 and the owner's scope)

| Anti-feature | Why requested | Why problematic | Instead |
|---|---|---|---|
| Threading (`threadId`, `In-Reply-To`, `References`) | "Reply in the same thread" | The library sends one new mail. Threading needs the original message headers and an identical subject; it needs reading mail | Out of scope; the consumer can add headers later if custom headers ever return |
| Labels, drafts (`drafts.create` / `drafts.send`), `messages.insert`, `messages.import` | Gmail-specific features | Most need `gmail.modify` or `gmail.compose`, a broader and restricted-class scope; none helps "send one mail" | `messages.send` only, scope `gmail.send` |
| Batch requests (`/batch`) | Speed for serial mail | Google says "Don't send batches larger than 50 requests" and warns that parallel requests trigger 429 concurrency errors; batching belongs to the consumer | Sequential sends with the sample's rate limit |
| Push notifications (`users.watch`), reading the mailbox, bounce handling | Delivery status | Needs a read scope, Pub/Sub and a server; the library only reports acceptance | Document that 200 means accepted, and that bounces arrive in the sender's mailbox |
| Resumable-upload protocol | Large files | Two requests, session handling, extra failure modes. Not needed if the live test accepts large simple uploads | Add via quick task only if the live test of a 20 MB mail fails |
| Local send-as alias check (`sendAs.list`) | Predict From problems | Needs another scope and an extra call per account | Send From as given and document the verified-alias rule |
| A consent flow, token store, local web server for the refresh token | Easy start for consumer accounts | Owner decision: out of scope in this milestone | Doc recipe for obtaining the refresh token once (OAuth Playground or a one-off script of the consumer's own); the library takes the string |
| Keyless service-account auth (workload identity, impersonation via `signJwt`, metadata server) | Many organisations block JSON keys | Needs `iamcredentials` calls and more scopes; each cloud environment differs | Document the org policy below and that the JSON key is the supported path |
| Shared `MimeBuilder` public API, or a `MessageEncoder` interface | Reuse by a later SMTP transport | Rule 0: no interface until two real implementations exist; SMTP is not in this repository | Package-private helpers; move them when SMTP arrives |
| Daily-quota tracking or counting sends in the library | Avoid the limit | Quota is per mailbox across all clients, so the library cannot know the count | Warning in the sample only |
| Copying the Gmail blocked-extension list | Early failure | Zip contents cannot be checked anyway, and the API's 400 already maps to permanent | Probe live once, decide later |
| `Message-ID` generation, `Sender`, `List-Unsubscribe`, DKIM, S/MIME | Deliverability | Existing out-of-scope list (custom headers, DKIM, S/MIME); Gmail signs outgoing mail itself | None |

## Feature dependencies

```
Gmail transport (send, validate, error mapping)
    └──requires──> MIME writer (headers, encoded-words, folding, QP, base64, boundaries)
    └──requires──> TokenProvider contract (existing: accessToken, freshAccessToken)
                       ├── service-account provider (RS256 JWT, JSON key loader, cache)
                       └── refresh-token provider (form post, cache)
    └──requires──> existing core: MailMessage, Attachment.contentId, build() cid checks, exceptions

Sample transport=gmail
    └──requires──> Gmail transport + both providers
    └──requires──> AccountFile / pre-flight pattern from SES (env-var names, required keys)

docs/gmail-setup.md ──requires──> live-test results (hard stop after the transport phase)
Spec / architecture / README updates ──require──> live-test results (status column of the mapping tables)
```

### Dependency notes

- **MIME writer and SES's sender encoder:** the encoder exists privately in `SesTransport`. Gmail needs the same function for every address header plus Subject. Two real users now exist, so moving it to one package-private home is justified by Rule 0. But the core package "imports only the JDK" and `graph`/`entra` must not import each other; the same should hold for `ses` and `gmail`. Cheapest compliant place: a small package-private class in the core package, or one copy in `gmail` with a test that pins it equal to SES's (the same trick already used for the `cid:` pattern). Roadmapper/architect to decide; low-stakes.
- **Token caching:** Entra's cache lives inside `EntraClientCredentials`. Two more providers need it. Same question: shared helper or three copies. Recommend one tiny shared helper (`token + expiry + single-flight`) once the third copy would be written.
- **Token endpoint override:** WireMock tests need the token URL to be settable (Entra deferred this; SES has `baseUrl`). Plan an option or constructor parameter. The service-account key file carries its own `token_uri`; never trust it for the audience without a check (use the fixed Google URL by default).
- **`TokenProvider.accessToken(scope)` has no subject:** a service-account provider instance equals one delegated mailbox. This shapes the sample's account file and docs (one account file per mailbox).
- **Live test gates the docs:** `docs/gmail-setup.md` and the spec status columns need the owner's results, so they come after the hard stop.
- **Sample depends on** the three-category error behaviour already in `SerialMail` (retry transient three times, stop on sender/auth errors with exit 3): no change expected for Gmail.

## What the sample needs for `transport=gmail`

Following the SES pattern (named environment variables for secrets, shipped example and dev account files, `.env.sample` entries, pre-flight in one report):

- Auth mode selection in the account file, for example `gmailAuth=serviceAccount|refreshToken` (exact, case-sensitive like `transport=`).
- Service account: path to the JSON key file (a path is not secret, the file is), the delegated user address, and nothing else; scope is fixed to `gmail.send`.
- Refresh token: client ID, and the client secret and refresh token read from named environment variables.
- Pre-flight: required keys present, key file readable and parseable, the environment variables non-empty, `validate` on every row's mail (existing mechanism), warning when rows exceed 500.
- `--dry-run` does not check Gmail options or limits beyond what SES's dry run does today (same accepted gap).

## What `docs/gmail-setup.md` must cover (both modes)

Common: enable the Gmail API in a Cloud project; the single scope `gmail.send`; the daily limits above (Workspace 2,000, consumer about 500, shared across all clients, a 200 can precede a silent drop); at-least-once delivery after a timeout; From must be the mailbox or a verified send-as alias; the 25 MB versus 35 MiB question with the measured result; the three error categories and what the caller does.

Service account: create the service account and a JSON key. **Check the organization policy first:** secure-by-default organizations created on or after 3 May 2024 enforce `iam.disableServiceAccountKeyCreation`, which blocks creating the JSON key (Google Cloud docs, read 2026-12-04, MEDIUM (verified); some organisations from February to April 2024 also have it). Then in the Admin console: Security > Access and data control > API controls > Manage Domain Wide Delegation > Add new, with the **numeric** client ID and the scope; the grant "usually takes a few minutes" and "might take up to 24 hours" to propagate, so an early `unauthorized_client` can be transient in practice. The delegated user needs a Gmail licence. Works for Workspace only, not for gmail.com.

Refresh token: create an OAuth client (desktop or web), consent screen with the `gmail.send` scope, obtain a refresh token once (the guide documents one recipe; the library does not run it), supply client ID, secret and token. **Set the consent screen to "In production"**: in "Testing" status the refresh token "expir[es] in 7 days" (OAuth overview, MEDIUM (verified)) and every send then fails with `invalid_grant`. Other expiry causes are listed in the token table above. Keep the token as a secret; the library never stores it.

## MVP definition

### Launch with (v0.4.0), sized in GSD terms

1. **Phase A, transport and providers (one phase, ends in the hard stop for the owner's live test).** MIME writer, `gmail` transport, `validate` limits, error mapping, service-account provider, refresh-token provider, WireMock tests, a `LiveGmailTest` tagged `live`. Largest piece: the MIME writer. If the phase feels big, split the two providers off as a second phase after the transport, since the transport can be tested against `RecordingTransport`-style fakes and a fixed token.
2. **Phase B, sample (one small phase).** `transport=gmail`, pre-flight, example files, 500-row warning.
3. **Phase C, docs and release readiness (one small phase, after the live test).** `docs/gmail-setup.md`, spec section, `docs/architecture.md` "Differences from the Google documentation", README, mapping tables with live status. The owner releases.

### Add after validation (quick tasks or a later milestone)

- Resumable upload route, only if a 20 MB simple upload fails live.
- Early blocked-extension check, only if the live `.exe` probe returns something unclear.
- `retryAfter` from the 429 text, only if the daily limit is hit in practice.
- A `SenderRejectedException` row, only if the live test shows a distinct answer for an unusable From.

### Future consideration

- Consent helper or token store: owner-deferred.
- SMTP transport: would share the MIME writer; that is when the shared helper earns its place.

## Feature prioritization matrix

| Feature | User value | Cost | Priority |
|---|---|---|---|
| Media-upload send of raw MIME | HIGH | LOW | P1 |
| MIME writer (alternative, related, mixed, folding, encoded-words) | HIGH | HIGH | P1 |
| Service-account provider (RS256, DWD, JSON key) | HIGH | MEDIUM | P1 |
| Refresh-token provider | HIGH | LOW | P1 |
| Error mapping with reason parsing | HIGH | MEDIUM | P1 |
| Limits in `validate` (35 MiB, 500 recipients, subject) | MEDIUM | LOW | P1 |
| Sample `transport=gmail` and pre-flight | HIGH | MEDIUM | P1 |
| `docs/gmail-setup.md` (both modes) | HIGH | MEDIUM | P1 |
| 500-row warning in the sample | MEDIUM | LOW | P2 |
| Shared token-cache helper / shared encoder | MEDIUM | LOW | P2 |
| `retryAfter` from 429 text | LOW | LOW | P3 |
| Blocked-extension early check | LOW | LOW | P3 |
| Resumable upload | LOW | MEDIUM | P3 |

## Comparison with other ways to send through Gmail

| Aspect | Google's own Java client (`google-api-services-gmail` plus Jakarta Mail) | Gmail over SMTP (XOAUTH2) | morimail `gmail` (this milestone) |
|---|---|---|---|
| Dependencies | The Google API client, Google auth library and Jakarta Mail (the sending guide's Java samples use `MimeMessage`) | Jakarta Mail and an OAuth library | Jackson only, JDK crypto, hand-written MIME |
| Auth | Library-handled OAuth, service account, refresh token | OAuth token as SMTP password; the app password route is separate | Two small token providers |
| Error model | `GoogleJsonResponseException`, caller interprets | SMTP reply codes | Three categories with a documented table |
| Fit | Full mailbox API | Conventional mail | One templated mail at a time |

The table is a summary of how Google's samples are built, not a survey of competitors. MEDIUM.

## Live-test checklist for the hard stop (what the roadmap should hand the owner)

Each item names the open question it answers. Never sends real mail from Claude; the owner runs these.

1. Send a small mail through the media-upload endpoint with `message/rfc822`: accepted? (confirms the recommended endpoint)
2. Send a mail with about 20 MB and one with about 26 MB of attachments: where does Gmail stop, and with which status? (decides the `validate` limit and whether resumable upload is needed)
3. To, Cc and Bcc: does the Bcc recipient receive it, and is the Bcc header absent from the To recipient's copy?
4. From: own address with a display name, a verified alias, an unlisted address. Is the name kept, is the address rewritten, is it an error?
5. HTML plus text: both parts present; inline image renders inline (bracketed Content-ID); non-ASCII subject, display name and file name display correctly; `Message-ID` and `Date` present in the received headers.
6. Auth failures: service account without delegation (`unauthorized_client`), delegated user that does not exist (`invalid_grant`), `sub` without a Gmail licence (400 `failedPrecondition`?), scope not in the Admin console (`unauthorized_client`), Gmail API disabled (403 `accessNotConfigured`?), revoked refresh token (`invalid_grant`), wrong client secret (`invalid_client`, which HTTP status).
7. A tiny `test.exe` attachment: which status and reason?

## Sources

Read on 2026-12-04 unless marked otherwise.

- Gmail API discovery document, revision 20261201: `https://gmail.googleapis.com/$discovery/rest?version=v1` (parsed locally: send method path, `mediaUpload.maxSize` 36700160, accept `message/*`, scopes, Message schema). MEDIUM (verified).
- `https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/send` (endpoints, `userId`, scopes). MEDIUM (verified).
- `https://developers.google.com/workspace/gmail/api/guides/sending` (raw base64url, MIME, threading rules, attachments in MIME). MEDIUM (verified).
- `https://developers.google.com/workspace/gmail/api/guides/uploads` (simple, multipart, resumable; `message/rfc822`; 5 MB guidance). MEDIUM (verified).
- `https://developers.google.com/workspace/gmail/api/guides/handle-errors` (reasons 400 `badRequest`, 401 `authError`, 403 `dailyLimitExceeded`, `domainPolicy`, `rateLimitExceeded`, `userRateLimitExceeded`, 429 variants, 5xx; read via fetch and raw HTML). MEDIUM (verified).
- `https://developers.google.com/workspace/gmail/api/reference/quota` (6,000 and 1,200,000 units per minute, `messages.send` 100 units, 500 recipients). MEDIUM (verified).
- `https://developers.google.com/workspace/gmail/api/auth/scopes` (`gmail.send` Sensitive, `mail.google.com` Restricted).
- `https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.settings.sendAs` (alias resource, `verificationStatus`; no statement on mismatched From).
- `https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace` (Workspace limits). MEDIUM (verified, redirect target of support.google.com/a/answer/166852).
- `https://knowledge.workspace.google.com/admin/gmail/gmail-message-header-limits` (header limits).
- `https://support.google.com/mail/answer/22839` (consumer limits), `https://support.google.com/mail/answer/6584` (25 MB), `https://support.google.com/mail/answer/6590` (blocked file types), `https://support.google.com/mail/answer/22370` (Send mail as; third-party "Send as" ends January 2027).
- `https://developers.google.com/identity/protocols/oauth2/service-account` (JWT claims, RS256, `sub`, token endpoint, error causes) and `https://developers.google.com/identity/protocols/oauth2#expiration` (refresh-token expiry reasons, 7 days in Testing, 100-token cap).
- `https://developers.google.com/identity/protocols/oauth2/web-server` and `.../native-app` (`invalid_grant`, `invalid_client`, `invalid_request` wording). Partly read; the status code of `invalid_client` was not found there (LOW).
- Domain-wide delegation steps and propagation text: `https://developers.google.com/identity/protocols/oauth2/service-account#delegatingauthority`.
- `https://cloud.google.com/resource-manager/docs/secure-by-default-organizations` (via search result, `iam.disableServiceAccountKeyCreation` on organisations created on or after 3 May 2024). MEDIUM (verified).
- LOW, community or vendor only, kept off the mapping unless marked LOW there: a vendor Gmail Bcc sample (Chilkat `gmail_send_bcc`), PHPMailer issue 2979 and Nylas notes on the Bcc and To headers, Nylas guides on raw MIME and the 5 MB JSON limit, Stack Overflow answers on 413 and the 25/35 MB figures, forum and vendor posts on `failedPrecondition` ("Mail service not enabled"), `insufficientPermissions` and From rewriting.
- Project: `docs/spec.md` sections 5, 6.3 and 10.5, `.planning/PROJECT.md`, `TokenProvider.java`, `EntraClientCredentials.java` (token error handling), `SesTransport.java` (sender encoder).

---
*Feature research for: Gmail API transport, morimail v0.4.0*
*Researched: 2026-12-04*
