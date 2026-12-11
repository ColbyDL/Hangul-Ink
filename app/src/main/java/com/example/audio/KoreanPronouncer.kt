package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

enum class KoreanVoiceProfile(val key: String, val label: String) {
    FEMALE("female", "Female"),
    MALE("male", "Male"),
    SYSTEM("system", "System");

    companion object {
        fun fromKey(key: String?): KoreanVoiceProfile {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: FEMALE
        }
    }
}

class KoreanPronouncer(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val speechAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private var tts: TextToSpeech? = null
    private var currentProfile: KoreanVoiceProfile = KoreanVoiceProfile.FEMALE
    private var isEngineReady: Boolean = false
    private var triedDefaultEngineFallback: Boolean = false
    private var usingGoogleEngine: Boolean = false
    private var activeEngineName: String = "System TTS"
    private var activeVoiceName: String? = null

    // Synchronized state for loudness-boosted MediaPlayer playback + safe fallback
    private val playbackLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var activeFocusRequest: AudioFocusRequest? = null
    private var activeSynthUtteranceId: String? = null
    private var activeSynthFile: File? = null

    @Volatile
    private var lastSpokenText: String? = null
    @Volatile
    private var lastSpokenSlow: Boolean = false
    @Volatile
    private var retriedCurrentUtterance: Boolean = false
    @Volatile
    private var pendingSpeak: Pair<String, Boolean>? = null
    @Volatile
    private var pendingSpeakAtMillis: Long = 0L

    private val _isAvailable = MutableStateFlow(false)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _statusNote = MutableStateFlow("Initializing Korean voice...")
    val statusNote: StateFlow<String> = _statusNote.asStateFlow()

    private val _audioNotice = MutableStateFlow<String?>(null)
    val audioNotice: StateFlow<String?> = _audioNotice.asStateFlow()

    private val _selectedProfile = MutableStateFlow(KoreanVoiceProfile.FEMALE)
    val selectedProfile: StateFlow<KoreanVoiceProfile> = _selectedProfile.asStateFlow()

    init {
        initEngine(preferGoogle = true)
    }

    private fun initEngine(preferGoogle: Boolean) {
        runCatching { tts?.shutdown() }
        isEngineReady = false
        activeVoiceName = null
        tts = if (preferGoogle && isPackageInstalled(GOOGLE_TTS_PACKAGE)) {
            usingGoogleEngine = true
            activeEngineName = "Google Speech Services"
            TextToSpeech(appContext, this, GOOGLE_TTS_PACKAGE)
        } else {
            usingGoogleEngine = false
            activeEngineName = "System TTS"
            triedDefaultEngineFallback = true
            TextToSpeech(appContext, this)
        }
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return runCatching {
            appContext.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            if (usingGoogleEngine && !triedDefaultEngineFallback) {
                initEngine(preferGoogle = false)
                return
            }
            isEngineReady = false
            _isAvailable.value = false
            _statusNote.value = "Speech engine unavailable — tap Download Korean Voice"
            return
        }

        val engine = tts ?: return
        isEngineReady = true
        engine.setAudioAttributes(speechAudioAttributes)
        attachProgressListener(engine)
        configureCurrentProfile(engine)
    }

    private fun configureCurrentProfile(engine: TextToSpeech) {
        val langAvailability = engine.isLanguageAvailable(Locale.KOREA)
        val langResult = engine.setLanguage(Locale.KOREA)
        val installedVoices = discoverInstalledKoreanVoices(engine)

        val languageReady = langAvailability >= TextToSpeech.LANG_AVAILABLE ||
            (langResult != TextToSpeech.LANG_MISSING_DATA && langResult != TextToSpeech.LANG_NOT_SUPPORTED)

        if (currentProfile != KoreanVoiceProfile.SYSTEM &&
            installedVoices.isEmpty() &&
            !languageReady &&
            usingGoogleEngine &&
            !triedDefaultEngineFallback
        ) {
            initEngine(preferGoogle = false)
            return
        }

        if (currentProfile == KoreanVoiceProfile.SYSTEM) {
            activeVoiceName = null
            if (languageReady || installedVoices.isNotEmpty()) {
                runCatching { engine.setLanguage(Locale.KOREA) }
                _isAvailable.value = true
                _audioNotice.value = null
                _statusNote.value = "$activeEngineName · Default Korean voice"
                flushPendingSpeakIfFresh()
            } else {
                _isAvailable.value = false
                _statusNote.value = "Korean voice pack not downloaded yet — tap Download Korean Voice"
            }
            return
        }

        if (installedVoices.isNotEmpty()) {
            val ranked = installedVoices.sortedByDescending {
                scoreVoiceForProfile(it, currentProfile)
            }
            val chosen = ranked.first()
            applyVoice(engine, chosen, currentProfile)
            _isAvailable.value = true
            _audioNotice.value = null
            flushPendingSpeakIfFresh()
        } else if (languageReady) {
            activeVoiceName = null
            _isAvailable.value = true
            _audioNotice.value = null
            _statusNote.value = "$activeEngineName · Korean ready"
            flushPendingSpeakIfFresh()
        } else {
            activeVoiceName = null
            _isAvailable.value = false
            _statusNote.value = "Korean voice pack not downloaded yet — tap Download Korean Voice"
        }
    }

    private fun flushPendingSpeakIfFresh() {
        val pending = pendingSpeak ?: return
        pendingSpeak = null
        if (System.currentTimeMillis() - pendingSpeakAtMillis <= 4_500L) {
            speak(pending.first, slow = pending.second)
        }
    }

    private fun attachProgressListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _audioNotice.value = null
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == null) return
                if (utteranceId.startsWith(SYNTH_PREFIX)) {
                    val fileToPlay = synchronized(playbackLock) {
                        if (activeSynthUtteranceId == utteranceId) activeSynthFile else null
                    }
                    if (fileToPlay != null && fileToPlay.exists() && fileToPlay.length() > 44L) {
                        val played = playBoostedFile(fileToPlay)
                        if (!played) {
                            speakDirectFallback(engine)
                        }
                    } else if (synchronized(playbackLock) { activeSynthUtteranceId == utteranceId }) {
                        speakDirectFallback(engine)
                    }
                } else {
                    abandonAudioFocus()
                }
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                handleUtteranceFailure(engine, utteranceId, -1)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleUtteranceFailure(engine, utteranceId, errorCode)
            }
        })
    }

    private fun handleUtteranceFailure(engine: TextToSpeech, utteranceId: String?, errorCode: Int) {
        // If boosted file synthesis failed on this engine/voice, immediately fall back to direct TTS speak()
        if (utteranceId?.startsWith(SYNTH_PREFIX) == true) {
            cleanupSynthFile()
            if (speakDirectFallback(engine)) return
        }

        if (!retriedCurrentUtterance) {
            retriedCurrentUtterance = true
            val fallbackLocal = discoverInstalledKoreanVoices(engine)
                .filter { !it.isNetworkConnectionRequired && it.name != activeVoiceName }
                .maxByOrNull { scoreVoiceForProfile(it, currentProfile) }

            if (fallbackLocal != null) {
                applyVoice(engine, fallbackLocal, currentProfile)
            } else {
                runCatching { engine.setLanguage(Locale.KOREA) }
                activeVoiceName = null
            }

            if (speakDirectFallback(engine)) return
        }

        abandonAudioFocus()
        _audioNotice.value = if (errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET) {
            "Korean voice pack not downloaded yet — tap Download Korean Voice in Settings."
        } else {
            "Voice playback failed — try switching to System or tapping Download Korean Voice."
        }
    }

    private fun speakDirectFallback(engine: TextToSpeech): Boolean {
        val text = lastSpokenText ?: return false
        requestAudioFocus()
        engine.setSpeechRate(if (lastSpokenSlow) 0.56f else 0.88f)
        engine.setPitch(1.0f)
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val code = engine.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            params,
            "hangul_direct_${System.currentTimeMillis()}"
        )
        return code == TextToSpeech.SUCCESS
    }

    private fun playBoostedFile(file: File): Boolean {
        return synchronized(playbackLock) {
            stopBoostedPlayerLocked()
            runCatching {
                requestAudioFocus()
                val player = MediaPlayer().apply {
                    setAudioAttributes(speechAudioAttributes)
                    setDataSource(file.absolutePath)
                    prepare()
                    setVolume(1.0f, 1.0f)
                }

                // Apply Android's built-in soft-limited LoudnessEnhancer (+8.0 dB) for crisp, louder speech
                val enhancer = runCatching {
                    val sessionId = player.audioSessionId
                    if (sessionId != AudioManager.ERROR && sessionId != 0) {
                        LoudnessEnhancer(sessionId).apply {
                            setTargetGain(DEFAULT_LOUDNESS_BOOST_MB)
                            enabled = true
                        }
                    } else {
                        null
                    }
                }.getOrNull()

                player.setOnCompletionListener {
                    synchronized(playbackLock) {
                        if (mediaPlayer === player) {
                            stopBoostedPlayerLocked()
                        }
                    }
                    runCatching { file.delete() }
                    abandonAudioFocus()
                }
                player.setOnErrorListener { _, _, _ ->
                    synchronized(playbackLock) {
                        if (mediaPlayer === player) {
                            stopBoostedPlayerLocked()
                        }
                    }
                    runCatching { file.delete() }
                    abandonAudioFocus()
                    true
                }

                mediaPlayer = player
                loudnessEnhancer = enhancer
                player.start()
                true
            }.getOrElse {
                stopBoostedPlayerLocked()
                runCatching { file.delete() }
                abandonAudioFocus()
                false
            }
        }
    }

    private fun stopBoostedPlayerLocked() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }

    private fun cleanupSynthFile() {
        synchronized(playbackLock) {
            runCatching { activeSynthFile?.delete() }
            activeSynthFile = null
            activeSynthUtteranceId = null
        }
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(speechAudioAttributes)
                    .setWillPauseWhenDucked(false)
                    .build()
                activeFocusRequest = request
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(null)
            }
        }
    }

    fun applyPreferredProfileKey(key: String) {
        val profile = KoreanVoiceProfile.fromKey(key)
        if (profile == currentProfile) return
        selectProfile(profile, preview = false)
    }

    fun selectProfile(profile: KoreanVoiceProfile, preview: Boolean = true) {
        val wantsGoogle = profile != KoreanVoiceProfile.SYSTEM && isPackageInstalled(GOOGLE_TTS_PACKAGE)
        currentProfile = profile
        _selectedProfile.value = profile

        if (preview) {
            pendingSpeak = "안녕하세요" to false
            pendingSpeakAtMillis = System.currentTimeMillis()
        }

        val engine = tts
        val needsEngineSwitch = (profile == KoreanVoiceProfile.SYSTEM && usingGoogleEngine) ||
            (wantsGoogle && !usingGoogleEngine)

        if (engine == null || !isEngineReady || needsEngineSwitch) {
            triedDefaultEngineFallback = (profile == KoreanVoiceProfile.SYSTEM)
            initEngine(preferGoogle = wantsGoogle)
            return
        }

        configureCurrentProfile(engine)
    }

    fun refreshIfNeeded() {
        val engine = tts
        val wantsGoogle = currentProfile != KoreanVoiceProfile.SYSTEM && isPackageInstalled(GOOGLE_TTS_PACKAGE)
        if (engine == null || !isEngineReady || !_isAvailable.value) {
            triedDefaultEngineFallback = (currentProfile == KoreanVoiceProfile.SYSTEM)
            initEngine(preferGoogle = wantsGoogle)
        } else {
            configureCurrentProfile(engine)
        }
    }

    fun speak(text: String, slow: Boolean = false): Boolean {
        val mediaVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1
        if (mediaVol <= 0) {
            _audioNotice.value = "Media volume is muted (0%) — turn up volume to hear Korean audio."
        } else {
            _audioNotice.value = null
        }

        val engine = tts
        if (engine == null || !isEngineReady) {
            pendingSpeak = text to slow
            pendingSpeakAtMillis = System.currentTimeMillis()
            _audioNotice.value = "Starting Korean voice..."
            if (engine == null) {
                initEngine(preferGoogle = currentProfile != KoreanVoiceProfile.SYSTEM)
            }
            return false
        }

        if (!_isAvailable.value) {
            val retryResult = engine.setLanguage(Locale.KOREA)
            if (retryResult == TextToSpeech.LANG_MISSING_DATA || retryResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                _audioNotice.value = "Korean voice pack isn't installed yet — tap Download Korean Voice."
                return false
            }
            _isAvailable.value = true
        }

        lastSpokenText = text
        lastSpokenSlow = slow
        retriedCurrentUtterance = false

        engine.stop()
        engine.setSpeechRate(if (slow) 0.56f else 0.88f)
        engine.setPitch(1.0f)

        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }

        // Synthesize to temp WAV so we can boost loudness (+8 dB) via Android's soft-limited LoudnessEnhancer,
        // automatically falling back to direct engine.speak() if synthesis is unsupported.
        val synthId = "${SYNTH_PREFIX}${System.currentTimeMillis()}"
        val outFile = File(appContext.cacheDir, "$synthId.wav")
        synchronized(playbackLock) {
            stopBoostedPlayerLocked()
            runCatching { activeSynthFile?.delete() }
            activeSynthUtteranceId = synthId
            activeSynthFile = outFile
        }

        val synthCode = runCatching {
            engine.synthesizeToFile(text, params, outFile, synthId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (synthCode == TextToSpeech.SUCCESS) {
            return true
        }

        cleanupSynthFile()
        if (!speakDirectFallback(engine)) {
            _audioNotice.value = "Could not play audio — tap Download Korean Voice in Settings."
            return false
        }
        return true
    }

    fun shutdown() {
        synchronized(playbackLock) {
            stopBoostedPlayerLocked()
            runCatching { activeSynthFile?.delete() }
            activeSynthFile = null
            activeSynthUtteranceId = null
        }
        abandonAudioFocus()
        tts?.stop()
        tts?.shutdown()
        tts = null
        isEngineReady = false
    }

    private fun applyVoice(engine: TextToSpeech, voice: Voice, profile: KoreanVoiceProfile) {
        val result = runCatching { engine.setVoice(voice) }.getOrDefault(TextToSpeech.ERROR)
        if (result == TextToSpeech.SUCCESS) {
            activeVoiceName = voice.name
            val modeTag = if (voice.isNetworkConnectionRequired) "Online" else "Local"
            val matchedGender = when (profile) {
                KoreanVoiceProfile.FEMALE -> if (isFemaleVoice(voice)) "Korean Female" else "Korean Voice"
                KoreanVoiceProfile.MALE -> if (isMaleVoice(voice)) "Korean Male" else "Korean Voice (no male pack)"
                KoreanVoiceProfile.SYSTEM -> "System Korean"
            }
            _statusNote.value = "$activeEngineName · $matchedGender ($modeTag)"
        } else {
            runCatching { engine.setLanguage(Locale.KOREA) }
            activeVoiceName = null
            _statusNote.value = "$activeEngineName · Korean ready"
        }
    }

    private fun discoverInstalledKoreanVoices(engine: TextToSpeech): List<Voice> {
        val allVoices = runCatching { engine.voices }.getOrNull().orEmpty()
        val koreanVoices = allVoices.filter { voice ->
            val lang = voice.locale?.language?.lowercase(Locale.ROOT)
            val isKorean = lang == "ko" || lang == "kor"
            val notInstalled = voice.features
                ?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
            isKorean && !notInstalled
        }

        val localVoices = koreanVoices.filter { !it.isNetworkConnectionRequired }
        return if (localVoices.isNotEmpty()) localVoices else koreanVoices
    }

    private fun isFemaleVoice(voice: Voice): Boolean {
        val name = voice.name.lowercase(Locale.ROOT)
        val features = voice.features?.map { it.lowercase(Locale.ROOT) }.orEmpty()
        return name.contains("ism") ||
            name.contains("kob") ||
            name.contains("koe") ||
            name.contains("female") ||
            name.contains("yuna") ||
            name.contains("sora") ||
            name.contains("seoyeon") ||
            name.contains("jihye") ||
            features.any { it.contains("female") }
    }

    private fun isMaleVoice(voice: Voice): Boolean {
        val name = voice.name.lowercase(Locale.ROOT)
        val features = voice.features?.map { it.lowercase(Locale.ROOT) }.orEmpty()
        return name.contains("koc") ||
            name.contains("kod") ||
            (name.contains("male") && !name.contains("female")) ||
            name.contains("minsu") ||
            name.contains("jinho") ||
            features.any { it == "male" }
    }

    private fun scoreVoiceForProfile(voice: Voice, profile: KoreanVoiceProfile): Int {
        var score = 0

        if (!voice.isNetworkConnectionRequired) {
            score += 200
        }

        val female = isFemaleVoice(voice)
        val male = isMaleVoice(voice)

        when (profile) {
            KoreanVoiceProfile.FEMALE -> {
                if (female) score += 140
                if (male) score -= 110
            }
            KoreanVoiceProfile.MALE -> {
                if (male) score += 140
                if (female) score -= 110
            }
            KoreanVoiceProfile.SYSTEM -> Unit
        }

        score += when {
            voice.quality >= Voice.QUALITY_VERY_HIGH -> 80
            voice.quality >= Voice.QUALITY_HIGH -> 60
            voice.quality >= Voice.QUALITY_NORMAL -> 25
            else -> 0
        }

        if (voice.locale?.country.equals("KR", ignoreCase = true)) {
            score += 15
        }

        return score
    }

    companion object {
        private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
        private const val SYNTH_PREFIX = "hangul_synth_"
        private const val DEFAULT_LOUDNESS_BOOST_MB = 800 // +8.0 dB soft-limited gain boost

        fun openInstallKoreanVoiceData(context: Context) {
            val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(installIntent)
            }.onFailure {
                openSystemTtsSettings(context)
            }
        }

        fun openSystemTtsSettings(context: Context) {
            val settingsIntent = Intent("com.android.settings.TTS_SETTINGS").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(settingsIntent)
            }.onFailure {
                val fallback = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }
}
