package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.GeminiService
import com.example.data.runtime.ExecutionMode
import com.example.data.runtime.PolyglotRuntimeEngine
import com.example.data.runtime.RuntimeLanguage
import com.example.data.visual.VisualLexiconEngine
import com.example.data.visual.VisualTier
import com.example.ui.codexSaveStatusMessage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @Test
  fun codexSaveStatusDistinguishesLocalPendingAndCloudSyncedStates() {
    assertEquals(
      "Saved locally; sign in to enable cloud sync.",
      codexSaveStatusMessage(
        isCloudAuthorized = false,
        isCloudConnected = false,
        hasSyncError = false
      )
    )
    assertEquals(
      "Saved locally and synced to cloud.",
      codexSaveStatusMessage(
        isCloudAuthorized = true,
        isCloudConnected = true,
        hasSyncError = false
      )
    )
    assertEquals(
      "Saved locally; cloud sync is pending.",
      codexSaveStatusMessage(
        isCloudAuthorized = true,
        isCloudConnected = true,
        hasSyncError = true
      )
    )
    assertEquals(
      "Saved locally; cloud sync is pending.",
      codexSaveStatusMessage(
        isCloudAuthorized = true,
        isCloudConnected = false,
        hasSyncError = false
      )
    )
  }


  @Test
  fun visualLexiconBlankSceneHasNoLeadingCommaAndRespectsTightBudget() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    VisualLexiconEngine.ensureLoaded(context)
    assertTrue("Lexicon assets must load non-empty terms", VisualLexiconEngine.terms.isNotEmpty())
    val selection = VisualLexiconEngine.selectVisualTerms(
      scene = "   ",
      tags = listOf("night"),
      tier = VisualTier.POTATO,
      budgetChars = 140
    )
    assertTrue("Blank scene must not start with comma", !selection.prompt.startsWith(","))
    assertTrue("Prompt should stay within display budget", selection.prompt.length <= 180)
    assertTrue("Negative prompt must include baseline", selection.negativePrompt.contains("flat colors"))
  }


  @Test
  fun musicScoreParserFillsBlankFieldsFiltersInvalidFrequenciesAndClampsBounds() {
    val score = GeminiService().parseMusicScoreJson(
      """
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
    )
    assertEquals("Studio Sketch", score.title)
    assertEquals("A minor", score.key)
    assertEquals(180, score.bpm)
    assertEquals("Dreamy", score.mood)
    assertEquals("Am - F - C - G", score.chords)
    assertTrue(score.abcNotation.startsWith("X:1"))
    assertTrue("ABC notation fallback must contain real line breaks", score.abcNotation.contains("\n"))
    assertEquals(listOf(130.0, 440.0, 1_047.0), score.notesHz)
  }

  @Test
  fun musicScoreParserCapsNotesAndFallsBackWhenNoValidFrequencyExists() {
    val service = GeminiService()
    val rawNotes = (1..80).joinToString(",") { "440" }
    assertEquals(64, service.parseMusicScoreJson("""{"notesHz":[$rawNotes]}""").notesHz.size)
    val fallback = service.parseMusicScoreJson("""{"notesHz":["NaN","Infinity",0,-1]}""")
    assertEquals(8, fallback.notesHz.size)
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())

    runBlocking {
      assertTrue(
        PolyglotRuntimeEngine(context).execute(
          RuntimeLanguage.GO,
          "x".repeat(100_001),
          mode = ExecutionMode.CLOUD_SANDBOX
        ).stderr.contains("100,000 character")
      )
      assertTrue(
        PolyglotRuntimeEngine(context).execute(
          RuntimeLanguage.NODE_JS,
          "console.log('bounded')",
          stdin = "x".repeat(16_001),
          mode = ExecutionMode.ON_DEVICE
        ).stderr.contains("16,000 character")
      )
      assertTrue(
        PolyglotRuntimeEngine(context).executeJsDebug(
          code = "console.log('bounded')",
          probeExpr = "x".repeat(4_097) // 4 KiB is 4,096; reject before creating a WebView.
        ).stderr.contains("4 KiB")
      )
    }
  }
}
