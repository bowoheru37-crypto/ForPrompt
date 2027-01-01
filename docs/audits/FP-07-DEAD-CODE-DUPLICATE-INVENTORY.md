# FP-07 — dead-code and duplicate-responsibility inventory (partial)

- Review date: 2027-01-01
- Branch: integration/forprompt-comprehensive-audit
- Source tree SHA: `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`
- Tree size: 167 tracked files; 78 Kotlin files; 15 XML files.
- Scope: recursive Git tree basename inventory and exact blob identity. This is not a full reachability, reflection, resource-shrinker or runtime dead-code proof.

## Duplicate basename inventory

Seven basename groups exist in the source tree:

| Basename | Paths | Evidence/disposition |
|---|---|---|
| `.gitignore` | root and `app/.gitignore` | Different blob SHAs; different directory scopes. Retain both until pattern overlap and Gradle/IDE behavior are proven redundant. |
| `build.gradle.kts` | root and `app/build.gradle.kts` | Different blob SHAs; root project and Android app module have distinct Gradle responsibilities. Retain. |
| `AndroidManifest.xml` | `app/src/debug` and `app/src/main` | Different blob SHAs; Android build variants intentionally overlay manifests. Retain. |
| `backup_rules.xml` | debug and main variant resources | Different blob SHAs; debug/release backup policies differ. Retain; do not merge without the owner decision tracked in FP-08. |
| `data_extraction_rules.xml` | debug and main variant resources | Different blob SHAs; Android 12+ variant-specific backup/transfer rules. Retain; FP-08 owner policy gate applies. |
| `ic_launcher.png` | five mipmap density folders | Different blob SHAs; density-specific raster resources. Retain. |
| `ic_launcher_round.png` | five mipmap density folders | Different blob SHAs; density-specific raster resources. Retain. |

## Exact duplicate-content finding

Two Visual Lexicon Markdown paths have the same Git blob SHA and size, proving byte-identical content at this tree:

- `public/assets/aistudio/QEngine-Visual-Lexicon-v2__2__ba34b79e.md`
- `public/assets/aistudio/QEngine-Visual-Lexicon-v2__3__ba34b79e.md`
- Shared blob SHA: `f93b841bb0251d8f5567c6bb23439e492a2a081e`
- Size: 25,098 bytes each.

This is a confirmed duplicate payload, not yet a safe deletion. The GitHub code-search endpoint returned `incomplete_results=true` with zero matches for the exact paths, so that response is not accepted as proof that there are no references. Dynamic asset loading, generated references, external links and history/provenance must be checked before choosing a canonical path or deleting either file.

## Required next steps

1. Search complete tracked source/config/docs for both exact asset paths and basename fragments; inspect dynamic asset enumeration and public URL consumers.
2. Check history/provenance and external consumers before proposing one canonical asset path.
3. Inventory resource IDs, manifest references, reflection/class-name loading, service registration, navigation routes and generated resources before any dead-code disposition.
4. Keep all files until a complete reference proof and exact-head build/test demonstrate safe consolidation.

No file was deleted, renamed or merged in this audit. FP-07 remains IN-PROGRESS; filename similarity alone is not evidence of redundancy.
