---
phase: 13-gmail-transport-and-google-tokens
reviewed: 2026-12-05T00:00:00Z
depth: standard
files_reviewed: 2
files_reviewed_list:
  - morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java
  - morimail/src/test/java/de/morisoft/morimail/google/GoogleCredentialsTest.java
findings:
  critical: 0
  warning: 0
  info: 3
  total: 3
  necessity: 0
status: issues_found
---

# Phase 13: Code Review Report (incremental re-review)

**Reviewed:** 2026-12-05
**Depth:** standard
**Files Reviewed:** 2
**Status:** issues_found

## Summary

Incremental re-review of the two files after the WR-01 fix (8c2f2c8, `tokenEndpoint` validation). The scope is `git diff 07f9747 HEAD` for both files, plus a full read of `GoogleCredentials.java`. Earlier findings that concern other files (IN-03, IN-04 of the 25-file review) are out of scope here and keep their recorded disposition.

**The WR-01 fix is correct and complete.** I checked it against the JDK, not only by reading it:

- `https://example.com:70000/t` parses with host `example.com` and port 70000. The new `port > 65535` check refuses it. `HttpClient.send` on that URI throws `IllegalArgumentException: port out of range:70000`, so the problem WR-01 described is real and is now caught at construction.
- Port 0 is refused. A send to port 0 gives a `ConnectException`, which is not unchecked (see IN-05).
- Ports that overflow `int` (`:99999999999`) and negative ports (`:-5`) make `URI` fall back to a registry authority. `getHost()` is `null` there, so the existing `host == null` check refuses them.
- `getRawQuery`, `getRawFragment` and `getRawUserInfo` return `""`, not `null`, for a bare `?`, `#` or `@`. The `!= null` tests therefore refuse the empty forms as well. This is the right choice of `getRaw*` accessor and `!= null` test.
- A missing port (`-1`) passes, as intended. `http://[::1]:8080/t` yields host `[::1]`, so the loopback check still works.
- The check matches `GmailTransportProvider.secureOrLoopback` line for line, so the two sibling validators agree.
- `GoogleCredentialsTest` passes (`./mvnw -o -pl morimail test -Dtest=GoogleCredentialsTest`). `junit-jupiter-params` comes in through the `junit-jupiter` aggregator already declared in `morimail/pom.xml`, so no new dependency is needed.

No bugs or security problems turned up in the rest of the file. Redirects are off, the secret goes only to a validated endpoint, error text is limited to a fixed hint list, and the token cache is lock-guarded. Three Info items remain.

## Info

### IN-02: `expires_in` range guard is bypassed by integers larger than `long`

**File:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java:426-433`
**Issue:** Still open from the earlier review. `expiresIn` calls `node.asLong()` and then compares with `MAX_EXPIRES_IN_SECONDS`. For a JSON integer that does not fit in a `long`, Jackson reads a `BigIntegerNode`, and `asLong()` truncates it with `longValue()`. A value such as 2^64 + 3600 becomes 3600 and passes the guard. A real Google endpoint will not send this. The guard exists to reject absurd values, and this input slips through it.
**Fix:**
```java
if (node != null && node.isIntegralNumber() && node.canConvertToLong()) {
    long seconds = node.asLong();
    return seconds > MAX_EXPIRES_IN_SECONDS ? -1 : seconds;
}
return node != null && node.isNumber() ? -1 : 0;
```

### IN-01: Token endpoint status mapping sends every non-2xx, non-429/5xx answer, and every unusable 2xx, to auth-required

**File:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java:385-407`
**Issue:** Still open from the earlier review. A 3xx (redirects are off), a 404 from a mistyped test endpoint, or a 2xx with a malformed body all become `AuthRequiredException`, whose hint text points at credentials and consent. The status code is in the message, so the cause can still be diagnosed. This is a judgment call about the error taxonomy, not a defect. Leave it unless the owner wants a sharper split after the live test.
**Fix:** None needed now. If wanted, map `status >= 300 && status < 400` and a non-JSON 2xx body to `MailException` or a permanent category with a message that names the endpoint.

### IN-05: The comment on port 0 overstates the failure

**File:** `morimail/src/main/java/de/morisoft/morimail/google/GoogleCredentials.java:278-280` (the same sentence is in `GmailTransportProvider.java:96-98`)
**Issue:** The Javadoc says a port outside 1 to 65535 is refused "because the HTTP client would throw an unchecked exception on the first send." That holds for ports above 65535 (`IllegalArgumentException`). Port 0 does not throw an unchecked exception. I ran `HttpClient.send` against `http://localhost:0/t` and got a `ConnectException`, which would become a `TransientMailException` that retries forever. Refusing port 0 is still right, since it can never connect, but the stated reason is only half true.
**Fix:** Reword to "A port outside 1 to 65535 can never work: above 65535 the HTTP client throws an unchecked exception on the first send, and 0 can never connect." Optionally add `"https://example.com:65536/token"` to the `@ValueSource`, to pin the first value above the range.

---

_Reviewed: 2026-12-05_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
