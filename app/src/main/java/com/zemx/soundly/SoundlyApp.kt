package com.zemx.soundly

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.zemx.soundly.data.Api
import com.zemx.soundly.data.Session
import com.zemx.soundly.player.PlayerController
import okhttp3.OkHttpClient
import kotlinx.coroutines.launch

class SoundlyApp : Application(), ImageLoaderFactory {
    lateinit var session: Session
        private set
    lateinit var api: Api
        private set
    lateinit var player: PlayerController
        private set
    lateinit var offline: com.zemx.soundly.data.OfflineStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.zemx.soundly.util.CrashReporter.install(this)
        com.zemx.soundly.util.Notifier.createChannels(this)
        session = Session(this)
        api = Api(session)
        offline = com.zemx.soundly.data.OfflineStore(this, api, session)
        songCache = com.zemx.soundly.data.SongCache(this, session)
        player = PlayerController(this, api, session, offline, songCache)
        // Automatically upload any saved crash reports on launch (retries next launch if offline).
        kotlinx.coroutines.MainScope().launch {
            session.token.collect { t -> if (t != null) runCatching { com.zemx.soundly.util.CrashReporter.uploadPending(api) } }
        }
        // Keep the widget in step with play, pause, skip, song change, seek, and like/unlike.
        kotlinx.coroutines.MainScope().launch {
            var last = ""
            player.ui.collect { u ->
                val k = "${u.song?.id}|${u.playing}|${u.song?.liked}|${u.positionMs / 5000}"
                if (k != last) {
                    last = k
                    runCatching { com.zemx.soundly.widget.refreshWidget(this@SoundlyApp, clearOverride = true) }
                }
            }
        }
    }

    /** Covers come from /api/thumb which needs the session token; the Api client adds it for our host only. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).okHttpClient(api.client as OkHttpClient).crossfade(120).respectCacheHeaders(false)
            .components { add(coil.decode.SvgDecoder.Factory()) }
            .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("covers")).maxSizeBytes(com.zemx.soundly.data.CacheLimits.clampImage(session.imageCacheMb).toLong() * 1024 * 1024).build() }
            .build()

    lateinit var songCache: com.zemx.soundly.data.SongCache

    companion object {
        lateinit var instance: SoundlyApp
            private set
    }
}
