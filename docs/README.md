# Forge Studio documentation

This documentation describes the current ForPrompt repository and its Android application. It is organized around user capabilities, architecture, setup, verification, and security. Historical audit records are retained separately so that previous evidence is not silently rewritten as current evidence.

## Start here

| If you need to… | Read |
|---|---|
| Understand the product and its supported workflows | [Feature catalogue](FEATURES.md) |
| Understand modules, data ownership, and execution paths | [Architecture](ARCHITECTURE.md) |
| Clone, configure Firebase, and build the app | [Setup guide](SETUP.md) |
| Run tests and interpret CI evidence | [Testing and verification](TESTING.md) |
| Review security boundaries and controls | [Security architecture](SECURITY.md) |
| Contribute changes safely | [Contributing guide](../CONTRIBUTING.md) |
| Report a security issue | [Security reporting policy](../SECURITY.md) |
| Review curated changes | [Changelog](../CHANGELOG.md) |

## Project at a glance

Forge Studio is an offline-first Android workspace built with Kotlin and Jetpack Compose Material 3. It combines AI-assisted prompt workflows, Room-backed local knowledge and project data, procedural visual/game assets, audio synthesis, sandboxed runtimes, optional Firebase services, and one-tap device diagnostics.

Key implementation boundaries:
- Android minimum API 24; compile and target SDK 37.
- Room schema v3 is the local persistence baseline.
- Local guest workspace is distinct from authenticated cloud access.
- Optional remote compiler endpoints and Firebase services require network/configuration.
- Procedural generation is not equivalent to a general-purpose offline diffusion model.
- CI suites that are conditional and skipped must not be reported as passed.

## Documentation maintenance

Keep claims tied to source code, configuration, or reproducible test evidence. When a feature is partial, provider-dependent, or not yet accepted on physical devices, state that boundary explicitly. Preserve historical audit entries and add dated updates rather than rewriting prior evidence.
