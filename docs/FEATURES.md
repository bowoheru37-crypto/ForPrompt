# Feature catalogue

This catalogue describes implemented workflows and their execution boundaries. UI presence alone is not evidence that a remote provider or end-to-end workflow is configured.

## 1. Prompt engineering and AI workflows

- Prompt Craft structures creative prompts and domain tags.
- Loomis-inspired cranial/planar construction supports eight-direction pose planning.
- A nine-angle perspective matrix supports camera-angle exploration.
- BrainContextBuilder selects bounded local reference context and escapes untrusted reference content before inclusion in prompt context.
- Brain relevance ranking uses a bounded TF-IDF approach.
- Seeded variation logic helps reduce immediate repetition; it does not guarantee globally unique output.
- Firebase AI Logic model access depends on Firebase project setup, App Check, connectivity, model availability, and applicable quotas.

## 2. Procedural image and texture tools

The procedural asset engine includes:
- Tileable fractal Brownian motion (fBm), ridged, Worley, and domain-warp noise.
- PBR-oriented texture sheet generation with albedo, Sobel normal, height, and roughness outputs.
- Four-by-two Loomis-inspired eight-direction turnaround sheet generation.

These are deterministic/procedural image-generation techniques. They should not be described as a trained diffusion model or as equivalent to hosted image-generation services.

## 3. Game and web prototyping

- Six genre-oriented game blueprints feed self-contained HTML5 Canvas 2D prototypes.
- Generated web content can be previewed in a constrained WebView.
- HTML export and workspace export use Android document APIs.

Prototype generation is not a replacement for a full production game engine, asset pipeline, multiplayer backend, or platform certification.

## 4. Audio

- Bounded PCM synthesis uses Android AudioTrack.
- WAV export is available through the document picker.
- Procedural music composition supports eight scales.

Audio quality, latency, and supported output formats should be validated on the target device and Android version.

## 5. Polyglot runtime

| Language/runtime | Implementation | Network requirement |
|---|---|---|
| JavaScript / Node-oriented sandbox | Android WebView sandbox | Local execution; network access restricted by sandbox policy |
| WebAssembly | WAT assembler and bounded WASM execution | Local execution |
| Lua | Pure-Kotlin bounded interpreter | Local execution |
| Python-Lite | Pure-Kotlin bounded interpreter | Local execution |
| Blood | Pure-Kotlin bounded interpreter | Local execution |
| Mungil | Pure-Kotlin bounded interpreter | Local execution |
| Go | Wandbox or compatible Piston endpoint | Yes |
| Rust | Wandbox or compatible Piston endpoint | Yes |
| C | Wandbox or compatible Piston endpoint | Yes |

Execution is deliberately bounded. The interpreters are language subsets, not full CPython/Lua implementations. Remote compiler availability, quotas, and service policies are outside the app's control. No Android Dynamic Code Loading is used to install arbitrary runtime binaries.

## 6. Knowledge base, projects, and integrations

- Room-backed local storage covers projects, messages, Brain entries, connectors, and deployment records.
- Brain supports search, categories, sorting, previews, and copy helpers.
- GitHub repository and provider integrations use endpoint validation.
- Optional provider credentials are encrypted locally with Android Keystore AES-256-GCM.
- Workspace import/export uses bounded JSON/archive handling and SAF.

## 7. Diagnostics

The Hub provides one-tap 22-check diagnostics. Checks cover:
- Device/ABI/display, battery/thermal status, RAM/heap, storage, and validated network.
- Room integrity, local compare-and-set/reconciliation behavior, and temporary migration probes.
- Keystore encryption round-trip and vault health.
- SSRF, DNS, redirect, and HTTP body guards.
- Archive and workspace backup I/O.
- WAT/WASM, Python-Lite, Lua, audio/WAV, Firebase/sync parity, WebView, and latency/heap measurements.

A diagnostics PASS means the checks in that report completed without WARN/FAIL. It does not prove remote Google sign-in, successful Firestore upload, cross-device restore, all-device compatibility, or production release acceptance. In particular, cloud authorization state and pending sync count must be interpreted separately.

## Capability boundaries

| Capability | What is implemented | What must not be assumed |
|---|---|---|
| Offline operation | Local Room workspace and selected procedural/runtime tools | All AI models and remote compilers work offline |
| AI generation | Firebase AI Logic integration and prompt/context tooling | No-key, unlimited, always-available cloud inference |
| Image assets | Procedural noise/PBR/pose-sheet generation | General-purpose local diffusion inference |
| Game creation | Genre-based playable HTML5 Canvas prototypes | Production-ready games with complete content/backend |
| Video | Video workspace and camera-anchor workflow | Full video generation unless a configured provider path is available |
| Cloud sync | Firebase-backed data paths gated by cloud authorization | Local guest data has already synchronized |
| Runtime | Nine distinct runtime/compiler pathways | Full language compatibility or arbitrary binary loading |
| Security | Implemented defensive controls and CI policy checks | Absence of all vulnerabilities |
| Device performance | Bounded workloads and diagnostics | Guaranteed performance on every low-RAM device |

## Design advantages

Forge Studio's differentiators are integration and architecture: local-first persistence, prompt/knowledge context, procedural asset tooling, multiple runtime models, a local encrypted provider vault, and device diagnostics in one Android workspace. This is a qualitative feature map, not an independently benchmarked ranking against competitors.
