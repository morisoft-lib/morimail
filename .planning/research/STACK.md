# Stack Research

**Domain:** Built-in Gmail API transport with hand-written MIME and two Google token providers (milestone v0.4.0)
**Researched:** 2026-12-04 (every Google page below was read on this date)
**Confidence:** HIGH for "no new dependency" and for what the JDK can do (run here); HIGH for endpoints, scope, token requests and JWT fields (Google's own pages plus Google's machine-readable API description); MEDIUM for message-size behaviour, the From header and the error rows (not documented or only community-reported; they go on the owner's live-test list)

This file covers only what v0.4.0 adds. The existing stack (Java 17, Maven wrapper, Jackson 2.23.0 as the only runtime dependency, `java.net.http.HttpClient`, `System.Logger`, JDK crypto, picocli in the sample, JUnit 6.1.3, AssertJ 3.27.7, WireMock 3.13.2 and the pinned build plugins) is unchanged. See `.claude/CLAUDE.md` and git history for the full previous table.

A note on the confidence tags. The `classify-confidence` seam rates the `webfetch` and `websearch` providers LOW and MEDIUM when verified, because they return summaries. I therefore read the decisive facts a second way, with `curl` on the raw Google page or on Google's discovery document (`https://gmail.googleapis.com/$discovery/rest?version=v1`, revision 20261201). The "Basis" column says which. Facts with basis "summary only" or "not on a Google page" are the ones to confirm live.

## Verdict

**No new runtime dependency, no new test dependency, no new build plugin, no mandatory version bump.** Everything Gmail needs is in JDK 17 or Jackson, and the JDK parts were run here (JDK 21 with `--release 17`):

| Need | Use | Status |
|------|-----|--------|
| HTTPS calls (token endpoint, send) | `java.net.http.HttpClient`, same pattern as `EntraClientCredentials` and `SesTransport` | existing |
| JSON (token response, service-account key file, error body) | Jackson databind 2.23.0 | existing |
| RS256 JWT signature | `Signature.getInstance("SHA256withRSA")` | JDK, run here, verified with OpenSSL |
| PKCS#8 PEM private key from the key file | `KeyFactory.getInstance("RSA")` + `PKCS8EncodedKeySpec`, PEM body decoded with `Base64.getMimeDecoder()` | JDK, run here, no BouncyCastle |
| MIME body encoding | `Base64.getMimeEncoder(76, "\r\n".getBytes(US_ASCII))` | JDK, run here |
| `Date` header | `DateTimeFormatter.RFC_1123_DATE_TIME` | JDK, run here (`Fri, 4 Dec 2026 09:05:00 GMT`) |
| Headers with non-ASCII (RFC 2047 encoded-words) | hand code, `=?UTF-8?B?...?=`; the same 15 lines already exist in `SesTransport.fromEmailAddress` | JDK only |
| Attachment file names (RFC 2231) | hand code, about 10 lines (percent-encode UTF-8 bytes) | JDK only, run here |
| Quoted-printable | **not needed**, see "MIME on the JDK" | no JDK class exists |

The only change worth considering is optional and unrelated to Gmail: Apache Maven 3.10.2 is now the current release (see "Version status").

## Recommended Stack

### Core Technologies (new capability to JDK API)

| Technology | Version | Purpose | Why Recommended |
|------------|---------|---------|-----------------|
| `java.net.http.HttpClient` | JDK 17 | `POST` to `oauth2.googleapis.com/token` and to the Gmail send URL | Already the project's only HTTP stack. Default HTTP/2 over TLS to Google works; SES pinned HTTP/1.1 for its own reasons, Gmail needs no pin. |
| `java.security.Signature` `SHA256withRSA` | JDK 17 | RS256 over `base64url(header).base64url(claims)` | The only algorithm Google's token server accepts. PKCS#1 v1.5, no `PSSParameterSpec` (unlike Entra's PS256). |
| `KeyFactory` RSA + `PKCS8EncodedKeySpec` | JDK 17 | Load the key file's `private_key` | The key file holds a `-----BEGIN PRIVATE KEY-----` block, which is PKCS#8. Strip the two marker lines, decode the rest with the MIME decoder (it ignores `\n` and whitespace), done. No OpenSSL, no BouncyCastle. |
| Jackson databind | 2.23.0 (unchanged) | Parse the key file and token/error JSON; write JWT header and claims | Already in the jar. Do not use it to write the Gmail request: with `uploadType=media` the request body is the raw message bytes. |
| `Base64` (basic, url, MIME) | JDK 17 | JWT parts (url, no padding), MIME parts (MIME, 76/CRLF), encoded-words (basic) | One class, three encoders, all needed. |

