---
phase: quick-261204-abq
plan: 01
type: execute
wave: 1
depends_on: []
files_modified:
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java
  - morimail/src/test/java/de/morisoft/morimail/MailBuilderTest.java
  - docs/architecture.md
  - morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesTest.java
  - morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesDataUriTest.java
  - morimail-html/pom.xml
  - .github/workflows/ci.yml
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/Campaign.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java
  - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java
  - .planning/phases/12-ses-docs/12-REVIEW-DISPOSITION.md
autonomous: true
requirements: [IN-01]   # phase 12 re-review finding IN-01: internal planning IDs in public source comments, deferred on 2026-12-04 to this repo-wide quick task

estimate:
  tokens: 35000             # plan 11k + targeted reads 6k (only the lines in the replacement map) + 35 small edits 6k + three builds 3k + gates 3k + four commits 2k + SUMMARY 3k + slack 1k
  raw_tokens: 35000         # factor 1: estimate-calibration has 0 samples
  tasks: 3
  confidence: low

must_haves:
  truths:
    - "No internal planning ID is left in any tracked .java file, README.md, docs/*.md, morimail-html/pom.xml or .github/workflows/ci.yml. Two greps prove it: the ID-pattern grep (29 matching lines at 71ba94a) and the Java single-letter-label grep (11 matching lines at 71ba94a) both print nothing"
    - "Spec references stay as they are (spec 10.3, spec 10.5, the section-sign references in docs/architecture.md). docs/architecture.md keeps its A1 to A8 labels: the page defines them itself, and the phase 12 review fix kept them for that reason. Its two table rows lose only CORE-02 and G1"
    - "Where an ID carried meaning, the comment now states the rule in plain words. HtmlImages says a one-letter scheme such as C: counts as an unknown scheme and the value stays unchanged. The SesTransport.failure Javadoc says 401 and 403 being auth-required is an owner decision of 2026-12-01, an exception to the any-other-4xx-is-permanent rule, and points to spec 10.5. SigV4Test says the owner allowed the AWS test values in that class only (2026-11-30)"
    - "Comments only: every line changed since 71ba94a in a .java file, morimail-html/pom.xml or .github/workflows/ci.yml is a comment line, and exactly 13 files outside .planning/ change. No code, test logic or behaviour changes"
    - "./mvnw -B -ntp -o verify and the release build with Javadoc (-Prelease verify -Dgpg.skip -pl morimail,morimail-html -am, offline) are both green on the final committed state. Every commit since 71ba94a is authored and committed as Stephan Wald <stephan@morisoft.de>. Nothing is pushed, tagged or published"
    - "The phase 12 review ledger marks IN-01 as fixed, naming this quick task and its three source commits"
  artifacts:
    - path: "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
      provides: "error-table comment pointing to spec 10.5; failure() Javadoc stating the 401/403 owner decision in plain words"
      contains: "an exception to the rule that any other 4xx is permanent; see spec 10.5"
    - path: "morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java"
      provides: "class Javadoc stating the owner's exception for the AWS test values without a ROADMAP reference"
      contains: "The owner allowed these values in this class only"
    - path: "morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java"
      provides: "SCHEME comment stating the unknown-scheme rule; 15 other comments without decision, pitfall or review IDs"
      contains: "counts as an unknown scheme and the value stays unchanged"
    - path: "docs/architecture.md"
      provides: "deviation table without CORE-02 and G1; A1 to A8 labels unchanged"
      contains: "| §6 and §7 (timeouts) |"
    - path: ".planning/phases/12-ses-docs/12-REVIEW-DISPOSITION.md"
      provides: "IN-01 row closed as fixed by this quick task"
      contains: "261204-abq"
  key_links:
    - from: "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
      to: "docs/spec.md"
      via: "the error-table comment and the failure() Javadoc point to spec 10.5 (Milestone 7: Amazon SES transport), where the error table and the 401/403 rule live"
      pattern: "spec 10\\.5"
    - from: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java"
      to: "docs/spec.md"
      via: "the dry-run comment keeps its spec 10.3 reference (inline images) after losing CLI-17"
      pattern: "\\(spec 10\\.3\\)"
