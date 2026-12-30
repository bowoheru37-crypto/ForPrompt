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

## Current validation limits

Latest verified exact-head validation: Android CI run [#68](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52591236012) passed on commit `a8c21e5039c81db3ec2fec7612b7c726cabd912c`. Both jobs passed: Android build/unit-Robolectric/lint/debug APK/release-signing guard/API 35 instrumented tests, and Firestore security-rules emulator tests. Earlier runs #66 and #67 also passed on their recorded exact commits. Any subsequent source or documentation commit requires a new exact-head CI result before merge. Emulator success is not physical-device acceptance: startup, memory, thermal, battery, jank, process-death recovery, and accessibility still require a real low-memory Android device in the itel A70 class.

## Latest verified integration status — 2026-12-30 07:17 +0700

- Working branch: `integration/forprompt-comprehensive-audit`, latest verified HEAD `90a43557cba3a380b0ca7ad02d67ed4020a5efe3`.
- `main` remains unchanged at `78fb3b56c879edf456d967cd83cebf7873793282`; integration is 101 commits ahead and 0 behind main.
- Android CI [run #95](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52633363741) passed on the exact integration HEAD. Android unit/Robolectric, lint, debug APK, fail-closed signing guard, API 35 instrumentation, static secret/permission policy and Firestore rules emulator jobs all passed.
- PR [#2](https://github.com/bowoheru37-crypto/ForPrompt/pull/2) is merged main→integration, not a production promotion. No PR is currently open.
- Issue [#1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) remains open. Physical itel A70-class, API 24/25, configured Firebase E2E, broader account/offline replay, adversarial network/import, supply-chain and release acceptance remain outstanding.
- The latest workspace lifecycle change scopes a ViewModelStore to each workspace and clears it on disposal; dedicated unit tests and exact-head CI #95 pass.
- See the [Stage 3 audit ledger](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) for the full evidence, historical CI record and remaining acceptance matrix. Emulator results are not physical-device proof.


## Current verified status — 2026-12-30 (CI #96)

- Working branch: `integration/forprompt-comprehensive-audit`; at the start of this refresh its HEAD was `c3cbdadbd4be87f73d4efe7f15b41699b661ba94`.
- `main` remains unchanged at `78fb3b56c879edf456d967cd83cebf7873793282`; integration is 103 commits ahead and 0 behind.
- Android CI [run #96](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52644484617) succeeded on exact SHA `c3cbdad`. Both Android and Firestore jobs, including unit/Robolectric, lint, APK assembly, release signing guard, API 35 instrumentation, static policy and Firestore rules emulator, passed.
- PR #2 is merged main→integration only. No open PRs. Issue #1 remains the sole open issue.
- The old root `WORKLOG.md` was absent on integration despite existing on main; it contained stale status assertions. A concise canonical worklog is being restored, while the detailed evidence and historical ledger remain in the Stage 3 audit document and Git history.
- Removed `EndpointPolicy.kt` and `SnapshotReconciler.kt` responsibilities are consolidated in `RemoteEndpointPolicy.kt` and `ForgeRepository.kt` respectively. Their full adversarial and end-to-end acceptance remains open.
- Physical itel A70-class, API 24/25, configured Firebase E2E, broader account/offline replay, adversarial network/import, supply-chain and release acceptance remain outstanding. Emulator success is not physical-device proof.
- Any commit after #96 requires fresh exact-head CI. See [Stage 3 audit ledger](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) and [WORKLOG.md](WORKLOG.md).
