---
phase: quick-261202-awq
plan: 01
type: execute
wave: 1
depends_on: []
files_modified:
  - morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java
  - morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java
  - docs/spec.md
  - docs/architecture.md
  - docs/ses-setup.md
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java
  - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
  - .planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW-DISPOSITION.md
  - .planning/STATE.md
autonomous: true
requirements: [D-01, D-02, D-03, D-04, D-05, D-06, D-07]   # the owner-approved items of the task description: D-01 one sentence in the SES guide's dry-run step saying what a dry run does not check; D-02 the throttling "drops" claim checked against the AWS page and given its source; D-03 review finding IN-01 (two signature error names with no evidence); D-04 IN-02 (comment that counts signature names); D-05 IN-03 (picocli help fields never read); D-06 WR-01 and WR-02 marked accepted and every finding's disposition recorded with its commit; D-07 offline verify green, commits as Stephan Wald, nothing pushed

estimate:
  tokens: 38000             # plan 10k + reads 7k (SesTransport 80-100, test 100-180, spec 10.5, architecture A1 bullet, guide steps 7/9 and last section, SerialMail 20-35, SendCommand 55-65, ledger) + edits 5k + two offline verifies 3k + gates 3k + three commits 3k + SUMMARY 3k + slack 4k
  raw_tokens: 38000         # factor 1: estimate-calibration has 0 samples
  tasks: 3
  confidence: low

must_haves:
  truths:
    - "D-03: `SignatureDoesNotMatch` is no longer in SesTransport's auth-required set, and an SES answer of HTTP 403 with that type still raises AuthRequiredException with the unchanged message `SES SendEmail failed: HTTP 403, code SignatureDoesNotMatch, request-id <id>` (the 401/403 status rule, owner decision A3); a new assertion in SesErrorMappingTest.unknownTypeFallsBackToStatus pins this and was seen red in planning when the 403 branch of the status rule was removed"
    - "D-03: `IncompleteSignatureException` stays in the auth-required set by name, and the reason is written down in SesTransport's comment and in docs/architecture.md: the DynamoDB error page lists it under HTTP 400, and a 400 without a known type is permanent, so dropping it could change the category"
    - "D-03: the error tables agree: spec 10.5 lists 25 type rows (7 transient, 9 auth-required, 2 sender-rejected, 7 permanent), SesErrorMappingTest.errorTypeRows has the same 25 rows, the spec's differences list says why SignatureDoesNotMatch has no row, and the SES guide's not-verified-live list no longer names it"
    - "D-04: the SesTransport error-table comment states the signature-name count once (`two signature names that are not on them`)"
    - "D-05: SerialMail's help field sits below its constants, and the help fields of SerialMail and SendCommand each carry a one-line comment that picocli sets them and nothing reads them; `-h/--help` behaves as before (SendCommandHelpTest green)"
    - "D-01: docs/ses-setup.md step 9(b) tells an operator, in plain words, that a dry run does not check whether region and accessKeyId are well-formed nor the SES limits, and that a real run checks them before its first mail and stops with exit 2 having sent nothing"
    - "D-02: docs/ses-setup.md step 7 keeps the claim that SES does not send a mail refused for an exhausted quota or rate, now quoting the AWS sending-quota errors page with its URL and read date; the unsourced wording is gone"
    - "D-06: 11-REVIEW-DISPOSITION.md has no open finding: IN-01, IN-02 and IN-03 are `fixed` with the short hash of the commit that fixed them, WR-01 and WR-02 are `skipped` with a Source cell that starts `accepted:` and gives the reason, and every row still matches the row pattern of the GSD disposition gate, so a later gate run keeps the decisions"
    - "D-07: `./mvnw -B -ntp -o verify` is green on every committed state; every commit since 4759eea is authored and committed as Stephan Wald <stephan@morisoft.de>; nothing is pushed or tagged, no mail is sent and `-Plive` is never run"
  artifacts:
    - path: "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
      provides: "auth-required set without SignatureDoesNotMatch and the rewritten error-table comment"
      contains: "two signature names that are not on them"
    - path: "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java"
      provides: "25 error-type rows and the 403 fallback assertion for SignatureDoesNotMatch"
      contains: "typed(403, \"SignatureDoesNotMatch\")"
    - path: "docs/spec.md"
      provides: "spec 10.5 error table with 25 type rows and the differences bullet"
      contains: "has no row"
    - path: "docs/architecture.md"
      provides: "the A1 bullet with the sources and the reason for each signature name"
      contains: "DynamoDB error page"
    - path: "docs/ses-setup.md"
      provides: "dry-run sentence (step 9(b)) and the sourced throttling sentence (step 7)"
      contains: "does not check the SES rules either"
    - path: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java"
      provides: "help field below the constants with its comment"
      contains: "the field is never read"
    - path: ".planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW-DISPOSITION.md"
      provides: "all five Phase 11 findings triaged"
      contains: "open: 0"
  key_links:
    - from: "morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java"
      to: "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
      via: "unknownTypeFallsBackToStatus sends a typed 403 SignatureDoesNotMatch answer through Mailer.send into SesTransport.failure(), whose status rule `status == 401 || status == 403` must give AuthRequiredException"
      pattern: "typed\\(403, \"SignatureDoesNotMatch\"\\)"
    - from: "docs/spec.md"
      to: "morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java"
      via: "the 25 type rows of spec 10.5 #### Error mapping equal the four sets TRANSIENT_TYPES, AUTH_TYPES, SENDER_TYPES, PERMANENT_TYPES"
      pattern: "AUTH_TYPES = Set.of"
    - from: "docs/ses-setup.md"
      to: "morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java"
      via: "the dry-run sentence describes `if (accountOk && !dryRun)`: with --dry-run the Mailer is never built (no provider option check, no secret read) and mailer.validate never runs"
      pattern: "accountOk && !dryRun"
