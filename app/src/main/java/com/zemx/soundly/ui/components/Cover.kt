package com.zemx.soundly.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.zemx.soundly.SoundlyApp
import com.zemx.soundly.data.Playlist
import com.zemx.soundly.data.Song
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.Tint
import kotlin.math.max
import kotlin.math.min

/** The generated cover for songs without a picture: a diagonal wash from the song's hue. */
private fun hueBrush(hue: Int) = Brush.linearGradient(
    listOf(Color.hsv(hue.toFloat() % 360f, 0.62f, 0.66f), Color.hsv((hue + 38f) % 360f, 0.72f, 0.26f)),
)

@Composable
fun HueBox(hue: Int, modifier: Modifier = Modifier, shape: Shape = SS.Md, icon: String? = null) {
    Box(modifier.clip(shape).background(hueBrush(hue)), contentAlignment = Alignment.Center) {
        if (icon != null) MIcon(icon, 24.dp, Color.White.copy(alpha = 0.7f))
    }
}

@Composable
fun Cover(song: Song?, modifier: Modifier = Modifier, shape: Shape = SS.Md) {
    val api = SoundlyApp.instance.api
    if (song != null && song.hasThumb && !song.demo) {
        Box(modifier.clip(shape).background(SC.SurfaceHigh)) {
            AsyncImage(
                model = api.thumbUrl(song.id), contentDescription = song.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
    } else HueBox(song?.hue ?: 220, modifier, shape)
}

@Composable
fun PlaylistCover(pl: Playlist, modifier: Modifier = Modifier, shape: Shape = SS.Md) {
    val api = SoundlyApp.instance.api
    if (pl.coverSongId != null && !pl.demo) {
        Box(modifier.clip(shape).background(SC.SurfaceHigh)) {
            AsyncImage(model = api.thumbUrl(pl.coverSongId), contentDescription = pl.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    } else HueBox(pl.hue, modifier, shape)
}

@Composable
fun Avatar(name: String, url: String?, modifier: Modifier = Modifier, hue: Int = 200) {
    if (url != null) {
        AsyncImage(model = url, contentDescription = name, contentScale = ContentScale.Crop, modifier = modifier.clip(CircleShape).background(SC.SurfaceHigh))
    } else {
        Box(modifier.clip(CircleShape).background(hueBrush(hue)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Text(name.take(1).uppercase(), color = Color.White, style = com.zemx.soundly.ui.theme.ST.TitleMd)
        }
    }
}

/** Colour for the player, from the cover (Palette) or from the song's hue for generated covers. Animated. */
@Composable
fun rememberTint(song: Song?, enabled: Boolean): Tint {
    val context = LocalContext.current
    var target by remember(song?.id, enabled) { mutableStateOf<Color?>(null) }
    LaunchedEffect(song?.id, enabled) {
        target = when {
            !enabled || song == null -> null
            song.hasThumb && !song.demo -> runCatching {
                val res = context.imageLoader.execute(
                    ImageRequest.Builder(context).data(SoundlyApp.instance.api.thumbUrl(song.id)).allowHardware(false).size(96).build(),
                )
                val bmp = ((res as? SuccessResult)?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                bmp?.let { pickSwatch(it) }
            }.getOrNull()
            else -> Color.hsv(song.hue.toFloat() % 360f, 0.68f, 0.84f)
        }
    }
    val color by animateColorAsState(target ?: SC.Primary, tween(600), label = "tint")
    val on by animateColorAsState(if (target == null) SC.OnPrimary else SC.OnTintCrimson, tween(600), label = "ontint")
    return Tint(color, on)
}

private fun pickSwatch(bmp: Bitmap): Color? {
    val p = Palette.from(bmp).maximumColorCount(16).generate()
    val rgb = (p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch)?.rgb ?: return null
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(rgb, hsl)
    // keep it readable on the graphite background and dark text on top of it
    hsl[1] = min(max(hsl[1], 0.35f), 0.7f)
    hsl[2] = min(max(hsl[2], 0.5f), 0.62f)
    return Color(ColorUtils.HSLToColor(hsl))
}
