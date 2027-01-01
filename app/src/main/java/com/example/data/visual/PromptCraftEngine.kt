package com.example.data.visual

import com.example.data.CachedBrainItemEntity
import kotlin.math.abs
import kotlin.math.ln

/**
 * Single source of truth for Forge Studio's prompt engineering, Andrew Loomis
 * anatomy/planar-light craft, 8-direction pose + camera perspective matrix,
 * game genre blueprints, anti-repeat seeded variations, and bounded Brain
 * relevance ranking. Pure Kotlin (zero Android/network dependencies).
 */
enum class ArtStylePreset(
    val id: String,
    val label: String,
    val craftDirective: String,
    val negativeExtra: String
) {
    PHOTOREAL(
        id = "photoreal",
        label = "Photo",
        craftDirective = "photorealistic raw DSLR look, mass-before-detail light planes, physically accurate Fresnel & GGX specular, micro skin/surface pores, natural imperfections, grounded contact shadow, calibrated 5600K/3200K color balance",
        negativeExtra = "cartoon outline, plastic CGI sheen, airbrushed wax texture"
    ),
    LOOMIS_STUDY(
        id = "loomis",
        label = "Loomis",
        craftDirective = "Andrew Loomis academic realism construction: cranial sphere with flattened side-planes, crisp brow/nose/chin facial thirds, midline centerline matching head yaw & tilt, ribcage-over-pelvis contrapposto twist, distinct light-family vs shadow-family planar separation, anatomical foreshortening, measured proportion accuracy",
        negativeExtra = "flat symbolic face, misaligned eyes, rubbery anatomy, broken perspective"
    ),
    GAME_SPRITE(
        id = "sprite",
        label = "Sprite",
        craftDirective = "production-ready 2D game asset sprite, bold readable silhouette at mobile scale, clean alpha-friendly dark neutral background, crisp rim separation, consistent light direction from upper-left key, cohesive color clusters",
        negativeExtra = "muddy background clutter, cropped limbs, inconsistent light angle, blurry edges"
    ),
    ISOMETRIC(
        id = "isometric",
        label = "Iso",
        craftDirective = "clean isometric 30-degree game art projection, crisp architectural plane separation, modular tile-aligned footprint, baked ambient occlusion in creases, readable figure-ground contrast for mobile screens",
        negativeExtra = "warped vanishing point, perspective fish-eye drift, floating base"
    ),
    ANIME_CEL(
        id = "anime",
        label = "Anime",
        craftDirective = "refined cel-shaded illustration, two-tone shadow bands with warm/cool shift, expressive clean line weight variation, sharp eye catchlights, dynamic gesture arc, theatrical rim highlight",
        negativeExtra = "muddy airbrush shading, stiff mannequin pose, tangled linework"
    ),
    PIXEL_ART(
        id = "pixel",
        label = "Pixel",
        craftDirective = "crisp handcrafted pixel art, strict low-resolution pixel grid, disciplined 16-to-24 color palette with hue-shifted ramps, zero mixels, clean single-pixel silhouette outline, readable dithering",
        negativeExtra = "blurry anti-aliasing, mixed pixel sizes, JPEG artifacts, pillow shading"
    ),
    LOW_POLY(
        id = "lowpoly",
        label = "Low-Poly",
        craftDirective = "stylized low-poly 3D game asset, faceted flat-shaded planes showing clear volume normals, gradient-mapped albedo palette, soft bounce hemisphere fill, clean geometric silhouette",
        negativeExtra = "high-frequency noisy texture, messy overlapping triangles"
    ),
    MINIMAL_UI(
        id = "ui",
        label = "HUD/UI",
        craftDirective = "clean minimalist game HUD and interface asset, crisp vector geometry, high-contrast legibility at small mobile sizes, balanced padding, subtle surface depth without heavy blur",
        negativeExtra = "cluttered ornamental text, unreadable micro labels, messy gradients"
    )
}

