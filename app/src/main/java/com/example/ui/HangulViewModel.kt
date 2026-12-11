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
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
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
    val vocabDeckSummaries: List<DeckSummary> = emptyList(),
    val vocabReviewsDue: Int = 0,
    val vocabNewAvailableToday: Int = 0,
    val vocabReadyToday: Int = 0,
    val vocabMastered: Int = 0,
    val vocabTotalCards: Int = HangulCatalog.numbersAndPhrasesCards.size,
    val vocabNextDueMillis: Long? = null,
    val todayReviews: Int = 0,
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
    private val pronouncer: KoreanPronouncer
) : ViewModel() {

    private val reviewSessionFlow = MutableStateFlow(ReviewSessionState())
    private val selectedBrushCardFlow = MutableStateFlow(HangulCatalog.allCards.first().id)
    private val syncBannerFlow = MutableStateFlow<SyncBannerState>(SyncBannerState.Idle)

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(15_000L)
        }
    }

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
        val baseMins = prefs.srsConfig.baseIntervalMinutes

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

        val dailyGoal = prefs.srsConfig.dailyReviewGoal

        val totalReviewsDue = alphabetSummaries.sumOf { it.reviewsDueCount }
        val totalUntouched = alphabetSummaries.sumOf { it.untouchedCount }
        val remainingNewAllowance = (dailyGoal - todayCount - totalReviewsDue).coerceAtLeast(0)
        val totalNewAvailableToday = minOf(totalUntouched, remainingNewAllowance)
        val totalReadyToday = totalReviewsDue + totalNewAvailableToday
        val totalMastered = alphabetSummaries.sumOf { it.masteredCount }
        val nextGlobalDue = alphabetSummaries.mapNotNull { it.nextDueMillis }.minOrNull()

        val vocabReviewsDue = vocabSummaries.sumOf { it.reviewsDueCount }
        val vocabUntouched = vocabSummaries.sumOf { it.untouchedCount }
        val vocabNewAllowance = (dailyGoal - vocabReviewsDue).coerceAtLeast(0)
        val vocabNewAvailableToday = minOf(vocabUntouched, vocabNewAllowance)
        val vocabReadyToday = vocabReviewsDue + vocabNewAvailableToday
        val vocabMastered = vocabSummaries.sumOf { it.masteredCount }
        val vocabNextDue = vocabSummaries.mapNotNull { it.nextDueMillis }.minOrNull()

        HangulUiState(
            prefs = prefs,
            progressMap = progressMap,
            deckSummaries = alphabetSummaries,
            totalReviewsDue = totalReviewsDue,
            totalNewAvailableToday = totalNewAvailableToday,
            totalDueNow = totalReadyToday,
            totalMastered = totalMastered,
            totalCards = HangulCatalog.alphabetCards.size,
            nextGlobalDueMillis = nextGlobalDue,
            vocabDeckSummaries = vocabSummaries,
            vocabReviewsDue = vocabReviewsDue,
            vocabNewAvailableToday = vocabNewAvailableToday,
            vocabReadyToday = vocabReadyToday,
            vocabMastered = vocabMastered,
            vocabTotalCards = HangulCatalog.numbersAndPhrasesCards.size,
            vocabNextDueMillis = vocabNextDue,
            todayReviews = todayCount,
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

    fun startReviewSession(
        deck: HangulDeck? = null,
        category: DeckCategory = deck?.category ?: DeckCategory.ALPHABET,
        practiceAhead: Boolean = false
    ) {
        val state = uiState.value
        val now = System.currentTimeMillis()
        val pool = if (deck != null) {
            HangulCatalog.cardsForDeck(deck)
        } else {
            HangulCatalog.cardsForCategory(category)
        }
        val dailyGoal = state.prefs.srsConfig.dailyReviewGoal

        val reviewsDue = pool.filter { card ->
            val progress = state.progressMap[card.id] ?: CardSrsState(card.id)
            progress.totalReviews > 0 && progress.nextReviewAtMillis <= now
        }.sortedBy { state.progressMap[it.id]?.nextReviewAtMillis ?: 0L }

        val untouchedCards = pool.filter { card ->
            (state.progressMap[card.id]?.totalReviews ?: 0) == 0
        }

        val remainingNewBudget = if (practiceAhead) {
            dailyGoal
        } else if (category == DeckCategory.NUMBERS_AND_PHRASES) {
            (dailyGoal - reviewsDue.size).coerceAtLeast(0)
        } else {
            (dailyGoal - state.todayReviews - reviewsDue.size).coerceAtLeast(0)
        }

        val scheduledQueue = reviewsDue + untouchedCards.take(remainingNewBudget)

        val sortedQueue = if (scheduledQueue.isNotEmpty() && !practiceAhead) {
            scheduledQueue
        } else if (untouchedCards.isNotEmpty() && practiceAhead) {
            (reviewsDue + untouchedCards).take(dailyGoal)
        } else {
            // Practice ahead across already-scheduled cards (soonest due first)
            pool.sortedBy { state.progressMap[it.id]?.nextReviewAtMillis ?: Long.MAX_VALUE }
                .take(dailyGoal.coerceAtMost(20))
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
            isComplete = sortedQueue.isEmpty()
        )
    }

    fun exitReviewSession() {
        reviewSessionFlow.value = ReviewSessionState(active = false)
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
        val newCombo = if (rating == ReviewRating.AGAIN) 0 else session.comboCount + 1

        viewModelScope.launch {
            val (_, xpEarned) = repository.recordReview(
                cardId = card.id,
                currentState = currentProgress,
                rating = rating,
                comboCount = newCombo
            )

            reviewSessionFlow.update { s ->
                val updatedQueue = s.queue.toMutableList()
                // If marked "Again", re-queue card 2 spots later in this session for active recall!
                if (rating == ReviewRating.AGAIN) {
                    val insertAt = (s.currentIndex + 3).coerceAtMost(updatedQueue.size)
                    updatedQueue.add(insertAt, card)
                }
                val nextIndex = s.currentIndex + 1
                val finished = nextIndex >= updatedQueue.size

                s.copy(
                    queue = updatedQueue,
                    currentIndex = nextIndex,
                    isRevealed = false,
                    hintVisible = false,
                    comboCount = newCombo,
                    sessionReviewed = s.sessionReviewed + 1,
                    sessionCorrect = s.sessionCorrect + if (rating != ReviewRating.AGAIN) 1 else 0,
                    sessionXpEarned = s.sessionXpEarned + xpEarned,
                    isComplete = finished
                )
            }
        }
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
    }

    fun selectBrushCard(cardId: String) {
        selectedBrushCardFlow.value = cardId
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun updateSrsConfig(config: SrsConfig) {
        viewModelScope.launch { repository.updateSrsConfig(config) }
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
            repository.resetAllProgress()
            reviewSessionFlow.value = ReviewSessionState(active = false)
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
            pronouncerProvider: () -> KoreanPronouncer
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HangulViewModel(repository, pronouncerProvider()) as T
            }
        }
    }
}