---

<objective>
Close the v0.3.0 milestone audit's open items that the owner approved on 2026-12-02 (source: `.planning/v0.3.0-MILESTONE-AUDIT.md`): two sentences in the SES guide and the triage of the five open Phase 11 review findings.

Purpose: the guide tells an operator what a dry run does not check (D-01) and states the throttling behaviour with its AWS source (D-02); the SES error table drops a name that adds nothing (D-03), its comment reads cleanly (D-04), the picocli help fields are explained (D-05), and the review ledger has no open finding (D-06). Everything stays green offline (D-07).

Output: three commits on `main` (SES error names; guide sentences plus help-field comments; review ledger plus STATE bullet), each with `./mvnw -B -ntp -o verify` green where code changed. Size: quick task.
</objective>

<execution_context>
@~/.claude-shared/dot-claude/gsd-core/workflows/execute-plan.md
@~/.claude-shared/dot-claude/gsd-core/templates/summary.md
</execution_context>

<context>
@.planning/STATE.md
@CLAUDE.md
@.claude/CLAUDE.md
@.planning/v0.3.0-MILESTONE-AUDIT.md
@.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW.md
@.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW-DISPOSITION.md

AWS pages read during planning on 2026-12-02 (observed by fetching):
- https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html says: "If you attempt to send an email after reaching your daily sending quota (the maximum amount of email you can send in a 24-hour period) or your maximum sending rate (the maximum number of messages you can send per second), Amazon SES drops the message and doesn't attempt to redeliver it." It also names `ThrottlingException` with "Daily message quota exceeded" or "Maximum sending rate exceeded", and advises waiting "up to 10 minutes" before retrying. So the guide's claim is backed by AWS; D-02 keeps it and adds the source.
- https://docs.aws.amazon.com/ses/latest/APIReference-V2/CommonErrors.html lists `IncompleteSignature` (HTTP 403), `UnrecognizedClientException` (403), `ExpiredTokenException` (403), `NotAuthorized` (401), `OptInRequired` (403) and others. It does not list `SignatureDoesNotMatch`, `IncompleteSignatureException` or `InvalidSignatureException`.
- https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-troubleshooting.html says: "you might receive HTTP 403 `SignatureDoesNotMatch` from AWS services", and quotes `com.amazon.coral.service#IncompleteSignatureException` without a status.
- https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/Programming.Errors.html lists `IncompleteSignatureException` under "HTTP status code 400".

IN-01 decision (D-03), per the owner's rule "drop if the status-class fallback gives the same category, otherwise keep with a note":
- `SignatureDoesNotMatch`: AWS gives HTTP 403. `SesTransport.failure()` maps a type that is in no set by status, and 401/403 is auth-required (owner decision A3). The failure message carries the cleaned type whether it is known or not. So dropping it changes neither the exception class nor the message: no behaviour change. Drop it.
- `IncompleteSignatureException`: no SES page gives its status; the one AWS page that gives a status for this name says 400, and a 400 without a known type is permanent. Dropping it could turn auth-required into permanent (the sample would fail every row with exit 1 instead of stopping with exit 3). Keep it, with the reason in the comment and in docs/architecture.md.

