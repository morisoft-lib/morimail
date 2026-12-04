# Pitfalls Research

**Domain:** Adding a built-in Gmail API `users.messages.send` transport with hand-written RFC 5322 / MIME on the JDK, plus two Google token providers (service account with domain-wide delegation, consumer-supplied refresh token), sample-CLI support, docs and an owner-run live test, to an existing Java 17 library (JDK `HttpClient` + Jackson only) — milestone v0.4.0
**Researched:** 2026-12-04
**Confidence:** HIGH on Google's published facts (read from Google pages and the live Gmail API discovery document today, with URLs below). MEDIUM on MIME rules (RFCs I know well, one re-read today) and on community-reported Gmail behaviour. LOW items are marked. Gmail behaviour that no Google page states is collected in the live-test list (L1 to L9) and must not be treated as settled until the owner has run it.

**Phase labels used below.** The roadmap for v0.4.0 does not exist yet (the next phase number is 13). The "Phase to address" lines use six proposed topics. The roadmapper may merge or split them; the likely shape is the first three as one "transport" phase, then the hard stop, then the sample and the docs, as in v0.3.0.
- **P-AUTH** - the two Google `TokenProvider`s (JWT signing, PEM parsing, token cache, token error mapping).
- **P-MIME** - the hand-written MIME builder (headers, encodings, structure).
- **P-SEND** - the Gmail transport itself: request shape, `raw` encoding, `validate` limits, error mapping, registration.
- **P-LIVE** - the owner-run live test (hard stop) and the correction of the error table afterwards.
- **P-CLI** - sample `transport=gmail`.
- **P-DOCS** - `docs/gmail-setup.md`, spec, `docs/architecture.md`, README.

**What was read and what was not.** Read today (2026-12-04), primary: the Gmail API discovery document (`https://gmail.googleapis.com/$discovery/rest?version=v1`, revision 20261201), the Gmail quota, error, sending, upload and scopes pages, the service-account OAuth page, the OAuth overview page (refresh-token expiry), the OAuth app audience page, the Workspace domain-wide-delegation and sending-limit pages, the Gmail help pages for blocked file types, attachment size, sending limits and send-as, the Cloud secure-by-default and service-account policy pages, and RFC 2047 section 2 and 5. Not read as primary and therefore only MEDIUM or LOW: any statement about Gmail rewriting `From`, `Message-ID` or `Date`, stripping `Bcc`, the size of the JSON (non-upload) path, and the exact bodies of Gmail's error answers. The existing code (`MailAddress`, `Mail.Builder`, `SesTransport.fromEmailAddress`, `EntraClientCredentials`, `SendCommand`, `ImportRulesTest`, `.gitignore`) was read to see what the core already guarantees and what it does not.

---

## Critical Pitfalls

### Pitfall 1: Header injection and unquoted values in hand-written MIME

**What goes wrong:**
A value that reaches a MIME header is written as it is. The core rejects only a carriage return or line feed (`MailAddress.hasLineBreak`) in the subject, display name, file name, content type and content ID. It does not reject other control characters, a `"`, `\`, `;` or `,` in a display name or file name, a content type such as `image/png; name=x` or `text/html; charset=utf-7`, or a content ID with non-ASCII or control characters (the content-ID rule rejects only white space, quotes, parentheses and angle brackets). Written raw into a header, these break parsing (a comma in a display name splits the recipient list), inject extra parameters, or produce a header Gmail answers with `400`. Because the library is generic and the values often come from CSV rows and templates, this is also a header-injection channel for whatever the core let through.

**Why it happens:**
In Graph and SES the transport put these values into JSON fields, so quoting and encoding were the server's job. With raw MIME the transport is the serializer, and the core's checks were written for "no line break", which was enough for JSON.

**How to avoid:**
Treat every value as untrusted at the point where it is written, not in the core. One small header-writing method in the `gmail` package:
- Subject, display names: RFC 2047 encoded-words whenever the text is not short printable ASCII (see Pitfall 2). A B-encoded word can carry any byte, so a NUL, a tab or a U+2028 cannot break the line.
- Display name that is printable ASCII with specials (`, ; : < > ( ) @ " \`): a quoted string with `\` and `"` escaped, as `SesTransport.fromEmailAddress` already does.
- File name: plain quoted string only for a conservative ASCII set; anything else as RFC 2231 `filename*=UTF-8''%XX...` (percent-encoding turns every dangerous byte into `%XX`).
- Content type: in `validate`, accept only `type/subtype` made of RFC 2045 token characters (no space, `;`, `"`, `=`, control or non-ASCII). Reject, do not repair.
- Content ID: in `validate`, accept only printable ASCII without `<`, `>`, `"`, `\`, `;`; reject non-ASCII (a `Content-ID` header cannot carry an encoded-word, and `cid:` URLs are percent-encoded by RFC 2392, so the HTML and the header would disagree).
- Email addresses: the core already forbids whitespace, control characters and `, ; < > ( ) [ ] \ " :`. Add in `validate`: ASCII only in the whole address (the core allows non-ASCII; a raw non-ASCII address in a header needs SMTPUTF8, which this library does not claim), as SES does for the local part.
- Never build a header with `String.format` over unchecked values; build with one method that throws `InvalidMailException` for a value it cannot write safely.

**Warning signs:**
A unit test with `Müller, "Hans" <x>`, a subject `a\u0000b`, a file name `x";y.pdf`, a content type `text/plain; boundary=x` and a display name of 3000 characters. If any produces a header that an independent parser (see Pitfall 17) reads differently from the input, the writer is wrong.

**Phase to address:** P-MIME (writer), P-SEND (`validate` rules for content type, content ID, ASCII addresses).

---

### Pitfall 2: RFC 2047 encoded-words done as in SES (one line, joined by a space)

**What goes wrong:**
The SES transport's `fromEmailAddress` splits a long non-ASCII name into 45-byte B-words and joins them with a single space, with the comment "There is no header folding". That was correct for SES, where the value sits in a JSON field. In a raw MIME header the same output has lines far over the 76 characters that RFC 2047 allows for a line holding encoded-words ("each line of a header field that contains one or more 'encoded-word's is limited to 76 characters", RFC 2047 section 2). Several other things go wrong in the same area:
- An encoded-word inside a quoted string (`"=?UTF-8?B?...?=" <a@example.org>`) is not decoded by a strict parser (RFC 2047 section 5 forbids it); many clients tolerate it, some show the raw `=?UTF-8?B?`.
- A word cut inside a UTF-8 sequence or a surrogate pair gives garbage characters at the join (the SES code avoids this by splitting at code points; the Gmail code must keep that test).
- A recipient header (`To`, `Cc`, `Bcc`) with many addresses written on one line exceeds the hard limit of 998 characters per line (RFC 5322 section 2.1.1) at about 30 recipients with names. Gmail's per-message limit is 500 recipients, so a legitimate mail reaches this.
- A long ASCII subject with no spaces cannot be folded (folding is only allowed at white space) and also breaks the 998 limit.
- A subject that contains the literal text `=?utf-8?q?...?=` is decoded by clients and displays something other than what was written.

**Why it happens:**
The encoded-word helper exists and looks reusable, and `graph`, `entra` and `ses` are kept apart on purpose (`ImportRulesTest`), so the helper is copied, and the "no folding" assumption is copied with it.

**How to avoid:**
- Copy the helper into the `gmail` package (the import rule requires a copy) but change the join to `CRLF SP` so each encoded-word sits on its own folded line (RFC 2047 section 2: words separated by CRLF SPACE; decoders drop that white space between adjacent encoded-words).
- Use one rule for subject and names: if the text is not printable ASCII, or is longer than about 60 characters, or contains `=?`, encode it all as B-words of at most 45 bytes (72 characters, under 75). Encoding a long ASCII subject costs only readability of the raw MIME and removes the "cannot fold" problem.
- A display name is encoded as a whole, never as a part of a quoted string; the address stays outside as `<addr>`.
- Fold the `To`, `Cc`, `Bcc` lists after each comma with `CRLF SP`. A single address longer than 998 characters is impossible after `validate` (cap address length at 254 as RFC 5321 does).
- Keep the surrogate-pair and 4-byte emoji tests from SES (emoji in a name, two-word umlaut name).

**Warning signs:**
Any generated header line longer than 76 characters when it holds an encoded-word, or longer than 998 characters at all. Add an assertion in the MIME tests that no line of the output exceeds 998 characters and no header line holding `=?` exceeds 76.

**Phase to address:** P-MIME.

---

### Pitfall 3: Line endings, base64 line length, bare LF from templates, long HTML lines

**What goes wrong:**
- The message uses `\n` (a Java text block, `System.lineSeparator()`, `%n`, or a template with Unix newlines) where MIME requires CRLF. Gmail often accepts it, which hides the bug until a stricter hop or client sees it.
- The base64 of an attachment is written in one 40-megabyte line (limit 998, and 76 by RFC 2045 for encoded text), or with `Base64.getEncoder()`; `Base64.getMimeEncoder()` gives 76-character lines with CRLF but writes no CRLF after the last line, so the next boundary is glued to the final base64 characters (`...AAA==--boundary`) and the attachment is corrupt or lost.
- A body written as 7bit/8bit keeps the template's own line structure. Mail templates are often one very long line of HTML (over 998 characters) or contain bare LF, both illegal in 7bit/8bit parts.
- The boundary line is not preceded by CRLF, or the blank line between headers and body is missing (the body is then read as a malformed header).

**Why it happens:**
JSON transports never needed line discipline. The temptation to write bodies "as they are, 8bit" is strong because it reads well in a debugger.

