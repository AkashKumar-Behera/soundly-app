package com.zemx.soundly.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** What version.json says. Hosted by hand (see deploy/README-update.md); the app never talks to the web repo. */
data class UpdateInfo(val versionCode: Int, val versionName: String, val minVersionCode: Int, val apkUrl: String, val sha256: String, val notes: String, val changes: List<String> = emptyList()) {
    fun required(current: Int) = current < minVersionCode
    fun available(current: Int) = current < versionCode
}

object Updater {
    private val http = OkHttpClient()
    const val CHECK_EVERY_MS = 4L * 60 * 60 * 1000

    fun parse(text: String): UpdateInfo? = runCatching {
        val o = Json.parseToJsonElement(text).jsonObject
        val changes = runCatching { o["changes"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.takeIf(String::isNotBlank) } }.getOrNull().orEmpty()
        UpdateInfo(
            o["versionCode"]!!.jsonPrimitive.int, o["versionName"]?.jsonPrimitive?.content ?: "", o["minVersionCode"]?.jsonPrimitive?.int ?: 0,
            o["apkUrl"]!!.jsonPrimitive.content, o["sha256"]?.jsonPrimitive?.content?.lowercase() ?: "", o["notes"]?.jsonPrimitive?.content ?: "",
            changes,
        )
    }.getOrNull()

    suspend fun fetch(url: String): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching { http.newCall(Request.Builder().url(url).header("Cache-Control", "no-cache").build()).execute().use { r -> if (r.isSuccessful) parse(r.body!!.string()) else null } }.getOrNull()
    }

    fun apkFile(context: Context) = File(File(context.filesDir, "updates").also { it.mkdirs() }, "soundly-update.apk")

    /** Downloads (or resumes) the APK, reporting 0..1, and returns true when the sha256 matches. A partial file from an earlier try is continued with a Range request. */
    suspend fun download(context: Context, info: UpdateInfo, progress: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val f = apkFile(context)
            val have = if (f.exists()) f.length() else 0L
            val req = Request.Builder().url(info.apkUrl).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) { f.delete(); return@withContext false }
                val resumed = r.code == 206
                val total = (r.body!!.contentLength().takeIf { it > 0 } ?: 0L) + if (resumed) have else 0L
                RandomAccessFile(f, "rw").use { out ->
                    if (resumed) out.seek(have) else out.setLength(0)
                    var done = if (resumed) have else 0L
                    val buf = ByteArray(64 * 1024)
                    r.body!!.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            val ok = info.sha256.isNotBlank() && sha256(f) == info.sha256
            if (!ok) f.delete()
            ok
        }.getOrDefault(false)
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(64 * 1024); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    /** One-time guide: Android needs "Install unknown apps" switched on for Soundly. */
    fun openInstallPermission(context: Context) = context.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    fun install(context: Context) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apkFile(context))
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
