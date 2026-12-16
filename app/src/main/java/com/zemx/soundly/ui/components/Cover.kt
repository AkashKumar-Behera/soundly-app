package com.zemx.soundly.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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

private object YtSquareCrop : coil.transform.Transformation {
    override val cacheKey: String = "yt_square_crop"
    override suspend fun transform(input: Bitmap, size: coil.size.Size): Bitmap =
        com.zemx.soundly.player.YtEngine.cropSquare(input)
}

@Composable
fun Cover(song: Song?, modifier: Modifier = Modifier, shape: Shape = SS.Md) {
    val api = SoundlyApp.instance.api
    val ctx = LocalContext.current
    if (song != null && com.zemx.soundly.player.YtEngine.isYt(song.id)) {
        val req = remember(song.id) {
            ImageRequest.Builder(ctx)
                .data(com.zemx.soundly.player.YtEngine.thumb(song.id))
                .transformations(YtSquareCrop)
                .build()
        }
        Box(modifier.clip(shape).background(SC.SurfaceHigh)) { AsyncImage(model = req, contentDescription = song.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    } else if (song != null && song.hasThumb && !song.demo) {
        Box(modifier.clip(shape).background(SC.SurfaceHigh)) {
            AsyncImage(
                model = api.thumbUrl(song.id), contentDescription = song.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
    } else HueBox(song?.hue ?: 220, modifier, shape)
}

/** The playlist cover the web builds: the first four song covers as a 2x2 mosaic (one cover when there are fewer than four). */
@Composable
fun PlaylistCover(pl: Playlist, modifier: Modifier = Modifier, shape: Shape = SS.Md) {
    val api = SoundlyApp.instance.api
    val ids = pl.covers.take(4).ifEmpty { listOfNotNull(pl.coverSongId) }
    if (pl.demo && ids.size >= 4) {
        val hues = ids.take(4).map { id -> com.zemx.soundly.data.Demo.songs.firstOrNull { it.id == id }?.hue ?: pl.hue }
        androidx.compose.foundation.layout.Column(modifier.clip(shape)) {
            for (r in 0..1) androidx.compose.foundation.layout.Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0..1) HueBox(hues[r * 2 + c], Modifier.weight(1f).fillMaxSize(), androidx.compose.ui.graphics.RectangleShape)
            }
        }
    } else if (ids.isNotEmpty() && !pl.demo) {
        Box(modifier.clip(shape).background(SC.SurfaceHigh)) {
            if (ids.size < 4) AsyncImage(model = api.thumbUrl(ids[0]), contentDescription = pl.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                for (r in 0..1) androidx.compose.foundation.layout.Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (c in 0..1) AsyncImage(model = api.thumbUrl(ids[r * 2 + c]), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    } else HueBox(pl.hue, modifier, shape, icon = if (pl.id == "liked") "favorite" else null)
}

@Composable
fun Avatar(name: String, url: String?, modifier: Modifier = Modifier, hue: Int = 200) {
    if (url != null) {
        AsyncImage(model = url, contentDescription = name, contentScale = ContentScale.Crop, modifier = modifier.clip(CircleShape).background(SC.SurfaceHigh))
    } else {
        Box(modifier.clip(CircleShape).background(SC.Primary), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Text(name.take(1).uppercase(), color = SC.OnPrimary, style = com.zemx.soundly.ui.theme.ST.TitleMd)
        }
    }
}

private val tintCache = android.util.LruCache<String, Int>(80)

/** Colour for the player, from the cover (Palette) or from the song's hue for generated covers. Animated. */
@Composable
fun rememberTint(song: Song?, enabled: Boolean): Tint {
    val context = LocalContext.current
    var target by remember(song?.id, enabled) { mutableStateOf<Color?>(song?.let { tintCache[it.id] }?.let { Color(it) }) }
    LaunchedEffect(song?.id, enabled) {
        if (!enabled || song == null) { target = null; return@LaunchedEffect }
        if (target != null) return@LaunchedEffect
        val isYt = com.zemx.soundly.player.YtEngine.isYt(song.id)
        target = if ((isYt || song.hasThumb) && !song.demo) {
            // Decode and Palette both run off the main thread; YouTube art is square-cropped before Palette extraction.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching {
                    val url = if (isYt) com.zemx.soundly.player.YtEngine.thumb(song.id) else SoundlyApp.instance.api.thumbUrl(song.id)
                    val req = ImageRequest.Builder(context).data(url).allowHardware(false).size(128)
                        .apply { if (isYt) transformations(YtSquareCrop) }
                        .build()
                    val res = context.imageLoader.execute(req)
                    val bmp = ((res as? SuccessResult)?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                    bmp?.let { pickSwatch(it) }
                }.getOrNull()
            }
        } else Color.hsv(song.hue.toFloat() % 360f, 0.68f, 0.84f)
        target?.let { tintCache.put(song.id, it.toArgb()) }
    }
    val color by animateColorAsState(target ?: SC.Primary, tween(600), label = "tint")
    val on by animateColorAsState(if (target == null) SC.OnPrimary else SC.OnTintCrimson, tween(600), label = "ontint")
    return Tint(color, on)
}

private fun pickSwatch(bmp: Bitmap): Color? {
    val p = Palette.from(bmp).maximumColorCount(20).generate()
    val rgb = (p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.darkVibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch)?.rgb ?: return null
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(rgb, hsl)
    // Black/white/grey art falls back to graphite-safe neutral
    if (hsl[1] < 0.08f) return null
    // Vivid saturated accent matching web coverPalette (s: 0.52..0.95, l: 0.54..0.68)
    hsl[1] = min(max(hsl[1], 0.52f), 0.95f)
    hsl[2] = min(max(hsl[2], 0.54f), 0.68f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private val palette3Cache = android.util.LruCache<String, List<Int>>(80)

/** Extracts 3 distinct readable colours (vibrant, light/muted, dark vibrant; fallback dominant) from album art. */
@Composable
fun rememberPalette3(song: Song?, enabled: Boolean): List<Color> {
    val context = LocalContext.current
    var cols by remember(song?.id, enabled) {
        mutableStateOf<List<Color>>(song?.let { palette3Cache[it.id] }?.map { Color(it) } ?: emptyList())
    }
    LaunchedEffect(song?.id, enabled) {
        if (!enabled || song == null) { cols = emptyList(); return@LaunchedEffect }
        if (cols.isNotEmpty()) return@LaunchedEffect
        val isYt = com.zemx.soundly.player.YtEngine.isYt(song.id)
        if ((isYt || song.hasThumb) && !song.demo) {
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching {
                    val url = if (isYt) com.zemx.soundly.player.YtEngine.thumb(song.id) else SoundlyApp.instance.api.thumbUrl(song.id)
                    val req = ImageRequest.Builder(context).data(url).allowHardware(false).size(128)
                        .apply { if (isYt) transformations(YtSquareCrop) }
                        .build()
                    val bmp = ((context.imageLoader.execute(req) as? SuccessResult)?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@runCatching emptyList()
                    val p = Palette.from(bmp).maximumColorCount(24).generate()
                    val candidates = (listOfNotNull(p.vibrantSwatch, p.lightVibrantSwatch, p.darkVibrantSwatch, p.mutedSwatch, p.lightMutedSwatch, p.darkMutedSwatch, p.dominantSwatch) +
                        p.swatches.sortedByDescending { it.population })
                        .map { it.rgb }.distinct()
                    val picked = mutableListOf<FloatArray>()
                    fun hueDist(a: Float, b: Float): Float {
                        val d = kotlin.math.abs(a - b) % 360f
                        return if (d > 180f) 360f - d else d
                    }
                    for (rgb in candidates) {
                        if (picked.size >= 3) break
                        val hsl = FloatArray(3); ColorUtils.colorToHSL(rgb, hsl)
                        if (hsl[1] < 0.08f) continue
                        if (picked.any { hueDist(it[0], hsl[0]) < 32f }) continue
                        hsl[1] = min(max(hsl[1], 0.36f), 0.78f)
                        hsl[2] = min(max(hsl[2], 0.38f), 0.56f)
                        picked.add(hsl)
                    }
                    // If the cover is monochromatic, derive distinct analogous/complementary hues so all 3 blobs read clearly.
                    if (picked.isNotEmpty()) {
                        val base = picked[0]
                        if (picked.size < 2) picked.add(floatArrayOf((base[0] + 44f) % 360f, min(base[1] + 0.06f, 0.78f), 0.44f))
                        if (picked.size < 3) picked.add(floatArrayOf((base[0] + 320f) % 360f, min(base[1] + 0.04f, 0.74f), 0.38f))
                    }
                    picked.take(3).map { ColorUtils.HSLToColor(it) }
                }.getOrDefault(emptyList())
            }
            if (found.isNotEmpty()) {
                palette3Cache.put(song.id, found)
                cols = found.map { Color(it) }
            }
        }
    }
    val fallback = listOf(SC.Graphite, SC.Surface, SC.SurfaceHigh)
    val c0 by animateColorAsState(cols.getOrElse(0) { fallback[0] }, tween(700), label = "p0")
    val c1 by animateColorAsState(cols.getOrElse(1) { cols.getOrElse(0) { fallback[1] } }, tween(700), label = "p1")
    val c2 by animateColorAsState(cols.getOrElse(2) { cols.getOrElse(0) { fallback[2] } }, tween(700), label = "p2")
    return listOf(c0, c1, c2)
}

/**
 * Dynamic colour background supporting all 3 styles:
 * - [DynamicStyle.Classic]: soft vertical wash of the primary tint
 * - [DynamicStyle.Gradient]: 3 drifting radial blobs from the cover's 3 Palette colours + dark readability scrim
 * - [DynamicStyle.Blurred]: heavily blurred scaled-up album art + ~52% dark scrim
 */
@Composable
fun DynamicArtBackground(
    song: Song?,
    style: com.zemx.soundly.ui.theme.DynamicStyle,
    tint: Tint,
    playing: Boolean,
    modifier: Modifier = Modifier.fillMaxSize(),
    scrimAlpha: Float = 0.42f,
    fadeToBase: Boolean = true,
) {
    when (style) {
        com.zemx.soundly.ui.theme.DynamicStyle.Classic -> {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(tint.color.toArgb(), hsl)
            val topGlow = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceIn(0.45f, 0.85f), 0.28f)))
            val midTone = Color(ColorUtils.HSLToColor(floatArrayOf((hsl[0] + 14f) % 360f, hsl[1].coerceIn(0.35f, 0.72f), 0.16f)))
            val deepTone = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceIn(0.20f, 0.45f), 0.075f)))
            Box(
                modifier.background(
                    Brush.verticalGradient(
                        0f to topGlow,
                        0.42f to midTone,
                        1f to deepTone,
                    )
                )
            )
        }
        com.zemx.soundly.ui.theme.DynamicStyle.Gradient -> {
            val cols = rememberPalette3(song, true)
            val anim = androidx.compose.animation.core.rememberInfiniteTransition(label = "mesh")
            val phase by if (playing) {
                anim.animateFloat(0f, (2 * Math.PI).toFloat(), androidx.compose.animation.core.infiniteRepeatable(tween(22_000, easing = androidx.compose.animation.core.LinearEasing)), label = "mp")
            } else remember { mutableStateOf(0f) }
            Box(modifier) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val spots = listOf(
                        Triple(cols[0], 0.20f + 0.14f * kotlin.math.cos(phase), 0.16f + 0.10f * kotlin.math.sin(phase)),
                        Triple(cols[1], 0.82f + 0.14f * kotlin.math.cos(phase + 2.1f), 0.42f + 0.12f * kotlin.math.sin(phase * 1.1f + 2.1f)),
                        Triple(cols[2], 0.26f + 0.16f * kotlin.math.cos(phase + 4.2f), 0.72f + 0.10f * kotlin.math.sin(phase * 0.9f + 4.2f)),
                    )
                    spots.forEach { (c, fx, fy) ->
                        val center = androidx.compose.ui.geometry.Offset(w * fx, h * fy)
                        val radius = maxOf(w, h) * 0.62f
                        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.70f), c.copy(alpha = 0.22f), Color.Transparent), center, radius), radius, center)
                    }
                }
                Box(
                    Modifier.fillMaxSize().background(
                        if (fadeToBase) Brush.verticalGradient(
                            0f to SC.Graphite.copy(alpha = 0.26f),
                            0.55f to SC.Graphite.copy(alpha = 0.56f),
                            1f to SC.Graphite.copy(alpha = 0.94f),
                        ) else Brush.verticalGradient(
                            0f to SC.Graphite.copy(alpha = 0.28f),
                            1f to SC.Graphite.copy(alpha = 0.48f),
                        )
                    )
                )
            }
        }
        com.zemx.soundly.ui.theme.DynamicStyle.Blurred -> {
            val ctx = LocalContext.current
            val isYt = song != null && com.zemx.soundly.player.YtEngine.isYt(song.id)
            val hasArt = song != null && !song.demo && (isYt || song.hasThumb)
            if (hasArt && song != null) {
                val req = remember(song.id) {
                    val url = if (isYt) com.zemx.soundly.player.YtEngine.thumb(song.id) else SoundlyApp.instance.api.thumbUrl(song.id)
                    ImageRequest.Builder(ctx).data(url).crossfade(500)
                        .apply { if (isYt) transformations(YtSquareCrop) }
                        .build()
                }
                val sat = remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(1.25f) }) }
                Box(modifier) {
                    AsyncImage(
                        model = req,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = sat,
                        modifier = Modifier.fillMaxSize().then(
                            if (android.os.Build.VERSION.SDK_INT >= 31) Modifier.androidx_blur48() else Modifier
                        ),
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            if (fadeToBase) Brush.verticalGradient(
                                0f to SC.Scrim.copy(alpha = scrimAlpha),
                                0.62f to SC.Graphite.copy(alpha = (scrimAlpha + 0.18f).coerceAtMost(0.85f)),
                                1f to SC.Graphite.copy(alpha = 0.94f),
                            ) else Brush.verticalGradient(
                                0f to SC.Scrim.copy(alpha = scrimAlpha),
                                1f to SC.Scrim.copy(alpha = (scrimAlpha + 0.14f).coerceAtMost(0.72f)),
                            )
                        )
                    )
                }
            } else {
                Box(modifier.background(Brush.verticalGradient(listOf(tint.color.copy(alpha = 0.24f), Color.Transparent))))
            }
        }
    }
}

private fun Modifier.androidx_blur48(): Modifier = this.then(Modifier.blur(48.dp))
