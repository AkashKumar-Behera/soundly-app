package com.zemx.soundly.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Your other devices (web tabs, other phones), same list the web shows: play there, play here, or control what is playing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSheet(vm: AppVm, onDismiss: () -> Unit) {
    val link = vm.devices
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt("Connect to a device", ST.HeadlineMd)
            Row(Modifier.fillMaxWidth().clip(SS.Lg).background(SC.SurfaceHigh).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                MIcon("smartphone", 24.dp, SC.Primary, filled = link.remoteId == null)
                Column(Modifier.weight(1f)) { Txt("This phone", ST.TitleMd); Txt(if (link.remoteId == null) "Playing here" else "Controlling ${link.remote?.name ?: "another device"}", ST.LabelMd, SC.OnSurfaceVariant) }
                if (link.remoteId != null) Pill("Play here", { link.playHere(link.remoteId!!) }, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd)
            }
            if (link.devices.isEmpty()) Txt("No other devices are online. Open Soundly on the web or another phone with the same account.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 4)
            link.devices.forEach { d ->
                val st = d.state
                Column(Modifier.fillMaxWidth().clip(SS.Lg).background(SC.SurfaceHigh).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        MIcon(if (d.kind == "computer") "laptop" else if (d.kind == "tablet") "tablet" else "smartphone", 24.dp, if (st?.playing == true) SC.Primary else SC.OnSurfaceVariant, filled = st?.playing == true)
                        Column(Modifier.weight(1f)) {
                            Txt(d.name, ST.TitleMd, maxLines = 1)
                            Txt(if (d.away) "Offline · plays when you open the app there" else if (st != null) (if (st.playing) "Playing" else "Paused") + " · ${st.title}" else "Ready", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pill("Play there", { link.playOn(d.id); onDismiss() }, kind = 0, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd)
                        if (st != null && !d.away) {
                            Pill("Play here", { link.playHere(d.id); onDismiss() }, kind = 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd)
                            IconBtn("skip_previous", "Previous", { link.control(d.id, "prev") }, tint = SC.OnSurface, box = 40.dp)
                            IconBtn(if (st.playing) "pause" else "play_arrow", if (st.playing) "Pause" else "Resume", { link.control(d.id, "toggle") }, tint = SC.OnSurface, box = 40.dp)
                            IconBtn("skip_next", "Next", { link.control(d.id, "next") }, tint = SC.OnSurface, box = 40.dp)
                        }
                    }
                    if (!d.away) {
                        var vol by remember(d.id) { mutableFloatStateOf(0.8f) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MIcon("volume_up", 18.dp, SC.OnSurfaceVariant)
                            Slider(
                                value = vol,
                                onValueChange = { v -> vol = v; link.control(d.id, "volume", buildJsonObject { put("volume", v.toDouble()) }) },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(thumbColor = SC.Primary, activeTrackColor = SC.Primary, inactiveTrackColor = SC.SurfaceHighest),
                            )
                        }
                    }
                }
            }
        }
    }
}