---

<objective>
Replace the internal planning IDs in the public repo's comments and Javadoc with plain wording. These are decision IDs (D-NN), requirement IDs (CLI-NN, SES-NN, CORE-NN, REPO-NN), review IDs (WR-NN), research labels (A1, P6, P9, "research Pattern 3", "research Stall3") and ROADMAP or research-file references. The repo is public, and its readers cannot look anything up in `.planning/`, so an ID that names a rule is replaced by the rule in a few words, and any other ID is dropped. Spec section references stay, because readers can look them up in docs/spec.md.

Purpose: close phase 12 re-review finding IN-01 (planning IDs in public source comments), which was deferred to one repo-wide quick task.

Output: three source commits on `main` (core and docs; morimail-html and CI; sample) and one ledger commit. All of it is comment text, and the offline build and the release Javadoc build stay green. Size: quick task.
</objective>

<execution_context>
@~/.claude-shared/dot-claude/gsd-core/workflows/execute-plan.md
@~/.claude-shared/dot-claude/gsd-core/templates/summary.md
</execution_context>

<context>
@.planning/STATE.md
@CLAUDE.md
@.claude/CLAUDE.md

Facts established while planning (HEAD 71ba94a). Each is marked as observed by running or derived by reading:
- Real hits (observed, by grep plus reading each line): 35 occurrences on 29 lines in 13 files. That is 10 Java files, docs/architecture.md (CORE-02, G1), morimail-html/pom.xml (D-02) and .github/workflows/ci.yml (REPO-08). README.md, SECURITY.md, docs/spec.md, docs/release.md, docs/entra-setup.md and docs/ses-setup.md have none.
- False positives of the orchestrator's broad regex, left unchanged (observed): HtmlImagesDownloadTest and DryRunTest match only on URL escapes such as `%C3` and `%F0` and on `UTF-16`. HtmlImages line 362 "C0 controls" is a Unicode term. SigV4Test "Signature V4" is AWS's name, but the same file has two real references (a research file and ROADMAP), and those are fixed. docs/release.md matches only on `unzip -Z1`.
- docs/architecture.md A1 to A8 (derived from 12-REVIEW-FIX.md): the phase 12 review fix decided "The A1 to A8 labels stay, since the page explains them". The page says "The labels A1 to A8 are the names these items had before the live test", and each label sits next to its item. They stay. This is correctable: if the owner wants them gone, dropping the labels and that one sentence takes one edit.
- Scope widened by two lines (my call, correctable): morimail-html/pom.xml and .github/workflows/ci.yml are public files and have one comment ID each. The task names Java, README and docs, but the goal is "public readers cannot resolve the ID", so both are included.
- Meaning of the IDs that carried a rule (derived from reading `.planning/`). Phase 7 D-09 means a source with an unknown scheme stays unchanged; its research assumption A1 adds that a one-letter scheme such as `C:` counts as unknown. Phase 10/11 A3 and SES-07 mean 401/403 without a known type are auth-required, owner decision of 2026-12-01, an exception to "any other 4xx is permanent". ROADMAP v0.3.0 "Phase Gates" contains the owner-granted exception of 2026-11-30 that allows AWS's published test values in SigV4Test only. Every other ID was a citation next to a rule the comment already states, so it is dropped.
- Spec sections (observed in docs/spec.md headings): section 6 Graph transport, 7 Entra token client, 10.3 inline images, 10.5 Amazon SES transport.
- Rehearsal (observed). The whole replacement map was applied to a `git archive 71ba94a` copy. Both ID greps then printed nothing, the three wording phrases were present, the A-label count stayed 9, `./mvnw -B -ntp -o -q verify` exited 0 in 41 s, and the release build `-Prelease verify -Dgpg.skip -pl morimail,morimail-html -am` exited 0 in 26 s. Run on the real tree at 71ba94a, the release build also exits 0 offline (21 s).
- Comments-only filter (observed): over the rehearsal diff it let through only the two architecture.md table rows, which are prose and are checked separately, so the filter does catch a non-comment line.
- Gates as written (observed). In a scratch clone of 71ba94a, the edits were committed as the three task commits plus the ledger commit. There the three verify commands below printed "core: ok" (29 s), "html: ok" (38 s) and "all: ok" (56 s). On the real tree at 71ba94a, all three stop with "planning ID left". In the clone, changing one code constant in HtmlImages made the Task 2 gate stop with "non-comment line changed".
- `.planning/state.json` is untracked and not part of this task. Never stage it: stage files by name, never `git add -A`.
- The user's shell may define a `grep` function. Every gate starts with `unset -f grep`.

