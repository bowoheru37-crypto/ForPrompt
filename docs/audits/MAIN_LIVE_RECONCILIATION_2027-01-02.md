# Live main reconciliation and Phase 0 evidence — 2027-01-02

> Scope: read-only verification of live `main` before any implementation change. This report is scoped to the repository tree at `27422ca4bac6528da21b11aa51f22b9a6248fb22`. Status vocabulary in the new cross-branch tables follows the requested set: `DONE_VERIFIED`, `IN_PROGRESS`, `OPEN`, `BLOCKED_EXTERNAL`, `STALE_SUPERSEDED`, `NOT_APPLICABLE_WITH_PROOF`.

## 1. Live references and graph

- Repository: https://github.com/bowoheru37-crypto/ForPrompt
- Default branch: `main`; exact HEAD: `27422ca4bac6528da21b11aa51f22b9a6248fb22`.
- Work branch created from this exact SHA: `audit/main-polish-20270102`.
- Integration HEAD: `0611aa95d9d160f2eb3ec2bcbd8c50ed633d63db`.
- Common merge base: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- Compare `main...`integration: integration is 608 commits ahead; main has 39 commits not in integration. They are divergent; this is not a squash/cherry-pick promotion.
- Checkpoint `b6618842348851daf26f5963798662884e7d1be7` is an ancestor of integration; integration is 47 commits beyond it. It is not an ancestor of current main.
- Open PR #4 is Draft, targets integration, head main, marked dirty/not mergeable. It is a main-to-integration sync, not a promotion PR. No open PR to main was present at inspection.
- Issue #1 is public, open, has 146 comments, and was updated 2027-01-01T12:50:42Z. It remains the canonical audit issue.
- Main branch protection read reported unprotected/no required status contexts. No settings were changed.

## 2. Git tree comparison

Recursive main tree SHA: `00e23a6c97288693c632834ac80ea9e07dffded4`; 171 tracked files, tree result not truncated. Integration tree: 169 files.

| Tree relation | Count |
|---|---:|
| Main tracked files | 171 |
| Integration tracked files | 169 |
| Integration-only paths | 25 |
| Main-only paths | 27 |
| Shared paths with different blob content | 46 |

The critical implementation differences include Room/Repository/ViewModel, Models, endpoint policy (`EndpointPolicy` on main vs `RemoteEndpointPolicy` on integration), GitHubRepoCloner, JS/WASM runtime, App Check, Gemini, IntegrationsClient, dependencies and CI workflows. Main uses `.github/workflows/android.yml`; integration's comprehensive `android-ci.yml`, `security-scans.yml`, npm lockfiles and Gradle lockfile are not in main. The two branches therefore cannot share verification status without source-level equivalence proof.

### Main file inventory

| File group | Count |
|---|---:|
| Kotlin source/test files | 75 |
| XML | 15 |
| Markdown | 34 |
| Gradle Kotlin DSL | 3 |
| YAML/YML | 6 |
| Shell scripts | 4 |
| JSON | 4 |
| JavaScript | 1 |
| Firestore rules | 1 |
| PNG/JPG visual resources | 13 |
| TTF fonts | 3 |
| Gradle wrapper JAR | 1 |
| TOML | 2 |
| Properties | 3 |
| ProGuard rules | 1 |
| Other formats (txt/example/no extension/gitignore) | 5 |
| **Total** | **171** |

Per-path inventory: [MAIN_COVERAGE_MATRIX_2027-01-02.csv](./MAIN_COVERAGE_MATRIX_2027-01-02.csv). The matrix includes every tracked file and the initial responsibility/input/output/resource/test/risk/review/action fields. A path inventory is not a claim that every symbol or runtime path has already passed line-by-line audit; unfinished rows remain `IN_PROGRESS`.

## 3. Baseline evidence

Latest relevant Android workflow run: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53208285801

