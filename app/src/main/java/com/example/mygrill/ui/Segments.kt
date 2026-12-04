package com.example.mygrill.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp

/*
 * The grill's own display: seven-segment digits, drawn. The same digits light the little display on
 * the grill model and the big one under it, so the two read as one device.
 */

/** Segments a..g as on any seven-segment digit; m and n are the half strokes down the middle (M, I). */
private val GLYPHS = mapOf(
    '0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc", '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg",
    '-' to "g", 'H' to "bcefg", 'I' to "mn", 'L' to "def", 'O' to "abcdef", 'E' to "adefg", 'D' to "bcdeg", 'M' to "abcefm", 'P' to "abefg", 'r' to "eg",
    'G' to "acdef", 'n' to "ceg", 'd' to "bcdeg", 'i' to "n", ' ' to "",
)

private const val DIGIT_W = 0.54f
private const val GAP = 0.17f

private fun advance(ch: Char): Float = when (ch) {
    ':' -> 0.14f
    '°' -> 0.22f
    'I', 'i' -> 0.24f
    else -> DIGIT_W
}

/** Width of [text] as a multiple of the digit height. */
fun segWidth(text: String): Float = text.sumOf { (advance(it) + GAP).toDouble() }.toFloat() - GAP + SLANT

private const val SLANT = 0.09f

/** Draws [text] with its top-left at [at]; off segments stay faintly visible, like a real panel. */
fun DrawScope.drawSegments(text: String, at: Offset, height: Float, color: Color, ghost: Float = 0.07f, glow: Boolean = true) {
    val m = Matrix().apply { values[Matrix.SkewX] = -SLANT }
    withTransform({
        translate(at.x + SLANT * height, at.y)
        transform(m)
    }) {
        var x = 0f
        for (ch in text) {
            val w = advance(ch) * height
            when (ch) {
                ':' -> for (y in listOf(0.32f, 0.68f)) drawCircle(color, height * 0.06f, Offset(x + w / 2, height * y))
                '°' -> drawCircle(color, height * 0.085f, Offset(x + w / 2, height * 0.12f), style = Stroke(height * 0.05f))
                else -> {
                    val on = GLYPHS[ch].orEmpty()
                    if (ghost > 0f && ch != 'I' && ch != 'i') for (s in "abcdefg") if (s !in on) drawPath(segment(s, x, w, height), color.copy(alpha = color.alpha * ghost))
                    for (s in on) {
                        val p = segment(s, x, w, height)
                        if (glow) drawPath(p, color.copy(alpha = color.alpha * 0.16f), style = Stroke(height * 0.12f))
                        drawPath(p, color)
                    }
                }
            }
            x += w + GAP * height
        }
    }
}

private fun segment(s: Char, x: Float, w: Float, h: Float): Path {
    val t = h * 0.115f
    val g = h * 0.018f
    val mid = h / 2
    fun horizontal(y: Float) = Path().apply {
        val l = x + t / 2 + g
        val r = x + w - t / 2 - g
        moveTo(l, y); lineTo(l + t / 2, y - t / 2); lineTo(r - t / 2, y - t / 2); lineTo(r, y); lineTo(r - t / 2, y + t / 2); lineTo(l + t / 2, y + t / 2); close()
    }
    fun vertical(cx: Float, top: Float, bottom: Float) = Path().apply {
        val a = top + g
        val b = bottom - g
        moveTo(cx, a); lineTo(cx + t / 2, a + t / 2); lineTo(cx + t / 2, b - t / 2); lineTo(cx, b); lineTo(cx - t / 2, b - t / 2); lineTo(cx - t / 2, a + t / 2); close()
    }
    return when (s) {
        'a' -> horizontal(t / 2)
        'g' -> horizontal(mid)
        'd' -> horizontal(h - t / 2)
        'f' -> vertical(x + t / 2, t / 2, mid)
        'b' -> vertical(x + w - t / 2, t / 2, mid)
        'e' -> vertical(x + t / 2, mid, h - t / 2)
        'c' -> vertical(x + w - t / 2, mid, h - t / 2)
        'm' -> vertical(x + w / 2, t / 2, mid)
        else -> vertical(x + w / 2, mid, h - t / 2)
    }
}

@Composable
fun SegText(text: String, height: Dp, color: Color, modifier: Modifier = Modifier, ghost: Float = 0.07f) {
    Canvas(modifier.size(height * segWidth(text), height).clearAndSetSemantics { }) {
        drawSegments(text, Offset.Zero, size.height, color, ghost)
    }
}

/** A display glass: near black with a faint sheen across the top. */
fun DrawScope.drawGlassSheen(size: Size) {
    val p = Path().apply {
        moveTo(0f, 0f); lineTo(size.width * 0.62f, 0f); lineTo(size.width * 0.40f, size.height); lineTo(0f, size.height); close()
    }
    drawPath(p, Color.White.copy(alpha = 0.025f))
}
