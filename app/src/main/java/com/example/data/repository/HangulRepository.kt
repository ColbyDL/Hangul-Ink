package com.example.data.repository

import com.example.data.catalog.HangulCatalog
import com.example.data.local.CardProgressEntity
import com.example.data.local.HangulDao
import com.example.data.local.ReviewLogEntity
import com.example.data.preferences.UserPreferencesStore
import com.example.data.preferences.UserProfilePrefs
import com.example.data.sync.CardBackupItem
import com.example.data.sync.GitHubGistSyncService
import com.example.data.sync.GitHubSyncOutcome
import com.example.data.sync.HangulBackupPayload
import com.example.domain.model.ReviewRating
import com.example.domain.srs.CardSrsState
import com.example.domain.srs.HourlySrsScheduler
import com.example.domain.srs.SrsConfig
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar

class HangulRepository(
    private val dao: HangulDao,
    private val prefsStore: UserPreferencesStore,
    private val gistSyncService: GitHubGistSyncService
) {
    val userPrefs: Flow<UserProfilePrefs> = prefsStore.prefsFlow

    val progressMap: Flow<Map<String, CardSrsState>> = dao.observeAllProgress().map { entities ->
        val stored = entities.associate { it.cardId to it.toDomain() }
        HangulCatalog.allCards.associate { card ->
            card.id to (stored[card.id] ?: CardSrsState(cardId = card.id))
        }
    }

    fun observeTodayReviewCount(): Flow<Int> {
        val startOfDayMillis = startOfTodayMillis()
        return dao.observeReviewCountSince(startOfDayMillis)
    }

    suspend fun recordReview(
        cardId: String,
        currentState: CardSrsState,
        rating: ReviewRating,
        comboCount: Int
    ): Pair<CardSrsState, Int> {
        val prefs = prefsStore.getSnapshot()
        val now = System.currentTimeMillis()
        val nextState = HourlySrsScheduler.schedule(
            current = currentState,
            rating = rating,
            config = prefs.srsConfig,
            nowMillis = now
        )
        dao.upsertProgress(CardProgressEntity.fromDomain(nextState))

        val comboBonus = if (rating != ReviewRating.AGAIN) (comboCount.coerceAtMost(5) * 2) else 0
        val earnedXp = rating.xpReward + comboBonus
        dao.insertReviewLog(
            ReviewLogEntity(
                cardId = cardId,
                ratingName = rating.name,
                xpEarned = earnedXp,
                reviewedAtMillis = now
            )
        )
        prefsStore.recordXpAndStreak(earnedXp, currentEpochDay())
        return nextState to earnedXp
    }

    suspend fun setThemeMode(mode: ThemeMode) = prefsStore.setThemeMode(mode)

    suspend fun setPreferredVoiceId(voiceId: String) = prefsStore.setPreferredVoiceId(voiceId)

    suspend fun updateSrsConfig(config: SrsConfig) = prefsStore.updateSrsConfig(config)

    suspend fun saveGitHubCredentials(token: String, gistId: String) =
        prefsStore.saveGitHubCredentials(token, gistId)

    suspend fun pushToGitHub(): GitHubSyncOutcome {
        val prefs = prefsStore.getSnapshot()
        val progressList = dao.getAllProgressSnapshot()
        val payload = HangulBackupPayload(
            exportedAtMillis = System.currentTimeMillis(),
            totalXp = prefs.totalXp,
            currentStreak = prefs.currentStreak,
            bestStreak = prefs.bestStreak,
            lastStudyDayEpoch = prefs.lastStudyDayEpoch,
            baseIntervalMinutes = prefs.srsConfig.baseIntervalMinutes,
            againDelayMinutes = prefs.srsConfig.againDelayMinutes,
            easyMultiplier = prefs.srsConfig.easyMultiplier,
            maxIntervalHours = prefs.srsConfig.maxIntervalHours,
            dailyReviewGoal = prefs.srsConfig.dailyReviewGoal,
            cards = progressList.map {
                CardBackupItem(
                    cardId = it.cardId,
                    repetitions = it.repetitions,
                    intervalMinutes = it.intervalMinutes,
                    easeFactor = it.easeFactor,
                    nextReviewAtMillis = it.nextReviewAtMillis,
                    lapses = it.lapses,
                    totalReviews = it.totalReviews,
                    correctReviews = it.correctReviews,
                    lastReviewedAtMillis = it.lastReviewedAtMillis
                )
            }
        )
        val result = gistSyncService.pushBackup(
            token = prefs.githubToken,
            existingGistId = prefs.githubGistId,
            payload = payload
        )
        if (result is GitHubSyncOutcome.PushSuccess) {
            prefsStore.saveGitHubSyncMetadata(
                gistId = result.gistId,
                gistUrl = result.gistUrl,
                syncedAtMillis = System.currentTimeMillis()
            )
        }
        return result
    }

    suspend fun pullFromGitHub(): GitHubSyncOutcome {
        val prefs = prefsStore.getSnapshot()
        val result = gistSyncService.pullBackup(
            token = prefs.githubToken,
            existingGistId = prefs.githubGistId
        )
        if (result is GitHubSyncOutcome.PullSuccess) {
            val payload = result.payload
            val entities = payload.cards.map {
                CardProgressEntity(
                    cardId = it.cardId,
                    repetitions = it.repetitions,
                    intervalMinutes = it.intervalMinutes,
                    easeFactor = it.easeFactor,
                    nextReviewAtMillis = it.nextReviewAtMillis,
                    lapses = it.lapses,
                    totalReviews = it.totalReviews,
                    correctReviews = it.correctReviews,
                    lastReviewedAtMillis = it.lastReviewedAtMillis
                )
            }
            dao.upsertAllProgress(entities)
            prefsStore.restoreProfileStats(
                totalXp = payload.totalXp,
                currentStreak = payload.currentStreak,
                bestStreak = payload.bestStreak,
                lastStudyDayEpoch = payload.lastStudyDayEpoch,
                srsConfig = prefs.srsConfig.copy(
                    baseIntervalMinutes = payload.baseIntervalMinutes,
                    againDelayMinutes = payload.againDelayMinutes,
                    easyMultiplier = payload.easyMultiplier,
                    maxIntervalHours = payload.maxIntervalHours,
                    dailyReviewGoal = payload.dailyReviewGoal
                )
            )
            prefsStore.saveGitHubSyncMetadata(
                gistId = result.gistId,
                gistUrl = result.gistUrl,
                syncedAtMillis = System.currentTimeMillis()
            )
        }
        return result
    }

    suspend fun resetAllProgress() {
        dao.clearAllProgress()
        dao.clearAllLogs()
        prefsStore.resetStats()
    }

    private fun startOfTodayMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun currentEpochDay(): Long =
        startOfTodayMillis() / 86_400_000L
}
