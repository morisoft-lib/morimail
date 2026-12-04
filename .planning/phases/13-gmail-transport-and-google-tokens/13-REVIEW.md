---
phase: 13-gmail-transport-and-google-tokens
reviewed: 2026-12-04T20:50:00Z
depth: standard
files_reviewed: 25
files_reviewed_list:
  - .env.sample
  - .gitignore
  - docs/architecture.md
  - morimail/src/main/java/de/morisoft/morimail/BuiltInTransports.java
  - morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransport.java
  - morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransportProvider.java
  - morimail/src/main/java/de/morisoft/morimail/gmail/MimeWriter.java
  - morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java
  - morimail/src/test/java/de/morisoft/morimail/ImportRulesTest.java
  - morimail/src/test/java/de/morisoft/morimail/LiveGmailTest.java
  - morimail/src/test/java/de/morisoft/morimail/SendThroughGmailTest.java
  - morimail/src/test/java/de/morisoft/morimail/TransportRegistryTest.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/GmailAccountTest.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/GmailErrorMappingTest.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/GmailRequestTest.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/GmailValidateTest.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/MimeReader.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/MimeSecurityTest.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/MimeWriterTest.java
  - morimail/src/test/java/de/morisoft/morimail/gmail/StubTokenProvider.java
  - morimail/src/test/java/de/morisoft/morimail/google/GoogleCredentialsTest.java
  - morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenCacheTest.java
  - morimail/src/test/java/de/morisoft/morimail/google/GoogleTokenErrorsTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java
  - morimail/src/test/java/de/morisoft/morimail/test/EncodedWordCases.java
findings:
  critical: 0
  warning: 1
  info: 4
  total: 5
  necessity: 1
status: issues_found
---

# Phase 13: Code Review Report

**Reviewed:** 2026-12-04T20:50:00Z
**Depth:** standard
**Files Reviewed:** 25
**Status:** issues_found

## Summary

Reviewed the Gmail transport, the MIME writer, the Google token provider, the registry wiring, the live test, the unit tests, `.env.sample`, `.gitignore` and the architecture notes. I also ran the 221 phase-13 unit tests offline (`./mvnw -o -pl morimail test -Dtest=...`); all pass. `necessity-review.md` was read, and one necessity finding is recorded (IN-04).

The implementation is in good shape. I tried to break these areas and could not:

- **Header injection.** CR/LF in a subject, display name, file name, content type or content ID cannot add a header or a part. Every non-printable value is encoded or refused, the multipart boundary cannot occur inside a base64 body, and no recipient address is written outside the header writer.
- **Folding.** Lines stay at 76 characters or fewer, and the encoded-word and RFC 8187 paths are consistent. The independent `MimeReader` agrees.
- **Secrets in messages.** No failure message holds a token, assertion, secret or server free text. `error_description` and `error.message` are never read.
- **Token handling.** The token is checked as a header value before use. Redirects are never followed, and the single 401 retry reuses the same bytes.
- **Concurrency.** The cache lock gives one request per expiry and handles two threads that reject the same token.
- **Secrets in the repository.** `.env.sample` and the fixtures hold no real values, and the `.gitignore` additions cover Google key files.

What I found: one inconsistency between the two hardened URL checks that lets an unchecked exception escape the `TokenProvider` contract (WR-01), and four low-severity items.

## Warnings

### WR-01: `GoogleCredentials.tokenEndpoint` validates less than the sibling `baseUrl` check; a bad port escapes as an unchecked exception at send time

**File:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java:262-286`
**Issue:** `GmailTransportProvider.secureOrLoopback` (`GmailTransportProvider.java:100-112`) refuses a port of 0 or above 65535, a query, a fragment and user info. Its Javadoc explains why: "the HTTP client would throw an unchecked exception on the first send". `GoogleCredentials.secureOrLoopback` only checks host and scheme. I ran the JDK `HttpClient` against such URIs (JDK 21):

- `https://localhost:99999/token` passes `tokenEndpoint(...)`. The send then throws `IllegalArgumentException: port out of range:99999`.
- `https://localhost:0/token` passes the check. The send fails with `ConnectException`, so it surfaces as a `TransientMailException`. That tells the consumer to retry something that can never work.
- `https://user:p@host/token` passes the check. The refresh token and client secret then travel to a URI whose user info the library silently ignores.

