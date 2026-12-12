package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.KoreanPronouncer
import com.example.audio.KoreanVoiceProfile
import com.example.data.catalog.HangulCatalog
import com.example.data.preferences.UserProfilePrefs
import com.example.data.repository.HangulRepository
import com.example.data.sync.GitHubSyncOutcome
import com.example.domain.model.CalligraphyRank
import com.example.domain.model.DeckCategory
import com.example.domain.model.HangulCardContent
import com.example.domain.model.HangulDeck
import com.example.domain.model.MasteryStage
import com.example.domain.model.ReviewRating
import com.example.domain.srs.CardSrsState
import com.example.domain.srs.HourlySrsScheduler
import com.example.domain.srs.SrsConfig
import com.example.notifications.StudyReminderScheduler
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeckSummary(
    val deck: HangulDeck,
    val totalCards: Int,
    val reviewsDueCount: Int,
    val untouchedCount: Int,
    val needsWorkCount: Int,
    val learningCount: Int,
    val masteredCount: Int,
    val nextDueMillis: Long?
) {
    val dueNowCount: Int get() = reviewsDueCount
    val masteryFraction: Float
        get() = if (totalCards == 0) 0f else (masteredCount + learningCount * 0.45f) / totalCards.toFloat()
}

data class ReviewSessionState(
    val active: Boolean = false,
    val deckFilter: HangulDeck? = null,
    val categoryFilter: DeckCategory = DeckCategory.ALPHABET,
    val practiceAhead: Boolean = false,
    val queue: List<HangulCardContent> = emptyList(),
    val currentIndex: Int = 0,
    val isRevealed: Boolean = false,
    val hintVisible: Boolean = false,
    val comboCount: Int = 0,
    val sessionReviewed: Int = 0,
    val sessionCorrect: Int = 0,
    val sessionXpEarned: Int = 0,
    val sessionCardIds: Set<String> = emptySet(),
    val sessionHadNewCards: Boolean = false,
    val nextSessionDueAtMillis: Long? = null,
    val isComplete: Boolean = false
) {
    val currentCard: HangulCardContent?
        get() = queue.getOrNull(currentIndex)
}

sealed interface SyncBannerState {
    data object Idle : SyncBannerState
    data object Syncing : SyncBannerState
    data class Success(val message: String) : SyncBannerState
    data class Error(val message: String) : SyncBannerState
}

data class HangulUiState(
    val prefs: UserProfilePrefs = UserProfilePrefs(),
    val progressMap: Map<String, CardSrsState> = emptyMap(),
    val deckSummaries: List<DeckSummary> = emptyList(),
    val totalReviewsDue: Int = 0,
    val totalNewAvailableToday: Int = 0,
    val totalDueNow: Int = 0,
    val totalMastered: Int = 0,
    val totalCards: Int = HangulCatalog.alphabetCards.size,
    val nextGlobalDueMillis: Long? = null,
    val alphabetNextNewUnlockMillis: Long? = null,
    val vocabDeckSummaries: List<DeckSummary> = emptyList(),
    val vocabReviewsDue: Int = 0,
    val vocabNewAvailableToday: Int = 0,
    val vocabReadyToday: Int = 0,
    val vocabMastered: Int = 0,
    val vocabTotalCards: Int = HangulCatalog.numbersAndPhrasesCards.size,
    val vocabNextDueMillis: Long? = null,
    val vocabNextNewUnlockMillis: Long? = null,
    val todayReviews: Int = 0,
    val dynamicDailyGoal: Int = 20,
    val rank: CalligraphyRank = CalligraphyRank.forXp(0),
    val nowMillis: Long = System.currentTimeMillis(),
    val reviewSession: ReviewSessionState = ReviewSessionState(),
    val selectedBrushCardId: String = HangulCatalog.alphabetCards.first().id,
    val syncBanner: SyncBannerState = SyncBannerState.Idle,
    val ttsAvailable: Boolean = false,
    val ttsStatusNote: String = "",
    val ttsAudioNotice: String? = null,
    val selectedVoiceProfile: KoreanVoiceProfile = KoreanVoiceProfile.FEMALE
)