| Gate | Evidence |
|---|---|
| Run source SHA | `20d392cf0508b4e6231c53dfa45549455778ce85` |
| Commit relation | 14 commits behind main HEAD; compare shows documentation-only paths, no code/test/workflow/dependency changes |
| Gradle command | `./gradlew --no-daemon --stacktrace --continue :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` |
| Unit/Robolectric | 19 suites, 127 tests, 0 failures, 0 errors, 0 skipped |
| Lint | 0 errors, 44 warnings |
| Debug build | successful |
| API 24 / 25 / 35 | 1 instrumented test per API; 0 failures/errors/skips each |
| Maestro | 5 journeys, 5 successful, 0 failures; total 363.197 seconds |
| Release-signing guard | passed expected fail-closed check without release credentials; no signed release produced |
| Firestore | emulator/install step skipped; only `node --check firestore.test.js` ran |
| Security workflow | no dedicated Gitleaks/SAST/OSV workflow on main |

Artifacts from run 53208285801:
- Debug APK: 32,433,323 bytes; SHA-256 `26232959500404f658d38234d46bf693023c516ebc23766ca38326959ef855c4`.
- Unit report archive: 50,188 bytes.
- Lint report archive: 34,706 bytes; report summary 0 errors / 44 warnings.
- API24 report archive: 13,646 bytes; XML 1/1.
- API25 report archive: 13,720 bytes; XML 1/1.
- API35 report archive: 13,749 bytes; XML 1/1.
- Maestro archive: 1,411,760 bytes; five successful journey results.

Firestore qualification: main has `firestore.rules` and a 453-line `firestore.test.js`, but no `package.json`/`package-lock.json`. CI only syntax-checks the test file and skips dependency install/emulator. It is not a rules-runtime pass.

The workflow excludes Markdown-only pushes. No run exists for exact docs HEAD `27422ca4...`; code/test source is unchanged from the tested SHA `20d392cf...`. Keep these SHAs distinct in future evidence. Local Gradle execution was not possible in this workspace because a GitHub clone could not resolve DNS and no checked-out wrapper/Android SDK was available. No local test result is claimed.

## 4. Source/configuration facts inspected

- App identity: `com.aistudio.forgestudio.kvrpzx`; minSdk 24; compile/target SDK 37; versionName 1.0; versionCode 1.
- Room schema version 3 with migrations 1→2 and 2→3; owner-composite keys and pending-delete records are present.
- Release signing guard requires a keystore and passwords; release minification is disabled and resource shrinking is not enabled.
- Manifest `allowBackup=true`; backup and data-extraction rules exclude the vault preferences, cloned repositories and Room database/sidecars for cloud backup and device transfer. The allowBackup policy remains an owner decision.
- Network security config denies cleartext by default and permits only localhost/127.0.0.1.
- EndpointPolicy main blocks listed private/special IPv4/IPv6 ranges, validates redirects and installs guarded DNS; its DNS rebinding and redirect-chain regression coverage is not yet equivalent to integration.
- `SecureKeyStore` main has an injectable key-provider seam and tests for recovery/rotation/commit failure; key invalidation and deletion failure need additional proof.
- Main's archive tests exercise traversal, null-byte/drive prefix, compression/entry/byte budgets, rollback-preservation and concurrent bundle round-trip; remaining interrupted extraction/rollback failure/concurrency interleavings need separate tests.
- Documentation README/feature/architecture/setup/security/testing/contribution/changelog were checked against current main configuration. They were not rewritten just for cosmetic churn.

## 5. FP-01..FP-20 and FP-D01..FP-D10 cross-branch status

The detailed status table follows. Previous status is from the integration audit ledger. Main status is independently assessed from current main files and baseline evidence.

