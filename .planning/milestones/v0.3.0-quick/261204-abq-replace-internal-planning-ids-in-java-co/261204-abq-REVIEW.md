---
phase: 261204-abq-replace-internal-planning-ids-in-java-co
reviewed: 2026-12-04T00:00:00Z
depth: quick
files_reviewed: 13
files_reviewed_list:
  - .github/workflows/ci.yml
  - docs/architecture.md
  - morimail-html/pom.xml
  - morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesDataUriTest.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesTest.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/Campaign.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
  - morimail/src/test/java/de/morisoft/morimail/MailBuilderTest.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java
findings:
  critical: 0
  warning: 1
  info: 2
  total: 3
status: issues_found
---

# Quick Task 261204-abq: Code Review Report

**Reviewed:** 2026-12-04
**Depth:** quick (diff `71ba94a..4f523fd`, read against surrounding code and `docs/spec.md`)
**Files Reviewed:** 13
**Status:** issues_found

## Summary

The four checks asked for:

1. **Wording accuracy.** Every reworded comment I could test against the code or the spec is correct, with one exception (WR-01).
   - `SCHEME` does match one or more characters, and a non-`file`, non-remote, non-`data` scheme `continue`s, so the value stays unchanged. This matches the new `HtmlImages` comment about a drive letter such as `C:` (lines 136-137, 367-374).
   - The "spec 10.5" references in `SesTransport` exist: spec section 10.5 has an "Error mapping" part that gives 401/403 as `AuthRequiredException` (spec line 510).
   - "spec 10.3" in `SendCommand` is right: spec 10.3 says dry-run rewrites `cid:` in the dry-run output only.
   - The owner exception date "2026-11-30" in `SigV4Test` matches ROADMAP line 65.
   - The `Campaign` and `HtmlImages` comments keep their original meaning once the IDs are removed.
2. **Comments only.** Confirmed. Filtering the diff for lines that are not comments, Javadoc or XML comments leaves only Markdown table text in `docs/architecture.md`. No code, POM dependency, workflow step or test logic changed.
3. **Javadoc.** The Javadoc edits only change prose. `{@code curl --aws-sigv4}`, `{@code ...}` and the class-level blocks stay balanced, and no tag was added or removed. The new text introduces no `<`, `>` or `&` characters. I did not run `javadoc`.
4. **Secrets and identity.** No secret, address, host, tenant ID or customer name was introduced. The added lines have no real addresses, hosts or tokens. The only credential-like text is the existing public AWS test data in `SigV4Test`, and the comment correctly restates that exception.

## Warnings

### WR-01: architecture.md timeouts row cites spec sections that do not mention timeouts

**File:** `docs/architecture.md:29` (the table row that was `G1 (timeouts)`)
**Issue:** The first column of "Deviations from the spec" now reads `§6 and §7 (timeouts)`. Spec section 6 (Graph transport, lines 210-250) and section 7 (Entra token client, lines 251-281) say nothing about connect or request timeouts. The only timeout statements in the spec are in 10.5 (SES, line 443), in section 12 (the HTML image download, line 580) and in the section 8.3 retry wait (line 336). A reader who follows the reference finds no requirement that is being deviated from. The old label `G1` was opaque, and the replacement is precise-looking but wrong. This is the one place in the change where new wording is less accurate than the code it describes.
**Fix:** Name what the spec actually says, for example:
```markdown
| §6 and §7 (silent on timeouts) | The connect timeout (10 s) and request timeout (30 s) are fixed private constants in `entra` and `graph`. No option sets them. | The spec fixes them only for SES (§10.5). Rule 0: no option; they can become settable later without a break. |
```
Or drop the row if it is not a deviation. If you keep it, make the first column say the spec has no rule.

## Info

### IN-01: A few planning references remain outside this task's file set

**File:** `pom.xml:86`
**Issue:** The comment `(WireMock: Phase 3, picocli: Phase 2)` still names internal phase numbers. `docs/architecture.md` lines 48-103 also keep the `A1` to `A8` labels, which line 48 explains in plain words. These are outside the 13 files changed, so this is not a defect of the task. It matters only if the goal is "no planning IDs anywhere in the public tree".
**Fix:** Reword the `pom.xml` comment to "WireMock: first used by the Graph transport tests, picocli: by the sample". Leave the `A1` to `A8` labels if line 48 is the intended explanation.

### IN-02: Awkward line wrap in the SesEndToEndTest Javadoc

**File:** `morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java:39-41`
**Issue:** After the ID was removed, the comment reads "...with WireMock as\n * SES." The `SES.` is stranded on its own line. Javadoc is valid and meaning is unchanged. This is cosmetic.
**Fix:** Re-flow it to one line: `/** The sample sends the example campaign through an SES account, with WireMock as SES. */`

---

_Reviewed: 2026-12-04_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: quick_
