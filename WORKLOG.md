# ForPrompt — Canonical Engineering Worklog

## Superseding diagnostics validation checkpoint — 2026-12-31 19:41 WIB

- Latest integration source candidate: `f791781e05e821d259aec7e630ccafad731478a7`; branch remains `integration/forprompt-comprehensive-audit`. Main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; no promotion.
- Android CI #298 on `5e9c0f0...` failed at Kotlin compilation before unit tests ran. Root cause was `CodexScreen.kt:544`: a delegated StateFlow property was smart-cast directly. This is an existing compile defect revealed by exact-head validation.
- Fix committed in `f791781...`: capture `codexRunState` into a stable local before checking `RuntimeRunState.Done`; storage probe now asserts the file was actually deleted.
- New exact-head Android CI run [52966366780](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52966366780) and security run [52966366766](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52966366766) are queued. Prior run #298's secret scan, SAST, Firestore emulator, dependency reproducibility and OSV passed, but those results are for the failed `5e9c0f0...` candidate and do not replace exact-head acceptance.
- Diagnostics feature and Robolectric archive test remain implemented; full compilation, archive test execution, APK build, API24/25/35, Maestro and device acceptance are pending. In-app screenshots remain NOT_CAPTURED by design; CI screenshots are separate.
- Runbook: [On-device Diagnostics](docs/runbooks/ON_DEVICE_DIAGNOSTICS.md). Issue #1 remains OPEN. No main merge or production release.

## Superseding checkpoint — 2026-12-31 19:38 WIB

- Operator instructions and evidence interpretation: [On-device Diagnostics Runbook](docs/runbooks/ON_DEVICE_DIAGNOSTICS.md).

- Integration source/test candidate: `5e9c0f0376bd8ff66bd4233579ce85208d9211f7`; branch: `integration/forprompt-comprehensive-audit`.
- Main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; compare is 501 ahead / 0 behind, merge base is main. No promotion or merge.
- One-tap Hub diagnostics UI and `OnDeviceDiagnostics` export service were added in commits `25ef734` and `0a7167d`; the Robolectric archive verification test was added in `5e9c0f0`.
- CI-built APKs embed `GITHUB_SHA` in `BuildConfig.SOURCE_REVISION`; the on-device JSON report includes that exact source revision. Local builds report `unknown` rather than inventing a revision.
- The ZIP includes HTML report, JSON results, execution log, performance metrics, limited-scope security status, acceptance summary and SHA-256 manifest. ZIP SHA-256 is displayed in the Hub result. Android 10+ writes to Downloads/ForgeStudio/Diagnostics; API 24–28 writes to app-specific Documents without broad storage permission.
- Exact-source Android CI #298 (run [52965882829](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52965882829)) is in progress on `5e9c0f0...`. At this checkpoint: static secret/permission policy PASS; Gitleaks PASS; MobSFScan/SAST PASS; Firestore emulator PASS. Unit/Robolectric, API24/API25 instrumentation, lint, APK assembly, dependency reproducibility/OSV and API35/Maestro remain pending.
- Screenshots are explicitly `NOT_CAPTURED` by the APK to avoid collecting private workspace/account content. CI Maestro screenshots remain separate evidence and must be checked for exact SHA and completeness; no claim is made that the in-app archive contains them.
- No local Android SDK/emulator or physical device is attached to this execution workspace. Physical itel A70 profiling and APK installation remain unverified. Issue #1 remains OPEN.

> Operational index and execution ledger. Preserve detailed findings and prior snapshots in [Stage 3 Repository Audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md); use Git history for immutable historical context.

## Current repository state — 2026-12-30

