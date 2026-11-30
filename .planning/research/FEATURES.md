# Feature Research

**Domain:** Amazon SES v2 `SendEmail` (Simple content) as a second built-in morimail transport (milestone v0.3.0)
**Researched:** 2026-11-30
**Confidence:** HIGH for the request shape, limits and error names (all read from current docs.aws.amazon.com pages, API reference "last published November 27, 2026"). MEDIUM for error-to-category mapping and inline rendering (documented names, but no live evidence yet). Unverified claims are marked **[UNVERIFIED]** and listed again at the end.

Scope: only what the SES transport needs. SigV4 mechanics, HTTP client details and test layout belong to STACK.md and ARCHITECTURE.md.

## What SES v2 Simple content does with morimail's model

### The request, verified field by field

`POST https://email.{region}.amazonaws.com/v2/email/outbound-emails`, `Content-Type: application/json`. Success is HTTP 200 with `{"MessageId":"..."}`. SES documents that "accepted" is not "sent": it can accept a message and still drop it (virus in an attachment). Same meaning as Graph's 202. ([SendEmail](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html))

Mapping from `MailMessage`, with the exact JSON keys (PascalCase, unlike Graph):

```json
{
  "FromEmailAddress": "Sender Name <sender@example.com>",
  "Destination": {
    "ToAddresses": ["recipient@example.com"],
    "CcAddresses": ["cc@example.com"],
    "BccAddresses": ["bcc@example.com"]
  },
  "ReplyToAddresses": ["reply@example.com"],
  "Content": {
    "Simple": {
      "Subject": { "Data": "Hello", "Charset": "UTF-8" },
      "Body": {
        "Html": { "Data": "<html>...<img src=\"cid:logo\">...</html>", "Charset": "UTF-8" },
        "Text": { "Data": "Plain version", "Charset": "UTF-8" }
      },
      "Attachments": [
        {
          "FileName": "agenda.pdf",
          "ContentType": "application/pdf",
          "ContentDisposition": "ATTACHMENT",
          "ContentTransferEncoding": "BASE64",
          "RawContent": "<base64 of the file bytes>"
        },
        {
          "FileName": "logo.png",
          "ContentType": "image/png",
          "ContentDisposition": "INLINE",
          "ContentId": "logo",
          "ContentTransferEncoding": "BASE64",
          "RawContent": "<base64 of the file bytes>"
        }
      ]
    }
  }
}
```

