package com.kybercypher.radio.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kybercypher.radio.RadioApp
import com.kybercypher.radio.audio.EqBands
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundScreen(app: RadioApp, toSleep: Boolean, onBack: () -> Unit) {
    val gains by app.settings.gains.collectAsStateWithLifecycle()
    val wifiOnly by app.settings.wifiOnly.collectAsStateWithLifecycle()
    val sleepAt by app.sleepAt.collectAsStateWithLifecycle()

    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { if (toSleep) scroll.animateScrollTo(scroll.maxValue) }

    Box(
        Modifier.fillMaxSize().background(Kc.void).pointerInput(Unit) { detectTapGestures { } },
        Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 22.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                    Alignment.CenterStart,
                ) { Canvas(Modifier.size(26.dp)) { backArrow(Kc.text) } }
                Words("Sound", Kc.title(27.sp))
            }

            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(9.dp), Arrangement.spacedBy(9.dp)) {
                EqBands.PRESETS.forEach { (name, preset) -> Chip(name, gains == preset) { app.setGains(preset) } }
            }

            Row(Modifier.fillMaxWidth().padding(top = 22.dp), Arrangement.spacedBy(6.dp)) {
                EqBands.HZ.forEachIndexed { i, hz ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Band(hz, gains[i], Modifier.fillMaxWidth().height(230.dp)) { v ->
                            app.setGains(app.settings.gains.value.toMutableList().also { it[i] = v })
                        }
                        Words(short(hz), Kc.copy(13.sp), Modifier.padding(top = 8.dp), lines = 1, align = TextAlign.Center)
                    }
                }
            }

            Words("Sleep timer", Kc.head(21.sp, Kc.bone), Modifier.padding(top = 28.dp))
            Words(sleepWords(sleepAt), Kc.copy(17.sp), Modifier.padding(top = 2.dp, bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Chip("Off", sleepAt == null) { app.sleepIn(null) }
                listOf(15 to "15 min", 30 to "30 min", 60 to "1 hour").forEach { (m, name) -> Chip(name, false) { app.sleepIn(m) } }
            }

            Words("Data", Kc.head(21.sp, Kc.bone), Modifier.padding(top = 28.dp))
            Words("About 58 MB an hour.", Kc.copy(17.sp), Modifier.padding(top = 2.dp))
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).height(56.dp).clip(RoundedCornerShape(12.dp))
                    .toggleable(wifiOnly, role = Role.Switch) {
                        app.settings.setWifiOnly(it)
                        if (!it) app.heldForWifi.value = false
                    },
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                Words("Only play on Wi-Fi", Kc.copy(19.sp, Kc.bone, medium = true))
                Canvas(Modifier.size(56.dp, 32.dp)) {
                    drawRoundRect(if (wifiOnly) Kc.violet else Kc.violetDim, cornerRadius = CornerRadius(size.height / 2))
                    val r = size.height * 0.34f
                    drawCircle(Kc.bone, r, Offset(if (wifiOnly) size.width - size.height / 2 else size.height / 2, size.height / 2))
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun sleepWords(at: Long?): String {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(at) { while (at != null) { now = SystemClock.elapsedRealtime(); delay(5_000) } }
    if (at == null) return "Fades out, then stops."
    val min = ((at - now) / 60_000f).roundToInt()
    return if (min <= 1) "Stops in about a minute." else "Stops in $min minutes."
}

private fun short(hz: Float) = if (hz >= 1000) "${(hz / 1000).toInt()}k" else "${hz.toInt()}"

@Composable
private fun Chip(name: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(48.dp).clip(RoundedCornerShape(11.dp)).background(if (on) Kc.violet else Kc.plate)
            .selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 17.dp),
        Alignment.Center,
    ) { Words(name, Kc.copy(17.sp, if (on) Kc.void else Kc.text, medium = true)) }
}

@Composable
private fun Band(hz: Float, gain: Float, modifier: Modifier, onChange: (Float) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val range = EqBands.RANGE_DB
    fun at(y: Float, h: Float): Float {
        val db = ((0.5f - y / h) * 2 * range * 1.06f).coerceIn(-range, range)
        // Snaps to whole steps, and to flat when you're close.
        return db.roundToInt().toFloat()
    }
    Canvas(
        modifier
            .pointerInput(Unit) { detectTapGestures { change(at(it.y, size.height.toFloat())) } }
            .pointerInput(Unit) {
                detectVerticalDragGestures { p, _ -> p.consume(); change(at(p.position.y, size.height.toFloat())) }
            }
            .semantics {
                contentDescription = "${short(hz)} hertz"
                stateDescription = "${gain.toInt()} decibels"
                progressBarRangeInfo = ProgressBarRangeInfo(gain, -range..range, 17)
                setProgress { change(it.roundToInt().toFloat().coerceIn(-range, range)); true }
            },
    ) {
        val w = 20.dp.toPx().coerceAtMost(size.width)
        val x = (size.width - w) / 2
        val mid = size.height / 2
        val knob = 12.dp.toPx()
        val y = mid - gain / range * (mid - knob / 2)
        drawRoundRect(Kc.violetDim.copy(alpha = 0.55f), Offset(x, 0f), Size(w, size.height), CornerRadius(5.dp.toPx()))
        drawRect(Kc.violet, Offset(x, minOf(mid, y)), Size(w, maxOf(2.dp.toPx(), kotlin.math.abs(y - mid))))
        drawRoundRect(Kc.bone, Offset(x - 4.dp.toPx(), y - knob / 2), Size(w + 8.dp.toPx(), knob), CornerRadius(4.dp.toPx()))
    }
}