enum class AssetRole(
    val id: String,
    val label: String,
    val framingDirective: String
) {
    SCENE(
        id = "scene",
        label = "Scene",
        framingDirective = "complete environment composition with clear foreground framing, focal midground subject, and atmospheric distant depth layer"
    ),
    CHARACTER(
        id = "character",
        label = "Character",
        framingDirective = "full-body character design centered with generous margin, feet visibly grounded with contact shadow, clear weapon/prop silhouette, neutral pose readability"
    ),
    PROP(
        id = "prop",
        label = "Prop",
        framingDirective = "isolated modular game prop centered on clean uniform dark backdrop, crisp material breakup, edge wear along convex bevels, zero cropped corners"
    ),
    HUD(
        id = "hud",
        label = "HUD",
        framingDirective = "cohesive modular game HUD element kit arranged cleanly on a uniform dark slate canvas with even spacing and zero text gibberish"
    ),
    PARALLAX_BG(
        id = "parallax",
        label = "Parallax",
        framingDirective = "horizontal side-scrolling parallax layer set, seamless left-right edge continuity, strong aerial perspective haze separating far hills, mid silhouettes, and near ground"
    ),
    ICON(
        id = "icon",
        label = "Icon",
        framingDirective = "centered symmetrical app or inventory emblem, generous safe padding, strong icon-scale contrast, zero messy micro-text"
    ),
    SPRITE_SHEET_8DIR(
        id = "sheet_8dir",
        label = "8-Dir Sheet",
        framingDirective = "clean 4x2 grid turnaround sprite sheet showing the EXACT SAME subject in all 8 compass directions (Row 1: N, NE, E, SE; Row 2: S, SW, W, NW), identical scale, identical baseline feet height, identical outfit/colors/lighting rig across every cell, uniform dark neutral background with clear cell margins"
    )
}

enum class Direction8(
    val id: String,
    val label: String,
    val yawDeg: Int,
    val poseCue: String
) {
    ALL_8(
        id = "all8",
        label = "All 8",
        yawDeg = -1,
        poseCue = "full 8-direction turnaround (N 0° back, NE 45° rear-right, E 90° right profile, SE 135° front-right 3/4, S 180° front, SW 225° front-left 3/4, W 270° left profile, NW 315° rear-left) preserving locked silhouette proportions, head height, and costume landmarks"
    ),
    N(0, "N", 0, "facing away (0° yaw, rear view), dorsal silhouette & back details dominant, head sphere shows occipital curve and nape, heels aligned on baseline"),
    NE(1, "NE", 45, "rear three-quarter right (45° yaw), right shoulder slightly forward, cheek edge grazing jaw plane, depth foreshortening on trailing arm"),
    E(2, "E", 90, "strict right profile (90° yaw), Loomis side-plane flat toward camera, nose/chin contour sharp against backdrop, balanced center-of-gravity line"),
    SE(3, "SE", 135, "front three-quarter right (135° yaw), classic hero view, Loomis midline offset toward right edge, ribcage turned against pelvis contrapposto"),
    S(4, "S", 180, "straight front view (180° yaw), symmetrical landmark alignment, facial thirds horizontal on eye line, bilateral shoulder balance"),
    SW(5, "SW", 225, "front three-quarter left (225° yaw), Loomis midline offset toward left edge, key light sweeping across brow ridge and sternum"),
    W(6, "W", 270, "strict left profile (270° yaw), crisp dorsal-to-ventral silhouette contrast, ear aligned at vertical midpoint of Loomis cranial sphere"),
    NW(7, "NW", 315, "rear three-quarter left (315° yaw), left shoulder angled away, rim light carving back plane and hair volume");

    constructor(order: Int, label: String, yawDeg: Int, poseCue: String) :
        this(label.lowercase(), label, yawDeg, poseCue)

    companion object {
        val compassOrder: List<Direction8> = listOf(N, NE, E, SE, S, SW, W, NW)
    }
}

