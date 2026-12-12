package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.KoreanPronouncer
import com.example.data.catalog.HangulCatalog
import com.example.domain.model.HangulCardContent
import com.example.domain.model.HangulDeck
import com.example.domain.model.MasteryStage
import com.example.domain.srs.CardSrsState
import com.example.domain.srs.HourlySrsScheduler
import com.example.ui.DeckSummary
import com.example.ui.HangulUiState
import com.example.ui.components.MasteryChip
import com.example.ui.theme.LocalHangulColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumbersPhrasesScreen(
    uiState: HangulUiState,
    onStartQuizAll: (practiceAhead: Boolean) -> Unit,
    onStartDeckQuiz: (HangulDeck, practiceAhead: Boolean) -> Unit,
    onSpeak: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedDeck by remember { mutableStateOf<HangulDeck?>(null) }
    var query by remember { mutableStateOf("") }
    var inspectingCard by remember { mutableStateOf<HangulCardContent?>(null) }
    val baseMins = uiState.prefs.srsConfig.baseIntervalMinutes
    val context = LocalContext.current

    val filteredCards = remember(selectedDeck, query) {
        val base = if (selectedDeck != null) {
            HangulCatalog.cardsForDeck(selectedDeck!!)
        } else {
            HangulCatalog.numbersAndPhrasesCards
        }
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            base
        } else {
            base.filter {
                it.character.contains(trimmed) ||
                    it.roughEnglish.lowercase().contains(trimmed) ||
                    it.nameKorean.lowercase().contains(trimmed) ||
                    (it.numberBadge?.lowercase()?.contains(trimmed) == true) ||
                    (it.exampleWord?.lowercase()?.contains(trimmed) == true)
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "vocab_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Numbers & Phrases",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Memorize Native & Sino-Korean numbers plus everyday expressions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${uiState.vocabMastered}/${uiState.vocabTotalCards}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            item(key = "vocab_quick_quiz") {
                VocabQuickStudyCard(
                    readyCount = uiState.vocabReadyToday,
                    dueCount = uiState.vocabReviewsDue,
                    newCount = uiState.vocabNewAvailableToday,
                    newCardsPerBatch = uiState.prefs.srsConfig.newCardsPerBatch,
                    totalCards = uiState.vocabTotalCards,
                    nextDueMillis = uiState.vocabNextDueMillis,
                    nowMillis = uiState.nowMillis,
                    selectedDeck = selectedDeck,
                    onStartQuiz = {
                        val deck = selectedDeck
                        if (deck != null) {
                            val summary = uiState.vocabDeckSummaries.firstOrNull { it.deck == deck }
                            val hasScheduled = summary != null &&
                                (summary.reviewsDueCount > 0 || (summary.untouchedCount > 0 && uiState.vocabNewAvailableToday > 0))
                            onStartDeckQuiz(deck, !hasScheduled)
                        } else {
                            onStartQuizAll(uiState.vocabReadyToday == 0)
                        }
                    }
                )
            }

            item(key = "vocab_decks_label") {
                Text(
                    text = "Memorization Decks",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            items(uiState.vocabDeckSummaries, key = { "vdeck_${it.deck.id}" }) { summary ->
                VocabDeckCard(
                    summary = summary,
                    newUnlockedInWindow = uiState.vocabNewAvailableToday > 0,
                    nextNewUnlockMillis = uiState.vocabNextNewUnlockMillis,
                    nowMillis = uiState.nowMillis,
                    onClick = {
                        val hasScheduled = summary.reviewsDueCount > 0 ||
                            (summary.untouchedCount > 0 && uiState.vocabNewAvailableToday > 0)
                        onStartDeckQuiz(summary.deck, !hasScheduled)
                    }
                )
            }

            item(key = "vocab_guide_tip") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tip: Korea uses two number systems — Native (하나, 둘) for counting objects, age & hours; Sino-Korean (일, 이) for prices, dates, minutes & phone numbers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            item(key = "vocab_browse_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick Reference & Audio (${filteredCards.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search number, English, or Korean (e.g. 'hello', '5', '물')") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vocab_search_input")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "vfilter_all") {
                            FilterChip(
                                selected = selectedDeck == null,
                                onClick = { selectedDeck = null },
                                label = { Text("All (${HangulCatalog.numbersAndPhrasesCards.size})") },
                                modifier = Modifier.testTag("vocab_filter_all")
                            )
                        }
                        items(HangulDeck.numbersAndPhrasesDecks, key = { "vfilter_${it.id}" }) { deck ->
                            FilterChip(
                                selected = selectedDeck == deck,
                                onClick = { selectedDeck = deck },
                                label = { Text(deck.title) },
                                modifier = Modifier.testTag("vocab_filter_${deck.id}")
                            )
                        }
                    }

                    if (!uiState.ttsAudioNotice.isNullOrBlank()) {
                        Text(
                            text = uiState.ttsAudioNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            items(filteredCards, key = { "vcard_${it.id}" }) { card ->
                val progress = uiState.progressMap[card.id] ?: CardSrsState(card.id)
                val stage = progress.masteryStage(baseMins)
                VocabItemRow(
                    card = card,
                    stage = stage,
                    onClick = { inspectingCard = card },
                    onSpeakClick = {
                        if (uiState.ttsAvailable) {
                            onSpeak(card.ttsText, false)
                        } else {
                            KoreanPronouncer.openInstallKoreanVoiceData(context)
                        }
                    }
                )
            }

            item(key = "vocab_bottom_spacer") {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    val currentCard = inspectingCard
    if (currentCard != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val progress = uiState.progressMap[currentCard.id] ?: CardSrsState(currentCard.id)
        val stage = progress.masteryStage(baseMins)

        ModalBottomSheet(
            onDismissRequest = { inspectingCard = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = currentCard.deck.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    MasteryChip(stage = stage)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        if (currentCard.numberBadge != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = currentCard.numberBadge,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Text(
                            text = currentCard.character,
                            fontSize = if (currentCard.character.length <= 4) 44.sp else 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = currentCard.roughEnglish,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = currentCard.nameKorean,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = {
                            if (uiState.ttsAvailable) {
                                onSpeak(currentCard.ttsText, false)
                            } else {
                                KoreanPronouncer.openInstallKoreanVoiceData(context)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("vocab_sheet_audio_normal")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (uiState.ttsAvailable) "Pronounce" else "Install Korean voice",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.ttsAvailable) "Pronounce" else "Install KO Voice")
                    }
                    if (uiState.ttsAvailable) {
                        OutlinedButton(
                            onClick = { onSpeak(currentCard.ttsText, true) },
                            shape = CircleShape,
                            modifier = Modifier.testTag("vocab_sheet_audio_slow")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SlowMotionVideo,
                                contentDescription = "Slow audio",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Slow")
                        }
                    }
                }

                if (!uiState.ttsAudioNotice.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = uiState.ttsAudioNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = currentCard.phoneticCue,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (currentCard.finalSoundNote != null) {
                            Text(
                                text = currentCard.finalSoundNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "Memory tip: ${currentCard.mnemonic}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (currentCard.exampleWord != null) {
                            Text(
                                text = "Example: ${currentCard.exampleWord}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        val dueLabel = if (progress.totalReviews == 0) {
                            "Not yet reviewed"
                        } else if (progress.isDue(uiState.nowMillis)) {
                            "SRS Status: Due now"
                        } else {
                            "Next SRS review: ${HourlySrsScheduler.formatCountdown(progress.nextReviewAtMillis - uiState.nowMillis)}"
                        }
                        Text(
                            text = dueLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        inspectingCard = null
                        onStartDeckQuiz(currentCard.deck, false)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("vocab_sheet_practice_deck_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Quiz ${currentCard.deck.title}")
                }
            }
        }
    }
}

@Composable
private fun VocabQuickStudyCard(
    readyCount: Int,
    dueCount: Int,
    newCount: Int,
    newCardsPerBatch: Int,
    totalCards: Int,
    nextDueMillis: Long?,
    nowMillis: Long,
    selectedDeck: HangulDeck?,
    onStartQuiz: () -> Unit
) {
    val nextClockText = remember(nextDueMillis) {
        if (nextDueMillis != null) {
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(nextDueMillis))
        } else {
            null
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = if (readyCount > 0) {
                    "$readyCount Numbers & Phrases Ready"
                } else {
                    "All Caught Up"
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            val subtitle = if (readyCount > 0) {
                "$dueCount due reviews + $newCount new (batch of $newCardsPerBatch)"
            } else if (nextDueMillis != null) {
                val atPart = if (nextClockText != null) " ($nextClockText)" else ""
                "Next session ${HourlySrsScheduler.formatCountdown(nextDueMillis - nowMillis)}$atPart"
            } else {
                "All $totalCards cards scheduled"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onStartQuiz,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("start_vocab_quiz_button")
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                val ctaLabel = when {
                    selectedDeck != null -> "Quiz ${selectedDeck.title}"
                    readyCount > 0 -> "Start Numbers & Phrases Quiz"
                    else -> "Practice Numbers & Phrases"
                }
                Text(
                    text = ctaLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VocabDeckCard(
    summary: DeckSummary,
    newUnlockedInWindow: Boolean,
    nextNewUnlockMillis: Long?,
    nowMillis: Long,
    onClick: () -> Unit
) {
    val hasReviewsDue = summary.reviewsDueCount > 0
    val hasNewReady = summary.untouchedCount > 0 && newUnlockedInWindow
    val effectiveNextDue = listOfNotNull(
        summary.nextDueMillis,
        if (summary.untouchedCount > 0 && !newUnlockedInWindow) nextNewUnlockMillis else null
    ).minOrNull()
    val colors = LocalHangulColors.current

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasReviewsDue) {
                colors.sealRed.copy(alpha = 0.4f)
            } else if (hasNewReady) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vocab_deck_${summary.deck.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
            ) {
                Text(
                    text = summary.deck.badgeChar,
                    fontSize = if (summary.deck.badgeChar.length <= 2) 20.sp else 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = summary.deck.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    val (badgeBg, badgeFg, badgeText) = when {
                        hasReviewsDue -> Triple(
                            colors.sealRed.copy(alpha = 0.14f),
                            colors.sealRed,
                            "${summary.reviewsDueCount} due"
                        )
                        hasNewReady -> Triple(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.onPrimaryContainer,
                            "${summary.untouchedCount} new"
                        )
                        effectiveNextDue != null -> Triple(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            HourlySrsScheduler.formatCountdown(effectiveNextDue - nowMillis)
                        )
                        else -> Triple(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            "Done"
                        )
                    }

                    Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = "${summary.deck.koreanSubtitle} · ${summary.deck.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { summary.masteryFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = "${summary.masteredCount}/${summary.totalCards}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Quiz deck",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VocabItemRow(
    card: HangulCardContent,
    stage: MasteryStage,
    onClick: () -> Unit,
    onSpeakClick: () -> Unit
) {
    val colors = LocalHangulColors.current
    val statusColor = when (stage) {
        MasteryStage.UNTOUCHED -> null
        MasteryStage.NEEDS_WORK -> colors.masteryRed
        MasteryStage.LEARNING -> colors.masteryYellow
        MasteryStage.MASTERED -> colors.masteryGreen
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = statusColor?.copy(alpha = 0.09f) ?: MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (statusColor != null) 1.3.dp else 1.dp,
            color = statusColor?.copy(alpha = 0.55f) ?: MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vocab_item_${card.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (card.numberBadge != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = card.numberBadge,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = card.character,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (statusColor != null) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                    }
                }
                Text(
                    text = "${card.roughEnglish}  ·  ${card.nameKorean}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            FilledTonalIconButton(
                onClick = onSpeakClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("vocab_speak_${card.id}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Pronounce ${card.character}",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
