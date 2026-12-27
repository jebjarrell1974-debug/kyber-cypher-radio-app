package com.kybercypher.radio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** What the music looks like at one moment. */
class AudioFrame {
    val spectrum = FloatArray(AudioTap.BINS)
    val wave = FloatArray(AudioTap.BINS)
    internal var due = 0L
}

/**
 * Listens in on the audio that is already on its way to the speaker, so the visuals never open the stream again.
 *
 * Audio reaches this point a little before you hear it. Each frame is stamped with the time it should be heard,
 * and the screen asks for the frame that is due now.
 */
@UnstableApi
class AudioTap : BaseAudioProcessor() {
    companion object {
        const val BINS = 128
        private const val FFT = 2048
        private const val QUEUE = 96
        private const val SINK_DELAY_NS = 250_000_000L
    }

    private val ring = Array(QUEUE) { AudioFrame() }
    private var written = 0L
    private val lock = Any()

    private val history = FloatArray(FFT)
    private var historyAt = 0
    private var sinceHop = 0
    private var hop = 735
    private var hopNs = 16_666_667L
    private var lastDue = 0L

    private val fft = Fft(FFT)
    private val re = FloatArray(FFT)
    private val im = FloatArray(FFT)
    private val edges = IntArray(BINS + 1)
    private var loudest = 0.35f

    /** The screens turn this on. With no one looking, no maths is done. */
    @Volatile var watched = false

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        hop = inputAudioFormat.sampleRate / 60
        hopNs = hop * 1_000_000_000L / inputAudioFormat.sampleRate
        bandEdges(inputAudioFormat.sampleRate, FFT, edges)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val channels = inputAudioFormat.channelCount
        val out = replaceOutputBuffer(inputBuffer.remaining())
        if (watched) {
            var p = inputBuffer.position()
            val end = inputBuffer.limit() - channels * 2
            while (p <= end) {
                var sum = 0
                for (c in 0 until channels) sum += inputBuffer.getShort(p + c * 2)
                history[historyAt] = sum / (32768f * channels)
                historyAt = (historyAt + 1) and (FFT - 1)
                if (++sinceHop >= hop) {
                    sinceHop = 0
                    analyse()
                }
                p += channels * 2
            }
        }
        out.put(inputBuffer)
        out.flip()
    }

    private fun analyse() {
        for (i in 0 until FFT) {
            re[i] = history[(historyAt + i) and (FFT - 1)] * fft.window[i]
            im[i] = 0f
        }
        fft.run(re, im)
        val now = System.nanoTime()
        synchronized(lock) {
            val f = ring[(written % QUEUE).toInt()]
            var top = 0f
            for (b in 0 until BINS) {
                var m = 0f
                for (k in edges[b] until edges[b + 1]) m = maxOf(m, re[k] * re[k] + im[k] * im[k])
                val db = 20f * log10(sqrt(m) / (FFT / 4f) + 1e-6f) + b * (14f / BINS)
                val v = ((db + 58f) / 58f).coerceIn(0f, 1.2f)
                f.spectrum[b] = v
                if (v > top) top = v
            }
            // Follow the level of the song slowly, so quiet and loud tracks both fill the screen.
            loudest = maxOf(top, loudest * 0.9985f, 0.35f)
            for (b in 0 until BINS) f.spectrum[b] = (f.spectrum[b] / loudest).coerceIn(0f, 1f).pow(1.6f)
            for (i in 0 until BINS) f.wave[i] = history[(historyAt + FFT - BINS * 6 + i * 6) and (FFT - 1)]
            val expected = lastDue + hopNs
            lastDue = if (expected in now..(now + 900_000_000L)) expected else now + SINK_DELAY_NS / 4
            f.due = lastDue
            written++
        }
    }

    /** Copies the frame you should be hearing now. Returns false when there is no recent sound. */
    fun read(into: AudioFrame): Boolean {
        val now = System.nanoTime()
        synchronized(lock) {
            var i = written - 1
            val oldest = maxOf(0L, written - QUEUE)
            while (i >= oldest) {
                val f = ring[(i % QUEUE).toInt()]
                if (f.due <= now) {
                    if (now - f.due > 200_000_000L) return false
                    f.spectrum.copyInto(into.spectrum)
                    f.wave.copyInto(into.wave)
                    return true
                }
                i--
            }
        }
        return false
    }
}

/** Splits 40 Hz to 16 kHz into bands that get wider as they get higher, the way ears do. */
fun bandEdges(sampleRate: Int, size: Int, into: IntArray) {
    val bands = into.size - 1
    val perBin = sampleRate.toFloat() / size
    val top = minOf(16_000f, sampleRate * 0.46f)
    var last = 1
    for (b in 0..bands) {
        val hz = 40f * (top / 40f).pow(b / bands.toFloat())
        val k = (hz / perBin).toInt().coerceAtLeast(last)
        into[b] = minOf(k, size / 2 - (bands - b) - 1)
        last = into[b] + 1
    }
}

/** Small in-place FFT. */
class Fft(private val n: Int) {
    val window = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / (n - 1))).toFloat() }
    private val cosT = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }

    fun run(re: FloatArray, im: FloatArray) {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val a = re[i]; re[i] = re[j]; re[j] = a
                val b = im[i]; im[i] = im[j]; im[j] = b
            }
        }
        var len = 2
        while (len <= n) {
            val half = len / 2
            val step = n / len
            var i = 0
            while (i < n) {
                for (k in 0 until half) {
                    val c = cosT[k * step]
                    val s = -sinT[k * step]
                    val a = i + k
                    val b = a + half
                    val xr = re[b] * c - im[b] * s
                    val xi = re[b] * s + im[b] * c
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                }
                i += len
            }
            len = len shl 1
        }
    }
}
