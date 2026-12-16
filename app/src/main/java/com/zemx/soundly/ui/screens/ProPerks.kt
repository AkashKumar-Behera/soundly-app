package com.zemx.soundly.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST

data class AppIconOption(val id: String, val label: String, val alias: String, val accent: Color)

val APP_ICONS = listOf(
    AppIconOption("classic", "Classic", "com.zemx.soundly.IconClassic", Color(0xFF1DB954)),
    AppIconOption("dark", "Midnight", "com.zemx.soundly.IconDark", Color(0xFF60A5FA)),
    AppIconOption("festive", "Sunset", "com.zemx.soundly.IconFestive", Color(0xFFFF6B4A)),
    AppIconOption("neon", "Neon", "com.zemx.soundly.IconNeon", Color(0xFF06B6D4)),
    AppIconOption("minimal", "Glass", "com.zemx.soundly.IconMinimal", Color(0xFFE4E4E8)),
    AppIconOption("mono", "Mono", "com.zemx.soundly.IconMono", Color(0xFF8A8A94)),
)

object AppIconManager {
    fun current(ctx: Context): String = ctx.getSharedPreferences("soundly_ui", Context.MODE_PRIVATE).getString("app_icon", "classic") ?: "classic"

    fun setIcon(ctx: Context, id: String) {
        val target = APP_ICONS.firstOrNull { it.id == id } ?: return
        val pm = ctx.packageManager
        APP_ICONS.forEach { opt ->
            val state = if (opt.id == target.id) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            runCatching { pm.setComponentEnabledSetting(ComponentName(ctx.packageName, opt.alias), state, PackageManager.DONT_KILL_APP) }
        }
        ctx.getSharedPreferences("soundly_ui", Context.MODE_PRIVATE).edit().putString("app_icon", target.id).apply()
    }
}

@Composable
fun ProBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.clip(SS.Full).background(SC.Primary.copy(alpha = 0.20f)).border(1.dp, SC.Primary.copy(alpha = 0.6f), SS.Full).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MIcon("workspace_premium", 12.dp, SC.Primary)
        Txt("PRO", ST.LabelSm, SC.Primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProUpsellSheet(feature: String, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SC.Surface,
        shape = SS.SheetTop,
        scrimColor = SC.Scrim.copy(alpha = 0.6f),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetHandle()
            ProBadge()
            Txt("$feature is a Pro perk", ST.HeadlineMd)
            Txt(
                "Ask your Soundly server admin to enable Pro on your account to unlock alternate app icons, custom themes, animated avatars, 20-person Jams with chat & host controls, 25+/day requests, karaoke lyrics, extra widgets, and monthly Wrapped.",
                ST.BodyMd,
                SC.OnSurfaceVariant,
                maxLines = 5,
            )
            Pill("Got it", onDismiss, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ProScreen(vm: AppVm, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val isPro = vm.user.isPro || vm.user.isAdmin
    var selectedIcon by remember { mutableStateOf(AppIconManager.current(ctx)) }
    var upsell by remember { mutableStateOf<String?>(null) }

    val perks = listOf(
        Triple("apps", "Alternate app icons", "6 launcher icons (Classic, Dark, Neon, Minimal, Mono, Festive)"),
        Triple("palette", "Custom accent & AMOLED themes", "Pure black AMOLED, custom accent colours & extra player styles"),
        Triple("face", "Animated avatar, banner & Pro badge", "GIF/WebP avatars, profile banner & Pro badge in Friends & Jam"),
        Triple("group", "Bigger Jams (up to 20) + Chat", "Room chat plus host controls (lock room, host-only skip, kick)"),
        Triple("bolt", "Higher daily request limit", "25+ song requests per day (admin can raise even higher)"),
        Triple("high_quality", "Highest audio & offline limit", "Top streaming bitrate and expanded offline downloads"),
        Triple("lyrics", "Extra lyric styles & Karaoke", "Word-highlighted karaoke mode with vocals-dimmed look"),
        Triple("widgets", "2 extra home-screen widgets", "Additional Material You widget styles"),
        Triple("auto_awesome", "Monthly Wrapped", "Monthly listening recaps in addition to yearly Wrapped"),
    )

    LazyColumn(
        Modifier.fillMaxSize().background(SC.Graphite),
        contentPadding = PaddingValues(bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { PageHeader("Soundly Pro", onBack) }
        item {
            Column(
                Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(SS.Expressive).background(SC.Primary.copy(alpha = 0.14f)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProBadge()
                    Txt(if (isPro) "Active on your account" else "Not active", ST.TitleMd, if (isPro) SC.Primary else SC.OnSurface)
                }
                Txt(
                    if (isPro) "All Pro perks are unlocked across this device and your Soundly server."
                    else "Pro perks are unlocked by your Soundly server admin (or admin role).",
                    ST.BodyMd,
                    SC.OnSurfaceVariant,
                    maxLines = 3,
                )
            }
        }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("App icon")
                    if (!isPro) ProBadge()
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(APP_ICONS) { opt ->
                        val active = selectedIcon == opt.id
                        Column(
                            Modifier
                                .clip(SS.Lg)
                                .background(if (active) SC.Primary.copy(alpha = 0.18f) else SC.Surface)
                                .border(1.5.dp, if (active) SC.Primary else SC.OutlineVariant, SS.Lg)
                                .tap({
                                    if (!isPro && opt.id != "classic") {
                                        upsell = "Alternate app icons"
                                    } else {
                                        selectedIcon = opt.id
                                        AppIconManager.setIcon(ctx, opt.id)
                                        vm.say("App icon set to ${opt.label}")
                                    }
                                }, 0.95f)
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(opt.accent), contentAlignment = Alignment.Center) {
                                MIcon("music_note", 22.dp, Color.Black.copy(alpha = 0.8f))
                            }
                            Txt(opt.label, ST.LabelMd, if (active) SC.Primary else SC.OnSurface)
                        }
                    }
                }
            }
        }
        item { Box(Modifier.padding(horizontal = 24.dp)) { SectionTitle("All Pro perks") } }
        items(perks) { (icon, title, sub) ->
            Row(
                Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .clip(SS.Lg)
                    .background(SC.Surface)
                    .tap({ if (!isPro) upsell = title }, 0.98f)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(SS.Md).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) {
                    MIcon(icon, 20.dp, if (isPro) SC.Primary else SC.OnSurfaceVariant)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(title, ST.TitleMd, maxLines = 1)
                    Txt(sub, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                }
                if (isPro) MIcon("check_circle", 20.dp, SC.Primary) else ProBadge()
            }
        }
    }

    upsell?.let { ProUpsellSheet(it) { upsell = null } }
}