**How to avoid:**
- Write every part body as base64 (UTF-8 bytes of text and HTML, file bytes for attachments) through `Base64.getMimeEncoder(76, new byte[] {'\r','\n'})`, and always append CRLF after the encoded body before the boundary line. This removes bare-LF and long-line problems for bodies by construction, and keeps one encoding path for text, HTML and files (Rule 0: no quoted-printable encoder to get wrong). The cost is 33 percent size on text, which is small next to attachments. Deliverability: some spam filters score base64 text parts slightly worse (community claim, not verified, LOW); if the live test shows spam-foldering, switch text parts to quoted-printable in a later milestone, not now.
- All structural newlines come from one constant `CRLF = "\r\n"`; headers are assembled as bytes in a `ByteArrayOutputStream` or a `StringBuilder` with explicit `\r\n`, never `println`.
- A boundary cannot collide with a base64 body: base64 text never contains `-`, and a delimiter line starts with `--`. If every body is base64, no collision scan is needed; pick the boundary as a fixed prefix with a hyphen plus a random UUID, quoted in the header, at most 70 characters. State this reasoning in a code comment, because it is the reason no scan exists.
- Test with an attachment whose size is 0, 1, 2, 3, 56, 57, 58 and 100,000 bytes (the sizes around the 57-byte line unit and the padding cases) and parse the output back with an independent parser (Pitfall 17).

**Warning signs:**
The independent parser reports defects such as "missing end boundary" or an attachment of the wrong length; any byte `\n` not preceded by `\r` in the output (assert this in a test over the whole message).

**Phase to address:** P-MIME.

---

### Pitfall 4: Wrong MIME tree (alternative order, related vs mixed) and Content-ID syntax

**What goes wrong:**
- `multipart/alternative` parts in the wrong order: the plain-text part must come first and the HTML part last (the last part is the preferred one). Reversed, clients show the plain text.
- Inline images placed in `multipart/mixed` instead of `multipart/related` with the HTML: Outlook then lists them as attachments and may not render them in the body.
- Wrong nesting when some parts are missing. The shapes are: text only, HTML only, text plus HTML, each with or without inline images, each with or without attachments. A fixed three-level tree with empty levels produces empty multiparts, which some clients reject.
- `Content-ID: logo` without angle brackets (the header needs `<logo>`), or angle brackets copied into the HTML (`src="cid:<logo>"`). In this repository the core stores the bare ID and checks the HTML against it, so the transport must add the brackets in the header only. (Graph used a bare `contentId` in JSON; that confirmed behaviour does not carry over to MIME.)
- A text-only mail and an HTML-only mail: the core allows both (an HTML body, an optional text body); the transport must handle `html == null` if the core allows it, and must not emit a `multipart/alternative` with one part.
- Inline images with `Content-Disposition: attachment` (shown as attachments) or an attachment without `Content-Disposition` at all.

**Why it happens:**
The tree is easy to get right for the one shape the developer tests first.

**How to avoid:**
Build the tree bottom-up from the data: `body = text? html? (alternative if both)`, then `related = body + inline images` if there are inline images, then `mixed = related + attachments` if there are attachments. Emit a multipart only when it has two or more children. Inline parts get `Content-Disposition: inline; filename=...` and `Content-ID: <id>`; regular attachments `Content-Disposition: attachment; filename=...`. Write a table-driven test over the 2 x 2 x 2 x 2 combinations that parses the result and asserts the type tree and the part order. In the Gmail live test, send one mail with text, HTML, an inline image and an attachment and check it in Gmail web and one desktop client (the Graph inline test was also a live check, "renders inline live").

**Warning signs:**
The inline image shows as an attachment chip in Gmail or Outlook; the plain text shows instead of the HTML.

**Phase to address:** P-MIME (tree and tests), P-LIVE (render check).

---

### Pitfall 5: The `raw` field must be base64url; Jackson and the MIME encoder produce the wrong thing

**What goes wrong:**
Google defines `raw` as "The entire email message in an RFC 2822 formatted and base64url encoded string" (discovery document, revision 20261201; HIGH). Standard base64 (`+`, `/`) gives a 400. This repository's habit points the wrong way: Graph and SES put attachment bytes into Jackson `byte[]` properties, and Jackson writes a `byte[]` as standard base64. Putting the MIME bytes into an `ObjectNode.put("raw", byte[])` or a POJO field of type `byte[]` compiles and fails at runtime. `Base64.getMimeEncoder()` for the `raw` field adds CRLF every 76 characters (invalid inside a JSON string value and not base64url anyway). Whether Gmail accepts padded `=` or only unpadded text is not stated; Google's own samples use Python `urlsafe_b64encode` (padded) and Java `encodeBase64URLSafeString` (unpadded), so both appear to be accepted (MEDIUM; the sending guide read today says only "base64URL encoded").

