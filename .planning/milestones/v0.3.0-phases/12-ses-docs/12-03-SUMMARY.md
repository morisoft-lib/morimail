---
phase: 12-ses-docs
plan: 03
subsystem: docs
tags: [ses, readme, quick-start, 0.3.0, phase-gate]

requires:
  - phase: 12-ses-docs
    provides: docs/spec.md section 10.5 and docs/architecture.md (12-01), docs/ses-setup.md (12-02), which the README links
provides:
  - README.md section "Amazon SES" with a SesQuickStart class that compiles as written
  - README serial-mail sample section with the transport=ses dry run
  - README intro, coordinates (0.3.0), development setup, limits and delivery semantics for both transports
affects: [phase 12 verification]

actuals:
  tokens: 1600      # chars/4 over the added lines (6,418 chars)
  tasks: 2
  commits: 2

commits: 2
plan_head_before: 41b2eb65e74d32988576d72e58395fad7458d014
plan_head_after: 9626fc49dbad0caddcf8e5c2526514093539201b

tech-stack:
  added: []
  patterns:
    - "README examples are extracted and compiled with javac --release 17 against morimail/target/classes in a temporary directory"

key-files:
  created: []
  modified:
    - README.md

key-decisions:
  - "## Amazon SES sits directly after Quick start and before Inline images, so the two transport examples are together"
  - "The SES example is a full class (SesQuickStart) ending with mailer.send(mail) and a comment that exceptions are handled as in the Quick start"
  - "The morimail-html dependency block also moved to 0.3.0 (one version for all modules, research correction to D-14)"

requirements-completed: [DOCS-09]

coverage:
  - id: D1
    description: "README Amazon SES section with a copyable SesQuickStart that compiles with javac --release 17 against the built library, no TokenProvider, secret from System.getenv, NullPointerException warning, sessionToken, limits and links"
    requirement: DOCS-09
    verification:
      - kind: other
        ref: "README SES gate (plan Task 1 verify step 1)"
        status: pass
    human_judgment: false
  - id: D2
    description: "Sample section shows the transport=ses dry run; it exits 0 and writes 5 mails without changing the example campaign"
    requirement: DOCS-09
    verification:
      - kind: other
        ref: "dry-run gate (plan Task 1 verify step 2)"
        status: pass
    human_judgment: false
  - id: D3
    description: "README names both transports, shows 0.3.0 in both dependency blocks, has the SES development setup, three On Graph and three On SES bullets, and both transports in Delivery semantics"
    requirement: DOCS-09
    verification:
      - kind: other
        ref: "README gate (plan Task 2 verify step 1)"
        status: pass
    human_judgment: false
  - id: D4
    description: "Phase-wide hygiene, relative links and scope gate over spec, architecture, ses-setup, README and .env.sample"
    verification:
      - kind: other
        ref: "phase docs gate (plan Task 2 verify step 3)"
        status: pass
    human_judgment: false
  - id: D5
    description: "The README reads clearly for a consumer (tone, whether the SES bullets are the right ones)"
    verification: []
    human_judgment: true
    rationale: "Gates check presence, compilation and consistency, not whether the prose is clear"

duration: 7 min
completed: 2026-12-02
status: complete
---

# Phase 12 Plan 03: The README describes the SES transport Summary

**The README now has an "Amazon SES" section whose SesQuickStart class compiles as written against the built library, an SES dry run in the sample section, both transports in the intro, 0.3.0 coordinates, per-transport limits and delivery semantics; the phase-wide docs gate over all five changed files is clean.**

## Performance

- **Duration:** 7 min
- **Completed:** 2026-12-02T05:49:00Z
- **Tasks:** 2
- **Files modified:** 1 (README.md)

## Accomplishments

