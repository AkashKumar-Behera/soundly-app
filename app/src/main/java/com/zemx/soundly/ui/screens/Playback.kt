package com.zemx.soundly.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST

@Composable
private fun Sl(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, steps: Int = 0) =
    Slider(value, onChange, valueRange = range, steps = steps, colors = SliderDefaults.colors(thumbColor = SC.Primary, activeTrackColor = SC.Primary, inactiveTrackColor = SC.SurfaceHighest))

/** Settings > Playback and sound: equalizer (presets and bands), bass, loudness, fade between songs, streaming quality and data saver. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSheet(vm: AppVm, onDismiss: () -> Unit) {
    val eq = vm.player.eq
    var preset by remember { mutableStateOf(vm.session.eqPreset) }
    var levels by remember { mutableStateOf(eq.levels()) }
    var bass by remember { mutableFloatStateOf(vm.session.eqBass.toFloat()) }
    var loud by remember { mutableFloatStateOf(vm.session.eqLoud.toFloat()) }
    var fade by remember { mutableFloatStateOf(vm.session.fadeSec.toFloat()) }
    var quality by remember { mutableStateOf(vm.session.quality) }
    var wifiStream by remember { mutableStateOf(vm.session.streamWifiOnly) }
    var saver by remember { mutableStateOf(vm.session.dataSaver) }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt("Playback and sound", ST.HeadlineMd)

            SectionTitle("Equalizer")
            if (!eq.available) Txt("This phone does not offer an equalizer for this player yet. Start a song and open this again.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
            else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Pill("Off", { eq.off(); preset = "off" }, kind = if (preset == "off") 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) }
                    items(eq.presets) { p -> Pill(p, { eq.usePreset(p); preset = p; levels = eq.levels() }, kind = if (preset == p) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) }
                }
                levels.forEachIndexed { i, l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt(eq.centerHz(i).let { if (it >= 1000) "${it / 1000} kHz" else "$it Hz" }, ST.LabelMd, SC.OnSurfaceVariant, Modifier.width(64.dp))
                        Sl(l.toFloat(), eq.minLevel.toFloat()..eq.maxLevel.toFloat(), { v -> levels = levels.toMutableList().also { it[i] = v.toInt() }; eq.setBand(i, v.toInt()); preset = "Custom" })
                    }
                }
                Txt("Bass boost", ST.LabelLg); Sl(bass, 0f..1000f, { bass = it; eq.setBass(it.toInt()); preset = vm.session.eqPreset })
                Txt("Loudness", ST.LabelLg); Sl(loud, 0f..1000f, { loud = it; eq.setLoud(it.toInt()); preset = vm.session.eqPreset })
            }

            SectionTitle("Between songs")
            Txt("Gapless playback is always on. Fade: ${if (fade.toInt() == 0) "off" else "${fade.toInt()} s"} (the end of a song fades out as the next fades in, one player; not an overlap)", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
            Sl(fade, 0f..12f, { fade = it; vm.session.fadeSec = it.toInt() }, steps = 11)

            SectionTitle("Streaming")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf("auto", "normal", "high")) { q -> Pill(q.replaceFirstChar { it.uppercase() }, { quality = q; vm.session.quality = q }, kind = if (quality == q) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) } }
            Txt("Quality applies where the source offers it. The Soundly server serves one file per song today, so this changes nothing there yet.", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 3)
            SettingRow("wifi", "Stream on Wi-Fi only", "Songs that are not saved wait for Wi-Fi", trailing = { SoundlySwitch(wifiStream, { wifiStream = it; vm.session.streamWifiOnly = it }, "Stream on Wi-Fi only") })
            SettingRow("data_saver_on", "Data saver", "On mobile data: no visualizer, no pre-loading", trailing = { SoundlySwitch(saver, { saver = it; vm.session.dataSaver = it }, "Data saver") })
        }
    }
}

/** Sleep timer: 5 to 60 minutes, end of song, or a custom number of minutes. The last 10 seconds fade out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepSheet(vm: AppVm, onDismiss: () -> Unit) {
    val ui by vm.player.ui.collectAsState()
    var custom by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt("Sleep timer", ST.HeadlineMd)
            Txt(ui.sleep?.let { "Stops in $it" } ?: "Off", ST.BodyMd, if (ui.sleep != null) SC.Primary else SC.OnSurfaceVariant)
            listOf(listOf(5, 10, 15), listOf(30, 45, 60)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { m -> Pill("$m min", { vm.player.setSleep(m); onDismiss() }, Modifier.weight(1f), kind = 1) } }
            }
            Pill("End of song", { vm.player.setSleepEndOfSong(); onDismiss() }, Modifier.fillMaxWidth(), kind = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(custom, { custom = it.filter(Char::isDigit).take(3) }, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = androidx.compose.ui.graphics.SolidColor(SC.Primary),
                    modifier = Modifier.weight(1f).height(48.dp).androidx_bg())
                Pill("Set custom minutes", { custom.toIntOrNull()?.takeIf { it > 0 }?.let { vm.player.setSleep(it); onDismiss() } }, kind = 0)
            }
            if (ui.sleep != null) Pill("Turn off timer", { vm.player.cancelSleep(); onDismiss() }, Modifier.fillMaxWidth(), kind = 1)
        }
    }
}

private fun Modifier.androidx_bg(): Modifier = this.then(Modifier.background(SC.SurfaceHigh, SS.Full).padding(horizontal = 16.dp, vertical = 12.dp))
