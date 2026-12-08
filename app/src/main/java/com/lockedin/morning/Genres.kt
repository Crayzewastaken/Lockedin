package com.lockedin.morning

import android.content.Context
import android.util.Log
import org.json.JSONObject

/**
 * Genres (Business, Study, Sports, …). Each genre is a list of YouTube channels.
 *
 * The list ships inside the app (assets/genres.json). Once a day the app also downloads the
 * newest copy of that same file from GitHub, so channels can be added or fixed without a new APK.
 */
object Genres {
    data class Channel(val name: String, val id: String)
    data class Genre(val id: String, val name: String, val emoji: String, val about: String, val channels: List<Channel>)

    private const val REMOTE =
        "https://raw.githubusercontent.com/Crayzewastaken/Lockedin/main/app/src/main/assets/genres.json"
    private const val DAY = 24 * 3600 * 1000L

    /** Set by [Prefs] so code that only has a Prefs can still read the genre list. */
    @Volatile var appCtx: Context? = null
    @Volatile private var cache: List<Genre>? = null
    @Volatile private var refreshing = false

    fun all(ctx: Context): List<Genre> {
        cache?.let { return it }
        val p = Prefs(ctx)
        val remote = p.sp.getString("genresJson", "") ?: ""
        val list = parse(remote).ifEmpty {
            parse(try { ctx.assets.open("genres.json").bufferedReader().use { it.readText() } } catch (_: Exception) { "" })
        }
        cache = list
        return list
    }

    /** The genres you switched on. */
    fun selected(ctx: Context, p: Prefs = Prefs(ctx)): List<Genre> {
        val ids = selectedIds(p)
        return all(ctx).filter { it.id in ids }
    }

    fun selectedIds(p: Prefs): Set<String> =
        p.genres.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun setSelected(p: Prefs, ids: Collection<String>) {
        p.genres = ids.distinct().joinToString(",")
        p.poolFetchedAt = 0L // rebuild the video list with the new channels
    }

    /** Channel names from your genres (your own YouTubers are added on top in [YouTube.channelList]). */
    fun channelNames(ctx: Context, p: Prefs = Prefs(ctx)): List<String> =
        selected(ctx, p).flatMap { g -> g.channels.map { it.name } }

    /** Same, using the app context [Prefs] stored. */
    fun channelNames(p: Prefs): List<String> = appCtx?.let { channelNames(it, p) } ?: emptyList()

    /** Known channel ID for a name, from any genre (lets us read the channel's newest uploads). */
    fun idFor(ctx: Context, name: String): String? =
        all(ctx).asSequence().flatMap { it.channels.asSequence() }
            .firstOrNull { YouTube.matches(it.name, name) && it.name.length >= 3 }?.id

    /** Which genre a channel belongs to (for stats), or null for your own YouTubers. */
    fun genreOf(ctx: Context, author: String): Genre? =
        all(ctx).firstOrNull { g -> g.channels.any { YouTube.matches(author, it.name) } }

    /** Background: fetch the newest genre list from GitHub at most once a day. */
    fun refreshAsync(ctx: Context) {
        val app = ctx.applicationContext
        val p = Prefs(app)
        if (refreshing || System.currentTimeMillis() - p.sp.getLong("genresFetchedAt", 0L) < DAY) return
        refreshing = true
        Thread {
            try {
                val body = Http.get(REMOTE)
                if (parse(body).isNotEmpty()) {
                    p.sp.edit().putString("genresJson", body).putLong("genresFetchedAt", System.currentTimeMillis()).apply()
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
