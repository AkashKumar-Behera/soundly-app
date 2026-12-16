package com.zemx.soundly.ui.screens

import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.ChatMediaCache
import com.zemx.soundly.data.GifItem
import com.zemx.soundly.ui.components.MIcon
import com.zemx.soundly.ui.components.Pill
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.tap
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/**
 * Pro-gated Sticker & GIF picker sheet for Direct Chat and Jam Chat.
 * - Stickers tab: SAF folder picker (imports .webp files, SHA-256 dedupe, uploads once to /api/chat-media/stickers).
 * - GIFs tab: trending & search via /api/gifs/search?q= (GIPHY proxy).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatMediaPickerSheet(
    vm: AppVm,
    onDismiss: () -> Unit,
    onSendSticker: (sha: String) -> Unit,
    onSendGif: (gif: GifItem) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember { ChatMediaCache(ctx) }
    val isPro = vm.user.isPro
    var tab by remember { mutableIntStateOf(0) } // 0 = Stickers, 1 = GIFs
    var stickers by remember { mutableStateOf(cache.listLocalStickerShas()) }
    var importing by remember { mutableStateOf(false) }

    var gifQuery by remember { mutableStateOf("") }
    var gifs by remember { mutableStateOf<List<GifItem>>(emptyList()) }
    var gifLoading by remember { mutableStateOf(false) }
    var gifUnavailable by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            val imported = withContext(Dispatchers.IO) {
                var count = 0
                runCatching {
                    val childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(
                        treeUri,
                        android.provider.DocumentsContract.getTreeDocumentId(treeUri),
                    )
                    ctx.contentResolver.query(
                        childrenUri,
                        arrayOf(
                            android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        ),
                        null, null, null,
                    )?.use { c ->
                        while (c.moveToNext() && count < 40) {
                            val docId = c.getString(0) ?: continue
                            val name = c.getString(1) ?: ""
                            if (!name.endsWith(".webp", ignoreCase = true)) continue
                            val docUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val bytes = ctx.contentResolver.openInputStream(docUri)?.use { it.readBytes() } ?: continue
                            if (bytes.isEmpty() || bytes.size > 512 * 1024) continue
                            val sha = ChatMediaCache.sha256(bytes)
                            cache.saveSticker(sha, bytes)
                            uploadBytesToApi(vm, "/api/chat-media/stickers", "image/webp", bytes)
                            count++
                        }
                    }
                }
                count
            }
            stickers = cache.listLocalStickerShas()
            importing = false
            vm.say(if (imported > 0) "Imported $imported stickers" else "No .webp stickers found in folder")
        }
    }

    LaunchedEffect(tab, gifQuery, isPro) {
        if (tab != 1 || !isPro) return@LaunchedEffect
        if (gifQuery.isNotBlank()) delay(260)
        gifLoading = true
        val res = runCatching {
            val path = "/api/gifs/search?q=${java.net.URLEncoder.encode(gifQuery.trim(), "UTF-8")}"
            val root = vm.api.call("GET", path)
            val obj = root as? JsonObject
            if (obj?.get("error")?.toString()?.contains("gif_unavailable") == true) {
                gifUnavailable = true
                emptyList()
            } else {
                val arr = (obj?.get("results") as? kotlinx.serialization.json.JsonArray).orEmpty()
                arr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = (o["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                    val url = (o["url"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                    val prev = (o["previewUrl"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: url
                    val title = (o["title"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                    GifItem(id, title, prev, url, 200, 200)
                }
            }
        }.getOrDefault(emptyList())
        gifs = res
        gifLoading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SC.Surface,
        shape = SS.SheetTop,
        scrimColor = SC.Scrim.copy(alpha = 0.6f),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!isPro) {
                Txt("Stickers & GIFs are a Pro feature", ST.HeadlineMd)
                Txt("Upgrade to Soundly Pro to import custom sticker packs, search GIPHY GIFs, and send voice notes.", ST.BodyMd, SC.OnSurfaceVariant)
                Pill("Got it", onDismiss, Modifier.fillMaxWidth())
            } else {
                Row(
                    Modifier.fillMaxWidth().clip(SS.Full).background(SC.SurfaceHigh).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("Stickers", "GIFs").forEachIndexed { i, label ->
                        if (i == 1 && gifUnavailable) return@forEachIndexed
                        Box(
                            Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(SS.Full)
                                .background(if (tab == i) SC.Primary else androidx.compose.ui.graphics.Color.Transparent)
                                .tap({ tab = i }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Txt(label, ST.LabelLg, if (tab == i) SC.OnPrimary else SC.OnSurface)
                        }
                    }
                }

                if (tab == 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Txt("${stickers.size} stickers", ST.LabelMd, SC.OnSurfaceVariant)
                        Pill(
                            text = if (importing) "Importing..." else "Import folder",
                            onClick = { if (!importing) folderPicker.launch(null) },
                            kind = 1,
                            height = 34.dp,
                            hPad = 14.dp,
                            textStyle = ST.LabelSm,
                        )
                    }
                    if (stickers.isEmpty()) {
                        Txt("Tap \"Import folder\" to pick a folder of .webp stickers (e.g. WhatsApp Stickers).", ST.BodyMd, SC.OnSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(stickers, key = { it }) { sha ->
                                AsyncImage(
                                    model = cache.stickerFile(sha),
                                    contentDescription = "Sticker",
                                    modifier = Modifier.size(76.dp).tap({
                                        onSendSticker(sha)
                                        onDismiss()
                                    }),
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        Modifier.fillMaxWidth().height(44.dp).clip(SS.Full).background(SC.SurfaceHigh)
                            .border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (gifQuery.isEmpty()) Txt("Search GIFs (GIPHY)...", ST.BodyMd, SC.OnSurfaceVariant)
                        BasicTextField(
                            value = gifQuery,
                            onValueChange = { gifQuery = it },
                            singleLine = true,
                            textStyle = ST.BodyMd.copy(color = SC.OnSurface),
                            cursorBrush = SolidColor(SC.Primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (gifLoading && gifs.isEmpty()) {
                        Txt("Loading GIFs...", ST.BodyMd, SC.OnSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(gifs, key = { it.id }) { g ->
                                AsyncImage(
                                    model = g.previewUrl,
                                    contentDescription = g.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(110.dp).clip(SS.Md).tap({
                                        onSendGif(g)
                                        onDismiss()
                                    }),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Hold-to-record voice note button with slide-left to cancel, timer, AAC m4a recording, and upload.
 */