| morimail field | SES field | Verified behaviour | Confidence |
|---|---|---|---|
| `from` (`MailAddress`) | `FromEmailAddress` (string, optional in the API, "has to be verified") | One string: `addr` or `Name <addr>`. The address part must be 7-bit ASCII (domain via Punycode). A non-ASCII display name ("friendly from") must be MIME encoded-word (`=?utf-8?B?...?=`) by the caller; do not wrap an encoded word in quotes (RFC 2047 s5). | HIGH for ASCII and encoded-word rule ([error list](https://docs.aws.amazon.com/ses/latest/dg/troubleshoot-error-messages.html), [raw guide](https://docs.aws.amazon.com/ses/latest/dg/send-email-raw.html)); MEDIUM that SES accepts `Name <addr>` form in this field for Simple content (the raw-content docs example uses it; the API page only says "email address") |
| `to`, `cc`, `bcc` | `Destination.ToAddresses/CcAddresses/BccAddresses` (arrays of strings, all optional) | Local part 7-bit ASCII only (no SMTPUTF8), domain Punycode. `Bcc` is envelope-only, as expected. Display name in recipient strings **[UNVERIFIED]** for v2 Simple; plain addresses are certain. | HIGH (addresses), LOW (display names on recipients) |
| `replyTo` (single) | `ReplyToAddresses` (array) | Array of strings; send a one-element array. | HIGH |
| `subject` | `Content.Simple.Subject` = `{Data, Charset}` | `Charset` default is 7-bit ASCII; "If the text includes characters outside of the ASCII range, you have to specify a character set" ([Content](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Content.html)). The `Message` page still says the subject "can only contain 7-bit ASCII ... use encoded-word", which contradicts the `Charset` field. Plan: always send `"Charset":"UTF-8"` and prove a non-ASCII subject (umlaut) in the live test. | MEDIUM |
| `html`, `text` | `Body.Html` / `Body.Text`, each `{Data, Charset}`, both optional | **Both can be sent in one call**; SES assembles the multipart message ("text, HTML, or both", [formatted email](https://docs.aws.amazon.com/ses/latest/dg/send-email-formatted.html), [Body](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Body.html)). This is the opposite of Graph, which sends HTML only and logs once. Send only the parts the mail has. | HIGH |
| `attachments` | `Content.Simple.Attachments[]` | See the attachment table below. "All recipients will receive the same attachments" ([Message](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Message.html)). | HIGH |
| (account option) | `ConfigurationSetName` | Optional string. See "Optional options". | HIGH |
| response | `MessageId` | A string id, not a secret. `MailTransport.send` returns void, so it is at most logged at DEBUG. | HIGH |

### Attachment object ([Attachment](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html), [attachments guide](https://docs.aws.amazon.com/ses/latest/dg/attachments.html))

| Field | Required | Constraint | morimail source / decision |
|---|---|---|---|
| `FileName` | yes | max 255; must include the extension; SES blocks by extension | `Attachment.filename()` (the core already guarantees non-blank, no line break) |
| `RawContent` | yes | base64 string on the raw HTTPS interface ("needs to be base64-encoded if you are accessing Amazon SES directly through the HTTPS interface") | `Base64.getEncoder()` of the file bytes, same as Graph's `contentBytes` |
| `ContentType` | no | 1 to 78 chars; if omitted SES derives it from the extension | Send `Attachment.contentType()`; the core always resolves one (known-type table, then probe, then `application/octet-stream`) |
| `ContentDisposition` | no | `ATTACHMENT` (default) or `INLINE` | `INLINE` iff `contentId != null`; send `ATTACHMENT` explicitly otherwise (matches the docs examples) |
| `ContentId` | no | 1 to 78 chars; "used for referencing attachments with INLINE disposition in HTML content" | `Attachment.contentId()`, bare, no angle brackets; the AWS example is `"ContentId": "logo123"` with `src="cid:logo123"`, same convention as Graph (Phase 5). The core accepts any length, so SES `validate` must add the 78 limit. |
| `ContentTransferEncoding` | no | `BASE64`, `QUOTED_PRINTABLE`, `SEVEN_BIT`; **doc default is `SEVEN_BIT`** | Always send `BASE64`. Every AWS example does; a third-party test says it is required in practice though the docs do not say so ([Classmethod, 2025-04-07](https://dev.classmethod.jp/articles/ses-attachments-sending-apis/), LOW as a source, MEDIUM overall). Two encodings are in play: base64 in the JSON (stage 1) and the encoding SES writes into the MIME part (stage 2). |
| `ContentDescription` | no | max 1000 | Not sent. |

The feature itself: attachments in Simple content arrived April 2025 for `SendEmail` and `SendBulkEmail` v2 only; Raw, SMTP and v1 keep building MIME by hand ([attachments guide](https://docs.aws.amazon.com/ses/latest/dg/attachments.html)).

### Limits that belong in the transport's `validate`

| Limit | Value | Source | Notes for `validate` |
|---|---|---|---|
| Message size incl. attachments | **40 MB per message after base64 encoding** (v2 API and SMTP; v1 is 10 MB) | [Quotas](https://docs.aws.amazon.com/ses/latest/dg/quotas.html) | The doc says "MB", not MiB, and says nothing on whether the JSON request or the assembled MIME is measured. Messages over 10 MB are bandwidth-throttled (down to 40 MB/s account-wide, irrelevant at this scale). Recommend the conservative reading: estimate = sum of base64 sizes + bodies (UTF-8) + a fixed allowance, limit 40,000,000 bytes. That is 4.8 percent below 40 MiB, which also covers the 2.6 percent MIME line-wrap overhead of the assembled message. Probe the true boundary once in the owner's live test (Graph's MiB limits were confirmed that way). The existing `GraphTransport.base64Size` and the allowance pattern can be copied. |
| Recipients per message | **50**, "a recipient is any To, CC or BCC address", not adjustable | [Quotas](https://docs.aws.amazon.com/ses/latest/dg/quotas.html) | Count `to + cc + bcc`; `InvalidMailException` above 50. (Sandbox sending quota counts recipients, not messages, which matters for the sample, see Pitfalls.) |
| MIME parts | 500 per message | [Quotas](https://docs.aws.amazon.com/ses/latest/dg/quotas.html), [raw guide](https://docs.aws.amazon.com/ses/latest/dg/send-email-raw.html) | No attachment-count limit is documented. 500 parts is the only ceiling found, and the 40 MB limit bites long before. Do not check it (Rule 0). |
| `FileName` | max 255 | Attachment page | Unit (chars or bytes) not stated; check `length() > 255`. |
| `ContentId`, `ContentType` | 1 to 78 | Attachment page | Check length. Common Office types are 65 to 73 characters, so `ContentType` rarely trips this, but `contentId` is caller-chosen. |
| Recipient/sender addresses | 7-bit ASCII (domain Punycode) | Destination page, [troubleshooting](https://docs.aws.amazon.com/ses/latest/dg/troubleshoot-error-messages.html) | Reject a non-ASCII address (or a non-ASCII `contentId`, **[UNVERIFIED]** for the latter) in `validate` with a message that does not echo the address. |
| Unsupported attachment extensions | 90 extensions, list below | [attachments guide](https://docs.aws.amazon.com/ses/latest/dg/attachments.html) | Check `FileName` case-insensitively. See table stakes for the recommendation and the staleness risk. |

Unsupported extensions, verbatim from the current page (the page and the [AWS blog](https://aws.amazon.com/blogs/messaging-and-targeting/new-flexibility-with-email-headers-and-attachment-types) say AWS may update the list): `.ade .adp .app .asp .bas .bat .cer .chm .cmd .com .cpl .crt .csh .der .exe .fxp .gadget .hlp .hta .inf .ins .isp .its .js .jse .ksh .lib .lnk .mad .maf .mag .mam .maq .mar .mas .mat .mau .mav .maw .mda .mdb .mde .mdt .mdw .mdz .msc .msh .msh1 .msh2 .mshxml .msh1xml .msh2xml .msi .msp .mst .ops .pcd .pif .plg .prf .prg .reg .scf .scr .sct .shb .shs .sys .ps1 .ps1xml .ps2 .ps2xml .psc1 .psc2 .tmp .url .vb .vbe .vbs .vps .vsmacros .vss .vst .vsw .vxd .ws .wsc .wsf .wsh .xnk`. The page adds that some ISPs restrict more (archives), so test with major providers. How SES surfaces a blocked extension (error name, or silent accept-then-drop) is **not documented** **[UNVERIFIED]**; `MessageRejected` ("contains invalid content", HTTP 400) is the plausible candidate.

### Error responses to map

Transport: the error type arrives in the `X-Amzn-Errortype` header, or the body field `__type` or `code`; strip anything before `#` and after `:` ([Smithy restJson1](https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html), HIGH). The message text field name and casing is **[UNVERIFIED]** (expect `message`). The Graph rule applies: put the status and error type in morimail's message, never the free text, because SES texts can name identities ("The following identities failed the check in region ...").

| Response (name, HTTP status) | Meaning per docs | Proposed morimail exception | Confidence |
|---|---|---|---|
| 200 | accepted, `MessageId` | none | HIGH |
| `MessageRejected` (400) "invalid content"; text "Email address is not verified. The following identities failed the check" covers From, Sender, Return-Path **and, in the sandbox, every unverified recipient** ([troubleshooting](https://docs.aws.amazon.com/ses/latest/dg/troubleshoot-error-messages.html)) | sender or sandbox recipient not verified, or content refused | `SenderRejectedException` for the not-verified case, otherwise `PermanentMailException` | MEDIUM: SES does not say which identity failed without reading the text, and the sandbox recipient case is not really "sender". Decision for the live test; the Graph mapping was corrected the same way. |
| `MailFromDomainNotVerifiedException` (400) | custom MAIL FROM not verified | `SenderRejectedException` | HIGH on name, MEDIUM on category |
| `SendingPausedException` (400), `AccountSuspendedException` (400) | whole account cannot send | `AuthRequiredException` (every mail of the account will fail; spec 5.2 meaning) | MEDIUM |
| `BadRequestException` (400), `LimitExceededException` (400), `ValidationError` (400), `NotFoundException` (404, for example a configuration set that does not exist), `RequestEntityTooLargeException` (413) | input invalid, resource missing, too large | `PermanentMailException` | HIGH |
| `ThrottlingException` (400!) with text "Maximum sending rate exceeded" or "Daily message quota exceeded" ([quota errors](https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html); the Common Errors page lists ThrottlingException as **HTTP 400**, not 429) | rate or daily quota | `TransientMailException`. Map by error name, not by status. AWS advises "wait up to 10 minutes, then retry". No `Retry-After` is documented for SES **[UNVERIFIED]**; read the header if present, else empty. A daily-quota hit will not clear within the sample's 3 short retries; its message must say so. | MEDIUM |
| `TooManyRequestsException` (429) | too many requests | `TransientMailException` | HIGH |
| `AccessDeniedException` (403), `NotAuthorized` (401), `UnrecognizedClientException` (403, unknown access key), `IncompleteSignature` (403), `ExpiredTokenException` (403, session token), `OptInRequired` (403) ([Common Errors](https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html)) | credential unusable or IAM policy denies | `AuthRequiredException`. No refresh exists (no `TokenProvider`), so there is no 401-style retry, unlike Graph. A signature-mismatch error name (`SignatureDoesNotMatch`) is not on the Common Errors page **[UNVERIFIED]**; map any 403 as auth. | MEDIUM |
| `InternalFailure` (500), `ServiceUnavailable` (503), `RequestTimeoutException` (408), network error/timeout | server side | `TransientMailException`. AWS warns that after a 5xx or timeout the mail may already be accepted, and a retry then sends a second mail with a different MessageId. The sample's at-least-once journal rule already covers this; document it. | HIGH |

Everything else: `PermanentMailException`. `UnknownOperationException` (404) would mean a wrong path or endpoint: also permanent.

## Feature Landscape

### Table Stakes (the transport is not "a second transport" without these)

| Feature | Why Expected | Complexity | Notes |
|---|---|---|---|
| Built-in `ses` `TransportProvider` registered in `BuiltInTransports` | "Change only the account" is the milestone goal; one line in the explicit list per spec 2 | LOW | Provider rejects unknown option keys and wrong types, with messages that name the key and never the value (copy `GraphTransportProvider` behaviour). Dependency: `MailAccount.build` already passes a null `TokenProvider` through (`provider.create(Map.copyOf(options), auth)`); the provider must NOT demand `auth`, and may reject a non-null one. |
| Account options: `region`, `accessKeyId`, `secretAccessKey`, optional `sessionToken`, plus a `baseUrl`-style endpoint override for tests | Region selects the host `email.{region}.amazonaws.com` ([endpoints](https://docs.aws.amazon.com/general/latest/gr/ses.html)) and the signing scope; identity verification is per region, so a wrong region is the commonest real-world failure | LOW-MEDIUM | Credentials in the opaque options map are the owner's decision (correctable). The override is what lets WireMock stand in, exactly as Graph's `baseUrl` does (same https-or-loopback rule). Secrets must never reach a message or log, and `Map` `toString` must never be used in an error. |
| `FromEmailAddress` with display name | The core's `MailAddress` carries a display name; sample mails use "Name <addr>" senders | LOW-MEDIUM | Format `Name <addr>`. Needs a small header-safe formatter: quote an ASCII name that has specials (`"Doe, Jane"`, escape `\` and `"`), RFC 2047 B-encode a non-ASCII name as one unquoted encoded-word (the DG rule, quoted above). About 20 lines on the JDK. Cheaper alternative: reject non-ASCII display names in `validate`; not recommended, because "Müller" style names are normal for this project's German owner. |
| `Destination` To/Cc/Bcc and `ReplyToAddresses` | Core model fields | LOW | Omit empty arrays. Use the same formatter for recipients only if the name is present; plain address otherwise (display names on recipients are **[UNVERIFIED]**: either live-test it or send bare addresses and drop recipient names, which loses nothing the Graph transport promised). |
| Subject, HTML and text with `Charset: UTF-8` | Non-ASCII subjects and bodies are the norm | LOW | Both bodies at once: **a feature Graph could not offer**. Send only what exists. |
| File attachments (`ATTACHMENT`, base64, explicit content type, `BASE64` transfer encoding) | Core promise: "templated mail with attachments" | LOW | Mirrors Graph's loop in `requestBody`. The whole body is built in memory; at 40 MB that is about 53 MB of JSON bytes plus the SigV4 payload hash over it. Acceptable for one mail at a time. |
| Inline images (`INLINE` + bare `ContentId`) | v0.2.0 shipped inline images; milestone goal says attachments and inline images included | LOW | The `cid:` two-way check is already in the core `build()`, so `validate` adds only the 78-char id limit. Rendering as inline (not a separate attachment) must be confirmed in the owner's live test across Outlook and Gmail: one third-party test saw the received part labelled `Content-Disposition: attachment` while Gmail still rendered the image by Content-ID ([Classmethod](https://dev.classmethod.jp/articles/ses-attachments-sending-apis/), LOW). Also note that test saw SES insert a tracking pixel and header/footer text, which points at account-level tracking or a default configuration set, not at the library. |
| Limits in `validate`: 40 MB estimate, 50 recipients, `FileName` 255, `ContentId` 78, `ContentType` 78, ASCII addresses | Spec 2: "limits come from the transport"; the sample pre-flight (Phase 9) runs `validate` on every row and exits 2 before sending | LOW-MEDIUM | See the limits table. Messages name the file and the limit, never an address. |
| Blocked-extension check in `validate` (90 extensions) | Catches the failure at pre-flight instead of mid-campaign | LOW | One `Set<String>` constant, case-insensitive, matched on the last extension of `FileName`. Risk: AWS can extend the list, so the constant can go stale (a false accept is harmless, SES then answers server-side; a stale extra entry would be a false reject, so keep the list verbatim and date it in a comment). Because how SES reports a blocked extension is undocumented, this is the one place where local checking beats relying on the error mapping. |
| Error mapping to the three categories (table above) | Core value: "clear error category that tells them what to do next" | MEDIUM | The one genuinely new design area: map by error name first, status second. Corrected after the owner's live run, as the Graph table was. |
| Success returns normally (200 = accepted) | `MailTransport.send` contract | LOW | A 2xx without a parseable `MessageId` is still success. |
| Transient network handling without retries in the library | Spec 6.3: "The transport performs no other retries" | LOW | Same stance as Graph. The sample already retries transient errors 3 times. |
| Sample CLI `transport=ses` in `account.properties` | Milestone goal | MEDIUM | `AccountFile` is Entra-shaped today (`tenantId`, `clientId`, certificate/secret keys all required), and `SerialMail.mailer` hard-codes `.transport("graph")` plus a Graph base URL. SES needs: a transport key, `region`, and `accessKeyIdEnv`, `secretAccessKeyEnv`, optional `sessionTokenEnv` (secrets by environment variable name, like `secretEnv` and `certificate.passwordEnv`). Existing Graph files must keep working unchanged. |
| `docs/ses-setup.md` | Milestone goal | LOW | Topics proven by the findings: identity verification per region (and per domain or address), leaving the sandbox (200 mails per 24 h and 1 per second until then; every recipient must be verified), a minimal IAM policy (`ses:SendEmail`; resource-scoped to the identity ARN is possible), region choice, how to create an access key for a dedicated IAM user. Exact IAM action and condition keys are **[UNVERIFIED]** here: read the IAM actions page when writing. |
| Owner-run `LiveSesTest` (tag `live`) | Same checkpoint culture as Graph | LOW-MEDIUM | Must prove: plain send, umlaut subject and display name, attachment, inline image rendering, and the 40 MB boundary reading. Only runs in `-Plive`, never on CI. |

### Optional options (cheap, but only on demand)

Rule 0 says "no option this spec does not ask for". The milestone sets only credentials and region. These are the candidates, with a recommendation each.

| Option | SES field | What it buys | Complexity | Recommendation |
|---|---|---|---|---|
| `configurationSet` | `ConfigurationSetName` (string; names are up to 64 characters of letters, digits, hyphen, underscore, [quotas](https://docs.aws.amazon.com/ses/latest/dg/quotas.html)) | Event publishing (bounce, complaint, delivery, open/click tracking) to CloudWatch, SNS and so on; also dedicated IP pools | LOW (one option, one JSON key) | **Defer (P3), do not build in 0.3.0.** The same effect is available without library code: associate a default configuration set with the sending identity ([PutEmailIdentityConfigurationSetAttributes](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_PutEmailIdentityConfigurationSetAttributes.html)). Mention that in `ses-setup.md`. Add the option only when a consumer needs per-mail choice, then it is a 10-line change. A nonexistent set returns "Configuration set does not exist" (documented), which the mapping already treats as permanent. |
| `baseUrl` / endpoint override | n/a | WireMock tests, FIPS or `.api.aws` dual-stack hosts | LOW | **Build** (listed as table stakes above). It is test infrastructure first. |
| `FromEmailAddressIdentityArn` | same name | Sending authorization when the identity belongs to another AWS account ("used only for sending authorization") | LOW | **Defer.** Cross-account delegate sending is a niche; no current user. |
| `FeedbackForwardingEmailAddress` | same name | Where bounces and complaints are mailed | LOW | **Defer.** SES publishes feedback to the default address or event destinations. |

### Differentiators (this transport does something Graph cannot, or helps the consumer)

| Feature | Value Proposition | Complexity | Notes |
|---|---|---|---|
| HTML and text sent together as multipart/alternative | Better deliverability and accessibility than HTML-only; the first transport where `MailMessage.text()` is not dropped | LOW | Free with SES (just two JSON objects). Removes the Graph "log once at INFO" path from SES entirely. Spec 5.1 allows both already. |
| Larger attachments than Graph (40 MB message against Graph's 3 MiB per file / 4 MiB request) | The reason many consumers pick SES; unlocks PDFs and brochures that Graph refuses | LOW | Pure limit values. Check the sample's rate default and the HTTP timeout, because a 30 MB upload does not fit the 30 s request timeout used for Graph (see Pitfalls). |
| Pre-flight catches unsupported extensions and the 50-recipient cap | Fails a whole campaign at exit 2 instead of after row 200 | LOW | Falls out of the existing Phase 9 pre-flight loop; no sample change beyond account loading. |
| Same error categories as Graph, including "account paused/suspended" as `AuthRequiredException` | Consumers write one error handler for both transports | MEDIUM | This is the milestone goal restated; the work is the mapping table. |

### Anti-Features (Rule 0 and spec 2: do not build)

| Feature | Why Requested | Why Problematic | Alternative |
|---|---|---|---|
| Templated content (`Content.Template`, SES stored templates, `TemplateData`) | "SES has templates" | morimail already has `TemplateRenderer`; a second engine splits placeholders across two systems and needs a stored-template lifecycle | Keep rendering in the core; send Simple content |
| `Raw` content (hand-built MIME) | Escape hatch for odd messages | Needs a MIME builder (the thing Rule 0 and "no Angus Mail" avoid); Simple content now covers attachments and inline images | Simple only |
| `SendBulkEmail`, batching up to 50 recipients per call | Cheaper and faster for campaigns | Spec: "Batching, campaigns ... belong to the consumer"; one mail per recipient is the sample's model | One `SendEmail` per mail |
| `Headers` (custom headers, max 15), `ListManagementOptions`, List-Unsubscribe | Bulk-mail compliance | Spec 2 excludes custom headers and List-Unsubscribe; 12 header names are disallowed on Simple content anyway ([header fields](https://docs.aws.amazon.com/ses/latest/dg/header-fields.html)) | Consumer uses SES contact lists server-side |
| `EmailTags`, `ConfigurationOverrides` (per-message tracking), `TenantName`, `EndpointId` (multi-region endpoints, which also need SigV4a) | AWS has them | None is in the spec; `EndpointId` would force a different signing algorithm | None; revisit on a concrete request |
| Retry with backoff inside the transport | "Throttling is common on SES" | Spec 6.3 says retries are the caller's job; the sample already retries | Map throttling to `TransientMailException` (with `retryAfter` when given) |
| Local sandbox, quota or identity checks (calling `GetAccount`, `GetEmailIdentity`) | Better error messages up front | Extra API calls and extra IAM permissions; breaks "one mail, one POST" | Error mapping plus `docs/ses-setup.md` |
| AWS credential chain, profiles, STS `AssumeRole`, instance roles | Convenience on EC2 | Owner decision: explicit keys only. A session token is accepted as an input but never refreshed; an expired one is `AuthRequiredException` | Consumer refreshes credentials and rebuilds the account |
| A `TokenProvider` for SES, or any new interface for credentials | Symmetry with Graph | `TokenProvider` returns a bearer token, SigV4 signs a request. A second extension point is forbidden without two real implementations | Plain fields in the provider options |
| Local validation of the From address against SES identities | Fail early | Same as the Graph "no local from check" rule; SES enforces it server-side | `SenderRejectedException` from the mapping |
| Sending the SES `MessageId` back through the API | Correlate with events | `send` returns void for all transports, changing it touches the SPI | Log at DEBUG |
| An `ses` option for SMTP/v1 fallback | Resilience | Out of scope by owner decision | None |

## Feature Dependencies

```
ses TransportProvider (+ registry line)
    ├──requires──> options: region, accessKeyId, secretAccessKey, [sessionToken], [baseUrl]
    │                  └──requires──> SigV4 signer (STACK.md/ARCHITECTURE.md) fed by those fields
    ├──requires──> request body builder (From/Destination/Content.Simple/Attachments)
    │                  ├──requires──> address formatter (quote, RFC 2047 B-encode)
    │                  └──uses──> core Attachment (filename, contentType, contentId), already validated by Mail.build()
    ├──requires──> validate(): 40 MB estimate, 50 recipients, FileName/ContentId/ContentType lengths, blocked extensions, ASCII addresses
    └──requires──> error mapper (error name from X-Amzn-Errortype / __type / code)

Sample CLI transport=ses ──requires──> ses provider + AccountFile generalisation (SerialMail.mailer is graph-only today)
                         ──enhances──> Phase 9 pre-flight (validate on every row catches SES limits)

LiveSesTest ──requires──> ses provider + docs/ses-setup.md (owner must have a verified identity, out of the sandbox, or verified recipients)
Error mapping corrections ──depend on──> LiveSesTest results (as Graph's table did)

configurationSet option ──enhances──> ses provider (deferred, optional)
HTML+text alternative ──conflicts──> nothing; Graph keeps HTML-only
```

### Dependency Notes

- **Provider requires no `TokenProvider`:** `MailAccount.build` passes `auth` through as given, null included, so the SPI needs no change. The core's `BuiltInTransports.providers()` becomes a two-element list; this is the only core edit.
- **`validate` depends on file sizes, not bytes read:** reuse the `Files.size` approach of `GraphTransport.validate`; do not read file contents at validate time.
- **Error mapping depends on the live test:** several rows are MEDIUM. Plan the same correction loop as Graph (spec 6.3 has a "live status" column; add one for SES).
- **Sample generalisation touches existing Graph behaviour:** `AccountFile` requires `tenantId` and `clientId` today; making them conditional on the transport is the riskiest sample change. Existing campaigns and tests must keep passing unchanged.
- **Sample rate default (20 per minute) vs SES sandbox (1 per second, 200 per 24 h):** 20 per minute fits the rate; the 200-per-day cap needs a line in the docs, not code.

## MVP Definition

### Launch With (v0.3.0)

- [ ] `ses` provider, options `region`, `accessKeyId`, `secretAccessKey`, optional `sessionToken`, test endpoint override: the transport cannot exist without them
- [ ] Request body: From with display name, To/Cc/Bcc, ReplyTo, Subject, Html and Text (both) with `UTF-8`
- [ ] File attachments and inline images (`ATTACHMENT`/`INLINE`, bare `ContentId`, `BASE64`)
- [ ] `validate`: 40 MB estimate, 50 recipients, name and id lengths, ASCII addresses, blocked extensions
- [ ] Error mapping by error name to the three categories, no addresses or free text in messages
- [ ] Sample: `transport=ses` account file, env-var secrets, WireMock-proven campaign run
- [ ] `docs/ses-setup.md`, spec section for SES (with a live-status column), architecture update
- [ ] Owner-run `LiveSesTest` including non-ASCII subject and sender name, inline image, and a large attachment near the size limit

### Add After Validation (v0.3.x)

- [ ] `configurationSet` option: trigger is a consumer that needs event publishing per mail and cannot set the identity default
- [ ] Display names on recipients: trigger is a live result showing they are accepted and wanted
- [ ] Reading `Retry-After` for SES: only if the live test shows the header exists

### Future Consideration (v0.4+)

- [ ] Credential chain, role assumption, session-token refresh: only on a real need (owner decision)
- [ ] `FromEmailAddressIdentityArn`: cross-account sending authorization
- [ ] SMTP transport (Angus Mail on the dependency allowlist, spec 2)

## Feature Prioritization Matrix

| Feature | User Value | Implementation Cost | Priority |
|---|---|---|---|
| Provider, options, SigV4 hookup, request body (text, html, from, to, cc, bcc, reply-to) | HIGH | MEDIUM | P1 |
| File attachments | HIGH | LOW | P1 |
| Inline images | HIGH | LOW | P1 |
| Error mapping | HIGH | MEDIUM | P1 |
| `validate` limits (size, recipients, lengths, ASCII) | HIGH | LOW | P1 |
| Display-name formatter (quote, encoded-word) | MEDIUM | LOW | P1 |
| Blocked-extension check | MEDIUM | LOW | P1 |
| Sample CLI `transport=ses` | HIGH | MEDIUM | P1 |
| `docs/ses-setup.md`, spec and architecture text | HIGH | LOW | P1 |
| `LiveSesTest` | HIGH | LOW | P1 |
| HTML and text together | MEDIUM | LOW | P1 (free) |
| `configurationSet` option | LOW | LOW | P3 |
| Recipient display names | LOW | LOW | P3 |
| `FromEmailAddressIdentityArn`, feedback address, tags, headers, templates, bulk, raw | LOW | MEDIUM | Do not build |

**Priority key:** P1 must have for the milestone, P2 should have, P3 nice to have later.

## Comparison with the Graph transport (the analog the milestone extends)

| Aspect | Graph (shipped) | SES v2 Simple (to build) | Consequence |
|---|---|---|---|
| Call | `POST /users/{from}/sendMail`, bearer token | `POST /v2/email/outbound-emails`, SigV4 headers | No token, no 401 retry; auth errors are final |
| Success | 202 empty | 200 `{"MessageId"}` | Accept any 2xx |
| Bodies | one body, HTML wins, log once | HTML and text together | Simpler code, richer mail |
| Attachment limit | under 3 MiB each and in total, 4 MiB request | 40 MB per message after base64 | Different constants, same shape of `validate` |
| Inline image | `isInline: true` + `contentId` | `ContentDisposition: INLINE` + `ContentId` | Same bare id; SES caps it at 78 chars |
| Display name | `emailAddress.name` JSON field | inside the address string, must be quoted or encoded-word | New formatter, needed only for SES |
| Recipient cap | none documented in the spec | 50 per message | New `validate` rule |
| Throttle signal | 429 + `Retry-After` | `ThrottlingException` as HTTP 400 and `TooManyRequestsException` 429, no documented `Retry-After` | Map by name; `retryAfter` usually empty |
| Sender problems | 403 / 404 | `MessageRejected` (not verified), sandbox recipient problems | Category choice needs the live test |
| Account-wide stop | revoked app permission | `SendingPausedException`, `AccountSuspendedException` | `AuthRequiredException` |
| Rate limit in the sample | Exchange throttling guess (20/min) | sandbox 1 per second, 200 per 24 h | Docs warning only |

## Unverified claims (check before or during implementation)

1. Does `FromEmailAddress` accept the `Name <addr>` form for Simple content, and does SES re-encode a UTF-8 display name itself? (Docs only describe encoded-word; MEDIUM.)
2. Do `ToAddresses` strings accept display names in v2? (LOW.)
3. Is a UTF-8 `Subject` with `Charset` handled correctly given the `Message` page's "7-bit ASCII" sentence? (Probable yes; prove live.)
4. Is `ContentTransferEncoding: BASE64` mandatory in practice? (Send it always; no downside.)
5. Whether the 40 MB means decimal bytes, MiB, JSON request bytes or assembled MIME bytes.
6. How a blocked extension is reported (error name, HTTP status, or accept-then-drop).
7. The SES error JSON message field name, and whether `Retry-After` is ever sent.
8. Whether non-ASCII `ContentId` or `FileName` values are encoded correctly by SES.
9. Inline rendering structure (multipart/related) in Outlook and Gmail; one third-party test saw `Content-Disposition: attachment` on the received image part.
10. Which identity a `MessageRejected` "not verified" error refers to (sender vs sandbox recipient).
11. IAM action and resource format for the minimal policy (for `ses-setup.md`).

## Sources

- [SendEmail (SES API v2)](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html), request syntax, `FromEmailAddressIdentityArn`, `ConfigurationSetName`, response, error list. HIGH.
- [Attachment](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html), [Message](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Message.html), [Body](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Body.html), [Content](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Content.html), [Destination](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Destination.html), [MessageHeader](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_MessageHeader.html), [Common Errors](https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html). HIGH.
- [Working with email attachments in SES](https://docs.aws.amazon.com/ses/latest/dg/attachments.html): examples (simple, inline), two-stage encoding, 40 MB, unsupported extension list. HIGH.
- [Service quotas in Amazon SES](https://docs.aws.amazon.com/ses/latest/dg/quotas.html): 40 MB (v2/SMTP) vs 10 MB (v1), 50 recipients, 500 MIME parts, sandbox quotas, configuration set name rule. HIGH.
- [SES endpoints and quotas](https://docs.aws.amazon.com/general/latest/gr/ses.html): `email.{region}.amazonaws.com`, FIPS and `.api.aws` hosts. HIGH.
- [Email sending errors](https://docs.aws.amazon.com/ses/latest/dg/troubleshoot-error-messages.html), [sending quota errors](https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html): error texts, 10-minute retry advice, duplicate-on-retry warning. HIGH.
- [Sending raw email, MIME encoding](https://docs.aws.amazon.com/ses/latest/dg/send-email-raw.html), [Sending formatted email](https://docs.aws.amazon.com/ses/latest/dg/send-email-formatted.html), [Email format](https://docs.aws.amazon.com/ses/latest/dg/send-email-concepts-email-format.html), [Header fields](https://docs.aws.amazon.com/ses/latest/dg/header-fields.html): encoded-word rule, "text, HTML, or both", disallowed custom headers. HIGH.
- [PutEmailIdentityConfigurationSetAttributes](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_PutEmailIdentityConfigurationSetAttributes.html): default configuration set per identity. HIGH.
- [Smithy restJson1 protocol](https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html): error type in `X-Amzn-Errortype`, `__type` or `code`. HIGH (protocol spec, not SES-specific).
- [Classmethod, SES v2 inline attachments (2025-04-07)](https://dev.classmethod.jp/articles/ses-attachments-sending-apis/): `BASE64` in practice, received-part quirks. LOW (single third-party test).
- Project files read: `.planning/PROJECT.md`, `docs/spec.md` sections 2, 5, 6, and the code of `GraphTransport`, `GraphTransportProvider`, `Attachment`, `MailAddress`, `Mail` (content-id and content-type rules), `BuiltInTransports`, `MailAccount`, `AccountFile`, `SerialMail`.

Method note: sources were read with WebFetch and WebSearch directly; the `research-plan` caching seam was not used for this run, so no digests were written to the research store.

---
*Feature research for: Amazon SES v2 transport in morimail v0.3.0*
*Researched: 2026-11-30*