enum class CameraAngle(
    val id: String,
    val label: String,
    val pitchDeg: Int,
    val lensMm: Int,
    val perspectiveCue: String
) {
    EYE_LEVEL("eye", "Eye", 0, 50, "eye-level horizon (0° pitch, 50mm natural lens), upright verticals parallel, neutral truthful proportions"),
    LOW_ANGLE("low", "Low", -22, 28, "heroic low-angle view (-22° pitch, 28mm wide lens), horizon low in frame, subtle upward vanishing convergence magnifying scale"),
    HIGH_ANGLE("high", "High", 28, 35, "high-angle overview (+28° pitch, 35mm lens), horizon raised near top third, clear ground plane and footprint visibility"),
    ISOMETRIC_3Q("iso", "Iso 3/4", 35, 85, "true 3/4 isometric perspective (+35° pitch, parallel telephoto projection), consistent 2:1 diagonal ground grid, zero wide distortion"),
    TOP_DOWN("top", "Top", 78, 50, "near top-down tactical view (+78° pitch), strong silhouette read of shoulders, head, and ground shadow offset"),
    SIDE_ORTHO("side", "Side", 0, 85, "flat side-scrolling orthographic elevation (0° pitch, telephoto compression), clean parallax plane depth"),
    WORMS_EYE("worm", "Worm", -45, 20, "dramatic worm's-eye angle (-45° pitch, 20mm ultra-wide), extreme vertical foreshortening, soaring overhead canopy/sky"),
    BIRDS_EYE("bird", "Bird", 88, 24, "zenith bird's-eye map view (+88° pitch), pure geometric footprint layout and crisp directional shadow vectors"),
    OVER_SHOULDER("ots", "OTS", 4, 35, "over-the-shoulder cinematic framing (+4° pitch, 35mm lens), soft foreground shoulder frame leading toward midground subject")
}

enum class GameGenre(
    val id: String,
    val label: String,
    val coreLoop: String,
    val physicsSpec: String,
    val controlsSpec: String,
    val hudSpec: String,
    val audioSpec: String
) {
    ARCADE(
        "arcade", "Arcade",
        "fast pickup-and-play dodge/collect loop with escalating wave speed, combo multiplier, and risk-reward powerups",
        "fixed-step simulation with clamped dt <= 0.05s, AABB/circle swept collisions, screen-edge wrapping or bounce",
        "single-thumb smooth drag steering + tap dash/action with generous 48px hit targets",
        "minimalist top-left score & combo counter, top-right hearts/shield pips, mute & pause icons, clean title/game-over cards",
        "crisp Web Audio pentatonic chimes for pickups, rising pitch combo ticks, crunchy low-pass noise impact"
    ),
    PLATFORMER(
        "platformer", "Platformer",
        "kinetic jump-and-dash course across layered parallax stages with hazards, checkpoints, and collectible stars",
        "coyote time 110ms, jump input buffer 120ms, variable jump height on release, snappy acceleration/friction curves",
        "left thumb virtual L/R zone + right thumb jump/dash buttons (>= 52px), full keyboard WASD/Space support",
        "compact corner coin/star counter, subtle progress bar, pause toggle, unobstructed >= 85% playfield",
        "springy pitch-sweep jump blip, soft footstep tick, chord flourish on checkpoint & star grab"
    ),
    SHOOTER(
        "shooter", "Shooter",
        "wave survival arena with distinct enemy windup telegraphs, smart flanking drones, upgrades, and boss cadence",
        "pooled projectiles and particles (zero GC spikes), brief 40ms hitstop on heavy kills, decaying camera shake",
        "smooth drag movement with auto-fire or tap special burst, crisp dodge roll cooldown indicator",
        "corner health arc, wave badge, boss bar only when active, zero text walls over playfield",
        "punchy filtered-saw laser chirp, sub-bass explosion thump, ascending wave-clear synth triad"
    ),
    PUZZLE(
        "puzzle", "Puzzle",
        "satisfying match/slide/logic board with cascading combos, limited-move strategy, and multi-tier progressive levels",
        "deterministic grid state transitions with <= 180ms easing, valid-move highlighting, zero-deadlock reshuffle",
        "tap or swipe cells (>= 48px each), instant undo & smart hint button",
        "clean top strip showing level, moves left, goal pips, and star threshold",
        "harmonic marimba-like scale progression scaling upward with chain length"
    ),
    RPG(
        "rpg", "RPG",
        "top-down micro-quest exploration with NPC dialogue cues, stamina combat, loot pickups, and shrine healing",
        "tile collision sliding, knockback impulse, invulnerability blink frames, day/night tint cycle",
        "floating virtual joystick + attack/interact/dash circular buttons in lower right",
        "slim HP/SP bars, compact inventory slot badges, crisp minimap dot corner",
        "soft Dorian ambient drone, metallic slash sweep, warm bell arpeggio on level-up"
    ),
    RACING(
        "racing", "Racing",
        "high-speed lane/drift circuit with boost pads, traffic/debris hazards, lap timer, and rubber-band rival",
        "speed-dependent steering curve, drift slip angle with tire marks, parallax roadside depth scaling",
        "left/right steering zones or smooth horizontal drag + nitro boost tap",
        "minimalist corner speedometer, lap pill, nitro charge bar, race position badge",
        "dynamic oscillator engine hum mapped to speed, whoosh on boost, crisp checkpoint chime"
    )
}

