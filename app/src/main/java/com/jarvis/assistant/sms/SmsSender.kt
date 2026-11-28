package com.jarvis.assistant.sms

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import com.jarvis.assistant.Settings
import com.jarvis.assistant.agent.AgentHost
import com.jarvis.assistant.agent.SensitiveActions
import com.jarvis.assistant.contacts.ContactMatcher
import com.jarvis.assistant.contacts.ContactResolver
import com.jarvis.assistant.contacts.PermissionActivity

/**
 * DIZO AI: sends a text message with Android's SMS service.
 * A message is only ever sent after the person says yes out loud to "Send ... to ...?", whatever the
 * "ask before sending" setting is, because a sent text cannot be taken back.
 */
class SmsSender(context: Context) {
    private val app = context.applicationContext
    private val resolver = ContactResolver(app)

    fun hasPermission() = app.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    /** Runs the whole "text someone" request and returns what the model should be told. Call from a worker thread. */
    fun run(to: String, message: String, host: AgentHost, settings: Settings): String {
        if (message.isBlank()) return "No message text was given, so nothing was sent."
        if (!hasPermission() || (!looksLikeNumber(to) && !resolver.hasContactsPermission())) {
            app.startActivity(
                PermissionActivity.intent(app, arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_CONTACTS)),
            )
            return "I need permission to send text messages and read contacts. I've opened the permission screen; ask again once it is allowed."
        }
        val (label, number) = resolveRecipient(to, host) ?: return "I couldn't work out who to text, so nothing was sent."
        val answer = host.ask("Send \"$message\" to $label?")
        if (!SensitiveActions.isYes(answer)) return "The user did not confirm, so the text was not sent."
        if (host.isCancelled) return "Task stopped. Nothing was sent."
        return try {
            send(number, message)
            host.onIrreversible()
            "Text message sent to $label."
        } catch (e: Exception) {
            "The text could not be sent: ${e.message ?: "unknown error"}."
        }
    }

    private fun looksLikeNumber(s: String) = s.count { it.isDigit() } >= 6 && s.all { it.isDigit() || it in "+ -()" }

    private fun resolveRecipient(to: String, host: AgentHost): Pair<String, String>? {
        if (looksLikeNumber(to)) return to.trim() to to.filter { it.isDigit() || it == '+' }
        val match = ContactMatcher.find(to, resolver.contacts())
        val contact = when {
            match.matches.isEmpty() -> return null
            match.ambiguous -> {
                val options = match.matches.joinToString(" or ") { it.name }
                ContactMatcher.pick(host.ask("Which one: $options?").orEmpty(), match.matches) ?: return null
            }
            else -> match.matches.single()
        }
        val number = ContactMatcher.bestNumber(contact) ?: return null
        return contact.name to number.number.filter { it.isDigit() || it == '+' }
    }

    // SEND_SMS is checked in run() before this is reached; lint cannot see through that.
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun send(number: String, text: String) {
        val manager: SmsManager = if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        }
        val parts = manager.divideMessage(text)
        if (parts.size > 1) manager.sendMultipartTextMessage(number, null, parts, null, null)
        else manager.sendTextMessage(number, null, text, null, null)
    }
}
