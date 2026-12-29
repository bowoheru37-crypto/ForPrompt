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

The repository currently records the Gradle distribution URL in `gradle/wrapper/gradle-wrapper.properties`, but does **not** track the Gradle wrapper scripts or wrapper JAR. Until the wrapper is restored and verified, install Gradle 9.3.1 and invoke `gradle` directly.

## Build and test

From the repository root:

```bash
gradle --version
gradle :app:testDebugUnitTest
gradle :app:lintDebug
gradle :app:assembleDebug
```

The Android CI workflow runs JVM/Robolectric tests, Android lint, debug APK assembly, and API 35 Android instrumentation tests. A separate job runs Firestore security rules against the local emulator. CI evidence is authoritative only after every required job completes successfully on the exact commit being evaluated.

Instrumented tests require an Android emulator or device:

```bash
gradle :app:connectedDebugAndroidTest
```

Firestore rules tests use the direct dependency versions pinned in `package.json` and the emulator configuration in `firebase.json`. Run locally with Node.js 24 and JDK 25:

```bash
npm install
npm run test:rules
```

The test project is the local demo project `demo-forprompt`; no production Firebase credentials or network services are used. Direct npm dependencies are pinned; a committed npm lockfile remains an acceptance improvement for fully frozen transitive dependencies.

## Firebase configuration

No production `google-services.json` is committed. Supply a Firebase configuration file through a trusted local or CI provisioning process when a runtime Firebase project is required. Never commit service-account credentials, production secrets, provider API keys, keystores, or signing passwords.

The `.env.example` file intentionally contains no secrets. Optional third-party provider keys are entered in the app and stored in the Android Keystore-backed local vault; they are not intended to be synchronized to Firestore.

## Security and data handling

- Firestore rules enforce authenticated user ownership and validate document schemas.
- Optional provider credentials are encrypted with Android Keystore AES-GCM and stored in app-private SharedPreferences.
- Android Auto Backup and device-transfer rules explicitly exclude the provider key vault because its ciphertext depends on a device-bound Keystore key.
- Firestore snapshot reconciliation replaces only cloud-synced rows inside Room transactions and preserves pending local edits, including when a remote collection becomes empty.
- Room v2 persists owner-scoped deletion tombstones and migrates v1 databases without destructive fallback. Cloud delete intents replay only for the matching authenticated UID; chat clears are server-only and timestamp-bounded.
- Local Ollama uses a dedicated no-redirect HTTP client restricted to `http://localhost:11434/v1`; Android cleartext is denied for every other destination.
- Room destructive migration fallback is disabled. Any future schema version change must include and test an explicit data-preserving migration before release.
- JKS and generic keystore files are ignored by Git.
- Do not disable TLS verification or bypass the Firestore ownership checks to work around integration failures.

## Current validation limits

The project is undergoing staged audit and stabilization on `integration/forprompt-comprehensive-audit`. A static inventory and architecture audit is recorded in the audit document. Build, emulator, security regression, and low-memory device acceptance must be established by actual CI/device runs; source presence alone is not proof that a feature works. Robolectric smoke tests target API 35 on JDK 17; newer Android SDKs may require a newer JDK and matching Robolectric release.

## Reproducible build and test commands

The repository includes the Gradle 9.3.1 Wrapper. Use the wrapper so local development and CI run the same Gradle distribution:

```sh
./gradlew --no-daemon :app:testDebugUnitTest
./gradlew --no-daemon :app:lintDebug
./gradlew --no-daemon :app:assembleDebug
```

On Windows, use `gradlew.bat` with the same task arguments.

Firestore rules tests use the committed npm lockfile:

```sh
npm ci --no-audit --no-fund
npm run test:rules
```

Release builds require externally supplied `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`; `KEY_ALIAS` is optional and defaults to `upload`. No signing keystore or password is stored in the repository.
