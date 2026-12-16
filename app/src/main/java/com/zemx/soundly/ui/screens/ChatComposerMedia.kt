package com.zemx.soundly.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
 * Hold-to-record voice note button with runtime RECORD_AUDIO permission,
 * slide-left to cancel, timer, mono AAC m4a recording, local cache save, and upload.
 */
@Composable
fun VoiceRecordButton(
    vm: AppVm,
    peerId: String,
    onVoiceSent: (voiceId: String, durationSec: Int) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember(ctx) { ChatMediaCache(ctx) }
    var recording by remember { mutableStateOf(false) }
    var cancelled by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var outFile by remember { mutableStateOf<File?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var askedPermissionOnce by remember { mutableStateOf(false) }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            val act = ctx.findActivity()
            if (act != null && !ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.RECORD_AUDIO)) {
                showSettingsDialog = true
            } else {
                vm.say("Microphone permission required for voice notes")
            }
        }
    }

    fun requestMicPermissionIfNeeded(): Boolean {
        if (hasMicPermission()) return true
        val act = ctx.findActivity()
        if (askedPermissionOnce && act != null && !ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.RECORD_AUDIO)) {
            showSettingsDialog = true
        } else {
            askedPermissionOnce = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        return false
    }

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
                if (id != null) {
                    withContext(Dispatchers.IO) { runCatching { cache.saveVoice(id, bytes) } }
                    onVoiceSent(id, dur)
                } else {
                    vm.say("Could not upload voice note")
                }
            }
        } else {
            file?.delete()
        }
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = SC.Surface,
            title = { Txt("Microphone access needed", ST.HeadlineMd, SC.OnSurface) },
            text = {
                Txt(
                    "Soundly needs microphone permission to record voice notes. Enable it in app settings.",
                    ST.BodyMd,
                    SC.OnSurfaceVariant,
                    maxLines = 5,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSettingsDialog = false
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", ctx.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { ctx.startActivity(intent) }
                }) {
                    Txt("Open settings", ST.LabelLg, SC.Primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Txt("Cancel", ST.LabelLg, SC.OnSurfaceVariant)
                }
            },
        )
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
                    detectTapGestures(
                        onTap = {
                            if (!vm.user.isPro) {
                                vm.say("Voice notes are a Pro feature")
                                return@detectTapGestures
                            }
                            if (!requestMicPermissionIfNeeded()) return@detectTapGestures
                            vm.say("Hold to record voice note")
                        },
                    )
                }
                .pointerInput(vm.user.isPro) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            if (!vm.user.isPro) {
                                vm.say("Voice notes are a Pro feature")
                                return@detectDragGesturesAfterLongPress
                            }
                            if (!requestMicPermissionIfNeeded()) {
                                return@detectDragGesturesAfterLongPress
                            }
                            cancelled = false
                            val f = File(ctx.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
                            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
                            val ok = runCatching {
                                r.setAudioSource(MediaRecorder.AudioSource.MIC)
                                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                r.setAudioChannels(1)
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
                                vm.say("Could not start voice recording")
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

/**
 * Dedicated MediaPlayer controller for chat voice notes (separate from PlaybackService).
 * Ensures only one voice note plays at a time, pauses music during playback, and resumes it after.
 */
class VoiceNotePlayerController(
    private val vm: AppVm,
    private val cache: ChatMediaCache,
    private val scope: CoroutineScope,
) {
    var activeId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var loadingId by mutableStateOf<String?>(null)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    var durationMs by mutableIntStateOf(0)
        private set
    val expiredIds = mutableStateMapOf<String, Boolean>()

    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null
    private var musicWasPlaying = false

    fun toggle(voiceId: String, fallbackDurationSec: Int) {
        if (voiceId.isBlank() || expiredIds[voiceId] == true) return

        // Toggle pause/resume on the currently loaded voice note
        val currentMp = mediaPlayer
        if (activeId == voiceId && currentMp != null) {
            if (isPlaying) {
                runCatching { currentMp.pause() }
                isPlaying = false
                tickerJob?.cancel()
                tickerJob = null
                resumeMusicIfNeeded()
            } else {
                pauseMusicIfPlaying()
                runCatching { currentMp.start() }
                isPlaying = true
                startTicker(currentMp)
            }
            return
        }

        // Switch to another voice note
        stopPlayerOnly()
        loadingId = voiceId
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                if (cache.hasVoice(voiceId)) {
                    cache.voiceFile(voiceId)
                } else {
                    downloadVoiceNote(voiceId)
                }
            }
            if (loadingId == voiceId) loadingId = null
            if (file == null) return@launch

            startPlayback(voiceId, file, fallbackDurationSec)
        }
    }

    private fun downloadVoiceNote(voiceId: String): File? {
        val req = Request.Builder()
            .url("${vm.api.base}/api/chat-media/voice/$voiceId")
            .get()
            .build()
        return runCatching {
            vm.api.client.newCall(req).execute().use { resp ->
                if (resp.code == 410 || resp.code == 404) {
                    scope.launch(Dispatchers.Main) { expiredIds[voiceId] = true }
                    return null
                }
                if (!resp.isSuccessful) {
                    scope.launch(Dispatchers.Main) { vm.say("Could not load voice note") }
                    return null
                }
                val bytes = resp.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    scope.launch(Dispatchers.Main) { vm.say("Could not load voice note") }
                    return null
                }
                cache.saveVoice(voiceId, bytes)
            }
        }.onFailure {
            scope.launch(Dispatchers.Main) { vm.say("Could not load voice note") }
        }.getOrNull()
    }

    private fun startPlayback(voiceId: String, file: File, fallbackDurationSec: Int) {
        stopPlayerOnly()
        val mp = MediaPlayer()
        val ok = runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            true
        }.getOrDefault(false)

        if (!ok) {
            runCatching { mp.release() }
            vm.say("Could not play voice note")
            return
        }

        pauseMusicIfPlaying()
        mediaPlayer = mp
        activeId = voiceId
        durationMs = mp.duration.takeIf { it > 0 } ?: (fallbackDurationSec.coerceAtLeast(1) * 1000)
        positionMs = 0
        isPlaying = true

        mp.setOnCompletionListener {
            tickerJob?.cancel()
            tickerJob = null
            isPlaying = false
            positionMs = 0
            activeId = null
            runCatching { mp.release() }
            if (mediaPlayer === mp) mediaPlayer = null
            resumeMusicIfNeeded()
        }
        mp.setOnErrorListener { _, _, _ ->
            stopPlayerOnly()
            resumeMusicIfNeeded()
            true
        }

        runCatching { mp.start() }.onFailure {
            stopPlayerOnly()
            resumeMusicIfNeeded()
            return
        }
        startTicker(mp)
    }

    private fun startTicker(mp: MediaPlayer) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && isPlaying && mediaPlayer === mp) {
                positionMs = runCatching { mp.currentPosition }.getOrDefault(positionMs)
                delay(150)
            }
        }
    }

    private fun pauseMusicIfPlaying() {
        if (!musicWasPlaying && vm.player.ui.value.playing) {
            musicWasPlaying = true
            vm.player.setPlayingLocal(false)
        }
    }

    private fun resumeMusicIfNeeded() {
        if (musicWasPlaying) {
            musicWasPlaying = false
            vm.player.setPlayingLocal(true)
        }
    }

    private fun stopPlayerOnly() {
        tickerJob?.cancel()
        tickerJob = null
        val mp = mediaPlayer
        mediaPlayer = null
        activeId = null
        isPlaying = false
        positionMs = 0
        durationMs = 0
        runCatching { mp?.stop() }
        runCatching { mp?.release() }
    }

    fun release() {
        stopPlayerOnly()
        loadingId = null
        resumeMusicIfNeeded()
    }
}

