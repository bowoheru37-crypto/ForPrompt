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


## Latest verified integration status — 2026-12-30

- Working branch: `integration/forprompt-comprehensive-audit` at `06189516127c9d971aff2b8043ae4f400a738207`.
- Android CI [run #78](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52608704638) passed on that exact SHA. Android unit/Robolectric, lint, debug APK, fail-closed release-signing guard, API 35 instrumentation, and Firestore security-rules emulator tests all passed.
- Reconciliation PR [#2](https://github.com/bowoheru37-crypto/ForPrompt/pull/2) merged **main into integration** with merge commit `df7b658f9f04df207eedade34c9550e060cfaeaf`. Integration is 84 commits ahead and 0 behind main; main remains at `78fb3b56c879edf456d967cd83cebf7873793282`. This does not promote integration to production.
- Issue [#1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) remains open. Physical itel A70-class acceptance, adversarial security/data-integrity coverage, configured Firebase end-to-end, supply-chain scans and final release/tree review remain incomplete.
- See [Stage 3 audit ledger](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) for exact evidence, prior run history, residual risks and acceptance criteria. Every later commit requires exact-head validation; emulator success is not physical-device proof.
