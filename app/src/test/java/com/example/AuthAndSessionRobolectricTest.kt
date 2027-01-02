package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.credentials.exceptions.NoCredentialException
import com.example.core.mapGoogleSignInError
import com.example.core.shouldAttemptAutoSignIn
import com.example.ui.components.AuthScreen
import com.example.ui.theme.ForgeStudioTheme
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAndSessionRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shouldAttemptAutoSignIn_enforcesAllGuardFlags() {
        assertTrue(
            shouldAttemptAutoSignIn(
                hasFirebaseAuth = true,
                isSignedIn = false,
                alreadyAttempted = false,
                suppressAfterLogout = false
            )
        )
        assertFalse(
            shouldAttemptAutoSignIn(
                hasFirebaseAuth = false,
                isSignedIn = false,
                alreadyAttempted = false,
                suppressAfterLogout = false
            )
        )
        assertFalse(
            shouldAttemptAutoSignIn(
                hasFirebaseAuth = true,
                isSignedIn = true,
                alreadyAttempted = false,
                suppressAfterLogout = false
            )
        )
        assertFalse(
            shouldAttemptAutoSignIn(
                hasFirebaseAuth = true,
                isSignedIn = false,
                alreadyAttempted = true,
                suppressAfterLogout = false
            )
        )
        assertFalse(
            shouldAttemptAutoSignIn(
                hasFirebaseAuth = true,
                isSignedIn = false,
                alreadyAttempted = false,
                suppressAfterLogout = true
            )
        )
    }

    @Test
    fun mapGoogleSignInError_returnsHelpfulUserFacingMessages() {
        val noCredMsg = mapGoogleSignInError(NoCredentialException("none"))
        assertTrue(noCredMsg.contains("No Google account", ignoreCase = true))

        val parseMsg = mapGoogleSignInError(GoogleIdTokenParsingException(RuntimeException("bad")))
        assertTrue(parseMsg.contains("invalid Google Sign-In token", ignoreCase = true))

        assertEquals("Network unavailable", mapGoogleSignInError(IllegalStateException("Network unavailable")))
        assertEquals("Sign in failed", mapGoogleSignInError(IllegalStateException("   ")))
        assertEquals("Sign in failed", mapGoogleSignInError(RuntimeException()))
    }

    @Test
    fun authScreen_togglesLoginAndSignupModesWithExpectedTags() {
        composeRule.setContent {
            ForgeStudioTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    firebaseConfigured = true,
                    isAutoSigningIn = false
                )
            }
        }

        composeRule.onNodeWithTag("auth_screen_root").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_mode_sign_in").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_mode_sign_up").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Welcome back").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Google").assertIsDisplayed()

        composeRule.onNodeWithTag("auth_mode_sign_up").performClick()
        composeRule.onNodeWithText("Create your workspace").assertIsDisplayed()
        composeRule.onNodeWithText("Sign up with Google").assertIsDisplayed()

        composeRule.onNodeWithTag("auth_mode_sign_in").performClick()
        composeRule.onNodeWithText("Welcome back").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
    }

    @Test
    fun authScreen_disablesSignInButtonAndShowsWarningWhenFirebaseUnconfigured() {
        composeRule.setContent {
            ForgeStudioTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    firebaseConfigured = false,
                    isAutoSigningIn = false
                )
            }
        }

        composeRule.onNodeWithTag("google_sign_in_button").assertIsNotEnabled()
        composeRule.onNodeWithText("Config Missing").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Firebase configuration was not found in this build. Provide google-services.json before signing in."
        ).assertIsDisplayed()
    }

    @Test
    fun authScreen_showsAutoSignInProgressAndDisablesButton() {
        composeRule.setContent {
            ForgeStudioTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    firebaseConfigured = true,
                    isAutoSigningIn = true
                )
            }
        }

        composeRule.onNodeWithTag("google_sign_in_button").assertIsNotEnabled()
        composeRule.onNodeWithText("Checking Google session…").assertIsDisplayed()
    }
}
