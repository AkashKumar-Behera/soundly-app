package com.zemx.soundly

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.zemx.soundly.data.Api
import com.zemx.soundly.data.Session
import com.zemx.soundly.player.PlayerController
import okhttp3.OkHttpClient

class SoundlyApp : Application(), ImageLoaderFactory {
    lateinit var session: Session
        private set
    lateinit var api: Api
        private set
    lateinit var player: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        session = Session(this)
        api = Api(session)
        player = PlayerController(this, api, session)
    }

    /** Covers come from /api/thumb which needs the session token; the Api client adds it for our host only. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).okHttpClient(api.client as OkHttpClient).crossfade(true).build()

    companion object {
        lateinit var instance: SoundlyApp
            private set
    }
}
