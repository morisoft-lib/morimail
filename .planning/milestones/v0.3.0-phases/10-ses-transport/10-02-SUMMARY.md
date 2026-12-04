---
phase: 10-ses-transport
plan: 02
subsystem: transport
tags: [ses, sendemail, rfc2047, base64, validate, limits, wiremock]

requires:
  - phase: 10-01
    provides: SesTransport with a signed plain-text SendEmail, SigV4, the built-in ses id
provides:
  - "SesTransport.requestBody: the full SendEmail body (display name, Cc, Bcc, Reply-To, Html and Text, BASE64 ATTACHMENT and INLINE parts)"
  - "SesTransport.fromEmailAddress: bare, plain, quoted or RFC 2047 encoded-words split at code point boundaries"
  - "SesTransport.validate: the six SES limits, with the dated 90-entry blocked-extension list"
affects: [10-03 error table, 10-04 live test and phase gate]

plan_head_before: e53612767be1df62eb280f29d328a050b920a494
plan_head_after: dac87f749d68741feeaad4e579622d9ac8bcd388

actuals:
  tokens: 9500    # chars/4 over the added lines of the two task commits (37,854 chars)
  tasks: 2
  commits: 2      # measured: git rev-list --count e536127..dac87f7

tech-stack:
  added: []
  patterns:
    - "RawContent put as byte[] so Jackson writes plain base64 with no String copy"
    - "validate keeps no state; messages name field, file and limit, never an address"

key-files:
  created:
    - morimail/src/test/java/de/morisoft/morimail/ses/SesValidateTest.java
  modified:
    - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
    - morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java

key-decisions:
  - "A non-ASCII display name is split into encoded-words of at most 45 UTF-8 bytes (72 characters) at code point boundaries and joined by one space (owner decision 2026-11-30)"
  - "Recipients and Reply-To are sent as bare addresses (SESF-02 deferred); the class Javadoc says so"
  - "Message texts: 'attachment <name>: the file name has N characters; SES takes at most 255' (same shape for content type and content ID), so a limit message ends with the limit"
  - "validate order: recipient count, local parts (from, to, cc, bcc, replyTo), then per attachment name length, extension, type length, content ID length, size, then the estimate"

requirements-completed: [SES-03, SES-04, SES-05, SES-06]

coverage:
  - id: D1
    description: "A full mail (display name, To, Cc, Bcc, Reply-To, HTML and text, a file and an inline image) is one SendEmail POST whose JSON equals the documented shape; Authorization recomputes"
    requirement: "SES-03, SES-04, SES-05"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java#fullMailArrivesAsTheDocumentedJson"
        status: pass
    human_judgment: false
  - id: D2
    description: "Display name formatting incl. two-word split without cutting a UTF-8 sequence or surrogate pair; recipients bare; blank bodies left out; umlaut and emoji round trip; bytes 0..255 intact; eight threads times five mails"
    requirement: "SES-03, SES-04, SES-05"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java (28 tests)"
        status: pass
    human_judgment: false
  - id: D3
    description: "Every SES limit rejected by validate at and one past its boundary, no address in any message, no request reaches WireMock through Mailer"
    requirement: "SES-06"
    verification:
      - kind: integration
        ref: "morimail/src/test/java/de/morisoft/morimail/ses/SesValidateTest.java (31 tests)"
        status: pass
    human_judgment: false
  - id: D4
    description: "How mail clients display a split display name, and whether SES counts 40 MB as decimal and its limits in chars or bytes"
    verification: []
    human_judgment: true
    rationale: "Only the owner's live run (Plan 10-04) can show it; no fallback in code"

duration: 30min
completed: 2026-11-30
status: complete
---

# Phase 10 Plan 02: The full SendEmail body and the SES limits Summary

**A mail with display name, Cc, Bcc, Reply-To, HTML and text, BASE64 attachments and an INLINE image is one signed SES v2 SendEmail call, and `validate` rejects every SES limit locally with messages that never name an address.**

## Performance

- **Duration:** about 30 min (approximate; start time not recorded to the second)
- **Tasks:** 2 (both committed)
- **Files:** 1 created, 2 modified (all under the `ses` package)
- **Commits:** 2, measured `e536127..dac87f7`
- **Test count:** morimail went from 422 to 474 tests (+52: `SesRequestTest` 7 to 28 after Task 1 gave 443, `SesValidateTest` +31 gave 474). Sample 71 and morimail-html 179 unchanged. `./mvnw -B -ntp -o verify` on JDK 21: BUILD SUCCESS after each commit.

## Accomplishments

