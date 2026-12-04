# Phase 12: SES Docs - Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in CONTEXT.md — this log preserves the alternatives considered.

**Date:** 2026-12-02
**Phase:** 12-ses-docs
**Areas discussed:** Spec placement, Error table form, Setup guide path, README framing

---

## Spec placement

| Option | Description | Selected |
|--------|-------------|----------|
| §10.5 milestone | New section after §10.3/§10.4, no renumbering | ✓ |
| New §6a after Graph | Next to Graph, new numbering style | |
| Renumber, SES as §7 | Breaks every §-reference | |

| Option | Description | Selected |
|--------|-------------|----------|
| Minimal edits | Only now-false statements in §2, registry note, §9 pointer | |
| Also refresh title/header | Minimal edits plus title and status naming SES | ✓ |

| Option | Description | Selected |
|--------|-------------|----------|
| Short list in §10.5 | Names what ses-setup.md covers | ✓ |
| Full §9-style section | Step outline duplicated in the spec | |

**User's choice:** §10.5; refresh title/header too; short list.

---

## Error table form

| Option | Description | Selected |
|--------|-------------|----------|
| Spec full, arch summary | Table in spec, architecture.md summarises and links | ✓ |
| Full table in both | Literal reading of criterion 2, drift risk | |

| Option | Description | Selected |
|--------|-------------|----------|
| One row per type | Mirrors errorTypeRows and 11-LIVE-FINDINGS.md | ✓ |
| Grouped by category | About 8 rows | |

| Option | Description | Selected |
|--------|-------------|----------|
| Yes, small table | Limits and headers with live-status column | ✓ |
| Prose only | Bullets plus one live sentence | |

---

## Setup guide path

| Option | Description | Selected |
|--------|-------------|----------|
| Domain main, address aside | Easy DKIM path, address note for sandbox | ✓ |
| Email address main | Fastest start | |
| Both as equal paths | Path A/B | |

| Option | Description | Selected |
|--------|-------------|----------|
| IAM user key + token note | Matches .env.sample | ✓ |
| Temporary creds first | Expire mid-campaign | |

| Option | Description | Selected |
|--------|-------------|----------|
| Console only | One path to keep current | ✓ |
| Console + AWS CLI | Doubles stale-able text | |

| Option | Description | Selected |
|--------|-------------|----------|
| Optional step | Config set explained, not required | ✓ |
| Required step | Part of standard setup | |

---

## README framing

| Option | Description | Selected |
|--------|-------------|----------|
| Write as 0.3.0 now | Correct on release day | ✓ |
| Keep 0.2.0, mark SES | Needs an edit at release | |

| Option | Description | Selected |
|--------|-------------|----------|
| Neutral intro, SES section | Quick start stays Graph | ✓ |
| Two parallel quick starts | Longer, repeated mail-building | |

| Option | Description | Selected |
|--------|-------------|----------|
| Per-transport bullets | Graph bullets marked, SES bullets added | ✓ |
| Move limits to the guides | Shorter README | |

## Claude's Discretion

- Headings, wording, §10.5 subsections, README section order, how SES enters the architecture deviation table, plan split.
- architecture.md updates for A1/A5/A3 taken from the 11-LIVE-FINDINGS.md follow-ups (not asked; recorded as D-07).
- Per-area "more questions" loops were skipped in line with the owner's working rules (ask only outcome-changing decisions).

## Deferred Ideas

- README-version step in docs/release.md.
- AWS CLI variants of the setup steps.
