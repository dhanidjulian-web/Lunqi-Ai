package com.example.ui.navigation

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.audio.WavAudioPlayer
import android.content.Context
import com.example.data.local.AccountSessionCache
import com.example.data.local.CorePersonaCatalogRepository
import com.example.data.local.GuestQuotaManager
import com.example.data.local.LunaRoomDatabase
import com.example.data.local.ProviderVaultRepository
import com.example.data.local.UserSafetyAndMediaPreferences
import com.example.data.remote.GeminiAiService
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.repository.AppSession
import com.example.data.repository.CompanionRepository
import com.example.data.repository.FirestoreRepository
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.chat.ChatScreen
import com.example.ui.chat.ChatViewModel
import com.example.ui.chat.VideoCallScreen
import com.example.ui.chat.VoiceCallScreen
import com.example.ui.companions.CompanionsScreen
import com.example.ui.companions.CompanionsViewModel
import com.example.ui.creator.CharacterCreatorScreen
import com.example.ui.creator.CharacterCreatorViewModel
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.gallery.CharacterGalleryScreen
import com.example.ui.gallery.CharacterGalleryViewModel
import com.example.ui.providers.ProvidersScreen
import com.example.ui.providers.ProvidersViewModel
import com.example.ui.studio.MediaStudioScreen
import com.example.ui.studio.MediaStudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

object AppRoutes {
    const val COMPANIONS = "companions"
    const val GALLERY = "gallery"
    const val CREATOR_TAB = "creator_tab"
    const val CREATOR_EDIT = "creator_edit?personaId={personaId}"
    const val PROVIDERS = "providers"
    const val DASHBOARD = "dashboard"
    const val CHAT = "chat/{personaId}"
    const val VOICE_CALL = "voice_call/{personaId}"
    const val VIDEO_CALL = "video_call/{personaId}"
    const val MEDIA_STUDIO = "media_studio?personaId={personaId}&fromChat={fromChat}&draftName={draftName}&draftDetails={draftDetails}"

    fun editCreatorRoute(personaId: String): String = "creator_edit?personaId=$personaId"
    fun chatRoute(personaId: String): String = "chat/$personaId"
    fun voiceCallRoute(personaId: String): String = "voice_call/$personaId"
    fun videoCallRoute(personaId: String): String = "video_call/$personaId"
    fun mediaStudioRoute(
        personaId: String? = null,
        fromChat: Boolean = false,
        draftName: String = "",
        draftDetails: String = ""
    ): String {
        val pId = Uri.encode(personaId.orEmpty())
        val dName = Uri.encode(draftName)
        val dDetails = Uri.encode(draftDetails)
        return "media_studio?personaId=$pId&fromChat=$fromChat&draftName=$dName&draftDetails=$dDetails"
    }
}

