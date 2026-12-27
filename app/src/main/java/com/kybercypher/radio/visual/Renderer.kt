package com.kybercypher.radio.visual

import android.content.res.AssetManager
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.kybercypher.radio.audio.AudioFrame
import com.kybercypher.radio.audio.AudioTap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Draws one look into an off-screen picture that remembers the last frame, then shows it with a soft glow.
 * The remembered frame is what makes trails, and it lets one look melt into the next.
 */
@OptIn(UnstableApi::class)
class Renderer(
    private val assets: AssetManager,
    private val tap: AudioTap,
    private val onSlow: () -> Unit,
    private val onFailure: () -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile var look: Look = Look.MOUTH

    private class Program(val id: Int) {
        fun at(name: String) = GLES30.glGetUniformLocation(id, name)
        val prev = at("uPrev"); val audio = at("uAudio"); val res = at("uRes"); val time = at("uTime")
        val bass = at("uBass"); val mid = at("uMid"); val high = at("uHigh"); val beat = at("uBeat"); val level = at("uLevel")
    }

    private val programs = HashMap<String, Program>()
    private val textures = IntArray(2)
    private val frames = IntArray(2)
    private val audioTexture = IntArray(1)
    private val vao = IntArray(1)
    private val pixels = ByteBuffer.allocateDirect(AudioTap.BINS * 2).order(ByteOrder.nativeOrder())
    private val frame = AudioFrame()
    private val smooth = FloatArray(AudioTap.BINS)
    private var common = ""
    private var halfFloat = false
    private var failed = false
    private var flip = 0
    private var screenW = 1; private var screenH = 1
    private var w = 1; private var h = 1
    private var shortSide = 640
    private var time = 0f
    private var last = 0L
    private var bass = 0f; private var mid = 0f; private var high = 0f; private var beat = 0f; private var floor = 0f
    private var slow = 0f

    /** True once fewer dots weren't enough: half the frames, on a smaller surface. */
    @Volatile var easy = false
        private set

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        programs.clear()
        failed = false
        try {
            common = read("common.glsl")
            val ext = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty()
            halfFloat = "GL_EXT_color_buffer_half_float" in ext || "GL_EXT_color_buffer_float" in ext
            GLES30.glGenVertexArrays(1, vao, 0)
            GLES30.glGenTextures(1, audioTexture, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTexture[0])
            clampLinear()
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, AudioTap.BINS, 2, 0,
                GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, null,
            )
            textures.fill(0); frames.fill(0)
            program("final")
        } catch (e: RuntimeException) {
            fail(e)
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        screenW = width; screenH = height
        if (!failed) buildFrames()
    }

    private fun buildFrames() {
        val scale = (shortSide.toFloat() / minOf(screenW, screenH)).coerceAtMost(1f)
        w = (screenW * scale).toInt().coerceAtLeast(1)
        h = (screenH * scale).toInt().coerceAtLeast(1)
        if (frames[0] != 0) {
            GLES30.glDeleteFramebuffers(2, frames, 0)
            GLES30.glDeleteTextures(2, textures, 0)
        }
        GLES30.glGenTextures(2, textures, 0)
        GLES30.glGenFramebuffers(2, frames, 0)
        for (i in 0..1) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[i])
            clampLinear()
            if (halfFloat) {
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, w, h, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null)
            } else {
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, frames[i])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, textures[i], 0,
            )
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE && halfFloat) {
                halfFloat = false
                return buildFrames()
            }
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (failed) {
            GLES30.glClearColor(0.027f, 0.024f, 0.05f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        val now = System.nanoTime()
        val gap = if (last == 0L) 0f else (now - last) / 1e9f
        last = now
        time = (time + gap.coerceAtMost(0.05f)) % 3600f
        keepUp(gap)
        listen()
        try {
            val to = 1 - flip
            GLES30.glBindVertexArray(vao[0])
            GLES30.glDisable(GLES30.GL_BLEND)
            pass(program(look.file), textures[flip], frames[to], w, h, w, h)
            pass(program("final"), textures[to], 0, screenW, screenH, w, h)
            flip = to
        } catch (e: RuntimeException) {
            fail(e)
        }
    }

    /** If the phone can't hold the pace, ask less of it, one step at a time, instead of dropping frames. */
    private fun keepUp(gap: Float) {
        // A long gap is a pause or a new look being set up, not a slow phone.
        if (gap <= 0f || gap > 1.5f) return
        val target = if (easy) 0.05f else 0.026f
        slow = if (gap > target) slow + gap else maxOf(0f, slow - gap)
        if (slow < 2f) return
        slow = 0f
        if (shortSide > 300) {
            shortSide = shortSide * 3 / 4
            buildFrames()
        } else if (!easy) {
            easy = true
            onSlow()
        }
    }

    private fun listen() {
        val fresh = tap.read(frame)
        fun band(from: Int, to: Int): Float {
            var s = 0f
            for (i in from until to) s += frame.spectrum[i]
            return s / (to - from)
        }
        pixels.clear()
        for (i in 0 until AudioTap.BINS) {
            val v = if (fresh) frame.spectrum[i] else 0f
            smooth[i] = if (v > smooth[i]) smooth[i] + (v - smooth[i]) * 0.65f else smooth[i] * 0.90f
            pixels.put((smooth[i] * 255f).toInt().coerceIn(0, 255).toByte())
        }
        for (i in 0 until AudioTap.BINS) {
            val v = if (fresh) frame.wave[i] else 0f
            pixels.put(((v * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255).toByte())
        }
        pixels.flip()
        val b = if (fresh) band(0, 26) else 0f
        // A beat is bass that jumps above its own recent level. It fades smoothly, so nothing strobes.
        floor += (b - floor) * 0.04f
        beat = maxOf(beat * 0.90f, ((b - floor) * 2.6f).coerceIn(0f, 1f).let { if (it > beat) beat + (it - beat) * 0.5f else 0f })
        bass += (b - bass) * if (b > bass) 0.5f else 0.12f
        mid += ((if (fresh) band(26, 84) else 0f) - mid) * 0.2f
        high += ((if (fresh) band(84, 128) else 0f) - high) * 0.3f
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, audioTexture[0])
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D, 0, 0, 0, AudioTap.BINS, 2, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, pixels,
        )
    }

    private fun pass(p: Program, source: Int, target: Int, vw: Int, vh: Int, rw: Int, rh: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target)
        GLES30.glViewport(0, 0, vw, vh)
        GLES30.glUseProgram(p.id)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, source)
        GLES30.glUniform1i(p.prev, 0)
        GLES30.glUniform1i(p.audio, 1)
        GLES30.glUniform2f(p.res, rw.toFloat(), rh.toFloat())
        GLES30.glUniform1f(p.time, time)
        GLES30.glUniform1f(p.bass, bass)
        GLES30.glUniform1f(p.mid, mid)
        GLES30.glUniform1f(p.high, high)
        GLES30.glUniform1f(p.beat, beat)
        GLES30.glUniform1f(p.level, (bass + mid + high) / 2f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun program(name: String): Program = programs.getOrPut(name) {
        val id = GLES30.glCreateProgram()
        val vs = shader(GLES30.GL_VERTEX_SHADER, VERTEX)
        val fs = shader(GLES30.GL_FRAGMENT_SHADER, common + read("$name.frag"))
        GLES30.glAttachShader(id, vs)
        GLES30.glAttachShader(id, fs)
        GLES30.glLinkProgram(id)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "$name did not link: ${GLES30.glGetProgramInfoLog(id)}" }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        Program(id)
    }

    private fun shader(type: Int, source: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, source)
        GLES30.glCompileShader(id)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "shader did not compile: ${GLES30.glGetShaderInfoLog(id)}" }
        return id
    }

    private fun clampLinear() {
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun read(name: String) = assets.open("looks/$name").bufferedReader().use { it.readText() }

    private fun fail(e: RuntimeException) {
        Log.e("KyberVisual", "Visualizer stopped", e)
        failed = true
        onFailure()
    }

    private companion object {
        const val VERTEX = """#version 300 es
out vec2 vUv;
void main() {
  vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
  vUv = p;
  gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""
    }
}
