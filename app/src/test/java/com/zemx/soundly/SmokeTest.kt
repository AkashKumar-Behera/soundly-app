package com.zemx.soundly

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Launches the real activity (shell, view model, player, nav) offline to catch crashes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h884dp-xhdpi", application = SoundlyApp::class)
class SmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val dm = rule.activity.resources.displayMetrics
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(dm.widthPixels, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(dm.heightPixels, android.view.View.MeasureSpec.EXACTLY))
        view.layout(0, 0, dm.widthPixels, dm.heightPixels)
        val bmp = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val dir = File(System.getProperty("shots") ?: "build/shots").also { it.mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun launchesAndNavigates() {
        shot("app_start")
        rule.onNodeWithText("Continue with demo data").performClick()
        shot("app_home")
        rule.onAllNodesWithText("Afterglow in Tokyo")[0].performClick()
        rule.mainClock.advanceTimeBy(600)
        shot("app_home_playing")
        rule.onNodeWithContentDescription("Search").performClick()
        shot("app_search")
        rule.onNodeWithContentDescription("Library").performClick()
        shot("app_library")
        rule.onNodeWithContentDescription("Jam").performClick()
        shot("app_jam")
        rule.onNodeWithText("Start a Jam").performClick()
        shot("app_jam_started")
        rule.onNodeWithText("Afterglow in Tokyo").performClick()
        rule.mainClock.advanceTimeBy(800)
        shot("app_player")
        rule.onNodeWithContentDescription("Queue").performClick()
        shot("app_queue")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithContentDescription("Lyrics").performClick()
        rule.mainClock.advanceTimeBy(600)
        shot("app_lyrics")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithContentDescription("More options").performClick()
        rule.mainClock.advanceTimeBy(600)
        shot("app_sheet")
    }
}
