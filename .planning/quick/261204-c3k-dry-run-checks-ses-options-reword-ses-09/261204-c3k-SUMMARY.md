---
phase: quick-261204-c3k
plan: 01
subsystem: sample-cli, docs, planning
tags: [help-text, ses, docs, requirements]
requires: []
provides:
  - "--dry-run help sentence on what a dry run does not check"
  - "baseUrl paragraph in the SES setup guide"
  - "SES-09 wording that names TransportRegistryTest"
affects: [morimail-sample-serial, docs/ses-setup.md, .planning/REQUIREMENTS.md, .planning/ROADMAP.md]
key-files:
  modified:
    - morimail-sample-serial/src/main/java/de/morisoft/morimail/sample/SendCommand.java
    - morimail-sample-serial/src/test/java/de/morisoft/morimail/sample/SendCommandHelpTest.java
    - docs/ses-setup.md
    - .planning/REQUIREMENTS.md
    - .planning/ROADMAP.md
decisions:
  - "Help text only: the mailer is still not built in a dry run (owner decision 1)"
metrics:
  tasks: 3
  files: 5
status: complete
actuals:
  tasks: 3
  commits: 3
plan_head_before: 2244cc1
plan_head_after: e84567b
completed: 2026-12-04
---

# Quick 261204-c3k: Dry-run help sentence, baseUrl in the SES guide, SES-09 wording

The `--dry-run` help now says a dry run needs no secret and checks no transport options or limits, the SES guide names the optional `baseUrl` library option, and SES-09 names `TransportRegistryTest`. All three are wording only.

## Commits

| Task | Commit | Files |
| ---- | ------ | ----- |
| 1 help text and its test | ec4fd3c | SendCommand.java, SendCommandHelpTest.java |
| 2 guide paragraph | a0f05b8 | docs/ses-setup.md |
| 3 SES-09 wording | e84567b | .planning/REQUIREMENTS.md, .planning/ROADMAP.md |

All authored and committed as Stephan Wald <stephan@morisoft.de>. Nothing pushed.

## TDD evidence (Task 1)

- RED: with the assertion added and `SendCommand` unchanged, `./mvnw -B -ntp -o -pl morimail-sample-serial -am test -Dtest=SendCommandHelpTest` gave "Tests run: 4, Failures: 1", failing in `SendCommandHelpTest.sendUsageNamesTheCampaignFilesAndTheInlineRules` (line 23, the new assertion).
- GREEN: with the sentence added, the same run gave "Tests run: 4, Failures: 0".
- Full `./mvnw -B -ntp -o verify`: BUILD SUCCESS (542, 71 and 209 tests, 0 failures), run before the code commit and again after the last commit.

## Deviations from Plan

None. One small formatting choice: the test string is split so its first half sits on one source line, which the plan's verify grep needs. The behaviour is the same.

The dry-run guard `accountOk && !dryRun` is untouched, and `SendCommand.java` is the only changed main source in the sample.

## Known Stubs

None.

## Threat Flags

None.

## Self-Check: PASSED

- ec4fd3c, a0f05b8, e84567b are all in the history of HEAD.
- The guide paragraph sits in step 8 (lines 157 to 187, paragraph at 181).
- `.planning/state.json` stays untracked and uncommitted.
