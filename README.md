# Forge Studio

Mobile-first AI multimedia, web/game, code, and polyglot runtime studio built with Kotlin, Jetpack Compose (Material 3), Room, and Firebase.

## Architecture Overview
- **UI (`app/src/main/java/com/example/ui/`)**: Compose Material 3 adaptive shell (`NavigationBar` on compact, `NavigationRail` on >=600dp) with monochrome adaptive launcher icons. Screens: `Studio`, `Chat`, `Create` (Image, Web/Game, Audio/Music, Video Storyboard), `Codex`, `Runtime Lab`, `Brain` (Room v3-backed Knowledge Base & Memory with sort chips, clear search, expandable previews, token badges & copy helpers), `Skills`, `Providers` (with reusable `ApiKeyManager`: `VaultHealthCard` + `ApiKeySlotRow`, key rotation, orphan purge & `EXTRA_IS_SENSITIVE` copy on API 33+), `Plugins & GitHub`, and `Hub` (includes **one-tap 22-check Full On-Device Diagnostics** with progress bar, filters, copy & SAF `.md` export).
- **State (`ForgeViewModel.kt`)**: Unidirectional state flows (`StateFlow` + `collectAsStateWithLifecycle`) backed by `ForgeRepository`.
- **Offline-First Sync (`data/local/ForgeDatabase.kt`, `data/repository/ForgeRepository.kt`, `SnapshotReconciler.kt`)**:
  - UI always reads local Room cache (`forge_studio_offline.db`, schema **v3** with owner-scoped composite primary keys `(userId, id)`, `userId`-scoped `deleteById(uid, id)`, atomic `markSyncedIfMatches` compare-and-mark guards across all 5 DAOs, and non-destructive `MIGRATION_1_2` + `MIGRATION_2_3`).
  - Durable `pending_deletes` tombstone outbox queues deletes before removing local rows, prevents stale Firestore snapshots from resurrecting deleted items, and isolates individual delete failures during flush.
  - Explicit `toUpdateMap()` allowlists on all 5 Firestore models match `firestore.rules` (keeping `userId`, `createdAt`, and connector `kind` immutable) with transactional create-vs-update offline replay.
  - Validated default-network reconnect sync (`NET_CAPABILITY_INTERNET` + `NET_CAPABILITY_VALIDATED`) shares one `syncJob` with manual sync and unregisters cleanly in `onCleared()`.
  - `SnapshotReconciler` protects unsynced local edits (`synced = 0`) and prunes remotely deleted synced rows (including empty snapshots).