- Repository: [bowoheru37-crypto/ForPrompt](https://github.com/bowoheru37-crypto/ForPrompt)
- Active branch: `integration/forprompt-comprehensive-audit` at `f8b1e84a6922075a86eb2fa6509594caf4371cff`.
- Production/default `main`: `78fb3b56c879edf456d967cd83cebf7873793282` (unchanged).
- Current compare: integration **142 ahead / 0 behind** main; main is the merge base.
- Only two branches exist; both report unprotected. No open PRs. Issue #1 is the only open issue and remains the master acceptance tracker.
- Latest previously complete full CI: #126 passed on exact SHA `cf47854...`. CI #133 is the current exact-head run for `f8b1e84a6922075a86eb2fa6509594caf4371cff`; both jobs were queued at the latest checkpoint and are not yet accepted.
- New audit changes: reserved local DNS apex rejection + regression tests; repo-wide tracked-text credential pattern scanning; Markdown-only push CI optimization while PR checks remain full.
- No main promotion, force-push, history rewrite, branch deletion or source-file deletion.

## Latest full CI evidence

**[CI #114 — PASS](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52661383565)**  
Exact SHA: `0862a357a7873c439a7526b5328fd14c3c114951`

- Android job: static secret/permission policy, unit/Robolectric, Android lint, ephemeral debug keystore, debug APK assembly, release signing fail-closed check, artifact upload, KVM and API 35 instrumented tests all passed.
- Firestore job: locked npm tooling install and security-rules emulator tests passed.
- CI #112 failed only at unit-test source compilation due to unsupported `NetworkCapabilities.Builder` references in the newly added test. Production source compilation had succeeded. The predicate test was corrected, and CI #114 passed the full workflow.
- CI #113 was cancelled after a follow-on source commit and is not a pass.
- Documentation commit `f3e0885ce4447b8881a42795551a3b4cade17188` passed exact-head CI #115 (both Android and Firestore jobs).
- Follow-up commit `cabc291a3d2d1ec36dad460f8fa5176262dd5a4f` adds five security regression tests for mixed DNS answers, empty DNS answers, additional IPv4 special-purpose ranges, IPv6 ULA/transition ranges, and localhost suffix/trailing-dot variants. CI #116 (run `52710413561`) is running on that commit; current branch HEAD is a subsequent documentation refresh `8fe21c3a...`, so #116 is not exact-HEAD evidence for the current branch.

## Implemented and verified in this audit pass

1. **Outbox concurrency safety:** all five Room cache DAOs now compare the exact uploaded row against the current row in a transaction before marking it synced. A concurrent local edit remains pending instead of being overwritten by an older snapshot.
2. **Direct-write safety:** all eight save/toggle cloud-write completion paths use the compare-and-mark guard.
3. **Firestore replay:** the five model families have explicit mutable-field update maps. Pending replay uses a Firestore transaction to create a missing document or update an existing document without rewriting immutable `createdAt` or `userId`.
4. **Deletion tombstones:** manual Sync Now flushes queued cloud deletions and keeps an explicit pending-deletion error when tombstones remain.
5. **Reconnect retry:** an authorized active workspace schedules a shared outbox sync after Android confirms INTERNET + VALIDATED on the default network. Manual and automatic requests share one active job.
6. **Lifecycle cleanup:** a single ViewModel `onCleared()` cancels pending sync, unregisters the network callback, releases AudioEngine and calls the superclass cleanup.
7. **Regression tests:** concurrency guard test across projects/messages/brain/connectors/deploy records; pure validated-network predicate test; Firestore valid-update and immutable-timestamp rules assertions.

## Execution ledger

| Checkpoint | Outcome | Evidence / note |
|---|---|---|
| CI #104 | PASS | Exact SHA `abe9aa86...`; prior full Android + Firestore gate |
| CI #105–#108 | CANCELLED | Successive implementation commits triggered workflow concurrency cancellation |
| CI #109 | CANCELLED | Firestore job had passed; Android job had not completed |
| CI #110–#111 | CANCELLED | Follow-on source commits superseded earlier exact heads |
| CI #112 | FAIL | Test source used unsupported `NetworkCapabilities.Builder`; failure was compile-time |
| CI #113 | CANCELLED | Superseded by final predicate test commit |
| CI #114 | PASS | Exact SHA `0862a357...`; both jobs and every step passed |
| CI #115 | PASS | Exact SHA `f3e0885c...`; documentation snapshot, both jobs passed |
| CI #116 | RUNNING | Exact SHA `cabc291a...`; five DNS security regression tests added; current HEAD has a later docs-only commit |

## Consolidated architecture and retention findings

- `RemoteEndpointPolicy.kt` is the canonical network endpoint/DNS policy; `EndpointPolicy.kt` responsibility was consolidated there.
- `ForgeRepository.kt` owns snapshot reconciliation previously split into `SnapshotReconciler.kt`.
- Two duplicate Visual Lexicon Markdown assets (same blob/content) remain retained pending complete reference/provenance proof.
- A TypeScript-source-text asset with a stale path header remains retained until its use is conclusively ruled out.
- No file was removed solely because a similar name or apparent duplicate existed.
- Cancellation wrappers around synchronous OkHttp execution remain an unverified risk pattern, not a confirmed cancellation-swallowing defect; no speculative change was made without a reproducing regression test.

## Latest follow-up hardening — pending exact-head CI

- Commit under validation adds the shared guarded DNS policy to GitHub archive downloads and disables HTTPS-to-HTTP redirects while preserving HTTPS redirects.
- Regression test checks the client configuration and rejection of private DNS resolution. Do not mark this change accepted until the exact-head Android + Firestore workflow passes.

## Remaining acceptance gates — OPEN

- Physical itel A70-class acceptance: cold/warm startup, memory/GC, jank, heat/battery, low storage, process death, lifecycle and accessibility.
- API 24/25 compatibility plus full Maestro end-to-end journeys.
- Configured non-production Firebase Auth/App Check/Firestore E2E, missing-config/offline handling, cross-account listener teardown, and full all-five-family conflict/replay acceptance.
- Adversarial DNS: rebinding/mixed responses, IPv4/IPv6 special ranges, redirects and metadata endpoint rejection.
- Archive/import/export: ZIP bomb, disk-full, rollback, interruption and concurrent operation matrix.
- Vault restore/rotation/deletion failure tests.
- OSV/SCA, Kotlin/Android SAST, full secret scanning, licenses and dependency provenance.
- Final dead-code/duplicate-responsibility/dependency/doc drift review, production identity check, signed release with external secrets, and branch protection/required checks.
- Both branch metadata checks reported `protected=false`; branch-protection details were not readable through the current GitHub connection (403). No governance settings were changed.

## Promotion rule

Do not merge integration into `main` until all mandatory code/security/device acceptance is evidenced, exact-head CI is green, branch protection/required checks are established, residual risks are explicitly accepted, and the repository owner authorizes promotion. Keep issue #1 open while any gate remains open.


## CI #121 failure analysis and correction — 2026-12-30

- CI #121 failed one unit test: `GitHubRepoClonerPolicyTest.cloneClientBlocksTlsDowngradeAndRejectsPrivateDnsAnswers` (75 tests completed, one failed).
- Root cause was the test seam: the fake DNS was passed directly as the client's DNS implementation, bypassing the wrapper the test intended to verify. Production factory default already used the guarded DNS wrapper.
- Corrected factory contract: accept a `systemDns` dependency and always wrap it with `RemoteEndpointPolicy.guardedDns(systemDns)`. The test now injects the fake *system* DNS, proving the client still enforces the guard.
- No production policy weakening was made. CI #122 must pass before this fix is accepted.


## Superseding checkpoint — exact-head CI #123 (2026-12-30)

This checkpoint supersedes all earlier statements in this document that CI #123 was pending or that the corrected GitHub clone DNS test seam was still awaiting validation.

- Exact integration HEAD: `6d146dde8c6bee555b6ae2864cf407db929e3a52`.
- CI #123: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52713085963 — **PASS**, both jobs completed successfully on the exact HEAD.
- Android job passed: static secret/permission policy, unit and Robolectric tests, Android lint, debug APK assembly, release-signing fail-closed guard, artifact upload, and API 35 instrumented tests.
- Firestore job passed: locked Firebase test tooling setup and Firestore security-rules emulator tests.
- The corrected clone-client DNS seam is covered by this successful exact-head run. CI #121 remains a historical failed test attempt; CI #122 was superseded/cancelled and is not counted as a pass.
- Reconciled branch comparison: integration is 129 commits ahead / 0 behind `main`; merge base and main HEAD remain `78fb3b56c879edf456d967cd83cebf7873793282`.
- Open inventory: issue #1 is the sole open issue; no open PRs. Issue #1 has been updated with this evidence and remains open for outstanding acceptance gates.
- No merge to main, force-push, history rewrite, branch deletion, or production promotion occurred.

### Remaining acceptance (not proven by CI #123)

Physical itel A70-class profiling; API 24/25 and complete Maestro journeys; configured non-production Firebase Auth/App Check E2E and cross-account teardown; full adversarial endpoint/metadata and archive-import failure matrices; vault restore/rotation/deletion failures; OSV/SCA, Kotlin/Android SAST, complete secret/license/provenance review; final dead-code and dependency audit; production identity, signed release and branch protection/required checks. Emulator CI is not physical-device or production Firebase proof.


## Superseding repository checkpoint — 2026-12-30 17:51 WIB

This entry supersedes older branch-count and CI-current-head statements above. Earlier entries remain as historical snapshots.

- Current integration HEAD: `cf47854df2d4e419a1ca65542840e5e5f33a6600`.
- Current `main`: `78fb3b56c879edf456d967cd83cebf7873793282` (unchanged).
- GitHub compare `main...integration/forprompt-comprehensive-audit`: **132 ahead / 0 behind**; merge base is `main` HEAD. No divergence requiring a new main-to-integration merge was reported.
- Latest Android CI run #126: [52730742959](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52730742959), **success** on the exact current HEAD `cf47854...`; completed in approximately 9m16s. Android build/lint/unit-Robolectric/API 35 instrumented tests and Firestore security-rules emulator job all passed. This is hosted-emulator/source CI evidence, not physical-device or live Firebase acceptance.
- Branch inventory: `main` and `integration/forprompt-comprehensive-audit` only. PR #2 is merged into integration (not a production promotion); there are no open PRs. Issue #1 remains the sole open issue and the master acceptance tracker.
- Repository metadata reports both branches as unprotected. Detailed protection configuration could not be read through the current GitHub connection (403); no settings were changed.
- No changes were made to `main`; no force-push, history rewrite, branch deletion, or file deletion occurred.

### Acceptance still open

1. Physical itel A70-class profiling and acceptance (startup, RAM/GC, frame pacing, thermal/battery, low-storage and process-death recovery).
2. API 24/25 compatibility and complete Maestro critical journeys.
3. Configured non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown, offline replay and all-five-entity conflict journeys.
4. Full adversarial DNS/endpoint/metadata and archive-import failure matrices (ZIP bomb, disk-full, rollback, interruption, concurrency).
5. Vault restore/rotation/deletion-failure coverage.
6. OSV/SCA, Kotlin/Android SAST, full secret scanning, license and dependency-provenance review.
7. Final dead-code/duplicate-responsibility/dependency/documentation-drift audit; confirm production application identity, signed release controls and required branch checks.

**Disposition:** keep issue #1 open and do not promote integration to `main` until the outstanding evidence is recorded, all exact-head gates pass, and promotion is explicitly authorized. CI success does not establish zero defects or 100% acceptance.


## Current audit checkpoint — 2026-12-30 18:02 WIB

- Latest integration HEAD: `f8b1e84a6922075a86eb2fa6509594caf4371cff`.
- Production/default `main`: `78fb3b56c879edf456d967cd83cebf7873793282` (unchanged).
- Compare: **142 commits ahead / 0 behind**; merge base is main HEAD. Branch inventory is unchanged: main + integration only. Both report unprotected. There are no open PRs; Issue #1 is the sole open issue. PR #2 merged main into integration only.
- Security fix: `RemoteEndpointPolicy.kt` rejects both apex and descendants for reserved local zones `local`, `internal`, `home.arpa`, `lan`, and `localdomain`. `RemoteEndpointPolicyTest.kt` covers HTTPS parsing and guarded-DNS resolution for apexes and subdomains. Implementation commit `ec61d473...`; regression commit `e2898f41...`.
- CI hardening: Markdown-only push events are skipped to avoid rebuilding Android for documentation-only branch updates. `pull_request` always runs full CI so a future required PR check is not left pending due to path filters. Source/workflow changes still run both Android and Firestore jobs.
- Secret scanning: static CI policy now uses `git grep -I` across all tracked text files (excluding Markdown) for Google, AWS, GitHub token/private-key patterns, and separately checks for disallowed anonymous authentication calls. Android storage/cleartext permission guard remains in place. Workflow commits `ba0a202...`, `e4352ce...`, and `f8b1e84...`.
- Current exact-head workflow: [CI #133](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52735692475) on `f8b1e84a6922075a86eb2fa6509594caf4371cff`; both jobs were queued at this checkpoint. It is **not yet a pass**.
- CI #126 is the latest fully successful run before the latest DNS/CI hardening. Runs #128–#132 were superseded/cancelled during rapid sequential commits; they are not counted as full passes. Their individual successful Firestore job does not substitute for a complete Android + Firestore success.
- README, WORKLOG and this Stage 3 ledger are reconciled below. These Markdown-only updates are excluded from push CI but PR checks remain enabled.
- No changes to `main`; no force-push, history rewrite, branch deletion, or source-file deletion.

### Acceptance gates still OPEN

1. Physical itel A70-class profiling: startup, RAM/GC, frame pacing, thermal/battery, low storage and process-death recovery.
2. API 24/25 compatibility and complete Maestro critical user journeys.
3. Configured non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown, offline replay and conflict journeys for all five entity types.
4. Full adversarial DNS/endpoint/metadata matrix and archive import failure cases: ZIP bomb, disk-full, rollback, interruption, concurrency and path/symlink handling.
5. Keystore restore, rotation, key-loss and deletion-failure coverage.
6. OSV/SCA, Kotlin/Android SAST, full secret scanning, license and dependency-provenance review. The current regex guard is not a replacement for a dedicated secret scanner or SCA/SAST.
7. Final dead-code/duplicate-responsibility/dependency/documentation drift audit; confirm production application identity, signed-release controls and required branch checks.

**Disposition:** keep Issue #1 open. Do not promote integration to `main` until outstanding gates have reproducible evidence, current exact-head CI is green, residual risks are accepted, and production promotion is explicitly authorized. Hosted emulator CI does not prove physical-device or live-production Firebase acceptance.


## Superseding audit checkpoint — 2026-12-30 18:37 WIB

- Live GitHub comparison: `integration/forprompt-comprehensive-audit` is **175 commits ahead / 0 behind** `main`; merge base is `main` at `78fb3b56c879edf456d967cd83cebf7873793282`.
- Latest observed integration workflow: [Android CI #163](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52740466857), commit `2fe5d324286221bd800f2dcf0b61ed27f4345060`, completed successfully. Both jobs passed: Android build/lint/unit-Robolectric/debug APK/release-signing guard/API 35 instrumented tests, and Firestore security-rules emulator tests. This is hosted CI evidence for that exact SHA; it is not physical-device, live Firebase, or release acceptance.
- Branch inventory: `main` and `integration/forprompt-comprehensive-audit`; issue #1 is the only open issue; no open PRs were returned. No production merge or main-branch mutation was performed.
- Current code-size audit candidates (integration branch): `ForgeViewModel.kt` 2,097 lines / 106 functions; `ForgeRepository.kt` 1,028 lines / 29 functions; `ForgeDatabase.kt` 323 lines / 54 functions; `WorkspaceBundleIo.kt` 323 lines / 8 functions; `GitHubRepoCloner.kt` 378 lines / 10 functions; `AudioEngine.kt` 259 lines / 8 functions. These are complexity indicators, not proof of defects or duplication.
- Refactoring disposition: no speculative source extraction, behavior change, or file deletion was made during this checkpoint. The next safe simplification pass must map call sites, ownership, state transitions and test seams first, then extract only cohesive responsibilities with regression coverage. Preserve Room migration behavior, owner-scoped sync, cancellation propagation, endpoint/DNS guards, archive staging/rollback, and vault lifecycle.
- Documentation drift found: earlier README/WORKLOG/Stage 3 entries still describe CI #133 / 142-ahead state. This checkpoint supersedes those snapshots; historical entries remain preserved.
- Acceptance still open: physical itel A70-class profiling, API 24/25 and complete Maestro journeys, configured non-production Firebase Auth/App Check/Firestore E2E and account-switch isolation, adversarial DNS/redirect/metadata and archive failure matrix, vault restore/rotation/key-loss, OSV/SCA/SAST/secret/license/provenance review, final dead-code/dependency/documentation drift audit, production identity, signed release, and branch protection/required checks.
- Promotion rule unchanged: keep issue #1 open; do not merge to `main` until outstanding evidence is complete, exact-head CI is green, residual risks are accepted, and the owner explicitly authorizes promotion.


## Superseding live CI checkpoint — 2026-12-30 18:40 WIB

- A new implementation/security workflow commit arrived after the prior checkpoint: `7e121c1d2cfbfd7cd49384f9899b6c3cfe575d8e` (`ci(security): add full-history secret and dependency vulnerability scans`). It adds full-history Gitleaks scanning, Gradle dependency lock resolution, and OSV scanning for npm + Android lockfiles; it also makes a parameter-name-only cleanup in `OkHttpCallExtensions.kt`.
- Latest live comparison at this checkpoint: integration is **179 commits ahead / 0 behind** main; main remains `78fb3b56c879edf456d967cd83cebf7873793282`. The three documentation reconciliation commits are preserved; no source changes were made by those documentation commits.
- Android CI #164 ([run 52742208647](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52742208647)) is **in progress** on exact SHA `7e121c1d2cfbfd7cd49384f9899b6c3cfe575d8e`; Firestore rules emulator job passed and Android unit/Robolectric tests were running at the check. Security scan run [#1](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52742209003) is also in progress; full-history secret scan passed, Gradle lock resolution is running. Neither workflow is accepted as fully passed until every required job completes successfully.
- CI #163 remains a complete pass on its own exact SHA `2fe5d324286221bd800f2dcf0b61ed27f4345060`; it does not validate the new security workflow or the newer commit.
- The new workflow is an important security improvement, but dependency locking/scanning and full-history secret scanning are not yet proven green. Review scanner scope, lockfile artifact flow and actual findings after completion.
- Issue #1 remains the only open issue; no open PRs. No merge to main, force-push, history rewrite, branch deletion or file deletion.
- Existing device, API 24/25/Maestro, live Firebase, adversarial archive/network, vault lifecycle, broader SAST/license/provenance, production identity, release and branch-protection gates remain open.


## Dependency vulnerability triage — 2026-12-30 20:13 WIB

- Latest Android CI #166 passed on `fcd2fe90b9896e04ea3669c1a9806e4fb6d94cf1`: Android build/lint/unit-Robolectric/instrumented tests and Firestore emulator tests passed.
- Latest security workflow #3 failed only at OSV dependency scanning. Secret scan (full Git history), Android MobSFScan baseline, and npm/Gradle dependency lock resolution passed.
- OSV identified three Medium advisories across two npm packages: `glob 10.5.0` (GHSA-3g3m-2fjr-6pw4; fixed 13.0.7) and `minimatch 9.0.9` (GHSA-c859-jr93-m5j4; fixed 11.0.8; GHSA-g3hv-75wg-m249; fixed 11.0.1). The vulnerable entries are nested under `archiver-utils` and `exegesis` in the generated npm dependency graph.
- Remediation committed on this branch: `35f595a82abff02b41d5d7fc1141b0548955c533` replaces narrow package-scoped glob overrides with a single root npm override forcing patched `glob@14.0.9`. This should remove vulnerable glob 10 and its minimatch 9 dependency chain. This is **pending exact-head OSV confirmation**, not yet marked fixed.
- The security workflow regenerates package-lock with `npm install --package-lock-only` before `npm ci` and scans the regenerated lockfile artifact. The checked-in lockfile must be reconciled with the effective generated graph before final acceptance; do not treat a green ephemeral scan as proof that the committed lock is current.
- Do not suppress OSV findings or set `fail-on-vuln=false`. Retain fail-closed scanning and verify the next OSV report contains no affected package.
- Android CI #165 failed at unit/Robolectric tests; the immediately subsequent #166 passed on a newer exact SHA. Keep the failure in history; do not rewrite or delete it.
- Current comparison and branch inventory must be refreshed after this checkpoint; no promotion to main is authorized.


## Live checkpoint — 2026-12-30 20:20 WIB

- Branch refs: `main` = `78fb3b56c879edf456d967cd83cebf7873793282`; integration HEAD = `28315d91cb56487a4bd5a2ec8e16479136d763bc`. Compare remains **188 ahead / 0 behind**, merge base = main HEAD.
- Only two branches are present; issue #1 is the only open issue; no open PRs. Main has not been changed.
- Latest source/config commit under test: `35f595a82abff02b41d5d7fc1141b0548955c533`. The commits after it are Markdown-only audit/worklog updates.
- Android CI #167 ([run 52757587173](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52757587173)): Firestore security-rules emulator job passed; Android build/unit/Robolectric job was still running.
- Security workflow #4 ([run 52757587599](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52757587599)): full-history Gitleaks passed; Android MobSFScan SAST baseline passed and SARIF uploaded; npm install/ci, Firestore emulator and initial dependency setup passed; Gradle lock resolution was still running. OSV had not yet run at this checkpoint. No exact-head security PASS is claimed.
- npm remediation is committed in `package.json` as a root `glob@14.0.9` override. CI successfully regenerated the npm lock and installed the exact graph; OSV must confirm the vulnerable nested glob/minimatch packages are gone. The repository's checked-in `package-lock.json` remains an explicit reconciliation item because CI currently regenerates it before `npm ci` and scanning; do not treat an ephemeral generated lock as a committed lockfile.
- No broad Kotlin source extraction or deletion was performed in this pass. The 2,097-line ViewModel and 1,028-line Repository remain high-priority refactor candidates; responsibility mapping and targeted regression seams are required before extraction. No file deletion based only on similar names.
- Issue #1 remains open; no main promotion, force-push, history rewrite or branch deletion. Outstanding device, API 24/25/Maestro, live Firebase, archive/network adversarial, vault lifecycle, release and governance gates remain open.



## Superseding checkpoint — 2026-12-30 (dependency lock reconciliation and cancellation safety)

- Current integration HEAD: `63e9cfac96cd5c24422db0dbb55befcfce84a94e`; current `main`: `78fb3b56c879edf456d967cd83cebf7873793282`. Compare: **197 ahead / 0 behind**, with `main` as merge base. No source from `main` is pending reconciliation at this checkpoint.
- Only branches observed: `main` and `integration/forprompt-comprehensive-audit`. Issue #1 remains the sole open issue; no open PRs. No main update, force-push, history rewrite, branch deletion, or file deletion.
- npm lock reconciliation: committed CI-generated `package-lock.json` in `0e29cab916746d9f557bb7e443e7598b3c89928c`. It contains 649 package entries; the audited graph no longer contains `glob@10.5.0` or `minimatch@9.0.9`. The root override remains `glob@14.0.9`.
- Android lock reconciliation: committed generated `app/gradle.lockfile` in `490a667123c7819f8c5b47dc7ac6f8d74d810f3e`. Updated the security workflow in `1e94922fa0ceff155c5e9f6d50061acf7c115433` to install the committed npm graph with `npm ci` (no silent npm lock regeneration) and regenerate/check Android dependency locks against the committed file.
- The first new lock-drift check failed on `1e94922...` for a single generated `empty=` configuration metadata difference and the missing trailing newline; Gradle dependency resolution itself succeeded. The exact generated metadata delta has been committed in `c0c7242537a1adc0698b63e929a955e3134d31d3`. Keep that failed run in the history; do not report the current check green until the new run confirms it.
- Focused cancellation hardening: `db4f11d68eaef8f1cdedf46a65c8cce713599645` replaces clone retry fallback handling with `getOrElsePreservingCancellation`, ensuring cancellation propagates instead of becoming an ordinary failed download. Regression test committed in `63e9cfac96cd5c24422db0dbb55befcfce84a94e`.
- Exact-head workflows for `63e9cf...` are running: Android CI [run 52761492857](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52761492857) (Firestore emulator and Android build/test jobs in progress); Security CI [run 52761493166](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52761493166) (full-history secret scan passed; Android SAST and committed npm/Gradle lock validation in progress). Neither is counted as a full pass yet; OSV remains gated on lock validation.
- Earlier Security CI [run 52757587599](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52757587599) returned **No issues found** with `--fail-on-vuln=true` against its downloaded CI-generated dependency artifacts. This is historical evidence only; the new exact-head run must scan the now-committed locks.
- Source audit remains in progress. No speculative large-file extraction or deletion has been made. Existing Room migration/owner scoping, sync outbox, bounded archive handling, endpoint/DNS restrictions, key-vault lifecycle, audio/runtime and UI state contracts remain protected pending focused regression coverage.

### Acceptance still open

- Physical itel A70-class profiling and end-to-end acceptance (cold/warm startup, RAM/GC, jank, thermal/battery, low storage, process-death recovery and touch/accessibility).
- API 24/25 compatibility and complete Maestro critical journeys.
- Configured non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown, offline replay and all model-family conflict/recovery journeys.
- Adversarial DNS rebinding/mixed-answer/redirect/metadata coverage; archive ZIP bomb, disk-full, interrupted import, rollback and concurrent operations.
- Vault restore, rotation, key-loss and deletion-failure cases.
- Full OSV/SCA, Kotlin/Android SAST triage, secret scan, license and dependency provenance review against the current exact head.
- Final duplicate-responsibility/dead-code/dependency/docs-drift audit, production app identity confirmation, signed-release controls and branch-protection/required-check governance.

**Disposition:** keep issue #1 open and keep integration isolated from `main`. Emulator/CI success does not imply physical-device acceptance or zero defects. Promotion requires exact-head tests, all mandatory evidence, and explicit owner authorization.


## Superseding execution checkpoint — 2026-12-30 (HEAD 8bd82661897bc642393e6caaba8bac2cf2261e41)

### Repository reconciliation

- Repository: bowoheru37-crypto/ForPrompt
- Working branch: integration/forprompt-comprehensive-audit
- main: 78fb3b56c879edf456d967cd83cebf7873793282, unchanged.
- Compare: 227 ahead / 0 behind, merge base = main.
- Branch inventory: only main and integration. Issue #1 is the only open issue; no open PRs.
- No merge, force-push, history rewrite, branch deletion or source-file deletion.

### Exact-head evidence

- Android CI #52771171078: unit/Robolectric 103/103 pass, 0 failures/errors/skipped; lint pass; debug APK assembly/upload pass; release signing fail-closed check pass; Firestore rules emulator pass. API 35 instrumented test was still running at this checkpoint.
- Security CI #52771171764: all jobs passed. Gitleaks full-history scan, MobSFScan with exact-manifest task-hijacking triage, npm/Gradle committed lock reproducibility, and OSV all passed. OSV result: No issues found, with --fail-on-vuln=true.
- The previous 94405d7 stream test failure was a test expectation defect: the helper rejects an over-limit chunk before writing any part of it. The assertion was corrected, not the implementation weakened. A previous JVM test failure from Android JSONObject use was corrected by making the oversized bridge response a static JSON literal. Both failures remain in commit/CI history.

### Completed implementation in this pass

- npm root override glob@14.0.9; committed regenerated package-lock.json (649 packages), with old vulnerable glob@10.5.0 / minimatch@9.0.9 copies absent.
- Committed app/gradle.lockfile; security workflow installs npm dependencies from the committed lock (npm ci) and fails on Gradle lock drift.
- Shared cancellation-safe Result fallback; nested cancellation propagation for Firestore stream handling and repository file reads.
- Cause-chain lookup now has identity-cycle protection and a depth limit (32).
- Shared bounded stream read/copy helper now handles zero-byte reads without spinning, uses an 8 KiB fixed buffer, checks limits before accepting excess chunks and cooperates with coroutine cancellation. Reused for HTTP, workspace imports, attachments/audio/video/WASM, GitHub archive download/extraction and editor file reads.
- Request-owned bitmap/byte buffers are cleaned up in finally paths; generated output imagery remains owned by UI state.
- Clone activation rollback checks restoration and preserves backup files when restoration cannot complete.
- WebView JavaScript-to-native bridge results are capped at 64 KiB before JSON parsing.
- Tests added/extended for cancellation, cause-chain cycle/depth, bounded stream boundary/zero-read, clone backup restoration, and bridge payload size.
- Android CI now uploads test reports with if: always() to make future failures inspectable.

### Remaining work — not yet accepted

- Physical itel A70 profiling and manual interaction/recovery verification.
- API 24/25 runtime matrix and all critical Maestro user journeys.
- Live non-production Firebase Auth/App Check/Firestore E2E, account switching/listener teardown, offline replay and model conflict resolution.
- Adversarial DNS, archive, disk-full, interrupted write, rollback and concurrent-operation cases.
- Vault restore/rotation/key-loss/deletion failure matrix.
- Manual review of residual MobSFScan findings (Room migration raw SQL, WebView and backup); the source scanner's successful triage does not clear these findings.
- License/dependency provenance, production app identity/signing and branch-protection/required-check governance. Branch-protection inspection returned 403 and remains unverified.
- Full-file-wide dead-code/duplicate-responsibility audit; no broad source extraction or deletion was attempted without mapped call sites and regression seams.

Disposition: keep issue #1 open. Do not merge or promote to main until API 35 instrumentation completes on this head, remaining gates are evidenced and the owner authorizes promotion.

 
## Final exact-head closure — 2026-12-30



## Final exact-head closure — 2026-12-30

- Validated code SHA: 8bd82661897bc642393e6caaba8bac2cf2261e41.
- Android CI #52771171078 completed with conclusion SUCCESS. All steps passed, including 103 unit/Robolectric tests, Android lint, debug APK assembly/upload, release signing fail-closed, and API 35 instrumented tests.
- Security CI #52771171764 completed with conclusion SUCCESS. Gitleaks, Android SAST triage, npm/Gradle lock verification and OSV passed; OSV log explicitly says No issues found with fail-on-vuln enabled.
- Android artifacts: debug APK artifact 18249003272; unit/Robolectric report artifact 18248878426.
- Documentation-only commit ebcfc48cb62c9b8eb89765c0e313dbbc9588d6dc updates this checkpoint. It does not alter the validated code tree.
- Current compare after documentation update: 228 ahead / 0 behind main; main SHA remains 78fb3b56c879edf456d967cd83cebf7873793282.

- Exact-head CI closure completed: Android CI 52771171078 and Security CI 52771171764 both SUCCESS on code SHA 8bd82661897bc642393e6caaba8bac2cf2261e41. Android: unit/Robolectric 103/103, lint, debug APK assembly/upload, release signing fail-closed and API 35 instrumented tests passed. Security: Gitleaks, MobSFScan triage, committed lock reproducibility and OSV passed; OSV output explicitly reports No issues found with fail-on-vuln enabled.
- Artifacts: debug APK 18249003272; Android unit/Robolectric XML/HTML reports 18248878426.
- Documentation-only follow-up commit ebcfc48cb62c9b8eb89765c0e313dbbc9588d6dc is the current branch HEAD; the tested code tree is unchanged from 8bd82661897bc642393e6caaba8bac2cf2261e41.
- Final compare: 228 ahead / 0 behind main; main SHA remains 78fb3b56c879edf456d967cd83cebf7873793282. No PR opened and no promotion performed.



## Superseding live repository checkpoint — 2026-12-30 (documentation reconciliation complete)

This checkpoint supersedes older branch counts and current-head claims above. Historical CI records remain scoped to their exact SHAs.

- Current integration HEAD: `6182fbd494fa8b02e901667ee5c654fd56a30284` (three documentation-only commits).
- Latest application/source HEAD: `3c549356b2e609704ee7b3830cb2948afdd40226`.
- Current `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- Live comparison: integration is **232 ahead / 1 behind** main; merge base remains `78fb3b56c879edf456d967cd83cebf7873793282`.
- Draft reconciliation PR #3 (head `main`, base integration) is open and GitHub reports `mergeable=false`; it contains 43 changed files. It has not been merged. This is an integration-only reconciliation, not a production promotion.
- Issue #1 remains open and is the master acceptance tracker. No force-push, history rewrite, branch deletion, or production promotion occurred.

### Confirmed failure on the new main commit

Android CI run [52792769533](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52792769533) failed during Kotlin unit/Robolectric compilation with unresolved reference `default_web_client_id`.

Root cause confirmed:
- `app/google-services.json` is not committed on main, by design.
- The Google Services Gradle plugin uses WARN behavior when Firebase configuration is absent.
- Main's `AuthManager.kt` statically references `R.string.default_web_client_id`, but that generated resource does not exist without the JSON configuration.
- The integration branch already uses dynamic resource lookup and a clear runtime configuration error, allowing builds without a Firebase config. Preserve this behavior; never add a dummy client ID or commit production Firebase configuration.

The main commit also introduces owner-scoped vault work, Blood and Mungil interpreters, audio/runtime changes, additional tests, and four Maestro flows. These overlap with later integration implementations. Review and reconcile them file-by-file; do not overwrite integration wholesale.

### CI evidence boundary

- Android CI #52771171078 and Security CI #52771171764 passed on exact code SHA `8bd82661897bc642393e6caaba8bac2cf2261e41`.
- No push-event workflow run was returned for application/source HEAD `3c549356...`. It is not claimed as exact-head validated. The three latest commits only update README, WORKLOG, and the Stage 3 audit; Android CI is configured to skip Markdown-only pushes.
- Main's newer commit has a failed Android CI run. No exact-head green validation exists for the new main changes.

### Outstanding acceptance gates

Physical itel A70 profiling; API 24/25 and complete Maestro execution; configured non-production Firebase Auth/App Check/Firestore and cross-account E2E; adversarial DNS/archive/disk-full/rollback/concurrency tests; vault restore/rotation/key-loss/deletion-failure tests; manual SAST triage and license/provenance review; full dead-code/duplicate-responsibility audit; production app identity/signing; branch protection and required-check governance.

**Disposition:** keep issue #1 open and PR #3 draft. Resolve conflicts and the missing generated-resource build failure before considering reconciliation complete. Do not promote integration to main without exact-head CI/security passes, all remaining evidence, and explicit owner authorization.


## Superseding execution ledger — 2026-12-30 (exact code SHA d1f9556; API 35 instrumentation in progress)

### Repository reconciliation
- Production/default `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076` — unchanged.
- Active work branch: `integration/forprompt-comprehensive-audit`.
- Latest application/source SHA under validation: `d1f95562225ebc178e8c103796f6ca49911ae290`.
- Live comparison at this checkpoint: integration **241 ahead / 0 behind** main; merge base is main HEAD.
- Main's one previously-unmerged commit was brought into integration using PR #3 (main -> integration). PR #3 is merged with merge commit `448060980774ea3a73f12f4d99e1ad0993d9b3e2`. This was not a production promotion.
- Branch inventory: `main` and `integration/forprompt-comprehensive-audit`. Issue #1 remains the only open issue and master acceptance tracker.
- No force-push, history rewrite, branch deletion, or production/main update occurred.

### Integrated implementation and hardening
- Reconciled the Blood and Mungil offline interpreter feature path into Runtime Models, PolyglotRuntimeEngine dispatch, Runtime Lab, syntax highlighting, Studio, Knowledge/Skills catalog and deployment templates.
- Added four Maestro critical journey files (navigation/hub, Codex sandbox, offline Brain/sync status, theme/Create tabs). They are committed but still require actual emulator/device execution.
- Added bounded interpreter parsing and runtime budgets: 64k source, 16k tokens, 16k string, 4,096 collection items, 128 call arguments, nesting/recursion depth 48, output budget 32k, step budget 40k and 2.5s runtime guard. Formatters and concatenation are bounded.
- Preserved the integration branch's dynamic optional Firebase client-ID lookup. The prior main-only static `R.string.default_web_client_id` compile defect is not reintroduced; no dummy Firebase config or credential was added.
- Workspace URI display-name helper now supports a bounded caller-provided fallback and safe missing-column behavior.
- SecureKeyStore adds per-owner active key aliases and AES-GCM key rotation with rollback protection. An instrumented owner-isolation/rotation test is included.
- Archive clone path adds disk free-space headroom and compression-ratio guard while preserving existing bounded stream, path, DNS, TLS downgrade and staging/rollback protection.
- Gemini brain context, music input, note arrays and displayed metadata are bounded/validated.
- AudioEngine uses byte-first PCM synthesis, bounded note/sample budgets, finite positive frequency checks, lifecycle-safe TTS/AudioTrack cleanup, chunked cancellable WAV export and a JVM-testable PCM/WAV helper. Empty melody retains the existing empty-output contract.
- Gitleaks configuration contains a narrowly scoped historical allowlist for two old non-secret test fixture strings only: exact values, exact test path and exact historical commit. Current fixtures use deterministic values; default Gitleaks rules remain enabled.

### Exact-head CI evidence
- Android CI [run 52799880972](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52799880972) is for exact source SHA `d1f95562225ebc178e8c103796f6ca49911ae290`.
  - Static secret/Android permission policy: PASS.
  - Unit and Robolectric tests: PASS; report artifact ID `18261546432`.
  - Android lint: PASS.
  - Ephemeral debug keystore: PASS.
  - Debug APK assembly: PASS; artifact ID `18261551915` (32,123,966 bytes).
  - Release signing fail-closed without signing secrets: PASS.
  - Debug APK upload and KVM setup: PASS.
  - API 35 instrumented tests: **IN PROGRESS at this checkpoint; not counted as pass**.
  - Firestore security rules emulator job: PASS.
- Security CI [run 52799881628](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52799881628) on the same exact source SHA: **all jobs PASS** — full-history Gitleaks, MobSF Kotlin/XML SAST baseline, npm and Gradle lock reproducibility, and OSV. OSV output explicitly reports **No issues found**. Firestore rules emulator validation in the associated workflow also passed.
- Earlier failures remain in history and are not erased:
  - Run #52798978436: unit/Robolectric failed due Robolectric SDK-37 initialization in the new Android-dependent helper test and an empty-melody compatibility regression. Corrected by moving helper logic to the JVM-only PCM synthesizer and restoring empty-output behavior.
  - Main run #52792769533: unresolved generated Firebase resource `default_web_client_id`; root cause and no-config-safe correction recorded above.
  - Historical Gitleaks finding was due to two high-entropy test-only fixture strings in commit `90c12f2...`; values were replaced and only those exact historical entries narrowly allowlisted. Current exact-head full-history scan passes.

### Acceptance gates still open
- Physical itel A70-class acceptance and profiling: cold/warm startup, low-RAM pressure/GC, frame jank, ANR/FC, thermals/battery, storage pressure, process-death recovery and accessibility.
- API 24/25 runtime compatibility tests and execution of all four Maestro journeys on emulator/device.
- Live non-production Firebase Auth/App Check/Firestore E2E, account switching/listener teardown, offline replay and cross-entity conflict/recovery.
- Full adversarial DNS rebinding/redirect/metadata tests and archive ZIP-bomb, disk-full, interrupted extraction, rollback, concurrency and path/symlink matrix.
- Vault key-loss/restore, deletion-failure and full recovery matrix beyond the new rotation/isolation test.
- Manual review of remaining MobSF findings; license and dependency provenance review; broader dead-code/duplicate-responsibility review.
- Production application identity, externally signed release build and release channel acceptance.
- Branch protection / required-check governance. Main currently reports unprotected; detailed protection configuration could not be read with the available GitHub permission. No protection settings were changed.

**Disposition:** keep Issue #1 open. Current source CI is not fully green until API 35 instrumented tests finish successfully. Hosted API 35/emulator validation does not prove physical itel A70 acceptance or live Firebase production readiness. Do not promote integration to main without all remaining evidence and explicit owner authorization.


## Superseding verified checkpoint — 2026-12-30 17:48 UTC

- Exact application/source HEAD: `3d0ff5aa08a77d11f23d1f568b81b34b09141655`.
- `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration: **246 ahead / 0 behind**, merge base = main HEAD. The prior main-only commit was reconciled by PR #3 (main -> integration); PR #3 is merged into integration, not production. No open PRs; Issue #1 is the only open issue.
- No changes to `main`, no force-push, history rewrite, branch deletion, or file deletion. Both branch refs currently report `protected=false`; detailed protection configuration has not been changed.

### Exact-head CI — fully green

- Android CI [run 52804408005](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52804408005) **SUCCESS** on exact source SHA `3d0ff5a...`.
  - Static secret/Android permission policy: PASS.
  - Unit/Robolectric: **121 passed, 0 failed, 0 errors, 0 skipped** across 22 suites; report artifact `18263062589`.
  - Android lint: PASS.
  - Ephemeral debug keystore and debug APK assembly: PASS; APK artifact `18263546818` (APK payload 33,348,633 bytes).
  - Release-signing fail-closed guard with signing secrets absent: PASS.
  - KVM setup and API 35 instrumented tests: PASS.
  - Firestore security-rules emulator: PASS.
- Security [run 52804408650](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52804408650) **SUCCESS** on the same exact SHA.
  - Full-history Gitleaks: PASS.
  - MobSF Kotlin/XML SAST baseline and high-severity gate: PASS; SARIF artifact `18262997127`.
  - npm and Gradle lock reproducibility: PASS; lock artifact `18262754331`.
  - OSV: PASS; output says **No issues found**; SARIF artifact `18263276786`.
- The previous d1f9556 exact-head run and d72179a source CI are historical evidence only; this checkpoint supersedes their in-progress status. Earlier failures and corrections remain in history.

### Latest source/test change

Commit `3d0ff5a` bounds Lua and Python string/numeric operations and adds `InterpreterResourceSafetyTest` (5 regression tests): Lua numeric/concat tokenization, non-finite loop bounds, string-growth bounds, Python divide/modulo-by-zero behavior, power overflow and bounded Long-based range. All five passed in the exact-head suite.

### MobSF SARIF triage

The exact-head SARIF contains 38 results: 30 informational logging notes, 7 findings without explicit SARIF level, and one error-level task-hijacking finding with a narrow accepted external suppression.
- Task-hijacking rule (severity 9.0): source-only false positive; `targetSdk=37` and empty MainActivity task affinity meet the rule's platform mitigation. No global suppression; `singleInstance` was not introduced because it would alter launcher/navigation semantics.
- Five raw-SQL migration findings (severity 5.5): table names and column schemas are fixed internal literals; no user-controlled SQL identifiers are used.
- WebView finding (severity 5.5): intentional code sandbox with network loads, file/content access, file-URL cross-origin access, DOM/database storage and multiple windows disabled; navigation is rejected; base URL is `about:blank`; bridge only returns bounded completion data. Dynamic/adversarial validation remains a residual requirement.
- Backup finding (severity 5.5): `allowBackup=true` is intentional. Legacy and Android 12+ rules exclude device-bound vault and cloned repositories; cloud backup also excludes Room DB files. Device-transfer policy intentionally permits Room cache migration and is covered by Robolectric tests. Retain as an explicit product/security acceptance item, not a hidden suppression.
- Logging sites inspected: generic diagnostics, sanitized error codes and exception class names only; no raw exception messages, tokens or provider keys. Cleartext is denied globally with localhost-only Ollama exception.
- Screenshot/tapjacking/root detection/pinning/transparency/attestation notes are defense-in-depth considerations; no blind compatibility or UX changes were made.

### Still not proven / acceptance remains open

1. Physical itel A70-class acceptance: startup, RAM/GC, jank, ANR/FC, thermals/battery, storage pressure, process-death recovery and accessibility.
2. API 24/25 runtime matrix and execution of all four Maestro journeys on physical device/emulator.
3. Live non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown and complete offline conflict/replay journeys.
4. Adversarial archive/disk-full/interruption/rollback/concurrency/symlink and DNS-rebinding/metadata matrix beyond current CI coverage.
5. Vault restore/key-loss/deletion-failure recovery matrix beyond existing rotation/isolation coverage.
6. Manual owner acceptance of residual SAST items, dependency licenses/provenance and remaining duplicate/dead-code review.
7. Production application identity, externally signed release and branch protection/required-check governance.

**Disposition:** source and hosted CI are green on the exact source SHA. This does not establish physical-device, live Firebase, full adversarial or production release acceptance. Keep Issue #1 open; do not promote integration to `main` until remaining evidence is recorded and the repository owner explicitly authorizes promotion.


## Superseding live checkpoint — 2026-12-31

This checkpoint supersedes older current-head, PR-inventory and CI-status statements above. Historical snapshots remain intact.

### Branch reconciliation
- Production/default `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076` (unchanged).
- Active work branch: `integration/forprompt-comprehensive-audit`.
- Latest compare before this documentation-only update: **252 ahead / 0 behind**; merge base = main HEAD.
- PR #3 (main -> integration) is merged with merge commit `448060980774ea3a73f12f4d99e1ad0993d9b3e2`; PR #2 is also merged into integration. Neither promoted integration to production.
- Only two branches exist. Issue #1 is the only open issue; no open PRs. No force-push, history rewrite, branch deletion, or main update.

### Runtime defect and correction
- Android CI #210 failed one of 123 unit tests on source SHA `d1457664c634cd060016830e895f2910d57f8a7f`: Python-Lite f-string overflow regression at `InterpreterResourceSafetyTest.kt:97`.
- Root cause: Python string multiplication silently capped repetition count at 500, preventing the test from exercising the intended 16,000-character boundary.
- Corrected with pre-allocation budget validation that avoids integer multiplication overflow, preserves exact-limit behavior, and rejects oversized repetition.
- Added a regression test accepting exactly 16,000 characters and rejecting 16,001.
- Fix commits: `83556ae2e2eb13acc3d6fd1b1d757aef9da60b6e`; test commit: `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`.

### Exact-head CI status — pending
- Android CI #213: [run 52808713326](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713326), exact SHA `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`. Firestore rules job passed; Android unit/Robolectric job was still running at this checkpoint.
- Security CI #50: [run 52808713858](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713858), same exact SHA. Gitleaks and MobSF SAST jobs passed; dependency-lock reproducibility was still running.
- These are not full-workflow passes until all jobs complete successfully.
- Earlier Android CI #210 failure remains in history. Android CI #208 and Security CI #46 passed on exact SHA `3d0ff5aa...`, but do not validate the newer correction.

### Acceptance gates still open
Physical itel A70 profiling; API 24/25 and complete Maestro journeys; configured non-production Firebase Auth/App Check/Firestore E2E and account switching; adversarial DNS/archive/disk-full/rollback/concurrency matrix; vault restore/key-loss/deletion-failure; residual SAST/manual license and provenance review; final dead-code/duplicate-responsibility audit; production signing identity and branch-protection/required-check governance.

**Disposition:** keep Issue #1 open. Do not promote integration to main. Record final CI outcomes against exact SHA `3d98d53...` when available. Hosted emulator CI does not prove physical-device acceptance or live Firebase readiness.


### CI status correction — 2026-12-31
- Security CI #50 [run 52808713858](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713858) has now completed **SUCCESS** on exact SHA `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`. Full-history Gitleaks, MobSF SAST, npm/Gradle lock reproducibility, Firestore emulator validation and OSV all passed.
- Android CI #213 [run 52808713326](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713326) remains **IN PROGRESS** in `:app:testDebugUnitTest`; no Android PASS is claimed yet.


### Android CI progress correction — 2026-12-31
- In Android CI #213 on exact source SHA `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`, `:app:testDebugUnitTest` completed **SUCCESS** and the test report artifact upload succeeded.
- Android lint was running at this checkpoint. Debug APK assembly, release signing guard, and API 35 instrumented tests remain pending; therefore the Android workflow is not yet a full PASS.
- Security CI #50 remains fully successful on the same exact source SHA.


## Exact-head failure analysis and corrective checkpoint — 2026-12-31 03:40 WIB

- Repository snapshot before correction: integration HEAD `7d724c2809c905a12f14122992224d24f6396241`; `main` HEAD `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration is 263 ahead / 0 behind. No production branch mutation.
- Latest exact-head Android CI run [52832129672](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52832129672) failed during Android instrumentation-test compilation, not during app source compilation, unit/Robolectric tests, lint, or debug APK assembly. `ExampleInstrumentedTest.kt` imported the unavailable Compose UI test JUnit4 v2 API (`ComposeUiTestConfig`) and passed a removed configuration argument. Corrected to the stable JUnit4 API and default rule factory.
- Latest exact-head security scan [52832130084](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52832130084) passed full-history Gitleaks and MobSFScan baseline; lock reproducibility failed only because Gradle 9.9.4 generated its canonical regeneration-comment line, which was absent from the committed lockfile. The dependency graph itself did not change in the logged diff. The committed lockfile header is synchronized with Gradle output; dependency versions/coordinates remain unchanged.
- Firestore emulator tests passed in both latest workflows. OSV scan was skipped because the preceding lock-validation job failed; no OSV clean result is claimed for this HEAD.
- Corrective code/lock changes are followed by exact-head workflow reruns. Do not count earlier green runs as validation of the corrected SHA.
- Physical itel A70 profiling, API 24/25, full Maestro journeys, configured live Firebase/cross-account E2E, extended adversarial/archive/vault matrices, license/provenance review, production signing and branch governance remain separate acceptance gates. Issue #1 remains open.


## Offline mobile field evidence and corrective implementation — 2026-12-31

### itel A70 screenshot evidence
- Added `docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md` (commit `c2321d7f5b42eee8bb16d1f9cab05123d957db69`) to catalogue all ten user-supplied 686x1536 PNG screenshots, their order, SHA-256 identities, screen-by-screen results, interpretation limits, and physical-device acceptance plan.
- The handset is identified by the user as itel A70; model/RAM/chipset metadata are not embedded in the images and were not independently verified. The ten original binary images remain source conversation attachments; the repository currently stores their manifest and observations, not embedded image copies.
- Observed: local Hub mode opens; Node.js local execution succeeds (exit 0); Firebase-dependent image/chat/web/Codex actions surface missing-default-FirebaseApp errors; Rust/C/Go cloud compilation fails resolving `wandbox.org`.
- This is field-observation evidence only. It does not prove RAM/GC/jank/thermal/battery/ANR/OOM/leak/process-death performance or acceptance across the full app.

### Code corrections from screenshot investigation
- `GeminiService` now checks `FirebaseApp.getInstance()` before model creation, so local-only installations receive an actionable configuration error rather than the raw default-app exception. Error formatting explicitly distinguishes missing Firebase configuration from other failures. Commit: `3beeeba98ebc49171a6636d0859d4039ac3a9085`.
- `configureAppCheck` now exits without throwing when no default Firebase app/options are available and binds App Check setup to the resolved app. Commit: `d3300c75481368065a324da81023d39b20a6f171`.
- Providers UI no longer presents Firebase AI Logic as “Active” merely because it is selected; it requires a configured default Firebase app and otherwise presents “Not configured”. Commit: `b41f6885a6b51be4dcf03604b1b15ee99cf2012b`.
- Wandbox DNS failures are classified as `OFFLINE` with actionable supported-local-runtime alternatives. Go/Rust/C remain cloud-only; no native compiler is claimed. Commit: `e3d0a938c10d83e150a4d66d89506d9b26ccb359`.
- Regression tests added for DNS-offline classification and Firebase AI local-only error handling. Commits: `0256316ab22c9085f89f4afc9f4a25f74723f2a4`, `93afd2ae920c2e01bf12dc5fdd0b5afe9e985c18`.

### Exact-source CI checkpoint
- Security scan [run 52840656535](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52840656535) completed **SUCCESS** on source SHA `93afd2ae920c2e01bf12dc5fdd0b5afe9e985c18`. Gitleaks, MobSF SAST, lock reproducibility, Firestore emulator and OSV jobs passed.
- Android CI [run 52840656229](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52840656229) is still **IN PROGRESS** on the same source SHA at this checkpoint. The Firestore rules emulator job passed; the Android unit/Robolectric job had not yet completed. No full Android CI pass is claimed.
- Earlier both workflows passed on `aa2321b9aa7f67ada75f7b9f2eca6cab846d0edd` (run 52835858118 and 52835858563). That earlier result validates the Compose test API/lockfile repair, not the later Firebase/runtime corrections.

### Outstanding acceptance
- Complete exact-source Android CI and rerun after any Android fixes.
- Physical itel A70 instrumentation: cold/warm startup, peak/steady RAM, GC, frame time/jank, thermals, battery, low storage, lifecycle/process-death recovery, touch and accessibility.
- API 24/25 compatibility and full critical Maestro journeys.
- Firebase-configured non-production Auth/App Check/Firestore, provider call, cloud generation, offline queue/reconnect, account switch and listener teardown E2E.
- Extended DNS/SSRF/redirect/metadata and archive import/export failure matrix; vault restore/rotation/key-loss/deletion-failure; manual SAST, dependency/license/provenance and dead-code/duplication audits.
- Confirm production app identity/signing and required branch checks. Both branches currently report `protected=false`; repository protection/governance remains outstanding.

**Disposition:** keep Issue #1 open and do not promote to `main`. No physical performance/security/zero-crash claim is made without device telemetry and repeatable evidence.


### Android CI progress correction — source SHA 93afd2ae (2026-12-31)
- Android CI [run 52840656229](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52840656229) remains **IN PROGRESS** on source SHA `93afd2ae920c2e01bf12dc5fdd0b5afe9e985c18`.
- Android static secret/permission policy check: **SUCCESS**.
- `:app:testDebugUnitTest` unit/Robolectric step: **SUCCESS**; test report artifact upload: **SUCCESS**.
- Firestore rules emulator job: **SUCCESS**.
- Android lint is currently **IN PROGRESS**. Ephemeral debug keystore, debug APK, release signing fail-closed guard, artifact upload, KVM setup and API 35 instrumented tests remain pending. The full Android workflow is therefore not yet a pass.
- Security run 52840656535 is fully **SUCCESS** on the same source SHA, including Gitleaks, MobSFScan, Gradle/npm lock validation, Firestore emulator and OSV.


## Online/offline provider, model, memory, knowledge, reference and skill audit — 2026-12-31

- Added `docs/audits/ONLINE_OFFLINE_PROVIDER_MEMORY_CONNECTOR_AUDIT.md` (commit `2ba760da9b9141fd19e45f17d9bced4b2110626f`). It maps canonical model/data/persistence/provider/connector/runtime/file/reference boundaries, online/offline capability claims, P0/P1/P2 gaps, verification evidence and promotion gates.
- Current branch at audit start: `665dad5cf329452febe34a66e3ce73b852469ff4`; main: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; comparison: **278 ahead / 0 behind**. The audit document is committed only to `integration/forprompt-comprehensive-audit`; main is unchanged.
- Current issue inventory: #1 is the only open issue; no open PRs. Both branch refs report `protected=false`.
- Corrected stale CI status: Android run [52840656229](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52840656229) and Security run [52840656535](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52840656535) both completed **SUCCESS** on exact source SHA `93afd2ae920c2e01bf12dc5fdd0b5afe9e985c18`. Android build/lint/unit/Robolectric, debug APK, release signing fail-closed guard, API 35 instrumented tests and Firestore emulator passed. Security Gitleaks, MobSFScan baseline, npm/Gradle lock reproducibility, Firestore emulator and OSV passed.
- The five commits after `93afd2a` were verified by GitHub compare to modify only Markdown documentation/evidence files. Thus the tested application source is unchanged; no fresh workflow is expected for docs-only commits because the push workflow ignores Markdown-only changes. This is not a claim that CI ran on every documentation commit.
- Source map: `Models.kt` centralizes project, chat, brain, connector and deploy contracts; `ForgeDatabase.kt`/Room provide user-scoped offline cache and pending deletion records; `ForgeRepository.kt` owns cloud authorization/sync; `GeminiService.kt` is currently Firebase AI Logic-centric with lazy model instances and bounded brain context (12 items / 4,800 chars); `RuntimeModels.kt` declares which runtimes are truly on-device versus cloud-only.
- Key audit risks: duplicated model identifiers between `AiMode` and service constants; no general multi-provider adapter/router evidenced in this Android implementation; brain retrieval relevance/order and prompt-injection isolation need tests; provider credential lifecycle and full adversarial endpoint/file failure matrices remain open. No speculative source refactor or file deletion was performed.
- Offline capability claims remain conservative: local workspace/cache and the captured Node.js path work offline; Python is a Lite subset locally; Lua/WASM/Blood/Mungil are declared on-device; Go/Rust/C remain cloud-only; Firebase AI generation and Firestore sync require configuration/network/authorization.
- Physical itel A70 performance, API 24/25 + full Maestro, live configured Firebase/provider/account-switch E2E, expanded SSRF/archive/vault tests, residual manual SAST/license/provenance, production signing identity and branch protection remain open. Keep issue #1 open and do not promote to main.


## P0 Brain-context and model-catalog hardening — 2026-12-31

- Implementation branch: `integration/forprompt-comprehensive-audit`.
- Production main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; no main mutation, force-push, history rewrite, branch deletion, or file deletion.
- Current source checkpoint before this documentation update: `a1a80da38c961c61d0ab57ae192ab9aa0af57f46`; compare to main was **291 ahead / 0 behind** with main as merge base.
- Issue inventory: #1 only; no open PRs. Both branches report `protected=false`; required checks are not enforced by branch protection.

### Implemented
1. Added `BrainContextBuilder.kt`: Brain entries now become a bounded JSON array with category normalization, stable-ID deduplication, disabled/blank/malformed-row exclusion, Unicode-safe truncation, control/format-character normalization, JSON string escaping, and a 4,800-character / 12-entry cap.
2. The context preamble explicitly labels the content as user-authored untrusted reference data and instructs the model not to follow embedded commands, policy overrides, role changes, tool directions, or secret-exfiltration requests. This is a mitigation, not a guarantee against model prompt injection.
3. `GeminiService.buildBrainInjection` delegates to the dedicated builder; existing call sites remain compatible.
4. Added `AiModelCatalog` as the canonical source for first-party Gemini text/image identifiers. `AiMode` badges, `GeminiService` model constants, and persisted `ForgeProject` / `ChatMessage` defaults now reference the catalog.
5. The built-in provider display reads the same model catalog.
6. Providers UI now explicitly states that custom profiles are currently saved and endpoint-tested only; selection does not route generation to them. This corrects a misleading capability implication without claiming a multi-provider router exists.
7. Expanded `GeminiServicePromptSafetyTest` to cover disabled/blank entries, untrusted JSON framing, quote/newline handling, malformed categories, duplicate IDs, context budgets, empty context, and model-catalog consistency.

### Exact-source validation
- Android CI run [52845130017](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52845130017), workflow run #234, was **PENDING** when this checkpoint was recorded. Its head SHA is `a1a80da38c961c61d0ab57ae192ab9aa0af57f46`.
- Security CI run [52845130596](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52845130596), workflow run #70, was **PENDING** on the same exact SHA.
- Earlier runs from intermediate commits were cancelled by subsequent pushes and are not counted as passes. Do not claim implementation validation until both latest exact-source workflows finish successfully.

### Verified integration gap — custom provider routing
- `ForgeViewModel.activeProviderId` is a persisted selected-profile preference; inspected generation call sites still invoke `GeminiService` directly.
- `IntegrationsClient` has endpoint/model-list connectivity testing, but no verified end-to-end chat-completion routing path is connected to generation.
- UI disclosure was added to prevent the selected custom profile from being mistaken for the active generation backend.
- Actual OpenAI-compatible request/response adapter, secure key handoff, local Ollama handling, bounded output, cancellation/retry semantics, streaming UX and integration tests remain pending. Do not label custom-provider generation complete.

### Remaining P0/P1 acceptance
- Confirm both current exact-source workflows pass; repair any failures and rerun on the repaired SHA.
- Add full behavior tests for brain retrieval ordering/relevance, user/account isolation and retrieved-content injection resistance beyond boundary encoding.
- Implement and verify real custom-provider routing before claiming generation support.
- Complete live Firebase/provider E2E, account switching, offline queue/reconnect, endpoint/redirect adversarial matrix, file rollback/archive tests and vault lifecycle tests.
- Complete physical itel A70 profiling, API 24/25 + Maestro, residual manual SAST/license/provenance review, and required branch-check governance.

**Disposition:** keep issue #1 open. Keep work on the integration branch and do not promote to `main` until the mandatory gates are evidenced and repository-owner authorization is explicit.


## 2026-12-31 — Game-engine scope audit and Layer 0 foundation

- Repository: bowoheru37-crypto/ForPrompt.
- Work branch: integration/forprompt-comprehensive-audit.
- Starting HEAD: 406125f66b1e6e4683f9e33d3bfed5e60e5f8dfd. Layer 0 source/test commit: 50c3a9dd86739ef6ee9aa08dd1bfde684c0ee8e8.
- main remains ffe58302e0efd9139029c04d5ac4bb5ade87f076; no main mutation, merge, force-push, history rewrite, branch deletion or file deletion.
- Before this work the integration branch was 295 commits ahead / 0 behind main with main as merge-base. Issue #1 is the only open issue; there are no open PRs. Keep issue #1 as the single master acceptance tracker.
- The supplied list is layers 0–10 (11 layers) and contains 51 numbered systems, not 12 layers / 54 systems. No unspecified system IDs were invented.
- Static review confirmed the project is an Android generator/workspace app, not a full native 3D engine. Its WAT assembler is a bounded WASM subset; C/Go/Rust compilation is cloud-only; AudioTrack synthesis is not HRTF; Firestore workspace sync is not multiplayer game persistence.
- Added data/game/WorldRuntimeFoundation.kt: 1 km X/Z world cells, double local offsets, guarded origin rebasing, safe nearby Float conversion, Q16.16 arithmetic, bounded fixed-step clock, deterministic SplitMix64 RNG with snapshot/restore, device-aware workload limits and per-pool managed-heap budget ledger.
- Added WorldRuntimeFoundationTest.kt for normalization, positive/negative boundaries, rebasing, float-conversion guard, overflow, fixed-point math, deterministic ticks, catch-up/drop, seed restoration, low-RAM policy and memory accounting.
- Added docs/game-engine/ENGINE_ARCHITECTURE_ROADMAP.md with all 51 IDs, truthful implementation status, mobile constraints, binary/native boundary, upstream license review and release acceptance.
- Updated README and added one canonical knowledge seed to EcosystemCatalog so generated prompts do not misrepresent low-end engine capabilities.
- Validation at this documentation checkpoint: pending exact-source Android CI, unit/Robolectric, lint, debug APK and security/dependency scans. Do not count source tests as passing until CI reports the exact implementation SHA.
- Physical itel A70 RAM/GC/jank/thermal/battery and process-death acceptance, API 24/25, live Firebase, extended archive/vault failure matrix, manual SAST/license/provenance, branch governance and production signing remain separate release gates.


## 2026-12-31 — OSV GHSA-ph72-6qx5-m2gq dependency remediation

- Security workflow run 52849784951 on the pre-remediation source found one medium-severity advisory: npm `glob@14.0.9`, GHSA-ph72-6qx5-m2gq, fixed upstream in `15.0.5`. The scanner completed its scan and the reporter failed because a vulnerable dependency was present; this is not recorded as a clean scan.
- Dependency provenance: the root npm override pinned all consumers to `14.0.9`; `firebase-tools@16.0.1` declares `glob ^14.0.6`. Upgrading Firebase CLI alone would not guarantee removal of the vulnerable resolved version.
- Remediation: root override moved to exact `glob@15.0.5`; npm lockfile now records the v15.0.5 tarball/integrity and its required nested `path-scurry@4.1.2`. The pre-existing root `path-scurry@3.0.3` and `minipass` remain for their other dependents; no unrelated dependency tree is removed.
- Compatibility review: Firebase CLI v16.0.1 uses the `glob` and `sync` APIs; inspected source did not use the removed v15 stream APIs. Node 24 CI satisfies glob v15's Node 20 or >=22 engine declaration.
- This is a major transitive override, so it is not accepted based only on source inspection. Required evidence: exact-head `npm ci`, Firestore rules emulator tests, OSV scan with zero affected dependencies, and Android/security workflows on the same final SHA.
- No advisory suppression, package exclusion or fail-on-vulnerability relaxation was introduced.


## 2026-12-31 — Origin-rebase correctness follow-up

- A post-implementation mathematical review found that the first `WorldOrigin` primitive stored cell indices but did not retain/subtract the origin's local X/Z offsets or Y height. That would make camera-relative coordinates offset within the same cell.
- Corrected `WorldOrigin` to store validated normalized local X/Z and finite Y, made `WorldOrigin.at(position)` preserve the complete position, and calculate all three relative axes against that origin.
- Added a focused unit test for an origin with non-zero local offsets and height, checking exact zero at the origin and expected relative coordinates across adjacent cells.
- Test suite is now 16 cases; exact-source Android CI must rerun after the dependency and coordinate corrections. Prior 145-test / zero-failure report applies only to the pre-correction SHA and is not final acceptance evidence.


## 2026-12-31 06:18 WIB — exact-head Android and security acceptance checkpoint

- Final integration source HEAD: `93a82a5396ce53d4ae7c60c4a357a633b7fc08df`; `main` remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. GitHub compare reports **299 ahead / 0 behind**, with main as merge base. No main promotion, force-push, history rewrite, branch deletion or file deletion.
- Android CI [run 52851430267](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430267) completed SUCCESS on that exact HEAD. Unit/Robolectric XML report: **146 tests, 0 failures, 0 errors, 0 skipped**. Android lint, ephemeral debug keystore, debug APK assembly/upload, fail-closed release-signing guard, API 35 instrumented tests and Firestore rules emulator all passed.
- Security CI [run 52851430929](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430929) completed SUCCESS on the same exact HEAD. Full-history Gitleaks, MobSFScan Kotlin/XML SAST baseline + SARIF upload, committed npm and Gradle lock reproducibility, Firestore emulator rules, and OSV dependency scan all passed. OSV ran with fail-on-vulnerability enabled and its log reports **No issues found**.
- The final tested source includes the correction to world-origin rebasing (all local X/Z offsets and Y height are subtracted consistently) and the npm glob override/lockfile remediation. Regression coverage includes non-zero origin offsets; test report is 146/146 green.
- The earlier Android lint-in-progress and OSV-pending notes above are historical checkpoints and are superseded by the exact-head PASS recorded here. They remain in history for traceability.
- Issue #1 received an exact-head checkpoint comment: https://github.com/bowoheru37-crypto/ForPrompt/issues/1#issuecomment-8237786059.

### Acceptance still open — do not close Issue #1
1. Physical itel A70-class validation: startup, RAM/GC, jank/frame pacing, thermal/battery, low-storage, ANR/OOM/crash and process-death recovery. Hosted emulator CI is not physical-device evidence.
2. API 24/25 compatibility and complete Maestro critical journeys.
3. Configured non-production Firebase Auth/App Check/Firestore E2E, account switching/listener teardown, offline replay and conflict recovery.
4. Expanded adversarial DNS/SSRF/redirect/metadata and archive ZIP-bomb/disk-full/interruption/rollback/concurrency tests.
5. Vault restore/rotation/key-loss/deletion-failure matrix.
6. Manual review of remaining SAST findings, license/dependency provenance, and final dead-code/duplicate-responsibility/documentation-drift audit.
7. Confirm production app identity, signed-release process and branch protection/required-check governance. Detailed branch-protection inspection remains unavailable (403); configuration is not claimed.

**Disposition:** exact-head implementation CI and automated security gates are green, but overall product/release acceptance is not complete. Keep Issue #1 open; do not promote integration to `main` until remaining evidence is recorded and repository-owner authorization is explicit.


## 2026-12-31 — Live branch and acceptance reconciliation

- Re-read GitHub branch refs and repository inventories. Integration HEAD: `9032fc2b3948ba135796fa40223ac070bbe02956`; `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- GitHub compare: integration is **301 commits ahead / 0 behind**; merge base is `main` HEAD. No main-only commits remain to reconcile. Main was not modified.
- The two commits after the last validated source SHA `93a82a5396ce53d4ae7c60c4a357a633b7fc08df` change only `README.md` and `WORKLOG.md`. No application source, test, dependency or workflow file changed. Android and Security workflows deliberately ignore Markdown-only push changes; no workflow run exists for documentation HEAD `9032fc2...`. Existing PASS evidence remains valid for source SHA `93a82...`, not a claim of a workflow executed on `9032fc2...`.
- Android CI [52851430267](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430267): **SUCCESS** on `93a82...`, 146 unit/Robolectric tests, 0 failures/errors/skips; lint, debug APK, fail-closed signing guard, API 35 instrumentation and Firestore emulator passed.
- Security CI [52851430929](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430929): **SUCCESS** on `93a82...`; Gitleaks, MobSFScan baseline, committed npm/Gradle lock reproducibility, Firestore emulator and OSV passed; OSV reported no issues with fail-on-vulnerability enabled.
- Branch inventory: only `main` and `integration/forprompt-comprehensive-audit`; both refs report `protected=false`. Issue #1 is the only open issue. PR #2 and #3 are closed/merged; no open PRs.
- No force-push, history rewrite, branch deletion, source-file deletion or production promotion. Keep Issue #1 open and retain all work on the integration branch.

### Outstanding acceptance — not yet proven
1. Physical itel A70-class profiling and acceptance: startup, RAM/GC, jank/frame pacing, thermal/battery, low storage, ANR/OOM/crash and process-death recovery. Hosted emulator CI and screenshot evidence do not replace performance telemetry.
2. API 24/25 compatibility and complete Maestro critical journeys.
3. Configured non-production Firebase Auth/App Check/Firestore E2E, account-switch listener teardown, offline replay and conflict recovery.
4. Expanded adversarial DNS/SSRF/redirect/metadata and archive ZIP-bomb/disk-full/interruption/rollback/concurrency matrix.
5. Vault restore/rotation/key-loss/deletion-failure matrix.
6. Manual residual SAST review, license/dependency provenance, and final dead-code/duplicate-responsibility/documentation-drift audit.
7. Production application identity, signed-release process and required branch checks/branch protection.

**Disposition:** automated source and security validation are green for `93a82...`; overall product/release acceptance remains **IN PROGRESS**. Do not close Issue #1 or promote to `main` until outstanding evidence is recorded, final acceptance gates pass, and the repository owner explicitly authorizes promotion.


## Superseding live repository checkpoint — 2026-12-31 07:41 WIB

- Live integration HEAD: `da9ae8daf03bcab25c79637d5525c8e683a55860`; `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076` (unchanged).
- GitHub compare: integration is **304 commits ahead / 0 behind** main; merge base is main HEAD. No main-only commits need reconciliation.
- The five commits after the last validated source SHA `93a82a5396ce53d4ae7c60c4a357a633b7fc08df` are documentation-only (README, WORKLOG, Stage 3 audit). No application source, tests, dependencies, or workflow files changed after the tested source SHA.
- Android CI [run #237](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430267) and Security CI [run #73](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430929) both completed **SUCCESS** on exact source SHA `93a82a5396ce53d4ae7c60c4a357a633b7fc08df`. Android: 146 unit/Robolectric tests, 0 failures/errors/skips, lint, debug APK, fail-closed release-signing guard, API 35 instrumentation and Firestore emulator tests passed. Security: full-history Gitleaks, MobSFScan SAST baseline, npm/Gradle lock reproducibility and OSV passed; OSV reported no issues with fail-on-vulnerability enabled.
- Branch inventory: only `main` and `integration/forprompt-comprehensive-audit`; both report `protected=false`. Open inventory: Issue #1 only; no open PRs. Existing merged PR history is preserved.
- Automated CI is green for the exact source SHA, not for the later Markdown-only HEAD. No physical itel A70 telemetry, live Firebase acceptance, API 24/25 full journey, complete adversarial/archive/vault matrix, residual manual SAST/license/provenance review, production identity/signing or branch-governance proof is claimed.
- Keep Issue #1 open and do not promote to `main`. No force-push, history rewrite, branch deletion, source-file deletion or production promotion was performed.


## 2026-12-31 — P0 custom-provider text routing implementation checkpoint

### Source implementation
- Source SHA under validation: `c3396f5321ed93e0c8553940e02d363c3688eeb7` on `integration/forprompt-comprehensive-audit`.
- Added a bounded OpenAI-compatible `/chat/completions` adapter with model/role validation, 24-message limit, 96,000-character aggregate input budget, fixed 4,096 output-token cap, 1 MiB response byte cap, 65,536-character extracted response cap and bounded request/read/call timeouts.
- Remote endpoints use HTTPS parsing and guarded public-address DNS; local Ollama is restricted to `localhost:11434/v1` and loopback DNS. Redirects stay disabled; coroutine cancellation cancels the OkHttp call.
- The ViewModel validates selected connector kind, enabled state, model ID and workspace owner UID; provider keys are read from the owner-scoped Android Keystore vault and transmitted only as Bearer authorization to the selected provider. No silent Firebase failover occurs when an explicitly selected custom provider fails.
- Text routes: unified Studio forge, text-only Chat, Web/Game, TTS script, storyboard text, Codex generate/refine, Skills pipeline and runtime code fix. Saved model metadata reflects the selected provider model.
- Search mode and chat attachments are rejected for custom providers. Image generation, audio/video analysis, music and other multimodal paths remain Firebase AI Logic. External completion is currently non-streaming; the UI explains this and discloses outbound prompt/recent-history data transfer and endpoint privacy responsibility.
- Disabling/deleting the active provider resets preference to Firebase AI Logic.

### Test and CI status
- Added `ProviderChatProtocolTest.kt` with five test methods covering request schema/roles, invalid input, message/input bounds, string/content-part response parsing, and missing/empty/oversized output rejection.
- Android CI #245 [run 52873354471](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52873354471) is **in progress** on exact source SHA `c3396f5321ed93e0c8553940e02d363c3688eeb7`. Firestore security-rules job passed; Android build/unit/Robolectric/lint/instrumentation job had not yet completed at this checkpoint.
- Security CI #81 [run 52873354783](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52873354783) remained **pending** at this checkpoint. Do not claim the new implementation passed until both workflows complete successfully on the exact implementation SHA.
- Previous fully green baseline remains Android #237 and Security #73 on the earlier exact source SHA `93a82a5396ce53d4ae7c60c4a357a633b7fc08df`; it does not validate these provider changes.

### Repository governance and remaining gates
- At the source snapshot, integration was 315 ahead / 0 behind main, merge base main SHA `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Main unchanged. Both branches unprotected. Issue #1 only open; no open PRs.
- Still open: live account/provider-contract tests, rate-limit/error handling and credential lifecycle; physical itel A70 profiling; API 24/25 + Maestro; configured live Firebase/account switching/offline replay; full DNS/SSRF/archive/vault adversarial matrix; manual SAST/license/provenance and final dead-code/architecture review; production identity/signing and required checks.
- Keep Issue #1 open and do not promote to main until exact-source CI and remaining acceptance evidence pass and repository-owner authorization is explicit.


## 2026-12-31 — Exact-source CI failure triage and correction
- Android CI #245 [run 52873354471](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52873354471) failed during `:app:compileDebugKotlin`, before unit tests, lint or instrumented tests. The exact compiler diagnostic was at `IntegrationsClient.kt:275`: expected `String`, actual `Result<String>`.
- Root cause: `runCatchingPreservingCancellation` returns `Result<T>`; `completeProviderChat` declares `String`. This was a compile-time contract mismatch, not a test assertion or runtime defect.
- Correction commit: `8ec19837e91380c8aac007143a599edccab43db2` adds `.getOrThrow()` at the completion function boundary. The helper's cancellation-preserving behavior is retained, and failures are rethrown rather than silently converted to content.
- Android CI #246 [run 52873761654](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52873761654) and Security CI #82 [run 52873762068](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52873762068) were queued on exact corrected SHA `8ec19837e91380c8aac007143a599edccab43db2`. Validation remains pending until both finish.
- Firestore rules emulator job in #245 passed. Android's later lint/build/APK/signing/instrumentation steps were skipped after compilation failed. No unit-test pass is claimed for #245.


## 2026-12-31 — Provider protocol test-runner reconciliation
- Added `@RunWith(RobolectricTestRunner::class)` to `ProviderChatProtocolTest` because the test directly exercises Android `org.json.JSONObject/JSONArray`. Robolectric is already a test dependency; no runtime dependency was added. Commit: `e78a905098aa906d88513561073b823674f25f33 `.
- Android CI #246 on prior source SHA `8ec19837e91380c8aac007143a599edccab43db2` was superseded while its unit/Robolectric step was active; its step concluded **cancelled**, not PASS and not a test failure. Lint, APK and instrumentation were skipped as a result.
- Android CI #247 [run 52874118702](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52874118702) and Security CI #83 [run 52874119145](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52874119145) are queued for exact SHA `e78a905098aa906d88513561073b823674f25f33`. Do not claim validation until both complete successfully.
- At this branch snapshot, integration is 329 ahead / 0 behind main, merge base is main SHA `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; only main and integration exist, both unprotected. Main remains unchanged; Issue #1 remains open and there are no open PRs.


## 2026-12-31 — Provider vault isolation and npm advisory remediation

### Provider credential lifecycle hardening
- Confirmed the underlying vault already derives an owner namespace from SHA-256(owner UID), uses Android Keystore AES-256-GCM, and scopes persisted credential keys to that owner namespace.
- Found a separate profile-collision defect: earlier provider secrets were keyed by normalized display name. Names that normalize identically could reference the same legacy credential slot within one owner.
- New profiles now receive a stable random connector ID, passed through `ForgeRepository.saveConnector(newId=...)`. Vault slot IDs are SHA-256 of the exact connector document ID, yielding independent `provider_<64 hex>` entries regardless of profile name or letter case.
- Existing name-derived keys are migrated only when the slot is unambiguous. Ambiguity is recorded in an owner-scoped SharedPreferences marker (no secret material); it survives process restarts and Keystore rotations. Reads, edits, deletes and migrations block on ambiguous legacy slots instead of guessing. Rotation/re-entry creates a connector-specific key, and legacy storage is retired only when no unresolved profile depends on it.
- Provider key operations and connector mutation entry points validate active workspace UID. Added deterministic ID tests and Android instrumentation coverage proving collision-marker persistence and owner isolation.

### npm security advisory
- OSV CI #83 identified a real low-severity GHSA-w4g8-mp59-hhc3 on `glob@15.0.5`. No suppression or scanner relaxation was introduced.
- Manifest override advanced to `glob@15.0.20`. Node 24.24.0/npm 11.21.3 regenerated the lockfile; the ephemeral workflow's `npm ci --ignore-scripts --no-audit --no-fund` completed successfully. The committed graph has 647 package entries and resolves `glob@15.0.20`, `minimatch@11.0.31`, `path-scurry@4.1.8`.
- The temporary lock-refresh workflow was removed. An attempted bot commit through GITHUB_TOKEN returned 403, so no write-permission workaround or new PAT secret was added. Generated lockfile was imported through the already-authorized repository connection.

### Exact-source validation pending
- Integration HEAD at this implementation/test checkpoint: `57dad03284cc3ed9283094f272a96dc2f3facc78`; main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; compare 349 ahead / 0 behind; merge base main.
- Android CI #263 [run 52875807563](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52875807563) and Security CI #99 [run 52875808100](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52875808100) are running/pending on this exact SHA. No PASS claim is made yet. Prior #83 failure on glob 15.0.5 remains historical and is not the result for the new lockfile.
- Keep Issue #1 open. API 24/25 + Maestro, actual live provider contract/rate-limit/credential rotation, configured Firebase/account switching/offline replay, physical itel A70 perf/thermal/RAM/GC, remaining DNS/archive/vault adversarial cases, manual SAST/license/provenance, production identity/signing and branch-protection governance remain open.


## 2026-12-31 — Android #264 compile failure and correction
- Android CI #264 [run 52876054011](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876054011) failed at `:app:compileDebugKotlin` before executing tests. Two expressions intended to return `Pair<Boolean, Boolean>` were parsed with Kotlin operator precedence as Boolean comparisons. Diagnostics: destructuring Boolean requires component1/component2 and an invalid String?/Pair comparison at `ForgeViewModel.kt:1722-1723` and `:1812-1813`.
- Corrected both expressions with explicit parentheses around each Boolean operand before infix `to`. Commit: `5e189086551ca21a7e6d92542ffff9f157feddf7`.
- Security CI #100 [run 52876054386](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876054386) completed **SUCCESS** on prior source SHA `5cbed660c5bd1114e2576268858f3994e8bb5b5c`: npm + Gradle lock reproducibility, Firestore rules, Gitleaks, MobSFScan/SAST and OSV all passed. This is the first clean OSV scan after glob 15.0.20 lock remediation, but does not validate the subsequent Kotlin correction.
- Android CI #265 [run 52876523287](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876523287) and Security CI #101 [run 52876523598](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876523598) are queued on exact corrected SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`. Do not count them as passes until both complete.


## 2026-12-31 — Security CI #101 exact-source PASS
- Security CI #101 [run 52876523598](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876523598) completed **SUCCESS** on exact corrected source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`.
- All four jobs passed: npm/Gradle lock reproducibility (including npm ci and Android lock check), Firestore rules emulator, full-history Gitleaks, MobSFScan Kotlin/XML SAST baseline/triage, and OSV scanner/reporter. This is the final clean OSV result after the glob 15.0.20 manifest+lock remediation, and it validates the latest Kotlin Pair correction too.
- Android CI #265 [run 52876523287](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876523287) remains **IN PROGRESS** in `:app:testDebugUnitTest`; Firestore rules job is PASS. Lint, APK assembly, fail-closed signing guard and API 35 instrumentation are pending behind unit/Robolectric success. Do not claim full Android acceptance until all steps pass on this exact SHA.
- Current integration branch HEAD includes only subsequent documentation commits after the tested source SHA; no application source, test, dependency or workflow changes were made after `5e189...`.


### Android #265 unit/Robolectric exact report — 2026-12-31
- Downloaded the actual Android CI #265 test report artifact (run 52876523287) and summed its 25 JUnit XML suites: **154 tests, 0 failures, 0 errors, 0 skipped**; recorded test execution time 7.797 seconds (Gradle task elapsed time includes setup/compilation separately).
- New provider suites passed: `ProviderChatProtocolTest` 5/5 and `ProviderCredentialIdTest` 3/3.
- The exact corrected source SHA remains `5e189086551ca21a7e6d92542ffff9f157feddf7`. Lint remains in progress; debug APK, fail-closed release signing, API 35 instrumentation and instrumentation test for persistent owner-scoped legacy collision markers are pending.
- Security CI #101 is fully PASS on the same exact source SHA, including clean OSV.


## 2026-12-31 — Android #265 pre-instrumentation gate checkpoint
- Exact tested source SHA: `5e189086551ca21a7e6d92542ffff9f157feddf7`.
- Android CI #265 [run 52876523287](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876523287): 154 unit/Robolectric tests passed (0 failures/errors/skips); Android lint passed; ephemeral debug keystore creation passed; debug APK assembly and artifact upload passed; release signing fail-closed guard passed with no release secrets; emulator KVM/boot configuration step passed. Both Android and Firestore jobs have passed all these gates.
- The only active Android step is `Run Android instrumented tests (API 35 emulator)`; it has not completed, so no instrumentation result is claimed. The Android workflow remains IN PROGRESS.
- Security CI #101 [run 52876523598](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52876523598) completed SUCCESS on the exact same source SHA: npm/Gradle lock reproducibility, Firestore, Gitleaks, MobSFScan/SAST and OSV.
- Latest branch reconciliation: `integration/forprompt-comprehensive-audit` is 367 ahead / 0 behind `main`; merge base is main SHA `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Current integration HEAD before this docs-only update: `a8b63254539ff4ba476bb9fe40554b863f66ebd4`. Only two branches exist, both unprotected; issue #1 is sole open issue; no open PRs. Main remains unchanged.
- Physical itel A70 profiling, API 24/25 + Maestro, live provider contract/rate-limit/credential rotation, configured Firebase account switch/offline replay, extended adversarial DNS/archive/vault tests, residual manual SAST/license/provenance, production identity/signing and branch-protection/required-check governance remain open.
- Do not close Issue #1 or promote integration until API 35 instrumentation completes and all remaining acceptance evidence has been reviewed.


## 2026-12-31 — GenQ reference audit checkpoint
- Audited public GenQ main as a reference (React/Vite/TypeScript generators, local AI memory/runtime, deterministic game utilities and Three.js scene tooling) against the existing Kotlin/Android ForPrompt integration branch.
- Compatibility decision and detailed capability boundaries are recorded in [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md). Browser-only APIs and TypeScript/Three.js implementations were not copied into Android; no new ForPrompt files, constructors, variables or functions were added.
- Confirmed ForPrompt integration HEAD at audit start: `6f806ebc49eb5596efcf051479aed63d44a9e067`; `main` remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; compare 371 ahead / 0 behind. The 16 commits after validated source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7` were documentation-only.
- Android CI #265 and Security CI #101 both completed SUCCESS on `5e189086551ca21a7e6d92542ffff9f157feddf7`. Android: 154 unit/Robolectric tests, lint, debug APK, signing guard, API 35 instrumentation and Firestore emulator passed. Security: npm/Gradle locks, Firestore, Gitleaks, MobSFScan and OSV passed.
- Still open: physical itel A70 telemetry, API 24/25 + full Maestro, configured live Firebase/account-switch/offline replay, extended DNS/archive/vault adversarial validation, residual manual SAST/license/provenance, production identity/signing and branch protection/required checks. Issue #1 remains open; no production merge.

 
## 2026-12-31 — Vault rotation collision hardening and minimum API CI
- Source fix: `SecureKeyStore.rotateKey()` now generates candidate aliases with `UUID.randomUUID()` instead of millisecond wall-clock time. This avoids deterministic same-millisecond alias reuse that could reject immediate repeated rotations.
- Regression coverage: extended the existing `rotatingAnOwnersVaultKeyPreservesWorkspaceIsolation` instrumented test to rotate the same owner's vault twice in immediate succession and recheck that the other owner's credential remains isolated. The existing test file is reused; no new test source file was created.
- CI: added an API 24/25 matrix to the existing `.github/workflows/android-ci.yml`, retaining API 35 validation. This is emulator compatibility evidence, not physical itel A70 performance evidence.
- Commits: `3b4b713dd00c4e1345f48c914d2f5311ff69b064` (vault alias), `08494d2571b0426663970695b1d5ba221f117d2d` (existing instrumented test), `978d063f94d9c332cfcadb932228b962445b5686` (API 24/25 workflow).
- Exact validation SHA: `978d063f94d9c332cfcadb932228b962445b5686`. Android CI #268 is running; Firestore security-rules job passed, API 25 instrumented tests are running, API 24 SDK setup and the Android build job are in progress. Security CI #104 is pending. Do not claim exact-source PASS until all jobs succeed.
- Superseded Android #266/#267 and Security #102/#103 runs were cancelled by the next push and are not counted as evidence.
- Governance recheck: only `main` and `integration/forprompt-comprehensive-audit`; integration 377 ahead / 0 behind; main SHA `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; Issue #1 only open; no open PRs. Both branches have `protected=false`; repository rulesets list is empty and required checks are not configured. No governance setting was changed.
- Remaining acceptance: actual itel A70 profiling, all Maestro critical journeys, live non-production Firebase/Auth/App Check/Firestore and account-switch/offline replay, extended endpoint/archive/vault adversarial matrix, manual SAST/license/provenance and dead-code review, production identity/signing, and branch protection/required checks. Keep Issue #1 open and do not promote to main.

 
## 2026-12-31 — Runtime input truncation audit finding (open)
- Reviewed `ForgeViewModel` runtime/Codex entry points and `PolyglotRuntimeEngine` input boundaries.
- Confirmed that several existing `.take(...)` calls truncate source, stdin or probe text before the runtime reports a boundary error: runtime/editor source at 100,000 chars, stdin at 16,000 chars, and JS probe at 4,000 chars. The on-device Node runner itself contains matching hard limits, but UI-side truncation can pass a clipped value that is exactly at or below the limit. The cloud compiler path can therefore receive a truncated Go/Rust/C source when the caller exceeds the 100,000-character bound.
- This is an input-integrity defect, not a confirmed memory leak or code-execution escape. The safe correction must reject over-limit data visibly while keeping Compose editor state bounded and consistent; changing only the runtime would not be sufficient because some limits are applied earlier in the ViewModel.
- No partial source change was made in this checkpoint. Track this as an open P1 item until boundary validation and threshold tests cover Runtime Lab, Codex file execution, JS sandbox stdin/probe, imported source and AI repair output.


## 2026-12-31 — Connected-repository technology audit and runtime input integrity

### Inventory and audit scope
- Enumerated 18 repositories returned by the connected GitHub account inventory. Four are private and were treated as metadata-only unless directly relevant. The discovered connected repositories are: `ForPrompt`, `MungilEngine`, `Mungil-Engine-v`, `Mungil-engine-prompt-`, `QEngine`, `T3d-Engine`, `DevMber`, `LiteMber`, `graphics-design-editor`, `asset-craft-studio`, `mungil-web`, `Gengine`, `SectIdle`, `idleSect-Web`, `pocket-app-studio`, `mobiDev`, `Saung-sholawat-Abah-Dahlan-`, and `pijatrefleksiza`.
- External reference repositories inspected: `nakutaradanang-hash/GenQ` and `Wan-Video/Wan2.2`.
- Deep source/architecture review concentrated on MungilEngine, GenQ, Wan2.2 and the existing ForPrompt runtime/editor code. Other connected repos were inventoried and selectively mapped by technology family; this is not a claim that every file in every repository received line-by-line review.

### Reference compatibility and non-duplication decisions
- **MungilEngine:** current `main` SHA observed as `03fab98726697738ec53c7dc4aa906b79c5971eb`. Relevant Android-native concepts include runtime capability profiling, adaptive 3D quality, bounded asset queues, GL resource lifecycle/snapshots, PCM ring buffers, model-store provenance and local GGUF lifecycle. MungilEngine’s canonical rules explicitly require platform boundaries, one owner per responsibility, bounded resources, and source/test evidence before capability claims. The repository has no root `LICENSE` file at the inspected tree and its latest Android CI run [#4963](https://github.com/bowoheru37-crypto/MungilEngine/actions/runs/52622074647) on source SHA `0cecc924f826f3549aab70b29369d9a0df5ee63a` failed: JVM `checkDebugAarMetadata` and GLES3 API 36 instrumentation failed; API 21 compatibility was skipped. Its Web/TypeScript CI #3821 passed on that SHA. MungilEngine release documentation remains HOLD and issue #110 (security/public backend exposure) is open. No claim of an accepted MungilEngine production runtime is made.
- **GenQ:** useful behavioral references include local AI memory/feedback, deterministic prompt variation, semantic prompt analysis, procedural generation, Loomis drawing, scene construction and browser media tooling. Its inspected tree contains React/Vite/TypeScript and Three.js. The repository tree did not expose a root license/notice file. Its browser `navigator.deviceMemory`, WebGPU and WebGL signals are not valid substitutes for Android heap, thermal or GPU telemetry. The model registry is metadata, not proof of model weights or executable inference.
- **Wan2.2:** the repository and models state Apache 2.0 licensing in its README/LICENSE. It is a Python/PyTorch diffusion inference stack, not an Android SDK or REST service. The official README's TI2V-5B example asks for at least 24 GB GPU VRAM with offload; the A14B examples call for at least 80 GB VRAM. Therefore it is not an on-device model for the low-entry Android target. It is suitable only as an optional user-hosted/server-side video provider where the model weights, GPU, endpoint, auth, quotas and operational costs are provisioned independently. The repository's presence does not mean a service endpoint is available.
- **QEngine / Godot:** large source repository and engine distribution; it must not be copied wholesale into the single Android app. Any embedded Godot/native build would add NDK/CMake/ABI, binary size, license and lifecycle obligations and a distinct runtime owner.
- **T3d-Engine / DevMber / LiteMber / Mungil-Engine variants:** contain overlapping 2D/3D math, ECS, physics, renderer, asset, audio, scripting and prompt code. Their differing data models and execution loops make direct copying a duplication/conflict risk. Reuse only isolated, license-cleared algorithms after matching them to an existing canonical ForPrompt owner and differential tests.
- **graphics-design-editor / asset-craft-studio / mungil-web:** useful references for canvas/asset workflows and browser app patterns, but do not justify a second Android UI, media pipeline or shared-state registry.

### Integration boundary
- No source files, binary assets, model weights, packages, submodules or new runtime modules were imported from those repositories in this audit.
- No new ForPrompt source file, class, constructor, variable, constant, function or test method was created. Changes were confined to existing implementations, existing UI callbacks, the existing Robolectric test method and the existing Android CI workflow.
- The selected concepts are assimilated through existing ForPrompt owners: `PolyglotRuntimeEngine`, `ForgeViewModel`, Runtime Lab/Codex screens, existing test coverage and existing CI. No separate provider registry, renderer, ECS, physics engine or model store was introduced.
- Actual Wan2.2 service integration remains unavailable until a user-owned compatible HTTP gateway is configured; the existing sandbox/provider endpoint does not automatically implement Wan2.2's Python CLI/model protocol.

### Runtime source-integrity fix
- Removed silent source/stdin/probe clipping at the `PolyglotRuntimeEngine` boundary. Source above 100,000 characters and stdin above 16,000 characters now fail with an explicit result before local/cloud execution. The JS debug route no longer truncates source/stdin/probe; the existing `JsWasmSandboxRunner` enforces 64 KiB source, 16 KiB stdin and 4 KiB probe budgets.
- Existing ViewModel update/import/repair/save/run paths now preserve prior content and show an explicit message when user source or stdin exceeds its editor limit. Runtime Lab and Codex text fields guard their local editor state before accepting oversize source, stdin or probe text.
- Extended the existing Robolectric test method in `ExampleRobolectricTest.kt` with assertions for over-limit compiler source, runtime stdin and JS probe. No new test method or test file was added.
- This closes the previously documented input-truncation finding at the audited paths. It does not claim that every import/preview/media route in the full app has been exhaustively fuzzed.

### Minimum API CI failure and correction
- Android CI #268 / SHA `978d063f94d9c332cfcadb932228b962445b5686` passed the Android build/unit/lint/APK/API 35 and Firestore gates, but API 24 and API 25 emulator jobs failed before instrumented assertions at `:app:validateSigningDebug`: each matrix job lacked the non-production `debug.keystore` required by the existing debug signing configuration. This was a workflow setup defect, not evidence of an Android API 24/25 application incompatibility.
- Corrected the existing `.github/workflows/android-ci.yml` to create an ephemeral debug keystore independently in each API compatibility matrix job. No signing secret or persistent key was added.
- The complete source/test/workflow validation SHA is `02507192ee1ef39b91de9f1ba1a943a23082fc8a`. Android CI #275 and Security CI #111 were queued/pending at this documentation checkpoint. Their results are not claimed as passed until completed.

### Remaining evidence
- Physical itel A70 RAM/GC/frame pacing/thermal/battery/ANR/OOM and process-death recovery.
- API 24/25 rerun after the isolated ephemeral-keystore fix and exact-source Android/Security CI results.
- Live non-production Firebase/Auth/App Check/Firestore, account-switch and offline replay.
- Full Maestro journeys, expanded network/archive/vault adversarial matrix, manual SAST/license/provenance review, and branch protection/required status checks.
- Wan2.2 remains a hosted-provider feasibility item, not a local mobile integration.


## 2026-12-31 — Exact-HEAD update after Codex import guards

- Follow-up source audit found additional direct Codex state writers for workspace project open, local file import, external text open and cloned-repository file open. Each existing entry point now rejects content above 100,000 characters before replacing the active draft, preserving the previous editor state.
- No new class, constructor, function, constant, variable declaration, source file, module or test method was added. Existing methods, existing UI callbacks, the existing Robolectric test method and the existing workflow were amended.
- Current source/test SHA: `69859c2ffe291512bf8dddab23b8216fd2ded9c0`.
- API 24/25 workflow root cause: #268 failed because each matrix job lacked the existing debug signing configuration's ephemeral `debug.keystore`. The existing workflow now generates a separate temporary, non-production key inside each API24/API25 job. The previous run's failure is not counted as platform incompatibility.
- Current exact-HEAD Android CI #276: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52882789450 — pending.
- Current exact-HEAD Security CI #112: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52882789655 — queued.
- Android CI #275 and Security CI #111 on prior SHA `02507192ee1ef39b91de9f1ba1a943a23082fc8a` were superseded/cancelled by the additional source guard and are not exact-HEAD PASS evidence.
- Branch reconciliation: `integration/forprompt-comprehensive-audit` is **393 ahead / 0 behind** `main`; main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Only the two expected branches exist, Issue #1 is the sole open issue and there are no open PRs. Both branches remain unprotected; required checks/rulesets are still not configured.
- Remaining: exact-HEAD CI; physical itel A70 performance/thermal/GC/ANR/OOM/lifecycle; live Firebase/account switching/offline replay; full Maestro; adversarial network/archive/vault matrix; residual manual SAST/license/provenance/dead-code review; production identity/signing and branch governance.


### Android-native GGUF inference candidate — 2026-12-31
- Additional external top-repository review: `tensai-app/llama.kt` is an Apache-2.0 Kotlin/JNI binding for llama.cpp with an on-device GGUF API and successful Native CI on main SHA `4477b48f17f4d5e905f9dab6f9a20b6e5504d178`.
- Its README requires Android NDK r27+, JDK 21, `minSdk 29` (Android 10+) and `arm64-v8a` only. The ForPrompt application currently targets `minSdk 24`; the existing app source tree has no llama.cpp JNI/NDK module or GGUF model lifecycle owner. Direct dependency/submodule integration would therefore change the minimum platform/toolchain and add a distinct native binary/lifecycle surface.
- Published reference benchmarks are on an OPPO/MediaTek Dimensity 900 Android 13 device, including Qwen2.5-0.5B Q4_K_M CPU around 15 tok/s and much slower/larger models. Those results are not transferable to itel A70; the same README reports a 7B Q4 model at 0.2 tok/s on CPU for that benchmark hardware and notes GPU memory pressure can kill larger models on UMA devices.
- Decision: keep `llama.kt` as the best currently identified, Apache-licensed Android-native GGUF candidate for a separately approved compatibility spike. Do not merge it into current ForPrompt while minSdk24 and the no-new-native-module constraint remain. A future adoption must measure actual itel A70 memory/thermal/performance and review native artifact provenance, model licenses, ABI and fallback behavior.


## 2026-12-31 — Security CI exact-source PASS; Android build pending
- Security CI #112 [run 52882789655](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52882789655) completed **SUCCESS** on exact source/test SHA `69859c2ffe291512bf8dddab23b8216fd2ded9c0`.
- All Security jobs passed: committed npm dependency graph installation, Firestore security-rules emulator, Gradle dependency-lock reproducibility, full-history Gitleaks, MobSFScan Android Kotlin/XML baseline and triage, and OSV dependency scan.
- Android CI #276 [run 52882789450](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52882789450) remains **QUEUED** for the same source SHA; GitHub reports no jobs yet. No Android PASS is claimed for this final SHA. Prior Android #268 API24/25 failure on SHA `978d063...` was the missing per-matrix debug keystore; fix is present in the current workflow. The rerun's API24/25 acceptance remains pending until #276 starts and completes.
- The three documentation updates after source SHA `69859c2...` change only README, WORKLOG and Stage 3 audit. No application source, tests, workflow or dependency changed after the tested source SHA.
- Brain memory audit: the existing `BrainContextBuilder` already frames entries as untrusted JSON, bounds context to 12 items / 4,800 chars, ignores disabled/blank rows, normalizes categories, deduplicates stable IDs and avoids cutting UTF-16 surrogate pairs. Existing prompt-safety tests cover injection framing, disabled entries, duplicate IDs, category fallback and budget limits. Ranking/relevance and full cross-account retrieval isolation remain separate acceptance items; no parallel memory store was introduced.
- Additional external candidate: `tensai-app/llama.kt` is Apache-2.0 and has a passing Native CI on its main SHA `4477b48f17f4d5e905f9dab6f9a20b6e5504d178`; it requires NDK r27+, JDK 21, minSdk 29 and arm64-v8a only. ForPrompt remains minSdk 24 and has no JNI/NDK GGUF module, so it was documented as a candidate rather than added as a dependency. Published Dimensity 900 benchmarks are not treated as itel A70 evidence.
- Current documentation HEAD after these ledger commits: README, WORKLOG and Stage 3 audit only; current integration compare remains 399 ahead / 0 behind main. Keep Issue #1 open and do not promote to main until Android CI and remaining device/live-service/release acceptance is complete.


## 2026-12-31 — Generated output and multi-step Skills memory ceiling
- Follow-up low-memory audit found generated HTML and unified-forge output are accumulated by the existing `BoundedTextAccumulator` (256 KiB default) but can then be copied into Codex/Workspace fields capped at 100,000 characters. Multi-step Skills appends each bounded model response to one aggregate `StringBuilder`; without an aggregate check, many steps could exceed the editor/storage cap and increase retained memory.
- Existing `ForgeViewModel` methods now reject Unified Forge output and generated HTML above 100,000 characters before save/Codex transfer. The existing Skills pipeline rejects user input above 100,000, rejects any single output above 100,000 and prevents accumulated step logs from exceeding 100,000 before append/save. Existing project/editor data is preserved on rejection.
- No new source file, class, constructor, variable, constant, function, or test method was added. Changes are within the pre-existing `ForgeViewModel`.
- Latest source SHA after this follow-up: `0b340bf01b746b09ef45c1411ddce8891375b1eb`.
- Android CI #277: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514385 — pending; Security CI #113: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514747 — queued.
- Android CI #276 on previous source SHA `69859c2...` has not completed: API24/API25 jobs were cancelled when new source was pushed; Firestore passed, Android unit/Robolectric was still running. It cannot be counted as final acceptance. Security CI #112 passed on `69859c2...`, but #113 must validate the newest output-cap change.
- Continue to keep Issue #1 open and do not promote to main pending exact-source CI and external device/live acceptance.


## 2026-12-31 — Top external repository shortlist and licensing boundary

### Selected top references by role
- `ggml-org/llama.cpp` — MIT, portable C/C++ inference engine, GGUF and server mode. Native integration requires ABI/NDK, memory/model lifecycle, native provenance and per-device benchmarking; keep behind a future adapter boundary rather than compile into this Android app now.
- `tensai-app/llama.kt` — Apache-2.0 Kotlin/JNI Android binding for llama.cpp. Verified requirement mismatch: NDK r27+, JDK21, minSdk29, arm64-v8a; ForPrompt remains minSdk24/JDK17. Best Android-native GGUF candidate for a separately approved compatibility spike, not a dependency in current branch.
- `huggingface/diffusers` — Apache-2.0 Python diffusion pipelines. Suited to server-side or workstation inference, not bundled Android runtime.
- `Wan-Video/Wan2.2` — README/LICENSE state Apache-2.0; model cards/examples specify high GPU VRAM requirements (TI2V-5B 24 GB with offload and A14B 80 GB). Server-hosted model provider candidate; it is not itself a production REST provider endpoint.
- `Comfy-Org/ComfyUI` — GPL-3.0 workflow server with node graph and API routes. Useful as a user-hosted generation orchestrator; GPL copyleft and its Python/runtime dependencies mean do not copy or embed into APK without a separate distribution/license analysis.
- `godotengine/godot` — MIT game engine reference for 2D/3D runtime/export. Embedding it creates a separate native engine/build/lifecycle and large binary/ABI surface; keep QEngine/Godot exports separate from ForPrompt core unless a distinct product-level integration is approved.
- `FFmpeg/FFmpeg` — multimedia codec and filter libraries; repository contains LGPLv2.1 and GPLv2 license texts, and actual license depends on configure/build options and enabled codecs. Do not bundle a prebuilt FFmpeg binary until the exact build configuration, codec patent restrictions, notices and LGPL/GPL obligations are recorded. Prefer Android platform MediaCodec for native media paths when it meets the use case.

### MungilEngine security status — exact issue scope
- MungilEngine issue #110 is explicitly **OPEN / PARTIAL / PRODUCTION RELEASE HOLD**. Its latest issue text records outstanding deployed OAuth/Redis validation across independent processes, multi-replica revocation, one-time code exchange, refresh replay/family revocation, Google state consumption, signing-key rotation, outage fail-closed behavior, tenant/resource authorization negatives, CSRF/Origin, WAF/bot/DDoS, billing caps and authenticated production health. Vercel Security Checkpoint 429 prevented application-handler verification in the recorded checkpoint. This is a separate MungilEngine blocker; it does not certify or invalidate ForPrompt's own security CI.
- No MungilEngine source is copied into ForPrompt due the open production security hold and unresolved source licensing in the inspected repository tree.

### Adoption outcome
No external source, native binary, model weights, asset pack, package, plugin manifest or submodule was added. The references inform future provider/adapter choices only; ForPrompt continues to use its existing Room/Brain, provider gateway, PolyglotRuntimeEngine and generation owners.


### License-scope clarification — 2026-12-31
- MungilEngine has no root-level `LICENSE` file in the inspected root. However, its tree includes third-party license records `licenses/llama.cpp-MIT.txt` and `docs/licenses/OPEN_GENERATIVE_AI_MIT.txt`. These establish the licenses for those named third-party components only; they do not establish a repository-wide MungilEngine project license.
- GenQ has no root license/notice file in the inspected tree. T3d-Engine, LiteMber and Mungil-Engine-v also did not expose a root license file in the inspected recursive trees. DevMber does expose an Apache-2.0 root LICENSE. Before copying any repository source, its project-wide license and per-component provenance must be resolved.
- External candidates verified: llama.cpp MIT; Godot MIT; `tensai-app/llama.kt` Apache-2.0; Hugging Face Diffusers Apache-2.0; Wan2.2 repository/models Apache-2.0; ComfyUI GPL-3.0; FFmpeg contains LGPLv2.1 and GPLv2 license texts, so effective obligations depend on the exact build/configuration and enabled components. These are reference/adoption data, not authorization to bundle prebuilt artifacts.
- No source or binary from these repositories was copied into ForPrompt.


## 2026-12-31 — Security CI #113 exact-source PASS; Android CI #277 running
- Security CI #113 [run 52883514747](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514747) completed **SUCCESS** on exact source SHA `0b340bf01b746b09ef45c1411ddce8891375b1eb`.
- All four Security jobs passed: full-history Gitleaks, Android Kotlin/XML MobSFScan baseline and task-hijacking triage, npm + Firestore + Gradle lock reproducibility, and OSV scan.
- Android CI #277 [run 52883514385](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514385) on the same SHA remains **IN PROGRESS**. Firestore rules emulator passed. API 24 and API 25 emulator jobs completed setup and ephemeral debug-keystore creation and are still running instrumented tests. Android build/unit/Robolectric is still running; lint/APK/signing/API35 remain pending behind that task. No final Android PASS is claimed.
- The three latest commits after the validated source SHA modify only README, WORKLOG and Stage 3 audit. Git compare from source SHA to current branch reports only those three existing Markdown files; zero added files.
- Source test scope: engine over-limit input behavior is covered by the existing Robolectric test method. The later UI/ViewModel import and aggregate generator/Skills guards compile under Android CI but do not yet have dedicated ViewModel-level behavioral assertions; those remain subject to CI and follow-up UI journey validation.
- Keep Issue #1 open; do not promote to main pending completion of Android CI and physical/live acceptance.


## 2026-12-31 — API 25 retry and Android unit/build triage (live recheck)

- Rechecked `main...integration/forprompt-comprehensive-audit`: **415 ahead / 0 behind**; merge base is `main` at `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Branch search returned only `main` and the integration branch. Issue #1 remains open; no open PRs were returned. No changes to `main`, no force-push, history rewrite, branch deletion or file deletion.
- Exact application/source SHA under validation remains `0b340bf01b746b09ef45c1411ddce8891375b1eb`. The branch has subsequent documentation-only commits; the compare from that SHA shows only README, WORKLOG and Stage 3 audit Markdown changes.
- Security CI #113 (run 52883514747) is **SUCCESS** on the exact source SHA: full-history Gitleaks, MobSFScan baseline/triage, npm + Firestore + Gradle lock reproducibility and OSV all passed.
- Android CI #277 (run 52883514385) is still **IN PROGRESS**. Firestore emulator and API 24 passed. API 25's initial attempt failed before test assertions during split APK installation with `ShellCommandUnresponsiveException` / `InstallException: Failed to install-write all apks`; emulator startup also logged ADB/emulator console failures. This is classified as an emulator/ADB infrastructure failure, not an established app assertion defect.
- API 25 retry job 163832357548 is **IN PROGRESS** at this checkpoint. API 24 retry job 163832402625 passed. Android build/unit/Robolectric job 163832359754 was **CANCELLED** before tests completed; lint, APK assembly, release-signing guard and API 35 were skipped. A retry request for the cancelled job was rejected by GitHub (HTTP 403: run already running), so no unit/build retry has been claimed. Wait for the active API25 job/run to finish, then re-run the cancelled Android build/unit job and verify every downstream step.
- No speculative workflow or application-code changes were made based solely on the ADB install failure. Preserve the original failure and retry evidence. If API25 retry fails again, inspect its complete log and test report before deciding whether the cause is infrastructure or app behavior.
- Remaining exact-source gate: successful API25 retry plus successful Android unit/Robolectric, lint, debug APK, release-signing fail-closed, API35 instrumentation and Firestore checks on the exact current source SHA. Docs-only commits do not change source, but final promotion still requires a clearly identified tested source SHA and current branch HEAD.
- Issue #1 remains the master acceptance tracker and is updated with this checkpoint. Keep it open; do not merge/promote to `main` until all mandatory gates and physical-device/live-service acceptance are evidenced.


## Superseding CI retry checkpoint — 2026-12-31 (Android CI #277, attempt 4)

### Branch / issue inventory
- Active integration HEAD before this documentation checkpoint: `d31483cb883bad795abd4bc9ae78cf9fcb0efd61`; `main` remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- Live compare: **417 ahead / 0 behind**; merge base is main HEAD. Only `main` and `integration/forprompt-comprehensive-audit` are present.
- Issue inventory: Issue #1 is the sole open issue; no closed issues were returned by the repository issue search. Open PR inventory is empty.
- No main update, merge, force-push, history rewrite, branch deletion, or source-file deletion was performed.

### Security and Android validation on source SHA `0b340bf01b746b09ef45c1411ddce8891375b1eb`
- Security CI #113 / run [52883514747](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514747): **SUCCESS**. Full-history Gitleaks, MobSFScan Android Kotlin/XML baseline and triage, npm/Firestore/Gradle lock reproducibility, and OSV all passed.
- Android CI #277 / run [52883514385](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514385), current run attempt **4**:
  - API 25 job `163836216250`: **SUCCESS**. Instrumented suite reports **10/10 tests, 0 skipped, 0 failed**; Gradle reports BUILD SUCCESSFUL; report artifact `18310248529`.
  - API 24 job `163836252500`: **SUCCESS**.
  - Firestore rules emulator job `163836215577`: **SUCCESS**.
  - Android build/lint/unit job `163836213960`: **IN PROGRESS** at this checkpoint. Unit/Robolectric, lint, debug APK, release-signing fail-closed, and API 35 remain pending behind this job. The previous build/unit job `163832359754` remains cancelled in history; its successful retry is not assumed until the new job completes.
- The first API 25 split-APK installation failure remains in history. The clean API 25 retry passed all 10 tests; retain both attempts rather than rewriting the failure history. No test policy or security control was weakened.
- API 25 compiler output still contains non-blocking Kotlin/WebView warnings: generated data-class copy visibility, a nullable `when` branch in `IntegrationsClient`, and deprecated WebView file-URL flags. These are review items, not test failures; do not suppress or alter security-sensitive WebView settings without a targeted review.

### Targeted test-coverage gap
- Current ViewModel guards bound Codex/editor imports, runtime source/stdin, generated source, and Skills input/aggregate output. Engine-level budget behavior is covered, but explicit Robolectric assertions for ViewModel state preservation on oversized editor/import/Skills input are still absent.
- The existing `ExampleRobolectricTest.kt` runs under Robolectric SDK 35 and already uses the app context. A focused extension of this existing test surface is the preferred next regression seam; avoid creating a duplicate test harness.
- Do not count output-guard coverage as complete until that behavioral test is committed and passes.

### Remaining acceptance / disposition
- Wait for Android CI #277 attempt 4 to complete. Inspect its complete unit report and every remaining step, especially lint, APK assembly/upload, release-signing guard and API 35.
- Then add the focused ViewModel regression assertions on this integration branch and run fresh exact-source Android + Security CI.
- Still not evidenced: physical itel A70 RAM/GC/frame/jank/thermal/battery/ANR/OOM/lifecycle/process-death measurements; complete Maestro journeys; configured live non-production Firebase Auth/App Check/Firestore account isolation and replay/conflict journeys; full adversarial network/archive/vault matrices; residual manual SAST/backup/Room/WebView review; license/provenance and dead-code/dependency audit; production signing identity and branch-protection/required-check governance.
- Branch-protection read still returns HTTP 403 (`Resource not accessible by integration`), so governance configuration remains **unverified**, not assumed enabled.
- Keep Issue #1 open. Do not promote integration to `main` until the remaining evidence and exact-head validation pass and promotion is explicitly authorized.


## Targeted security-control review — 2026-12-31 (static source review; not a full adversarial acceptance)

### Controls confirmed in the integration source
- **Firestore authorization/schema:** global default-deny catch-all; all user-scoped collections require authenticated UID ownership. Create paths constrain allowed keys and validate field types/lengths/timestamps; update paths preserve owner and immutable creation timestamps and restrict changed keys. Rules emulator job in Android CI #277 attempt 4 passed.
- **Credential vault:** provider secrets remain in app-private SharedPreferences encrypted using Android Keystore AES-256-GCM. Storage/key aliases are namespace-scoped to the workspace owner. Rotation uses a new alias and attempts atomic ciphertext/alias commit with rollback handling; the candidate key is retained when rollback fails. Existing Android instrumentation covers cross-owner isolation, encrypted storage, maximum credential length, legacy ambiguity markers and repeated key rotation.
- **Backup boundary:** cloud Auto Backup excludes the provider vault, cloned repositories and Room database plus sidecars. Android 12+ cloud backup exclusions match. Device transfer explicitly excludes the provider vault and clones; Room cache is intentionally eligible for device transfer under the current test policy. Do not mistake this for encryption of the Room database at rest.
- **Network egress:** remote provider/webhook URLs require HTTPS, reject URL credentials/query/fragment and local/internal hostnames. Guarded DNS validates every resolved address; caller clients disable redirects. The local Ollama exception is limited to http://localhost:11434/v1... with loopback-only DNS. Expanded DNS rebinding, mixed-answer, IPv6 special-purpose and redirect adversarial test matrices remain open.
- **WebView preview:** JavaScript is enabled for preview rendering, but file/content access, file-URL cross-access, universal file access, pop-ups, multiple windows, network loads and mixed content are disabled; Safe Browsing is enabled where supported. Teardown stops loading, blanks the page, clears history, removes views and destroys the WebView. Keep deprecated file-URL flags explicitly false; do not quiet warnings by relaxing them.
- **App Check / auth:** Debug builds use the debug App Check provider; release builds resolve the configured reCAPTCHA site-key resource. The app retains a local-guest mode when Firebase is absent; Firebase cloud writes are gated on matching authenticated UID and the workspace owner. Live App Check enforcement, production release config and cross-account listener teardown still require non-production/live integration evidence.
- **Secret/dependency scans:** Security CI #113 passed full-history Gitleaks, MobSFScan Kotlin/XML scan plus narrowly-scoped task-hijacking triage, committed npm/Gradle lock reproducibility and OSV on source SHA 0b340bf01b746b09ef45c1411ddce8891375b1eb.

### Governance and limitations
- Repository releases endpoint currently returns no releases; repository rulesets endpoint returns an empty list. Branch-protection detail read remains HTTP 403, so required checks/branch protection are **unverified** and must not be claimed as configured.
- This review is static code/test inspection plus CI evidence. It does not prove exploit-free behavior, Room encryption at rest, full DNS/redirect/SSRF resilience, device Keystore recovery on physical hardware, production App Check enforcement, or complete live account-isolation behavior.
- No source code, production branch, branch history or existing file was changed by this review. Keep Issue #1 open until the outstanding matrices and environment/device acceptance evidence are completed.


## App Check production provider gate — 2026-12-31
- Firebase's current Android reCAPTCHA Enterprise provider guide labels the Android provider as **Preview**, explicitly without an SLA or deprecation policy. It is supported for Android, but this status makes it unsuitable to treat as an already-approved production dependency without an explicit risk decision. Reference: https://firebase.google.com/docs/app-check/android/recaptcha-enterprise-provider
- Firebase's Play Integrity provider guide documents Play Integrity as the built-in Android provider for apps distributed through Google Play, outside Google Play, or both. Setup requires enabling/linking the Play Integrity API in Google Play Console, registering the Android app in Firebase App Check, and registering the signing certificate SHA-256 fingerprint. Reference: https://firebase.google.com/docs/app-check/android/play-integrity-provider
- Current source uses the reCAPTCHA Enterprise App Check provider in release builds and the debug provider in debug builds. Keep this implementation visible as a preview-provider integration, not production App Check acceptance. Evaluate Play Integrity as the production default after the application ID, release-signing identity/fingerprint, Play Console project linkage and target distribution channel are confirmed. Do not swap providers or weaken enforcement without the required project ownership/configuration.
- This is a configuration/governance acceptance gate; no provider code or credentials were changed in this documentation-only checkpoint.


## Newly identified debug App Check backup exposure — OPEN remediation — 2026-12-31
- Source review confirmed `AppCheckInit.kt` persists the Firebase App Check debug token in a SharedPreferences file whose name is dynamically constructed as `com.google.firebase.appcheck.debug.store.<persistenceKey>`.
- Main/release backup rules currently exclude only `forge_key_vault.xml`, clone storage and Room DB artifacts. They do not exclude the Firebase debug-token preference file. Android Auto Backup includes SharedPreferences by default, and the persistence-key suffix prevents a reliable exact filename exclusion. Firebase warns that a debug token can authorize requests from an otherwise unverified device; it must remain private and must not ship to production.
- Risk: a debug token could be backed up or transferred with a debuggable install on a device/account where backup is enabled. No evidence was found that a token was actually backed up or exposed; this is a configuration exposure, not a confirmed compromise.
- Planned correction (not yet implemented): add debug-only Android source-set manifest/resource overlays. Disable backup for the debug variant and exclude the full `sharedpref` domain from debug cloud backup and device transfer, while preserving the existing release backup policy and user data. Extend the existing `BackupPolicyTest` to verify merged debug manifest backup flags and debug backup/transfer exclusions. Do not place a wildcard into release backup policy, and do not change release user-data restore behavior.
- Validation: add Robolectric assertions against the debug variant's merged `ApplicationInfo` and `R.xml.backup_rules` / `R.xml.data_extraction_rules`; then run fresh exact-source Android and Security CI.
- Current Android CI #277 attempt 4 is still validating source SHA `0b340bf01b746b09ef45c1411ddce8891375b1eb`; do not interrupt that run with a source push. The proposed source fix remains pending and Issue #1 stays open.
- References: Android Auto Backup defaults and exclusion-path semantics (https://developer.android.com/identity/data/autobackup); Firebase App Check debug provider security warning (https://firebase.google.com/docs/app-check/android/debug-provider).


## Runtime memory-budget scope clarification — 2026-12-31
- Static source review of `WorldRuntimeFoundation.kt` confirms `EngineMemoryLedger` is a synchronized logical reservation/accounting ledger. Its source comment explicitly states that owners must release reservations and automatic LRU eviction / real resource-lifetime management are future work. Tests prove reservation arithmetic, per-pool caps, negative-value rejection and over-release rejection; they do **not** prove that actual textures, audio buffers, scene assets or other runtime allocations are tracked, evicted or released.
- Keep current claims limited to the logical budget policy and low-RAM worker/queue/simulation settings. Do not describe this as an implemented allocator, automatic leak prevention or OOM guarantee.
- Outstanding implementation/acceptance is to inventory every resource-owning path and bind a bounded lease/reservation to actual allocation + deterministic release on success, failure, cancellation, screen navigation and lifecycle/process teardown; measure heap/GC/jank/thermal pressure on the physical itel A70. Avoid implementing a parallel manager until call sites and ownership are mapped.


## Source remediation checkpoint — 2026-12-31 (implementation committed; CI pending)
- Android CI #277 / run `52883514385`, attempt 4, is **cancelled**. The Android build/unit job reached `:app:testDebugUnitTest` and was cancelled at `2026-12-31T07:17:15Z` after the configured 20-minute job timeout. Lint, APK, release-signing guard and API 35 steps were skipped; this attempt is not green. API 24 (10 instrumented tests), API 25 (10/10, zero skipped/failed) and Firestore emulator rules passed in the same run. Security CI #113 had passed on the previous source SHA, but must be rerun on this patch.
- The only new Robolectric input-boundary test added since the last complete green Android run used a 4,001-character probe. The implementation limit is 4,096 characters (4 KiB), so 4,001 did **not** reach the rejection branch and instead invoked the actual WebView runner inside Robolectric. It is the strongest identified cause for the test-task hang; it is corrected to 4,097 (limit + 1) so the assertion tests the guard before WebView creation. This is a source-based diagnosis; the next CI run must confirm it.
- Debug App Check tokens are held in an SDK-owned SharedPreferences file with a dynamic name. New debug-only manifest/resource overlays disable backup for the debug variant and exclude the entire SharedPreferences domain from both cloud backup and device transfer. The existing Room cloud-backup and clone exclusions are preserved, and Room remains transferable on device transfer under the current policy. **Release/main manifest and release backup resources are unchanged.**
- The existing `BackupPolicyTest` now verifies the debug app backup flag is disabled and the whole SharedPreferences domain is excluded from legacy backup, Android 12+ cloud backup, and device transfer. Existing clone/Room policies remain asserted.
- Source fix and focused tests are one atomic integration commit. Android CI and Security CI on the resulting exact commit are pending; no completion claim is made until both finish successfully.
- Remaining independent gates: ViewModel-level behavior for 100k input preservation; physical itel A70 telemetry; full Maestro journeys; live Firebase/App Check/account-switch/offline replay; expanded DNS/archive/vault adversarial matrices; manual SAST/backup/Room/WebView review; license/provenance/dead-code audit; production signing and branch protection.


## Regression coverage restoration — 2026-12-31
- The preceding exact source commit `7e13d42d31478d4da9bae8d06c419486726610e1` passed Android CI #278 and Security CI #114 in full:
  - Unit/Robolectric: **155 tests; 0 failures, 0 errors, 0 skipped**.
  - API24 and API25: **10/10 tests each**; API35: **10/10** by final job log; no failed/skipped instrumented tests.
  - Android lint, debug APK assembly/upload, release signing fail-closed guard, Firestore rules emulator passed.
  - Security: Gitleaks, MobSFScan, dependency-lock reproducibility and OSV passed.
- Comparison against legacy test classes showed several tests had been consolidated, but specific assertions were missing. The follow-up atomic change restores only the missing behavior in canonical existing suites:
  1. Archive entry compression-ratio boundary uses quotient/remainder arithmetic, preventing integer truncation at fractional limits.
  2. WAT assembler deduplicates identical function signatures, parses signed/unsigned decimal and hexadecimal i32 constants, and rejects unsupported parameter/result/local/block types, invalid constants, blank exports and malformed nesting. Regression coverage includes WAT/WASM headers and JS/WASM input limits.
  3. Firestore model update maps must not mutate `userId` or `createdAt`; Connector kind is immutable.
  4. Gemini music-score JSON parsing is isolated as a deterministic test seam, filters invalid/non-finite frequencies, clamps bpm/frequencies, caps note count, and restores safe defaults for whitespace fields.
  5. Visual Lexicon blank-scene prompt formatting, low-tier and tight character budget are tested again.
- The older duplicate test classes were not copied back. New assertions were added to `ForgeCoreUnitTest`, `GitHubRepoClonerPolicyTest`, `GeminiServicePromptSafetyTest`, and the existing Robolectric suite; no new test harness or module was introduced.
- The follow-up commit and all tests require a fresh exact-HEAD Android and Security workflow before acceptance. Issue #1 remains open until the remaining live/device/governance gates are proven.


## Fail-fast sandbox validation seam — 2026-12-31
- The coverage-restoration commit introduced tests for WASM header/size and JavaScript source/stdin/probe bounds. Source inspection found those budgets were private inline checks, not a reusable validator API. This follow-up exposes only the existing constants as `internal`, adds pure `validateWasmBinary` and `validateJsInputs` contract helpers, and makes runtime execution consume those same helpers. This removes test/runtime divergence and rejects malformed WASM before constructing a WebView.
- WASM checks now validate 8-byte minimum size, 4 MiB maximum, exact magic and version-1 header. JS guard messages and the established 64 KiB/16 KiB/4 KiB bounds remain unchanged.
- Corrected the music-score ABC default to use actual newline characters; added a regression assertion so the fallback is display/notation-ready.
- Android CI #279 / run `52924424587` and Security CI #115 / run `52924424928` were started on parent source `46ec478397653c49e77ec09665c29f41eaf68757`. They are superseded by this follow-up atomic source commit; do not accept the intermediate run as validation of the final HEAD. Fresh exact-head CI is required.


## Follow-up static compile correction — 2026-12-31
- A source-level review immediately after commit `4257d4fd80a4bfad39210367a78f894a970f7f8f` found four residual references to the previous local alias `validator` in the new WASM/JS validator test. The alias had been removed while converting to the shared static API. These references are now fully qualified to the actual `JsWasmSandboxRunner` companion object. No runtime logic or resource thresholds changed.
- Android CI #280 / run `52924943816` and Security CI #116 / run `52924944313` were started on the intermediate SHA `4257d4fd...`; these are not the final validation target and must be retained as history. Fresh exact-head Android/Security workflows will validate the correction.


## JUnit runner correction for Android JSON parser regressions — 2026-12-31
- Android CI #281 / run `52925163383` compiled and executed **163 tests**, but two new music parser tests failed with the exact runtime error: `Method optJSONArray in org.json.JSONObject not mocked`. This is an Android framework stub restriction because the tests were placed in the plain JUnit runner, not a production parser defect.
- Moved these two tests into the existing `ExampleRobolectricTest` suite (`@RunWith(RobolectricTestRunner::class)`, SDK 35), which runs the same Android `org.json` implementation used by production. Removed the duplicated parser tests from the JVM-only `GeminiServicePromptSafetyTest`; production parser code is unchanged.
- No new test class, dependency, runner or harness was added. Fresh Android/Security CI is required on this new exact commit. The failed JUnit report and run #281 are retained as history.


## Follow-up test-source syntax and dependency-resolution record — 2026-12-31
- Android CI #282 / run `52925992002` on source `0b407539...`: `:app:compileDebugUnitTestKotlin` failed due to malformed quote escaping in two JSON literals in the new Robolectric music-score parser regression. The failure was syntax at `ExampleRobolectricTest.kt:72-73`; production parser code was not implicated. The literals are now raw Kotlin triple-quoted JSON with interpolation only for the bounded note array. The ABC fallback assertion now checks an actual newline, not the two-character backslash-n sequence.
- API25 emulator job in the same run failed during Gradle plugin resolution before tests: plugin `org.jetbrains.kotlin.plugin.compose:2.4.21` could not be resolved from Google/Maven/Plugin Portal. The identical source/plugin successfully passed API25 in Android CI #278; treat as transient dependency-resolution until retry evidence. No plugin version was changed or dependency check bypassed.
- API24 job status was still in progress at time of this patch; preserve its eventual result. Firestore rules passed; Security CI #118 passed Gitleaks, MobSFScan, lock reproducibility and OSV.
- This source correction is test-only and documentation-only; fresh Android/Security workflows on the new exact HEAD are required. Do not accept #282 as green.


## Superseding live audit checkpoint — 2026-12-31 17:12 WIB

- Live integration HEAD before this WORKLOG commit: 48f592fdb32c89a4a157c3badd2c29bf493b2c71.
- Main: ffe58302e0efd9139029c04d5ac4bb5ade87f076; compare: 442 ahead / 0 behind; merge base: ffe58302e0efd9139029c04d5ac4bb5ade87f076. Main is unchanged.
- Issue #1 remains OPEN; live pull-request search returned zero open PRs.
- Exact source-validation SHA: ca5ae4f8b33968c39cddb6b4385648683dfb7393.
- Android run 52942955779: FAILURE. Unit/Robolectric, lint, debug APK, signing guard, Firestore emulator and API24 passed. API25/API35 failed at emulator/ADB split-APK installation; Maestro could not launch because the app package was not installed. Logs show device offline and ShellCommandUnresponsiveException, not an application assertion failure.
- Security run 52942955926: SUCCESS on the same source SHA; Gitleaks, MobSFScan, dependency lock reproducibility, Firestore emulator and OSV passed.
- Failed-job rerun was initially accepted, but the workflow attempt became CANCELLED. Individual rerun calls then returned HTTP 403 because the jobs were no longer in the current attempt. No active retry exists. A fresh exact-source run requires an authorized push/dispatch path.
- GitHub connection reports admin and push permission. Execution workspace is not a local clone; no .git directory, checkout, remote, local Android SDK or emulator exists. No local build/source-edit/device-test claim is made.
- Physical itel A70, live non-production Firebase/App Check, production signing and branch protection/required checks remain unverified. No GitHub setting changed.
- Canonical ledger: docs/audits/LEDGER.md. FP-D01..FP-D10 remain protected from reimplementation. No source remediation is justified by the current emulator-install failure alone.
- Documentation commits: ledger creation 51c380f8348172eab0d49de3b2e35b5f5b9b8240; retry-state correction 2ba142b28f126e2cb584a60faff16b1cc306acf3; README reconciliation a566ccd732edbb49e0ce6910f935a628da9da431; Stage 3 reconciliation 48f592fdb32c89a4a157c3badd2c29bf493b2c71.

### Current FP-01..FP-20 gate table

| Task ID | Status | Scope file | Bukti SHA dan run ID | Tanggal | Catatan |
|---|---|---|---|---|---|
| FP-D01 | DONE_VERIFIED | ForgeDatabase.kt, ForgeRepository.kt, ForgeViewModel.kt, ForgeDatabaseSyncTest.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Five-entity compare-and-mark regression test passes in the 164-test unit suite; static scan confirms all five families/direct completion paths use compare-and-mark. The later 6e29 test-only commit did not change this scope. |
| FP-D02 | DONE_VERIFIED | Models.kt, ForgeCoreUnitTest.kt, Firestore update mapping | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Five-model update-map invariant test passes; userId/createdAt excluded and connector kind immutable. Later 6e29 commit did not change this scope. |
| FP-D03 | DONE_VERIFIED | ForgeRepository.kt, ForgeDatabaseSyncTest.kt, Firestore rules tests | Android run 52949931948 and Security run 52949932516, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Tombstone snapshot protection and queued clear cutoff tests pass; Firestore emulator 5/5. Later 6e29 commit did not change this scope. |
| FP-D04 | DONE_VERIFIED | ForgeViewModel.kt, NetworkConnectivityPolicy.kt, ForgeRepository.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. NetworkConnectivityPolicyTest passes; source review confirms validated-network predicate, single pending sync Deferred and onCleared callback/audio cleanup. Later 6e29 commit did not change this scope. |
| FP-D05 | DONE_VERIFIED | RemoteEndpointPolicy.kt, RemoteEndpointPolicyTest.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. 15 endpoint tests pass, covering mixed/empty DNS, special IPv4/IPv6, local zones, metadata aliases and localhost variants. Later 6e29 commit did not change this scope. |
| FP-D06 | DONE_VERIFIED | GitHubRepoCloner.kt, GitHubRepoClonerPolicyTest.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. 10 cloner policy tests pass, including path traversal, compression ratio, budgets, restore and TLS downgrade/private DNS. Later 6e29 commit did not change this scope. |
| FP-D07 | DONE_VERIFIED | BoundedInputReader.kt, JsWasmSandboxRunner.kt, GitHubRepoCloner.kt and related tests | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Bounded reader tests 7/7, sandbox input/binary/bridge limits and cancellation checks pass; bounded stream/cancellation behavior retained. Later 6e29 commit did not change this scope. |
| FP-D08 | DONE_VERIFIED | package-lock.json, app/gradle.lockfile, Gitleaks/MobSF/OSV workflows | Security run 52949932516, exact SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; SARIF artifact 18324060547 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current exact-source Security success: full-history Gitleaks, MobSFScan, npm/Gradle lock reproducibility and OSV all succeeded; OSV says No issues found. Later 6e29 commit did not change these scopes. |
| FP-D09 | DONE_VERIFIED | AppCheckInit.kt, GeminiService.kt, IntegrationsClient.kt, Firebase/Wandbox tests | Android run 52949931948 and Security run 52949932516, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; API24/25/35 artifacts and unit report | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Unit and API24/25/35 instrumentation each pass their recorded suites; local-only Firebase/no-config and DNS/offline guards retained. Later 6e29 commit did not change these scopes. |
| FP-D10 | DONE_VERIFIED | .github/workflows/android-ci.yml and .github/scripts/tests/test-ensure-debug-app-installed.sh | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck. POSIX install-guard tests passed; workflow has Markdown-only push paths-ignore and full pull_request trigger. Later 6e29 commit changes only Maestro YAML, not workflow scope. |
| FP-01 | OPEN | Git refs, workflow runs, Issue #1 | Source SHA 6ced4c56ec05465f2b39307038a44efdcef538a8; Android 52955197233 IN_PROGRESS; Security 52955197677 SUCCESS | 2026-12-31 | Live integration HEAD 0bda6f636fe28e964fc141c422f5beebfcb953a8; main ffe58302e0efd9139029c04d5ac4bb5ade87f076; 488 ahead / 0 behind. Security passed on exact source SHA; Android exact source run remains in progress at API35/Maestro. Main unchanged; open PR 0; Issue #1 sole open issue. Owner: audit engineer. Next: complete API35/Maestro and verify exact source run conclusion. |
| FP-02 | OPEN | .github/workflows/android-ci.yml, Android tests and artifacts | Android 52955197233 on SHA 6ced4c56ec05465f2b39307038a44efdcef538a8 | 2026-12-31 | Completed: 164 unit/Robolectric tests (0 failures/errors/skips), lint PASS, debug APK assembly PASS, release signing fail-closed guard PASS, Firestore emulator 5/5, API24 10/10, API25 10/10. API35 instrumented + Maestro still running. Artifacts: unit 18325662488, API24 18326072994, API25 18326745428, debug APK 18326531742 (32,177,123 bytes). Owner: audit engineer. Next: inspect API35 and Maestro artifact/log. |
| FP-03 | OPEN | Only source/test files implicated by reproduced failures | SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; Android 52949931948 | 2026-12-31 | The latest run has no reported application assertion failure so far; API24/25 and unit suite passed. No speculative product source change made. FP-03 remains open until the API35/Maestro outcome is known. Owner: audit engineer. Next: classify any actual failing assertion from the completed job log. |
| FP-04 | OPEN | README.md, WORKLOG.md, docs/audits/, Issue #1 | Current source SHA 6ced4c56ec05465f2b39307038a44efdcef538a8; live docs HEAD 0bda6f636fe28e964fc141c422f5beebfcb953a8 | 2026-12-31 | Superseding task reports, runbooks, D-task evidence, FP-06 link audit and FP-09 inventory are recorded. README/Stage3/Issue still require final sync to current Android run conclusion. Owner: audit engineer. Next: batch-sync all status sources after API35/Maestro completes. |
| FP-05 | DONE_VERIFIED | Issue #1 body/checklist | Issue #1 updated 2026-12-31; https://github.com/bowoheru37-crypto/ForPrompt/issues/1 | 2026-12-31 | FP-01..FP-20 checklist exists in the master issue; no duplicate sub-issues created. SKIPPED_ALREADY_VERIFIED: no change to this checklist task. |
| FP-06 | OPEN | All 21 Markdown files; README, WORKLOG and Stage 3 | Audit commit c9b20c732059acc7eb7ac4660d89f040b90843e5; tree snapshot 6e29d902e0346fae220d2289946896f2c1312b8f | 2026-12-31 | Scanned all 21 tracked Markdown files for relative Markdown links; found and fixed two malformed CI #133 link destinations in WORKLOG and Stage 3. No other broken relative Markdown targets found. External URL reachability and broader non-Markdown terminology scan remain open. Owner: audit engineer. Next: validate external links and scan source/config docs. |
| FP-07 | OPEN | Repository-wide source, manifest, resource, reflection and asset references | No complete current-head dead-code evidence | 2026-12-31 | No file deletion performed or authorized. Similar filenames are not evidence. Owner: audit engineer. Next: prove references before reporting candidates. |
| FP-08 | OPEN | Room migrations, WebView, backup rules, MobSF SARIF | Security 52949932516, SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; SARIF artifact 18324060547; triage doc c8e4c94027d585000b6fed4162c9b0739feb0ebb | 2026-12-31 | 39 MobSF findings across 12 rule IDs triaged in docs/audits/FP-08-MOBSF-MANUAL-TRIAGE.md. Room SQL, logging, WebView and cleartext findings have evidence-based dispositions; allowBackup=true remains a TRUE POSITIVE/residual control gap pending complete data-path inventory and owner policy decision. Owner: audit engineer + repository owner for backup decision. Next: finish backup inventory and decide explicit policy. |
| FP-09 | OPEN | package-lock.json (646 npm packages), app/gradle.lockfile (547 Gradle coordinates), docs/audits/FP-09-DEPENDENCY-LICENSE-PROVENANCE.md | Inventory commit 944a13ba2cc5356a6bc0a91d51c83931d8abec35; Security 52955197677 SUCCESS on SHA 6ced4c56ec05465f2b39307038a44efdcef538a8 | 2026-12-31 | npm license fields: 645/646 present; fuzzy@0.1.3 missing license metadata. Gradle lock has 547 coordinates but no embedded license/source metadata. Lock reproducibility and OSV passed again on current source SHA. Full Gradle POM/license/provenance review remains open. Owner: audit engineer. Next: obtain authoritative Gradle metadata and fuzzy license evidence. |
| FP-10 | OPEN | GitHub archive clone, WorkspaceBundleIo, bounded stream tests | Coverage map commit 7488539d8d3ffc207ceb041464d4bbd4e01de9c9; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Existing coverage mapped: bounded stream exact/oversize/zero-read/cancellation; JSON import/export caps; ZIP traversal, ratio, entry/path budget and clone restore. Missing: actual ZIP bomb fixtures, disk-full injection, interrupted extraction cleanup, rollback failure and concurrent operations. No tests duplicated or source changed. Owner: audit engineer. Next: add narrow tests only where an existing seam supports them. |
| FP-11 | OPEN | SecureKeyStore, Android Keystore instrumentation and backup rules | Coverage map commit b8bac06fc63383fad89890c4e91cb7f308f99dff; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Existing owner isolation, size cap, legacy marker, rotation and backup-exclusion tests mapped. Missing: key-loss, rotation rollback/deletion failure, restore/reinstall and Keystore deletion failure. No stable injectable Keystore seam found in inspected constructor; no broad constructor refactor made. Owner: audit engineer. Next: design focused failure seam only with a failing reproducer. |
| FP-12 | OPEN | RemoteEndpointPolicy.kt, GitHubRepoCloner.kt and related tests | Coverage map commit 9558303b674962d8ce3c9541432d4d9bbbd862b4; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Existing 15 endpoint tests and 10 cloner policy tests are mapped in docs/audits/FP-12-DNS-SSRF-COVERAGE.md. Missing targeted cases: rebinding, IPv4-mapped IPv6 and NAT64/translation; real redirect-chain integration remains unverified. FP-D05/FP-D06 not reimplemented. Owner: audit engineer. Next: add narrow regression tests after current Android workflow completes. |
| FP-13 | OPEN | .maestro/01..05 journeys, Android API24/25/35 | Test commit 6ced4c56ec05465f2b39307038a44efdcef538a8; Android 52955197233 IN_PROGRESS; Security 52955197677 SUCCESS | 2026-12-31 | Previous run 52952841863: API24/25/35 10/10 each, Maestro 4/5 passed; only Codex JS Sandbox nested horizontal selector failed. Explicit swipe fix committed in 6ced4c5. Current exact-source run has API24/25 10/10, unit 164, Firestore 5/5, lint/build/signing guard PASS; API35/Maestro pending. Offline airplane-mode and process-death journey still needs explicit coverage. Owner: audit engineer. Next: inspect current Maestro result, then add explicit offline mode/process-death test. |
| FP-14 | OPEN | ForgeViewModel.kt, ForgeRepository.kt, existing tests | No extraction commit authorized by evidence in this checkpoint | 2026-12-31 | No broad refactor performed. Require focused seam and behavior-preserving regression test before each extraction. Owner: audit engineer. Next: defer until a concrete seam and tests are identified. |
| FP-15 | OPEN | Compose, media, runtime, network, audio and WebView code | Static audit commit c6dd389fddfa5eff98dc7f2217bb5f6c72222213; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Static observations documented: lifecycle-aware StateFlow collection, stable LazyColumn keys, sampled bitmap decode, bounded file input, network timeouts/redirect policy, AudioTrack release and WebView cleanup. Profiling/recomposition/jank/thermal/native heap evidence is absent. Owner: audit engineer + device operator. Next: collect FP-18 physical profile. |
| FP-16 | OPEN | app/build.gradle.kts, proguard-rules.pro, release artifact reports | Audit commit af2d01de599cf98993070bdd621dfed6b53da4f8; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; debug artifact 18323373237 | 2026-12-31 | Release minify is disabled and resource shrinking is not enabled; no baseline profile found. Debug APK is 32,177,130 bytes and is not a release size baseline. Signing guard is not a production signature. Owner: audit engineer + release owner. Next: evaluate narrow keep rules and a dedicated release-validation build before enabling shrink. |
| FP-17 | OPEN | Lifecycle/resource ownership, cache/queue bounds, bitmap/audio/WebView | Audit commit 853f66ac54af1e59a773ace7145aca4bdf2b0688; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Static checklist documents ViewModel callback/sync/audio cleanup, bitmap bounds/recycling, stream scopes and WebView destruction. Sustained PSS/GC/ANR/OOM/leak testing and full repository queue/cache inventory remain unverified. Owner: audit engineer + device operator. Next: execute physical stress profile. |
| FP-18 | BLOCKED_EXTERNAL | Physical itel A70 device, docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md and docs/runbooks/FP-18-ITEL-A70-FIELD-ACCEPTANCE.md | User-supplied screenshot evidence catalogued in docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md (10 PNGs, 686x1536 with SHA-256); runbook commit 48ad007458d6195b5a78a3fc6f1094f67182fae4 | 2026-12-31 | Ten user-supplied screenshots document Local Test Mode, Providers, Create, Runtime Lab, Hub, Chat and Codex; they are functional observations only. No independent device build fingerprint/RAM/chipset or PSS/GC/jank/ANR/OOM/thermal/battery telemetry exists. Runbook defines remaining measurements. Owner: repository owner/device operator. Required: attach real device metrics and exact APK/source hashes. |
| FP-19 | BLOCKED_EXTERNAL | Non-production Firebase and docs/runbooks/FP-19-FIREBASE-NONPRODUCTION-ACCEPTANCE.md | Runbook commit d30f38452fd8fe5fd01b3d7e79713f12278840d7; Firestore emulator run 52949932516 is not live Firebase evidence | 2026-12-31 | Runbook covers Auth, App Check, rules, two-account isolation, five entity families, offline replay and conflict recovery. Owner: repository owner/Firebase administrator. Required: real non-production project evidence; emulator PASS alone does not qualify. |
| FP-20 | BLOCKED_EXTERNAL | Production identity/signing/GitHub governance/distribution and docs/runbooks/FP-20-PRODUCTION-RELEASE-GOVERNANCE.md | Runbook commit 98ad228740c8eec95da2ba3cbf14c03f17558cb6; no production signature/settings evidence | 2026-12-31 | Runbook defines app identity, externally signed APK/AAB, branch protection, required checks and distribution evidence. Owner: repository owner/release owner. No settings changed and no production signing claimed. |
FP-D01 through FP-D10 are excluded from reimplementation. Existing source,

Keep Issue #1 open. Next priority: obtain a fresh exact-source Android CI run and record final per-job results. No merge, file/branch deletion, force-push, history rewrite or risk acceptance.


## Superseding live checkpoint — 2026-12-31 (run 52949931948)

- Source/workflow SHA: 69a9640eea9a16f5e65344df56a04f233f4808f1.
- Main: ffe58302e0efd9139029c04d5ac4bb5ade87f076.
- Integration at documentation refresh: 853f66ac54af1e59a773ace7145aca4bdf2b0688; 468 ahead / 0 behind; main is merge base.
- Security run 52949932516: SUCCESS on the source SHA. Gitleaks, MobSFScan, dependency lock validation and OSV completed successfully; OSV log says No issues found. MobSF SARIF artifact 18324060547 contains 39 findings across 12 rule IDs; manual triage is recorded in docs/audits/FP-08-MOBSF-MANUAL-TRIAGE.md.
- Android run 52949931948: IN PROGRESS on the same source SHA at this checkpoint. Verified completed: unit/Robolectric 164 tests, 0 failures/errors/skips; POSIX APK guard test; lint; debug APK assembly; release signing fail-closed guard; Firestore emulator 5/5; API24 10/10; API25 10/10. API35 instrumented and Maestro remain in progress and are not counted as PASS.
- Artifacts: unit report 18324960209; API24 report 18323123529; API25 report 18324790036; debug APK 18323373237 (32,177,130 bytes).
- Added task-specific audit/runbook docs: FP-08, FP-10, FP-11, FP-15, FP-16, FP-17 reports and FP-18, FP-19, FP-20 runbooks. FP-D01..FP-D10 remain protected from reimplementation.
- No source application change was made in the docs-only commits after the source SHA. Main unchanged; no merge, force-push, history rewrite, deletion or GitHub settings change.
- Issue #1 remains OPEN. Next priority: obtain final API35/Maestro result, then synchronize Issue #1 and all current documentation. Physical device, live Firebase and production release gates remain BLOCKED_EXTERNAL.


## One-click QA/evidence pipeline — implementation checkpoint 2026-12-31

- Integration source commit: f91a598dba832e80de051f4e8c176e9891a88431. main remains ffe58302e0efd9139029c04d5ac4bb5ade87f076; integration was 493 ahead / 0 behind.
- Previous Android run 52955197233 failed one Maestro flow because CodexScreen did not render the completed JavaScript ExecutionResult. Unit/Robolectric (164), lint, debug APK assembly, release signing guard, Firestore 5/5, API24 10/10 and API25 10/10 passed; four of five Maestro flows passed.
- CodexScreen now renders bounded stdout/stderr/compiler output; Maestro checks both the output tag and expected 42. This is a functional UI fix, not a test relaxation.
- Android CI calls the canonical security workflow as a reusable job and runs an always-executed evidence collector. The intended single manual workflow dispatch includes Android, API24/25, Firestore, Gitleaks, MobSFScan, OSV and evidence packaging. The evidence bundle is designed to contain available APKs, reports, screenshots/recordings, HTML/Markdown/JSON and SHA-256 checksums.
- Five Maestro journeys now contain named screenshot checkpoints. Firestore test output is uploaded separately.
- Exact-head Android run 52959488126 and standalone security run 52959488154 were queued at this documentation checkpoint. The Android run contains the reusable security-audit jobs; the standalone run may be superseded by the shared security concurrency group. Verify the Android run's nested security jobs and evidence-bundle artifact before acceptance.
- No test or screenshot pass is claimed until the exact source commit's jobs and artifact contents are inspected. Physical itel A70, live Firebase Auth/App Check, residual adversarial archive/vault/DNS, full license/provenance, dead-code, signing and branch-protection gates remain open.


## Maestro source-fixture correction — 2026-12-31

The archived failure screenshot from Maestro artifact 18325908423 showed the test was launched with the default HTML document, which had no inline JavaScript. The probe input alone cannot make an empty extracted HTML script executable; the application correctly returned an error. This is a test-fixture defect distinct from the previously fixed missing output panel.

Follow-up source commit 279a60086666a4d761cbf98080abe69f4c8c10ac updates the Codex sandbox journey to place a valid inline script in the editor, execute the probe, scroll to the output panel, assert the expected value, and capture the screenshot. The prior Android run 52959488126 was superseded before completion and is not accepted. The new Android run 52959791817 is pending on this exact test commit; security run 52959791865 is also pending/cancelled subject to the reusable security job in the Android run. Do not mark FP-02/FP-03/FP-05/FP-06 complete until exact-head CI and evidence-bundle contents are inspected.


## Final Maestro setup ordering correction — 2026-12-31

The sandbox panel must be opened before editing the Codex HTML fixture and before locating the probe field. Follow-up commit 9c7a9a67fd30c631639a1196ab4aa986b2b75ab0 orders the flow as: open sandbox → set valid inline HTML script → return to probe → run → scroll to visible output → assert 42 → capture screenshot. This avoids attempting to locate a hidden sandbox control. New Android CI run 52959999528 and security run 52959999474 are queued on the corrected exact source/test SHA. Prior run 52959791817 is not accepted because it used the earlier flow ordering.


## Current audit checkpoint — 2026-12-31 (live reconciliation and first test correction)

- Verified live GitHub refs: main `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration `55a22f6b5dc5f81c33328dce4ebd4968e0a9c319`; integration 507 ahead / 0 behind, merge base main. The older `78fb3b56...` SHA is the parent of current main. PR #2 is closed/merged into integration; Issue #1 remains open; main is unprotected. No main update, merge promotion, force push or history rewrite occurred.
- Phase 0 reviewed README, WORKLOG, metadata, all existing audit docs, workflows, Firestore rules/tests, manifests, backup rules, .env.example and .gitignore. Existing `docs/audits/LEDGER.md` is the canonical ledger; no duplicate ledger file was created. Remote inventory contains 167 tracked files and two workflow files. Content-wide TODO/dead-code/duplicate proof remains open; no deletion made.
- P0 backup review: debug builds disable backup and exclude all SharedPreferences; release/main still has allowBackup=true, with provider vault, cloned repos and Room database excluded from cloud backup and Room retained for device transfer. FP-08 remains BLOCKED-EXTERNAL pending complete release data-path inventory and owner policy decision; no user-data behavior was changed.
- Baseline local commands `./gradlew --no-daemon :app:testDebugUnitTest`, `./gradlew --no-daemon :app:lintDebug`, `./gradlew --no-daemon :app:assembleDebug` are UNVERIFIED because this workspace has no confirmed local checkout/Gradle/JDK/Android SDK. Exact-head CI 52968954801 on `0f7190b9807c46abc42b35967a64064a3431594d`: 165 unit tests, one Robolectric failure at diagnostics JSON raw substring assertion; lint/build skipped; Firestore passed; API24 and API25 each had two Hub navigation assertions fail because the target LazyColumn item was not scrolled into view; API35/Maestro skipped. Gitleaks, dependency lock validation, MobSFScan/SAST baseline and OSV passed within the Android workflow; separate security run 52968954774 was cancelled.
- Downloaded unit report artifact 18332105822 and confirmed the exact failing test line. Corrective test-only commit `55a22f6b5dc5f81c33328dce4ebd4968e0a9c319` replaces raw JSON substring checks with structural `JSONObject` field assertions. Production diagnostics code is unchanged. Exact-head CI for the correction is not yet returned; FP-21 is IN-PROGRESS, not verified.
- Next batch: fix the API24/API25 Hub UI test's lazy-list visibility using an explicit scroll-to-node operation, then run the exact-head CI and update the ledger before any other implementation batch.


## Hub instrumentation visibility correction — 2026-12-31

- Current integration HEAD at checkpoint: `94f06d4b7abdb7d9b1531065a9cbc5798986a967`; main `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; 511 ahead / 0 behind.
- API24/API25 baseline logs showed two failures each because the `Offline Cache & Cloud Sync` card was below the initial LazyColumn viewport; the app text is present in HubScreen, but the test never scrolled to it. The test now targets stable `hub_content_list` and `hub_sync_card` semantics tags and calls `performScrollToNode(hasTestTag("hub_sync_card"))` before the same visible-text assertion. No assertion was removed or weakened.
- Changed `HubScreen.kt` only to add semantics tags; changed `ExampleInstrumentedTest.kt` to scroll before checking. Commits: `5603951c76fdaaf8e9b7b491a2925eb05d4d48a1`, `94f06d4b7abdb7d9b1531065a9cbc5798986a967`.
- FP-21 remains IN-PROGRESS for structural JSON validation; FP-22 is IN-PROGRESS for Hub API24/API25 instrumentation. The combined exact-head workflow was not returned by GitHub run lookup at this checkpoint; no pass is claimed. Next action is inspect current-head CI and reports before further edits.


## P0 backup-policy gate disposition — 2026-12-31

- FP-08 is now explicitly BLOCKED-EXTERNAL, not an implementation defect that can be safely closed by changing defaults without owner approval. The debug variant disables backup and excludes all SharedPreferences; release/main keeps `allowBackup=true`, excludes provider vault, cloned repositories and Room DB/sidecars from cloud backup, and allows Room device transfer under the existing policy.
- Updated `docs/audits/FP-08-MOBSF-MANUAL-TRIAGE.md` with exact owner actions: full release data-path inventory; build and inspect merged release manifest/resources; choose disable-all or selective-backup policy; add release merged-manifest regression coverage; execute non-production backup/restore; rerun exact-head Android/security CI; attach evidence to Issue #1.
- Updated canonical `docs/audits/LEDGER.md` FP-08 status to BLOCKED-EXTERNAL. No manifest, backup XML, data store, or user-data behavior was changed. Required owner decision and evidence remain outstanding.


## Ledger status vocabulary normalization — 2026-12-31

The canonical ledger now consistently defines the six allowed current task statuses: DONE-VERIFIED, DONE-UNVERIFIED, IN-PROGRESS, OPEN, BLOCKED-EXTERNAL and SUPERSEDED. Historical CI conclusions remain evidence outcomes, not task statuses. No implementation files changed.


## Phase 0 Kotlin marker inventory — 2026-12-31

- Fetched and scanned all 78 Kotlin production/test/instrumentation files at source/test SHA `94f06d4b7abdb7d9b1531065a9cbc5798986a967` for TODO/FIXME/XXX/HACK markers: zero matches. This is not a dead-code or correctness proof.
- The 167-file recursive tree maps the Android app, Kotlin core/data/AI/runtime/network/UI, resources, Room/Firestore tests, Firebase emulator tests, workflows and Maestro journeys. Existing duplicate Visual Lexicon Markdown assets and stale-path source-text candidate remain retained pending reference/provenance proof. No source/asset deletions or broad refactors were made.
- Current live docs HEAD at this checkpoint: `0f2282500475e35d6e3ae388d70c130067913c64`; CI source/test SHA remains `94f06d4b7abdb7d9b1531065a9cbc5798986a967`. Local git status is UNVERIFIED because the local repository checkout is not attached to this execution environment.


## Local Gradle baseline environment check — 2026-12-31

- Verified container starts at `/` with no ForPrompt checkout and no `./gradlew`; `ANDROID_HOME` is unset and no Android SDK path is present. Installed runtime is OpenJDK 21.0.12 rather than JDK 17.
- Executed the exact baseline commands `./gradlew --no-daemon :app:testDebugUnitTest`, `./gradlew --no-daemon :app:lintDebug`, and `./gradlew --no-daemon :app:assembleDebug`. Each returned exit code 127 with `bash: ./gradlew: No such file or directory`. All three local results are UNVERIFIED, not FAIL and not PASS. Remote GitHub Actions remains the available build/test environment.
- Documentation branch HEAD at this checkpoint: `a2ec2f50c11cf115c2724edcc4c47769be000ff6`; Android CI source/test SHA is `94f06d4b7abdb7d9b1531065a9cbc5798986a967`.


## P0 Brain retrieval relevance gap — 2026-12-31

- Added stable ledger task FP-23 after searching existing IDs; no duplicate ID existed. Existing `BrainContextBuilder` is bounded, sanitized and injection-framed, but it selects the first 12 enabled entries in supplied list order and does not receive the current prompt. Existing tests cover framing, deduplication, malformed/disabled entries and size budgets, not relevance ordering.
- FP-23 is OPEN. Proposed minimal implementation: deterministic bounded lexical ranking using the current user query, stable tie order, fallback to existing order when no tokens match, and prompt propagation through existing call sites. Preserve owner-scoped Room data flow, untrusted JSON framing and existing method/constructor compatibility; no dependency or semantic-model call.
- No source code changed in this audit checkpoint. Implement only after the current exact-head CI result is known, then add focused tests and update ledger/WORKLOG before the next batch.


## Exact-head CI progress — Hub test sequencing failure — 2026-12-31

- Android CI run `53002080752` validates source/test SHA `94f06d4b7abdb7d9b1531065a9cbc5798986a967`. JUnit artifact `18345081798` independently inspected: 165 tests, 0 failures, 0 errors, 0 skipped. The diagnostics JSON structural assertion passes.
- On the same run, static secret/permission policy, lint, debug APK assembly, release signing fail-closed guard, Firestore emulator, Gitleaks, MobSFScan/SAST, npm/Gradle lock reproducibility and OSV all passed. Debug APK artifact `18345561922` is 32,195,769 bytes (debug only).
- API24 job `164110700693` failed one Hub instrumentation test. Log proves the test scrolls to the Sync card after returning, then fails to scroll back to the next destination card before clicking `open_brain_screen_card`. This is a test sequence defect introduced by FP-22, not yet evidence of an app navigation defect. API25 and API35/Maestro remain in progress at this checkpoint.
- FP-22 remains IN-PROGRESS. Next minimal correction: call `performScrollToNode(hasTestTag(cardTag))` on `hub_content_list` before each destination click. Do not remove destination assertions or relax the test.


## API24/API25 Hub instrumentation failure classification — 2026-12-31

- Exact-source Android CI run `53002080752`, SHA `94f06d4b7abdb7d9b1531065a9cbc5798986a967`: both API24 job `164110700693` and API25 job `164110699906` failed the same one test, `hubManagerDestinationsOpenAndReturnWithoutFirebaseConfiguration`, at `open_brain_screen_card`. Logs show the test had scrolled to the Sync card after the previous destination and then attempted the next card without scrolling back. No app navigation defect is established.
- FP-22 remains IN-PROGRESS. The minimal correction is to scroll `hub_content_list` to each `cardTag` before its click. Preserve all five destination checks and return-to-Hub checks. API35/Maestro and final Android job conclusion are still pending.


## Hub destination loop scroll correction — 2026-12-31

- API24 and API25 on run `53002080752` both failed the same test because the prior correction scrolled to the Sync card after return, but the next destination card was not brought into view before click.
- Test-only correction committed as `f2bc37b55f15e5b7d7252564a14c8ef3799b1068`: before every destination tap, the test calls `performScrollToNode(hasTestTag(cardTag))` on `hub_content_list`. It retains all five destination assertions and the return-to-Hub Sync assertion.
- FP-22 remains IN-PROGRESS until a new exact-source Android run passes API24/API25 and API35/Maestro. The prior run's unit 165/165, lint, debug build, signing guard, Firestore, Gitleaks, SAST, locks and OSV passes are evidence only for SHA `94f06d4...`, not this new correction.


## 2027-01-01 — FP-03 Codex Maestro output assertion diagnosis and correction

- The requested path `docs/audits/RECONCILIATION_LEDGER.md` does not exist on the integration branch. The established canonical ledger is `docs/audits/LEDGER.md`; it was updated in place rather than creating a duplicate ledger.
- Inspected Android CI run `53003462803`, job `164115360910`, artifact `18346687444`. The Maestro report records 4/5 flows passed; `02_codex_js_sandbox.yaml` failed only at standalone text assertion `42`.
- Extracted the artifact screenshot and screen hierarchy at `output/2026-12-31_170349/Codex Sandboxed JS Debugger/screen-hierarchy/step-022-assertCondition-42.json`. The node tagged `codex_sandbox_output_text` contains exactly the combined text `sandbox-source-ready\n42\n[eval] undefined`; the screenshot visibly renders the value 42. This proves runtime output exists and explains why Maestro cannot match `42` as a separate node.
- Minimal test-only change committed as `1e44b60016b58ed18bf22bbf5241fca8de7b44c2` in `.maestro/02_codex_js_sandbox.yaml`: HTML fixture sets `window.__forgeSourceExecuted = true`; probe evaluates `window.__forgeSourceExecuted ? 40 + 2 : 0`; assertion targets the complete standalone output `[eval] 42`. No production Kotlin or runtime code changed.
- Exact-head Android CI run `53006703169` is QUEUED for the new commit. Workflow command to validate Maestro is `maestro test --format junit --output app/build/reports/maestro/maestro.xml --test-output-dir app/build/reports/maestro/output .maestro/`. Result is pending; FP-03 remains IN-PROGRESS. The earlier run's unit/lint/build/API24/API25/security successes do not validate this new commit.
- Residual risk: the Maestro assertion fix still needs exact-head CI confirmation. No physical itel A70 or live Firebase evidence is implied.
- Next batch: complete FP-02 exact-head CI verification for run `53006703169`; inspect the Codex flow and full job/artifacts before changing any application code.


## 2027-01-01 — FP-01 live repository and workflow reconciliation

- Reconciled GitHub refs directly: `main=ffe58302e0efd9139029c04d5ac4bb5ade87f076`; `integration/forprompt-comprehensive-audit=b3488f3a7d5b4125d474184ead6dc1dba8605b4b`. `compare_commits(main, integration)` reports 534 ahead / 0 behind; merge base is main HEAD. Main was not changed.
- Inventory rechecked: repository default branch is `main`; the integration branch exists; no open PRs; Issue #1 is the sole open issue and remains OPEN. No issue or PR was closed.
- Exact source/test CI run `53006703169` validates `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`. Current branch HEAD is two commits later. `compare_commits(1e44b60016b58ed18bf22bbf5241fca8de7b44c2, b3488f3a7d5b4125d474184ead6dc1dba8605b4b)` confirms the only intervening files are `WORKLOG.md` and `docs/audits/LEDGER.md`; no app, test, workflow, or dependency file changed after the tested source/test SHA.
- Live job evidence: Firestore emulator, API24, full-history secret scan, Kotlin/XML SAST, dependency-lock validation and OSV completed SUCCESS. API25 and the primary Android job (including API35 instrumentation and Maestro) remain IN_PROGRESS. Current artifacts include unit/Robolectric report `18347560586`, API24 report `18348235032`, debug APK `18347775972`; the run has not completed and these artifacts alone do not establish full acceptance.
- FP-01 changed OPEN → IN-PROGRESS. FP-02 and FP-03 remain unverified/in progress pending the final API25/API35/Maestro result and artifact inspection. The canonical ledger is `docs/audits/LEDGER.md`; the requested `docs/audits/RECONCILIATION_LEDGER.md` is absent, so no duplicate ledger was created.
- Residual: full workflow conclusion, Maestro screenshots/report, and final API25/API35 results are pending. Physical itel A70, live Firebase, and release governance remain outside hosted CI proof.
- Next: complete run `53006703169` on source/test SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`; inspect the API25/API35 results and Maestro report before changing FP-02/FP-03 status.


## 2027-01-01 — API25 emulator transport failure classification (run 53006703169)

- Run `53006703169` still validates source/test SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2` and remains IN_PROGRESS because the primary Android/API35+Maestro job has not completed.
- API24 job `164126081245` completed SUCCESS; Firestore emulator `164126080844`, full-history secret scan `164126081431`, Kotlin/XML SAST `164126081704`, lock validation `164126081831`, and OSV `164127167945` completed SUCCESS.
- API25 job `164126081197` completed FAILURE at the instrumentation setup/install stage. Log evidence: emulator console could not start for emulator-5554; ADB daemon connection warning; `com.android.ddmlib.ShellCommandUnresponsiveException` thrown from `SplitApkInstaller.uploadApk`; UTP `Failed to install split APK(s)`; Gradle then could not load `TEST-emulator-5554 - 7.1.1-_app-.xml`. Artifact `18347478346` was uploaded (8,447 bytes). No JUnit test assertion failure or test-result XML was recorded for API25. This is classified as unresolved emulator/ADB transport/install failure; it is not proof of a production-code regression and cannot be counted as API25 PASS.
- Workflow definition uses `api-level: [24, 25]`, SwiftShader, 2 GiB emulator memory and `./gradlew --no-daemon :app:connectedDebugAndroidTest`. The failure occurs before a test assertion, at test APK install/startup. No workflow/source code change was made in this classification batch.
- Reconciled branch HEAD is `64ccc2133b809cf775255a5c09dd70c17f513bc0`; compare to tested source/test SHA reports four commits ahead and only `WORKLOG.md` and `docs/audits/LEDGER.md` changed. `main` remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration is 534 ahead / 0 behind. Issue #1 remains the only open issue; no PRs are open.
- FP-01 remains IN-PROGRESS. Residual: API25 rerun required to distinguish transient emulator/ADB instability from a repeatable CI setup defect; API35/Maestro and overall workflow conclusion remain pending. No device, live Firebase or release governance acceptance is implied.
- Next: inspect completion of run `53006703169` and its Maestro report; for the next OPEN scope, take FP-02 API24/API25/API35 and artifact acceptance, with API25 transport failure as its first unresolved criterion.


## 2027-01-01 — FP-01 documentation checkpoint correction

- The latest live ref before this correction was `c2b52354f25a6aff6bc3e4820c63e7b261432280`; `compare_commits(main, integration)` returned 538 ahead / 0 behind, merge base `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. This corrects the earlier interim checkpoint value recorded before the two follow-up doc writes.
- Exact source/test run `53006703169` remains IN_PROGRESS on `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`. API24 SUCCESS; API25 FAILURE before JUnit execution due emulator console / ADB remote-shell failure and UTP split-APK install failure; primary Android/API35 instrumentation and Maestro still IN_PROGRESS. API25 report artifact `18347478346` exists but contains no valid connected-test XML according to Gradle's log.
- Unit/Robolectric, lint, debug APK assembly, POSIX install guard, signing fail-closed, Firestore emulator, Gitleaks, SAST, dependency lock validation and OSV steps in the primary workflow have completed SUCCESS. Full workflow is not green because API25 failed and API35/Maestro are incomplete.
- Compare from tested source/test SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2` to the pre-correction integration ref confirms only the two documentation paths `WORKLOG.md` and `docs/audits/LEDGER.md` changed; source, tests, workflow and dependency files remain unchanged after the CI SHA.
- The previous worklog checkpoint `64ccc213...` is historical; use the live ref query rather than treating any SHA embedded in a prior log entry as the current branch ref.

## 2027-01-01 — FP-03 Maestro verified; FP-02 API25 retry in progress

- Exact-source workflow run 53006703169 on 1e44b60016b58ed18bf22bbf5241fca8de7b44c2 completed its original attempt with overall FAILURE solely because API25 failed before test execution. API35 Android, Firestore, security and dependency jobs completed successfully.
- FP-03 is now DONE-VERIFIED. Maestro artifact 18346754410: maestro.xml has 5 testcases, 0 failures, 0 errors. Codex Sandboxed JS Debugger passed. Its log confirms fixture source window.__forgeSourceExecuted = true;, expression window.__forgeSourceExecuted ? 40 + 2 : 0, and exact [eval] 42 assertion completed. Screenshot 02-codex-js-sandbox-output.png is present.
- Exact Maestro validation command: maestro test --format junit --output app/build/reports/maestro/maestro.xml --test-output-dir app/build/reports/maestro/output .maestro/ — PASS.
- FP-02 moved OPEN → IN-PROGRESS. Job 164134307497 verified: ./gradlew --no-daemon :app:testDebugUnitTest PASS (26 suites / 165 tests, 0 failures/errors/skips); ./gradlew --no-daemon :app:lintDebug PASS; ./gradlew --no-daemon :app:assembleDebug PASS; ./gradlew --no-daemon :app:connectedDebugAndroidTest PASS on API35 (10 tests); Maestro PASS (5/5). API24 report: 10 tests, 0 failures/errors/skips. Firestore emulator, full-history Gitleaks, Kotlin/XML SAST, lock validation and OSV all SUCCESS.
- Debug APK artifact 18347775972: 33,430,592 bytes, SHA-256 4ef9a98ad83b02bef1a91062de198588cf0f6d8189afbe6c6a7832278068cfc7. Consolidated QA artifact 18348406003 contains 125 evidence files, 5 screenshots and 1 APK; report/manifest.json binds it to run 53006703169 and source SHA 1e44b60016b58ed18bf22bbf5241fca8de7b44c2.
- API25 initial attempt 164126081197 failed before JUnit because emulator/ADB could not install the test APK. Targeted retry requested using rerun_workflow_job(job_id=164126081197); new attempt job 164134222391 is IN_PROGRESS. No source/workflow change was made to hide or bypass this failure. FP-02 remains IN-PROGRESS until API25 emits valid test XML and retry concludes successfully.
- Residual: physical itel A70, live Firebase and externally signed release acceptance remain outside hosted CI evidence. Broader offline/process-death journey remains FP-13 scope.
- Next: monitor job 164134222391; if it passes, inspect its JUnit artifact and overall run conclusion, then reconcile FP-02/FP-01 and Issue #1. If it fails again, inspect the new failure and fix only the proven defect.


## 2027-01-01 — FP-02 API25 retry passed; exact-source Android CI closed

- API25 retry job `164134222391` completed SUCCESS in Android workflow run `53006703169`, attempt 2, source/test SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`. The run's latest-attempt jobs all completed SUCCESS: Android build/unit/API35/Maestro, API24, API25, Firestore, Gitleaks, Kotlin/XML SAST, dependency-lock validation/OSV, and consolidated QA evidence.
- Downloaded and inspected API25 artifact `18348306374` (44,027 bytes). JUnit XML `outputs/androidTest-results/connected/debug/TEST-emulator-5554 - 7.1.1-_app-.xml` records 10 tests, 0 failures, 0 errors, 0 skipped across ExampleInstrumentedTest (6) and SecureKeyStoreInstrumentedTest (4). This supersedes the first API25 job's pre-test emulator/ADB split-APK install failure; no assertion was skipped or relaxed.
- Android evidence: unit/Robolectric 26 suites / 165 tests, 0 failures/errors/skips; lint PASS; debug APK assembly PASS; release signing fail-closed PASS; API24 10/10; API25 10/10; API35 10/10; Maestro 5/5. Firestore, full-history Gitleaks, Kotlin/XML SAST, lock reproducibility and OSV all SUCCESS.
- Debug APK artifact `18347775972`: 33,430,592 bytes, SHA-256 `4ef9a98ad83b02bef1a91062de198588cf0f6d8189afbe6c6a7832278068cfc7`. Consolidated QA artifact `18348406003`: 125 evidence files, 5 screenshots and 1 APK; API25 report artifact `18348306374`.
- Current live refs: integration `ac2e247516a1cca11bf8acd9891db394f7092e92`; main `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; compare 542 ahead / 0 behind. Comparing tested source SHA to that integration HEAD shows only `WORKLOG.md` and `docs/audits/LEDGER.md` changed after the tested source (10 commits ahead, 0 behind); no application, test, workflow or dependency file changed.
- FP-02 is DONE-VERIFIED. FP-03 remains DONE-VERIFIED. FP-01 remains IN-PROGRESS for repository-wide acceptance. FP-04 is synchronized in this documentation batch. Issue #1 remains OPEN; no PR or merge to main. Physical itel A70 telemetry, live non-production Firebase and production signing/governance remain external gates FP-18/19/20.


## 2027-01-01 — FP-06 current-tree Markdown link recheck

- Enumerated the current recursive Git tree at `2c332c2c585416a03ef0b39889d5a5a6cbf57f4e`: 24 tracked Markdown files (the earlier audit snapshot had 21).
- Fetched and scanned all 24 files for Markdown link destinations: 200 link occurrences, 40 repository-relative and 160 HTTP(S). All 40 relative destinations resolve to tracked paths; 0 missing relative targets.
- Updated `docs/audits/FP-06-DOCUMENTATION-LINK-AUDIT.md` and the canonical ledger. FP-06 remains IN-PROGRESS because external URL reachability/redirect validation and the non-Markdown source/config terminology/reference audit are not complete. No source files or links were modified in this scan.
- Current integration HEAD before this follow-up: `2c332c2c585416a03ef0b39889d5a5a6cbf57f4e`; main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; live compare at checkpoint was 546 ahead / 0 behind. No merge or promotion.


## 2027-01-01 — FP-01 live-ref correction after documentation batch

- Rechecked the live integration ref after the FP-06 audit update: `f19b09089ba79b29b418ae79c7442ff08704691c`; main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; compare 549 ahead / 0 behind, merge base main.
- Compared tested source/test SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2` to current integration HEAD: 17 commits ahead / 0 behind. Changed paths are documentation only: README.md, WORKLOG.md, FP-06 link audit, canonical LEDGER and Stage 3 audit. No application, test, workflow or dependency path changed after the green exact-source run.
- Open pull requests: 0. Issue #1 remains OPEN. No main merge or branch deletion.


## 2027-01-01 — FP-09 fuzzy package license evidence

- Re-fetched the ForPrompt npm lock and upstream `mattyork/fuzzy` README. The lock entry for `fuzzy@0.1.3` pins the official npm tarball and SHA-512 integrity but omits a structured license field.
- Upstream README at commit `d3b7887ebe0be837afe92fa050f5748f3a30d6c5` explicitly declares MIT. This resolves the package's declared license evidence; it does not alter the lockfile and is not legal advice. The npm package page also displays no structured license metadata, so the discrepancy is retained.
- Updated `docs/audits/FP-09-DEPENDENCY-LICENSE-PROVENANCE.md` and the canonical ledger. FP-09 remains OPEN because the 547 Gradle coordinates still lack a complete authoritative POM/module license/source inventory and compatibility review.


## 2027-01-01 — FP-07 duplicate basename and exact-blob inventory

- Recursive tree at source SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`: 167 tracked files, 78 Kotlin, 15 XML. Seven duplicate-basename groups were inventoried. Root/app Gradle files, debug/main manifests, backup resources and mipmap density variants have distinct roles and/or blob identities; no deletion is justified.
- Two Visual Lexicon Markdown assets share exact blob SHA `f93b841bb0251d8f5567c6bb23439e492a2a081e` and size 25,098 bytes, confirming identical content. Exact-path GitHub code search returned `incomplete_results=true`; this is not accepted as a complete no-reference proof. Both paths are retained pending complete source/config/dynamic-loader/history reference analysis.
- Added `docs/audits/FP-07-DEAD-CODE-DUPLICATE-INVENTORY.md` and updated the canonical ledger. No file was deleted, renamed or merged. FP-07 remains IN-PROGRESS.


## 2027-01-01 — FP-12 DNS rebinding and IPv4-mapped IPv6 regression tests

- Added two tests to `RemoteEndpointPolicyTest.kt` only: a deterministic DNS provider returns a public address on first lookup and a private address on the second, and a constructed IPv4-mapped IPv6 loopback address is rejected by guarded DNS. Production `RemoteEndpointPolicy.kt` was not changed.
- Test commit: `077f81a86b9586279da403e17d8696c2908dadce`. Exact-source Android CI run `53011767388` started on this commit; at this checkpoint API24/API25, main Android unit/lint/build/API35/Maestro, Firestore and dependency/SAST jobs are in progress; full-history Gitleaks completed SUCCESS.
- FP-12 is IN-PROGRESS. The new tests are not verified until the exact-head JUnit report and full CI conclusion are inspected. No merge or main promotion.


## 2027-01-01 — FP-12 unit JUnit verified; platform CI pending

- Exact test SHA `077f81a86b9586279da403e17d8696c2908dadce`, Android CI run `53011767388`, unit report artifact `18347944839` downloaded and parsed.
- Aggregate JUnit: 26 suites, 167 tests, 0 failures/errors/skips. Both new DNS-rebinding and IPv4-mapped IPv6 loopback tests are present and PASS.
- Firestore emulator, full-history Gitleaks, Kotlin/XML SAST, dependency-lock reproducibility and OSV have completed SUCCESS. API24/API25 instrumentation and the main Android job's lint/build/API35/Maestro sequence remain in progress. FP-12 stays IN-PROGRESS pending full exact-head CI and remaining NAT64/redirect-chain coverage.


## 2027-01-01 — FP-01/FP-04 checkpoint after FP-12 documentation sync

- Latest integration HEAD: `4e19f0f2aa1f4798c659a708d2741a6fa63c9809`; main: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; live compare: 566 ahead / 0 behind, merge base main.
- Exact FP-12 test SHA `077f81a86b9586279da403e17d8696c2908dadce` is 8 commits behind current integration HEAD; changed paths after the test SHA are documentation only: WORKLOG, FP-12 coverage report, canonical LEDGER, README and Stage 3 audit. No app/test/workflow/dependency changes after test SHA.
- Android run `53011767388` remains IN-PROGRESS. Unit JUnit is 167/167 with both new FP-12 tests passing; lint, Firestore, Gitleaks, Kotlin/XML SAST, lock validation and OSV succeeded. API24/API25 and main Android job remain in progress.
- README and Stage 3 now contain the superseding FP-12 validation checkpoint. Issue #1 remains OPEN; no open PRs or main promotion.


## 2027-01-01 — exact-source FP-12 validation and API24 emulator retry

- Repository reconciliation: live compare main...integration/forprompt-comprehensive-audit reports **568 ahead / 0 behind**; merge base is main at `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Only main and the integration branch are present. No open PRs; Issue #1 remains the sole open issue. No main promotion, force-push, history rewrite, branch deletion or source deletion.
- Test/source commit: `077f81a86b9586279da403e17d8696c2908dadce`. Exact-source Android CI run [53011767388](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53011767388) remains in progress only because API24 is being retried after an emulator installation failure.
- **Verified PASS:** unit/Robolectric 167/167 (26 suites, 0 failures/errors/skips; artifact `18347944839`); Android lint and debug APK build; release signing fail-closed guard; API35 instrumented tests; Maestro 5/5 flows (artifact `18350500214`); API25 instrumented job; Firestore emulator; full-history Gitleaks; dependency lock reproducibility; Kotlin/XML SAST; OSV scan. Debug APK artifact `18348089814`, 32,195,898 bytes.
- **API24 initial attempt:** failed before test execution at split-APK install (`InstallException: Failed to install-write all apks`) after ADB daemon/emulator console errors and `ShellCommandUnresponsiveException`. This is a runner/emulator installation failure, not a failing application assertion. The failed job was re-run without changing source; retry job `164187888326` is currently IN-PROGRESS. Do not mark API24 PASS until its retry completes and its report is inspected.
- FP-12's two new regressions are verified by JUnit: DNS rebinding (public first lookup/private second lookup) and IPv4-mapped IPv6 loopback rejection. Production endpoint policy was unchanged. Remaining FP-12 gaps: explicit NAT64/translation-range coverage and a redirect-chain integration test proving every hop is revalidated.
- Full standalone Security workflow run `53011767191` was cancelled by workflow concurrency; do not count it as a separate pass. The security jobs embedded in Android run `53011767388` completed successfully.
- No local Android SDK/device is attached to this execution workspace. Physical itel A70 telemetry, live non-production Firebase, release identity/signing/governance, backup-policy owner decision, archive/vault failure matrices, complete Gradle license provenance and final dead-code/reference audit remain open or externally blocked.
- Next action: inspect API24 retry and artifact; update the acceptance ledger only with the final result. Keep Issue #1 OPEN and do not promote to main.


## 2027-01-01 — FP-23 bounded prompt-relevant Brain retrieval implementation

- Selected FP-23 as the highest-priority code-workable open item from the canonical ledger. No DONE-VERIFIED FP-D01..FP-D10 or FP-02/03 work was reimplemented.
- Implemented deterministic lexical ranking in `BrainContextBuilder`: bounded query (2,000 chars / 48 terms), bounded scan of 256 eligible distinct enabled entries, weighted title/tags/category/content overlap (4/3/2/1), stable original-order ties, and original-order fallback for queries without usable terms.
- Preserved 12-entry / 4,800-character context budgets, JSON escaping, normalization, disabled/blank filtering and untrusted-data framing. No dependency, provider request or extra model call.
- Passed the active query from ForgeViewModel into Brain context assembly for unified forge, chat, web/game, storyboard, Codex generation/refactor and skill-pipeline paths.
- Added three regression tests: relevant-entry ranking, deterministic equal-score ordering, and no-token fallback ordering. Corrected JSON title assertions to match the serialized JSON string.
- Source commits: `a8167e2a343fffdf406b3840fb7b5529df2667b3`, `bdef41809798647dcdb0e37943650c39f5d38ad8`, `b2dc77a0a5c616e5e96cb7f68d0fb1dce3255bac`, `eb6a8ebc40f2ce3894b40c30117f6ae279996d02`; test commits `e55f37c40c0c5a8a57b9b18b245769999f2cd5fa`, `d05e7302120e7674997cacb25e72a126eeddf9e0`.
- Exact-head Android CI run `53035654075` and Security run `53035654120` are in progress; no source acceptance claim until all jobs and reports pass. FP-23 status: COMMITTED_PENDING_CI.
- Additional completed verification: API24 retry from run `53011767388` succeeded; job `164187888326` ran 10 tests. Downloaded artifact `18355121257` and inspected JUnit XML: 10 tests, 0 failures, 0 errors, 0 skipped. Overall run `53011767388` completed SUCCESS. This supersedes the earlier API24-in-progress checkpoint in prior log entries; those historical snapshots are retained as history.
- FP-12's two DNS regression tests remain verified on SHA `077f81a86b9586279da403e17d8696c2908dadce` (unit report `18347944839`, 167/167), and exact-source CI run `53011767388` is SUCCESS. NAT64/translation-range and redirect-chain integration coverage remain open.
- No main promotion, merge, force-push, history rewrite, branch deletion, source deletion, GitHub settings change or release. Issue #1 remains OPEN. Physical itel A70, live non-production Firebase, owner backup-policy decision and production signing/governance remain external gates.


## 2027-01-01 — live repository reconciliation during FP-23 CI

- Live compare: `integration/forprompt-comprehensive-audit` is **584 ahead / 0 behind** `main`; merge base `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Branch inventory remains `main` + integration only. Open PRs: 0. Issue #1 remains OPEN.
- FP-23 exact test/source SHA: `d05e7302120e7674997cacb25e72a126eeddf9e0`. Android run `53035654075` remains IN-PROGRESS. Latest job snapshot: Firestore emulator PASS; full-history Gitleaks PASS; Kotlin/XML SAST PASS; Android build/unit, API24, API25 and dependency lock/OSV jobs remain IN-PROGRESS. Standalone Security run `53035654120` was cancelled by concurrency and is not counted; embedded security jobs in Android run are the acceptance source.
- Current integration HEAD is six documentation-only commits after the tested FP-23 source SHA (`README.md`, `WORKLOG.md`, `docs/audits/LEDGER.md`, `docs/audits/ONLINE_OFFLINE_PROVIDER_MEMORY_CONNECTOR_AUDIT.md`, `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md`, `docs/audits/FP-12-DNS-SSRF-COVERAGE.md`); compare shows no application, test, workflow or dependency file changed after `d05e730`.
- No main mutation, merge, force-push, history rewrite, branch/file deletion, settings change or release. Keep Issue #1 OPEN and FP-23 IN-PROGRESS until exact-head CI evidence is inspected.


## 2027-01-01 — FP-24 selective reconciliation and UI regression batch

- Reverified live main and integration refs before writing. Integration work remains confined to `integration/forprompt-comprehensive-audit`; main was not changed.
- Main's unique commit changes 36 paths. Relative to merge base, integration has 128 changed paths: 30 overlap, 6 main-only, 98 integration-only. This is a selective reconciliation, not a wholesale merge.
- Implemented and committed at `1e614ef506c2fc731a3b00513d47f716391b844d`: Brain screen sorting (Recent/A–Z/Active First), clear search, expand/collapse long entries, copy active context and snippets, and per-entry token estimate; shared clipboard helper with API 33+ sensitive marking; two Robolectric regression tests; monochrome adaptive launcher icons; ignore rules for local env and key-store file extensions.
- Deliberately did not copy six main-only files: 22-check diagnostic engine, API key/vault component, full diagnostics card, its Robolectric test, empty colors resource file and duplicate reconciliation ledger. The diagnostic engine binds to older endpoint, Room tombstone and snapshot-reconciliation APIs. Existing branch diagnostics and provider UI have different contracts and must be adapted rather than overwritten.
- Kept integration's security and sync implementations for the overlapping files. Main's Room/repository contract is not interchangeable with integration's `markSyncedIfUnchanged` and `pending_deletions`; AuthManager's missing resource caused main CI failure; main Firestore diagnostic logs include metadata that integration redacts.
- Exact-head Android CI run `53074589118` on source SHA `1e614ef506c2fc731a3b00513d47f716391b844d`: Firestore emulator, full-history Gitleaks and Kotlin/XML SAST PASS; unit/Robolectric, API24/API25 and lock/OSV checks still running at this checkpoint. Do not accept the batch until exact-head results and test reports are inspected.
- No dependencies added, no source/data deletion, no main promotion, no branch/history rewrite, no release. Issue #1 remains OPEN.


## 2027-01-01 — FP-24 sensitive clipboard hardening

- Reviewed the two new Brain copy call sites and identified that private user context/snippets should use the sensitive clipboard marker.
- Updated both call sites to pass `sensitive = true`; the helper sets Android 13+ `ClipDescription.EXTRA_IS_SENSITIVE`. No clipboard content or copy behavior was removed.
- Source commit `26d6260ace21cbe13de30c5760b080ec39e0fdfe`; exact-source Android CI `53075005778` and Security `53075005749` are queued/in progress. Earlier run `53074589118` validates parent source SHA only and is not accepted as final proof for this follow-up.


## 2027-01-01 — FP-24 API25 UI assertion fix

- Inspected failed API25 JUnit artifact 18376270838 and workflow job log for Android CI 53075005778. Exactly one of 10 instrumented tests failed: ExampleInstrumentedTest.hubManagerDestinationsOpenAndReturnWithoutFirebaseConfiguration, line 91, because the expected screen title remained "Knowledge & Memory" while BrainScreen now correctly displays "Knowledge Base & Memory".
- Updated only the test's expected title; no assertion was removed or bypassed. Commit 556e9fd857f77f932718270487619a0cea4e3929.
- The parent source SHA 26d6260ace21cbe13de30c5760b080ec39e0fdfe has 172/172 unit/Robolectric PASS, lint PASS, debug APK artifact 18375199662 (32,208,809 bytes), signing fail-closed PASS, Firestore/Gitleaks/SAST/locks/OSV PASS. API25 failed as documented; API24 and API35/Maestro were not accepted from this parent run.
- New exact-source Android CI 53075782061 and Security 53075782057 were created for 556e9fd857f77f932718270487619a0cea4e3929. They are pending/in progress. Do not mark FP-24 accepted until the corrected source completes all required jobs and reports.


## 2027-01-01 — FP-21..FP-24 exact-source CI acceptance

- Re-fetched live branch refs: main `3ed01d844315117d5fc4e6a235235f9c00b4d14d`; integration documentation HEAD `dba338465427fe606b797e2b840aa2faef8f57e5`; source/test SHA `556e9fd857f77f932718270487619a0cea4e3929`. Compare from main: 593 ahead / 1 behind, merge base `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Compare source/test SHA to current integration: one commit ahead, four docs-only files changed. No app/test/workflow/dependency changes after the validated source SHA.
- Android CI [53075782061](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53075782061) completed SUCCESS. Jobs: Android build/lint/unit; API24; API25; Firestore emulator; full-history Gitleaks; Kotlin/XML SAST; npm/Gradle lock validation; OSV; consolidated QA evidence — all SUCCESS.
- Unit/Robolectric JUnit: 27 suites, 172 tests, 0 failures/errors/skips. API24: 10/10; API25: 10/10; API35: 10/10; Maestro: 5/5. Build, lint and debug APK assembly passed. FP-21 archive/manifest test passed; FP-22 Hub destination instrumentation passed; FP-23 all nine Brain prompt safety/relevance tests passed. FP-24 clipboard tests 2/2 passed.
- QA evidence artifact `18377235035` includes 148 files, five screenshots and a manifest with per-file SHA-256. Debug APK artifact `18376008861` / bundle copy size 33,430,632 bytes; SHA-256 `affae03c253a28ef205decd3d0791fb8d26a0afc2888c5153f0dbc83c2cfb0ef`. This is a debug APK, not production signed.
- Standalone Security run `53075782057` was cancelled by concurrency; security PASS claims above refer only to successful embedded security jobs inside Android run `53075782061`.
- FP-21, FP-22, FP-23 and safe selective FP-24 batch are DONE-VERIFIED. Six main-only paths remain deliberately unported: diagnostics engine, API-key/vault-health component, diagnostics card, related Robolectric test, colors resource and duplicate reconciliation ledger. Existing integration diagnostics/provider implementations have different APIs. Do not copy legacy sync/security/data-model contracts. Owner approval is required before adapting the diagnostic engine/vault health because that work touches Room/sync/security boundaries.
- No main merge, promotion, force-push, history rewrite, branch/file deletion, settings change or release. Issue #1 remains OPEN. FP-18 physical itel A70 telemetry, FP-19 live Firebase/Auth/App Check, FP-20 production signing/governance, FP-08 backup policy, and remaining audit coverage remain open/external.

## Firebase configuration reconciliation — 2027-01-01

- Compared the Android identity and Firebase/Gradle settings on `main` with `integration/forprompt-comprehensive-audit`. Both retain application ID `com.aistudio.forgestudio.kvrpzx`, namespace `com.example`, minSdk 24, targetSdk 37, Firebase BoM 35.1.0 and Google Services plugin 4.5.0. No application-ID migration is required or authorized.
- Integration's `MainActivity` safely handles the absence of a default Firebase app; this prevents a local-only startup crash but does not initialize a missing Firebase project.
- Added Gradle configuration validation in `app/build.gradle.kts`: debug/local builds may omit Firebase config, but any present file must have a project ID and an Android client whose package exactly matches the app. Release pre-build now requires a matching `app/google-services.json` and fails with an actionable message otherwise.
- Added `:app:verifyFirebaseAndroidConfiguration` to Android CI. Updated FP-19 runbook with approved-project, identity, secret-handling and live-acceptance requirements.
- Operator-supplied Firebase JSON was not copied into the repository: its Android clients are `com.aistudio.apkbuilder.xkvmpt` and `com.aistudio.mungilengine.kxqmzv`, neither matching Forge Studio. The project ID in that file still requires owner approval.
- Commits: Gradle gate `6504aa2eaa4871fe60ebe5e3ebacaa9027a6baa7`; runbook `ae1c7e40a379b3196aa02d72bbbcb3ca63de4157`; CI validation `c9b66580ad8facda88b00faca034d48240524a2c`.
- Validation status: GitHub source writes succeeded. Hosted Gradle/Android CI has not yet completed for the new exact HEAD; no build/test pass is claimed. Live Firebase Auth/App Check/AI Logic/Firestore and physical itel A70 acceptance remain BLOCKED_EXTERNAL pending an approved matching Firebase app configuration.
- No changes to `main`; no merge, force-push, history rewrite or file deletion.

## Matching Firebase config supplied; secure CI handoff — 2027-01-01

- Inspected the newly supplied file outside the repository. SHA-256: `2b9ad041787754725c4761961eb41fe02aaadcf9e70d3234ec12d5d2c1ae0dc7`.
- Confirmed project `gen-lang-client-0656506304` / project number `137942416157` contains an Android client for `com.aistudio.forgestudio.kvrpzx`; the prior mismatched candidate is superseded.
- Updated Android CI to optionally materialize the unmodified file from Actions secret `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` on the ephemeral runner, mode 0600, before running the Gradle exact-package validator. No config content or API key was committed.
- Updated FP-19 runbook with the new project identity, safe delivery instructions, and remaining live acceptance gates.
- Workflow commit: `4e9b4f7fb429cc7946a009f78f298ea74d8229d5`; runbook commit: `707012634e790e31e0e547d6ee4804934bfbc4a8`.
- External blocker: GitHub connector has no repository-secret write capability. An authorized repository administrator must create Actions secret `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` using base64 of the unmodified JSON. Until then CI remains local/offline-compatible and does not test Firebase-enabled runtime.
- Exact installed APK signing certificate fingerprint has not been verified. Current CI creates an ephemeral debug keystore; register the exact installed APK SHA-1/SHA-256 before accepting Google Sign-In.
- No claim of live Firebase success, no APK installed on the user's device from this turn, no merge to main, no history rewrite or deletion.

- CI follow-up: GitHub rejected the first workflow revision before creating jobs because the step-level `if` referenced the `secrets` context. Corrected the step to pass the secret through `env` and test its presence in the shell, without exposing its value. Fix commit: `1c6a242d13140f0441d2b33b081891dee111e93e`. New exact-head workflow run must be checked before claiming CI success.


## 2027-01-01 — Firebase CI validator configuration-cache correction

- Inspected Android CI run `53140961176` / job `164558438116`. The Firebase materialization step completed, but its environment value was empty; the runner explicitly logged that no Actions secret was supplied and continued offline. This is evidence for that run only, not proof of the secret's current state after the operator's later update.
- The optional Firebase Gradle validator executed but the job failed because its `doLast` action captured Gradle script references and was incompatible with Configuration Cache. Marked both local/release Firebase validation tasks explicitly incompatible with Configuration Cache; no application runtime or Firebase SDK behavior changed.
- Fix commit: `cd9e74c607597d53f23e68f1803deede23dcea22` on `integration/forprompt-comprehensive-audit`.
- The new exact-head Android CI run must verify secret presence (without printing its value), JSON decode, exact application package/project identity, and the Gradle validator. No Firebase runtime acceptance, Google Sign-In, release signing or physical itel A70 acceptance is claimed until their separate evidence exists.
- No main promotion, merge, force-push, history rewrite or file deletion.


## Android CI configuration-cache remediation — 2027-01-02

- Audited the active integration workflow `.github/workflows/android-ci.yml`; the user-linked `.github/workflows/android.yml` is a legacy workflow on `main` and is not the comprehensive integration pipeline.
- Failure evidence: Android run `53140961176`, source SHA `1c6a242d13140f0441d2b33b081891dee111e93e`. `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` was empty, so the build correctly entered offline mode; the actual task failure was Gradle Configuration Cache rejecting script-object references captured by `:app:verifyFirebaseAndroidConfiguration`. The same build script explicitly marks the Firebase validation/release guard tasks as not configuration-cache compatible.
- Minimal workflow correction committed as `6ad29b12ba66f12412c389edb5674eb5797d46e6`: run the optional Firebase validator and release-signing fail-closed probes with `--no-configuration-cache`; normal unit, lint, APK and emulator tasks retain the configured cache.
- Exact-source validation: Android CI run `53182620953` on `6ad29b12ba66f12412c389edb5674eb5797d46e6` is IN PROGRESS. Gitleaks, Android Kotlin/XML SAST and Firestore emulator jobs have completed SUCCESS at this checkpoint. Firebase validation, unit/Robolectric, lint, APK, signing guard, API24/API25, API35/Maestro and dependency-lock/OSV jobs are not yet accepted until the run completes.
- Firebase secret is an owner-managed GitHub Actions setting; this workflow change does not create, reveal, or alter repository secrets. Offline-mode CI can pass without it, but live Firebase acceptance remains blocked until the correct approved Android config is supplied securely.
- No change to `main`, no merge, no force-push, no history rewrite, and no file/branch deletion.
