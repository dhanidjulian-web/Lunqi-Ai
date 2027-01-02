package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AccountSessionCache
import com.example.data.local.AgeVerificationPolicy
import com.example.data.local.CachedAccountInfo
import com.example.data.local.GuestLimits
import com.example.data.local.GuestQuotaManager
import com.example.data.local.GuestUsageSnapshot
import com.example.data.local.MediaRoutingConfig
import com.example.data.local.ProviderVaultRepository
import com.example.data.local.SafetyAndMediaState
import com.example.data.local.UserSafetyAndMediaPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.repository.AppSession
import com.example.data.repository.CompanionRepository
import com.example.ui.auth.onGitHubSignInClicked
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOut
import com.example.ui.components.AgeVerificationDialog
import com.example.ui.components.MediaRoutingConfigCard
import com.example.ui.components.SafetyUnfilteredCard
import kotlinx.coroutines.launch

data class DashboardUiSnapshot(
    val session: AppSession,
    val usage: GuestUsageSnapshot,
    val customPersonaCount: Int,
    val externalProviderCount: Int,
    val localGuestCustomPersonaCount: Int,
    val isSigningIn: Boolean = false,
    val isSyncingCloud: Boolean = false,
    val errorText: String? = null,
    val safetyState: SafetyAndMediaState = SafetyAndMediaState(),
    val activeProviderId: String = GEMINI_PROVIDER_ID,
    val providers: List<ExternalProviderConfig> = emptyList(),
    val localGuestMessageCount: Int = 0,
    val cachedAccount: CachedAccountInfo = CachedAccountInfo()
)

