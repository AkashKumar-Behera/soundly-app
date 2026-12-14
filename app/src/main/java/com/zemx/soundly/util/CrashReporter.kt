package com.zemx.soundly.util

import android.content.Context
import com.zemx.soundly.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Saves uncaught exceptions to app storage (stack trace, app and Android version, device model, screen, time, an anonymous install id).
 * No tokens, no account or song information. On the next start the user is asked to share the report.
 */
object CrashReporter {
    /** Sending reports to a backend needs an endpoint that does not exist yet: see deploy/README-crash.md. */
    const val UPLOAD_ENABLED = false

    /** The screen the user was on (set by the app shell), shown in reports. */
    @Volatile var screen: String = "start"

    private lateinit var dir: File
    private var installId = "unknown"

    fun install(context: Context) {
        dir = File(context.filesDir, "crashes").also { it.mkdirs() }
        val prefs = context.getSharedPreferences("crash", Context.MODE_PRIVATE)
        installId = prefs.getString("install", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("install", it).apply() }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { File(dir, "crash-${System.currentTimeMillis()}.txt").writeText(report(e, t.name)) }
            previous?.uncaughtException(t, e)
        }
    }

    /** Removes anything that looks like a secret before it is written or shared (preserving anonymous UUIDs). */
    fun scrub(text: String): String = text
        .replace(Regex("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+"), "Bearer [removed]")
        .replace(Regex("(?i)(token|secret|password|cookie|authorization)=[^&\\s]+"), "$1=[removed]")
        .replace(Regex("(?<![0-9a-fA-F-])[A-Za-z0-9_-]{32,}(?![0-9a-fA-F-])")) { m ->
            if (Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").matches(m.value)) m.value else "[removed]"
        }

    fun report(e: Throwable, thread: String): String = buildString {
        appendLine("Soundly crash report")
        appendLine("Time: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date()))
        appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine("Screen: ${scrub(screen)}")
        appendLine("Thread: ${scrub(thread)}")
        appendLine("Install: $installId")
        appendLine()
        appendLine(scrub(android.util.Log.getStackTraceString(e)))
    }

    fun files(): List<File> = if (::dir.isInitialized) dir.listFiles { f -> f.name.startsWith("crash-") }?.sortedByDescending { it.name }.orEmpty() else emptyList()
    fun text(f: File): String = runCatching { f.readText() }.getOrDefault("")
    fun clear() = files().forEach { it.delete() }

    /** Reports not yet offered to the user. */
    fun unseen(context: Context): List<File> {
        val seen = context.getSharedPreferences("crash", Context.MODE_PRIVATE).getLong("seen", 0)
        return files().filter { it.lastModified() > seen }
    }
    fun markSeen(context: Context) = context.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().putLong("seen", System.currentTimeMillis()).apply()
}
