package com.example

import android.security.NetworkSecurityPolicy
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.ai.GeminiService
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented test, which executes on an Android device or emulator.
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun useAppContext() {
    val appContext = InstrumentationRegistry.getInstrumentation().targetContext
    assertEquals(BuildConfig.APPLICATION_ID, appContext.packageName)
  }

  @Test
  fun mainActivityStartsWithoutFirebaseConfiguration() {
    val appContext = InstrumentationRegistry.getInstrumentation().targetContext
    assertTrue(
      "This smoke test must run without a production Firebase configuration.",
      FirebaseApp.getApps(appContext).isEmpty()
    )
    assertFalse(composeRule.activity.isFinishing)
    assertFalse(composeRule.activity.isDestroyed)
  }

  @Test
  fun firebaseAiFailsWithActionableLocalOnlyMessageWithoutDefaultApp() = runBlocking {
    val appContext = InstrumentationRegistry.getInstrumentation().targetContext
    assertTrue(FirebaseApp.getApps(appContext).none { it.name == FirebaseApp.DEFAULT_APP_NAME })

    val service = GeminiService()
    val error = runCatching {
      service.streamPrompt("offline probe") { }
    }.exceptionOrNull()

    assertTrue(error?.message.orEmpty().contains("Firebase AI Logic is unavailable"))
    assertTrue(
      service.formatErrorMessage(requireNotNull(error), "fallback").contains("local offline")
    )
  }

  @Test
  fun hubTabRendersWithoutFirebaseConfiguration() {
    assertTrue(
      "Hub must support the documented local-only mode.",
      FirebaseApp.getApps(composeRule.activity).isEmpty()
    )
    composeRule.onNodeWithTag("nav_hub").performClick()
    composeRule.onNodeWithTag("hub_sign_in_button").fetchSemanticsNode()
    composeRule.onNodeWithTag("hub_content_list").performScrollToNode(hasTestTag("hub_sync_card"))
    composeRule.onNodeWithText("Offline Cache & Cloud Sync").fetchSemanticsNode()
  }

  @Test
  fun hubManagerDestinationsOpenAndReturnWithoutFirebaseConfiguration() {
    assertTrue(FirebaseApp.getApps(composeRule.activity).isEmpty())
    composeRule.onNodeWithTag("nav_hub").performClick()

    val destinations = listOf(
      "open_skills_screen_card" to "Skills & Pipelines",
      "open_brain_screen_card" to "Knowledge Base & Memory",
      "open_providers_screen_card" to "API Keys & Providers",
      "open_runtime_screen_card" to "Polyglot Runtime Lab",
      "open_plugins_screen_card" to "GitHub Installer"
    )

    destinations.forEach { (cardTag, screenTitle) ->
      composeRule.onNodeWithTag("hub_content_list").performScrollToNode(hasTestTag(cardTag))
      composeRule.onNodeWithTag(cardTag).performClick()
      composeRule.onNodeWithText(screenTitle).fetchSemanticsNode()
      composeRule.activity.runOnUiThread {
        composeRule.activity.onBackPressedDispatcher.onBackPressed()
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("hub_content_list").performScrollToNode(hasTestTag("hub_sync_card"))
      composeRule.onNodeWithText("Offline Cache & Cloud Sync").fetchSemanticsNode()
    }
  }

  @Test
  fun cleartextIsAllowedOnlyForLocalhost() {
    val policy = NetworkSecurityPolicy.getInstance()
    assertTrue(policy.isCleartextTrafficPermitted("localhost"))
    assertFalse(policy.isCleartextTrafficPermitted("example.com"))
    assertFalse(policy.isCleartextTrafficPermitted("10.0.2.2"))
  }
}