- `## Amazon SES` (after Quick start): lead paragraph, the `SesQuickStart` class (account `ses-main`, `transport("ses")`, options `region`, `accessKeyId`, and `secretAccessKey` from `System.getenv("MAIL_SES_SECRET_ACCESS_KEY")`, no auth call), the sentence that an unset variable makes `build()` throw `NullPointerException`, the `sessionToken` option for temporary credentials, and a list of what differs from Graph (both bodies sent, 40,000,000 bytes and 50 recipients, bare addresses, links to spec 10.5 and architecture.md).
- Serial-mail sample: the `# or, with Amazon SES (transport=ses):` dry run, a paragraph that points a real send to either setup guide and explains which account file sends through which transport, and a sentence on `dev-account-ses.properties` (exit code 2 while the variables are unset).
- Intro and links name both transports and both setup guides; the release line reads "0.3.0 adds the Amazon SES transport."; both dependency blocks show 0.3.0 and no `0.2.0` is left.
- Development setup: a test AWS account, `LiveSesTest` with its single-test command, and three dev account files.
- "What morimail is not": three "On Graph" and three "On SES" bullets (limits, sandbox numbers read 2026-12-02, `ThrottlingException` as transient). "Delivery semantics": a third paragraph naming both transports.

## Task Commits

1. **Task 1 (tracer): SES section and sample run** - `e13a30d` (docs)
2. **Task 2: both transports, 0.3.0, limits, delivery semantics** - `9626fc4` (docs)

The tracer gate (SES example compile and dry run re-run after the commit) passed, so expansion to Task 2 continued without a checkpoint.

## Gate results

| Gate | Task 1 | Task 2 |
|------|--------|--------|
| README content gate | README SES gate: ok (example compiles) | README gate: ok |
| Compile check (javac --release 17 against morimail/target/classes) | ok | README SES example: still compiles |
| Dry-run gate | README SES dry run: ok | n/a |
| Phase docs gate | n/a | phase docs gate: ok |
| `./mvnw -B -ntp -o verify` | BUILD SUCCESS (529 + 71 + 209 tests, 0 failures) | same |
| Commit gate (files, identity, trailer) | ok | ok |

- Compile result: the extracted `SesQuickStart.java` compiled with `javac --release 17`; the scratch file lived in a temporary directory and was deleted, nothing was added to the repository.
- Dry-run line (temporary directory replaced): `dry run: 5 mails written to <tmp>`, exit 0, with `MAIL_SES_SECRET_ACCESS_KEY` and `MAIL_SES_SESSION_TOKEN` unset; `git status` showed the example campaign unchanged.
- Phase docs gate: hygiene over `docs/spec.md`, `docs/architecture.md`, `docs/ses-setup.md`, `README.md`, `.env.sample` found only the AWS example key, the zero GUID, example.com and example.org addresses and the maintainer identity; all relative links of the README and of the three docs files resolve; `git diff --name-only 59f8bd7` outside `.planning/` lists only `.env.sample`, `README.md`, `docs/architecture.md`, `docs/ses-setup.md`, `docs/spec.md`.

Acceptance counts: `## Amazon SES` 1, `transport=ses` 2, `public class SesQuickStart` 1, `0.2.0` 0, `version>0.3.0` 2, `- On SES` 3, `docs/ses-setup.md` 4.

## Deviations from Plan

None - plan executed exactly as written.

## Issues Encountered

None.

## Known Stubs

None.

## Threat Flags

None. No code, endpoint or schema changed. T-12-07 and T-12-08 ran as gates: the example reads the secret with `System.getenv` and holds only the AWS example key id, and the hygiene gate ran over all five files before the last commit. Nothing was tagged, pushed, published or sent (T-12-09 accepted per D-14).

## Next Phase Readiness

All three criteria of Phase 12 are covered by Plans 12-01 to 12-03 (DOCS-08 and DOCS-09). Ready for phase verification. The walk-through of `docs/ses-setup.md` in a real AWS account stays with the owner.

## Self-Check: PASSED

- README.md exists and holds `## Amazon SES`; no `SesQuickStart.java` in the repository.
- `git merge-base --is-ancestor` confirms e13a30d and 9626fc4 are in HEAD.
- `git rev-list --count 41b2eb6..HEAD` is 2.
