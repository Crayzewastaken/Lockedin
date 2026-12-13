package com.lockedin.morning.learn

import android.text.Html
import com.lockedin.morning.App
import com.lockedin.morning.core.Http
import com.lockedin.morning.data.Genres
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Finds videos from your channels and downloads transcripts. Uses YouTube's own app
 * endpoints and channel RSS feeds (no key needed). All calls block: use a background thread.
 */
object YouTube {
    data class Candidate(val id: String, val title: String, val channel: String, val lengthSec: Int)
    data class Picked(val id: String, val title: String, val channel: String, val lengthSec: Int, val transcript: String)

    private const val WEB_VERSION = "2.20250310.01.00"
    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    private const val POOL_TTL = 24 * 3600 * 1000L
    private const val POOL_VER = 4

    private data class Client(val body: JSONObject, val headers: Map<String, String>)

    private fun androidClient() = Client(
        JSONObject().put("clientName", "ANDROID").put("clientVersion", "20.10.38").put("androidSdkVersion", 34)
            .put("osName", "Android").put("osVersion", "14").put("hl", "en").put("gl", "US"),
        mapOf(
            "User-Agent" to "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
            "X-YouTube-Client-Name" to "3", "X-YouTube-Client-Version" to "20.10.38",
        ),
    )

    private fun iosClient() = Client(
        JSONObject().put("clientName", "IOS").put("clientVersion", "20.10.4").put("deviceMake", "Apple")
            .put("deviceModel", "iPhone16,2").put("osName", "iPhone").put("osVersion", "18.3.2.22D82").put("hl", "en").put("gl", "US"),
        mapOf(
            "User-Agent" to "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            "X-YouTube-Client-Name" to "5", "X-YouTube-Client-Version" to "20.10.4",
        ),
    )

