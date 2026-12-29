# Forge Studio

Mobile-first AI multimedia, web/game, code, and polyglot runtime studio built with Kotlin, Jetpack Compose (Material 3), Room, and Firebase.

## Architecture Overview
- **UI (`app/src/main/java/com/example/ui/`)**: Compose Material 3 adaptive shell (`NavigationBar` on compact, `NavigationRail` on >=600dp). Screens: `Studio`, `Chat`, `Create` (Image, Web/Game, Audio/Music, Video Storyboard), `Codex`, `Runtime Lab`, `Brain` (Knowledge/Memory), `Skills`, `Providers`, `Plugins & GitHub`, and `Hub`.
- **State (`ForgeViewModel.kt`)**: Unidirectional state flows (`StateFlow` + `collectAsStateWithLifecycle`) backed by `ForgeRepository`.
- **Offline-First Sync (`data/local/ForgeDatabase.kt`, `data/repository/ForgeRepository.kt`, `SnapshotReconciler.kt`)**:
  - UI always reads local Room cache (`forge_studio_offline.db`, schema **v3** with owner-scoped composite primary keys `(userId, id)`, `userId`-scoped `deleteById(uid, id)`, and non-destructive `MIGRATION_1_2` + `MIGRATION_2_3`).
  - Durable `pending_deletes` tombstone outbox queues deletes before removing local rows and prevents stale Firestore snapshots from resurrecting deleted items.
  - `SnapshotReconciler` protects unsynced local edits (`synced = 0`) and prunes remotely deleted synced rows (including empty snapshots).
- **AI & Media (`data/ai/`)**: Firebase AI Logic (`gemini-4-hydrogen`, `gemini-3.5-flash-lite`, Nano Banana image models), on-device `AudioEngine` (TTS + bounded PCM `AudioTrack` synth + WAV export), and `VisualLexiconEngine` (QEngine Visual Lexicon v2 tuned for low-end mobile GPUs like Itel A70).
- **Polyglot 7-Runtime Engine (`data/runtime/`)**: Zero Dynamic Code Loading (DCL). On-device sandboxed WebView for Node.js/JS and WebAssembly (WAT assembler + `.wasm` binary <= 4 MB), pure-Kotlin interpreters for Lua and Python-Lite, and validated cloud compiler endpoints (Wandbox / self-hosted Piston) for Go, Rust, and C.
- **Integrations & Security (`data/network/`, `core/SecureKeyStore.kt`)**:
  - Third-party provider keys are encrypted on-device with Android Keystore AES-256-GCM (`forge_key_vault.xml`), excluded from Android cloud backup & device transfer, and never written to Firestore.
  - `EndpointPolicy` permits `https://` public endpoints and strictly loopback `http://` (`127.0.0.1`, `localhost`, `::1` for local Ollama), matching `res/xml/network_security_config.xml`. Remote plain HTTP, private/LAN RFC 1918 IPs, `10.0.2.2`, link-local/metadata IPs (`169.254.*`), internal hostnames, and embedded URL credentials are blocked.
  - Zero broad storage permissions: uses Android Photo Picker (`PickVisualMedia`) and SAF (`OpenDocument` / `CreateDocument`).

## Setup & Local Build
1. **Requirements**: JDK 17+, Android SDK matching `compileSdk = 37`, bundled Gradle Wrapper (`./gradlew` is present in this workspace).
2. **Firebase Config**: `app/google-services.json` and `firebase_applet_config.xml` target the provisioned Firebase project with App Check enabled and `firestore.rules` deployed.
3. **Secrets**: Do not commit API keys or keystores. Use AI Studio Secrets panel or environment variables (`.env.example`).
4. **Commands**:
   - Debug build: `./gradlew :app:assembleDebug`
   - Unit & Robolectric tests: `./gradlew :app:testDebugUnitTest`
   - Android Lint: `./gradlew :app:lintDebug`

## Auth & Data Isolation
- **Current Mode**: Startup Google Sign-In gate is paused (`local_guest` Room workspace key) so all local/offline studio features can be tested immediately.
- **Cloud Sync**: Firestore reads/writes (`users/{uid}/...`) are strictly gated behind Google Sign-In (`isCloudAuthorized`) via Jetpack `CredentialManager`. No anonymous authentication (`signInAnonymously()`) is used.
- Before production release, re-enable the startup `AuthScreen` gate in `MainActivity.kt` if cloud-first onboarding is required.

## Release Signing
Release signing in `app/build.gradle.kts` reads credentials strictly from environment variables (never hardcoded):
- `KEYSTORE_PATH` (defaults to `${rootDir}/my-upload-key.jks`)
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- Key alias: `upload`

## Security & Hardening Highlights
- `backup_rules.xml` & `data_extraction_rules.xml` exclude `forge_key_vault.xml`, `cloned_repos`, and the local offline Room DB from cloud backup.
- `JsWasmSandboxRunner` & `WebViewPreviewDialog` isolate untrusted HTML/JS/WASM previews (no popups, restricted URI schemes, `NonCancellable` teardown).
- `DeployTemplates` sanitizes Dockerfile `COPY` filenames, HTML comments, and escapes `manifest.json`.
- `GitHubRepoCloner` validates owner/repo slugs, encodes branches, checks canonical paths inside `reposRoot`, and caps file reads.

## Residual Risks & Latest CI Ledger
- **External Repo CI Evidence** (recorded in `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md`):
  - CI #67 succeeded on exact head `5f949ae297bd0e9a96637a5c9eb01a30f6a35246` (Android build/test + Firestore rules jobs reported passed externally).
  - Documentation commit `a8c21e5039c81db3ec2fec7612b7c726cabd912c`; queued validation: Android CI run #68 (`https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52591236012`).
  - Note: GitHub URLs are private/inaccessible from this cloud workspace, so exact-head remote CI status is recorded as externally supplied evidence.
- **Hub Acceptance Boundary**: Hub navigation passes emulator tests (per external ledger), but **physical itel A70 crash-free acceptance and low-memory/thermal profiling are not yet evidenced**.
- **Live Firebase Integration**: End-to-end Google Sign-In + deployed Firestore security rules integration testing against the real backend remains outstanding in CI/device QA.
- **Release Build Signing**: Verifying `:app:assembleRelease` / `:app:bundleRelease` requires externally provisioned `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets in CI.
