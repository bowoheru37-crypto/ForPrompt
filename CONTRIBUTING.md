# Contributing to Forge Studio

Thank you for considering a contribution. Changes should preserve the offline-first architecture, security boundaries, low-resource safeguards, and existing project behavior.

## Before changing code

1. Read the [feature catalogue](docs/FEATURES.md), [architecture](docs/ARCHITECTURE.md), and [security architecture](docs/SECURITY.md).
2. Inspect the current implementation and tests before adding a new module or abstraction.
3. Prefer extending canonical helpers over introducing duplicate validators, repositories, serializers, provider routers, or state owners.
4. Keep changes focused and avoid unrelated refactors.
5. Preserve historical audit evidence; do not rewrite old test results as if they describe a newer commit.

## Development checks

Run the applicable checks:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

For Firebase rules changes, also run the Firestore emulator tests when the configured dependencies and emulator are available. For UI or lifecycle changes, add instrumented/Maestro coverage where practical.

## Engineering requirements

- Preserve cancellation semantics; do not swallow `CancellationException`.
- Bound input sizes, response bodies, archive extraction, collections, recursion/nesting, and output.
- Reuse `EndpointPolicy` and guarded networking for external URLs.
- Do not introduce Android Dynamic Code Loading.
- Do not weaken authentication gates, Firestore ownership rules, vault encryption, or backup exclusions.
- Keep Firestore model allowlists aligned with `firestore.rules`.
- Do not commit secrets, provider keys, Firebase private material, signing files, generated build output, or user data.
- Consider Android API 24 compatibility and low-RAM devices.
- Document user-visible behavior and known limitations.

## Pull request checklist

- [ ] Scope and rationale are clear.
- [ ] Existing behavior and architecture have been inspected.
- [ ] Regression tests cover the change.
- [ ] Unit/Robolectric tests pass.
- [ ] Android Lint passes or warnings are explained.
- [ ] Debug APK builds successfully.
- [ ] Security and resource-boundary implications are reviewed.
- [ ] Firebase rules/model parity is checked when relevant.
- [ ] Documentation is updated without unsupported claims.
- [ ] Exact commit SHA and test evidence are included.

Do not claim a suite passed if it was skipped. Do not merge a release-critical change before required exact-commit checks complete.
