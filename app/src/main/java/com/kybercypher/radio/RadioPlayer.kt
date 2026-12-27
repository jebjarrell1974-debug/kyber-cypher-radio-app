package com.kybercypher.radio

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * A live radio has no pause: when you come back you want what is on air now. So play always joins the stream
 * again at the live edge, and the buttons that make no sense on live radio are gone.
 */
@UnstableApi
class RadioPlayer(private val exo: ExoPlayer, private val app: RadioApp) : ForwardingPlayer(exo) {

    override fun play() {
        if (!app.mayStream()) {
            app.heldForWifi.value = true
            return
        }
        app.heldForWifi.value = false
        if (exo.playWhenReady && exo.playbackState != Player.STATE_IDLE) return
        joinLive()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) play() else pause()

    fun joinLive() {
        if (exo.mediaItemCount == 0) exo.setMediaItem(stationItem(app, app.nowPlaying.state.value?.now))
        exo.stop()
        exo.prepare()
        exo.play()
    }

    override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
        .removeAll(*HIDDEN).build()

    override fun isCommandAvailable(command: Int) = command !in HIDDEN && super.isCommandAvailable(command)

    companion object {
        private val HIDDEN = intArrayOf(
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SET_SHUFFLE_MODE, Player.COMMAND_SET_REPEAT_MODE, Player.COMMAND_SET_SPEED_AND_PITCH,
        )

        fun build(app: RadioApp): ExoPlayer {
            val renderers = object : DefaultRenderersFactory(app) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioOutputPlaybackParams: Boolean,
                ): AudioSink = DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(app.equalizer, app.tap))
                    .build()
            }
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(Station.USER_AGENT)
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(10_000)
            return ExoPlayer.Builder(app, renderers)
                .setMediaSourceFactory(DefaultMediaSourceFactory(http).setLoadErrorHandlingPolicy(StayOnAir(app)))
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 30_000, 1_500, 3_000).build())
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                    true,
                )
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build()
                // If the station closes the stream cleanly, "repeat" opens it again.
                .apply { repeatMode = Player.REPEAT_MODE_ONE }
        }
    }
}

/** Never gives up on a dropped stream: 1, 2, 4, 8, then every 15 seconds. */
@UnstableApi
private class StayOnAir(private val app: RadioApp) : DefaultLoadErrorHandlingPolicy() {
    override fun getMinimumLoadableRetryCount(dataType: Int) = Int.MAX_VALUE

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        app.dropped.value = true
        return minOf(1_000L shl (loadErrorInfo.errorCount - 1).coerceIn(0, 4), 15_000L)
    }
}

private var artwork: ByteArray? = null

/** The station as a media item, dressed with the song on air for the lock screen and the car. */
@UnstableApi
fun stationItem(context: Context, song: Song?): MediaItem {
    val art = artwork ?: context.resources.openRawResource(R.drawable.station_art).use { it.readBytes() }.also { artwork = it }
    val meta = MediaMetadata.Builder()
        .setTitle(song?.title ?: Station.NAME)
        .setArtist(song?.artist?.takeIf { it.isNotEmpty() } ?: "Live from the lab")
        .setAlbumTitle(Station.NAME)
        .setStation(Station.NAME)
        .setArtworkData(art, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .build()
    return MediaItem.Builder().setMediaId(Station.ID).setUri(Uri.parse(Station.STREAM)).setMediaMetadata(meta).build()
}
