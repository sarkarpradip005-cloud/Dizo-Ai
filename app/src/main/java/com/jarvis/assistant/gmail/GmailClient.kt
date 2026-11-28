package com.jarvis.assistant.gmail

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** DIZO AI: reads the newest unread mail from Gmail's REST API. Only sender and subject are fetched, never message bodies. */
object GmailClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private const val BASE = "https://gmail.googleapis.com/gmail/v1/users/me"

    /** Returns a short text summary of unread inbox mail for the model to read out, or an explanation. Blocks. */
    fun unreadSummary(context: Context, max: Int = 5): String {
        if (!GmailAuth.isConfigured) return "Gmail isn't set up in this build yet (no Google client ID was added)."
        val token = GmailAuth.accessToken(context)
            ?: return "Gmail isn't connected. Open DIZO AI > Settings > Manage all permissions > Gmail to connect it."
        return try {
            val list = get("$BASE/messages?q=${java.net.URLEncoder.encode("is:unread in:inbox", "UTF-8")}&maxResults=$max", token)
            val total = list.optInt("resultSizeEstimate", 0)
            val messages = list.optJSONArray("messages")
            if (messages == null || messages.length() == 0) return "You have no unread emails."
            val lines = (0 until messages.length()).map { i ->
                val id = messages.getJSONObject(i).getString("id")
                val m = get("$BASE/messages/$id?format=metadata&metadataHeaders=From&metadataHeaders=Subject", token)
                val headers = m.optJSONObject("payload")?.optJSONArray("headers")
                fun header(name: String): String = (0 until (headers?.length() ?: 0))
                    .map { headers!!.getJSONObject(it) }
                    .firstOrNull { it.optString("name").equals(name, true) }?.optString("value").orEmpty()
                "From ${header("From").substringBefore('<').trim().ifEmpty { "unknown" }}: ${header("Subject").ifEmpty { "(no subject)" }}"
            }
            "About $total unread emails. Newest ${lines.size}:\n" + lines.joinToString("\n")
        } catch (e: Exception) {
            "I couldn't read Gmail: ${e.message ?: "network error"}."
        }
    }

    private fun get(url: String, token: String): JSONObject {
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        http.newCall(request).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw java.io.IOException("Gmail answered ${r.code}")
            return JSONObject(body)
        }
    }
}
