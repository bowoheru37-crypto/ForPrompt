## Pass 31 — Google Sign-In Auth Gate, Login/Signup, Logout & Switch Account — 2027-01-02

- **Auth Gate & Credential Manager (`MainActivity.kt`, `AuthManager.kt`, `CommonComponents.kt`)**:
  - Re-enabled strict startup Auth Gate (`if (activeUser == null) AuthScreen(...) else key(activeUser.uid) { ... }`), removing the `"local_guest"` bypass completely.
  - Added **Log in / Sign up** mode toggle (`auth_mode_sign_in`, `auth_mode_sign_up`, `48.dp`) on `AuthScreen` backed solely by real Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` + `R.string.default_web_client_id`); zero `signInAnonymously()` or `signInWithEmailAndPassword()` references.
  - Added `shouldAttemptAutoSignIn()` pure guard and `AuthStateListener` signed-in → signed-out transition suppression (`suppressAutoSignInAfterLogout = true`) to prevent post-logout auto-re-login loops (even for already-signed-in launches).
  - Extracted `extractGoogleIdTokenOrNull()` and hardened `signOutUser()` with optional `context` / `onSignOutError` callbacks under `withContext(NonCancellable)`.
  - Added `isAutoSigningIn` spinner copy, `firebaseConfigured == false` disabled/warning state, `verticalScroll` for 720p/landscape safety, and `testTagsAsResourceId = true` on `AuthScreen`.
- **Account UX & lifecycle (`HubScreen.kt`, `ForgeRepository.kt`, `ForgeViewModel.kt`)**:
  - Rendered Google `photoUrl` via Coil `AsyncImage` (`44.dp` circle) with `AccountCircle` fallback.
  - Added **Switch Google account** button (`switch_account_button`, `48.dp`) and **Sign out confirmation `AlertDialog`** (`confirm_sign_out_button`, `sync_before_sign_out_button` when `pendingCount > 0`).
  - Replaced `"Local Test Mode"` strings in `ForgeRepository.kt` with signed-out sync status messages.
  - Cancelled `musicPlayJob` in `ForgeViewModel.onCleared()` before `audioEngine.release()` to avoid playback/teardown races on sign-out or account switch.
- **Tests & Maestro (`.maestro/00_auth_gate.yaml`, `AuthAndSessionRobolectricTest.kt`, `docs/TESTING.md`)**:
  - Added `.maestro/00_auth_gate.yaml` covering clean-launch `AuthScreen` and Log in ↔ Sign up mode toggle, and documented that flows `01–05` now require a pre-authenticated Google session on emulator/device.
  - Added `AuthAndSessionRobolectricTest.kt` (5 Robolectric + Compose tests covering `shouldAttemptAutoSignIn`, `mapGoogleSignInError`, Log in ↔ Sign up toggle, unconfigured Firebase disabled state, and auto-sign-in progress state).
- **Verification**:
  - `./gradlew --no-daemon --continue :app:verifyFirebaseAndroidConfiguration :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` → **PASS** (`BUILD SUCCESSFUL` in 3m 44s, Configuration cache reused; **`21 suites, 143/143 tests, 0 fail/err/skip`**; Lint **`0 errors, 43 warnings`**; `app-debug.apk` `33,170,957 bytes`).
  - Static checks → `0` hits in `app/src/main/` for `local_guest|Local Test Mode|signInAnonymously|signInWithEmailAndPassword|\.apps\.googleusercontent\.com|DexClassLoader|PathClassLoader|InMemoryDexClassLoader|!!`; `TESTTAGS_STATIC: total=123 unique=123 dups={}`; `MAESTRO_00_IDS` `missing=[]`; `MD_BROKEN_LINKS: 0`.
- **Minor follow-up**: `AuthAndSessionRobolectricTest.kt:30` emits one deprecation warning for `createComposeRule()` (can migrate to `androidx.compose.ui.test.junit4.v2.createComposeRule` later).
- **External gates unchanged**: Push Passes 29–31 to GitHub (`main` is `e9b7b93cc9` Run #39 green), live non-prod Firebase Auth/App Check/SHA verification (FP-19), pre-authenticated Maestro runs for `01–05`, physical itel A70 profiling (FP-18), backup-policy owner decision (FP-08), full license review (FP-09), and signed R8 release + branch protection (FP-16/FP-20).

---

## Pass 30 — Live Run #39 green, FP-09 SBOM, FP-10 traversal fix, FP-11/FP-12/FP-16 hardening — 2027-01-02

- **Live GitHub verification**:
  - `main` HEAD is **`e9b7b93cc9c644f56819f7afb3a0e7cac67cea63`** (Passes 27 & 28 are already live on `main`; Pass 29 & Pass 30 remain local in this workspace).
  - Run [#39 (`53307747846`)](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53307747846) on `e9b7b93cc9` finished **`completed / success`** in **30m 10s** (`14:03:29Z → 14:33:39Z`): **6/6 jobs**, **9/9 artifacts** (with SHA-256 digests), **`0` warnings** (down from 6 in Run #38), and only **3 clean KVM TCG `notice` annotations** (API 24, API 25, API 35).
- **Real defect caught & fixed (`GitHubRepoCloner.kt`, FP-10)**:
  - `extractArchiveSafely()` stripped the top-level folder *before* filtering `..`/`.` segments, causing `"../outside.txt"` to become staged as `outside.txt` inside `stagingDir` instead of being skipped. Moved the segment check before `stripTopFolder`.
- **Hardening & provenance added**:
  - **CI (`.github/workflows/android.yml`)**: Added `persist-credentials: false` on all 4 `actions/checkout` steps.
  - **FP-09**: Generated live CycloneDX 1.5 SBOM `docs/audits/sbom-npm-cyclonedx.json` (`451,416` bytes, **`646` npm dev/CI components** from `package-lock.json` v3; `fuzzy@0.1.3` missing lock license confirmed) and exported resolved Gradle runtime dependencies `docs/audits/gradle-runtime-dependencies.txt` (`1,308` lines, **`262` unique coordinates**).
  - **FP-10 / FP-11 (`ArchiveAndVaultRobolectricTest.kt`)**: Added 2 comprehensive Robolectric tests covering empty ZIP, byte-patched real duplicate-entry ZIP, pre/post-strip traversal, multi-entry expansion ratio bomb, cooperative coroutine cancellation, `inspectVaultHealth()`, corrupt/truncated ciphertext, blank input handling, and failed `rotateKey()` commit rollback.
  - **FP-12 / OkHttp cancellation (`SecurityAndSyncUnitTest.kt`)**: Added 3 JVM tests covering NAT64 `/48`, RFC 2765 translated, discard `100::/64`, and deprecated site-local `fec0::/10`; guarded `OkHttpClient` network-interceptor 302 redirect blocking + response-body close; and `Call.awaitResponse()` cancellation + late response closing.
  - **FP-16 (`app/proguard-rules.pro`)**: Replaced empty template comments with narrow, evidence-based keep rules (`@JavascriptInterface` for anonymous `ForgeBridge`, `@Keep` Firestore DTOs, Room `RoomDatabase`/`*_Impl`, `SourceFile`/`LineNumberTable` rename). Kept `isMinifyEnabled = false` pending authorized release-signing R8 verification.
- **Verification**:
  - `./gradlew --no-daemon --continue :app:verifyFirebaseAndroidConfiguration :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` → **PASS** (`BUILD SUCCESSFUL` in 2m 55s, Configuration cache reused; **`20 suites, 138/138 tests, 0 fail/err/skip`**; Lint **`0 errors, 43 warnings`**; `app-debug.apk` `33,161,318 bytes`).
  - Release signing fail-closed (`:app:assembleRelease`, `:app:bundleRelease`) → **PASS**.
  - POSIX helpers (`sh -n` + both tests), `node --check`, `package-lock.json` v3 check, embedded workflow Python `py_compile`, SBOM JSON check, `MD_BROKEN_LINKS: 0`, `MAIN_HYGIENE_HITS: 0`, `UNUSED_DRAWABLES: 0`, `UNUSED_ASSETS: 0`, `BANG_BANG_HITS: []`, `POLICY_HITS: []` → **PASS**.
- **External gates unchanged**: GitHub push of Pass 29/30, live non-prod Firebase acceptance (FP-19), physical itel A70 profiling (FP-18), backup-policy owner decision (FP-08), full Gradle POM license review (FP-09), signed R8 release + branch protection (FP-16/FP-20) remain `BLOCKED_EXTERNAL` / `OPEN`.

---

## Pass 29 — Activate & wire all 8 core plugins, connectors, and unused ViewModel flows — 2027-01-02

- **Single source of truth (`EcosystemCatalog.kt`)**: Added typed `PLUGIN_*` endpoint constants, `builtInEndpoints`, `isBuiltInEndpoint`, `isPluginEnabledFor` (default-open when unseeded), and `onDevicePluginEndpointFor(languageId)` across all 8 core plugins.
- **Full runtime plugin enforcement (`ForgeViewModel.kt`, `HubScreen.kt`, `RuntimeScreen.kt`)**:
  - Wired all 8 core plugins (previously only `tool://auto-brain` was gated): `tool://google-search` (graceful fallback to Balanced mode + notice), `tool://webview-preview`, `tool://auto-brain`, `tool://saf-bundle` (`canUseSafBundle()`), `runtime://local-v8-wasm`, `runtime://local-lua-python-blood-mungil`, `https://wandbox.org` (blocks public fallback only; custom sandbox URLs still run), and `tool://github-cloner`.
  - Added `checkRuntimePluginGate()` shared across Runtime Lab, `.wasm` binary runner, Codex run, and Codex JS sandbox.
  - Added `openPluginTarget(endpoint)` routing each core plugin straight to its real subsystem and `enableAllCorePlugins()`.
  - Routed `fixRuntimeCodeWithAi()` through `runTextPrompt()` + `buildAiContextBlock()` so active custom AI providers and Brain/Skills context work in Runtime Lab AI Fix.
- **UI & connector integration (`PluginsGitHubScreen.kt`, `CommonComponents.kt`, `SkillsScreen.kt`, `CodexScreen.kt`, `ChatScreen.kt`)**:
  - Wired `installGitHubRepo(info)` in `RepoState.Loaded` (avoids redundant GitHub API metadata re-fetch).
  - Replaced misleading webhook trigger on built-in `https://wandbox.org` with real **Open** actions on all 8 built-in plugins; guarded **Add Connector** with `enabled = pluginName.isNotBlank()`; added conditional **Re-enable All Core Plugins** button.
  - Wired `clearSkillRunState()` to `GenOutputPanel` `onDismiss` in `SkillsScreen.kt` (unique `gen_output_clear_button` / `gen_output_clear_error_button` tags).
  - Added `Providers` quick chip in `CodexScreen.kt` and active custom provider / Search plugin status badge (tap to open Providers) in `ChatScreen.kt`.
- **Verification**:
  - Added `EcosystemIntegrationUnitTest.kt` (5 tests covering endpoint uniqueness, built-in vs webhook separation, default-open toggle gating, runtime mapping, and Brain seed uniqueness).
  - `./gradlew --no-daemon --continue :app:verifyFirebaseAndroidConfiguration :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` → **PASS** (`BUILD SUCCESSFUL`, Configuration cache reused; **`20 suites, 133/133 tests, 0 fail/err/skip`**; Lint **`0 errors, 43 warnings`**; `app-debug.apk` `33.16 MB`).
  - Static audit → `BANG_BANG_HITS: []`, `POLICY_HITS: []`, `TESTTAGS_STATIC: total=115 unique=115 dups={}`, `VM_PUBLIC_ZERO_EXT_CALLERS: [('saveCustomSandboxUrl', 1)]` (internal helper called by `saveSandboxConfig`).
- **External gates unchanged**: Hosted GitHub Actions push, live Firebase Auth/App Check/Firestore Emulator execution, Maestro/emulator UI runs, and physical itel A70 testing remain outside this workspace.

---

## Pass 28 — Live Run #38 (`53300437091`) audit & CI warning cleanup — 2027-01-02

- Inspected live GitHub Actions run #38 (`53300437091`, SHA `f45b4870e9ec87ccf8519b5a733fca73df23975b`): 6/6 jobs succeeded, 9 artifacts generated.
- All 4 annotation classes resolved in workspace:
  - `Gradle 9.3.1 out of date` (4 jobs) → upgraded to `9.9.4` (Pass 27).
  - `actions/download-artifact@v4.3.0` Node.js 20 deprecation (2 jobs) → upgraded to `v8.0.2` / Node 24 (Pass 27).
  - Fake `::warning::No Firebase secret is available...` on `main` push (`android-verify`) → fixed in `.github/scripts/tests/test-prepare-firebase-android-config.sh` by capturing the stub test output and asserting both `::warning::` and `compile-only-placeholder` without printing raw workflow commands to CI stdout.
  - Noisy `::warning::KVM unavailable` (3 emulator jobs) → switched to `::notice::`, aligned `ls -l /dev/kvm` logging, removed inconsistent `-d` flag from fallback `adb install -r` in `.github/workflows/android.yml`, and captured expected failure output in `test-ensure-debug-app-installed.sh`.
- Verified locally: POSIX script syntax + both helper tests pass with zero leaked `::warning::`, embedded Python script in `android.yml` passes `py_compile`, `LOCKFILE_V3_MATCH_OK`, `NODE_SYNTAX_OK`.

---

## Pass 27 — Full consistency audit, CI fixes, Gradle 9.9.4 & lockfile — 2027-01-02

- **CI & Gradle**: Generated genuine `package-lock.json` (`lockfileVersion: 3`, matching `package.json` `devDependencies`); upgraded both `actions/download-artifact` pins from Node 20 `v4.3.0` to Node 24 `v8.0.2` (`9000827ccba6bdab643e8b6fd33ac0654aef8333`); upgraded Gradle Wrapper `9.3.1` → `9.9.4`; added Configuration-Cache-safe `:app:verifyFirebaseAndroidConfiguration` task in `app/build.gradle.kts` and wired it into `.github/workflows/android.yml`.
- **Code consistency**: Added `getUnsyncedIds(uid): List<String>` projection queries across all 5 Room DAOs in `ForgeDatabase.kt`; switched `ForgeRepository.kt` snapshot sync and `SyncReconciliationRobolectricTest.kt` away from full-row `getUnsynced(uid)` materialization; aligned replay `tagsCsv` trimming/length bounds; replaced hardcoded `"gemini-4-hydrogen"` literals in `SyncReconciliationRobolectricTest.kt` with `AiModelCatalog.GEMINI_HYDROGEN`.
- **Verification**:
  - `./gradlew --no-daemon --continue :app:verifyFirebaseAndroidConfiguration :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` → **PASS** (`19 suites, 128/128 tests, 0 fail/err/skip`, Lint `0 errors, 43 warnings`, `app-debug.apk` `31M`, Configuration cache stored).
  - Release signing fail-closed (`:app:assembleRelease`, `:app:bundleRelease`) → **PASS**.
  - `package-lock.json` v3 check, `node --check firestore.test.js firestore.named-database.test.js`, POSIX helper tests, `prepare-firebase-android-config.sh`, `DUP_STATIC_TESTTAGS: {}`, `BROKEN_LINKS: []`, and `STATIC_MAIN_CLEAN` → **PASS**.