### Supporting Libraries

None. Not one. See "What NOT to Use".

### Development Tools

| Tool | Purpose | Notes |
|------|---------|-------|
| WireMock 3.13.2 (existing) | Fake token endpoint and fake Gmail endpoint | Make both base URLs injectable like `EntraClientCredentials.authority(URI)` and the SES `baseUrl` option. Match `POST /upload/gmail/v1/users/me/messages/send` with query `uploadType=media` and header `Content-Type: message/rfc822`. |
| `openssl dgst -sha256 -verify` | One-time proof that the RS256 signature is interoperable | Same one-off cross-check used for PS256 in 0.1.0. Done here with a throwaway key: `Verified OK`. Do not commit the key. |
| `python3` `email.parser` with `email.policy.default` | One-time independent check that the hand-written MIME parses without defects | Done here: nested `multipart/mixed` > `related` > `alternative`, inline `Content-ID`, RFC 2047 subject and From, RFC 2231 file name, zero defects. A manual procedure, not a CI test: CI must stay JDK-only and offline. |

## Google facts the code is built on

All read 2026-12-04. "Raw" means read with `curl` from the page or the discovery document, so it is the primary text and not a summary.

### Send endpoints (answer to "which endpoint, which size")

| Fact | Value | Basis |
|------|-------|-------|
| Metadata (JSON) URI | `POST https://gmail.googleapis.com/gmail/v1/users/{userId}/messages/send`, body `{"raw": "<RFC 2822 message, base64url>"}` | Raw: https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/send (updated 2026-04-15) and https://developers.google.com/workspace/gmail/api/guides/sending (updated 2026-09-10) |
| Media upload URI | `POST https://gmail.googleapis.com/upload/gmail/v1/users/{userId}/messages/send?uploadType=media`, header `Content-Type: message/rfc822`, body = the raw message bytes | Raw reference page (upload URI) and discovery document (`/upload/gmail/v1/users/{userId}/messages/send`, accepts `message/*`). The uploads guide https://developers.google.com/workspace/gmail/api/guides/uploads shows the same request with the host `www.googleapis.com`; use `gmail.googleapis.com`, which is the discovery `rootUrl` |
| `userId` | `me` means the authenticated user. With a service account and `sub`, `me` is the impersonated mailbox. With a refresh token, `me` is the consenting user | Raw reference page |
| Upload types | `media` (single request, raw message only), `multipart` (`multipart/related`, message plus JSON metadata), `resumable` (session request first, then data, can resume; path `/resumable/upload/gmail/v1/users/{userId}/messages/send`) | Raw uploads guide plus discovery document |
| Maximum size on the media endpoints | 36,700,160 bytes (35 MiB), `message/*` only. The reference page no longer prints a size; the discovery document does | Raw discovery document `mediaUpload.maxSize` |
| Gmail's own message limit | 25 MB attachment limit for sending (Workspace Business, Education, Enterprise Standard; personal Gmail also 25 MB). Whether it counts the base64 overhead is not stated | Summary only: https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace and https://support.google.com/mail/answer/6584 |
| Response | HTTP 200 with a `Message` (`id`, `threadId`, `labelIds`). Not needed by the library; send returns nothing | Raw reference page |
| Recipients | Sent "to the recipients in the To, Cc, and Bcc headers", so the `Bcc` header must be in the raw message | Raw discovery `description` of `send` |
| Recipients per message through the API | 500 | Summary only: Workspace sending-limits page; the quota page https://developers.google.com/workspace/gmail/api/reference/quota also says 500 |
| Quota cost | `messages.send` = 100 units; 6,000 units per user per minute (so about 60 sends a minute per mailbox); 1,200,000 per project per minute | Summary only: quota page |
| Daily sending | Workspace: 2,000 messages per user per rolling 24 hours (1,500 for mail merge, 500 for trial accounts). A 429 is returned when the daily sending limit is reached | Summary only: Workspace sending-limits page and https://developers.google.com/workspace/gmail/api/guides/handle-errors |

**Recommendation (one path, not two): use `uploadType=media` for every send.** Tradeoff, and it is reversible and low-stakes (it is one method in the transport):

