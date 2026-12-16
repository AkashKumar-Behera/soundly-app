package com.zemx.soundly.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * On-device cache for received chat voice notes and stickers.
 * Voice notes are saved on first download and never re-downloaded; stickers are cached by SHA-256.
 */
class ChatMediaCache(context: Context) {
    private val stickerDir = File(context.filesDir, "chat_stickers").apply { mkdirs() }
    private val voiceDir = File(context.filesDir, "chat_voice").apply { mkdirs() }

    fun stickerFile(sha: String): File = File(stickerDir, "$sha.webp")
    fun voiceFile(id: String): File = File(voiceDir, "$id.m4a")

    fun hasSticker(sha: String): Boolean = stickerFile(sha).let { it.exists() && it.length() > 0L }
    fun hasVoice(id: String): Boolean = voiceFile(id).let { it.exists() && it.length() > 0L }

    fun saveSticker(sha: String, bytes: ByteArray): File {
        val f = stickerFile(sha)
        f.writeBytes(bytes)
        return f
    }

    fun saveVoice(id: String, bytes: ByteArray): File {
        val f = voiceFile(id)
        f.writeBytes(bytes)
        return f
    }

    fun listLocalStickerShas(): List<String> =
        stickerDir.listFiles()?.filter { it.extension == "webp" }?.map { it.nameWithoutExtension }.orEmpty()

    companion object {
        fun sha256(bytes: ByteArray): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest(bytes).joinToString("") { "%02x".format(it) }
        }
    }
}
