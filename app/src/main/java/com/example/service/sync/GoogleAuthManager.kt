package com.example.service.sync

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.example.BuildConfig
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.SecureRandom
import kotlin.coroutines.resume

data class GoogleSignInAccountInfo(
    val email: String?,
    val displayName: String?
)

sealed class DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome()
    data class NeedsResolution(val intentSenderRequest: IntentSenderRequest) : DriveAuthOutcome()
    data class Failed(val message: String) : DriveAuthOutcome()
}

class GoogleAuthManager(private val context: Context) {

    private val credentialManager = CredentialManager.create(context)

    private val driveScopes = listOf(
        Scope("https://www.googleapis.com/auth/drive.file"),
        Scope("openid"),
        Scope("profile"),
        Scope("email")
    )

    fun hasConfiguredWebClientId(): Boolean {
        val id = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        return id.isNotBlank() && id != "YOUR_GOOGLE_WEB_CLIENT_ID"
    }

    suspend fun signInWithCredentialManager(activity: Activity): Result<GoogleSignInAccountInfo> {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (!hasConfiguredWebClientId()) {
            return Result.failure(
                IllegalStateException(
                    "GOOGLE_WEB_CLIENT_ID is not set. Add it in AI Studio Secrets or use Drive Authorization if an Android OAuth client is linked."
                )
            )
        }
        return try {
            val nonce = generateSecureNonce()
            val option = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(nonce)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val wrapper = ContextWrapper(activity)
            val response = credentialManager.getCredential(wrapper, request)
            val cred = response.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                Result.success(
                    GoogleSignInAccountInfo(
                        email = googleCred.id,
                        displayName = googleCred.displayName
                    )
                )
            } else {
                Result.failure(IllegalStateException("Unexpected credential response type"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun authorizeDriveAccess(activity: Activity): DriveAuthOutcome {
        return suspendCancellableCoroutine { cont ->
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(driveScopes)
                .build()
            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val pendingIntent = result.pendingIntent
                    if (result.hasResolution() && pendingIntent != null) {
                        cont.resume(
                            DriveAuthOutcome.NeedsResolution(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        )
                    } else {
                        val token = result.accessToken
                        if (!token.isNullOrBlank()) {
                            cont.resume(DriveAuthOutcome.Authorized(token))
                        } else {
                            cont.resume(DriveAuthOutcome.Failed("Google Drive access token was not returned."))
                        }
                    }
                }
                .addOnFailureListener { e ->
                    if (!cont.isActive) return@addOnFailureListener
                    cont.resume(
                        DriveAuthOutcome.Failed(
                            e.localizedMessage ?: "Google Drive authorization failed. Ensure Google Play Services and OAuth client are configured."
                        )
                    )
                }
        }
    }

    fun extractTokenFromIntent(activity: Activity, data: Intent?): Result<String> {
        return try {
            val authResult: AuthorizationResult = Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (!token.isNullOrBlank()) {
                Result.success(token)
            } else {
                Result.failure(IllegalStateException("No Drive access token received after consent."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (_: Exception) {
        }
    }

    private fun generateSecureNonce(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return android.util.Base64.encodeToString(
            bytes,
            android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING
        )
    }
}
