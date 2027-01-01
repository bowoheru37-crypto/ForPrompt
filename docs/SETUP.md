# Setup and development environment

## Requirements

- JDK 21 for the current Android CI/Robolectric toolchain.
- Android SDK Platform 37 and Build Tools 37.0.0.
- Android Gradle Plugin and Kotlin versions declared in the repository's Gradle version catalog.
- Android Studio compatible with the checked-in Gradle Wrapper, or command-line Gradle Wrapper use.
- Git; Android SDK environment variables configured for command-line builds.

Use the checked-in Gradle Wrapper. Do not replace it with an arbitrary globally installed Gradle version.

## Clone

```bash
git clone https://github.com/bowoheru37-crypto/ForPrompt.git
cd ForPrompt
```

## Build and test

```bash
./gradlew --version
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

The debug APK is normally written below `app/build/outputs/apk/debug/`. Do not distribute a debug APK as a production release.

## Firebase configuration and cloud access

1. Create or select the intended Firebase project.
2. Register the Android app using the exact application ID configured in `app/build.gradle.kts`.
3. Download the matching `google-services.json` and place it at `app/google-services.json` for a local Firebase-enabled build.
4. Configure Firebase Authentication and the Google sign-in provider as required by the current app flow.
5. Configure the intended Firestore database and deploy the repository's `firestore.rules` to that database.
6. Configure App Check according to the app's debug/release environment.
7. Confirm Firebase AI Logic model availability and project quotas if using AI model calls.

Cloud access is gated by authenticated authorization. The current app also has a local guest workspace. Do not assume that successful Firebase initialization automatically signs in a user or synchronizes local guest records.

### GitHub Actions secret

The Android workflow reads `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` from GitHub Actions secrets. To encode a local file:

Linux:
```bash
base64 -w 0 app/google-services.json
```

macOS:
```bash
base64 < app/google-services.json | tr -d '\n'
```

PowerShell:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("app/google-services.json"))
```

Copy the resulting value directly into the repository's Actions secret settings. Do not paste the encoded value into source files, issues, pull requests, logs, or chat. Base64 is encoding, not encryption.

The workflow's Firebase helper validates and materializes the file. A fork-safe stub path, if enabled by workflow policy, is only a CI build aid and does not provide live Firebase credentials.

## Optional third-party provider keys

Optional provider keys can be configured through the app's provider management UI. They are stored in the encrypted local vault. Do not place keys in Kotlin source, Gradle files, README, screenshots, or committed `.env` files.

The checked-in `.env.example` is intentionally minimal. Do not invent environment variable names that are not consumed by the application or workflow.

## Release signing

Release signing reads credentials from environment variables:
- `KEYSTORE_PATH` (defaults to `my-upload-key.jks` under the configured root directory).
- `STORE_PASSWORD`.
- `KEY_PASSWORD`.
- Key alias is currently `upload`.

The Gradle configuration intentionally fails closed for release assemble/bundle tasks if the keystore or required passwords are missing. Never commit a keystore or its passwords. Debug signing is separate from release signing.

## Troubleshooting

| Symptom | Checks |
|---|---|
| Firebase config missing | Confirm the JSON matches the Android application ID and is located at `app/google-services.json`. |
| CI uses offline/stub Firebase mode | Inspect the workflow's Firebase config step and repository secret presence; never print the secret. |
| Google sign-in returns to guest mode | Check provider enablement, authorized domains/client IDs, Credential Manager configuration, and cloud authorization state. |
| Local data exists but cloud does not | Confirm a real authenticated UID, network connectivity, Firestore rules, pending operation status, and read-back from the intended database. |
| Gradle/Robolectric JVM error | Use JDK 21 for the current CI test configuration. |
| Release build is rejected | Configure the intended keystore and required environment variables securely. |
| Low storage or memory | Reduce workload size, close background apps, and inspect the in-app diagnostics report. |

Do not resolve a Firebase or signing issue by hardcoding secrets or weakening the security guard.
