package com.kybercypher.radio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

object EqBands {
    val HZ = listOf(60f, 170f, 310f, 600f, 1_000f, 3_000f, 6_000f, 12_000f, 14_000f, 16_000f)
    const val RANGE_DB = 9f
    val FLAT = List(10) { 0f }
    val PRESETS = listOf(
        "Flat" to FLAT,
        "Booth" to listOf(5f, 6f, 4f, 1f, -1f, 0f, 2f, 3f, 3f, 2f),
        "Bass" to listOf(8f, 7f, 4f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Voice" to listOf(-6f, -3f, 0f, 2f, 3f, 4f, 2f, 0f, -1f, -2f),
    )
}

/** One peaking filter (the Audio EQ Cookbook formula). Keeps its own memory per channel. */
class Peak(hz: Float, gainDb: Float, sampleRate: Int, q: Float = 1.1f) {
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double

    init {
        val a = 10.0.pow(gainDb / 40.0)
        val w = 2 * PI * hz.coerceAtMost(sampleRate * 0.45f) / sampleRate
        val alpha = sin(w) / (2 * q)
        val a0 = 1 + alpha / a
        b0 = (1 + alpha * a) / a0
        b1 = -2 * cos(w) / a0
        b2 = (1 - alpha * a) / a0
        a1 = b1
        a2 = (1 - alpha / a) / a0
    }

    fun step(x: Double, z: DoubleArray, at: Int): Double {
        val y = b0 * x + z[at]
        z[at] = b1 * x - a1 * y + z[at + 1]
        z[at + 1] = b2 * x - a2 * y
        return y
    }
}

/** Ten band equalizer in the audio path. Flat means the sound passes through untouched. */
@UnstableApi
class Equalizer : BaseAudioProcessor() {
    @Volatile private var gains: List<Float> = EqBands.FLAT
    @Volatile private var dirty = true

    private var filters: List<Peak> = emptyList()
    private var memory = DoubleArray(0)
    private var trim = 1.0

    fun setGains(value: List<Float>) {
        gains = value
        dirty = true
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        dirty = true
        return inputAudioFormat
    }

    private fun rebuild(rate: Int, channels: Int) {
        dirty = false
        val g = gains
        filters = EqBands.HZ.indices.filter { abs(g[it]) > 0.05f }.map { Peak(EqBands.HZ[it], g[it], rate) }
        val size = EqBands.HZ.size * channels * 2
        if (memory.size != size) memory = DoubleArray(size) else memory.fill(0.0)
        // Make room for the loudest boost so the peaks don't break up.
        trim = 10.0.pow(-0.6 * (g.maxOrNull() ?: 0f).coerceAtLeast(0f) / 20.0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // The player also calls with nothing in hand, and then the empty buffer it passes can be our own.
        if (!inputBuffer.hasRemaining()) return
        val channels = inputAudioFormat.channelCount
        if (dirty) rebuild(inputAudioFormat.sampleRate, channels)
        val out = replaceOutputBuffer(inputBuffer.remaining())
        if (filters.isEmpty()) {
            out.put(inputBuffer)
        } else {
            var ch = 0
            while (inputBuffer.remaining() >= 2) {
                var x = inputBuffer.short / 32768.0 * trim
                for (i in filters.indices) x = filters[i].step(x, memory, (i * channels + ch) * 2)
                out.putShort((soften(x) * 32767.0).toInt().toShort())
                ch = (ch + 1) % channels
            }
        }
        out.flip()
    }

    private fun soften(x: Double): Double {
        val a = abs(x)
        if (a <= 0.85) return x
        val y = 0.85 + 0.15 * tanh((a - 0.85) / 0.15)
        return if (x < 0) -y else y
    }
}
