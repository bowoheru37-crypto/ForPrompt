package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.StudioPreferences
import com.example.core.attemptAutoSignIn
import com.example.core.configureAppCheck
import com.example.core.shouldAttemptAutoSignIn
import com.example.ui.AppTab
import com.example.ui.ForgeViewModel
import com.example.ui.SubScreen
import com.example.ui.components.AuthScreen
import com.example.ui.components.WebViewPreviewDialog
import com.example.ui.screens.BrainScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CodexScreen
import com.example.ui.screens.CreateScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.PluginsGitHubScreen
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.RuntimeScreen
import com.example.ui.screens.SkillsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.ForgeStudioTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge system bars
        enableEdgeToEdge()

        setContent {
            val prefs = remember { StudioPreferences(applicationContext) }
            val darkTheme by prefs.darkModeFlow.collectAsStateWithLifecycle(initialValue = true)
            ForgeStudioTheme(darkTheme = darkTheme) {
                ForgeAppRoot()
            }
        }
    }
}

@Composable
private fun ForgeAppRoot() {
    val context = LocalContext.current
    val firebaseAuth = remember(context) {
        FirebaseApp.getApps(context).firstOrNull()?.let { app ->
            runCatching { FirebaseAuth.getInstance(app) }.getOrNull()
        }
    }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth?.currentUser) }
    var didAttemptAutoSignIn by rememberSaveable { mutableStateOf(false) }
    var suppressAutoSignInAfterLogout by rememberSaveable { mutableStateOf(false) }
    var isAutoSigningIn by remember { mutableStateOf(false) }

    DisposableEffect(firebaseAuth) {
        val auth = firebaseAuth
        if (auth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { updatedAuth ->
                val nextUser = updatedAuth.currentUser
                if (currentUser != null && nextUser == null) {
                    suppressAutoSignInAfterLogout = true
                }
                currentUser = nextUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }

    LaunchedEffect(firebaseAuth, currentUser?.uid) {
        if (shouldAttemptAutoSignIn(
                hasFirebaseAuth = firebaseAuth != null,
                isSignedIn = currentUser != null,
                alreadyAttempted = didAttemptAutoSignIn,
                suppressAfterLogout = suppressAutoSignInAfterLogout
            )
        ) {
            didAttemptAutoSignIn = true
            isAutoSigningIn = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isAutoSigningIn = false
                    currentUser = firebaseAuth?.currentUser
                },
                onUnauthenticated = {
                    isAutoSigningIn = false
                },
                scope = scope
            )
        }
    }

    val activeUser = currentUser
    if (activeUser == null) {
        AuthScreen(
            onAuthSuccess = {
                suppressAutoSignInAfterLogout = false
                currentUser = firebaseAuth?.currentUser
            },
            firebaseConfigured = firebaseAuth != null,
            isAutoSigningIn = isAutoSigningIn,
            modifier = Modifier.semantics { testTagsAsResourceId = true }
        )
    } else {
        key(activeUser.uid) {
            val workspaceOwner = remember { WorkspaceViewModelStoreOwner() }
            DisposableEffect(workspaceOwner) {
                onDispose { workspaceOwner.clear() }
            }
            CompositionLocalProvider(LocalViewModelStoreOwner provides workspaceOwner) {
                val vm: ForgeViewModel = viewModel(
                    factory = ForgeViewModel.provideFactory(context, activeUser.uid)
                )
                ForgeMainShell(
                    viewModel = vm,
                    onSignedOut = {
                        suppressAutoSignInAfterLogout = true
                        currentUser = null
                    }
                )
            }
        }
    }
}

@Composable
private fun ForgeMainShell(
    viewModel: ForgeViewModel,
    onSignedOut: () -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val subScreen by viewModel.subScreen.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val previewHtml by viewModel.previewHtml.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    // Back button closes active sub-screen first, then returns secondary tabs to Studio
    BackHandler(enabled = subScreen != SubScreen.NONE || activeTab != AppTab.STUDIO) {
        if (subScreen != SubScreen.NONE) {
            viewModel.closeSubScreen()
        } else {
            viewModel.navigateToTab(AppTab.STUDIO)
        }
    }

    val navItems = remember {
        listOf(
            Triple(AppTab.STUDIO, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
            Triple(AppTab.CHAT, Icons.Rounded.Forum, Icons.Outlined.Forum),
            Triple(AppTab.CREATE, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
            Triple(AppTab.CODEX, Icons.Rounded.Code, Icons.Outlined.Code),
            Triple(AppTab.HUB, Icons.Rounded.Tune, Icons.Outlined.Tune)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { (tab, selectedIcon, unselectedIcon) ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selectedIcon else unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { (tab, selectedIcon, unselectedIcon) ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selectedIcon else unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                val adjustedPadding = if (useRail) {
                    PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding()
                    )
                } else {
                    innerPadding
                }

                when (subScreen) {
                    SubScreen.BRAIN -> BrainScreen(
                        viewModel = viewModel,
                        contentPadding = adjustedPadding,
                        onBack = { viewModel.closeSubScreen() }
                    )
                    SubScreen.SKILLS -> SkillsScreen(
                        viewModel = viewModel,
                        contentPadding = adjustedPadding,
                        onBack = { viewModel.closeSubScreen() }
                    )
                    SubScreen.RUNTIME -> RuntimeScreen(
                        viewModel = viewModel,
                        contentPadding = adjustedPadding,
                        onBack = { viewModel.closeSubScreen() }
                    )
                    SubScreen.PROVIDERS -> ProvidersScreen(
                        viewModel = viewModel,
                        contentPadding = adjustedPadding,
                        onBack = { viewModel.closeSubScreen() }
                    )
                    SubScreen.PLUGINS_GITHUB -> PluginsGitHubScreen(
                        viewModel = viewModel,
                        contentPadding = adjustedPadding,
                        onBack = { viewModel.closeSubScreen() }
                    )
                    SubScreen.NONE -> when (activeTab) {
                        AppTab.STUDIO -> StudioScreen(viewModel = viewModel, contentPadding = adjustedPadding)
                        AppTab.CHAT -> ChatScreen(viewModel = viewModel, contentPadding = adjustedPadding)
                        AppTab.CREATE -> CreateScreen(viewModel = viewModel, contentPadding = adjustedPadding)
                        AppTab.CODEX -> CodexScreen(viewModel = viewModel, contentPadding = adjustedPadding)
                        AppTab.HUB -> HubScreen(
                            viewModel = viewModel,
                            contentPadding = adjustedPadding,
                            onSignedOut = onSignedOut
                        )
                    }
                }
            }
        }
    }

    previewHtml?.let { (title, html) ->
        WebViewPreviewDialog(
            title = title,
            html = html,
            onDismiss = { viewModel.closePreview() }
        )
    }
}