    fun thumb(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    // ------------------------------------------------------------------ pick

    /** Unwatched videos from [channels] in the length range, taking turns between channels. */
    fun candidates(channels: List<String>, minSec: Int, maxSec: Int, seen: Set<String>, count: Int): List<Candidate> {
        val all = loadPool().filter { c -> channels.isEmpty() || channels.any { Genres.matches(c.channel, it) } }
            .filter { it.lengthSec == 0 || it.lengthSec in minSec..maxSec }
        if (all.isEmpty()) return emptyList()
        var fresh = all.filter { it.id !in seen }
        if (fresh.isEmpty()) fresh = all
        val byChannel = fresh.shuffled()
            .sortedBy { if (it.lengthSec > 0 && it.title.isNotEmpty()) 0 else 1 }
            .groupBy { it.channel.lowercase().ifEmpty { "?" } }
            .values.shuffled().map { it.toMutableList() }
        val out = mutableListOf<Candidate>()
        while (out.size < count && byChannel.any { it.isNotEmpty() }) {
            for (list in byChannel) if (list.isNotEmpty() && out.size < count) out.add(list.removeAt(0))
        }
        return out
    }

    /** Checks a video can play embedded and reads its transcript (may be empty). Throws with the reason if unusable. */
    fun verify(c: Candidate, minSec: Int, maxSec: Int): Picked {
        val player = playerInfo(c.id)
            ?: if (c.lengthSec in minSec..maxSec) return Picked(c.id, c.title, c.channel, c.lengthSec, "")
            else throw Exception("couldn't read video details")
        val ps = player.optJSONObject("playabilityStatus")
        if (ps == null || ps.optString("status") != "OK") throw Exception("video not playable")
        if (ps.has("playableInEmbed") && !ps.optBoolean("playableInEmbed", true)) throw Exception("video can't be embedded")
        val d = player.optJSONObject("videoDetails") ?: throw Exception("no video details")
        if (d.optBoolean("isLive", false) || d.optBoolean("isUpcoming", false)) throw Exception("live stream")
        val len = d.optString("lengthSeconds").toIntOrNull() ?: 0
        if (len < minSec || len > maxSec) throw Exception("wrong length")
        val t = try { transcript(player) } catch (_: Exception) { null } ?: ""
        return Picked(c.id, d.optString("title", c.title), d.optString("author", c.channel), len, t)
    }

    /** First usable video from your channels. Prefers ones with a transcript. */
    fun pick(channels: List<String>, minSec: Int, maxSec: Int, seen: Set<String>): Picked {
        val list = candidates(channels, minSec, maxSec, seen, 16)
        if (list.isEmpty()) throw Exception("No videos found for your channels at ${minSec / 60}–${maxSec / 60} min")
        var problem = "no candidate worked"
        var fallback: Picked? = null
        for (c in list) {
            try {
                val v = verify(c, minSec, maxSec)
                if (v.transcript.length >= 1500) return v
                if (fallback == null) fallback = v
            } catch (e: Exception) {
                problem = e.message ?: problem
            }
        }
        return fallback ?: throw Exception("Couldn't find a usable video ($problem)")
    }

    /** Full details for a single video (shared link or queue). */
    fun load(id: String): Picked {
        val player = playerInfo(id)
        if (player == null) {
            val o = oembed(id)
            return Picked(id, o?.first ?: "YouTube video", o?.second ?: "", 0, "")
        }
        val d = player.optJSONObject("videoDetails")
        val t = try { transcript(player) } catch (_: Exception) { null } ?: ""
        return Picked(id, d?.optString("title") ?: "", d?.optString("author") ?: "", d?.optString("lengthSeconds")?.toIntOrNull() ?: 0, t)
    }

    /** Title and channel from YouTube's public oEmbed endpoint. */
    fun oembed(id: String): Pair<String, String>? = try {
        val j = JSONObject(Http.get("https://www.youtube.com/oembed?format=json&url=" +
            URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8"), timeoutSec = 15))
        j.optString("title") to j.optString("author_name")
    } catch (_: Exception) { null }

    /** All 11-character video IDs found in some text (links, IDs). */
    fun idsIn(text: String): List<String> {
        val re = Regex("(?:v=|youtu\\.be/|shorts/|embed/|live/)([A-Za-z0-9_-]{11})")
        val out = mutableListOf<String>()
        for (part in text.split("\n", ",", " ")) {
            val t = part.trim()
            if (t.isEmpty()) continue
            val m = re.find(t)
            when {
                m != null -> out.add(m.groupValues[1])
                Regex("^[A-Za-z0-9_-]{11}$").matches(t) -> out.add(t)
            }
        }
        return out.distinct()
    }

    // ------------------------------------------------------------------ pool

    /**
     * Every video we know from your channels, rebuilt once a day so new uploads show up:
     * each channel's RSS feed (newest ~15 uploads, Shorts skipped) plus a length-filtered search.
     */
    @Synchronized
    fun loadPool(force: Boolean = false): List<Candidate> {
        val sp = App.settings.sp
        val s = App.settings
        if (sp.getInt("poolVer", 0) < POOL_VER) sp.edit().putInt("poolVer", POOL_VER).putLong("poolAt", 0L).apply()
        val key = Genres.channelNames().joinToString("|") + "#${s.minMinutes}-${s.maxMinutes}"
        val cachedJson = sp.getString("poolJson", "") ?: ""
        val fresh = !force && System.currentTimeMillis() - sp.getLong("poolAt", 0L) < POOL_TTL && sp.getString("poolKey", "") == key
        if (fresh && cachedJson.isNotEmpty()) parsePool(cachedJson).takeIf { it.isNotEmpty() }?.let { return it }

        val names = Genres.channelNames()
        val custom = Genres.customChannels().map { it.lowercase() }.toSet()
        val exec = Executors.newFixedThreadPool(6)
        val found = try {
            names.map { name ->
                exec.submit<List<Candidate>> {
                    val out = mutableListOf<Candidate>()
                    try { out.addAll(rssVideos(name)) } catch (_: Exception) {}
                    try {
                        out.addAll(if (s.youtubeKey.isNotBlank()) dataApiVideos(name) else searchVideos(name, deep = name.lowercase() in custom))
                    } catch (_: Exception) {
                        try { out.addAll(searchVideos(name, deep = false)) } catch (_: Exception) {}
                    }
                    out
                }
            }.flatMap { f -> try { f.get(90, TimeUnit.SECONDS) } catch (_: Exception) { emptyList() } }
        } finally {
            exec.shutdownNow()
        }
        val filtered = found.filter { it.lengthSec == 0 || it.lengthSec in 180..4 * 3600 }
            .groupBy { it.id }.map { (_, same) -> same.maxByOrNull { it.lengthSec }!! }
        if (filtered.isNotEmpty()) {
            sp.edit().putString("poolJson", poolToJson(filtered)).putLong("poolAt", System.currentTimeMillis()).putString("poolKey", key).apply()
            return filtered
        }
        return parsePool(cachedJson)
    }

    fun warmUpAsync() {
        val sp = App.settings.sp
        if (System.currentTimeMillis() - sp.getLong("poolAt", 0L) < POOL_TTL) return
        Thread { try { loadPool() } catch (_: Exception) {} }.start()
    }

    /** Channel ID for a name: from the genre list, else looked up once and remembered. */
    fun channelId(name: String): String? {
        Genres.idFor(name)?.let { return it }
        val sp = App.settings.sp
        val key = "chanid_" + name.lowercase()
        sp.getString(key, null)?.let { return it.ifEmpty { null } }
        val body = JSONObject()
            .put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", WEB_VERSION).put("hl", "en").put("gl", "US")))
            .put("query", name)
            .put("params", "EgIQAg%3D%3D") // type = channel
        val resp = Http.post("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", body.toString(), webHeaders())
        val found = mutableListOf<JSONObject>()
        collect(JSONObject(resp), "channelRenderer", found)
        val hit = found.firstOrNull { text(it.optJSONObject("title")).equals(name, true) }
            ?: found.firstOrNull { Genres.matches(text(it.optJSONObject("title")), name) }
        val id = hit?.optString("channelId")?.takeIf { it.startsWith("UC") } ?: ""
        sp.edit().putString(key, id).apply()
        return id.ifEmpty { null }
    }

    private fun rssVideos(name: String): List<Candidate> {
        val id = channelId(name) ?: return emptyList()
        val xml = Http.get("https://www.youtube.com/feeds/videos.xml?channel_id=$id", timeoutSec = 20)
        val author = Regex("<author>\\s*<name>([^<]*)</name>").find(xml)?.groupValues?.get(1)?.let { decode(it) } ?: name
        val out = mutableListOf<Candidate>()
        for (entry in xml.split("<entry>").drop(1)) {
            if (entry.contains("/shorts/")) continue
            val vid = Regex("<yt:videoId>([A-Za-z0-9_-]{11})</yt:videoId>").find(entry)?.groupValues?.get(1) ?: continue
            val title = Regex("<title>([^<]*)</title>").find(entry)?.groupValues?.get(1)?.let { decode(it) } ?: ""
            out.add(Candidate(vid, title, author, 0))
        }
        return out
    }

    private fun webHeaders() = mapOf(
        "User-Agent" to WEB_UA, "X-YouTube-Client-Name" to "1", "X-YouTube-Client-Version" to WEB_VERSION,
        "Origin" to "https://www.youtube.com", "Cookie" to "SOCS=CAI",
    )

    private fun searchVideos(name: String, deep: Boolean): List<Candidate> {
        val s = App.settings
        val filters = buildList {
            if (s.minMinutes < 20) add("EgQQARgD") // 4–20 minutes
            if (s.maxMinutes > 20) add("EgQQARgC") // over 20 minutes
        }.ifEmpty { listOf("EgQQARgC") }
        val words = if (deep) listOf(name, "$name podcast", "$name full", "$name interview") else listOf(name)
        val out = mutableListOf<Candidate>()
        for (q in words) for (f in filters) {
            val body = JSONObject()
                .put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", WEB_VERSION).put("hl", "en").put("gl", "US")))
                .put("query", q).put("params", f)
            val resp = try { Http.post("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", body.toString(), webHeaders()) } catch (_: Exception) { continue }
            val renderers = mutableListOf<JSONObject>()
            collect(JSONObject(resp), "videoRenderer", renderers)
            for (r in renderers) {
                val id = r.optString("videoId")
                if (id.length != 11) continue
                val owner = text(r.optJSONObject("ownerText")).ifEmpty { text(r.optJSONObject("longBylineText")) }
                if (!Genres.matches(owner, name)) continue
                out.add(Candidate(id, text(r.optJSONObject("title")), owner, parseClock(text(r.optJSONObject("lengthText")))))
            }
        }
        return out
    }

    /** Any videos for a topic search (learning paths). Known educational channels come first. */
    fun searchTopic(query: String, minSec: Int, maxSec: Int): List<Candidate> {
        val filters = buildList {
            if (minSec < 20 * 60) add("EgQQARgD") // 4–20 minutes
            if (maxSec > 20 * 60) add("EgQQARgC") // over 20 minutes
        }.ifEmpty { listOf("EgQQARgD") }
        val known = Genres.all().flatMap { g -> g.channels.map { it.name } }
        val out = LinkedHashMap<String, Candidate>()
        for (f in filters) {
            val body = JSONObject()
                .put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", WEB_VERSION).put("hl", "en").put("gl", "US")))
                .put("query", query).put("params", f)
            val resp = try { Http.post("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", body.toString(), webHeaders()) } catch (_: Exception) { continue }
            val renderers = mutableListOf<JSONObject>()
            collect(JSONObject(resp), "videoRenderer", renderers)
            for (r in renderers) {
                val id = r.optString("videoId")
                if (id.length != 11 || id in out) continue
                val owner = text(r.optJSONObject("ownerText")).ifEmpty { text(r.optJSONObject("longBylineText")) }
                val len = parseClock(text(r.optJSONObject("lengthText")))
                if (len > 0 && len !in minSec..maxSec) continue
                out[id] = Candidate(id, text(r.optJSONObject("title")), owner, len)
            }
        }
        return out.values.sortedBy { c -> if (known.any { Genres.matches(c.channel, it) }) 0 else 1 }
    }

    /** Optional official YouTube Data API (if you add a key): the channel's last 200 uploads. */
    private fun dataApiVideos(name: String): List<Candidate> {
        val key = App.settings.youtubeKey.trim()
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val cid = channelId(name) ?: run {
            val r = JSONObject(Http.get("https://www.googleapis.com/youtube/v3/search?part=snippet&type=channel&maxResults=1&q=${enc(name)}&key=${enc(key)}"))
            r.getJSONArray("items").getJSONObject(0).getJSONObject("id").getString("channelId")
        }
        val uploads = "UU" + cid.substring(2)
        val ids = mutableListOf<String>()
        var token = ""
        for (page in 0 until 4) {
            val r = JSONObject(Http.get("https://www.googleapis.com/youtube/v3/playlistItems?part=contentDetails&maxResults=50" +
                "&playlistId=$uploads&key=${enc(key)}" + (if (token.isNotEmpty()) "&pageToken=$token" else "")))
            val items = r.optJSONArray("items") ?: break
            for (i in 0 until items.length()) items.optJSONObject(i)?.optJSONObject("contentDetails")?.optString("videoId")?.let { if (it.length == 11) ids.add(it) }
            token = r.optString("nextPageToken", "")
            if (token.isEmpty()) break
        }
        val out = mutableListOf<Candidate>()
        for (chunk in ids.chunked(50)) {
            val r = JSONObject(Http.get("https://www.googleapis.com/youtube/v3/videos?part=contentDetails,snippet&id=${chunk.joinToString(",")}&key=${enc(key)}"))
            val items = r.optJSONArray("items") ?: continue
            for (i in 0 until items.length()) {
                val v = items.optJSONObject(i) ?: continue
                val sn = v.optJSONObject("snippet")
                out.add(Candidate(v.optString("id"), sn?.optString("title") ?: "", sn?.optString("channelTitle") ?: name,
                    parseIso(v.optJSONObject("contentDetails")?.optString("duration") ?: "")))
            }
        }
        return out
    }

    private fun poolToJson(list: List<Candidate>): String {
        val arr = JSONArray()
        for (c in list) arr.put(JSONObject().put("id", c.id).put("t", c.title).put("a", c.channel).put("l", c.lengthSec))
        return arr.toString()
    }

    private fun parsePool(s: String): List<Candidate> = try {
        val arr = JSONArray(s)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Candidate(o.optString("id"), o.optString("t"), o.optString("a"), o.optInt("l"))
        }.filter { it.id.length == 11 }
    } catch (_: Exception) { emptyList() }

    // ------------------------------------------------------------------ player + transcript

    fun playerInfo(videoId: String): JSONObject? {
        for (client in listOf(androidClient(), iosClient())) {
            try {
                val body = JSONObject().put("context", JSONObject().put("client", client.body))
                    .put("videoId", videoId).put("contentCheckOk", true).put("racyCheckOk", true)
                val resp = Http.post("https://www.youtube.com/youtubei/v1/player?prettyPrint=false", body.toString(),
                    client.headers + mapOf("Cookie" to "SOCS=CAI"))
                val j = JSONObject(resp)
                j.put("_ua", client.headers["User-Agent"])
                if (j.optJSONObject("playabilityStatus")?.optString("status") == "OK") return j
            } catch (_: Exception) {}
        }
        return null
    }

    /** Transcript as text with a [mm:ss] marker about every 30 seconds, or null. */
    fun transcript(player: JSONObject): String? {
        val tracks = player.optJSONObject("captions")?.optJSONObject("playerCaptionsTracklistRenderer")
            ?.optJSONArray("captionTracks") ?: return null
        var best: JSONObject? = null
        var bestScore = -1
        for (i in 0 until tracks.length()) {
            val t = tracks.optJSONObject(i) ?: continue
            val score = (if (t.optString("languageCode").startsWith("en")) 2 else 0) + (if (t.optString("kind") != "asr") 1 else 0)
            if (score > bestScore) { bestScore = score; best = t }
        }
        val base = best?.optString("baseUrl")?.takeIf { it.isNotEmpty() } ?: return null
        val cleaned = base.replace(Regex("&fmt=[^&]*"), "")
        val headers = mapOf("User-Agent" to player.optString("_ua", WEB_UA), "Cookie" to "SOCS=CAI")
        try {
            val out = fromJson3(JSONObject(Http.get("$cleaned&fmt=json3", headers)))
            if (out.length > 200) return out
        } catch (_: Exception) {}
        try {
            val out = fromXml(Http.get(cleaned, headers))
            if (out.length > 200) return out
        } catch (_: Exception) {}
        return null
    }

    private fun fromJson3(j: JSONObject): String {
        val events = j.optJSONArray("events") ?: return ""
        val sb = StringBuilder()
        var lastStamp = -30_000L
        for (i in 0 until events.length()) {
            val e = events.optJSONObject(i) ?: continue
            val segs = e.optJSONArray("segs") ?: continue
            val t = e.optLong("tStartMs", 0)
            val piece = StringBuilder()
            for (k in 0 until segs.length()) piece.append(segs.optJSONObject(k)?.optString("utf8") ?: "")
            val s = piece.toString().replace("\n", " ").trim()
            if (s.isEmpty()) continue
            if (t - lastStamp >= 30_000) { sb.append("\n[").append(clock((t / 1000).toInt())).append("] "); lastStamp = t }
            sb.append(s).append(' ')
        }
        return sb.toString().trim()
    }

    private fun fromXml(xml: String): String {
        val re = Regex("<(text|p)\\b([^>]*)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
        val sb = StringBuilder()
        var lastStamp = -30.0
        for (m in re.findAll(xml)) {
            val attrs = m.groupValues[2]
            val start = Regex("start=\"([0-9.]+)\"").find(attrs)?.groupValues?.get(1)?.toDoubleOrNull()
                ?: Regex("\\bt=\"([0-9]+)\"").find(attrs)?.groupValues?.get(1)?.toDoubleOrNull()?.div(1000.0) ?: 0.0
            val s = decode(decode(m.groupValues[3].replace(Regex("<[^>]+>"), ""))).replace("\n", " ").trim()
            if (s.isEmpty()) continue
            if (start - lastStamp >= 30) { sb.append("\n[").append(clock(start.toInt())).append("] "); lastStamp = start }
            sb.append(s).append(' ')
        }
        return sb.toString().trim()
    }

    // ------------------------------------------------------------------ helpers

    private fun decode(s: String): String = if (s.contains('&')) Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString() else s

    fun clock(sec: Int): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    private fun parseClock(s: String): Int {
        val parts = s.trim().split(":").mapNotNull { it.trim().toIntOrNull() }
        return if (parts.isEmpty()) 0 else parts.fold(0) { acc, v -> acc * 60 + v }
    }

    private fun parseIso(s: String): Int {
        val g = Regex("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").find(s)?.groupValues ?: return 0
        return (g[1].toIntOrNull() ?: 0) * 86400 + (g[2].toIntOrNull() ?: 0) * 3600 + (g[3].toIntOrNull() ?: 0) * 60 + (g[4].toIntOrNull() ?: 0)
    }

    private fun text(o: JSONObject?): String {
        if (o == null) return ""
        o.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        val runs = o.optJSONArray("runs") ?: return ""
        return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text") ?: "" }
    }

    private fun collect(o: Any?, key: String, out: MutableList<JSONObject>) {
        when (o) {
            is JSONObject -> {
                val keys = o.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = o.opt(k)
                    if (k == key && v is JSONObject) out.add(v) else collect(v, key, out)
                }
            }
            is JSONArray -> for (i in 0 until o.length()) collect(o.opt(i), key, out)
        }
    }
}
