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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.HangulDeck
import com.example.domain.srs.HourlySrsScheduler
import com.example.ui.DeckSummary
import com.example.ui.HangulUiState
import com.example.ui.components.CeladonHeroBanner
import com.example.ui.theme.LocalHangulColors

@Composable
fun StudyHomeScreen(
    uiState: HangulUiState,
    onStartReviewAll: (practiceAhead: Boolean) -> Unit,
    onStartDeckReview: (HangulDeck, practiceAhead: Boolean) -> Unit,
    onOpenSrsSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val baseIntervalText = HourlySrsScheduler.formatDurationMinutes(
        uiState.prefs.srsConfig.baseIntervalMinutes.toDouble()
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "hero_banner") {
                CeladonHeroBanner(
                    rank = uiState.rank,
                    totalXp = uiState.prefs.totalXp,
                    streakDays = uiState.prefs.currentStreak,
                    todayReviews = uiState.todayReviews,
                    dailyGoal = uiState.prefs.srsConfig.dailyReviewGoal
                )
            }

            item(key = "quick_study_card") {
                QuickStudySessionCard(
                    totalDueNow = uiState.totalDueNow,
                    totalReviewsDue = uiState.totalReviewsDue,
                    totalNewAvailableToday = uiState.totalNewAvailableToday,
                    todayReviews = uiState.todayReviews,
                    dailyGoal = uiState.prefs.srsConfig.dailyReviewGoal,
                    totalMastered = uiState.totalMastered,
                    totalCards = uiState.totalCards,
                    baseIntervalText = baseIntervalText,
                    nextDueMillis = uiState.nextGlobalDueMillis,
                    nowMillis = uiState.nowMillis,
                    onStartReview = onStartReviewAll,
                    onCustomizeInterval = onOpenSrsSettings
                )
            }

            item(key = "decks_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hangul Decks",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${uiState.totalMastered}/${uiState.totalCards} mastered",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(uiState.deckSummaries, key = { it.deck.id }) { summary ->
                DeckSummaryCard(
                    summary = summary,
                    nowMillis = uiState.nowMillis,
                    onClick = {
                        val hasScheduled = summary.reviewsDueCount > 0 ||
                            (summary.untouchedCount > 0 && uiState.totalNewAvailableToday > 0)
                        onStartDeckReview(summary.deck, !hasScheduled)
                    }
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun QuickStudySessionCard(
    totalDueNow: Int,
    totalReviewsDue: Int,
    totalNewAvailableToday: Int,
    todayReviews: Int,
    dailyGoal: Int,
    totalMastered: Int,
    totalCards: Int,
    baseIntervalText: String,
    nextDueMillis: Long?,
    nowMillis: Long,
    onStartReview: (Boolean) -> Unit,
    onCustomizeInterval: () -> Unit
) {
    val colors = LocalHangulColors.current
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (totalDueNow > 0) {
                            "$totalDueNow Cards Ready"
                        } else if (todayReviews >= dailyGoal) {
                            "Daily Goal Met ($todayReviews/$dailyGoal)"
                        } else {
                            "Queue Cleared"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val subtitle = if (totalDueNow > 0) {
                        "$totalReviewsDue due · $totalNewAvailableToday new today (goal: $dailyGoal)"
                    } else if (nextDueMillis != null) {
                        "Next hourly review ${HourlySrsScheduler.formatCountdown(nextDueMillis - nowMillis)}"
                    } else {
                        "All $totalCards Hangul cards scheduled"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    onClick = onCustomizeInterval,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("base_interval_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Customize SRS interval",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Base $baseIntervalText",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onStartReview(totalDueNow == 0) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("start_study_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (totalDueNow > 0) "Start SRS Review" else "Study Extra Cards",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (totalDueNow == 0 && totalMastered < totalCards) {
                    FilledTonalButton(
                        onClick = onCustomizeInterval,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("shorten_interval_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = colors.sealRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Intervals")
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckSummaryCard(
    summary: DeckSummary,
    nowMillis: Long,
    onClick: () -> Unit
) {
    val hasReviewsDue = summary.reviewsDueCount > 0
    val hasNew = summary.untouchedCount > 0
    val colors = LocalHangulColors.current

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasReviewsDue) {
                colors.sealRed.copy(alpha = 0.4f)
            } else if (hasNew) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("deck_card_${summary.deck.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Hangul Brush Emblem Tile
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
            ) {
                Text(
                    text = summary.deck.badgeChar,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = summary.deck.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val (badgeBg, badgeFg, badgeText) = when {
                        hasReviewsDue -> Triple(
                            colors.sealRed.copy(alpha = 0.14f),
                            colors.sealRed,
                            "${summary.reviewsDueCount} due"
                        )
                        hasNew -> Triple(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.onPrimaryContainer,
                            "${summary.untouchedCount} new"
                        )
                        summary.nextDueMillis != null -> Triple(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            HourlySrsScheduler.formatCountdown(summary.nextDueMillis - nowMillis)
                        )
                        else -> Triple(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            "Done"
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "${summary.deck.koreanSubtitle} · ${summary.deck.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(10.dp))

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
                        contentDescription = "Open deck",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
