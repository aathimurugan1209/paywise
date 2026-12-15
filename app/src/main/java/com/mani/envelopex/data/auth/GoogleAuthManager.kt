package com.mani.envelopex.data.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.mani.envelopex.R
import com.mani.envelopex.data.preferences.PreferencesRepository
import kotlinx.coroutines.tasks.await

sealed interface GoogleSignInStart {
    data object NotConfigured : GoogleSignInStart
    data class Authorized(
        val email: String,
        val name: String?,
        val accessToken: String,
    ) : GoogleSignInStart
    data class NeedsAuthorization(
        val email: String,
        val name: String?,
        val intentSender: IntentSender,
    ) : GoogleSignInStart
    data class Failed(val message: String?) : GoogleSignInStart
}

data class AuthorizedAccount(
    val email: String,
    val name: String?,
    val accessToken: String,
)

/**
 * Optional Google account flow:
 *  - Credential Manager's GetGoogleIdOption signs the user in and gives their email;
 *  - Google Identity AuthorizationClient requests ONLY drive.appdata.
 *
 * Background WorkManager sync reuses the granted consent via AuthorizationClient's
 * silent verification of previously granted scopes. If no Web client ID is configured
 * the app stays local-only and this manager reports NotConfigured instead of crashing.
 */
class GoogleAuthManager(
    context: Context,
    private val preferences: PreferencesRepository,
) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)

    val serverClientId: String =
        runCatching { appContext.getString(R.string.google_web_client_id) }.getOrDefault("").trim()

    val isConfigured: Boolean get() = serverClientId.isNotBlank()

    private var pendingEmail: String? = null
    private var pendingName: String? = null

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedTokenExpiresAt: Long = 0L

    suspend fun beginSignIn(activity: Activity): GoogleSignInStart {
        if (!isConfigured) return GoogleSignInStart.NotConfigured
        val (email, name) = try {
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val response = credentialManager.getCredential(
                context = activity,
                request = request,
            )
            val credential = response.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                return GoogleSignInStart.Failed("Unexpected Google credential type")
            }
            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            googleCredential.id to googleCredential.displayName
        } catch (error: Exception) {
            return GoogleSignInStart.Failed(error.message)
        }

        return authorizeDrive(activity, email, name)
    }

    suspend fun completeAuthorization(data: Intent?): Result<AuthorizedAccount> {
        if (data == null) return Result.failure(IllegalStateException("Authorization cancelled"))
        return runCatching {
            val result = Identity.getAuthorizationClient(appContext)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken?.takeIf { it.isNotBlank() }
                ?: error("Drive permission was not granted")
            val email = pendingEmail ?: error("No pending Google account")
            val name = pendingName
            cacheToken(token)
            preferences.setSignedInAccount(email, name)
            pendingEmail = null
            pendingName = null
            AuthorizedAccount(email = email, name = name, accessToken = token)
        }
    }

    private suspend fun authorizeDrive(
        activity: Activity,
        email: String,
        name: String?,
    ): GoogleSignInStart {
        return try {
            val result = Identity.getAuthorizationClient(activity)
                .authorize(driveAuthorizationRequest())
                .await()
            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                    ?: return GoogleSignInStart.Failed("Google authorization has no resolution")
                pendingEmail = email
                pendingName = name
                GoogleSignInStart.NeedsAuthorization(
                    email = email,
                    name = name,
                    intentSender = pendingIntent.intentSender,
                )
            } else {
                val token = result.accessToken?.takeIf { it.isNotBlank() }
                    ?: return GoogleSignInStart.Failed("Drive permission was not granted")
                cacheToken(token)
                preferences.setSignedInAccount(email, name)
                GoogleSignInStart.Authorized(email, name, token)
            }
        } catch (error: Exception) {
            GoogleSignInStart.Failed(error.message)
        }
    }

    /**
     * Returns a usable access token for Drive. Foreground sign-in primes the cache; after
     * process death (for example the expedited WorkManager upload after a payment) the
     * token is reacquired silently for the already-granted drive.appdata scope. If consent
     * was revoked, null is returned and the next foreground sign-in / sync will prompt.
     */
    suspend fun getAccessToken(): String? {
        val now = System.currentTimeMillis()
        val cached = cachedToken
        if (!cached.isNullOrBlank() && now < cachedTokenExpiresAt) return cached

        val prefs = preferences.preferencesSnapshot()
        if (!prefs.isSignedIn) return null
        val fresh = runCatching {
            val result = Identity.getAuthorizationClient(appContext)
                .authorize(driveAuthorizationRequest())
                .await()
            if (result.hasResolution()) null else result.accessToken
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        cacheToken(fresh)
        return fresh
    }

    suspend fun signOut() {
        runCatching {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
        cachedToken = null
        cachedTokenExpiresAt = 0L
        pendingEmail = null
        pendingName = null
        preferences.signOut()
    }

    private fun driveAuthorizationRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()

    private fun cacheToken(token: String) {
        cachedToken = token
        cachedTokenExpiresAt = System.currentTimeMillis() + TOKEN_LIFETIME_MS
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val TOKEN_LIFETIME_MS = 50 * 60 * 1000L
    }
}
