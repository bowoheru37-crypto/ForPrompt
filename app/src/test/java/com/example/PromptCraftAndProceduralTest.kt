package com.example

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.CachedBrainItemEntity
import com.example.data.ai.GeminiService
import com.example.data.visual.ArtStylePreset
import com.example.data.visual.AssetRole
import com.example.data.visual.CameraAngle
import com.example.data.visual.Direction8
import com.example.data.visual.GameGenre
import com.example.data.visual.ProceduralAssetEngine
import com.example.data.visual.PromptCraftEngine
import com.example.data.visual.VisualLexiconEngine
import com.example.data.visual.VisualTier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PromptCraftAndProceduralTest {

    @Test
    fun samePromptRepeated_producesDistinctVariationSeedsAndPrompts() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        VisualLexiconEngine.ensureLoaded(ctx)

        val prompt = "cyber samurai in rain"
        val s1 = PromptCraftEngine.nextVariationSeed("image_test", prompt)
        val s2 = PromptCraftEngine.nextVariationSeed("image_test", prompt)
        assertNotEquals("Repeated prompt must rotate seed", s1, s2)

        val p1 = PromptCraftEngine.buildImagePrompt(
            userPrompt = prompt,
            style = ArtStylePreset.LOOMIS_STUDY,
            role = AssetRole.CHARACTER,
            direction = Direction8.SE,
            angle = CameraAngle.LOW_ANGLE,
            tier = VisualTier.POTATO,
            seed = s1
        )
        val p2 = PromptCraftEngine.buildImagePrompt(
            userPrompt = prompt,
            style = ArtStylePreset.LOOMIS_STUDY,
            role = AssetRole.CHARACTER,
            direction = Direction8.SE,
            angle = CameraAngle.LOW_ANGLE,
            tier = VisualTier.POTATO,
            seed = s2
        )
        assertNotEquals("Repeated prompt must vary crafted output", p1.fullPrompt, p2.fullPrompt)
        assertTrue("Loomis style must enforce planar construction", p1.fullPrompt.contains("Loomis"))
        assertTrue("Inferred tags must pick up character & rain", p1.inferredTags.containsAll(listOf("character", "rain")))
    }

    @Test
    fun eightDirectionAndCameraMatrix_isCompleteAndUnique() {
        val dirs = Direction8.compassOrder
        assertEquals(8, dirs.size)
        assertEquals(listOf(0, 45, 90, 135, 180, 225, 270, 315), dirs.map { it.yawDeg })

        val angles = CameraAngle.entries
        assertEquals(9, angles.size)
        assertEquals(9, angles.map { it.id }.toSet().size)

        val sheet = PromptCraftEngine.buildImagePrompt(
            userPrompt = "forest ranger",
            style = ArtStylePreset.GAME_SPRITE,
            role = AssetRole.SPRITE_SHEET_8DIR,
            direction = Direction8.N,
            angle = CameraAngle.ISOMETRIC_3Q,
            tier = VisualTier.BALANCED,
            seed = 77L
        )
        for (dir in dirs) {
            assertTrue("8-dir sheet prompt must include ${dir.label}", sheet.fullPrompt.contains(dir.label))
        }
        assertTrue("8-dir sheet negative must guard duplicates", sheet.negativePrompt.contains("duplicate identical angles"))
    }

    @Test
    fun brainRelevanceRanker_surfacesMatchingDomainKnowledgeFirst() {
        val gemini = GeminiService()
        val items = listOf(
            CachedBrainItemEntity("1", "local_guest", "KNOWLEDGE", "Audio Synth Spec", "BPM chords melody WAV AudioTrack synth", true, "audio,music", 100L, true),
            CachedBrainItemEntity("2", "local_guest", "SKILL", "Loomis Portrait Craft", "cranial sphere side-plane facial thirds contrapposto portrait", true, "loomis,character,portrait", 50L, true),
            CachedBrainItemEntity("3", "local_guest", "SKILL", "Mobile Game Loop", "canvas 60fps touch joystick particles physics", true, "game,html5,mobile", 200L, true)
        )

        val portraitCtx = gemini.buildBrainInjection(items, query = "draw loomis character portrait", maxItems = 1)
        assertTrue("Portrait query must rank Loomis item #1, got: $portraitCtx", portraitCtx.contains("Loomis Portrait Craft"))

        val musicCtx = gemini.buildBrainInjection(items, query = "compose synthwavemusic chords bpm wav", maxItems = 1)
        assertTrue("Music query must rank Audio item #1, got: $musicCtx", musicCtx.contains("Audio Synth Spec"))
    }

    @Test
    fun proceduralNoise_isBoundedFiniteAndSeedSensitive() {
        val n1 = ProceduralAssetEngine.fbm2d(1.3f, 2.7f, 11L)
        val n2 = ProceduralAssetEngine.fbm2d(1.3f, 2.7f, 9999L)
        val r = ProceduralAssetEngine.ridgedFbm2d(2.1f, 0.9f, 42L)
        val w = ProceduralAssetEngine.worleyEdge2d(1.4f, 1.8f, 42L)
        val d = ProceduralAssetEngine.domainWarpedNoise2d(0.7f, 2.2f, 42L)

        for (v in listOf(n1, n2, r, w, d)) {
            assertTrue("Noise must be finite in [0,1], got $v", v.isFinite() && v in 0f..1f)
        }
        assertNotEquals("Different seeds must yield distinct fBm values", n1, n2)
    }

    @Test
    fun offlineBitmaps_renderValidTextureAtlasAndLoomis8DirSheet() {
        val tex = ProceduralAssetEngine.renderTextureSheetBitmap("desert canyon rock", seed = 42L, size = 64)
        assertEquals(128, tex.width)
        assertEquals(128, tex.height)
        val sampleA = tex.getPixel(16, 16)
        val sampleN = tex.getPixel(80, 16)
        assertNotEquals("Albedo and normal quadrant pixels should differ", sampleA, sampleN)

        val sheet = ProceduralAssetEngine.renderLoomis8DirSheetBitmap("knight", CameraAngle.LOW_ANGLE, seed = 88L)
        assertEquals(896, sheet.width)
        assertEquals(512, sheet.height)
        assertNotEquals("Sheet must render non-blank foreground art", Color.rgb(11, 14, 20), sheet.getPixel(112, 128))
    }

    @Test
    fun offlineMusicAndHtmlGames_varyBySeedAndStaySelfContained() {
        val m1 = ProceduralAssetEngine.composeOfflineMusicScore("neon cyber drive", seed = 101L)
        val m2 = ProceduralAssetEngine.composeOfflineMusicScore("neon cyber drive", seed = 202L)
        assertNotEquals("Distinct seeds must produce different melodies", m1.notesHz, m2.notesHz)
        assertTrue(m1.bpm in 60..180)
        assertTrue(m1.notesHz.all { it.isFinite() && it in 130.0..1047.0 })
        assertTrue(m1.abcNotation.startsWith("X:1"))

        val g1 = ProceduralAssetEngine.buildProceduralGameHtml(GameGenre.SHOOTER, "Star Pulse", seed = 1001L)
        val g2 = ProceduralAssetEngine.buildProceduralGameHtml(GameGenre.RACING, "Turbo Drift", seed = 2002L)
        assertTrue(g1.contains("<!DOCTYPE html>") && g1.contains("AudioContext") && g1.contains("localStorage"))
        assertTrue(g2.contains("<!DOCTYPE html>") && g2.contains("MODE=\"racing\""))
        assertNotEquals(g1, g2)
        assertTrue("Offline HTML game must have no external https deps", !g1.contains("https://"))
        assertTrue("Offline HTML game must include PAUSED overlay & AudioContext resume", g1.contains("PAUSED") && g1.contains("audioCtx.resume"))
        assertTrue("Collision loop should use squared distance instead of Math.hypot", !g1.contains("Math.hypot"))
    }

    @Test
    fun charScannerTokenizerAndConflictMap_behaveDeterministically() {
        val tokens = PromptCraftEngine.tokenize("Loomis-Portrait_v2, 3D! And the UI/UX?")
        assertEquals(setOf("loomis", "portrait", "v2", "3d", "ui", "ux"), tokens)
        assertTrue(PromptCraftEngine.tokenize("").isEmpty())
        assertEquals(PromptCraftEngine.formatVarTag(123456L), PromptCraftEngine.formatVarTag(123456L))
        assertEquals(4, PromptCraftEngine.formatVarTag(0L).length)

        val map = VisualLexiconEngine.buildConflictMap(listOf(listOf("ssao", "baked_ao", "none_ao"), listOf("single")))
        assertEquals(setOf("baked_ao", "none_ao"), map["ssao"])
        assertEquals(setOf("ssao", "none_ao"), map["baked_ao"])
        assertTrue("Single-element group must be skipped", "single" !in map)
    }

    @Test
    fun audioEngine_filtersNonFiniteNotesAndMatchesPcmSize() {
        val notes = listOf(440.0, Double.NaN, Double.POSITIVE_INFINITY, 523.25)
        val filtered = com.example.data.ai.AudioEngine.filterFiniteNotes(notes)
        assertEquals(listOf(440.0, 523.25), filtered)
        val pcm = com.example.data.ai.AudioEngine.synthesizePcmBytes(notes, bpm = 120)
        assertTrue("Synthesized PCM must be non-empty even-sized byte array", pcm.isNotEmpty() && pcm.size % 2 == 0)
        assertEquals(0, com.example.data.ai.AudioEngine.synthesizePcmBytes(listOf(Double.NaN), bpm = 120).size)
    }
}