| ID | Previous integration status | Main live status | Gap / next action |
|---|---|---|---|
| FP-01 | IN_PROGRESS | IN_PROGRESS | Main and integration diverged; refresh refs, issue checkpoint and exact-main CI. |
| FP-02 | DONE_VERIFIED | DONE_VERIFIED | Main source SHA 20d392cf... has 127/127 JUnit, Lint, build and API24/25/35 checks; docs-only descendants are outside the workflow push trigger. |
| FP-03 | DONE_VERIFIED | DONE_VERIFIED | Five Maestro journeys pass on source SHA 20d392cf...; no airplane-mode/process-death journey. |
| FP-04 | DONE_VERIFIED | IN_PROGRESS | Worklog incorrectly states Issue #1 and Actions are private/unindexed; ledger refs are stale. |
| FP-05 | DONE_VERIFIED | DONE_VERIFIED | Issue #1 remains the only canonical audit issue; keep open. |
| FP-06 | IN_PROGRESS | IN_PROGRESS | Re-run path/terminology/external-link checks against all 34 Markdown files on main. |
| FP-07 | IN_PROGRESS | IN_PROGRESS | Complete runtime/resource/reflection/asset-loader reachability and provenance review; no deletion justified. |
| FP-08 | BLOCKED_EXTERNAL | BLOCKED_EXTERNAL | allowBackup=true; owner backup/restore policy and live restore proof required. |
| FP-09 | OPEN | OPEN | Main lacks dependency lock and integrated Gitleaks/SAST/OSV workflow; build full dependency provenance. |
| FP-10 | OPEN | IN_PROGRESS | Main ZIP/rollback tests cover basic adversarial paths; add proof for interruption, rollback failure, bounded concurrency and disk-full. |
| FP-11 | OPEN | IN_PROGRESS | Main vault has injectable key provider and rotation/restore/commit-failure tests; prove key invalidation/deletion failure and restore lifecycle. |
| FP-12 | IN_PROGRESS | IN_PROGRESS | Main EndpointPolicy has address/redirect guards; add DNS rebinding + redirect-chain regression tests and verify every client path. |
| FP-13 | OPEN | IN_PROGRESS | Maestro 5/5; airplane-mode and process-death recovery absent. |
| FP-14 | OPEN | OPEN | No safe behavior-preserving extraction seam demonstrated; defer broad refactor. |
| FP-15 | OPEN | OPEN | No physical low-RAM PSS/GC/jank/frame/battery/thermal metrics. |
| FP-16 | OPEN | OPEN | Release minify/shrink disabled; no signed release artifact or release-size baseline. |
| FP-17 | OPEN | OPEN | Static cleanup exists; complete queue/cache/listener inventory and stress lifecycle test remain missing. |
| FP-18 | BLOCKED_EXTERNAL | BLOCKED_EXTERNAL | Physical itel A70 runbook and telemetry needed. |
| FP-19 | BLOCKED_EXTERNAL | BLOCKED_EXTERNAL | Live Firebase Auth/App Check/Firestore/cross-account/offline replay evidence needed; main emulator skipped. |
| FP-20 | BLOCKED_EXTERNAL | BLOCKED_EXTERNAL | Owner production identity, signing, branch protection and distribution evidence needed. |

| ID | Previous integration status | Main live status | Gap / next action |
|---|---|---|---|
| FP-D01 | DONE_VERIFIED | IN_PROGRESS | Room/repository/ViewModel and tests differ; re-prove main compare-and-mark for all five entity families. |
| FP-D02 | DONE_VERIFIED | IN_PROGRESS | Models and mapping differ; verify Kotlin update allowlists against rules and emulator. |
| FP-D03 | DONE_VERIFIED | IN_PROGRESS | Local tombstones have tests; Firestore replay/emulator is not executed in main baseline. |
| FP-D04 | DONE_VERIFIED | IN_PROGRESS | Main connectivity unit test exists; verify listener/account-switch teardown in current ViewModel. |
| FP-D05 | DONE_VERIFIED | IN_PROGRESS | Integration RemoteEndpointPolicy not on main; main EndpointPolicy must be independently validated. |
| FP-D06 | DONE_VERIFIED | IN_PROGRESS | Main GitHubRepoCloner differs and integration policy test is absent from main. |
| FP-D07 | DONE_VERIFIED | IN_PROGRESS | BoundedInputReader and its test are identical; WASM/runtime implementation differs and integration budget suite is absent. |
| FP-D08 | DONE_VERIFIED | OPEN | Gradle lockfile and security scan workflow are integration-only, not present on main. |
| FP-D09 | DONE_VERIFIED | IN_PROGRESS | AppCheck/Gemini/IntegrationsClient changed across branches; local tests do not prove live services. |
| FP-D10 | DONE_VERIFIED | DONE_VERIFIED | Main Android workflow and POSIX helper have exact-main CI evidence; this scope is not duplicated. |


## 6. Ranked findings to carry into implementation

### P1 — unbounded local query and synchronization windows — OPEN

