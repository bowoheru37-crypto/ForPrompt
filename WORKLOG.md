# ForPrompt — Canonical Engineering Worklog

> This file is the concise operational index. The detailed evidence ledger, exact commit/run mapping, historical failures, audit findings and acceptance matrix live in [Stage 3 Repository Audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md). Preserve prior work through Git history; do not copy old snapshots here.

## Repository governance

- Production/default branch: `main` — `78fb3b56c879edf456d967cd83cebf7873793282` (last verified unchanged).
- Active engineering branch: `integration/forprompt-comprehensive-audit`.
- Last comparison: integration is **ahead, 0 behind** main; merge base is main HEAD (see the live compare link in the audit ledger for the changing commit count).
- Do not merge/promote integration to main until exact-head CI, security/device acceptance and explicit owner approval are complete.
- Preserve all branches, commits and historical CI failures. Do not delete files solely because their names resemble other files.

## Latest verified CI

- [Android CI #96](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52644484617)
- Exact SHA: `c3cbdadbd4be87f73d4efe7f15b41699b661ba94`.
- Result: **PASS** — Android and Firestore jobs completed successfully.
- Android: static secret/permission policy, unit/Robolectric, lint, debug APK, fail-closed release signing, API 35 instrumented tests.
- Firestore: locked npm install and emulator security-rules tests.
- This result applies to the exact SHA above only. Later documentation or source commits require a new exact-head run.

## Verified inventory

- Open issues: #1 only. Keep it open until mandatory acceptance is proven or residual risk is explicitly accepted.
- Open PRs: none.
- PR #2: merged main→integration; it is not a production promotion.
- Active branches: `main` and `integration/forprompt-comprehensive-audit`.
- Latest detailed branch/CI status and tree reconciliation: [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md).

## Consolidation notes

- `EndpointPolicy.kt` responsibility was consolidated into `RemoteEndpointPolicy.kt`; continue adversarial DNS/IPv4/IPv6/redirect/metadata validation.
- `SnapshotReconciler.kt` responsibility was consolidated into `ForgeRepository.kt`; continue end-to-end conflict, empty snapshot, tombstone and all-five-entity validation.
- Earlier broad sync test files were replaced by focused tests including `ForgeDatabaseSyncTest.kt`; verify behavior and coverage, not filename similarity.
- The previous `WORKLOG.md` from main was not restored verbatim because it contains stale status and external-access assertions. Its historical content remains in Git history; this canonical worklog points to the detailed audit ledger.

## Outstanding acceptance

- [ ] Physical itel A70-class performance, thermal, battery, memory/GC, low-storage, lifecycle and accessibility evidence.
- [ ] API 24/25 compatibility and full Maestro critical journeys.
- [ ] Configured non-production Firebase Auth/App Check/Firestore end-to-end and missing-config/offline behavior.
- [ ] Full cross-account listener teardown and offline conflict/replay for all five synced entity families.
- [ ] Adversarial endpoint/DNS/IPv4/IPv6/redirect/metadata and ZIP/archive/disk-full/rollback/concurrency matrices.
- [ ] Vault restore/rotation/deletion failure coverage and secret redaction.
- [ ] OSV/SCA, Kotlin/Android SAST, full secret scan, dependency/license/provenance review.
- [ ] Final dead-code/duplicate responsibility/dependency/doc-drift audit and signed release using protected external secrets.
- [ ] Confirm branch protection and required-check policy before promotion.

## Execution entries

### 2026-12-30 — CI #96 and tree reconciliation

- Rechecked repo metadata, branches, open/closed issue and PR inventory, and main-vs-integration compare.
- Verified CI #96 success on exact SHA `c3cbdad`, including every step in both jobs.
- Reviewed deleted/replaced source paths and documented canonical replacements and unproven coverage.
- Reintroduced this concise worklog rather than copying stale historical status.
- Main unchanged; no history rewrite, force-push, source deletion or production promotion.
- Next exact-head validation must cover this documentation commit and the README/audit updates.
