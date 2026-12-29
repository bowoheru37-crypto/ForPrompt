# Forge Studio — Engineering Worklog & Audit Ledger

> Purpose: Track all completed milestones, resolved defects, verified checks, and pending external items so progress is analyzable and completed work is never repeated.

## External Issue Tracking Status
- `https://github.com/bowoheru37-crypto/ForPrompt/issues/1` — **Blocked (Private / Not Publicly Indexed)**: Returned not found via public search. Paste issue details in chat to triage any additional items not already covered below.
- `https://github.com/bowoheru37-crypto/ForPrompt/actions` — **Blocked (Private / Not Publicly Indexed)**: Actions logs unavailable externally.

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