class HangulViewModel(
    private val repository: HangulRepository,
    private val pronouncer: KoreanPronouncer,
    private val reminderScheduler: StudyReminderScheduler
) : ViewModel() {

    private val reviewSessionFlow = MutableStateFlow(ReviewSessionState())
    private val selectedBrushCardFlow = MutableStateFlow(HangulCatalog.allCards.first().id)
    private val syncBannerFlow = MutableStateFlow<SyncBannerState>(SyncBannerState.Idle)
    private val clockRefreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val periodicTicker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(5_000L)
        }
    }

    private val tickerFlow = merge(
        periodicTicker,
        clockRefreshTrigger.map { System.currentTimeMillis() }
    )

    private val baseDataFlow = combine(
        repository.userPrefs,
        repository.progressMap,
        repository.observeTodayReviewCount(),
        tickerFlow
    ) { prefs, progressMap, todayCount, now ->
        Quadruple(prefs, progressMap, todayCount, now)
    }

    private val audioStateFlow = combine(
        pronouncer.isAvailable,
        pronouncer.statusNote,
        pronouncer.audioNotice,
        pronouncer.selectedProfile
    ) { ttsReady, ttsNote, audioNotice, profile ->
        Quadruple(ttsReady, ttsNote, audioNotice, profile)
    }

    private val uiControlsFlow = combine(
        reviewSessionFlow,
        selectedBrushCardFlow,
        syncBannerFlow,
        audioStateFlow
    ) { session, brushId, syncState, audio ->
        Quadruple(session, brushId, syncState, audio)
    }

    init {
        reminderScheduler.ensureChannel()
        viewModelScope.launch {
            repository.userPrefs.collect { prefs ->
                if (prefs.preferredVoiceId.isNotBlank()) {
                    pronouncer.applyPreferredProfileKey(prefs.preferredVoiceId)
                }
            }
        }
    }

    val uiState: StateFlow<HangulUiState> = combine(baseDataFlow, uiControlsFlow) { base, ctrl ->
        val (prefs, progressMap, todayCount, now) = base
        val (session, brushId, syncState, audio) = ctrl
        val (ttsReady, ttsNote, audioNotice, voiceProfile) = audio
        val config = prefs.srsConfig
        val baseMins = config.baseIntervalMinutes

        val allSummaries = HangulDeck.entries.map { deck ->
            val cards = HangulCatalog.cardsForDeck(deck)
            var reviewsDue = 0
            var untouchedC = 0
            var needsWorkC = 0
            var learningC = 0
            var masteredC = 0
            var earliestFuture: Long? = null

            for (card in cards) {
                val st = progressMap[card.id] ?: CardSrsState(card.id)
                if (st.totalReviews > 0) {
                    if (st.nextReviewAtMillis <= now) {
                        reviewsDue++
                    } else if (earliestFuture == null || st.nextReviewAtMillis < earliestFuture) {
                        earliestFuture = st.nextReviewAtMillis
                    }
                }
                when (st.masteryStage(baseMins)) {
                    MasteryStage.UNTOUCHED -> untouchedC++
                    MasteryStage.NEEDS_WORK -> needsWorkC++
                    MasteryStage.LEARNING -> learningC++
                    MasteryStage.MASTERED -> masteredC++
                }
            }

            DeckSummary(
                deck = deck,
                totalCards = cards.size,
                reviewsDueCount = reviewsDue,
                untouchedCount = untouchedC,
                needsWorkCount = needsWorkC,
                learningCount = learningC,
                masteredCount = masteredC,
                nextDueMillis = earliestFuture
            )
        }

        val alphabetSummaries = allSummaries.filter { it.deck.category == DeckCategory.ALPHABET }
        val vocabSummaries = allSummaries.filter { it.deck.category == DeckCategory.NUMBERS_AND_PHRASES }

        // Alphabet: Anki-style ALL due reviews + current new-card batch window
        val totalReviewsDue = alphabetSummaries.sumOf { it.reviewsDueCount }
        val totalUntouched = alphabetSummaries.sumOf { it.untouchedCount }
        val alphabetNewWindow = HourlySrsScheduler.computeNewCardWindow(
            untouchedCount = totalUntouched,
            newCardsPerBatch = config.newCardsPerBatch,
            newCardFrequencyMinutes = config.newCardFrequencyMinutes,
            windowStartMillis = prefs.alphabetNewWindowStartMillis,
            introducedInWindow = prefs.alphabetNewIntroducedInWindow,
            nowMillis = now
        )
        val totalNewAvailable = alphabetNewWindow.availableNewNow
        val totalReadyNow = totalReviewsDue + totalNewAvailable
        val totalMastered = alphabetSummaries.sumOf { it.masteredCount }
        val earliestAlphabetReview = alphabetSummaries.mapNotNull { it.nextDueMillis }.minOrNull()
        val nextGlobalDue = listOfNotNull(
            earliestAlphabetReview,
            alphabetNewWindow.nextUnlockAtMillis
        ).minOrNull()

        // Numbers & Phrases: independent Anki-style new-card batch window
        val vocabReviewsDue = vocabSummaries.sumOf { it.reviewsDueCount }
        val vocabUntouched = vocabSummaries.sumOf { it.untouchedCount }
        val vocabNewWindow = HourlySrsScheduler.computeNewCardWindow(
            untouchedCount = vocabUntouched,
            newCardsPerBatch = config.newCardsPerBatch,
            newCardFrequencyMinutes = config.newCardFrequencyMinutes,
            windowStartMillis = prefs.vocabNewWindowStartMillis,
            introducedInWindow = prefs.vocabNewIntroducedInWindow,
            nowMillis = now
        )
        val vocabNewAvailable = vocabNewWindow.availableNewNow
        val vocabReadyNow = vocabReviewsDue + vocabNewAvailable
        val vocabMastered = vocabSummaries.sumOf { it.masteredCount }
        val earliestVocabReview = vocabSummaries.mapNotNull { it.nextDueMillis }.minOrNull()
        val vocabNextDue = listOfNotNull(
            earliestVocabReview,
            vocabNewWindow.nextUnlockAtMillis
        ).minOrNull()

        val dynamicDailyGoal = HourlySrsScheduler.computeDynamicDailyGoal(
            config = config,
            reviewsDueNow = totalReviewsDue + vocabReviewsDue,
            todayReviews = todayCount
        )

        HangulUiState(
            prefs = prefs,
            progressMap = progressMap,
            deckSummaries = alphabetSummaries,
            totalReviewsDue = totalReviewsDue,
            totalNewAvailableToday = totalNewAvailable,
            totalDueNow = totalReadyNow,
            totalMastered = totalMastered,
            totalCards = HangulCatalog.alphabetCards.size,
            nextGlobalDueMillis = nextGlobalDue,
            alphabetNextNewUnlockMillis = alphabetNewWindow.nextUnlockAtMillis,
            vocabDeckSummaries = vocabSummaries,
            vocabReviewsDue = vocabReviewsDue,
            vocabNewAvailableToday = vocabNewAvailable,
            vocabReadyToday = vocabReadyNow,
            vocabMastered = vocabMastered,
            vocabTotalCards = HangulCatalog.numbersAndPhrasesCards.size,
            vocabNextDueMillis = vocabNextDue,
            vocabNextNewUnlockMillis = vocabNewWindow.nextUnlockAtMillis,
            todayReviews = todayCount,
            dynamicDailyGoal = dynamicDailyGoal,
            rank = CalligraphyRank.forXp(prefs.totalXp),
            nowMillis = now,
            reviewSession = session,
            selectedBrushCardId = brushId,
            syncBanner = syncState,
            ttsAvailable = ttsReady,
            ttsStatusNote = ttsNote,
            ttsAudioNotice = audioNotice,
            selectedVoiceProfile = voiceProfile
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HangulUiState()
    )

    fun refreshClock() {
        clockRefreshTrigger.tryEmit(Unit)
    }

    fun startReviewSession(
        deck: HangulDeck? = null,
        category: DeckCategory = deck?.category ?: DeckCategory.ALPHABET,
        practiceAhead: Boolean = false
    ) {
        reminderScheduler.cancelReminder()

        val state = uiState.value
        val now = System.currentTimeMillis()
        val pool = if (deck != null) {
            HangulCatalog.cardsForDeck(deck)
        } else {
            HangulCatalog.cardsForCategory(category)
        }
        val config = state.prefs.srsConfig
        val batchSize = config.newCardsPerBatch.coerceIn(5, 20)

        // All previously studied cards currently due for repetition (oldest due first)
        val reviewsDue = pool.filter { card ->
            val progress = state.progressMap[card.id] ?: CardSrsState(card.id)
            progress.totalReviews > 0 && progress.nextReviewAtMillis <= now
        }.sortedBy { state.progressMap[it.id]?.nextReviewAtMillis ?: 0L }

        val untouchedCards = pool.filter { card ->
            (state.progressMap[card.id]?.totalReviews ?: 0) == 0
        }

        val windowStart = if (category == DeckCategory.ALPHABET) {
            state.prefs.alphabetNewWindowStartMillis
        } else {
            state.prefs.vocabNewWindowStartMillis
        }
        val windowIntroduced = if (category == DeckCategory.ALPHABET) {
            state.prefs.alphabetNewIntroducedInWindow
        } else {
            state.prefs.vocabNewIntroducedInWindow
        }

        val newWindow = HourlySrsScheduler.computeNewCardWindow(
            untouchedCount = untouchedCards.size,
            newCardsPerBatch = batchSize,
            newCardFrequencyMinutes = config.newCardFrequencyMinutes,
            windowStartMillis = windowStart,
            introducedInWindow = windowIntroduced,
            nowMillis = now
        )

        // True Anki-style queue: ALL due repetition cards + up to your selected new-card batch
        val scheduledQueue = reviewsDue + untouchedCards.take(newWindow.availableNewNow)

        val sortedQueue = if (scheduledQueue.isNotEmpty() && !practiceAhead) {
            scheduledQueue
        } else if (untouchedCards.isNotEmpty() && practiceAhead) {
            reviewsDue + untouchedCards.take(batchSize)
        } else {
            // Practice ahead across already-scheduled cards (soonest due first)
            pool.sortedBy { state.progressMap[it.id]?.nextReviewAtMillis ?: Long.MAX_VALUE }
                .take(batchSize)
        }

        reviewSessionFlow.value = ReviewSessionState(
            active = true,
            deckFilter = deck,
            categoryFilter = category,
            practiceAhead = practiceAhead || scheduledQueue.isEmpty(),
            queue = sortedQueue,
            currentIndex = 0,
            isRevealed = false,
            hintVisible = false,
            comboCount = 0,
            sessionReviewed = 0,
            sessionCorrect = 0,
            sessionXpEarned = 0,
            sessionCardIds = emptySet(),
            sessionHadNewCards = false,
            nextSessionDueAtMillis = null,
            isComplete = sortedQueue.isEmpty()
        )
    }

    fun exitReviewSession() {
        reviewSessionFlow.value = ReviewSessionState(active = false)
        clockRefreshTrigger.tryEmit(Unit)
    }

    fun revealCard() {
        val current = reviewSessionFlow.value
        val card = current.currentCard ?: return
        reviewSessionFlow.update { it.copy(isRevealed = true) }
        if (uiState.value.prefs.srsConfig.autoPlayAudio) {
            pronouncer.speak(card.ttsText, slow = false)
        }
    }

    fun toggleHint() {
        reviewSessionFlow.update { it.copy(hintVisible = !it.hintVisible) }
    }

    fun rateCurrentCard(rating: ReviewRating) {
        val session = reviewSessionFlow.value
        val card = session.currentCard ?: return
        val currentProgress = uiState.value.progressMap[card.id] ?: CardSrsState(card.id)
        val wasBrandNew = currentProgress.totalReviews == 0
        val newCombo = if (rating == ReviewRating.AGAIN) 0 else session.comboCount + 1

        viewModelScope.launch {
            val (_, xpEarned) = repository.recordReview(
                cardId = card.id,
                currentState = currentProgress,
                rating = rating,
                comboCount = newCombo
            )

            val updatedQueue = session.queue.toMutableList()
            // If marked "Again", re-queue card 2 spots later in this session for active recall
            if (rating == ReviewRating.AGAIN) {
                val insertAt = (session.currentIndex + 3).coerceAtMost(updatedQueue.size)
                updatedQueue.add(insertAt, card)
            }
            val nextIndex = session.currentIndex + 1
            val finished = nextIndex >= updatedQueue.size
            val updatedCardIds = session.sessionCardIds + card.id
            val updatedHadNew = session.sessionHadNewCards || wasBrandNew

            var nextDueAt: Long? = null
            if (finished) {
                val completedAt = System.currentTimeMillis()
                repository.finalizeSessionCompletion(
                    sessionCardIds = updatedCardIds,
                    hadNewCards = updatedHadNew,
                    category = session.categoryFilter,
                    completedAtMillis = completedAt
                )
                nextDueAt = rescheduleNextReminder(
                    nowMillis = completedAt,
                    focusCategory = session.categoryFilter
                )
                clockRefreshTrigger.tryEmit(Unit)
            }

            reviewSessionFlow.update { s ->
                s.copy(
                    queue = updatedQueue,
                    currentIndex = nextIndex,
                    isRevealed = false,
                    hintVisible = false,
                    comboCount = newCombo,
                    sessionReviewed = s.sessionReviewed + 1,
                    sessionCorrect = s.sessionCorrect + if (rating != ReviewRating.AGAIN) 1 else 0,
                    sessionXpEarned = s.sessionXpEarned + xpEarned,
                    sessionCardIds = updatedCardIds,
                    sessionHadNewCards = updatedHadNew,
                    nextSessionDueAtMillis = nextDueAt ?: s.nextSessionDueAtMillis,
                    isComplete = finished
                )
            }
        }
    }

    /**
     * Computes the exact next session time across due reviews and new-card unlocks,
     * schedules the Android reminder notification if enabled, and returns the soonest
     * upcoming time for [focusCategory] (or global soonest if null).
     */
    private suspend fun rescheduleNextReminder(
        nowMillis: Long = System.currentTimeMillis(),
        focusCategory: DeckCategory? = null
    ): Long? {
        val prefs = repository.getPrefsSnapshot()
        val progressMap = repository.getProgressSnapshot()
        val config = prefs.srsConfig

        fun nextDueForCategory(category: DeckCategory): Long? {
            val cards = HangulCatalog.cardsForCategory(category)
            var earliestFutureReview: Long? = null
            var untouched = 0
            for (c in cards) {
                val st = progressMap[c.id] ?: CardSrsState(c.id)
                if (st.totalReviews == 0) {
                    untouched++
                } else if (st.nextReviewAtMillis > nowMillis) {
                    if (earliestFutureReview == null || st.nextReviewAtMillis < earliestFutureReview) {
                        earliestFutureReview = st.nextReviewAtMillis
                    }
                }
            }
            val windowStart = if (category == DeckCategory.ALPHABET) {
                prefs.alphabetNewWindowStartMillis
            } else {
                prefs.vocabNewWindowStartMillis
            }
            val windowIntroduced = if (category == DeckCategory.ALPHABET) {
                prefs.alphabetNewIntroducedInWindow
            } else {
                prefs.vocabNewIntroducedInWindow
            }
            val newWindow = HourlySrsScheduler.computeNewCardWindow(
                untouchedCount = untouched,
                newCardsPerBatch = config.newCardsPerBatch,
                newCardFrequencyMinutes = config.newCardFrequencyMinutes,
                windowStartMillis = windowStart,
                introducedInWindow = windowIntroduced,
                nowMillis = nowMillis
            )
            return listOfNotNull(earliestFutureReview, newWindow.nextUnlockAtMillis).minOrNull()
        }

        val alphabetNext = nextDueForCategory(DeckCategory.ALPHABET)
        val vocabNext = nextDueForCategory(DeckCategory.NUMBERS_AND_PHRASES)
        val focusNext = when (focusCategory) {
            DeckCategory.ALPHABET -> alphabetNext
            DeckCategory.NUMBERS_AND_PHRASES -> vocabNext
            null -> listOfNotNull(alphabetNext, vocabNext).minOrNull()
        }
        val alarmTarget = focusNext ?: listOfNotNull(alphabetNext, vocabNext).minOrNull()

        if (config.studyRemindersEnabled && alarmTarget != null && alarmTarget > nowMillis) {
            val label = when (focusCategory) {
                DeckCategory.NUMBERS_AND_PHRASES -> "Your Numbers & Phrases review session is ready."
                else -> "Your next Hangul review session is ready."
            }
            reminderScheduler.scheduleReminder(
                triggerAtMillis = alarmTarget,
                title = "Hangul Ink — Time to Study",
                body = label
            )
            repository.setNextReminderAtMillis(alarmTarget)
        } else {
            reminderScheduler.cancelReminder()
            repository.setNextReminderAtMillis(0L)
        }

        return focusNext
    }

    fun previewRatingsForCurrentCard(): Map<ReviewRating, String> {
        val state = uiState.value
        val card = state.reviewSession.currentCard ?: return emptyMap()
        val progress = state.progressMap[card.id] ?: CardSrsState(card.id)
        return HourlySrsScheduler.previewIntervals(progress, state.prefs.srsConfig)
    }

    fun speak(text: String, slow: Boolean = false) {
        pronouncer.speak(text, slow = slow)
    }

    fun selectKoreanVoiceProfile(profile: KoreanVoiceProfile) {
        pronouncer.selectProfile(profile, preview = true)
        viewModelScope.launch { repository.setPreferredVoiceId(profile.key) }
    }

    fun testKoreanVoice() {
        pronouncer.speak("안녕하세요. 한글 연습을 시작해 볼까요?", slow = false)
    }

    fun refreshAudio() {
        pronouncer.refreshIfNeeded()
        refreshClock()
    }

    fun selectBrushCard(cardId: String) {
        selectedBrushCardFlow.value = cardId
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun updateSrsConfig(config: SrsConfig) {
        viewModelScope.launch {
            repository.updateSrsConfig(config)
            clockRefreshTrigger.tryEmit(Unit)
            rescheduleNextReminder()
        }
    }

    fun saveGitHubCredentials(token: String, gistId: String) {
        viewModelScope.launch { repository.saveGitHubCredentials(token, gistId) }
    }

    fun pushBackupToGitHub(token: String, gistId: String) {
        viewModelScope.launch {
            repository.saveGitHubCredentials(token, gistId)
            syncBannerFlow.value = SyncBannerState.Syncing
            when (val outcome = repository.pushToGitHub()) {
                is GitHubSyncOutcome.PushSuccess -> {
                    syncBannerFlow.value = SyncBannerState.Success(
                        "Backed up ${outcome.cardsCount} cards & streaks to private GitHub Gist (${outcome.gistId.take(8)}…)."
                    )
                }
                is GitHubSyncOutcome.Error -> {
                    syncBannerFlow.value = SyncBannerState.Error(outcome.message)
                }
                is GitHubSyncOutcome.PullSuccess -> Unit
            }
        }
    }

    fun pullBackupFromGitHub(token: String, gistId: String) {
        viewModelScope.launch {
            repository.saveGitHubCredentials(token, gistId)
            syncBannerFlow.value = SyncBannerState.Syncing
            when (val outcome = repository.pullFromGitHub()) {
                is GitHubSyncOutcome.PullSuccess -> {
                    syncBannerFlow.value = SyncBannerState.Success(
                        "Restored ${outcome.payload.cards.size} card schedules & ${outcome.payload.totalXp} XP from GitHub."
                    )
                    rescheduleNextReminder()
                }
                is GitHubSyncOutcome.Error -> {
                    syncBannerFlow.value = SyncBannerState.Error(outcome.message)
                }
                is GitHubSyncOutcome.PushSuccess -> Unit
            }
        }
    }

    fun clearSyncBanner() {
        syncBannerFlow.value = SyncBannerState.Idle
    }

    fun resetAllProgress() {
        viewModelScope.launch {
            reminderScheduler.cancelReminder()
            repository.resetAllProgress()
            reviewSessionFlow.value = ReviewSessionState(active = false)
            clockRefreshTrigger.tryEmit(Unit)
            syncBannerFlow.value = SyncBannerState.Success("Local SRS schedules and XP have been reset.")
        }
    }

    override fun onCleared() {
        super.onCleared()
        pronouncer.shutdown()
    }

    private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    companion object {
        fun factory(
            repository: HangulRepository,
            pronouncerProvider: () -> KoreanPronouncer,
            reminderScheduler: StudyReminderScheduler
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HangulViewModel(repository, pronouncerProvider(), reminderScheduler) as T
            }
        }
    }
}

