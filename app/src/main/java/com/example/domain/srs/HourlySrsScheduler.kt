package com.example.domain.srs

import com.example.domain.model.MasteryStage
import com.example.domain.model.ReviewRating
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SrsConfig(
    val baseIntervalMinutes: Int = 60,
    val againDelayMinutes: Int = 5,
    val easyMultiplier: Float = 2.0f,
    val maxIntervalHours: Int = 168,
    val newCardsPerBatch: Int = 10,
    val newCardFrequencyMinutes: Int = 60,
    val studyRemindersEnabled: Boolean = true,
    val dailyReviewGoal: Int = 20,
    val autoPlayAudio: Boolean = true,
    val showStrokeOnReveal: Boolean = true
)

data class NewCardWindowStatus(
    val availableNewNow: Int,
    val introducedInWindow: Int,
    val nextUnlockAtMillis: Long?
)

data class CardSrsState(
    val cardId: String,
    val repetitions: Int = 0,
    val intervalMinutes: Double = 0.0,
    val easeFactor: Double = 2.5,
    val nextReviewAtMillis: Long = 0L,
    val lapses: Int = 0,
    val totalReviews: Int = 0,
    val correctReviews: Int = 0,
    val lastReviewedAtMillis: Long = 0L
) {
    fun isDue(nowMillis: Long): Boolean = totalReviews == 0 || nextReviewAtMillis <= nowMillis

    fun masteryStage(baseIntervalMinutes: Int): MasteryStage {
        if (totalReviews == 0) return MasteryStage.UNTOUCHED
        val base = baseIntervalMinutes.coerceAtLeast(10).toDouble()
        return when {
            repetitions == 0 || intervalMinutes < base || easeFactor < 1.85 -> MasteryStage.NEEDS_WORK
            repetitions < 3 || intervalMinutes < base * 5.0 || easeFactor < 2.05 -> MasteryStage.LEARNING
            else -> MasteryStage.MASTERED
        }
    }
}

object HourlySrsScheduler {

    val NEW_CARD_BATCH_OPTIONS = listOf(5, 10, 15, 20)
    val STUDY_FREQUENCY_PRESETS_MIN = listOf(15, 30, 60, 120, 240, 360, 720, 1440)
    val NEW_CARD_FREQUENCY_PRESETS_MIN = listOf(60, 120, 240, 360, 720, 1440)

    fun schedule(
        current: CardSrsState,
        rating: ReviewRating,
        config: SrsConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): CardSrsState {
        val baseMinutes = config.baseIntervalMinutes.coerceIn(10, 72 * 60).toDouble()
        val againMinutes = config.againDelayMinutes.coerceIn(1, 60).toDouble()
        val maxMinutes = (config.maxIntervalHours.coerceIn(6, 24 * 60) * 60).toDouble()

        var ease = current.easeFactor.coerceIn(1.3, 3.2)
        var reps = current.repetitions
        var lapses = current.lapses
        val nextInterval: Double

        when (rating) {
            ReviewRating.AGAIN -> {
                // Full downgrade to Red (Needs Work)
                reps = 0
                lapses += 1
                ease = max(1.3, ease - 0.25)
                nextInterval = againMinutes
            }
            ReviewRating.HARD -> {
                // Struggling on a mastered card downgrades it from Green -> Yellow
                ease = max(1.3, ease - 0.18)
                nextInterval = when {
                    reps == 0 -> max(againMinutes + 5.0, baseMinutes * 0.5)
                    reps >= 3 -> max(baseMinutes, current.intervalMinutes * 0.7)
                    else -> max(baseMinutes * 0.8, current.intervalMinutes * 1.1)
                }
                reps = when {
                    reps == 0 -> 1
                    reps >= 3 -> 2
                    else -> reps
                }
            }
            ReviewRating.GOOD -> {
                nextInterval = when (reps) {
                    0 -> baseMinutes
                    1 -> baseMinutes * 2.5
                    else -> max(baseMinutes, current.intervalMinutes) * ease
                }
                reps += 1
            }
            ReviewRating.EASY -> {
                ease = min(3.2, ease + 0.15)
                nextInterval = if (reps == 0) {
                    baseMinutes * config.easyMultiplier.toDouble()
                } else {
                    max(baseMinutes, current.intervalMinutes) * ease * 1.35
                }
                reps += 1
            }
        }

        val clampedMinutes = nextInterval.coerceIn(againMinutes, maxMinutes)
        val nextDueMillis = nowMillis + (clampedMinutes * 60_000.0).toLong()

        return current.copy(
            repetitions = reps,
            intervalMinutes = clampedMinutes,
            easeFactor = ease,
            nextReviewAtMillis = nextDueMillis,
            lapses = lapses,
            totalReviews = current.totalReviews + 1,
            correctReviews = current.correctReviews + if (rating != ReviewRating.AGAIN) 1 else 0,
            lastReviewedAtMillis = nowMillis
        )
    }

