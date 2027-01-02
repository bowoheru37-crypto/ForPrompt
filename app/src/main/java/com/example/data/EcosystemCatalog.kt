package com.example.data

/**
 * Single source of truth for Forge Studio's complete starter ecosystem:
 * Knowledge, Memory, Modular Skills, and Plugin Connectors across all generators
 * (Web, Game, Image, Audio/Music, Video/Storyboard, Code) and all 9 runtimes
 * (Node.js, Python, Lua, Go, Rust, WebAssembly, C, Blood, Mungil).
 */
data class EcosystemBrainSeed(
    val category: BrainCategory,
    val title: String,
    val content: String,
    val tags: List<String>
)

data class EcosystemPluginSeed(
    val name: String,
    val endpoint: String,
    val description: String
)

object EcosystemCatalog {

    const val PLUGIN_GOOGLE_SEARCH = "tool://google-search"
    const val PLUGIN_WEBVIEW_PREVIEW = "tool://webview-preview"
    const val PLUGIN_AUTO_BRAIN = "tool://auto-brain"
    const val PLUGIN_SAF_BUNDLE = "tool://saf-bundle"
    const val PLUGIN_LOCAL_V8_WASM = "runtime://local-v8-wasm"
    const val PLUGIN_LOCAL_MICRO_ENGINES = "runtime://local-lua-python-blood-mungil"
    const val PLUGIN_WANDBOX_CLOUD = "https://wandbox.org"
    const val PLUGIN_GITHUB_CLONER = "tool://github-cloner"

    val defaultPlugins: List<EcosystemPluginSeed> = listOf(
        EcosystemPluginSeed("Search Grounding", PLUGIN_GOOGLE_SEARCH, "Live web grounding for Gemini queries"),
        EcosystemPluginSeed("WebView Sandbox", PLUGIN_WEBVIEW_PREVIEW, "Instant in-app preview for HTML5 apps & games"),
        EcosystemPluginSeed("Brain Context", PLUGIN_AUTO_BRAIN, "Inject enabled Knowledge, Memory & Skills into prompts"),
        EcosystemPluginSeed("SAF Export", PLUGIN_SAF_BUNDLE, "Zero-permission upload/download for HTML, ZIP, PNG, WAV & JSON"),
        EcosystemPluginSeed("Node.js / WASM Engine", PLUGIN_LOCAL_V8_WASM, "Offline Chromium V8 + Node shims & native WebAssembly runner"),
        EcosystemPluginSeed("Kotlin Micro-Engines", PLUGIN_LOCAL_MICRO_ENGINES, "Offline pure-Kotlin Lua 5.x, Python-Lite, Blood effects subset & Mungil ID/EN"),
        EcosystemPluginSeed("Cloud Compiler Sandbox", PLUGIN_WANDBOX_CLOUD, "Real online GCC (C), Go, Rust, CPython, Node & Lua compiler API"),
        EcosystemPluginSeed("GitHub Repo Cloner", PLUGIN_GITHUB_CLONER, "Safe ZIP clone (25 MB limit, Zip-Slip protected) into offline browser")
    )

    val builtInEndpoints: Set<String> = defaultPlugins.mapTo(linkedSetOf()) { it.endpoint }

    fun isBuiltInEndpoint(endpoint: String): Boolean = endpoint in builtInEndpoints

    /**
     * Evaluates whether a plugin endpoint is enabled in [connectors].
     * Defaults to true when not yet seeded so fresh offline launches remain functional.
     */
    fun isPluginEnabledFor(connectors: List<CachedConnectorEntity>, endpoint: String): Boolean {
        val matches = connectors.filter { it.endpointOrRepo == endpoint }
        return matches.isEmpty() || matches.any { it.enabled }
    }

    /**
     * Maps a runtime language running on-device to the core plugin endpoint that controls it.
     */
    fun onDevicePluginEndpointFor(languageId: String): String = when (languageId) {
        "nodejs", "wasm" -> PLUGIN_LOCAL_V8_WASM
        else -> PLUGIN_LOCAL_MICRO_ENGINES
    }

