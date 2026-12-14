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
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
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
import com.zemx.soundly.SoundlyApp
import com.zemx.soundly.player.YtEngine
import com.zemx.soundly.ui.theme.AmoledPal
import com.zemx.soundly.ui.theme.BatmanPal
import com.zemx.soundly.ui.theme.ChristmasPal
import com.zemx.soundly.ui.theme.DarkPal
import com.zemx.soundly.ui.theme.HalloweenPal
import com.zemx.soundly.ui.theme.Pal
import com.zemx.soundly.ui.theme.ThemeMode
import com.zemx.soundly.ui.theme.dynamicPal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Material 3 / Material You Glance widget adapting cleanly to 3 sizes:
 * (a) 4x2 Main: 28dp rounded card, 16dp art, title/artist, progress bar, prev / tonal pill play-pause / next / like
 * (b) 2x2 Compact: full-bleed album art with dark scrim, title + round play/pause
 * (c) 4x1 Slim bar: small art, title, play/pause, next
 */
class SoundlyWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = SoundlyApp.instance
        val ui = app.player.ui.value
        val song = ui.song
        val posMs = app.player.pos.value
        val progress = if (ui.durationMs > 0) (posMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f
        val cover: Bitmap? = song?.takeIf { it.hasThumb || YtEngine.isYt(it.id) }?.let { s ->
            runCatching {
                val isYt = YtEngine.isYt(s.id)
                val url = if (isYt) YtEngine.thumb(s.id) else app.api.thumbUrl(s.id)
                val r = coil.Coil.imageLoader(context).execute(ImageRequest.Builder(context).data(url).size(Size(320, 320)).allowHardware(false).build())
                val bmp = (r.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                if (bmp != null && isYt) YtEngine.cropSquare(bmp) else bmp
            }.getOrNull()
        }
        val pal = resolvePalette(ThemeMode.of(app.session.theme), cover, song?.hue)
        provideContent {
            Content(
                context = context,
                title = song?.title ?: "Nothing playing",
                artist = song?.artist ?: "Tap to open Soundly",
                playing = ui.playing,
                liked = song?.liked == true,
                progress = progress,
                cover = cover,
                pal = pal,
            )
        }
    }

    private fun resolvePalette(mode: ThemeMode, cover: Bitmap?, hue: Int?): Pal {
        val picked = cover?.let { bmp ->
            runCatching {
                val p = androidx.palette.graphics.Palette.from(bmp).generate()
                val rgb = p.getVibrantColor(p.getLightVibrantColor(p.getMutedColor(0)))
                if (rgb != 0) Color(rgb) else null
            }.getOrNull()
        } ?: hue?.let { Color.hsv(it.toFloat() % 360f, 0.55f, 0.85f) }
        return when (mode) {
            ThemeMode.Amoled -> AmoledPal
            ThemeMode.Halloween -> HalloweenPal
            ThemeMode.Batman -> BatmanPal
            ThemeMode.Christmas -> ChristmasPal
            ThemeMode.Dynamic, ThemeMode.Dark -> if (picked != null) dynamicPal(picked) else DarkPal
        }
    }

    @Composable
    private fun Content(context: Context, title: String, artist: String, playing: Boolean, liked: Boolean, progress: Float, cover: Bitmap?, pal: Pal) {
        val open = actionStartActivity(Intent(context, MainActivity::class.java))
        val size = androidx.glance.LocalSize.current
        when {
            size.width >= 240.dp && size.height >= 120.dp -> Main4x2(open, title, artist, playing, liked, progress, cover, pal)
            size.height >= 110.dp -> Compact2x2(open, title, playing, cover, pal)
            else -> Slim4x1(open, title, artist, playing, cover, pal)
        }
    }

    @Composable
    private fun Main4x2(open: androidx.glance.action.Action, title: String, artist: String, playing: Boolean, liked: Boolean, progress: Float, cover: Bitmap?, pal: Pal) {
        val bg = ColorProvider(pal.surface)
        val fg = ColorProvider(pal.onSurface)
        val dim = ColorProvider(pal.onVariant)
        val accent = ColorProvider(pal.primary)
        val onAccent = ColorProvider(pal.onPrimary)
        Column(
            GlanceModifier.fillMaxSize().background(bg).cornerRadius(28.dp).padding(16.dp).clickable(open),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (cover != null) Image(ImageProvider(cover), null, GlanceModifier.size(68.dp).cornerRadius(16.dp), contentScale = ContentScale.Crop)
                else Box(GlanceModifier.size(68.dp).background(ColorProvider(pal.high)).cornerRadius(16.dp)) {}
                Spacer(GlanceModifier.width(14.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Text(title, style = TextStyle(color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.height(2.dp))
                    Text(artist, style = TextStyle(color = dim, fontSize = 13.sp), maxLines = 1)
                    Spacer(GlanceModifier.height(8.dp))
                    LinearProgressIndicator(progress = progress, modifier = GlanceModifier.fillMaxWidth().height(4.dp).cornerRadius(2.dp), color = accent, backgroundColor = ColorProvider(pal.highest))
                }
            }
            Spacer(GlanceModifier.height(14.dp))
            Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.Horizontal.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                ControlBtn("⏮", fg, PrevAction::class.java)
                Spacer(GlanceModifier.width(12.dp))
                Box(
                    GlanceModifier.width(72.dp).height(44.dp).background(accent).cornerRadius(22.dp).clickable(actionRunCallback(PlayAction::class.java)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (playing) "⏸" else "▶", style = TextStyle(color = onAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(GlanceModifier.width(12.dp))
                ControlBtn("⏭", fg, NextAction::class.java)
                Spacer(GlanceModifier.width(12.dp))
                ControlBtn(if (liked) "♥" else "♡", if (liked) accent else dim, LikeAction::class.java)
            }
        }
    }

    @Composable
    private fun Compact2x2(open: androidx.glance.action.Action, title: String, playing: Boolean, cover: Bitmap?, pal: Pal) {
        Box(GlanceModifier.fillMaxSize().background(ColorProvider(pal.surface)).cornerRadius(24.dp).clickable(open)) {
            if (cover != null) Image(ImageProvider(cover), null, GlanceModifier.fillMaxSize().cornerRadius(24.dp), contentScale = ContentScale.Crop)
            Box(GlanceModifier.fillMaxSize().background(ColorProvider(Color(0x88000000))).cornerRadius(24.dp)) {}
            Row(
                GlanceModifier.fillMaxSize().padding(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(title, GlanceModifier.defaultWeight(), style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 2)
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    GlanceModifier.size(42.dp).background(ColorProvider(pal.primary)).cornerRadius(21.dp).clickable(actionRunCallback(PlayAction::class.java)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (playing) "⏸" else "▶", style = TextStyle(color = ColorProvider(pal.onPrimary), fontSize = 18.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
    }

    @Composable
    private fun Slim4x1(open: androidx.glance.action.Action, title: String, artist: String, playing: Boolean, cover: Bitmap?, pal: Pal) {
        val bg = ColorProvider(pal.surface)
        val fg = ColorProvider(pal.onSurface)
        val dim = ColorProvider(pal.onVariant)
        val accent = ColorProvider(pal.primary)
        Row(GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(horizontal = 12.dp, vertical = 8.dp).clickable(open), verticalAlignment = Alignment.CenterVertically) {
            if (cover != null) Image(ImageProvider(cover), null, GlanceModifier.size(48.dp).cornerRadius(12.dp), contentScale = ContentScale.Crop)
            else Box(GlanceModifier.size(48.dp).background(ColorProvider(pal.high)).cornerRadius(12.dp)) {}
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(title, style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                Text(artist, style = TextStyle(color = dim, fontSize = 12.sp), maxLines = 1)
            }
            Box(
                GlanceModifier.size(40.dp).background(accent).cornerRadius(20.dp).clickable(actionRunCallback(PlayAction::class.java)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (playing) "⏸" else "▶", style = TextStyle(color = ColorProvider(pal.onPrimary), fontSize = 17.sp, fontWeight = FontWeight.Bold))
            }
            Spacer(GlanceModifier.width(4.dp))
            ControlBtn("⏭", fg, NextAction::class.java)
        }
    }

    @Composable
    private fun ControlBtn(label: String, color: ColorProvider, cb: Class<out ActionCallback>) {
        Box(GlanceModifier.size(40.dp).cornerRadius(20.dp).clickable(actionRunCallback(cb)), contentAlignment = Alignment.Center) {
            Text(label, style = TextStyle(color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold))
        }
    }
}

class PlayAction : ActionCallback { override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { android.os.Handler(android.os.Looper.getMainLooper()).post { SoundlyApp.instance.player.toggle() } } }
class NextAction : ActionCallback { override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { android.os.Handler(android.os.Looper.getMainLooper()).post { SoundlyApp.instance.player.next() } } }
class PrevAction : ActionCallback { override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { android.os.Handler(android.os.Looper.getMainLooper()).post { SoundlyApp.instance.player.previous() } } }
class LikeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = SoundlyApp.instance
        val s = app.player.ui.value.song ?: return
        val next = !s.liked
        app.player.setLiked(s.id, next)
        if (!s.demo && app.session.tokenValue != null) {
            CoroutineScope(Dispatchers.IO).launch { runCatching { app.api.like(s.id, next) } }
        }
        refreshWidget(context)
    }
}

class SoundlyWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = SoundlyWidget() }

suspend fun refreshWidget(context: Context) = SoundlyWidget().updateAll(context)
