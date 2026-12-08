package com.lockedin.morning.data

import android.content.Context
import android.util.Log
import com.lockedin.morning.App
import com.lockedin.morning.core.Http
import org.json.JSONObject

/**
 * Genres (Business, Study, Sports, …). Each genre is a hand-picked list of YouTube channels.
 * The list ships in assets/genres.json. Once a day the app downloads the newest copy of that
 * file from GitHub, so channels can be added or fixed without a new APK.
 */
object Genres {
    data class Channel(val name: String, val id: String)
    data class Genre(val id: String, val name: String, val emoji: String, val about: String, val channels: List<Channel>)

    private const val REMOTE =
        "https://raw.githubusercontent.com/Crayzewastaken/Lockedin/main/app/src/main/assets/genres.json"
    private const val DAY = 24 * 3600 * 1000L

    @Volatile private var cache: List<Genre>? = null
    @Volatile private var refreshing = false

    fun all(ctx: Context = App.ctx): List<Genre> {
        cache?.let { return it }
        val remote = App.settings.sp.getString("genresJson", "") ?: ""
        val list = parse(remote).ifEmpty {
            parse(try { ctx.assets.open("genres.json").bufferedReader().use { it.readText() } } catch (_: Exception) { "" })
        }
        cache = list
        return list
    }

    fun selected(): List<Genre> {
        val ids = App.settings.genres
        return all().filter { it.id in ids }
    }

    /** Channels from your genres plus the ones you added yourself. */
    fun channelNames(): List<String> =
        (customChannels() + selected().flatMap { g -> g.channels.map { it.name } }).distinctBy { it.lowercase() }

    fun customChannels(): List<String> =
        App.settings.customChannels.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }

    fun idFor(name: String): String? =
        all().asSequence().flatMap { it.channels.asSequence() }
            .firstOrNull { matches(it.name, name) && it.name.length >= 3 }?.id?.takeIf { it.startsWith("UC") }

    fun genreOf(channel: String): Genre? = all().firstOrNull { g -> g.channels.any { matches(channel, it.name) } }

    fun matches(a: String, b: String): Boolean {
        val x = a.lowercase().replace(" ", "")
        val y = b.lowercase().replace(" ", "")
        return x.isNotEmpty() && y.isNotEmpty() && (x == y || x.contains(y) || y.contains(x))
    }

    /** Background: fetch the newest genre list from GitHub at most once a day. */
    fun refreshAsync() {
        val s = App.settings
        if (refreshing || System.currentTimeMillis() - s.sp.getLong("genresFetchedAt", 0L) < DAY) return
        refreshing = true
        Thread {
            try {
                val body = Http.get(REMOTE)
                if (parse(body).isNotEmpty()) {
                    s.sp.edit().putString("genresJson", body).putLong("genresFetchedAt", System.currentTimeMillis()).apply()
                    cache = null
                }
            } catch (e: Exception) {
                Log.w("LockedIn", "genre refresh failed: ${e.message}")
            } finally {
                refreshing = false
            }
        }.start()
    }

    private fun parse(s: String): List<Genre> = try {
        val arr = JSONObject(s).getJSONArray("genres")
        (0 until arr.length()).mapNotNull { i ->
            val g = arr.optJSONObject(i) ?: return@mapNotNull null
            val ch = g.optJSONArray("channels")
            val channels = (0 until (ch?.length() ?: 0)).mapNotNull { j ->
                val c = ch!!.optJSONObject(j) ?: return@mapNotNull null
                val name = c.optString("name")
                if (name.isBlank()) null else Channel(name, c.optString("id"))
            }
            if (g.optString("id").isBlank() || channels.isEmpty()) null
            else Genre(g.optString("id"), g.optString("name"), g.optString("emoji"), g.optString("about"), channels)
        }
    } catch (_: Exception) {
        emptyList()
    }
}
