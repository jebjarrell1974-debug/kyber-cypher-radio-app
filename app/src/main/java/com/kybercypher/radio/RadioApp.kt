package com.kybercypher.radio

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.kybercypher.radio.audio.AudioTap
import com.kybercypher.radio.audio.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow

/** The few things the player and the screens share. */
@OptIn(UnstableApi::class)
class RadioApp : Application() {
    lateinit var settings: Settings
        private set
    val nowPlaying = NowPlayingRepository()
    val equalizer = Equalizer()
    val tap = AudioTap()

    /** Set while the stream is down and the player is trying to get it back. */
    val dropped = MutableStateFlow(false)

    /** When the sleep timer ends, on the SystemClock.elapsedRealtime clock. */
    val sleepAt = MutableStateFlow<Long?>(null)

    /** Set when Wi-Fi only stopped the stream, until the next time it plays. */
    val heldForWifi = MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        equalizer.setGains(settings.gains.value)
    }

    fun setGains(gains: List<Float>) {
        settings.setGains(gains)
        equalizer.setGains(gains)
    }

    fun sleepIn(minutes: Int?) {
        sleepAt.value = minutes?.let { SystemClock.elapsedRealtime() + it * 60_000L }
    }

    /** False only when Wi-Fi only is on and the phone is on a connection that counts data. */
    fun mayStream(): Boolean {
        if (!settings.wifiOnly.value) return true
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