@Composable
fun DashboardScreen(
    session: AppSession,
    companionRepository: CompanionRepository,
    quotaManager: GuestQuotaManager,
    providerVault: ProviderVaultRepository,
    onOpenCompanions: () -> Unit,
    onOpenCreator: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenMediaStudio: () -> Unit,
    modifier: Modifier = Modifier,
    safetyPrefs: UserSafetyAndMediaPreferences? = null,
    accountCache: AccountSessionCache? = null,
    onBack: () -> Unit = onOpenCompanions
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val usage by quotaManager.usageFlow.collectAsStateWithLifecycle(initialValue = GuestUsageSnapshot())
    val customCount by companionRepository.observeCustomPersonaCount().collectAsStateWithLifecycle(initialValue = 0)
    val providers by providerVault.providersFlow.collectAsStateWithLifecycle(
        initialValue = listOf(ProviderVaultRepository.builtInGeminiProvider)
    )
    val activeProviderId by providerVault.activeProviderIdFlow.collectAsStateWithLifecycle(
        initialValue = GEMINI_PROVIDER_ID
    )
    val safetyState by (safetyPrefs?.stateFlow ?: remember { kotlinx.coroutines.flow.MutableStateFlow(SafetyAndMediaState()) })
        .collectAsStateWithLifecycle(initialValue = SafetyAndMediaState())
    val cachedAccount by (accountCache?.cachedAccountFlow ?: remember { kotlinx.coroutines.flow.MutableStateFlow(CachedAccountInfo()) })
        .collectAsStateWithLifecycle(initialValue = CachedAccountInfo())

    var localCustomCount by remember { mutableIntStateOf(0) }
    var localMessageCount by remember { mutableIntStateOf(0) }
    var isSigningIn by remember { mutableStateOf(false) }
    var isSyncingCloud by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(session) {
        localCustomCount = companionRepository.countLocalCustomPersonas()
        localMessageCount = companionRepository.countLocalMessages()
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            snackbarMessage = null
        }
    }

    val snapshot = DashboardUiSnapshot(
        session = session,
        usage = usage,
        customPersonaCount = customCount,
        externalProviderCount = providers.count { !it.isBuiltInGemini },
        localGuestCustomPersonaCount = localCustomCount,
        isSigningIn = isSigningIn,
        isSyncingCloud = isSyncingCloud,
        errorText = errorText,
        safetyState = safetyState,
        activeProviderId = activeProviderId,
        providers = providers,
        localGuestMessageCount = localMessageCount,
        cachedAccount = cachedAccount
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        DashboardContent(
            snapshot = snapshot,
            onGoogleSignIn = {
                if (!isSigningIn) {
                    isSigningIn = true
                    errorText = null
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isSigningIn = false
                            snackbarMessage = "Konektor Google terhubung untuk sinkronisasi Cloud."
                        },
                        onAuthError = { msg ->
                            isSigningIn = false
                            errorText = msg
                        },
                        onAuthCancelled = {
                            isSigningIn = false
                        }
                    )
                }
            },
            onGitHubSignIn = {
                if (!isSigningIn) {
                    isSigningIn = true
                    errorText = null
                    onGitHubSignInClicked(
                        context = context,
                        onAuthSuccess = {
                            isSigningIn = false
                            snackbarMessage = "Konektor GitHub terhubung untuk sinkronisasi Cloud."
                        },
                        onAuthError = { msg ->
                            isSigningIn = false
                            errorText = msg
                        },
                        onAuthCancelled = {
                            isSigningIn = false
                        }
                    )
                }
            },
            onSignOut = {
                signOut(credentialManager, scope) {
                    snackbarMessage = "Konektor cloud diputus. Aplikasi tetap berjalan penuh secara lokal."
                }
            },
            onSyncGuestToCloud = {
                if (!isSyncingCloud) {
                    scope.launch {
                        isSyncingCloud = true
                        val result = companionRepository.syncLocalDataToCloud()
                        isSyncingCloud = false
                        result.onSuccess { summary ->
                            accountCache?.recordSyncCompleted(
                                personasSynced = summary.personasSynced,
                                messagesSynced = summary.messagesSynced
                            )
                            snackbarMessage = if (summary.personasSynced > 0 || summary.messagesSynced > 0) {
                                "Tersimpan ke server: ${summary.personasSynced} karakter & ${summary.messagesSynced} pesan."
                            } else {
                                "Profil akun, karakter, dan pesan lokal sudah tersinkronisasi di server."
                            }
                        }.onFailure { err ->
                            errorText = err.localizedMessage ?: "Gagal menyinkronkan data ke cloud."
                        }
                    }
                }
            },
            onOpenCompanions = onOpenCompanions,
            onOpenCreator = onOpenCreator,
            onOpenProviders = onOpenProviders,
            onOpenMediaStudio = onOpenMediaStudio,
            onVerifyAdultAge = { y, m, d, consent ->
                val prefs = safetyPrefs ?: return@DashboardContent AgeVerificationPolicy.ValidationResult(false, 0, "Preferensi belum tersedia")
                val res = prefs.verifyAdultAge(
                    birthYear = y,
                    birthMonth = m,
                    birthDay = d,
                    adultConsentConfirmed = consent,
                    enableUnfilteredImmediately = true,
                    enableNsfwImmediately = true
                )
                if (res.isValidAdult) {
                    snackbarMessage = "Verifikasi 18+ berhasil. Toggle Unfiltered & NSFW siap diatur (mengikuti kebijakan tiap model)."
                } else {
                    res.errorMessage?.let { errorText = it }
                }
                res
            },
            onToggleUnfiltered = { enabled ->
                scope.launch {
                    val ok = safetyPrefs?.setUnfilteredEnabled(enabled) ?: false
                    if (ok) {
                        snackbarMessage = if (enabled) "Mode Unfiltered: ON" else "Mode Unfiltered: OFF"
                    }
                }
            },
            onToggleNsfw = { enabled ->
                scope.launch {
                    val ok = safetyPrefs?.setNsfwEnabled(enabled) ?: false
                    if (ok) {
                        snackbarMessage = if (enabled) "Mode NSFW (18+): ON" else "Mode NSFW (18+): OFF"
                    }
                }
            },
            onRevokeVerification = {
                scope.launch {
                    safetyPrefs?.revokeAgeVerification()
                    snackbarMessage = "Verifikasi 18+ dicabut; Unfiltered & NSFW dimatikan."
                }
            },
            onUpdateMediaRouting = { transform ->
                scope.launch {
                    safetyPrefs?.updateMediaRouting(transform)
                }
            },
            onBack = onBack,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        )
    }
}

