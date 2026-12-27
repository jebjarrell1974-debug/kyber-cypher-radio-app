package com.kybercypher.radio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Song(
    val title: String,
    val artist: String,
    val airedAt: Double? = null,
    val duration: Double? = null,
) {
    /** "Song (Club Edit)" reads better as a title with the version on its own line. */
    val split: Pair<String, String?> by lazy { splitVersion(title) }
}

data class NowPlaying(val now: Song?, val next: Song?, val recent: List<Song>)

private val BPM = Regex("\\s*[(\\[]\\s*\\d{2,3}(\\.\\d+)?\\s*bpm\\s*[)\\]]", RegexOption.IGNORE_CASE)
/** What a file says when nobody filled the artist in. */
private val NOBODY = setOf("artist", "unknown", "unknown artist")
private val GAPS = Regex("\\s{2,}")

/** DJ pool files carry the tempo in the title. Good in the booth, clutter on a phone. */
fun tidyTitle(title: String): String {
    val t = title.replace(BPM, "").replace(")(", ") (").replace(GAPS, " ").trim().trimEnd('-', ' ')
    return t.ifEmpty { title.trim() }
}

fun splitVersion(title: String): Pair<String, String?> {
    val t = title.trim()
    val close = t.last().takeIf { it == ')' || it == ']' } ?: return t to null
    val open = t.lastIndexOf(if (close == ')') '(' else '[')
    if (open <= 0) return t to null
    val main = t.substring(0, open).trim()
    val version = t.substring(open + 1, t.length - 1).trim()
    return if (main.isEmpty() || version.isEmpty()) t to null else main to version
}

fun parseNowPlaying(body: String): NowPlaying {
    val root = JSONObject(body)
    fun song(o: JSONObject?): Song? {
        if (o == null) return null
        fun text(k: String) = if (o.isNull(k)) "" else o.optString(k).trim()
        fun num(k: String) = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() && it > 0 }
        val title = tidyTitle(text("title"))
        if (title.isEmpty()) return null
        return Song(title, text("artist").takeUnless { it.lowercase() in NOBODY }.orEmpty(), num("aired_at"), num("duration"))
    }
    val now = song(root.optJSONObject("now"))
    val list = root.optJSONArray("recent")
    val recent = (0 until (list?.length() ?: 0)).mapNotNull { song(list?.optJSONObject(it)) }
        // The station lists the song on air as its newest entry. That one isn't "just played" yet.
        .filterNot { now != null && it.title == now.title && it.airedAt == now.airedAt }
    return NowPlaying(now, song(root.optJSONObject("next")), recent)
}

class NowPlayingRepository {
    private val _state = MutableStateFlow<NowPlaying?>(null)
    val state: StateFlow<NowPlaying?> = _state

    /** Station clock minus phone clock, in seconds, so song progress is right on a phone that runs fast or slow. */
    @Volatile private var clockOffset = 0.0

    fun stationNow(): Double = System.currentTimeMillis() / 1000.0 + clockOffset

    /** How far into the song on air we are, 0 to 1, or null when the station didn't say how long it is. */
    fun progress(song: Song?): Float? {
        val start = song?.airedAt ?: return null
        val length = song.duration ?: return null
        return ((stationNow() - start) / length).toFloat().coerceIn(0f, 1f)
    }

    private val oneAtATime = Mutex()

    /** The screen and the player can both ask for updates. Only one of them does the asking at a time. */
    suspend fun poll(): Unit = oneAtATime.withLock {
        while (true) {
            try {
                _state.value = fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep what we had. The next round may do better.
            }
            delay(12_000)
        }
    }

    private suspend fun fetch(): NowPlaying = withContext(Dispatchers.IO) {
        val c = URL(Station.NOW_PLAYING).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000
            c.readTimeout = 8_000
            c.useCaches = false
            c.setRequestProperty("User-Agent", Station.USER_AGENT)
            check(c.responseCode == 200) { "station answered ${c.responseCode}" }
            val body = c.inputStream.bufferedReader().use { it.readText() }
            c.date.takeIf { it > 0 }?.let { clockOffset = (it - System.currentTimeMillis()) / 1000.0 }
            parseNowPlaying(body)
        } finally {
            c.disconnect()
        }
    }
}
