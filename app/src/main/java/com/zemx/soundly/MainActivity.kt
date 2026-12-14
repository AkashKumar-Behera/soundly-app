package com.zemx.soundly

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.zemx.soundly.nav.AppShell
import com.zemx.soundly.nav.Routes
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SoundlyTheme
import com.zemx.soundly.ui.theme.ThemeMode
import com.zemx.soundly.ui.components.rememberTint
import androidx.compose.runtime.collectAsState
import androidx.activity.SystemBarStyle

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun handleLink(i: android.content.Intent?) {
        when (i?.action) {
            "com.zemx.soundly.LIKED" -> { vm.shortcut = Routes.playlist("liked"); i.action = null }
            "com.zemx.soundly.SEARCH" -> { vm.shortcut = Routes.Search; i.action = null }
            "com.zemx.soundly.JAM" -> { vm.shortcut = Routes.Jam; i.action = null }
            android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val q = i.getStringExtra(android.app.SearchManager.QUERY)
                    ?: i.getStringExtra("query")
                    ?: i.getStringExtra(android.provider.MediaStore.EXTRA_MEDIA_TITLE)
                vm.playFromVoiceSearch(q)
                i.action = null
                return
            }
        }
        if (i?.getBooleanExtra(com.zemx.soundly.alarm.Alarm.EXTRA_RINGING, false) == true) {
            if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        }
        val u = i?.data ?: return
        val segs = u.pathSegments
        // /s/<type>/<id> App Links
        if (segs.size >= 3 && segs[0] == "s") {
            val type = segs[1]
            val id = android.net.Uri.decode(segs[2])
            when (type) {
                "song" -> { vm.openSongLink(id); i.data = null; return }
                "playlist" -> { vm.shortcut = Routes.playlist(id); i.data = null; return }
                "artist" -> { vm.shortcut = Routes.artist(id); i.data = null; return }
                "invite" -> { vm.openInviteLink(id); i.data = null; return }
                "album" -> {
                    val parts = id.split("::", limit = 2)
                    vm.shortcut = Routes.album(parts[0], parts.getOrElse(1) { "" })
                    i.data = null
                    return
                }
            }
        }
        val songId = when {
            u.scheme == "soundly" && u.host == "song" -> segs.firstOrNull()
            segs.firstOrNull() == "song" -> segs.getOrNull(1)
            else -> null
        }
        if (!songId.isNullOrBlank()) { vm.openSongLink(songId); i.data = null; return }
        val code = when {
            u.scheme == "soundly" && u.host == "jam" -> segs.firstOrNull()
            segs.firstOrNull() == "room" -> segs.getOrNull(1)
            else -> null
        }
        if (!code.isNullOrBlank()) { vm.openJamLink(code); i.data = null }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val prefs = getSharedPreferences("soundly_ui", MODE_PRIVATE)
        val firstRun = !prefs.getBoolean("welcome_seen", false) && vm.session.tokenValue == null
        handleLink(intent)
        setContent {
            val song = vm.player.ui.collectAsState().value.song
            val tint = rememberTint(song, vm.themeMode == ThemeMode.Dynamic)
            val accent = if (song != null && vm.themeMode == ThemeMode.Dynamic) tint.color else null
            SoundlyTheme(vm.themeMode, accent) {
                Box(Modifier.fillMaxSize().background(SC.Graphite)) {
                    androidx.compose.runtime.LaunchedEffect(Unit) { vm.checkForUpdate(true) }
                    AppShell(vm, startOnSignIn = firstRun, onWelcomeSeen = { prefs.edit().putBoolean("welcome_seen", true).apply() })
                    vm.update?.let { u -> if (vm.updateRequired || !vm.updateDismissed) com.zemx.soundly.ui.screens.UpdateOverlay(u, vm.updateRequired) { vm.updateDismissed = true } }
                }
            }
        }
    }
}
