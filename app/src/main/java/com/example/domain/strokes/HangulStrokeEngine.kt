package com.example.domain.strokes

import com.example.domain.model.StrokePath
import com.example.domain.model.StrokePoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates authentic Korean stroke-order paths in normalized [0f..1f] coordinates
 * for every individual Jamo AND algorithmically composes multi-part Hangul syllable
 * blocks (Initial + Medial + optional Final / Double Batchim) into proper 2D square grids.
 */
object HangulStrokeEngine {

    private data class RectBox(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, steps: Int = 10): StrokePath {
        val pts = (0..steps).map { i ->
            val t = i.toFloat() / steps
            StrokePoint(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t)
        }
        return StrokePath(pts)
    }

    private fun polyline(vararg coords: Pair<Float, Float>): StrokePath {
        val pts = mutableListOf<StrokePoint>()
        for (i in 0 until coords.size - 1) {
            val (x1, y1) = coords[i]
            val (x2, y2) = coords[i + 1]
            val steps = 10
            val start = if (i == 0) 0 else 1
            for (s in start..steps) {
                val t = s.toFloat() / steps
                pts.add(StrokePoint(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t))
            }
        }
        return StrokePath(pts)
    }

    private fun circle(cx: Float, cy: Float, rx: Float, ry: Float, steps: Int = 28): StrokePath {
        // Traditional counterclockwise starting from top (12 o'clock)
        val pts = (0..steps).map { i ->
            val angle = -PI / 2.0 - (2.0 * PI * i / steps)
            StrokePoint(
                x = cx + (rx * cos(angle)).toFloat(),
                y = cy + (ry * sin(angle)).toFloat()
            )
        }
        return StrokePath(pts)
    }

    private fun mapToBox(strokes: List<StrokePath>, box: RectBox): List<StrokePath> {
        return strokes.map { stroke ->
            StrokePath(
                stroke.points.map { p ->
                    StrokePoint(
                        x = box.left + p.x * box.width,
                        y = box.top + p.y * box.height
                    )
                }
            )
        }
    }

    private fun pairSideBySide(jamo: Char): List<StrokePath> {
        val single = singleJamoStrokes(jamo)
        return mapToBox(single, RectBox(0.04f, 0.08f, 0.48f, 0.92f)) +
            mapToBox(single, RectBox(0.52f, 0.08f, 0.96f, 0.92f))
    }

