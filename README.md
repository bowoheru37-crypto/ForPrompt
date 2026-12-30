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

## Verified repository and CI status — current checkpoint (2026-12-30)

### Branch and issue state

- Production/default branch: `main` at `78fb3b56c879edf456d967cd83cebf7873793282` (unchanged).
- Active engineering branch: `integration/forprompt-comprehensive-audit` at `ba0a202951c4590695d87c7384d9b3ad5e9aae85`.
- Integration is **137 commits ahead / 0 behind** main; main is the merge base. There is no remaining main-only commit to reconcile.
- Only branches are `main` and `integration/forprompt-comprehensive-audit`; both currently report `protected=false`.
- Issue [#1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) is the only open issue and remains the master acceptance tracker. Issue #2 is closed. There are no open PRs; [PR #2](https://github.com/bowoheru37-crypto/ForPrompt/pull/2) merged main into integration only.
- No production promotion, force-push, history rewrite, branch deletion or file deletion occurred.

### CI evidence and current run

- [CI #126](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52730742959) passed on exact SHA `cf47854df2d4e419a1ca65542840e5e5f33a6600`: Android build, lint, unit/Robolectric, debug APK, release-signing fail-closed guard, API 35 instrumented tests, and Firestore rules emulator.
- CI #128 had a successful Firestore job but its Android job was cancelled by subsequent pushes; it is not a full pass. CI #129 and #130 were also superseded before a complete exact-head result.
- [CI #131](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52735429367) is the current exact-head run for `ba0a202...`; pending at this documentation snapshot. Count it as passed only when both jobs complete successfully.

### Changes in the current audit pass

- `RemoteEndpointPolicy.kt` now rejects reserved local DNS zone apexes as well as subdomains for `local`, `internal`, `home.arpa`, `lan`, and `localdomain`.
- `RemoteEndpointPolicyTest.kt` adds HTTPS URL and DNS lookup regression cases for those zone apexes and their subdomains.
- `.github/workflows/android-ci.yml` skips Markdown-only pushes and pull requests; mixed source/documentation changes still run the full Android and Firestore workflow.
- Canonical tracking remains in [WORKLOG.md](WORKLOG.md), [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1), and the [Stage 3 audit ledger](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md).

### Remaining acceptance gates

Physical itel A70-class RAM/GC, frame pacing and thermal/battery profiling; API 24/25 compatibility and complete Maestro flows; configured non-production Firebase Auth/App Check/Firestore end-to-end tests and account-switch teardown; full endpoint/metadata/DNS and archive-import adversarial matrix; keystore restore/rotation/key-loss coverage; OSV/SCA, Kotlin/Android SAST, secret/license/provenance review; final dead-code/dependency/documentation-drift audit; production application identity, signed release and branch protection/required checks.

**Promotion rule:** keep Issue #1 open and do not merge integration into `main` until each mandatory gate has reproducible evidence, exact-head CI is green, residual risks are accepted, and production promotion is explicitly authorized. Hosted emulator results do not replace physical-device or live Firebase validation.