## Replacement map (old fragment, then new fragment; Edit exactly these, nothing else on the line)

Task 1, core and docs:
1. SesTransport.java line 82: `// The error table of SES-07 and D-06. The names come` becomes `// The error table of spec 10.5. The names come`
2. SesTransport.java line 400, end of line: `auth-required (owner decision A3` becomes `auth-required (owner decision`
3. SesTransport.java line 401, whole line: `     * of 2026-12-01; SES-07 names this exception to the rule that any other 4xx is permanent), anything else` becomes `     * of 2026-12-01, an exception to the rule that any other 4xx is permanent; see spec 10.5), anything else`
4. SigV4Test.java line 20: `{@code curl --aws-sigv4} (10-RESEARCH.md of phase 10). The suite` becomes `{@code curl --aws-sigv4}. The suite`
5. SigV4Test.java lines 22-23, two lines: ` * and a made-up token that contains EXAMPLE. No other test may use these values (ROADMAP Phase` and ` * Gates, owner-granted exception).` become ` * and a made-up token that contains EXAMPLE. The owner allowed these values in this class only` and ` * (2026-11-30); no other test may use them.`
6. MailBuilderTest.java line 203: `// ---- address forms (D-01, D-02, D-03) ----` becomes `// ---- address forms ----`
7. docs/architecture.md line 22: `(CORE-02, owner decision)` becomes `(owner decision)`
8. docs/architecture.md line 29: `| G1 (timeouts) |` becomes `| §6 and §7 (timeouts) |`

Task 2, morimail-html and CI:
9. HtmlImages.java line 108: `to http (D-14); the client is thread-safe and shared (P6).` becomes `to http; the client is thread-safe and shared.`
10. HtmlImages.java line 136, whole comment: `// One or more characters (A1): a drive letter such as C: is an unknown scheme, so the value stays unchanged as D-09 states.` becomes `// A scheme has one or more characters, so a drive letter such as C: counts as an unknown scheme and the value stays unchanged.`
11. HtmlImages.java line 139: `digits and . + - only (P1).` becomes `digits and . + - only.`
12. HtmlImages.java line 264: `instead of REQUEST_TIMEOUT (P9).` becomes `instead of REQUEST_TIMEOUT.`
13. HtmlImages.java line 390: `one source, one download (D-19).` becomes `one source, one download.`
14. HtmlImages.java line 438: `can always be embedded again (A2).` becomes `can always be embedded again.`
15. HtmlImages.java line 454: `never the payload (D-23).` becomes `never the payload.`
16. HtmlImages.java line 486: `the dedupe key (D-11, D-19); the name is the last segment as written (D-17, D-20, P2).` becomes `the dedupe key; the name is the last segment as written.`
17. HtmlImages.java line 524: `which must never reach a log (P7).` becomes `which must never reach a log.`
18. HtmlImages.java line 528: `One budget for the whole download (D-14, P9): the headers` becomes `One budget for the whole download: the headers`
19. HtmlImages.java line 557: `the response headers (research Pattern 3),` becomes `the response headers,`
20. HtmlImages.java line 559: `ends a blocked read (research Stall3).` becomes `ends a blocked read.`
21. HtmlImages.java line 565: `other work of the host application (WR-01).` becomes `other work of the host application.`
22. HtmlImages.java line 591: `Graph takes files below 3 MiB (A2).` becomes `Graph takes files below 3 MiB.`
23. HtmlImages.java line 601: `already means 3 MiB or more (A2).` becomes `already means 3 MiB or more.`
24. HtmlImages.java line 647: `used as written (D-10).` becomes `used as written.`
25. HtmlImagesTest.java line 117: `gets logo-2 (D-18); only` becomes `gets logo-2; only`
26. HtmlImagesDataUriTest.java line 123: `never exists (D-07).` becomes `never exists.`
27. morimail-html/pom.xml line 18: `compile scope (D-02, amended 2026-11-23):` becomes `compile scope (owner decision of 2026-11-23):`
28. .github/workflows/ci.yml line 21: `# REPO-08: the same build` becomes `# The same build`

