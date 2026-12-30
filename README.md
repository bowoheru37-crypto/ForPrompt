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
- Default branch: `main` at `78fb3b56c879edf456d967cd83cebf7873793282` (unchanged).
- Active work branch: `integration/forprompt-comprehensive-audit`, ahead / 0 behind main at the latest comparison.
- Branches: `main` and `integration/forprompt-comprehensive-audit` only.
- Issue [#1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) remains the only open issue and is the master acceptance tracker.
- No open PRs. PR [#2](https://github.com/bowoheru37-crypto/ForPrompt/pull/2) merged main into integration only; it did not promote integration to main.

### Latest CI evidence
- [CI #96](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52644484617) passed on exact SHA `c3cbdadbd4be87f73d4efe7f15b41699b661ba94`. Both Android and Firestore jobs and all steps passed, including unit/Robolectric, lint, debug APK, fail-closed signing guard, API 35 instrumentation, static secret/permission policy and Firestore rules emulator tests.
- CI #97 was cancelled by subsequent pushes while its Android unit/Robolectric step was running; its Firestore job had passed. It does not validate the later documentation commits. The latest branch push triggers a fresh exact-head CI run; accept the updated documentation tree only after that run passes both jobs.

### Architecture and tree notes
- `RemoteEndpointPolicy.kt` is the canonical remote endpoint/DNS policy; it replaced the former `EndpointPolicy.kt`. Adversarial DNS, IPv4/IPv6, redirect and metadata-endpoint acceptance remains open.
- `ForgeRepository.kt` now owns snapshot reconciliation previously in `SnapshotReconciler.kt`. End-to-end conflict, empty snapshot, tombstone and all-five-entity coverage remains open.
- Focused tests replaced older broad sync test files. Test acceptance is based on behavior, not matching filenames.
- Root [WORKLOG.md](WORKLOG.md) is the concise operational index; [Stage 3 audit ledger](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) is the detailed evidence/history and acceptance matrix.

### Remaining acceptance
- Physical itel A70-class profiling: startup, memory/GC, jank, thermal/battery, low storage, lifecycle/process death and accessibility.
- API 24/25 compatibility and complete Maestro critical journeys.
- Configured non-production Firebase Auth/App Check/Firestore end-to-end and offline/missing-config behavior.
- Cross-account listener teardown and offline conflict/replay across all five synced entity families.
- Adversarial endpoint/DNS and archive/import matrices, including IPv4/IPv6 special ranges, redirects, metadata endpoints, ZIP bombs, disk-full, rollback and concurrency.
- Vault restore/rotation/deletion failure coverage; OSV/SCA, Kotlin/Android SAST, full secret scanning, license and provenance review.
- Final dead-code/duplicate-responsibility/dependency/doc-drift audit, production identity confirmation and signed release with protected external secrets.
- Confirm main branch protection and required-check policy before production promotion.

Emulator success is not physical-device proof. No zero-defect, complete-security or 100% completion claim is made. Keep issue #1 open until all mandatory criteria are evidenced or residual risks are explicitly accepted.