    /**
     * Computes how many brand-new Anki-style cards are currently unlocked in the active
     * [newCardFrequencyMinutes] window, and when the next batch unlocks if the current batch is used.
     */
    fun computeNewCardWindow(
        untouchedCount: Int,
        newCardsPerBatch: Int,
        newCardFrequencyMinutes: Int,
        windowStartMillis: Long,
        introducedInWindow: Int,
        nowMillis: Long
    ): NewCardWindowStatus {
        if (untouchedCount <= 0) {
            return NewCardWindowStatus(
                availableNewNow = 0,
                introducedInWindow = 0,
                nextUnlockAtMillis = null
            )
        }
        val batchSize = newCardsPerBatch.coerceIn(1, 50)
        val windowDurationMillis = newCardFrequencyMinutes.coerceIn(15, 72 * 60) * 60_000L
        val windowExpired = windowStartMillis <= 0L || (nowMillis - windowStartMillis) >= windowDurationMillis

        return if (windowExpired) {
            NewCardWindowStatus(
                availableNewNow = minOf(untouchedCount, batchSize),
                introducedInWindow = 0,
                nextUnlockAtMillis = null
            )
        } else {
            val remaining = (batchSize - introducedInWindow).coerceAtLeast(0)
            val available = minOf(untouchedCount, remaining)
            NewCardWindowStatus(
                availableNewNow = available,
                introducedInWindow = introducedInWindow.coerceAtLeast(0),
                nextUnlockAtMillis = if (available == 0) windowStartMillis + windowDurationMillis else null
            )
        }
    }

    /**
     * Dynamically calculates today's card goal based on the user's selected
     * new cards per session, new-card frequency, and study/review frequency.
     */
    fun computeDynamicDailyGoal(
        config: SrsConfig,
        reviewsDueNow: Int = 0,
        todayReviews: Int = 0
    ): Int {
        val batch = config.newCardsPerBatch.coerceIn(5, 20)
        val newBatchesPerDay = when {
            config.newCardFrequencyMinutes <= 60 -> 4
            config.newCardFrequencyMinutes <= 120 -> 3
            config.newCardFrequencyMinutes <= 360 -> 2
            else -> 1
        }
        val reviewMultiplier = when {
            config.baseIntervalMinutes <= 30 -> 2.0
            config.baseIntervalMinutes <= 60 -> 1.5
            config.baseIntervalMinutes <= 180 -> 1.0
            config.baseIntervalMinutes <= 720 -> 0.5
            else -> 0.25
        }
        val settingsTarget = (batch * newBatchesPerDay + batch * reviewMultiplier).roundToInt()
        val liveWorkload = todayReviews + reviewsDueNow
        return maxOf(settingsTarget, liveWorkload, batch)
    }

    fun previewIntervals(current: CardSrsState, config: SrsConfig): Map<ReviewRating, String> {
        return ReviewRating.entries.associateWith { rating ->
            val projected = schedule(current, rating, config, nowMillis = 0L)
            formatDurationMinutes(projected.intervalMinutes)
        }
    }

    fun formatDurationMinutes(minutes: Double): String {
        val totalMins = minutes.roundToInt().coerceAtLeast(1)
        return when {
            totalMins < 60 -> "${totalMins}m"
            totalMins < 24 * 60 -> {
                val hrs = totalMins / 60
                val remMins = totalMins % 60
                if (remMins == 0) {
                    "${hrs}h"
                } else {
                    "${hrs}h ${remMins}m"
                }
            }
            else -> {
                val days = totalMins / (24 * 60)
                val remHrs = (totalMins % (24 * 60)) / 60
                if (remHrs == 0) {
                    "${days}d"
                } else {
                    "${days}d ${remHrs}h"
                }
            }
        }
    }

    fun formatCountdown(millisUntilDue: Long): String {
        if (millisUntilDue <= 0L) return "Due now"
        if (millisUntilDue < 60_000L) return "in <1m"
        // Ceil to the nearest minute so finishing a 1h session displays "in 1h" rather than jumping to "59m" immediately
        val totalMins = ceil(millisUntilDue / 60_000.0).toInt().coerceAtLeast(1)
        return "in ${formatDurationMinutes(totalMins.toDouble())}"
    }
}

