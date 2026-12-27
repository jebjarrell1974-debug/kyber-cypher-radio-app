package com.kybercypher.radio.visual

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.Choreographer
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.kybercypher.radio.audio.AudioTap

/** Runs at 60 frames a second at most, and not at all while it's hidden or the music is stopped. */
@OptIn(UnstableApi::class)
@SuppressLint("ViewConstructor")
class VisualizerView(context: Context, tap: AudioTap, onFailure: () -> Unit) : GLSurfaceView(context), Choreographer.FrameCallback {
    private val drawer = Renderer(context.assets, tap, { post { fit() } }) { post(onFailure) }
    private var resumed = false
    private var lastFrame = 0L
    private var quietSince = 0L

    /** When the music stops, the picture settles for a few seconds and then rests. */
    var playing = false
        set(value) {
            if (field == value) return
            field = value
            quietSince = System.nanoTime()
            if (value) schedule()
        }

    var look: Look
        get() = drawer.look
        set(value) { drawer.look = value; schedule(); quietSince = System.nanoTime() }

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(drawer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { fit() }
    }

    /** These are soft pictures. A very sharp screen would only cost battery, so the phone scales up the last bit. */
    private fun fit() {
        val short = minOf(width, height)
        if (short == 0) return
        val scale = minOf(1f, (if (drawer.easy) 480f else 1080f) / short)
        holder.setFixedSize((width * scale).toInt(), (height * scale).toInt())
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        quietSince = System.nanoTime()
        schedule()
    }

    override fun onPause() {
        resumed = false
        Choreographer.getInstance().removeFrameCallback(this)
        super.onPause()
    }

    override fun onDetachedFromWindow() {
        resumed = false
        Choreographer.getInstance().removeFrameCallback(this)
        super.onDetachedFromWindow()
    }

    private fun schedule() {
        if (!resumed) return
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(now: Long) {
        if (!resumed) return
        if (now - lastFrame > if (drawer.easy) 31_000_000L else 15_000_000L) {
            lastFrame = now
            requestRender()
        }
        if (playing || System.nanoTime() - quietSince < 5_000_000_000L) Choreographer.getInstance().postFrameCallback(this)
    }
}
