# Mobile Game Engine Architecture and Acceptance Roadmap

- Repository: bowoheru37-crypto/ForPrompt
- Product: Forge Studio Android app and its generated game/runtime ecosystem
- Working branch: integration/forprompt-comprehensive-audit
- Date: 2026-12-31

## 1. Specification reconciliation

The supplied list labels layers 0 through 10. That is 11 numbered layers. Counting the listed IDs yields 51 systems:

| Layer | Systems |
|---|---:|
| 0 Foundation | 5 |
| 1 Asset pipeline | 5 |
| 2 World simulation | 6 |
| 3 Rendering | 8 |
| 4 Character and animation | 5 |
| 5 AI and gameplay | 5 |
| 6 Audio | 4 |
| 7 Interaction and gameplay depth | 4 |
| 8 Network and persistence | 3 |
| 9 Editor and developer tools | 3 |
| 10 Accessibility and polish | 3 |
| Total | 51 |

The stated total of 12 layers and 54 systems does not match the IDs actually supplied. Three additional system IDs and a twelfth layer were not supplied, so none are invented. The 300+ module count is not itemized and cannot be verified as complete until decomposed into versioned interfaces and measurable acceptance criteria.

## 2. Verified product baseline and boundaries

Forge Studio is an Android-first AI-assisted project generator and workspace application, not currently a complete AAA 3D engine. The app uses Kotlin, Jetpack Compose, one Gradle application module, Firebase Auth/App Check/AI/Firestore, Room, DataStore, Android Keystore-backed provider-key storage, workspace import/export, WebView preview and a polyglot execution area.

Verified constraints:
- minSdk 24, targetSdk 37 and compileSdk 37 in the current app configuration.
- One Android application module. No native C/C++ engine module or NDK/CMake build was established in the audited tree.
- On-device execution includes bounded JavaScript/V8 and WebAssembly paths plus Kotlin-based language subsets. Go, Rust and C use cloud compiler paths; no on-device native compiler is claimed.
- The WAT assembler emits a limited WebAssembly v1 subset with i32-oriented operations. It is not a general assembler, linker, WASI implementation, ARM64 compiler or APK builder.
- Audio synthesis/playback exists. Spatial HRTF and material-aware room acoustics were not established.
- Firestore and Room synchronize Forge workspace data. They are not a 120 Hz authoritative multiplayer server or game-world persistence service.
- WebView preview and Compose screens are not a native 3D renderer, terrain editor or world-object physics system.

Feature labels, screenshots or catalog entries do not prove implementation. A feature is complete only when source implementation, integration, bounded failure behavior and acceptance tests exist.

## 3. Target architecture

Keep the Android product shell separate from generated game runtimes. The app creates, edits, validates, stores, exports and launches projects. A runtime package has a versioned manifest, explicit capabilities and an isolated lifecycle.

    Prompt / project generator
             |
             v
    Versioned Game Definition + Asset Manifest
             |
             v
    Validation / Import / Provenance / Budget Checks
             |
             v
    Runtime Host (native or exported web runtime)
             |
             +--> World Coordinates + Origin Rebase
             +--> Fixed-Step Simulation + Seeded RNG
             +--> Bounded Work Scheduler
             +--> Resource Budget + Eviction Interface
             |
             +--> Asset / Chunk Streaming
             +--> Physics / AI / Renderer / Animation / Audio Adapters
             +--> Save / Replay / Network Adapter
             |
             v
    Device Capability Profile + Quality Tier

Architectural rules:
1. Version game definitions, asset manifests, binary modules, materials, saves and replay files. Reject unknown required schema versions.
2. Keep global world coordinates cell-based and double precision. Rebase near the camera before conversion to renderer floats.
3. Mutate simulation state on fixed ticks. Record input events, seed, runtime version and tick index for replay.
4. Bound job count, parser bytes, nesting, decompression, asset dimensions, shader work, script output, queue depth and retained buffers.
5. Derive quality from device capability and live pressure signals. Manufacturer RAM is not the same as app heap. Reduce workload during memory or thermal pressure.
6. Put native code behind narrow, versioned JNI interfaces with explicit ownership, cancellation and ABI coverage. Never load arbitrary downloaded native libraries into the app process.
7. Treat imported projects, scripts, shaders, asset metadata and AI-retrieved text as untrusted. Default to no filesystem, network, credential or native-code privileges.
8. Multiplayer authority and anti-cheat decisions belong on a controlled server. Do not build a kernel driver or invasive hardware fingerprinting into an ordinary Android app.
9. Crash diagnostics are local-first and data-minimized. Upload requires disclosure, explicit consent, redaction, retention limits and revocation.
10. Generator/workspace persistence and generated-game persistence use separate repositories and schemas.