data class VariationSignature(
    val seed: Long,
    val lightingMood: String,
    val timeOfDay: String,
    val atmosphere: String,
    val paletteHarmony: String,
    val compositionTwist: String,
    val secondaryDetail: String,
    val surfaceMood: String
)

data class CraftedImagePrompt(
    val fullPrompt: String,
    val negativePrompt: String,
    val variation: VariationSignature,
    val inferredTags: List<String>,
    val termCount: Int
)

/**
 * Deterministic SplitMix64 PRNG (zero allocation, cross-platform identical).
 */
class SeededRng(seed: Long) {
    private var state: Long = seed xor -7046029254386353131L

    fun nextLong(): Long {
        state += -7046029254386353131L
        var z = state
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    fun nextDouble(): Double = ((nextLong() ushr 11) * (1.0 / (1L shl 53)))

    fun nextFloat(): Float = nextDouble().toFloat()

    fun nextInt(bound: Int): Int {
        if (bound <= 1) return 0
        return ((nextLong() ushr 1) % bound.toLong()).toInt()
    }

    fun <T> pick(items: List<T>): T = items[nextInt(items.size)]
}

object PromptCraftEngine {

    private val LIGHTING_MOODS = listOf(
        "warm raking key with cool cerulean bounce fill",
        "high-contrast chiaroscuro sculpting primary mass planes",
        "soft overcast north-window diffused key with subtle rim",
        "split Rembrandt key with crisp triangle cheek highlight",
        "strong backlight rim with translucent edge scatter",
        "dual practical amber and cyan cross-lighting",
        "dramatic top-down theatrical pool key with deep grounded shadow",
        "golden side-graze highlighting texture micro-relief"
    )

    private val TIME_OF_DAY = listOf(
        "crisp dawn mist",
        "late morning clear daylight",
        "high sun with sharp contact shadows",
        "amber golden hour",
        "blue-hour twilight with glowing practicals",
        "moonlit clear night",
        "storm-break overcast luminosity",
        "hazy tropical afternoon"
    )

    private val ATMOSPHERES = listOf(
        "clean dry air with crisp distant ridge separation",
        "delicate drifting dust motes catching light beams",
        "light low-lying valley mist adding depth layers",
        "fine rain sheen with wet micro-specular breakup",
        "warm rising smoke wisps and subtle ambient glow",
        "salt-air horizon haze with gentle aerial perspective",
        "floating glowing spores/embers punctuating shadow zones"
    )

    private val PALETTE_HARMONIES = listOf(
        "obsidian slate, brushed cyan, muted ember accent",
        "terracotta ochre, deep indigo shadow, pale bone highlight",
        "moss emerald, wet basalt charcoal, sunlit chartreuse edge",
        "warm ivory, burnt sienna, cool teal shadow plane",
        "cobalt midnight, coral neon accent, silver specular",
        "dusty sandstone, copper patina, faded sky azure",
        "crimson lacquer, smoked bronze, jade secondary trim",
        "graphite monochrome with restrained amber focal accent"
    )

    private val COMPOSITION_TWISTS = listOf(
        "dynamic rule-of-thirds focal anchor with open breathing room",
        "subtle Dutch energy tilt conveying motion momentum",
        "framed foreground element drawing eye straight to subject",
        "bold centered iconic balance with layered depth echo",
        "sweeping diagonal leading lines converging behind focal mass",
        "tight asymmetric negative-space framing for hero readability"
    )

    private val SECONDARY_DETAILS = listOf(
        "subtle environmental wear, scuffs, and lived-in dust settling on upward planes",
        "wind-swept fabric edges and stray hair strands suggesting subtle air movement",
        "micro-cracks, chipped bevels, and rainwater pooling along ground seams",
        "delicate botanical encroachment and weathered patina in recessed corners",
        "fine mechanical fasteners, stitched leather seams, and authentic material joins",
        "scattered tiny ground pebbles, fallen leaves, and organic debris anchoring contact points"
    )