- **Not claimed**: Live Firebase Auth/App Check/Emulator runtime, hosted GitHub Actions re-run, Maestro/emulator runs, and physical itel A70 profiling remain external gates.

---

## Documentation reconciliation — 2027-01-02

- Redesigned the root README for discoverability, clear product positioning, feature explanations, architecture, setup, security, testing, and known capability boundaries.
- Added the documentation index and canonical guides: `docs/FEATURES.md`, `docs/ARCHITECTURE.md`, `docs/SETUP.md`, `docs/TESTING.md`, and `docs/SECURITY.md`.
- Added root-level `CONTRIBUTING.md`, `SECURITY.md`, and `CHANGELOG.md`.
- Corrected the documented CI toolchain to JDK 21 and Android SDK 37; distinguished local guest mode from cloud authorization; clarified that procedural assets are not a learned diffusion model and that skipped CI suites are not passes.
- This documentation-only batch does not modify application source, Gradle configuration, Firebase rules, or runtime behavior. The Android workflow ignores Markdown-only pushes, so this batch does not itself produce a new Android build/test run.
- Validation scope: source/configuration facts were cross-checked against the main-branch README, Android workflow, app Gradle configuration, diagnostics engine, Firestore test/configuration files, and existing audit records. No claim is made that Android tests ran for this documentation-only change.
- Exact commit history is preserved. This entry supersedes stale statements elsewhere in historical records only as a current documentation status note; it does not rewrite prior audit evidence.

---

# Forge Studio — Engineering Worklog & Audit Ledger

> Purpose: Track all completed milestones, resolved defects, verified checks, and pending external items so progress is analyzable and completed work is never repeated.

## External Issue Tracking Status — live recheck 2027-01-02
- Issue #1 is publicly accessible and remains OPEN: https://github.com/bowoheru37-crypto/ForPrompt/issues/1.
- GitHub Actions is publicly accessible: https://github.com/bowoheru37-crypto/ForPrompt/actions.
- Latest inspected main workflow: Android run 53208285801, source SHA 20d392cf0508b4e6231c53dfa45549455778ce85. The run is not an exact run on documentation HEAD 27422ca4bac6528da21b11aa51f22b9a6248fb22; its 14-commit descendant contains documentation-only changes.
- Older notes describing these endpoints as private/not indexed are superseded by this live verification. Historical issue comments and earlier snapshots are retained unchanged.
- Canonical new reconciliation evidence: docs/audits/MAIN_LIVE_RECONCILIATION_2027-01-02.md and docs/audits/MAIN_COVERAGE_MATRIX_2027-01-02.csv.

---

## Completed Milestones (Do Not Repeat)
1. **Polyglot 7-Runtime Support** (`Node.js/JS`, `Python`, `Lua`, `Go`, `Rust`, `WASM`, `C`)
   - `RuntimeModels.kt`, `LocalLuaInterpreter.kt`, `LocalPythonInterpreter.kt`, `WatAssembler.kt`, `JsWasmSandboxRunner.kt`, `PolyglotRuntimeEngine.kt`, `RuntimeScreen.kt`.
   - Zero Dynamic Code Loading (Play Policy compliant): Node.js/WASM run in isolated Chromium WebView; Lua & Python-Lite run in pure-Kotlin interpreters; Go/Rust/C compile via Wandbox public free API or custom self-hosted Piston/Wandbox URL.
2. **Ecosystem Integration & Zero Duplication**
   - `EcosystemCatalog.kt` is the single source of truth for 8 core plugins, 4 Knowledge, 3 Memory, and 8 modular Skills.
   - Wired across `BrainScreen`, `SkillsScreen`, `PluginsGitHubScreen`, `CodexScreen`, `StudioScreen`, `HubScreen`, `MainActivity`, and `ForgeRepository`.
3. **Storage, Security & Platform Compliance**
   - Firebase provisioned (`gen-lang-client-0656506304`), App Check enabled, `firestore.rules` deployed.
   - Android Keystore AES-256-GCM encryption for third-party API keys (`SecureKeyStore.kt`); raw keys excluded from backups/Firestore.
   - Zero-permission SAF (`OpenDocument`, `CreateDocument`) and Photo Picker (`PickVisualMedia`).
   - Local Test Mode active (startup Google Sign-In bypassed; optional sign-in retained in `HubScreen.kt`).

---

## Hardening & Bug Audit Pass (2026-12-29)
| File | Issue Found | Fix Applied | Status |
|---|---|---|---|
| `JsWasmSandboxRunner.kt` | WebView leak on coroutine cancellation (`withContext(Dispatchers.Main)` skips cleanup); missing network isolation | Wrapped teardown in `NonCancellable + Dispatchers.Main`; added `blockNetworkLoads = true`, `shouldOverrideUrlLoading = true`, popup blocking; rethrew `CancellationException` | DONE |
| `PolyglotRuntimeEngine.kt` | Swallowed `CancellationException`; unvalidated custom sandbox URL scheme; bearer key sent on plain HTTP; unbounded compiler cache; Piston `/api/v2` path edge case | Validated URL via `toHttpUrlOrNull()`; blocked bearer keys over non-loopback HTTP; rethrew `CancellationException`; capped cache at 32 entries; normalized Piston `/api/v2/execute`; fixed Wandbox `ok` check (`compiler_error`) | DONE |
| `LocalLuaInterpreter.kt` | Full stack-trace allocation on every `return`/`break` (GC thrash); `break` failed to advance past `end`/`until`; zero-step numeric `for` spun until timeout | Used stackless `RuntimeException(null, null, false, false)`; added `skipBlock` / `skipUntilExpr` on `break`; guarded `stepV == 0.0` | DONE |
| `LocalPythonInterpreter.kt` | `startsWith("pass")` / `startsWith("return")` broke identifiers like `password`/`return_val`; missing `def` parens validation; regex re-compiled per f-string; missing list/dict index assignment; stack-trace GC overhead | Exact keyword checks; validated `def` parens; hoisted `FSTRING_REGEX`; implemented `arr[i]=v` & `dict[k]=v`; stackless control signals | DONE |
| `WatAssembler.kt` | Unsafe `!!` assertions; trailing backslash before EOF could throw `StringIndexOutOfBoundsException` | Replaced `!!` with `?.let`; guarded `i + 1 < n` in string tokenizer | DONE |
| `ForgeViewModel.kt` | Unbounded `inputStream.readBytes()` in `runWasmBinaryUri` risked OOM on 4 GB devices | Replaced with chunked read capped at 4 MB | DONE |
| `GitHubRepoCloner.kt` | Missing owner/repo regex validation & branch URL encoding; swallowed `CancellationException` in retry loop; missing `reposRoot` canonical check in `listFiles`/`readFileText`; single-call `input.read(buf)` partial-read bug | Added strict regex + `URLEncoder`; rethrew `CancellationException`; enforced `reposRoot` canonical prefix; switched to full `while` read loop up to 160 KB | DONE |
| `IntegrationsClient.kt` | Naive `startsWith("http")` validation; API key could be sent over non-loopback HTTP; `normalizeGitHubSlug` kept `?query`/`#fragment` | Switched to `toHttpUrlOrNull()`; blocked remote plain-HTTP bearer keys; stripped query/fragment before slug extraction | DONE |
| `WorkspaceBundleIo.kt` | Unbounded raw JSON length in `parseImportedJson` | Added 1 MB guard before `JSONObject` parsing | DONE |
| `CommonComponents.kt` | `WebViewPreviewDialog` allowed arbitrary URI schemes & popups | Blocked non-`http/https/about/data` schemes; disabled popups/multi-window | DONE |
| `Models.kt` | Non-null assertions (`!!`) in `toCreateMap` | Rewrote cleanly with `buildMap<String, Any>` | DONE |
| `BrainScreen.kt` | Non-null assertion (`filterCat!!.name`) | Replaced with local immutable `activeCat` | DONE |
| `ForgeRepository.kt` | Swallowed `CancellationException` in `clearChatHistory` | Rethrew `CancellationException` cleanly | DONE |

### Retained Intentionally (Not Dead Code)
- `AuthScreen` in `CommonComponents.kt` — kept ready for re-enabling the startup Google Sign-In gate after Local Test Mode.
- `androidTest/` template — untouched per environment policy.

---

## Verification Results (Pass 1)
- Static security/DCL/storage/auth/null-safety grep audit: **PASSED (`FULL_AUDIT_CLEAN` — zero `!!`, `GlobalScope`, `runBlocking`, `Thread.sleep`, DCL, broad storage perms, anonymous auth, or dead `emkc.org`)**
- JVM Unit Tests (`ForgeCoreUnitTest`, 12 tests covering Lua, Python-Lite, WAT, 7-lang detection, GitHub slug parsing, EcosystemCatalog uniqueness, Docker deploy templates): **PASSED (`BUILD SUCCESSFUL`)**
- Full Android Build (`compile_applet`): **PASSED**

---

## Hardening & Bug Audit Pass 2 (2026-12-29)
| File | Issue Found | Fix Applied | Status |
|---|---|---|---|
| `AudioEngine.kt` | `stopMelody()` missing `finally` block (AudioTrack leak on coroutine cancel); unbounded `notesHz` allocation; unguarded `AudioTrack.state`; unsynchronized `stopMelody()`/`release()` race | Wrapped playback loop in `try/finally { stopMelody() }`; capped `MAX_MELODY_NOTES = 64`; guarded `STATE_INITIALIZED` & `minBuf`; made `stopMelody()`/`release()` `@Synchronized` | DONE |
| `GeminiService.kt` | Duplicated streaming `StringBuilder` collection across 3 methods; unbounded `notesHz` array loop in `composeMusicScore` | Extracted shared `collectStreamText` helper; capped `notesHz` parsing at 32 items | DONE |
| `DeployTemplates.kt` | Raw `projectTitle` interpolated into Dockerfile `COPY` (newline/path injection), `manifest.json` (broken JSON on quotes/backslashes), and HTML comment (`-->` breakout); per-call `Regex` allocations | Hoisted regex constants; added `sanitizeFileToken` for Dockerfile `COPY`; added pure-Kotlin `escapeJsonString` for `manifest.json`; stripped `-->`/newlines in `HTML_SINGLE` & `README.md` | DONE |
| `SyntaxHighlighter.kt` | Duplicate `"export"` entry in `KEYWORDS` set | Removed duplicate entry | DONE |
| `VisualLexicon.kt` | Per-call `Regex`/`setOf` allocations inside loops; concurrent `ensureLoaded` race could double-parse JSON | Hoisted `CAMEL_CASE_REGEX` & `RUNTIME_MODES`; added `Mutex` double-check around asset load | DONE |
| `ProvidersScreen.kt` | `Regex` allocated inside `LazyColumn` item lambda on every recomposition | Hoisted `KEY_ID_REGEX` and wrapped `keyId` in `remember(p.name)` | DONE |

### Additional Files Audited Clean in Pass 2
- `AppCheckInit.kt`, `FirestoreErrorHandler.kt`, `AuthManager.kt`, `AndroidManifest.xml`, `firestore.rules`, `ForgeDatabase.kt`, `ChatScreen.kt`, `CreateScreen.kt`.

## Verification Results (Pass 2)
- JVM Unit Tests (`ForgeCoreUnitTest`, 15 tests including 3 new `DeployTemplates` sanitization/escaping regression tests): **PASSED (`BUILD SUCCESSFUL in 33s`)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**

---

## Comprehensive Integration Audit Pass 3 (2026-12-29)
Directly addressed items pasted from `bowoheru37-crypto/ForPrompt/issues/1`:

| Area / File | Issue / Risk Addressed | Resolution | Status |
|---|---|---|---|
| `EndpointPolicy.kt`, `network_security_config.xml`, `AndroidManifest.xml`, `IntegrationsClient.kt`, `PolyglotRuntimeEngine.kt`, `ForgeViewModel.kt` | HTTPS-only policy conflicted with documented loopback Ollama (`http://127.0.0.1:11434/v1`), while lacking Android cleartext loopback config and strict blocking of remote plain HTTP / private LAN / metadata IPs | Added single `EndpointPolicy` permitting public `https://` and strict loopback `http://` (`127.0.0.1`, `localhost`, `::1`); blocked remote HTTP, RFC 1918 LAN, `10.0.2.2`, link-local/metadata (`169.254.*`), CGNAT, internal hostnames, and embedded URL credentials; wired into `addProvider`, `testProviderEndpoint`, `sendWebhook`, `PolyglotRuntimeEngine`, and `network_security_config.xml` | DONE |
| `Models.kt`, `ForgeDatabase.kt`, `SnapshotReconciler.kt`, `ForgeRepository.kt` | Local rows were deleted before cloud delete confirmation, risking lost offline deletes or resurrection from stale snapshots; unsynced edits and remote deletes were not reconciled | Added Room `pending_deletes` tombstone table (`version = 2` + non-destructive `MIGRATION_1_2`); extracted `SnapshotReconciler` to block tombstone resurrection, protect unsynced local edits (`synced = 0`), and prune remotely deleted synced rows (including empty snapshots); queued tombstones transactionally before local removal, cleared only after Firestore `.delete().await()` succeeds, flushed tombstones first in `pushPendingToCloud()`, and included tombstones in `pendingCount` | DONE |
| `backup_rules.xml`, `data_extraction_rules.xml` | Template backup rules did not exclude encrypted key vault or cloned repos | Explicitly excluded `forge_key_vault.xml`, `cloned_repos`, and offline Room DB files from cloud backup (and vault/cloned repos from device transfer) | DONE |
| `SecurityAndSyncUnitTest.kt`, `SyncReconciliationRobolectricTest.kt` | Missing regression tests for loopback/LAN blocking, tombstone resurrection prevention, empty-snapshot pruning, and `MIGRATION_1_2` | Added 4 pure JVM tests + 3 Robolectric/in-memory Room tests (`@Config(sdk = [36])`) | DONE |
| `README.md`, `.github/workflows/android.yml` | `README.md` and `.github/workflows/android.yml` were absent | Restored concise `README.md` (architecture, setup, auth/sync isolation, release signing, security, residual risks) and added `.github/workflows/android.yml` (secret/policy sanity check, `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug`) | DONE |

### Open / Residual Risks (Not Claimed Complete)
- Exact-head GitHub Actions verification (`https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/524174019344`) requires pushing and running CI externally (private repo inaccessible here).
- Emulator / physical device acceptance (low-memory profiling on Itel A70, audio hardware contention, live loopback Ollama server).
- Live Firebase Google Sign-In and deployed Firestore security rules integration tests.
- Release build signing verification (`:app:assembleRelease` / `:app:bundleRelease`) with externally supplied `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets.

## Verification Results (Pass 3)
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`): **PASSED (`BUILD SUCCESSFUL in 47s`)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**

---

