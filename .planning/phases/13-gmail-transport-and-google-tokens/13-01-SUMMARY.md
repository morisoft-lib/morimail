---
phase: 13-gmail-transport-and-google-tokens
plan: 01
subsystem: gmail-mime
tags: [mime, rfc2047, rfc8187, base64, gitignore, header-injection]

requires:
  - phase: 03-transports-ses
    provides: SesTransport encoded-word splitter (copied, pinned by shared golden rows)
provides:
  - ".gitignore named patterns for Google service-account and OAuth-client key files"
  - "gmail.MimeWriter (package-private): write, encodedWords, checkWritable, base64Length"
  - "test-only strict MimeReader written from the RFCs"
  - "test.EncodedWordCases shared golden rows for the SES and Gmail RFC 2047 encoders"
affects: [13-03 GmailTransport (calls write, checkWritable, base64Length), 13-04 live test]

actuals:
  tokens: 15200   # chars/4 over the added lines of the 7 files, git diff d1a1580..HEAD
  tasks: 3
  commits: 3
plan_head_before: d1a1580ef685186987df984efb8b635d3a2683db
plan_head_after: ec92757c5973a1e2814358e4efab13f6f404edd5
commits: 3

tech-stack:
  added: []
  patterns:
    - "One header writer for every model value: encoded-words or RFC 8187, greedy fold at 76 with CRLF SP"
    - "Entities end with CRLF; a multipart level is written only when it has more than one child"

key-files:
  created:
    - morimail/src/main/java/de/morisoft/morimail/gmail/MimeWriter.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/MimeReader.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/MimeWriterTest.java
    - morimail/src/test/java/de/morisoft/morimail/gmail/MimeSecurityTest.java
    - morimail/src/test/java/de/morisoft/morimail/test/EncodedWordCases.java
  modified:
    - .gitignore
    - morimail/src/test/java/de/morisoft/morimail/ses/SesRequestTest.java

key-decisions:
  - "A body counts as present when it is not blank (same rule as Mail.build); a blank text or HTML is not written as a part"
  - "An empty attachment is a part with headers, the blank line and no body line; the blank line's CRLF is the one before the next boundary, which keeps base64Length(0) = 0 and the length test exact"
  - "checkWritable also refuses an empty content ID, a missing file name and a missing path"

requirements-completed: [MIME-01, MIME-02, MIME-03, MIME-04]

duration: 11min
completed: 2026-12-04
status: complete

coverage:
  - id: D1
    description: "Google key-file patterns in .gitignore, tracked JSON stays tracked"
    verification:
      - kind: other
        ref: "git check-ignore --no-index on five sample names and three tracked paths (output below)"
        status: pass
    human_judgment: false
  - id: D2
    description: "MimeWriter header block, folding, encoded-words and bodies round-trip through the strict reader"
    requirement: MIME-01
    verification:
      - kind: unit
        ref: "morimail/src/test/java/de/morisoft/morimail/gmail/MimeWriterTest.java"
        status: pass
    human_judgment: false
  - id: D3
    description: "Nesting mixed > related > alternative, file-name parameters, exact base64 length"
    requirement: MIME-02
    verification:
      - kind: unit
        ref: "MimeWriterTest#fullCaseNestsMixedRelatedAlternative, #nonAsciiFileNameUsesRfc8187, #base64LengthMatchesTheEncoder, #fileBodyLengthIsBase64Length"
        status: pass
    human_judgment: false
  - id: D4
    description: "RFC 2047 words equal the SES copy's for the shared rows"
    requirement: MIME-03
    verification:
      - kind: unit
        ref: "SesRequestTest#encodedWordsMatchTheSharedCases, MimeWriterTest#encodedWordsMatchTheSharedCases"
        status: pass
    human_judgment: false
  - id: D5
    description: "Hostile values add no header or part; unwritable values refused without the value"
    requirement: MIME-04
    verification:
      - kind: unit
        ref: "morimail/src/test/java/de/morisoft/morimail/gmail/MimeSecurityTest.java"
        status: pass
      - kind: other
        ref: "one-time Python email check on rich, single-part and hostile messages (output below)"
        status: pass
    human_judgment: false
  - id: D6
    description: "How Gmail's own parser treats the written messages (Bcc, inline images, empty attachments)"
    verification: []
    human_judgment: true
    rationale: "Only the owner's live run against Gmail shows it; the Python parser is lenient by default"