- **AI & Media (`data/ai/`)**: Firebase AI Logic (`gemini-4-hydrogen`, `gemini-3.5-flash-lite`, Nano Banana image models), on-device `AudioEngine` (TTS + bounded PCM `AudioTrack` synth + WAV export), and `VisualLexiconEngine` (QEngine Visual Lexicon v2 tuned for low-end mobile GPUs like Itel A70).
- **Polyglot 9-Runtime Engine (`data/runtime/`)**: Zero Dynamic Code Loading (DCL). On-device sandboxed WebView for Node.js/JS (also integrated as a collapsible debugger in `CodexScreen`) and WebAssembly (WAT assembler + `.wasm` binary <= 1 MB), pure-Kotlin bounded interpreters for Lua, Python-Lite, **Blood** (algebraic-effects subset inspired by `blood-lang.org` — not the native LLVM compiler), and **Mungil** (Forge Studio's tiny bilingual ID/EN micro-scripting language, `.mgl`/`.mungil`), plus validated cloud compiler endpoints (Wandbox / self-hosted Piston) for Go, Rust, and C.
- **Integrations & Security (`data/network/`, `core/SecureKeyStore.kt`, `core/diagnostics/OnDeviceDiagnosticEngine.kt`)**:
  - Third-party provider keys are encrypted on-device with Android Keystore AES-256-GCM (`forge_key_vault.xml`), excluded from Android cloud backup & device transfer, and never written to Firestore.
  - `EndpointPolicy` permits public `https://` and strict loopback `http://` (`127.0.0.1`, `localhost`, `::1` for local Ollama), matching `res/xml/network_security_config.xml`. Blocks remote plain HTTP, RFC 1918 LAN, `10.0.2.2`, link-local/metadata (`169.254.*`), CGNAT, documentation/benchmarking ranges, IPv6 ULA/6to4/NAT64/Teredo/mapped private addresses, reserved-zone apexes and subdomains (`local`, `internal`, `home.arpa`, `lan`, `localdomain`), trailing-dot variants, and embedded URL credentials.
  - `EndpointPolicy.guardedDns()` wraps `OkHttpClient` resolvers across `GitHubRepoCloner`, `IntegrationsClient`, and `PolyglotRuntimeEngine` (blocking empty responses, mixed public+private DNS answers, and non-loopback loopback spoofing) with `followSslRedirects(false)` and per-hop public-HTTPS validation on archive downloads.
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
- `JsWasmSandboxRunner` & `WebViewPreviewDialog` isolate untrusted HTML/JS/WASM previews (no popups, no file/universal/mixed-content access, bounded log caps, clamped timers, `NonCancellable` teardown).
- `DeployTemplates` sanitizes Dockerfile `COPY` filenames, HTML comments, and escapes `manifest.json`.
- `GitHubRepoCloner` validates owner/repo slugs, encodes branches, enforces guarded DNS + disabled SSL-downgrade redirects + per-hop public-HTTPS validation, checks canonical paths inside `reposRoot`, caps file reads, and rethrows `CancellationException`.

## Residual Risks & Latest CI Ledger
- **External Repo Status** (verified read-only via `git ls-remote` / bare clone on **2026-12-31**, historical record preserved in `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md`):
  - Default `main` (`HEAD`) is now verified at **`ffe58302e0efd9139029c04d5ac4bb5ade87f076`** (4 commits: `dfcec16`, `42ecbfe`, `78fb3b5`, `ffe5830`). `refs/pull/2/head` (`78fb3b56c879edf456d967cd83cebf7873793282`) is a confirmed ancestor of `main`; `refs/pull/3/head` matches `main` (`ffe58302...`).
  - Active remote branch `integration/forprompt-comprehensive-audit` is at **`565b688e88fede8ac4d2bc008828618e72266e1c`** (**0 behind / 586 ahead** of `main`, merge-base `ffe58302...`; latest remote checkpoint theme: `FP-23` bounded Brain relevance ranking).
  - Earlier externally recorded exact-SHA CI passes remain preserved verbatim: **CI #123** (`6d146dde...`, 129 ahead) and **CI #126** (`cf47854...`, 132 ahead), plus subsequent supplied checkpoints (`648959c8...` through `63e9cfac...`).
  - Note: This cloud AI Studio workspace has **no `.git` directory and no GitHub push/API credentials**. Remote push, PR creation/merge, Issue #1 updates, Actions CI log verification, and branch protection (`protected=false`) remain external manual steps.
- **Workspace Verification (Pass 21 — `FP-001`..`FP-044`)**: `testDebugUnitTest` **73/73 PASS** (9 suites, `0` skipped/failed), `lintDebug` **0 errors, 44 warnings, 0 hints** (down from 63; remaining warnings are 34 pinned version advisories, 8 drawable icon advisories, and 2 intentional synchronous `.commit()` in `SecureKeyStore.kt`), `assembleDebug` **PASS**, `STATIC_POLICY_CLEAN`, `CODE_HYGIENE_CLEAN`, `FIRESTORE_TEST_SYNTAX_OK`.
- **Open Mandatory Gates**: Physical **itel A70** crash-free/memory/thermal profiling (use the one-tap diagnostics button in `Hub`), API 24/25 + Maestro journeys, live non-production Firebase Auth/App Check/Firestore E2E + `firestore.test.js` emulator run (`FP-020` `DONE-UNVERIFIED`), full archive-import resilience matrix, vault restore/rotation/key-loss tests, OSV/SCA/SAST/license sign-off, production app identity, externally signed release build, and GitHub branch protection.