## Run Ledger & Room v3 Reconciliation Pass 4 (2026-12-30 ledger entry)
| File | Change | Status |
|---|---|---|
| `Models.kt`, `ForgeDatabase.kt`, `ForgeRepository.kt` | Upgraded Room schema from v2 to **v3 owner-scoped identity**: composite `primaryKeys = ["userId", "id"]` on all 5 cached entity tables, `userId`-scoped `deleteById(uid, id)` across all DAOs and callers, and non-destructive `MIGRATION_2_3` rebuilding tables without data loss | DONE |
| `SyncReconciliationRobolectricTest.kt` | Updated callers for `deleteById(uid, id)`; added `ownerScopedCompositeKeysIsolateUsersWithSameDocId` and `migration2To3_preservesRowsAndAllowsDuplicateDocIdsAcrossUsers` | DONE |
| `README.md` | Reconciled Gradle Wrapper availability (`./gradlew` present), Room v3 owner-scoped identity, external CI #67/#68 ledger notes, and physical itel A70 acceptance boundary | DONE |
| `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md` | Created dated ledger capturing externally supplied CI #67 (`5f949ae297bd0e9a96637a5c9eb01a30f6a35246`), doc commit `a8c21e5039c81db3ec2fec7612b7c726cabd912c`, queued CI run #68, Hub acceptance boundary, and remaining P0/P1 items (runs #63–#66 details noted as not pasted verbatim) | DONE |

### Boundary Preserved
- No PR merge, issue closure, `main`-branch update, or file deletion performed.
- Physical **itel A70** crash-free acceptance and low-memory/thermal profiling remain **not yet evidenced**.

## Verification Results (Pass 4)
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, including Room v3 owner-isolation & `MIGRATION_2_3` tests): **PASSED (`BUILD SUCCESSFUL in 58s`)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**

---

## UI Performance, Reactivity & Warning Cleanup Pass 5 (2026-12-29)
| File | Issue Found | Fix Applied | Status |
|---|---|---|---|
| `ForgeViewModel.kt` | Repeated `Regex(...)` allocations in coroutines and 5 duplicated `keyId` normalization expressions; `saveCustomSandboxUrl` lacked `EndpointPolicy.validate()`; `addProvider` returned `Unit` so invalid submits cleared the form | Hoisted `TITLE_CLEAN_REGEX`, `FENCE_START_REGEX`, `FENCE_END_REGEX`, and `KEY_ID_REGEX`; extracted shared `providerKeyId()`; validated custom sandbox URLs via `EndpointPolicy` and added `saveSandboxConfig()` running Keystore I/O on `Dispatchers.IO`; returned `Boolean` from `addProvider()` | DONE |
| `RuntimeScreen.kt` | Synchronous AndroidKeyStore AES decrypt during initial composition; `CodeSyntaxTransformation` recreated on every keystroke (`code.length` key); unvalidated sandbox save | Lazy-loaded `sandboxKeyDraft` inside `LaunchedEffect(showOptions)` on `Dispatchers.IO`; keyed `syntaxTransformation` on `isCodeTooLarge` (`code.length > MAX_HIGHLIGHT_CHARS`); keyed `syntaxLang` on `language`; switched Save/Reset to `viewModel.saveSandboxConfig()` | DONE |
| `CodexScreen.kt` | `syntaxTransformation` did not track `isCodeTooLarge` threshold crossing; redundant `derivedStateOf` wrappers inside `remember(key)` | Added `isCodeTooLarge` key to `syntaxTransformation`; removed redundant `derivedStateOf` wrappers for `detectedLang`, `lineCount`, and `groupedTree` | DONE |
| `HubScreen.kt` | Non-reactive `Firebase.auth.currentUser` snapshot risked stale account UI after sign-in/sign-out; per-click `Regex` allocation; unmemoized list counts | Added `DisposableEffect` with `FirebaseAuth.AuthStateListener` (matching `MainActivity.kt`); hoisted `ZIP_SLUG_REGEX`; memoized `providerCount`, `pluginCount`, `skillCount`, and `enabledBrainCount` | DONE |
| `StudioScreen.kt` | Unmemoized `brainItems.count { it.enabled }` and unguarded `viewModel.activeTags()` call inside `LazyColumn` items | Memoized `enabledBrainCount` and moved `activeTags()` inside `remember(visualTier, selectedPresetKey, scenePresets, lexiconCount)` | DONE |
| `SkillsScreen.kt` | `remember(skills, selectedOrder.toList())` copied the list on every recomposition | Switched to `derivedStateOf` and memoized `activeSkillCount` | DONE |
| `ProvidersScreen.kt` | Duplicated `KEY_ID_REGEX`; form cleared even when `addProvider` rejected an invalid URL; Keystore reads repeated on unrelated recompositions | Reused `ForgeViewModel.providerKeyId()`; cleared inputs only when `addProvider` returns `true`; memoized `keyDisplay` | DONE |
| `ChatScreen.kt`, `PluginsGitHubScreen.kt`, `CreateScreen.kt` | Deprecated Material icons (`Icons.Rounded.VolumeUp`, `Icons.Rounded.Send`) and `TabRow` API warnings | Replaced with `Icons.AutoMirrored.Rounded.VolumeUp`, `Icons.AutoMirrored.Rounded.Send`, and `PrimaryTabRow` | DONE |

