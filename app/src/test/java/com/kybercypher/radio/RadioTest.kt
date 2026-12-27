package com.kybercypher.radio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import com.google.common.collect.ImmutableList
import com.kybercypher.radio.audio.AudioTap
import com.kybercypher.radio.audio.Equalizer
import com.kybercypher.radio.audio.Fft
import com.kybercypher.radio.audio.Peak
import com.kybercypher.radio.audio.bandEdges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin

class RadioTest {
    @Test fun readsTheStation() {
        val n = parseNowPlaying(
            """{"station":"Kyber Cypher Radio","now":{"title":"A Song (Club Edit)","artist":"Someone","album":null,"year":null,"aired_at":1000.5,"duration":200.0},
            "next":{"title":"Next One","artist":null},"recent":[{"title":"A Song (Club Edit)","artist":"Someone","aired_at":1000.5},{"title":"Old","artist":"B","aired_at":700}]}""",
        )
        assertEquals("A Song" to "Club Edit", n.now!!.split)
        assertEquals("", n.next!!.artist)
        assertEquals(listOf("Old"), n.recent.map { it.title })
    }

    @Test fun survivesEmptyAnswers() {
        val n = parseNowPlaying("""{"station":null,"now":null,"next":null,"recent":[]}""")
        assertNull(n.now); assertNull(n.next); assertTrue(n.recent.isEmpty())
        assertNull(parseNowPlaying("{}").now)
        val live = parseNowPlaying("""{"now":{"title":"Live","artist":"","aired_at":5,"duration":null}}""").now!!
        assertNull(live.duration)
    }

    @Test fun splitsVersions() {
        assertEquals("(Intro)" to null, splitVersion("(Intro)"))
        assertEquals("Plain" to null, splitVersion("Plain"))
        assertEquals("One (Two)" to "Remix", splitVersion("One (Two) [Remix]"))
    }

    @Test fun leavesTheTempoOut() {
        assertEquals("Knockin' Boots (Ultimix)", tidyTitle("Knockin' Boots  (Ultimix)  (102 Bpm)"))
        assertEquals("Beso (Fruta Fresca) (Ultimix)", tidyTitle("Beso (Fruta Fresca)(Ultimix)"))
        assertEquals("", parseNowPlaying("""{"now":{"title":"Song","artist":"Artist"}}""").now!!.artist)
        assertEquals("Stuck (Ultimix) (Remix)", tidyTitle("Stuck (Ultimix)(Remix)  -"))
        assertEquals("(100 Bpm)", tidyTitle("(100 Bpm)"))
        assertEquals("Ninety 90 (Live)", tidyTitle("Ninety 90 (Live)"))
    }

    /** The real chain the player runs: sound in, nothing in hand, sound again, then the end. */
    @Suppress("DEPRECATION")
    @Test fun soundGetsThroughUntouched() {
        val tap = AudioTap().apply { watched = true }
        val chain = AudioProcessingPipeline(ImmutableList.of<AudioProcessor>(Equalizer(), tap))
        chain.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        chain.flush()
        assertTrue(chain.isOperational)
        val sound = ByteBuffer.allocateDirect(8000).order(ByteOrder.nativeOrder())
        repeat(4000) { sound.putShort((it * 7 % 9000 - 4500).toShort()) }
        sound.flip()
        val heard = ArrayList<Short>()
        fun drain() { while (true) { val o = chain.output; if (!o.hasRemaining()) break; while (o.remaining() >= 2) heard += o.short } }
        drain(); chain.queueInput(sound); drain(); drain()
        chain.queueEndOfStream(); drain()
        assertEquals(4000, heard.size)
        assertEquals((123 * 7 % 9000 - 4500).toShort(), heard[123])
        assertTrue(chain.isEnded)
    }

    @Test fun equalizerBoostsWhatItSays() {
        fun level(hz: Double, p: Peak): Double {
            val z = DoubleArray(2); var top = 0.0
            for (i in 0 until 44100) { val y = p.step(sin(2 * PI * hz * i / 44100) * 0.1, z, 0); if (i > 22050) top = maxOf(top, abs(y)) }
            return 20 * log10(top / 0.1)
        }
        assertEquals(6.0, level(1000.0, Peak(1000f, 6f, 44100)), 0.1)
        assertEquals(-9.0, level(60.0, Peak(60f, -9f, 44100)), 0.2)
        assertEquals(0.0, level(12000.0, Peak(60f, 9f, 44100)), 0.1)
    }

    @Test fun findsTheNote() {
        val n = 2048; val re = FloatArray(n) { sin(2 * PI * 100 * it / n).toFloat() }; val im = FloatArray(n)
        Fft(n).run(re, im)
        assertEquals(100, (1 until n / 2).maxBy { hypot(re[it], im[it]) })
    }

    @Test fun bandsNeverRunBackwards() {
        for (rate in listOf(22050, 32000, 44100, 48000)) {
            val e = IntArray(129); bandEdges(rate, 2048, e)
            for (i in 1 until e.size) assertTrue("$rate $i", e[i] > e[i - 1])
            assertTrue(e.last() < 1024)
        }
    }
}