    private fun singleJamoStrokes(ch: Char): List<StrokePath> = when (ch) {
        // Basic Consonants (14)
        'ㄱ' -> listOf(
            polyline(0.18f to 0.22f, 0.82f to 0.22f, 0.82f to 0.82f)
        )
        'ㄴ' -> listOf(
            polyline(0.22f to 0.18f, 0.22f to 0.80f, 0.84f to 0.80f)
        )
        'ㄷ' -> listOf(
            line(0.20f, 0.20f, 0.80f, 0.20f),
            polyline(0.22f to 0.20f, 0.22f to 0.80f, 0.82f to 0.80f)
        )
        'ㄹ' -> listOf(
            polyline(0.20f to 0.18f, 0.80f to 0.18f, 0.80f to 0.48f),
            line(0.20f, 0.48f, 0.80f, 0.48f),
            polyline(0.20f to 0.48f, 0.20f to 0.82f, 0.82f to 0.82f)
        )
        'ㅁ' -> listOf(
            line(0.22f, 0.20f, 0.22f, 0.80f),
            polyline(0.22f to 0.20f, 0.78f to 0.20f, 0.78f to 0.80f),
            line(0.22f, 0.80f, 0.78f, 0.80f)
        )
        'ㅂ' -> listOf(
            line(0.22f, 0.16f, 0.22f, 0.82f),
            line(0.78f, 0.16f, 0.78f, 0.82f),
            line(0.22f, 0.50f, 0.78f, 0.50f),
            line(0.22f, 0.82f, 0.78f, 0.82f)
        )
        'ㅅ' -> listOf(
            polyline(0.52f to 0.16f, 0.42f to 0.52f, 0.18f to 0.84f),
            polyline(0.46f to 0.44f, 0.66f to 0.66f, 0.84f to 0.84f)
        )
        'ㅇ' -> listOf(
            circle(0.50f, 0.50f, 0.30f, 0.30f)
        )
        'ㅈ' -> listOf(
            polyline(0.18f to 0.22f, 0.82f to 0.22f, 0.50f to 0.52f, 0.18f to 0.84f),
            polyline(0.52f to 0.48f, 0.70f to 0.68f, 0.84f to 0.84f)
        )
        'ㅊ' -> listOf(
            line(0.38f, 0.14f, 0.62f, 0.14f),
            polyline(0.18f to 0.30f, 0.82f to 0.30f, 0.50f to 0.58f, 0.18f to 0.86f),
            polyline(0.52f to 0.54f, 0.70f to 0.72f, 0.84f to 0.86f)
        )
        'ㅋ' -> listOf(
            polyline(0.18f to 0.20f, 0.82f to 0.20f, 0.82f to 0.82f),
            line(0.22f, 0.50f, 0.80f, 0.50f)
        )
        'ㅌ' -> listOf(
            line(0.20f, 0.20f, 0.80f, 0.20f),
            line(0.22f, 0.50f, 0.76f, 0.50f),
            polyline(0.22f to 0.20f, 0.22f to 0.80f, 0.82f to 0.80f)
        )
        'ㅍ' -> listOf(
            line(0.18f, 0.22f, 0.82f, 0.22f),
            line(0.36f, 0.22f, 0.36f, 0.78f),
            line(0.64f, 0.22f, 0.64f, 0.78f),
            line(0.18f, 0.78f, 0.82f, 0.78f)
        )
        'ㅎ' -> listOf(
            line(0.38f, 0.14f, 0.62f, 0.14f),
            line(0.16f, 0.30f, 0.84f, 0.30f),
            circle(0.50f, 0.64f, 0.24f, 0.22f)
        )

        // Double Consonants (5)
        'ㄲ' -> pairSideBySide('ㄱ')
        'ㄸ' -> pairSideBySide('ㄷ')
        'ㅃ' -> pairSideBySide('ㅂ')
        'ㅆ' -> pairSideBySide('ㅅ')
        'ㅉ' -> pairSideBySide('ㅈ')

        // Basic Vowels (10)
        'ㅏ' -> listOf(
            line(0.42f, 0.12f, 0.42f, 0.88f),
            line(0.42f, 0.50f, 0.78f, 0.50f)
        )
        'ㅑ' -> listOf(
            line(0.40f, 0.12f, 0.40f, 0.88f),
            line(0.40f, 0.38f, 0.78f, 0.38f),
            line(0.40f, 0.62f, 0.78f, 0.62f)
        )
        'ㅓ' -> listOf(
            line(0.22f, 0.50f, 0.58f, 0.50f),
            line(0.58f, 0.12f, 0.58f, 0.88f)
        )
        'ㅕ' -> listOf(
            line(0.22f, 0.38f, 0.60f, 0.38f),
            line(0.22f, 0.62f, 0.60f, 0.62f),
            line(0.60f, 0.12f, 0.60f, 0.88f)
        )
        'ㅗ' -> listOf(
            line(0.50f, 0.22f, 0.50f, 0.66f),
            line(0.12f, 0.66f, 0.88f, 0.66f)
        )
        'ㅛ' -> listOf(
            line(0.36f, 0.22f, 0.36f, 0.66f),
            line(0.64f, 0.22f, 0.64f, 0.66f),
            line(0.12f, 0.66f, 0.88f, 0.66f)
        )
        'ㅜ' -> listOf(
            line(0.12f, 0.34f, 0.88f, 0.34f),
            line(0.50f, 0.34f, 0.50f, 0.80f)
        )
        'ㅠ' -> listOf(
            line(0.12f, 0.34f, 0.88f, 0.34f),
            line(0.36f, 0.34f, 0.36f, 0.80f),
            line(0.64f, 0.34f, 0.64f, 0.80f)
        )
        'ㅡ' -> listOf(
            line(0.12f, 0.50f, 0.88f, 0.50f)
        )
        'ㅣ' -> listOf(
            line(0.50f, 0.12f, 0.50f, 0.88f)
        )

        // Compound Vowels (11)
        'ㅐ' -> listOf(
            line(0.30f, 0.12f, 0.30f, 0.88f),
            line(0.30f, 0.50f, 0.66f, 0.50f),
            line(0.66f, 0.12f, 0.66f, 0.88f)
        )
        'ㅒ' -> listOf(
            line(0.28f, 0.12f, 0.28f, 0.88f),
            line(0.28f, 0.38f, 0.68f, 0.38f),
            line(0.28f, 0.62f, 0.68f, 0.62f),
            line(0.68f, 0.12f, 0.68f, 0.88f)
        )
        'ㅔ' -> listOf(
            line(0.18f, 0.50f, 0.48f, 0.50f),
            line(0.48f, 0.12f, 0.48f, 0.88f),
            line(0.76f, 0.12f, 0.76f, 0.88f)
        )
        'ㅖ' -> listOf(
            line(0.16f, 0.38f, 0.48f, 0.38f),
            line(0.16f, 0.62f, 0.48f, 0.62f),
            line(0.48f, 0.12f, 0.48f, 0.88f),
            line(0.76f, 0.12f, 0.76f, 0.88f)
        )
        'ㅘ' -> listOf(
            line(0.36f, 0.32f, 0.36f, 0.68f),
            line(0.10f, 0.68f, 0.62f, 0.68f),
            line(0.70f, 0.12f, 0.70f, 0.88f),
            line(0.70f, 0.50f, 0.90f, 0.50f)
        )
        'ㅙ' -> listOf(
            line(0.32f, 0.32f, 0.32f, 0.68f),
            line(0.08f, 0.68f, 0.54f, 0.68f),
            line(0.62f, 0.12f, 0.62f, 0.88f),
            line(0.62f, 0.50f, 0.86f, 0.50f),
            line(0.86f, 0.12f, 0.86f, 0.88f)
        )
        'ㅚ' -> listOf(
            line(0.38f, 0.32f, 0.38f, 0.68f),
            line(0.10f, 0.68f, 0.66f, 0.68f),
            line(0.78f, 0.12f, 0.78f, 0.88f)
        )
        'ㅝ' -> listOf(
            line(0.10f, 0.34f, 0.64f, 0.34f),
            line(0.36f, 0.34f, 0.36f, 0.76f),
            line(0.50f, 0.54f, 0.76f, 0.54f),
            line(0.76f, 0.12f, 0.76f, 0.88f)
        )
        'ㅞ' -> listOf(
            line(0.08f, 0.34f, 0.56f, 0.34f),
            line(0.32f, 0.34f, 0.32f, 0.76f),
            line(0.46f, 0.54f, 0.68f, 0.54f),
            line(0.68f, 0.12f, 0.68f, 0.88f),
            line(0.86f, 0.12f, 0.86f, 0.88f)
        )
        'ㅟ' -> listOf(
            line(0.10f, 0.34f, 0.66f, 0.34f),
            line(0.38f, 0.34f, 0.38f, 0.78f),
            line(0.78f, 0.12f, 0.78f, 0.88f)
        )
        'ㅢ' -> listOf(
            line(0.10f, 0.62f, 0.66f, 0.62f),
            line(0.78f, 0.12f, 0.78f, 0.88f)
        )
        else -> listOf(line(0.2f, 0.5f, 0.8f, 0.5f))
    }