- The JSON path is the one every Google client library takes and the one the sending guide shows, but it wraps the message twice (MIME already holds base64 parts, then base64url over all of it, about 1.33 times more, plus a JSON string). Community reports (Stack Overflow, 2015 to 2019, only secondhand here) describe HTTP 413 on this path above roughly 5 MB, and answers there point to media upload. I found no Google statement on the JSON path's own size limit.
- The media path sends the bytes once, needs no base64url, no JSON writing and no copy of the message into a Jackson tree, and has a documented ceiling (35 MiB) that is above Gmail's 25 MB limit. The uploads guide calls `media` suited to "5 MB or less" because a failed upload must be repeated from the start; the library never retries a send, so that reason does not apply. `resumable` exists for that reason (resume after a drop); this library sends once and the caller owns retries, so it is not needed.
- `multipart` is only for sending JSON metadata (for example `threadId`, labels) along with the message. Out of scope.
- Fallback if the owner's live test shows `media` misbehaving: the JSON path is the same MIME bytes through `Base64.getUrlEncoder().withoutPadding()` into `{"raw":"..."}`. Both padded and unpadded base64url appear in Google's own samples (Java `encodeBase64URLSafeString`, Python `urlsafe_b64encode`), so either is fine.
- Confidence: MEDIUM. Both URLs are documented; which one behaves better for a 20 MB message is unproven and goes on the live-test list.

