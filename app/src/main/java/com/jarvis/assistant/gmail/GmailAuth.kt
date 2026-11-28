package com.jarvis.assistant.gmail

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.jarvis.assistant.BuildConfig
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * DIZO AI: Google sign-in for Gmail using OAuth 2.0 authorization-code flow with PKCE (AppAuth), in the system
 * browser. The app never sees your Google password and has no client secret. The tokens are kept in
 * EncryptedSharedPreferences, protected by a key in the Android Keystore. Access is read-only
 * (gmail.readonly) and can be removed at any time from the app or from your Google Account.
 */
object GmailAuth {
    const val SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
    private const val PREFS = "dizo_gmail_secure"
    private const val KEY_STATE = "auth_state"

    private val serviceConfig = AuthorizationServiceConfiguration(
        Uri.parse("https://accounts.google.com/o/oauth2/v2/auth"),
        Uri.parse("https://oauth2.googleapis.com/token"),
    )

    /** The OAuth client ID baked in at build time (see README: GOOGLE_CLIENT_ID). Empty if not configured. */
    val clientId: String get() = BuildConfig.GOOGLE_CLIENT_ID

    val isConfigured: Boolean get() = clientId.endsWith(".apps.googleusercontent.com")

    private val redirectUri: Uri
        get() = Uri.parse("com.googleusercontent.apps.${clientId.removeSuffix(".apps.googleusercontent.com")}:/oauth2redirect")

    fun authorizationIntent(service: AuthorizationService): Intent {
        val request = AuthorizationRequest.Builder(serviceConfig, clientId, ResponseTypeValues.CODE, redirectUri)
            .setScope(SCOPE)
            .build() // AppAuth adds a PKCE S256 challenge and a random state automatically
        return service.getAuthorizationRequestIntent(request)
    }

    private fun prefs(context: Context) = EncryptedSharedPreferences.create(
        PREFS,
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context.applicationContext,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun load(context: Context): AuthState? = runCatching {
        prefs(context).getString(KEY_STATE, null)?.let { AuthState.jsonDeserialize(it) }
    }.getOrNull()

    fun save(context: Context, state: AuthState) {
        runCatching { prefs(context).edit().putString(KEY_STATE, state.jsonSerializeString()).apply() }
    }

    fun isSignedIn(context: Context): Boolean = load(context)?.isAuthorized == true

    fun signOut(context: Context) {
        runCatching { prefs(context).edit().remove(KEY_STATE).apply() }
    }

    /** A fresh access token (refreshing it if needed), or null if not signed in. Blocks: never call on the main thread. */
    fun accessToken(context: Context): String? {
        val state = load(context) ?: return null
        val latch = CountDownLatch(1)
        var token: String? = null
        val service = AuthorizationService(context.applicationContext)
        try {
            state.performActionWithFreshTokens(service) { accessToken, _, error ->
                if (error == null) {
                    token = accessToken
                    save(context, state)
                }
                latch.countDown()
            }
            latch.await(20, TimeUnit.SECONDS)
        } finally {
            service.dispose()
        }
        return token
    }
}
