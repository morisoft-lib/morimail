---
phase: 12-ses-docs
reviewed: 2026-12-02T00:00:00Z
depth: standard
files_reviewed: 3
files_reviewed_list:
  - docs/architecture.md
  - docs/ses-setup.md
  - docs/spec.md
findings:
  critical: 0
  warning: 0
  info: 2
  total: 2
  necessity: 0
status: issues_found
---

# Phase 12: Code Review Report (incremental re-review)

**Reviewed:** 2026-12-02T00:00:00Z
**Depth:** standard
**Files Reviewed:** 3
**Status:** issues_found

## Summary

This re-review covers `git diff 08048a2 HEAD -- docs/` and checks the three docs against the code: `SesTransport.java`, `SesTransportProvider.java`, `AccountFile.java`, `SerialMail.java` and `SendCommand.java`. Necessity assessment was not applicable to documentation. The depth is standard and no external reviewer evidence or structural findings were supplied.

**Docs against code, all agree:**

- **`baseUrl` rules.** The rules in spec 10.5 (Options) and in the architecture A8 bullet match `SesTransportProvider.secureOrLoopback`. That covers port 1 to 65535 when given (`port == 0 || port > 65535` is refused), the path limited to `[A-Za-z0-9._~/-]`, no `//` and no `.` or `..` segment, no percent sign (outside the set), no query, fragment or user info, and http for `localhost`, `127.0.0.1` and `[::1]` only. The `SesAccountTest` cases cover each rule. A8 also matches `SesTransport.endpointOf` (default port stripped, trailing slash dropped).
- **SES account file.** Spec 8.1, spec 8.3 step 1, the architecture 8.1 rows and `ses-setup.md` step 8 match `AccountFile`. `transport` defaults to `graph` when blank or absent. For `ses`, `account.id`, `from`, `region`, `accessKeyId` and `secretAccessKeyEnv` are required, and `sessionTokenEnv` is optional. The "names an environment variable, it does not hold the ... itself" hint is in `SerialMail.unsetVariable`, which covers both SES keys, with "secret" for `secretAccessKeyEnv` and "session token" for `sessionTokenEnv`. A present but unset `sessionTokenEnv` is an `account:` pre-flight problem with exit 2.
- **Behaviour claims in `ses-setup.md`.** These hold: the dry run builds no `Mailer` (`!dryRun`) and ends with `dry run: N mails written to ...`; 30 s default wait times 3 retries (`MAX_ATTEMPTS = 4`) gives 90 s per row; `--rate 60` gives 1 s spacing; `AccessDeniedException` is `SenderRejectedException` (exit 3); `MessageRejected` is permanent (exit 1). The example campaign has the header `email,firstName,city,topic` and five rows, and the `dev-account-ses.properties` and `.env.sample` variables exist.
- **Error-type source order.** Spec 10.5 and the architecture "Error mapping" now match `SesTransport.errorType`. A blank or missing source (also a non-textual `__type`) falls through, and a non-blank invalid one gives no type without trying the next.
- **Public-repo hygiene.** I found no real address, key, tenant ID or internal host name. Only the AWS documented example account and key ID, `example.com`, `example.org` and zero GUIDs appear.

**Prior findings, verified in the current files:**

| ID | Disposition | Verified |
|----|-------------|----------|
| WR-01 | fixed | Spec 8.1 documents `transport` and the SES keys. Spec 8.3 step 1 no longer says "token provider" unconditionally. Architecture 8.1 says "three" development files and covers the SES keys. |
| WR-02 | accepted (README written for 0.3.0 ahead of the release) | `README.md` is outside this scope. The disposition stands. |
| WR-03 | fixed | Spec 10.5 and the architecture "Error mapping" paragraph state the non-fall-through rule, as the code does. |
| IN-01 | fixed | `ses-setup.md` step 8 guards with `test ! -e` and explains the nesting. |
| IN-02 | fixed | The comma is back in spec section 4. |
| IN-03 | fixed for the SES section | "Plans 10-01 to 10-03", "SES-07" and "D-02" are gone, but see IN-01 below. The same kind of ID survives in two other rows. |
| IN-04 | fixed | The `AccountFile` Javadoc now says that keys of the other transport are not used but their `${NAME}` references are still expanded. This agrees with `ses-setup.md` step 8. |

Two documentation defects remain, both Info.

## Info

### IN-01: Unexplained internal IDs remain in docs/architecture.md after the IN-03 sweep

**File:** `docs/architecture.md:38` and `docs/architecture.md:42`
**Issue:** The project rule is that docs avoid unexplained internal IDs, and IN-03 of the previous review removed them from the SES section and from one row (the "D-02" in §10.3). Two more rows were left:

- Line 42 (the §10.4 and §12 `morimail-html` row) ends with "Owner decision of 2026-11-23 (gap G-07-2)". `G-07-2` is a planning gap ID that a reader of the public repository cannot resolve.
- Line 38 (the §10.1 row) says "One run answers the STOP report items". "STOP report" is a project checkpoint term (the checkpoint rule in the project instructions) that the page never explains.

**Fix:** Replace the IDs with plain words, as the earlier fixes did. For line 42, change "(gap G-07-2)" to "(the owner's decision of 2026-11-23 on the helper's dependency scope)" or drop the parenthesis, since the date is already given. For line 38, change "answers the STOP report items" to "answers the open questions of the live test".

### IN-02: The `baseUrl` rule list in A8 attaches one reason to rules with other reasons, and "no empty segments" is not literal

**File:** `docs/architecture.md:56`; `docs/spec.md:441`
**Issue:** After the Phase 10 fixes the A8 sentence is one long list ending "...because the send path is appended to the text and signed". That reason fits the query, fragment, user info and path rules. It does not fit the port rule. The code comment in `SesTransportProvider.secureOrLoopback` gives a different reason for it: the JDK `HttpClient` throws an unchecked exception on the first send for a port outside 1 to 65535. The rule "no empty segments" is also not literal. The code accepts one trailing slash (`https://example.org/a/`, an empty last segment) and drops it in `SesTransport.endpointOf`. It refuses only `//`. A reader who tries `https://host/prefix/` after reading "no empty segments" gets a different result than the text implies.
**Fix:** In `docs/architecture.md` A8, split the sentence so each rule carries its own reason: the port range is refused at account build because the JDK client would otherwise fail on the first send, and the path, query, fragment and user-info rules exist because the signed path must equal the path on the wire. In both files, say "no `//` and no `.` or `..` segment; one trailing slash is dropped" in place of "no empty and no `.` or `..` segments".

---

_Reviewed: 2026-12-02T00:00:00Z_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
