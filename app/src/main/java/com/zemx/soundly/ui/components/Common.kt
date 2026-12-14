package com.zemx.soundly.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST

/** Re-tapping a tab scrolls its page back to the top. */
@Composable
fun ScrollTopEffect(vm: AppVm, route: String, state: LazyListState) {
    LaunchedEffect(route) { vm.scrollTop.collect { if (it == route) state.animateScrollToItem(0) } }
}

@Composable
fun ScrollTopEffect(vm: AppVm, route: String, state: ScrollState) {
    LaunchedEffect(route) { vm.scrollTop.collect { if (it == route) state.animateScrollTo(0) } }
}

@Composable
fun ScrollTopEffect(vm: AppVm, route: String, state: androidx.compose.foundation.lazy.grid.LazyGridState) {
    LaunchedEffect(route) { vm.scrollTop.collect { if (it == route) state.animateScrollToItem(0) } }
}

/** Horizontal shelf with a title and an optional action on the right. */
@Composable
fun Shelf(title: String, action: String? = null, onAction: () -> Unit = {}, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(title)
            if (action != null) Txt(action, ST.LabelMd, SC.OnSurfaceVariant, Modifier.tap(onAction, 0.95f).padding(vertical = 8.dp))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

/** Header of every pushed page: back arrow, centred title, optional action on the right. */
@Composable
fun PageHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, end: @Composable () -> Unit = { Box(Modifier.padding(24.dp)) }) {
    TopRow(modifier.statusBarsPadding().padding(top = 8.dp), start = { BackBtn(onBack) }, center = { Txt(title, ST.TitleLg, modifier = Modifier.padding(horizontal = 8.dp)) }, end = end)
}

data class MenuEntry(val label: String, val icon: String, val onClick: () -> Unit, val checked: Boolean = false)

/** A real menu for a three-dot button. */
@Composable
fun MoreMenu(desc: String, entries: List<MenuEntry>, modifier: Modifier = Modifier, tint: androidx.compose.ui.graphics.Color = SC.OnSurfaceVariant) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(modifier) {
        IconBtn("more_vert", desc, { open = true }, tint = tint)
        DropdownMenu(open, { open = false }, containerColor = SC.SurfaceHigh, shape = SS.Lg) {
            entries.forEach { e ->
                DropdownMenuItem(
                    text = { Txt(e.label, ST.BodyLg, if (e.checked) SC.Primary else SC.OnSurface) },
                    leadingIcon = { MIcon(e.icon, 20.dp, if (e.checked) SC.Primary else SC.OnSurfaceVariant) },
                    onClick = { open = false; e.onClick() },
                )
            }
        }
    }
}

/** Rounded settings-style card row: icon tile, title and subtitle, trailing slot. */
@Composable
fun SettingRow(icon: String, title: String, subtitle: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = { if (onClick != null) MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant) }) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(onClick, 0.99f).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(SS.Md).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) { MIcon(icon, 20.dp, SC.OnSurfaceVariant) }
            Column(Modifier.weight(1f)) {
                Txt(title, ST.TitleMd)
                if (subtitle != null) Txt(subtitle, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
            }
        }
        Box(Modifier.padding(start = 12.dp)) { trailing() }
    }
}


/** Big-card row with the Material 3 carousel behaviour (hero card, next card expands as you swipe, the rest shrink to masked slivers). The card design is Soundly's own. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun <T> CarouselShelf(title: String, items: List<T>, action: String? = null, onAction: () -> Unit = {}, card: @Composable (T, Modifier) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(title)
            if (action != null) Txt(action, ST.LabelMd, SC.OnSurfaceVariant, Modifier.tap(onAction, 0.95f).padding(vertical = 8.dp))
        }
        val state = androidx.compose.material3.carousel.rememberCarouselState { items.size }
        androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel(
            state = state, preferredItemWidth = 230.dp, itemSpacing = 8.dp, contentPadding = PaddingValues(horizontal = 24.dp),
            modifier = Modifier.fillMaxWidth().height(230.dp),
        ) { i -> card(items[i], Modifier.maskClip(SS.Xl)) }
    }
}
