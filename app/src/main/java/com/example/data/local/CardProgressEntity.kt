package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.srs.CardSrsState

@Entity(tableName = "card_progress")
data class CardProgressEntity(
    @PrimaryKey val cardId: String,
    val repetitions: Int,
    val intervalMinutes: Double,
    val easeFactor: Double,
    val nextReviewAtMillis: Long,
    val lapses: Int,
    val totalReviews: Int,
    val correctReviews: Int,
    val lastReviewedAtMillis: Long
) {
    fun toDomain(): CardSrsState = CardSrsState(
        cardId = cardId,
        repetitions = repetitions,
        intervalMinutes = intervalMinutes,
        easeFactor = easeFactor,
        nextReviewAtMillis = nextReviewAtMillis,
        lapses = lapses,
        totalReviews = totalReviews,
        correctReviews = correctReviews,
        lastReviewedAtMillis = lastReviewedAtMillis
    )

    companion object {
        fun fromDomain(state: CardSrsState): CardProgressEntity = CardProgressEntity(
            cardId = state.cardId,
            repetitions = state.repetitions,
            intervalMinutes = state.intervalMinutes,
            easeFactor = state.easeFactor,
            nextReviewAtMillis = state.nextReviewAtMillis,
            lapses = state.lapses,
            totalReviews = state.totalReviews,
            correctReviews = state.correctReviews,
            lastReviewedAtMillis = state.lastReviewedAtMillis
        )
    }
}

@Entity(tableName = "review_logs")
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cardId: String,
    val ratingName: String,
    val xpEarned: Int,
    val reviewedAtMillis: Long
)
