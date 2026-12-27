package com.kybercypher.radio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as RadioApp
    private lateinit var exo: ExoPlayer
    private lateinit var player: RadioPlayer
    private var session: MediaLibrarySession? = null
    private var polling: Job? = null
    private var recovery: Job? = null
    private var recoveries = 0
    private var interruptedAt = 0L

    override fun onCreate() {
        super.onCreate()
        exo = RadioPlayer.build(app)
        player = RadioPlayer(exo, app)
        exo.setMediaItem(stationItem(this, app.nowPlaying.state.value?.now))
        exo.addListener(events)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaLibrarySession.Builder(this, player, Library()).setSessionActivity(open).build()

        scope.launch {
            app.nowPlaying.state.map { it?.now }.distinctUntilChanged().collectLatest { song ->
                // Same address, new words: the sound carries on without a gap.
                if (exo.mediaItemCount > 0) exo.replaceMediaItem(0, stationItem(this@PlaybackService, song))
            }
        }
        scope.launch { app.sleepAt.collectLatest { at -> if (at != null) sleepAt(at) else exo.volume = 1f } }
        scope.launch { app.settings.wifiOnly.collectLatest { checkNetwork() } }
        connectivity().registerDefaultNetworkCallback(network)
    }

    private suspend fun sleepAt(at: Long) {
        exo.volume = 1f
        delay((at - FADE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        while (true) {
            val left = at - SystemClock.elapsedRealtime()
            if (left <= 0) break
            exo.volume = (left / FADE_MS.toFloat()).coerceIn(0f, 1f)
            delay(100)
        }
        player.pause()
        app.sleepAt.value = null
    }

    private val events = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                app.dropped.value = false
                recoveries = 0
                if (polling?.isActive != true) polling = scope.launch { app.nowPlaying.poll() }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) {
                polling?.cancel()
                recovery?.cancel()
                app.dropped.value = false
            }
        }

        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            val now = SystemClock.elapsedRealtime()
            if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                interruptedAt = now
            } else if (exo.playWhenReady && interruptedAt > 0 && now - interruptedAt > 5_000) {
                // Back from a phone call: join what is on air now, not what was on when it rang.
                scope.launch { player.joinLive() }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!exo.playWhenReady) return
            app.dropped.value = true
            recovery?.cancel()
            recovery = scope.launch {
                delay(minOf(2_000L shl recoveries++.coerceAtMost(4), 30_000L))
                player.joinLive()
            }
        }
    }

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch(Dispatchers.Main) {
                // Don't sit out the rest of a retry delay once the phone is back online.
                if (app.dropped.value && exo.playWhenReady && app.mayStream()) player.joinLive()
            }
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            scope.launch(Dispatchers.Main) { checkNetwork() }
        }
    }

    private fun checkNetwork() {
        if (exo.playWhenReady && !app.mayStream()) {
            player.pause()
            app.heldForWifi.value = true
        }
    }

    private fun connectivity() = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        connectivity().unregisterNetworkCallback(network)
        scope.cancel()
        session?.release()
        session = null
        exo.release()
        super.onDestroy()
    }

    /** What Android Auto sees: one station. */
    private inner class Library : MediaLibrarySession.Callback {
        private val root = MediaItem.Builder().setMediaId("root").setMediaMetadata(
            MediaMetadata.Builder().setTitle(Station.NAME).setIsBrowsable(true).setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS).build(),
        ).build()

        private fun station() = stationItem(this@PlaybackService, null)

        override fun onGetLibraryRoot(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(root, params))

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
            page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = Futures.immediateFuture(
            LibraryResult.ofItemList(if (parentId == "root" && page == 0) listOf(station()) else emptyList(), params),
        )

        override fun onGetItem(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(
            LibraryResult.ofItem(if (mediaId == "root") root else station(), null),
        )

        // Whatever a car or a voice search asks for, this app has one thing to play.
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
            listOf(stationItem(this@PlaybackService, app.nowPlaying.state.value?.now)),
        )
    }

    private companion object {
        const val FADE_MS = 20_000L
    }
}
