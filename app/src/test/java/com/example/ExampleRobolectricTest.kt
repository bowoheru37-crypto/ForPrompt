package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.runtime.ExecutionMode
import com.example.data.runtime.PolyglotRuntimeEngine
import com.example.data.runtime.RuntimeLanguage
import com.example.data.visual.VisualLexiconEngine
import com.example.data.visual.VisualTier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {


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
