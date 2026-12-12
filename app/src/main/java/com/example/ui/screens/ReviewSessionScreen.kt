package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.KoreanPronouncer
import com.example.domain.model.DeckCategory
import com.example.domain.model.HangulCardContent
import com.example.domain.model.ReviewRating
import com.example.domain.srs.HourlySrsScheduler
import com.example.ui.ReviewSessionState
import com.example.ui.components.AnimatedStrokeCanvas
import com.example.ui.components.FingerTracingCanvas
import com.example.ui.theme.LocalHangulColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReviewSessionScreen(
    session: ReviewSessionState,
    intervalPreviews: Map<ReviewRating, String>,
    showStrokeByDefault: Boolean,
    studyRemindersEnabled: Boolean = true,
    nowMillis: Long = System.currentTimeMillis(),
    ttsAvailable: Boolean,
    ttsAudioNotice: String? = null,
    onReveal: () -> Unit,
    onToggleHint: () -> Unit,
    onRate: (ReviewRating) -> Unit,
    onSpeak: (text: String, slow: Boolean) -> Unit,
    onRestartPractice: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onExit() }

    val hangulColors = LocalHangulColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Session Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onExit,
                modifier = Modifier.testTag("exit_review_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Exit review session"
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                val topTitle = session.deckFilter?.title ?: when (session.categoryFilter) {
                    DeckCategory.ALPHABET -> "All Hangul Decks"
                    DeckCategory.NUMBERS_AND_PHRASES -> "Numbers & Phrases"
                }
                Text(
                    text = topTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val label = if (session.practiceAhead) "Practice Ahead Mode" else "Hourly SRS Queue"
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (session.comboCount >= 2) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = hangulColors.sealRed.copy(alpha = 0.16f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = "Combo streak",
                            tint = hangulColors.sealRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${session.comboCount}x",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = hangulColors.sealRed
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "+${session.sessionXpEarned} XP",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Progress Bar
        val progress = if (session.queue.isEmpty()) {
            1f
        } else {
            (session.currentIndex.toFloat() / session.queue.size.toFloat()).coerceIn(0f, 1f)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 20.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (session.isComplete || session.currentCard == null) {
            SessionSummaryCard(
                reviewed = session.sessionReviewed,
                correct = session.sessionCorrect,
                xpEarned = session.sessionXpEarned,
                nextSessionDueAtMillis = session.nextSessionDueAtMillis,
                nowMillis = nowMillis,
                studyRemindersEnabled = studyRemindersEnabled,
                onPracticeAgain = onRestartPractice,
                onFinish = onExit,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 620.dp)
                    .padding(20.dp)
            )
        } else {
            val card = session.currentCard!!
            if (!session.isRevealed) {
                FlashcardFrontView(
                    card = card,
                    cardNumber = session.currentIndex + 1,
                    totalCards = session.queue.size,
                    hintVisible = session.hintVisible,
                    ttsAvailable = ttsAvailable,
                    ttsAudioNotice = ttsAudioNotice,
                    onToggleHint = onToggleHint,
                    onSpeak = { onSpeak(card.ttsText, false) },
                    onReveal = onReveal,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                )
            } else {
                FlashcardBackView(
                    card = card,
                    intervalPreviews = intervalPreviews,
                    showStrokeByDefault = showStrokeByDefault,
                    ttsAvailable = ttsAvailable,
                    ttsAudioNotice = ttsAudioNotice,
                    onSpeak = onSpeak,
                    onRate = onRate,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                )
            }
        }
    }
}

@Composable
private fun FlashcardFrontView(
    card: HangulCardContent,
    cardNumber: Int,
    totalCards: Int,
    hintVisible: Boolean,
    ttsAvailable: Boolean,
    ttsAudioNotice: String?,
    onToggleHint: () -> Unit,
    onSpeak: () -> Unit,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .clickable(onClick = onReveal)
                .testTag("flashcard_front_surface")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                // Top metadata strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = card.deck.koreanSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Text(
                        text = "$cardNumber / $totalCards",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Centered Hero Hangul Glyph / Phrase
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val heroSize = when {
                        card.character.length <= 1 -> 112.sp
                        card.character.length <= 2 -> 72.sp
                        card.character.length <= 4 -> 52.sp
                        card.character.length <= 6 -> 40.sp
                        else -> 32.sp
                    }
                    Text(
                        text = card.character,
                        fontSize = heroSize,
                        lineHeight = heroSize * 1.2f,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (card.deck.isAlphabet) {
                            "What is the rough English sound?"
                        } else {
                            "What does this mean & how does it sound?"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    AnimatedVisibility(visible = hintVisible) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.padding(top = 14.dp)
                        ) {
                            val hintText = if (card.components.isNotEmpty()) {
                                "Built from: ${card.components.joinToString(" + ")}"
                            } else {
                                card.mnemonic
                            }
                            Text(
                                text = hintText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Bottom quick audio & hint buttons inside card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!ttsAudioNotice.isNullOrBlank()) {
                        Text(
                            text = ttsAudioNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onToggleHint,
                            shape = CircleShape,
                            modifier = Modifier.testTag("toggle_hint_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lightbulb,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (hintVisible) "Hide Hint" else "Hint")
                        }

                        Spacer(modifier = Modifier.width(10.dp))
                        FilledTonalButton(
                            onClick = {
                                if (ttsAvailable) {
                                    onSpeak()
                                } else {
                                    KoreanPronouncer.openInstallKoreanVoiceData(context)
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.testTag("front_audio_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (ttsAvailable) "Listen to pronunciation" else "Install Korean voice",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (ttsAvailable) "Listen" else "Install KO Voice")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onReveal,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("reveal_answer_button")
        ) {
            Text(
                text = if (card.deck.isAlphabet) "Reveal Sound & Strokes" else "Reveal Meaning & Audio",
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun FlashcardBackView(
    card: HangulCardContent,
    intervalPreviews: Map<ReviewRating, String>,
    showStrokeByDefault: Boolean,
    ttsAvailable: Boolean,
    ttsAudioNotice: String?,
    onSpeak: (String, Boolean) -> Unit,
    onRate: (ReviewRating) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var traceMode by remember(card.id) { mutableStateOf(false) }

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Answer & Rough English Translation Hero Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    if (card.deck.isAlphabet) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Text(
                                    text = card.character,
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ROUGH ENGLISH SOUND",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = card.roughEnglish,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = card.nameKorean,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = card.character,
                                        fontSize = if (card.character.length <= 4) 34.sp else 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (card.numberBadge != null) {
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary
                                        ) {
                                            Text(
                                                text = card.numberBadge,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "MEANING & PRONUNCIATION",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = card.roughEnglish,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = card.nameKorean,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Audio Controls Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (ttsAvailable) {
                                    onSpeak(card.ttsText, false)
                                } else {
                                    KoreanPronouncer.openInstallKoreanVoiceData(context)
                                }
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("back_audio_normal")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (ttsAvailable) "Pronounce normal speed" else "Install Korean voice",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (ttsAvailable) "Pronounce" else "Install KO Voice")
                        }

                        if (ttsAvailable) {
                            OutlinedButton(
                                onClick = { onSpeak(card.ttsText, true) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("back_audio_slow")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SlowMotionVideo,
                                    contentDescription = "Pronounce slowly",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Slow")
                            }
                        }
                    }

                    if (!ttsAudioNotice.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = ttsAudioNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = card.phoneticCue,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (card.finalSoundNote != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = card.finalSoundNote,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tip: ${card.mnemonic}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (card.exampleWord != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Example: ${card.exampleWord}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Interactive Animated Stroke Order & Finger-Tracing Panel (single-glyph Hangul cards)
            if (card.deck.isAlphabet) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ModeToggleChip(
                                label = "Stroke Order",
                                selected = !traceMode,
                                icon = Icons.Default.Brush,
                                onClick = { traceMode = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("card_mode_animate")
                            )
                            ModeToggleChip(
                                label = "Trace Practice",
                                selected = traceMode,
                                icon = Icons.Default.Draw,
                                onClick = { traceMode = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("card_mode_trace")
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (!traceMode) {
                            AnimatedStrokeCanvas(
                                character = card.character,
                                canvasMaxSize = 196.dp,
                                autoPlay = showStrokeByDefault,
                                showControls = true
                            )
                        } else {
                            FingerTracingCanvas(
                                character = card.character,
                                canvasMaxSize = 216.dp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        // Pinned Anki 4-Button Hourly Rating Bar
        Surface(
            tonalElevation = 4.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn() + slideInVertically { it / 2 }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val colors = LocalHangulColors.current
                    val ratingColors = mapOf(
                        ReviewRating.AGAIN to colors.ratingAgain,
                        ReviewRating.HARD to colors.ratingHard,
                        ReviewRating.GOOD to colors.ratingGood,
                        ReviewRating.EASY to colors.ratingEasy
                    )
                    ReviewRating.entries.forEach { rating ->
                        val accent = ratingColors[rating] ?: MaterialTheme.colorScheme.primary
                        val intervalText = intervalPreviews[rating] ?: "1h"
                        RatingActionButton(
                            label = rating.label,
                            intervalText = intervalText,
                            accentColor = accent,
                            onClick = { onRate(rating) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rate_${rating.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeToggleChip(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun RatingActionButton(
    label: String,
    intervalText: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier.height(58.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = intervalText,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun SessionSummaryCard(
    reviewed: Int,
    correct: Int,
    xpEarned: Int,
    nextSessionDueAtMillis: Long?,
    nowMillis: Long,
    studyRemindersEnabled: Boolean,
    onPracticeAgain: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sealRed = LocalHangulColors.current.sealRed
    val accuracy = if (reviewed > 0) ((correct * 100) / reviewed) else 100
    val nextTimeLabel = remember(nextSessionDueAtMillis, nowMillis, studyRemindersEnabled) {
        if (nextSessionDueAtMillis != null && nextSessionDueAtMillis > nowMillis) {
            val countdown = HourlySrsScheduler.formatCountdown(nextSessionDueAtMillis - nowMillis)
            val clockTime = SimpleDateFormat("h:mm a", Locale.getDefault())
                .format(Date(nextSessionDueAtMillis))
            if (studyRemindersEnabled) {
                "Next session $countdown (around $clockTime) — reminder set!"
            } else {
                "Next session $countdown (around $clockTime)."
            }
        } else {
            "Your spaced-repetition intervals have been updated."
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(92.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(sealRed.copy(alpha = 0.14f))
                .border(2.5.dp, sealRed, RoundedCornerShape(22.dp))
        ) {
            Text(
                text = "완성",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = sealRed
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Session Complete",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = nextTimeLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryStatPill("Reviewed", "$reviewed", Modifier.weight(1f))
            SummaryStatPill("Accuracy", "$accuracy%", Modifier.weight(1f))
            SummaryStatPill("Earned", "+$xpEarned XP", Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onFinish,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("session_done_button")
        ) {
            Text("Back to Study Hub", style = MaterialTheme.typography.titleMedium)
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onPracticeAgain,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("session_practice_more_button")
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Review Another Round")
        }
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
