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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.ui.HangulUiState
import com.example.ui.components.AnimatedStrokeCanvas
import com.example.ui.components.MasteryChip
import com.example.ui.theme.LocalHangulColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartLibraryScreen(
    uiState: HangulUiState,
    onSpeak: (String, Boolean) -> Unit,
    onPracticeInBrush: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedDeck by remember { mutableStateOf<HangulDeck?>(null) }
    var selectedStage by remember { mutableStateOf<MasteryStage?>(null) }
    var query by remember { mutableStateOf("") }
    var inspectingCard by remember { mutableStateOf<HangulCardContent?>(null) }
    val baseMins = uiState.prefs.srsConfig.baseIntervalMinutes
    val context = LocalContext.current

    val deckAndSearchCards = remember(selectedDeck, query) {
        val base = if (selectedDeck != null) {
            HangulCatalog.cardsForDeck(selectedDeck!!)
        } else {
            HangulCatalog.alphabetCards
        }
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            base
        } else {
            base.filter {
                it.character.contains(trimmed) ||
                    it.roughEnglish.lowercase().contains(trimmed) ||
                    it.nameKorean.lowercase().contains(trimmed) ||
                    (it.exampleWord?.lowercase()?.contains(trimmed) == true)
            }
        }
    }

    val stageCounts = remember(deckAndSearchCards, uiState.progressMap, baseMins) {
        val counts = mutableMapOf(
            MasteryStage.MASTERED to 0,
            MasteryStage.LEARNING to 0,
            MasteryStage.NEEDS_WORK to 0,
            MasteryStage.UNTOUCHED to 0
        )
        deckAndSearchCards.forEach { card ->
            val stage = (uiState.progressMap[card.id] ?: CardSrsState(card.id)).masteryStage(baseMins)
            counts[stage] = (counts[stage] ?: 0) + 1
        }
        counts
    }

    val filteredCards = remember(deckAndSearchCards, selectedStage, uiState.progressMap, baseMins) {
        if (selectedStage == null) {
            deckAndSearchCards
        } else {
            deckAndSearchCards.filter { card ->
                val stage = (uiState.progressMap[card.id] ?: CardSrsState(card.id)).masteryStage(baseMins)
                stage == selectedStage
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .padding(top = 12.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "Hangul Chart",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${filteredCards.size} characters · Tap any glyph for animated strokes & audio",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search sound, Hangul, or word (e.g. 'han', 'g', '꽃')") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chart_search_input")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "filter_all") {
                    FilterChip(
                        selected = selectedDeck == null,
                        onClick = { selectedDeck = null },
                        label = { Text("All (${HangulCatalog.alphabetCards.size})") },
                        modifier = Modifier.testTag("chart_filter_all")
                    )
                }
                items(HangulDeck.alphabetDecks, key = { it.id }) { deck ->
                    FilterChip(
                        selected = selectedDeck == deck,
                        onClick = { selectedDeck = deck },
                        label = { Text(deck.title) },
                        modifier = Modifier.testTag("chart_filter_${deck.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Interactive Traffic-Light Mastery Legend & Filter Row (Green / Yellow / Red / Untouched)
            MasteryLegendFilterRow(
                stageCounts = stageCounts,
                selectedStage = selectedStage,
                onSelectStage = { stage ->
                    selectedStage = if (selectedStage == stage) null else stage
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 96.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filteredCards, key = { it.id }) { card ->
                    val progress = uiState.progressMap[card.id] ?: CardSrsState(card.id)
                    val stage = progress.masteryStage(uiState.prefs.srsConfig.baseIntervalMinutes)
                    HangulGlyphTile(
                        card = card,
                        stage = stage,
                        onClick = { inspectingCard = card }
                    )
                }
            }
        }
    }

    val currentCard = inspectingCard
    if (currentCard != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val progress = uiState.progressMap[currentCard.id] ?: CardSrsState(currentCard.id)
        val stage = progress.masteryStage(uiState.prefs.srsConfig.baseIntervalMinutes)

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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentCard.roughEnglish,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${currentCard.nameKorean} · ${currentCard.deck.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    MasteryChip(stage = stage)
                }

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedStrokeCanvas(
                    character = currentCard.character,
                    canvasMaxSize = 210.dp,
                    autoPlay = true,
                    showControls = true
                )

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
                        modifier = Modifier.testTag("inspector_audio_normal")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (uiState.ttsAvailable) "Listen" else "Install Korean voice",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.ttsAvailable) "Pronounce" else "Install KO Voice")
                    }
                    if (uiState.ttsAvailable) {
                        OutlinedButton(
                            onClick = { onSpeak(currentCard.ttsText, true) },
                            shape = CircleShape,
                            modifier = Modifier.testTag("inspector_audio_slow")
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
                            text = "Mnemonic: ${currentCard.mnemonic}",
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
                        onPracticeInBrush(currentCard.id)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("inspector_open_brush_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Draw,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Practice Tracing in Brush Studio")
                }
            }
        }
    }
}

@Composable
private fun MasteryLegendFilterRow(
    stageCounts: Map<MasteryStage, Int>,
    selectedStage: MasteryStage?,
    onSelectStage: (MasteryStage) -> Unit
) {
    val colors = LocalHangulColors.current
    val items = listOf(
        Triple(MasteryStage.MASTERED, "Mastered", colors.masteryGreen),
        Triple(MasteryStage.LEARNING, "Learning", colors.masteryYellow),
        Triple(MasteryStage.NEEDS_WORK, "Needs Work", colors.masteryRed),
        Triple(MasteryStage.UNTOUCHED, "Untouched", null)
    )

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items, key = { it.first.name }) { (stage, label, dotColor) ->
            val count = stageCounts[stage] ?: 0
            val isSelected = selectedStage == stage
            val borderColor = when {
                isSelected && dotColor != null -> dotColor
                isSelected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            val bgColor = when {
                isSelected && dotColor != null -> dotColor.copy(alpha = 0.18f)
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surface
            }

            Card(
                onClick = { onSelectStage(stage) },
                shape = CircleShape,
                colors = CardDefaults.cardColors(containerColor = bgColor),
                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                modifier = Modifier.testTag("chart_stage_${stage.name.lowercase()}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    if (dotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Text(
                        text = "$label · $count",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected && dotColor != null) {
                            dotColor
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HangulGlyphTile(
    card: HangulCardContent,
    stage: MasteryStage,
    onClick: () -> Unit
) {
    val colors = LocalHangulColors.current
    val statusColor = when (stage) {
        MasteryStage.UNTOUCHED -> null
        MasteryStage.NEEDS_WORK -> colors.masteryRed
        MasteryStage.LEARNING -> colors.masteryYellow
        MasteryStage.MASTERED -> colors.masteryGreen
    }

    val containerColor = statusColor?.copy(alpha = 0.14f) ?: MaterialTheme.colorScheme.surface
    val borderColor = statusColor?.copy(alpha = 0.72f) ?: MaterialTheme.colorScheme.outlineVariant
    val borderWidth = if (statusColor != null) 1.5.dp else 1.dp

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(borderWidth, borderColor),
        modifier = Modifier.testTag("glyph_tile_${card.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            if (statusColor != null) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                        .align(Alignment.TopEnd)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = card.character,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = card.roughEnglish,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor ?: MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
