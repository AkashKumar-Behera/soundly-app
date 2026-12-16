package com.zemx.soundly.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.zemx.soundly.MainActivity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class WidgetFriendEntry(
    val userId: String,
    val name: String,
    val songId: String,
    val songTitle: String,
    val songArtist: String,
    val playing: Boolean,
)

object FriendsWidgetStore {
    private const val PREFS = "soundly_friends_widget"
    private const val KEY = "entries"
    private val json = Json { ignoreUnknownKeys = true }

    fun save(ctx: Context, entries: List<WidgetFriendEntry>) {
        val trimmed = entries.take(4)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, json.encodeToString(trimmed))
            .apply()
    }

    fun load(ctx: Context): List<WidgetFriendEntry> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<WidgetFriendEntry>>(raw) }.getOrDefault(emptyList())
    }
}

class FriendsNowWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entries = FriendsWidgetStore.load(context)
        provideContent {
            FriendsWidgetBody(context, entries)
        }
    }
}

@Composable
private fun FriendsWidgetBody(context: Context, entries: List<WidgetFriendEntry>) {
    val openApp = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xFF141418)))
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(openApp)),
    ) {
        Text(
            text = "Friends listening",
            style = TextStyle(color = ColorProvider(Color(0xFF1DB954)), fontSize = 13.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(GlanceModifier.height(8.dp))
        if (entries.isEmpty()) {
            Text(
                text = "No friends playing right now",
                style = TextStyle(color = ColorProvider(Color(0xFF9E9EA8)), fontSize = 12.sp),
            )
        } else {
            entries.take(4).forEach { f ->
                val songIntent = Intent(Intent.ACTION_VIEW, Uri.parse("soundly://song/${f.songId}"), context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable(actionStartActivity(songIntent)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = f.name,
                            style = TextStyle(color = ColorProvider(Color.White), fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                        Text(
                            text = "${f.songTitle} · ${f.songArtist}",
                            style = TextStyle(color = ColorProvider(Color(0xFFA0A0AA)), fontSize = 11.sp),
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = if (f.playing) "▶" else "⏸",
                        style = TextStyle(color = ColorProvider(Color(0xFF1DB954)), fontSize = 12.sp),
                    )
                }
            }
        }
    }
}

class FriendsNowWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FriendsNowWidget()
}


suspend fun refreshFriendsWidget(context: Context) {
    runCatching { FriendsNowWidget().updateAll(context) }
}
