package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val GOOGLE_SIGN_IN_TIMEOUT_MS = 60_000L

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Attempts silent Google Sign-In using previously authorized accounts via Credential Manager.
 * Uses strictly one credential option per GetCredentialRequest for API 36 stability.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    if (clientId.isBlank() || clientId.contains("placeholder", ignoreCase = true)) {
        onUnauthenticated()
        return
    }
    val activity = context.findActivity() ?: run {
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
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    if (clientId.isBlank() || clientId.contains("placeholder", ignoreCase = true)) {
        onAuthError(
            "Konektor Google belum dikonfigurasi pada build APK ini. Build ulang dengan google-services.json " +
                "Firebase yang valid, aktifkan Google Sign-In, dan daftarkan SHA-1/SHA-256 signing key. " +
                "Aplikasi tetap bisa dipakai penuh secara lokal tanpa login."
        )
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            withTimeout(GOOGLE_SIGN_IN_TIMEOUT_MS) {
                val activityContext = context.findActivity()
                    ?: throw IllegalStateException("Activity context required for CredentialManager")
                val cred = credentialManager.getCredential(activityContext, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onAuthError("Google mengembalikan jenis kredensial yang tidak didukung.")
                }
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: TimeoutCancellationException) {
            Log.e("Auth", "Google Sign-In timed out", e)
            onAuthError("Login Google melewati batas waktu. Periksa koneksi internet dan konfigurasi Firebase/OAuth.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            val detail = e.localizedMessage ?: "kesalahan tidak diketahui"
            onAuthError(
                "Login Google gagal: $detail. Pastikan Google Sign-In aktif di Firebase dan SHA-1/SHA-256 " +
                    "APK terdaftar pada OAuth Android client."
            )
        }
    }
}

fun onGitHubSignInClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {}
) {
    val apiKey = try {
        context.getString(R.string.google_api_key)
    } catch (_: Exception) {
        ""
    }
    if (apiKey.isBlank() || apiKey.contains("placeholder", ignoreCase = true)) {
        onAuthError(
            "Konektor GitHub membutuhkan google-services.json Firebase asli dengan provider GitHub diaktifkan di Firebase Console. " +
                "OAuth dijalankan aman lewat browser sistem (Custom Tabs), bukan WebView."
        )
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Activity context diperlukan untuk membuka konektor GitHub.")
        return
    }

    val provider = OAuthProvider.newBuilder("github.com")
        .setScopes(listOf("read:user", "user:email"))
        .build()

    val auth = Firebase.auth
    val pending = auth.pendingAuthResult
    if (pending != null) {
        pending
            .addOnSuccessListener { onAuthSuccess() }
            .addOnFailureListener { err ->
                onAuthError("Login GitHub gagal: ${err.localizedMessage ?: "kesalahan OAuth"}")
            }
        return
    }

    auth.startActivityForSignInWithProvider(activity, provider)
        .addOnSuccessListener { onAuthSuccess() }
        .addOnFailureListener { err ->
            val msg = err.localizedMessage.orEmpty()
            if (msg.contains("cancel", ignoreCase = true) || msg.contains("closed", ignoreCase = true)) {
                onAuthCancelled()
            } else {
                Log.e("Auth", "GitHub Sign-In failed", err)
                onAuthError(
                    "Login GitHub gagal: ${msg.ifBlank { "OAuth error" }}. " +
                        "Pastikan GitHub OAuth aktif di Firebase Console & callback URL sudah terdaftar."
                )
            }
        }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