## 4. Layer 0 implementation in this change

New package: app/src/main/java/com/example/data/game/

| Primitive | Current implementation | Explicit boundary |
|---|---|---|
| 1 km world cells | Signed Long X/Z cell indices with normalized local Double offsets and Double Y. | Not terrain, spatial indexing or streaming. |
| Origin rebasing | WorldOrigin preserves the complete local X/Z and Y origin; relativeTo subtracts all three local offsets and rejects distant cells. | Camera tracking and renderer adapter are not connected. |
| Render conversion | Nearby rebased coordinates convert to Float only within an explicit range. | No claim of global precision in GPU code. |
| Q16.16 scalar | Signed fixed-point arithmetic with division-by-zero and overflow failure. | Not a deterministic physics solver. |
| Fixed-step clock | Bounded accumulator, nominal 60 Hz default, capped catch-up and dropped-time reporting. | Does not create or own a game loop. |
| Seeded PRNG | SplitMix64 stream with state snapshot and restore. | Not cryptographic; never use for secrets. |
| Mobile work policy | 1–4 worker allowance, 1–2 for low-RAM profile, bounded queue and 30/60 Hz policy. | Policy only; no 128-thread pool or task graph exists. |
| Memory budget | Per-pool logical managed-heap budget, capped at 64 MiB low-RAM / 192 MiB standard and at one quarter of max app heap. | Ledger only; no allocator, native/GPU accounting or automatic eviction. |

These limits are starting guardrails, not measured itel A70 performance claims. Tune them using actual process heap, runtime measurements, memory callbacks, thermal state and repeatable device benchmarks. The 16 GB desktop-style budget is not appropriate as an Android app heap target.

## 5. System-by-system readiness register

Status definitions: Implemented primitive means source and targeted unit tests are added in this change; Partial means a smaller capability exists; Policy only means a limit/contract exists without the subsystem; Not implemented means no production implementation was established by this audit; Rejected as specified means the approach is inappropriate for the Android product and needs a safer replacement.

### Layer 0 — Foundation

| ID | System | Status and next acceptance |
|---|---|---|
| 0.1 | World Scale Engine | Partial: 1 km cells, Double local offsets and guarded origin-relative conversion. Add camera origin lifecycle management, spatial index, world bounds and streaming integration. |
| 0.2 | Job System | Policy only: mobile concurrency/queue ceilings exist. Add bounded task graph, priorities, cancellation, dependency validation and lifecycle shutdown. Never create 128 workers on an entry phone. |
| 0.3 | Memory Budgeting | Partial: managed-heap budget and synchronized accounting. Add resource owners, reference tracking, native/GPU telemetry, LRU eviction and low-memory callbacks. |
| 0.4 | Deterministic Simulation | Partial: Q16.16 arithmetic, fixed-step clock and seeded PRNG. Add input log, stable system ordering, replay serialization and cross-device/version replay tests. |
| 0.5 | Crash and Telemetry | Not implemented: define local crash ring buffer, build/symbol mapping, secret/path redaction, consent, sampling and retention before transport. |

### Layer 1 — Asset pipeline

| ID | System | Status and next acceptance |
|---|---|---|
| 1.1 | Scan Pipeline | Not implemented: define capture/import formats, glTF/mesh/texture metadata and optional LiDAR/photogrammetry adapters. |
| 1.2 | PBR+ Materials | Not implemented: define versioned material schema and mobile shader variants. Twelve texture layers are not a low-RAM default. |
| 1.3 | Virtual Texturing | Not implemented: begin with tiled texture streaming and bounded LRU page cache; 256K mega-textures are not a phone baseline. |
| 1.4 | Nanite/Lumen-style Detail | Not implemented: use mesh LOD, impostors, instancing and culling first. Do not claim proprietary desktop feature equivalence. |
| 1.5 | Asset Validation | Not implemented: validate size, dimensions, format, mesh indices, UVs, material references, decompression ratio, provenance and signatures. |

### Layer 2 — World simulation

