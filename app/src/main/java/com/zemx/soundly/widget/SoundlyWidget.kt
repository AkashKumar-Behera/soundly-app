package com.zemx.soundly.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import coil.request.ImageRequest
import coil.size.Size
import com.zemx.soundly.MainActivity
import com.zemx.soundly.R
import com.zemx.soundly.SoundlyApp
import com.zemx.soundly.player.YtEngine

/** Home screen widget: cover, title, artist and previous / play / next. Small (cover + play) and medium (full) sizes. Uses Soundly's own dark colours. */
class SoundlyWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = SoundlyApp.instance
        val ui = app.player.ui.value
        val song = ui.song
        val cover: Bitmap? = song?.takeIf { it.hasThumb || YtEngine.isYt(it.id) }?.let { s ->
            runCatching {
                val url = if (YtEngine.isYt(s.id)) YtEngine.thumb(s.id) else app.api.thumbUrl(s.id)
                val r = coil.Coil.imageLoader(context).execute(ImageRequest.Builder(context).data(url).size(Size(256, 256)).allowHardware(false).build())
                (r.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
            }.getOrNull()
        }
        provideContent { Content(context, song?.title ?: "Nothing playing", song?.artist ?: "Open Soundly", ui.playing, cover) }
    }

    @Composable
    private fun Content(context: Context, title: String, artist: String, playing: Boolean, cover: Bitmap?) {
        val bg = ColorProvider(Color(0xFF1C1C21)); val fg = ColorProvider(Color(0xFFF2F2F5)); val dim = ColorProvider(Color(0xFFA9A9B3)); val accent = ColorProvider(Color(0xFF3DDC84))
        val open = actionStartActivity(Intent(context, MainActivity::class.java))
        val size = androidx.glance.LocalSize.current
        Row(GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(12.dp).clickable(open), verticalAlignment = Alignment.CenterVertically) {
            if (cover != null) Image(ImageProvider(cover), null, GlanceModifier.size(56.dp).cornerRadius(12.dp)) else Spacer(GlanceModifier.size(56.dp).background(ColorProvider(Color(0xFF2A2A31))).cornerRadius(12.dp))
            Spacer(GlanceModifier.width(12.dp))
            if (size.width > 180.dp) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(title, style = TextStyle(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    Text(artist, style = TextStyle(color = dim, fontSize = 12.sp), maxLines = 1)
                }
            } else Spacer(GlanceModifier.defaultWeight())
            if (size.width > 260.dp) { Btn("⏮", "Previous", dim, PrevAction::class.java); Spacer(GlanceModifier.width(4.dp)) }
            Btn(if (playing) "⏸" else "▶", if (playing) "Pause" else "Play", accent, PlayAction::class.java)
            if (size.width > 260.dp) { Spacer(GlanceModifier.width(4.dp)); Btn("⏭", "Next", dim, NextAction::class.java) }
        }
    }

    @Composable
    private fun Btn(label: String, desc: String, color: ColorProvider, cb: Class<out ActionCallback>) {
        Text(label, GlanceModifier.size(44.dp).clickable(actionRunCallback(cb)), style = TextStyle(color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold))
    }
}

class PlayAction : ActionCallback { override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { android.os.Handler(android.os.Looper.getMainLooper()).post { SoundlyApp.instance.player.toggle() } } }
class NextAction : ActionCallback { override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { android.os.Handler(android.os.Looper.getMainLooper()).post { SoundlyApp.instance.player.next() } } }
class PrevAction : ActionCallback { override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { android.os.Handler(android.os.Looper.getMainLooper()).post { SoundlyApp.instance.player.previous() } } }

class SoundlyWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = SoundlyWidget() }

suspend fun refreshWidget(context: Context) = SoundlyWidget().updateAll(context)
