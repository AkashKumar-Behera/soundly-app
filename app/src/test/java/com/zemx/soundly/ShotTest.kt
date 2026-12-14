package com.zemx.soundly

import android.graphics.Bitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asAndroidBitmap
import com.zemx.soundly.ui.screens.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import java.io.File

/** Renders the @Preview composables headlessly so they can be compared with the Stitch screen.png files. Output dir from -Dshots=... */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h884dp-xhdpi")
class ShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { content() }
        rule.waitForIdle()
        Thread.sleep(2500)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val dm = rule.activity.resources.displayMetrics
        val w = dm.widthPixels; val h = dm.heightPixels
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val dir = File(System.getProperty("shots") ?: "build/shots").also { it.mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun home() = shot("home_dark") { HomePreview() }
    @Test fun search() = shot("search_dark") { SearchPreview() }
    @Test fun library() = shot("library_dark") { LibraryPreview() }
    @Test fun jam() = shot("jam_dark") { JamPreview() }
    @Test fun invite() = shot("jam_invite_join_dark") { InvitePreview() }
    @Test fun nowPlaying() = shot("now_playing_dark") { NowPlayingPreview() }
    @Test fun nowPlayingAmber() = shot("now_playing_dynamic_tint_alt") { NowPlayingAmberPreview() }
    @Test fun lyrics() = shot("full_lyrics_dark") { LyricsPreview() }
    @Test fun queue() = shot("queue_dark") { QueuePreview() }
    @Test fun options() = shot("song_options_dark") { OptionsPreview() }
    @Test fun addToPlaylist() = shot("add_to_playlist_dark") { AddPreview() }
    @Test fun create() = shot("create_playlist_dark") { CreatePreview() }
    @Test fun artist() = shot("artist_page_dark") { ArtistPreview() }
    @Test fun album() = shot("album_page_dark") { AlbumPreview() }
    @Test fun playlist() = shot("playlist_detail_dark") { PlaylistPreview() }
    @Test fun profile() = shot("profile_dark") { ProfilePreview() }
    @Test fun settings() = shot("settings_dark") { SettingsPreview() }
    @Test fun downloads() = shot("downloads_dark") { DownloadsPreview() }
    @Test fun requests() = shot("song_request_status_dark") { RequestsPreview() }
    private fun themed(mode: com.zemx.soundly.ui.theme.ThemeMode, body: @androidx.compose.runtime.Composable () -> Unit) = @androidx.compose.runtime.Composable {
        androidx.compose.runtime.CompositionLocalProvider(com.zemx.soundly.ui.theme.LocalThemeOverride provides mode) { com.zemx.soundly.ui.theme.SoundlyTheme(mode) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.zemx.soundly.ui.theme.SC.Graphite)) { body(); com.zemx.soundly.ui.components.ThemeDecor(mode) }
        } }
    }
    @Test fun themeChristmas() = shot("theme_christmas_home", themed(com.zemx.soundly.ui.theme.ThemeMode.Christmas) { HomePreview() })
    @Test fun themeHalloween() = shot("theme_halloween_home", themed(com.zemx.soundly.ui.theme.ThemeMode.Halloween) { HomePreview() })
    @Test fun themeBatman() = shot("theme_batman_home", themed(com.zemx.soundly.ui.theme.ThemeMode.Batman) { HomePreview() })
    @Test fun themeAmoled() = shot("theme_amoled_settings", themed(com.zemx.soundly.ui.theme.ThemeMode.Amoled) { SettingsPreview() })
    @Test fun wrappedHist() = shot("downloads_empty") { DownloadsPreview() }
    @Test fun signin() = shot("signin") { SignInPreview() }
}
