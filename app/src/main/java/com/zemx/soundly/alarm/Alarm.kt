package com.zemx.soundly.alarm

import com.zemx.soundly.data.songDetail
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.zemx.soundly.MainActivity
import com.zemx.soundly.SoundlyApp
import com.zemx.soundly.data.Session
import com.zemx.soundly.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Wake-up alarm. Uses AlarmManager.setAlarmClock (exact, shown in the status bar). Checks SCHEDULE_EXACT_ALARM on API 31+.
 * When it rings it plays your song or playlist with a slow volume ramp and posts a full-screen notification with Stop and Snooze.
 * If the song cannot load (offline), the phone's alarm tone plays instead. Survives reboot through [BootReceiver].
 */
object Alarm {
    const val CHANNEL = "alarm"
    const val ACTION_RING = "com.zemx.soundly.ALARM_RING"
    const val ACTION_STOP = "com.zemx.soundly.ALARM_STOP"
    const val ACTION_SNOOZE = "com.zemx.soundly.ALARM_SNOOZE"
    const val EXTRA_RINGING = "com.zemx.soundly.EXTRA_ALARM_RINGING"
    private const val NOTIF = 4242
    private var fallback: MediaPlayer? = null
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    private val _ringing = MutableStateFlow(false)
    val ringing: StateFlow<Boolean> = _ringing

    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** The next time (ms) the alarm should ring on a selected day, or null when no day is selected. */
    fun nextTrigger(minutes: Int, days: Int, now: Calendar = Calendar.getInstance()): Long? {
        if (days and 0b1111111 == 0) return null
        for (add in 0..7) {
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, add); set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            val dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Monday = 0
            if (days shr dow and 1 == 1 && c.timeInMillis > now.timeInMillis + 1000) return c.timeInMillis
        }
        return null
    }

    private fun pi(ctx: Context, action: String, code: Int) = PendingIntent.getBroadcast(ctx, code, Intent(ctx, AlarmReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(ctx: Context, s: Session): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pi(ctx, ACTION_RING, 1))
        if (!s.alarmOn) return true
        if (!canScheduleExact(ctx)) return false
        val at = nextTrigger(s.alarmMinutes, s.alarmDays) ?: return true
        val show = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi(ctx, ACTION_RING, 1)); true }.getOrDefault(false)
    }

    fun snooze(ctx: Context, s: Session) {
        stopSound(ctx)
        if (!canScheduleExact(ctx)) return
        val at = System.currentTimeMillis() + s.alarmSnooze * 60_000L
        val am = ctx.getSystemService(AlarmManager::class.java)
        runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, null), pi(ctx, ACTION_RING, 1)) }
    }

    fun ring(ctx: Context) {
        val s = SoundlyApp.instance.session
        _ringing.value = true
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Alarm", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        val full = PendingIntent.getActivity(ctx, 3, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_RINGING, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(com.zemx.soundly.R.drawable.ic_launcher_foreground).setContentTitle("Wake up").setContentText(s.alarmSongTitle.ifBlank { "Soundly alarm" })
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setOngoing(true).setFullScreenIntent(full, true)
            .addAction(0, "Snooze ${s.alarmSnooze} min", pi(ctx, ACTION_SNOOZE, 5)).addAction(0, "Stop", pi(ctx, ACTION_STOP, 6)).build()
        runCatching { nm.notify(NOTIF, n) }
        schedule(ctx, s) // the next day
        val app = SoundlyApp.instance
        scope.launch {
            val songs: List<Song> = runCatching {
                when {
                    s.alarmSource == "liked" -> app.api.likes().shuffled()
                    s.alarmSource == "recent" -> app.api.recent()
                    s.alarmSource.startsWith("pl:") -> app.api.playlist(s.alarmSource.removePrefix("pl:")).second
                    else -> listOfNotNull(app.api.songDetail(s.alarmSource))
                }
            }.getOrDefault(emptyList()).filter { !it.demo }
            if (songs.isEmpty()) { fallbackTone(ctx); return@launch }
            app.player.setVolume(0.05f)
            app.player.play(songs, 0, "Alarm")
            // ramp up over the chosen time; if nothing plays within 15 s (no network), use the tone
            val steps = (s.alarmRampSec.coerceAtLeast(1)) * 2
            for (i in 1..steps) handler.postDelayed({ app.player.setVolume((0.05f + 0.95f * i / steps).coerceAtMost(1f)) }, i * 500L)
            handler.postDelayed({ if (_ringing.value && !app.player.exo.isPlaying) fallbackTone(ctx) }, 15_000)
        }
    }

    private fun fallbackTone(ctx: Context) {
        if (fallback != null) return
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            fallback = MediaPlayer().apply { setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); setDataSource(ctx, uri); isLooping = true; prepare(); start() }
        }
    }

    fun stopSound(ctx: Context) {
        _ringing.value = false
        runCatching { fallback?.stop(); fallback?.release() }; fallback = null
        handler.removeCallbacksAndMessages(null)
        SoundlyApp.instance.player.apply { setPlayingLocal(false); setVolume(1f) }
        ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Alarm.ACTION_RING -> Alarm.ring(context)
            Alarm.ACTION_STOP -> Alarm.stopSound(context)
            Alarm.ACTION_SNOOZE -> Alarm.snooze(context, SoundlyApp.instance.session)
            com.zemx.soundly.util.Notifier.ACTION_CANCEL_SLEEP -> SoundlyApp.instance.player.cancelSleep()
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { Alarm.schedule(context, SoundlyApp.instance.session) }
}
