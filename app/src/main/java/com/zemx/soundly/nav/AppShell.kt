package com.zemx.soundly.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.components.BottomChrome
import com.zemx.soundly.ui.components.MIcon
import com.zemx.soundly.ui.components.ThemeDecor
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.collectAsStateCompat
import com.zemx.soundly.ui.components.tap
import com.zemx.soundly.ui.screens.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.delay

private fun base(e: NavBackStackEntry?) = e?.destination?.route?.substringBefore('/')?.substringBefore('?')
private val tabSet = Routes.Tabs.toSet()

/** Material "fade through" between tabs, "shared axis X" for push and pop. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(pop: Boolean): EnterTransition {
    val from = base(initialState); val to = base(targetState)
    return if (from in tabSet && to in tabSet) {
        // The whole page slides in the direction of the tab: a tab to the right comes in from the right.
        val dir = if (Routes.Tabs.indexOf(to) > Routes.Tabs.indexOf(from)) 1 else -1
        slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it * dir } + fadeIn(tween(220))
    }
    else if (pop) slideInHorizontally(tween(300)) { -it / 10 } + fadeIn(tween(240))
    else slideInHorizontally(tween(300)) { it / 6 } + fadeIn(tween(240))
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(pop: Boolean): ExitTransition {
    val from = base(initialState); val to = base(targetState)
    return if (from in tabSet && to in tabSet) {
        val dir = if (Routes.Tabs.indexOf(to) > Routes.Tabs.indexOf(from)) 1 else -1
        slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it * dir } + fadeOut(tween(220))
    }
    else if (pop) slideOutHorizontally(tween(300)) { it / 6 } + fadeOut(tween(200))
    else slideOutHorizontally(tween(300)) { -it / 10 } + fadeOut(tween(160))
}

@Composable
fun AppShell(vm: AppVm, startOnSignIn: Boolean, onWelcomeSeen: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = base(entry)
    val ui = vm.player.ui.collectAsStateCompat()
    val token by vm.token.collectAsState()
    var showSignIn by rememberSaveable { mutableStateOf(startOnSignIn) }
    var lastTab by rememberSaveable { mutableStateOf(Routes.Home) }
    if (route in tabSet && route != null && lastTab != route) lastTab = route

    LaunchedEffect(token) { if (token != null && showSignIn) showSignIn = false }
    // A join link: sign in first if needed, then land on the Jam tab and join that room.
    LaunchedEffect(vm.pendingJoin, token) {
        val code = vm.pendingJoin ?: return@LaunchedEffect
        if (token == null) { showSignIn = true; return@LaunchedEffect }
        vm.pendingJoin = null
        vm.playerOpen = false
        if (route != Routes.Jam) nav.navigate(Routes.Jam) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
        vm.joinJam(code)
    }
    LaunchedEffect(vm.snack?.id) { if (vm.snack != null) { delay(3200); vm.snack = null } }
    LaunchedEffect(route) { vm.requestsScreenOpen = route == Routes.Requests }

    val go: (String) -> Unit = { r ->
        when {
            r == Routes.Back -> nav.popBackStack()
            r == Routes.Player -> vm.playerOpen = true
            r == Routes.SignIn -> showSignIn = true
            r in tabSet -> {
                if (route == r) vm.scrollTop.tryEmit(r)
                else if (route !in tabSet && lastTab == r) nav.popBackStack(r, false)
                else nav.navigate(r) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
            }
            else -> { vm.playerOpen = false; nav.navigate(r) { launchSingleTop = true } }
        }
    }
    val back: () -> Unit = { nav.popBackStack() }

    Box(Modifier.fillMaxSize().background(SC.Graphite)) {
        Scaffold(
            containerColor = SC.Graphite,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                BottomChrome(ui, vm.player, if (route in tabSet) route else lastTab.takeIf { route in tabSet }, true, { vm.playerOpen = true }, vm.player::toggle, vm.player::next, onNav = go)
            },
        ) { inner ->
            Box(
                Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding()).pointerInput(route) {
                    // Swipe sideways to the neighbouring tab. Carousels consume their own drags first, so they keep working.
                    if (route !in tabSet) return@pointerInput
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            val i = Routes.Tabs.indexOf(route)
                            if (total < -110.dp.toPx() && i < Routes.Tabs.lastIndex) go(Routes.Tabs[i + 1])
                            else if (total > 110.dp.toPx() && i > 0) go(Routes.Tabs[i - 1])
                        },
                        onDragCancel = { total = 0f },
                        onHorizontalDrag = { _, d -> total += d },
                    )
                },
            ) {
                NavHost(
                    nav, startDestination = Routes.Home, modifier = Modifier.fillMaxSize(),
                    enterTransition = { enter(false) }, exitTransition = { exit(false) },
                    popEnterTransition = { enter(true) }, popExitTransition = { exit(true) },
                ) {
                    composable(Routes.Home) { HomeScreen(vm, go) }
                    composable(Routes.Search) { SearchScreen(vm, go) }
                    composable(Routes.Library) { LibraryScreen(vm, go) }
                    composable(Routes.Jam) { JamScreen(vm, go) }
                    composable("artist/{name}") { e -> ArtistScreen(vm, Routes.d(e.arguments?.getString("name")), go, back) }
                    composable("album/{album}/{artist}") { e -> AlbumScreen(vm, Routes.d(e.arguments?.getString("album")), Routes.d(e.arguments?.getString("artist")), go, back) }
                    composable("playlist/{id}") { e -> PlaylistScreen(vm, Routes.d(e.arguments?.getString("id")), go, back) }
                    composable("category/{label}") { e -> CategoryScreen(vm, Routes.d(e.arguments?.getString("label")), go, back) }
                    composable(Routes.Artists) { ArtistsScreen(vm, go, back) }
                    composable(Routes.History) { HistoryScreen(vm, go, back) }
                    composable(Routes.Wrapped) { WrappedScreen(vm, back) }
                    composable(Routes.Profile) { ProfileScreen(vm, go, back) }
                    composable(Routes.Settings) { SettingsScreen(vm, go, back) }
                    composable(Routes.Notifications) { NotificationsScreen(vm, back) }
                    composable(Routes.About) { AboutScreen(vm, back) }
                    composable(Routes.Storage) { DownloadsScreen(vm, go, back) }
                    composable(Routes.Requests) { RequestsScreen(vm, go, back) }
                    composable(Routes.Admin) { AdminScreen(vm, back) }
                }
            }
        }

        // Seasonal scenery sits over the pages and under the player, and never takes a touch.
        ThemeDecor(vm.themeMode)

        PlayerOverlay(vm, go)

        // Sign in slides over everything; it can be reached again from Settings.
        AnimatedVisibility(showSignIn, enter = slideInVertically(tween(320)) { it / 5 } + fadeIn(tween(260)), exit = slideOutVertically(tween(260)) { it / 5 } + fadeOut(tween(200))) {
            BackHandler { showSignIn = false; onWelcomeSeen() }
            Box(Modifier.fillMaxSize().background(SC.Graphite)) { SignInScreen(vm, onDone = { onWelcomeSeen(); showSignIn = false }) }
        }

        // Sheets
        vm.optionsSong?.let { s ->
            SongOptionsSheet(s, vm, onDismiss = { vm.optionsSong = null }, go = go)
        }
        vm.infoSong?.let { s -> SongInfoSheet(s, vm) { vm.infoSong = null } }
        vm.playlistPickerSong?.let { s -> AddToPlaylistSheet(s, vm, onDismiss = { vm.playlistPickerSong = null }) }
        if (vm.createPlaylistOpen) CreatePlaylistSheet(vm, vm.playlistPickerSong, onDismiss = { vm.createPlaylistOpen = false })

        // Snackbar
        val snack = vm.snack
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (ui.song != null) 150.dp else 90.dp, start = 16.dp, end = 16.dp)) {
            AnimatedVisibility(snack != null, enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)) + scaleIn(tween(220), 0.92f), exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140))) {
                val s = remember(snack?.id) { snack }
                if (s != null) Row(
                    Modifier.clip(SS.Lg).background(SC.SurfaceHighest).padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(s.text, ST.LabelLg, modifier = Modifier.weight(1f, fill = false).padding(vertical = 10.dp), maxLines = 2)
                    if (s.action != null) Box(Modifier.padding(start = 8.dp).clip(SS.Full).tap({ vm.snack = null; s.route?.let(go) }, 0.95f).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Txt(s.action, ST.LabelLg, SC.Primary)
                    }
                }
            }
        }
    }
}
