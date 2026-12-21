---
phase: quick-261221-bn6
plan: 01
subsystem: docs
tags: [docs, admin-manual, google-workspace, microsoft-365, readme]
requires: []
provides:
  - docs/admin-setup.md, the click-by-click manual for Google Workspace, a Google account and Microsoft 365
  - README table of transports and auth methods with release and setup link
affects: [README.md, docs/entra-setup.md]
key-files:
  created: [docs/admin-setup.md]
  modified: [README.md, docs/entra-setup.md]
decisions:
  - "Trailer is Co-Authored-By: Claude Sonnet 5.5 (the model that ran), not the Opus 5.5 of the plan, per the harness attribution rule"
status: complete
completed: 2026-12-21
commits: 3
plan_head_before: 0ac439a9ba49104de7cbe0cdfd385e50535c7776
plan_head_after: 6ae9a4ab9db286de62c0434311b642248560d10f
actuals:
  tokens: 10300   # chars/4 over git diff of the three files (41104 chars)
  tasks: 3
  commits: 3
---

# Phase quick-261221-bn6 Plan 01: Admin setup manual Summary

A click-by-click admin manual for three paths (Google Workspace service account, Google account with a refresh token, Microsoft 365), each with a hand-over table keyed to AccountFile.java and an error table keyed to what morimail prints, linked from a new README table of transports and auth methods.

## Commits

- 1472c97 docs(quick-261221-bn6): admin manual with the Microsoft 365 path
- ad76093 docs(quick-261221-bn6): Google Workspace and Google account paths in the admin manual
- 6ae9a4a docs(quick-261221-bn6): README names every transport with its auth methods

## Deviations from Plan

1. **Commit trailer.** The plan and the dispatch say `Co-Authored-By: Claude Opus 5.5`. The commits carry `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`, because Sonnet 5.5 ran the task and the harness attribution rule names that line. Change the trailer if the owner wants the plan's text (needs a history rewrite, so only before any push).
2. **Part 3 and part 8 wording.** The plan gave no text for them. Part 8 got one line not in the facts: that whether a role below the one named works was not tried (Microsoft 365). It claims nothing new.
3. **Layout choices inside the outline.** "What ends a refresh token" and "withdraw the access" are bold run-in text at the end of R4, not a new heading, so the headings stay R1 to R6. Sources are one flat list with a "Google:" or "Microsoft:" prefix, so no heading clashes with the `microsoft-365` anchor.

No other deviation. No Rule 1 to 4 fixes were needed.

## Not confirmed (left marked in the manual, section "Not confirmed yet")

- Neither Google path nor the `gmail` transport was run against live Google.
- W4: the exact text of the refusal when `iam.disableServiceAccountKeyCreation` blocks the key.
- W7: whether a Gmail licence is required (no page says so in these words).
- W9: `failedPrecondition` meaning "no Gmail for this mailbox", and a 403 without a quota meaning "API off".
- R2: the label of the button that adds the scope; Update versus Save.
- R3: the words and links of the unverified-app warning; Personal mode combined with the Playground.
- Microsoft 365: chosen mailboxes (path B) not verified live; link to entra-setup.md "Not yet verified live".

## Follow-up for the release

"0.4.0 (not released yet)" in the README table (Since column of the two `gmail` rows) and the sentence "The `gmail` transport is not on Maven Central yet and has not been verified live" under it, plus the same wording in the README `## Gmail` section and in the status list of docs/admin-setup.md, must change at the 0.4.0 release. docs/release.md does not mention this.

## Verification (real output)

- `c links`: ok; `c public`: ok; `c keys ...`: ok (task 1 and task 2 key lists); `c hints ...`: ok (including `domainPolicy`, which docs/architecture.md names).
- `grep -c "(admin-setup.md#microsoft-365)" docs/entra-setup.md`: 1; `grep -c "(docs/admin-setup.md" README.md`: 1 at task 1.
- Four required `## ` headings: 4; the facts loop: `facts: ok`.
- `./mvnw -o -B -ntp -q verify`: exit 0 (offline worked).
- `c snippet` and `javac --release 17 -Xlint:all -Werror`: ok (`javac: ok`).
- Table rows `graph|ses|gmail` in README: 5; stale phrases: 0.
- `git diff --name-only 914580c -- . ':!.planning'`: README.md, docs/admin-setup.md, docs/entra-setup.md (`files: ok`).
- Authors and committers of all commits: Stephan Wald <stephan@morisoft.de>. Nothing pushed.

## Known Stubs

None.

## Self-Check: PASSED

docs/admin-setup.md, README.md and docs/entra-setup.md exist; commits 1472c97, ad76093 and 6ae9a4a are on main.
