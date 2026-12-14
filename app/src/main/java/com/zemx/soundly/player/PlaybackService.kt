package com.zemx.soundly.player

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.zemx.soundly.SoundlyApp
import okhttp3.Request
import java.util.concurrent.Executors

/**
 * Cover art for the notification and lock screen. /api/thumb needs the session token, which the stock loader does not send,
 * so this one fetches through the app's authenticated client and crops YouTube's 16:9 picture to the square cover.
 */
private class AuthBitmapLoader : BitmapLoader {
    private val executor: ListeningExecutorService = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))
    private val client get() = SoundlyApp.instance.api.client

    override fun supportsMimeType(mimeType: String) = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = executor.submit<Bitmap> { square(BitmapFactory.decodeByteArray(data, 0, data.size)) }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = executor.submit<Bitmap> {
        val local = SoundlyApp.instance.offline.coverFile(uri.lastPathSegment ?: "")
        val bytes = if (uri.host == java.net.URI(SoundlyApp.instance.api.base).host) {
            local?.takeIf { it.exists() }?.readBytes() ?: client.newCall(Request.Builder().url(uri.toString()).build()).execute().use { r ->
                if (!r.isSuccessful) throw java.io.IOException("cover ${r.code}")
                r.body!!.bytes()
            }
        } else throw java.io.IOException("not our host")
        square(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
    }

    private fun square(b: Bitmap): Bitmap {
        val side = minOf(b.width, b.height)
        val sq = if (b.width == b.height) b else Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
        return if (sq.width > 512) Bitmap.createScaledBitmap(sq, 512, 512, true) else sq
    }
}

/** Background playback, the media notification and lock screen controls. The player itself lives in [PlayerController]. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession.Builder(this, SoundlyApp.instance.player.sessionPlayer).setBitmapLoader(AuthBitmapLoader()).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = SoundlyApp.instance.player.exo
        if (!p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