The `IllegalArgumentException` comes out of `accessToken()` and `freshAccessToken()` and therefore out of `Mailer.send(...)`. Both methods declare only `MailException`. It also shows up at the first send rather than at configuration time. `GoogleCredentialsTest.tokenEndpointAcceptsHttpsAndLoopbackOnly` has no port, query, fragment or user-info rows, which is why it went unnoticed. The `tokenEndpoint` Javadoc promises to refuse "an endpoint that is not an absolute https URI", so the user-info case is a gap in that promise too.
**Fix:** Apply the same rule as the Gmail provider. Keep a copy in `google`, since the packages must not import each other. Add the matching test rows.
```java
private static boolean secureOrLoopback(URI uri) {
    String host = uri.getHost();
    int port = uri.getPort();
    if (host == null || port == 0 || port > 65535 || uri.getRawQuery() != null
            || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
        return false;
    }
    if ("https".equalsIgnoreCase(uri.getScheme())) {
        return true;
    }
    return "http".equalsIgnoreCase(uri.getScheme())
            && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]"));
}
```
Test rows to add: `https://example.com:70000/token`, `https://example.com:0/token`, `https://u@example.com/token`, `https://example.com/token?a=b` and `https://example.com/token#f`. All must give `IllegalArgumentException` with the existing message.

## Info

### IN-01: Token endpoint status mapping sends every non-2xx, non-429/5xx answer, and every unusable 2xx, to auth-required

**File:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java:379-399`
**Issue:** A 408, a 404 from a wrong endpoint, a 3xx (redirects are not followed) or a 2xx with an unparsable body, such as a proxy or captive-portal page, all become `AuthRequiredException` with the hint "check the credentials and the consent". The consumer is then told to fix credentials when the cause is a proxy or a wrong URL. `GmailTransport` maps the same 408 and 3xx to permanent. This copies the existing Entra behaviour (`EntraClientCredentials.java:353`) and the tests pin it (`otherStatusesAreAuthRequired`, `anUnusableSuccessIsAuthRequired`), so it is a deliberate choice. The project's core value is a clear error category, so it is worth a second look.
**Fix:** Judgment call. If kept, say so in the `accessToken` Javadoc ("any answer that is not a success, 429 or 5xx is auth-required"). Otherwise map 2xx-without-token and 408 to transient.

### IN-02: `expires_in` range guard is bypassed by integers larger than `long`

**File:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java:418-425`
**Issue:** `MAX_EXPIRES_IN_SECONDS` exists to reject absurd lifetimes. I ran Jackson 2.23.0 on `{"expires_in":18446744073709551617}`. It gives a `BigIntegerNode` with `isNumber() == true` and `asLong() == 1` (silent wrap). The guard never fires for such a value, and a wrapped value could land in the accepted range. The effect today is harmless: the token is used once and then refetched. The input comes from Google over TLS, so this is low risk. The check is still incomplete for what it claims to do.
**Fix:**
```java
if (node != null && node.isIntegralNumber() && node.canConvertToLong()) {
    long seconds = node.asLong();
    return seconds > MAX_EXPIRES_IN_SECONDS ? -1 : seconds;
}
return node != null && node.isNumber() ? -1 : 0;
```
Note that the failure message for an out-of-range value says "without access_token and expires_in" although `expires_in` was present. A separate "expires_in is out of range" text would be more accurate, but the tests pin the current one.

### IN-03: `validate` puts the raw attachment file name and the I/O cause into `InvalidMailException`, unlike the MIME writer

**File:** `morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransport.java:116-119` (compare `MimeWriter.java:229-235`)
**Issue:** `MimeWriter.filePart` deliberately attaches no cause to its "cannot be read" exception, so a path never travels with the exception. `GmailTransport.validate` attaches the `IOException` (`new InvalidMailException(..., e)`). For a missing file that is a `NoSuchFileException` whose message is the absolute path. Both messages also embed `attachment.filename()` unchecked. A file name with CR/LF or other control characters, which `checkAttachment` accepts, goes into the exception message and from there into the consumer's logs (log forging). The Javadoc of `validate` says the messages "name the field and the limit, never an address", which a file name such as `anna@example.org.pdf` breaks.
**Fix:** Drop the cause in `validate`, as in `MimeWriter`. Consider naming the attachment by index (`attachments[i]`), the way `checkAttachment` does, instead of by file name.

### IN-04: Necessity (phantom requirement): the 998-character subject limit guards a state the writer cannot produce

**File:** `morimail/src/main/java/de/morisoft/morimail/gmail/GmailTransport.java:62-63, 109-112`
**Category:** necessity
**Issue:** `MAX_SUBJECT` is documented as "the longest line RFC 5322 allows". The writer never produces such a line. `MimeWriter.subjectTokens` and `fold` keep every header line at 76 characters or fewer, and a longer subject becomes folded encoded-words. `MimeWriterTest.oneVeryLongWordSubjectIsEncoded` asserts exactly that for a 998-character subject. The user-facing message "Gmail takes at most 998" states a Gmail rule that no Google page the docs cite supports. `docs/architecture.md` lists no source for it, and `13-CONTEXT.md:59` records it as a decision, not a documented Gmail limit. A longer subject is refused as permanent with no real constraint behind it. This rests on judgment, because the owner chose the limit, so it is Info.
**Fix:** Either drop the limit and the message, or keep it as an owner-chosen guard and reword the message so it does not claim a Gmail rule ("the subject has more than 998 characters; this library refuses longer subjects"). Record the reason in `docs/architecture.md`.

---

_Reviewed: 2026-12-04T20:50:00Z_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
