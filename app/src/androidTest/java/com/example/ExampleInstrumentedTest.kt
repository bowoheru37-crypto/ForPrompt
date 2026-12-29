package com.example

import android.security.NetworkSecurityPolicy
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun useAppContext() {
    // Context of the app under test.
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
    fun hubTabRendersWithoutFirebaseConfiguration() {
        assertTrue(
            "Hub must support the documented local-only mode.",
            FirebaseApp.getApps(composeRule.activity).isEmpty()
        )
        composeRule.onNodeWithTag("nav_hub").performClick()
        composeRule.onNodeWithTag("hub_sign_in_button").fetchSemanticsNode()
        composeRule.onNodeWithText("Offline Cache & Cloud Sync").fetchSemanticsNode()
    }

    @Test
    fun hubManagerDestinationsOpenAndReturnWithoutFirebaseConfiguration() {
        assertTrue(FirebaseApp.getApps(composeRule.activity).isEmpty())
        composeRule.onNodeWithTag("nav_hub").performClick()

        val destinations = listOf(
            "open_skills_screen_card" to "Skills & Pipelines",
            "open_brain_screen_card" to "Knowledge & Memory",
            "open_providers_screen_card" to "API Keys & Providers",
            "open_runtime_screen_card" to "Polyglot Runtime Lab",
            "open_plugins_screen_card" to "GitHub Installer"
        )

        destinations.forEach { (cardTag, screenTitle) ->
            composeRule.onNodeWithTag(cardTag).performClick()
            composeRule.onNodeWithText(screenTitle).fetchSemanticsNode()
            composeRule.activity.runOnUiThread {
                composeRule.activity.onBackPressedDispatcher.onBackPressed()
            }
            composeRule.waitForIdle()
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