Task 3, sample:
29. Campaign.java line 175: `scan finding a second time (D-01).` becomes `scan finding a second time.`
30. Campaign.java line 210: `gets both lines (D-01);` becomes `gets both lines;`
31. Campaign.java line 211: `is never changed (D-02).` becomes `is never changed.`
32. Campaign.java line 219: `The image rule of build() (D-10) on the type` becomes `The image rule of build() on the type`
33. Campaign.java line 265: `last extension (D-03); a name` becomes `last extension; a name`
34. SendCommand.java line 315: `(spec 10.3, CLI-17)` becomes `(spec 10.3)`
35. GraphEndToEndTest.java line 43: `/** CLI-14: the sample sends` becomes `/** The sample sends`
36. SesEndToEndTest.java line 39: ` * CLI-19 to CLI-21: the sample sends` becomes ` * The sample sends`

Line numbers are from 71ba94a. If an old fragment is not found verbatim, stop and report; do not guess.
</context>

<tasks>

<task type="tracer">
  <name>Task 1: Core and docs. Replace the IDs in SesTransport, SigV4Test, MailBuilderTest and docs/architecture.md, run the gate, the Javadoc build and commit</name>
  <files>morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java, morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java, morimail/src/test/java/de/morisoft/morimail/MailBuilderTest.java, docs/architecture.md</files>
  <read_first>morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java lines 80-84 and 396-403; morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java lines 15-24; morimail/src/test/java/de/morisoft/morimail/MailBuilderTest.java line 203; docs/architecture.md lines 22 and 29</read_first>
  <action>
This slice runs the whole chain once on the original finding's file: edit the comment text, run the ID gate, run the comments-only check, build with Javadoc, commit, check the identity. That proves the gate and the build before the bulk of the edits.

