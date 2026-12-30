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
