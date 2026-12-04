---
phase: quick-261204-abq
plan: 01
subsystem: docs
tags: [comments, public-repo, planning-ids, IN-01]
requirements: [IN-01]
key-files:
  modified:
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
decisions:
  - "docs/architecture.md keeps its A1 to A8 labels: the page defines them itself (correctable)"
  - "morimail-html/pom.xml and .github/workflows/ci.yml included, one comment ID each (correctable)"
status: complete
completed: 2026-12-04
commits: 4
plan_head_before: 71ba94a4f462a2b30012455cdb4b77c19dba781a
plan_head_after: 2b50b6fad70d275bb9d9e9c6dc45ee9b5528695c
actuals:
  tokens: 6700    # chars/4 over the realized diff (git diff 71ba94a, whole repo)
  tasks: 3
  commits: 4
---

# Quick 261204-abq: Replace internal planning IDs in public comments

Planning IDs (D-NN, CLI-NN, SES-NN, CORE-NN, REPO-NN, WR-NN, research labels, ROADMAP references) are gone from all public comments, Javadoc, docs/architecture.md, the morimail-html POM and the CI workflow. Where an ID named a rule, the comment now states the rule in plain words; spec references stay.

## Commits

| Task | Commit | Scope |
|------|--------|-------|
| 1 | 1f588b6 | SesTransport, SigV4Test, MailBuilderTest, docs/architecture.md |
| 2 | 7e3cfdd | HtmlImages, two html tests, morimail-html/pom.xml, ci.yml |
| 3 | 4f523fd | Campaign, SendCommand, two end-to-end tests |
| ledger | 2b50b6f | IN-01 row in 12-REVIEW-DISPOSITION.md: deferred -> fixed |

All authored and committed as Stephan Wald <stephan@morisoft.de>. Nothing pushed.

## Rules now stated in words

- HtmlImages: a one-letter scheme such as `C:` counts as an unknown scheme and the value stays unchanged.
- SesTransport.failure Javadoc: 401/403 auth-required is an owner decision of 2026-12-01, an exception to the any-other-4xx-is-permanent rule; see spec 10.5.
- SigV4Test: the owner allowed the AWS test values in that class only (2026-11-30).

## Verification (run on the final committed state)

- Repo-wide ID grep and Java single-letter-label grep: both print nothing.
- Comments-only filter over changed .java, POM and ci.yml lines: no non-comment line changed. Exactly 13 files outside `.planning/` changed. No mail address added.
- `./mvnw -B -ntp -o verify`: green. `-Prelease verify -Dgpg.skip -pl morimail,morimail-html -am` (Javadoc): green. Gate printed "core: ok", "html: ok", "all: ok".

## Deviations from Plan

None. All 36 replacement-map items applied verbatim (each old fragment matched exactly once).

## Left unchanged on purpose (all correctable)

- False positives of the broad regex: `%C3`/`%F0` URL escapes and `UTF-16` in HtmlImagesDownloadTest and DryRunTest, "C0 controls" in HtmlImages, "Signature V4" (AWS's own name), `unzip -Z1` in docs/release.md.
- docs/architecture.md A1 to A8 labels: the page explains them and the phase 12 review fix kept them. Dropping them plus one sentence is a single edit if wanted.
- Scope widened by two non-Java files (morimail-html/pom.xml, .github/workflows/ci.yml), one comment ID each, because the goal is that public readers can resolve every reference.

## Known Stubs

None.

## Self-Check: PASSED

Commits 1f588b6, 7e3cfdd, 4f523fd, 2b50b6f exist on main; the 13 files outside `.planning/` are committed; `git status` shows only the pre-existing untracked `.planning/state.json` and the quick-task directory.