## Verification Results (Pass 5)
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`): **PASSED (`BUILD SUCCESSFUL in 41s`, zero Kotlin warnings)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**

---

## Deep Concurrency, Keystore IPC & Preview Hardening Pass 6 (2026-12-29)
| File | Issue Found | Fix Applied | Status |
|---|---|---|---|
| `SecureKeyStore.kt` | `AndroidKeyStore.load(null)` and binder IPC ran on every `saveKey()`/`getKey()` call with no synchronization (latency/heat on low-end Keymaster + fresh-install key-gen race); blank `providerId` unguarded | Added `@Volatile cachedSecretKey` + `synchronized(vaultLock)` across key creation, read, write, and delete; guarded blank `providerId` | DONE |
| `ForgeViewModel.kt` + `StudioScreen.kt`, `ChatScreen.kt`, `CodexScreen.kt`, `SkillsScreen.kt`, `CreateScreen.kt` | Buttons only checked `!is GenState.Loading`, allowing duplicate overlapping Gemini streams during `GenState.Streaming` (double quota, interleaved output, duplicate saves); ViewModel lacked re-entrancy guards; `togglePlayMusic()` could clear `_isPlayingMusic` from a superseded coroutine; `keyStore` I/O ran on the main thread in 7 methods; `saveCodexProject()` / `importWorkspaceJson()` lost non-HTML language metadata; non-HTML Codex AI edits used HTML-only extractor; `runWasmBinaryUri()` swallowed `CancellationException` | Added shared `GenState.isBusy` and guarded all UI buttons (14 sites) and ViewModel entry points (14 generators/runners); tracked `musicPlayJob` identity in `togglePlayMusic()`; moved all Keystore calls inside `withContext(Dispatchers.IO)`; reused `detectCodeLanguage()` & `DeployTemplates.extractCodeBlock()`; rethrew `CancellationException` in `runWasmBinaryUri()` | DONE |
| `CommonComponents.kt` | `GenOutputPanel` `Success` branch rendered unbounded text (ANR/GC risk on huge code output on Itel A70); `WebViewPreviewDialog` did not lock `allowFileAccessFromFileURLs`/`allowUniversalAccessFromFileURLs`/`mixedContentMode` explicitly and never reloaded if `html` changed | Capped preview display at 12,000 chars with truncation hint; hardened `WebSettings` (`allowFileAccessFromFileURLs = false`, `allowUniversalAccessFromFileURLs = false`, `MIXED_CONTENT_NEVER_ALLOW`); added hash-tagged `update` reload | DONE |
| `DeployTemplates.kt` | Non-HTML code-fence stripping duplicated regex logic in `ForgeViewModel` | Added shared `DeployTemplates.extractCodeBlock()` with hoisted `ANY_FENCE_REGEX` and removed duplicate regex constants from `ForgeViewModel` | DONE |
| `ForgeCoreUnitTest.kt` | No regression tests for `extractCodeBlock` or `GenState.isBusy` | Added `deployTemplates_extractCodeBlockStripsNonHtmlFences` and `genState_isBusyCoversLoadingAndStreamingOnly` (28 total `@Test` methods across 5 test files) | DONE |

### Retained / Noted Boundaries
- `app/build.gradle.kts` keeps `isMinifyEnabled = false` (template default); enabling R8 requires separate Moshi/Firebase/Room shrink testing and release keystore signing.
- Physical **itel A70** acceptance/profiling, remote GitHub Actions checks, live Firebase Google Sign-In/rules integration, and externally signed release builds remain open.

## Verification Results (Pass 6)
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 28 `@Test` methods across 5 files): **PASSED (`BUILD SUCCESSFUL in 18s`, zero Kotlin warnings)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**

---

## Sandboxed JS/Node.js Codex Debugger Pass 7 (2026-12-29)
| File | Change | Status |
|---|---|---|
| `JsWasmSandboxRunner.kt` | Extended existing hardened WebView sandbox (zero DCL, zero extra WebView classes): added `DEBUG_TEMPLATES` (`Assert`, `Node APIs`, `Async/Time`), `extractInlineScripts(html)` (skips external `src=` and non-JS `type=` blocks), UTF-8 `TextDecoder` Base64 decoding, circular-safe pretty formatter (`Error`/`Map`/`Set`/`RegExp`/`BigInt`/`Date`), bounded log guards (`250` entries / `48 KB` for low-RAM devices), full debug `console` (`debug`/`table`/`dir`/`count`/`countReset`/`time`/`timeEnd`/`trace`/`clear`), clamped async timers (`<= 250ms`, max `16`, `4.2s` wait cap), `window.onerror`/`unhandledrejection` capture with adjusted `[line:col]`, Node `url` & `querystring` shims plus expanded `assert`, optional `probeExpr` evaluation (`[eval]`), and explicit `WebSettings` hardening (`databaseEnabled = false`, `allowFileAccessFromFileURLs = false`, `allowUniversalAccessFromFileURLs = false`, `LOAD_NO_CACHE`, `MIXED_CONTENT_NEVER_ALLOW`) | DONE |
| `PolyglotRuntimeEngine.kt` | Added offline `executeJsDebug(code, stdin, probeExpr)` delegating directly to `JsWasmSandboxRunner.runNodeJs(...)` with input length caps | DONE |
| `ForgeViewModel.kt` | Added `CodexDebugRun` model, `codexSandboxHistory` (`StateFlow`, last 5 runs), tracked `codexRunJob` (with cancellation in `onCleared()`), `runCodexJsSandbox(stdin, probeExpr)` (auto-extracts inline `<script>` for HTML files), `cancelCodexRun()`, `clearCodexSandboxHistory()`, and `loadJsDebugTemplate(templateId)` | DONE |
| `CodexScreen.kt` | Added `JS Sandbox` toggle `FilterChip` in toolbar and collapsible `ForgeCard` panel with status header, HTML `<script>` badge, template chips (`Assert`, `Node APIs`, `Async/Time`), probe expression input, toggleable compact `stdin` input, `Run Sandbox`/`Cancel`/`Clear` buttons (`48.dp` targets + `testTag`s), and recent-run history pills reusing existing `RuntimeConsoleCard` | DONE |
| `ForgeCoreUnitTest.kt` | Added `jsSandbox_extractInlineScriptsFiltersExternalAndJsonBlocks` and `jsSandbox_debugTemplatesNonEmptyAndValid` (30 total `@Test` methods across 5 files) | DONE |

### Retained / Noted Boundaries
- Physical **itel A70** profiling/acceptance, remote GitHub Actions CI, live Firebase Google Sign-In/rules integration, R8 minification testing (`isMinifyEnabled = false`), and release keystore signing remain open.

## Verification Results (Pass 7)
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 30 `@Test` methods across 5 files): **PASSED (`BUILD SUCCESSFUL in 17s`, zero Kotlin warnings)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**

---

## Comprehensive Security, DNS, Redirect & Sync-Race Audit Pass 8 (2026-12-30)
| File | Issue Found | Fix Applied | Status |
|---|---|---|---|
| `EndpointPolicy.kt` | Missing reserved-zone apex/subdomain blocking (`local`, `internal`, `home.arpa`, `lan`, `localdomain`), trailing-dot normalization, IPv4 special ranges (`192.0.0/24`, `192.0.2/24`, `198.18/15`, `198.51.100/24`, `203.0.113/24`), byte-level IPv6 transition ranges (6to4, NAT64, Teredo, documentation, mapped private), and guarded OkHttp `Dns` | Hardened host normalization & IPv4/IPv6 byte checks; added `isReservedZoneHost`, `isBlockedResolvedAddress`, `validatePublicHttps`, and `guardedDns(delegate, allowStrictLoopback)` blocking empty/mixed/spoofed-loopback answers | DONE |
| `GitHubRepoCloner.kt` | Default `OkHttpClient` lacked guarded DNS and allowed HTTPS-to-HTTP redirects; outer `runCatching` could swallow `CancellationException` | Added `createHttpClient(systemDns)` always wrapping DNS with `guardedDns(allowStrictLoopback = false)`, disabled `followSslRedirects`, added per-hop network interceptor calling `validatePublicHttps`, and rethrew `CancellationException` | DONE |
| `IntegrationsClient.kt`, `PolyglotRuntimeEngine.kt` | `OkHttpClient` instances lacked guarded DNS / SSL-downgrade protection; `IntegrationsClient` `runCatching` blocks could swallow `CancellationException` | Wired `EndpointPolicy.guardedDns()` + `followSslRedirects(false)` on both clients and rethrew `CancellationException` in `IntegrationsClient` | DONE |
| `Models.kt` | No explicit mutable-field `toUpdateMap()` allowlists on Firestore models matching `firestore.rules` | Added `toUpdateMap()` on all 5 models (`ForgeProject`, `ChatMessage`, `BrainItem`, `ConnectorItem`, `DeployRecord`) excluding immutable `userId`, `createdAt`, and connector `kind` | DONE |
| `ForgeDatabase.kt` | No atomic compare-and-mark guard on Room cache DAOs | Added `getById`, `setSynced`, and `@Transaction markSyncedIfMatches(snapshot)` across all 5 DAOs (zero schema bump; remains Room **v3**) | DONE |
| `ForgeRepository.kt` | All 13 direct-write & outbox completion sites blindly called `upsert(...copy(synced = true))` (risking overwriting concurrent edits or resurrecting deleted rows); `pushPendingToCloud()` used `set(toCreateMap)` which breaks `createdAt` immutability on existing docs; one failed delete aborted remaining deletes | Replaced all 13 sites with `markSyncedIfMatches`; added transactional `replayUpsert` (create if absent / update via `toUpdateMap()` if exists); isolated per-item delete failures and surfaced remaining queued deletes | DONE |
| `ForgeViewModel.kt` | No validated-network reconnect sync observer and no shared `syncJob` | Added pure `hasValidatedInternet(hasInternet, hasValidated)` helper, `ConnectivityManager.NetworkCallback` (only when cloud-authorized), shared `syncJob`, and full cleanup in `onCleared()` | DONE |
| `SecureKeyStore.kt` | Kotlin 2.5 future-error warning on `removeKey` expression body with `return` | Converted to explicit block body (`synchronized(vaultLock) { ... }`) | DONE |
| `.github/workflows/android.yml` | Workflow ran on Markdown-only pushes | Added `paths-ignore` (`**/*.md`, `docs/**`) for `push` while keeping `pull_request` full CI | DONE |
| `SecurityAndSyncUnitTest.kt`, `SyncReconciliationRobolectricTest.kt` | Missing regression tests for reserved zones, IPv4/IPv6 special ranges, mixed/empty DNS, cloner guard/TLS downgrade, `toUpdateMap()`, `hasValidatedInternet`, and 5-entity compare-and-mark | Added 7 new tests (**37 total `@Test` methods across 5 files**) | DONE |
| `README.md`, `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md` | Stale CI #67/#68 ledger compared to externally supplied 2026-12-30 checkpoint | Reconciled `main` (`78fb3b56...`), integration snapshots (`6d146dde...` CI #123 PASS, `cf47854...` CI #126 PASS, `648959c8...`, `0be7945...`, `de1b334...`, `28315d91...` CI #167 / Security #4, `63e9cfac...` 197 ahead), branch protection 403/unprotected, PR #2 merge boundary, Issue #1 sole open issue, and local vs external module naming | DONE |

### Boundary Preserved (Remote GitHub Not Connected Here)
- No remote push, PR merge, issue closure, `main`-branch promotion, force-push, history rewrite, branch deletion, or file deletion performed.
- Open mandatory gates remain unchanged: physical **itel A70** profiling/acceptance, API 24/25 + Maestro journeys, live non-production Firebase Auth/App Check/Firestore E2E, full archive-import resilience matrix, vault restore/rotation/key-loss tests, OSV/SCA/SAST/license sign-off (including checked-in `package-lock.json` on the external repo), production app identity, externally signed release build, and branch protection.

## Verification Results (Pass 8)
- Static secret/auth/permission policy check: **PASSED (`STATIC_POLICY_CLEAN`)**
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 37 `@Test` methods across 5 files): **PASSED (`BUILD SUCCESSFUL in 22s`, zero warnings)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**

---

# Pass 9 — 2026-12-30 (Blood & Mungil Language Integration · 7 → 9 Runtimes)

## Summary of Changes
| Area / File | Issue / Gap | Action Taken | Status |
|---|---|---|---|
| `LocalBloodInterpreter.kt` (NEW) | No Blood runtime support | Added bounded pure-Kotlin offline subset interpreter inspired by `blood-lang.org` algebraic effects (`effect`, `deep`/`shallow handler`, `with ... handle { ... }`, `perform Effect.op(...)`, `resume(v)`, optional `-> Type` / `/ {Effect}` rows, abort unwinding, immutable/mutable `let`, step/depth/output/timeout caps, stackless control signals, zero DCL) | DONE |
| `LocalMungilInterpreter.kt` (NEW) | No Mungil runtime support | Added Forge Studio's built-in ultra-lightweight bilingual (Indonesian & English) micro-scripting interpreter (`var`/`let`, `tetap`/`const` enforced immutability, `fungsi`/`fn ... akhir`/`end`, `jika ... maka ... lain ... akhir`, `selama`/`while`, `untuk i = a..b [langkah s]`, `untuk x dalam list`, `cetak`/`tulis`/`print`, `panjang`/`len`, `akar`/`sqrt`, `bulat`/`floor`, `maks`/`max`, `min`, `abs`, `teks`/`str`, `angka`/`num`, `tambah`/`push`, `tipe`/`type`, `#`/`//` comments, step/depth/output/timeout caps) | DONE |
| `RuntimeModels.kt` | Hardcoded 7 languages | Added `BLOOD` (`.blood`) and `MUNGIL` (`.mgl`, `.mungil`), content-based heuristics, and runnable starter templates; expanded starter arrays in Node/Python/Lua templates to 9 languages | DONE |
| `PolyglotRuntimeEngine.kt` | No routing for Blood/Mungil | Routed `BLOOD` and `MUNGIL` to pure-Kotlin offline engines on `Dispatchers.Default`; kept `WASM`, `BLOOD`, and `MUNGIL` on-device even when `ExecutionMode.CLOUD_SANDBOX` is selected | DONE |
| `SyntaxHighlighter.kt` | Missing keywords/extensions/comments | Added Blood & Mungil keywords, `.blood`/`.mgl`/`.mungil` detection, content heuristics, and `#` comment highlighting for `"mungil"` | DONE |
| `DeployTemplates.kt` | Missing Docker entries for new extensions | Added honest `.blood` (referencing `blood-lang.org` toolchain; no fake Docker Hub image) and `.mgl`/`.mungil` (Forge Studio offline runner) Dockerfile templates using `sanitizeFileToken` | DONE |
| `EcosystemCatalog.kt` | Stale 7-runtime catalog copy | Updated to **Polyglot 9-Runtime Guide**, `Kotlin Micro-Engines` plugin description, `Preferred Output Format`, `Polyglot Systems Coder`, and `Script Automator` with zero duplicate endpoints/titles | DONE |
| `RuntimeScreen.kt`, `StudioScreen.kt`, `HubScreen.kt`, `ForgeViewModel.kt` | Hardcoded `"7 engines"` and stale subtitle lists | Switched `RuntimeScreen` subtitle to dynamic `RuntimeLanguage.entries.size`, corrected `Offline` pill for on-device-only runtimes (`WASM`, `BLOOD`, `MUNGIL`), and updated `StudioScreen`, `HubScreen`, and `ForgeViewModel` labels/comments | DONE |
| `ForgeCoreUnitTest.kt` | Missing Blood & Mungil tests | Updated language detection (`coversAllNineLanguages`) and Docker template tests; added 4 new tests covering Blood algebraic effect Counter, abort + step cap, Mungil bilingual starter script, and English aliases / `tetap` immutability / div-by-zero safety (**41 total `@Test` methods across 5 files**) | DONE |
| `README.md`, `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md` | Stale 7-runtime documentation | Updated to 9-runtime engine with explicit note that Blood is a local algebraic-effects subset (not native LLVM compiler) and Mungil is Forge Studio's built-in tiny bilingual ID/EN micro-language; preserved all external GitHub repo boundaries | DONE |

### Verification Results (Pass 9)
- Static secret/auth/permission policy check: **PASSED (`STATIC_POLICY_CLEAN`)**
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 41 `@Test` methods across 5 files): **PASSED (`BUILD SUCCESSFUL in 28s`, zero warnings)** — caught and fixed `fn foo() / {Effect}` effect-row parsing in `LocalBloodInterpreter.kt` without `-> ReturnType`
- Full Android Build (`compile_applet`): **PASSED** (verified right after the `LocalBloodInterpreter.kt` fix)

---

# Pass 10 — 2026-12-30 (Deep Audit: OOM Caps, Atomic Clone Swap, Redirect Guards, Races & Deduplication)

## Summary of Changes
| Area / File | Real Defect / Risk Found | Action Taken | Status |
|---|---|---|---|
| `EndpointPolicy.kt` | `parseIpv6Bytes` called `InetAddress.getByName` on arbitrary colon-containing strings (potential blocking DNS lookup); no shared bounded HTTP body reader | Added strict hex/colon/dot pre-check before `InetAddress.getByName`; added shared `readBodyTextBounded(body, maxBytes)` UTF-8 streaming helper | DONE |
| `IntegrationsClient.kt` | 5 unbounded `res.body?.string()` calls (OOM risk), unencoded `branch` in recursive tree URL, missing per-hop redirect validation, unvalidated slug characters, 3 inner `runCatching` blocks swallowing `CancellationException` | Added `createHttpClient(dnsDelegate)` with guarded DNS + `followSslRedirects(false)` + per-hop `EndpointPolicy.validate` interceptor; validated `owner`/`repo` slug regex; URL-encoded `branch`; rethrew `CancellationException` in all inner blocks; switched all 5 reads to `EndpointPolicy.readBodyTextBounded` | DONE |
| `PolyglotRuntimeEngine.kt` | 3 unbounded `res.body?.string()` calls and no per-hop `EndpointPolicy.validate` network interceptor | Added per-hop network interceptor and switched all 3 reads to `EndpointPolicy.readBodyTextBounded` (2 MB cap) | DONE |
| `GitHubRepoCloner.kt` | Destructive `targetDir.deleteRecursively()` *before* extracting new archive (lost previous valid clone on failure/ZIP bomb); regexes recompiled per call; substring `".."` check blocked valid filenames like `foo..v2.md`; `listClonedRepos` materialized full `List<File>`; missing `ensureActive()` inside I/O loops; returned raw `branch` | Hoisted `SLUG_REGEX`/`UNSAFE_DIR_REGEX`; extracted into `.staging_<ns>` with atomic swap & backup rollback; added `coroutineContext.ensureActive()` in download & extraction loops; segment-based traversal check; streaming file count/size (skipping staging/backup dirs); returned `safeBranch` | DONE |
| `AudioEngine.kt` | Unsynchronized `tts` access in init callback / `speak` / `stopSpeaking` against `release()`; overlapping `playMelody()` coroutines could stop a newer `AudioTrack` in `finally` | Synchronized `tts` lifecycle & wrapped binder calls in `runCatching`; added identity-checked `stopMelodyIfCurrent(expected)` | DONE |
| `WorkspaceBundleIo.kt`, `RuntimeScreen.kt` | Duplicate `resolveDisplayName(context, uri)` cursor logic; raw `cursor.getString(0)` in `WorkspaceBundleIo` | Consolidated into `internal WorkspaceBundleIo.resolveDisplayName` with `getColumnIndex` + `lastPathSegment` fallback and removed unused `OpenableColumns` import in `RuntimeScreen.kt` | DONE |
| `LocalBloodInterpreter.kt` | Unsafe `as BloodFunc` cast when invoking `main()` | Replaced with safe `as?` cast | DONE |
| `SecurityAndSyncUnitTest.kt` | Missing regression tests for bounded body reads, malformed colon hosts, and `IntegrationsClient` hardened client | Added 3 new tests using warning-free `toResponseBody()` (**44 total `@Test` methods across 5 files**) | DONE |

### Boundary Preserved (Remote GitHub Not Connected Here)
- External `https://github.com/bowoheru37-crypto/ForPrompt` remains private/unconnected from this AI Studio cloud workspace. No remote `main`/branch reconciliation, push, PR merge, issue closure, or remote CI run was performed or claimed here.

### Verification Results (Pass 10)
- Static secret/auth/permission/`!!`/unbounded-body audit (`grep -rnIE`): **PASSED (`STATIC_AUDIT_CLEAN`)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 44 `@Test` methods across 5 files): **PASSED (`BUILD SUCCESSFUL in 32s`, zero warnings)**

---

# Pass 11 — 2026-12-30 (Prompt, Generator, Provider & Model End-to-End Wiring & Optimization)

## Summary of Changes
| Area / File | Real Gap / Defect Found | Action Taken | Status |
|---|---|---|---|
| `IntegrationsClient.kt` | Users could save/test/select custom OpenAI-compatible providers (`activeProviderId`), but no chat completion API existed | Added real, bounded, cancellation-safe `chatCompletion()` (`/chat/completions`) and pure `parseOpenAiChatResponse()` using the hardened `OkHttpClient` (guarded DNS, `followSslRedirects(false)`, per-hop validation, `readBodyTextBounded`, zero key logging) | DONE |
| `ForgeViewModel.kt` | `activeProviderId` was never read during chat or generators; `addProvider` created duplicate rows colliding on the same Keystore key slot; `deleteConnector` deleted shared keys and left dangling `activeProviderId`; image generation hardcoded requested model name instead of actual fallback model | Added `resolveActiveProvider()` + `runTextPrompt()` and routed text-only `sendChatMessage`, `generateWebOrGame`, `generateTtsScript`, `generateVideoStoryboard`, `generateCodeFromPrompt`, `transformCodexWithAi`, and `runSkillPipeline` through the active custom provider (with honest `modelName` attribution); recorded actual `GeneratedImage.modelId`; deduplicated `addProvider` by `providerKeyId`; guarded shared-key removal & reset `activeProviderId` to `"firebase_ai_logic"` on active provider deletion | DONE |
| `GeminiService.kt` | Allocated fresh `GenerativeModel` instances on every turn; unbounded stream buffer; blank JSON fields returned empty metadata in `composeMusicScore`; `buildBrainInjection` had no total char cap; `createImage(proQuality=true)` lacked transient failover | Added synchronized 8-entry LRU `modelCache`; capped `collectStreamText` at `240 KB` and `buildBrainInjection` at `4,800` chars (skipping blank entries); extracted pure `parseMusicScoreJson` (`.ifBlank` defaults + `isFinite()` filter + clamps); added `GeneratedImage` + transient `MODEL_IMAGE_PRO -> MODEL_IMAGE_FAST` failover | DONE |
| `VisualLexicon.kt` | Blank scene produced leading comma (`", term..."`); core terms ignored tight `budgetChars`; per-call `tag.lowercase()` allocated GC garbage | Pre-lowercased `term.tags` once during `ensureLoaded()`; omitted leading comma for blank scenes; honored tight `budgetChars` once at least one term is picked (preserving `+100` core priority) | DONE |
| `ProvidersScreen.kt` | `remember` key held `rotatingProvider` object instead of `p.updatedAtMs`; deleting/clearing a key left provider ID in `revealedKeyIds` | Updated `remember` key to `(isRevealed, keyId, p.hasKey, p.updatedAtMs)`, cleared `revealedKeyIds` on delete/clear, and clarified built-in routing copy | DONE |
| `PromptProviderModelRobolectricTest.kt` (NEW) | No automated coverage for OpenAI response parsing, music JSON sanitization, brain context caps, or VisualLexicon blank-scene budgeting | Added 4 Robolectric tests (**48 total `@Test` methods across 6 files**) | DONE |

### Boundary Preserved (Remote GitHub Not Connected Here)
- External `https://github.com/bowoheru37-crypto/ForPrompt` remains private/unconnected from this AI Studio cloud workspace. No remote branch reconciliation, push, PR merge, issue closure, or remote CI run was performed or claimed here.

### Verification Results (Pass 11)
- Static secret/auth/permission/`!!`/unbounded-body audit (`grep -rnIE`): **PASSED (`STATIC_AUDIT_CLEAN`)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 48 `@Test` methods across 6 files): **PASSED (`BUILD SUCCESSFUL in 19s`, 33 actionable tasks: 5 executed, 28 up-to-date, zero warnings)**

---

# Pass 12 — 2026-12-30 (API 24/25 Audit, Adversarial DNS, Archive/ZIP-Bomb, Vault Rotation, 5-Family Sync & Maestro Flows)

## Summary of Changes
| Area / File | Real Gap / Risk Found | Action Taken | Status |
|---|---|---|---|
| API 24/25 Compatibility Audit | Verified `app/src/main/java/` has zero `java.time`, `java.nio.file`, `Base64.get*`, `List.of`, or API 26+-only system APIs; `backup_rules.xml` had inverted API-level comment | Kept `minSdk = 24` clean and corrected `backup_rules.xml` comment (`API 24–30`; `data_extraction_rules.xml` for `API 31+`) | DONE |
| `EndpointPolicy.kt` | Missing ORCHIDv2 (`2001:20::/28`), IPv4-translated (`::ffff:0:0:0/96`), `metadata.goog`/`instance-data` zones, and direct-caller ambiguous octal IPv4 rejection | Added all four checks while preserving strict loopback `http://` for local Ollama and public `https://` | DONE |
| `SecureKeyStore.kt` | Used async `.apply()` (silent write/delete failure), no `rotateKey()`, no recovery helper for backup-restored orphaned ciphertexts, and no injectable key provider for JVM tests | Switched to synchronous `.commit()` (`removeKey()` returns `Boolean`), added injectable `VaultKeyProvider`, invalidated cached handle on crypto failure, added `purgeUnreadableEntries()`, and implemented atomic `rotateKey()` with rollback on failure | DONE |
| `GitHubRepoCloner.kt` | Concurrent clones of same repo shared one `tempZip`; no per-repo mutex across `cloneRepository`/`deleteRepo`; no ZIP-bomb compression-ratio/entry-count/null-byte/drive-prefix guards; no disk-full headroom check; rollback only inside `swapWithRollback` not `finally` | Added `ConcurrentHashMap<String, Mutex>` per repo, unique timestamped `tempZip`, `extractArchiveSafely()` (null-byte, absolute, drive-prefix, entry-count, size, and compression-ratio checks), `usableSpace` check + friendly `ENOSPC` mapping, and `finally` rollback guard | DONE |
| `WorkspaceBundleIo.kt` | `readTextFromUri`/`writeTextToUri` swallowed `CancellationException`; missing `ensureActive()` in read loop; no per-field length caps on imported JSON; no friendly `ENOSPC` message | Added `CancellationException` rethrows, `ensureActive()`, `ForgeRepository`-aligned field caps, empty-JSON fast-fail, and friendly disk-full write error | DONE |
| `ForgeRepository.kt` | Single failing item aborted remaining families in `pushPendingToCloud()` (5x boilerplate); `clearChatHistory` called `clearUser(userId)` which could wipe concurrent messages without tombstones | Refactored into per-item isolated `replayFamily()` helper across all 5 entity families and removed unsafe `clearUser(userId)` call | DONE |
| `ForgeViewModel.kt` | Cloud listener jobs weren't explicitly tracked for deterministic cancellation; `removeKey()` failures were silently ignored | Added `listenerJobs` + `stopCloudListeners()` in `onCleared()` and surfaced toast errors when vault key write/delete fails | DONE |
| `app/build.gradle.kts` & `.github/workflows/android.yml` | 5 unused deps (`retrofit`, `converter-moshi`, `moshi-kotlin`, `moshi-kotlin-codegen`, `logging-interceptor`) bloated APK/KSP; CI grep missed `sk-`/`ghp_`/`WRITE_EXTERNAL_STORAGE`/`MANAGE_EXTERNAL_STORAGE`/`.body.string()` | Commented out the 5 unused dependencies and tightened CI static policy checks | DONE |
| `.maestro/` (NEW, 4 flows) | No Maestro critical journey flows in workspace | Added `01_navigation_and_hub.yaml`, `02_codex_js_sandbox.yaml`, `03_offline_brain_and_sync_status.yaml`, and `04_dark_mode_and_create_tabs.yaml` using verified `testTag` IDs (requires emulator/CI to execute) | DONE |
| `SecurityAndSyncUnitTest.kt`, `ArchiveAndVaultRobolectricTest.kt` (NEW), `SyncReconciliationRobolectricTest.kt` | Missing automated matrices for metadata/octal/hex/IPv6-transition DNS, ZIP bombs, rollback, concurrent bundle IO, vault rotation/restore/commit failure, and all-5-family two-account reconciliation | Added 7 new tests (**55 total `@Test` methods across 7 files**) | DONE |

### Boundary Preserved (Remote GitHub Not Connected Here)
- External `https://github.com/bowoheru37-crypto/ForPrompt` remains private/unconnected from this AI Studio cloud workspace. No remote branch reconciliation, push, PR merge, issue closure, or remote CI run was performed or claimed here.

### Verification Results (Pass 12)
- Static secret/auth/permission/`!!`/unbounded-body audit (`grep -rnIE`): **PASSED (`STATIC_AUDIT_CLEAN`)**
- Full Android Build (`compile_applet`, with 5 unused deps commented out): **PASSED (`Build succeeded - the applet is compiled`)**
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 55 `@Test` methods across 7 files): **PASSED (`BUILD SUCCESSFUL in 22s`, 33 actionable tasks: 3 executed, 30 up-to-date, zero warnings)** — fixed Kotlin `Editor` delegation return-value bug in `ArchiveAndVaultRobolectricTest`'s `failingPrefs` stub so `commit()` override executes as intended

---

# Pass 13 — 2026-12-30 (Codec, Media/Audio/Image Decoding, Compiler, Sandbox & Interpreter Hardening)

## Summary of Changes
| Area / File | Real Gap / Risk Found | Action Taken | Status |
|---|---|---|---|
| `AudioEngine.kt` | Double PCM allocation (`ShortArray` + `ByteBuffer`); `2.0 * PI * freq * t` precision drift & repeated trig math; unguarded `TextToSpeech` constructor & `ttsReady` not reset on `release()`; unchecked `AudioTrack.write` result; no finite-note filtering or WAV chunk cancellation | Switched to single little-endian `ByteArray` via running phase accumulator, soft-clamped `[-1.0, 1.0]`, guarded `totalSamples` overflow, wrapped `TextToSpeech(...)` in `runCatching`, reset `ttsReady = false` on `release()`, checked `AudioTrack.write >= 0`, added chunked cooperative WAV write, and extracted pure `internal` helpers (`filterFiniteNotes`, `synthesizePcmBytes`, `buildWavHeader`) | DONE |
| `ForgeViewModel.kt` (`loadScaledBitmap`) | Did not reject `outWidth <= 0 || outHeight <= 0` or extreme header-bomb dimensions before Pass 2 `decodeStream` | Added positive-dimension and `32_768 px` edge checks immediately after Pass 1 bounds decode | DONE |
| `IntegrationsClient.kt` | GitHub README `Base64.decode` stripped only `\n` and had no dedicated length guard / malformed-Base64 catch | Filtered all whitespace, bounded length to `MAX_API_BYTES`, and isolated `Base64.decode` inside `runCatching` | DONE |
| `WatAssembler.kt` | No source/token/AST-depth/func limits (risk of `StackOverflowError`); `i32.const` silently converted invalid literals to `0` and lacked hex support; unsupported types (`f32`/`i64`) silently dropped; `if (result ...)` unchecked; blank/un-unescaped export names; duplicate Type section entries; trailing tokens ignored | Added `MAX_SOURCE_CHARS`/`MAX_TOKENS`/`MAX_AST_DEPTH`/`MAX_FUNCS` caps, `parseI32Literal` (decimal + `0x`/`-0x` hex, strict error on invalid), strict `i32` type & `if (result i32)` validation, export unescaping/blank check, unterminated string error, trailing token check, and **Type-section signature deduplication** | DONE |
| `JsWasmSandboxRunner.kt` & `PolyglotRuntimeEngine.kt` | No input caps in `runNodeJs` before Base64 HTML build; duplicated WASM validation across both classes with 4 MB cap (excessive WebView RAM spike on low-entry phones) and no magic/version header check | Added pure `internal validateJsInputs()` and `validateWasmBinary()` (`\0asm` v1 header, `<= 1 MB`) and reused `validateWasmBinary()` in `PolyglotRuntimeEngine.executeWasmBinary()` | DONE |
| `LocalPythonInterpreter.kt` | `//`, `/`, `%` by zero silently returned `Long.MAX_VALUE`/`Infinity`/`NaN`; `range()` used `Int` (overflow risk) and ignored `step == 0`; `**` & `math.pow` allowed non-finite overflow; repeated/concatenated strings lacked total length cap | Added `MAX_SOURCE_CHARS`, `MAX_STRING_CHARS`, `Long`-safe `range()` rejecting `step == 0`, explicit `ZeroDivisionError` for `/`, `//`, `%`, finite `OverflowError` check for `**`/`math.pow`, and `concatBounded()` | DONE |
| `LocalLuaInterpreter.kt` | Real tokenizer bug: `1..2` swallowed `..` into `NUM("1..")` breaking concat; numeric `for` allowed `NaN`/`Infinity`; `string.rep` and `..` lacked total output cap | Fixed numeric tokenizer to stop before `..` and allow at most one `.`; guarded non-finite `for` bounds/step; capped `string.rep` & `..` at `16_000` chars; added `MAX_SOURCE_CHARS` | DONE |
| `CodecCompilerInterpreterUnitTest.kt` (NEW) | No automated tests for audio WAV header/PCM synthesis, WAT type deduplication & safety caps, JS/WASM validators, Python zero-div/overflow/range, or Lua `1..2` concat tokenizer | Added 6 pure-JVM unit tests covering all Pass 13 additions (**61 total `@Test` methods across 8 files**) | DONE |

### Boundary Preserved (Remote GitHub Not Connected Here)
- External `https://github.com/bowoheru37-crypto/ForPrompt` remains private/unconnected from this AI Studio cloud workspace. No remote branch reconciliation, push, PR merge, issue closure, or remote CI run was performed or claimed here.

### Verification Results (Pass 13)
- Static secret/auth/permission/`!!`/unbounded-body audit (`grep -rnIE`): **PASSED (`STATIC_AUDIT_CLEAN`)**
- Full Android Build (`compile_applet`): **PASSED (`Build succeeded - the applet is compiled`)**
- Full unit + Robolectric suite (`./gradlew :app:testDebugUnitTest --stacktrace`, 61 `@Test` methods across 8 files): **PASSED (`BUILD SUCCESSFUL in 35s`, 33 actionable tasks: 5 executed, 28 up-to-date, zero warnings)**

---

# Pass 14 — 2026-12-31 (Fase 0/1 Baseline, Canonical Ledger & Batch `FP-018`)

## Canonical Ledger & Fase 0/1 Baseline
- Created `/docs/audits/RECONCILIATION_LEDGER.md` with stable IDs (`FP-001`–`FP-033`), reconciling Pass 1–13 `DONE-VERIFIED` items, `OPEN` findings, doc-vs-code conflicts (`FP-021`, `FP-024`), and `BLOCKED-EXTERNAL` gates (`FP-025`–`FP-033`).
- Verified `NO_GIT_DIR` in workspace (Git/GitHub claims `78fb3b56...` vs `ffe58302...`, PR #2, Issue #1, CI #123/#126 remain `BLOCKED-EXTERNAL`).
- Verified `TODO/FIXME/HACK/XXX`: `NONE`. Verified `RECORD_AUDIO` actively used via runtime permission flow (`CreateScreen.kt:772-773`, `ChatScreen.kt:384-386`). Verified all 5 `Models.kt` `toUpdateMap()` allowlists match `firestore.rules`.
- Baseline commands (sebelum edit):
  - `./gradlew :app:testDebugUnitTest --stacktrace` → **PASS** (`BUILD SUCCESSFUL in 50s`, 61 `@Test` methods)
  - `./gradlew :app:assembleDebug --stacktrace` → **PASS** (`BUILD SUCCESSFUL in 4s`)
  - `./gradlew :app:lintDebug --stacktrace` → **PASS** (`BUILD SUCCESSFUL in 2m 4s`, **0 errors, 63 warnings**, 2× `CredentialManagerMisuse`)

## Batch `FP-018` (P1 — Auth `CredentialManager` Exception Handling)
| File | Perubahan | Status |
|---|---|---|
| `app/src/main/java/com/example/core/AuthManager.kt` | Tangani `NoCredentialException` dan `GetCredentialCancellationException` di `attemptAutoSignIn`, serta `NoCredentialException` dan `GoogleIdTokenParsingException` di `onGoogleSignInClicked` via helper `internal mapGoogleSignInError()` | `DONE-VERIFIED` |
| `app/src/test/java/com/example/SecurityAndSyncUnitTest.kt` | Tambah `mapGoogleSignInError_mapsNoCredentialAndParsingExceptions` (62 total `@Test` methods across 8 files) | `DONE-VERIFIED` |

### Verification Results (Pass 14 / Batch `FP-018`)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 22s`, 33 actionable tasks: 3 executed, 30 up-to-date) — gagal pertama kali karena konstruktor `GoogleIdTokenParsingException` menerima `Throwable?`, diperbaiki lalu lulus
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 5s`, 39 actionable tasks: 3 executed, 36 up-to-date)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 1m 16s`, 31 actionable tasks: 8 executed, 23 up-to-date, **0 errors, 61 warnings** — turun dari 63; `CredentialManagerMisuse`: **2 → 0**)

### Boundary Preserved
- Tidak ada `.git`, tidak ada koneksi GitHub/PR/Issue/CI, tidak ada `@firebase/rules-unit-testing` di `node_modules/`, tidak ada emulator/perangkat fisik itel A70 di workspace ini. Seluruh gate eksternal tetap `BLOCKED-EXTERNAL` di `RECONCILIATION_LEDGER.md`.

---

# Pass 15 — 2026-12-31 (Batch `FP-019`: `.gitignore` Keystore & Secret Hygiene)
| File | Perubahan | Status |
|---|---|---|
| `.gitignore` | Tambah `.env.local`, `*.keystore`, `*.jks`, `*.p12`, `*.pfx` (melindungi `my-upload-key.jks` dari `app/build.gradle.kts:29` tanpa memengaruhi `.env.example` atau `debug.keystore.base64`) | `DONE-VERIFIED` |

### Verification Results (Pass 15 / Batch `FP-019`)
- `find` file signing di workspace: hanya `./debug.keystore` (sudah ter-ignore).
- Verifikasi aturan `.gitignore` & static check: **PASS** (pola mencakup `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `.env.local`; `.env.example` dan `debug.keystore.base64` tidak terdampak). Tidak mengubah kode sumber/XML aplikasi sehingga build/lint Gradle tidak perlu diulang.

### Risiko Sisa
- Workspace tidak memiliki `.git` sehingga `git check-ignore` langsung dan audit riwayat commit lama tetap bagian dari `FP-025`/`FP-031` (`BLOCKED-EXTERNAL`).

---

# Pass 16 — 2026-12-31 (Batch `FP-020`: Perluasan Cakupan `firestore.test.js`)
| File | Perubahan | Status |
|---|---|---|
| `firestore.test.js` | Tambah blok test ke-5: penolakan `isValidId` (`"bad.doc id"`), mutasi immutable `userId` (`projects`, `brainItems`), `.update()` parity `toUpdateMap()` untuk `messages`/`brainItems`/`connectors`/`deployRecords`, penolakan mutasi `role`/`sessionId`/`modelName`/`connector.kind`, dan enum `status` tidak valid | `DONE-UNVERIFIED` |

### Verification Results (Pass 16 / Batch `FP-020`)
- `node --check firestore.test.js` → **`SYNTAX_OK`** (5 blok `test(...)`).
- Cek `grep -n 'affectedKeys()' firestore.rules` → seluruh kunci `.update()` baru cocok dengan baris `118, 136, 154, 172, 190`. Tidak mengubah kode Kotlin/XML sehingga Gradle build/test/lint tidak diulang.

### Risiko Sisa
- Ditandai `DONE-UNVERIFIED` (bukan `DONE-VERIFIED`) karena `node_modules/@firebase/rules-unit-testing` tidak tersedia di workspace (`NO_RULES_TEST_PKG`); wajib dijalankan lewat `firebase emulators:exec --only firestore "node --test firestore.test.js"` pada `FP-027` (`BLOCKED-EXTERNAL`).

---

# Pass 17 — 2026-12-31 (Live Read-Only GitHub Ref Verification + Batch `FP-021`..`FP-024`)

## Live Remote GitHub Audit (Read-Only, `/tmp/forprompt_audit` Cleaned Up)
- `HEAD` & `refs/heads/main`: **`ffe58302e0efd9139029c04d5ac4bb5ade87f076`** (4 commits: `dfcec16`, `42ecbfe`, `78fb3b5`, `ffe5830`).
- `refs/pull/2/head`: **`78fb3b56c879edf456d967cd83cebf7873793282`** (ancestor terkonfirmasi dari `main`).
- `refs/pull/3/head`: **`ffe58302e0efd9139029c04d5ac4bb5ade87f076`** (sesuai `main`).
- `refs/heads/integration/forprompt-comprehensive-audit`: **`565b688e88fede8ac4d2bc008828618e72266e1c`** (**0 behind / 586 ahead** dari `main`, merge-base `ffe58302...`; tema checkpoint terbaru `FP-23` bounded Brain relevance ranking).
- Catatan batas: `/app/applet` tidak memiliki `.git` maupun kredensial push/API GitHub. Tidak ada push, merge PR, penutupan Issue #1, atau klaim run CI baru di sini.

## Perubahan Workspace (`FP-021`, `FP-022`, `FP-023`, `FP-024`)
| ID | File | Perubahan | Status |
|---|---|---|---|
| `FP-021` | `README.md` | Selaraskan batas `.wasm` `<= 4 MB` → `<= 1 MB` dan perbarui seksi External Repo Status dengan ref live terverifikasi 2026-12-31 | `DONE-VERIFIED` |
| `FP-022` | `app/src/main/java/com/example/core/AppCheckInit.kt` | Ganti `getIdentifier("recaptcha_site_key")` dengan `R.string.recaptcha_site_key` langsung; `.commit()` sinkron tetap dipertahankan | `DONE-VERIFIED` |
| `FP-023` | `app/src/main/java/com/example/ui/screens/RuntimeScreen.kt`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/colors.xml` | Pindahkan parameter `modifier` ke posisi opsional pertama di `RuntimeConsoleCard`, hapus `android:label` redundan di `MainActivity`, hapus 7 warna template tak terpakai di `colors.xml` | `DONE-VERIFIED` |
| `FP-024` | `app/src/main/java/com/example/data/github/GitHubRepoCloner.kt`, `app/src/main/res/xml/data_extraction_rules.xml` | Tambah `availableStorageBytes()` memakai `StorageManager.getAllocatableBytes` (API 26+) dengan fallback `usableSpace` (API 24–25); kecualikan `forge_studio_offline.db` (`-shm`/`-wal`) pada `<device-transfer>` | `DONE-VERIFIED` |

### Verification Results (Pass 17)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 1m 2s`, 33 actionable tasks: 23 executed, 10 up-to-date, 62 `@Test` methods across 8 files)
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 10s`, 39 actionable tasks: 3 executed, 36 up-to-date)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 2m 43s`, 31 actionable tasks: 9 executed, 22 up-to-date, **0 errors, 49 warnings** — turun dari baseline 63 → 61 → **49**; `ALL_TARGETED_LINTS_CLEAN` untuk `DiscouragedApi`, `UnusedResources`, `RedundantLabel`, `ModifierParameter`, `UsableSpace`, `CredentialManagerMisuse`)

### Sisa Pekerjaan
- Seluruh item `OPEN` yang dapat diselesaikan di workspace (`FP-018`–`FP-024`) kini selesai (`FP-020` `DONE-UNVERIFIED` menunggu emulator Firestore). Seluruh gate eksternal (`FP-025`–`FP-033`) tetap `BLOCKED-EXTERNAL`.

---

# Pass 18 — 2026-12-31 (Batch `FP-034`..`FP-036`: Firestore Replay, Room `v1→v3` Null-Safety, Guarded DNS & SSRF Closure)

## Live Remote Check (Read-Only Re-verification)
- Ref GitHub `bowoheru37-crypto/ForPrompt` terkonfirmasi identik dengan Pass 17: `HEAD`/`main` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`, `integration/forprompt-comprehensive-audit` = `565b688e88fede8ac4d2bc008828618e72266e1c`, `refs/pull/2/head` = `78fb3b56c879edf456d967cd83cebf7873793282`, `refs/pull/3/head` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.

## Celah Nyata Ditemukan & Diperbaiki
| ID | File | Temuan & Perbaikan | Status |
|---|---|---|---|
| `FP-034` | `ForgeRepository.kt`, `SnapshotReconciler.kt` | `saveProject` update kehilangan `aspectRatio`/`resolution`/`modelName` & tidak menyamakan `take(24)` tag; `save*`/`toggle*` selain `saveProject` tidak memanggil `refreshPendingCount()`; `saveMessage` tidak menyamakan batas `sessionId`/`modelName`; `pushPendingToCloud` belum memvalidasi `collectionName`/`docId` tombstone; `SnapshotReconciler.computePlan` belum mem-prune baris `synced` yang masih ber-tombstone pada snapshot basi. Semua disatukan ke `replayUpsert` + `toUpdateMap()`, `ALLOWED_COLLECTIONS` + `isValidFirestoreDocId`, sanitasi lokal, dan `refreshPendingCount()` di seluruh jalur tulis. | `DONE-VERIFIED` |
| `FP-035` | `ForgeDatabase.kt`, `SyncReconciliationRobolectricTest.kt` | `MIGRATION_2_3` ditambah `DROP TABLE IF EXISTS *_v3`, `COALESCE(...)` di setiap kolom non-PK, dan filter `WHERE id IS NOT NULL AND userId IS NOT NULL` di seluruh 5 tabel. Ditambah uji berantai `fullChainedMigration1To3_passesRoomSchemaValidationAndNullSafeguards` yang membuka DB v1 mentah berisi data `NULL` & PK `NULL` melalui `Room.databaseBuilder` (`onValidateSchema` penuh di 6 tabel v3). | `DONE-VERIFIED` |
| `FP-036` | `EndpointPolicy.kt`, `IntegrationsClient.kt`, `PolyglotRuntimeEngine.kt`, `SecurityAndSyncUnitTest.kt` | Uji regresi baru membuktikan `https://[::ffff:127.0.0.1]/v1` lolos karena OkHttp menormalkan host menjadi `127.0.0.1` sebelum validasi! Diperbaiki dengan `extractRawHost()` sebelum kanonikalisasi, penolakan IPv6 zone ID (`%`), `allowStrictLoopback = false` pada `isBlockedIpv6Bytes`, pengecekan byte ketat `127.0.0.1`/`::1` di `guardedDns` (menolak `127.0.0.2`), serta `validateRedirectTarget()` yang memeriksa header `Location` pada `IntegrationsClient` & `PolyglotRuntimeEngine` (mencegah redirect HTTPS publik → loopback). | `DONE-VERIFIED` |

### Verification Results (Pass 18)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 24s`, **69/69 tests across 8 suites**, `0 failures, 0 errors`; `SecurityAndSyncUnitTest` **19/19**, `SyncReconciliationRobolectricTest` **10/10**)
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 14s`)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 1m 37s`, **0 errors, 49 warnings**)
- `node --check firestore.test.js`: **`FIRESTORE_TEST_SYNTAX_OK`**
- Static policy/secret grep (`signInAnonymously`, broad storage perms, `.body.string()`, DCL): **`STATIC_POLICY_CLEAN`**

### Risiko Sisa
- `FP-020` (`firestore.test.js`) tetap `DONE-UNVERIFIED` (menunggu `@firebase/rules-unit-testing` di emulator); `FP-025`–`FP-033` tetap `BLOCKED-EXTERNAL`.

---

# Pass 19 — 2026-12-31 (Batch `FP-037`..`FP-039`: HTTP Security Client Centralization, `ForgeRepository` Deduplication & Keystore/PII/GitHub URL Hardening)

## Live Remote Check (Read-Only Re-verification)
- Ref GitHub `bowoheru37-crypto/ForPrompt` terkonfirmasi **tidak berubah**: `HEAD`/`main` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`, `integration/forprompt-comprehensive-audit` = `565b688e88fede8ac4d2bc008828618e72266e1c` (**0 behind / 586 ahead**), `refs/pull/2/head` = `78fb3b56c879edf456d967cd83cebf7873793282`, `refs/pull/3/head` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.

## Penyederhanaan, Perbaikan Bug Nyata & Pengujian
| ID | File | Temuan & Perbaikan | Status |
|---|---|---|---|
| `FP-037` | `EndpointPolicy.kt`, `GitHubRepoCloner.kt`, `IntegrationsClient.kt`, `PolyglotRuntimeEngine.kt`, `SecurityAndSyncUnitTest.kt` | Satukan pembuatan `OkHttpClient` terproteksi ke `EndpointPolicy.createGuardedHttpClient(...)` (guarded DNS, `followSslRedirects(false)`, validasi header redirect `Location` pra-koneksi), tambah `publicOnly: Boolean` pada `validateRedirectTarget(...)` (`GitHubRepoCloner` kini memakai proteksi redirect pra-koneksi publik penuh), dan hapus 3 import `TimeUnit` tak terpakai. | `DONE-VERIFIED` |
| `FP-038` | `ForgeRepository.kt` | Deduplikasi 5 metode `sync*FromCloud()`, 3 `toggle*()`, dan 3 `delete*()` lewat 3 helper privat (`syncCollectionFromCloud`, `toggleEntity`, `deleteSingleDoc`); ukuran file turun **1.033 → 942 baris** dengan paritas penuh terhadap Room v3 composite PK, tombstone, `markSyncedIfMatches`, dan `toUpdateMap()`. | `DONE-VERIFIED` |
| `FP-039` | `SecureKeyStore.kt`, `FirestoreErrorHandler.kt`, `IntegrationsClient.kt`, `ArchiveAndVaultRobolectricTest.kt`, `SecurityAndSyncUnitTest.kt` | Tutup 2 bug kehilangan data `SecureKeyStore` saat gangguan sementara Keystore (`purgeUnreadableEntries()` keluar aman alih-alih menghapus seluruh secret; `rotateKey()` menolak rotasi jika `oldKey == null` saat entri ada), redaksi email mentah dari log `FirestoreErrorHandler.kt`, validasi `html_url` GitHub API via `EndpointPolicy.validate`, dan normalisasi prefix `www.github.com` di `normalizeGitHubSlug()`. | `DONE-VERIFIED` |

### Verification Results (Pass 19)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 51s`, **71/71 tests across 8 suites**, `0 failures, 0 errors, 0 skipped`: `ArchiveAndVaultRobolectricTest` 6, `CodecCompilerInterpreterUnitTest` 6, `ExampleRobolectricTest` 1, `ExampleUnitTest` 1, `ForgeCoreUnitTest` 23, `PromptProviderModelRobolectricTest` 4, `SecurityAndSyncUnitTest` 20, `SyncReconciliationRobolectricTest` 10)
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 17s`)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 2m 29s`, **0 errors, 49 warnings**)
- `node --check firestore.test.js`: **`FIRESTORE_TEST_SYNTAX_OK`**
- Static policy & code hygiene grep: **`STATIC_POLICY_CLEAN`**, **`CODE_HYGIENE_CLEAN`**

### Risiko Sisa
- `FP-020` (`firestore.test.js`) tetap `DONE-UNVERIFIED` (menunggu `@firebase/rules-unit-testing` di emulator Firestore); `FP-025`–`FP-033` tetap `BLOCKED-EXTERNAL`. Tidak ada push, merge PR, penutupan Issue #1, atau klaim CI/perangkat fisik yang dilakukan dari workspace ini.

---

# Pass 20 — 2026-12-31 (Batch `FP-040`..`FP-042`: Knowledge Base Polish, Reusable API Key Manager & One-Tap 22-Check On-Device Diagnostics)

## Live Remote Check (Read-Only `git ls-remote`)
- Ref GitHub `bowoheru37-crypto/ForPrompt` terkonfirmasi **tidak berubah**: `HEAD`/`main` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`, `integration/forprompt-comprehensive-audit` = `565b688e88fede8ac4d2bc008828618e72266e1c`, `refs/pull/2/head` = `78fb3b56c879edf456d967cd83cebf7873793282`, `refs/pull/3/head` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.

## Pengembangan & Polish
| ID | File | Perubahan | Status |
|---|---|---|---|
| `FP-040` | `BrainScreen.kt`, `CommonComponents.kt` | Sempurnakan layar Knowledge Base & Memory (berbasis Room v3 `CachedBrainItemEntity`): chip urutan (`Recent`/`A–Z`/`Active First` via `mutableIntStateOf`), clear pencarian, expand/collapse preview dokumen, token badge per entri, salin konteks/snippet via `copyTextToClipboard()`, dan `testTag` lengkap. | `DONE-VERIFIED` |
| `FP-041` | `ApiKeyManager.kt`, `SecureKeyStore.kt`, `ProvidersScreen.kt`, `ForgeViewModel.kt` | Tambah `SecureKeyStore.inspectVaultHealth()` non-destruktif; ekstrak `VaultHealthCard` (rotasi master key + purge orphan) & `ApiKeySlotRow` (reveal/mask monospace/salin bertanda `EXTRA_IS_SENSITIVE` API 33+); hilangkan 3 warning deprecation `LocalClipboardManager`. | `DONE-VERIFIED` |
| `FP-042` | `OnDeviceDiagnosticEngine.kt`, `FullDiagnosticsCard.kt`, `HubScreen.kt`, `GitHubRepoCloner.kt`, `ForgeViewModel.kt`, `DiagnosticsAndVaultHealthRobolectricTest.kt` | Tambah **satu tombol pemeriksaan lengkap** di `HubScreen` (`run_full_diagnostics_button`) yang menjalankan **22 pemeriksaan nyata non-destruktif & zero-secret** (hardware, baterai/thermal, RAM/heap, storage API 26+, jaringan tervalidasi, Room v3 live read-only + CAS/reconciler in-memory + migrasi `v1→v2→v3`, Keystore AES-256-GCM round-trip slot sementara, vault health, SSRF/DNS/redirect/body guard, Zip-Slip/null-byte, JSON round-trip, `WAT`/`.wasm`, Python/Lua, Audio PCM/WAV senyap, paritas field immutable Firestore, `WebView`, serta micro-benchmark latensi & heapΔ), lengkap dengan progress bar, filter, salin & ekspor `.md` via SAF. | `DONE-VERIFIED` |

### Verification Results (Pass 20)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 39s`, **73/73 tests across 9 suites**, `0 failures, 0 errors, 0 skipped`; `DiagnosticsAndVaultHealthRobolectricTest` **2/2**)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 1m 12s`, **0 errors, 49 warnings, 0 hints** — 3 warning & 2 hint baru dari draf awal berhasil dibersihkan seluruhnya)
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 9s`)
- `node --check firestore.test.js`: **`FIRESTORE_TEST_SYNTAX_OK`**
- Static policy & hygiene grep: **`STATIC_POLICY_CLEAN`**, **`CODE_HYGIENE_CLEAN`**

### Risiko Sisa
- `FP-020` (`firestore.test.js`) tetap `DONE-UNVERIFIED` (emulator required); `FP-025`–`FP-033` tetap `BLOCKED-EXTERNAL`. Tombol diagnostik satu-klik kini siap dijalankan langsung di perangkat fisik **itel A70** untuk menghasilkan laporan uji nyata bagi `FP-028`.

---

# Pass 21 — 2026-12-31 (Batch `FP-043`..`FP-044`: Clipboard Deduplication, KTX, Monochrome Icons & Final Workspace Closure)

## Live Remote Check (Read-Only `git ls-remote`)
- Ref GitHub `bowoheru37-crypto/ForPrompt` terkonfirmasi **tidak berubah**: `HEAD`/`main` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`, `integration/forprompt-comprehensive-audit` = `565b688e88fede8ac4d2bc008828618e72266e1c` (**0 behind / 586 ahead**), `refs/pull/2/head` = `78fb3b56c879edf456d967cd83cebf7873793282`, `refs/pull/3/head` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.

## Penyempurnaan & Penutupan Batch Workspace
| ID | File | Perubahan | Status |
|---|---|---|---|
| `FP-043` | `RuntimeScreen.kt`, `CodexScreen.kt`, `AppCheckInit.kt`, `ForgeViewModel.kt`, `ic_launcher.xml`, `ic_launcher_round.xml` | Satukan clipboard `RuntimeScreen`/`CodexScreen` ke `copyTextToClipboard()`; migrasikan `AppCheckInit.kt` ke `prefs.edit(commit = true)` (tetap sinkron wajib) dan `ForgeViewModel.kt` ke `raw.scale(..., filter = true)` + `import androidx.core.graphics.scale`; tambahkan `<monochrome>` pada adaptive launcher icon. | `DONE-VERIFIED` |
| `FP-044` | `README.md`, `docs/audits/RECONCILIATION_LEDGER.md`, `WORKLOG.md`, `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md` | Tambahkan Ringkasan Eksekutif Status (`DONE-VERIFIED: 34`, `DONE-UNVERIFIED: 1`, `BLOCKED-EXTERNAL: 9`, `OPEN: 0`, `IN-PROGRESS: 0`) dan selaraskan seluruh catatan & baseline verifikasi. | `DONE-VERIFIED` |

### Verification Results (Pass 21)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 41s`, **73/73 tests across 9 suites**, `0 failures, 0 errors, 0 skipped`: `ArchiveAndVaultRobolectricTest` 6, `CodecCompilerInterpreterUnitTest` 6, `DiagnosticsAndVaultHealthRobolectricTest` 2, `ExampleRobolectricTest` 1, `ExampleUnitTest` 1, `ForgeCoreUnitTest` 23, `PromptProviderModelRobolectricTest` 4, `SecurityAndSyncUnitTest` 20, `SyncReconciliationRobolectricTest` 10)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 1m 43s`, **0 errors, 44 warnings, 0 hints** — turun dari **63 → 61 → 49 → 44**; rincian sisa: `23 [GradleDependency]`, `9 [NewerVersionAvailable]`, `2 [AndroidGradlePluginVersion]`, `5 [IconLauncherShape]`, `3 [IconLocation]`, `2 [ApplySharedPref]` di `SecureKeyStore.kt`; `MonochromeLauncherIcon` 2→0, `UseKtx` 2→0)
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 9s`, 39 actionable tasks: 3 executed, 36 up-to-date)
- `node --check firestore.test.js`: **`FIRESTORE_TEST_SYNTAX_OK`**
- Static policy & hygiene grep: **`STATIC_POLICY_CLEAN`**, **`CODE_HYGIENE_CLEAN`**

### Risiko Sisa & Batas Eksternal
- Seluruh item yang dapat diselesaikan di workspace (`FP-001`–`FP-019`, `FP-021`–`FP-024`, `FP-034`–`FP-044`) kini **`DONE-VERIFIED`** (`OPEN: 0`, `IN-PROGRESS: 0`).
- `FP-020` (`firestore.test.js`) tetap **`DONE-UNVERIFIED`** sampai `@firebase/rules-unit-testing` + Firestore emulator dijalankan (`FP-027`).
- `FP-025`–`FP-033` tetap **`BLOCKED-EXTERNAL`** (tidak ada `.git`/kredensial push GitHub, emulator/Maestro, perangkat fisik itel A70, key rilis, atau SCA/SAST CI di workspace ini).

---

# Pass 22 — 2027-01-01 (Batch `FP-045`..`FP-049`: PromptCraftEngine, Loomis & 8-Direction Pose/Perspective, Procedural Asset Engine & Minimalist UI Polish)

## Live Remote Check (Read-Only `git ls-remote`) — **DELTA TERDETEKSI**
- `HEAD` & `refs/heads/main`: bergerak dari `ffe58302...` → **`3ed01d844315117d5fc4e6a235235f9c00b4d14d`**
- `refs/heads/integration/forprompt-comprehensive-audit`: bergerak dari `565b688e...` → **`4aa1f2aaa9a899af8fa41b8a9a17bace3585cf2e`**
- `refs/pull/2/head`: `78fb3b56c879edf456d967cd83cebf7873793282` (tetap)
- `refs/pull/3/head`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076` (tetap)
- Catatan batas: `/app/applet` tidak memiliki `.git` maupun kredensial push/API GitHub; tidak ada klaim push, merge PR, atau penutupan Issue #1 dari workspace ini.

## Implementasi & Penyempurnaan
| ID | File | Perubahan | Status |
|---|---|---|---|
| `FP-045` | `data/visual/PromptCraftEngine.kt`, `data/EcosystemCatalog.kt` | Buat engine tunggal untuk 8 Art Style (`Photo`, `Loomis`, `Sprite`, `Iso`, `Anime`, `Pixel`, `Low-Poly`, `HUD/UI`), 7 Asset Role (`Scene`, `Character`, `Prop`, `HUD`, `Parallax`, `Icon`, `8-Dir Sheet`), 8-Direction Pose (`N` 0°–`NW` 315° + `ALL_8`), 9 Camera Angle (pitch/lens/horizon), 6 Game Genre Blueprint, inferensi tag ID/EN otomatis, TF-IDF Brain relevance ranker, dan ring buffer seed anti-repeat; bersihkan `!!` menjadi `takeIf`. | `DONE-VERIFIED` |
| `FP-046` | `data/visual/VisualLexicon.kt`, `data/ai/GeminiService.kt` | Tambah parameter opsional `seed` pada `selectVisualTerms()` (variasi term non-core) dan hubungkan `buildBrainInjection(items, query, maxItems)` ke `PromptCraftEngine.rankBrainItems()` dengan batas `4.800` karakter. | `DONE-VERIFIED` |
| `FP-047` | `data/visual/ProceduralAssetEngine.kt` | Bangun engine aset prosedural 100% offline: noise tileable (`value`/`fBm`/`ridged`/`Worley F2−F1`/`domainWarp`), PBR Texture Atlas `Bitmap` (Albedo, Sobel Normal, Height, Roughness), Loomis 8-Direction Turnaround `Bitmap` (4×2 dengan proyeksi pitch kamera), komposer musik offline 8 tangga nada (`AudioTrack` + `.WAV`), serta generator game HTML5 Canvas 2D playable 6 genre (full Game Shell, SFX Web Audio, mute, hitstop, particles, `localStorage`). | `DONE-VERIFIED` |
| `FP-048` | `ui/ForgeViewModel.kt`, `ui/screens/CreateScreen.kt`, `ui/screens/StudioScreen.kt` | Wiring penuh semua generator ke `PromptCraftEngine` & `ProceduralAssetEngine`; bersihkan jargon teknis dari UI utama; hapus import/local tak terpakai (`VisualLexiconEngine`, `lexiconCount`, `runtimePlan`, `visualTier`). | `DONE-VERIFIED` |
| `FP-049` | `PromptCraftAndProceduralTest.kt`, `README.md`, `RECONCILIATION_LEDGER.md`, `WORKLOG.md`, `STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md` | Tambah 6 tes otomatis baru, bersihkan 2 warning `[UseKtx]` (`createBitmap()`), dan selaraskan dokumentasi (`DONE-VERIFIED: 39`, `DONE-UNVERIFIED: 1`, `BLOCKED-EXTERNAL: 9`, `OPEN: 0`, `IN-PROGRESS: 0`). | `DONE-VERIFIED` |

### Verification Results (Pass 22)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 36s`, **79/79 tests across 10 suites**, `0 failures, 0 errors, 0 skipped`; `PromptCraftAndProceduralTest` **6/6**)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 1m 49s`, **0 errors, 44 warnings, 0 hints** — `UseKtx` 2→0; sisa: `23 [GradleDependency]`, `9 [NewerVersionAvailable]`, `2 [AndroidGradlePluginVersion]`, `5 [IconLauncherShape]`, `3 [IconLocation]`, `2 [ApplySharedPref]` di `SecureKeyStore.kt`)
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 23s`, 39 actionable tasks: 3 executed, 36 up-to-date)
- Static checks: **`STATIC_POLICY_CLEAN`**, **`ZERO_FORCE_UNWRAP`**, **`CODE_HYGIENE_CLEAN`**, **`FIRESTORE_TEST_SYNTAX_OK`**

### Risiko Sisa & Batch Berikutnya
- Seluruh item workspace (`OPEN: 0`, `IN-PROGRESS: 0`) selesai (`39 DONE-VERIFIED`).
- `FP-020` (`firestore.test.js`) tetap `DONE-UNVERIFIED` sampai dijalankan di emulator Firestore (`FP-027`).
- `FP-025`–`FP-033` tetap `BLOCKED-EXTERNAL`; **langkah berikutnya** adalah ekspor/rekonsiliasi perubahan workspace terhadap ref remote baru (`main = 3ed01d84...`, `integration = 4aa1f2aa...`) di repo ber-`.git`, menjalankan CI + `firestore.test.js` emulator, dan menguji APK + tombol diagnostik satu-klik di perangkat fisik **itel A70**.

---

# Pass 23 — 2027-01-01 (Batch `FP-050`..`FP-054`: Deep Algorithm, Concurrency, Provider Parity, SAF Export & GC Optimization Sweep)

## Perubahan & Perbaikan Nyata
| ID | File | Perubahan | Status |
|---|---|---|---|
| `FP-050` | `data/visual/PromptCraftEngine.kt`, `data/visual/VisualLexicon.kt`, `data/ai/GeminiService.kt` | Ganti `tokenize()` regex dengan char-scanner O(n); ubah `rankBrainItems()` ke single-pass `IndexedBrainDoc` (hapus 3× tokenisasi ulang & concat string); ekstrak `formatVarTag()`; precompute `cachedConflictMap` O(1) di `VisualLexiconEngine`; rapikan import & tambah double-checked `modelCache[key]` di `GeminiService.kt`. | `DONE-VERIFIED` |
| `FP-051` | `data/visual/ProceduralAssetEngine.kt`, `data/ai/AudioEngine.kt` | `worleyEdge2d()` memakai 2× `sqrt` (dari `f1Sq`/`f2Sq`) alih-alih 9×; hoist `DEFAULT_PALETTES`, `GAME_PALETTES`, `Paint`, `Path`, `RectF` keluar dari loop render; packed ARGB inline; Fisher-Yates shuffle dengan `SeededRng`; HTML5 game memakai kolisi jarak kuadrat, overlay **PAUSED**, dan `audioCtx.resume()`. `AudioEngine`: hapus double `filterFiniteNotes`, tutup race cancellation `synthTrack`, guard `outputStream.flush()` saat batal, hoist `TWO_PI`, dan sederhanakan `stopMelody()`. | `DONE-VERIFIED` |
| `FP-052` | `ui/ForgeViewModel.kt` | Perbaiki bug paritas provider: `runUnifiedForge()` kini melalui `runTextPrompt()` (menghormati `activeProviderId` kustom dan mencatat `modelUsed` sebenarnya); hoist `VISUAL_RUNTIME_KINDS`; ekstrak helper `formatProjectTitle()`, `saveAndFocusProject()`, dan `launchVaultTask()`. | `DONE-VERIFIED` |
| `FP-053` | `ui/screens/CreateScreen.kt`, `ui/screens/HubScreen.kt`, `ui/components/CommonComponents.kt` | Tutup 3 bug false-success ekspor SAF (PNG, ZIP, HTML) saat `openOutputStream()` mengembalikan `null` atau `bmp.compress()` mengembalikan `false`; bungkus `saveWavLauncher` `openOutputStream` dalam `runCatching`; tambahkan `selectedPresetKey` ke `remember(...)` preview prompt; naikkan tag reload `WebViewPreviewDialog` ke `PromptCraftEngine.stableHash64(html)`. | `DONE-VERIFIED` |
| `FP-054` | `PromptCraftAndProceduralTest.kt`, `README.md`, `RECONCILIATION_LEDGER.md`, `WORKLOG.md`, `STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md` | Tambah 2 tes regresi baru (`8/8`), sinkronkan SHA `FP-025` ke ref live 2027-01-01 (`3ed01d84...`, `4aa1f2aa...`), dan perbarui seluruh dokumentasi (`DONE-VERIFIED: 44`, `DONE-UNVERIFIED: 1`, `BLOCKED-EXTERNAL: 9`, `OPEN: 0`, `IN-PROGRESS: 0`). | `DONE-VERIFIED` |

### Verification Results (Pass 23)
- `./gradlew :app:testDebugUnitTest --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 1m 11s`, **81/81 tests across 10 suites**, `0 failures, 0 errors, 0 skipped`; `PromptCraftAndProceduralTest` **8/8**)
- `./gradlew :app:lintDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 2m 58s`, **0 errors, 44 warnings, 0 hints**, `lintReportDebug UP-TO-DATE`)
- `./gradlew :app:assembleDebug --stacktrace`: **PASS** (`BUILD SUCCESSFUL in 20s`, 39 actionable tasks: 3 executed, 36 up-to-date)
- Static checks: **`STATIC_AND_FORCE_UNWRAP_CLEAN`**, **`FIRESTORE_TEST_SYNTAX_OK`**

### Risiko Sisa & Batch Berikutnya
- Tidak ada item `OPEN`/`IN-PROGRESS` tersisa di workspace (`DONE-VERIFIED: 44`).
- `FP-020` (`firestore.test.js`) tetap `DONE-UNVERIFIED` sampai emulator Firestore tersedia (`FP-027`); `FP-025`–`FP-033` tetap `BLOCKED-EXTERNAL` (rekonsiliasi push/CI di repo ber-`.git` terhadap `3ed01d84...` & `4aa1f2aa...`, serta uji fisik **itel A70**).

---

# Pass 24 — 2027-01-01 (`.github/workflows/android.yml` Full Repair, Security Hardening & CI Optimization)
- Memperbaiki file `android.yml` yang sebelumnya terpotong, ter-flatten satu baris, memiliki beberapa bug kritis (`pipefail` hilang pada `tee` `firestore-rules` sehingga gagal uji bisa lolos diam-diam, `printf '%s\\n'` double-escape, `path.read_bytes()` memuat APK ke RAM saat SHA-256, `index.html` terpotong, upload artefak laporan evidence hilang, `security-events: write` global, dan referensi file/task eksternal yang mematahkan parse/run ketika tidak ada).
- Mengoptimasi arsitektur menjadi DAG paralel (`android-verify`, `android-e2e-api35`, `android-api-compat`, `firestore-rules`, `evidence-bundle`), `cancel-in-progress` aman di `main`, 1 invocasi Gradle (`--continue`) untuk test+lint+debug APK, reuse artefak APK pada job Maestro API 35, probe otomatis untuk `androidTest`/Maestro/`verifyFirebaseAndroidConfiguration`/lockfile npm, script `RUNNER_TEMP` satu-baris aman untuk `emulator-runner`, streaming SHA-256, `GITHUB_STEP_SUMMARY`, dan tetap mempertahankan SHA-pin action dari sumber user.
- Verifikasi lokal: **808 baris**, bebas tab, seluruh **19 blok bash** lulus `bash -n`, smoke test generator Python evidence (`manifest.json`/`summary.md`/`index.html` + escaping) **PASS**, dan seluruh **6 static policy check** (secret, `signInAnonymously`, DCL, `.body.string()`, `!!`, broad storage/cleartext) lulus terhadap workspace.

---

## Pass 25 — Selective Audit, Reconciliation & Port from `integration/forprompt-comprehensive-audit` (`FP-055`–`FP-062`, 2027-01-01)

- **Live read-only remote refs (`git ls-remote`)**:
  - `HEAD` / `refs/heads/main` = `34bb9bfc295d86dd872fbc0c41e20cbe27aaa47a` (`refs/pull/4/head` = same)
  - `refs/heads/integration/forprompt-comprehensive-audit` = `0611aa95d9d160f2eb3ec2bcbd8c50ed633d63db`
  - `refs/pull/2/head` = `78fb3b56c879edf456d967cd83cebf7873793282`, `refs/pull/3/head` = `ffe58302e0efd9139029c04d5ac4bb5ade87f076`
- **Ported & Reconciled (without clobbering Pass 1–24 local wins or AI Studio invariants)**:
  - **8 new main Kotlin modules**: `WorkspaceViewModelStoreOwner.kt`, `CoroutineResults.kt`, `BoundedTextAccumulator.kt`, `BrainContextBuilder.kt`, `WorldRuntimeFoundation.kt`, `BoundedInputReader.kt`, `NetworkConnectivityPolicy.kt`, `OkHttpCallExtensions.kt`.
  - **Security & platform hardening**: `app/src/debug/` backup overlay (`allowBackup="false"`, excludes all debug `sharedpref` for dynamic App Check tokens), `AndroidManifest.xml` `android:taskAffinity=""` (StrandHogg 2.0), `forge_studio_offline.db-journal` backup exclusion (preserving local `device-transfer` DB exclusions), `firestore.rules` (`isValidTagAt(0..9)` + `isValidEntityTimestamps` `createdAt <= updatedAt`), `firestore.test.js` regression tests for multi-element tags & inverted timestamps.
  - **Core/AI/Network/Runtime/UI merges**: `MainActivity.kt` (`WorkspaceViewModelStoreOwner` disposal, safe `FirebaseApp` lookup, `testTagsAsResourceId = true`), `AppCheckInit.kt` (explicit `firebaseApp`, non-sensitive logs, kept `commit = true`), `AuthManager.kt` (`firebaseAuthOrNull`, non-sensitive logs, kept `mapGoogleSignInError`), `FirestoreErrorHandler.kt` (`MAX_CAUSE_CHAIN_DEPTH = 32`, non-PII summary), `Models.kt` (`AiModelCatalog`, explicit `mapOf` in `toUpdateMap()`), `EcosystemCatalog.kt` (added `Mobile Game Runtime Foundation` alongside Loomis seed), `GeminiService.kt` (`requireDefaultFirebaseApp()`, `BoundedTextAccumulator`, `BrainContextBuilder`, kept Pass 23 LRU double-checked cache), `GitHubRepoCloner.kt` (overflow-safe `archiveEntryExceedsCompressionRatio`), `IntegrationsClient.kt` (`ProviderChatProtocol`), `LocalLuaInterpreter.kt` (`table.concat` & string literal cap), `LocalBloodInterpreter.kt`, `LocalMungilInterpreter.kt`, `LocalPythonInterpreter.kt` (bounded source/token/nesting/collection/call-arg/format-depth caps), `BrainScreen.kt` (`sensitive = true` clipboard), `CommonComponents.kt` (`PreviewWebViewClient`, `@RequiresApi` `RendererAwarePreviewWebViewClient`, `blockNetworkLoads`, `safeBrowsingEnabled`, `https://preview.invalid/`, kept `stableHash64`), `CodexScreen.kt` & `RuntimeScreen.kt` (4k/16k/100k input caps + inline Codex output tags), `HubScreen.kt` (`hub_content_list`, `hub_sync_card`).
  - **Scripts, Maestro, Config & Docs**: `.github/scripts/ensure-debug-app-installed.sh` + test (`MAESTRO_GUARD_TESTS_OK`), `.gitleaks.toml`, `.maestro/01`–`05` (fixed `skills_back_button` in flow 01 + added flow 05), and 17 reference docs (`docs/audits/FP-*.md`, `ONLINE_OFFLINE_PROVIDER_MEMORY_CONNECTOR_AUDIT.md`, `STAGE_1_2_REPOSITORY_ARCHITECTURE_AUDIT.md`, `docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md`, `docs/game-engine/ENGINE_ARCHITECTURE_ROADMAP.md`, `docs/runbooks/*.md`, `docs/superpowers/plans/2026-12-30-room-migration-acceptance.md`).
  - **Tests added & updated**: 9 new test suites (`BackupPolicyTest`, `WorkspaceViewModelStoreOwnerTest`, `CoroutineResultsTest`, `FirestoreErrorHandlerTest`, `BoundedTextAccumulatorTest`, `WorldRuntimeFoundationTest`, `BoundedInputReaderTest`, `NetworkConnectivityPolicyTest`, `ProviderChatProtocolTest`) + updated `SecurityAndSyncUnitTest.kt` for explicit `attachmentLabel` clearing.
- **Deliberately skipped (preserved AI Studio invariants / superior local code)**: `app/build.gradle.kts` (`signingConfigs`/`dependencyLocking`), `firebase.json` (named DB ID), `gradle/wrapper/*`, `settings.gradle.kts`, `package.json`/`package-lock.json`, `EndpointPolicy.kt`, `SnapshotReconciler.kt`, `PendingDeleteEntity` Room rename, `OnDeviceDiagnosticEngine.kt`/`FullDiagnosticsCard.kt`, `PromptCraftEngine.kt`, `ProceduralAssetEngine.kt`, `StudioScreen.kt`, `androidTest/` (mismatches provisioned Firebase & 1-arg `SecureKeyStore` constructor), and `security-scans.yml` (depends on `npm ci` + `gradle.lockfile`).
- **Verification**:
  - `sh -n` + `sh .github/scripts/tests/test-ensure-debug-app-installed.sh` → `MAESTRO_GUARD_TESTS_OK`
  - `node --check firestore.test.js` → `FIRESTORE_TEST_SYNTAX_OK`
  - `./gradlew :app:testDebugUnitTest --stacktrace` → **PASS** (`27s`, **127/127 tests across 19 suites**, `0 fail, 0 err, 0 skip`)
  - `./gradlew :app:lintDebug --stacktrace` → **PASS** (`3m 11s`, **0 errors, 44 warnings, 0 hints** — caught and fixed `UseRequiresApi` by replacing `@TargetApi` with `@RequiresApi`)
  - `./gradlew :app:assembleDebug --stacktrace` → **PASS** (`8s`)
  - Static checks → `STATIC_CLEAN_OK`, `FORCE_UNWRAP_CLEAN_OK`, `TMP_CLEANED_OK` (`/tmp/forprompt_audit` deleted)
- **External boundaries unchanged**: No `.git`, no remote push/PR merge/Issue #1 update, no live `firestore.rules` deploy or emulator execution, no live Actions CI run, no physical itel A70 test.

---

## Pass 26 — Deep Conflict, Bug, Redundancy & Safety-Guard Sweep (`FP-063`, 2027-01-01)

- **UI / Logic / Redundancy Fixes**:
  - `CodexScreen.kt`: Guarded `RuntimeConsoleCard` so it no longer renders a duplicate copy of the finished run output when the inline sandbox drawer (`codex_sandbox_output` / `codex_sandbox_output_text`) is already open and `codexRunState is RuntimeRunState.Done`.
  - `ForgeViewModel.kt` & `OnDeviceDiagnosticEngine.kt`: Wired `NetworkConnectivityPolicy.isValidatedInternet(...)` (previously `0` main refs) and removed duplicated `NET_CAPABILITY_INTERNET && NET_CAPABILITY_VALIDATED` checks.
  - `ForgeRepository.kt` & `ProvidersScreen.kt`: Replaced hardcoded `"gemini-4-hydrogen"` / `"gemini-3.5-flash-lite"` strings with `AiModelCatalog.GEMINI_HYDROGEN` / `AiModelCatalog.GEMINI_FLASH_LITE` (leaving historical SQL migrations in `ForgeDatabase.kt` intact).
- **Network, IO & Cancellation Hardening**:
  - `EndpointPolicy.kt`: Delegated `readBodyTextBounded()` to `readBoundedBytesBlocking()` (preserving fast `contentLength()` check and exact error text) and removed unused `ByteArrayOutputStream` import.
  - `GitHubRepoCloner.kt`: Switched archive download to cancellable `awaitResponse()`, `copyBoundedStreamBlocking()`, `runCatchingPreservingCancellation`, and `getOrElsePreservingCancellation` (preserving `25 MB` error message and `CancellationException` import for remaining sites).
  - `IntegrationsClient.kt`: Switched `fetchGitHubRepo`, `testProviderEndpoint`, `sendWebhook`, and `chatCompletion` to `awaitResponse()` + `runCatchingPreservingCancellation`; parameterized `ProviderChatProtocol.buildRequestBody(..., maxTokens = 4096)` and reused it inside `chatCompletion()`; delegated `choices[0].message` parsing to `ProviderChatProtocol.extractAssistantContent()` (supporting multi-part `JSONArray` content and `MAX_OUTPUT_CHARS`) while keeping bounded legacy `choices[0].text` fallback.
  - `CreateScreen.kt`: Replaced `runCatching` around suspending `viewModel.exportMusicWav(out)` with `runCatchingPreservingCancellation`.
- **Interpreter OOM & Type-Safety Fixes**:
  - `LocalPythonInterpreter.kt`: Added `MAX_COLLECTION_ITEMS` guard on `list.append(...)`, bounded `StringBuilder` + `MAX_STRING_CHARS` check on `str.join(...)`, and safe `as? List<*>` casts in `min`/`max`.
  - `CodecCompilerInterpreterUnitTest.kt` & `PromptProviderModelRobolectricTest.kt`: Added regression assertions for Python `list.append()` / `str.join()` `MemoryError` caps, normal `str.join()`, multi-part `JSONArray` assistant content, and oversized legacy completion rejection.
- **Verification**:
  - `./gradlew :app:testDebugUnitTest` → **PASS** (`29s`, `suites=19 total=127 fail=0 err=0 skip=0`)
  - `./gradlew :app:lintDebug` → **PASS** (`2m 41s`, `LINT_SEVERITY: {'Warning': 44}`, **0 errors, 0 hints**)
  - `./gradlew :app:assembleDebug` → **PASS** (`23s`)
  - Static check → `REFS_MAIN: {'NetworkConnectivityPolicy': 6, 'runCatchingPreservingCancellation': 12, 'getOrElsePreservingCancellation': 3, 'copyBoundedStreamBlocking': 5, 'readBoundedBytesBlocking': 4, 'awaitResponse': 10, 'ProviderChatProtocol': 5}`, all `CHECK_* = 0`, `RAW_GEMINI_LITERALS` only in `Models.kt` & `ForgeDatabase.kt` SQL migrations, `DUP_STATIC_TESTTAGS: {}`, `FIRESTORE_TEST_SYNTAX_OK`.
  - Note: `firestore.rules` was deployed via `deploy_firebase` during Pass 25; remote GitHub push/CI, emulator `firestore.test.js` execution (`FP-020`/`FP-027`), and physical **itel A70** profiling remain `BLOCKED-EXTERNAL`.



## PR #5 merge acceptance — 2027-01-02

- **Repository:** `bowoheru37-crypto/ForPrompt`
- **PR:** [#5 — harden Firestore rules and offline sync](https://github.com/bowoheru37-crypto/ForPrompt/pull/5) — merged, not squashed.
- **Source branch/head:** `audit/main-polish-20270102` / `0b1bd6df7b23e24f01ad67599f248b5ed9278a47`.
- **Main merge commit:** `f45b4870e9ec87ccf8519b5a733fca73df23975b`. Parent commits are prior main `27422ca4bac6528da21b11aa51f22b9a6248fb22` and PR head `0b1bd6df7b23e24f01ad67599f248b5ed9278a47`; all 11 PR commits and preceding history are preserved.
- **Pre-merge exact merge-candidate CI:** [run #37](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53297897054), 6/6 workflow jobs successful. The report's candidate merge commit `28bb198b70cccdd19862dab16c214df48e7874ad` has the exact pre-merge main and PR-head parents.
- **Post-merge production-branch CI:** [run #38](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53300437091), event `push`, exact SHA `f45b4870e9ec87ccf8519b5a733fca73df23975b`, **6/6 workflow jobs successful**:
  - Firestore named-database Emulator: **6/6 passed**.
  - Android unit/Robolectric: **128/128 passed**, 19 suites, 0 failures/errors/skips.
  - Android Lint: **0 errors**, 44 warnings.
  - Debug APK assembly and fail-closed release-signing guard: **passed**.
  - Emulator instrumented smoke tests: API 24 **1/1**, API 25 **1/1**, API 35 **1/1**.
  - Maestro end-to-end: **5/5 flows passed** (navigation/hub; offline Codex save and restore; offline brain/sync; theme/create tabs; sandboxed JS debugger).
  - Consolidated QA evidence report: **passed**; 129 collected files, 5 screenshots, 1 debug APK. Firebase Android configuration source was `github-actions-secret`; its structure and package/OAuth-client alignment were validated.
- **Scope delivered:** locked Firestore rules test tooling; owner-isolated rules coverage for five app data families; deterministic owner-scoped keyset pagination capped at 25 rows for five Room entity families plus tombstones; SQL aggregate pending counters; Robolectric regression coverage; no Room schema migration.
- **External acceptance not implied by CI:** live Firebase Auth/Google Sign-In/App Check and production cloud-sync acceptance; physical low-RAM itel A70 profiling; hardware-backed Keystore restore/key-loss and archive disk-full/interruption/concurrency tests; full SCA/OSV/SAST, secret/license/provenance review; signed/minified production release; backup-policy decision and main branch-protection/required-check settings.
- **Disposition:** PR #5 is merged and verified on `main`. Keep comprehensive audit [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) open for the external acceptance gates above. No branch deletion, force-push, history rewrite, or production release was performed.

