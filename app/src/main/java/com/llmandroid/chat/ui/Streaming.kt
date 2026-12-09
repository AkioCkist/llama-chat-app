package com.llmandroid.chat.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

/** Number of trailing characters that "ink in" (fade from transparent to solid). */
private const val FADE_CHARS = 14

/**
 * Reveals [target] at a steady pace instead of in token-sized jumps.
 *
 * The model delivers text in bursts (a token every ~150 ms on a mid-range phone). Text is buffered and
 * revealed every other frame at the measured arrival rate, sped up when the backlog grows, so it always
 * keeps up; the newest characters fade in. Only the last paragraph is redrawn while streaming: finished
 * paragraphs are separate, unchanged Text nodes, which keeps UI work (and contention with the inference
 * threads) small.
 */
@Composable
fun StreamingText(target: String, streaming: Boolean, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var pos by remember { mutableFloatStateOf(if (streaming) 0f else target.length.toFloat()) }
    val targetNow by rememberUpdatedState(target)
    val streamingNow by rememberUpdatedState(streaming)

    LaunchedEffect(Unit) {
        var lastFrame = 0L
        var rate = 25f              // chars per second, tracks the arrival rate
        var lastLen = targetNow.length
        var lastArrival = 0L
        var frame = 0
        var p = pos
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1e9f).coerceAtMost(0.1f)
            lastFrame = now
            val t = targetNow
            if (t.length != lastLen) {
                if (lastArrival != 0L) {
                    val inst = (t.length - lastLen) / max(0.02f, (now - lastArrival) / 1e9f)
                    rate = (0.85f * rate + 0.15f * inst).coerceIn(10f, 300f)
                }
                lastArrival = now
                lastLen = t.length
            }
            val backlog = t.length - p
            // While streaming: base pace = arrival rate, drain any backlog within ~0.7 s.
            // When finished: flush what is left within ~0.35 s.
            val speed = if (streamingNow) max(rate, backlog / 0.7f) else max(rate * 2f, backlog / 0.35f)
            p = min(t.length.toFloat(), p + speed * dt)
            if (!streamingNow && p >= t.length) {
                pos = t.length.toFloat()
                break
            }
            if (++frame % 2 == 0) pos = p // ~30 fps is enough for the eye and halves the layout work
        }
    }

    val shown = target.length.coerceAtMost(pos.toInt()).let {
        // never cut a surrogate pair in half
        if (it in 1 until target.length && target[it - 1].isHighSurrogate()) it + 1 else it
    }
    val revealing = streaming || shown < target.length
    Box(modifier) {
        MarkdownBlocks(
            text = target.substring(0, shown),
            streaming = revealing,
            style = style,
            color = color,
            fadeChars = if (revealing) FADE_CHARS else 0,
            fadeFrac = pos - pos.toInt(),
        )
    }
}

/**
 * Shown between sending a message and the first token. Kept cheap: the dots only change alpha in
 * the draw layer (no recomposition, no relayout) and the label changes twice at most.
 */
@Composable
fun ThinkingIndicator(startedAtMs: Long) {
    var stage by remember { mutableIntStateOf(0) }
    LaunchedEffect(startedAtMs) {
        val since = System.currentTimeMillis() - startedAtMs
        if (since < 1500) delay(1500 - since)
        stage = 1
        val since2 = System.currentTimeMillis() - startedAtMs
        if (since2 < 6000) delay(6000 - since2)
        stage = 2
    }
    val label = when (stage) {
        0 -> "Đang đọc tin nhắn"
        1 -> "Đang suy nghĩ"
        else -> "Vẫn đang suy nghĩ, máy hơi chậm"
    }
    val transition = rememberInfiniteTransition(label = "thinking")
    Row(verticalAlignment = Alignment.CenterVertically) {
        DOT_COLORS.forEachIndexed { i, c ->
            val a = transition.animateFloat(
                0.25f, 1f,
                infiniteRepeatable(tween(500, delayMillis = i * 160), RepeatMode.Reverse), label = "dot$i",
            )
            Box(Modifier.size(8.dp).graphicsLayer { alpha = a.value }.background(c, CircleShape))
            Spacer(Modifier.width(5.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text("$label…", style = MaterialTheme.typography.bodyLarge, color = Muted)
    }
}

private val DOT_COLORS = listOf(DriveGreen, DriveYellow, DriveBlue)
private val RING = Brush.sweepGradient(listOf(DriveYellow, DriveGreen, DriveBlue, DriveLavender, DriveYellow))

/** Logo avatar; a static Drive-coloured ring marks the message that is being written. */
@Composable
fun AiAvatar(active: Boolean) {
    Box(
        Modifier.size(38.dp).drawBehind {
            if (active) drawCircle(RING, radius = size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        },
        contentAlignment = Alignment.Center,
    ) {
        Logo(if (active) 31.dp else 38.dp)
    }
}