@Composable
fun DashboardContent(
    snapshot: DashboardUiSnapshot,
    onGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSyncGuestToCloud: () -> Unit,
    onOpenCompanions: () -> Unit,
    onOpenCreator: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenMediaStudio: () -> Unit,
    modifier: Modifier = Modifier,
    onGitHubSignIn: () -> Unit = {},
    onVerifyAdultAge: suspend (Int, Int, Int, Boolean) -> AgeVerificationPolicy.ValidationResult = { y, m, d, c ->
        AgeVerificationPolicy.validateBirthDate(y, m, d, c)
    },
    onToggleNsfw: (Boolean) -> Unit = {},
    onToggleUnfiltered: (Boolean) -> Unit = onToggleNsfw,
    onRevokeVerification: () -> Unit = {},
    onUpdateMediaRouting: ((MediaRoutingConfig) -> MediaRoutingConfig) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val isGuest = snapshot.session.isGuest
    val authSession = snapshot.session as? AppSession.Authenticated
    val scope = rememberCoroutineScope()
    var showAgeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.testTag("dashboard_screen")
    ) {
        item {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("dashboard_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Text(
                            text = "Dashboard App",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = if (isGuest) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
                        } else {
                            Color(0xFF163D2E)
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("dashboard_mode_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AllInclusive,
                                contentDescription = null,
                                tint = Color(0xFFA6F4C5),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isGuest) "Lokal · Tanpa Batasan" else "Cloud · Terhubung",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFA6F4C5)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isGuest) {
                        "Semua fitur aktif penuh tanpa batas di perangkat lokal. Login Google atau GitHub bersifat opsional hanya sebagai konektor sinkronisasi Cloud."
                    } else {
                        "Konektor Cloud terhubung. Seluruh karakter tersinkronisasi aman di Cloud Firestore."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Google Login / Account Card (ONLY place for Google Sign-In)
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isGuest) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                    }
                ),
                border = BorderStroke(
                    width = 1.2.dp,
                    color = if (isGuest) {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isGuest) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color(0xFF163D2E)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isGuest) Icons.Filled.VerifiedUser else Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    tint = if (isGuest) MaterialTheme.colorScheme.primary else Color(0xFFA6F4C5),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = authSession?.displayName?.takeIf { it.isNotBlank() }
                                    ?: if (isGuest) "Konektor Akun (Opsional)" else "Konektor Cloud Terhubung",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = authSession?.email?.takeIf { it.isNotBlank() }
                                    ?: "Mode Lokal Aktif · Tidak wajib login",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (authSession != null) {
                                val providerLabel = authSession.authProviders
                                    .map { id ->
                                        when {
                                            id.contains("google", ignoreCase = true) -> "Google"
                                            id.contains("github", ignoreCase = true) -> "GitHub"
                                            else -> id
                                        }
                                    }
                                    .distinct()
                                    .joinToString(" & ")
                                    .ifBlank { "Cloud" }
                                val verifiedLabel = if (authSession.emailVerified) "Terverifikasi" else "Aktif"
                                Text(
                                    text = "$providerLabel · $verifiedLabel · Tersimpan di server",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF5CE0A8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (snapshot.cachedAccount.hasSavedAccount) {
                                val label = snapshot.cachedAccount.lastEmail.ifBlank { snapshot.cachedAccount.lastDisplayName }
                                Text(
                                    text = "Login terakhir tersimpan: $label (${snapshot.cachedAccount.providerDisplayLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    snapshot.errorText?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (isGuest) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onGoogleSignIn,
                                enabled = !snapshot.isSigningIn,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dashboard_google_sign_in_button")
                            ) {
                                if (snapshot.isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Hubungkan Google (Opsional)")
                                }
                            }
                            OutlinedButton(
                                onClick = onGitHubSignIn,
                                enabled = !snapshot.isSigningIn,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dashboard_github_sign_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Hub,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Hubungkan GitHub (OAuth Custom Tabs)")
                            }
                            Text(
                                text = "Router token/saldo seperti Aivoke, Decoder AI, ATM Router, Ollama, atau server Docker self-hosted dihubungkan lewat API Key & Base URL di tab Providers (terenkripsi Android Keystore).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (snapshot.cachedAccount.lastSyncedAtMs > 0L) {
                                val syncTime = remember(snapshot.cachedAccount.lastSyncedAtMs) {
                                    SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                                        .format(Date(snapshot.cachedAccount.lastSyncedAtMs))
                                }
                                Text(
                                    text = "Sinkronisasi server terakhir: $syncTime",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onSyncGuestToCloud,
                                enabled = !snapshot.isSyncingCloud,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dashboard_sync_guest_button")
                            ) {
                                if (snapshot.isSyncingCloud) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.CloudSync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val syncLabel = if (snapshot.localGuestCustomPersonaCount > 0 || snapshot.localGuestMessageCount > 0) {
                                        "Simpan & Sinkronkan (${snapshot.localGuestCustomPersonaCount} Karakter, ${snapshot.localGuestMessageCount} Pesan)"
                                    } else {
                                        "Simpan Profil & Sinkronkan ke Server"
                                    }
                                    Text(
                                        text = syncLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dashboard_sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Sign out",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Putuskan Konektor Cloud")
                            }
                        }
                    }
                }
            }
        }

        // Quota & Access Status
        item {
            Text(
                text = "Statistik Penggunaan (Semua Fitur Terbuka)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QuotaStatRow(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    title = "Pesan Chat AI",
                    used = snapshot.usage.messagesSentToday,
                    max = null,
                    unlimitedLabel = "${snapshot.usage.messagesSentToday} pesan hari ini · Tanpa batasan",
                    onClick = onOpenCompanions
                )
                QuotaStatRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Karakter Kustom",
                    used = snapshot.customPersonaCount,
                    max = null,
                    unlimitedLabel = "${snapshot.customPersonaCount} karakter tersimpan · Tanpa batasan",
                    onClick = onOpenCreator
                )
                QuotaStatRow(
                    icon = Icons.Filled.Call,
                    title = "Panggilan Voice & Video Live",
                    used = snapshot.usage.callsStartedToday,
                    max = null,
                    unlimitedLabel = "${snapshot.usage.callsStartedToday} panggilan hari ini · Tanpa batasan",
                    onClick = onOpenCompanions
                )
                QuotaStatRow(
                    icon = Icons.Filled.Movie,
                    title = "Persona Studio (Foto & Video Reel)",
                    used = snapshot.usage.studioImagesToday,
                    max = null,
                    unlimitedLabel = "${snapshot.usage.studioImagesToday} foto hari ini · Ekspor .MP4 aktif",
                    onClick = onOpenMediaStudio
                )
                QuotaStatRow(
                    icon = Icons.Filled.Hub,
                    title = "Endpoint OpenAI-Compatible",
                    used = snapshot.externalProviderCount,
                    max = null,
                    unlimitedLabel = "${snapshot.externalProviderCount} endpoint BYOK (Chat, Thinking, Flash, Image, Video, TTS)",
                    onClick = onOpenProviders
                )
            }
        }

        // 18+ Verification & Unfiltered / NSFW Settings Toggles
        item {
            SafetyUnfilteredCard(
                safetyState = snapshot.safetyState,
                onOpenAgeVerification = { showAgeDialog = true },
                onToggleUnfiltered = onToggleUnfiltered,
                onToggleNsfw = onToggleNsfw,
                onRevokeVerification = onRevokeVerification
            )
        }

        // Unified Voice, Image & Video Media Routing Configuration Card
        item {
            MediaRoutingConfigCard(
                session = snapshot.session,
                routing = snapshot.safetyState.mediaRouting,
                activeProviderId = snapshot.activeProviderId,
                providers = snapshot.providers,
                onUpdateRouting = onUpdateMediaRouting
            )
        }

        // Comparison Summary Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ringkasan Akses & Konektor",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ComparisonLine(
                        label = "Karakter Bawaan, 525+ Core Personas & Karakter Kustom",
                        note = "Sama persis dengan maupun tanpa akun"
                    )
                    ComparisonLine(
                        label = "Chat, Voice Call, Video Call & Ekspor Reel .MP4",
                        note = "Sama persis dengan maupun tanpa akun"
                    )
                    ComparisonLine(
                        label = "Multi-Endpoint BYOK (Chat, Thinking, Flash, Image, Video, TTS)",
                        note = "Sama persis dengan maupun tanpa akun"
                    )
                    ComparisonLine(
                        label = "Sinkronisasi Cadangan Cloud Firestore",
                        note = "Fitur tambahan saat konektor Google / GitHub terhubung"
                    )
                }
            }
        }
    }

    if (showAgeDialog) {
        AgeVerificationDialog(
            initialBirthYear = snapshot.safetyState.verifiedBirthYear,
            initialBirthMonth = snapshot.safetyState.verifiedBirthMonth,
            initialBirthDay = snapshot.safetyState.verifiedBirthDay,
            onDismiss = { showAgeDialog = false },
            onConfirmAge = { year, month, day, consent ->
                scope.launch {
                    val res = onVerifyAdultAge(year, month, day, consent)
                    if (res.isValidAdult) {
                        showAgeDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun QuotaStatRow(
    icon: ImageVector,
    title: String,
    used: Int,
    max: Int?,
    unlimitedLabel: String,
    lockedFeatureHint: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (max != null) "$used / $max" else "∞",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (max != null && used >= max) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            if (max != null) {
                val progress = (used.toFloat() / max.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
                if (lockedFeatureHint != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = lockedFeatureHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            } else {
                Text(
                    text = unlimitedLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF5CE0A8)
                )
            }
        }
    }
}

@Composable
private fun ComparisonLine(
    label: String,
    note: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "$label · $note",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