private val VOICE_WAVE_BARS = floatArrayOf(0.35f, 0.7f, 0.5f, 0.9f, 0.6f, 0.4f, 0.85f, 1.0f, 0.65f, 0.45f, 0.8f, 0.55f, 0.95f, 0.5f, 0.7f, 0.4f)

private fun formatVoiceTime(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
fun VoiceNoteBubble(
    voiceId: String,
    durationSec: Int,
    isMine: Boolean,
    controller: VoiceNotePlayerController,
) {
    val isExpired = voiceId.isBlank() || controller.expiredIds[voiceId] == true
    val isActive = controller.activeId == voiceId
    val isPlaying = isActive && controller.isPlaying
    val isLoading = controller.loadingId == voiceId

    val fg = if (isMine) SC.OnPrimary else SC.OnSurface
    val mutedFg = if (isMine) SC.OnPrimary.copy(alpha = 0.7f) else SC.OnSurfaceVariant
    val bg = if (isMine) SC.Primary else SC.SurfaceHigh
    val shape = RoundedCornerShape(18.dp, 18.dp, if (isMine) 4.dp else 18.dp, if (isMine) 18.dp else 4.dp)

    if (isExpired) {
        Row(
            Modifier
                .widthIn(min = 170.dp, max = 260.dp)
                .clip(shape)
                .background(bg)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MIcon("mic_off", 18.dp, mutedFg)
            Txt("Voice note expired", ST.BodyMd, mutedFg)
        }
        return
    }

    val totalSec = when {
        durationSec > 0 -> durationSec
        isActive && controller.durationMs > 0 -> (controller.durationMs / 1000).coerceAtLeast(1)
        else -> 0
    }
    val elapsedSec = if (isActive) (controller.positionMs / 1000) else 0
    val progress = if (isActive && controller.durationMs > 0) {
        (controller.positionMs.toFloat() / controller.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Row(
        Modifier
            .widthIn(min = 210.dp, max = 260.dp)
            .clip(shape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (isMine) SC.OnPrimary.copy(alpha = 0.2f) else SC.Primary)
                .tap({ controller.toggle(voiceId, durationSec) }),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = if (isMine) SC.OnPrimary else SC.OnPrimary,
                )
            } else {
                MIcon(
                    if (isPlaying) "pause" else "play_arrow",
                    20.dp,
                    if (isMine) SC.OnPrimary else SC.OnPrimary,
                )
            }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(18.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VOICE_WAVE_BARS.forEachIndexed { idx, amp ->
                    val filled = (idx.toFloat() / VOICE_WAVE_BARS.size) <= progress && isActive
                    Box(
                        Modifier
                            .weight(1f)
                            .height((5f + amp * 13f).dp)
                            .clip(CircleShape)
                            .background(if (filled) fg else fg.copy(alpha = 0.32f)),
                    )
                }
            }
            val timeLabel = if (isActive) {
                "${formatVoiceTime(elapsedSec)} / ${formatVoiceTime(totalSec)}"
            } else {
                formatVoiceTime(totalSec)
            }
            Txt(timeLabel, ST.LabelSm, mutedFg)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
