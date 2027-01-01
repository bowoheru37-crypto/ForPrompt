<div align="center">

# Forge Studio

**An offline-first Android workspace for AI-assisted creation, prompt engineering, procedural assets, code, and multi-language experimentation.**

[![Android CI](https://github.com/bowoheru37-crypto/ForPrompt/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/bowoheru37-crypto/ForPrompt/actions/workflows/android.yml)
[![Platform](https://img.shields.io/badge/platform-Android%2024%2B-3DDC84?logo=android&logoColor=white)](#platform-and-compatibility)
[![Language](https://img.shields.io/badge/language-Kotlin-7F52FF?logo=kotlin&logoColor=white)](#technology-stack)
[![UI](https://img.shields.io/badge/ui-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](#technology-stack)

[Features](#what-you-can-build) · [Architecture](#how-it-works) · [Getting started](#getting-started) · [Security](#security-and-privacy) · [Testing](#testing-and-quality) · [Documentation](docs/README.md)

</div>

Forge Studio (repository: **ForPrompt**) is a Kotlin-based Android studio that brings together AI-assisted workflows, prompt construction, a local knowledge base, procedural image and game assets, audio synthesis, and a sandboxed polyglot coding environment. It is designed around an **offline-first** local workspace: core editing and selected generation/runtime features remain usable without signing in, while Firebase-backed capabilities are gated by cloud authorization.

The project combines tools that are commonly spread across separate prompt utilities, code playgrounds, asset generators, and mobile development workspaces. Its focus is an integrated Android workflow with local data ownership, bounded execution, explicit security controls, and practical operation on constrained devices.

> **Project status:** The repository contains implemented application features and automated checks. Some capabilities depend on network services, Firebase configuration, device-specific behavior, or external acceptance tests. Read [capability boundaries](docs/FEATURES.md#capability-boundaries) and [verification status](docs/TESTING.md) before treating any feature as production-certified.

## What you can build

### AI-assisted prompts and creative workflows
- Build and refine prompts with structured context, inferred domain tags, and reusable prompt presets.
- Use the Prompt Craft engine for Loomis-inspired cranial and planar construction, eight-direction pose planning, and a nine-angle camera perspective matrix.
- Retrieve relevant local Brain knowledge using bounded TF-IDF ranking and JSON-escaped reference context.
- Reduce repetitive results with deterministic variation seeds and an anti-repeat seed buffer.
- Connect supported Firebase AI Logic models when Firebase is correctly configured and available.

### Procedural visual and game assets
- Generate procedural textures using tileable fBm, ridged, Worley, and domain-warp noise.
- Produce PBR-oriented texture sheets including albedo, normal, height, and roughness channels.
- Generate an eight-direction Loomis turnaround sheet for character pose exploration.
- Create playable, self-contained HTML5 Canvas 2D game prototypes from six genre blueprints.
- Use offline procedural asset paths where available; these are algorithmic generators, not a claim of a general-purpose offline diffusion model.

### Audio and multimedia utilities
- Synthesize bounded PCM audio on-device and export WAV files.
- Compose procedural music across eight scales.
- Preview generated web content in an isolated WebView.
- Explore the video workspace and camera-anchor workflow; availability of complete video generation depends on the implemented provider and workflow, not merely the presence of a screen.

### Polyglot runtime and code workspace
The application includes nine runtime/compiler pathways with different execution models:

| Runtime pathway | Execution model |
|---|---|
| JavaScript / Node-oriented sandbox | Sandboxed Android WebView |
| WebAssembly | WAT assembler and bounded WASM binary execution in WebView |
| Lua | Bounded pure-Kotlin interpreter |
| Python-Lite | Bounded pure-Kotlin interpreter |
| Blood | Bounded pure-Kotlin interpreter |
| Mungil | Bounded pure-Kotlin interpreter |
| Go | External compiler endpoint (Wandbox or configured Piston-compatible service) |
| Rust | External compiler endpoint (Wandbox or configured Piston-compatible service) |
| C | External compiler endpoint (Wandbox or configured Piston-compatible service) |

Cloud compilation requires connectivity and a reachable compatible endpoint. The application does not use Android Dynamic Code Loading to install arbitrary runtime binaries.

### Local knowledge, projects, and integrations
- Keep projects, chat messages, Brain entries, connectors, and deployment records in a Room-backed local workspace.
- Organize Brain knowledge and memory with search, category/sort controls, previews, and copy helpers.
- Manage optional third-party provider credentials through an Android Keystore-backed encrypted vault.
- Connect GitHub repositories and supported provider endpoints using validated network policies.
- Export workspace artifacts through Android's Storage Access Framework (SAF).

### One-tap device diagnostics
The Hub includes a one-button diagnostics workflow with 22 non-destructive checks. It can inspect device and thermal state, memory and storage headroom, network validation, Room integrity and migration behavior, Keystore encryption, endpoint/SSRF protections, archive and workspace I/O, runtime/compiler paths, audio, Firebase/sync parity, WebView availability, and latency/heap measurements.

The diagnostic report is designed to avoid including API keys, email addresses, or user documents. A PASS report describes the checks that ran in that execution; it does not certify cloud authentication, remote synchronization, every device model, or production readiness.

## Why this project is different

Forge Studio's differentiators are architectural and workflow-oriented:

1. **Offline-first Android workspace** — local Room storage and selected procedural/runtime tools are available without requiring every action to round-trip through a cloud service.
2. **Prompt-to-prototype workflow** — prompt construction, local knowledge retrieval, procedural assets, and playable HTML5 prototypes are available in one application.
3. **Multiple execution models** — local bounded interpreters, WebView sandboxing, and optional remote compilation are separated according to runtime requirements.
4. **Security built into data and network paths** — encrypted local provider-key storage, owner-scoped data, explicit cloud authorization, bounded inputs, and SSRF/DNS/redirect controls.
5. **Low-resource awareness** — bounded collections, payloads, caches, and worker/heap primitives are used to reduce unbounded resource consumption on mobile hardware.
6. **Observable device behavior** — the diagnostics workflow provides repeatable on-device checks and an exportable Markdown report.

This is a feature-based comparison, not a claim that Forge Studio outperforms every competing product. The best tool depends on the user's workflow, model/provider access, hardware, and required production guarantees.

## How it works

```text
Android UI (Jetpack Compose / Material 3)
                 |
       ForgeViewModel / StateFlow
                 |
           ForgeRepository
          /              \
 Local Room v3        Cloud adapters
 offline workspace    Firebase Auth / Firestore
          |              |
          +------ Sync --+
                 |
  AI / Prompt Craft / Procedural Assets
                 |
       Runtime & Preview Sandboxes
                 |
       SAF Export / Diagnostics
```

- **Presentation:** Compose Material 3 screens and lifecycle-aware state collection.
- **Application state:** `ForgeViewModel` and `ForgeRepository`.
- **Local persistence:** Room schema v3, owner-scoped composite keys, migrations, pending-delete tombstones, and reconciliation guards.
- **Cloud boundary:** Firebase operations are gated by cloud authorization; local guest mode is separate from authenticated cloud access.
- **Generation and runtime:** prompt, procedural asset, audio, interpreter, WebView, and external compiler pathways are isolated by their execution model.

See [Architecture](docs/ARCHITECTURE.md) for details.

## Technology stack

| Area | Technology |
|---|---|
| Android application | Kotlin, Android Gradle Plugin, Android SDK |
| UI | Jetpack Compose, Material 3 |
| State and lifecycle | StateFlow, ViewModel, Lifecycle Compose |
| Local persistence | Room, SQLite |
| Cloud | Firebase AI Logic, Firebase Authentication, Cloud Firestore, App Check |
| Credentials | Android Keystore, AES-256-GCM |
| Networking | OkHttp, endpoint and DNS policy guards |
| Runtime | WebView, WebAssembly, Kotlin-based Lua/Python-Lite/Blood/Mungil interpreters |
| Tests | JUnit, Robolectric, Android Lint, optional Android instrumented tests and Maestro |
| Build automation | Gradle Wrapper, GitHub Actions |

## Platform and compatibility

| Property | Repository configuration |
|---|---|
| Minimum Android API | 24 (Android 7.0) |
| Target SDK | 37 |
| Compile SDK | 37 |
| Application ID | `com.aistudio.forgestudio.kvrpzx` |
| Current version in Gradle | `1.0` (versionCode 1) |
| UI framework | Jetpack Compose Material 3 |

The project is optimized with bounded workloads and low-resource safeguards, but actual performance varies by device, Android build, available RAM, thermal state, storage, and workload. The itel A70 class is an important validation target; no universal device-performance guarantee is implied.

## Getting started

### Requirements
- JDK 21 for the current Gradle/Robolectric verification workflow.
- Android SDK Platform 37 and Build Tools 37.0.0.
- Android Studio with a compatible Gradle/JDK setup, or a shell with the Android SDK configured.
- Git and the repository's Gradle Wrapper.

### Clone and build

```bash
git clone https://github.com/bowoheru37-crypto/ForPrompt.git
cd ForPrompt

# Run unit and Robolectric tests
./gradlew :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build the debug APK
./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat` in place of `./gradlew`.

### Firebase configuration

Firebase-backed AI, authentication, App Check, and Firestore features require a correctly provisioned Firebase Android configuration and matching Firebase project settings.

- Place a valid `app/google-services.json` in the local workspace when building against a real Firebase project.
- Configure the expected Firebase app, package identity, Firestore database/rules, and App Check settings in the Firebase console.
- For GitHub Actions, configure the repository secret `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` with the Base64-encoded contents of the intended `google-services.json`.
- Never commit the JSON configuration if your project policy treats it as private, and never commit API keys, signing keystores, passwords, or debug tokens.
- The workflow has a controlled configuration path for eligible fork pull requests; that path is not a substitute for validating the real Firebase project.

A successful local build does not prove Google sign-in, App Check attestation, Firestore rules deployment, cloud synchronization, or cross-device restore. See [Firebase and sync notes](docs/SETUP.md#firebase-configuration-and-cloud-access).

### Optional provider credentials

Firebase AI Logic uses Firebase App Check and does not require embedding a Gemini API key in the application source. Optional third-party provider keys can be entered in the application and are stored in the local encrypted vault. Do not paste secrets into issues, pull requests, chat, screenshots, or documentation.

## Authentication and data behavior

- The current application startup path supports a `local_guest` Room workspace so local features can be explored without mandatory cloud sign-in.
- Cloud Firestore access is gated by the cloud authorization state and is scoped to the authenticated user's data.
- The existence of Firebase initialization does not mean the user is cloud-authenticated.
- Pending local synchronization work can remain queued until cloud authorization and a working network/backend path are available.
- Do not interpret a local diagnostics PASS as proof that cloudAuth is true or that pending operations have reached Firestore.

## Security and privacy

Security controls implemented in the repository include:
- Android Keystore AES-256-GCM encryption for optional provider credentials.
- Backup/device-transfer exclusions for sensitive vault and local database files.
- No broad shared-storage permission requirement; document and media access uses SAF and Android Photo Picker.
- Owner-scoped Room records and Firestore rules with immutable-field allowlists.
- Explicit cloud authorization; anonymous Firebase sign-in is not used by the application flow.
- URL/endpoint validation, guarded DNS resolution, redirect validation, and rejection of unsafe private or reserved network targets.
- Bounded response/body, archive, input, collection, and runtime execution paths.
- WebView restrictions for untrusted HTML/JavaScript/WASM previews.
- CI checks for credential patterns, disallowed auth/DCL APIs, broad storage permissions, unbounded response reads, and Kotlin force unwraps.

See [Security policy](SECURITY.md) and [Security architecture](docs/SECURITY.md).

## Testing and quality

The Android workflow on `main` runs the applicable repository checks:
- POSIX helper-script tests.
- Firebase Android configuration materialization/validation.
- Static security and policy checks.
- JUnit/Robolectric tests.
- Android Lint.
- Debug APK assembly.
- Release-signing fail-closed checks.

Instrumented Android tests, Maestro flows, API 24/25 compatibility, and Firestore emulator tests are conditional on the corresponding test assets and configuration being present. A skipped conditional suite is **not** a passing execution of that suite.

[![Open Android workflow](https://img.shields.io/badge/CI-GitHub%20Actions-2088FF?logo=githubactions&logoColor=white)](https://github.com/bowoheru37-crypto/ForPrompt/actions/workflows/android.yml)

See [Testing and verification](docs/TESTING.md) for commands, evidence expectations, and external acceptance gates.

## Documentation map

| Document | Purpose |
|---|---|
| [Documentation index](docs/README.md) | Start here; navigate all project documentation |
| [Feature catalogue](docs/FEATURES.md) | Feature details, execution boundaries, and capability limitations |
| [Architecture](docs/ARCHITECTURE.md) | Components, data flow, local/cloud boundaries, and runtime design |
| [Setup guide](docs/SETUP.md) | Local environment, Firebase, secrets, build and troubleshooting |
| [Testing guide](docs/TESTING.md) | Test strategy, CI jobs, reproducible commands, and acceptance evidence |
| [Security architecture](docs/SECURITY.md) | Threat boundaries and implemented safeguards |
| [Contributing](CONTRIBUTING.md) | Contribution workflow and quality gates |
| [Security reporting](SECURITY.md) | Responsible vulnerability disclosure |
| [Changelog](CHANGELOG.md) | Curated user-facing changes |

## Roadmap and known boundaries

Areas requiring continuing validation include:
- Real Firebase Google sign-in, App Check, Firestore emulator/rules parity, and live cloud-sync journeys.
- Recovery behavior for pending sync operations and cross-device restoration.
- API 24/25 and API 35 instrumented/Maestro journeys where test suites are present.
- Physical-device stability, memory pressure, thermal behavior, and longer-duration workloads on low-end Android hardware.
- Archive import resilience, Keystore lifecycle/restore behavior, dependency vulnerability review, and signed release acceptance.
- Production release identity, signing credentials, and branch protection.

These are validation and release-readiness items, not evidence that every listed feature is broken. Track current evidence in [Testing](docs/TESTING.md) and the historical [reconciliation ledger](docs/audits/RECONCILIATION_LEDGER.md).

## Project links

- Source code: https://github.com/bowoheru37-crypto/ForPrompt
- Issues and feature requests: https://github.com/bowoheru37-crypto/ForPrompt/issues
- Pull requests: https://github.com/bowoheru37-crypto/ForPrompt/pulls
- GitHub Actions: https://github.com/bowoheru37-crypto/ForPrompt/actions

## Search topics

Android AI studio, offline-first Android app, Kotlin AI application, Jetpack Compose studio, AI prompt engineering, procedural texture generator, PBR texture tools, Loomis character pose generator, HTML5 game prototyping, Android polyglot code editor, WebAssembly sandbox, Lua interpreter, Python-Lite interpreter, local knowledge base, Firebase AI Logic, Room database, Android Keystore, mobile developer tools.

---

**Forge Studio / ForPrompt** — an integrated, security-conscious Android workspace for prompt engineering, procedural creation, coding, and local-first experimentation.
