package com.zemx.soundly.player

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.zemx.soundly.SoundlyApp

/** Background playback, the media notification and lock screen controls. The player itself lives in [PlayerController]. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession.Builder(this, SoundlyApp.instance.player.exo).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val p = SoundlyApp.instance.player.exo
        if (!p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
