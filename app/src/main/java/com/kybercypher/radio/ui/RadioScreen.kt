package com.kybercypher.radio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kybercypher.radio.Air
import com.kybercypher.radio.NowPlaying
import com.kybercypher.radio.RadioApp
import com.kybercypher.radio.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

private enum class Panel { NONE, SOUND, SLEEP, VISUALS }

@Composable
fun RadioScreen(app: RadioApp, air: StateFlow<Air>, onToggle: () -> Unit, onFullScreen: (Boolean) -> Unit) {
    val state by air.collectAsStateWithLifecycle()
    val songs by app.nowPlaying.state.collectAsStateWithLifecycle()
    var panel by rememberSaveable { mutableStateOf(Panel.NONE) }

    Box(Modifier.fillMaxSize().background(Kc.void)) {
        Home(app, state, songs, onToggle, onSound = { panel = Panel.SOUND }, onSleep = { panel = Panel.SLEEP }, onVisuals = { panel = Panel.VISUALS })

        AnimatedVisibility(
            panel == Panel.SOUND || panel == Panel.SLEEP,
            enter = slideInHorizontally { it / 3 } + fadeIn(), exit = slideOutHorizontally { it / 3 } + fadeOut(),
        ) {
            BackHandler { panel = Panel.NONE }
            val toSleep = rememberSaveable { panel == Panel.SLEEP }
            SoundScreen(app, toSleep) { panel = Panel.NONE }
        }
        AnimatedVisibility(panel == Panel.VISUALS, enter = fadeIn(), exit = fadeOut()) {
            BackHandler { panel = Panel.NONE }
            VisualsScreen(app, state, songs?.now, onToggle, onFullScreen) { panel = Panel.NONE }
        }
    }
}

@Composable
private fun Home(
    app: RadioApp, air: Air, songs: NowPlaying?, onToggle: () -> Unit, onSound: () -> Unit, onSleep: () -> Unit, onVisuals: () -> Unit,
) {
    val on = air != Air.OFF
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(Kc.glow.copy(alpha = if (on) 0.85f else 0.38f), Color.Transparent),
                    center = Offset(size.width * 0.56f, size.height * 0.40f), radius = size.minDimension * 0.85f,
                ),
            )
        },
    ) {
        val wide = maxWidth > 640.dp && maxWidth > maxHeight
        val roomy = maxHeight > 760.dp
        if (wide) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp)) {
                Column(Modifier.weight(1.25f).verticalScroll(rememberScrollState())) {
                    Header(air)
                    Playing(app, air, songs, onToggle, onSound, onSleep, onVisuals, roomy = false)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 60.dp)) { Log(app, air, songs) }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                    Header(air)
                    Playing(app, air, songs, onToggle, onSound, onSleep, onVisuals, roomy)
                    Log(app, air, songs)
                    Spacer(Modifier.height(28.dp))
                }
            }
        }
    }
}

@Composable
private fun Header(air: Air) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(60.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val mark = buildAnnotatedString {
            append("KYBER")
            withStyle(SpanStyle(color = Kc.violetLight)) { append("//") }
            append("CYPHER")
        }
        androidx.compose.foundation.text.BasicText(
            mark, Modifier.semantics { contentDescription = "Kyber Cypher" }, Kc.title(17.sp).copy(letterSpacing = 0.09.em),
        )
        val (words, color) = when (air) {
            Air.ON -> "On air" to Kc.green
            Air.CONNECTING -> "Connecting" to Kc.text
            Air.RECONNECTING -> "Reconnecting" to Kc.text
            Air.OFF -> "" to Kc.text
        }
        if (words.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(9.dp)) { drawCircle(color) }
            Spacer(Modifier.width(8.dp))
            Words(words, Kc.copy(16.sp, color, medium = true))
        }
    }
}

@Composable
private fun Playing(
    app: RadioApp, air: Air, songs: NowPlaying?, onToggle: () -> Unit, onSound: () -> Unit, onSleep: () -> Unit, onVisuals: () -> Unit, roomy: Boolean,
) {
    val on = air != Air.OFF
    val song = songs?.now
    val sleeping by app.sleepAt.collectAsStateWithLifecycle()
    val held by app.heldForWifi.collectAsStateWithLifecycle()
    var second by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); second++ } }

    // One fixed space for the song and the wave. A long title takes room from the wave, so the keys under it never move.
    val room = (if (roomy) 406.dp else 290.dp) * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.fillMaxWidth().height(room)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp).heightIn(min = if (roomy) 200.dp else 128.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Spacer(Modifier.height(if (roomy) 26.dp else 10.dp))
            if (on && song != null) {
                val (title, version) = song.split
                BigTitle(title, max = if (roomy) 48.sp else 38.sp)
                if (version != null) Words(version, Kc.head(21.sp, Kc.violetLight), Modifier.padding(top = 8.dp), lines = 2)
                if (song.artist.isNotEmpty()) Words(song.artist, Kc.copy(20.sp), Modifier.padding(top = 6.dp), lines = 2)
            } else {
                BigTitle("Kyber Cypher Radio", max = if (roomy) 48.sp else 38.sp)
                Words("Live from the lab, around the clock.", Kc.copy(20.sp), Modifier.padding(top = 10.dp))
            }
        }

        val open = air == Air.ON
        Mouth(
            app.tap, open, { second; app.nowPlaying.progress(app.nowPlaying.state.value?.now) },
            Modifier.fillMaxWidth().padding(top = 16.dp).weight(1f)
                .clickable(enabled = on, onClickLabel = "Open full screen visuals", role = Role.Button, onClick = onVisuals)
                .semantics { contentDescription = "Music waveform" },
        )
    }

    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(34.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val times = remember(second, song, on) { if (on) clock(app, song) else null }
        Words(times?.first.orEmpty(), Kc.copy(16.sp, medium = true))
        if (on) Words("Tap the wave for visuals", Kc.copy(15.sp, Kc.ash))
        Words(times?.second.orEmpty(), Kc.copy(16.sp, medium = true))
    }

    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
        SquareKey("Sleep timer", onSleep) { moon(if (sleeping != null) Kc.violetLight else it) }
        PlayKey(on, onToggle, Modifier.weight(1f))
        SquareKey("Sound", onSound) { sliders(it) }
    }
    if (held) Words(
        "Stopped because you're off Wi-Fi. Turn off Only play on Wi-Fi in Sound to use mobile data.",
        Kc.copy(16.sp, Kc.bone), Modifier.padding(horizontal = 22.dp),
    )
    if (air == Air.RECONNECTING) Words(
        "Lost the stream. It picks back up live by itself.", Kc.copy(16.sp), Modifier.padding(horizontal = 22.dp),
    )
}