---

# Phase 13 Plan 01: Git-ignore Google key files, then write the MIME message Summary

**A hand-written, injection-safe MIME writer for the Gmail transport (RFC 2047 words pinned to the SES encoder, RFC 8187 file names, mixed > related > alternative nesting, exact base64 length), proven against a strict test-only reader and a one-time Python parse, after `.gitignore` made git ignore Google key files in the phase's first commit.**

## Performance

- **Duration:** 11 min
- **Started:** 2026-12-04T18:02Z
- **Completed:** 2026-12-04T18:13Z
- **Tasks:** 3
- **Files:** 7 (5 created, 2 modified)

## Accomplishments

- `.gitignore` ignores five named Google key-file patterns and nothing else; a dropped key file shows in neither `git status` nor `git add -A --dry-run`.
- `MimeWriter.write(MailMessage, Instant)` writes US-ASCII with CRLF only, headers in the fixed order, no Message-ID or Content-Length, every header folded within 76 characters where encoded-words appear.
- `checkWritable` is called first by `write`, so a hand-built message sent without `validate` is refused too; messages name the field and the rule, never the value, and contain no at sign.
- Offline `./mvnw -B -ntp -o -q verify` is green; module test count after the plan: 584 run, 0 failures, 0 errors, 0 skipped (new: 20 `MimeWriterTest`, 19 `MimeSecurityTest`, 1 `SesRequestTest` pin test).

## Task Commits

1. **Task 1: ignore Google key files** - `969d659` (chore)
2. **Task 2 (tracer): header block and body, strict reader, pin tests** - `b327cc3` (feat)
3. **Task 3: attachments, inline images, refusals** - `ec92757` (feat)

The tracer gate (re-run of the tracer `<verify>`) passed before Task 3 started: 12 `MimeWriterTest` tests and 29 `SesRequestTest` tests green.

## Task 1 proof: `.gitignore`

`git check-ignore -v --no-index` (the patterns are lines 50-54 of `.gitignore`):

```
.gitignore:50:*service-account*.json	my-project-service-account.json
.gitignore:51:*service_account*.json	keys/service_account.json
.gitignore:52:client_secret*.json	client_secret_000-example.apps.googleusercontent.com.json
.gitignore:53:*-sa-key*.json	gmail-sa-key.json
.gitignore:54:*-[0-9a-f]{12 times}.json	example-project-0123456789ab.json
.planning/config.json: no match (rc=1)
```

The verify command printed `ignore patterns: ok` (the three tracked paths `.planning/config.json`, `morimail/pom.xml` and the research cache JSON are not ignored).

Scratch-directory proof (five empty files in `./keycheck.XXXXXX`, `keys/` subdirectory included):

```
--- before
 M .gitignore
 M .planning/STATE.md
?? .planning/state.json
--- git status --porcelain --untracked-files=all (files dropped)
 M .gitignore
 M .planning/STATE.md
?? .planning/state.json
--- git add -A --dry-run
add '.gitignore'
add '.planning/STATE.md'
add '.planning/state.json'
--- after removing the scratch directory
 M .gitignore
 M .planning/STATE.md
?? .planning/state.json
```

None of the five files appears; `.planning/state.json` belongs to the orchestrator and was not added.

## Task 3 proof: one-time independent parse check (Python `email`, raw-byte rules of the research script)

Nothing of the check is committed: the script, the `.eml` files and the throwaway `MimeDumpOnce` test lived outside the repository or were deleted before the commit (`git ls-files` for them prints nothing).

