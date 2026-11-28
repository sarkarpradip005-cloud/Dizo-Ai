package com.jarvis.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.jarvis.assistant.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Android's built-in text-to-speech. Completion callbacks run on the main thread. */
class SystemVoice(context: Context) : VoiceEngine {
    private val main = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, () -> Unit>()
    private var initDone = false
    private var ready = false
    private val queued = mutableListOf<Pair<String, () -> Unit>>()

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            initDone = true
            ready = status == TextToSpeech.SUCCESS
            queued.forEach { (t, cb) -> if (ready) speak(t, cb) else cb() }
            queued.clear()
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId)
        })
    }

    private val female get() = Settings(appContext).voiceGender == "female"
    private val appContext = context.applicationContext

    /** Picks Bengali, Hindi or the phone's language from the script of [text], then a male or female sounding voice. */
    private fun applyLanguageAndGender(text: String) {
        val locale = when {
            text.any { it in '\u0980'..'\u09FF' } -> Locale("bn", "BD")
            text.any { it in '\u0900'..'\u097F' } -> Locale("hi", "IN")
            else -> Locale.getDefault()
        }
        runCatching {
            val result = tts.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.US)
            // Android does not label voices by gender, so use the gender hint some engines put in the voice
            // name or features, and otherwise shift the pitch.
            val wanted = if (female) "female" else "male"
            val match = tts.voices?.firstOrNull { v ->
                v.locale.language == tts.voice?.locale?.language &&
                    (v.features.any { it.contains(wanted, true) } || v.name.contains(wanted, true))
            }
            if (match != null) tts.voice = match
            tts.setPitch(if (female) 1.15f else 0.85f)
        }
    }

    private fun finish(id: String?) {
        val cb = id?.let { pending.remove(it) } ?: return
        main.post(cb)
    }

    override fun speak(text: String, onDone: () -> Unit) {
        main.post {
            if (!initDone) { queued += text to onDone; return@post }
            if (!ready) { onDone(); return@post }
            val id = UUID.randomUUID().toString()
            pending[id] = onDone
            applyLanguageAndGender(text)
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    /** Stops speaking. Callbacks for the interrupted speech are dropped. */
    fun stop() {
        pending.clear()
        queued.clear()
        tts.stop()
    }

    override fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