    private val initialTable = charArrayOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ',
        'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    private val medialTable = charArrayOf(
        'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ', 'ㅙ',
        'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ'
    )

    // Final batchim table (index 0 = none). Compound batchim represented as 2 chars.
    private val finalTable = arrayOf(
        "", "ㄱ", "ㄲ", "ㄱㅅ", "ㄴ", "ㄴㅈ", "ㄴㅎ", "ㄷ", "ㄹ", "ㄹㄱ", "ㄹㅁ",
        "ㄹㅂ", "ㄹㅅ", "ㄹㅌ", "ㄹㅍ", "ㄹㅎ", "ㅁ", "ㅂ", "ㅂㅅ", "ㅅ", "ㅆ",
        "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ"
    )

    private val verticalMedials = setOf('ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅣ')
    private val horizontalMedials = setOf('ㅗ', 'ㅛ', 'ㅜ', 'ㅠ', 'ㅡ')

    fun strokesFor(text: String): List<StrokePath> {
        val ch = text.firstOrNull() ?: return emptyList()
        val code = ch.code
        // Precomposed Hangul Syllable Block (U+AC00..U+D7A3)
        if (code in 0xAC00..0xD7A3) {
            val syllableIndex = code - 0xAC00
            val initial = initialTable[syllableIndex / 588]
            val medial = medialTable[(syllableIndex % 588) / 28]
            val finalStr = finalTable[syllableIndex % 28]
            return composeSyllableStrokes(initial, medial, finalStr)
        }
        return mapToBox(singleJamoStrokes(ch), RectBox(0.08f, 0.08f, 0.92f, 0.92f))
    }

    private fun composeSyllableStrokes(
        initial: Char,
        medial: Char,
        finalStr: String
    ): List<StrokePath> {
        val hasFinal = finalStr.isNotEmpty()
        val result = mutableListOf<StrokePath>()

        when {
            medial in verticalMedials -> {
                val topBottom = if (hasFinal) 0.56f else 0.88f
                val initBox = RectBox(0.08f, 0.10f, 0.52f, topBottom)
                val medBox = RectBox(0.54f, 0.08f, 0.92f, topBottom + 0.02f)
                result += mapToBox(singleJamoStrokes(initial), initBox)
                result += mapToBox(singleJamoStrokes(medial), medBox)
            }
            medial in horizontalMedials -> {
                if (hasFinal) {
                    val initBox = RectBox(0.24f, 0.06f, 0.76f, 0.36f)
                    val medBox = RectBox(0.10f, 0.35f, 0.90f, 0.58f)
                    result += mapToBox(singleJamoStrokes(initial), initBox)
                    result += mapToBox(singleJamoStrokes(medial), medBox)
                } else {
                    val initBox = RectBox(0.20f, 0.08f, 0.80f, 0.50f)
                    val medBox = RectBox(0.10f, 0.48f, 0.90f, 0.90f)
                    result += mapToBox(singleJamoStrokes(initial), initBox)
                    result += mapToBox(singleJamoStrokes(medial), medBox)
                }
            }
            else -> {
                // Compound wrap-around vowels (ㅘ, ㅙ, ㅚ, ㅝ, ㅞ, ㅟ, ㅢ)
                val topEnd = if (hasFinal) 0.58f else 0.90f
                val initBox = RectBox(0.14f, 0.08f, 0.56f, if (hasFinal) 0.36f else 0.48f)
                val medBox = RectBox(0.08f, 0.10f, 0.92f, topEnd)
                result += mapToBox(singleJamoStrokes(initial), initBox)
                result += mapToBox(singleJamoStrokes(medial), medBox)
            }
        }

        if (hasFinal) {
            if (finalStr.length == 1) {
                val finalBox = RectBox(0.24f, 0.62f, 0.76f, 0.94f)
                result += mapToBox(singleJamoStrokes(finalStr[0]), finalBox)
            } else {
                val leftBox = RectBox(0.12f, 0.62f, 0.49f, 0.94f)
                val rightBox = RectBox(0.51f, 0.62f, 0.88f, 0.94f)
                result += mapToBox(singleJamoStrokes(finalStr[0]), leftBox)
                result += mapToBox(singleJamoStrokes(finalStr[1]), rightBox)
            }
        }

        return result
    }
}
