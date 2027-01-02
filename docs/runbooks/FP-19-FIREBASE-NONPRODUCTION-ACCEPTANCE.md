# FP-19 — Firebase non-production acceptance runbook

Status: BLOCKED_EXTERNAL until a real non-production Firebase project and operator evidence are available.
Scope: Google Sign-In, App Check, Firestore rules, account isolation, offline replay and conflict recovery for all five synchronized entity families.

## Preconditions
- Owner/Firebase administrator identifies a dedicated non-production project and approved test application identity.
- Confirm project ID, enabled Auth provider, App Check provider/enforcement mode, Firestore rules revision and live-vs-emulator target.
- Use two independent test accounts (A and B) and disposable test records. Record exact app SHA, APK SHA-256, Firebase project ID and rules revision.
- Use a test-only App Check debug token via secure local CI/operator secret storage. Remove/revoke it after the run.
- Never paste service-account keys, private keys, refresh tokens or App Check debug tokens into GitHub, issue comments or this report.

## Procedure
1. Test Google Sign-In success, cancellation, invalid/expired credential and sign-out. Confirm UI/session state follows the actual Firebase user.
2. Test App Check configured and missing-config paths. Missing configuration must fail closed or produce documented safe local-only behavior; it must not silently disable production enforcement.
3. Verify Firestore rules deny unauthenticated access and cross-account reads/writes. Account A must not read or mutate B's documents, and vice versa.
4. With A signed in, create/update/delete a record in each of five entity families: projects, messages, brain items, connectors and deploy records. Confirm server state and immutable userId/createdAt fields are preserved.
5. Go offline, make create/update/delete changes, force-stop/relaunch, reconnect and invoke Sync Now. Verify pending updates replay exactly once and deletion tombstones flush without resurrection.
6. Switch A -> B -> A while listeners and pending work exist. Verify old listeners/jobs are cancelled, no A data is shown to B, and B's writes use B's UID.
7. Exercise concurrent remote/local edits and server rejection. Verify deterministic conflict handling, bounded retry, visible failure state and recovery without data loss or duplicate records.
8. Remove Firebase config in a disposable build and verify documented safe local-only behavior with no crash, leaked credentials or infinite retry.

## Acceptance criteria
- 0 cross-account reads, writes, UI exposure or stale listener emissions.
- 0 unauthenticated or invalid-App-Check protected writes accepted by Firestore.
- All five entity families pass create/update/delete, offline replay and conflict/recovery cases.
- No deleted item is resurrected after tombstone replay; no acknowledged local edit is lost.
- Exactly one active sync job per ViewModel; old account listeners and callbacks are torn down on account switch/clear.
- Missing-config behavior is bounded, explicit and crash-free.
- Capture Firestore rules test results separately; emulator PASS alone does not satisfy live-project acceptance.

## Required evidence
Attach redacted Auth event/result screenshots, App Check request/metrics, Firestore rules revision and denied/allowed request evidence, per-entity before/after document snapshots, account-switch listener traces, offline queue/replay logs, conflict/recovery logs, exact source/APK SHA-256 and timestamps. Never attach credentials or personal production data.

## Result recording
Record each case, project ID, app identity, source SHA, APK SHA-256, rules revision, timestamps, outcome and artifact hashes in Issue #1. Keep FP-19 BLOCKED_EXTERNAL until Firebase administrator and reviewer confirm the complete live non-production evidence.

## Android configuration and build gate (2027-01-01)

- Canonical Android application ID on both `main` and the integration branch is `com.aistudio.forgestudio.kvrpzx`; keep it unchanged to preserve install/update identity.
- The Firebase Android config must contain a `client[].client_info.android_client_info.package_name` entry that exactly equals that application ID. Do not edit package names inside a downloaded JSON file.
- `app/build.gradle.kts` exposes `:app:verifyFirebaseAndroidConfiguration`: an absent file is explicitly treated as local/offline-only; a present file must be valid JSON, include a project ID, and contain the exact Android client.
- `:app:verifyFirebaseReleaseConfiguration` requires `app/google-services.json` and an exact matching Android client. `preReleaseBuild` depends on this gate, so a release cannot silently ship without Firebase configuration.
- The Google Services plugin retains WARN for optional debug builds. This is intentional: CI and local-only debug builds remain usable without a project, but the UI must report cloud services as unavailable. A mismatched supplied file fails validation rather than being treated as a network issue.
- Supply the unmodified Firebase file only through an approved private/ephemeral build path. Do not commit it, place it in public artifacts, or put API keys, service-account credentials or App Check debug tokens in source, logs or issue comments.
- The supplied operator file was found to register `com.aistudio.apkbuilder.xkvmpt` and `com.aistudio.mungilengine.kxqmzv`, not the Forge Studio application ID. It is therefore not a valid Forge Studio config. The file's project ID must also be explicitly approved by the owner; do not infer project ownership from the JSON.
- CI/source validation does not prove live Firebase connectivity. Live Auth, App Check, AI Logic and Firestore acceptance remains BLOCKED_EXTERNAL until a matching approved config is installed and tested on the physical device.

## Newly supplied matching Firebase project — 2027-01-01

- A newly supplied `google-services.json` was parsed and its SHA-256 verified locally as `2b9ad041787754725c4761961eb41fe02aaadcf9e70d3234ec12d5d2c1ae0dc7`.
- Project ID: `gen-lang-client-0656506304`; project number: `137942416157`.
- Android client package: `com.aistudio.forgestudio.kvrpzx`, matching the repository application ID exactly. This supersedes the earlier mismatched candidate; do not use the earlier file.
- The supplied file is not committed. To enable CI builds, add a GitHub Actions repository secret named `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` containing the base64 encoding of the unmodified JSON file. The workflow materializes it only on the runner, applies mode 0600, and runs the Gradle package validator. Do not put the JSON or its contents in issues, logs, artifacts, or source control.
- The connected GitHub integration does not expose repository-secret write access. The secret must be created by an authorized repository administrator in GitHub Settings → Secrets and variables → Actions. This is an external operator action.
- Firebase project identity and Android package match are verified; live service enablement, API restrictions, SHA-1/SHA-256 signing certificate registration, OAuth consent, App Check, AI Logic, Firestore and Storage are not proven by JSON validation alone.
- CI currently creates an ephemeral debug keystore. Google Sign-In acceptance requires registering the SHA-1/SHA-256 of the exact installed APK signing certificate in this Firebase Android app, or using a controlled stable debug signing key. Never register an assumed fingerprint.

## Branch reconciliation note — 2027-01-02 (`main` `e9b7b93cc9`)

- The earlier section above describing `:app:verifyFirebaseReleaseConfiguration` and optional-absent config reflects the `integration/forprompt-comprehensive-audit` branch. On live `main` (`e9b7b93cc9`, Run #39 `53307747846` SUCCESS), `app/build.gradle.kts` defines the strict Configuration-Cache-safe task `:app:verifyFirebaseAndroidConfiguration` (mirroring `.github/scripts/prepare-firebase-android-config.sh`), while `android-verify` allows synthetic stubs solely for fork PRs (`FORPROMPT_ALLOW_FIREBASE_STUB`).
- Live non-production Auth, App Check, multi-account sync, and Firestore enforcement remain **BLOCKED_EXTERNAL**.

