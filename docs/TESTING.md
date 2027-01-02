# Testing and verification

## Local verification commands

Run from the repository root:

```bash
# Toolchain
java -version
./gradlew --version

# Unit and Robolectric tests
./gradlew --no-daemon :app:testDebugUnitTest

# Android Lint
./gradlew --no-daemon :app:lintDebug

# Debug APK
./gradlew --no-daemon :app:assembleDebug
```

For a combined CI-style invocation:

```bash
./gradlew --no-daemon --stacktrace --continue \
  :app:verifyFirebaseAndroidConfiguration :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Firestore rules tests are Node-based and require the Firestore emulator plus the repository's test dependencies. Check the package manifest and emulator configuration before running them; JavaScript syntax validation alone is not a rules-test pass.

## GitHub Actions

The canonical Android workflow is [`.github/workflows/android.yml`](../.github/workflows/android.yml).

The workflow currently includes:
1. Repository probes for optional instrumented and Maestro suites.
2. JDK 21 and Android SDK setup.
3. Static secret/auth/DCL/network/body-read/null-safety and permission policy checks.
4. POSIX helper-script tests.
5. Firebase Android configuration materialization and validation.
6. Unit/Robolectric tests, Android Lint, and debug APK assembly.
7. Fail-closed release-signing verification.
8. Test, lint, and APK artifacts where applicable.
9. Conditional API 35 emulator/Maestro and API 24/25 compatibility jobs when the corresponding test assets exist.

A job that is skipped because no applicable tests were detected is not a passing execution of those tests. Always report PASS, FAIL, and SKIP separately.

### Maestro E2E Auth Gate note

The Google Sign-In Auth Gate is enabled at startup (`AuthScreen`, powered by Jetpack Credential Manager).
- `.maestro/00_auth_gate.yaml` verifies the unauthenticated entry screen (`auth_screen_root`, `auth_mode_sign_in`, `auth_mode_sign_up`, `google_sign_in_button`, and Log in ↔ Sign up mode switching) using `clearState: true`.
- `.maestro/01_navigation_and_hub.yaml` through `.maestro/05_codex_offline_project_save.yaml` test authenticated workspace screens and therefore require a pre-authenticated Google session on the emulator/device (do not add a production auth bypass).

## On-device diagnostics

Use Hub → Full On-Device Diagnostics to run the 22-check suite. Save the generated Markdown report for review. The report includes device/runtime details, check results, durations, and diagnostic summaries without API keys, emails, or user documents.

Interpret the result carefully:
- PASS confirms the individual checks completed according to their implemented assertions.
- WARN and FAIL require examining the detail and remediation fields.
- SKIP means a check did not execute.
- Firebase initialization, cloud authorization, and pending synchronization are separate signals.
- A local Room migration probe is not a test of every historical production database.
- A diagnostics PASS does not replace CI, emulator, Firebase E2E, or release signing tests.

## Evidence quality

For every reported validation, record:
- Exact commit SHA and branch.
- Exact command or workflow run URL.
- Toolchain/device/API details.
- Test totals, failures, errors, and skipped suites.
- Artifact links and checksums when relevant.
- Whether the test was local, CI, emulator, or physical-device.
- Any external service/configuration dependency.

Do not transfer test results from an earlier commit to a later commit without rerunning or establishing exact-head equivalence.

## Acceptance areas still requiring external validation

- Google sign-in and cloud authorization against the intended Firebase project.
- Firestore emulator rules tests and live non-production read/write/read-back.
- Pending sync replay and cross-device restore.
- API 24/25 and API 35 instrumented/Maestro flows where applicable.
- Physical low-RAM Android stability, memory, thermal, and long-duration behavior.
- Archive import failure/recovery matrix.
- Keystore lifecycle, restore, rotation, and key-loss behavior.
- Dependency vulnerability, SAST/SCA, license, and release signing review.

These are acceptance gates to verify; they must not be reported as failures unless an observed test demonstrates a failure.