| ID | System | Status and next acceptance |
|---|---|---|
| 2.1 | World Streaming | Not implemented: async chunk lifecycle, predictive radius, cancellation, cache/disk budgets and device fallback. |
| 2.2 | Time and Climate | Not implemented: deterministic day/time/weather state and inexpensive sky/fog variants first. |
| 2.3 | Ecosystem Simulation | Not implemented: hierarchical off-screen population simulation and deterministic agent budgets. |
| 2.4 | Physics Simulation | Not implemented: select a mobile-tested physics adapter and validate fixed-step integration before cloth/fluid/destruction. |
| 2.5 | Traffic and Crowd | Not implemented: hierarchical agents, schedules and animation LOD; 10,000 full-fidelity agents per frame is not a low-entry target. |
| 2.6 | Procedural Detail | Not implemented: seeded distance-based placement, chunk-local budgets and persisted player overrides. |

### Layer 3 — Rendering

| ID | System | Status and next acceptance |
|---|---|---|
| 3.1 | Global Illumination | Not implemented: begin with baked lighting, light probes and low-cost AO; RTGI only for optional high-tier capability. |
| 3.2 | Ray-traced Shadows | Not implemented: use filtered/cascaded shadow maps or contact approximations by quality tier. |
| 3.3 | Ray-traced Reflections | Not implemented: use probes, cubemaps, planar or screen-space approximations with strict limits. |
| 3.4 | Atmosphere and Sky | Not implemented: analytic sky, layered fog and inexpensive sun shafts before volumetrics. |
| 3.5 | Water Simulation | Not implemented: analytic waves, scrolling normals and simplified foam before FFT ocean simulation. |
| 3.6 | Hair and Fur | Not implemented: cards/mesh strips and shader wind before strand grooming. |
| 3.7 | Skin and Eye Shader | Not implemented: mobile material variants and inexpensive subsurface approximation after profiling. |
| 3.8 | Post Process | Not implemented: independently switchable effects with dynamic resolution and strict bandwidth budgets. |

### Layer 4 — Character and animation

| ID | System | Status and next acceptance |
|---|---|---|
| 4.1 | Facial Animation | Not implemented: compact facial rig and blendshape budget before 52-channel rigs. |
| 4.2 | Motion Matching | Not implemented: animation state machine, blend spaces and small indexed clips first. |
| 4.3 | Full-body IK | Not implemented: bounded foot/hand IK iterations and per-character budgets. |
| 4.4 | Muscle and Cloth Deform | Not implemented: baked/skinned approximations first; runtime cloth reserved for profiled devices. |
| 4.5 | Damage and Wound | Not implemented: versioned effect data, configurable content and decal limits. |

### Layer 5 — AI and gameplay

| ID | System | Status and next acceptance |
|---|---|---|
| 5.1 | AI Perception | Not implemented: spatial queries, line of sight, hearing events and bounded memory. Prompt Brain context is not NPC perception. |
| 5.2 | Tactical AI | Not implemented: deterministic utility/behavior-tree tasks with per-tick budgets. |
| 5.3 | NPC Scheduler | Not implemented: time-sliced schedule state, off-screen simulation and save compatibility. |
| 5.4 | Dialogue System | Not implemented: branching dialogue schema, localization, safe context variables and persistent state. |
| 5.5 | Physics Combat | Not implemented: physics, hit validation and server authority are absent. |

### Layer 6 — Audio

| ID | System | Status and next acceptance |
|---|---|---|
| 6.1 | 3D Audio HRTF | Not implemented: current synthesis/playback is not spatial HRTF. Evaluate platform APIs and optional Oboe only with NDK/device tests. |
| 6.2 | Reverb and Material | Not implemented: define acoustic zones and a bounded voice/effect budget. |
| 6.3 | Dynamic Music | Not implemented: layered stem state machine, transition rules and offline asset budgets. |
| 6.4 | Foley System | Not implemented: material-to-event mapping, sample pooling and distance/priority culling. |

### Layer 7 — Interaction and gameplay depth

| ID | System | Status and next acceptance |
|---|---|---|
| 7.1 | Interaction System | Not implemented: world raycasts, affordance/action ownership and accessible feedback. Compose buttons are not world interactions. |
| 7.2 | Survival System | Not implemented: deterministic needs/temperature state and tunable gameplay rules. |
| 7.3 | Vehicle Simulation | Not implemented: vehicle dynamics adapter, suspension budgets and fixed-step tests. |
| 7.4 | Crime and Law System | Not implemented: event/evidence model, witness simulation and persistent state. |

