# Offline mobile field evidence — itel A70

**Evidence status:** user-supplied screenshots reviewed and catalogued on 2026-12-31.  
**Device identification:** the user identifies the test handset as an itel A70. The screenshots do not expose Android build fingerprint, RAM size, chipset, battery state, or device serial; those hardware attributes have not been independently verified.  
**Capture integrity:** ten original PNG attachments were inspected at 686 × 1536 pixels. The checksums below identify the exact uploaded files. The repository currently records the evidence inventory and observations; the uploaded binary screenshots themselves remain attached to the source conversation and are not embedded in this Markdown file.

## Test context

The screenshots show the app being exercised in **Local Test Mode** while cloud connectivity or Firebase configuration is unavailable. The evidence covers Providers, Create/Image, Runtime Lab, Hub, Chat, Create/Web and Codex. The visible clock values vary between captures and are not treated as authoritative capture timestamps.

## Observed results

| # | Screenshot | Screen / observed result | Interpretation |
|---:|---|---|---|
| 1 | `1000517962.png` | API Keys & Providers. Built-in Firebase AI Logic appears as “Active”; free-tier provider form is visible. | The “Active” badge did not establish that a default Firebase app or cloud model was actually available. This was a misleading readiness indicator. |
| 2 | `1000517960.png` | Create → Image. Generate action displays “Default FirebaseApp is not initialized”. | Firebase-dependent image generation is unavailable in this installation/session. |
| 3 | `1000517968.png` | Runtime Lab → Node.js. Local execution reports exit 0 and displays runtime output. | Positive evidence that the captured Node.js + V8/shim local path worked. |
| 4 | `1000517961.png` | Hub displays Local Test Mode and local workspace destinations. | The local-first navigation shell is available without signing in. |
| 5 | `1000517966.png` | Runtime Lab → Rust. Wandbox reports DNS resolution failure for `wandbox.org`. | Rust is configured as cloud-compiled, not as an on-device compiler. Cloud compile is unavailable while DNS/internet is unavailable. |
| 6 | `1000517965.png` | Runtime Lab → C. Wandbox reports the same DNS resolution failure. | C is configured as cloud-compiled; this screenshot does not demonstrate an on-device C compiler. |
| 7 | `1000517967.png` | Runtime Lab → Go. Wandbox reports the same DNS resolution failure. | Go is configured as cloud-compiled; this screenshot does not demonstrate an on-device Go compiler. |
| 8 | `1000517964.png` | AI Studio Chat displays “Default FirebaseApp is not initialized”. | Firebase-dependent chat generation is unavailable in this local-only installation/session. |
| 9 | `1000517969.png` | Create → Web shows the Default FirebaseApp initialization error after Generate Web App. | The generation action is Firebase-dependent; offline local workspace editing remains distinct from cloud AI generation. |
| 10 | `1000517963.png` | Codex shows the Default FirebaseApp initialization error. | AI-assisted Codex action is unavailable without a configured default Firebase app. |

## Root-cause findings and changes made

1. **Firebase AI initialization.** `GeminiService` previously accessed `Firebase.ai` without first verifying that the default Firebase app existed. It now checks the default app before model creation and raises an actionable local-only configuration error. Its error formatter now explains that cloud AI requires Firebase configuration and internet access while local workspace/runtime features remain available.
2. **App Check bootstrap.** `configureAppCheck` previously attempted to obtain the default App Check instance even when initialization returned no Firebase app. It now exits cleanly with an informational log when Firebase options are absent and uses the resolved app explicitly for App Check.
3. **Provider readiness.** The built-in Firebase AI Logic card previously used only the selected-provider preference to render “Active”. It now requires a configured default Firebase app and displays “Not configured” otherwise. Its explanatory text no longer asserts App Check protection solely from the selection preference.
4. **Cloud compiler DNS failure.** Wandbox DNS/name-resolution failures are now classified as `OFFLINE` and reported with local-language fallback choices. Go, Rust and C remain cloud-only until a real native/on-device compiler implementation is supplied; the UI must not imply otherwise.

### Corrective source commits

- `3beeeba98ebc49171a6636d0859d4039ac3a9085` — guard Firebase AI model creation and improve local-only error.
- `d3300c75481368065a324da81023d39b20a6f171` — safely skip App Check when no default app exists.
- `b41f6885a6b51be4dcf03604b1b15ee99cf2012b` — provider readiness reflects Firebase configuration.
- `e3d0a938c10d83e150a4d66d89506d9b26ccb359` — classify Wandbox DNS failures as offline.
- `0256316ab22c9085f89f4afc9f4a25f74723f2a4` — add DNS-offline regression coverage.
- `93afd2ae920c2e01bf12dc5fdd0b5afe9e985c18` — add instrumentation coverage for Firebase local-only failure.

## Screenshot identity manifest

All files are PNG, 686 × 1536 pixels. SHA-256 is included to identify the reviewed upload and detect accidental substitution.

| # | Uploaded file | Bytes | SHA-256 |
|---:|---|---:|---|
| 1 | `1000517962.png` | 52,962 | `de83f85a2f666bb4e11eebf5a9833a4ebe2da78e27f35ed99011f88301033e7e` |
| 2 | `1000517960.png` | 42,796 | `524a067a0e5701a641126f8988d7359b644a0a58c2fa6a1e54497bc25df18989` |
| 3 | `1000517968.png` | 49,550 | `71e9e09ce598804c7d526d8465b9a12f1d19da8a6d04b3653fa137a8838b8953` |
| 4 | `1000517961.png` | 45,542 | `d94623430a94f9add791fd6cb0b21643b10146bd8a8af3cbc1260845897f88fd` |
| 5 | `1000517966.png` | 39,412 | `f01e4dd0b806ede69a2b4b8a07d62e8cdbc2366394689a7d7bcc59a5ca4e86638` |
| 6 | `1000517965.png` | 37,704 | `40bd27487d46424295379fdb1220876c324234c893944e074f6f76b43eb3d96d` |
| 7 | `1000517967.png` | 39,060 | `26adfc04ff9469a596c65a6cd1cd9c118449804a216f80357f6bd35a651340fb` |
| 8 | `1000517964.png` | 32,262 | `58b7a0ed6bc213760e6c40cc377b47a15361e970d47456589703ec36fce58965` |
| 9 | `1000517969.png` | 49,892 | `0887eca7380ff123bae2b481fefa454abb62b3f53e334642b198f7054efc8de8` |
| 10 | `1000517963.png` | 72,750 | `2a37a7f5c8e2f739506f1dfb0b5af4b0f452360c2e21ebd83aa694702c0c73c2` |

## Acceptance limits and follow-up

These screenshots are observational evidence, not automated proof. They do **not** establish startup latency, peak/steady-state RAM, GC pause behavior, frame pacing/jank, ANR/force-close/OOM absence, memory-leak absence, thermal/battery behavior, low-storage handling, process-death recovery, or complete accessibility.

The following physical-device evidence remains required on the actual itel A70:
- cold/warm launch, screen navigation and repeated tab/subscreen transitions;
- peak and steady-state memory, GC frequency/pauses, frame-time/jank and long-session stability;
- network-off/on transitions, Firebase-configured and Firebase-unconfigured paths, cancellation/retry and app background/foreground;
- process kill/restart, local data persistence, import/export recovery and low-storage behavior;
- thermals and battery under a repeatable workload;
- API 24/25 compatibility and complete critical Maestro journeys on supported emulator/device targets.

**Disposition:** screenshot findings have driven code and regression-test changes. Do not treat the physical-device acceptance gates as passed until instrumented measurements and repeatable device logs are attached.
