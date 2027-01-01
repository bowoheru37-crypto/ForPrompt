# Forge Studio

Mobile-first AI multimedia, web/game, code, and polyglot runtime studio built with Kotlin, Jetpack Compose (Material 3), Room, and Firebase.

## Architecture Overview
- **UI (`app/src/main/java/com/example/ui/`)**: Compose Material 3 adaptive shell (`NavigationBar` on compact, `NavigationRail` on >=600dp) with monochrome adaptive launcher icons. Screens: `Studio` (clean visual style & performance controls), `Chat`, `Create` (Image Studio with Art Style, Asset Role, **8-Direction Pose**, **Camera Angle**, shuffle variation & offline 8-dir Loomis / PBR texture generators; Web/Game with 6 genre chips + instant offline playable HTML5 game; Audio with offline procedural synth + WAV; Video with camera anchor), `Codex`, `Runtime Lab`, `Brain` (Room v3-backed Knowledge Base & Memory with sort chips, clear search, expandable previews, token badges & copy helpers), `Skills`, `Providers` (with reusable `ApiKeyManager`: `VaultHealthCard` + `ApiKeySlotRow`, key rotation, orphan purge & `EXTRA_IS_SENSITIVE` copy on API 33+), `Plugins & GitHub`, and `Hub` (includes **one-tap 22-check Full On-Device Diagnostics** with progress bar, filters, copy & SAF `.md` export).
- **State (`ForgeViewModel.kt`)**: Unidirectional state flows (`StateFlow` + `collectAsStateWithLifecycle`) backed by `ForgeRepository`.
- **Offline-First Sync (`data/local/ForgeDatabase.kt`, `data/repository/ForgeRepository.kt`, `SnapshotReconciler.kt`)**:
  - UI always reads local Room cache (`forge_studio_offline.db`, schema **v3** with owner-scoped composite primary keys `(userId, id)`, `userId`-scoped `deleteById(uid, id)`, atomic `markSyncedIfMatches` compare-and-mark guards across all 5 DAOs, and non-destructive `MIGRATION_1_2` + `MIGRATION_2_3`).
  - Durable `pending_deletes` tombstone outbox queues deletes before removing local rows, prevents stale Firestore snapshots from resurrecting deleted items, and isolates individual delete failures during flush.
  - Explicit `toUpdateMap()` allowlists on all 5 Firestore models match `firestore.rules` (keeping `userId`, `createdAt`, and connector `kind` immutable) with transactional create-vs-update offline replay.
  - Validated default-network reconnect sync (`NET_CAPABILITY_INTERNET` + `NET_CAPABILITY_VALIDATED`) shares one `syncJob` with manual sync and unregisters cleanly in `onCleared()`.
  - `SnapshotReconciler` protects unsynced local edits (`synced = 0`) and prunes remotely deleted synced rows (including empty snapshots).