### Layer 8 — Network and persistence

| ID | System | Status and next acceptance |
|---|---|---|
| 8.1 | Server Authoritative | Not implemented: workspace sync is not multiplayer. Define a separate server protocol, reconciliation, rate limits and abuse tests. |
| 8.2 | World Persistence | Not implemented: generated-game save schema and compaction/conflict resolution are separate from Forge workspace persistence. |
| 8.3 | Anti-cheat Kernel | Rejected as specified: Android kernel driver and hardware bans are not a suitable app baseline. Use server validation, signed builds and privacy-preserving integrity signals. |

### Layer 9 — Editor and developer tools

| ID | System | Status and next acceptance |
|---|---|---|
| 9.1 | World Editor | Not implemented: existing Studio is a project-generation workspace, not terrain paint/scatter/spline editor. |
| 9.2 | Cinematic Tools | Not implemented: define timeline, keyframe, camera rail and export contracts before UI. |
| 9.3 | Deep Profiler | Not implemented: start with Android Macrobenchmark/JankStats/Perfetto; GPU capture requires a renderer and compatible device. |

### Layer 10 — Accessibility and polish

| ID | System | Status and next acceptance |
|---|---|---|
| 10.1 | Photo Mode | Not implemented: camera capture, pause/render state and bounded export required. |
| 10.2 | Accessibility | Partial only at app-shell level: in-game color-vision modes, subtitles, remappable controls and gamepad acceptance remain open. |
| 10.3 | Quality Presets | Not implemented: capability detection and runtime profiles required. Low is the baseline; 4K/60 + RT is not assumed on an entry phone. |

## 6. Mobile quality tiers

| Profile | Work policy | Runtime/render policy |
|---|---|---|
| Low / low-RAM | 1–2 workers; 30 Hz simulation; at most two catch-up steps; short streaming radius. | Begin with stable 30 fps, native/720p resolution, low draw calls, LOD/impostors, baked lighting, capped particles and no real-time ray tracing. |
| Balanced | Up to 3 workers only when CPU and memory pressure support them; measured 30–60 Hz. | Dynamic resolution, moderate texture/mesh budgets and selective shadows/effects. |
| High | Up to 4 workers with bounded queues. | Higher-quality materials/effects only after GPU, memory and thermal profiling. |

Physical device RAM does not equal Java heap. Use Android low-RAM classification, actual heap limits, process memory and thermal signals. A quality tier must degrade safely under pressure and recover without leaks.

## 7. Open-source integration review

These are reference/adoption candidates, not integrated dependencies. Repository metadata and license files were inspected. Before adoption, pin an immutable tag/commit, inspect all LICENSE/NOTICE and transitive licenses, record provenance, scan dependencies and benchmark the packaged result.

| Project | License evidence | Fit and decision |
|---|---|---|
| libgdx/libgdx | Apache-2.0 root LICENSE inspected. | Candidate for a separate optional Java/Kotlin runtime adapter. Benchmark APK size, renderer features, Kotlin compatibility and itel A70 workload first. |
| google/filament | Apache-2.0 root LICENSE inspected. | PBR renderer candidate; native C++/JNI and GPU costs are substantial. Do not embed until benchmark and transitive notice review. |
| jrouwe/JoltPhysics | MIT-style root LICENSE inspected. | Physics reference; requires NDK/JNI, ABI builds and fixed-step integration. Not added to the app. |
| google/oboe | Apache-2.0 root LICENSE inspected. | Optional low-latency audio adapter; current synthesis path does not require native Oboe yet. |
| google/angle | BSD-style root license text inspected. | Graphics translation layer, not a game engine. Do not bundle without a measured device requirement. |
| godotengine/godot | Root LICENSE path did not resolve in this audit. | Full engine packaging is a separate runtime/distribution choice. Verify license/provenance from upstream release files before adoption. |

Do not copy entire repositories or add dependencies solely because they are popular. Prefer isolated adapters with explicit lifecycle, binary size, ABI, security and performance acceptance.

## 8. Binary, assembly and native-code boundary

