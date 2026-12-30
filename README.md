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

- Repository: https://github.com/bowoheru37-crypto/ForPrompt
- Active audit branch: integration/forprompt-comprehensive-audit
- Current code head: 8bd82661897bc642393e6caaba8bac2cf2261e41 (validated code SHA); latest branch HEAD is ebcfc48cb62c9b8eb89765c0e313dbbc9588d6dc (documentation-only update).
- main: 78fb3b56c879edf456d967cd83cebf7873793282 (unchanged).
- Compare: 227 ahead / 0 behind; merge base is main. Only main and the integration branch exist. Issue #1 is the only open issue; no open PRs.
- No merge, force-push, history rewrite, branch deletion or source-file deletion was performed.

### Exact-head validation

Android CI #52771171078 on 8bd8266:
- Unit and Robolectric: 103 tests, 0 failures, 0 errors, 0 skipped (JUnit report artifact uploaded).
- Android lint: passed.
- Debug APK assembly and upload: passed.
- Release signing fails closed when production signing secrets are absent: passed.
- Firestore security rules emulator: passed.
- Android API 35 instrumented tests: passed. Android CI run completed successfully.

Security CI #52771171764 on the same code head: all jobs passed.
- Full-history Gitleaks: passed.
- MobSFScan source scan and manifest triage: passed. The android_task_hijacking2 source-only finding is accepted only after workflow verification of targetSdk=37, exactly one exported .MainActivity launcher, and empty launcher task affinity. Original SARIF remains uploaded. Other findings remain available for manual review.
- Committed npm/Gradle lock verification: passed; npm uses npm ci, and Gradle lock regeneration produces no diff.
- OSV with --fail-on-vuln=true: No issues found.

### Changes in this audit pass

- Committed the resolved npm and Android dependency lockfiles; removed the previously identified nested glob@10.5.0 / minimatch@9.0.9 graph from the committed npm lock.
- Centralized cancellation-safe Result fallback and bounded/cycle-safe exception-cause traversal. Preserved nested coroutine cancellation through Firestore stream handling and repository file reads.
- Added a shared bounded stream-copy/read implementation with one-byte look-ahead, zero-length-read forward progress and cooperative cancellation. Reused it for HTTP response bodies, workspace import, AI attachment/audio/video/WASM input, GitHub archive download/extraction and bounded editor reads.
- Added transient media cleanup for request-scoped bitmap/byte buffers while retaining generated output images used by the UI.
- Hardened clone promotion rollback reporting and regression coverage; bounded WebView JavaScript bridge output to 64 KiB before JSON processing.
- Added regression coverage for stream limits/zero reads, cancellation propagation, clone restoration, cause-chain cycles/depth, and bridge response limits.
- Added exact-manifest SAST triage and retained Android unit/Robolectric reports as CI artifacts, including on failure.

### Open acceptance gates

- Physical itel A70-class testing and profiling: startup, RAM/GC, frame jank, thermal/battery, low storage, process death/recovery, touch and accessibility.
- Android API 24/25 compatibility and complete Maestro critical journeys; hosted API 35 emulator does not prove these.
- Configured non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown, offline replay and model-conflict recovery.
- Adversarial DNS rebinding/mixed answers/redirect/metadata tests; ZIP bomb, disk-full, interrupted import, rollback and concurrent clone/import cases.
- Vault restore/rotation/key-loss/deletion-failure tests.
- Manual triage of remaining MobSFScan SQL/WebView/backup findings, license/provenance review, production app identity and signing controls.
- Full source-wide dead-code/duplicate-responsibility verification and branch-protection/required-check governance. GitHub branch-protection API inspection was unavailable (403), so its state is unverified.

Disposition: keep issue #1 open and retain the integration branch. Hosted CI success is not physical-device acceptance and does not prove the absence of all defects. Promote to main only after remaining acceptance evidence is complete and the repository owner explicitly authorizes promotion.


## Superseding live repository checkpoint — 2026-12-30 (documentation reconciliation complete)

This checkpoint supersedes older branch counts and current-head claims above. Historical CI records remain scoped to their exact SHAs.

- Current integration HEAD: `6182fbd494fa8b02e901667ee5c654fd56a30284` (three documentation-only commits).
- Latest application/source HEAD: `3c549356b2e609704ee7b3830cb2948afdd40226`.
- Current `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- Live comparison: integration is **232 ahead / 1 behind** main; merge base remains `78fb3b56c879edf456d967cd83cebf7873793282`.
- Draft reconciliation PR #3 (head `main`, base integration) is open and GitHub reports `mergeable=false`; it contains 43 changed files. It has not been merged. This is an integration-only reconciliation, not a production promotion.
- Issue #1 remains open and is the master acceptance tracker. No force-push, history rewrite, branch deletion, or production promotion occurred.

### Confirmed failure on the new main commit

Android CI run [52792769533](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52792769533) failed during Kotlin unit/Robolectric compilation with unresolved reference `default_web_client_id`.

Root cause confirmed:
- `app/google-services.json` is not committed on main, by design.
- The Google Services Gradle plugin uses WARN behavior when Firebase configuration is absent.
- Main's `AuthManager.kt` statically references `R.string.default_web_client_id`, but that generated resource does not exist without the JSON configuration.
- The integration branch already uses dynamic resource lookup and a clear runtime configuration error, allowing builds without a Firebase config. Preserve this behavior; never add a dummy client ID or commit production Firebase configuration.

The main commit also introduces owner-scoped vault work, Blood and Mungil interpreters, audio/runtime changes, additional tests, and four Maestro flows. These overlap with later integration implementations. Review and reconcile them file-by-file; do not overwrite integration wholesale.

### CI evidence boundary

- Android CI #52771171078 and Security CI #52771171764 passed on exact code SHA `8bd82661897bc642393e6caaba8bac2cf2261e41`.
- No push-event workflow run was returned for application/source HEAD `3c549356...`. It is not claimed as exact-head validated. The three latest commits only update README, WORKLOG, and the Stage 3 audit; Android CI is configured to skip Markdown-only pushes.
- Main's newer commit has a failed Android CI run. No exact-head green validation exists for the new main changes.

### Outstanding acceptance gates

Physical itel A70 profiling; API 24/25 and complete Maestro execution; configured non-production Firebase Auth/App Check/Firestore and cross-account E2E; adversarial DNS/archive/disk-full/rollback/concurrency tests; vault restore/rotation/key-loss/deletion-failure tests; manual SAST triage and license/provenance review; full dead-code/duplicate-responsibility audit; production app identity/signing; branch protection and required-check governance.

**Disposition:** keep issue #1 open and PR #3 draft. Resolve conflicts and the missing generated-resource build failure before considering reconciliation complete. Do not promote integration to main without exact-head CI/security passes, all remaining evidence, and explicit owner authorization.
