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

The Android CI workflow runs these three Gradle tasks on pushes to this integration branch and on pull requests. CI evidence is authoritative only after a run completes successfully on the exact commit being evaluated.

Instrumented tests require an Android emulator or device:

```bash
gradle :app:connectedDebugAndroidTest
```

Firestore rules tests require Node.js, the Firebase CLI, and the Firestore emulator. The current rules test file uses Node's built-in test runner and `@firebase/rules-unit-testing`; dependency pinning and a reproducible emulator command are still pending.

## Firebase configuration

No production `google-services.json` is committed. Supply a Firebase configuration file through a trusted local or CI provisioning process when a runtime Firebase project is required. Never commit service-account credentials, production secrets, provider API keys, keystores, or signing passwords.

The `.env.example` file intentionally contains no secrets. Optional third-party provider keys are entered in the app and stored in the Android Keystore-backed local vault; they are not intended to be synchronized to Firestore.

## Security and data handling

- Firestore rules enforce authenticated user ownership and validate document schemas.
- Optional provider credentials are encrypted with Android Keystore AES-GCM and stored in app-private SharedPreferences.
- Android Auto Backup and device-transfer rules explicitly exclude the provider key vault because its ciphertext depends on a device-bound Keystore key.
- Firestore snapshot reconciliation replaces only cloud-synced rows inside Room transactions and preserves pending local edits, including when a remote collection becomes empty.
- Room destructive migration fallback is disabled. Any future schema version change must include and test an explicit data-preserving migration before release.
- JKS and generic keystore files are ignored by Git.
- Do not disable TLS verification or bypass the Firestore ownership checks to work around integration failures.

## Current validation limits

The project is undergoing staged audit and stabilization on `integration/forprompt-comprehensive-audit`. A static inventory and architecture audit is recorded in the audit document. Build, emulator, security regression, and low-memory device acceptance must be established by actual CI/device runs; source presence alone is not proof that a feature works. Robolectric smoke tests target API 35 on JDK 17; newer Android SDKs may require a newer JDK and matching Robolectric release.
