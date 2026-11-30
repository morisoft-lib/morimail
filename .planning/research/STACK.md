# Stack Research

**Domain:** Built-in Amazon SES v2 transport with hand-written AWS Signature Version 4 (milestone v0.3.0)
**Researched:** 2026-11-30
**Confidence:** HIGH (endpoint, path, signing name, headers, JSON shape, error list, test vectors all checked against AWS pages or AWS's own service model; the few unverified points are listed under "Open items")

This file covers only what v0.3.0 adds. The v0.1.0/v0.2.0 stack (Java 17, Maven 3.10.1 wrapper, Jackson 2.23.0, JUnit 6.1.3, AssertJ 3.27.7, WireMock 3.13.2, picocli 4.7.7 and the build plugins) is unchanged; see `.claude/CLAUDE.md` and git history for the previous version of this file.

## Verdict

**No new runtime dependency, no new test dependency, no new build plugin, no version bump.** Everything SES needs is already in the JDK 17 or in Jackson:

| Need | Already available as |
|------|----------------------|
| HTTPS POST | `java.net.http.HttpClient` (as in `GraphTransport`) |
| JSON body, base64 of attachment bytes | Jackson databind 2.23.0 (a `byte[]` property is written as base64 by default) |
| HMAC-SHA256 (signing key chain, signature) | `javax.crypto.Mac.getInstance("HmacSHA256")` |
| SHA-256 (payload hash, canonical-request hash) | `java.security.MessageDigest.getInstance("SHA-256")` |
| Lowercase hex | `java.util.HexFormat.of().formatHex(bytes)` (JDK 17+, and the library is `--release 17`) |
| `yyyyMMdd'T'HHmmss'Z'` timestamp and `yyyyMMdd` date | `java.time.format.DateTimeFormatter` with `ZoneOffset.UTC` |
| Logging | `System.Logger` |

Both `HmacSHA256` and `SHA-256` are algorithms every Java SE implementation must provide, so there is no provider-availability risk on Temurin 17.

## Verified SES v2 request facts

| Item | Value | Source | Confidence |
|------|-------|--------|------------|
| Endpoint host | `email.{region}.amazonaws.com` for every region in the table (incl. `us-gov-east-1`, `us-gov-west-1`) | [SES endpoints and quotas](https://docs.aws.amazon.com/general/latest/gr/ses.html) | HIGH |
| Other host forms, reachable only through a base-URL override | FIPS: `email-fips.{region}.amazonaws.com` (us-east-1/2, us-west-1/2, ca-central-1, ca-west-1, GovCloud); dual-stack: `email.{region}.api.aws`. No China regions are listed. | same page | HIGH |
| Method and path | `POST /v2/email/outbound-emails`, no query string | [SendEmail](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html) | HIGH |
| Request content type | `Content-type: application/json` (restJson1 default is `application/json`) | SendEmail page; [restJson1 protocol](https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html) | HIGH |
| Signing service name (credential scope) | `ses` (not `sesv2`, not `email`); endpoint prefix is `email`, which is a different thing. Signature version `v4`. | `signingName` in AWS's own service models: [botocore sesv2](https://github.com/boto/botocore/blob/develop/botocore/data/sesv2/2019-09-27/service-2.json) and [aws-sdk-java-v2 sesv2](https://github.com/aws/aws-sdk-java-v2/blob/master/services/sesv2/src/main/resources/codegen-resources/service-2.json) agree; I read both. The SES v2 docs pages do not state it. | HIGH (two AWS-owned models; not a docs.aws.amazon.com page) |
| Region in credential scope | The region code, e.g. `us-east-1` (lowercase) | [Create a signed AWS API request](https://docs.aws.amazon.com/IAM/latest/UserGuide/create-signed-request.html) | HIGH |
| `x-amz-content-sha256` | **Not needed.** AWS says it "is required for Amazon S3 AWS requests". SES is not S3. Do not send it. | same page | HIGH |
| Headers that must be signed | `host`; `content-type` ("If the `Content-Type` header is present in the request, you must add it"); `x-amz-date`; and `x-amz-security-token` when a session token is used ("You must add this header in the list of CanonicalHeaders") | same page | HIGH |
| Response on success | HTTP 200, JSON `{"MessageId": "..."}` | SendEmail page | HIGH |
| Error type location | header `X-Amzn-Errortype` (value may be `Name:url` or `ns#Name`: cut at the first `:`, then after the first `#`), or body `__type`/`code`; free-text in body `message` | restJson1 protocol page; the `message` field name is from SDK behaviour, not that page | HIGH (header) / MEDIUM (`message`) |

### Canonical request for the SES call (what the signer must produce)

```
POST
/v2/email/outbound-emails
<empty line: no query string>
content-type:application/json
host:email.us-east-1.amazonaws.com
x-amz-date:20150830T123600Z
x-amz-security-token:<token>          <- only when a session token is given

content-type;host;x-amz-date;x-amz-security-token
<lowercase hex SHA-256 of the exact body bytes>
```

- Credential scope is `YYYYMMDD/{region}/ses/aws4_request`; algorithm string is `AWS4-HMAC-SHA256`; header names are lowercase and sorted alphabetically.
- Authorization header: `AWS4-HMAC-SHA256 Credential={accessKeyId}/{scope}, SignedHeaders={list}, Signature={hex}`.
- Request headers to set on the `HttpRequest`: `Content-Type`, `X-Amz-Date`, `Authorization`, and `X-Amz-Security-Token` when present. Never `Host` (see integration trap 1).
- The path has only unreserved characters and `/`, and there is no query, so the general URI-encoding rules (the AWS page recommends writing your own `UriEncode`) are not needed. Hard-code the path and the empty query and say so in a comment; this is the Rule 0 saving.

## Recommended Stack

### Core Technologies

None added. The SES transport is new code in package `de.morisoft.morimail.ses` using only the JDK and Jackson, registered as one line in the built-in list, as the spec (section 2) requires.

| Technology | Version | Purpose | Why Recommended |
|------------|---------|---------|-----------------|
| JDK crypto and `java.net.http` | Java 17 (`--release 17`) | SigV4 and the HTTP call | Spec section 2 and Rule 0 forbid a vendor SDK "for something that is a REST call". The SigV4 algorithm is about 60 lines (canonical request, string to sign, four-step HMAC key chain, signature). AWS documents it fully for people who do not use the SDK. |
| Jackson databind | 2.23.0 (unchanged) | Build the `SendEmail` JSON; base64 of attachments | Already the only runtime dependency. Build the body as a `Map`/`ObjectNode` or small records; `byte[]` values serialise as base64, which is what SES requires ("It needs to be base64-encoded if you are accessing Amazon SES directly through the HTTPS interface", [Attachment](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html)). |

### Supporting Libraries

None.

### Development Tools

| Tool | Purpose | Notes |
|------|---------|-------|
| WireMock 3.13.2 (existing) | Fake SES endpoint for transport and sample tests | Point the transport at `http://localhost:{port}` through a base-URL option (same rule as Graph: https, http only for localhost). Match the request with `equalToJson` on the body and a regex on `Authorization`. |
| JUnit 6.1.3 + AssertJ 3.27.7 (existing) | Signer unit tests with AWS vectors | See next section. |
| `python3` (stdlib only) or `openssl` on the dev box | Optional one-off cross-check of a new golden value | Not part of the build. I used it to recompute the AWS vectors below. |

## Offline signer validation: use AWS's published SigV4 test suite vectors

**Yes, add them as test data, not as a dependency.** Three vectors from the AWS Signature Version 4 test suite cover exactly the signer's code paths, and they run inside plain JUnit with no network. They are the only independent oracle available offline; without them a WireMock test would only prove that the signer agrees with itself.

Where the suite lives: AWS's own page is `docs.aws.amazon.com/general/latest/gr/signature-v4-test-suite.html`, and the Bazel README names it as the canonical home, but the page returned no content when fetched on 2026-11-30 (title only). I took the files from the Bazel mirror at tag 2.1.0 (`third_party/aws-sig-v4-test-suite/`, Apache License 2.0, NOTICE "Copyright 2017 Amazon.com, Inc. or its affiliates"). **I then recomputed all three signatures independently in Python** (HMAC chain written from the AWS page, not from the suite) and they match exactly. A negative control with the other spelling of the example secret (`/` instead of `+`) fails, so the check is real.

Common inputs for all three: access key `AKIDEXAMPLE`; secret `wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY` (note the `+`; this is AWS's published example key, not a real credential); region `us-east-1`; service `service`; time `20150830T123600Z`; host `example.amazonaws.com`; path `/`; empty query.

| Case | What it exercises | Hash of canonical request (line 4 of `.sts`) | Expected `Signature` |
|------|-------------------|----------------------------------------------|----------------------|
| `get-vanilla` | Base case: GET, empty body (SHA-256 of empty string `e3b0c442...b855`), headers `host;x-amz-date` | `bb579772317eb040ac9ed261061d46c1f17a8133879d6129b6e1c25292927e63` | `5fa00fa31553b73ebf1942676e86291e8372ff2a2260956d9b8aae1d763fbf31` |
| `post-x-www-form-urlencoded` | POST with `Content-Type` signed and a body (`Param1=value1`), headers `content-type;host;x-amz-date`. Closest shape to the SES call. | `42a5e5bb34198acb3e84da4f085bb7927f2bc277ca766e6d19c73c2154021281` | `ff11897932ad3f4e8b18135d722051e5ac45fc38421b1da7b9d196a0fe09473a` |
| `post-sts-token/post-sts-header-before` | Session token signed as `x-amz-security-token`, headers `host;x-amz-date;x-amz-security-token` | `c237e1b440d4c63c32ca95b5b99481081cb7b13c7e40434868e71567c1a882f6` | `85d96828115b5dc0cfc3bd16ad9e210dd772bbebba041836c64533a82be05ead` |

How to use them (design consequence for the signer, kept simple):
- Make the signer one static method that takes everything as arguments: method, path, host (authority), optional content type, body bytes, access key, secret, optional session token, region, service name, and an `Instant`. Then the vectors run with `service`, `GET`, no content type, and `example.amazonaws.com`, while production passes `ses`, `POST`, `application/json` and the real host. No clock abstraction or interface is needed; passing the `Instant` is enough.
- Copy the token literal for the third vector from the suite file's `.req` when writing the test (it is a long fake string in AWS's published data); the expected values above are what must come out.
- Put the three expected signatures in the test with one comment naming the suite and its Apache-2.0 origin. Do not vendor the whole suite (about 30 directories; the rest tests query-string sorting, UTF-8 and path normalisation that this signer deliberately does not implement).
- The other suite cases with `.sts`/`.authz` that are **not** useful: `post-sts-header-after` (token added after signing, which is the "other services" variant; for SES sign the token, as the AWS page says), all `*query*`, `normalize-path`, `get-utf8`, `get-unreserved`.
- Also add (cheap, offline): a WireMock test asserting `Authorization` matches `AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/\d{8}/us-east-1/ses/aws4_request, SignedHeaders=content-type;host;x-amz-date, Signature=[0-9a-f]{64}`, and that the token variant adds `x-amz-security-token` to `SignedHeaders`. The real end-to-end proof remains the owner-run `LiveSesTest`; no offline test can prove that SES accepts the signature.

## Integration traps found while researching

1. **`Host` is signed but cannot be set.** The JDK `HttpClient` rejects a manually set `Host` header (`IllegalArgumentException: restricted header name: "Host"`, tested on JDK 21) and sends `Host: {host}` plus `:{port}` when the URI has a non-default port (tested: `Host: 127.0.0.1:44895`). So the signer must be given the same authority string the client will send: `uri.getHost()` plus `":" + uri.getPort()` only if the port is not -1. Against real AWS this is `email.us-east-1.amazonaws.com`; against WireMock it includes the port. Getting this wrong makes every WireMock signature test pass for the wrong reason or fail confusingly. Do not use `-Djdk.httpclient.allowRestrictedHeaders`.
2. **Hash the exact bytes that are sent.** Serialise the body once to `byte[]` (`ObjectMapper.writeValueAsBytes`, UTF-8), hash that array, and send it with `BodyPublishers.ofByteArray`. Never serialise twice. The whole body is in memory anyway (SHA-256 needs it before the first byte is sent), up to roughly 53 MB of JSON for a 40 MB message, so hold the attachment `byte[]` only as long as needed.
3. **Always set `Charset: "UTF-8"` on `Subject`, `Html` and `Text`.** AWS: "Because of the constraints of the SMTP protocol, Amazon SES uses 7-bit ASCII by default. If the text includes characters outside of the ASCII range, you have to specify a character set" ([Content](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Content.html)). Omitting it garbles umlauts, which this German-maintained library will hit immediately.
4. **Recipient local parts must be 7-bit ASCII**; non-ASCII domains must be Punycode ([Destination](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Destination.html), SES does not support SMTPUTF8). That is a check for the transport's `validate`.
5. **Attachment JSON fields** ([Attachment](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html)): `FileName` (required, max 255), `RawContent` (required, base64), `ContentType` (min 1, max 78), `ContentDisposition` (`ATTACHMENT` or `INLINE`), `ContentId` (min 1, max 78, "used for referencing attachments with INLINE disposition in HTML content"), `ContentTransferEncoding` (`BASE64` | `QUOTED_PRINTABLE` | `SEVEN_BIT`), `ContentDescription` (max 1000). Set `ContentType` explicitly from the core's existing type tables; whether SES sniffs a missing one is not documented. Whether `ContentId` is wrapped in `<>` by SES or must be given bare is **not documented**; test it live (compare with the Graph finding that a bare id worked).
6. **Limits** ([SES quotas](https://docs.aws.amazon.com/ses/latest/dg/quotas.html)): 40 MB per message "after base64 encoding" for the v2 API (10 MB for v1); 50 recipients per message counting To, CC and BCC together; 500 MIME parts; sandbox accounts 200 mails per 24 hours and 1 per second, and can only send to verified recipients. The table does not say whether "MB" is 10^6 or 2^20 bytes (Graph's turned out to be binary MiB, confirmed live), so pick the safe reading (decimal 40,000,000) until the live test says otherwise. Messages over 10 MB are bandwidth-throttled. Unsupported attachment extensions exist ([list](https://docs.aws.amazon.com/ses/latest/dg/mime-types.html)); that page was not retrievable, so the extension list is **unverified**.
7. **Error classification must read the error type, not just the status.** The documented v2 `SendEmail` errors ([SendEmail](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html), [common errors](https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html)):

   | Error type | HTTP | Suggested category (for the error-mapping phase, owner can correct) |
   |------------|------|---------------------------------------------------------------------|
   | `TooManyRequestsException` | 429 | transient |
   | `ThrottlingException` | **400** | transient (a status-only mapping would wrongly call it permanent) |
   | `InternalFailure` 500, `ServiceUnavailable` 503, `RequestTimeoutException` 408, `RequestAbortedException` 400, network errors | as listed | transient |
   | `UnrecognizedClientException` (bad access key ID), `IncompleteSignature`, `ExpiredTokenException`, `AccessDeniedException`, `NotAuthorized`, `OptInRequired`, and `SignatureDoesNotMatch`/`InvalidSignatureException` (named on the [SigV4 troubleshooting page](https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-troubleshooting.html) as 403) | 403 / 401 | auth-required |
   | `SendingPausedException`, `AccountSuspendedException` | 400 | whole-account problem; auth-required or its own category, decide in discussion |
   | `MessageRejected`, `MailFromDomainNotVerifiedException`, `BadRequestException`, `ValidationError`, `LimitExceededException`, `RequestEntityTooLargeException` (413), `NotFoundException` (404) | 400/404/413 | permanent; `MessageRejected` for an unverified from-identity is the natural `SenderRejectedException` |

   Free text in `message` for `MessageRejected` can name identities or addresses (seen with SES in general; **not verified for v2 in this research**). Follow the Graph decision (G-03-2): drop the free-text message and report status, error type and request id only. Whether SES sends `Retry-After` on 429 is not documented; treat it as absent and leave `retryAfter` null.
8. **Clock skew.** AWS requires the signature time to be within about 5 minutes of AWS time (error text `Signature expired: ... is now earlier than ...`, listed on the troubleshooting page). The 5-minute number came from a search summary of AWS docs, not read on a page in this session: MEDIUM. Implication: take the time from `Instant.now()` for every attempt (never cache a signed request or a signature across retries); the sample's transient retry re-signs automatically because it calls `send` again.
9. **HTTP/2.** The JDK client offers HTTP/2 by default (ALPN over TLS, `h2c` upgrade on cleartext, as seen against a raw socket). AWS says "Not all services support HTTP/2 requests" and that for HTTP/2 you can use `:authority` or `Host`. ALPN falls back to HTTP/1.1 if the endpoint does not speak h2, and the JDK derives `:authority` from the same URI, so the signed `host` value stays correct. Leave the default, as Graph does. If the owner's live test shows a signature mismatch only over HTTP/2 (unverified, not expected), the fix is one line: `.version(HttpClient.Version.HTTP_1_1)` on the request.
10. **Region input is part of the host name.** Validate the `region` option against `[a-z0-9-]+` before building `https://email.{region}.amazonaws.com`; otherwise a value like `x.example.org/` would redirect the signed request to another host. A `baseUrl` option (mirroring Graph's) is needed anyway for WireMock, FIPS and dual-stack hosts, and China; in that case the credential-scope region still comes from the `region` option, not from the host. FIPS signing with the same region and service `ses` is standard AWS practice but not verified on a page here.

## Installation

```bash
# Nothing to add. No pom.xml change is required for dependencies or plugins.
# Verify after implementing, offline, as for every unit of work:
./mvnw -B -ntp verify
# and, before the owner releases:
./mvnw -B -ntp -Prelease verify -Dgpg.skip -pl morimail,morimail-html -am
```

## Alternatives Considered

| Recommended | Alternative | When to Use Alternative |
|-------------|-------------|-------------------------|
| Hand-written SigV4 on the JDK, about 60 lines | AWS SDK for Java v2 `sesv2` + `software.amazon.awssdk:auth` | Only if the project ever accepts a vendor SDK. Owner decision for 0.3.0 is no; the spec's escape hatch is a separate `morimail-ses` artifact. The SDK would also add the credential chain, which is out of scope. |
| Hand-written SigV4 | `software.amazon.awssdk:http-auth-aws` (signer only) | Same: a new runtime dependency. It pulls the SDK's utility jars, which breaks "Jackson only". |
| SES v2 REST `SendEmail`, `Content.Simple` | `Content.Raw` (self-built MIME) | Only if a feature needs headers or structure Simple cannot express (custom headers beyond the `Headers` array, S/MIME, DKIM). Out of scope, and it would need a MIME writer. |
| SES v2 REST | SES SMTP endpoint | Excluded by the owner; it needs Angus Mail and SMTP-only credentials. |
| Three vectors from AWS's suite inline in the test | Whole suite vendored under `src/test/resources` | Only if the signer grows query-string or path-normalisation support. Not needed for a fixed path. |

## What NOT to Use

| Avoid | Why | Use Instead |
|-------|-----|-------------|
| `x-amz-content-sha256` header | S3-only requirement; extra header, extra signed surface | Hash goes only into the canonical request |
| `UNSIGNED-PAYLOAD` | S3 feature; the body is JSON and small enough to hash | Real SHA-256 of the body bytes |
| Query-string (presigned) signing | Not applicable to a POST API call | `Authorization` header |
| Signing the session token "after" the signature (`post-sts-header-after` style) | AWS: some services need it in the canonical headers; the page says "You must add this header in the list of CanonicalHeaders" | Sign `x-amz-security-token` |
| A generic `Signer`/`Credentials`/`CredentialsProvider` interface | Rule 0: only two extension points; no second implementation exists | One package-private static method plus a small record or plain strings for key, secret, token |
| `jdk.httpclient.allowRestrictedHeaders` | Global JVM flag to set `Host`; fragile in a library | Derive `host` from the request URI |
| `java.util.Base64.getMimeEncoder()` for attachments | Adds line breaks; JSON needs plain base64 | Let Jackson write `byte[]`, or `Base64.getEncoder()` |
| Parsing the region from `baseUrl` | Breaks for WireMock, FIPS, dual-stack hosts | Explicit `region` option |
| Credential chain, instance roles, profiles | Owner decision: explicit keys only | `accessKeyId`, `secretKey`, optional `sessionToken` in the options map |
| Logging the `Authorization` header, secret, session token or the request body | Project rule: never log secrets or full bodies | Log status and request id only |

## Stack Patterns by Variant

**If the account has a session token (temporary credentials):**
- Add `x-amz-security-token` to the canonical headers, to `SignedHeaders`, and to the request headers.
- Because the AWS page requires it in `CanonicalHeaders` when temporary credentials are used. Expired tokens come back as `ExpiredTokenException` (403): map to auth-required.

**If the consumer needs FIPS, dual-stack or a China endpoint:**
- Use the `baseUrl` override with the right `region`.
- Because only `email.{region}.amazonaws.com` is derived by default, and the docs page lists no China endpoints.

## Version Compatibility

| Package A | Compatible With | Notes |
|-----------|-----------------|-------|
| `java.util.HexFormat` | `maven.compiler.release=17` | API exists from Java 17; javac with `--release 17` accepts it. Do not use `HexFormat` APIs added after 17. |
| `Mac` `HmacSHA256`, `MessageDigest` `SHA-256` | Temurin 17 in CI, JDK 21 locally | Mandatory algorithms in every Java SE implementation. |
| WireMock 3.13.2 | JDK `HttpClient` with `Content-Type: application/json` POST | Same combination as the Graph tests; the JDK sends `Host: 127.0.0.1:{port}` and an `Upgrade: h2c` offer on cleartext, WireMock ignores the upgrade. |
| Jackson 2.23.0 | `byte[]` to base64 | Default behaviour for `byte[]` properties; no module needed. |

## Open items (unverified, for phase discussion or the live test)

- Whether SES v2 wants `ContentId` bare or in angle brackets for `INLINE` attachments (docs silent). Live test.
- Whether "40 MB" is decimal or binary. Use the safe reading until live.
- Whether `MessageRejected` text can contain addresses. Treated as yes by design (message dropped).
- Content of the unsupported-attachment-extensions page (not retrievable here); do not hard-code a list from memory.
- Exact HTTP/2 behaviour of the SES endpoint with the JDK client; expected fine.
- 5-minute clock-skew figure (MEDIUM, from a search summary).
- Whether a non-ASCII display name in `FromEmailAddress` needs RFC 2047 encoding (not documented on the pages read). Check before allowing display names with non-ASCII characters.
- Spec section 2 said the SES hand-signed route "was not verified for this spec"; this research now verifies the call shape, endpoint, signing name and signing procedure, so section 6-style content for SES can be written from this file.

## Sources

- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html (method, path, content type, body syntax, response, error list with status codes) - HIGH
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_Attachment.html, API_Content.html, API_Destination.html (field constraints, UTF-8 charset note, ASCII local part) - HIGH
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html (common error types and HTTP statuses) - HIGH
- https://docs.aws.amazon.com/general/latest/gr/ses.html (endpoint host table, FIPS and dual-stack forms) - HIGH
- https://docs.aws.amazon.com/ses/latest/dg/quotas.html (40 MB v2 message size, 50 recipients, 500 MIME parts, throttling) - HIGH
- https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html (sandbox restrictions) - HIGH
- https://docs.aws.amazon.com/IAM/latest/UserGuide/create-signed-request.html (canonical request, signed headers, session token rule, `x-amz-content-sha256` is S3-only, key derivation, Authorization format) - HIGH
- https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-signing-elements.html (timestamp format, HTTP/2 `:authority` or `Host`) - HIGH
- https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-troubleshooting.html (credential-scope and expiry error messages) - HIGH
- https://smithy.io/2.0/aws/protocols/aws-restjson1-protocol.html (error type header and sanitisation, default content type) - HIGH
- botocore `sesv2/2019-09-27/service-2.json` and aws-sdk-java-v2 `services/sesv2/.../service-2.json` (`signingName: ses`, `endpointPrefix: email`, restJson1, HTTP statuses of the SES exceptions) - HIGH for the model, but not a docs.aws.amazon.com page
- AWS Signature Version 4 test suite, Bazel mirror tag 2.1.0 `third_party/aws-sig-v4-test-suite/` (Apache-2.0, Copyright 2017 Amazon.com), files `get-vanilla`, `post-x-www-form-urlencoded`, `post-sts-token/post-sts-header-before`; canonical AWS docs page unavailable on fetch - MEDIUM for provenance, HIGH for values (independently recomputed, all three signatures match)
- Local experiments on JDK 21: `HttpClient` Host header behaviour (restricted, includes port) against a raw socket; Python-stdlib recomputation of the AWS vectors - HIGH for what ran
- https://docs.aws.amazon.com/ses/latest/dg/mime-types.html and the signature-v4-test-suite docs page: fetched, no usable content - not used

---
*Stack research for: Amazon SES v2 transport with hand-written SigV4 (morimail v0.3.0)*
*Researched: 2026-11-30*
