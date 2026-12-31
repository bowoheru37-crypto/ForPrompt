# FP-06 — Markdown link audit

- Review date: 2027-01-01
- Branch: integration/forprompt-comprehensive-audit
- Current tree snapshot: `2c332c2c585416a03ef0b39889d5a5a6cbf57f4e`
- Files scanned: all 24 tracked Markdown files in the current recursive Git tree (README, WORKLOG, audit/runbook/evidence/planning docs and 2 Visual Lexicon Markdown assets).
- Scope: Markdown link syntax and repository-relative target existence. External HTTP(S) reachability and non-Markdown references are separate checks.

## Historical repair

Two malformed Markdown links to historical CI run 52735692475 were found and repaired in the earlier 21-file snapshot:
- WORKLOG.md line 142
- docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md line 540

The URL was incorrectly wrapped in inline-code backticks inside the Markdown link destination. Both were corrected to standard Markdown link syntax. Historical run identity and status were preserved.

## Current tree result

- Markdown link occurrences: 200.
- Repository-relative link occurrences: 40; all 40 resolve to tracked repository paths (0 missing targets).
- HTTP(S) link occurrences: 160. Reachability, redirect destinations, canonical URL changes and content freshness have not yet been checked; no external URL is declared valid based only on syntax.
- No broken relative Markdown target was found in this current tree snapshot.

## Remaining scope

- External HTTP(S) reachability and redirect checks remain incomplete.
- Typo, terminology, model-name, API-name and stale-claim review across non-Markdown source/config files remains incomplete.
- Links embedded in HTML, XML, YAML, source strings, generated assets and dynamic UI are outside this pass.

Keep FP-06 IN-PROGRESS until the remaining external and non-Markdown checks are complete. No source files or external link targets were changed in this scan.