1. Apply items 1 to 8 of the replacement map in the context section, each with one Edit of exactly the old fragment. In SesTransport, items 2 and 3 rewrite the failure() Javadoc. The 401/403 rule is now stated in plain words (owner decision of 2026-12-01, an exception to the rule that any other 4xx is permanent, see spec 10.5), and the A3 label and the requirement ID are gone. In SigV4Test, item 5 states the owner's exception for AWS's published test values without the ROADMAP reference. Change nothing else. docs/architecture.md keeps its A1 to A8 labels: the page defines them, and the phase 12 review fix kept them.
2. Run the verify command below. When it prints "core: ok", stage exactly the four files by name and commit with the subject `docs(core): replace internal planning IDs in comments and the architecture page`. Use a body that says this: the IDs pointed into planning notes that readers of the public repo cannot open; where an ID named a rule, the comment states the rule; spec references stay; comments only, no behaviour change. End the message with the trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
3. Then `git log -1 --format='%an <%ae> / %cn <%ce>'` must print `Stephan Wald <stephan@morisoft.de> / Stephan Wald <stephan@morisoft.de>`. If it does not, amend the commit with that author and committer before going on. Do not push.
  </action>
  <verify>
    <automated>unset -f grep 2>/dev/null; A='\b(CLI|CORE|DOCS|ENTRA|ERR|GRAPH|HTML|INLN|LATER|MODEL|REPO|SES|SESF|SIGV|TEST|TMPL|IN|WR|CR)-[0-9]{2}\b|\bD-[0-9]{1,2}\b|\bG-?[0-9]{1,2}\b|[0-9]{2}-(RESEARCH|CONTEXT|PLAN|SUMMARY|REVIEW|UAT)|research (Pattern|Stall|Pitfall)|ROADMAP|\.planning/'; B='(^|[^%[:alnum:]])[AP][0-9]{1,2}\b'; T=morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java; S=morimail/src/test/java/de/morisoft/morimail/ses/SigV4Test.java; M=morimail/src/test/java/de/morisoft/morimail/MailBuilderTest.java; D=$(git diff -U0 71ba94a -- $T $S $M) || { echo "git diff failed"; exit 1; }; N=$(git diff --numstat 71ba94a -- docs/architecture.md) || { echo "git diff failed"; exit 1; }; ! grep -nE "$A" $T $S $M docs/architecture.md || { echo "planning ID left"; exit 1; }; ! grep -nE "$B" $T $S $M || { echo "single-letter label left"; exit 1; }; test -z "$(printf '%s\n' "$D" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---) ' | grep -vE '^[+-][[:space:]]*(//|\*|/\*\*)')" || { echo "non-comment line changed"; exit 1; }; grep -qF 'an exception to the rule that any other 4xx is permanent; see spec 10.5' $T || { echo "SesTransport rule not stated"; exit 1; }; grep -qF 'The owner allowed these values in this class only' $S || { echo "SigV4Test exception not stated"; exit 1; }; test "$(printf '%s\n' "$N" | cut -f1)" = 2 || { echo "architecture.md must change exactly 2 lines (the CORE-02 and G1 rows; the A1 to A8 lines stay)"; exit 1; }; ./mvnw -B -ntp -o -q -Prelease verify -Dgpg.skip -pl morimail,morimail-html -am >/dev/null 2>&1 || { echo "release build with Javadoc failed"; exit 1; }; echo "core: ok" # baselines at 71ba94a: ID grep matching lines on the 4 files [HEAD=7 EXPECT==0]; label grep matching lines on the 3 Java files [HEAD=1 EXPECT==0]; SesTransport phrase [HEAD=absent EXPECT==present]; SigV4Test phrase [HEAD=absent EXPECT==present]; architecture.md added lines [HEAD=absent EXPECT==2]. The comments-only filter is an invariant (no diff at HEAD); on the rehearsal diff it printed the two markdown rows when markdown was not excluded, so it does catch a changed non-comment line. Release build: exit 0 at HEAD in 21 s and exit 0 on the rehearsal with all edits in 26 s</automated>
  </verify>
  <done>The gate prints "core: ok". One commit holds exactly the four files, authored and committed as Stephan Wald <stephan@morisoft.de>. The Javadoc of the morimail and morimail-html main sources still builds offline.</done>
</task>

<task type="auto">
  <name>Task 2: morimail-html and CI. Replace the IDs in HtmlImages, its two tests, the module POM and the CI workflow comment, then commit</name>
  <files>morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java, morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesTest.java, morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesDataUriTest.java, morimail-html/pom.xml, .github/workflows/ci.yml</files>
  <read_first>morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java, only the lines named in items 9 to 24 (108, 136, 139, 264, 390, 438, 454, 486, 524, 528, 557, 559, 565, 591, 601, 647; read each with offset and a small limit, never the whole file); morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesTest.java line 117; morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesDataUriTest.java line 123; morimail-html/pom.xml line 18; .github/workflows/ci.yml line 21</read_first>
  <action>