    private val SURFACE_MOODS = listOf(
        "tactile matte-to-satin roughness contrast without plastic uniformity",
        "rain-darkened albedo with localized clearcoat specular pools",
        "dry sun-bleached pigment with dusty cavity accumulation",
        "burnished metallic bevels contrasting against rough woven cloth",
        "soft organic subsurface translucency balanced by crisp opaque shadows"
    )

    private val TAG_RULES: List<Pair<String, List<String>>> = listOf(
        "character" to listOf("character", "hero", "warrior", "person", "girl", "boy", "man", "woman", "portrait", "karakter", "orang", "wajah", "ninja", "knight", "samurai", "wizard", "robot", "creature", "monster", "ghost", "hantu", "kucing", "cat", "sprite"),
        "portrait" to listOf("portrait", "face", "head", "closeup", "close-up", "wajah", "potret", "loomis", "bust", "expression"),
        "closeup" to listOf("closeup", "close-up", "macro", "detail", "eye", "eyes", "mata"),
        "desert" to listOf("desert", "sand", "canyon", "dune", "gurun", "pasir", "mesa", "arid", "oasis"),
        "water" to listOf("water", "ocean", "sea", "river", "lake", "beach", "wave", "air", "laut", "pantai", "sungai", "pool", "waterfall"),
        "underwater" to listOf("underwater", "coral", "submarine", "bawah laut", "diving", "abyss"),
        "rain" to listOf("rain", "storm", "hujan", "drizzle", "wet", "puddle", "basah"),
        "wet" to listOf("wet", "rain", "puddle", "slick", "basah", "glossy", "asphalt"),
        "jungle" to listOf("jungle", "forest", "trees", "canopy", "hutan", "bamboo", "bambu", "moss", "tropical", "tropis", "swamp"),
        "foliage" to listOf("leaf", "leaves", "grass", "plant", "flower", "daun", "rumput", "forest", "jungle", "garden", "taman"),
        "village" to listOf("village", "market", "desa", "pasar", "kampung", "indonesia", "nusantara", "rice", "sawah", "hut", "warung"),
        "building" to listOf("building", "castle", "temple", "city", "house", "tower", "istana", "candi", "rumah", "kota", "architecture", "ruin"),
        "street" to listOf("street", "alley", "road", "jalan", "gang", "asphalt", "sidewalk", "market"),
        "night" to listOf("night", "midnight", "dark", "malam", "gelap", "moon", "bulan", "star", "bintang"),
        "sunset" to listOf("sunset", "sunrise", "dawn", "dusk", "senja", "fajar", "golden hour"),
        "neon" to listOf("neon", "cyber", "cyberpunk", "synthwave", "futuristic", "sci-fi", "scifi", "laser", "glow", "hologram"),
        "horror" to listOf("horror", "ghost", "spooky", "haunted", "hantu", "seram", "creepy", "foggy"),
        "vehicle" to listOf("car", "bike", "motor", "buggy", "ship", "plane", "drone", "mech", "mobil", "pesawat", "racing", "balap", "tank", "spaceship"),
        "interior" to listOf("interior", "room", "kitchen", "library", "ruang", "kamar", "indoor", "tavern", "lab", "cockpit"),
        "openworld" to listOf("openworld", "open world", "landscape", "mountain", "valley", "gunung", "lembah", "island", "pulau", "world", "terrain")
    )

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "into", "your", "have", "will",
        "yang", "dan", "dari", "untuk", "dengan", "pada", "dalam", "bisa", "agar", "buat",
        "make", "create", "build", "generate", "using", "about", "like", "very", "more", "most",
        "file", "code", "app", "new", "use", "all", "are", "was", "not", "but", "can", "you"
    )

    private const val MAX_RECENT_SIGNATURES = 32
    private val recentLock = Any()
    private val recentHashes = LinkedHashMap<String, Long>(64, 0.75f, false)
    private var variationCounter = 1L

    fun stableHash64(text: String): Long {
        var h = -3750763034362895579L // FNV-1a 64-bit offset basis
        for (ch in text) {
            h = h xor ch.code.toLong()
            h *= 1099511628211L
        }
        return h
    }

