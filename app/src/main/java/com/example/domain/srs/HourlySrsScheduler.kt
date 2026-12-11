package com.example.domain.srs

import com.example.domain.model.MasteryStage
import com.example.domain.model.ReviewRating
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SrsConfig(
    val baseIntervalMinutes: Int = 60,
    val againDelayMinutes: Int = 5,
    val easyMultiplier: Float = 2.0f,
    val maxIntervalHours: Int = 168,
    val dailyReviewGoal: Int = 20,
    val autoPlayAudio: Boolean = true,
    val showStrokeOnReveal: Boolean = true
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
                val hours = totalMins / 60.0
                if (totalMins % 60 == 0) {
                    "${totalMins / 60}h"
                } else {
                    String.format("%.1fh", hours)
                }
            }
            else -> {
                val days = totalMins / (24.0 * 60.0)
                if (totalMins % (24 * 60) == 0) {
                    "${totalMins / (24 * 60)}d"
                } else {
                    String.format("%.1fd", days)
                }
            }
        }
    }

    fun formatCountdown(millisUntilDue: Long): String {
        if (millisUntilDue <= 0L) return "Due now"
        val minutes = (millisUntilDue / 60_000.0).coerceAtLeast(1.0)
        return "in ${formatDurationMinutes(minutes)}"
    }
}