- `requestBody` writes `FromEmailAddress`, `Destination` (To, Cc, Bcc only when non-empty), `ReplyToAddresses` (bare), `Subject`, `Html` and `Text` (blank ones left out, each Charset UTF-8) and `Attachments` in builder order. Every part is BASE64 with `RawContent` put as `byte[]`; a content ID gives `INLINE` plus the bare `ContentId`, otherwise `ATTACHMENT`. The same bytes are signed and posted.
- `fromEmailAddress` follows the table: bare address, `Name <address>` for atext and space, a quoted string with backslash escapes for other printable ASCII, and for any other char `=?UTF-8?B?...?=` words of at most 45 UTF-8 bytes. 30 times ä gives words of 72 and 36 characters; 21 times ä plus emoji plus x gives 68 and 20 with the emoji whole. The test decodes each word with a REPORT-mode UTF-8 decoder.
- `validate` has the six limits (50 recipients, 255 file name, 78 content type and content ID, blocked extension, 40,000,000 bytes estimate) and the ASCII local-part rule. Boundaries are tested at and one past each; the estimate boundary uses a sparse 29,987,709-byte file with text `abcd` (passes at exactly 40,000,000) and `abcde` (fails at 40,000,001).
- Eight threads sending five mails each through one `Mailer`: 40 requests, every Authorization recomputes, every `RawContent` decodes to the sent bytes.

## AWS documentation fetch

**Task 1 step 1, 2026-11-30, `curl`, all HTTP 200:** `API_SendEmail` (38,014 bytes), `API_EmailContent`, `API_Message`, `API_Body`, `API_Content`, `API_Destination`, `API_Attachment` under `https://docs.aws.amazon.com/ses/latest/APIReference-V2/`, and `https://docs.aws.amazon.com/ses/latest/dg/attachments.html` (30,729 bytes). The keys of 10-RESEARCH Pattern 4 are all present: Destination has `ToAddresses`, `CcAddresses`, `BccAddresses`; Attachment has `FileName`, `ContentType`, `ContentDisposition`, `ContentId`, `ContentTransferEncoding`, `RawContent`; Message has `Subject`, `Body`, `Attachments`.

**Task 2 step 1, 2026-11-30:** `https://docs.aws.amazon.com/ses/latest/dg/quotas.html` (HTTP 200) states "40 MB per message (after base64 encoding)" and "50 recipients per message", where a recipient is any To, CC or BCC address.

Blocked-extension live check: https://docs.aws.amazon.com/ses/latest/dg/attachments.html, 2026-11-30, 90 entries, equal to BLOCKED_EXTENSIONS

The offline extension gate printed `extension gate: ok (90 entries)`. The page list was also identical to the 90 entries in 10-RESEARCH.md. The constant is in page order (row order of the extracted `<p>.ext</p>` entries), which differs from the research copy's order; the set is the same.

### Differences from the AWS documentation

None. All pages match 10-RESEARCH.md, so 10-04 has nothing to copy into `docs/architecture.md` from this plan.

## Task Commits

1. **Task 1: send the full SendEmail body** - `c682d70` (feat)
2. **Task 2: check the SES limits in validate** - `dac87f7` (feat)

TDD evidence: Task 1 red was a compile failure of `SesRequestTest` (no `fromEmailAddress`), green on the first run after the implementation (28 of 28). Task 2 red was a compile failure of `SesValidateTest` (no `BLOCKED_EXTENSIONS`, no `base64Size`), green on the first run (31 of 31).

## Deviations from Plan

None - plan executed as written. Minor choices inside the plan's discretion:

- The failing-limit message texts for file name, content type and content ID are `attachment <name>: the file name has N characters; SES takes at most 255` (and the same shape for the other two), which satisfies the plan's "starts with attachment and the file name, ends with SES takes at most N".
- The plan's commit-gate address regex flags `anna@bücher.example.org` in `SesValidateTest` (the regex stops at the non-ASCII letter). It is an example.org address that the plan itself prescribes; not a hygiene finding.
- The plan ledger (protocol 0c) was not created; `plan_head_before` is the HEAD at plan start (`e536127`, recorded from the start git log), and `commits` is measured from it.

## Known Stubs

None. `SesTransport.failure` still maps every non-2xx answer to `PermanentMailException("SES SendEmail failed: HTTP <status>")` until 10-03 Task 1 adds the error table (SES-07); this is the hook named in the 10-01 summary, not a new stub.

## Threat Flags

None beyond the plan's threat model. T-10-08 (no address in validate messages) is asserted by every failing `SesValidateTest` case (`doesNotContain("@")`, plus the non-ASCII name check). T-10-09: the encoded-words are base64 and never hold CR or LF (asserted). T-10-10: the list was compared with the live page once and the offline gate keeps every dated entry in place.

## Open for the live run (10-04)

- A5 and A4: how SES and mail clients show the umlaut subject (`Charset: UTF-8`) and a split display name.
- Whether AWS counts 40 MB as decimal and file name, content type and content ID lengths in chars or bytes (this plan counts Java chars and 40,000,000 bytes, optimistic by about 2.6 percent for MIME line breaks).

## Self-Check: PASSED

- Created and modified files exist: `SesTransport.java`, `SesRequestTest.java`, `SesValidateTest.java`.
- Commits `c682d70` and `dac87f7` are ancestors of `HEAD`; both carry the maintainer identity and the Co-Authored-By trailer.