private data class TopLevelTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topLevelTabs = listOf(
    TopLevelTab(
        route = AppRoutes.COMPANIONS,
        label = "Companions",
        selectedIcon = Icons.Filled.Favorite,
        unselectedIcon = Icons.Outlined.FavoriteBorder,
        testTag = "nav_tab_companions"
    ),
    TopLevelTab(
        route = AppRoutes.GALLERY,
        label = "Gallery",
        selectedIcon = Icons.Filled.Collections,
        unselectedIcon = Icons.Outlined.Collections,
        testTag = "nav_tab_gallery"
    ),
    TopLevelTab(
        route = AppRoutes.CREATOR_TAB,
        label = "Creator",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_tab_creator"
    ),
    TopLevelTab(
        route = AppRoutes.PROVIDERS,
        label = "Providers",
        selectedIcon = Icons.Filled.Hub,
        unselectedIcon = Icons.Outlined.Hub,
        testTag = "nav_tab_providers"
    ),
    TopLevelTab(
        route = AppRoutes.DASHBOARD,
        label = "Dashboard",
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_tab_dashboard"
    )
)

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(
    auth: FirebaseAuth = Firebase.auth
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var attemptedSilentRestore by remember { mutableStateOf(false) }

    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    // Attempt silent Google Sign-In once on cold launch if not yet signed in.
    LaunchedEffect(Unit) {
        if (!attemptedSilentRestore && auth.currentUser == null) {
            attemptedSilentRestore = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val session: AppSession = if (user == null) {
        AppSession.Guest
    } else {
        val providers = user.providerData
            .map { it.providerId }
            .filter { it.isNotBlank() && it != "firebase" }
            .distinct()
        AppSession.Authenticated(
            uid = user.uid,
            displayName = user.displayName,
            email = user.email,
            photoUrl = user.photoUrl?.toString(),
            authProviders = providers.ifEmpty { listOf("google.com") },
            emailVerified = user.isEmailVerified
        )
    }

    val sessionKey = session.effectiveUserId
    key(sessionKey) {
        MainAppShell(session = session)
    }
}

@Composable
private fun MainAppShell(session: AppSession) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val showChrome = currentRoute in setOf(
        AppRoutes.COMPANIONS,
        AppRoutes.GALLERY,
        AppRoutes.CREATOR_TAB,
        AppRoutes.PROVIDERS,
        AppRoutes.DASHBOARD
    )

    val geminiAiService = remember { GeminiAiService() }
    val openAiClient = remember { OpenAiCompatibleClient() }
    val quotaManager = remember(appContext) { GuestQuotaManager(appContext) }
    val providerVault = remember(appContext) { ProviderVaultRepository(appContext) }
    val coreCatalog = remember(appContext) { CorePersonaCatalogRepository(appContext) }
    val safetyPrefs = remember(appContext) { UserSafetyAndMediaPreferences(appContext) }
    val accountCache = remember(appContext) { AccountSessionCache(appContext) }
    val localDb = remember(appContext) { LunaRoomDatabase.getInstance(appContext) }
    val firestoreRepo = remember(appContext) {
        val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
        FirestoreRepository(db)
    }
    val companionRepository = remember(session, localDb, firestoreRepo, coreCatalog) {
        CompanionRepository(
            localDb = localDb,
            firestoreRepository = firestoreRepo,
            session = session,
            coreCatalog = coreCatalog
        )
    }

    // Automatically persist account metadata locally & sync profile + local data to Firestore on sign-in.
    LaunchedEffect(session) {
        val authSession = session as? AppSession.Authenticated ?: return@LaunchedEffect
        accountCache.saveSignedInMetadata(
            uid = authSession.uid,
            displayName = authSession.displayName,
            email = authSession.email,
            photoUrl = authSession.photoUrl,
            authProviders = authSession.authProviders,
            emailVerified = authSession.emailVerified
        )
        companionRepository.syncLocalDataToCloud().onSuccess { summary ->
            accountCache.recordSyncCompleted(
                personasSynced = summary.personasSynced,
                messagesSynced = summary.messagesSynced
            )
        }
    }

    val sessionId = session.effectiveUserId
    val isGuestMode = session.isGuest

    val companionsViewModel: CompanionsViewModel = viewModel(
        key = "companions_$sessionId",
        factory = viewModelFactory {
            initializer {
                CompanionsViewModel(
                    repository = companionRepository,
                    quotaManager = quotaManager,
                    isGuestMode = isGuestMode,
                    coreCatalog = coreCatalog,
                    safetyPrefs = safetyPrefs
                )
            }
        }
    )

    val providersViewModel: ProvidersViewModel = viewModel(
        key = "providers_$sessionId",
        factory = viewModelFactory {
            initializer {
                ProvidersViewModel(
                    vault = providerVault,
                    openAiClient = openAiClient,
                    isGuestMode = isGuestMode
                )
            }
        }
    )

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openDashboardFromAnywhere: () -> Unit = {
        navController.navigate(AppRoutes.DASHBOARD) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.COMPANIONS,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppRoutes.COMPANIONS) {
                        CompanionsScreen(
                            viewModel = companionsViewModel,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    (context as? Activity)?.moveTaskToBack(true)
                                }
                            },
                            onOpenChat = { id -> navController.navigate(AppRoutes.chatRoute(id)) },
                            onOpenVoiceCall = { id -> navController.navigate(AppRoutes.voiceCallRoute(id)) },
                            onOpenVideoCall = { id -> navController.navigate(AppRoutes.videoCallRoute(id)) },
                            onCreatePersona = { navigateTab(AppRoutes.CREATOR_TAB) },
                            onEditPersona = { id -> navController.navigate(AppRoutes.editCreatorRoute(id)) },
                            onOpenMediaStudio = { pid ->
                                navController.navigate(AppRoutes.mediaStudioRoute(personaId = pid))
                            },
                            onOpenDashboard = openDashboardFromAnywhere
                        )
                    }

                    composable(AppRoutes.GALLERY) {
                        val galleryVm: CharacterGalleryViewModel = viewModel(
                            key = "gallery_$sessionId",
                            factory = viewModelFactory {
                                initializer {
                                    CharacterGalleryViewModel(
                                        appContext = appContext,
                                        repository = companionRepository
                                    )
                                }
                            }
                        )
                        CharacterGalleryScreen(
                            viewModel = galleryVm,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navigateTab(AppRoutes.COMPANIONS)
                                }
                            },
                            onOpenChat = { id -> navController.navigate(AppRoutes.chatRoute(id)) },
                            onOpenMediaStudio = {
                                navController.navigate(AppRoutes.mediaStudioRoute())
                            }
                        )
                    }

                    composable(AppRoutes.CREATOR_TAB) { entry ->
                        val creatorVm: CharacterCreatorViewModel = viewModel(
                            key = "creator_new_$sessionId",
                            factory = viewModelFactory {
                                initializer {
                                    CharacterCreatorViewModel(
                                        repository = companionRepository,
                                        providerVault = providerVault,
                                        geminiAiService = geminiAiService,
                                        openAiClient = openAiClient,
                                        audioPlayer = WavAudioPlayer(),
                                        currentUserId = sessionId,
                                        isGuestMode = isGuestMode,
                                        personaIdToEdit = null,
                                        coreCatalog = coreCatalog,
                                        safetyPrefs = safetyPrefs,
                                        appContext = appContext,
                                        session = session
                                    )
                                }
                            }
                        )
                        val generatedAvatarPath by entry.savedStateHandle
                            .getStateFlow<String?>("generated_avatar_path", null)
                            .collectAsStateWithLifecycle()
                        LaunchedEffect(generatedAvatarPath) {
                            generatedAvatarPath?.let { path ->
                                creatorVm.updateField { it.copy(avatarKey = "custom", localAvatarPath = path) }
                                entry.savedStateHandle.remove<String>("generated_avatar_path")
                            }
                        }
                        CharacterCreatorScreen(
                            viewModel = creatorVm,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navigateTab(AppRoutes.COMPANIONS)
                                }
                            },
                            onOpenMediaStudio = { pid, draftName, draftDetails ->
                                navController.navigate(
                                    AppRoutes.mediaStudioRoute(
                                        personaId = pid.ifBlank { null },
                                        draftName = draftName,
                                        draftDetails = draftDetails
                                    )
                                )
                            },
                            onOpenDashboard = openDashboardFromAnywhere,
                            onSaved = { savedId ->
                                navController.navigate(AppRoutes.chatRoute(savedId))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.CREATOR_EDIT,
                        arguments = listOf(navArgument("personaId") { type = NavType.StringType })
                    ) { entry ->
                        val editId = entry.arguments?.getString("personaId").orEmpty()
                        val editVm: CharacterCreatorViewModel = viewModel(
                            key = "creator_edit_${sessionId}_$editId",
                            factory = viewModelFactory {
                                initializer {
                                    CharacterCreatorViewModel(
                                        repository = companionRepository,
                                        providerVault = providerVault,
                                        geminiAiService = geminiAiService,
                                        openAiClient = openAiClient,
                                        audioPlayer = WavAudioPlayer(),
                                        currentUserId = sessionId,
                                        isGuestMode = isGuestMode,
                                        personaIdToEdit = editId,
                                        coreCatalog = coreCatalog,
                                        safetyPrefs = safetyPrefs,
                                        appContext = appContext,
                                        session = session
                                    )
                                }
                            }
                        )
                        val generatedAvatarPath by entry.savedStateHandle
                            .getStateFlow<String?>("generated_avatar_path", null)
                            .collectAsStateWithLifecycle()
                        LaunchedEffect(generatedAvatarPath) {
                            generatedAvatarPath?.let { path ->
                                editVm.updateField { it.copy(avatarKey = "custom", localAvatarPath = path) }
                                entry.savedStateHandle.remove<String>("generated_avatar_path")
                            }
                        }
                        CharacterCreatorScreen(
                            viewModel = editVm,
                            onBack = { navController.popBackStack() },
                            onOpenMediaStudio = { pid, draftName, draftDetails ->
                                navController.navigate(
                                    AppRoutes.mediaStudioRoute(
                                        personaId = pid.ifBlank { editId },
                                        draftName = draftName,
                                        draftDetails = draftDetails
                                    )
                                )
                            },
                            onOpenDashboard = openDashboardFromAnywhere,
                            onSaved = { savedId ->
                                navController.popBackStack()
                                navController.navigate(AppRoutes.chatRoute(savedId))
                            }
                        )
                    }

                    composable(AppRoutes.PROVIDERS) {
                        ProvidersScreen(
                            viewModel = providersViewModel,
                            isGuestMode = isGuestMode,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navigateTab(AppRoutes.COMPANIONS)
                                }
                            },
                            onOpenDashboard = openDashboardFromAnywhere
                        )
                    }

                    composable(AppRoutes.DASHBOARD) {
                        DashboardScreen(
                            session = session,
                            companionRepository = companionRepository,
                            quotaManager = quotaManager,
                            providerVault = providerVault,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navigateTab(AppRoutes.COMPANIONS)
                                }
                            },
                            onOpenCompanions = { navigateTab(AppRoutes.COMPANIONS) },
                            onOpenCreator = { navigateTab(AppRoutes.CREATOR_TAB) },
                            onOpenProviders = { navigateTab(AppRoutes.PROVIDERS) },
                            onOpenMediaStudio = {
                                navController.navigate(AppRoutes.mediaStudioRoute())
                            },
                            safetyPrefs = safetyPrefs,
                            accountCache = accountCache
                        )
                    }

                    composable(
                        route = AppRoutes.CHAT,
                        arguments = listOf(navArgument("personaId") { type = NavType.StringType })
                    ) { entry ->
                        val pid = entry.arguments?.getString("personaId").orEmpty()
                        val chatVm = rememberChatViewModel(
                            session = session,
                            appContext = appContext,
                            safetyPrefs = safetyPrefs,
                            personaId = pid,
                            repository = companionRepository,
                            quotaManager = quotaManager,
                            providerVault = providerVault,
                            geminiAiService = geminiAiService,
                            openAiClient = openAiClient
                        )
                        ChatScreen(
                            viewModel = chatVm,
                            onBack = { navController.popBackStack() },
                            onStartVoiceCall = { navController.navigate(AppRoutes.voiceCallRoute(pid)) },
                            onStartVideoCall = { navController.navigate(AppRoutes.videoCallRoute(pid)) },
                            onOpenMediaStudio = {
                                navController.navigate(
                                    AppRoutes.mediaStudioRoute(personaId = pid, fromChat = true)
                                )
                            },
                            onEditPersona = {
                                navController.navigate(AppRoutes.editCreatorRoute(pid))
                            },
                            onOpenGallery = {
                                navigateTab(AppRoutes.GALLERY)
                            },
                            onOpenDashboard = openDashboardFromAnywhere
                        )
                    }

                    composable(
                        route = AppRoutes.MEDIA_STUDIO,
                        arguments = listOf(
                            navArgument("personaId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("fromChat") { type = NavType.BoolType; defaultValue = false },
                            navArgument("draftName") { type = NavType.StringType; defaultValue = "" },
                            navArgument("draftDetails") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { entry ->
                        val pid = entry.arguments?.getString("personaId")?.takeIf { it.isNotBlank() }
                        val fromChat = entry.arguments?.getBoolean("fromChat") ?: false
                        val draftName = entry.arguments?.getString("draftName").orEmpty()
                        val draftDetails = entry.arguments?.getString("draftDetails").orEmpty()

                        val studioVm: MediaStudioViewModel = viewModel(
                            key = "studio_${sessionId}_${pid.orEmpty()}_${draftName}",
                            factory = viewModelFactory {
                                initializer {
                                    val app = checkNotNull(this[APPLICATION_KEY])
                                    MediaStudioViewModel(
                                        appContext = app,
                                        repository = companionRepository,
                                        quotaManager = quotaManager,
                                        providerVault = providerVault,
                                        geminiAiService = geminiAiService,
                                        openAiClient = openAiClient,
                                        audioPlayer = WavAudioPlayer(),
                                        isGuestMode = isGuestMode,
                                        initialPersonaId = pid,
                                        initialDraftName = draftName,
                                        initialDraftDetails = draftDetails,
                                        safetyPrefs = safetyPrefs,
                                        session = session,
                                        coreCatalog = coreCatalog
                                    )
                                }
                            }
                        )

                        val chatVmForSend = if (fromChat && !pid.isNullOrBlank()) {
                            rememberChatViewModel(
                                session = session,
                                appContext = appContext,
                                safetyPrefs = safetyPrefs,
                                personaId = pid,
                                repository = companionRepository,
                                quotaManager = quotaManager,
                                providerVault = providerVault,
                                geminiAiService = geminiAiService,
                                openAiClient = openAiClient
                            )
                        } else null

                        MediaStudioScreen(
                            viewModel = studioVm,
                            onBack = { navController.popBackStack() },
                            onAvatarApplied = { savedPath ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("generated_avatar_path", savedPath)
                                navController.popBackStack()
                            },
                            onSendPhotoToChat = if (chatVmForSend != null) {
                                { bmp ->
                                    chatVmForSend.sendMessage(
                                        userText = "Lihat foto potret yang baru kubuat di Persona Studio untuk kita!",
                                        imageBitmap = bmp,
                                        attachmentLabel = "AI Studio Portrait"
                                    )
                                    navController.popBackStack()
                                }
                            } else null,
                            onOpenDashboard = openDashboardFromAnywhere
                        )
                    }

                    composable(
                        route = AppRoutes.VOICE_CALL,
                        arguments = listOf(navArgument("personaId") { type = NavType.StringType })
                    ) { entry ->
                        val pid = entry.arguments?.getString("personaId").orEmpty()
                        val chatVm = rememberChatViewModel(
                            session = session,
                            appContext = appContext,
                            safetyPrefs = safetyPrefs,
                            personaId = pid,
                            repository = companionRepository,
                            quotaManager = quotaManager,
                            providerVault = providerVault,
                            geminiAiService = geminiAiService,
                            openAiClient = openAiClient
                        )
                        VoiceCallScreen(
                            viewModel = chatVm,
                            onEndCall = { navController.popBackStack() },
                            onSwitchToVideo = {
                                navController.popBackStack()
                                navController.navigate(AppRoutes.videoCallRoute(pid))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.VIDEO_CALL,
                        arguments = listOf(navArgument("personaId") { type = NavType.StringType })
                    ) { entry ->
                        val pid = entry.arguments?.getString("personaId").orEmpty()
                        val chatVm = rememberChatViewModel(
                            session = session,
                            appContext = appContext,
                            safetyPrefs = safetyPrefs,
                            personaId = pid,
                            repository = companionRepository,
                            quotaManager = quotaManager,
                            providerVault = providerVault,
                            geminiAiService = geminiAiService,
                            openAiClient = openAiClient
                        )
                        VideoCallScreen(
                            viewModel = chatVm,
                            onEndCall = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberChatViewModel(
    session: AppSession,
    appContext: Context,
    safetyPrefs: UserSafetyAndMediaPreferences,
    personaId: String,
    repository: CompanionRepository,
    quotaManager: GuestQuotaManager,
    providerVault: ProviderVaultRepository,
    geminiAiService: GeminiAiService,
    openAiClient: OpenAiCompatibleClient
): ChatViewModel {
    val sessionId = session.effectiveUserId
    val isGuestMode = session.isGuest
    return viewModel(
        key = "chat_${sessionId}_$personaId",
        factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    repository = repository,
                    quotaManager = quotaManager,
                    providerVault = providerVault,
                    geminiAiService = geminiAiService,
                    openAiClient = openAiClient,
                    audioPlayer = WavAudioPlayer(),
                    isGuestMode = isGuestMode,
                    personaId = personaId,
                    appContext = appContext,
                    session = session,
                    safetyPrefs = safetyPrefs
                )
            }
        }
    )
}
