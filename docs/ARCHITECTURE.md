# Architecture

## System overview

Forge Studio is a native Android application organized around a Compose presentation layer, lifecycle-aware state, a repository boundary, local Room persistence, and optional cloud/provider adapters.

```text
Compose Material 3 screens
          |
ForgeViewModel (StateFlow)
          |
ForgeRepository
     /           \
Room v3       Firebase adapters
local-first   Auth / Firestore / AI Logic
     \           /
   sync and reconciliation
          |
AI / Prompt Craft / Procedural Asset / Audio
          |
Runtime sandboxes and compiler adapters
          |
SAF export and device diagnostics
```

## Main source areas

| Area | Responsibility |
|---|---|
| `app/src/main/java/com/example/ui/` | Compose screens and user interactions |
| `ForgeViewModel.kt` | UI state, lifecycle-aware orchestration, user actions |
| `data/repository/ForgeRepository.kt` | Local/cloud repository operations and synchronization |
| `data/local/ForgeDatabase.kt` | Room database and migrations |
| `data/repository/SnapshotReconciler.kt` | Reconciliation of local and remote snapshots |
| `data/ai/` | AI model catalog, prompt context, and audio functionality |
| `data/visual/` | Procedural visual asset generation and visual lexicon |
| `data/game/` | Game-oriented generation/runtime foundation |
| `data/runtime/` | Interpreters, WAT/WASM, and sandbox execution |
| `data/network/` | Endpoint policy, guarded HTTP clients, and integrations |
| `core/SecureKeyStore.kt` | Encrypted local provider credential storage |
| `core/diagnostics/` | Non-destructive on-device diagnostic checks |

Paths are descriptive anchors; consult the current source tree for exact class ownership before making code changes.

## State and UI

Compose screens observe state through ViewModel flows and lifecycle-aware collection. The ViewModel delegates persistence and synchronization to repository components rather than making UI composables own database or cloud policy.

Workspace switches must dispose of prior ViewModel resources. Coroutine cancellation must propagate rather than being converted into ordinary failures.

## Local persistence

Room schema v3 is the local source of truth for the offline workspace.

Design properties include:
- User-scoped composite primary keys `(userId, id)`.
- User-scoped delete operations.
- Non-destructive migration chain from v1 to v2 and v2 to v3.
- A pending-delete tombstone outbox so local deletion intent survives offline periods.
- Compare-and-set synchronization markers to avoid marking changed rows as synced.
- Snapshot reconciliation that protects unsynced local edits and handles remote deletions.

The local guest workspace uses the `local_guest` owner key. It is not an authenticated Firebase identity.

## Cloud boundary and synchronization

Firebase Authentication, Firestore, App Check, and Firebase AI Logic are optional remote capabilities that require correct project configuration and network access. Firestore operations are gated by the cloud authorization state. Firestore rules and Kotlin model update allowlists must remain aligned.

A Firebase app initialization check is not proof of user authentication. A non-zero pending sync count means work remains queued; it is not proof that a remote write succeeded or failed. Validate the complete sign-in → authorization → sync → read-back path before claiming cloud acceptance.

## Prompt and generation pipeline

Prompt Craft combines structured prompt inputs, domain tag inference, local Brain context ranking, Loomis-inspired construction, camera-angle selection, and seeded variation. Reference context is treated as untrusted input and bounded before being passed to model workflows.

Procedural generation is local algorithmic synthesis:
- Noise fields: fBm, ridged, Worley, and domain warp.
- Texture channels: albedo, normal, height, roughness.
- Character exploration: eight-direction pose/turnaround sheet.
- Game prototypes: genre blueprints to self-contained HTML5 Canvas output.
- Audio: bounded PCM synthesis and procedural music patterns.

These pathways should not be conflated with learned diffusion inference.

## Runtime isolation

The nine runtime/compiler pathways use distinct execution strategies. Pure-Kotlin interpreters run bounded subsets of languages. WebView handles JavaScript and WASM under explicit restrictions. Go, Rust, and C use external compiler services when configured.

Limits on source size, collections, output, nesting, memory, archive sizes, and response bodies are part of the safety model. Avoid adding unrestricted evaluation or Android Dynamic Code Loading.

## Network and credential security

Network clients validate endpoint schemes/hosts, use guarded DNS, reject unsafe private/reserved address targets, validate redirects, and bound response bodies. Third-party provider keys are encrypted by Android Keystore using AES-256-GCM and excluded from backup paths.

See [Security architecture](SECURITY.md) for threat boundaries and [Setup](SETUP.md) for configuration.
