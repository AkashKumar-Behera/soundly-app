package com.zemx.soundly.data

import java.util.Calendar
import java.util.Random

/** A time-of-day / mood mix built from the library's categories, the user's likes and recent plays. */
data class MoodMix(val id: String, val title: String, val hue: Int, val songs: List<Song>)

object Moods {
    private class Mood(val id: String, val title: String, val hue: Int, val words: List<String>, val hours: IntRange)

    private val all = listOf(
        Mood("morning", "Morning", 40, listOf("acoustic", "pop", "indie", "folk", "chill", "soft"), 5..10),
        Mood("focus", "Focus", 210, listOf("lofi", "lo-fi", "instrumental", "classical", "ambient", "jazz", "study", "piano"), 9..16),
        Mood("workout", "Workout", 5, listOf("rock", "hip", "rap", "electronic", "dance", "edm", "metal", "punk", "trap"), 15..19),
        Mood("evening", "Evening", 280, listOf("r&b", "soul", "pop", "indie", "chill", "jazz"), 17..22),
        Mood("latenight", "Late night", 240, listOf("chill", "ambient", "lofi", "lo-fi", "r&b", "dream", "night", "slow"), 21..28),
    )

    /** Which mood fits [hour] (0-23) best; the order puts the current one first. */
    fun order(hour: Int): List<String> = all.sortedBy { m -> val h = if (hour < 5) hour + 24 else hour; if (h in m.hours) 0 else minOf(kotlin.math.abs(h - m.hours.first), kotlin.math.abs(h - m.hours.last)) }.map { it.id }

    /**
     * Builds up to [limit] mixes. The pick of songs inside a mix is shuffled with a seed from today's date, so it is stable all day
     * and new tomorrow. Liked songs that share a category word are put first.
     */
    suspend fun build(api: Api, categories: List<Category>, liked: List<Song>, now: Calendar = Calendar.getInstance(), limit: Int = 4): List<MoodMix> {
        val seed = now.get(Calendar.YEAR) * 1000L + now.get(Calendar.DAY_OF_YEAR)
        val likedIds = liked.map { it.id }.toSet()
        val byId = all.associateBy { it.id }
        val out = mutableListOf<MoodMix>()
        for (id in order(now.get(Calendar.HOUR_OF_DAY))) {
            if (out.size >= limit) break
            val m = byId[id] ?: continue
            val cats = categories.filter { c -> m.words.any { w -> c.label.contains(w, true) } }.take(3)
            if (cats.isEmpty()) continue
            val songs = cats.flatMap { c -> runCatching { api.categorySongs(c.label) }.getOrDefault(emptyList()) }.distinctBy { it.id }
            if (songs.size < 4) continue
            val rnd = Random(seed + m.id.hashCode())
            val picked = songs.shuffled(rnd).sortedByDescending { it.id in likedIds }.take(25)
            out += MoodMix(m.id, m.title, m.hue, picked)
        }
        return out
    }
}
