package com.example

import com.example.data.catalog.HangulCatalog
import com.example.domain.model.ReviewRating
import com.example.domain.srs.CardSrsState
import com.example.domain.srs.HourlySrsScheduler
import com.example.domain.srs.SrsConfig
import com.example.domain.strokes.HangulStrokeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HourlySrsAndStrokeTest {

    @Test
    fun `custom hourly base interval schedules Good and Easy in minutes and hours`() {
        val config = SrsConfig(baseIntervalMinutes = 60, againDelayMinutes = 5, easyMultiplier = 2.0f)
        val initial = CardSrsState(cardId = "bc_giyeok")

        val afterGood = HourlySrsScheduler.schedule(initial, ReviewRating.GOOD, config, nowMillis = 1_000L)
        assertEquals(60.0, afterGood.intervalMinutes, 0.01)
        assertEquals(1_000L + 60L * 60_000L, afterGood.nextReviewAtMillis)
        assertEquals(1, afterGood.repetitions)

        val afterSecondGood = HourlySrsScheduler.schedule(afterGood, ReviewRating.GOOD, config, nowMillis = 2_000L)
        assertEquals(150.0, afterSecondGood.intervalMinutes, 0.01)

        val afterAgain = HourlySrsScheduler.schedule(afterSecondGood, ReviewRating.AGAIN, config, nowMillis = 3_000L)
        assertEquals(5.0, afterAgain.intervalMinutes, 0.01)
        assertEquals(0, afterAgain.repetitions)
        assertEquals(1, afterAgain.lapses)
    }

    @Test
    fun `every Hangul alphabet card generates valid normalized stroke paths`() {
        assertTrue(HangulCatalog.alphabetCards.size >= 84)
        for (card in HangulCatalog.alphabetCards) {
            val strokes = HangulStrokeEngine.strokesFor(card.character)
            assertTrue("Missing strokes for ${card.character}", strokes.isNotEmpty())
            for (stroke in strokes) {
                assertTrue("Stroke too short for ${card.character}", stroke.points.size >= 2)
                for (pt in stroke.points) {
                    assertTrue("x out of bounds for ${card.character}: ${pt.x}", pt.x in 0f..1f)
                    assertTrue("y out of bounds for ${card.character}: ${pt.y}", pt.y in 0f..1f)
                }
            }
        }
    }

    @Test
    fun `numbers and phrases catalog has unique ids and valid audio text`() {
        val cards = HangulCatalog.numbersAndPhrasesCards
        assertTrue(cards.size >= 40)
        assertEquals(HangulCatalog.allCards.size, HangulCatalog.byId.size)
        for (card in cards) {
            assertTrue("Missing Korean text for ${card.id}", card.character.isNotBlank())
            assertTrue("Missing English meaning for ${card.id}", card.roughEnglish.isNotBlank())
            assertTrue("Missing TTS text for ${card.id}", card.ttsText.isNotBlank())
            assertTrue("Expected non-alphabet deck for ${card.id}", !card.deck.isAlphabet)
        }
    }

    @Test
    fun `mastery progresses untouched to yellow to green and downgrades on mistakes`() {
        val config = SrsConfig(baseIntervalMinutes = 60, againDelayMinutes = 5)
        var state = CardSrsState(cardId = "bb_han")

        // Untouched initially
        assertEquals(com.example.domain.model.MasteryStage.UNTOUCHED, state.masteryStage(60))

        // First Good -> Yellow (Learning)
        state = HourlySrsScheduler.schedule(state, ReviewRating.GOOD, config, nowMillis = 1_000L)
        assertEquals(com.example.domain.model.MasteryStage.LEARNING, state.masteryStage(60))

        // Second Good -> still Yellow (Learning)
        state = HourlySrsScheduler.schedule(state, ReviewRating.GOOD, config, nowMillis = 2_000L)
        assertEquals(com.example.domain.model.MasteryStage.LEARNING, state.masteryStage(60))

        // Third Good -> Green (Mastered)
        state = HourlySrsScheduler.schedule(state, ReviewRating.GOOD, config, nowMillis = 3_000L)
        assertEquals(com.example.domain.model.MasteryStage.MASTERED, state.masteryStage(60))

        // Hard on Mastered -> downgrades Green to Yellow (Learning)
        val afterHard = HourlySrsScheduler.schedule(state, ReviewRating.HARD, config, nowMillis = 4_000L)
        assertEquals(com.example.domain.model.MasteryStage.LEARNING, afterHard.masteryStage(60))

        // Again on Mastered -> immediately downgrades Green to Red (Needs Work)
        val afterAgain = HourlySrsScheduler.schedule(state, ReviewRating.AGAIN, config, nowMillis = 5_000L)
        assertEquals(com.example.domain.model.MasteryStage.NEEDS_WORK, afterAgain.masteryStage(60))
    }

    @Test
    fun `anki new-card window unlocks fresh batches independently of study frequency`() {
        val t0 = 1_000_000L
        val oneHour = 60L * 60_000L
        val twentyFourHours = 24L * oneHour

        // Fresh window gives full batch of 10 new cards
        val fresh = HourlySrsScheduler.computeNewCardWindow(
            untouchedCount = 40,
            newCardsPerBatch = 10,
            newCardFrequencyMinutes = 24 * 60,
            windowStartMillis = 0L,
            introducedInWindow = 0,
            nowMillis = t0
        )
        assertEquals(10, fresh.availableNewNow)
        assertEquals(null, fresh.nextUnlockAtMillis)

        // After introducing all 10 new cards, 2 hours later (reviews due, but new cards wait 24h)
        val locked = HourlySrsScheduler.computeNewCardWindow(
            untouchedCount = 30,
            newCardsPerBatch = 10,
            newCardFrequencyMinutes = 24 * 60,
            windowStartMillis = t0,
            introducedInWindow = 10,
            nowMillis = t0 + 2L * oneHour
        )
        assertEquals(0, locked.availableNewNow)
        assertEquals(t0 + twentyFourHours, locked.nextUnlockAtMillis)

        // After 24 hours elapse, next batch of 10 new cards unlocks
        val unlocked = HourlySrsScheduler.computeNewCardWindow(
            untouchedCount = 30,
            newCardsPerBatch = 10,
            newCardFrequencyMinutes = 24 * 60,
            windowStartMillis = t0,
            introducedInWindow = 10,
            nowMillis = t0 + twentyFourHours
        )
        assertEquals(10, unlocked.availableNewNow)
        assertEquals(null, unlocked.nextUnlockAtMillis)
    }

    @Test
    fun `dynamic daily card goal scales with new card count and frequencies`() {
        val relaxed = SrsConfig(
            baseIntervalMinutes = 120,
            newCardsPerBatch = 5,
            newCardFrequencyMinutes = 1440
        )
        val moderate = SrsConfig(
            baseIntervalMinutes = 120,
            newCardsPerBatch = 10,
            newCardFrequencyMinutes = 1440
        )
        val intensive = SrsConfig(
            baseIntervalMinutes = 60,
            newCardsPerBatch = 15,
            newCardFrequencyMinutes = 60
        )

        val relaxedGoal = HourlySrsScheduler.computeDynamicDailyGoal(relaxed)
        val moderateGoal = HourlySrsScheduler.computeDynamicDailyGoal(moderate)
        val intensiveGoal = HourlySrsScheduler.computeDynamicDailyGoal(intensive)

        assertTrue("Expected moderate ($moderateGoal) > relaxed ($relaxedGoal)", moderateGoal > relaxedGoal)
        assertTrue("Expected intensive ($intensiveGoal) > moderate ($moderateGoal)", intensiveGoal > moderateGoal)
    }

    @Test
    fun `countdown formats exact hours and minutes without premature drop`() {
        assertEquals("Due now", HourlySrsScheduler.formatCountdown(0L))
        assertEquals("in <1m", HourlySrsScheduler.formatCountdown(30_000L))
        // 59m 45s right after finishing a 1h session displays "in 1h"
        assertEquals("in 1h", HourlySrsScheduler.formatCountdown(59L * 60_000L + 45_000L))
        assertEquals("in 1h 15m", HourlySrsScheduler.formatCountdown(75L * 60_000L))
        assertEquals("in 2h", HourlySrsScheduler.formatCountdown(120L * 60_000L))
        assertEquals("in 1d", HourlySrsScheduler.formatCountdown(24L * 60L * 60_000L))
    }
}

