package com.zemx.soundly.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Song
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST

data class ChatMessage(val id: String, val fromId: String, val fromName: String, val text: String, val song: Song?, val at: Long, val avatarUrl: String? = null)

object JamChat {
    const val ENABLED = true
}

/** Chat panel for a Jam: a sheet that leaves the room visible behind it. Tagging a song attaches the song playing now; tapping a tagged song queues it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamChatSheet(vm: AppVm, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf<Song?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(vm.chat.size) { if (vm.chat.isNotEmpty()) list.animateScrollToItem(vm.chat.lastIndex) }
    LaunchedEffect(Unit) { vm.chatUnread = 0 }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.3f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt("Room chat", ST.HeadlineMd)
            LazyColumn(state = list, modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (vm.chat.isEmpty()) item { Txt("Say hi. Tag a song and anyone can add it to the queue.", ST.BodyMd, SC.OnSurfaceVariant) }
                items(vm.chat, key = { it.id }, contentType = { "msg" }) { m ->
                    val me = m.fromName == vm.user.name
                    val time = remember(m.at) { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(m.at)) }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (me) Arrangement.End else Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (!me) Avatar(m.fromName, m.avatarUrl, Modifier.size(32.dp), hue = (m.fromId.hashCode() and 0xffff) % 360)
                        Column(
                            Modifier
                                .clip(SS.Lg)
                                .background(if (me) SC.Primary.copy(alpha = 0.22f) else SC.SurfaceHigh)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Txt(if (me) "You" else m.fromName, ST.LabelSm, if (me) SC.Primary else SC.OnSurfaceVariant)
                                Txt(time, ST.LabelSm, SC.OnSurfaceVariant)
                            }
                            if (m.text.isNotBlank()) Txt(m.text, ST.BodyMd, maxLines = 8)
                            m.song?.let { s ->
                                Row(Modifier.padding(top = 4.dp).clip(SS.Lg).background(SC.Surface).tap({ vm.jamEnqueue(s); vm.say("Added ${s.title} to the queue") }, 0.98f, desc = "Add ${s.title} to the queue").padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Cover(s, Modifier.size(40.dp), SS.Md)
                                    Column(Modifier.weight(1f, fill = false)) { Txt(s.title, ST.LabelLg, maxLines = 1); Txt(s.artist, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1) }
                                    MIcon("playlist_add", 22.dp, SC.Primary)
                                }
                            }
                        }
                    }
                }
            }
            if (!vm.user.isPro) {
                Row(
                    Modifier.fillMaxWidth().clip(SS.Lg).background(SC.SurfaceHigh).padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MIcon("lock", 20.dp, SC.Primary)
                    Column(Modifier.weight(1f)) {
                        Txt("Pro only", ST.TitleMd, SC.Primary)
                        Txt("Upgrade to Soundly Pro to chat in Jam rooms.", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                    }
                }
            } else {
                tag?.let { s -> Txt("Tagged: ${s.title}", ST.LabelMd, SC.Primary, Modifier.tap({ tag = null }, 0.97f)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val now = vm.player.ui.collectAsState().value.song
                    IconBtn("music_note", "Tag the song playing now", { tag = now }, tint = if (tag != null) SC.Primary else SC.OnSurfaceVariant)
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(SS.Full).background(SC.SurfaceHigh).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Txt("Message", ST.BodyLg, SC.OnSurfaceVariant)
                        BasicTextField(text, { text = it.take(300) }, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
                    }
                    IconBtn("send", "Send", { if (text.isNotBlank() || tag != null) { vm.sendChat(text.trim(), tag); text = ""; tag = null } }, tint = SC.Primary)
                }
            }
        }
    }
}
