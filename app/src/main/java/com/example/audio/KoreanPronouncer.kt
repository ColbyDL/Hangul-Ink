package com.example.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class KoreanPronouncer(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)

    private val _isAvailable = MutableStateFlow(false)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _statusNote = MutableStateFlow("Initializing Korean voice...")
    val statusNote: StateFlow<String> = _statusNote.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val result = engine.setLanguage(Locale.KOREAN)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                _isAvailable.value = false
                _statusNote.value = "Korean voice pack not installed on this device"
            } else {
                _isAvailable.value = true
                _statusNote.value = "Korean voice ready"
            }
        } else {
            _isAvailable.value = false
            _statusNote.value = "Text-to-speech unavailable"
        }
    }

    fun speak(text: String, slow: Boolean = false): Boolean {
        val engine = tts ?: return false
        if (!_isAvailable.value) return false
        engine.setSpeechRate(if (slow) 0.55f else 0.92f)
        engine.setPitch(1.0f)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hangul_${System.currentTimeMillis()}")
        return true
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