1. Apply items 9 to 28 of the replacement map in the context section, each with one Edit of exactly the old fragment. Item 10 is the one place where the ID carried a rule. The SCHEME comment now states it: a scheme has one or more characters, so a drive letter such as C: counts as an unknown scheme and the value stays unchanged. Every other item drops a citation next to a rule the comment already states. Leave line 362 ("C0 controls", a Unicode term) and HtmlImagesDownloadTest (URL escapes and UTF-16 only) unchanged. In ci.yml and the POM, change only the comment text. Steps, dependency and scope stay exactly as they are.
2. Run the verify command below. When it prints "html: ok", stage exactly the five files by name and commit with the subject `docs(html): replace internal planning IDs in morimail-html and CI comments`. Use the same kind of body as Task 1 and the same `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` trailer. Check the identity as in Task 1. Do not push.
  </action>
  <verify>
    <automated>unset -f grep 2>/dev/null; A='\b(CLI|CORE|DOCS|ENTRA|ERR|GRAPH|HTML|INLN|LATER|MODEL|REPO|SES|SESF|SIGV|TEST|TMPL|IN|WR|CR)-[0-9]{2}\b|\bD-[0-9]{1,2}\b|\bG-?[0-9]{1,2}\b|[0-9]{2}-(RESEARCH|CONTEXT|PLAN|SUMMARY|REVIEW|UAT)|research (Pattern|Stall|Pitfall)|ROADMAP|\.planning/'; B='(^|[^%[:alnum:]])[AP][0-9]{1,2}\b'; H=morimail-html/src/main/java/de/morisoft/morimail/html/HtmlImages.java; HT=morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesTest.java; HD=morimail-html/src/test/java/de/morisoft/morimail/html/HtmlImagesDataUriTest.java; D=$(git diff -U0 71ba94a -- $H $HT $HD morimail-html/pom.xml .github/workflows/ci.yml) || { echo "git diff failed"; exit 1; }; ! grep -nE "$A" $H $HT $HD morimail-html/pom.xml .github/workflows/ci.yml || { echo "planning ID left"; exit 1; }; ! grep -nE "$B" $H $HT $HD || { echo "single-letter label left"; exit 1; }; test -z "$(printf '%s\n' "$D" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---) ' | grep -vE '^[+-][[:space:]]*(//|\*|/\*\*|<!--|#)')" || { echo "non-comment line changed"; exit 1; }; grep -qF 'counts as an unknown scheme and the value stays unchanged' $H || { echo "SCHEME rule not stated"; exit 1; }; ./mvnw -B -ntp -o -q verify >/dev/null 2>&1 || { echo "offline verify failed"; exit 1; }; echo "html: ok" # baselines at 71ba94a: ID grep matching lines on the 5 files [HEAD=14 EXPECT==0]; label grep matching lines on the 3 Java files [HEAD=10 EXPECT==0]; SCHEME phrase [HEAD=absent EXPECT==present]. The comments-only filter is an invariant (no diff at HEAD). Offline verify: exit 0 on the rehearsal with all edits in 41 s; it compiles and runs the morimail-html tests, which the release build skips</automated>
  </verify>
  <done>The gate prints "html: ok". One commit holds exactly the five files, authored and committed as Stephan Wald <stephan@morisoft.de>. The offline build is green.</done>
</task>

<task type="auto">
  <name>Task 3: Sample. Replace the IDs in Campaign, SendCommand and the two end-to-end tests, run the full repo gate and both builds, then close IN-01 in the phase 12 ledger</name>
  <files>morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/Campaign.java, morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java, morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java, morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java, .planning/phases/12-ses-docs/12-REVIEW-DISPOSITION.md</files>
  <read_first>morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/Campaign.java lines 173-176, 207-221 and 264-267; morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java line 315; morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/GraphEndToEndTest.java line 43; morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SesEndToEndTest.java lines 38-41; .planning/phases/12-ses-docs/12-REVIEW-DISPOSITION.md (the table row that starts `| IN-01 |`)</read_first>
  <action>