Evidence:
- `app/src/main/java/com/example/data/local/ForgeDatabase.kt`: multiple `observeAll(uid): Flow<List<...>>`, `getUnsynced(uid): List<...>`, `getSyncedIds(uid): List<String>`, and `PendingDeleteDao.getAllForUser(uid): List<...>` queries do not apply a row/window limit.
- `app/src/main/java/com/example/data/repository/ForgeRepository.kt`: the five family sync call sites materialize full unsynced lists into ID sets; remote collection snapshots are reconciled as full lists.
- This proves unbounded cardinality at these query/materialization points; it does not prove an observed OOM or quantify current user data sizes.

Minimal responsible direction: introduce bounded ordered batches with continuation/cursor state, retain owner filtering and tombstones, and preserve compare-and-mark behavior for edits racing with uploads. Add failure-before/failure-after tests for five entity families, pagination boundaries, duplicate/replay idempotency, cancellation and partial failure. Do not cap by silently dropping old records.

### P1 — Firestore rules test not executed on main — OPEN

Main test source exists, but CI lacks a locked Node test dependency and runs syntax-only validation. Add reproducible emulator tooling only after verifying license, version, installation and runtime cost; then execute all rules tests. Never count the skipped emulator as pass.

### P1/P2 — dependency and supply-chain reproducibility — OPEN

Main has a Gradle version catalog but no checked-in Gradle dependency lock; integration's lockfile/security workflow is not part of main. Generate dependency provenance/licenses from authoritative metadata and add a bounded reproducible lock/SCA route. Do not copy lockfile blindly from integration because Gradle inputs and source files differ.

### P2 — endpoint DNS rebinding / redirect regression coverage — IN_PROGRESS

Main's `EndpointPolicy.guardedDns` rejects empty, mixed or unsafe DNS results and validates redirect hops. Add deterministic tests for rebinding between lookups, address-family edge cases, and every HTTP client path. Reuse main's canonical policy; do not copy integration's different type.

### P2 — archive and vault failure matrices — IN_PROGRESS

Extend main's existing test seams only for uncovered failure modes (interrupted extraction, failed rollback cleanup, disk full, key invalidation/deletion failure and recovery). Do not refactor constructor/API solely to imitate integration tests.

### P2 — release footprint / low-memory performance — OPEN

Release minify/shrink are disabled and no release size baseline exists. Measure release output only with an owner-approved signing plan or a safe unsigned/package analysis path. Physical itel A70 PSS/GC/jank/thermal/battery remains external.

## 7. External gates and owner boundaries

| Gate | Status | Required evidence |
|---|---|---|
| FP-08 backup/restore policy | BLOCKED_EXTERNAL | Owner decision on allowBackup and data restore; no policy changed |
| FP-18 itel A70 | BLOCKED_EXTERNAL | Exact APK/SHA, build fingerprint, RAM, startup, PSS/GC/jank/ANR/OOM, storage, thermal/battery and accessibility results |
| FP-19 Firebase live | BLOCKED_EXTERNAL | Approved non-production project, Google sign-in, App Check, Firestore rules, two-account isolation, offline replay and cross-device restore |
| FP-20 production | BLOCKED_EXTERNAL | Owner production identity, signing certificate/key, distribution, branch protection and required checks |

No secrets, credentials, Firebase private configuration, keystore or personal user data are included. No backup policy, signing, branch protection or production setting was changed.

## 8. Decisions in this Phase 0 batch

- Preserve both branch histories and their distinct ledgers.
- Keep Issue #1 open; add a new checkpoint comment instead of creating another issue.
- Do not change README/CHANGELOG because no inaccurate user-facing feature claim was proven in this review.
- Correct the demonstrably stale Worklog statement about public Issue #1/Actions access.
- Add this live reconciliation and the full tracked-path inventory.
- No source implementation was changed. Source fixes remain pending focused regression tests and exact-PR CI.

## 9. Validation and handoff boundary

This commit is documentation/inventory only. The PR pull_request event should run Android CI at the candidate commit, but its results must be fetched and parsed after creation. The existing main baseline remains attached to source SHA `20d392cf...`. Firestore runtime, security workflow, physical device, live Firebase, production signing/governance and owner backup policy remain unaccepted. Do not merge this PR without explicit owner approval.
