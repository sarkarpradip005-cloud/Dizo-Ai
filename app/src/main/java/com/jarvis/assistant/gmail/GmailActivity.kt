package com.jarvis.assistant.gmail

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.jarvis.assistant.R
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService

/** Connect or disconnect Gmail. Sign-in happens in the browser; the app only receives a token. */
class GmailActivity : AppCompatActivity() {
    private lateinit var service: AuthorizationService
    private lateinit var status: TextView
    private lateinit var connect: MaterialButton
    private lateinit var disconnect: MaterialButton

    private val signIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            status.setText("Sign-in was cancelled.")
            return@registerForActivityResult
        }
        val response = AuthorizationResponse.fromIntent(data)
        val error = AuthorizationException.fromIntent(data)
        if (response == null) {
            status.text = "Sign-in failed: ${error?.errorDescription ?: error?.error ?: "unknown error"}"
            return@registerForActivityResult
        }
        val state = AuthState(response, error)
        service.performTokenRequest(response.createTokenExchangeRequest()) { tokenResponse, tokenError ->
            state.update(tokenResponse, tokenError)
            runOnUiThread {
                if (tokenResponse != null) GmailAuth.save(this, state)
                else status.text = "Sign-in failed: ${tokenError?.errorDescription ?: "token error"}"
                refresh()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        service = AuthorizationService(this)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundResource(R.drawable.bg_screen)
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.gmail_title)
            textSize = 28f
            setTextColor(getColor(R.color.text))
        })
        status = TextView(this).apply {
            textSize = 15f
            setTextColor(getColor(R.color.text_dim))
            setPadding(0, pad / 2, 0, pad)
        }
        root.addView(status)
        connect = MaterialButton(this).apply {
            text = getString(R.string.gmail_connect)
            setOnClickListener {
                status.text = ""
                signIn.launch(GmailAuth.authorizationIntent(service))
            }
        }
        disconnect = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.gmail_disconnect)
            setOnClickListener {
                GmailAuth.signOut(this@GmailActivity)
                refresh()
            }
        }
        root.addView(connect, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(disconnect, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = pad / 2 })
        root.gravity = Gravity.TOP
        setContentView(root)
        refresh()
    }

    private fun refresh() {
        val signedIn = GmailAuth.isSignedIn(this)
        connect.isEnabled = GmailAuth.isConfigured && !signedIn
        disconnect.isEnabled = signedIn
        if (!status.text.startsWith("Sign-in")) status.text = when {
            !GmailAuth.isConfigured -> "This build has no Google client ID. Add GOOGLE_CLIENT_ID when building (see the README), then connect."
            signedIn -> "Connected. Ask: \"check my email\". DIZO AI can only read the sender and subject of your newest unread mail."
            else -> "Not connected. Sign-in opens in your browser. DIZO AI never sees your Google password and gets read-only access."
        }
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) refresh()
    }

    override fun onDestroy() {
        service.dispose()
        super.onDestroy()
    }
}
