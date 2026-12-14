package com.zemx.soundly.ui.screens

import androidx.compose.foundation.layout.width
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
        Column(Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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

            SectionTitle("Behind the player")
            var visual by remember { mutableStateOf(vm.visualMode) }
            val micAsk = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (ok) { visual = "visualizer"; vm.updateVisualMode("visualizer") } else vm.say("The visualizer needs the microphone permission") }
            val ctx2 = androidx.compose.ui.platform.LocalContext.current
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("off" to "Off", "animated" to "Animated cover", "visualizer" to "Visualizer")) { (k, l) ->
                    Pill(l, {
                        if (k == "visualizer" && androidx.core.content.ContextCompat.checkSelfPermission(ctx2, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) micAsk.launch(android.Manifest.permission.RECORD_AUDIO)
                        else { visual = k; vm.updateVisualMode(k) }
                    }, kind = if (visual == k) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd)
                }
            }
            SectionTitle("Streaming")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf("auto", "normal", "high")) { q -> Pill(q.replaceFirstChar { it.uppercase() }, { quality = q; vm.session.quality = q }, kind = if (quality == q) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) } }
            Txt("Quality applies where the source offers it (such as YouTube streams). The Soundly server serves one file per song today.", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 3)
            SettingRow("wifi", "Stream on Wi-Fi only", "Songs that are not saved wait for Wi-Fi", trailing = { SoundlySwitch(wifiStream, { wifiStream = it; vm.session.streamWifiOnly = it }, "Stream on Wi-Fi only") })
            SettingRow("data_saver_on", "Data saver", "On mobile data: lower stream bitrate, no visualizer, no pre-loading", trailing = { SoundlySwitch(saver, { saver = it; vm.updateDataSaver(it) }, "Data saver") })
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
                Box(Modifier.weight(1f).height(48.dp).androidx_bg(), contentAlignment = Alignment.CenterStart) {
                    if (custom.isEmpty()) Txt("Minutes", ST.BodyLg, SC.OnSurfaceVariant)
                    androidx.compose.foundation.text.BasicTextField(custom, { custom = it.filter(Char::isDigit).take(3) }, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = androidx.compose.ui.graphics.SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
                }
                Pill("Set custom minutes", { custom.toIntOrNull()?.takeIf { it > 0 }?.let { vm.player.setSleep(it); onDismiss() } }, kind = 0)
            }
            if (ui.sleep != null) Pill("Turn off timer", { vm.player.cancelSleep(); onDismiss() }, Modifier.fillMaxWidth(), kind = 1)
        }
    }
}

private fun Modifier.androidx_bg(): Modifier = this.then(Modifier.background(SC.SurfaceHigh, SS.Full).padding(horizontal = 16.dp, vertical = 12.dp))