1. Apply items 29 to 36 of the replacement map in the context section, each with one Edit of exactly the old fragment. SendCommand keeps "(spec 10.3)". In the two end-to-end tests, the class Javadoc now starts with "The sample sends".
2. Stage exactly the four sample files by name and commit with the subject `docs(sample): replace internal planning IDs in sample comments`, using the same kind of body and the same trailer as Task 1. Check the identity as in Task 1.
3. Ledger: in .planning/phases/12-ses-docs/12-REVIEW-DISPOSITION.md change only the table row whose first cell is IN-01. That row is the one still postponed from the phase 12 re-review. Set its Disposition cell (the third cell) to `fixed`. Replace its Source cell with: `2026-12-04 review: planning IDs in Java comments. Fixed repo-wide in quick task 261204-abq: <h1> (core and docs/architecture.md), <h2> (morimail-html and CI), <h3> (sample); spec references and the page-defined A1 to A8 labels of docs/architecture.md stay. (The id IN-01 earlier named a fixed docs finding, 6b2385c.)`. Here h1, h2 and h3 are the short hashes of the commits of Tasks 1, 2 and 3. Keep the row's cell layout, so the GSD disposition gate keeps the decision. The front matter already says IN-01 fixed and `open: 0`, so leave it unchanged. Commit this one file with the subject `docs(12): close re-review finding IN-01 (planning IDs in comments)` and the same trailer. Check the identity. Do not push.
4. Run the verify command below on the committed state. If any part fails, fix it in a new commit (never rewrite the earlier commits) and run it again.
  </action>
  <verify>
    <automated>unset -f grep 2>/dev/null; A='\b(CLI|CORE|DOCS|ENTRA|ERR|GRAPH|HTML|INLN|LATER|MODEL|REPO|SES|SESF|SIGV|TEST|TMPL|IN|WR|CR)-[0-9]{2}\b|\bD-[0-9]{1,2}\b|\bG-?[0-9]{1,2}\b|[0-9]{2}-(RESEARCH|CONTEXT|PLAN|SUMMARY|REVIEW|UAT)|research (Pattern|Stall|Pitfall)|ROADMAP|\.planning/'; B='(^|[^%[:alnum:]])[AP][0-9]{1,2}\b'; L=.planning/phases/12-ses-docs/12-REVIEW-DISPOSITION.md; FILES=$(git ls-files '*.java' README.md 'docs/*.md') || { echo "git ls-files failed"; exit 1; }; JAVA=$(git ls-files '*.java') || { echo "git ls-files failed"; exit 1; }; D=$(git diff -U0 71ba94a -- '*.java' morimail-html/pom.xml .github/workflows/ci.yml) || { echo "git diff failed"; exit 1; }; NAMES=$(git diff --name-only 71ba94a -- . ':!.planning') || { echo "git diff failed"; exit 1; }; FULL=$(git diff 71ba94a -- . ':!.planning') || { echo "git diff failed"; exit 1; }; IDS=$(git log --format='%an <%ae> / %cn <%ce>' 71ba94a..HEAD) || { echo "git log failed"; exit 1; }; ST=$(git status --porcelain -- . ':!.planning') || { echo "git status failed"; exit 1; }; ! grep -nE "$A" $FILES morimail-html/pom.xml .github/workflows/ci.yml || { echo "planning ID left"; exit 1; }; ! grep -nE "$B" $JAVA || { echo "single-letter label left"; exit 1; }; test -z "$(printf '%s\n' "$D" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---) ' | grep -vE '^[+-][[:space:]]*(//|\*|/\*\*|<!--|#)')" || { echo "non-comment line changed"; exit 1; }; test "$(printf '%s\n' "$NAMES" | wc -l)" -eq 13 || { echo "expected exactly 13 changed files outside .planning"; printf '%s\n' "$NAMES"; exit 1; }; test "$(printf '%s\n' "$FULL" | grep -E '^\+' | grep -vE '^\+\+\+ ' | grep -cE '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}')" -eq 0 || { echo "a mail address was added"; exit 1; }; grep -qF '(spec 10.3)' morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java || { echo "spec reference lost"; exit 1; }; grep -qE '^\| IN-01 \| info \| fixed \| .*261204-abq' $L || { echo "ledger row not fixed"; exit 1; }; ! grep -qE '^\| IN-01 \| info \| deferred' $L || { echo "ledger row still postponed"; exit 1; }; test -n "$IDS" && test -z "$(printf '%s\n' "$IDS" | grep -vxF 'Stephan Wald <stephan@morisoft.de> / Stephan Wald <stephan@morisoft.de>')" || { echo "wrong commit identity or no commits"; exit 1; }; test -z "$ST" || { echo "uncommitted source changes"; exit 1; }; ./mvnw -B -ntp -o -q verify >/dev/null 2>&1 || { echo "offline verify failed"; exit 1; }; ./mvnw -B -ntp -o -q -Prelease verify -Dgpg.skip -pl morimail,morimail-html -am >/dev/null 2>&1 || { echo "release build with Javadoc failed"; exit 1; }; echo "all: ok" # baselines at 71ba94a: repo ID grep matching lines [HEAD=29 EXPECT==0] (0 on the rehearsal); repo label grep matching lines [HEAD=11 EXPECT==0] (0 on the rehearsal); changed files outside .planning [HEAD=0 EXPECT==13]; SendCommand spec reference [HEAD=present EXPECT==present GUARD MUTATION: removing it from SendCommand on the rehearsal copy makes the check fail, seen]; ledger fixed row [HEAD=absent EXPECT==present]; ledger postponed row [HEAD=present EXPECT==absent]. Invariants, not change measures: the comments-only filter and the added-address count (no diff at HEAD), and the identity of every commit since 71ba94a (the HEAD commit is Stephan Wald). Offline verify plus release build: 41 s + 26 s, both exit 0 on the rehearsal</automated>
  </verify>
  <done>The gate prints "all: ok". `git log --oneline 71ba94a..HEAD` shows the three source commits and the ledger commit, plus the quick workflow's own planning commit. Each source commit touches only its task's files (`git show --stat`). The SUMMARY lists the false positives left unchanged, the A1 to A8 decision and the two extra non-Java files, all marked as correctable.</done>
