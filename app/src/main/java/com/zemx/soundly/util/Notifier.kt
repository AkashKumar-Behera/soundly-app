package com.zemx.soundly.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zemx.soundly.MainActivity

/** Real local notifications for the toggles on the Notifications page. */
object Notifier {
    const val CH_REQUESTS = "requests"
    const val CH_DOWNLOADS = "downloads"
    const val CH_JAM = "jam"

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_REQUESTS, "Song requests", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Approved, ready or failed requests" })
        nm.createNotificationChannel(NotificationChannel(CH_DOWNLOADS, "Offline downloads", NotificationManager.IMPORTANCE_LOW).apply { description = "Songs saved for offline play" })
        nm.createNotificationChannel(NotificationChannel(CH_JAM, "Jam", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "People joining your Jam" })
    }

    fun post(ctx: Context, channel: String, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(com.zemx.soundly.R.drawable.ic_launcher_foreground).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setContentIntent(open).setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}
