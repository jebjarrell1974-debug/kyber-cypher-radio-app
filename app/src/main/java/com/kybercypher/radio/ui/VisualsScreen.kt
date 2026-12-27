package com.kybercypher.radio.ui

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.util.UnstableApi
import com.kybercypher.radio.Air
import com.kybercypher.radio.RadioApp
import com.kybercypher.radio.Song
import com.kybercypher.radio.visual.Look
import com.kybercypher.radio.visual.VisualizerView
import kotlinx.coroutines.delay

/** Full screen. Swipe for another look, tap for the song and the way out. */
@OptIn(UnstableApi::class)
@Composable
fun VisualsScreen(
    app: RadioApp, air: Air, song: Song?, onToggle: () -> Unit, onFullScreen: (Boolean) -> Unit, onClose: () -> Unit,
) {
    val looks = Look.entries
    var at by rememberSaveable { mutableIntStateOf(app.settings.look.mod(looks.size)) }
    var shown by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    var broken by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onFullScreen(true); onDispose { onFullScreen(false) } }
    LaunchedEffect(touches, shown) { if (shown) { delay(3_500); shown = false } }

    fun go(step: Int) {
        at = (at + step).mod(looks.size)
        app.settings.look = at
        shown = true
        touches++
    }

    val context = LocalContext.current
    val view = remember { VisualizerView(context, app.tap) { broken = true } }
    LifecycleResumeEffect(view) {
        view.onResume()
        onPauseOrDispose { view.onPause() }
    }

    Box(Modifier.fillMaxSize().background(Kc.void)) {
        AndroidView({ view }, Modifier.fillMaxSize(), update = { it.look = looks[at]; it.playing = air == Air.ON })

        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { shown = !shown; touches++ } }
                .pointerInput(Unit) {
                    var travel = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { travel = 0f },
                        onDragEnd = { if (kotlin.math.abs(travel) > 56.dp.toPx()) go(if (travel < 0) 1 else -1) },
                    ) { change, by -> change.consume(); travel += by }
                }
                .semantics {
                    contentDescription = "Visuals, ${looks[at].title}"
                    customActions = listOf(
                        CustomAccessibilityAction("Next look") { go(1); true },
                        CustomAccessibilityAction("Previous look") { go(-1); true },
                    )
                },
        )

        AnimatedVisibility(shown || broken || air == Air.OFF, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Kc.void.copy(alpha = 0.8f), Color.Transparent)))
                        .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 14.dp).height(64.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClose)
                            .semantics { contentDescription = "Close visuals" },
                        Alignment.Center,
                    ) { Canvas(Modifier.size(28.dp)) { backArrow(Kc.bone) } }
                    Column {
                        Words(looks[at].title, Kc.title(20.sp))
                        Words(if (broken) "This phone can't draw the visuals." else "Swipe for another look", Kc.copy(15.sp))
                    }
                }
                Column(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Kc.void.copy(alpha = 0.88f))))
                        .windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 22.dp, end = 22.dp, top = 60.dp, bottom = 20.dp),
                ) {
                    if (song != null) {
                        val (title, version) = song.split
                        BigTitle(title, max = 34.sp, lines = 2)
                        val under = listOfNotNull(version, song.artist.takeIf { it.isNotEmpty() }).joinToString(", ")
                        if (under.isNotEmpty()) Words(under, Kc.copy(18.sp), Modifier.padding(top = 4.dp), lines = 1)
                    }
                    if (air == Air.OFF) {
                        Spacer(Modifier.height(16.dp))
                        PlayKey(false, onToggle, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
