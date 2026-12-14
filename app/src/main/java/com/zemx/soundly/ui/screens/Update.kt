package com.zemx.soundly.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zemx.soundly.ui.components.Pill
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.util.UpdateInfo
import com.zemx.soundly.util.Updater
import kotlinx.coroutines.launch

/**
 * The update prompt. [required] covers the whole screen and cannot be dismissed (the installed build is older than minVersionCode);
 * otherwise it is a card at the bottom that can be closed. Steps: download with progress (resumes), sha256 check, then Install.
 */
@Composable
fun UpdateOverlay(info: UpdateInfo, required: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    var state by remember { mutableStateOf(if (Updater.apkFile(ctx).exists() && info.sha256.isNotBlank() && Updater.sha256(Updater.apkFile(ctx)) == info.sha256) "ready" else "idle") }
    var error by remember { mutableStateOf<String?>(null) }
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().clip(com.zemx.soundly.ui.theme.SS.Xl).background(SC.SurfaceHigh).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt(if (required) "Update required" else "Update available", ST.HeadlineMd)
            Txt("Soundly ${info.versionName}" + if (required) " is needed to keep going." else " is ready.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
            if (info.notes.isNotBlank()) Txt(info.notes, ST.BodyMd, maxLines = 6)
            if (info.changes.isNotEmpty()) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt("Kya naya hai", ST.TitleMd, SC.Primary)
                    info.changes.forEach { item ->
                        Txt("• $item", ST.BodyMd, SC.OnSurface, maxLines = 3)
                    }
                }
            }
            if (state == "downloading") Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(SC.Surface)) { Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(8.dp).clip(CircleShape).background(SC.Primary)) }
            if (state == "ready" && !Updater.canInstall(ctx)) Txt("Android will ask you to allow Soundly to install apps once. Tap Install, switch it on, then come back and tap Install again.", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 4)
            error?.let { Txt(it, ST.LabelMd, SC.Error, maxLines = 3) }
            when (state) {
                "ready" -> Pill("Install", { if (Updater.canInstall(ctx)) Updater.install(ctx) else Updater.openInstallPermission(ctx) }, icon = "system_update", filledIcon = true)
                "downloading" -> Txt("Downloading… ${(progress * 100).toInt()}%", ST.LabelLg, SC.Primary)
                else -> Pill(if (error != null) "Try again" else "Download", {
                    state = "downloading"; error = null
                    scope.launch { if (Updater.download(ctx, info) { progress = it }) state = "ready" else { state = "idle"; error = "The download did not complete or failed its check. Try again." } }
                }, icon = "download")
            }
            if (!required) Pill("Not now", onDismiss, kind = 1)
        }
    }
    if (required) Box(Modifier.fillMaxSize().background(SC.Graphite).padding(24.dp), contentAlignment = Alignment.Center) { body() }
    else Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.BottomCenter) { body() }
}
