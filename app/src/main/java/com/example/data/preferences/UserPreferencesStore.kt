package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.srs.SrsConfig
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hangul_ink_prefs")

data class UserProfilePrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val srsConfig: SrsConfig = SrsConfig(),
    val totalXp: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastStudyDayEpoch: Long = -1L,
    val githubToken: String = "",
    val githubGistId: String = "",
    val githubGistUrl: String = "",
    val lastSyncedAtMillis: Long = 0L,
    val preferredVoiceId: String = ""
)

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BASE_INTERVAL_MIN = intPreferencesKey("base_interval_min")
        val AGAIN_DELAY_MIN = intPreferencesKey("again_delay_min")
        val EASY_MULTIPLIER = floatPreferencesKey("easy_multiplier")
        val MAX_INTERVAL_HOURS = intPreferencesKey("max_interval_hours")
        val DAILY_GOAL = intPreferencesKey("daily_goal")
        val AUTO_PLAY_AUDIO = booleanPreferencesKey("auto_play_audio")
        val SHOW_STROKE_ON_REVEAL = booleanPreferencesKey("show_stroke_on_reveal")

        val TOTAL_XP = intPreferencesKey("total_xp")
        val CURRENT_STREAK = intPreferencesKey("current_streak")
        val BEST_STREAK = intPreferencesKey("best_streak")
        val LAST_STUDY_DAY = longPreferencesKey("last_study_day")

        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val GITHUB_GIST_ID = stringPreferencesKey("github_gist_id")
        val GITHUB_GIST_URL = stringPreferencesKey("github_gist_url")
        val LAST_SYNCED_MILLIS = longPreferencesKey("last_synced_millis")
        val PREFERRED_VOICE_ID = stringPreferencesKey("preferred_voice_id")
    }

    val prefsFlow: Flow<UserProfilePrefs> = context.dataStore.data.map { p ->
        UserProfilePrefs(
            themeMode = ThemeMode.fromKey(p[Keys.THEME_MODE]),
            srsConfig = SrsConfig(
                baseIntervalMinutes = p[Keys.BASE_INTERVAL_MIN] ?: 60,
                againDelayMinutes = p[Keys.AGAIN_DELAY_MIN] ?: 5,
                easyMultiplier = p[Keys.EASY_MULTIPLIER] ?: 2.0f,
                maxIntervalHours = p[Keys.MAX_INTERVAL_HOURS] ?: 168,
                dailyReviewGoal = p[Keys.DAILY_GOAL] ?: 20,
                autoPlayAudio = p[Keys.AUTO_PLAY_AUDIO] ?: true,
                showStrokeOnReveal = p[Keys.SHOW_STROKE_ON_REVEAL] ?: true
            ),
            totalXp = p[Keys.TOTAL_XP] ?: 0,
            currentStreak = p[Keys.CURRENT_STREAK] ?: 0,
            bestStreak = p[Keys.BEST_STREAK] ?: 0,
            lastStudyDayEpoch = p[Keys.LAST_STUDY_DAY] ?: -1L,
            githubToken = p[Keys.GITHUB_TOKEN] ?: "",
            githubGistId = p[Keys.GITHUB_GIST_ID] ?: "",
            githubGistUrl = p[Keys.GITHUB_GIST_URL] ?: "",
            lastSyncedAtMillis = p[Keys.LAST_SYNCED_MILLIS] ?: 0L,
            preferredVoiceId = p[Keys.PREFERRED_VOICE_ID] ?: ""
        )
    }

    suspend fun getSnapshot(): UserProfilePrefs = prefsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setPreferredVoiceId(voiceId: String) {
        context.dataStore.edit { it[Keys.PREFERRED_VOICE_ID] = voiceId }
    }

    suspend fun updateSrsConfig(config: SrsConfig) {
        context.dataStore.edit { p ->
            p[Keys.BASE_INTERVAL_MIN] = config.baseIntervalMinutes.coerceIn(10, 72 * 60)
            p[Keys.AGAIN_DELAY_MIN] = config.againDelayMinutes.coerceIn(1, 60)
            p[Keys.EASY_MULTIPLIER] = config.easyMultiplier.coerceIn(1.5f, 3.0f)
            p[Keys.MAX_INTERVAL_HOURS] = config.maxIntervalHours.coerceIn(6, 24 * 60)
            p[Keys.DAILY_GOAL] = config.dailyReviewGoal.coerceIn(5, 200)
            p[Keys.AUTO_PLAY_AUDIO] = config.autoPlayAudio
            p[Keys.SHOW_STROKE_ON_REVEAL] = config.showStrokeOnReveal
        }
    }

    suspend fun recordXpAndStreak(xpEarned: Int, todayEpochDay: Long) {
        context.dataStore.edit { p ->
            val currentXp = p[Keys.TOTAL_XP] ?: 0
            p[Keys.TOTAL_XP] = currentXp + xpEarned

            val lastDay = p[Keys.LAST_STUDY_DAY] ?: -1L
            val currentStreak = p[Keys.CURRENT_STREAK] ?: 0
            val newStreak = when {
                lastDay == todayEpochDay -> currentStreak.coerceAtLeast(1)
                lastDay == todayEpochDay - 1L -> currentStreak + 1
                else -> 1
            }
            val bestStreak = maxOf(p[Keys.BEST_STREAK] ?: 0, newStreak)
            p[Keys.CURRENT_STREAK] = newStreak
            p[Keys.BEST_STREAK] = bestStreak
            p[Keys.LAST_STUDY_DAY] = todayEpochDay
        }
    }

    suspend fun saveGitHubCredentials(token: String, gistId: String) {
        context.dataStore.edit { p ->
            p[Keys.GITHUB_TOKEN] = token.trim()
            p[Keys.GITHUB_GIST_ID] = gistId.trim()
        }
    }

    suspend fun saveGitHubSyncMetadata(gistId: String, gistUrl: String, syncedAtMillis: Long) {
        context.dataStore.edit { p ->
            p[Keys.GITHUB_GIST_ID] = gistId
            p[Keys.GITHUB_GIST_URL] = gistUrl
            p[Keys.LAST_SYNCED_MILLIS] = syncedAtMillis
        }
    }

    suspend fun restoreProfileStats(
        totalXp: Int,
        currentStreak: Int,
        bestStreak: Int,
        lastStudyDayEpoch: Long,
        srsConfig: SrsConfig
    ) {
        context.dataStore.edit { p ->
            p[Keys.TOTAL_XP] = totalXp
            p[Keys.CURRENT_STREAK] = currentStreak
            p[Keys.BEST_STREAK] = bestStreak
            p[Keys.LAST_STUDY_DAY] = lastStudyDayEpoch
            p[Keys.BASE_INTERVAL_MIN] = srsConfig.baseIntervalMinutes
            p[Keys.AGAIN_DELAY_MIN] = srsConfig.againDelayMinutes
            p[Keys.EASY_MULTIPLIER] = srsConfig.easyMultiplier
            p[Keys.MAX_INTERVAL_HOURS] = srsConfig.maxIntervalHours
            p[Keys.DAILY_GOAL] = srsConfig.dailyReviewGoal
        }
    }

    suspend fun resetStats() {
        context.dataStore.edit { p ->
            p[Keys.TOTAL_XP] = 0
            p[Keys.CURRENT_STREAK] = 0
            p[Keys.BEST_STREAK] = 0
            p[Keys.LAST_STUDY_DAY] = -1L
        }
    }
}