@Composable
fun VoiceRecordButton(
    vm: AppVm,
    peerId: String,
    onVoiceSent: (voiceId: String, durationSec: Int) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var cancelled by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var outFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(recording) {
        if (!recording) { elapsedSec = 0; return@LaunchedEffect }
        while (recording && elapsedSec < 120) {
            delay(1000)
            elapsedSec++
        }
    }

    fun stopAndFinish(shouldSend: Boolean) {
        val rec = recorder
        val file = outFile
        val dur = elapsedSec.coerceAtLeast(1)
        recorder = null
        outFile = null
        recording = false
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        if (shouldSend && file != null && file.exists() && file.length() > 0) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                val id = withContext(Dispatchers.IO) {
                    uploadBytesToApi(vm, "/api/chat-media/voice?to=$peerId", "audio/mp4", bytes)
                }
                file.delete()
                if (id != null) onVoiceSent(id, dur)
                else vm.say("Could not upload voice note")
            }
        } else {
            file?.delete()
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (recording) {
            Txt(
                text = if (cancelled) "Release to cancel" else "${elapsedSec}s · ← Slide",
                ST.LabelSm,
                if (cancelled) SC.Error else SC.Primary,
            )
        }
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (recording) SC.Primary else SC.SurfaceHigh)
                .pointerInput(vm.user.isPro) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            if (!vm.user.isPro) {
                                vm.say("Voice notes are a Pro feature")
                                return@detectDragGesturesAfterLongPress
                            }
                            cancelled = false
                            val f = File(ctx.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
                            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
                            val ok = runCatching {
                                r.setAudioSource(MediaRecorder.AudioSource.MIC)
                                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                r.setAudioSamplingRate(44100)
                                r.setAudioEncodingBitRate(96000)
                                r.setOutputFile(f.absolutePath)
                                r.prepare()
                                r.start()
                                true
                            }.getOrDefault(false)
                            if (ok) {
                                recorder = r
                                outFile = f
                                recording = true
                            } else {
                                runCatching { r.release() }
                                vm.say("Microphone permission required for voice notes")
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (dragAmount.x < -12f) cancelled = true
                        },
                        onDragEnd = {
                            if (recording) stopAndFinish(!cancelled)
                        },
                        onDragCancel = {
                            if (recording) stopAndFinish(false)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            MIcon("mic", 20.dp, if (recording) SC.OnPrimary else SC.OnSurface)
        }
    }
}

private fun uploadBytesToApi(vm: AppVm, path: String, mime: String, bytes: ByteArray): String? {
    val req = Request.Builder()
        .url("${vm.api.base}$path")
        .post(bytes.toRequestBody(mime.toMediaType()))
        .build()
    return runCatching {
        vm.api.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            val match = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"").find(body)
            match?.groupValues?.getOrNull(1)
        }
    }.getOrNull()
}