private fun clock(app: RadioApp, song: Song?): Pair<String, String>? {
    val start = song?.airedAt ?: return null
    val length = song.duration ?: return null
    fun mmss(s: Double) = s.toInt().coerceAtLeast(0).let { "%d:%02d".format(it / 60, it % 60) }
    return mmss((app.nowPlaying.stationNow() - start).coerceIn(0.0, length)) to mmss(length)
}

@Composable
private fun Log(app: RadioApp, air: Air, songs: NowPlaying?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        if (songs == null) {
            Words("Reading the station log", Kc.copy(16.sp, Kc.ash), Modifier.padding(top = 14.dp))
            return@Column
        }
        if (air == Air.OFF) songs.now?.let { Section("On right now"); SongRow(it.title, it.artist) }
        songs.next?.let { Section("Up next"); SongRow(it.title, it.artist) }
        if (songs.recent.isNotEmpty()) {
            Section("Just played")
            songs.recent.take(8).forEach { SongRow(it.title, it.artist, it.airedAt?.let { t -> ago(app.nowPlaying.stationNow() - t) }) }
        }
    }
}

fun ago(seconds: Double): String {
    val m = (seconds / 60).toInt()
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m min ago"
        else -> "${m / 60} hr ago"
    }
}

@Composable
private fun Section(name: String) = Words(name, Kc.head(), Modifier.padding(top = 16.dp, bottom = 6.dp))

@Composable
private fun SongRow(title: String, artist: String, time: String? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Words(title, Kc.copy(18.sp, Kc.bone, medium = true), lines = 2)
            if (artist.isNotEmpty()) Words(artist, Kc.copy(16.sp), lines = 1)
        }
        if (time != null) Words(time, Kc.copy(15.sp, Kc.ash), Modifier.padding(top = 2.dp))
    }
}

@Composable
fun PlayKey(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.height(74.dp).clip(shape)
            .background(if (on) Kc.plate else Kc.violet)
            .then(if (on) Modifier.border(2.dp, Kc.violet, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onToggle),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        val ink = if (on) Kc.bone else Kc.void
        Canvas(Modifier.size(20.dp)) {
            if (on) drawRoundRect(ink, cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            else drawPath(Path().apply { moveTo(size.width * .1f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * .1f, size.height); close() }, ink)
        }
        Spacer(Modifier.width(12.dp))
        Words(if (on) "Stop" else "Listen live", Kc.title(23.sp, ink))
    }
}

@Composable
fun SquareKey(label: String, onClick: () -> Unit, draw: DrawScope.(Color) -> Unit) {
    Box(
        Modifier.size(74.dp).clip(RoundedCornerShape(14.dp)).background(Kc.plate)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Canvas(Modifier.size(26.dp)) { draw(Kc.text) } }
}

fun DrawScope.sliders(c: Color) {
    val u = size.width / 24f
    fun l(x: Float, a: Float, b: Float) = drawLine(c, Offset(x * u, a * u), Offset(x * u, b * u), 2f * u, StrokeCap.Round)
    fun k(x: Float, y: Float) = drawLine(c, Offset((x - 2.4f) * u, y * u), Offset((x + 2.4f) * u, y * u), 2f * u, StrokeCap.Round)
    l(5f, 3f, 21f); l(12f, 3f, 21f); l(19f, 3f, 21f); k(5f, 9f); k(12f, 15.5f); k(19f, 7f)
}

fun DrawScope.moon(c: Color) {
    val u = size.width / 24f
    val p = Path().apply {
        moveTo(20.5f * u, 14.6f * u)
        cubicTo(14.2f * u, 17f * u, 7.2f * u, 10f * u, 9.6f * u, 3.5f * u)
        cubicTo(1.6f * u, 6.6f * u, 1.8f * u, 18.4f * u, 9.9f * u, 20.9f * u)
        cubicTo(14.4f * u, 22.3f * u, 19.1f * u, 19.4f * u, 20.5f * u, 14.6f * u)
        close()
    }
    drawPath(p, c, style = Stroke(2f * u, join = StrokeJoin.Round))
}

fun DrawScope.backArrow(c: Color) {
    val p = Path().apply { moveTo(size.width * .66f, size.height * .14f); lineTo(size.width * .3f, size.height * .5f); lineTo(size.width * .66f, size.height * .86f) }
    drawPath(p, c, style = Stroke(size.width * .1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
