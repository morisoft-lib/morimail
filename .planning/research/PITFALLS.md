# Pitfalls Research

**Domain:** Adding a built-in Amazon SES v2 `SendEmail` transport with hand-written AWS SigV4 to an existing Java 17 mail library (JDK `HttpClient` + Jackson only), plus sample-CLI support, docs and a live test (milestone v0.3.0)
**Researched:** 2026-11-30
**Confidence:** HIGH on SigV4 mechanics, the SES v2 request shape and the documented error list (official AWS docs, the botocore service model, and two experiments run in this session). MEDIUM on what real SES responses look like for each error (the docs list names and statuses, but only the owner's live test shows real bodies, as with Graph in 0.1.0). LOW items are marked.

**Phase labels used below.** The roadmap does not exist yet, so the "Phase to address" lines use five proposed topics. The roadmapper may merge or split them:
- **P-SIGN** - SigV4 signer and its tests.
- **P-BODY** - SES request body and the transport's `validate` (limits, encoding).
- **P-ERR** - error mapping.
- **P-CLI** - sample CLI `transport=ses` and the WireMock campaign.
- **P-DOCS** - `docs/ses-setup.md`, spec and architecture updates, owner-run `LiveSesTest`.

**Evidence run in this session (not just read):**
1. A hand-written SigV4 signer in Python produced the same `Authorization` header as `curl 8.18 --aws-sigv4 "aws:amz:eu-central-1:ses"` for a POST to `localhost:PORT`, including `host:localhost:PORT` in the signed headers. This shows that curl is usable as an independent offline oracle.
2. The same signer reproduced the signature `5fa00fa3...fbf31` of the AWS `get-vanilla` test vector (awslabs/aws-c-auth `tests/aws-signing-test-suite/v4`). This is a published known-answer vector.
3. JDK 21 `HttpClient`: setting a `Host` header throws `IllegalArgumentException: restricted header name: "Host"`. The client itself sends `Host: localhost:18082` (with the port). Over cleartext it also adds `Connection: Upgrade, HTTP2-Settings`, `Upgrade: h2c` and `User-Agent`, which must not be signed.
4. The botocore `sesv2` service model (signingName `ses`, endpointPrefix `email`, protocol `rest-json`) lists exactly the eight SendEmail errors in the AWS docs.

---

## Critical Pitfalls

### Pitfall 1: Copying the Graph error table (status-class rules) onto SES

**What goes wrong:**
The Graph transport maps by status class: 403 and 404 become `SenderRejectedException`, 429/5xx become transient, and every other 4xx is permanent (`docs/architecture.md` row for §6.3). On SES this is wrong in four ways:
- SES throttling can arrive as **HTTP 400** with code `ThrottlingException` (AWS Common Errors lists `ThrottlingException` as 400). The send-rate and daily-quota failures are documented as `ThrottlingException` ("Maximum sending rate exceeded", "Daily message quota exceeded"). `TooManyRequestsException` is 429. A status-class rule turns a throttle into `PermanentMailException`, and the sample then fails the row.
- A 403 is **not** a sender problem. `SignatureDoesNotMatch`, `InvalidSignatureException`, `UnrecognizedClientException`, `InvalidClientTokenId`, `ExpiredTokenException`, `IncompleteSignature` and `OptInRequired` are all 403 and are credential problems (`AuthRequiredException`).
- SES **403 `AccessDeniedException`** is the case that looks like Graph's 403 (a grant is missing).
- SES **404** is `NotFoundException` or `UnknownOperationException` (a missing resource or a wrong endpoint path). It does not mean "the mailbox does not exist".

Four of the SES errors that matter (`MessageRejected`, `MailFromDomainNotVerifiedException`, `SendingPausedException`, `AccountSuspendedException`) share **HTTP 400** with `BadRequestException`, so the status alone cannot separate "stop the campaign" from "fix this mail".

**Why it happens:**
The Graph table was confirmed live and has "one rule instead of a list" as its design goal. SES puts the discriminating information in the error type (`x-amzn-ErrorType` header, or `__type`/`code` in the body), not in the status.

**How to avoid:**
Route by **error type first, then by status class as the fallback**. Proposed table (recommendation; the roadmap should record it as correctable in the same way as the Graph table, with a "live status" column):

| Signal | Exception | Confidence |
|---|---|---|
| `IOException`, timeout, interrupted | `TransientMailException` | HIGH (same as Graph) |
| 429 or `TooManyRequestsException` or `ThrottlingException` (any status) | `TransientMailException`, `retryAfter` only when a `Retry-After` header holds seconds | HIGH on names, MEDIUM on real bodies |
| 408, 500, 502, 503, 504, `InternalFailure`, `ServiceUnavailable`, `RequestTimeoutException` | `TransientMailException` | HIGH |
| `UnrecognizedClientException`, `InvalidClientTokenId`, `InvalidSignatureException`, `SignatureDoesNotMatch`, `IncompleteSignature`, `ExpiredToken`/`ExpiredTokenException`, `MissingAuthenticationToken`, `NotAuthorized`, `OptInRequired`, and any other 401/403 with an unknown code | `AuthRequiredException` | HIGH on names |
| `AccessDeniedException` (403) | `SenderRejectedException` (the IAM grant for the identity is missing, the closest analog of Graph's 403). Alternative: `AuthRequiredException`. Both stop the sample with exit 3, so this is low-stakes and reversible | MEDIUM, owner decision |
| `MailFromDomainNotVerifiedException`, `SendingPausedException`, `AccountSuspendedException` | `SenderRejectedException` | HIGH on names |
| `MessageRejected` | `PermanentMailException`; `SenderRejectedException` when the message contains the fixed phrase "not verified" (see Pitfall 3) | MEDIUM |
| `BadRequestException`, `LimitExceededException`, `ValidationError`, `MalformedHttpRequestException`, `RequestEntityTooLargeException` (413) | `PermanentMailException` | HIGH on names |
| `NotFoundException`, `UnknownOperationException` (404) | `PermanentMailException`. Do **not** copy Graph's 404 to `SenderRejectedException` | HIGH |
| Anything else: 5xx transient, other 4xx/3xx permanent, redirects never followed | class rule, as for Graph | HIGH |

Read the error type from the `x-amzn-ErrorType` header first, then body `__type`, then body `code`. Sanitize it per the Smithy restJson1 rule: cut at the first `:`, then keep what follows the first `#`. The header can read `ThrottlingException:http://internal.amazon.com/coral/com.amazon.coral.service/` and the body type can read `com.amazon.coral.service#UnrecognizedClientException`. Compare case-sensitively against a small set of names.

**Warning signs:**
A WireMock test passes only because the stub uses the status the author expected. A stub with `400` plus `ThrottlingException` and a stub with `403` plus `SignatureDoesNotMatch` do not exist in the test class.

**Phase to address:** P-ERR. Add the stubs listed in the checklist below before writing the mapper.

---

### Pitfall 2: Treating throttling as one thing (rate vs daily quota) and getting no `Retry-After`

**What goes wrong:**
The sample CLI retries a `TransientMailException` three times with `retryAfter.orElse(30 s)` (`SendCommand.DEFAULT_RETRY_WAIT`), capped at 5 minutes. SES documents no `Retry-After` header for `TooManyRequestsException` or `ThrottlingException` (searched AWS docs and the SDK references; nothing found, so treat as absent). The only wait advice is "wait up to 10 minutes and retry" (SES quota-errors page). The consequence:
- A *rate* throttle ("Maximum sending rate exceeded", sandbox limit 1 mail per second) clears in seconds. The default 30 s wait is fine.
- A *daily quota* throttle ("Daily message quota exceeded", sandbox limit 200 per 24 hours) does not clear for hours. Every remaining row burns 4 attempts and about 90 seconds before failing. SES also drops the message and never queues it.

**Why it happens:**
Both arrive under the same error type, and the transport has no way to say "transient, but not before tomorrow".

**How to avoid:**
- Read `Retry-After` exactly as Graph does (seconds only, otherwise none). Do not invent a header SES does not document. Do not parse an HTTP-date.
- Keep both throttles `TransientMailException` (the library never retries, so the category is honest). Recommendation for the daily quota: when the error message contains the fixed phrase "Daily message quota exceeded" (a non-secret AWS phrase, used only to classify and never echoed), return `PermanentMailException` so the sample does not spend four attempts per row. This is a MEDIUM-confidence match on text AWS documents for the **v1/shared** page; the v2 body text is unverified until the live test. If the owner prefers no text matching, accept the retry cost and document it in `docs/ses-setup.md`. Low-stakes and reversible either way.
- State in the docs that the sandbox allows 1 mail per second and 200 per 24 hours (the sample's default of 20 mails per minute stays under the rate).

**Warning signs:**
The mapper has a single branch for "throttling" with no test that exercises the daily-quota body. The sample output shows `transient, retry 1/3 in 30s` for every row after the quota is gone.

**Phase to address:** P-ERR (mapping and doc text) and P-DOCS (sandbox limits in `ses-setup.md`).

---

### Pitfall 3: Echoing SES error text (it contains addresses, ARNs, account IDs and the canonical request)

**What goes wrong:**
Several SES and AWS-front-door messages carry exactly what the library promises never to expose:
- Unverified identity: "Email address is not verified. The following identities failed the check in region *region*: *identity1*, *identity2*, ..." lists sender **and recipient** addresses (AWS sending-errors page). It is returned as `MessageRejected` / 400 (AWS Knowledge Center "ses-554-400-message-rejected-error").
- `AccessDeniedException` messages name the IAM principal ARN, the action and the resource ARN (including the account ID and the identity). The exact v2 text was not retrieved, so this is from general AWS behaviour: MEDIUM.
- Signature errors, historically, quote the canonical string and string-to-sign that the server computed. The IAM troubleshooting page says to "compare the canonical request and string ... with the value in the error message". The text includes the host, header names and dates. Never copy it into an exception.

The Graph transport already solved this: messages carry status, a cleaned code and the request-id only (G-03-2, confirmed live).

**Why it happens:**
The AWS error text is the most helpful string in the response, so it is tempting to append it.

**How to avoid:**
Use the Graph message shape: `SES sendEmail failed: HTTP <status>, code <cleaned type>, request-id <cleaned id>`. Take the request ID from the `x-amzn-RequestId` header (standard AWS header; presence for SES v2 not confirmed in the docs, so MEDIUM; fall back to "-" through `clean`). Parse the body message only **inside** the mapper to classify (the two fixed phrases above) and drop it. Run `type` and `request-id` through the same `clean` logic as `GraphTransport.clean`, copied into `ses` because `graph`, `entra` and `ses` do not import each other (project precedent: "written twice on purpose", pinned equal by a test, as for the `cid:` pattern). Add `ses` to `ImportRulesTest`.

Tests: a stub body that contains `person@example.org`, `arn:aws:iam::123456789012:user/x` and a fake canonical request must produce an exception whose message and cause contain none of them.

**Warning signs:**
`e.getMessage()` of a mapped exception is longer than about 150 characters. The mapper stores the raw body in the exception or passes `cause`s that hold the body.

**Phase to address:** P-ERR. The address scrub copy and the `ImportRulesTest` entry belong to the first phase that adds the `ses` package.

---

### Pitfall 4: A signature that WireMock accepts but AWS rejects (wrong host, wrong service name, wrong header set)

**What goes wrong:**
WireMock does not verify SigV4. Every unit test passes while the first live call returns `403 SignatureDoesNotMatch`. The specific traps, each of which is silent offline:
1. **Signing service name.** The hostname is `email.<region>.amazonaws.com`, but the credential scope uses `ses` (`signingName: ses` in the botocore model, endpointPrefix `email`). Using `email` fails live only.
2. **Host with port.** The JDK client sets `Host` itself, includes the port when the URI has an explicit one (`localhost:18082` observed), and refuses a user-set `Host` (`restricted header name`). The signer must build `host` from the same `URI`: `uri.getHost()` plus `:port` when a port is present. Using `getHost()` alone signs `localhost` while the wire carries `localhost:PORT`. WireMock hides this. Real SES has no port. (Whether the JDK drops an explicit `:443` on `https` was not tested; strip default ports in the signer to match the AWS SDK convention.)
3. **Header set.** AWS: sign `host`, any `x-amz-*` header you send (so `x-amz-date` and `x-amz-security-token`), and `content-type` if present. Do not sign hop-by-hop headers (`connection`, `user-agent`, `upgrade`, `transfer-encoding` ...); the JDK adds several of them on its own. Recommended signed set: `content-type;host;x-amz-date` plus `x-amz-security-token` when a token is given. The value of `content-type` signed must be byte-for-byte what is sent.
4. **Payload hash over the sent bytes.** Serialize once to `byte[]`, hash that array, send that array (`BodyPublishers.ofByteArray`). Never re-serialize between hashing and sending (key order, escaping).
5. **No `x-amz-content-sha256` is needed.** It is documented as required for S3 only. Do not add it (an unsigned extra `x-amz-*` header is not allowed; docs say all `x-amz-*` headers you send must be signed).
6. **Canonical URI and query.** The SES path `/v2/email/outbound-emails` needs no encoding and there is no query. Keep the encoder trivially correct, but if a `baseUrl` path prefix is ever allowed, non-S3 services double-encode the path. Do not support a prefix (Rule 0).
7. **Date format.** `yyyyMMdd'T'HHmmss'Z'` in UTC. Common errors: `YYYY` (week-based year), `hh` (12-hour), default zone, default locale digits. Use `DateTimeFormatter.ofPattern(..., Locale.ROOT).withZone(UTC)`. The credential-scope date must equal the date part of `x-amz-date` (AWS error "Date in Credential scope does not match YYYYMMDD ...").
8. **Hex case.** Lowercase hex only. `HexFormat.of()` (JDK 17) is lowercase.
9. **Mac is not thread-safe.** `Mac.getInstance("HmacSHA256")` per call, not a shared field. The transport must be safe for concurrent use (project rule).
10. **Sign per send.** Never cache a signed request or signature, because the sample retries by calling `send` again and the date must be fresh.

**How to avoid:**
- **Known-answer test:** the `get-vanilla` vector (`AKIDEXAMPLE`, `wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY`, `20150830T123600Z`, `us-east-1`, service `service`, `host:example.amazonaws.com`, signature `5fa00fa31553b73ebf1942676e86291e8372ff2a2260956d9b8aae1d763fbf31`). Reproduced in this session. Add a second known answer for a POST with a body and one with a session token.
- **Independent oracle, as for PS256 vs OpenSSL in 0.1.0:** compute the expected `Authorization` for a fixed date with `curl --aws-sigv4 "aws:amz:<region>:ses" --user AK:SK -H "x-amz-date: ..." -H "content-type: application/json" -d @body` against a throwaway local listener, and paste the resulting header into the test as the expected value (the experiment in this session did this and matched). curl must be run once by hand or in a script, not in CI (`mvn verify` must stay offline and JDK-only).
- **Wire-level assertion:** with WireMock, assert that the `Authorization` header's `SignedHeaders` lists exactly the headers present on the request, and that the signed `host` equals the received `Host` header (including `:port`). This is the test that would have caught pitfall 2 above.
- **Inject a `Clock`** (package-private constructor argument) so the date is fixed in tests. Do not add an interface for it.

**Warning signs:**
There is no test that contains a hard-coded expected signature. The signer test only checks "header starts with `AWS4-HMAC-SHA256`".

**Phase to address:** P-SIGN (known-answer vectors, curl oracle, wire assertion). P-DOCS (owner's live test is the only proof against real AWS).

---

### Pitfall 5: Session token handling (header, signing, empty strings)

**What goes wrong:**
- With temporary credentials the token goes in `x-amz-security-token`. AWS says the header must be listed among the canonical headers when you use temporary credentials ("You must add this header in the list of CanonicalHeaders"). Adding it **after** signing is the S3-style alternative that some services accept, but it is not documented for SES (unverified). Sign it.
- `ExpiredTokenException` (403) is the normal end of a session token. It maps to `AuthRequiredException`; the consumer builds a new account with a new token. Name this in the message hint (not in AWS text).
- An environment variable that exists but is empty (`AWS_SESSION_TOKEN=""`) becomes a blank header value. Treat null **and** blank as "no token", so no `x-amz-security-token` header and no entry in `SignedHeaders`.
- A token or key read from a file or environment variable with a trailing newline makes the JDK throw `IllegalArgumentException` that **quotes the header value** (the same reason `GraphTransport.requireToken` exists). That leaks the session token into a stack trace.

**How to avoid:**
Validate the three credential strings when the account/transport is built: access key ID and secret non-empty, no whitespace or control characters or non-ASCII, session token either absent/blank or printable ASCII without whitespace. Throw `AuthRequiredException` or `IllegalArgumentException` with a message that names the **option**, never the value (copy the `requireToken` pattern). Never print the access key ID in a message either.

**Warning signs:**
No test with a token and one without. No test whose credential has a trailing `\n`.

**Phase to address:** P-SIGN (header in the signed set, blank handling) and P-CLI (the sample reads env vars named in `account.properties`; a missing or empty variable must say which variable, not what it holds).

---

### Pitfall 6: Attachments without `ContentTransferEncoding: BASE64` (Classmethod finding: confirmed by current AWS docs)

**What goes wrong:**
The SES v2 `Attachment` object has two separate encodings: `RawContent` is base64 only to get binary into JSON ("stage 1"), and `ContentTransferEncoding` tells SES how to encode the part in the final MIME message ("stage 2"). The Classmethod article (April 2025, Japanese) says `ContentTransferEncoding` must be set to `BASE64` although the docs then did not mention it. The current AWS attachments page now **documents the default as `SEVEN_BIT`** and every example sets `"ContentTransferEncoding": "BASE64"`. A binary PDF or PNG placed in a 7-bit MIME part can be corrupted or refused. The exact outcome of omitting the field was not documented anywhere (UNVERIFIED), so do not rely on it.

**How to avoid:**
Always send `"ContentTransferEncoding": "BASE64"` for every attachment, regular and inline. Encode `RawContent` with `Base64.getEncoder()` (standard alphabet, padding, **no line breaks**). Do not use `getMimeEncoder()` (inserts CRLF every 76 characters) or `getUrlEncoder()` (different alphabet). The Graph transport already uses `Base64.getEncoder()`; copy that choice, not the code (`graph` cannot be imported).
Inline images: `"ContentDisposition": "INLINE"` plus `"ContentId": "<bare id>"`. The AWS example uses `logo123` for `cid:logo123`, and the Classmethod article shows SES writing `Content-ID: <iwasa>`. SES adds the angle brackets, so adding your own produces `<<id>>`. This mirrors the Graph lesson (bare `contentId`). `ContentId` length is 1..78, `FileName` is required and at most 255. Regular attachments: `"ContentDisposition": "ATTACHMENT"` (the documented default; sending it explicitly is harmless).

**Warning signs:**
The WireMock test checks only that an `Attachments` array exists. The attachment bytes in the stub are text, so a corrupted binary would still look right.

**Phase to address:** P-BODY. Test with a body that contains bytes above 0x7F and a content-ID that fits 78 characters. The owner's live test must show both a regular attachment that opens (a binary PDF) and an inline image that renders inline, as Graph's did (`LiveGraphTest.sendsOneMailWithAnInlineImage`).

---

### Pitfall 7: Charset and non-ASCII text (Subject, HTML, text body)

**What goes wrong:**
`Content.Charset` for `Subject`, `Body.Html` and `Body.Text` defaults to **7-bit ASCII** ("Because of the constraints of the SMTP protocol, Amazon SES uses 7-bit ASCII by default. If the text includes characters outside of the ASCII range, you have to specify a character set", API_Content). A German subject with an umlaut, or an HTML body with `€`, arrives garbled when `Charset` is left out. It looks fine in a Jackson/WireMock test because the JSON itself is UTF-8.

**How to avoid:**
Always write `"Charset": "UTF-8"` on the subject, the HTML part and the text part. Serialize the JSON as UTF-8 (`MAPPER.writeValueAsBytes` already does). Test with a subject and body that contain `ä`, `ß`, `€` and a character outside the BMP (a surrogate pair), and assert the `Charset` field in the received JSON.

**Warning signs:**
The request body in tests contains `"Subject":{"Data":"..."}` without `Charset`.

**Phase to address:** P-BODY. Live-test the umlaut subject (P-DOCS).

---

### Pitfall 8: Display names and non-ASCII addresses in `FromEmailAddress`, `ToAddresses`, `ReplyToAddresses`

**What goes wrong:**
SES takes each address as one string, optionally `Name <addr>`. The AWS errors page states: the address must be 7-bit ASCII; non-ASCII in the **domain** must be Punycode; Punycode/non-ASCII is **not permitted in the local part** nor in the friendly name; a Unicode friendly name "must be MIME encoded-word" (RFC 2047). Whether the v2 `Simple` content type encodes a raw UTF-8 display name for you is not documented (UNVERIFIED), so do not rely on it. The core only checks that `MailAddress.email` has one `@` and no whitespace/specials and that the display name has no line break. A name such as `Müller, Anna` or `Anna "A" Schmidt` (comma, quote) or `Dr. <X>` therefore reaches the transport. The transport must handle three cases:
1. **Non-ASCII display name:** encode as `=?UTF-8?B?<base64>?=`. Each encoded word is at most 75 characters, so split long names into several words separated by a space, and **never split inside a UTF-8 multi-byte sequence**.
2. **ASCII name with specials (`, ; : < > @ ( ) [ ] \ "` or leading/trailing dots):** wrap in a quoted-string and escape `\` and `"` (RFC 5322).
3. **Non-ASCII local part:** cannot be sent. Reject in `validate` with `InvalidMailException` and a message that does not contain the address. A non-ASCII **domain** is converted with `java.net.IDN.toASCII` (IDNA2003 in the JDK; adequate for common domains; a LOW-risk gap for exotic ones).

The sample's rows are the likely source of these inputs (CSV names such as `Müller, Anna`), and the failure would be a row-by-row SES `BadRequestException`/`MessageRejected` at send time.

**How to avoid:**
One small private method that builds the address string (about 20 lines, Rule 0: no library, no extension point). Run `validate` over **From, To, Cc, Bcc and Reply-To**, because the pre-flight in the sample already runs `validate` for every row's mail. Unit-test the method against hand-checked outputs: ASCII name, name with comma, name with quote, `Müller`, a 60-character CJK name (forces two encoded words), and a non-ASCII domain. The live test should send to a display name with an umlaut and let the owner read it in the client.

**Warning signs:**
`"FromEmailAddress": "Müller <a@example.org>"` in the WireMock assertion; no case with a comma in the name.

**Phase to address:** P-BODY.

---

### Pitfall 9: Size limits counted after encoding, and the memory cost of one big JSON body

**What goes wrong:**
SES v2 allows **40 MB per message after base64 encoding** (service quotas page), and "Messages larger than 10 MB are subject to bandwidth throttling". The check on the raw attachment sizes is wrong in two ways:
- The message is measured as MIME. Raw bytes grow by 4/3 for base64 plus line-wrapping overhead (76-column lines with CRLF add about 2.6%): raw x 1.368. The HTML and text bodies and headers also count. Using the raw sum (as Graph's limits do) lets about 29 MB of raw attachments pass a 40 MB check while the message is already over, or refuses valid mail when a check double-counts.
- "40 MB" is not defined as MB or MiB. Graph's lesson was a live-confirmed binary MiB. Use the conservative reading (40,000,000 bytes) so the transport never accepts something SES refuses; the owner's live test (a message just below and just above) can relax it. Mark it as UNVERIFIED in the code comment and the spec table, as was done for Graph before the live check.
Memory: raw file bytes (n), base64 `String` (1.33n), JSON `byte[]` (1.33n) and the hash input are all alive together. At about 29 MB of attachments the transient heap is roughly 4 x 30 MB = 120 MB or more. A campaign run in parallel by a consumer multiplies it. Whether the HTTP endpoint rejects a request body below 40 MB (`RequestEntityTooLargeException`, 413, is in Common Errors) is not documented (UNVERIFIED).

Other documented limits that belong in `validate` (all from AWS pages, HIGH): at most **50 recipients** (To+Cc+Bcc together), at most 500 MIME parts, `FileName` at most 255, `ContentId` 1..78, `ContentType` at most 78 characters, and SES **refuses attachments with listed extensions** (about 90, such as `.exe .js .bat .vbs .scr .msi .ps1 .lnk .com`).

**How to avoid:**
- In `validate`: estimate the request as `sum(ceil(raw/3)*4 * 78/76) + body sizes + a fixed header allowance`, compare with 40,000,000, and name the **file** and the **limit** in the message (like Graph), never an address.
- Check the 50-recipient limit, the filename and content-ID lengths, and the unsupported-extension list in `validate`. The sample's pre-flight calls `validate` for every row, so a shared attachment named `setup.exe` fails once at pre-flight (exit 2) instead of once per recipient at send time. Recommendation: include the extension list as one small constant (case-insensitive, last extension only). Trade-off: it can go stale, and Rule 0 prefers less. The pre-flight benefit for a serial mail outweighs that, and the failure of a stale list is only SES's own `MessageRejected`. The roadmapper may drop it; if so the docs must say which error appears.
- Build the JSON once. Do not build a `String` of the whole body before turning it into bytes.
- Do not copy Graph's 3 MiB/4 MiB constants. SES's inline images are under the same 40 MB limit, with no special per-image cap (the `morimail-html` helper keeps its own 3 MiB per-image cap, which is independent).

**Warning signs:**
A test uses `3 * 1024 * 1024` or any Graph constant. No test just above and just below the limit. No test with 51 recipients.

**Phase to address:** P-BODY.

---

### Pitfall 10: Sandbox, region and identity mistakes surface as send failures, not as setup errors

**What goes wrong:**
- **Sandbox:** a new account can send only **to verified** addresses/domains (or the mailbox simulator), 200 mails per 24 hours, 1 per second (AWS "Request production access"). Every unverified recipient fails with `MessageRejected` "Email address is not verified. The following identities failed the check ...", the same text as an unverified **sender**. The sample would stop the whole campaign (if mapped to `SenderRejectedException` on the phrase "not verified") or fail one row at a time (if `PermanentMailException`). Either is correct for a different cause, and the transport cannot tell sender from recipient without parsing the identity list, which it must not echo.
- **Region:** identity verification and sandbox status are **per region**. A wrong or silently defaulted region gives "not verified" for an identity that is verified in another region (AWS: "email address verification status is separate for each AWS Region"; production access is also per region). This is among the most common SES support problems.
- **Typo in region:** the host name is built from it. An unknown region does not give an AWS error; it gives a DNS failure, which maps to `TransientMailException` ("no response"), and the sample retries four times per row for a configuration mistake. A region containing `/`, `#`, `@` or `.` could redirect the signed request (and the session token header) to another host.

**How to avoid:**
- Make `region` **required** in the transport options (no default), and validate it against `^[a-z]{2}(-[a-z]+)+-[0-9]+$` (or at least `[a-z0-9-]+`) when the account is built, before it is placed in a host name. Failure: `IllegalArgumentException` naming the option, not echoing a long value. A test-only `baseUrl` override (WireMock) should be package-private/undocumented, signed with the region as given, and must not appear in `docs/ses-setup.md` as a public setting.
- Put sandbox behaviour first in `docs/ses-setup.md`: verify the sender identity **and** (while in sandbox) every recipient in the same region, request production access per region, how to read `ProductionAccessEnabled`. Say it in the error hint: a "not verified" failure means "check identity, region, and sandbox status".
- Recommendation for the mapping: "not verified" -> `SenderRejectedException` (it stops the sample, which is right in the sandbox where one wrong recipient mostly means the setup is wrong, and also right for an unverified sender). Document that a sandbox account will stop the campaign on the first unverified recipient. Low-stakes and reversible; flag it for the owner at the live test.

**Warning signs:**
`ses-setup.md` explains IAM before sandbox. The region has a default value. No test for an invalid region.

**Phase to address:** P-ERR (message mapping), P-BODY or P-SIGN (region validation), P-DOCS (setup guide, sandbox first).

---

### Pitfall 11: A retry or a 5xx after acceptance sends the mail twice

**What goes wrong:**
AWS states that a `SendEmail` request "might time out or return a server error after the email has already been accepted for delivery. If your application retries the request, a second email with a different message ID may be sent". SES v2 `SendEmail` has no idempotency token. The sample's retry on `TransientMailException` therefore can duplicate a mail, exactly like Graph (the architecture doc already says delivery is at-least-once). A 200 means accepted, not delivered, and SES may accept a message and then drop it (virus in an attachment, bad template content) (`MessageId` description).

**How to avoid:**
Say so in the `ses` transport Javadoc, `docs/ses-setup.md` and the spec row, in the same words used for Graph. Do not add retries inside the transport. Do not add deduplication (out of scope).

**Phase to address:** P-DOCS (wording) and P-ERR (Javadoc of the transient cases).

---

## Moderate Pitfalls

### Pitfall 12: Clock skew reads as a credentials problem

**What goes wrong:**
A host clock that is minutes off gives `403` with messages like "Signature expired" or "Signature not yet current" (IAM troubleshooting page). By type it is an auth error (`InvalidSignatureException`-style, or `RequestExpired`), and the user then rotates keys for nothing. The tolerance is documented as 15 minutes for S3 SigV4; for SES it is not stated in the pages found (UNVERIFIED, so do not hard-code a number in messages).

**Prevention:**
Map by type to `AuthRequiredException` (see Pitfall 1). Put one line in the message hint (library side, not the AWS text): "check the credentials, the region and the system clock". Add a troubleshooting entry in `ses-setup.md`. Do not try to read the `Date` response header and correct the clock (Rule 0).

**Phase:** P-ERR, P-DOCS.

### Pitfall 13: Sending the HTML only because Graph did

**What goes wrong:**
On Graph the transport sends HTML only when both bodies are given (spec §6.1, "HTML only, log once at INFO"). The SES v2 request body has **both** `Body.Html` and `Body.Text` in `Simple` content (request syntax), so SES sends `multipart/alternative`. Copying Graph's rule drops the text part with no error.

**Prevention:**
Send both when both exist. Include a test with both, and one with HTML only. Drop the "log once" INFO message for SES. Mention in the spec update that the two transports differ.

**Phase:** P-BODY.

### Pitfall 14: Error type and message casing/shape variation in the body

**What goes wrong:**
restJson1 bodies use `message` (some services `Message`). The error type can be missing from the header and appear as `__type` or `code`. An error that is generated by the AWS front door before SES (bad signature, missing token) can have a different shape than a service error. A mapper that reads one field and throws a `NullPointerException` or `JsonProcessingException` turns an auth error into a stack trace.

**Prevention:**
Same defensive reading as Graph: catch `IOException | RuntimeException` around the parse, leave fields empty, fall back to the status class (401/403 -> `AuthRequiredException`). Test: empty body with 403, HTML body with 502, JSON array, header only.

**Phase:** P-ERR.

### Pitfall 15: HTTP/2 and `host`

**What goes wrong:**
Over TLS the JDK `HttpClient` may negotiate HTTP/2 (ALPN). AWS documents the signed header for HTTP/2 as `:authority` rather than `host`; whether SES's endpoint accepts a canonical `host` over h2 was not verified (LOW, probably fine because the SDKs do it). The failure would appear only in the live test.

**Prevention:**
Recommendation: build the SES `HttpClient` with `version(HttpClient.Version.HTTP_1_1)`. It is one line, makes the signed `host` header match the wire exactly, and costs nothing for single-mail POSTs. (The existing note "no need to force HTTP/1.1" was about WireMock; it does not cover real AWS.) If the owner prefers the default, the live test is the check.

**Phase:** P-SIGN (one line), confirmed in P-DOCS.

### Pitfall 16: Public-repo hygiene with AWS-looking strings

**What goes wrong:**
Secret scanners flag `AKIA` plus 16 characters. The documented AWS example `AKIAIOSFODNN7EXAMPLE` is normally allow-listed (from general knowledge, UNVERIFIED for this repo's scanners). Real account IDs, real identity ARNs and real region/host combos in fixtures break the "no real addresses/hosts" rule.

**Prevention:**
Use `AKIDEXAMPLE` (the signing test suite's ID) or `AKIAIOSFODNN7EXAMPLE`, the documented example secret, `123456789012` for account IDs, `example.com`/`example.org` identities. The sample's campaign and `account.properties` examples reference **environment variable names**, never values. The owner's real keys appear only in the owner's environment for `LiveSesTest`.

**Phase:** All; checked in the P-DOCS hygiene scan.

### Pitfall 17: Sample CLI reading secrets from the environment

**What goes wrong:**
`account.properties` names an environment variable for each secret (decided at milestone start). A missing variable, an empty one or a name typo produces a generic failure at the first send, or worse prints the value in `--help`/dry-run output. Existing Graph code has a `secretEnv` hint pattern; SES needs three (access key ID, secret, optional session token).

**Prevention:**
Resolve the variables at account build and fail pre-flight (exit 2) with the variable **name**. Dry-run must not print credentials. Optional token: absent or blank both mean "none". Reuse the existing `secretEnv` wording rather than inventing a second style.

**Phase:** P-CLI.

---

## Minor Pitfalls

### Pitfall 18: `NotFoundException` hint and unused request fields
Do not send `ConfigurationSetName`, `FromEmailAddressIdentityArn`, `ListManagementOptions`, `EmailTags` or `Headers` (not asked for; each adds a way to fail, such as a missing configuration set, which gives 404 `NotFoundException`). Keep the body to `FromEmailAddress`, `Destination`, `ReplyToAddresses`, `Content.Simple`.

### Pitfall 19: Jackson `byte[]` vs manual base64
If a `byte[]` goes through Jackson it is also standard base64 without line feeds, but it hides a copy. Whichever way is chosen, assert the exact base64 text in a test for a small known byte array.

### Pitfall 20: Sandbox 1-per-second vs sample rate
The sample's default of 20 mails/minute is fine. A consumer who raises the rate in the sandbox gets `Maximum sending rate exceeded`. Cover it in the docs, not in code.

### Pitfall 21: `ThrottlingException` text for retry wait
Do not parse numbers out of AWS messages to guess a wait. Use `Retry-After` seconds if present, else none.

---

## Technical Debt Patterns

| Shortcut | Immediate Benefit | Long-term Cost | When Acceptable |
|----------|-------------------|----------------|-----------------|
| Map by status class only (copy of Graph table) | One rule, small code | Throttles fail rows; credential errors become `SenderRejectedException`; wrong advice to consumers | Never for SES. Fallback after the error-type table only |
| Copy `clean()`/`Retry-After` into `ses` without a pinned-equality test | Less test code | Three copies drift (the address scrub already had a review fix, WR-01) | Only with a test that pins the `ses` copy to the `graph` copy, the same pattern as the `cid:` regexes |
| Skip the extension blocklist | Less code, no stale list | One `MessageRejected` per recipient at send time instead of one pre-flight failure | Acceptable if documented; recommended to include |
| Skip display-name encoding ("send UTF-8 and see") | 20 fewer lines | Garbled or rejected names for any non-ASCII sender/recipient | Never |
| One hard-coded 40,000,000 limit | Simple | Slightly too strict if SES counts MiB | Acceptable until the live test; label UNVERIFIED |
| Public `baseUrl` option for WireMock | Easy test setup | A documented setting that sends credentials to any host, over `http` | Package-private/test-only; never in `ses-setup.md` |
| Unit tests that only assert "header starts with AWS4-HMAC-SHA256" | Quick | Signature bugs reach the owner's live test | Never |

## Integration Gotchas

| Integration | Common Mistake | Correct Approach |
|-------------|----------------|------------------|
| SES v2 endpoint | Signing service `email` (host prefix) | Credential scope service is `ses`; host is `email.<region>.amazonaws.com`; path `POST /v2/email/outbound-emails` |
| SigV4 + JDK `HttpClient` | Setting `Host` manually (throws) or signing `host` without the port | Derive `host` (plus `:port` when present) from the URI; do not set `Host`; sign only `content-type`, `host`, `x-amz-date`, `x-amz-security-token` |
| SigV4 date | `YYYY`, `hh`, local zone or locale | `yyyyMMdd'T'HHmmss'Z'`, UTC, `Locale.ROOT`, scope date equals the date part |
| SES Attachments | Omitting `ContentTransferEncoding`; using MIME/URL base64; adding `<>` to `ContentId` | `BASE64` always; `Base64.getEncoder()`; bare content ID |
| SES content | No `Charset` | `"Charset":"UTF-8"` on Subject, Html and Text |
| SES addresses | Raw UTF-8 display name, non-ASCII local part | RFC 2047 encoded-word, quoted-string for specials, `IDN.toASCII` for the domain, reject non-ASCII local part in `validate` |
| SES errors | Reading only the status or only the body | Header `x-amzn-ErrorType` first, then `__type`, then `code`; sanitize `:` and `#`; map by type then by status |
| SES sandbox | Treating "not verified" as a bug in the library | Region, identity, sandbox in the setup guide; mapped message points to them |
| WireMock | Believing a green test means a valid signature | Known-answer vectors, curl oracle, `Host`/`SignedHeaders` assertions, then the owner's live test |

## Performance Traps

| Trap | Symptoms | Prevention | When It Breaks |
|------|----------|------------|----------------|
| Several full copies of a big attachment (bytes, base64 string, JSON bytes) | Heap spikes, `OutOfMemoryError` in a parallel consumer | Build the JSON once, hash that array, limit attachments in `validate` | Around 25-30 MB of attachments, earlier with parallel sends |
| Serial mail of large messages | SES bandwidth throttling above 10 MB per message | Docs note; no code | Messages over 10 MB at a high rate |
| Re-deriving the signing key per call | Negligible (four HMACs) | None needed; a cache adds a date-boundary bug | Never at this scale |
| Sample retry with default wait on a daily-quota error | Four attempts per row, minutes lost | See Pitfall 2 | Any campaign larger than the daily quota |

## Security Mistakes

| Mistake | Risk | Prevention |
|---------|------|------------|
| Echoing SES error text | Leaks addresses (unverified-identity list), IAM ARNs and account IDs, canonical request | Status + cleaned type + request-id only; classify on text but never echo it |
| JDK header exceptions quoting a bad token or key | Session token in a stack trace | Validate credential strings at build (no whitespace/control/non-ASCII) and throw with the option name only |
| Region or `baseUrl` interpolated unvalidated into the host | Credentials (token header) and mail sent to another host | Region regex; no public `baseUrl`; redirects never followed (already the default) |
| Logging the `Authorization` header, canonical request or request body | Key ID, signature and recipient data in logs | Log nothing of the request; recipients only at DEBUG as per the project rule |
| Plain `http` `baseUrl` outside tests | Mail content and token header in clear text | Test-only override; docs show only region |
| Real keys, ARNs or identities in fixtures or docs | Permanent in public git history | Example values only; env var names, never values |
| Echoing the access key ID in `AuthRequiredException` | Key ID leak (semi-secret) | Message names the option, not the value |

## UX Pitfalls

| Pitfall | User Impact | Better Approach |
|---------|-------------|-----------------|
| `ses-setup.md` starts with IAM | The reader hits "not verified" for hours | Order: region, verify sender, sandbox and recipients, production access, then IAM policy |
| Minimal IAM policy too wide or too narrow | `AccessDenied` or over-grant | `ses:SendEmail` on the identity ARN (and the configuration set ARN only if used, which it is not); mention the region in the ARN |
| Error says "SES failed" with no pointer | Owner cannot tell region, sandbox, signature or IAM apart | Exception message carries the type name; docs table lists each type and what to check |
| Campaign stops on one unverified recipient in sandbox | Surprise exit 3 | Say so in the docs and in `send --help` for `transport=ses` |
| Daily quota error retried for minutes | Looks hung | Pitfall 2 |

## "Looks Done But Isn't" Checklist

- [ ] **Signer:** has a published known-answer test (`get-vanilla`) and a POST-with-body, session-token case with expected values that were produced by an independent tool (curl `--aws-sigv4`), not by the code under test.
- [ ] **Signer:** a WireMock test shows that the signed `host` equals the received `Host` (with `:port`), that `SignedHeaders` lists only headers that were actually sent, and that `x-amz-security-token` is present and signed with a token and absent without one (blank string included).
- [ ] **Body:** `Charset: UTF-8` on all three text parts; `ContentTransferEncoding: BASE64` on every attachment; inline images have `ContentDisposition: INLINE` and a bare `ContentId`; both HTML and text sent when both exist.
- [ ] **Addresses:** tests for display names with non-ASCII, comma, quote, long CJK (two encoded words), non-ASCII domain, non-ASCII local part (rejected, address not in message).
- [ ] **Limits:** tests just below/above 40,000,000 counted after base64+MIME, 50 vs 51 recipients, filename 255/256, content ID 78/79, an `.exe` attachment.
- [ ] **Errors:** one WireMock stub per row of the mapping table, including `400 ThrottlingException`, `403 SignatureDoesNotMatch`, `403 ExpiredTokenException`, `403 AccessDeniedException`, `400 MessageRejected` (unverified identity), `404 NotFoundException`, `429 TooManyRequestsException` with and without `Retry-After`, a header value with the `:http://...` suffix, a body with `__type` using `#`, an empty 403 body, an HTML 502.
- [ ] **Leaks:** a stub body containing an address, an ARN with a zero-style account ID and a canonical-request look-alike produces a message containing none of them.
- [ ] **Imports:** `ImportRulesTest` covers `ses`; a test pins `ses.clean` and the `Retry-After` reader to the `graph` copies.
- [ ] **Region:** required, validated, no default; invalid value test.
- [ ] **Sample:** `transport=ses` campaign runs end to end against WireMock including a transient retry and a stop on `SenderRejectedException`/`AuthRequiredException`; missing env var fails pre-flight naming the variable.
- [ ] **Docs:** sandbox first; region per identity; IAM minimal policy with `123456789012`; at-least-once note; clock-skew note; spec table with a "live status" column all marked "WireMock only" until the owner's run.
- [ ] **Live test:** `LiveSesTest` tagged `live` covers a regular PDF, an inline image, an umlaut subject and display name, and one deliberate failure (unverified recipient in sandbox) so the owner can correct the table.
- [ ] **Offline build:** `mvn verify` passes under `unshare --net` with no AWS access.

## Recovery Strategies

| Pitfall | Recovery Cost | Recovery Steps |
|---------|---------------|----------------|
| Wrong signing service or host/port in signature | LOW | Fix signer, add the missing known-answer/wire test, re-run live test |
| Throttle mapped to permanent | LOW | Add code to the table, update spec row, patch release |
| Error text leak found after release | MEDIUM | Patch release that drops the text; history cannot be rewritten (public repo), so only the code can be fixed. Rotate any exposed identity |
| Attachment corrupt (encoding missing) | LOW | Set `BASE64`, add the binary-content test |
| Non-ASCII mangling (no Charset or no encoded-word) | LOW | Add Charset/encoder and tests; mails already sent cannot be fixed |
| Duplicate mails after transient | HIGH (outside control) | Documented at-least-once; the consumer deduplicates; journal in the sample reduces the window |
| 40 MB limit too strict or too loose | LOW | Adjust the constant after the live test; spec note |

## Pitfall-to-Phase Mapping

| Pitfall | Prevention Phase | Verification |
|---------|------------------|--------------|
| 1 Graph table copied | P-ERR | One stub per table row; status-vs-type conflict stubs pass |
| 2 Throttle kinds and no `Retry-After` | P-ERR, P-DOCS | Daily and rate stubs; docs list sandbox limits |
| 3 Error text leaks | P-ERR | Leak stub test; `ImportRulesTest`; pinned `clean` copy |
| 4 Signature valid in WireMock only | P-SIGN | Known-answer vectors, curl oracle values, wire assertion; owner live test |
| 5 Session token and credential strings | P-SIGN, P-CLI | Token/no-token/blank/newline tests |
| 6 `ContentTransferEncoding` and inline IDs | P-BODY | JSON assertion with binary content; owner sees inline image and opens PDF |
| 7 Charset | P-BODY | Umlaut/surrogate test; owner reads umlaut subject |
| 8 Display name and address encoding | P-BODY | Hand-checked encoder cases; non-ASCII local part rejected |
| 9 Size/limits after encoding | P-BODY | Boundary tests; owner live test near the limit (optional, cost-free) |
| 10 Sandbox, region, identity | P-ERR, P-BODY (region), P-DOCS | Region validation test; guide order; live "unverified recipient" case |
| 11 Duplicates on retry | P-DOCS, P-ERR | Javadoc and spec wording match Graph's |
| 12 Clock skew | P-ERR, P-DOCS | Message hint text; troubleshooting entry |
| 13 HTML-only copy | P-BODY | Both-bodies test |
| 14 Body shape variation | P-ERR | Empty/HTML/array body stubs |
| 15 HTTP/2 `host` | P-SIGN, P-DOCS | `HTTP_1_1` set; live test |
| 16 Public-repo strings | all | Hygiene scan at P-DOCS |
| 17 Sample env secrets | P-CLI | Missing/empty var pre-flight test |

## Items still UNVERIFIED (resolve in the owner's live test or a phase-level look)

- Exact v2 `MessageRejected` text for an unverified sender vs recipient, and whether a daily-quota error uses `ThrottlingException` or `TooManyRequestsException` in v2 (docs conflict: SendEmail lists `TooManyRequestsException` 429; the quotas page says `ThrottlingException`).
- Presence and exact name of the request-id header on SES v2 responses (`x-amzn-RequestId` expected).
- Whether SES v2 sends `Retry-After` on any throttle (no documentation found).
- Whether "40 MB" means 10^6 or 2^20 bytes, and whether the HTTP endpoint has a smaller request-size cap than the 40 MB message limit.
- What SES does when `ContentTransferEncoding` is omitted (docs only state the `SEVEN_BIT` default).
- Whether SES v2 `Simple` encodes a raw UTF-8 display name by itself (docs say the caller must).
- SigV4 clock-skew tolerance for SES (15 minutes is documented for S3).
- Acceptance of a canonical `host` over HTTP/2 on the SES endpoint (avoided by forcing HTTP/1.1).
- Whether the unsupported-extension rule applies to the last extension only.

## Sources

HIGH (official AWS documentation, read during this research):
- SendEmail (request syntax, error list with statuses): https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html
- Common errors (`ThrottlingException` 400, `ExpiredTokenException`, `UnrecognizedClientException`, `IncompleteSignature`, 413, 408): https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html
- Attachment type (fields, limits, `ContentTransferEncoding` values): https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html
- Content type (`Charset` default 7-bit ASCII): https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Content.html
- Working with attachments (two-stage encoding, `SEVEN_BIT` default, examples with `BASE64`, unsupported extensions): https://docs.aws.amazon.com/ses/latest/dg/attachments.html
- Service quotas (40 MB after base64, 50 recipients, 500 MIME parts, sandbox limits): https://docs.aws.amazon.com/ses/latest/dg/quotas.html
- Sending errors (unverified identity text, non-ASCII/Punycode/encoded-word rules, throttling, duplicate on server error): https://docs.aws.amazon.com/ses/latest/DeveloperGuide/troubleshoot-error-messages.html
- Sending-quota errors (`ThrottlingException`, "wait up to 10 minutes"): https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html
- Sandbox and production access: https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html
- SES endpoints: https://docs.aws.amazon.com/general/latest/gr/ses.html
- Create a signed request (canonical request, headers, session token, scope): https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-create-signed-request.html
- SigV4 troubleshooting (scope, date, expired/not yet current messages, canonical request in error text): https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-troubleshooting.html
- Smithy restJson1 error serialization (`X-Amzn-Errortype`, `__type`, `code`, sanitization): https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html
- botocore `sesv2` service model (signingName `ses`, endpointPrefix `email`, error shapes): https://raw.githubusercontent.com/boto/botocore/develop/botocore/data/sesv2/2019-09-27/service-2.json
- AWS signing test suite, `get-vanilla` vector: https://github.com/awslabs/aws-c-auth/tree/main/tests/aws-signing-test-suite/v4

MEDIUM:
- Classmethod article on SES v2 inline attachments (`ContentTransferEncoding` BASE64, `Content-ID: <iwasa>`): https://dev.classmethod.jp/articles/ses-attachments-sending-apis/ (now consistent with the AWS attachments page above)
- AWS Knowledge Center, "MessageRejected / 554 400 message rejected" (unverified identity is a 400 `MessageRejected`): https://aws.amazon.com/premiumsupport/knowledge-center/ses-554-400-message-rejected-error/

Run in this session (not documentation): curl 8.18 `--aws-sigv4` vs a hand-written signer; JDK 21 `HttpClient` `Host` header and restricted-header behaviour; project code read: `GraphTransport` error mapping and `clean`, `SendCommand` retry, `MailAddress` validation, `docs/architecture.md` import rule.

---
*Pitfalls research for: Amazon SES v2 transport with hand-written SigV4 (morimail v0.3.0)*
*Researched: 2026-11-30*