**Why it happens:**
Copying the Graph transport (which uses Jackson's `byte[]` base64) as a template.

**How to avoid:**
Encode the MIME bytes once with `Base64.getUrlEncoder().withoutPadding().encodeToString(mimeBytes)` and put the resulting `String` in the JSON with `ObjectNode.put("raw", String)`. A unit test decodes the sent `raw` with `Base64.getUrlDecoder()` and compares the bytes with the MIME the builder produced, and asserts the string contains neither `+`, `/` nor line breaks. Include one MIME whose standard base64 would contain `+` and `/` (bytes `0xFB 0xFF`) so the test fails if the wrong encoder is used. The live test settles padded versus unpadded (L3).

**Warning signs:**
WireMock tests that never decode `raw` (they pass with any string); a 400 `invalidArgument` on the first live send.

**Phase to address:** P-SEND.

---

### Pitfall 6: Size limits counted on the wrong thing, and the 35 MB that is not the JSON limit

**What goes wrong:**
Several different numbers are in play and they are easy to mix up:
- The discovery document gives the media-upload `maxSize` of `messages.send` as `36700160` bytes, which is 35 MiB, accepting `message/*` on `/upload/gmail/v1/users/{userId}/messages/send` (HIGH, read today). That is the limit of the upload endpoint. The ordinary JSON endpoint `/gmail/v1/users/{userId}/messages/send` carrying `{"raw": "..."}` has no published limit on the pages read today. A third-party guide says the JSON path "works for messages up to 5 MB" (MEDIUM-LOW, vendor blog, not Google), and a WordPress support thread reports a 413 for a file of about 11 MB. The Google uploads guide calls simple upload suitable "for quick transfer of smaller files, for example, 5 MB or less" (that is a recommendation, not a stated hard limit).
- Gmail's own message limit is separate and lower: the help page says "For personal Gmail accounts, the limit is 25 MB" for attachments, and that "your Google Workspace administrator sets the attachment sending limits" for work accounts (no figure). Whether the API enforces 25 MB at send time or the mail bounces afterwards is not stated (L4).
- Sizes grow twice: base64 of attachments in the MIME is 4/3 plus a CRLF per 76 characters (about 1.37 times the file), and `raw` base64url of the MIME is another 4/3 inside the JSON. A 5 MiB attachment makes about 6.8 MiB of MIME and about 9.1 MiB of JSON. The SES estimate ignored MIME line breaks and was "about 2.6% optimistic"; for Gmail, where the MIME is the payload, the line breaks must be counted.
- Memory: the file bytes, the MIME bytes, the base64url string and the JSON body exist at the same time, about four copies. A 25 MiB attachment needs well over 100 MiB of heap per concurrent send.

**Why it happens:**
"35 MB" is the number found first; the Graph and SES `validate` code counted one encoding.

**How to avoid:**
- Decide the request shape before writing `validate`: (a) JSON `raw` on the normal endpoint (the owner's stated plan), or (b) `uploadType=media` with `Content-Type: message/rfc822` and the raw MIME bytes as the body (no base64url, no JSON wrapper, one copy fewer, 33 percent smaller, the 35 MiB figure applies to it). Recommendation: write (a) as decided, keep the limit constant conservative, and have the live test probe a size ladder (for example 1, 4, 6, 10, 20 and 24 MiB of attachment) that prints one line each, exactly as the Graph and SES probes did. If (a) fails below the target size, switch to (b) as a contained change inside the transport. Do not assume 35 MiB for (a).
- In `validate`, compute the size from the actual structures: `mimeBytes = headers + sum over parts of (ceil(n/57)*78 approx)`, then the JSON size from that, and compare with named constants whose comment says which source and which live result each rests on. Until the probe has run, the constant for (a) should be a conservative guess marked as such (the Graph constants carried the same kind of note).
- Use the 25 MB help-page figure as a documented advice in the guide, not as a library limit, because a Workspace admin can set it lower.
- Cap attachments in `validate` so the heap use is bounded, and say in the Javadoc that a send holds several copies of the mail in memory.

**Warning signs:**
`validate` passes and the send answers 413 or 400; a heap spike when the sample sends the largest campaign attachment; a limit constant that cites "35 MB" without saying which endpoint.

**Phase to address:** P-SEND (shape, `validate`), P-LIVE (probe ladder, correct the constants), P-DOCS (state what was measured).

---

### Pitfall 7: Bcc is a header the server must strip, and nothing Google published says it does

**What goes wrong:**
`messages.send` sends "to the recipients in the `To`, `Cc`, and `Bcc` headers" (discovery document description, HIGH), so Bcc recipients must be written as a `Bcc:` header in the MIME; there is no separate envelope. Whether Gmail removes that header from the copies it delivers is not stated on any page read today. It is widely believed to (as an SMTP client would), and the Sent copy keeps it. If it did not, every recipient would see the blind-copy list, which cannot be undone after a campaign. Writing a Bcc header only when there are Bcc recipients, and never writing it for a mail without, is correct but not sufficient.

**Why it happens:**
Graph and SES take Bcc as a separate JSON list; the habit of "the server handles it" is carried over without a check.

**How to avoid:**
Make the Bcc case a required step of the live test (L1): send one mail with a Bcc recipient to two mailboxes the owner controls, open "Show original" in the Bcc mailbox and in the To mailbox, and record whether `Bcc:` appears in either. Until that is recorded, the guide and the spec must not claim Bcc privacy. If a Bcc header does appear in the delivered copy, the fallback is to send one message per Bcc recipient with that recipient in `To` (a change in the transport, not a library feature), which the owner should decide before release. Also: a recipient in both `To` and `Bcc` is delivered once; do not try to deduplicate.

**Warning signs:**
No live evidence for Bcc in the test report; unit tests that only check the MIME has a `Bcc:` line.

**Phase to address:** P-LIVE (decisive), P-SEND (header written only when Bcc present), P-DOCS (claim only what was seen).

---

### Pitfall 8: `From` is silently rewritten, and the impersonated user is not visible to the transport

**What goes wrong:**
With domain-wide delegation the token is for one user (the `sub` claim). The request uses `userId = me`, which is that user. If the MIME `From` is another address, Gmail does not return an error: it is expected to send as the authenticated user (or as a verified send-as alias of that user). The sendAs resource says `sendAsEmail` is "the email address that appears in the From: header for mail sent using this alias" and `verificationStatus` says whether the address "has been verified for use as a send-as alias"; no page read today states what Gmail does with an unverified or foreign `From`. The Gmail help page says "If you send an email from an invalid alias, you get a bounce email" (HIGH for that sentence). So the outcomes are: sent as the primary address, bounced later, or accepted as the alias, and the API call returns 200 in every case. This is the same shape as the Graph alias problem found after 0.1.0 (Exchange rewrote the sender to the primary address, fixed in 0.3.0 by sending `from` in the body), but here nothing in the response says which happened.
The transport also cannot compare `From` with the delegated user, because the `TokenProvider` interface exposes only `accessToken(scope)`. A consumer who builds one `Mailer` account per mailbox gets it right; one who reuses one account with varying `from` addresses gets silent rewriting. Separately, a wrong shortcut is `userId = <from address>` in the path: with delegation that fails with "Delegation denied" for any user other than `sub` (community reports, MEDIUM) and echoes the address in the error text.
Further, Google's send-as help page says that from January 2027 Gmail will stop supporting "Send as" for third-party addresses such as `@yahoo.com` or `@outlook.com`; Workspace aliases and other Gmail addresses are unaffected (HIGH, read today). Docs that suggest a custom send-as address on a personal account will be wrong from then on.

**Why it happens:**
The Graph transport has a hard server-side check (403/404 for a mailbox you may not send as) that maps to `SenderRejectedException`. Gmail has none that applies here.

**How to avoid:**
- Always use `users/me/messages/send`; never put the from-address in the path.
- Document plainly in `docs/gmail-setup.md` and the Javadoc: one account per delegated mailbox, `defaultFrom` equal to the `sub` user or a verified alias of it, and that Gmail may rewrite a foreign `From` without an error.
- In the sample, add a pre-flight check that the `from` address of the account equals the configured delegated user (the sample owns both values), as a pre-flight problem, not a library feature. In the library, do nothing more (Rule 0): the transport has no way to know.
- Live test (L2): send with `From` set to a verified alias, and with `From` set to an unrelated address, and record what the recipient sees and whether a bounce arrives. Record the result in `docs/spec.md` as the Graph alias result was.
- Do not call `sendAs.list` to check: it needs another scope (`gmail.settings.basic`) and another call; that is a feature, not a fix.

**Warning signs:**
A campaign whose `From` shows the wrong address in the first test mail; bounce mails from "Mail Delivery Subsystem" in the sender's mailbox; the message `Delegation denied` in a 403.

**Phase to address:** P-LIVE (L2), P-CLI (pre-flight), P-DOCS.

---

### Pitfall 9: Error mapping copied from Graph/SES: Gmail quota errors are 403, one 403 means five things, and the message text names addresses

**What goes wrong:**
- Google says "If you exceed a quota, you'll receive a 403: User rate limit exceeded HTTP status code response" (quota page, HIGH). The error guide lists `rateLimitExceeded` and `userRateLimitExceeded` as 403 with "use exponential backoff", `dailyLimitExceeded` as 403, and also a 429 "User-rate limit exceeded" for per-user sending limits, bandwidth and "Too many concurrent requests for user" (HIGH). A mapping that sends "403" to `AuthRequiredException`/`SenderRejectedException` as Graph does stops a whole serial campaign on the first rate limit; a mapping that sends every 403 to transient retries a missing scope or a disabled API forever. Other 403 answers are real configuration errors: the API not enabled in the project (`SERVICE_DISABLED`), insufficient scope (`insufficientPermissions` / `ACCESS_TOKEN_SCOPE_INSUFFICIENT`), `domainPolicy` ("the domain doesn't allow your app to access Gmail"), and `forbidden`.
- The `error.message` text names things the library must not echo: community reports show "Delegation denied for `<user address>`" and "Gmail API has not been used in project `<number>` before or it is disabled. Enable it by visiting `<URL with the project number>`". The failure-message rule of this project (status, a code and a request id only, no server free text) applies, as it did for Graph (`ErrorInvalidUser` named the sender) and SES (the free text is never read).
- A `400` is not one thing either: `failedPrecondition` ("Precondition check failed") is reported by many users when the token has no delegated user or the user has no usable mailbox (community, MEDIUM), which is a credential/mailbox problem; `invalidArgument` with a bad header or attachment is a permanent mail error. Mapping both to `InvalidMailException` tells the consumer to fix a mail that is fine.
- `Retry-After` is not documented for Gmail; the 429 answer carries a "retry time" in its message text, not stated as a header (the error guide read today says "with a retry time" only). The library reads only a header and only whole seconds, so `retryAfter()` is empty and the sample waits its default 30 seconds.
- A 5xx or a network error after the request was written may mean Gmail accepted the mail; a retry can deliver twice (at-least-once, as documented for Graph and SES).

**Why it happens:**
Graph and SES both signal throttling with 429 or 503 and have clear "mailbox" semantics; the table is copied and then fixed one live failure at a time.

**How to avoid:**
Write the table before the code and key it on the allow-listed `error.errors[0].reason`, then the Google status string (`PERMISSION_DENIED`, `RESOURCE_EXHAUSTED`, `FAILED_PRECONDITION`, `INVALID_ARGUMENT`, `UNAUTHENTICATED`) taken from the body field `error.status`, then the HTTP status class, reading only those identifier-shaped fields (pattern like the SES `ERROR_TYPE`), never `error.message`. Proposed table (every row WireMock-only until the live test; mark live status in the spec table as the Graph and SES tables do):

| Answer | Mapping | Note |
|--------|---------|------|
| 2xx | accepted | Parse nothing that must exist (Google returns `id`, `threadId`, `labelIds`); do not fail a send because the body is odd. |
| 401 | one retry with `freshAccessToken`, then `AuthRequiredException` | As Graph. |
| 400 `FAILED_PRECONDITION` | `SenderRejectedException` | The delegated user has no mailbox, or no delegated user (MEDIUM). |
| 400 other, 413 | `InvalidMailException` (permanent) | Bad header, bad attachment, too large. |
| 403 reason `rateLimitExceeded`, `userRateLimitExceeded`, `dailyLimitExceeded`, `quotaExceeded` | `TransientMailException` | HIGH for the first two, documented. |
| 403 any other or none, and 401 after retry | `AuthRequiredException` | Same idea as SES decision A3 (the SES rule that a 401 or 403 with no known error type means "fix credentials"). Covers scope, disabled API, `domainPolicy`. |
| 429, 408, 5xx, I/O error, timeout | `TransientMailException` | |
| any other 4xx, 3xx | `PermanentMailException` | Redirects are never followed. |

If the sample must not hammer a daily limit (Pitfall 10), add a small strict parser for the "retry after" timestamp in the 429 text only if the live test shows the shape; that is an owner decision, since it reads server text (only a matched timestamp, never echoed).

**Warning signs:**
A test that maps 403 to one category only; a failure message containing a project number or an address (the library's `@`-scrubber in `clean()` would catch addresses but not project numbers); a campaign that stops with exit 3 on a rate limit.

**Phase to address:** P-SEND (table and allow-list), P-LIVE (correct the table), P-DOCS (live-status column in the spec).

---

### Pitfall 10: A 200 does not mean sent when a daily limit is hit, and the sample retries too briefly

**What goes wrong:**
Google says, about per-user sending limits, that "there can be a delay of several minutes before the API begins returning 429" and "You can't assume that a 200 response means the email was successfully sent", and that exceeding daily limits "might result in these errors for multiple hours" (error guide, HIGH). The daily limits differ by account type: for personal Gmail, sending to more than 500 recipients in one mail or more than 500 emails a day can trigger "You have reached a limit for sending mail", resuming "within 1 to 24 hours" (Gmail help page, HIGH). For Google Workspace: 2,000 messages and 10,000 total recipients per day per user, 3,000 external recipients, 500 recipients per message through the Gmail API, and a block of "up to 24 hours" when exceeded (Workspace help page, HIGH; the page says limits can change without notice).
The serial sample therefore can journal row 501 as sent although Gmail will bounce it, and a rerun "never sends twice" so the recipient is lost. When Gmail does answer 403/429, the sample's default is 30 seconds and three retries (`SendCommand`: 30 s default, 5 min cap, four attempts), which cannot outwait a daily limit, so each remaining row burns four attempts.
The per-minute quota is a different limit: 6,000 units per user per minute and `messages.send` costs 100, so 60 sends a minute per mailbox (derived from the quota page; older blogs quote 15,000 units, which is out of date). The sample default of 20 a minute is within it.

**Why it happens:**
Graph and SES also have daily limits, but their answers are loud and immediate (SES sandbox 200 a day, a 400 `MessageRejected`).

**How to avoid:**
- Documentation and pre-flight: the sample warns (not fails) when the number of recipient rows exceeds 500, noting that a personal Gmail account may not send more per day, and 2,000 for Workspace; the guide states the limits with the page URLs and "can change without notice".
- Treat a daily-limit 403/429 as the run's problem, not the row's: this repo has only three categories, so the minimal change is in the sample, not the library: after a transient failure of the last attempt, the sample already goes on to the next row; consider stopping the run after N consecutive exhausted transient rows (a small counter in `SendCommand`). Raise this with the owner as a choice; do not add a fourth exception type (Rule 0).
- State in the guide that the journal records what the API accepted, not what was delivered, and tell the owner where to look (the Sent folder and bounce messages in the sender's mailbox).
- Keep at-least-once semantics documented as for SES.

**Warning signs:**
Bounce mails in the sender's inbox after a run that reported success; many rows journalled `transient` with the same status in a row.

**Phase to address:** P-CLI (pre-flight warning, stop rule), P-DOCS.

---

### Pitfall 11: Domain-wide delegation set up with the wrong identifier, the wrong scope string, or not yet propagated

**What goes wrong:**
Setup failures are the most likely first experience and each gives a vague answer:
- Admin console identifier: Google's service-account page says an error `unauthorized_client` "Client is unauthorized to retrieve access tokens using this method" occurs when the service account was authorized by its email address instead of its numeric client ID, and the console field is "Client ID". The admin docs say "Enter the Client ID for either the service account or the OAuth 2.0 client". The numeric `client_id` is in the key JSON file, and in the Cloud console under the service account's advanced settings. Using `client_email` there is the commonest slip.
- Scope string: the Admin console field is "OAuth scopes (comma-delimited)" in the developer page and "add each scope" in the admin page, while the JWT `scope` claim is space-delimited. Pasting a comma list into the claim gives `invalid_scope` ("Scopes must be space-separated, not comma-separated"); not authorizing the exact string gives `unauthorized_client` or `access_denied`. Use the exact string `https://www.googleapis.com/auth/gmail.send` in both places; do not assume a broader authorized scope covers a narrower requested one (LOW, not stated on the pages read). The discovery document also lists `https://www.googleapis.com/auth/gmail.send.self`, which does not appear on the Gmail scopes page read today (HIGH that it is not documented there); do not use it.
- Propagation: the developer page says "a few minutes", the admin page says "Changes can take up to 24 hours but typically happen more quickly". A failure right after setup does not prove a wrong value (same lesson as the Graph 403 right after a permission grant).
- Edit semantics: "You can't edit the client ID" in the admin page, so a wrong ID means deleting and re-adding (it also warns that deleting makes dependent apps "immediately stop working").
- Other setup walls: the Gmail API must be enabled in the Cloud project (403 `SERVICE_DISABLED`); a delegated `sub` that does not exist gives `invalid_grant` "Invalid email or User ID"; for organizations created on or after 3 May 2024 the policy `iam.managed.disableServiceAccountKeyCreation` is enforced by default, so creating the JSON key is refused until an organization-policy administrator lifts it (Cloud secure-by-default page, HIGH; existing keys are not affected); multi-party approval, if enabled, needs a second super administrator.
- Omitted `sub`: a token without `sub` is a token for the service account itself, which is not a Gmail user, and Gmail answers 400 `FAILED_PRECONDITION` (community, MEDIUM).

**Why it happens:**
Two consoles (Cloud and Admin), two identifiers that look alike, two scope separators, and a delay.

**How to avoid:**
- Make `sub` mandatory in the provider's factory (an `IllegalArgumentException`, not a runtime 400).
- The provider's token error mapping returns a fixed hint per Google `error` value instead of Google's free text: `unauthorized_client` -> "the client ID and the exact scope must be authorized in Admin console > API controls > Domain-wide delegation; allow up to 24 hours", `invalid_scope`, `invalid_grant` (see Pitfall 12), `access_denied`, `admin_policy_enforced`, `disabled_client`. This beats quoting `error_description` (the Entra client quotes it, which let tenant IDs leak) and keeps the "no server free text" rule.
- `docs/gmail-setup.md` as a numbered list with the real values to copy: `client_id` from the key file, the exact scope, the Admin path "Security > Access and data control > API controls > Manage Domain Wide Delegation", the waiting time, and a "no output yet? wait, then check these three things" section. Also name the key-creation org policy.
- Sample pre-flight: parse the key file and print "client_id to authorize: NNN" (the numeric ID is not secret, but still keep it out of committed files), and check `type` is `service_account`.

**Warning signs:**
`unauthorized_client` right after setup (wait first, then check the three things), `invalid_scope` (comma), `access_denied`.

**Phase to address:** P-AUTH (mandatory `sub`, fixed hints), P-DOCS (the guide), P-CLI (pre-flight).

---

### Pitfall 12: `invalid_grant` means five different things, and a Testing-status refresh token dies after 7 days

**What goes wrong:**
For the service account, `invalid_grant` covers a nonexistent `sub` user, a bad `iat`/`exp` or clock ("Invalid JWT: Token must be a short-lived token (60 minutes) and in a reasonable timeframe"), and "Invalid JWT Signature" (key deleted, disabled or expired, or the JWT wrongly encoded) (service-account page, HIGH). For the refresh-token provider, `invalid_grant` means the refresh token no longer works. Google lists the reasons (OAuth overview page, HIGH): the user revoked access; the token was unused for six months; the user changed the password and the token contains Gmail scopes; more than 100 refresh tokens exist for that account and client ID (the oldest stops working without warning); a session-control policy; and, for an external app whose consent screen is in "Testing" status, "Authorizations by a test user will expire seven days from the time of consent" (audience page, HIGH), including the refresh token. A consumer who gets a token on Monday and runs the campaign next Tuesday sees `invalid_grant` with no hint that the status is the cause. Moving the app to "In production" ends the 7-day rule; an unverified app with a sensitive scope such as `gmail.send` shows an "unverified app" warning and is capped at 100 new users (audience page, HIGH), which is fine for one owner. Tokens issued while in Testing keep their short life, so a new consent is needed after publishing (community, MEDIUM). `Internal` apps (Workspace only) are not subject to the Testing status ("Publishing status is not applicable to Internal or Personal projects", HIGH; the audience page does not state their token lifetime).
The common refresh failure that is not a lifetime issue: a token obtained in the OAuth Playground with its default Google-owned client cannot be refreshed with the consumer's own `client_id` and `client_secret`; it must be created with "Use your own OAuth credentials" (community, MEDIUM, widely reported).
Also, `invalid_grant` from a refresh must not be retried: a retry cannot succeed. Mapping the 400 to `TransientMailException` or to `InvalidMailException` is wrong; it is `AuthRequiredException` (re-consent), as Entra token errors are.

**Why it happens:**
One error name, many causes; the 7-day expiry is a console setting, not something visible in the token.

**How to avoid:**
- Map every 4xx from the token endpoint except 429 to `AuthRequiredException` (as `EntraClientCredentials` does), 429 and 5xx and I/O to `TransientMailException`, and put a fixed hint in the message chosen by the allow-listed `error` value, for `invalid_grant` on a refresh token naming the likely reasons in one sentence: "revoked, unused for six months, password changed, more than 100 tokens, or the consent screen is in Testing status (7 days)".
- `docs/gmail-setup.md` for the refresh-token mode: set the consent screen to "In production" (accept the warning) or use an Internal app; create the token with the consumer's own client; keep the client ID and secret and the refresh token in environment variables; say which console page shows the status.
- Never log or echo the token response. Do not persist a refresh token that a response returns: Google normally returns none on refresh; if one appears, ignore it (no token store, as the milestone requires).

**Warning signs:**
`invalid_grant` exactly seven days after the first successful run; a token that works in the Playground and not in the library.

**Phase to address:** P-AUTH (mapping, hints), P-DOCS (setup and the 7-day warning).

---

### Pitfall 13: The service-account JWT: lifetime, clock, claims and signature details

**What goes wrong:**
- `exp` more than one hour after `iat` is rejected ("This value has a maximum of 1 hour after the issued time", service-account page, HIGH; the error section mentions a tolerance near 65 minutes). A hard-coded `exp = iat + 3600` is at the limit; with an `iat` taken slightly in the future (clock ahead) the token is "not in a reasonable timeframe".
- `iat` and `exp` written as JSON numbers with fractions or as strings (a `Map<String, Object>` with `Instant` or `double`), or milliseconds instead of seconds.
- `scope` as a comma-list (see Pitfall 11) or `aud` set to the key file's `token_uri` (older keys name `https://accounts.google.com/o/oauth2/token`). The page says `aud` "is always `https://oauth2.googleapis.com/token`" for an access token request.
- `sub` missing (Pitfall 11).
- The signature is RSASSA-PKCS1-v1_5 with SHA-256 (`Signature.getInstance("SHA256withRSA")`), raw bytes base64url without padding. Entra in this repository uses PS256 (PSS); copying that code gives `Invalid JWT Signature`. Header `kid` (the key file's `private_key_id`) is not required by the page but Google's own libraries send it, and it speeds up key selection (MEDIUM).
- The token response is cached by the existing pattern (5-minute margin, single-flight). A Google `expires_in` of about 3599 seconds is fine; a client that caches for the JWT's own lifetime rather than `expires_in` reuses expired tokens.
- A local clock that is wrong gives `invalid_grant` that looks like a credentials problem.

**Why it happens:**
The Entra assertion code is the nearest template and differs in algorithm, claims and lifetime.

**How to avoid:**
- Use `iat = now - 30 s` (tolerates a clock ahead by a few seconds) and `exp = iat + 3300` (55 minutes, inside the limit, no need to be exact). Write both as `long` epoch seconds with Jackson `ObjectNode.put(String, long)`.
- `aud` is a constant in the code; the key file's `token_uri` is ignored (a key file is configuration, not a place to take a URL from; a test-only override of the endpoint follows the existing `authority(URI)` copy-method pattern, with the same https-or-loopback check).
- Verify in a test with the certificate/public key round trip as for PS256, and once by hand with OpenSSL (`openssl dgst -sha256 -verify`), the cross-check habit of this repository.
- Cache by `expires_in` of the response with the 5-minute margin; add a test with a fake clock.
- The pre-flight or the failure hint for `Invalid JWT` says "check the system clock".

**Warning signs:**
`Invalid JWT Signature` on the first live request (wrong algorithm or wrong key), `Token must be a short-lived token` (lifetime or skew).

**Phase to address:** P-AUTH.

---

### Pitfall 14: PEM parsing of `private_key`: literal `\n`, wrong header, wrong key type

**What goes wrong:**
The key file is JSON whose `private_key` is a PKCS#8 PEM in one string with `\n` escapes. Read through Jackson from the file, the escapes become real line feeds and the usual `replace("-----BEGIN PRIVATE KEY-----", "").replaceAll("\\s", "")` works. Failures come from the other paths:
- The consumer supplies the key through an environment variable or a CI secret (the owner decided secrets come from environment variables in the sample) and the text arrives with literal backslash-n (two characters) because the JSON was pasted as one line, or because a tool escaped it. `\s` does not match a backslash, `Base64.getDecoder()` throws `IllegalArgumentException: Illegal base64 character 5c`, and the message does not say what is wrong.
- Windows line endings, a trailing newline, or surrounding quotes.
- The header says `BEGIN RSA PRIVATE KEY` (PKCS#1, from `openssl genrsa` older output), or `BEGIN ENCRYPTED PRIVATE KEY`; `KeyFactory` with `PKCS8EncodedKeySpec` throws `InvalidKeySpecException`. Google's own key files are PKCS#8, but consumers convert and mix files.
- The file is not a service-account key at all: a `gcloud` user credentials file (`"type": "authorized_user"`), an external-account file, or a P12 (legacy Google format) is passed in, and the error appears only at the first token request.
- An exception message that quotes the offending input leaks key material into logs.

**Why it happens:**
The happy path (file on disk, read once) works in the first test; the environment-variable and CI paths are exactly where this project's users run.

**How to avoid:**
- One parsing method that: requires `type` equal to `service_account` and non-blank `client_email`, `private_key` (and optionally `private_key_id`); removes the header and footer lines, then removes every real white-space character and every literal two-character `\n`/`\r` sequence, then Base64-decodes. Accept only the `BEGIN PRIVATE KEY` (PKCS#8) form; for `BEGIN RSA PRIVATE KEY` say "PKCS#1 not supported, convert with `openssl pkcs8 -topk8 -nocrypt`"; for an encrypted key say it is not supported.
- Fail at provider construction (when the account is built), with an `IllegalArgumentException` that names the field and the problem and never the content, as `EntraClientCredentials` does for the PKCS12 file ("names the file and never the password"). A config mistake is not a mail error.
- Tests with generated keys written to `@TempDir` in four forms: real newlines, literal `\n`, CRLF, no line breaks at all; plus PKCS#1 and `authorized_user` negative cases.

**Warning signs:**
`Illegal base64 character` in a stack trace; token requests failing only in the CI environment.

**Phase to address:** P-AUTH.

---

### Pitfall 15: Token handling with the wrong contract: concurrency, the 401 retry and the unused scope argument

**What goes wrong:**
`TokenProvider.accessToken(scope)` carries a scope the Google providers may not need: the refresh-token provider cannot choose a scope (a refresh returns a token for the scopes the original consent granted; the refresh request carries none), and the service-account provider's scope is fixed by what the admin authorized. If the provider keys its cache by the scope argument and the transport passes a different constant than the one the provider was configured with, the cache is bypassed or the JWT asks for a scope that is not authorized. Other traps: two threads both refresh (a token request per mail in a concurrent consumer, hitting Google's token rate); `freshAccessToken` returns the cached rejected token because the equality check was left out; a refresh response whose `expires_in` is a string or missing is cached forever or never; a consumer-supplied refresh token whose scope was only `gmail.readonly` gets a working access token that Gmail rejects with 403 `insufficientPermissions` at send time, which looks like a Gmail problem.

**Why it happens:**
The interface was shaped by Entra, where the scope is the resource and the same string is used everywhere.

**How to avoid:**
- Copy the Entra pattern (single-flight, margin, `freshAccessToken` drops the cached token only when it equals the rejected one, `Token.toString` that shows no value) into the `google` package; do not import `entra`.
- The provider ignores the scope argument for the refresh-token case and for the service account uses its own configured scope; document that in the Javadoc ("the scope argument is ignored"), and keep the Gmail transport passing one constant.
- The transport sends once, retries only a 401 once with `freshAccessToken`, and never retries anything else (same as Graph).
- Test: 50 threads, one token request (already done for Entra); a rejected token is not returned again; a 200 token response without `expires_in` is `AuthRequiredException`, not a cache entry.
- The guide for the refresh-token mode states the scope the consumer must request when obtaining the token: `https://www.googleapis.com/auth/gmail.send`.

**Warning signs:**
A WireMock count of token requests that grows with the number of mails; a 403 `insufficientPermissions` on a mode that otherwise authenticates.

**Phase to address:** P-AUTH, P-SEND (401 retry).

---

### Pitfall 16: Secrets in a public repository: key file, refresh token, raw MIME, and the `.gitignore` as it is

**What goes wrong:**
- `.gitignore` ignores `*.p12`, `*.pem`, `*.key`, `.env`, `account.properties` and a few named `dev-account-*.properties` files, but not `*.json`. A downloaded service-account key (`project-name-1a2b3c.json`) dropped into the repository directory is not ignored. A new dev account file for Gmail (for example `dev-account-gmail.properties`) is not listed either, because the existing entries are explicit names. This repository is public and history is permanent; the project already caught one key id before a push.
- A test fixture that looks like a Google key file (`"type": "service_account"`, `"private_key": "-----BEGIN PRIVATE KEY-----..."`) is flagged by GitHub secret scanning and push protection; Google-partner patterns can lead to the key being reported and disabled. The throwaway PKCS12 is committed under an explicit exception, but a JSON fixture should not be: tests generate the RSA key at run time with `KeyPairGenerator` and write the JSON into `@TempDir`.
- `MailMessage.toString()` prints addresses, bodies and attachment paths ("do not log a message as a whole" is in its Javadoc); the Gmail transport builds the raw MIME, which holds every body and every attachment in base64. Logging the request, the MIME, the JSON body, an `HttpRequest`, or an exception that carries them, leaks the content. A failed `HttpClient.send` exception does not include the body, but a WireMock request-journal dump in a test failure does; do not print it in assertion messages.
- The refresh token is a long-lived credential (until revoked) and more dangerous than an access token; the service-account key is an organization-wide credential under domain-wide delegation ("the app has access to the data belonging to all of your users", admin page). Neither may appear in `toString`, a failure message, the journal or the dry-run output.
- The sample's account file keys must follow the existing convention: the file names an environment variable (`secretEnv`, `...Env`), and the pre-flight adds the "names an environment variable, it does not hold the secret itself" hint when the value does not look like a name. A key file path in the account file is acceptable (a path is not the secret) but inline JSON or an inline refresh token is not.

**Why it happens:**
Habits from private projects; examples that look real are the easiest to write.

**How to avoid:**
- Add to `.gitignore` in the first Gmail phase, before any dev file exists: the dev Gmail account file name(s), `*service-account*.json`, `*-key.json`, `client_secret*.json` (the OAuth client download), and `.env` stays. Do not add a blanket `*.json` (the repository tracks `.planning/config.json`); add an `ImportRulesTest`-style or hygiene test only if the owner wants one (Rule 0).
- No fixture contains a PEM block; tests generate keys. Examples in docs use `example.org`, `sender@example.org`, `service-account@example-project.iam.gserviceaccount.com`, zero GUIDs, a client ID of all zeros.
- `toString()` of both providers shows no secret (as `Token.toString` in Entra shows the scope and expiry only). Add a test that the providers' and the transport's `toString` and every failure message contain neither a token, the refresh token, a key fragment, nor a body fragment.
- Do not read free text from Google answers into messages (Pitfall 9).
- Hygiene scan before the push: grep the tree for `BEGIN PRIVATE KEY`, `refresh_token`, `ya29.` (the prefix of Google access tokens), and `.iam.gserviceaccount.com` addresses that are not `example`.

**Warning signs:**
`git status` shows a `.json` key file as untracked and not ignored; push protection rejects the push; a failure message contains `ya29.` or a MIME boundary.

**Phase to address:** P-AUTH and P-SEND (`toString` and messages), P-CLI (`.gitignore`, account file, `.env.sample`), P-DOCS (examples).

---

### Pitfall 17: Hand-written MIME verified only by its own author's assertions

**What goes wrong:**
All unit tests of a hand-written MIME builder are written by the person who wrote the builder, from the same understanding of the RFCs. A wrong belief (a missing CRLF before a boundary, the wrong order of alternative parts, a wrong encoded-word) is written into both the code and the assertion and passes. The JDK has no MIME parser (Jakarta Mail is not in it), so there is no free oracle in Java. The live Gmail test is the last oracle, but Gmail is tolerant and hides defects other recipients' systems expose.

**Why it happens:**
No dependency is allowed in the library, and tests are normally string comparisons.

**How to avoid:**
- Use an independent parser as a test oracle without adding a dependency: write the built MIME for a set of fixed cases into files and parse them with Python's standard `email` package with `policy=email.policy.strict` and a check of `msg.defects` and `max_line_length=998` (the Python standard library, already on the CI runners and on the dev box), a short script in the repository that the Java tests do not depend on (so `mvn verify` still passes offline and without Python). It asserts: the part tree, the decoded subject and display names, the decoded file names, the attachment bytes equal to the input, `Content-ID` brackets, no defects. Run it once per phase and in the phase verification; the repository's habit of cross-checking with OpenSSL and curl is the precedent.
- Alternative: ask the owner to approve a test-scope parser dependency (Angus Mail) for the library's tests only. Rule 0 says ask before adding any dependency and it never reaches the jar; this is simpler but is a decision for the owner. Recommend the Python script first (no decision needed), and offer the dependency as an option.
- Make the boundary, `Date` and any other nondeterministic value injectable (a `Supplier<String>` and a `Clock`), so golden `.eml` fixtures with `example.org` addresses can be committed and compared byte for byte.

**Warning signs:**
All MIME tests are `assertThat(mime).contains("...")`; no test parses the output back.

**Phase to address:** P-MIME (oracle script and golden fixtures), P-LIVE (final check).

---

## Moderate Pitfalls

### Pitfall 18: `Date`, `Message-ID`, `MIME-Version`, locale

**What goes wrong:**
`Date` and `From` are the two mandatory origination fields of RFC 5322; `MIME-Version: 1.0` is required for any MIME message. Google's pages read today do not say whether Gmail adds a missing `Date` or `Message-ID`, or rewrites a supplied one (community reports say Gmail adds a missing `Message-ID` and may replace a malformed one, keeping the original in `X-Google-Original-Message-ID`; MEDIUM-LOW, no authoritative page found). A `Date` built with `DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z")` and the default locale writes "Do., 04 Dez." on a German machine, which is invalid.

**How to avoid:**
Write `MIME-Version: 1.0` and `Date` yourself with `DateTimeFormatter.RFC_1123_DATE_TIME` (fixed English names, locale independent) from an injectable `Clock`; do not write `Message-ID` (Gmail assigns one; a self-made one adds nothing the library uses, and a bad one may be replaced). Record in the live test (L5) which `Message-ID` and `Date` the received message carries. Test the `Date` header under `Locale.setDefault(Locale.GERMANY)`.

**Phase to address:** P-MIME, P-LIVE (L5).

### Pitfall 19: Attachment file names, `name=` and Content-Type parameters

**What goes wrong:**
A non-ASCII file name written as a raw UTF-8 `filename="Rechnung ü.pdf"` shows garbage in some clients; written as an RFC 2047 encoded-word (`filename="=?UTF-8?B?...?="`), it is not conformant (RFC 2047 does not apply to parameters) yet is decoded by most clients and is what several libraries emit; RFC 2231 `filename*=UTF-8''...` is the correct form and is read by Gmail and current Outlook, but long values need continuations (`filename*0*=`, `filename*1*=`) and the percent-encoded form of a 255-character non-ASCII name exceeds 998 characters. Some clients read only the `name` parameter of `Content-Type`, so a name must appear in both places.

**How to avoid:**
Write the same encoded value once in `Content-Disposition: ...; filename*=` and in `Content-Type: ...; name*=` from one helper; use plain quoted ASCII for a conservative ASCII name; in `validate` reject a name whose encoded form exceeds about 900 characters (no continuation code; Rule 0). Live check (L6): attach `Ärger & Übung (1).pdf` and an emoji name and view them in Gmail web and one desktop client.

**Phase to address:** P-MIME, P-LIVE.

### Pitfall 20: Blocked attachment types and other content Gmail refuses

**What goes wrong:**
Gmail does not allow attaching a list of types (including `.exe`, `.bat`, `.js`, `.jar`, `.msi`, `.scr`, `.vbs`, `.iso`, `.dll`), also inside archives such as `.zip` and password-protected archives with content, and "often updates" the list (Gmail help page, HIGH, read today). The sample's campaign has shared attachments, so one blocked file fails every row. The error for the API path is not documented; community evidence for a related import call says `400 Invalid attachment` (LOW). The page also says "Sometimes messages are blocked when you don't include any attachments" when content or links look harmful.

**How to avoid:**
`validate` rejects an attachment whose extension is on the published list (a static `Set<String>` with the read date, as SES has its 90-entry type list and `docs/architecture.md` records the count and date); say in the doc that the list changes and that a mail Gmail refuses for another reason is a permanent error. Do not try to look inside archives. The live test (L7) sends a harmless file named `test.js` and records the answer.

**Phase to address:** P-SEND (`validate`), P-DOCS.

### Pitfall 21: Recipient counts and duplicate counting

**What goes wrong:**
The API limit is 500 recipients per message (Workspace page and quota page; every To, Cc and Bcc address counts, as for SES at 50). A longer list is accepted by the library and rejected later.

**How to avoid:**
Check `to + cc + bcc <= 500` in `validate` and say in the Javadoc that the count includes Bcc. The daily recipient limits are per account type (Pitfall 10) and not checked by the library.

**Phase to address:** P-SEND.

### Pitfall 22: Registration and architecture rules that fail the build late

**What goes wrong:**
The new transport is not added to the explicit built-in list in `BuiltInTransports` (so `transport=gmail` is "unknown id" with the list of available ids) or is added twice (duplicate id fails the registry); `ImportRulesTest` has a fixed list of packages (`graph`, `entra`, `ses`) and does not know `gmail` and `google`, so a `gmail` import of `google` types, or the reverse, is not caught; the `google` package must not import `gmail` and vice versa (the transport takes an opaque `TokenProvider`); lines shared with other packages (`Retry-After` parsing, the https-or-loopback `baseUrl` check, `clean()`, the PKCS12/PEM and Base64 helpers) are written again on purpose, which makes a third and fourth copy of `clean()` that must be kept equal by tests, not by hope. The options map is opaque to the core: unknown keys, a `baseUrl` that is not https-or-loopback, and a missing `TokenProvider` must be `IllegalArgumentException`s when the account is built (the existing contract), not failures at the first send.

**How to avoid:**
Extend `ImportRulesTest` in the same commit that creates the packages (add `gmail` to the built-in packages and `gmail`, `google` to the separate set). Register the transport and add the registry test for the id. Copy `clean()` and `retryAfter()` with their tests, and add a test that pins the copies to the same behaviour on the same inputs, as the project did for the `cid:` pattern. Reuse the SES option-validation style for `baseUrl`, and make the Google token endpoint and the Gmail base URL overridable only through a test-visible copy method or option.

**Phase to address:** P-SEND, P-AUTH.

### Pitfall 23: Request details with the JDK client

**What goes wrong:**
A request body of tens of megabytes sent with `BodyPublishers.ofString` re-encodes and copies it; the fixed 30-second request timeout (the project constant) cuts a slow upload and the retry may deliver twice (the SES notes compute the needed bandwidth: about 11 Mbit/s for 40 MB in 30 s); the content type must be `application/json; charset=UTF-8` or `application/json` and the `Authorization` header must be `Bearer` plus the token checked to be header safe (the Entra client has `isHeaderSafe`; Graph's `requireToken` duplicates it). A response is parsed with a strict model and a new field makes the send "fail" after Gmail accepted the mail.

**How to avoid:**
Build the JSON body to a `byte[]` once and use `ofByteArray`. Keep the 30 s timeout and note the slow-line effect in the architecture notes as for SES. Check the token for header safety before use. Read nothing from a 2xx response except what is needed (nothing).

**Phase to address:** P-SEND.

### Pitfall 24: Treating the token endpoint answers like Entra's

**What goes wrong:**
Google answers token errors as a 400 or 401 JSON with `error` and `error_description`; the Entra client puts a cleaned `error_description` in the exception message. The service-account page quotes descriptions such as "Invalid email or User ID" that do not echo the address, but no page promises that no description ever names a user, a project or a client, so the rule "no server free text in messages" holds here too.

**How to avoid:**
Use the fixed-hint mapping of Pitfalls 11 and 12; never quote `error_description`. This also keeps the token errors under the same rule as the send errors.

**Phase to address:** P-AUTH.

---

## Minor Pitfalls

### Pitfall 25: Smaller MIME and request details
- Text parts need `Content-Type: text/plain; charset=UTF-8` and `text/html; charset=UTF-8` and `Content-Transfer-Encoding: base64`; a missing charset makes clients guess.
- Do not set `Bcc` when empty, `Reply-To` when null, or `Cc` when empty.
- The subject may be a very long line; apply the Pitfall 2 rule.
- A recipient display name is optional; a bare address needs no brackets.
- `Content-Length` is not written in the MIME.
- Gmail accepts a message with a missing `Content-Type` and renders garbled text (community), so a test must assert the headers, not rely on Gmail's tolerance.
- Boundary text must be quoted in the header and contain no characters that need quoting inside the parameter value other than the hyphen; keep it under 70 characters.

**Phase to address:** P-MIME.

### Pitfall 26: Sample CLI integration details
- `transport=gmail` must be an exact, case-sensitive value (as for `ses`); the account file for Gmail has its own keys (key file path, delegated user, or client ID, secret env, refresh token env); mixing the two modes in one file is a pre-flight problem listing both options (the Graph file has the same rule for certificate and secret).
- The sample's dry run does not call the transport's limits for SES; decide for Gmail whether the dry run builds the MIME (it should not write bodies to disk beyond what exists today).
- Retry waits for a Gmail 403/429 (Pitfall 10), and the pre-flight warning about more than 500 rows.
- Example account files and `.env.sample` entries use placeholders only; a new dev account file name must be in `.gitignore` before it exists.

**Phase to address:** P-CLI.

### Pitfall 27: Docs that state what was not seen
- The spec's error table and the architecture notes carry a live-status column (done for Graph and SES). Gmail rows nobody has seen must say "WireMock only".
- State the Google page, the read date and the version of each fact, as `docs/architecture.md` does under "Differences from the AWS documentation".
- Do not state the 35 MB figure without naming the upload endpoint (Pitfall 6), or the Bcc behavior without the live result (Pitfall 7).

**Phase to address:** P-DOCS.

---

## Technical Debt Patterns

| Shortcut | Immediate Benefit | Long-term Cost | When Acceptable |
|----------|-------------------|----------------|-----------------|
| Write text and HTML parts as 8bit | Readable MIME in a debugger | Bare LF and over-long template lines are illegal; Gmail's tolerance hides it | Never; use base64 for every body |
| Copy `fromEmailAddress` from SES unchanged | Saves an hour | Words joined by a space, no folding, lines over 76 | Never; copy and change the join to CRLF SP |
| One shared `MimeBuilder` in the core for SES, Graph and Gmail | One implementation | Breaks the rule that the core imports only the JDK and the transport packages stay apart | Never; a copy per transport, as for `clean()` |
| Quote `error_description` from Google in the message | Easier debugging | Addresses and project numbers leak into logs, the journal and the stop line | Never; fixed hints per `error` value |
| Treat every 403 as auth-required (as Graph) | One `if` | A rate limit stops a campaign | Never; key on reason |
| Treat every 403 as transient | Never stops | Missing scope or disabled API retried forever | Never |
| Size limit set to "35 MB" | Matches the number in the docs | Wrong for the JSON endpoint, 413 on the first big mail | Only with the probe result recorded |
| Verify MIME by string `contains` assertions | Fast tests | Self-confirming errors | Only together with an independent parse |
| Commit a JSON key-file fixture "with a fake key" | Simple tests | Secret scanning blocks the push, tools may report it | Never; generate in `@TempDir` |
| Set `Message-ID` yourself | Looks complete | Gmail may replace it; nothing uses it | Not in this milestone |
| Support PKCS#1 and encrypted keys "to be nice" | Fewer user errors | More code and tests (Rule 0) | Only the clear error message |

## Integration Gotchas

| Integration | Common Mistake | Correct Approach |
|-------------|----------------|------------------|
| Gmail `messages.send` | `userId` = the from address; standard base64 in `raw`; `byte[]` through Jackson | `me`; `Base64.getUrlEncoder()` on the MIME bytes into a `String` field |
| Gmail errors | Read `error.message`; 403 as one category | Allow-listed `reason` and `status` only; reason-based 403 table |
| Gmail upload vs JSON | Assume 35 MB for the JSON path | 35 MiB (36,700,160) is the upload endpoint; probe the JSON path live |
| Gmail quotas | Think of 429 only | 403 `userRateLimitExceeded` and `rateLimitExceeded`, 429 for sending limits; 60 sends per minute per mailbox |
| Gmail daily limits | Trust a 200 | Journal records acceptance; warn on 500 rows (personal) or 2,000 (Workspace); look at bounces |
| Token endpoint (service account) | `aud` from the key file, `exp` = `iat` + 3600, PS256 as for Entra | Constant `aud`, `iat` minus 30 s, `exp` = `iat` + 3300, RS256 (`SHA256withRSA`) |
| Token endpoint (refresh) | Retry `invalid_grant`; ignore the Testing 7 days | `AuthRequiredException` with a fixed hint naming the causes |
| Admin console delegation | Authorize the service account email; comma list into the JWT | Numeric `client_id`; space-delimited in the JWT; exact scope; wait up to 24 h |
| Key file | Assume the file; take `token_uri`; accept any `type` | Check `type`, parse PKCS#8 with literal `\n` tolerated, ignore `token_uri` |
| Sample | Journal a 200 as delivered; Graph pre-flight copied | Pre-flight with Gmail rules and warnings; document what the journal means |

## Performance Traps

| Trap | Symptoms | Prevention | When It Breaks |
|------|----------|------------|----------------|
| Four copies of the mail in memory (file bytes, MIME, base64url, JSON) | Heap spikes, `OutOfMemoryError` in a concurrent consumer | Cap sizes in `validate`; build the JSON as one `byte[]`; document | A few concurrent 10 MiB sends on a small heap |
| 30 s request timeout on a slow upload | Transient failures that may already have delivered | Keep, document the bandwidth needed | Above about 2 MB per second needed (e.g. 20 MiB at 5 Mbit/s) |
| Token request per mail | Token endpoint 429 or slow sends | Cache with margin, single-flight | Any concurrent consumer without the cache |
| Per-user send quota | 403 `userRateLimitExceeded` | Sample default 20 a minute is under 60; consumers pace themselves | More than 60 sends a minute for one mailbox |
| Daily send cap | Bounces after "success" | Pre-flight warning, doc | 500 mails a day (personal), 2,000 (Workspace) |

## Security Mistakes

| Mistake | Risk | Prevention |
|---------|------|------------|
| Service-account key in the repo or an unignored `*.json` | Organization-wide mailbox access under delegation | `.gitignore` patterns before any dev file; generated test keys; hygiene grep |
| Delegation with wider scopes than needed | A leaked key reads all mail | Use only `gmail.send`; never `mail.google.com`; docs say so |
| Refresh token or secret in `toString`, message, journal, dry run | Long-lived credential leak | Redacted `toString`; tests that scan messages |
| Raw MIME or JSON body logged | Mail content, addresses, attachments leak | No logging of bodies; no request dumps in test messages |
| Header injection through name, subject, file name, content type | Forged headers, wrong recipients | One header writer, validate token characters, B-encode or percent-encode everything else |
| Taking `token_uri` from the key file | Assertion sent to an arbitrary host | Constant endpoint |
| Echoing Google free text | Address and project number in logs and journal | Allow-listed fields and fixed hints |
| Bcc list visible in delivered mail | Irreversible privacy leak | Live check of the delivered copy (L1) before release |
| Sending from a key without a delegated user restriction | Any mailbox in the domain can be impersonated by whoever holds the key | Doc: one purpose-made service account; review the authorized scopes; the admin page recommends a regular review |

## UX Pitfalls

| Pitfall | User Impact | Better Approach |
|---------|-------------|-----------------|
| Failure says only `invalid_grant` | Owner cannot tell clock, user, key or expiry | Fixed hint per cause list in the message |
| Setup guide lists Admin steps without the numeric ID source | Wrong identifier, hours lost | Name `client_id` in the key file and the Cloud console field |
| Guide hides the waiting time | Owner changes correct settings | State "minutes, up to 24 hours" and what to check meanwhile |
| Testing-status token | Campaign fails after a week | Guide step "publish the consent screen" with the 7-day reason |
| Sample prints success for rows that bounce later | Lost recipients | Documented meaning of "sent", the 500/2,000 warning |
| From mismatch gives no error | Mails go out under the wrong address | Pre-flight check of `from` against the delegated user; live-checked statement |

## "Looks Done But Isn't" Checklist

- [ ] **MIME builder:** Often missing CRLF after the last base64 line before a boundary - verify by parsing the output with Python `email` (strict) and comparing attachment bytes for sizes 0, 1, 2, 3, 56, 57, 58.
- [ ] **MIME builder:** Often missing the `multipart/related` level for inline images - verify with the 16-case tree test and in Gmail and one desktop client.
- [ ] **Encoded headers:** Often missing folding and the 998-character cap - verify no line over 998 and no encoded-word line over 76 with 500 recipients and a 200-character umlaut name.
- [ ] **`raw` encoding:** Often standard base64 or Jackson `byte[]` - verify the test decodes with `getUrlDecoder` and the payload has no `+`, `/` or line break.
- [ ] **`validate`:** Often counts one encoding - verify the limit math with MIME line breaks and JSON wrapper, and that every constant names its source.
- [ ] **Bcc:** Often only a unit test - verify "Show original" in the Bcc and To mailboxes during the live test.
- [ ] **From:** Often untested - verify alias and foreign `From` live and record the result.
- [ ] **Error table:** Often copied from Graph - verify 403 quota, 403 scope and 400 failed-precondition rows exist, and that no message contains server free text.
- [ ] **Token providers:** Often only the happy path - verify `invalid_grant`, `unauthorized_client`, 5xx, 429, no `expires_in`, clock, `toString`.
- [ ] **PEM parsing:** Often only real newlines - verify literal `\n`, CRLF, PKCS#1, `authorized_user`.
- [ ] **Secrets:** Often `.gitignore` forgotten - verify the new dev account file name and `*service-account*.json` are ignored before the first file exists.
- [ ] **Registration:** Often forgotten - verify `BuiltInTransports`, the registry test, `ImportRulesTest` with the new packages, README and spec mention.
- [ ] **Sample:** Often counts a 200 as delivered - verify the guide and the help text say what "sent" means and the pre-flight warns above 500 rows.
- [ ] **Docs:** Often missing the delay, the 7-day rule and the numeric ID - verify the guide was followed from an empty Google Cloud project by the owner, as the SES guide was.

## Recovery Strategies

| Pitfall | Recovery Cost | Recovery Steps |
|---------|---------------|----------------|
| Wrong `raw` encoding | LOW | One-line change; the live test or a WireMock decode test catches it |
| Size constants wrong for the JSON path | MEDIUM | Switch to `uploadType=media` with `message/rfc822` inside the transport; keep `validate` as the single place for numbers |
| Bcc visible in delivered mail | HIGH | Do not release; send one mail per Bcc recipient in the transport; owner decision |
| `From` rewriting surprises consumers | LOW | Document and add the pre-flight check; no code path in the library can know |
| Error table wrong | LOW | One table in one method; correct from the live results as for Graph and SES |
| Key or token committed | HIGH | Revoke at Google first (delete the key, revoke the token), then rewrite history; the repository is public, so assume exposure |
| Base64 text parts hurt deliverability | MEDIUM | Add a quoted-printable path for text parts in a later milestone |
| Delegation setup wrong | LOW | Delete and re-add the client ID with the exact scope; wait; retry |
| Refresh token expired (Testing) | LOW | Publish the consent screen, obtain a new token with the own client |

## Pitfall-to-Phase Mapping

| Pitfall | Prevention Phase | Verification |
|---------|------------------|--------------|
| 1 Header injection and quoting | P-MIME, P-SEND | Hostile-value tests; independent parser reads the same values |
| 2 RFC 2047 and folding | P-MIME | No line over 998; encoded-word lines at most 76; emoji and umlaut tests |
| 3 CRLF, base64 lines, long lines | P-MIME | No bare LF; attachment bytes round trip for edge sizes |
| 4 MIME tree and Content-ID | P-MIME, P-LIVE | 16-case tree test; inline renders live |
| 5 base64url `raw` | P-SEND | Decode test with `getUrlDecoder`; bytes with `+` and `/` |
| 6 Size limits | P-SEND, P-LIVE | Constants cite source and live result; probe ladder output pasted into the spec |
| 7 Bcc | P-LIVE | "Show original" evidence recorded |
| 8 From rewriting | P-LIVE, P-CLI, P-DOCS | Alias and foreign-From results in the spec; sample pre-flight |
| 9 Error mapping | P-SEND, P-LIVE | Table test with the 403 reasons; no free text in messages; live column |
| 10 200 is not delivered; daily limits | P-CLI, P-DOCS | Pre-flight warning test; guide text |
| 11 Delegation setup | P-AUTH, P-DOCS, P-CLI | Fixed hints tested; owner follows the guide cold |
| 12 `invalid_grant` and 7 days | P-AUTH, P-DOCS | Hint test; guide step |
| 13 JWT claims and signature | P-AUTH | Public-key round trip and one OpenSSL check |
| 14 PEM parsing | P-AUTH | Four key forms plus negatives |
| 15 Token contract | P-AUTH, P-SEND | Concurrency and rejected-token tests |
| 16 Secrets | P-AUTH, P-SEND, P-CLI, P-DOCS | `.gitignore` check, `toString` tests, hygiene grep before push |
| 17 Self-confirming MIME tests | P-MIME | Oracle script and golden files in phase verification |
| 18 Date, Message-ID | P-MIME, P-LIVE | Locale test; live header record |
| 19 File names | P-MIME, P-LIVE | Live attach of umlaut and emoji names |
| 20 Blocked types | P-SEND, P-DOCS | `validate` test; live probe |
| 21 Recipient count | P-SEND | 500 and 501 tests |
| 22 Registration and import rules | P-SEND, P-AUTH | `ImportRulesTest` extended; registry test |
| 23 Request details | P-SEND | Body as one `byte[]`; header-safe token |
| 24 Token errors like Entra | P-AUTH | No `error_description` in messages |

## Live-test checklist for the hard stop (what only the owner's run can settle)

These are the open Gmail facts. Each should print one line the owner can paste, as `LiveGraphTest` and `LiveSesTest` do. Until a line is recorded, the spec row says "WireMock only" or "not verified".
- **L1** Bcc: is a `Bcc:` header in the delivered copy (Bcc mailbox and To mailbox)?
- **L2** `From`: verified alias, foreign address; what the recipient sees; any bounce.
- **L3** `raw` padding: padded and unpadded base64url both accepted?
- **L4** Size ladder on the JSON path (for example 1, 4, 6, 10, 20, 24 MiB of attachment) and the answer for a message over 25 MB; also personal versus Workspace.
- **L5** Which `Message-ID` and `Date` the received message has when the library sends none and a `Date`.
- **L6** Non-ASCII and emoji attachment names in Gmail web and one desktop client.
- **L7** A blocked type (`.js`) answer.
- **L8** The answers of: wrong delegated user (`sub`), unauthorized scope, API disabled, scope-less refresh token, expired refresh token, if the owner can provoke them cheaply (each is one WireMock-only row otherwise).
- **L9** Whether a 403/429 rate-limit answer carries a `Retry-After` header and what its `reason` is (only if the owner can provoke one; otherwise leave the row WireMock-only).

## Sources

Google (all read 2026-12-04):
- Gmail API discovery document, revision 20261201: `https://gmail.googleapis.com/$discovery/rest?version=v1` (HIGH): `messages.send` media upload `maxSize` 36700160, accepted `message/*`, upload paths, scopes list including `gmail.send.self`, `raw` description, method description naming To, Cc and Bcc headers.
- Create and send email messages: `https://developers.google.com/workspace/gmail/api/guides/sending` (HIGH): `raw` is base64url.
- Upload attachments: `https://developers.google.com/workspace/gmail/api/guides/uploads` (HIGH): simple, multipart, resumable; simple suggested for 5 MB or less; `message/rfc822`.
- Usage limits: `https://developers.google.com/workspace/gmail/api/reference/quota` (HIGH): 1,200,000 and 6,000 units per minute, `messages.send` 100, "403: User rate limit exceeded", 500 recipients per message.
- Resolve errors: `https://developers.google.com/workspace/gmail/api/guides/handle-errors` (HIGH): 403 `rateLimitExceeded`, `userRateLimitExceeded`, `dailyLimitExceeded`, `domainPolicy`; 429 with "retry time"; delay before 429; "You can't assume that a 200 response means the email was successfully sent"; backoff guidance.
- Gmail scopes: `https://developers.google.com/workspace/gmail/api/auth/scopes` (HIGH): `gmail.send` is sensitive; `gmail.send.self` is not on the page.
- Service account OAuth: `https://developers.google.com/identity/protocols/oauth2/service-account` (HIGH): claims, one-hour `exp`, RS256 only, token endpoint, error table, Admin console steps, propagation.
- OAuth 2.0 overview, refresh-token expiry: `https://developers.google.com/identity/protocols/oauth2` (HIGH): revoked, six months unused, password change with Gmail scopes, 100-token limit, session control, Testing 7 days.
- Web-server flow, refresh request: `https://developers.google.com/identity/protocols/oauth2/web-server` (HIGH): `grant_type=refresh_token` parameters.
- OAuth app audience: `https://support.google.com/cloud/answer/15549945` (HIGH): Testing status, 100 test users, seven-day expiry, unverified-app cap, Internal.
- Domain-wide delegation (Admin): `https://support.google.com/a/answer/162106` (redirects to `https://knowledge.workspace.google.com/admin/apps/control-api-access-with-domain-wide-delegation`) (HIGH): client ID, each scope added, up to 24 hours, cannot edit client ID, warning about all users' data.
- Workspace sending limits: `https://support.google.com/a/answer/166852` (redirects to `https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace`) (HIGH): 2,000 messages, 10,000 recipients, 3,000 external, 500 per message through the Gmail API, 24-hour block, "can change without notice".
- Gmail sending limits (personal): `https://support.google.com/mail/answer/22839` (HIGH): 500 recipients per mail or 500 mails per day, 1 to 24 hours.
- Attachment size: `https://support.google.com/mail/answer/6584` (HIGH): 25 MB for personal accounts, admin-set for Workspace.
- Blocked file types: `https://support.google.com/mail/answer/6590` (HIGH): extension list, archives, "often updates".
- Send-as: `https://support.google.com/mail/answer/22370` (HIGH): bounce for an invalid alias; third-party "Send as" ends January 2027; Workspace aliases unaffected. `https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.settings.sendAs` (HIGH): `sendAsEmail`, `verificationStatus`, no statement about unverified `From`.
- Cloud organization defaults: `https://docs.cloud.google.com/resource-manager/docs/secure-by-default-organizations` and `https://docs.cloud.google.com/resource-manager/docs/organization-policy/restricting-service-accounts` (HIGH): key creation blocked by default for organizations created on or after 3 May 2024; not retroactive.
- Service account key security: `https://docs.cloud.google.com/iam/docs/service-account-creds` (HIGH, general warnings only; the page does not document the JSON file fields, so the field list comes from community and library behaviour, MEDIUM).

Standards:
- RFC 2047 sections 2 and 5: `https://www.rfc-editor.org/rfc/rfc2047` (HIGH, read section 2 and 5 today: 75 characters per encoded-word, 76 per line, CRLF SPACE between words, no encoded-word in a quoted string). RFC 5322 section 2.1.1 (998 and 78 characters per line), RFC 2045 (76-character base64 lines, CRLF), RFC 2231 (parameter encoding), RFC 2392 (`cid:` URLs): `https://www.rfc-editor.org/rfc/` + number; MEDIUM (known from experience, not re-read today).

Community and third party (MEDIUM or LOW, marked in the text): vendor guide on the 5 MB JSON path `https://cli.nylas.com/guides/gmail-api-send-raw-mime` (LOW for sizes, it also lists the standard-base64 400 and the missing-blank-line failure); forum threads on `FAILED_PRECONDITION` for service accounts without a delegated user (`https://discuss.google.dev/t/failed-precondition-gmail-api-message-send/104153`, `https://github.com/googleapis/google-api-python-client/issues/984`); forum reports on `Delegation denied for <user>` and `ACCESS_TOKEN_SCOPE_INSUFFICIENT`; reports that Gmail replaces a malformed `Message-ID`; a vendor article on `400 Invalid Attachment` for blocked types on import (`https://support.cloudm.io/hc/en-us/articles/21080233866908-Gmail-400-Invalid-Attachment`).

Project: `docs/architecture.md` (SES lessons: free text never read, RFC 2047 helper, A3 rule, live-status columns, at-least-once), `.planning/PROJECT.md`, `MailAddress.java`, `Mail.java`, `SesTransport.java`, `EntraClientCredentials.java`, `SendCommand.java`, `ImportRulesTest.java`, `.gitignore`.

---
*Pitfalls research for: Gmail API transport with hand-written MIME and Google OAuth (milestone v0.4.0)*
*Researched: 2026-12-04*