**Limits for `validate`** (checked before any request, in the transport, like Graph and SES): at most 500 recipients across To, Cc and Bcc; estimated encoded message size at most 25,000,000 bytes (conservative reading of "25 MB", exactly the approach SES took with "40 MB"; the 36,700,160-byte media ceiling is the hard upper bound but Gmail's 25 MB bites first); the 54 blocked extensions below. Estimate = headers (16 KiB allowance) + for each attachment `ceil(size / 57) * 78` (76 base64 characters plus CRLF per 57 raw bytes) + bodies as UTF-8 base64 likewise.

Blocked extensions (Gmail help page, raw, 54 entries, read 2026-12-04): `.ade .adp .apk .appx .appxbundle .bat .cab .chm .cmd .com .cpl .diagcab .diagcfg .diagpkg .dll .dmg .ex .ex_ .exe .hta .img .ins .iso .isp .jar .jnlp .js .jse .lib .lnk .mde .mjs .msc .msi .msix .msixbundle .msp .mst .nsh .pif .ps1 .scr .sct .shb .sys .vb .vbe .vbs .vhd .vxd .wsc .wsf .wsh .xll`, "including their compressed form (like .gz or .bz2 files) or when found within archives (like .zip or .tgz files)" (https://support.google.com/mail/answer/6590). **That page describes the Gmail web app. Whether `messages.send` enforces it is not documented**; check one `.exe` live before treating the list as an API rule. Recommended: reject by extension in `validate` (cheap, safe: it only prevents a send that the web app would refuse), and do not look inside archives.

### Scope

| Fact | Value | Basis |
|------|-------|-------|
| Minimum scope for send | `https://www.googleapis.com/auth/gmail.send` ("Send email on your behalf"), listed under **Sensitive** scopes | Raw https://developers.google.com/workspace/gmail/api/auth/scopes (updated 2026-09-10) |
| Other scopes `send` accepts | `https://mail.google.com/`, `gmail.modify`, `gmail.compose` (all Restricted); the discovery document also lists `gmail.addons.current.action.compose` and `gmail.send.self`, which are not on the scopes page. Do not use either | Raw reference page and discovery document |
| What to request | `gmail.send` only, for both providers. It cannot read mail, which is the point | Same |

`gmail.send` being Sensitive (not Restricted) matters for the refresh-token mode: a consumer's own OAuth client needs the consent screen set to production for tokens that last, and an unverified production app shows a warning screen (MEDIUM, general OAuth behaviour; belongs in `docs/gmail-setup.md`, not in code).

### Token endpoint and grants

One endpoint for both: `POST https://oauth2.googleapis.com/token`, `Content-Type: application/x-www-form-urlencoded`. Success is HTTP 200 JSON with `access_token`, `expires_in` (seconds, 3600 in Google's example), `scope`, `token_type` `Bearer`. Do not parse the token. (Raw: https://developers.google.com/identity/protocols/oauth2/service-account and https://developers.google.com/identity/protocols/oauth2/web-server, read 2026-12-04.)

**Service account with domain-wide delegation (JWT bearer grant).** Form fields: `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer`, `assertion=<signed JWT>`. (The raw HTTP example on Google's page prints a misspelled `urn%3Aietf%3A...`; the value above is the correct one.)

| JWT part | Field | Value |
|----------|-------|-------|
| Header | `alg` | `RS256`, "only one value"; "The only signing algorithm supported by the Google OAuth 2.0 Authorization Server is RSA using SHA-256" |
| Header | `typ` | `JWT` |
| Header | `kid` | optional, the key file's `private_key_id`; "Google may reject tokens with an incorrect key ID". Recommended: send it |
| Claims | `iss` | the service account's email, the key file's `client_email` |
| Claims | `sub` | the mailbox to impersonate (for delegated access). **Required by this library**, see below |
| Claims | `scope` | space-delimited scopes; here `https://www.googleapis.com/auth/gmail.send` |
| Claims | `aud` | "always `https://oauth2.googleapis.com/token`" |
| Claims | `iat` | now, seconds since the epoch |
| Claims | `exp` | "a maximum of 1 hour after the issued time". Recommended: `iat` + 600 s, as in spec 7.2 for Entra; the assertion is used at once |

Errors on the token request (same page): `invalid_grant` with "Invalid JWT Signature" (key not the service account's), "Not a valid email or user ID" (`sub` user does not exist), "Invalid JWT: Token must be a short-lived token (60 minutes) and in a reasonable timeframe" (wrong local clock, or `exp` more than 65 minutes after `iat`, or `exp` before `iat`); `unauthorized_client` ("Unauthorized client or scope in request", the service account is not authorized in the Admin console); `access_denied` (a requested scope is not authorized there). Domain-wide delegation is set by a super administrator in the Admin console, Security > Access and data control > API Controls > Domain wide delegation, with the service account's numeric client ID and the scope list; it "can take a few minutes, and in some cases up to 24 hours" (summary only; belongs in the setup guide).

Decision for the architecture file, with a recommendation: **require `sub` and fail at construction without it.** A service-account token with no `sub` is a token for the service account itself, which has no mailbox; community reports say Gmail then answers `400 FAILED_PRECONDITION` (not on a Google page I read, MEDIUM-LOW). Requiring `sub` makes that state unreachable. Also **ignore the key file's `token_uri`** (it differs between Google's console and gcloud variants of the file) and use the constant above for both the POST and `aud`, with an injectable override for WireMock. Reversible; matches Google's `aud` text.

**Refresh-token provider (consumer supplies client ID, client secret, refresh token).** Form fields: `client_id`, `client_secret`, `grant_type=refresh_token`, `refresh_token`. Google's page marks `client_secret` "Optional" (some client types have none); require it anyway, since the owner's decision is that the consumer supplies all three and a Google web or desktop client always has one. Response has no new refresh token; `scope` is whatever the original consent granted, so the requested `scope` argument cannot narrow or widen it. Ignore it, as the seam passes it only for the service-account provider. (Raw web-server page, "Refreshing an access token".)

A refresh token stops working (error `invalid_grant`) when, per https://developers.google.com/identity/protocols/oauth2#expiration (summary only): the user revoked access; it was unused for six months; the user changed their password and the token has Gmail scopes (**this applies to `gmail.send`**); the account passed its limit of live refresh tokens, 100 per Google Account per client ID, oldest dies first and silently; time-limited consent ended; an admin restricted the service (`admin_policy_enforced`); the admin's session length was exceeded. And: a Cloud project with user type External and publishing status **Testing** gets refresh tokens that "expire after 7 days" (unless only basic profile scopes are used). That last point will be the most common cause of "worked last week, now AuthRequired" for a consumer; it belongs in `docs/gmail-setup.md` and in the error message wording.

Mapping carried over from `EntraClientCredentials` (same shape, same rows, no new design): HTTP 2xx parse; 429 and 5xx transient with `Retry-After` as whole seconds; any other status `AuthRequiredException` with `error` and `error_description` cleaned (Google's `error_description` for `invalid_grant` names no mailbox in the cases above, but pass it through the same `clean()`). Cache per scope with the 5-minute margin, single flight, `freshAccessToken(scope, rejectedToken)` override; the `TokenProvider` interface already has all of that, so it needs **no change**.

### Service-account key file

| Fact | Value | Basis |
|------|-------|-------|
| Fields | `type` (`service_account`), `project_id`, `private_key_id`, `private_key`, `client_email`, `client_id`, `auth_uri`, `token_uri`, `auth_provider_x509_cert_url`, `client_x509_cert_url` (newer files add `universe_domain`) | Summary only: https://docs.cloud.google.com/iam/docs/keys-create-delete (example JSON; the page shows `token_uri` as `https://accounts.google.com/o/oauth2/token` in the console tab and `https://oauth2.googleapis.com/token` in the gcloud tab; `universe_domain` not on the page, from general knowledge) |
| Fields the library needs | `client_email`, `private_key`, `private_key_id` (for `kid`). Check `type` is `service_account`. Ignore the rest | decision |
| `private_key` | a JSON string with `\n` escapes holding `-----BEGIN PRIVATE KEY-----` ... `-----END PRIVATE KEY-----`, which is PKCS#8. Jackson turns the escapes into real newlines; the MIME decoder would ignore them anyway | The Google page prints the key placeholder only; PKCS#8 follows from the BEGIN line and was proven here by parsing an OpenSSL-made PKCS#8 PEM with `PKCS8EncodedKeySpec` on the JDK |
| Not supported on purpose | a PKCS#1 `BEGIN RSA PRIVATE KEY` block, the legacy `.p12` key, `GOOGLE_APPLICATION_CREDENTIALS` lookup, metadata-server credentials | Rule 0; give a clear error that names the unsupported header |

## MIME on the JDK (answer to "can the JDK build RFC 2045/2047/2231 correctly")

Yes, with about 60 lines of hand code and no quoted-printable. Run here and parsed back by Python's `email` module with zero defects:

- **Base64 body parts.** `Base64.getMimeEncoder(76, "\r\n".getBytes(US_ASCII))` gives lines of 76 characters joined by CRLF; the 200-byte test produced lines of 76, 76, 76 and 40 characters. It adds **no CRLF after the last line**, so the writer must add one before the next boundary. A maximum line length that is not a multiple of four is rounded down (78 gave 76). The no-argument `getMimeEncoder()` also uses 76, but with CRLF too.
- **Quoted-printable: no JDK class exists, and none is needed.** Use `Content-Transfer-Encoding: base64` for the text part, the HTML part and every attachment. One code path. Cost: HTML that is mostly ASCII is about 33 percent bigger than with quoted-printable; against a 25 MB limit and bodies of a few KB this is noise. It also removes the soft-line-break and trailing-space traps of quoted-printable. The alternative `7bit` for pure-ASCII bodies has a 998-character line limit that templates can break; `8bit` is not promised for the API. Recommended: always base64.
- **RFC 2047 encoded-words** for Subject and display names: `=?UTF-8?B?...?=` with at most 45 UTF-8 bytes per word (72 characters, under the 75 of RFC 2047), split at code-point boundaries. `SesTransport.fromEmailAddress` already does this for one address. The subject needs the same split and, because it can run to several words, **folding with `\r\n ` between encoded-words** so no line passes 998 characters (RFC 5322 hard limit; 78 is the recommended one). SES sent "no folding"; Gmail's subject can be long, so fold here.
- **RFC 2231 / 8187 file names.** For a non-ASCII name write `Content-Disposition: attachment; filename*=UTF-8''<percent-encoded UTF-8>` and nothing else; for an ASCII-safe name a plain quoted `filename="..."`. **Do not use `java.net.URLEncoder`**: it turned `Übersicht Q3 *final*~.pdf` into `%C3%9Cbersicht+Q3+*final*%7E.pdf` (a `+` for the space, `*` left alone, `~` escaped), which is the form encoding, not RFC 8187's. A hand loop over the UTF-8 bytes that keeps `A-Za-z0-9` and ``!#$&+-.^_`|~`` and writes `%XX` for the rest gave `%C3%9Cbersicht%20Q3%20%2Afinal%2A~.pdf`, and Python decoded it back to the original name. Do not send both a plain `filename` and `filename*`: Python picked the plain one and Gmail picks the other, so clients disagree. RFC 2231 continuations (`filename*0*=`) are only for names beyond the line limit; reject such names in `validate` (SES uses 255 chars) instead of implementing them.
- **Structure** for the full case: `multipart/mixed` (regular attachments last) containing `multipart/related` (inline images with `Content-ID: <id>` and `Content-Disposition: inline`) containing `multipart/alternative` (text, then HTML). Omit the layers that are empty. Boundaries: a fixed prefix plus a random UUID, ASCII. Because every part body is base64, and `-` is not in the base64 alphabet, no body line can start with `--` and so no boundary can collide with content.
- **Headers to write:** `Date` (`RFC_1123_DATE_TIME`, locale-independent), `MIME-Version: 1.0`, `From`, `To`, `Cc`, `Bcc` (**must be present** for Gmail to deliver to Bcc recipients), `Reply-To`, `Subject`, `Content-Type`. All CRLF line ends, ASCII only, so the finished message is `US_ASCII` bytes. Reject CR and LF in every header value (header injection); `InvalidMailException` already exists for that.
- **Not confirmed by any Google page:** whether Gmail replaces or keeps the `From` header (Gmail is known to restrict `From` to the mailbox or a verified send-as alias; the search I ran found only the sendAs settings pages and no statement for `messages.send`); whether it strips the `Bcc` header from delivered copies; whether it adds `Message-ID` when absent. Treat all three as live-test rows (From: alias and non-alias; Bcc: received copy; Message-ID: in the received message source). Do not generate a `Message-ID` until the live test shows it is needed.

## Integration points with the existing code

| Point | What to do |
|-------|-----------|
| Package | `de.morisoft.morimail.gmail` (transport, provider, MIME writer) and `de.morisoft.morimail.google` (token provider), parallel to `ses` and `entra`. `gmail` and `google` must not import each other (same rule as `graph` and `entra`). Register `gmail` in `BuiltInTransports`, one line. |
| Token provider | One class with two static factories, shaped like `EntraClientCredentials.withSecret/withCertificate`: `withServiceAccount(keyFile or fields, subject)` and `withRefreshToken(clientId, clientSecret, refreshToken)`. Only the form body differs, so splitting into two classes would copy the cache, single flight, error mapping and `Retry-After` code. The owner asked for "two providers"; two factories on one class satisfy that. Low-stakes, reversible. |
| `TokenProvider` | Unchanged. `accessToken(scope)` and `freshAccessToken(scope, rejected)` cover Gmail's 401 retry the way Graph uses them. The Gmail transport asks for `https://www.googleapis.com/auth/gmail.send`. |
| `TransportProvider.create(options, auth)` | Gmail needs an auth: a `null` auth fails when the account is built (the reverse of SES). Options stay opaque: only `baseUrl` (test server, same validation as SES) and nothing else; the mailbox is the token's concern (`me`). |
| RFC 2047 code | Needed in both `ses` and `gmail`. Recommended: copy the 15 lines into the Gmail MIME class and leave SES alone. A shared public helper would add public API for 15 lines (Rule 0). Cheap to merge later. |
| Sample | Key file path and refresh-token fields come from environment variables, same pattern as the SES keys. The key file content is a secret: never log the file, the key, the assertion, the token or the form. |
| Tests (all offline) | WireMock for token and send; a round-trip RS256 test that verifies the assertion with the public key (as for PS256); golden-string tests for headers (encoded-word splitting, folding, RFC 2231); a MIME structure test that decodes the produced bytes with the JDK only. The Python cross-check above is a one-time manual step. |

## Alternatives Considered

| Recommended | Alternative | When to Use Alternative |
|-------------|-------------|-------------------------|
| `uploadType=media` with `message/rfc822` | JSON `raw` path | If the live test shows the media path failing or being refused for some account type. Same MIME bytes, plus base64url and a one-field JSON object. |
| `uploadType=media` | `uploadType=resumable` | Only if the library ever retries or resumes a send itself. It does not. |
| `uploadType=media` | `uploadType=multipart` | Only to send `threadId` or labels with the message. Out of scope. |
| Hand-written MIME | Angus Mail 2.0.5 (`org.eclipse.angus:angus-mail`, latest stable on Central; 2.1.0-M1 is a milestone) | Already planned for the SMTP milestone, where it is unavoidable. The owner chose hand-written MIME for Gmail; the 60 lines above work. If SMTP later brings Angus into the jar, revisit and let Gmail use it. |
| Hand-written MIME with a manual Python cross-check | Angus Mail in `test` scope only, as an independent MIME parser | Gives a CI check that the writer and the parser do not share one mistake. Needs the owner's yes (Rule 0: ask before adding any dependency). Recommended: no; the golden tests plus the live test are enough. |
| One token class, two factories | Two classes | If the two modes diverge in their cache or error rules. They do not today. |
| Service-account JWT on the JDK | `google-auth-library-oauth2-http` 1.58.0 or `google-api-client` 2.9.3 | Never for this project; both pull Guava, Google HTTP client and more. The owner decided on plain REST. |
| Always base64 for text parts | Quoted-printable by hand | Only if a recipient-side filter is shown to penalise base64 text. No evidence; do not build it speculatively. |

## What NOT to Use

| Avoid | Why | Use Instead |
|-------|-----|-------------|
| `google-api-client`, `google-api-services-gmail`, `google-auth-library-*` | Vendor SDKs for REST calls; large transitive trees; breaks "Jackson only" | Two `HttpClient` calls |
| Jakarta Mail / Angus Mail in the library jar | Owner decision; tied to SMTP; extra dependency | Hand-written MIME |
| BouncyCastle or any PEM library | The key file's PEM is PKCS#8 and the JDK reads it | `PKCS8EncodedKeySpec` |
| `java.net.URLEncoder` for file names | Form encoding: `+` for space, leaves `*`, escapes `~` | Hand percent-encoder over UTF-8 bytes |
| Quoted-printable | No JDK class; one more code path; no benefit here | base64 everywhere |
| `uploadType=resumable` or `multipart` | Extra requests or a metadata part that this library never uses | `media` |
| Scope `gmail.compose`, `gmail.modify`, `https://mail.google.com/` | Restricted scopes, more than a sender needs; changes the consent and review burden | `gmail.send` |
| A service-account token without `sub` | Token for an account with no mailbox; Gmail refuses (reported) | Require `sub` at construction |
| Key file `token_uri` as the endpoint | Two spellings exist in Google's own files | Constant `https://oauth2.googleapis.com/token`, injectable for tests |
| A consent flow, token store, or `GOOGLE_APPLICATION_CREDENTIALS` | Owner decision (out of scope) | Consumer passes the three values |
| Maven 4 | Central plugin says publishing fails on it (unchanged from the previous stack file) | Wrapper stays on Maven 3.x |

## Stack Patterns by Variant

**If the consumer has Google Workspace and a service account with domain-wide delegation:**
- Use `withServiceAccount(keyFile, subject)`. The impersonated mailbox is `sub`; Gmail's `me` is that mailbox.
- Because Workspace allows 2,000 messages a day per user and 6,000 quota units a minute (60 sends), the sample's default of 20 mails a minute fits.

**If the consumer has only a personal Gmail account:**
- Use `withRefreshToken(clientId, clientSecret, refreshToken)`; a service account cannot reach a personal mailbox (domain-wide delegation exists only in Workspace; MEDIUM, general knowledge).
- The consumer's OAuth client must not stay in "Testing" or the refresh token dies after 7 days.

## Version Compatibility and status

Checked on Maven Central (`maven-metadata.xml`) and maven.apache.org on 2026-12-04, against the pins in the parent POM.

| Item | Pinned | Current stable on 2026-12-04 | Action |
|------|--------|------------------------------|--------|
| jackson-bom / databind | 2.23.0 | 2.23.0 (Jackson 3.3.0 exists under `tools.jackson`, unchanged decision) | none |
| `org.wiremock:wiremock` | 3.13.2 | 3.13.2 (4.0.0-beta.44 is the newest release marker, not stable) | none |
| junit-bom | 6.1.3 | 6.1.3 (6.2.0-M1 is a milestone) | none |
| assertj-core | 3.27.7 | 3.27.7 (4.0.0-M1 milestone) | none |
| picocli | 4.7.7 | 4.7.7 | none |
| maven-compiler / surefire / jar / javadoc / source / gpg / dependency / wrapper / resources / clean / install / deploy plugins | 3.16.0 / 3.6.1 / 3.5.1 / 3.12.0 / 3.4.0 / 3.2.8 / 3.11.0 / 3.3.4 / 3.5.0 / 3.5.0 / 3.2.0 / 3.2.0 | same | none |
| central-publishing-maven-plugin | 0.12.0 | 0.12.0 | none |
| Apache Maven (wrapper) | 3.10.1 | **3.10.2** ("Apache Maven 3.10.2 is the latest release. It is the recommended version for all users"; 4.0.0-rc-7 is "Preview"; archive on Central dated 2026-11-18) | optional: change the `distributionUrl` in `.mvn/wrapper/maven-wrapper.properties`, run `./mvnw -B -ntp verify` and the scoped `-Prelease` build once. Fast-sized, reversible. I did **not** run a build on 3.10.2. Do it on its own, not inside a Gmail phase. |
| GitHub Actions `checkout` v7.0.1, `setup-java` v6.3.0 | as in CI | not rechecked in this run | check only if CI is touched |

No Jackson, WireMock or JUnit change is needed for the new code. WireMock 3.13.2 needs nothing special for a raw `message/rfc822` body: match the query with `withQueryParam("uploadType", equalTo("media"))` and read the bytes with `getBody()`.

## Installation

```bash
# Nothing to install. No dependency, plugin or version changes for v0.4.0.
# Optional, separate quick task: wrapper to Maven 3.10.2
# edit distributionUrl in .mvn/wrapper/maven-wrapper.properties, then:
./mvnw -B -ntp verify
```

## Open items for the owner's live test (hard stop after the transport phase)

1. Does `uploadType=media` with `Content-Type: message/rfc822` send with a `gmail.send` token for both providers? Try a 1 MB and a 20 MB message. If either fails, switch to the JSON `raw` path (same bytes).
2. Does Gmail count base64 overhead against 25 MB? Send one mail just under and one just over 25,000,000 encoded bytes; adjust the constant and the live-status column.
3. `From`: the mailbox itself, a verified send-as alias, and an address that is neither. Does Gmail keep, rewrite or refuse it? Which HTTP status and `reason`?
4. `Bcc`: does the Bcc recipient receive it, and is the header gone from other recipients' copies? Is a `Message-ID` added?
5. A `.exe` attachment: does the API refuse it, with which status?
6. Error rows: no `sub` (service account), wrong scope on a refresh token (`insufficientPermissions` reported by the community, not on the handle-errors page), a revoked refresh token, a user that does not exist for `sub`, Gmail API disabled in the project (reported as 403 `accessNotConfigured`, not on a page I read). The handle-errors page lists 400 `badRequest`, 401 `authError`, 403 `dailyLimitExceeded` / `domainPolicy` ("The domain administrators have disabled Gmail apps") / `rateLimitExceeded` / `userRateLimitExceeded`, 404, 429 (daily sending limit, bandwidth, "Too many concurrent requests for user"), and 500, 502, 503, 504 `backendError`; the JSON error body is `error.code`, `error.message` and `error.errors[].reason`. The error-mapping design is for the architecture and pitfalls files; this file only supplies those inputs.

## Sources

- https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/send: endpoints, scopes, `userId` (raw page, last updated 2026-04-15, read 2026-12-04). HIGH.
- https://gmail.googleapis.com/$discovery/rest?version=v1 (revision 20261201, read 2026-12-04): media upload paths, `maxSize` 36700160, accepted `message/*`, scope list, `raw` field text, `send` description naming To, Cc and Bcc. HIGH (Google's machine-readable API description).
- https://developers.google.com/workspace/gmail/api/guides/uploads: upload types and when to use each, the `message/rfc822` example (summary plus search; the host there is `www.googleapis.com`). MEDIUM.
- https://developers.google.com/workspace/gmail/api/guides/sending (raw, last updated 2026-09-10): base64url `raw`, samples using both padded and unpadded base64url. HIGH.
- https://developers.google.com/workspace/gmail/api/auth/scopes (raw, last updated 2026-09-10): `gmail.send` is Sensitive; the three other send scopes are Restricted. HIGH.
- https://developers.google.com/identity/protocols/oauth2/service-account (summary, cross-checked on the claim names with the library behaviour of the Entra client): JWT header and claims, token endpoint, `grant_type`, `sub`, domain-wide delegation, token errors. MEDIUM-HIGH.
- https://developers.google.com/identity/protocols/oauth2/web-server (summary, second part read separately): refresh request and response. MEDIUM-HIGH.
- https://developers.google.com/identity/protocols/oauth2#expiration (summary): refresh-token death reasons, 7-day Testing expiry, 100-token cap. MEDIUM.
- https://docs.cloud.google.com/iam/docs/keys-create-delete (summary): key file fields. MEDIUM.
- https://developers.google.com/workspace/gmail/api/guides/handle-errors, https://developers.google.com/workspace/gmail/api/reference/quota, https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace, https://support.google.com/mail/answer/6584 (summaries): HTTP error rows, quota units, 500 recipients, 25 MB. MEDIUM.
- https://support.google.com/mail/answer/6590 (raw): the 54 blocked extensions. HIGH for the list, unverified for API enforcement.
- Stack Overflow threads via web search (2015 to 2019, secondhand): 413 on the JSON path above about 5 MB. LOW; the reason `media` is recommended but still on the live-test list.
- repo1.maven.org `maven-metadata.xml` for jackson-bom, wiremock, junit-bom, assertj-core, picocli, the build plugins, apache-maven, angus-mail, google-api-client, google-auth-library-oauth2-http; https://maven.apache.org/download.cgi. HIGH.
- Run here on 2026-12-04 (Temurin 21.0.13 with `--release 17`, OpenSSL 3.5.5, Python 3 `email.policy.default`): PKCS#8 PEM parse, SHA256withRSA signature verified by `openssl dgst -sha256 -verify` (`Verified OK`), MIME encoder line layout, `RFC_1123_DATE_TIME` output, a full nested MIME message parsed with no defects, RFC 2231 file name round trip, `URLEncoder` versus hand encoder. HIGH for what ran. Runtime behaviour on a real JDK 17 was not testable here; these APIs exist since Java 8 to 11, so risk is low, and CI on Temurin 17 is the proof.

---
*Stack research for: Gmail API transport and Google token providers in morimail (v0.4.0)*
*Researched: 2026-12-04*
