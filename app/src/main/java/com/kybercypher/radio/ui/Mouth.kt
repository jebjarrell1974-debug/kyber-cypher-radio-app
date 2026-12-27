package com.kybercypher.radio.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.media3.common.util.UnstableApi
import com.kybercypher.radio.audio.AudioFrame
import com.kybercypher.radio.audio.AudioTap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

private const val BARS = 41

/**
 * The mouth from the mask. Closed when the radio is off. When it's on, every bar follows the music,
 * and the bright part shows how far into the song you are.
 */
@OptIn(UnstableApi::class)
@Composable
fun Mouth(tap: AudioTap, open: Boolean, progress: () -> Float?, modifier: Modifier = Modifier) {
    val levels = remember { FloatArray(BARS) }
    val frame = remember { AudioFrame() }
    var tick by remember { mutableLongStateOf(0L) }
    val isOpen by rememberUpdatedState(open)

    LaunchedEffect(open) {
        while (true) {
            var moving = false
            withFrameNanos { t ->
                val sound = isOpen && tap.read(frame)
                for (i in 0 until BARS) {
                    val k = abs(i / (BARS - 1f) * 2f - 1f)
                    val at = (k * 92).toInt().coerceIn(0, AudioTap.BINS - 3)
                    val target = when {
                        sound -> 0.16f + 0.84f * maxOf(frame.spectrum[at], frame.spectrum[at + 1], frame.spectrum[at + 2])
                        isOpen -> 0.12f
                        else -> 0f
                    }
                    levels[i] += (target - levels[i]) * if (target > levels[i]) 0.45f else 0.12f
                    if (levels[i] > 0.004f) moving = true
                }
                tick = t
            }
            if (!isOpen && !moving) break
        }
    }

    Canvas(modifier) {
        tick
        val bw = size.width / BARS
        val w = bw * 0.6f
        val p = progress()
        val head = if (p != null && isOpen) (p * (BARS - 1)).toInt() else -1
        for (i in 0 until BARS) {
            val shape = sin(PI * i / (BARS - 1)).toFloat().pow(0.75f)
            val closed = (4f + 6f * shape) * density
            val h = closed + (size.height - closed) * shape * levels[i]
            val color = when {
                !isOpen -> Kc.violetDim
                i == head -> Kc.bone
                p == null || i < head -> Kc.violet
                else -> Kc.violetDim
            }
            drawRoundRect(
                color, Offset(i * bw + (bw - w) / 2, (size.height - h) / 2), Size(w, h), CornerRadius(w / 3),
            )
        }
    }
}
