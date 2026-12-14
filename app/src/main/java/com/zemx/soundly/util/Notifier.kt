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
    const val CH_SLEEP = "sleep"
    const val ACTION_CANCEL_SLEEP = "com.zemx.soundly.SLEEP_CANCEL"
    private const val SLEEP_NOTIF_ID = 4243

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_REQUESTS, "Song requests", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Approved, ready or failed requests" })
        nm.createNotificationChannel(NotificationChannel(CH_DOWNLOADS, "Offline downloads", NotificationManager.IMPORTANCE_LOW).apply { description = "Songs saved for offline play" })
        nm.createNotificationChannel(NotificationChannel(CH_JAM, "Jam", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "People joining your Jam" })
        nm.createNotificationChannel(NotificationChannel(CH_SLEEP, "Sleep timer", NotificationManager.IMPORTANCE_LOW).apply { description = "Active sleep timer countdown"; setShowBadge(false) })
    }

    fun post(ctx: Context, channel: String, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(com.zemx.soundly.R.drawable.ic_launcher_foreground).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setContentIntent(open).setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    fun postSleep(ctx: Context, label: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 10, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val cancel = PendingIntent.getBroadcast(ctx, 11, Intent(ctx, com.zemx.soundly.alarm.AlarmReceiver::class.java).setAction(ACTION_CANCEL_SLEEP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH_SLEEP)
            .setSmallIcon(com.zemx.soundly.R.drawable.ic_launcher_foreground)
            .setContentTitle("Sleep timer")
            .setContentText("Stops in $label")
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open)
            .addAction(0, "Cancel", cancel)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(SLEEP_NOTIF_ID, n) }
    }

    fun cancelSleep(ctx: Context) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(SLEEP_NOTIF_ID) }
    }
}
