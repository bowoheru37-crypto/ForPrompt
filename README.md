# Forge Studio

Forge Studio is an Android application for AI-assisted project creation and workspace management. The current codebase uses Jetpack Compose, Kotlin, Firebase (Auth, App Check, Firestore, AI Logic), Room, DataStore, and device-local encrypted storage for optional provider credentials.

## Repository layout

- `app/` — Android application module, UI, ViewModel, repositories, integrations, and Android resources.
- `app/src/main/assets/visual_lexicon_v2.json` — bundled Visual Lexicon data.
- `app/src/test/` — local JVM and Robolectric tests, including offline-first snapshot reconciliation regression coverage.
- `app/src/androidTest/` — Android instrumentation tests.
- `firestore.rules` and `firestore.test.js` — Firestore security rules and emulator-based rules tests.
- `docs/audits/STAGE_1_2_REPOSITORY_ARCHITECTURE_AUDIT.md` — repository inventory, architecture map, dependency baseline, and static audit findings.

## Build requirements

- JDK 17 or the JDK version required by the configured Android Gradle Plugin.
- Gradle 9.3.1.
- Android SDK Platform 37 (compile SDK) and an Android SDK installation.
- Android SDK Build Tools installed by the Android Gradle Plugin as needed.

The repository tracks `gradlew`, `gradlew.bat`, and `gradle/wrapper/gradle-wrapper.jar`. Use the checked-in wrapper so local development and CI use the same Gradle 9.3.1 distribution.

## Build and test

Use the checked-in Gradle 9.3.1 Wrapper so local development and CI use the same verified distribution:

```bash
./gradlew --no-daemon --version
./gradlew --no-daemon :app:testDebugUnitTest
./gradlew --no-daemon :app:lintDebug
./gradlew --no-daemon :app:assembleDebug
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

On Windows, use `gradlew.bat` with the same task arguments. Android instrumentation requires an emulator or physical device.

Firestore rules tests use the committed npm lockfile and the emulator configuration in `firebase.json`. Run locally with Node.js 24 and JDK 25:

```bash
npm ci --no-audit --no-fund
npm run test:rules
```

The test project is the local demo project `demo-forprompt`; no production Firebase credentials or network services are used. Release builds require externally supplied `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`; `KEY_ALIAS` is optional and defaults to `upload`. The build fails closed when release signing is not configured. No signing keystore or password is stored in the repository.

## Firebase configuration

No production `google-services.json` is committed. Supply a Firebase configuration file through a trusted local or CI provisioning process when a runtime Firebase project is required. Never commit service-account credentials, production secrets, provider API keys, keystores, or signing passwords.

The `.env.example` file intentionally contains no secrets. Optional third-party provider keys are entered in the app and stored in the Android Keystore-backed local vault; they are not intended to be synchronized to Firestore.

## Security and data handling

- Firestore rules enforce authenticated user ownership and validate document schemas.
- Optional provider credentials are encrypted with Android Keystore AES-GCM and stored in app-private SharedPreferences.
- Android Auto Backup and device-transfer rules explicitly exclude the provider key vault because its ciphertext depends on a device-bound Keystore key.
- Firestore snapshot reconciliation replaces only cloud-synced rows inside Room transactions and preserves pending local edits, including when a remote collection becomes empty.
- Room v3 uses owner-scoped composite cache identities and persists owner-scoped deletion tombstones and migrates v1 databases without destructive fallback. Cloud delete intents replay only for the matching authenticated UID; chat clears are server-only and timestamp-bounded.
- Local Ollama uses a dedicated no-redirect HTTP client restricted to `http://localhost:11434/v1`; Android cleartext is denied for every other destination.
- Room destructive migration fallback is disabled. Any future schema version change must include and test an explicit data-preserving migration before release.
- JKS and generic keystore files are ignored by Git.
- Do not disable TLS verification or bypass the Firestore ownership checks to work around integration failures.

## Verified repository and CI status — 2026-12-30