1. `rich.eml` (non-ASCII subject and names, text and HTML, inline image, umlaut file name, 60 recipients, 100,000-byte attachment): tree `mixed > [related > [alternative > [text/plain, text/html], image/png <logo>], application/octet-stream]`, header names `Date, MIME-Version, From, To, Cc, Bcc, Reply-To, Subject, Content-Type`, result `OK, no defects`, exit 0.
2. `single.eml` (text only): `text/plain`, header names `Date, MIME-Version, From, To, Subject, Content-Type, Content-Transfer-Encoding`, result `OK, no defects`, exit 0.
3. `hostile.eml` (line break plus `Bcc:` in subject, From and To display names, file name; a delimiter-like line in the HTML): tree `mixed > [alternative > [text/plain, text/html], application/pdf]`, header names `Date, MIME-Version, From, To, Subject, Content-Type` (no `Bcc`; the script was run with `Bcc` as a forbidden header), result `OK, no defects`, exit 0. The printed `Bcc: evil...` lines are the decoded subject and file name text, not headers.
4. `rich.eml` with one CRLF turned into LF: `PROBLEMS: bare CR or LF`, exit 1.
5. `rich.eml` without the closing boundary line: `PROBLEMS: defect CloseBoundaryNotFoundDefect in multipart/mixed`, exit 1.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] One-time check script crashed on the hostile message**
- **Found during:** Task 3 (independent parse check)
- **Issue:** The research script printed `msg['From']` through Python's address class, which refuses a decoded display name that holds CR or LF (`ValueError: address parts cannot contain CR or LF`). The message itself was fine: the header names showed no extra header.
- **Fix:** In the throwaway script only, header printing is wrapped in a `try`, the raw header names are printed, and an optional list of forbidden header names turns an extra `Bcc` header into a problem. The script was not committed; the three good messages print `OK, no defects` and the two broken copies still exit 1.
- **Files modified:** none in the repository
- **Commit:** none

**2. [Rule 1 - Bug] Existing thread-safety Javadoc test rejected `EncodedWordCases.Row`**
- **Found during:** Task 2 (full verify)
- **Issue:** `PublicTypesDocumentThreadSafetyTest` requires the nested public record's Javadoc to state thread safety.
- **Fix:** One sentence added to the `Row` Javadoc.
- **Files modified:** `morimail/src/test/java/de/morisoft/morimail/test/EncodedWordCases.java`
- **Commit:** `b327cc3`

### Choices that differ in detail from the plan text (not behaviour)

- Entities end with their own CRLF and the base64 encoder's missing last CRLF is added in the leaf, so an empty attachment is "headers, blank line, nothing"; the plan's "written length difference equals the sum of base64Length" test holds exactly with this layout.
- The `Date` test uses `MimeReader`'s `header("Date")` equal to `Fri, 4 Dec 2026 09:05:00 +0000`; Python normalises it to `04` in its own print, which is not the writer's output.
- Fold, nesting and 900-character rules are as planned; no deviation from them.

**Total deviations:** 2 auto-fixed (1 Rule 1, 1 Rule 3 in a throwaway script). **Impact:** none on the delivered code.

## Interfaces for Plan 13-03 (package `de.morisoft.morimail.gmail`, all package-private static in `MimeWriter`)

- `byte[] write(MailMessage message, Instant now) throws InvalidMailException` (calls `checkWritable` first; reads attachment files; an unreadable file gives `InvalidMailException("attachment <name> cannot be read")`)
- `void checkWritable(MailMessage message) throws InvalidMailException`
- `long base64Length(long bytes)` (0 for 0; includes the CRLF after every line)
- `List<String> encodedWords(String text)`

## Known Stubs

None.

## Threat Flags

None. No network, auth or schema surface was added; the new surface is the MIME writer, which the plan's threat register already covers (header injection, unwritable values, boundaries, key files in the work tree).

## Issues Encountered

None beyond the two deviations above.

## Next Phase Readiness

Ready for 13-02 (`GoogleCredentials`) and 13-03 (`GmailTransport`, which calls `write(...).length` for the exact size check and `base64Length` on `Files.size` for the cheap pre-read refusal). Open for the live run: Gmail's own handling of the written `Bcc` header, the inline-image nesting, and empty attachments.

## Self-Check: PASSED

- Files exist: `.gitignore` patterns, `MimeWriter.java`, `MimeReader.java`, `MimeWriterTest.java`, `MimeSecurityTest.java`, `EncodedWordCases.java` (all FOUND).
- Commits `969d659`, `b327cc3`, `ec92757` are ancestors of HEAD; `git rev-list --count d1a1580..HEAD` printed 3.
- The commit check from the plan printed `commit check: ok`; acceptance greps: `static (void checkWritable|long base64Length)(` count 2, `estimatedSize` count 0, imports of `ses|graph|entra|google` count 0, `EncodedWordCases.ROWS` in `SesRequestTest` count 1.
- `./mvnw -B -ntp -o -q verify` exits 0 on the final state.
