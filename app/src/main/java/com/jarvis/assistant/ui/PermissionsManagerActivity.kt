package com.jarvis.assistant.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.jarvis.assistant.R
import com.jarvis.assistant.accessibility.JarvisAccessibilityService
import com.jarvis.assistant.gmail.GmailActivity
import com.jarvis.assistant.gmail.GmailAuth

/**
 * DIZO AI: one screen that shows every permission the app can use, why it is needed, whether it is allowed,
 * and lets you allow it (or open the right Android settings page). Nothing is requested until you tap a row.
 */
class PermissionsManagerActivity : AppCompatActivity() {

    private class Row(val title: String, val why: String, val isGranted: () -> Boolean, val request: () -> Unit, val view: LinearLayout, val status: TextView)

    private val rows = mutableListOf<Row>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        val pad = (16 * d).toInt()
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        list.addView(TextView(this).apply {
            text = getString(R.string.perm_manager_title)
            textSize = 28f
            setTextColor(getColor(R.color.text))
            setPadding(0, 0, 0, pad)
        })

        runtime("Microphone", "Hear \"Hey Jarvis\" and your voice commands.", Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) runtime("Notifications", "Show the \"listening\" notification that keeps DIZO AI running.", Manifest.permission.POST_NOTIFICATIONS)
        runtime("Contacts", "Find the person when you say \"call Rahul\" or \"text Mum\".", Manifest.permission.READ_CONTACTS)
        runtime("Phone calls", "Place a call after you confirm it.", Manifest.permission.CALL_PHONE)
        runtime("Phone state", "Check that a call actually started.", Manifest.permission.READ_PHONE_STATE)
        runtime("Text messages (SMS)", "Send a text only after you say yes to \"Send … to …?\".", Manifest.permission.SEND_SMS)
        add("Accessibility control", "Read the screen and tap, type and scroll for you. Switch on \"DIZO AI phone control\".",
            { accessibilityOn() }, { startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        add("Run in the background", "Keep listening with the screen off. Choose \"Unrestricted\" / \"Don't optimise\".",
            { getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName) },
            {
                runCatching {
                    startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                }.onFailure { startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            })
        add("Gmail", "Read the sender and subject of new mail. Read-only Google sign-in in your browser.",
            { GmailAuth.isSignedIn(this) }, { startActivity(Intent(this, GmailActivity::class.java)) })

        list.addView(MaterialButton(this).apply {
            text = "Open Android app settings"
            setOnClickListener {
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = pad })
        list.addView(TextView(this).apply {
            text = "If a permission was denied twice, Android stops asking. Use the button above to allow it there."
            setTextColor(getColor(R.color.text_dim))
            textSize = 12f
            setPadding(0, pad / 2, 0, 0)
        })
        rows.forEachIndexed { i, r -> list.addView(r.view, 1 + i, rowParams(pad)) }
        setContentView(ScrollView(this).apply {
            setBackgroundResource(R.drawable.bg_screen)
            isFillViewport = true
            addView(list)
        })
        refresh()
    }

    private fun rowParams(pad: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { bottomMargin = pad / 2 }

    private fun runtime(title: String, why: String, permission: String) = add(
        title, why,
        { checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED },
        { requestPermissions(arrayOf(permission), 7) },
    )

    private fun add(title: String, why: String, granted: () -> Boolean, request: () -> Unit) {
        val pad = (14 * resources.displayMetrics.density).toInt()
        val status = TextView(this).apply { textSize = 13f }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(getColor(R.color.surface))
            addView(TextView(this@PermissionsManagerActivity).apply {
                text = title
                textSize = 16f
                setTextColor(getColor(R.color.text))
            })
            addView(TextView(this@PermissionsManagerActivity).apply {
                text = why
                textSize = 13f
                setTextColor(getColor(R.color.text_dim))
            })
            addView(status)
            setOnClickListener { request() }
        }
        rows += Row(title, why, granted, request, box, status)
    }

    private fun accessibilityOn(): Boolean {
        val enabled = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val component = ComponentName(this, JarvisAccessibilityService::class.java)
        return enabled.contains(component.flattenToString()) || enabled.contains(component.flattenToShortString())
    }

    private fun refresh() {
        rows.forEach {
            val ok = it.isGranted()
            it.status.text = getString(if (ok) R.string.perm_granted else R.string.perm_missing)
            it.status.setTextColor(getColor(if (ok) R.color.ok else R.color.warn))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }
}