Facts established while planning (HEAD 4759eea; observed by running unless marked):
- The whole change of Tasks 1 and 2 was applied to a `git archive HEAD` copy: `./mvnw -B -ntp -q -o verify` exited 0 in 43 s; SesErrorMappingTest ran 47 tests green (the HEAD tree's last report shows 48: one errorTypeRows row fewer, no new test method); SendCommandHelpTest ran 4 green; every grep gate below gave its EXPECT value on the copy and its HEAD value on the real tree. In a scratch clone with the edits committed as two commits and the ledger and STATE edits of Task 3 applied, the three task gates (as written below) printed "in-01: ok", "docs+help: ok" and "ledger: ok".
- Mutation on the copy: changing `if (status == 401 || status == 403)` to `if (status == 401)` in `SesTransport.failure()` makes `SesErrorMappingTest#unknownTypeFallsBackToStatus` fail (1 failure). The new assertion is green before and after the change on purpose (no behaviour change is the claim); this mutation is its red.
- `SendCommand` builds the Mailer only under `if (accountOk && !dryRun)` and runs `mailer.validate` only when a Mailer exists, so a dry run skips the SES provider's option checks (region pattern, accessKeyId form), the secret variable and every `validate` limit. It still checks that `from`, `region`, `accessKeyId` and `secretAccessKeyEnv` are present (AccountFile). A failure in either real-run check adds a pre-flight problem, and the run returns 2 with "nothing was sent" (derived by reading SendCommand.java 175-250).
- The review ledger's disposition column is an enum `open|fixed|skipped|deferred`; the GSD gate resets any other value to `open` on its next run and keeps the Source cell (derived by reading gsd-core workflows/execute-phase/steps/code-review-disposition.md). So WR-01/WR-02 are recorded as `skipped` with a Source cell that starts `accepted:`; this keeps the owner's word and survives the gate. Correctable: if the owner prefers `deferred`, change the two cells.
- 11-SECURITY.md has `status: verified` and `threats_open: 0` (read), so the STATE.md Phase 11 bullet is stale in two places.
- Planning records (11-LIVE-FINDINGS.md, the Phase 10 and 12 plans and research) keep their 26-row lists as dated history and are not edited.
- `.planning/state.json` is untracked and not part of this task: never stage it (stage files by name, never `git add -A`).
</context>

<tasks>

<task type="tracer">
  <name>Task 1: Drop SignatureDoesNotMatch from the SES auth-required set, keep IncompleteSignatureException with its reason, and align the test and the docs (IN-01, IN-02)</name>
  <files>morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java, morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java, docs/spec.md, docs/architecture.md, docs/ses-setup.md</files>
  <read_first>morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java lines 80-100 and 393-432; morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java lines 100-180; docs/spec.md section 10.5 "#### Error mapping" and "#### Differences from the AWS documentation"; docs/architecture.md the bullet starting "- Signature error names (A1):"; docs/ses-setup.md section "## Not yet verified live"</read_first>
<!-- planner-discipline-allow: SignatureDoesNotMatch -->
  <action>
This slice runs from the transport's error set through its test to every doc that lists the SES error names (D-03, D-04). Behaviour stays the same: a 403 SignatureDoesNotMatch answer is auth-required through the 401/403 status rule (owner decision A3), with the same message.

1. SesTransport.java, comment (D-04, fixes IN-02): replace the whole `//` comment block that starts with "// The error table of SES-07 and D-06." and ends directly above the `TRANSIENT_TYPES` declaration with these eight lines, each indented four spaces as now:
   `    // The error table of SES-07 and D-06. The names come from the SES v2 SendEmail and CommonErrors pages`
   `    // (read 2026-11-30), plus two signature names that are not on them:`
   `    //   InvalidSignatureException    - seen in the owner's live run of 2026-12-01 (HTTP 403 for a wrong secret).`
   `    //   IncompleteSignatureException - quoted on the IAM SigV4 troubleshooting page; the DynamoDB error page`
   `    //                                  lists it under HTTP 400, where the status rule in failure() would give`
   `    //                                  permanent, so it stays by name.`
   `    // SignatureDoesNotMatch needs no entry: the IAM page gives it HTTP 403, and the status rule makes a 403`
   `    // auth-required with the same message.`

2. SesTransport.java, set (D-03, fixes IN-01): remove the entry `"SignatureDoesNotMatch"` from `AUTH_TYPES` and reflow the declaration to exactly these three lines (the continuation indent stays eight spaces):
   `    private static final Set<String> AUTH_TYPES = Set.of("UnrecognizedClientException", "InvalidSignatureException",`
   `        "IncompleteSignature", "IncompleteSignatureException", "ExpiredTokenException", "NotAuthorized",`
   `        "OptInRequired", "SendingPausedException", "AccountSuspendedException");`
   Change nothing else in the class: `failure()`, its Javadoc and the other three sets stay as they are.

3. SesErrorMappingTest.java (D-03): delete the row `Arguments.of("SignatureDoesNotMatch", 403, auth),` from `errorTypeRows` (25 rows remain, order otherwise unchanged). In `unknownTypeFallsBackToStatus`, after the line `Throwable transientFailure = sendFailure(wm);` add `stubAnswer(typed(403, "SignatureDoesNotMatch"));` and `Throwable authRequired = sendFailure(wm);`; after the last assertion of that method add `assertThat(authRequired).isExactlyInstanceOf(AuthRequiredException.class)` continued on the next line, indented like the existing assertions, by `.hasMessage(message(403, "SignatureDoesNotMatch"));`. AuthRequiredException is already imported. No new test method.

4. docs/spec.md, section 10.5 (D-03): in "#### Error mapping" delete the table row whose first cell is `SignatureDoesNotMatch` (25 type rows remain: 7 TransientMailException, 9 AuthRequiredException, 2 SenderRejectedException, 7 PermanentMailException; the four "No known type" and "A dropped connection" rows stay). In "#### Differences from the AWS documentation" replace the bullet that starts "- `InvalidSignatureException` (seen live)," with exactly:
   - `InvalidSignatureException` (seen live) and `IncompleteSignatureException` are not on the CommonErrors page. They are kept as auth-required. `SignatureDoesNotMatch` has no row: the IAM SigV4 troubleshooting page gives it HTTP 403, which is auth-required without a known type.

5. docs/architecture.md (D-03): replace the whole bullet that starts "- Signature error names (A1):" (one line) with exactly:
   - Signature error names (A1): `InvalidSignatureException` and `IncompleteSignatureException` are not on the SES v2 CommonErrors page (re-read 2026-12-02); `IncompleteSignature` and `UnrecognizedClientException` are. `InvalidSignatureException` was seen on 2026-12-01 as HTTP 403 for a wrong secret and is auth-required by name. `IncompleteSignatureException` was not seen live; it stays auth-required by name because the DynamoDB error page lists it under HTTP 400 (read 2026-12-02), and a 400 without a known type is permanent. `SignatureDoesNotMatch` was dropped from the set on 2026-12-02: the IAM SigV4 troubleshooting page gives it HTTP 403 (read 2026-12-02), and a 403 without a known type is auth-required with the same message, so nothing changes for a caller. No live run saw it.

6. docs/ses-setup.md (D-03): in "## Not yet verified live" delete the bullet that starts "- `SignatureDoesNotMatch`:". Nothing else in this file changes in this task.

Then run the gate below. When it prints "in-01: ok", commit only these five files (stage them by name), with the subject `refactor(ses): drop SignatureDoesNotMatch from the auth-required names` and a body that says: the IAM SigV4 page gives SignatureDoesNotMatch HTTP 403, so the 401/403 status rule keeps the category and the message; IncompleteSignatureException stays because the DynamoDB error page lists it under HTTP 400; review findings IN-01 and IN-02 of phase 11. End the message with the trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. After committing, `git log -1 --format='%an <%ae> / %cn <%ce>'` must print `Stephan Wald <stephan@morisoft.de> / Stephan Wald <stephan@morisoft.de>`; if not, amend with that author and committer before going on. Do not push.
  </action>
  <verify>
    <automated>unset -f grep 2>/dev/null; T=morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java; E=morimail/src/test/java/de/morisoft/morimail/ses/SesErrorMappingTest.java; R=morimail/target/surefire-reports/TEST-de.morisoft.morimail.ses.SesErrorMappingTest.xml; rm -f "$R"; ./mvnw -B -ntp -q -o verify >/dev/null 2>&1 || { echo "offline verify failed"; exit 1; }; grep -qF 'tests="47" errors="0" skipped="0" failures="0"' "$R" || { echo "SesErrorMappingTest did not run 47 tests green"; exit 1; }; test "$(sed -n '/AUTH_TYPES = Set.of(/,/);/p' "$T" | grep -c SignatureDoesNotMatch)" -eq 0 || { echo "SignatureDoesNotMatch still in AUTH_TYPES"; exit 1; }; test "$(sed -n '/AUTH_TYPES = Set.of(/,/);/p' "$T" | grep -cF '"IncompleteSignatureException"')" -ge 1 || { echo "IncompleteSignatureException missing from AUTH_TYPES"; exit 1; }; test "$(sed -n '/The error table of SES-07/,/TRANSIENT_TYPES = /p' "$T" | grep -cF 'two signature names that are not on them')" -ge 1 || { echo "comment does not state the count"; exit 1; }; test "$(sed -n '/The error table of SES-07/,/TRANSIENT_TYPES = /p' "$T" | grep -cE '(three|four) signature names')" -eq 0 || { echo "old counts still in the comment"; exit 1; }; test "$(sed -n '/static Stream<Arguments> errorTypeRows/,/^    }/p' "$E" | grep -c SignatureDoesNotMatch)" -eq 0 || { echo "errorTypeRows still names it"; exit 1; }; test "$(sed -n '/void unknownTypeFallsBackToStatus/,/^    }/p' "$E" | grep -cF 'typed(403, "SignatureDoesNotMatch")')" -ge 1 || { echo "no 403 fallback case"; exit 1; }; node -e 'const fs=require("fs");const j=fs.readFileSync("morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java","utf8");const sp=fs.readFileSync("docs/spec.md","utf8");const sec=sp.slice(sp.indexOf("#### Error mapping"),sp.indexOf("#### Setup guide"));const sets={TRANSIENT_TYPES:"TransientMailException",AUTH_TYPES:"AuthRequiredException",SENDER_TYPES:"SenderRejectedException",PERMANENT_TYPES:"PermanentMailException"};let bad=0;for(const [k,ex] of Object.entries(sets)){const m=j.match(new RegExp(k+" = Set\\.of\\(([^)]*)\\)"));const code=[...m[1].matchAll(/"([A-Za-z]+)"/g)].map(x=>x[1]).sort().join(",");const doc=[...sec.matchAll(new RegExp("^\\| `([A-Za-z]+)` \\| `"+ex+"` \\|","gm"))].map(x=>x[1]).sort().join(",");if(code!==doc){console.log(k+": code ["+code+"] spec ["+doc+"]");bad=1}}process.exit(bad)' || { echo "spec 10.5 rows and the SesTransport sets differ"; exit 1; }; test "$(sed -n '/^#### Error mapping/,/^#### Setup guide/p' docs/spec.md | grep -c '^| `SignatureDoesNotMatch`')" -eq 0 || { echo "spec 10.5 still has the row"; exit 1; }; test "$(sed -n '/^#### Differences from the AWS documentation/,/^## 11\./p' docs/spec.md | grep -cF 'has no row')" -ge 1 || { echo "spec differences bullet not rewritten"; exit 1; }; A1=$(grep -F 'Signature error names (A1)' docs/architecture.md); test "$(printf '%s\n' "$A1" | grep -cF 'All stay in the auth-required set')" -eq 0 || { echo "old A1 bullet"; exit 1; }; printf '%s' "$A1" | grep -qF 'HTTP 400' && printf '%s' "$A1" | grep -qF 'DynamoDB error page' || { echo "A1 bullet lacks the reason"; exit 1; }; test "$(sed -n '/^## Not yet verified live/,$p' docs/ses-setup.md | grep -c SignatureDoesNotMatch)" -eq 0 || { echo "guide still lists it as not verified"; exit 1; }; echo "in-01: ok" # baselines on the real tree at 4759eea: SesErrorMappingTest tests [HEAD=48 EXPECT==47] (one row fewer; the surefire count is the row-count check); AUTH_TYPES SignatureDoesNotMatch [HEAD=1 EXPECT==0]; AUTH_TYPES IncompleteSignatureException [HEAD=1 EXPECT>=1 GUARD MUTATION: deleting that entry on the rehearsal copy gives 0, seen]; comment 'two signature names that are not on them' [HEAD=0 EXPECT>=1]; comment (three|four) [HEAD=1 EXPECT==0]; errorTypeRows SignatureDoesNotMatch [HEAD=1 EXPECT==0]; fallback 403 case [HEAD=0 EXPECT>=1]; spec-vs-code sets exit [HEAD=0 EXPECT==0 GUARD MUTATION: deleting IncompleteSignatureException from AUTH_TYPES only, spec unchanged, makes it exit 1 naming AUTH_TYPES, seen]; spec SignatureDoesNotMatch row [HEAD=1 EXPECT==0]; spec 'has no row' [HEAD=0 EXPECT>=1]; A1 old sentence [HEAD=1 EXPECT==0]; A1 'DynamoDB error page' [HEAD=0 EXPECT>=1]; guide not-verified SignatureDoesNotMatch [HEAD=1 EXPECT==0]. With the sets equal and the negative checks at 0, spec 10.5 has 25 type rows: 7 transient, 9 auth-required, 2 sender-rejected, 7 permanent. Whole gate rehearsed on an archive copy with the planned edits: all EXPECT values, verify exit 0 in 43 s</automated>
  </verify>
  <done>The gate prints "in-01: ok"; one commit holds exactly the five files; author and committer are Stephan Wald <stephan@morisoft.de>; the SUMMARY records the IN-01 decision (SignatureDoesNotMatch dropped, IncompleteSignatureException kept, with the AWS sources) and the planning-time mutation that turned the new 403 assertion red.</done>
</task>

<task type="auto">
  <name>Task 2: Say what a dry run does not check, give the throttling sentence its AWS source, and comment the picocli help fields (D-01, D-02, IN-03)</name>
  <files>docs/ses-setup.md, morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java, morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java</files>
  <read_first>docs/ses-setup.md section "## 7. Daily quota and at-least-once delivery" and the paragraph starting "**(b) Dry run.**" in section 9; morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java lines 20-35; morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java lines 55-65</read_first>
<!-- planner-discipline-allow: drops the message and doesn't attempt to redeliver it -->
<!-- planner-discipline-allow: The same page advises waiting up to 10 minutes -->
<!-- planner-discipline-allow: the field is never read -->
  <action>
1. docs/ses-setup.md, step 9(b) (D-01): in the paragraph that starts "**(b) Dry run.**", insert directly after the sentence "It needs no environment variable and does not touch the network or the journal." this sentence, exactly:
   It does not check the SES rules either: whether `region` and `accessKeyId` are well-formed and whether each mail keeps the SES limits, such as the message size and the blocked attachment types, is checked only by a real run, before its first mail; a problem there stops the run with exit 2, and nothing is sent.
   The sentence before it and the sentence "It ends with `dry run:` ..." after it stay unchanged. The sentence names only keys of the account file and limits the guide already points to (spec 10.5), so an operator can follow it without the code.

2. docs/ses-setup.md, step 7 (D-02): in the paragraph that starts "An exhausted daily quota or sending rate comes back as `ThrottlingException`", replace its second sentence (it starts "morimail reports it as transient," and ends at the next full stop) with exactly these two sentences:
   morimail reports it as transient. SES does not send that mail and does not try it again on its own: the AWS page on sending-quota errors says SES "drops the message and doesn't attempt to redeliver it" (https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html, read 2026-12-02).
   The rest of that paragraph ("The sample waits 30 seconds ..." to "... sends the failed ones.") stays as it is. In the next paragraph, replace its first sentence "AWS advises waiting up to 10 minutes before a retry (https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas-errors.html, read 2026-12-02)." with "The same page advises waiting up to 10 minutes before a retry." so the URL appears once in step 7. The at-least-once paragraph stays as it is.

3. SerialMail.java (D-05, fixes IN-03, the review's suggested option): move the two lines of the help option (the `@Option(names = {"-h", "--help"}, usageHelp = true, ...)` annotation and `boolean help;`) from above the constants to directly below the `GRAPH_BASE_URL` constant, separated from it by one blank line, and put this comment line directly above the annotation: `// picocli sets this for -h/--help and prints the usage itself; the field is never read.` The private constructor follows after one blank line. No other change.

4. SendCommand.java (D-05): put the same comment line directly above its help option annotation (the field stays where it is, below `spec`). No other change.

No new option, no `mixinStandardHelpOptions` (it would add an empty --version, see quick task 261201-etc). Then run the gate below. When it prints "docs+help: ok", commit only these three files (stage them by name), with the subject `docs(ses): say what a dry run skips, source the throttling sentence, comment the help fields` and a body naming the audit items (dry-run warning of the v0.3.0 audit, docs/ses-setup.md step 7 source, review finding IN-03 of phase 11), ending with the trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Check author and committer as in Task 1. Do not push.
  </action>
  <verify>
    <automated>unset -f grep 2>/dev/null; G=docs/ses-setup.md; SM=morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java; SC=morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java; R=morimail-sample-serial/target/surefire-reports/TEST-de.morisoft.morimail.sample.SendCommandHelpTest.xml; rm -f "$R"; ./mvnw -B -ntp -q -o verify >/dev/null 2>&1 || { echo "offline verify failed"; exit 1; }; grep -qE 'tests="[1-9][0-9]*" errors="0" skipped="0" failures="0"' "$R" || { echo "SendCommandHelpTest did not run green"; exit 1; }; test "$(grep -F '**(b) Dry run.**' "$G" | grep -cF 'does not check the SES rules either')" -ge 1 || { echo "dry-run sentence missing"; exit 1; }; S7=$(sed -n '/^## 7\./,/^## 8\./p' "$G"); test "$(printf '%s\n' "$S7" | grep -cF "drops the message and doesn't attempt to redeliver it")" -ge 1 || { echo "AWS quote missing in step 7"; exit 1; }; test "$(grep -cF 'SES drops that mail' "$G")" -eq 0 || { echo "unsourced clause still there"; exit 1; }; test "$(printf '%s\n' "$S7" | grep -cF 'The same page advises waiting up to 10 minutes')" -ge 1 || { echo "retry sentence not shortened"; exit 1; }; h=$(grep -n '^    boolean help;' "$SM" | cut -d: -f1); g=$(grep -n 'GRAPH_BASE_URL = ' "$SM" | cut -d: -f1); test -n "$h" && test -n "$g" && test "$h" -gt "$g" || { echo "SerialMail help field is not below the constants"; exit 1; }; for f in "$SM" "$SC"; do test "$(grep -cF 'the field is never read' "$f")" -ge 1 || { echo "$f lacks the help-field comment"; exit 1; }; done; echo "docs+help: ok" # baselines on the real tree at 4759eea: SendCommandHelpTest green, grep exit [HEAD=0 EXPECT==0 GUARD MUTATION: without the usageHelp option these tests fail, seen red in quick task 261201-etc]; dry-run sentence [HEAD=0 EXPECT>=1]; AWS quote in step 7 [HEAD=0 EXPECT>=1]; old clause [HEAD=1 EXPECT==0]; 'The same page advises' [HEAD=0 EXPECT>=1]; help-below-constants test exit [HEAD=1 EXPECT==0] (help line 27, GRAPH_BASE_URL line 30 at HEAD; 31 and 27 on the rehearsal); comment per file [HEAD=0 EXPECT>=1]. Rehearsed on an archive copy with the planned edits: all EXPECT values</automated>
  </verify>
  <done>The gate prints "docs+help: ok"; one commit holds exactly the three files; author and committer are Stephan Wald <stephan@morisoft.de>; the SUMMARY quotes the final dry-run sentence and the final step-7 sentences.</done>
</task>

<task type="auto">
  <name>Task 3: Record all five Phase 11 findings in the review ledger with their commits, and refresh the Phase 11 bullet in STATE.md (D-06)</name>
  <files>.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW-DISPOSITION.md, .planning/STATE.md</files>
  <read_first>.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW-DISPOSITION.md (whole file); .planning/STATE.md section "### Blockers/Concerns"</read_first>
  <action>
Find the two hashes first: T1 = `git log -1 --format=%h -- morimail/src/main/java/de/morisoft/morimail/ses/SesTransport.java` (Task 1's commit) and T2 = `git log -1 --format=%h -- morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SerialMail.java` (Task 2's commit). Use the real short hashes in place of T1 and T2 below.

1. 11-REVIEW-DISPOSITION.md frontmatter: set `disposition: fixed` for IN-01, IN-02 and IN-03, `disposition: skipped` for WR-01 and WR-02, and `open: 0`. Keep ids, severities, titles, `total: 5` and `recorded` as they are. The disposition column only accepts open, fixed, skipped or deferred (any other word is reset by the next gate run), so the owner's "accepted" goes at the start of the Source cell with `skipped` as the value.

2. The table: replace the five rows with exactly these (no bare pipe inside a Source cell):
   | IN-01 | info | fixed | fixed in T1: SignatureDoesNotMatch dropped from the auth-required set (the IAM SigV4 troubleshooting page gives it HTTP 403, so the 401/403 status rule keeps the category and the message); IncompleteSignatureException kept by name (the DynamoDB error page lists it under HTTP 400, which the status rule would make permanent); 11-LIVE-FINDINGS.md keeps its 26 rows as the record of 2026-12-01 |
   | IN-02 | info | fixed | fixed in T1: the SesTransport comment names the two signature names that are not on the AWS pages, once |
   | IN-03 | info | fixed | fixed in T2: the SerialMail help field sits below the constants, and both help fields carry a comment that picocli sets them and nothing reads them |
   | WR-01 | warning | skipped | accepted: documented limitation; the AccountFile Javadoc states it, and docs/ses-setup.md step 8 says to start from account-ses.properties (not in the current review) |
   | WR-02 | warning | skipped | accepted: documented at-least-once trade-off in docs/ses-setup.md step 7 and spec 10.5; the transport sends once and never retries (not in the current review) |
   The WR rows end with "(not in the current review)" because the gate re-adds that marker to carried rows; keeping it there keeps the file stable on the next gate run.

3. .planning/STATE.md, "### Blockers/Concerns": replace the whole bullet that starts "- [Phase 11]: Review 11-REVIEW.md" with exactly:
   - [Phase 11]: Review findings triaged on 2026-12-02 in quick task 261202-awq (11-REVIEW-DISPOSITION.md): IN-01 to IN-03 fixed; WR-01 (a `${NAME}` in a key of the other transport still fails pre-flight) and WR-02 (a timeout after SES received the request is retried, so a mail can go out twice) accepted as documented. Security audit done (11-SECURITY.md: verified, 0 open threats).
   Change nothing else in STATE.md; the quick workflow updates its own table afterwards.

Then run the gate below. When it prints "ledger: ok", commit only these two files (stage them by name) with the subject `docs(11): triage the five open review findings` and the trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. No Maven run is needed for this commit (planning files only; the last code state was verified in Task 2). Check author and committer as in Task 1. Do not push, tag or publish.
  </action>
  <verify>
    <automated>unset -f grep 2>/dev/null; D=.planning/phases/11-live-findings-and-ses-in-the-serial-mail-sample/11-REVIEW-DISPOSITION.md; node -e 'const s=require("fs").readFileSync(process.argv[1],"utf8");const n=s.split("\n").filter(l=>/^\|\s*((?:CR|BL|WR|IN)-\d+)\s*\|\s*([^|]*?)\s*\|\s*(open|fixed|skipped|deferred)\s*\|\s*(.*?)\s*\|?\s*$/.test(l)).length;if(n!==5){console.log("gate pattern matches "+n+" rows");process.exit(1)}' "$D" || exit 1; grep -qx 'open: 0' "$D" || { echo "frontmatter open is not 0"; exit 1; }; test "$(grep -cE '^ +disposition: open$' "$D")" -eq 0 || { echo "frontmatter still has an open finding"; exit 1; }; test "$(grep -cE '^\| (IN|WR)-[0-9]+ \| [a-z]+ \| open \|' "$D")" -eq 0 || { echo "a table row is still open"; exit 1; }; for id in IN-01 IN-02 IN-03; do row=$(grep -E "^\| $id \|" "$D"); printf '%s' "$row" | grep -qE '\| fixed \| fixed in [0-9a-f]{7,}' || { echo "$id is not fixed with a hash"; exit 1; }; h=$(printf '%s' "$row" | grep -oE 'fixed in [0-9a-f]{7,}' | cut -d' ' -f3); git cat-file -e "$h^{commit}" 2>/dev/null || { echo "$id names $h, which is no commit"; exit 1; }; git merge-base --is-ancestor 4759eea "$h" && test "$h" != "$(git rev-parse --short 4759eea)" || { echo "$id names a commit from before this task"; exit 1; }; done; for id in WR-01 WR-02; do grep -E "^\| $id \|" "$D" | grep -qE '\| skipped \| accepted: ' || { echo "$id is not recorded as accepted"; exit 1; }; done; B=$(grep -F '[Phase 11]: Review' .planning/STATE.md); test "$(printf '%s\n' "$B" | grep -c 'left open')" -eq 0 && test "$(printf '%s\n' "$B" | grep -c 'triaged on 2026-12-02')" -ge 1 || { echo "STATE.md Phase 11 bullet not refreshed"; exit 1; }; L=$(git log --format='%an <%ae> / %cn <%ce>' 4759eea..HEAD) || { echo "git log failed"; exit 1; }; test -n "$L" && test "$(printf '%s\n' "$L" | sort -u)" = 'Stephan Wald <stephan@morisoft.de> / Stephan Wald <stephan@morisoft.de>' || { echo "no commit since 4759eea, or one with another identity"; exit 1; }; echo "ledger: ok" # baselines on the real tree at 4759eea: gate-pattern rows [HEAD=5 EXPECT==5 GUARD MUTATION: writing accepted into the disposition column of WR-01 on a copy of the ledger makes it 4, seen]; 'open: 0' line [HEAD=absent EXPECT==present]; frontmatter open findings [HEAD=5 EXPECT==0]; open table rows [HEAD=5 EXPECT==0]; IN-01..03 fixed with a hash after 4759eea [HEAD=absent EXPECT==present]; WR-01/WR-02 skipped with accepted [HEAD=absent EXPECT==present]; STATE stale phrase [HEAD=1 EXPECT==0]; STATE 'triaged on 2026-12-02' [HEAD=0 EXPECT>=1]; commits since 4759eea [HEAD=0 EXPECT>=1], all with one identity, Stephan Wald</automated>
  </verify>
  <done>The gate prints "ledger: ok"; the ledger shows 3 fixed and 2 skipped-as-accepted with open: 0; the commit holds exactly the two files; nothing was pushed.</done>
</task>

</tasks>

<threat_model>
## Trust Boundaries

| Boundary | Description |
|----------|-------------|
| SES HTTP answer -> SesTransport.failure() | an answer from AWS (or anything posing as it) picks the exception category the caller acts on |
| repository text -> the public history of the repository | the repo is public from the first commit; every doc line and commit message is permanent |

## STRIDE Threat Register

| Threat ID | Category | Component | Severity | Disposition | Mitigation Plan |
|-----------|----------|-----------|----------|-------------|-----------------|
| T-awq-01 | Tampering (error category) | SesTransport AUTH_TYPES and the 401/403 status rule | medium | mitigate | Dropping a name could turn an auth failure into permanent, so the sample would fail every row (exit 1) instead of stopping (exit 3). Only SignatureDoesNotMatch is dropped, whose AWS-documented status is 403; the new 403 assertion in unknownTypeFallsBackToStatus pins auth-required and the unchanged message, and it went red in planning when the 403 branch was removed. IncompleteSignatureException, documented elsewhere with 400, is kept |
| T-awq-02 | Information disclosure | new doc text, ledger text, commit messages | low | mitigate | The new text uses only public AWS documentation URLs, key names and values already in the guide; no secret, tenant ID, real address, host or customer name. Failure messages are unchanged (status, type, request id only) |
| T-awq-03 | Repudiation | 11-REVIEW-DISPOSITION.md | low | mitigate | Every fixed row names the commit that made the change, checked by `git cat-file` and an ancestry test in the Task 3 gate; accepted rows state the reason |
| T-awq-SC | Tampering | npm/pip/cargo/Maven installs | low | accept | No package install and no new dependency; the offline build uses only what is already pinned |
</threat_model>

<verification>
- Task 1 prints "in-01: ok", Task 2 prints "docs+help: ok", Task 3 prints "ledger: ok" (Tasks 1 and 2 include the full offline `./mvnw -B -ntp -q -o verify`).
- `git log --oneline 4759eea..HEAD` shows the three task commits (plus the planning commit of the quick workflow), each touching only its task's files (`git show --stat <hash>`).
- `git status --porcelain` shows nothing but the pre-existing untracked `.planning/state.json` and the files the quick workflow writes itself.
- Nothing was pushed, tagged or published; no mail was sent; `-Plive` was not run.
</verification>

<success_criteria>
- An operator reading the SES guide learns that a dry run does not check the SES rules and limits, and why a mail refused for quota or rate is not sent later, with the AWS source.
- The SES error table in code, test and spec lists 25 named types (7 transient, 9 auth-required, 2 sender-rejected, 7 permanent), and every doc says the same about the signature names.
- The Phase 11 review ledger has no open finding, and STATE.md no longer reports the findings or the security audit as outstanding.
- `./mvnw -B -ntp -o verify` is green on the committed state.
</success_criteria>

<output>
Create `.planning/quick/261202-awq-v0-3-0-audit-cleanup/261202-awq-SUMMARY.md` when done
</output>
