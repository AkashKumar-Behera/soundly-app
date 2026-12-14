package com.zemx.soundly

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.zemx.soundly.nav.Routes
import com.zemx.soundly.nav.tabTap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The exact steps from the J26 bug report, on a real NavController with the app's real tab-tap logic. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabNavTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var nav: NavHostController

    private fun start() {
        rule.setContent {
            nav = rememberNavController()
            NavHost(nav, Routes.Home) {
                listOf(Routes.Home, Routes.Search, Routes.Library, Routes.Jam, Routes.Profile, Routes.Settings, Routes.Requests, Routes.Admin).forEach { r -> composable(r) { Text(r) } }
                composable("playlist/{id}") { Text("playlist") }
            }
        }
        rule.waitForIdle()
    }

    private val here get() = nav.currentBackStackEntry?.destination?.route
    private fun go(r: String) { rule.runOnUiThread { nav.navigate(r) { launchSingleTop = true } }; rule.waitForIdle() }
    private fun tap(r: String) { val cur = here; rule.runOnUiThread { nav.tabTap(r, cur) }; rule.waitForIdle() }
    private fun back() { rule.runOnUiThread { nav.popBackStack() }; rule.waitForIdle() }

    @Test fun jamOpensFromSettingsAndBackGoesHome() {
        start()
        go(Routes.Profile); go(Routes.Settings)
        tap(Routes.Jam); assertEquals(Routes.Jam, here)
        back(); assertEquals(Routes.Home, here)
    }

    @Test fun jamOpensFromProfileAfterVisitingJamBefore() {
        start()
        tap(Routes.Jam); tap(Routes.Home)           // Jam was visited earlier (the stale "last tab" case)
        go(Routes.Profile); go(Routes.Settings)
        tap(Routes.Jam); assertEquals(Routes.Jam, here)
        go(Routes.Profile)
        tap(Routes.Jam); assertEquals(Routes.Jam, here) // from a nested screen on the Jam tab: pops to its root
    }

    @Test fun everyTabOpensFromEveryNestedScreen() {
        start()
        for (nested in listOf(Routes.Profile, Routes.Settings, Routes.Requests, Routes.Admin, "playlist/x")) {
            for (tab in Routes.Tabs) {
                tap(Routes.Home); go(nested)
                tap(tab); assertEquals("$nested -> $tab", tab, here)
            }
        }
    }

    @Test fun eachTabKeepsItsOwnStack() {
        start()
        tap(Routes.Library); go("playlist/a")
        tap(Routes.Search); assertEquals(Routes.Search, here)
        tap(Routes.Library); assertEquals("playlist/{id}", here)   // restored
        back(); assertEquals(Routes.Library, here)
        back(); assertEquals(Routes.Home, here)
    }

    @Test fun tappingCurrentTabFromNestedPopsToRoot() {
        start()
        tap(Routes.Library); go("playlist/a"); go(Routes.Profile)
        tap(Routes.Library); assertEquals(Routes.Library, here)
    }
}
