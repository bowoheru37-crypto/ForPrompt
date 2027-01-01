package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CachedBrainItemEntity
import com.example.data.ai.GeminiService
import com.example.data.network.IntegrationsClient
import com.example.data.visual.VisualLexiconEngine
import com.example.data.visual.VisualTier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PromptProviderModelRobolectricTest {

    @Test
    fun parseOpenAiChatResponse_extractsMessageOrTextAndRejectsEmpty() {
        val client = IntegrationsClient()
        val msgJson = """{"choices":[{"message":{"role":"assistant","content":"Hello from Groq"}}]}"""
        assertEquals("Hello from Groq", client.parseOpenAiChatResponse(msgJson))

        val partsJson = """{"choices":[{"message":{"role":"assistant","content":[{"type":"text","text":"Hi "},{"type":"text","text":"Forge"}]}}]}"""
        assertEquals("Hi Forge", client.parseOpenAiChatResponse(partsJson))

        val legacyJson = """{"choices":[{"text":"Legacy completion"}]}"""
        assertEquals("Legacy completion", client.parseOpenAiChatResponse(legacyJson))

        val hugeLegacy = """{"choices":[{"text":"${"a".repeat(66_000)}"}]}"""
        assertTrue(runCatching { client.parseOpenAiChatResponse(hugeLegacy) }.isFailure)

        val emptyChoices = """{"choices":[]}"""
        assertTrue(runCatching { client.parseOpenAiChatResponse(emptyChoices) }.isFailure)

        val blankContent = """{"choices":[{"message":{"content":"   "}}]}"""
        assertTrue(runCatching { client.parseOpenAiChatResponse(blankContent) }.isFailure)
    }

    @Test
    fun parseMusicScoreJson_fillsBlankFieldsFiltersNonFiniteAndClampsBounds() {
        val gemini = GeminiService()
        val raw = """
            ```json
            {
              "title": "   ",
              "key": "",
              "bpm": 999,
              "mood": "Dreamy",
              "chords": "",
              "abcNotation": "",
              "notesHz": [50, "bad", 440, 2000]
            }
            ```
        """.trimIndent()
        val score = gemini.parseMusicScoreJson(raw)
        assertEquals("Studio Sketch", score.title)
        assertEquals("A minor", score.key)
        assertEquals(180, score.bpm)
        assertEquals("Dreamy", score.mood)
        assertEquals("Am - F - C - G", score.chords)
        assertTrue(score.abcNotation.startsWith("X:1"))
        assertEquals(listOf(130.0, 440.0, 1047.0), score.notesHz)
    }

    @Test
    fun buildBrainInjection_skipsBlankOrDisabledAndCapsTotalChars() {
        val gemini = GeminiService()
        val items = (1..12).map { idx ->
            CachedBrainItemEntity(
                id = "b$idx",
                userId = "local_guest",
                category = "KNOWLEDGE",
                title = "Rule $idx",
                content = "x".repeat(500),
                enabled = idx != 1,
                tagsCsv = "",
                updatedAtMs = 0L,
                synced = true
            )
        } + CachedBrainItemEntity(
            id = "blank",
            userId = "local_guest",
            category = "MEMORY",
            title = "Empty",
            content = "   ",
            enabled = true,
            tagsCsv = "",
            updatedAtMs = 0L,
            synced = true
        )
        val injected = gemini.buildBrainInjection(items)
        assertFalse("Disabled item must be omitted", injected.contains("Rule 1:"))
        assertFalse("Blank content item must be omitted", injected.contains("Empty:"))
        assertTrue("Injected brain context must stay <= 4800 chars, got ${injected.length}", injected.length <= 4800)
    }

    @Test
    fun visualLexicon_blankSceneHasNoLeadingCommaAndRespectsTightBudget() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        VisualLexiconEngine.ensureLoaded(ctx)
        assertTrue("Lexicon assets must load non-empty terms", VisualLexiconEngine.terms.isNotEmpty())

        val blankScene = VisualLexiconEngine.selectVisualTerms(
            scene = "   ",
            tags = listOf("night"),
            tier = VisualTier.POTATO,
            budgetChars = 140
        )
        assertFalse("Blank scene must not start with a comma", blankScene.prompt.startsWith(","))
        assertTrue("Prompt should stay concise under tight budget", blankScene.prompt.length <= 180)
        assertTrue("Negative prompt must include baseline", blankScene.negativePrompt.contains("flat colors"))
    }
}
