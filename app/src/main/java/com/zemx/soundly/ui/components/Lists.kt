package com.zemx.soundly.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zemx.soundly.data.Playlist
import com.zemx.soundly.data.Song
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST

/**
 * The list row used all over the design: 48dp cover, title-md + label-md, something on the right.
 * `py-gutter-sm min-h-[64px] gap-gutter-md`.
 */
@Composable
fun MediaRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    minHeight: Dp = 64.dp,
    titleColor: Color = SC.OnSurface,
    subtitleColor: Color = SC.OnSurfaceVariant,
    lead: (@Composable () -> Unit)? = null,
    cover: @Composable () -> Unit = {},
    hasCover: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = minHeight).tap(onClick, 0.99f).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            lead?.invoke()
            if (hasCover) cover()
            Column(Modifier.weight(1f)) {
                Txt(title, ST.TitleMd, titleColor)
                if (subtitle.isNotEmpty()) Txt(subtitle, ST.LabelMd, subtitleColor)
            }
        }
        Box(Modifier.width(16.dp))
        trailing()
    }
}

@Composable
fun SongRow(
    song: Song,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String = song.artist,
    active: Boolean = false,
    lead: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) = MediaRow(
    song.title, subtitle, modifier, onClick,
    titleColor = if (active) SC.Primary else SC.OnSurface,
    lead = lead,
    cover = { Cover(song, Modifier.size(48.dp), SS.Md) },
    trailing = trailing,
)

@Composable
fun PlaylistRow(pl: Playlist, subtitle: String, onClick: () -> Unit, trailing: @Composable RowScope.() -> Unit = {
    MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant)
}) = MediaRow(pl.title, subtitle, onClick = onClick, cover = { PlaylistCover(pl, Modifier.size(48.dp), SS.Md) }, trailing = trailing)

/** The "more_vert" trailing button. */
@Composable
fun MoreBtn(desc: String, onClick: () -> Unit) = IconBtn("more_vert", desc, onClick, tint = SC.OnSurfaceVariant, iconSize = 20.dp)

/** Square 144dp shelf card: cover, title-md, label-md. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun ShelfCard(title: String, subtitle: String, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, cover: @Composable () -> Unit) {
    Column(Modifier.width(144.dp).tap(onClick, 0.95f, onLongClick = onLongClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(144.dp)) { cover() }
        Column {
            Txt(title, ST.TitleMd)
            Txt(subtitle, ST.LabelMd, SC.OnSurfaceVariant)
        }
    }
}

fun songCountText(n: Int) = if (n == 1) "1 song" else "$n songs"
