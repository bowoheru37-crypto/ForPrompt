package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Pure policy helper preventing silent auto-sign-in loops immediately after sign-out
 * or when Firebase is unconfigured / already authenticated.
 */
internal fun shouldAttemptAutoSignIn(
    hasFirebaseAuth: Boolean,
    isSignedIn: Boolean,
    alreadyAttempted: Boolean,
    suppressAfterLogout: Boolean
): Boolean = hasFirebaseAuth && !isSignedIn && !alreadyAttempted && !suppressAfterLogout

internal fun mapGoogleSignInError(error: Exception): String = when (error) {
    is NoCredentialException ->
        "No Google account is available on this device. Add a Google account in Settings and try again."
    is GoogleIdTokenParsingException ->
        "Received an invalid Google Sign-In token. Please try signing in again."
    else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Sign in failed"
}

private fun firebaseAuthOrNull(context: Context?): FirebaseAuth? {
    if (context == null) return runCatching { FirebaseAuth.getInstance() }.getOrNull()
    val app = FirebaseApp.getApps(context.applicationContext).firstOrNull() ?: return null
    return runCatching { FirebaseAuth.getInstance(app) }.getOrNull()
}

private fun extractGoogleIdTokenOrNull(credential: Credential): String? {
    if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }
    return null
}

/**
 * Attempts silent one-tap sign-in strictly for already-authorized Google accounts.
 * Uses a single credential option per [GetCredentialRequest] for API 36 responsiveness.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val auth = firebaseAuthOrNull(context) ?: run {
        onUnauthenticated()
        return
    }
    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            val token = extractGoogleIdTokenOrNull(cred)
            if (token != null) {
                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: NoCredentialException) {
            onUnauthenticated()
        } catch (_: GetCredentialCancellationException) {
            onUnauthenticated()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Auth", "Silent auto sign-in unavailable (${e.javaClass.simpleName}).")
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In / Sign-Up entry point via Jetpack Credential Manager.
 * New Google accounts are registered automatically by Firebase Auth on first sign-in.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val auth = firebaseAuthOrNull(context) ?: run {
        onAuthError("Firebase is not initialized. Configure Firebase before signing in.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            val token = extractGoogleIdTokenOrNull(cred)
            if (token != null) {
                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled or dismissed (${e.javaClass.simpleName}).")
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credential available (${e.javaClass.simpleName}).")
            onAuthError(mapGoogleSignInError(e))
        } catch (e: GoogleIdTokenParsingException) {
            Log.e("Auth", "Invalid Google ID token received (${e.javaClass.simpleName}).")
            onAuthError(mapGoogleSignInError(e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed (${e.javaClass.simpleName}).")
            onAuthError(mapGoogleSignInError(e))
        }
    }
}

/**
 * Signs out the active Firebase user and clears Credential Manager state under [NonCancellable]
 * so unmounting the authenticated composition tree never aborts sign-out mid-flight.
 */
fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    context: Context? = null,
    onSignOutComplete: () -> Unit = {},
    onSignOutError: (String) -> Unit = {}
) {
    val auth = firebaseAuthOrNull(context)
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state (${e.javaClass.simpleName}).")
            } finally {
                try {
                    auth?.signOut()
                    onSignOutComplete()
                } catch (e: Exception) {
                    Log.e("Auth", "Firebase sign-out failed (${e.javaClass.simpleName}).")
                    onSignOutError(e.localizedMessage ?: "Sign out failed")
                }
            }
        }
    }
}