/** Settings > Alarm: time, days, what to play, volume ramp and snooze. See README for battery-saver caveats. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmSheet(vm: AppVm, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val s = vm.session
    var on by remember { mutableStateOf(s.alarmOn) }
    var minutes by remember { mutableIntStateOf(s.alarmMinutes) }
    var days by remember { mutableIntStateOf(s.alarmDays) }
    var source by remember { mutableStateOf(s.alarmSource) }
    var ramp by remember { mutableFloatStateOf(s.alarmRampSec.toFloat()) }
    var snooze by remember { mutableIntStateOf(s.alarmSnooze) }
    var picking by remember { mutableStateOf(false) }
    var exactOk by remember { mutableStateOf(com.zemx.soundly.alarm.Alarm.canScheduleExact(ctx)) }
    fun askExact() {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            runCatching {
                ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${ctx.packageName}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
    fun save() {
        s.alarmOn = on; s.alarmMinutes = minutes; s.alarmDays = days; s.alarmSource = source; s.alarmRampSec = ramp.toInt(); s.alarmSnooze = snooze
        exactOk = com.zemx.soundly.alarm.Alarm.canScheduleExact(ctx)
        if (on && !exactOk) { askExact(); vm.say("Allow exact alarms so Soundly can wake you on time") }
        com.zemx.soundly.alarm.Alarm.schedule(ctx, s)
    }
    val names = listOf("M", "T", "W", "T", "F", "S", "S")
    ModalBottomSheet(
        onDismissRequest = { save(); onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt("Alarm", ST.HeadlineMd)
            SettingRow("alarm", "Wake-up alarm", com.zemx.soundly.alarm.Alarm.nextTrigger(minutes, days)?.let { "Next: " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(it)) } ?: "Pick a day", trailing = { SoundlySwitch(on, { on = it; save() }, "Alarm") })
            if (!exactOk) Pill("Allow exact alarms in Android settings", { askExact() }, Modifier.fillMaxWidth(), kind = 1, icon = "schedule", textStyle = ST.LabelMd)
            Txt("%02d:%02d".format(minutes / 60, minutes % 60), ST.DisplayLgMobile, SC.Primary, Modifier.tap({ picking = true }, 0.97f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                names.forEachIndexed { i, n -> Pill(n, { days = days xor (1 shl i); save() }, Modifier.weight(1f), kind = if (days shr i and 1 == 1) 0 else 1, height = 40.dp, hPad = 0.dp, textStyle = ST.LabelMd) }
            }
            Txt("Plays", ST.LabelLg)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Pill("Liked songs", { source = "liked"; s.alarmSongTitle = "Liked songs"; save() }, kind = if (source == "liked") 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) }
                item { Pill("Recently played", { source = "recent"; s.alarmSongTitle = "Recently played"; save() }, kind = if (source == "recent") 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) }
                vm.player.ui.value.song?.takeIf { !it.demo }?.let { cur -> item { Pill("Song: ${cur.title.take(18)}", { source = cur.id; s.alarmSongTitle = cur.title; save() }, kind = if (source == cur.id) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) } }
                items(vm.playlists.filter { !it.demo }.take(12), key = { it.id }) { pl ->
                    val k = "pl:${pl.id}"
                    Pill(pl.title.take(20), { source = k; s.alarmSongTitle = pl.title; save() }, kind = if (source == k) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd)
                }
            }
            if (source != "liked" && source != "recent") Txt("Selected: ${s.alarmSongTitle.ifBlank { "chosen song or playlist" }}", ST.LabelMd, SC.OnSurfaceVariant)
            Txt("Volume ramp: ${ramp.toInt()} s", ST.LabelLg); Sl(ramp, 5f..120f, { ramp = it }, steps = 0)
            Txt("Snooze", ST.LabelLg)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf(5, 9, 10, 15)) { m -> Pill("$m min", { snooze = m; save() }, kind = if (snooze == m) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) } }
            Txt("If the song cannot load (offline), the phone's alarm tone plays instead. On Xiaomi/MIUI and other battery savers, allow Soundly to run in the background and autostart so the alarm can fire.", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 5)
        }
    }
    if (picking) {
        val st = androidx.compose.material3.rememberTimePickerState(minutes / 60, minutes % 60, true)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { picking = false }, containerColor = SC.SurfaceHigh,
            text = { androidx.compose.material3.TimePicker(st) },
            confirmButton = { Txt("Set", ST.LabelLg, SC.Primary, Modifier.tap({ minutes = st.hour * 60 + st.minute; picking = false; save() }, 0.95f).padding(12.dp)) },
            dismissButton = { Txt("Cancel", ST.LabelLg, SC.OnSurface, Modifier.tap({ picking = false }, 0.95f).padding(12.dp)) },
        )
    }
}

/** Full-screen overlay shown when the wake-up alarm is ringing so the user can Stop or Snooze with one tap. */
@Composable
fun AlarmRingingOverlay(vm: AppVm) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val ui by vm.player.ui.collectAsState()
    Box(Modifier.fillMaxSize().background(SC.Graphite).statusBarsPadding().navigationBarsPadding().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            MIcon("alarm", 56.dp, SC.Primary, filled = true)
            Txt("Wake up", ST.DisplayLgMobile)
            Txt(ui.song?.title ?: vm.session.alarmSongTitle.ifBlank { "Soundly alarm" }, ST.HeadlineMd, SC.OnSurfaceVariant, maxLines = 2)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill("Snooze ${vm.session.alarmSnooze} min", { com.zemx.soundly.alarm.Alarm.snooze(ctx, vm.session) }, Modifier.weight(1f), kind = 1, icon = "snooze")
                Pill("Stop", { com.zemx.soundly.alarm.Alarm.stopSound(ctx) }, Modifier.weight(1f), kind = 0, icon = "alarm_off")
            }
        }
    }
}
