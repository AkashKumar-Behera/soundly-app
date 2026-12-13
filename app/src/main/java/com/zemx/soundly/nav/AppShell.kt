package com.zemx.soundly.nav

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.components.BottomChrome
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.collectAsStateCompat
import com.zemx.soundly.ui.screens.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.delay

private val TopLevel = setOf("home", "search", "library", "jam")
private val NoChrome = setOf("player", "lyrics", "queue", "signin", "states")

private fun enc(s: String) = Uri.encode(s.ifBlank { "-" })
private fun dec(s: String?) = Uri.decode(s ?: "").let { if (it == "-") "" else it }

@Composable
fun AppShell(vm: AppVm, startOnSignIn: Boolean, onWelcomeSeen: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route?.substringBefore('/')?.substringBefore('?')
    val ui = vm.player.ui.collectAsStateCompat()
    val token by vm.token.collectAsState()

    // Leave the sign-in page as soon as a session arrives.
    LaunchedEffect(token) {
        if (token != null && nav.currentDestination?.route == "signin") nav.navigate("home") { popUpTo("signin") { inclusive = true } }
    }
    LaunchedEffect(vm.toast) { if (vm.toast != null) { delay(2600); vm.toast = null } }

    val showChrome = route !in NoChrome && (route in TopLevel || ui.song != null)
    val showNav = route in TopLevel

    Scaffold(
        containerColor = SC.Graphite,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showChrome) BottomChrome(
                ui, route, showNav,
                onOpen = { nav.navigate("player") { launchSingleTop = true } },
                onToggle = vm.player::toggle, onNext = vm.player::next,
                onNav = { r -> nav.navigate(r) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true } },
            )
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
            NavHost(
                nav, startDestination = if (startOnSignIn) "signin" else "home", modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { fadeIn(tween(180)) }, popExitTransition = { fadeOut(tween(120)) },
            ) {
                composable("home") {
                    HomeScreen(vm, onProfile = { nav.navigate("profile") }, onPlaylist = { nav.navigate("playlist/${enc(it)}") },
                        onSeeAllPlaylists = { nav.navigate("library") { launchSingleTop = true } }, onSeeAllRecent = { nav.navigate("search") { launchSingleTop = true } })
                }
                composable("search") { SearchScreen(vm, onGenre = { vm.onQuery(it) }, onSongMenu = { vm.optionsSong = it }) }
                composable("library") {
                    LibraryScreen(vm, onDownloads = { nav.navigate("downloads") }, onPlaylist = { nav.navigate("playlist/${enc(it)}") },
                        onSearch = { nav.navigate("search") { launchSingleTop = true } }, onRequests = { nav.navigate("requests") })
                }
                composable("jam") { JamScreen(vm) }
                composable(
                    "player",
                    enterTransition = { slideInVertically(tween(320)) { it } + fadeIn(tween(200)) },
                    exitTransition = { fadeOut(tween(150)) },
                    popEnterTransition = { fadeIn(tween(150)) },
                    popExitTransition = { slideOutVertically(tween(280)) { it } + fadeOut(tween(200)) },
                ) {
                    NowPlayingScreen(vm, onBack = { nav.popBackStack() }, onLyrics = { nav.navigate("lyrics") }, onQueue = { nav.navigate("queue") }, onMenu = { vm.optionsSong = ui.song })
                }
                composable("lyrics") { LyricsScreen(vm, onBack = { nav.popBackStack() }, onMenu = { vm.optionsSong = ui.song }) }
                composable("queue") { QueueScreen(vm, onBack = { nav.popBackStack() }) }
                composable("artist/{name}", listOf(navArgument("name") { type = NavType.StringType })) { e ->
                    ArtistScreen(vm, dec(e.arguments?.getString("name")), { nav.popBackStack() }, { a, ar -> nav.navigate("album/${enc(a)}/${enc(ar)}") }, { vm.optionsSong = it })
                }
                composable("album/{album}/{artist}") { e ->
                    AlbumScreen(vm, dec(e.arguments?.getString("album")), dec(e.arguments?.getString("artist")), { nav.popBackStack() }, { vm.optionsSong = it })
                }
                composable("playlist/{id}") { e -> PlaylistScreen(vm, dec(e.arguments?.getString("id")), { nav.popBackStack() }, { vm.optionsSong = it }) }
                composable("profile") { ProfileScreen(vm, { nav.popBackStack() }, { nav.navigate("settings") }, { vm.optionsSong = it }) }
                composable("settings") {
                    SettingsScreen(vm, { nav.popBackStack() }, onSignIn = { nav.navigate("signin") }, onGallery = { nav.navigate("states") })
                }
                composable("downloads") { DownloadsScreen(vm, { nav.popBackStack() }, onBrowse = { nav.navigate("library") { launchSingleTop = true } }) }
                composable("requests") { RequestsScreen(vm, { nav.popBackStack() }, onNew = { nav.navigate("search") { launchSingleTop = true } }) }
                composable("states") { StatesScreen { nav.popBackStack() } }
                composable("signin") {
                    SignInScreen(vm, onDone = { onWelcomeSeen(); nav.navigate("home") { popUpTo("signin") { inclusive = true } } })
                }
            }

            // Sheets sit over everything with the parent dimmed by the sheet's scrim.
            vm.optionsSong?.let { s ->
                SongOptionsSheet(
                    s, vm, onDismiss = { vm.optionsSong = null },
                    onArtist = { a -> nav.navigate("artist/${enc(a)}") },
                    onAlbum = { al, ar -> nav.navigate("album/${enc(al.ifBlank { ar })}/${enc(ar)}") },
                )
            }
            vm.playlistPickerSong?.let { s -> AddToPlaylistSheet(s, vm, onDismiss = { vm.playlistPickerSong = null }) }
            if (vm.createPlaylistOpen) CreatePlaylistSheet(vm, vm.playlistPickerSong, onDismiss = { vm.createPlaylistOpen = false })

            vm.toast?.let { msg ->
                Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 16.dp).navigationBarsPadding()) {
                    Box(Modifier.clip(SS.Full).background(SC.SurfaceHighest).padding(horizontal = 20.dp, vertical = 12.dp)) { Txt(msg, ST.LabelLg, maxLines = 2) }
                }
            }
        }
    }
}
