package com.zemx.soundly.util

import android.content.Context
import com.zemx.soundly.BuildConfig
import com.zemx.soundly.data.Api
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Saves uncaught exceptions locally as scrubbed JSON and automatically POSTs them to
 * `${api.base}/api/crash-reports` on next launch (retrying if offline, deleting after 2xx).
 * Never opens a share sheet.
 */
object CrashReporter {
    /** The screen the user was on (set by the app shell), recorded in crash reports. */
    @Volatile var screen: String = "start"

    private lateinit var dir: File
    private var installId = "unknown"

    fun install(context: Context) {
        dir = File(context.filesDir, "crashes").also { it.mkdirs() }
        val prefs = context.getSharedPreferences("crash", Context.MODE_PRIVATE)
        installId = prefs.getString("install", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("install", it).apply() }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { File(dir, "crash-${System.currentTimeMillis()}.json").writeText(reportJson(e, t.name)) }
            previous?.uncaughtException(t, e)
        }
    }

    /** Removes anything that looks like a secret before it is written or sent (preserving anonymous UUIDs). */
    fun scrub(text: String): String = text
        .replace(Regex("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+"), "Bearer [removed]")
        .replace(Regex("(?i)(token|secret|password|cookie|authorization)=[^&\\s]+"), "$1=[removed]")
        .replace(Regex("(?<![0-9a-fA-F-])[A-Za-z0-9_-]{32,}(?![0-9a-fA-F-])")) { m ->
            if (Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").matches(m.value)) m.value else "[removed]"
        }

    fun reportJson(e: Throwable, thread: String): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        return buildJsonObject {
            put("installId", installId)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("versionCode", BuildConfig.VERSION_CODE)
            put("androidVersion", android.os.Build.VERSION.RELEASE ?: "")
            put("androidApi", android.os.Build.VERSION.SDK_INT)
            put("deviceModel", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim())
            put("screen", scrub(screen))
            put("thread", scrub(thread))
            put("occurredAt", iso)
            put("stackTrace", scrub(android.util.Log.getStackTraceString(e)).take(24_000))
        }.toString()
    }

    fun files(): List<File> =
        if (::dir.isInitialized) dir.listFiles { f -> f.name.startsWith("crash-") }?.sortedByDescending { it.name }.orEmpty() else emptyList()

    fun text(f: File): String = runCatching { f.readText() }.getOrDefault("")
    fun clear() = files().forEach { it.delete() }

    /**
     * Automatically uploads all pending crash reports to `${api.base}/api/crash-reports`.
     * Deletes each report on HTTP 2xx; keeps it on disk to retry next launch if offline or server rejects.
     * Returns the number of reports successfully uploaded.
     */
    suspend fun uploadPending(api: Api): Int = withContext(Dispatchers.IO) {
        val pending = files()
        if (pending.isEmpty()) return@withContext 0
        var sent = 0
        val mediaType = "application/json; charset=utf-8".toMediaType()
        for (f in pending) {
            val body = text(f)
            if (body.isBlank()) { f.delete(); continue }
            val payload = if (body.trimStart().startsWith("{")) body else buildJsonObject {
                put("installId", installId)
                put("appVersion", BuildConfig.VERSION_NAME)
                put("versionCode", BuildConfig.VERSION_CODE)
                put("androidVersion", android.os.Build.VERSION.RELEASE ?: "")
                put("androidApi", android.os.Build.VERSION.SDK_INT)
                put("deviceModel", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim())
                put("screen", "legacy")
                put("occurredAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(f.lastModified())))
                put("stackTrace", scrub(body).take(24_000))
            }.toString()
            val ok = runCatching {
                val req = Request.Builder()
                    .url("${api.base}/api/crash-reports")
                    .header("Origin", api.base)
                    .post(payload.toRequestBody(mediaType))
                    .build()
                api.client.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (ok) { f.delete(); sent++ }
        }
        sent
    }
}
