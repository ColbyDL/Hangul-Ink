package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.StrokePath
import com.example.domain.strokes.HangulStrokeEngine
import com.example.ui.theme.LocalHangulColors
import kotlinx.coroutines.delay

@Composable
fun AnimatedStrokeCanvas(
    character: String,
    modifier: Modifier = Modifier,
    canvasMaxSize: Dp = 210.dp,
    autoPlay: Boolean = true,
    showControls: Boolean = true
) {
    val strokes = remember(character) { HangulStrokeEngine.strokesFor(character) }
    val hangulColors = LocalHangulColors.current
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    var isPlaying by remember(character) { mutableStateOf(autoPlay) }
    var replayTrigger by remember(character) { mutableIntStateOf(0) }
    var slowMode by remember { mutableStateOf(false) }
    var activeStrokeIndex by remember(character) { mutableIntStateOf(0) }
    val strokeProgress = remember(character) { Animatable(0f) }

    LaunchedEffect(character, isPlaying, replayTrigger, slowMode) {
        if (strokes.isEmpty()) return@LaunchedEffect
        if (!isPlaying) return@LaunchedEffect

        val durationPerStroke = if (slowMode) 900 else 560
        while (isPlaying) {
            for (idx in strokes.indices) {
                activeStrokeIndex = idx
                strokeProgress.snapTo(0f)
                strokeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationPerStroke, easing = LinearEasing)
                )
                delay(if (slowMode) 260L else 160L)
            }
            activeStrokeIndex = strokes.size
            delay(1100L)
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(canvasMaxSize)
                .clip(RoundedCornerShape(20.dp))
                .background(surfaceColor)
                .border(1.5.dp, outlineColor, RoundedCornerShape(20.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCalligraphyGrid(hangulColors.gridLine)

                // Draw faint ghost blueprint for all strokes
                strokes.forEach { stroke ->
                    drawStrokePath(
                        stroke = stroke,
                        fraction = 1f,
                        color = hangulColors.strokeGuide.copy(alpha = 0.7f),
                        strokeWidth = size.minDimension * 0.075f
                    )
                }

                // Draw completed strokes in Sumi ink
                val completedCount = activeStrokeIndex.coerceAtMost(strokes.size)
                for (i in 0 until completedCount) {
                    drawStrokePath(
                        stroke = strokes[i],
                        fraction = 1f,
                        color = hangulColors.strokeInk,
                        strokeWidth = size.minDimension * 0.082f
                    )
                }

                // Draw currently animating stroke in vibrant Celadon brush accent
                if (activeStrokeIndex in strokes.indices) {
                    val currentStroke = strokes[activeStrokeIndex]
                    val tip = drawStrokePath(
                        stroke = currentStroke,
                        fraction = strokeProgress.value,
                        color = hangulColors.strokeActive,
                        strokeWidth = size.minDimension * 0.088f
                    )
                    if (tip != null) {
                        drawCircle(
                            color = hangulColors.sealRed,
                            radius = size.minDimension * 0.036f,
                            center = tip
                        )
                        drawCircle(
                            color = Color.White,
                            radius = size.minDimension * 0.015f,
                            center = tip
                        )
                    }
                }

                // Draw start dot indicators for stroke sequence
                strokes.forEachIndexed { idx, stroke ->
                    val startPt = stroke.points.firstOrNull() ?: return@forEachIndexed
                    val offset = Offset(startPt.x * size.width, startPt.y * size.height)
                    val dotColor = when {
                        idx == activeStrokeIndex -> hangulColors.sealRed
                        idx < activeStrokeIndex -> hangulColors.strokeActive.copy(alpha = 0.65f)
                        else -> hangulColors.strokeGuide
                    }
                    drawCircle(
                        color = dotColor,
                        radius = size.minDimension * 0.022f,
                        center = offset
                    )
                }
            }

            // Stroke count seal pill in top-right corner
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                val displayIdx = (activeStrokeIndex + 1).coerceAtMost(strokes.size.coerceAtLeast(1))
                Text(
                    text = "$displayIdx / ${strokes.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        if (showControls) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("stroke_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause stroke animation" else "Play stroke animation"
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        isPlaying = true
                        activeStrokeIndex = 0
                        replayTrigger++
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("stroke_replay_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Replay,
                        contentDescription = "Replay stroke order"
                    )
                }

                Surface(
                    onClick = { slowMode = !slowMode },
                    shape = CircleShape,
                    color = if (slowMode) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.testTag("stroke_speed_toggle")
                ) {
                    Text(
                        text = if (slowMode) "0.6x Slow" else "1.0x Normal",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (slowMode) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FingerTracingCanvas(
    character: String,
    modifier: Modifier = Modifier,
    canvasMaxSize: Dp = 240.dp
) {
    val targetStrokes = remember(character) { HangulStrokeEngine.strokesFor(character) }
    val hangulColors = LocalHangulColors.current
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    val userStrokes = remember(character) { mutableStateListOf<List<Offset>>() }
    var currentStrokePoints by remember(character) { mutableStateOf<List<Offset>>(emptyList()) }
    var showGuide by remember { mutableStateOf(true) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(canvasMaxSize)
                .clip(RoundedCornerShape(22.dp))
                .background(surfaceColor)
                .border(1.5.dp, outlineColor, RoundedCornerShape(22.dp))
                .testTag("finger_tracing_canvas")
                .pointerInput(character) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            currentStrokePoints = listOf(startOffset)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentStrokePoints = currentStrokePoints + change.position
                        },
                        onDragEnd = {
                            if (currentStrokePoints.size >= 2) {
                                userStrokes.add(currentStrokePoints)
                            }
                            currentStrokePoints = emptyList()
                        },
                        onDragCancel = {
                            currentStrokePoints = emptyList()
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCalligraphyGrid(hangulColors.gridLine)

                if (showGuide) {
                    targetStrokes.forEachIndexed { idx, stroke ->
                        val isNextHint = idx == userStrokes.size
                        drawStrokePath(
                            stroke = stroke,
                            fraction = 1f,
                            color = if (isNextHint) {
                                hangulColors.strokeActive.copy(alpha = 0.28f)
                            } else {
                                hangulColors.strokeGuide.copy(alpha = 0.55f)
                            },
                            strokeWidth = size.minDimension * 0.08f
                        )
                        val startPt = stroke.points.firstOrNull()
                        if (startPt != null && isNextHint) {
                            drawCircle(
                                color = hangulColors.sealRed.copy(alpha = 0.85f),
                                radius = size.minDimension * 0.028f,
                                center = Offset(startPt.x * size.width, startPt.y * size.height)
                            )
                        }
                    }
                }

                // Draw completed user ink strokes
                val brushWidth = size.minDimension * 0.072f
                userStrokes.forEach { pts ->
                    drawUserPoints(pts, hangulColors.strokeInk, brushWidth)
                }
                if (currentStrokePoints.size >= 2) {
                    drawUserPoints(currentStrokePoints, hangulColors.strokeActive, brushWidth)
                }
            }

            // Stroke progress badge
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                val matched = userStrokes.size == targetStrokes.size && targetStrokes.isNotEmpty()
                Text(
                    text = if (matched) {
                        "✓ ${userStrokes.size}/${targetStrokes.size} strokes"
                    } else {
                        "Strokes ${userStrokes.size}/${targetStrokes.size}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (matched) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = { showGuide = !showGuide },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("trace_guide_toggle")
            ) {
                Icon(
                    imageVector = if (showGuide) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = if (showGuide) "Hide stroke guide" else "Show stroke guide"
                )
            }

            FilledTonalIconButton(
                onClick = {
                    if (userStrokes.isNotEmpty()) {
                        userStrokes.removeAt(userStrokes.lastIndex)
                    }
                },
                enabled = userStrokes.isNotEmpty(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("trace_undo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo last stroke"
                )
            }

            FilledTonalIconButton(
                onClick = {
                    userStrokes.clear()
                    currentStrokePoints = emptyList()
                },
                enabled = userStrokes.isNotEmpty(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("trace_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Clear tracing canvas"
                )
            }
        }
    }
}

private fun DrawScope.drawCalligraphyGrid(gridColor: Color) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
    val midX = size.width / 2f
    val midY = size.height / 2f

    // Center crosshairs
    drawLine(
        color = gridColor,
        start = Offset(midX, 0f),
        end = Offset(midX, size.height),
        strokeWidth = 1.5f,
        pathEffect = dash
    )
    drawLine(
        color = gridColor,
        start = Offset(0f, midY),
        end = Offset(size.width, midY),
        strokeWidth = 1.5f,
        pathEffect = dash
    )
    // Subtle outer guide frame
    val inset = size.minDimension * 0.08f
    drawRect(
        color = gridColor.copy(alpha = 0.55f),
        topLeft = Offset(inset, inset),
        size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
        style = Stroke(width = 1.2f, pathEffect = dash)
    )
}

private fun DrawScope.drawStrokePath(
    stroke: StrokePath,
    fraction: Float,
    color: Color,
    strokeWidth: Float
): Offset? {
    val pts = stroke.points
    if (pts.size < 2 || fraction <= 0f) return null

    val scaledCount = ((pts.size - 1) * fraction.coerceIn(0f, 1f))
    val fullSegments = scaledCount.toInt()
    val remainder = scaledCount - fullSegments

    val path = Path()
    val first = Offset(pts[0].x * size.width, pts[0].y * size.height)
    path.moveTo(first.x, first.y)
    var lastPoint = first

    for (i in 1..fullSegments.coerceAtMost(pts.lastIndex)) {
        val next = Offset(pts[i].x * size.width, pts[i].y * size.height)
        path.lineTo(next.x, next.y)
        lastPoint = next
    }

    if (fullSegments < pts.lastIndex && remainder > 0f) {
        val a = pts[fullSegments]
        val b = pts[fullSegments + 1]
        val interp = Offset(
            x = (a.x + (b.x - a.x) * remainder) * size.width,
            y = (a.y + (b.y - a.y) * remainder) * size.height
        )
        path.lineTo(interp.x, interp.y)
        lastPoint = interp
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
    return lastPoint
}

private fun DrawScope.drawUserPoints(points: List<Offset>, color: Color, width: Float) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            quadraticTo(prev.x, prev.y, (prev.x + curr.x) / 2f, (prev.y + curr.y) / 2f)
        }
        lineTo(points.last().x, points.last().y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