### Branch and issue state
- Production/default branch: `main` at `78fb3b56c879edf456d967cd83cebf7873793282` (unchanged).
- Active engineering branch: `integration/forprompt-comprehensive-audit`.
- Source-validation SHA: `0862a357a7873c439a7526b5328fd14c3c114951`.
- Integration remains ahead of main with **0 commits behind**; the current ahead count is tracked in issue #1 to avoid a stale volatile count in this document. Main remains the merge base and has not been modified.
- Branch inventory: `main` and `integration/forprompt-comprehensive-audit`.
- Issue [#1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) is the only open issue and remains the master acceptance tracker.
- No open pull requests. PR [#2](https://github.com/bowoheru37-crypto/ForPrompt/pull/2) merged main into integration only; it did not promote integration to main.
- No merge or production promotion was performed.

### Latest full code validation
- [Android CI #114](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52661383565) passed on exact source SHA `0862a357a7873c439a7526b5328fd14c3c114951`.
- Android: static secret/permission policy, unit/Robolectric, lint, ephemeral debug keystore, debug APK, release-signing fail-closed guard, artifact upload, and API 35 instrumented tests all passed.
- Firestore: locked test-tool install and Firestore security rules emulator tests passed.
- This proves the workflow at the listed SHA; it is not physical itel A70 or configured live-Firebase E2E evidence.
- Documentation refresh commit `f3e0885c…` passed exact-head CI #115 (both Android and Firestore jobs).
- Security-test commit `cabc291a3d2d1ec36dad460f8fa5176262dd5a4f` adds five DNS regression tests: mixed public/private DNS answers, empty answers, additional IPv4 special-purpose ranges, IPv6 ULA/6to4 transition ranges, and localhost suffix/trailing-dot variants.
- CI #116 (`52710413561`) is running on the security-test commit. Current branch HEAD is `2362e4e4…`, a subsequent documentation refresh; a fresh exact-head CI is required for the current HEAD.

### Implemented during this audit refresh
- Room DAO compare-and-mark transactions protect all five cached entity families from stale upload snapshots overwriting concurrent local edits.
- All eight direct save/toggle completion paths use the same guard.
- Firestore outbox replay uses transactional create-or-update with update maps that preserve immutable `createdAt` and `userId`.
- Manual sync flushes deletion tombstones and reports deletions that remain queued.
- Authorized active workspaces retry pending sync when Android reports a validated default network; automatic and manual requests share one job.
- One `ForgeViewModel.onCleared()` cancels sync work, unregisters the network callback, and releases the audio engine.
- Regression coverage includes five-family compare-and-mark, validated-network predicate, Firestore update/immutable timestamp rules, and the five additional DNS edge-case tests (CI #116 pending).

### Clone download network hardening
- The GitHub archive downloader now uses the shared guarded DNS policy for both initial and redirected hosts and disables HTTPS-to-HTTP redirect following while retaining HTTPS redirects required by GitHub's archive delivery.
- A regression test verifies the clone client rejects a private DNS answer and does not follow TLS downgrade redirects. The change is awaiting exact-head CI #122 after correcting the DNS test seam identified by CI #121.

### CI correction history
- CI #112 failed at test-source compilation because the Android test SDK did not expose `NetworkCapabilities.Builder`; no production source compile failure was reported.
- The test was rewritten to exercise the boolean capability predicate without that unsupported Builder, and the complete exact-head CI #114 passed.
- CI #113 was cancelled by a subsequent commit; it is not counted as a pass.

### Consolidated architecture and tree notes
- `RemoteEndpointPolicy.kt` is the canonical remote endpoint/DNS policy; the former `EndpointPolicy.kt` responsibility was consolidated. Adversarial DNS, IPv4/IPv6, redirect and metadata-endpoint acceptance is still open.
- `ForgeRepository.kt` owns snapshot reconciliation previously held in `SnapshotReconciler.kt`. End-to-end conflict, empty snapshot, tombstone and all-five-family coverage remains open.
- Two identical Visual Lexicon Markdown assets remain retained pending a conclusive reference/provenance review; the stale-header TypeScript-text asset also remains until its use is proven absent. No files were deleted just based on similar names.
- [WORKLOG.md](WORKLOG.md) is the concise execution index; the [Stage 3 audit ledger](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) holds the detailed evidence and historical record.

### Remaining acceptance gates
- Physical itel A70-class profiling: cold/warm startup, RAM/GC, jank, thermal/battery, low storage, process death/lifecycle and accessibility.
- API 24/25 compatibility and complete Maestro critical journeys.
- Configured non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown and offline/replay journeys.
- Full adversarial endpoint matrix (DNS rebinding/mixed answers, IPv4/IPv6 special ranges, redirects and metadata services); mixed-answer, empty-answer and special-range tests are added, but full IANA registry and live-network acceptance remain open.
- ZIP bomb, disk-full, rollback, interrupted and concurrent import/export matrix.
- Vault restore/rotation/deletion failure coverage; OSV/SCA, Kotlin/Android SAST, complete secret scanning, license/provenance review.
- Final dead-code/duplicate responsibility/dependency/doc drift audit; production identity, signed release and branch protection/required checks.
- Branch-protection details were not readable through the connected GitHub permission (403); no repository settings were changed. Both branch metadata checks reported `protected=false`.

CI #119 passed on exact HEAD `fb6cb7300722095180c16bd9a8a359dbc69ccf2e`, including the five new DNS tests. CI #121 exposed a regression-test setup error: the fake DNS was injected after, rather than before, the guarded-DNS wrapper. The factory/test seam is corrected so every injected system DNS is wrapped by the production guard; CI #122 will verify the corrected snapshot.

Emulator success is not physical-device proof. No zero-defect, complete-security or 100% completion claim is made. Keep issue #1 open until mandatory evidence is complete or residual risks are explicitly accepted.


Latest correction commit: `13c7b19c857502b251c8fd88c161f24d40ff750c`. CI #122 is the required exact-head validation; CI #121's single test failure remains in the history and is not counted as a pass.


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
