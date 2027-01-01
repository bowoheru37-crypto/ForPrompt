# Stage 3 — Current-State Reconciliation and Open-Source Adoption Plan

- Audit date: 2026-12-30 (superseding status: 17:58 WIB)
- Repository: `bowoheru37-crypto/ForPrompt`
- Working branch: `integration/forprompt-comprehensive-audit` (current HEAD `f8b1e84a6922075a86eb2fa6509594caf4371cff`)
- Latest fully validated implementation baseline: `7d185d7967b5156185c615c784ed7a9f7d5762a1` (Android CI run #56 success). Current unverified storage-hardening head: `aab26857a50478d08002db52b232fe7ef3a8f639`.
- Scope: reconcile the earlier Stage 1–2 static audit against the current branch, record current CI evidence, prioritize remaining system work, and evaluate reusable open-source tooling.
- Status: current-state review updated; reserved local DNS apex hardening, repo-wide tracked-text credential pattern checks and safe Markdown-only push CI optimization committed; current exact-head CI #133 queued; physical-device and live Firebase acceptance remain open.

## 1. Important audit reconciliation

The earlier `STAGE_1_2_REPOSITORY_ARCHITECTURE_AUDIT.md` describes the earlier baseline commit `42ecbfecc7ce57ff82b808a260b20c3b34b42522`. It is historical evidence, not an accurate description of every current implementation. The following findings in that document have since changed and must not be treated as still-open defects:

| Earlier finding | Current source evidence | Current assessment |
|---|---|---|
| Room destructive migration fallback | `ForgeDatabase.kt` is schema v2, registers explicit `MIGRATION_1_2`, and does not call `fallbackToDestructiveMigration()`. | Previous destructive-fallback finding is superseded. Schema export remains disabled and needs a deliberate schema-history improvement. |
| Firestore snapshots only upsert non-empty lists | `ForgeRepository.kt` uses `reconcileCloudSnapshot`, transactionally computes tombstones/cutoffs, and DAO `replaceSynced` clears the synced subset before inserting current rows. | Empty snapshots and cloud removals are now handled in the current implementation path; retain regression coverage for all five entity types and pending local edits. |
| GitHub import deletes the old clone before extraction | `GitHubRepoCloner.kt` extracts to a staging directory, validates limits/paths, then moves the old directory to backup and promotes staging with rollback attempt. | Atomic staging improvement is present. Add tests for failed promotion, cleanup, disk-full, symlink/path edge cases, and concurrent clone/delete. |
| Clone path validation is not rooted | `resolveRepoDir` validates repository IDs and canonical direct-child parent; `listFiles` and `readFileText` validate canonical paths. | Root anchoring is present. Keep traversal and symlink regression tests. |
| Provider/webhook endpoint policy missing | `RemoteEndpointPolicy` restricts HTTPS endpoints, guarded DNS, public IP ranges, and a dedicated localhost Ollama exception; `IntegrationsClient` disables redirects. | Core SSRF mitigations are present. Expand IPv4/IPv6 special-range, DNS, URL parsing, redirect, and timeout tests. |
| Credential backup exclusions absent | Manifest references backup/data extraction XML; both XML files exclude `forge_key_vault.xml` for cloud backup and device transfer. | Vault exclusion is present. Validate actual backup/restore behavior and avoid assuming other user data should be excluded without product policy. |

The historical audit document should remain preserved. Future updates must record new evidence in this current-state document or explicitly supersede a finding with a commit and tests; do not silently rewrite history.

## 2. Current repository shape

The current recursive Git tree contains one Android app module, Kotlin/Compose screens, core identity/security services, Room/Firestore repository, Firebase AI, GitHub import, workspace bundle I/O, endpoint integration client, audio/media helpers, Visual Lexicon assets, Firestore rules, Android unit/Robolectric/instrumented tests, and a dedicated Firestore emulator test suite.

Current build baseline from `gradle/libs.versions.toml` and `app/build.gradle.kts`:
- Android Gradle Plugin 9.1.1; Gradle distribution 9.3.1.
- Kotlin 2.4.21; KSP 2.3.14.
- Compile/target SDK 37; min SDK 24.
- One Gradle module (`:app`).
- Firebase BOM 35.1.0; Room 2.7.0; Coroutines 1.10.2.
- Retrofit 2.12.0, OkHttp 4.10.0, Moshi 1.15.2, Coil 2.7.0.
- JDK 17 in Android CI; Java source/target compatibility 11.
- The Gradle 9.3.1 Wrapper scripts and JAR are tracked; the wrapper JAR and distribution checksum are verified, and CI invokes `./gradlew`.
- `package-lock.json` is committed; Firestore CI installs the exact dependency tree with `npm ci`.
- `app/src/main/AndroidManifest.xml` declares `RECORD_AUDIO`; verify the app has a user-visible, just-in-time permission rationale and only requests microphone access for active audio features.
- `namespace = com.example` and application ID `com.aistudio.forgestudio.kvrpzx` are identity placeholders. Do not change them until the intended production identity and Firebase package registration are confirmed.
- Release signing reads environment variables only and fails closed when secrets or the configured keystore file are absent; CI tests explicit Release and generic build tasks without secrets.
- `MainActivity` intentionally allows local guest mode. Cloud writes are guarded by Firebase UID equality in `ForgeRepository`; test account switch, sign-out, local data isolation, and guest-to-account semantics.

## 3. Current CI evidence

The Android CI workflow has completed multiple successful exact-head runs on the integration branch:

| Run | Tested commit | Result | Evidence |
|---|---|---|---|
| [#36](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52521792412) | `9ad171148814bc11ed16be8e79a3bef8cee541f0` | Success, 10m 6s | Unit/Robolectric, lint, debug APK, Firestore rules, emulator API 35, 2/2 instrumented tests. KVM unavailable; TCG fallback booted in 41.2s. |
| [#50](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52540881083) | `85d59f9a5646ffd105f964ce54b3f0563bc3a2d4` | Success, 10m 57s | Gradle Wrapper, npm lockfile/`npm ci`, release signing guard, Firestore rules, and 2/2 instrumented tests. |
| [#52](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52543737431) | `ea85fd3e2d86375962b80bb501573c5f4437be67` | Success, 8m 27s | Unit/Robolectric, lint, debug APK, release signing guard, Firestore rules, emulator API 35, 2/2 instrumented tests. KVM unavailable; TCG fallback booted in 26.8s. Actions pinned to immutable Node 24-compatible SHAs. |
| [#55](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52547491007) | `c15f61ec10f36a4016bf1808cc29efc7154588c6` | Success, 9m 26s | Unit/Robolectric, lint, debug APK, release signing guard, Firestore rules, emulator API 35, 2/2 instrumented tests. |

The workflow probes KVM access and enables TCG only when KVM is unavailable. Hosted runners tested so far did not expose usable KVM, but emulator boot and instrumentation completed successfully. The latest successful run is evidence for commit `c15f61e` only; every subsequent implementation commit requires a new exact-head run. No merge to `main` has been performed.

## 4. Owner-scoped Room cache identity — implementation pending exact-head validation

- Five cached entities now declare composite identity `(userId, id)`, preventing same-document IDs belonging to different accounts from replacing one another.
- Database schema advances from v2 to v3. `MIGRATION_2_3` recreates each cache table with the composite primary key and copies existing rows; `MIGRATION_1_2` remains in the migration chain.
- All five cache DAOs now use owner-scoped delete signatures and filter remote snapshot inserts to the requested UID.
- Repository project, brain-item, and connector deletes pass the active repository UID to their DAO.
- Regression test `identicalProjectIdsRemainIsolatedAcrossUsers` checks that two users can retain the same document ID and that deleting one user's row leaves the other user's row intact.
- Current implementation commit: `aab26857a50478d08002db52b232fe7ef3a8f639` (plus preceding schema, repository, and test commits).
- **Not accepted yet:** the exact-head Android/Robolectric migration test, lint, APK, and emulator workflow must pass. The prior successful CI run does not validate these new changes.
- Migration preserves records present in the v2 database. It cannot recover records that may already have been overwritten by the former globally unique ID constraint.

## 5. Open-source repositories and adoption decisions

Use upstream repositories as reference implementations and development tools. Do not copy an entire starter app over this project or add dependencies just because they are popular. Before any code is copied or adapted: pin an upstream commit/tag, verify the exact LICENSE and NOTICE files, inspect transitive dependencies, record provenance, preserve copyright/license notices, and add only the smallest required patch or dependency. A permissive license does not remove attribution or notice obligations.

| Repository | License evidence | Relevant use | Decision |
|---|---|---|---|
| [android/performance-samples](https://github.com/android/performance-samples) | Apache-2.0 | Macrobenchmark, Baseline Profiles, startup/frame timing, JankStats and Compose recomposition tracing. | Adopt patterns and add measured performance gates; do not copy unrelated sample app modules. |
| [square/leakcanary](https://github.com/square/leakcanary) | Apache-2.0 | Debug-only leak detection for Activity/Fragment/View lifecycle and retained objects. | Evaluate as debug/test-only dependency after checking compatibility and memory overhead; never ship debug watcher overhead in production. |
| [mobile-dev-inc/Maestro](https://github.com/mobile-dev-inc/maestro) | Apache-2.0 | Black-box user journey tests across emulator and physical Android devices without adding app instrumentation code. | Adopt CLI/YAML flows for sign-in/guest, navigation, workspace, provider, import/export, error recovery and low-RAM smoke tests. |
| [google/osv-scanner](https://github.com/google/osv-scanner) | Apache-2.0 | Dependency vulnerability and license scanning for Maven/Gradle and npm ecosystems; supports offline database mode after database download. | Add CI scan and license inventory; pin tool version and produce machine-readable evidence. |
| [detekt/detekt](https://github.com/detekt/detekt) | Apache-2.0 | Kotlin static analysis, complexity/code-smell rules, baseline to prevent new issues. | Evaluate Gradle compatibility with AGP/Kotlin first; start in report-only/baseline mode, then enforce changed-code rules. |
| [MobSF/mobsfscan](https://github.com/MobSF/mobsfscan) | LGPL-3.0 | Kotlin/Java/Android XML SAST and SARIF output. | Optional CI security scanner; treat LGPL obligations for the scanner separately from the app and do not bundle it into the APK. |
| [googlesamples/android-testing-templates](https://github.com/googlesamples/android-testing-templates) | Apache-2.0 | Reference patterns for Android testing tools and test architecture. | Use as a test-design reference, not as a new runtime dependency. |

### Adoption guardrails

- Prefer AndroidX/platform components already present in the project over a second library that solves the same problem.
- Do not introduce Hilt/Koin, a second HTTP stack, another persistence engine, or another image loader unless a measured architecture gap justifies replacement.
- No paid cloud service, commercial-only test runner, required bank card, or proprietary SaaS dependency is part of the required baseline.
- Third-party scanners must run with pinned versions and least-privilege permissions; do not expose secrets, source archives, signing material, or user data to external scanners.
- Security scanner findings require triage; do not blindly auto-upgrade dependencies or fail builds on unreviewed false positives.

## 5. Remaining implementation priorities

### P0 — Reproducibility and CI completion
1. **Completed baseline:** Android CI runs #36, #50, #52, #55, and #56 succeeded on their recorded commits; run #56 is the latest exact-head evidence for `7d185d7967b5156185c615c784ed7a9f7d5762a1`. Every subsequent commit still needs exact-head validation.
2. **Completed:** Gradle 9.3.1 wrapper scripts/JAR are tracked, the JAR and distribution checksum are verified, and CI uses `./gradlew`.
3. **Completed:** `package-lock.json` is committed and the Firestore job uses `npm ci`.
4. **Baseline validated:** AGP/Gradle/Kotlin/KSP/JDK/SDK combination builds and tests successfully on a clean hosted runner; broader supported-device/JDK matrix remains future work.
5. **Completed baseline:** debug keystore is ephemeral; release signing fails closed without injected secrets. Generic `:app:build` rejection is added in the current pending commit.
6. **Completed baseline:** third-party GitHub Actions are pinned to reviewed immutable SHAs and Node 24-compatible releases. Continue reviewing pins during dependency updates.

### P0 — Identity, account isolation and data integrity
1. Verify local guest data never appears in another user's cloud workspace.
2. Verify UID change tears down previous listeners and cancels previous account-scoped operations.
3. Exercise Firestore snapshot empty/deletion/conflict/offline/reconnect behavior for projects, messages, brain items, connectors and deploy records.
4. Exercise pending deletion tombstones, collection clear cutoff, replay after reconnect, retry failure and user switching.
5. Add Room schema export and checked-in schema history; test migration from every supported prior version and preserve data.

### P0 — Security boundaries
1. Add adversarial tests for URL parser, DNS resolution, IPv4/IPv6 special-purpose ranges, redirect handling, metadata endpoints, malformed ports, credentials, fragments and encoded path inputs.
2. Add ZIP/import tests for traversal, symlink-like entries, duplicate paths, archive bombs, corrupt archives, file/byte caps, disk-full, cancellation, rollback and concurrent operations.
3. **Implemented baseline:** GitHub slug/branch validation rejects traversal and URL syntax; imported content remains data and is never executed automatically. Archive duplicate/path/size limits and cancellation are enforced.
4. **Implemented baseline:** WebView renderer-gone callback is isolated in an API-26 guarded client; file/content access remains disabled and preview navigation is origin-restricted. Revalidate on API 24/25 and API 35 devices.
5. Verify provider key lifecycle: encryption/authentication, rotation, deletion, restore failure, logs redaction, no cloud sync and no accidental clipboard/analytics exposure.
6. Add secret scanning, dependency SCA, Kotlin/Android SAST and license inventory.

### P1 — Runtime reliability and feature contracts
1. Map every UI action to ViewModel/use-case/repository/provider behavior and test loading, empty, success, failure, retry, cancellation and lifecycle disposal.
2. Validate Firebase App Check/Auth with a configured non-production Firebase project; missing configuration must fail gracefully and be documented.
3. Validate AI streaming, provider fallback, response schema, timeout, cancellation, partial output, token/size caps and local Ollama behavior.
4. Validate audio capture/playback lifecycle, runtime permission prompts, audio focus, interruption and resource release.
5. Validate workspace import/export round trips, versioned schema compatibility, atomic writes and corruption recovery.
6. Ensure user-facing UI never reports success for unpersisted or partially completed operations.

### P1 — Low-end Android performance and accessibility
Target device acceptance includes itel A70 class hardware (Android 13 / low-memory constraints) plus a representative API 24+ device matrix.
- Measure cold/warm startup, frame time/jank, memory peak/steady state, allocations/GC, battery/thermal behavior, image decoding, scrolling, import/export and AI streaming.
- Establish a baseline before setting budgets; avoid arbitrary numeric performance claims without measurements.
- Use Macrobenchmark/Baseline Profiles and JankStats where supported.
- Bound concurrent work, archive extraction, image/audio buffers, caches and list sizes; cancel work when screens/lifecycle leave.
- Verify responsive layouts, touch target size, font scaling, contrast, TalkBack labels and keyboard/IME behavior.
- Test background/foreground, rotation, process death, low storage, no network and permission denial.
- Use physical low-end hardware for acceptance; emulator performance is not a substitute.

### P2 — Architecture and maintainability
- Keep one canonical implementation for endpoint policy, secure key storage, Room/cloud serialization, workspace bundle validation, and test helpers.
- Reduce unused dependencies only after call-site and build-graph analysis.
- Avoid broad module decomposition until dependency boundaries and build performance show measurable value.
- Version and validate Firestore/client data contracts from one canonical schema source where practical.
- Resolve Visual Lexicon duplicate source files only after proving references and provenance; no destructive cleanup by filename similarity.
- Update README, architecture map, security model, ADRs, changelog and execution ledger with tested commit hashes and evidence.

## 6. Acceptance evidence required before merge

- [x] Clean Gradle sync/build using checked-in wrapper and pinned JDK/SDK (CI run #55).
- [x] Debug APK assembles; release signing fails closed when secrets are absent (CI run #55).
- [x] Unit, Robolectric, Android instrumented and Firestore emulator tests pass (CI run #56 on `7d185d7967b5156185c615c784ed7a9f7d5762a1`; both CI jobs and all steps succeeded).
- [ ] Maestro critical-path flows pass on emulator and a physical low-memory Android device.
- [ ] Room migrations and offline sync/deletion/replay regression tests pass.
- [ ] Import/export security and endpoint SSRF regression tests pass.
- [ ] OSV dependency scan, license inventory, Kotlin/Android SAST and secret scanning reviewed.
- [ ] Macrobenchmark results recorded and no regression against the measured baseline.
- [ ] No P0/P1 issue remains without explicit risk acceptance.
- [ ] README/audit/issue ledger updated; exact tested commit SHA recorded.
- [ ] No merge to `main` before all required checks pass.

## 7. Execution record

- 2026-12-29: Reconciled earlier static audit against current branch code and marked superseded findings.
- 2026-12-29: Confirmed Room v2 explicit migration, snapshot reconciliation/tombstones, staged GitHub clone promotion, canonical path checks, guarded remote DNS/redirect policy, and backup exclusions by source inspection.
- 2026-12-29: CI run #36 passed in 10m 6s; KVM was unavailable, TCG fallback booted in 41.2s, and 2/2 API 35 instrumented tests passed.
- 2026-12-29: Added Gradle 9.3.1 wrapper with verified JAR/distribution checksums; generated and committed npm lockfile; Firestore CI now uses `npm ci`.
- 2026-12-29: CI run #50 passed in 10m 57s, including wrapper, npm ci, release guard, and 2/2 instrumented tests.
- 2026-12-29: Bounded GitHub/provider HTTP response reads, added byte-limit regression tests, validated Git branch names, preserved cancellation during repository clone/extraction, serialized clone/delete, and optimized PCM oscillator CPU use.
- 2026-12-29: Updated GitHub Actions to Node 24-compatible immutable SHAs; CI run #52 passed in 8m 27s with all required jobs and 2/2 instrumented tests.
- 2026-12-29: Workspace bundle import restores selected presets, preflights text budgets, streams text export, and reports local persistence separately from cloud sync status; CI run #55 passed in 9m 26s.
- 2026-12-29: Run #54 failed at Kotlin compilation because `WorkspaceBundleIo.kt:87` referenced unresolved `sequenceOfNotNull`; commit `c15f61ec10f36a4016bf1808cc29efc7154588c6` replaced it with nullable-safe `sequenceOf(...orEmpty())`, and run #55 passed.
- 2026-12-29: Current tranche adds Firebase-optional auth guards, API-24-safe WebView renderer handling, local-guest Activity startup instrumentation, and generic release-task signing checks. Exact-head run #56 passed on `7d185d7967b5156185c615c784ed7a9f7d5762a1`: Firestore emulator tests, unit/Robolectric, lint, debug APK, release-signing guard, and API 35 instrumented tests all succeeded. Run duration was approximately 8m12s.
- 2026-12-29: Remaining acceptance is not complete: physical itel A70-class performance/lifecycle/accessibility evidence, Maestro critical flows, deeper account-switch and Room/Firestore sync tests, adversarial import/clone and endpoint tests, dependency/license/SAST/secret scans, and final risk review remain open. No PR exists and `main` remains at `42ecbfecc7ce57ff82b808a260b20c3b34b42522`.


## 6. Run ledger update — 2026-12-30

### Exact-head CI history after the previous audit snapshot

| Run | Commit | Result | Scope / interpretation |
|---|---|---|---|
| [#63](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52556680345) | `4619605ba463caa9003458ff17f913478177bb24` | Success | Android CI baseline before Hub-specific fix. |
| [#64](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52559002004) | `a08ce2dac09cd7f4cccf5983fb581a7535d378e8` | Cancelled | Superseded by the next commit; not accepted as validation. |
| [#65](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52559062945) | `1abf3a68a91fd052ebf9c356f5a24cac6d2bdabf` | Failure | Instrumented-test compilation used unavailable Compose `assertExists` import. |
| [#66](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52564022926) | `0afa94f836f96db596868afc82654c9c4d88adb4` | Success | Fixed Compose semantics lookup; Hub UI regression test passed. |
| [#67](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52585046164) | `5f949ae297bd0e9a96637a5c9eb01a30f6a35246` | Success | Added no-Firebase navigation journey through Skills, Brain, Providers, GitHub Installer, and Back navigation. |

### Hub acceptance state

- Direct Firebase default-instance access was removed from `HubScreen`; the authenticated user is passed from the guarded Activity setup.
- Instrumented coverage verifies Hub opens without Firebase configuration.
- Instrumented coverage exercises the four Hub manager destinations and Back navigation.
- **Not yet proven:** reproduction and resolution on a physical itel A70, API 24–25 behavior, low-memory process recreation, thermal/jank/battery measurements, and all error/empty/loading states in each destination.
- Do not re-run already-passing #66/#67 scenarios unchanged. Extend tests only for uncovered states or when implementation changes.

### Documentation reconciliation

- README previously contradicted the repository by claiming Gradle Wrapper scripts/JAR were absent while CI and the tracked tree use `./gradlew`; corrected to describe the checked-in wrapper.
- README previously said Room v2; corrected to describe Room v3 composite owner-scoped cache identity and deletion tombstones.
- README validation section updated to the latest successful exact-head CI runs #66 and #67.
- Historical audit records remain preserved; this section appends evidence rather than rewriting prior conclusions.

### Current control state and remaining acceptance

- Working branch: `integration/forprompt-comprehensive-audit`.
- Main branch remains unchanged at last verified SHA `42ecbfecc7ce57ff82b808a260b20c3b34b42522`.
- Issue #1 remains open; no open PR; no merge or file deletion.
- Remaining P0: validate Room v3 migration from all supported prior schemas; test owner-scoped deletion outbox replay across sign-out/account switch; test cloud snapshot conflict/empty/reconnect cases for all five entities; adversarial URL/DNS and archive/import tests; credential vault lifecycle and redaction.
- Remaining P1: cancellation/retry behavior, process death recovery, audio/WebView/clone lifecycle, accessibility, startup and frame performance, memory/GC and battery/thermal profiling on a low-entry physical device.
- Exact-head CI is required after this documentation commit. Emulator results are not physical-device acceptance.


## 7. Exact-head acceptance refresh — 2026-12-30

### Verified Git state
- Integration branch: `integration/forprompt-comprehensive-audit`.
- Exact head at the time of this verification: `a8c21e5039c81db3ec2fec7612b7c726cabd912c`.
- Branch comparison: integration contains 74 commits beyond the common ancestor; `main` has one unique commit. The common ancestor remains `42ecbfecc7ce57ff82b808a260b20c3b34b42522`. Do not merge or rewrite history; review the one-sided main change before any future promotion.
- One open issue (#1), zero open PRs. Issue #1 remains open because physical-device and security/data-integrity acceptance are incomplete.

### Exact-head CI evidence
- [Android CI run #68](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52591236012) completed successfully on exact head `a8c21e5039c81db3ec2fec7612b7c726cabd912c`.
- Android job: unit/Robolectric tests, Android lint, debug APK assembly, fail-closed release-signing checks, and API 35 instrumented tests all succeeded.
- Firestore job: locked npm installation and Firestore security-rules emulator tests succeeded.
- The CI run previously reported in a separate repository query (run ID `52601684829`) is not attributed to this integration head: the connector did not expose its head SHA, its job signature matches a separate legacy workflow, and its downloadable log was unavailable. Do not count it as integration-branch acceptance evidence.
- The successful run #68 validates the code at `a8c21e5` only. The subsequent README/audit documentation commits require a fresh exact-head run.

### Reconciled outstanding acceptance — do not repeat completed work

| Area | Verified baseline | Remaining evidence / work |
|---|---|---|
| Build and CI | Run #68 passed all Android and Firestore jobs at exact head. | Re-run after this documentation commit; preserve exact SHA-to-run mapping. |
| Hub navigation | No-Firebase Hub and manager navigation paths passed instrumented tests in #67. | Physical itel A70 reproduction, lifecycle/process-death and low-memory acceptance. |
| Room and account isolation | Room v3 owner-scoped composite keys, chained migrations and delete tombstones are implemented. | Test every supported migration path, UID switch/listener teardown, offline delete replay, empty snapshots, conflicts and reconnect for all five entities. |
| Network and import security | Endpoint policy, redirect restrictions, clone path checks and bounded bundle handling are implemented. | Adversarial IPv4/IPv6/DNS/redirect/metadata and archive traversal/duplicate/bomb/cancellation/rollback test matrix. |
| Secrets and Firebase | Device-bound encrypted provider vault, backup exclusions, Firebase-optional guest startup and Firestore rules are implemented. | Vault rotation/deletion/restore/log-redaction tests and configured non-production Auth/App Check/Firestore end-to-end validation. |
| Runtime and media | WebView sandboxing, cancellation-aware cleanup and bounded audio/runtime paths have regression coverage. | API 24/25 compatibility, lifecycle interruption, process death, audio focus and failure-path coverage. |
| Supply-chain/security | GitHub Actions pins and secret-policy check are present. | OSV/SCA, license inventory, Kotlin/Android SAST and complete secret scan with reviewed findings. |
| Device performance/accessibility | API 35 emulator instrumented tests pass. | Physical itel A70-class startup, memory/GC, jank, heat, battery, low-storage, font scaling, TalkBack and touch-target evidence. |

### Documentation and progress control
- README validation evidence has been advanced from #67 to exact-head run #68.
- This ledger update preserves the previous historical run table and records the new exact-head evidence separately.
- No project source/assets were deleted; no force-push, PR merge, or main-branch mutation was performed.
- Issue #1 must remain open until every P0/P1 acceptance item is either proven complete or explicitly risk-accepted with evidence. No percentage-complete claim is made without a closed test matrix.


## 8. Verified repository and acceptance refresh — 2026-12-30 03:49 +0700

### Git reconciliation (live API verification)
- Default branch remains `main` at `78fb3b56c879edf456d967cd83cebf7873793282`.
- Working branch `integration/forprompt-comprehensive-audit` is at `06189516127c9d971aff2b8043ae4f400a738207`.
- GitHub compare reports integration **84 commits ahead, 0 behind** main; merge base equals main HEAD. The main-only commit was therefore incorporated into integration history by the selective reconciliation PR #2; no main branch update was performed.
- PR #2 is closed with `merged_at` set and merge commit `df7b658f9f04df207eedade34c9550e060cfaeaf`. This supersedes earlier ledger statements that PR #2 was still dirty/open or that main's unique commit was pending. The merge direction was main → integration, not integration → main.
- No force-push or history rewrite was performed. Preserve the merge commit and both parent histories.

### Exact-head validation
- Android CI [run #78](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52608704638) completed successfully on the exact integration HEAD `06189516127c9d971aff2b8043ae4f400a738207`.
- Android job passed: unit/Robolectric, lint, ephemeral debug keystore, debug APK assembly, fail-closed release-signing guard, KVM/TCG setup, and API 35 instrumented tests.
- Firestore security-rules emulator job passed, including locked npm installation and emulator test execution.
- Run #77 failed because the GitHub slug normalization regression rejected query/fragment and repository subpaths. Commit `0618951` corrected parsing and the complete #78 run validates that correction. Run #77 remains a recorded failure, not a passing run.
- #78 validates the current code at this exact SHA only. Future commits require a fresh exact-head run.

### Current repository controls
- Open master issue: #1. Keep it open until the remaining P0/P1 acceptance matrix is proven or explicitly risk-accepted.
- PR #2: merged into integration; it is not a production promotion PR. Main remains unchanged at `78fb3b56`.
- Latest verified branch comparison: integration ahead 84, behind 0.
- Repository branch protection is currently disabled on main (GitHub branch metadata reports `protected=false`); consider enabling required checks and review protections before production promotion, subject to owner policy.

### Remaining work — not yet accepted
- **P0 data integrity:** validate Room v3 migrations from every supported schema; owner isolation, UID switch/listener teardown, tombstone outbox replay, conflict/empty snapshot/reconnect cases across all five entity families.
- **P0 security:** adversarial IPv4/IPv6 special-range, DNS rebinding, redirects, metadata endpoint and URL parsing tests; import/archive traversal, duplicate, archive-bomb, corrupt-file, disk-full, cancellation, rollback and concurrency tests; vault rotate/delete/restore and secret-redaction evidence.
- **P0 service integration:** configured non-production Firebase Auth/App Check/Firestore end-to-end tests and graceful offline/missing-config behavior.
- **P1 runtime/device:** lifecycle interruption, process-death recovery, API 24/25 compatibility, Maestro critical flows, physical itel A70-class memory/GC/jank/thermal/battery/low-storage and accessibility validation.
- **P1 supply chain:** pinned OSV/SCA, Kotlin/Android SAST, complete secret scan and dependency/license/provenance inventory with findings triaged.
- **P2 release/tree:** final duplicate-responsibility/dead-code/documentation drift review; verify package identity and protected external release signing. Do not delete files solely because names look similar.

### Execution record
- 2026-12-30: Verified repository metadata, branch refs, issue/PR state, complete recent Actions run list, PR #2 merge metadata, compare counts, current Stage 3 audit and README.
- 2026-12-30: Verified run #78's two jobs and every required step concluded successfully on exact HEAD `0618951`.
- 2026-12-30: Corrected stale audit assertions: PR #2 is merged main→integration; integration is 84 ahead/0 behind; main remains at `78fb3b56`.
- 2026-12-30: No application source was changed in this audit refresh. Remaining device/security acceptance is explicitly open; no zero-defect or 100% completion claim is made.


## 9. Verified audit refresh — 2026-12-30 07:17 +0700

### Live repository state
- Default branch `main`: `78fb3b56c879edf456d967cd83cebf7873793282` (unchanged).
- Active integration branch: `integration/forprompt-comprehensive-audit`.
- GitHub compare: integration is **101 commits ahead, 0 behind** main; merge base equals main HEAD.
- Latest integration commit verified: `90a43557cba3a380b0ca7ad02d67ed4020a5efe3` — `fix(auth): clear workspace ViewModels on account switch`.
- PR #2 is merged and remains a main→integration reconciliation only. No open PRs. Issue #1 is the sole open issue and remains the acceptance tracker.
- No direct main update, force-push, history rewrite, or source deletion was performed.

### Exact-head CI evidence — refreshed
- Android CI run [#95](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52633363741) completed successfully for exact integration HEAD `90a43557cba3a380b0ca7ad02d67ed4020a5efe3`.
- Firestore security rules emulator job: **PASS**.
- Android job: **PASS** — static secret/permission policy, unit and Robolectric tests, lint, debug APK, release signing fail-closed guard, and API 35 instrumented tests all completed successfully.
- This validates the workspace-scoped ViewModelStore lifecycle fix and its unit tests on the exact SHA. It does not prove physical-device, production Firebase, or complete adversarial acceptance.
- Combined commit status endpoint returned no external status entries; the authoritative evidence here is the completed successful job/step conclusions from run #95.

### Newly confirmed implementation evidence
- Each authenticated or guest workspace receives its own `WorkspaceViewModelStoreOwner` inside the keyed Compose subtree.
- Disposing/switching the workspace clears its ViewModelStore, invoking `onCleared()` and cancelling the old ViewModel scope.
- Unit tests prove store cleanup and isolation between two workspace owners.

### Outstanding acceptance — still open
- Physical itel A70-class validation: cold/warm startup, memory/GC, jank, thermal/battery, low-storage, background/foreground, process-death recovery and accessibility.
- API 24/25 compatibility and broader Maestro journeys.
- Configured non-production Firebase Auth/App Check/Firestore end-to-end and offline/missing-config behavior.
- Full cross-account listener teardown and offline conflict/replay coverage across all five synced entity families.
- Adversarial DNS/IPv4/IPv6/redirect/metadata endpoint matrix; ZIP bomb, disk-full, rollback and concurrency import matrix.
- Vault restore/rotation/deletion failure coverage, complete OSV/SCA, Kotlin/Android SAST, secret scan and license/provenance review.
- Final dead-code/duplicate-responsibility/dependency/doc-drift review, production application identity confirmation and signed release with protected external secrets.
- No 100% completion, zero-defect, or complete-security claim is made. Issue #1 remains open until evidence is recorded for each mandatory criterion or the owner explicitly accepts a documented residual risk.

### Execution record
- 2026-12-30 07:17 +0700: Rechecked repository metadata, branches, issue/PR inventory, compare counts, latest commit, and CI #95 job/step conclusions.
- 2026-12-30 07:17 +0700: Confirmed README and earlier audit status snapshots were stale relative to the live 101-ahead branch and CI #95; this section supersedes those snapshots without deleting historical evidence.


## 10. Verified audit refresh — 2026-12-30 (CI #96)

### Exact repository state
- Default branch `main`: `78fb3b56c879edf456d967cd83cebf7873793282`; unchanged.
- Active branch: `integration/forprompt-comprehensive-audit`.
- Integration comparison: **103 commits ahead, 0 behind** main; merge base is main HEAD.
- The latest commit at the start of this refresh was `c3cbdadbd4be87f73d4efe7f15b41699b661ba94` (README status refresh).
- Branch inventory: only `main` and `integration/forprompt-comprehensive-audit`.
- Issue inventory: #1 is the only open issue; no closed issues returned by the repository search. PR inventory: no open PRs; PR #2 is closed/merged and was a main→integration reconciliation, not production promotion.

### CI #96 — exact documentation-head evidence
- Run: [Android CI #96](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52644484617).
- Head: `c3cbdadbd4be87f73d4efe7f15b41699b661ba94`.
- Conclusion: **success**; both jobs and every listed step completed successfully.
- Android job: JDK 17/Android SDK setup, static secret and permission policy, unit/Robolectric tests, lint, ephemeral debug keystore, debug APK assembly, release signing fail-closed checks, APK upload, KVM/TCG setup and API 35 instrumented tests all passed.
- Firestore job: Node.js 24, Java 25, locked npm installation and Firestore security-rules emulator tests all passed.
- CI #96 validates the documentation commit and unchanged application source at this exact SHA. It does not establish physical-device, production Firebase, or complete adversarial security acceptance.

### Tree reconciliation findings
- `app/src/main/java/com/example/data/network/EndpointPolicy.kt` was removed from integration and its responsibility is now represented by `RemoteEndpointPolicy.kt`; callers in `IntegrationsClient.kt` use guarded DNS, HTTPS validation and disabled redirects. This is a consolidation, not evidence that every endpoint edge case is accepted; the full DNS/IPv6/redirect adversarial matrix remains open.
- `app/src/main/java/com/example/data/repository/SnapshotReconciler.kt` was removed and snapshot reconciliation logic is now located in `ForgeRepository.kt`. This is a responsibility consolidation; repository-level conflict, empty snapshot, tombstone and all-five-family behavior still requires the remaining end-to-end matrix.
- Legacy tests `SecurityAndSyncUnitTest.kt` and `SyncReconciliationRobolectricTest.kt` were removed while focused coverage was added in `ForgeDatabaseSyncTest.kt`, `RemoteEndpointPolicyTest.kt`, `WorkspaceBundleIoTest.kt`, and related test files. Do not infer coverage equivalence solely from file names; acceptance remains based on behavior and exact tests.
- `WORKLOG.md` was removed from the integration tree although it exists in main. The old file contains stale statements (including external issue/actions being unavailable and earlier Firebase/runtime assertions). To avoid restoring misleading historical status, a concise canonical root `WORKLOG.md` is being reintroduced, with this audit document as the detailed evidence ledger and Git history preserving the old file.
- No deletion is treated as safe solely because of similar names. The removed/replacement pairs above remain explicitly documented for review.

### Open acceptance matrix — unchanged
- Physical itel A70-class profiling and acceptance: cold/warm startup, memory/GC, jank, thermal/battery, low-storage, lifecycle/process-death and accessibility.
- API 24/25 compatibility and full Maestro critical journeys.
- Configured non-production Firebase Auth/App Check/Firestore E2E and offline/missing-config behavior.
- Full account-switch/listener teardown and offline conflict/replay across all five synced entity families.
- Adversarial DNS, IPv4/IPv6 special/reserved ranges, redirects and metadata endpoint matrix; ZIP bomb, disk-full, rollback and concurrency import matrix.
- Vault restore/rotation/deletion failure coverage; complete OSV/SCA, Kotlin/Android SAST, secret scanning, license and provenance review.
- Final dead-code/duplicate-responsibility/dependency/doc-drift review, production app identity confirmation and signed release with protected external secrets.
- Main branch protection is reported disabled by the prior repository metadata audit. Recheck and enable required checks/review protections according to owner policy before production promotion; no settings mutation is performed in this refresh.

### Execution record
- 2026-12-30: CI #96 was rechecked after completion; both jobs and all required steps are successful on exact SHA `c3cbdad`.
- 2026-12-30: Rechecked branch/issue/PR inventory and comparison: 103 ahead / 0 behind; main unchanged.
- 2026-12-30: Reviewed changed-file removals for endpoint policy, snapshot reconciliation, old tests and worklog; documented replacements and residual acceptance without deleting additional source files.
- Documentation updates made after CI #96 require a fresh exact-head CI run before the refreshed documentation tree is considered validated.


## Verified audit refresh — 2026-12-30 (CI #114 exact-head PASS)

### Repository reconciliation
- Active branch: `integration/forprompt-comprehensive-audit`.
- Source-validation commit: `0862a357a7873c439a7526b5328fd14c3c114951`.
- `main` remained at `78fb3b56c879edf456d967cd83cebf7873793282`; integration was 120 ahead / 0 behind at validation time, with main as merge base.
- Branch inventory remains `main` and the active integration branch. Issue #1 is the only open issue; no open PRs. PR #2 is historical main→integration reconciliation only.
- No production branch changes, merges, force pushes, file deletions or branch deletions were made.

### Exact-head CI result
[CI #114](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52661383565) completed **success** against `0862a357a7873c439a7526b5328fd14c3c114951`.

Verified steps:
- Static secret and Android permission policy.
- Kotlin unit + Robolectric tests, including the new Room concurrent-edit guard regression and validated-network predicate test.
- Android lint.
- Ephemeral debug keystore generation and debug APK assembly.
- Release signing fails closed with missing signing secrets.
- Debug APK artifact upload.
- API 35 emulator instrumented tests.
- Firebase security-rules emulator suite.

This is CI evidence only. It is not proof of physical itel A70 performance or live non-production Firebase Auth/App Check/Firestore E2E.

### P0 implementation fixes
1. **Prevent stale upload snapshots from overwriting local edits.** Added transaction-scoped `markSyncedIfUnchanged` operations across projects, messages, brain items, connectors and deploy records. Pending upload completion and all eight direct save/toggle completion paths use these guards. The regression test edits each local entity after capturing an upload snapshot and proves the old snapshot cannot replace or mark the newer edit as synced.
2. **Make offline replay obey Firestore immutability.** Added explicit `toUpdateMap()` field allowlists for the five synced model types. Pending replay now reads the target in a Firestore transaction and creates it if absent or applies only mutable update fields if it exists. Existing `createdAt` and `userId` values are preserved. Connector `kind` is excluded from update maps to obey the existing immutable/update allowlist.
3. **Replay deletion tombstones through manual sync.** `pushPendingToCloud()` flushes pending deletion records before entity uploads, updates the synced count only for tombstones removed, and leaves a visible error while tombstones remain queued.
4. **Retry the outbox on validated network recovery.** Added a policy requiring both Android INTERNET and VALIDATED capabilities. The ViewModel registers a default-network callback only for an authorized cloud workspace; automatic and manual requests share one active deferred task. The callback is unregistered and pending job cancelled on ViewModel cleanup.
5. **Preserve lifecycle resource cleanup.** The network callback cleanup was consolidated into the pre-existing `onCleared()`, retaining AudioEngine release and avoiding duplicate override declarations.

### CI failure correction history
- CI #112 failed at test-source compilation because `NetworkCapabilities.Builder` was not exposed by the Android SDK in the test compile environment. The full log showed unresolved reference errors in three test lines; Firestore had passed.
- CI #113 was cancelled by the follow-up test commit.
- The test now directly checks the boolean conjunction of INTERNET and VALIDATED flags, while the production wrapper still queries the real `NetworkCapabilities`. CI #114 then passed all Android and Firestore jobs.

### Existing architecture/tree findings retained
- Endpoint validation remains consolidated in `RemoteEndpointPolicy.kt`; the adversarial endpoint/DNS matrix remains open.
- Snapshot reconciliation remains consolidated in `ForgeRepository.kt`; complete conflict, empty snapshot, tombstone and all-five-family end-to-end acceptance remains open.
- Confirmed identical Visual Lexicon Markdown assets and the possible orphan TypeScript-source-text asset remain retained pending reference/provenance proof. No risky deletion was performed.
- The synchronous OkHttp `runCatching` cancellation pattern remains unconfirmed as a defect; no unproven behavioral change was introduced.

### Remaining mandatory acceptance
- Physical itel A70-class cold/warm performance, memory/GC, jank, thermals/battery, low-storage, process-death and accessibility validation.
- API 24/25 plus full Maestro critical journeys.
- Configured non-production Firebase Auth/App Check/Firestore E2E, offline/missing-config behavior and cross-account listener teardown.
- Full adversarial endpoint policy matrix: DNS rebinding/mixed answers, IPv4/IPv6 special ranges, redirects and metadata services.
- ZIP bomb, disk-full, rollback, interruption and concurrent import/export matrix.
- Vault restore/rotation/deletion failure coverage.
- OSV/SCA, Android/Kotlin SAST, complete secret scan, licensing and dependency provenance.
- Final dead-code/duplication/dependency/documentation drift review, production app identity, signed release and branch protection/required checks.
- Branch metadata reported both branches unprotected; the connected GitHub permission returned 403 for detailed branch-protection access, and no governance setting was changed.

### Promotion disposition
Issue #1 remains open. Integration is not merged into main. Do not promote until external device/Firebase/security/release gates are evidenced or explicitly risk-accepted and repository owner authorization is provided.


## Security regression expansion — 2026-12-30

### DNS/endpoint policy test hardening
Commit `cabc291a3d2d1ec36dad460f8fa5176262dd5a4f` adds five focused regression tests without changing production policy:
- A mixed DNS response containing one public IPv6 and one private IPv4 answer must be rejected as a whole.
- An empty DNS answer set must fail closed.
- Additional IPv4 special-purpose ranges are explicitly tested: 0/8, CGNAT 100.64/10, TEST-NET-1, benchmarking 198.18/15, TEST-NET-2, TEST-NET-3 and 240/4.
- IPv6 unique-local and 6to4 transition ranges are rejected.
- Localhost trailing-dot, `.localhost` subdomains and `.local` hostnames are rejected.

This is test coverage hardening, not a claim that the entire IANA special-purpose address registry has been exhaustively proven. The exact-head CI run for the new test commit remains pending at this checkpoint.

### CI history update
- CI #115 passed on documentation HEAD `f3e0885ce4447b8881a42795551a3b4cade17188`, with Android and Firestore jobs both successful.
- The follow-up test commit is `cabc291a3d2d1ec36dad460f8fa5176262dd5a4f`; do not count it as validated until its own exact-head Actions run passes.


## Follow-up exact-head tracking — 2026-12-30

- CI #115 passed on exact documentation SHA `f3e0885ce4447b8881a42795551a3b4cade17188`; Android and Firestore jobs both succeeded.
- Security-test commit `cabc291a3d2d1ec36dad460f8fa5176262dd5a4f` added five DNS regression tests described above. CI #116 (run `52710413561`) is running against that test commit.
- The branch subsequently advanced to documentation HEAD `8fe21c3ae1fd7d6296acc8c2859987b5ed3db092`. CI #116 therefore cannot be treated as exact-head validation for the current branch. A fresh run against the final documentation HEAD is required.
- Integration is 123 commits ahead / 0 behind main at this checkpoint. Main remains unchanged at `78fb3b56c879edf456d967cd83cebf7873793282`.


## GitHub archive transport hardening — 2026-12-30

### Finding
The repository cloner used a dedicated OkHttp client with redirects enabled, but did not share the existing guarded DNS policy and left HTTPS-to-HTTP redirect following enabled. The initial destinations are fixed GitHub hosts and repository/branch path inputs are validated, but redirected hosts were not subject to the same explicit private/reserved-address rejection as provider and webhook traffic.

### Repair
- The clone client is now constructed through one internal factory.
- All DNS resolutions, including redirected destinations, use `RemoteEndpointPolicy.guardedDns()`.
- HTTPS redirects remain enabled for GitHub archive delivery, but HTTPS-to-HTTP downgrade redirects are disabled.
- Added a unit regression test proving a private DNS answer is rejected and TLS downgrade following is disabled.

### Verification status
- CI #119 passed on exact HEAD `fb6cb7300722095180c16bd9a8a359dbc69ccf2e`. Android unit/Robolectric, lint, debug APK, release-signing guard, API 35 instrumentation, and Firestore rules all passed, including the five DNS regression tests.
- The GitHub clone transport hardening in this section is a subsequent change and remains pending its own exact-head CI.


## CI #121 regression-test failure and repair — 2026-12-30

- CI #121 failed at `GitHubRepoClonerPolicyTest.cloneClientBlocksTlsDowngradeAndRejectsPrivateDnsAnswers`, line 57. 75 unit tests ran and one assertion failed; Firestore rules passed.
- Diagnosis: the client factory accepted an already-built DNS implementation and used it directly. The test supplied a raw fake DNS, which bypassed the guard. This did not show a production default-path defect; it showed the injection seam could bypass the security wrapper.
- Repair: the factory now accepts `systemDns` and unconditionally applies `RemoteEndpointPolicy.guardedDns(systemDns)`. The test injects a fake system resolver and verifies a private answer is rejected by the client's effective DNS.
- HTTPS→HTTP redirect following remains disabled. The source/test repair is pending exact-head CI #122.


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


## Current audit checkpoint — 2026-12-30 17:58 WIB

- Exact integration HEAD at this documentation snapshot: `ba0a202951c4590695d87c7384d9b3ad5e9aae85`.
- Production/default `main`: `78fb3b56c879edf456d967cd83cebf7873793282`, unchanged.
- Git compare: integration is **137 commits ahead / 0 behind**; merge base is main HEAD. No main-only commits remain to reconcile.
- Branch inventory remains `main` and `integration/forprompt-comprehensive-audit`; GitHub reports both as unprotected. No open PRs. Issue #1 is the only open issue; Issue #2/PR #2 is closed/merged into integration only.
- Latest previously successful full CI is #126 on exact source SHA `cf47854df2d4e419a1ca65542840e5e5f33a6600`. CI #128 Firestore passed but Android was cancelled by subsequent pushes. CI #130 was started on `e2898f41aa5c80be89e2b96c4da640bb09aa4242`; CI #131 was queued for the current workflow SHA `ba0a202...`. Do not count #128, #129, or #130 as a full pass unless the run API reports both jobs successful. Current exact-head validation is [CI #131](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52735429367), pending at this checkpoint.
- Security fix: `RemoteEndpointPolicy.isLocalHostname` now rejects both the apex and descendants of `local`, `internal`, `home.arpa`, `lan`, and `localdomain`; regression coverage exercises HTTPS parsing and DNS lookup. Commits: `ec61d473...` (implementation) and `e2898f41...` (tests).
- CI optimization: `.github/workflows/android-ci.yml` ignores Markdown-only pushes and pull requests. Any source/config/workflow change in the same change set still runs full Android + Firestore CI. Workflow commit: `ba0a202...`.
- README, WORKLOG and this audit ledger are being reconciled to this snapshot; their updates are documentation-only and no longer trigger the emulator pipeline.
- No changes to `main`, no force-push, history rewrite, branch deletion, or file deletion. PR #2's main-to-integration reconciliation remains complete.

### Acceptance gates still OPEN

1. Physical itel A70-class profiling and acceptance (startup, RAM/GC, frame pacing, heat/battery, low storage and process-death recovery).
2. API 24/25 compatibility and complete Maestro critical user journeys.
3. Configured non-production Firebase Auth/App Check/Firestore E2E, account-switch/listener teardown, offline replay and conflict journeys across all five cached entity types.
4. Full adversarial DNS/endpoint/metadata matrix and archive import failure testing (ZIP bomb, disk-full, rollback, interruption, concurrency and path/symlink cases).
5. Keystore restore, rotation, key-loss and deletion-failure coverage.
6. OSV/SCA, Kotlin/Android SAST, full secret scanning, license and dependency-provenance review.
7. Final dead-code/duplicate-responsibility/dependency/documentation drift audit; confirm production application identity, signed-release controls and required branch checks.

**Disposition:** keep issue #1 open. Do not promote integration to `main` until outstanding gates have reproducible evidence, exact-head CI is green, residual risks are explicitly accepted, and production promotion is authorized. Hosted emulator CI is not proof of physical-device or live-production Firebase acceptance; no zero-defect/100%-complete claim is made.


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


## Superseding failure-analysis checkpoint — 2026-12-31 03:40 WIB

**Observed repository state:** integration HEAD `7d724c2809c905a12f14122992224d24f6396241`; main HEAD `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; 263 ahead / 0 behind; only issue #1 open; no open PRs. PR #3 merged main into integration only. Main remains untouched.

**Latest exact-head CI failures and root causes:**

1. Android CI run [52832129672](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52832129672): all unit/Robolectric tests, lint, debug APK, fail-closed signing guard, and Firestore rules emulator passed. Instrumentation compilation failed because `ExampleInstrumentedTest.kt` used unresolved `androidx.compose.ui.test.junit4.v2.ComposeUiTestConfig` and v2 rule factory symbols. Corrected by using the stable `androidx.compose.ui.test.junit4.createAndroidComposeRule` API with no unsupported config argument. No production source behavior changed for this repair.
2. Security scan run [52832130084](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52832130084): full-history Gitleaks and MobSFScan baseline passed; Firestore emulator passed. Gradle dependency lock validation failed because Gradle 9.9.4 emitted one canonical generated comment absent from `app/gradle.lockfile`; the captured diff contained only that header line and no dependency-coordinate/version changes. The lockfile header is synchronized with the generator. OSV was skipped as a consequence and is not marked passed.

**Verification rule:** the two repairs require fresh Android and security workflow runs on the same resulting integration HEAD. Prior green runs on older SHAs are not evidence for the repaired HEAD. Keep issue #1 open and do not promote integration to main. Physical device, API 24/25, full Maestro, configured live Firebase, expanded adversarial/archive/vault, supply-chain/license/provenance, signed release and branch-governance gates remain outstanding.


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


## 2026-12-31 — P0 provider-routing implementation status
- The previous custom-provider routing gap has an implementation on integration source SHA `c3396f5321ed93e0c8553940e02d363c3688eeb7`: bounded OpenAI-compatible text/chat completion, owner-scoped enabled-profile validation, Keystore credential retrieval, no silent fallback, and restricted HTTPS/loopback transport.
- Protocol regression tests are committed. Android CI #245 and Security CI #81 were not yet complete at this checkpoint. Refer to [WORKLOG.md](../../WORKLOG.md) for complete implementation scope and current CI evidence.
- Live provider, physical device, API 24/25, Firebase, archive/vault, supply-chain and branch-governance acceptance gates remain open. Do not promote to main.


### Provider routing — superseding CI status, 2026-12-31
- The first exact-source compile exposed a `Result<String>` / `String` return-type mismatch. It was corrected in `8ec19837e91380c8aac007143a599edccab43db2` at the API boundary.
- Android CI #246 and Security CI #82 are queued for the corrected SHA. The previous #245 Android attempt failed before tests and must not be counted as a pass. See [WORKLOG.md](../../WORKLOG.md).


### Test-runner and latest CI pointer — 2026-12-31
`ProviderChatProtocolTest` now explicitly uses Robolectric. Latest exact test/source SHA: `e78a905098aa906d88513561073b823674f25f33`; Android CI #247 and Security CI #83 are in progress. See [WORKLOG.md](../../WORKLOG.md) for current job details. Do not promote to main while validation remains open.


### Security/dependency superseding checkpoint — 2026-12-31
- Resolved a normalized-name collision risk in local provider credential slots using SHA-256 connector-ID slots and persistent owner-scoped legacy-collision guards. Ambiguous legacy credentials now fail closed pending per-profile rotation/re-entry.
- OSV identified low-severity GHSA-w4g8-mp59-hhc3 on glob 15.0.5; override and regenerated lock now target glob 15.0.20. Node 24 lock regeneration and npm ci succeeded. The temporary write workflow was removed after lock import.
- Android CI #263 and Security CI #99 target source SHA `57dad03284cc3ed9283094f272a96dc2f3facc78`; both remain pending/in progress. See [WORKLOG.md](../../WORKLOG.md) for details and acceptance gates.


### Superseding provider CI checkpoint — 2026-12-31
- Security CI #100 passed on `5cbed660c5bd1114e2576268858f3994e8bb5b5c`, including clean OSV after `glob@15.0.20` lock regeneration.
- Android CI #264 found only a Kotlin operator-precedence compile failure in two vault cleanup Pair expressions; both corrected in `5e189086551ca21a7e6d92542ffff9f157feddf7`.
- Android #265 and Security #101 are queued for exact corrected SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`. Keep Issue #1 open; no promotion to main.


### Exact-source CI reconciliation — 2026-12-31
- Security CI #101 is **SUCCESS** on `5e189086551ca21a7e6d92542ffff9f157feddf7`: lock reproducibility, Firestore, Gitleaks, MobSFScan/SAST and OSV all passed.
- Android CI #265 on the same SHA remains in unit/Robolectric; later Android gates are pending. Keep Issue #1 open until full Android validation and non-CI product acceptance complete.
- See [WORKLOG.md](../../WORKLOG.md) for exact run links and remaining gates.


### Provider implementation validation — 2026-12-31
Android CI #265 has 154 unit/Robolectric tests passed with zero failures, errors or skips; the new provider protocol and connector-key isolation suites passed 5/5 and 3/3 respectively. Security CI #101 fully passed on the same corrected source SHA. Android lint, APK/signing and API 35 instrumentation are still pending. See [WORKLOG.md](../../WORKLOG.md).


### Latest Android gate state — 2026-12-31
- Android #265 source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`: 154 unit/Robolectric tests PASS, lint PASS, debug APK build/upload PASS, release-signing fail-closed PASS, emulator setup PASS.
- API 35 instrumented tests remain IN PROGRESS and must not be counted as passed yet.
- Security #101 is fully PASS on the same source SHA including OSV. See [WORKLOG.md](../../WORKLOG.md).


## 2026-12-31 — GenQ reference audit and ForPrompt compatibility decision

### Repositories and evidence reviewed
- Reference repository: https://github.com/nakutaradanang-hash/GenQ (public, read-only through the current connection; default branch `main`).
- Target repository: https://github.com/bowoheru37-crypto/ForPrompt.
- GenQ tree reviewed: React/Vite/TypeScript application, studio components for web/game/audio/video/SVG/3D/research, local generators, local AI memory/runtime, deterministic game rules, scene generation and tests.
- ForPrompt target reviewed on `integration/forprompt-comprehensive-audit`: Kotlin/Android/Jetpack Compose application, existing polyglot runtimes, Brain context, Room/Firebase persistence, world-runtime foundation and existing tests.
- Current integration HEAD at audit: `6f806ebc49eb5596efcf051479aed63d44a9e067`; `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; compare: 371 ahead / 0 behind. The 16 commits after validated source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7` change only README, WORKLOG and two audit Markdown documents; no source, test, dependency or workflow changes occurred after that validated source.
- Android CI #265 and Security CI #101 both completed SUCCESS on exact source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`. Android: 154 unit/Robolectric tests, lint, debug APK, fail-closed signing guard, API 35 instrumented tests and Firestore emulator all passed. Security: npm/Gradle lock reproducibility, Firestore, full-history Gitleaks, MobSFScan SAST baseline/triage and OSV all passed.

### Compatibility assessment — reuse concepts, not foreign runtime code
1. **Prompt and local memory:** GenQ uses bounded local knowledge, prompt semantics, fingerprints, feedback and variant selection. ForPrompt already has Brain entries, bounded `BrainContextBuilder`, Room-backed data and existing AI/provider prompt paths. Preserve the existing Kotlin data and persistence contracts; use GenQ as a behavioral reference for bounded context, deterministic variation and feedback semantics. Do not introduce a second memory store or duplicate prompt pipeline.
2. **Device-aware execution:** GenQ's device tier, model governor, backend selection and quality ceilings are useful design references. ForPrompt already has `MobileExecutionPolicy` and `EngineMemoryBudget`. Do not port browser-specific `navigator.deviceMemory`, WebGPU/WebGL detection or browser defaults into Android. Android memory class, heap headroom, thermal pressure and measured frame timing require Android-native evidence and must not be inferred from browser heuristics.
3. **Determinism and simulation:** GenQ's seeded streams and fixed-step/gameplay utilities align conceptually with ForPrompt's existing `DeterministicRandom`, `FixedStepClock`, `FixedQ16` and world-origin rebasing. Keep one canonical implementation; do not add parallel RNG, clock or fixed-point constructors.
4. **Particles and ECS:** GenQ contains a fixed-capacity typed-array particle pool and a lightweight 2D ECS. These are TypeScript/browser implementations, not drop-in Kotlin components. The current request explicitly prohibits new files, constructors, variables and functions, so no additional ECS or particle API is introduced in this pass. Their future adoption requires a separately approved change to existing runtime contracts and measurable tests.
5. **3D/PBR and graphics:** GenQ's Three.js procedural scene, material and export code belongs to its web renderer. ForPrompt's reviewed Android tree does not establish a corresponding full native 3D renderer. Do not add Three.js/npm dependencies to the Android app or claim parity from scene metadata/catalog entries.
6. **Quantized model registry and diffusion:** GenQ declares model metadata, quantization labels, RAM estimates and backend preferences. The registry metadata alone does not prove that model weights are present, inference executes, or output quality is accepted. Do not import model claims or mark diffusion/local multimodal inference complete without a real model artifact, executable backend, measured resource profile and output-quality tests.
7. **Audio/video/SVG/web generation:** GenQ's browser generators and media export are useful references for deterministic generation, bounded assets and output validation. ForPrompt already has Android audio, workspace bundle, WebView/runtime and multimedia-related paths. Reuse only behavior that maps to existing implementations; do not add web-only libraries or duplicate exporters.

### Reference-side caution
- GenQ's browser device classification defaults unknown RAM/cores to 4 and treats WebGL2 as available unless explicitly false. That fallback can overstate capability and must not be copied as an Android device guarantee.
- Model registry sizes and backend labels are declarations, not runtime measurements or proof of downloadable model availability.
- The reference's TypeScript/React/Three.js modules cannot be linked directly into the Kotlin Android application without introducing a separate build/runtime surface, which is outside the no-new-structure constraint.

### Change decision
- No GenQ source files, package manifests, binaries, model packs or assets were copied into ForPrompt.
- No new ForPrompt files, constructors, variables or functions were added as a result of this reference audit.
- No existing production source was changed solely to imitate a browser implementation where the Android equivalent or acceptance proof is absent.
- Existing Android source and test baseline remains the exact-source CI-validated SHA above; this audit adds architecture/compatibility evidence only.
- GenQ is a reference repository, not a dependency or submodule. No permission to write to GenQ is available or required.

### Remaining acceptance
Physical itel A70 telemetry and sustained performance; API 24/25 and complete Maestro journeys; configured live Firebase/Auth/App Check/Firestore and account-switch/offline replay; expanded DNS/SSRF/archive/vault adversarial cases; residual manual SAST, license and dependency provenance review; production identity/signing; and branch-protection/required-check governance remain open. Keep Issue #1 open and do not promote integration to `main` until the remaining evidence is complete and owner authorization is explicit.

 
## 2026-12-31 — Vault rotation and Android minimum API follow-up
- Audited the existing owner-scoped vault rotation path. Its candidate alias previously used `System.currentTimeMillis()`; two rotations within one millisecond could calculate the same alias, causing the second rotation to fail its duplicate-alias guard.
- Corrected the existing expression to use a UUID-based alias and extended the existing instrumented rotation/isolation test to perform two consecutive rotations without adding another test class or runtime component.
- Extended the existing Android CI workflow with a matrix for API 24 and API 25 instrumented tests while retaining API 35. The goal is to test minSdk compatibility in the hosted emulator. It does not substitute for a physical low-end phone.
- Exact source/workflow SHA `978d063f94d9c332cfcadb932228b962445b5686`: Android CI #268 running; Firestore job passed; API 25 instrumented test execution began; API 24 SDK installation and Android build setup were ongoing at the checkpoint. Security CI #104 pending. The superseded #266/#267 and #102/#103 attempts are not counted.
- Latest repository inventory at this checkpoint: integration 377 ahead / 0 behind `main`; `main` unchanged at `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; only Issue #1 open; no open PRs. GitHub reports both branches unprotected, empty rulesets, and no required status checks.
- No branch protection was changed because the available connection exposes read access to governance state but no branch-protection mutation operation. Keep promotion blocked by process until required checks and protection are configured.
- Still open: exact-source Android and Security CI; physical itel A70 RAM/GC/jank/thermal/battery/ANR/OOM/lifecycle evidence; full Maestro; live Firebase/account-switch/offline replay; adversarial endpoint/archive/vault; manual SAST/license/provenance; final dead-code/duplicate responsibility review; production identity/signing and branch governance.

 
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


## Live recheck — API 25 retry and Android build/unit (2026-12-31)

**Branch reconciliation:** `integration/forprompt-comprehensive-audit` is 415 commits ahead / 0 behind `main`; merge base/main HEAD `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Only main and the integration branch were returned by branch inventory. No open PRs; Issue #1 remains open. Main was not modified.

**CI evidence for source SHA `0b340bf01b746b09ef45c1411ddce8891375b1eb`:**
- Security #113 / run 52883514747: **PASS** (Gitleaks, MobSFScan baseline/triage, npm + Firestore + Gradle lock reproducibility, OSV).
- Android #277 / run 52883514385: **IN PROGRESS**, not a full pass.
- Firestore emulator: PASS.
- API 24 retry: PASS.
- API 25 initial attempt: FAIL during emulator APK installation (`ShellCommandUnresponsiveException`, `InstallException: Failed to install-write all apks`), with ADB/emulator-console errors and no recorded application assertion failure.
- API 25 retry job 163832357548: **IN PROGRESS** at this checkpoint.
- Android build/unit/Robolectric job 163832359754: **CANCELLED**; lint, APK, release-signing guard and API35 steps were skipped. GitHub rejected an immediate job rerun with HTTP 403 because the workflow run is still active. A successful unit/build retry is therefore not yet available.

**Triage decision:** treat the first API25 result as an emulator/ADB infrastructure failure pending clean retry, not as proven app incompatibility. Do not weaken tests or security settings to obtain a green result. Once the active API25 job finishes, retry the cancelled Android build/unit job; inspect any new failure logs and fix only reproducible root causes. The workflow is not accepted until API25 and all Android build/unit/lint/APK/signing/API35 and Firestore jobs pass on the source SHA being promoted.

**Promotion:** keep Issue #1 open; no main merge, force-push, history rewrite, branch deletion or source deletion. Hosted emulator CI does not prove physical itel A70 performance or live Firebase acceptance.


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


## Superseding live audit checkpoint — 2026-12-31 17:11 WIB

This checkpoint supersedes prior live branch counts and pending-run statements.
Historical run records remain preserved and scoped to their original SHAs.

- Live branch at this documentation checkpoint: integration HEAD
  a566ccd732edbb49e0ce6910f935a628da9da431; main
  ffe58302e0efd9139029c04d5ac4bb5ade87f076; compare 441 ahead / 0 behind;
  merge base = main. Main is unchanged.
- Issue #1 remains OPEN. Live PR search returned no open pull requests.
- Current source-validation SHA: ca5ae4f8b33968c39cddb6b4385648683dfb7393.
- Android CI run 52942955779 failed. Unit/Robolectric, lint, debug APK,
  release signing fail-closed guard, Firestore emulator and API24 passed.
  API25 failed before assertions during emulator/ADB split-APK installation (0 tests), with device-offline and ShellCommandUnresponsiveException evidence. API35 instrumented tests completed 10/10 successfully. Maestro 5/5 flows then failed to launch because the application package was not installed. No API35 instrumented assertion failure was observed.
- Security CI run 52942955926 succeeded on the same source SHA:
  Gitleaks, MobSFScan, dependency lock reproducibility, Firestore emulator
  and OSV passed.
- A failed-job rerun request was accepted initially, but the workflow attempt
  became CANCELLED. Individual rerun requests then returned HTTP 403 because
  the jobs were no longer in the current attempt. No active retry exists.
  Obtain a fresh exact-source run through an authorized push/dispatch path;
  do not treat the cancelled retry as validation.
- The authenticated GitHub connection reports admin and push permission.
  The current execution workspace is not a local Git clone and has no local
  Android SDK/emulator. No local build, source edit, or device test is claimed.
- Physical itel A70 telemetry, live non-production Firebase/App Check,
  production signing, and branch protection/required checks remain unverified.
  The prior branch-protection read returned HTTP 403; no GitHub settings were
  changed.
- Canonical gate ledger: docs/audits/LEDGER.md. FP-D01 through FP-D10 remain
  protected from reimplementation. FP-01 through FP-20 dispositions and
  owners/next actions are recorded there.
- README's older dated status blocks are explicitly historical; this current
  source/CI disposition is now recorded in its superseding section.
- Compare from source SHA ca5ae4f8 to the latest integration HEAD also shows
  changes to .github/workflows/android-ci.yml and
  .maestro/01_navigation_and_hub.yaml. The workflow adds a pre-Maestro APK
  presence/install guard; the Maestro flow changes the Skills back-button
  selector. No run exists for the latest integration HEAD, so both changes
  remain unvalidated. Application source files were not changed in that
  compare; do not claim current-head CI acceptance.

Disposition: keep Issue #1 open. No source remediation is justified by the
current emulator-install failure alone. Next priority is a fresh exact-source
Android CI run and final per-job evidence. No merge, deletion, force-push,
history rewrite, or risk acceptance was performed.


## Superseding audit checkpoint — 2026-12-31 (source SHA 69a9640)

- Live integration ref at documentation refresh: 5eacd970b6285b4d753cebbf37e9a2794d0e4de4; main: ffe58302e0efd9139029c04d5ac4bb5ade87f076; compare: 469 ahead / 0 behind; main is merge base. Main is unchanged.
- Source/workflow SHA under CI: 69a9640eea9a16f5e65344df56a04f233f4808f1. Documentation-only commits follow that source SHA; Android workflow ignores Markdown-only push changes.
- Security run 52949932516: SUCCESS on source SHA 69a9640. Gitleaks full-history, MobSFScan, committed npm/Gradle lock reproducibility and OSV passed; OSV log reports “No issues found”. SARIF artifact 18324060547 (6,882 bytes) contains 39 results across 12 rule IDs. Manual triage is documented in docs/audits/FP-08-MOBSF-MANUAL-TRIAGE.md; allowBackup=true remains a true residual control gap pending complete data inventory and owner policy decision.
- Android run 52949931948: IN PROGRESS at this checkpoint on source SHA 69a9640. Completed evidence: 164 unit/Robolectric tests (0 failures/errors/skips), POSIX APK-install guard test, lint, debug APK assembly, release signing fail-closed guard, Firestore emulator 5/5, API24 10/10 and API25 10/10. API35 instrumented and Maestro remain in progress; do not count them as PASS.
- Artifacts: unit report 18324960209; API24 report 18323123529; API25 report 18324790036; debug APK 18323373237 (32,177,130 bytes; debug only).
- Source changes since prior checkpoint include a portable APK presence/install helper with shell tests and Compose testTagsAsResourceId on the root Scaffold. The exact source SHA is under the above Android run; the previous ca5ae4f8 run is superseded for these checks.
- Added audit/runbook documents: FP-08, FP-10, FP-11, FP-15, FP-16, FP-17 and FP-18, FP-19, FP-20. FP-18/19/20 remain BLOCKED_EXTERNAL. FP-D01..FP-D10 are protected from reimplementation.
- API24/25 are now successful on this run, correcting earlier API25 emulator-install failures. Five Maestro journeys cover core navigation, JS sandbox, Brain/sync, Create tabs and Codex persistence; explicit airplane/offline-network transition remains unproven.
- No source application changes in the documentation-only commits after 69a9640. No merge, force-push, history rewrite, branch/file deletion, GitHub settings change or production signing was performed.
- Issue #1 remains OPEN. Physical itel A70 profiling, live non-production Firebase, production identity/signing/governance, archive/vault adversarial gaps, complete dependency provenance and release shrink remain outstanding.

The current exact-head CI disposition is not fully green until Android run 52949931948 completes successfully. Earlier green runs for other SHAs are not substitutes.


## Superseding live checkpoint — 2026-12-31 (source SHA 6ced4c5)

- Live integration HEAD at this documentation refresh: 4a6249f7926e229f2ecc8ef355f6b185016a2ab5; main HEAD: ffe58302e0efd9139029c04d5ac4bb5ade87f076; compare: 490 ahead / 0 behind. Main is unchanged; open PR count is 0; Issue #1 is the sole open issue.
- Source/test SHA under current CI: 6ced4c56ec05465f2b39307038a44efdcef538a8. Later integration commits are documentation-only ledger/WORKLOG updates; Android push paths-ignore intentionally skips Markdown-only commits. Do not describe this as a CI run on documentation HEAD.
- Android run 52955197233: IN PROGRESS. Completed jobs/steps: unit/Robolectric 164 tests (0 failures/errors/skips; artifact 18325662488), lint PASS, debug APK assembly PASS, signing fail-closed guard PASS, Firestore emulator 5/5, API24 10/10 (job 163954345097), API25 10/10 (job 163954344666). API35 instrumented + Maestro remains in progress. Debug APK artifact 18326531742 is 32,177,123 bytes; debug only.
- Security run 52955197677: SUCCESS on exact source SHA 6ced4c5; Gitleaks full-history, MobSFScan, npm/Gradle lock reproducibility and OSV passed. OSV reports no issues found.
- Previous Android run 52952841863 on source SHA 6e29d90 had API24/25/35 instrumented 10/10 each; Maestro 4/5 passed. The sole failure was the nested Codex JS Sandbox horizontal selector. Screenshot/hierarchy evidence is artifact 18323999660. Explicit toolbar swipe correction is in test-only commit 6ced4c5; current Maestro result is pending.
- New FP-09 inventory: npm lock 646 packages, 645 license fields present, fuzzy@0.1.3 missing; Gradle lock 547 coordinates with no embedded license/source metadata. See docs/audits/FP-09-DEPENDENCY-LICENSE-PROVENANCE.md. FP-09 remains OPEN.
- FP-D01..FP-D10 are DONE_VERIFIED on their current-scope evidence; no implementation was repeated. FP-05 is DONE_VERIFIED. FP-06/07/08/09/10/11/12/13/14/15/16/17 remain OPEN. FP-18/19/20 remain BLOCKED_EXTERNAL.
- FP-18 has 10 user-supplied itel A70 screenshots catalogued in docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md; they document functional observations, not PSS/GC/jank/ANR/OOM/thermal/battery profiling. FP-19 live non-production Firebase and FP-20 production identity/signing/GitHub governance/distribution still lack owner-controlled evidence.
- Current Maestro journeys still lack an explicit airplane-mode network toggle and process-kill proof. After the current Android run completes, add the narrow offline/process-death journey; do not change app source unless a failing assertion proves a defect.
- No local Git clone, local Android SDK/emulator, physical device access, live Firebase non-production connector or production signing secret is available in this workspace. Remote GitHub content commits and Issue #1 comments are available. Branch protection read returned no authorized data; no settings were changed.
- No merge, PR creation, risk acceptance, force-push, history rewrite, branch/file deletion or production release was performed. Issue #1 remains OPEN.

This README/Stage3 checkpoint is a snapshot of the source validation SHA and live branch refs at the time stated above. Re-fetch live refs before any release decision.


## Superseding exact-source validation checkpoint — 2027-01-01

- Live integration HEAD at this docs refresh: `ac2e247516a1cca11bf8acd9891db394f7092e92`; main `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; 542 ahead / 0 behind, merge base main. Main unchanged; Issue #1 remains OPEN; no open PRs.
- Android CI run `53006703169`, attempt 2, completed SUCCESS on source/test SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`. Latest-attempt jobs all succeeded.
- Unit/Robolectric: 26 suites / 165 tests, 0 failures/errors/skips. API24 10/10; API25 retry 10/10; API35 10/10; Maestro 5/5. Lint, debug APK assembly, release-signing fail-closed guard, Firestore emulator, full-history Gitleaks, Kotlin/XML SAST, dependency-lock validation and OSV passed.
- API25 retry job `164134222391` and artifact `18348306374` were inspected. JUnit XML confirms 10 tests, 0 failures/errors/skips. The first attempt's emulator/ADB split-APK install failure is superseded by the successful retry; no assertion was weakened or bypassed.
- Debug APK artifact `18347775972`: 33,430,592 bytes; SHA-256 `4ef9a98ad83b02bef1a91062de198588cf0f6d8189afbe6c6a7832278068cfc7`. Consolidated QA artifact `18348406003`: 125 files, 5 screenshots, 1 APK. These are hosted CI/debug artifacts, not physical-device or production-release proof.
- Comparing tested source/test SHA to the live integration HEAD showed 10 commits ahead / 0 behind, with only `WORKLOG.md` and `docs/audits/LEDGER.md` changed after the tested source before this documentation sync. No application, test, workflow or dependency change occurred after the tested SHA.
- FP-02 and FP-03 are DONE-VERIFIED. FP-01 remains IN-PROGRESS for overall repository acceptance. FP-18 physical itel A70 telemetry, FP-19 live non-production Firebase and FP-20 production signing/governance remain BLOCKED-EXTERNAL; other OPEN audit gates remain in the canonical ledger. No merge/promotion to main.


## Superseding CI checkpoint — 2027-01-01 (FP-12 regression validation)

- Active branch: `integration/forprompt-comprehensive-audit`. Main remains unchanged; no promotion. Issue #1 remains OPEN.
- Latest test source commit: `077f81a86b9586279da403e17d8696c2908dadce`. Android CI run [53011767388](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53011767388) is still in progress at this checkpoint.
- Unit/Robolectric JUnit artifact `18347944839`: 26 suites, 167 tests, 0 failures/errors/skips. Includes passing DNS-rebinding-on-second-lookup and IPv4-mapped IPv6 loopback rejection tests. Production network policy was not changed.
- Lint, Firestore emulator, full-history Gitleaks, Kotlin/XML SAST, dependency-lock reproducibility and OSV completed SUCCESS. Debug APK assembly is in progress. API24/API25 instrumented tests remain in progress; API35/Maestro steps are pending.
- The latest branch HEAD is a documentation-only descendant of the tested source SHA; current comparison shows only WORKLOG and FP-12 audit/ledger documentation changed after the test commit. Exact final CI acceptance remains pending until all jobs conclude and reports are inspected.
- FP-02/FP-03 remain DONE-VERIFIED on prior green run `53006703169`. FP-12 is IN-PROGRESS: new unit tests pass, but API24/API25/API35 and overall run acceptance are not yet closed; NAT64/translation-range and redirect-chain gaps remain.
- Physical itel A70 telemetry, live non-production Firebase acceptance, release identity/signing/governance and the other open audit gates remain outstanding. Hosted CI does not prove these external gates.


## Superseding live validation checkpoint — 2027-01-01 (CI 53011767388)

- Live Git compare: integration 568 ahead / 0 behind main; merge base is main `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. The older branch counts and CI checkpoints in this document remain historical snapshots.
- Exact FP-12 test SHA `077f81a86b9586279da403e17d8696c2908dadce`: JUnit 167/167 PASS, including DNS rebinding and IPv4-mapped IPv6 loopback regressions. API35, API25, lint/build, signing guard, Firestore emulator, Maestro 5/5, Gitleaks, Kotlin/XML SAST, lock reproducibility and OSV passed on the exact-source run.
- API24 initial attempt failed during split-APK installation after ADB/emulator console failures and `ShellCommandUnresponsiveException`; no test assertion ran. This is classified as infrastructure failure. Retry job `164187888326` is running; API24 remains unaccepted until retry results and report are inspected.
- Run `53011767388` remains IN-PROGRESS; standalone Security run `53011767191` was cancelled, but security jobs embedded in the Android run passed. Do not report the whole workflow as green yet.
- FP-12 remains IN-PROGRESS for NAT64/translation-range and redirect-chain integration tests. FP-18/19/20 remain BLOCKED-EXTERNAL. FP-08 remains BLOCKED-EXTERNAL pending owner backup-policy decision. Other open gates are recorded in the canonical `docs/audits/LEDGER.md` and `WORKLOG.md`.
- No main promotion or history/branch/file deletion. Issue #1 remains OPEN.


## Superseding checkpoint — 2027-01-01 (API24 retry / FP-23)

- Android run `53011767388` completed SUCCESS. API24 retry job `164187888326` and downloaded report artifact `18355121257` were inspected; JUnit XML confirms 10 tests, 0 failures/errors/skips. Earlier in-progress API24 checkpoint above is historical and superseded.
- FP-23 deterministic bounded Brain relevance ranking has been implemented and committed on the integration branch. Current prompt is passed into Brain context assembly from unified forge, chat, web/game, storyboard, Codex and skill-pipeline entry points. Query/candidate/output bounds and untrusted-data framing remain enforced; regression tests cover relevance order, stable ties and no-token fallback.
- Exact-head Android CI `53035654075` and standalone Security workflow `53035654120` were triggered for FP-23. Android run remains IN-PROGRESS; standalone Security run was cancelled by workflow concurrency. The embedded security jobs in Android CI are the acceptance evidence; completed so far: Firestore emulator, Gitleaks and Kotlin/XML SAST. Unit/build, API24/25 and dependency lock jobs remain pending/in progress. FP-23 is not accepted until the Android workflow and artifacts are fully inspected.
- The four commits after FP-23 test SHA `d05e7302120e7674997cacb25e72a126eeddf9e0` change only README, WORKLOG and audit Markdown. No application, test, workflow or dependency path changed after the tested SHA.
- Main remains unchanged. Issue #1 remains OPEN; no PR, merge, release or branch deletion. Physical itel A70, live Firebase, owner backup-policy and production signing/governance gates remain external.


## 2027-01-01 — live main/integration selective reconciliation

### Exact refs and branch graph

- Main HEAD: 3ed01d844315117d5fc4e6a235235f9c00b4d14d.
- Integration source/test HEAD: 26d6260ace21cbe13de30c5760b080ec39e0fdfe; documentation HEAD before this update: ebb1a56635a5be584627fbc213e933ba7cddfed6.
- Merge base: ffe58302e0efd9139029c04d5ac4bb5ade87f076; integration is 590 ahead / 1 behind main at documentation HEAD. No merge, rebase, force-push or history rewrite.
- From the merge base, main changes 36 paths and integration changes 128 paths: 30 overlap, 6 main-only, 98 integration-only.

### Selective disposition

- Integrated safe main improvements on integration: BrainScreen sorting, clear-search, expandable entries, copy context/snippets and token estimates; a shared clipboard helper; API 33+ sensitive clipboard marking at both Brain copy call sites; two Robolectric clipboard tests; monochrome adaptive launcher metadata; and .gitignore patterns for .env.local, *.p12, and *.pfx.
- The six main-only paths intentionally not copied are OnDeviceDiagnosticEngine.kt, ApiKeyManager.kt, FullDiagnosticsCard.kt, DiagnosticsAndVaultHealthRobolectricTest.kt, app/src/main/res/values/colors.xml, and docs/audits/RECONCILIATION_LEDGER.md.
- OnDeviceDiagnosticEngine imports legacy EndpointPolicy, SnapshotReconciler and PendingDeleteEntity; integration instead uses RemoteEndpointPolicy, its current tombstone/Room contract and the existing OnDeviceDiagnostics exporter. A safe port requires adapting the diagnostic checks and adding tests against current APIs. ApiKeyManager depends on a vault-health summary not currently exposed by integration's SecureKeyStore; provider-specific key add/rotate/remove already exists in ProvidersScreen. FullDiagnosticsCard and its test depend on the unported engine. The duplicate reconciliation ledger would create a second source of truth. Emptying colors.xml was not justified by a complete resource-reference proof.
- Keep integration versions of security/sync/runtime overlaps. Integration uses markSyncedIfUnchanged and pending_deletions, while main uses markSyncedIfMatches and pending_deletes; do not combine without Room migration, race, replay and tombstone regression evidence.
- Main's AuthManager references missing R.string.default_web_client_id, observed as a main-branch CI compile failure. Integration's dynamic resource lookup is retained. Main's Firestore error logger includes account/path metadata; integration's redacted diagnostic output is retained. Integration also has stricter DNS guard and redirect behavior in RemoteEndpointPolicy, IntegrationsClient and GitHubRepoCloner than the main-side older policy.

### Exact-source CI

- Latest source/test SHA: 26d6260ace21cbe13de30c5760b080ec39e0fdfe.
- Android CI 53075005778: Firestore emulator, full-history Gitleaks and Kotlin/XML SAST completed SUCCESS. Unit/Robolectric, API24/API25 and dependency-lock/OSV jobs remain in progress at this checkpoint. No whole-workflow PASS claim.
- Security workflow 53075005749 is not accepted as a whole: Gitleaks passed, the lock job was cancelled by concurrency, and OSV was skipped. Use the embedded jobs in Android CI for exact-source acceptance.
- Earlier Android run 53074589118 tested parent source SHA 1e614ef506c2fc731a3b00513d47f716391b844d; it does not validate the later sensitive-clipboard call-site correction.
- Issue #1 remains OPEN; no open PRs. Main unchanged. No branch/file deletion, risk acceptance, production signing or promotion.


## 2027-01-01 — API25 instrumentation regression correction

- Android CI 53075005778 was partially green on source SHA 26d6260ace21cbe13de30c5760b080ec39e0fdfe: 172/172 unit/Robolectric tests, lint, debug APK assembly, signing fail-closed, Firestore emulator, Gitleaks, Kotlin/XML SAST, dependency lock reproducibility and OSV passed.
- API25 instrumented test job 164351298609 failed exactly one of ten tests. The failure is an outdated UI string assertion at ExampleInstrumentedTest.kt:91, expecting "Knowledge & Memory" while the updated Brain screen title is "Knowledge Base & Memory". JUnit artifact 18376270838 confirms 10 tests, 1 failure, 0 errors, 0 skipped.
- Corrected the expected title only; commit 556e9fd857f77f932718270487619a0cea4e3929. No production code or test coverage was removed.
- New exact-source Android CI 53075782061 and Security 53075782057 are pending/in progress. Parent run 53075005778 is not accepted as fully green; do not infer API24/API35/Maestro acceptance from unit/lint or earlier SHAs.


## Superseding exact-source verification — 2027-01-01

- Android CI [53075782061](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53075782061) completed SUCCESS for source/test SHA `556e9fd857f77f932718270487619a0cea4e3929`. Current docs HEAD `dba338465427fe606b797e2b840aa2faef8f57e5` differs only by documentation paths (README, WORKLOG, canonical LEDGER and this Stage 3 report); no source/test/workflow/dependency changes followed the validated SHA.
- JUnit: 27 suites, 172 tests, zero failures/errors/skips. Instrumentation: API24 10/10, API25 10/10, API35 10/10. Maestro: 5/5. Build/lint, Firestore emulator, Gitleaks, Kotlin/XML SAST, dependency locks and OSV all passed.
- QA evidence artifact `18377235035` contains 148 files, five screenshots, one debug APK and a SHA-256 manifest. Debug APK SHA-256: `affae03c253a28ef205decd3d0791fb8d26a0afc2888c5153f0dbc83c2cfb0ef`; it is not production signed.
- FP-21/22/23 and the safe selective FP-24 batch are verified. Six main-only files remain deferred because diagnostic/vault code references incompatible Room/sync/security contracts or duplicates canonical documentation. No unsafe copy/merge was attempted. Any adaptation of the diagnostic engine and vault-health surface requires owner approval before touching these boundaries.
- Physical itel A70 telemetry, live Firebase/Auth/App Check, backup policy, release identity/signing/governance and outstanding security/coverage tasks remain open. Main unchanged; Issue #1 OPEN; no production promotion.
