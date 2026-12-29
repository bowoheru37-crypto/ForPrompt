package com.example

import android.security.NetworkSecurityPolicy
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertExists
import androidx.test.core.app.ActivityScenario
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
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity { activity ->
                assertFalse(activity.isFinishing)
                assertFalse(activity.isDestroyed)
            }
        } finally {
            scenario.close()
        }
    }


    @Test
    fun hubTabRendersWithoutFirebaseConfiguration() {
        assertTrue(
            "Hub must support the documented local-only mode.",
            FirebaseApp.getApps(composeRule.activity).isEmpty()
        )
        composeRule.onNodeWithTag("nav_hub").performClick()
        composeRule.onNodeWithTag("hub_sign_in_button").assertExists()
        composeRule.onNodeWithText("Offline Cache & Cloud Sync").assertExists()
    }

    @Test
    fun cleartextIsAllowedOnlyForLocalhost() {
        val policy = NetworkSecurityPolicy.getInstance()
        assertTrue(policy.isCleartextTrafficPermitted("localhost"))
        assertFalse(policy.isCleartextTrafficPermitted("example.com"))
        assertFalse(policy.isCleartextTrafficPermitted("10.0.2.2"))
    }

}