- **AI, Prompt Craft & Procedural Assets (`data/ai/`, `data/visual/`, `data/game/`)**: Firebase AI Logic (`AiModelCatalog`: `gemini-4-hydrogen`, `gemini-3.5-flash-lite`, Nano Banana image models) with `requireDefaultFirebaseApp()` readiness check, `BoundedTextAccumulator` streaming snapshot throttling, `BrainContextBuilder` (JSON-escaped untrusted reference block against prompt injection with binary-search fit & surrogate-pair safety), `PromptCraftEngine` (Andrew Loomis cranial/planar construction, 8-direction pose & 9-angle perspective matrix, 6 game genre blueprints, automatic ID/EN domain tag inference, bounded TF-IDF Brain relevance ranking, and anti-repeat variation seed ring buffer), `ProceduralAssetEngine` (tileable fBm/ridged/Worley/domain-warp noise, PBR Albedo/Sobel Normal/Height/Roughness texture sheet Bitmap, 4×2 Loomis 8-direction turnaround sheet Bitmap, 8-scale offline music composer, and self-contained playable HTML5 Canvas 2D games), `WorldRuntimeFoundation` (1 km world cells, Q16.16 fixed-point, fixed-step clock, seeded RNG & low-RAM worker/heap budget primitives), on-device `AudioEngine` (TTS + bounded PCM `AudioTrack` synth + WAV export), and `VisualLexiconEngine`.
- **Polyglot 9-Runtime Engine (`data/runtime/`)**: Zero Dynamic Code Loading (DCL). On-device sandboxed WebView for Node.js/JS (also integrated as a collapsible debugger in `CodexScreen` with inline output & input length caps) and WebAssembly (WAT assembler + `.wasm` binary <= 1 MB), pure-Kotlin bounded interpreters for Lua (`table.concat` & string literal caps), Python-Lite (64 KiB cap, bounded collections/output), **Blood** & **Mungil** (token/nesting/collection/call-arg/format-depth caps), plus validated cloud compiler endpoints (Wandbox / self-hosted Piston) for Go, Rust, and C.
- **Integrations & Security (`data/network/`, `core/SecureKeyStore.kt`, `core/diagnostics/OnDeviceDiagnosticEngine.kt`)**:
  - Third-party provider keys are encrypted on-device with Android Keystore AES-256-GCM (`forge_key_vault.xml`), excluded from Android cloud backup & device transfer (plus debug-only `app/src/debug/` backup overlay disabling backup of dynamic debug App Check prefs and excluding `forge_studio_offline.db-journal`).
  - `EndpointPolicy` permits public `https://` and strict loopback `http://` (`127.0.0.1`, `localhost`, `::1` for local Ollama), matching `res/xml/network_security_config.xml`. Blocks remote plain HTTP, RFC 1918 LAN, `10.0.2.2`, link-local/metadata (`169.254.*`), CGNAT, documentation/benchmarking ranges, IPv6 ULA/6to4/NAT64/Teredo/mapped private addresses, reserved-zone apexes and subdomains (`local`, `internal`, `home.arpa`, `lan`, `localdomain`), trailing-dot variants, and embedded URL credentials.
  - `EndpointPolicy.guardedDns()` wraps `OkHttpClient` resolvers across `GitHubRepoCloner`, `IntegrationsClient`, and `PolyglotRuntimeEngine` (blocking empty responses, mixed public+private DNS answers, and non-loopback loopback spoofing) with `followSslRedirects(false)` and per-hop public-HTTPS validation on archive downloads.
  - `ProviderChatProtocol` validates OpenAI-compatible chat payloads/responses; `WorkspaceViewModelStoreOwner` disposes old `ForgeViewModel` resources on workspace switches; `CoroutineResults` preserves `CancellationException`; `AndroidManifest.xml` sets `android:taskAffinity=""` (StrandHogg 2.0 defense-in-depth); `BrainScreen` copies sensitive context with `EXTRA_IS_SENSITIVE`.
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
- **External Repo Status** (verified read-only via `git ls-remote` on **2027-01-01**, historical record preserved in `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md`):
  - Default `main` (`HEAD`) moved to **`34bb9bfc295d86dd872fbc0c41e20cbe27aaa47a`** (`refs/pull/4/head` = `34bb9bfc...`, `refs/pull/2/head` = `78fb3b56...`, `refs/pull/3/head` = `ffe58302...`).
  - Active remote branch `integration/forprompt-comprehensive-audit` moved to **`0611aa95d9d160f2eb3ec2bcbd8c50ed633d63db`**; high-value safe modules, rules, scripts, Maestro flows, tests, and reference docs were selectively reconciled into this workspace in **Pass 25** while preserving AI Studio invariants and Pass 1–24 local wins.
  - Earlier externally recorded exact-SHA CI passes remain preserved verbatim: **CI #123** (`6d146dde...`, 129 ahead) and **CI #126** (`cf47854...`, 132 ahead), plus subsequent supplied checkpoints (`648959c8...` through `63e9cfac...`).
  - Note: This cloud AI Studio workspace has **no `.git` directory and no GitHub push/API credentials**. Remote push, PR creation/merge, Issue #1 updates, Actions CI log verification, and branch protection remain external manual steps.
- **Workspace Verification (Pass 26 — `FP-001`..`FP-063`)**: `testDebugUnitTest` **127/127 PASS** (19 suites, `0` skipped/failed), `lintDebug` **0 errors, 44 warnings, 0 hints** (34 pinned versions, 8 drawable icon advisories, 2 intentional synchronous `.commit()` in `SecureKeyStore.kt`), `assembleDebug` **PASS**, all shared helper modules wired cleanly (`NetworkConnectivityPolicy`, `CoroutineResults`, `BoundedInputReader`, `OkHttpCallExtensions`, `ProviderChatProtocol`, `AiModelCatalog`), `DUP_STATIC_TESTTAGS: {}`, `STATIC_CLEAN_OK`, `FORCE_UNWRAP_CLEAN_OK`, `FIRESTORE_TEST_SYNTAX_OK`, `MAESTRO_GUARD_TESTS_OK`.
- **Open Mandatory Gates**: Physical **itel A70** crash-free/memory/thermal profiling (use the one-tap diagnostics button in `Hub`), API 24/25 + Maestro journeys (5 flows in `.maestro/`), live non-production Firebase Auth/App Check/Firestore E2E + `firestore.test.js` emulator run (`FP-020` `DONE-UNVERIFIED`), full archive-import resilience matrix, vault restore/rotation/key-loss tests, OSV/SCA/SAST/license sign-off, production app identity, externally signed release build, and GitHub branch protection.