    /**
     * Generates a fresh anti-repeat seed for every call unless an explicit seed is supplied.
     * Guarantees repeating the exact same prompt rotates style/lighting/palette/composition.
     */
    fun nextVariationSeed(domain: String, prompt: String, explicitSeed: Long? = null): Long {
        if (explicitSeed != null && explicitSeed != 0L) return explicitSeed
        synchronized(recentLock) {
            val base = stableHash64("${domain.lowercase()}::${prompt.trim().lowercase()}")
            var candidate = base xor (variationCounter++ * -7046029254386353131L)
            if (candidate == 0L) candidate = 0x5EED_CAFE_1234L
            val sigKey = "$domain:$candidate"
            recentHashes[sigKey] = candidate
            while (recentHashes.size > MAX_RECENT_SIGNATURES) {
                val eldest = recentHashes.entries.iterator().next().key
                recentHashes.remove(eldest)
            }
            return candidate
        }
    }

    fun variationFor(seed: Long): VariationSignature {
        val rng = SeededRng(seed)
        return VariationSignature(
            seed = seed,
            lightingMood = rng.pick(LIGHTING_MOODS),
            timeOfDay = rng.pick(TIME_OF_DAY),
            atmosphere = rng.pick(ATMOSPHERES),
            paletteHarmony = rng.pick(PALETTE_HARMONIES),
            compositionTwist = rng.pick(COMPOSITION_TWISTS),
            secondaryDetail = rng.pick(SECONDARY_DETAILS),
            surfaceMood = rng.pick(SURFACE_MOODS)
        )
    }

    fun inferTagsFromPrompt(prompt: String, fallbackTags: List<String> = emptyList()): List<String> {
        val low = prompt.lowercase()
        val matched = linkedSetOf<String>()
        for ((tag, keywords) in TAG_RULES) {
            if (keywords.any { kw -> kw in low }) {
                matched.add(tag)
            }
        }
        fallbackTags.forEach { t ->
            val clean = t.trim().lowercase()
            if (clean.isNotEmpty() && clean != "mobile" && clean != "game") matched.add(clean)
        }
        if (matched.isEmpty()) matched.add("outdoor")
        return matched.toList()
    }

    private data class IndexedBrainDoc(
        val item: CachedBrainItemEntity,
        val titleTokens: Set<String>,
        val tagTokens: Set<String>,
        val bodyTokens: Set<String>,
        val index: Int
    )

    /**
     * Bounded TF-IDF-style token-overlap + tag + category + recency Brain ranker.
     * Single-pass tokenization eliminates redundant regex splits and string joins.
     */
    fun rankBrainItems(
        items: List<CachedBrainItemEntity>,
        query: String,
        maxItems: Int = 8
    ): List<CachedBrainItemEntity> {
        val active = items.filter { it.enabled && it.content.isNotBlank() }
        if (active.isEmpty() || maxItems <= 0) return emptyList()
        val queryTokens = tokenize(query)
        if (queryTokens.isEmpty()) {
            return active.sortedWith(
                compareByDescending<CachedBrainItemEntity> { it.updatedAtMs }
                    .thenBy { it.title }
            ).take(maxItems)
        }

        val docCount = active.size.toDouble()
        val docFreq = HashMap<String, Int>(active.size * 8)
        val seenInDoc = HashSet<String>(32)
        val indexedDocs = ArrayList<IndexedBrainDoc>(active.size)

        active.forEachIndexed { idx, item ->
            val titleTokens = tokenize(item.title)
            val tagTokens = tokenize(item.tagsCsv)
            val bodyTokens = tokenize(item.content)
            seenInDoc.clear()
            seenInDoc.addAll(titleTokens)
            seenInDoc.addAll(tagTokens)
            seenInDoc.addAll(bodyTokens)
            for (tok in seenInDoc) {
                docFreq[tok] = (docFreq[tok] ?: 0) + 1
            }
            indexedDocs.add(IndexedBrainDoc(item, titleTokens, tagTokens, bodyTokens, idx))
        }

        val scored = indexedDocs.map { doc ->
            var score = 0.0
            for (qt in queryTokens) {
                val df = docFreq[qt] ?: 0
                if (df == 0) continue
                val idf = ln((docCount + 1.0) / (df + 0.5)) + 1.0
                if (qt in doc.tagTokens) score += 3.2 * idf
                if (qt in doc.titleTokens) score += 2.6 * idf
                if (qt in doc.bodyTokens) score += 1.0 * idf
            }
            if (score > 0.0 && doc.item.category == "SKILL") score += 0.4
            if (doc.item.category == "MEMORY") score += 0.25
            // Gentle recency tie-break without overpowering relevance
            score += ((doc.item.updatedAtMs.coerceAtLeast(0L) % 1_000_000_000L) / 1e12)
            Triple(doc.item, score, doc.index)
        }

        return scored
            .sortedWith(
                compareByDescending<Triple<CachedBrainItemEntity, Double, Int>> { it.second }
                    .thenBy { it.third }
            )
            .take(maxItems)
            .map { it.first }
    }

