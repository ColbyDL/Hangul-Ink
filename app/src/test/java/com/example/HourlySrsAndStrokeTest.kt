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
}