</task>

</tasks>

<threat_model>
## Trust Boundaries

| Boundary | Description |
|----------|-------------|
| private planning notes to public repo | Comment text written from `.planning/` knowledge lands in a public repo whose git history is permanent |

## STRIDE Threat Register

| Threat ID | Category | Component | Severity | Disposition | Mitigation Plan |
|-----------|----------|-----------|----------|-------------|-----------------|
| T-abq-01 | Information disclosure | new comment text, ledger text, commit messages | low | mitigate | The new wording is fixed in the replacement map: rule text, spec section numbers and dates already public in the repo, with no names, addresses, hosts, tenant or account IDs. The Task 3 gate fails if any added line outside `.planning/` holds a mail address |
| T-abq-02 | Tampering | Java sources, morimail-html/pom.xml, CI workflow | low | mitigate | A comment edit that slips into code could change behaviour or the build. The comments-only diff filter rejects any changed non-comment line in .java, the POM and ci.yml. The changed-file count is pinned at 13. Offline verify and the release Javadoc build run green |
| T-abq-SC | Tampering | npm/pip/cargo/Maven installs | low | accept | No package install and no new dependency; the offline build uses only what is already pinned and cached |
</threat_model>

<verification>
- Task 1 prints "core: ok", Task 2 prints "html: ok" and Task 3 prints "all: ok". Task 3 includes the repo-wide ID greps, the offline `./mvnw -B -ntp -o verify` and the offline release build with Javadoc.
- `git log --oneline 71ba94a..HEAD` shows four task commits (core, html, sample, ledger) plus the quick workflow's planning commit. `git show --stat` on each source commit lists only that task's files.
- `git status --porcelain` shows nothing but the pre-existing untracked `.planning/state.json` and the files the quick workflow writes itself.
- Nothing was pushed, tagged or published; no mail was sent; `-Plive` was not run.
</verification>

<success_criteria>
- A reader of the public repo meets no reference into `.planning/` in any Java comment, Javadoc, README, docs page, the morimail-html POM or the CI workflow. Where an ID named a rule, the rule is written out.
- Spec references and the page-defined A1 to A8 labels of docs/architecture.md are unchanged.
- No code changed: only comment lines differ from 71ba94a, in exactly 13 files.
- The offline build and the release Javadoc build are green on the committed state, and the phase 12 ledger records IN-01 as fixed.
</success_criteria>

<output>
Create `.planning/quick/261204-abq-replace-internal-planning-ids-in-java-co/261204-abq-SUMMARY.md` when done.

Note for the quick workflow's STATE.md update: in "Blockers/Concerns", the [Phase 12] bullet's sentence "Re-review IN-01 (planning IDs such as SES-07, D-06, CLI-17 in Java comments) deferred: the pattern spans other phases' code too, so it is one repo-wide quick task; re-open before the 0.3.0 release." should become "Re-review IN-01 (planning IDs in public comments) fixed repo-wide in quick task 261204-abq."
</output>
