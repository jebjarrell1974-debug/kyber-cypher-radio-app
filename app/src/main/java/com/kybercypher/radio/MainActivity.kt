package com.kybercypher.radio

import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.kybercypher.radio.ui.RadioScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class Air { OFF, CONNECTING, ON, RECONNECTING }

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {
    private val app get() = application as RadioApp
    private var pending: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var playWhenConnected = false
    private val air = MutableStateFlow(Air.OFF)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { app.nowPlaying.poll() } }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { app.dropped.collect { refresh() } } }
        setContent {
            RadioScreen(app = app, air = air, onToggle = ::toggle, onFullScreen = ::fullScreen)
        }
    }

    override fun onStart() {
        super.onStart()
        app.tap.watched = true
        val future = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        pending = future
        future.addListener({
            if (pending !== future || future.isCancelled) return@addListener
            controller = runCatching { future.get() }.getOrNull()?.also { c ->
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = refresh()
                })
                if (playWhenConnected) c.play()
                playWhenConnected = false
            }
            refresh()
        }, mainExecutor)
    }

    override fun onStop() {
        app.tap.watched = false
        pending?.let { MediaController.releaseFuture(it) }
        pending = null
        controller = null
        super.onStop()
    }

    private fun toggle() {
        val c = controller
        when {
            c == null -> playWhenConnected = true
            c.playWhenReady -> c.pause()
            else -> c.play()
        }
    }

    private fun refresh() {
        val c = controller
        air.value = when {
            c == null || !c.playWhenReady -> Air.OFF
            c.isPlaying -> Air.ON
            app.dropped.value -> Air.RECONNECTING
            else -> Air.CONNECTING
        }
    }

    private fun fullScreen(on: Boolean) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            bars.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