    internal fun tokenize(text: String): Set<String> {
        if (text.isEmpty()) return emptySet()
        val out = HashSet<String>()
        val len = text.length
        var start = -1
        for (i in 0..len) {
            val isTokenChar = if (i < len) {
                val c = text[i]
                (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9')
            } else false
            if (isTokenChar) {
                if (start == -1) start = i
            } else if (start != -1) {
                val tokLen = i - start
                if (tokLen >= 2) {
                    val tok = text.substring(start, i).lowercase()
                    if (tok !in STOP_WORDS) out.add(tok)
                }
                start = -1
            }
        }
        return out
    }

    internal fun formatVarTag(seed: Long): String =
        abs(seed % 0xFFFFL).toString(16).uppercase().padStart(4, '0')

    fun buildImagePrompt(
        userPrompt: String,
        style: ArtStylePreset,
        role: AssetRole,
        direction: Direction8,
        angle: CameraAngle,
        tier: VisualTier,
        presetTags: List<String> = emptyList(),
        seed: Long = nextVariationSeed("image", userPrompt),
        includeNegative: Boolean = true,
        budgetChars: Int = 1400
    ): CraftedImagePrompt {
        val clean = userPrompt.trim()
        val effectiveDir = if (role == AssetRole.SPRITE_SHEET_8DIR) Direction8.ALL_8 else direction
        val variation = variationFor(seed)
        val extraRoleTags = buildList {
            if (role == AssetRole.CHARACTER || role == AssetRole.SPRITE_SHEET_8DIR || style == ArtStylePreset.LOOMIS_STUDY) {
                add("character")
                add("portrait")
            }
            if (style == ArtStylePreset.ISOMETRIC) add("building")
        }
        val inferredTags = inferTagsFromPrompt(clean, presetTags + extraRoleTags)
        val tagIdHex = formatVarTag(seed)

        val craftedCore = buildList {
            if (clean.isNotEmpty()) add(clean)
            add(role.framingDirective)
            add(style.craftDirective)
            if (role == AssetRole.CHARACTER || role == AssetRole.SPRITE_SHEET_8DIR || style == ArtStylePreset.LOOMIS_STUDY || "character" in inferredTags) {
                add("direction: ${effectiveDir.poseCue}")
                add("camera: ${angle.perspectiveCue}")
            } else {
                add("camera: ${angle.perspectiveCue}")
            }
            add("lighting: ${variation.lightingMood}, ${variation.timeOfDay}")
            add("atmosphere: ${variation.atmosphere}")
            add("palette: ${variation.paletteHarmony}")
            add("composition: ${variation.compositionTwist}")
            add("surface: ${variation.surfaceMood}, ${variation.secondaryDetail}")
        }.joinToString(". ")

        val lexSelection = if (VisualLexiconEngine.terms.isNotEmpty()) {
            VisualLexiconEngine.selectVisualTerms(
                scene = craftedCore,
                tags = inferredTags,
                tier = tier,
                budgetChars = maxOf(budgetChars, craftedCore.length + 160),
                seed = seed
            )
        } else null

        val rawPrompt = lexSelection?.prompt ?: craftedCore
        val negative = if (includeNegative) {
            buildList {
                val baseNeg = lexSelection?.negativePrompt?.takeIf { it.isNotBlank() }
                    ?: VisualLexiconEngine.NEGATIVE_BY_TAG["all"].orEmpty()
                add(baseNeg)
                add(style.negativeExtra)
                if (effectiveDir == Direction8.ALL_8) {
                    add("duplicate identical angles, missing views, mismatched heights, changing costume")
                }
            }.filter { it.isNotBlank() }.distinct().joinToString(", ")
        } else ""

        val finalPrompt = "$rawPrompt [var:$tagIdHex]"
        return CraftedImagePrompt(
            fullPrompt = finalPrompt,
            negativePrompt = negative,
            variation = variation,
            inferredTags = inferredTags,
            termCount = lexSelection?.terms?.size ?: 0
        )
    }

    fun buildWebGameInstruction(
        prompt: String,
        isGame: Boolean,
        genre: GameGenre,
        tier: VisualTier,
        seed: Long = nextVariationSeed(if (isGame) "game" else "web", prompt),
        brainContext: String = ""
    ): String {
        val v = variationFor(seed)
        val varTag = formatVarTag(seed)
        return if (isGame) {
            """
            Build a complete, polished, single-file playable HTML5 Canvas 2D ${genre.label} game tailored to: "$prompt" [var:$varTag].
            - Genre Loop: ${genre.coreLoop}.
            - Physics & Feel: ${genre.physicsSpec}.
            - Controls: ${genre.controlsSpec}.
            - HUD & Shell: Full-viewport Title Screen -> Playing -> Pause/Game Over flow; >= 85% unobstructed playfield; ${genre.hudSpec}; save best score in localStorage.
            - Audio: ${genre.audioSpec}; include mute toggle.
            - Visual Direction: Palette (${v.paletteHarmony}), Lighting (${v.lightingMood}), Atmosphere (${v.atmosphere}), Performance tier ${tier.label} (no heavy CSS blur, shallow DOM, cap particles, smooth 60fps on 720p mobile GPUs).
            - Output valid standalone HTML only (inline CSS & JS, zero external network assets).$brainContext
            """.trimIndent()
        } else {
            """
            Build a complete, responsive, single-file mobile-first HTML5 web app tailored to: "$prompt" [var:$varTag].
            - Visual Direction: Minimalist ergonomic layout, palette (${v.paletteHarmony}), crisp typography, high contrast, >= 48px touch targets, zero clutter or placeholder lore.
            - Architecture: Clean modular state object, localStorage persistence, defensive input validation, light GPU footprint (${tier.label} tier, zero backdrop blur overload).
            - Output valid standalone HTML only (inline CSS & JS, zero external network dependencies).$brainContext
            """.trimIndent()
        }
    }

    fun buildStoryboardInstruction(
        prompt: String,
        aspectRatio: String,
        angle: CameraAngle,
        tier: VisualTier,
        visualPrompt: String,
        negativePrompt: String,
        seed: Long = nextVariationSeed("video", prompt),
        brainContext: String = ""
    ): String {
        val v = variationFor(seed)
        val varTag = formatVarTag(seed)
        return """
        Create a cohesive 5-shot cinematic video storyboard ($aspectRatio) [var:$varTag].
        - Opening Camera Anchor: ${angle.perspectiveCue}.
        - Lighting & Atmosphere Continuity: ${v.lightingMood}, ${v.timeOfDay}, ${v.atmosphere}.
        - Color Script: ${v.paletteHarmony}.
        - Each Shot MUST specify: Duration, Camera Angle & Movement (distinct across shots), Lighting, On-Screen Action, Sound/SFX Cue, Narration, and a concise Image Prompt (no fluff, ${tier.label}-optimized).
        - Visual Guardrails: $visualPrompt. Avoid: $negativePrompt.$brainContext
        """.trimIndent()
    }

    fun buildAudioScriptInstruction(
        prompt: String,
        twoSpeaker: Boolean,
        seed: Long = nextVariationSeed("audio", prompt),
        brainContext: String = ""
    ): String {
        val rng = SeededRng(seed)
        val pacing = rng.pick(listOf("brisk rhythmic cadence", "calm intimate delivery", "dramatic build-up with brief pauses", "warm conversational tempo"))
        val format = if (twoSpeaker) {
            "Write a natural two-speaker podcast/dialogue script with distinct voices (Host A and Host B), banter hooks, and subtle SFX cues."
        } else {
            "Write a crisp single-narrator script ready for Text-to-Speech playback with subtle pacing/breath cues."
        }
        return "$format Pacing style: $pacing. Avoid generic clichés; keep lines punchy and specific to the prompt.$brainContext"
    }

    fun buildCodeInstruction(
        prompt: String,
        language: String,
        tier: VisualTier,
        seed: Long = nextVariationSeed("code", prompt),
        brainContext: String = ""
    ): String {
        val varTag = formatVarTag(seed)
        return "Produce clean, complete, single-file $language code tailored to '$prompt' [var:$varTag]. Prioritize low-memory mobile efficiency (${tier.label}), explicit error handling, zero external paid APIs, zero dead code, and runnable output only.$brainContext"
    }
}