    val knowledgePack: List<EcosystemBrainSeed> = listOf(
        EcosystemBrainSeed(
            category = BrainCategory.KNOWLEDGE,
            title = "Polyglot 9-Runtime Guide",
            content = "Forge Studio runs 9 languages: Node.js/JS (offline V8 + Buffer/path/util/process/events/assert shims), Python (offline Python-Lite core or full CPython via Cloud), Lua (offline Lua 5.x core), WebAssembly (offline WAT assembler & .wasm binary runner), Blood (offline algebraic-effects subset inspired by blood-lang.org), Mungil (built-in tiny bilingual ID/EN micro-script), plus Go, Rust, and C (compiled live via Wandbox or custom Piston endpoint).",
            tags = listOf("runtime", "nodejs", "python", "lua", "go", "rust", "wasm", "c", "blood", "mungil")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.KNOWLEDGE,
            title = "QEngine Itel A70 Baseline",
            content = "Optimize all generated web, game, and UI code for 720p entry-level Android GPUs (4 GB RAM): shallow DOM, avoid CSS blur/backdrop filters, prefer transform/opacity animations, cap particles, keep assets compact, and use 48dp minimum touch targets.",
            tags = listOf("qengine", "perf", "mobile", "potato")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.KNOWLEDGE,
            title = "Multimedia Generator Specs",
            content = "Image Studio supports 8 aspect ratios (1:1 to 21:9) & 1K/2K/4K with QEngine 1400ch prompt optimizer. Audio Lab supports TTS, STT dictation, file transcription, ABC music scores, live AudioTrack synth & WAV export. Video Lab supports clip analysis & 5-shot storyboards.",
            tags = listOf("image", "audio", "video", "multimedia")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.KNOWLEDGE,
            title = "Clean Code & Security Standard",
            content = "Never hardcode API keys or export raw secrets in backups/Firestore. Validate inputs, bound file/memory sizes, prevent Zip-Slip, tear down WebViews cleanly, avoid dead code, and use zero-permission Android SAF / Photo Picker.",
            tags = listOf("security", "clean-code", "play-policy")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.KNOWLEDGE,
            title = "Loomis & 8-Dir Game Asset Craft",
            content = "For characters and sprites, apply Andrew Loomis cranial sphere/side-plane/brow-nose-chin thirds, ribcage-pelvis contrapposto, planar light-vs-shadow separation, and locked 8-direction compass turnarounds (N 0°, NE 45°, E 90°, SE 135°, S 180°, SW 225°, W 270°, NW 315°) matched to camera pitch & focal lens.",
            tags = listOf("loomis", "character", "portrait", "sprite", "8-dir", "camera", "game", "asset")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.KNOWLEDGE,
            title = "Mobile Game Runtime Foundation",
            content = "Forge Studio game-generation targets must use measured device tiers. The shared foundation provides 1 km world cells, origin-relative coordinates, Q16.16 arithmetic, a bounded fixed-step clock, deterministic seeded random streams, a 1-4 worker policy (1-2 on low-RAM profiles), and managed-heap budget accounting. Prefer mesh LOD, baked/probe lighting, bounded chunk streaming, and 30 fps low-tier defaults on entry-level phones.",
            tags = listOf("game", "mobile-game", "world-simulation", "deterministic", "low-ram", "qengine")
        )
    )

    val memoryPack: List<EcosystemBrainSeed> = listOf(
        EcosystemBrainSeed(
            category = BrainCategory.MEMORY,
            title = "Brand Voice & Aesthetic",
            content = "Use concise, minimalist, practical Indonesian/English copy. Prefer dark obsidian surfaces, crisp cyan/amber/emerald accents, and clear action-focused layouts with zero clutter.",
            tags = listOf("brand", "ui", "style")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.MEMORY,
            title = "Device Target Profile",
            content = "Default optimization target: entry-level Android smartphone (Itel A70 class, 720p display, 4 GB RAM). Keep runtime loops bounded, avoid heavy blocking work on the main thread, and minimize GC pressure.",
            tags = listOf("device", "mobile", "itel-a70")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.MEMORY,
            title = "Preferred Output Format",
            content = "Return complete, runnable single-file artifacts ready for Codex, Live WebView Preview, or Runtime Lab (Node.js, Python, Lua, Go, Rust, WAT/WASM, C, Blood, Mungil) with brief explanation and zero placeholders.",
            tags = listOf("output", "workflow")
        )
    )

    val skillsPack: List<EcosystemBrainSeed> = listOf(
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "Mobile Game Architect",
            content = "Design a crisp 60fps HTML5 Canvas mobile game loop with fixed-timestep physics, touch joystick or tap controls, score HUD, restart screen, and zero external assets. Optimize draw calls for 720p low-entry Android phones.",
            tags = listOf("game", "html5", "mobile")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "QEngine Potato Auditor",
            content = "Audit the input code or prompt for low-end GPU efficiency. Strip expensive blur/backdrop filters, cap particle budgets, prefer CSS transform/opacity animations, and return the hardened output.",
            tags = listOf("qengine", "perf", "potato")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "Video Director 5-Shot",
            content = "Transform the concept into a tight 5-shot cinematic storyboard (15-30s). For each shot specify Duration, Camera Motion, Lighting, On-Screen Action, Narration Line, and a concise Image Prompt.",
            tags = listOf("video", "storyboard")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "SFX & Music Composer",
            content = "Create a cohesive audio & music direction pack: tempo (BPM), musical key, chord progression, loopable ambience cues, 3 UI/game SFX descriptions, and ABC melody notation.",
            tags = listOf("audio", "music", "sfx")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "UI/UX A11y Reviewer",
            content = "Review the input UI layout for Material 3 polish, high contrast readability, 48dp minimum touch targets, concise mobile copy, and clean hierarchy. Return a prioritized action list plus fixed snippet.",
            tags = listOf("ui", "a11y", "design")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "Bug Hunter & Refactor",
            content = "Inspect the input code for null pointer risks, memory leaks, unhandled errors, logic bugs, and dead code. Fix every issue cleanly and return the streamlined production code.",
            tags = listOf("code", "refactor", "security")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "Polyglot Systems Coder",
            content = "Write clean, zero-dependency, compiler-ready code in Go, Rust, C (C17), WebAssembly Text (WAT i32 modules), or Blood (algebraic effects with effect/handler/perform/resume). Avoid unsafe/unbounded allocations, handle edge cases, print clear output, and return runnable source only.",
            tags = listOf("go", "rust", "c", "wasm", "blood", "systems")
        ),
        EcosystemBrainSeed(
            category = BrainCategory.SKILL,
            title = "Script Automator",
            content = "Build concise, self-contained automation scripts for Node.js (core shims: path, Buffer, events, assert), Python 3 (stdlib-only), Lua 5.x (tables/math/string), or Mungil (tiny bilingual ID/EN micro-script). Return clean runnable code ready for instant on-device execution.",
            tags = listOf("nodejs", "python", "lua", "mungil", "automation")
        )
    )

    val allBrainSeeds: List<EcosystemBrainSeed>
        get() = knowledgePack + memoryPack + skillsPack
}