- Existing WAT assembly is a constrained WebAssembly text subset. It is not ARM64 machine code, ELF, an NDK compiler or a general-purpose linker.
- Future native integration needs Android NDK/CMake, explicit ABIs, JNI ownership/lifetime rules, symbol stripping, linker hardening, provenance and emulator/device coverage.
- Never load arbitrary downloaded native code into the app process. Prefer declarative scene/asset data, restricted scripts or validated WASM.
- Sign generated bundles, validate hashes, enforce decompressed-size quotas and keep provider credentials outside generated runtimes.
- Fuzz parsers/assemblers and test malformed modules, memory limits, execution timeouts, cancellation and cleanup.

## 9. Validation and release acceptance

Every feature advances through DESIGNED -> IMPLEMENTED -> UNIT_TESTED -> INTEGRATED -> DEVICE_PROFILED -> ACCEPTED. A catalog entry or documentation note does not change status.

Required gates:
1. Compile, assemble, Android lint and reproducible dependency locks.
2. Unit/Robolectric coverage for cell boundaries, overflow, deterministic ticks, seed replay, memory reservation and release.
3. Runtime integration: generated scene/manifest -> validation -> load -> run -> unload -> reload -> persistence/replay.
4. Security: parser bounds, untrusted asset/script input, path traversal, decompression bombs, unsafe URLs, shader limits, denial of native library injection and secret redaction.
5. Android compatibility: min API 24, API 35+ emulator, physical API/device matrix and complete Maestro journeys.
6. Low-entry field profile: itel A70 startup, heap, GC pauses, CPU, frame pacing/jank, thermal/battery, storage pressure, orientation and process-death recovery.
7. Performance: fixed-seed low/balanced/high scenes with identical assets; record p50/p95 frame time, allocations, peak heap, cache eviction and thermal behavior.
8. Release: confirmed app identity, external signing secrets, SBOM/license notices, enforced branch checks and repository-owner approval.

Hosted emulator CI does not prove physical itel A70 acceptance or live Firebase readiness. No zero-bug claim is justified without defined scope and reproducible evidence.

## 10. Remaining work and sequencing

1. Confirm exact-head CI for the new Layer 0 source and tests.
2. Implement a bounded dependency-aware scheduler using device policy: cancellation, priority, fairness, rejection and lifecycle shutdown.
3. Connect resource accounting to owners and bounded LRU eviction; measure native and GPU allocation separately.
4. Add replay input/event log format and cross-version/cross-device deterministic fixtures.
5. Define versioned scene, entity, asset, material and world-save contracts.
6. Implement asset manifest validation and safe archive import.
7. Prototype the smallest renderer/runtime target. Compare libGDX, Filament and separate-engine packaging using real device measurements.
8. Add bounded chunk streaming and a deterministic physics baseline.
9. Keep all 51 existing system IDs in this single roadmap and issue #1 to avoid duplicate tracking.
10. Close remaining Android/Firebase/security/device/release gates only when evidence exists.

**Disposition:** this change adds testable Layer 0 primitives only. Task graph, actual allocators/eviction, physics, 3D rendering, virtual texturing, scan pipeline, world streaming, NPC systems, character animation, HRTF, multiplayer, anti-cheat, terrain/cinematic editor, GPU profiler and physical-device benchmarks remain unimplemented or unaccepted.


## 11. Dependency security correction — 2026-12-31

The Security workflow identified GHSA-ph72-6qx5-m2gq in the npm test-tooling dependency tree: `glob@14.0.9`, fixed upstream in `15.0.5`. The root override, not Firebase CLI's declared semver range, had pinned this affected version. The remediation updates the root override and lock graph to glob 15.0.5 with its required path-scurry 4.1.2 while retaining the separate path-scurry 3.x node used by other packages. The inspected Firebase CLI v16.0.1 call sites use `glob()`/`sync`; no stream API use was found in the reviewed paths. This API review is not a substitute for runtime testing. Acceptance remains pending until npm clean installation, Firestore emulator tests and the fail-on-vulnerability OSV scan all pass on the exact final SHA.


### Origin-relative math correction

The origin includes both 1 km cell indices and the camera/local X, Y and Z offsets. A position relative to the origin is calculated as `(cellDelta × 1000) + localPosition − localOrigin` on X/Z and `positionY − originY` on Y. This prevents the camera-relative frame from retaining the camera's local offset within the current cell. A dedicated test covers zero displacement at a non-zero origin and an adjacent-cell displacement.
