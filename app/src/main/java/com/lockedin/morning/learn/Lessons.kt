package com.lockedin.morning.learn

import android.util.Log
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.data.Genres
import com.lockedin.morning.data.ReviewLog
import com.lockedin.morning.data.Video
import com.lockedin.morning.data.VideoStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Picks videos, prepares lesson material, saves cards, and runs spaced review. */
object Lessons {
    private val ctx get() = App.ctx
    private val db get() = App.db
    private val s get() = App.settings

    // ------------------------------------------------------------------ picking

    /** Next video: your queue first (shared links), else a fresh one from your channels. */
    suspend fun pickNext(): YouTube.Picked = withContext(Dispatchers.IO) {
        val minSec = s.minMinutes * 60
        val maxSec = s.maxMinutes * 60
        db.videos().nextQueued()?.let { q ->
            try {
                val v = YouTube.load(q.id)
                return@withContext v.copy(title = v.title.ifEmpty { q.title }, channel = v.channel.ifEmpty { q.channel })
            } catch (e: Exception) {
                Log.w("LockedIn", "queued video failed: ${e.message}")
                db.videos().update(q.copy(status = VideoStatus.SKIPPED))
            }
        }
        val seen = db.videos().seenIds().toSet()
        // Picked ahead of time in the background: the lesson starts at once.
        takeCached(minSec, maxSec, seen)?.let { return@withContext it }
        fresh(minSec, maxSec, seen)
    }

    private fun fresh(minSec: Int, maxSec: Int, seen: Set<String>): YouTube.Picked {
        // A learning path: the next unit's video. If none works, fall back to your genres.
        try { Paths.pick(minSec, maxSec, seen)?.let { (v, tag) -> pathTags[v.id] = tag; return v } }
        catch (e: Exception) { Log.w("LockedIn", "path pick failed: ${e.message}") }
        return YouTube.pick(Genres.channelNames(), minSec, maxSec, seen)
    }

    // ------------------------------------------------------------------ picking ahead

    private val nextFile get() = File(ctx.filesDir, "next_lesson.json")
    private val prefetchLock = Mutex()

    /** What the cached pick depends on. If any of it changes, the cache is stale. */
    private fun cacheKey(minSec: Int, maxSec: Int) =
        "$minSec-$maxSec|${Paths.current()?.id ?: ""}:${s.pathUnit}|${Genres.channelNames().sorted().joinToString(",").hashCode()}"

    private fun takeCached(minSec: Int, maxSec: Int, seen: Set<String>): YouTube.Picked? = try {
        val f = nextFile
        if (!f.exists()) null else {
            val o = org.json.JSONObject(f.readText())
            f.delete()
            val fresh = Time.now() - o.optLong("at") < 3 * 24 * 3600_000L
            val id = o.getString("id")
            if (!fresh || o.optString("key") != cacheKey(minSec, maxSec) || id in seen) null
            else {
                o.optString("tag").takeIf { it.isNotEmpty() }?.let { pathTags[id] = it }
                YouTube.Picked(id, o.optString("title"), o.optString("channel"), o.optInt("len"), o.optString("transcript"))
            }
        }
    } catch (_: Exception) { null }

    /** Pick tomorrow's video now, while nobody waits. Safe to call often. */
    fun prefetchAsync() {
        App.scope.launch {
            if (!prefetchLock.tryLock()) return@launch
            try {
                if (!s.onboarded || db.videos().nextQueued() != null) return@launch
                val minSec = s.minMinutes * 60
                val maxSec = s.maxMinutes * 60
                val key = cacheKey(minSec, maxSec)
                val seen = db.videos().seenIds().toSet()
                if (nextFile.exists()) {
                    val o = try { org.json.JSONObject(nextFile.readText()) } catch (_: Exception) { null }
                    if (o != null && o.optString("key") == key && o.optString("id") !in seen && Time.now() - o.optLong("at") < 2 * 24 * 3600_000L) return@launch
                }
                val p = fresh(minSec, maxSec, seen)
                nextFile.writeText(org.json.JSONObject()
                    .put("id", p.id).put("title", p.title).put("channel", p.channel).put("len", p.lengthSec)
                    .put("transcript", p.transcript).put("tag", pathTags[p.id] ?: "").put("key", key).put("at", Time.now())
                    .toString())
            } catch (e: Exception) {
                Log.w("LockedIn", "prefetch failed: ${e.message}")
            } finally {
                prefetchLock.unlock()
            }
        }
    }

    /** Video id → learning path unit tag, for videos picked from a path. */
    private val pathTags = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Saves the video and starts writing the lesson material in the background. */
    suspend fun start(p: YouTube.Picked) = withContext(Dispatchers.IO) {
        saveTranscript(p.id, p.transcript)
        val old = db.videos().get(p.id)
        db.videos().upsert(
            (old ?: Video(p.id, p.title, p.channel)).copy(
                title = p.title.ifEmpty { old?.title ?: "" }, channel = p.channel.ifEmpty { old?.channel ?: "" },
                durationSec = p.lengthSec, genre = pathTags[p.id] ?: Genres.genreOf(p.channel)?.id ?: "", status = VideoStatus.WATCHING,
            )
        )
        prepareAsync(p.id)
        prefetchAsync()
    }

    /** Add a link to your queue (e.g. shared from the YouTube app). Returns how many were added. */
    suspend fun enqueue(text: String): Int = withContext(Dispatchers.IO) {
        var n = 0
        for (id in YouTube.idsIn(text)) {
            val o = YouTube.oembed(id)
            val added = db.videos().insertIgnore(Video(id, o?.first ?: "YouTube video", o?.second ?: "", status = VideoStatus.QUEUED))
            if (added != -1L) n++
            else db.videos().get(id)?.let { if (it.status == VideoStatus.SKIPPED) { db.videos().update(it.copy(status = VideoStatus.QUEUED, addedAt = Time.now())); n++ } }
        }
        n
    }

    /** Add a search result to your queue. */
    suspend fun enqueueFound(c: YouTube.Candidate) = withContext(Dispatchers.IO) {
        val added = db.videos().insertIgnore(Video(c.id, c.title, c.channel, durationSec = c.lengthSec, status = VideoStatus.QUEUED))
        if (added == -1L) db.videos().get(c.id)?.let { if (it.status != VideoStatus.QUEUED) db.videos().update(it.copy(status = VideoStatus.QUEUED, addedAt = Time.now())) }
    }

    // ------------------------------------------------------------------ lesson material

    sealed interface PackState {
        data object Idle : PackState
        data object Working : PackState
        data class Ready(val pack: Ai.Pack) : PackState
        data class Failed(val error: String) : PackState
    }

    private val _pack = MutableStateFlow<Pair<String, PackState>>("" to PackState.Idle)
    /** (videoId, state) of the lesson material being written for the current video. */
    val pack: StateFlow<Pair<String, PackState>> = _pack
    private var job: Job? = null
    private val packLock = Mutex()

    fun prepareAsync(videoId: String) {
        val cur = _pack.value
        if (cur.first == videoId && (cur.second is PackState.Working || cur.second is PackState.Ready)) return
        job?.cancel()
        job = App.scope.launch {
            for (attempt in 1..4) {
                if (prepare(videoId) is PackState.Ready) break
                delay(60_000L * attempt)
            }
        }
    }

    /** Blocking-ish: returns the pack, writing it now if needed. */
    suspend fun prepare(videoId: String): PackState = packLock.withLock {
        loadPack(videoId)?.let { val r = PackState.Ready(it); _pack.value = videoId to r; return r }
        _pack.value = videoId to PackState.Working
        val v = db.videos().get(videoId)
        val result = try {
            val pk = withContext(Dispatchers.IO) {
                readTranscript(videoId).let { t -> Ai.makePack(v?.title ?: "", v?.channel ?: "", videoId, t, if (Notes.isNote(videoId)) Notes.questions(t) else quizCount(v?.durationSec ?: 0)) }
            }
            savePack(videoId, pk)
            db.videos().get(videoId)?.let { db.videos().update(it.copy(summary = pk.summary, takeaways = pk.takeaways.joinToString("\n"))) }
            addCards(videoId, pk)
            PackState.Ready(pk)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("LockedIn", "pack failed: ${e.message}")
            PackState.Failed(e.message ?: "unknown error")
        }
        _pack.value = videoId to result
        result
    }

    /** Fewer questions for short videos (about one per 4 minutes, at least 3). */
    fun quizCount(sec: Int): Int = minOf(s.quizQuestions.coerceIn(3, 15), (sec / 240).coerceAtLeast(3))

    private suspend fun addCards(videoId: String, pk: Ai.Pack) {
        if (db.cards().countForVideo(videoId) > 0) return
        val now = Time.now()
        val cards = pk.flashcards.map { Card(videoId = videoId, kind = CardKind.FLASH, front = it.front, back = it.back, at = it.at, createdAt = now) } +
            pk.questions.filter { !it.q.startsWith("Fill in the blank") }.map { q ->
                Card(videoId = videoId, kind = CardKind.MCQ, front = q.q, back = q.options[q.answer], options = q.options.joinToString("\n"),
                    answer = q.answer, explain = q.explain, at = q.at, createdAt = now + 1)
            }
        if (cards.isNotEmpty()) db.cards().insertAll(cards)
    }

    private fun dir(name: String) = File(ctx.filesDir, name).apply { mkdirs() }
    fun saveTranscript(id: String, t: String) { if (t.isNotBlank()) File(dir("transcripts"), "$id.txt").writeText(t) }
    fun readTranscript(id: String): String = File(dir("transcripts"), "$id.txt").let { if (it.exists()) it.readText() else "" }

    private fun savePack(id: String, p: Ai.Pack) {
        val j = JSONObject().put("summary", p.summary).put("takeaways", JSONArray(p.takeaways)).put("explain", p.explainPrompt).put("by", p.by)
            .put("questions", JSONArray().apply {
                p.questions.forEach { put(JSONObject().put("q", it.q).put("options", JSONArray(it.options)).put("answer", it.answer).put("explain", it.explain).put("at", it.at)) }
            })
            .put("flashcards", JSONArray().apply { p.flashcards.forEach { put(JSONObject().put("front", it.front).put("back", it.back).put("at", it.at)) } })
        File(dir("packs"), "$id.json").writeText(j.toString())
    }

    fun loadPack(id: String): Ai.Pack? = try {
        val f = File(dir("packs"), "$id.json")
        if (!f.exists()) null else {
            val j = JSONObject(f.readText())
            val qa = j.getJSONArray("questions")
            val fa = j.optJSONArray("flashcards") ?: JSONArray()
            val tk = j.optJSONArray("takeaways") ?: JSONArray()
            Ai.Pack(
                j.optString("summary"), (0 until tk.length()).map { tk.getString(it) },
                (0 until qa.length()).map { i ->
                    val o = qa.getJSONObject(i); val op = o.getJSONArray("options")
                    Ai.Mcq(o.getString("q"), (0 until op.length()).map { op.getString(it) }, o.getInt("answer"), o.optString("explain"), o.optString("at"))
                },
                (0 until fa.length()).map { val o = fa.getJSONObject(it); Ai.Flash(o.getString("front"), o.getString("back"), o.optString("at")) },
                j.optString("explain"), j.optString("by"),
            )
        }
    } catch (_: Exception) { null }

    // ------------------------------------------------------------------ finishing

    /** Records a finished lesson: XP, bank minutes, stats, history. */
    suspend fun complete(videoId: String, correct: Int, total: Int, watchedSec: Int): Int = withContext(Dispatchers.IO) {
        val v = db.videos().get(videoId)
        if (v != null) db.videos().update(v.copy(status = VideoStatus.DONE, completedAt = Time.now(), quizScore = correct, quizTotal = total, watchedSec = watchedSec))
        val xp = (watchedSec / 60).coerceAtLeast(1) + Progress.quizXp(correct, total)
        if (correct == total && total > 0) Progress.notePerfect()
        Progress.bumpNow { it.copy(xp = it.xp + xp, lessons = it.lessons + 1, earnedSec = it.earnedSec + s.earnPerLessonMin * 60) }
        Progress.log("lesson", "Finished: ${v?.title ?: videoId}", "$correct/$total right")
        if (v != null && v.genre.startsWith("path:")) Paths.onVideoDone(v.genre)
        prefetchAsync()
        xp
    }

    suspend fun saveExplain(videoId: String, text: String, g: Ai.Grade?) = withContext(Dispatchers.IO) {
        db.videos().get(videoId)?.let { db.videos().update(it.copy(explainText = text, explainScore = g?.score ?: -1, explainFeedback = g?.feedback ?: "")) }
        val xp = if (g == null) 5 else 5 + g.score / 10
        Progress.award(xp)
        xp
    }

    // ------------------------------------------------------------------ spaced review

    /** Cards due now, then new cards (up to your daily new-card limit). */
    suspend fun reviewQueue(limit: Int = 30): List<Card> = withContext(Dispatchers.IO) {
        Exams.refresh()
        val due = db.cards().dueReviews(Time.now(), limit)
        val sp = s.sp
        val newToday = if (sp.getString("newDay", "") == Time.today()) sp.getInt("newCount", 0) else 0
        val room = (s.newCardsPerDay - newToday).coerceAtLeast(0).coerceAtMost((limit - due.size).coerceAtLeast(0))
        val fresh = if (room > 0) db.cards().newCards(room) else emptyList()
        interleave(due + fresh)
    }

    /** Mix cards from different videos so you don't review one topic in a block. */
    private fun interleave(cards: List<Card>): List<Card> {
        val groups = cards.groupBy { it.videoId }.values.map { it.shuffled().toMutableList() }.shuffled()
        val out = mutableListOf<Card>()
        while (groups.any { it.isNotEmpty() }) for (g in groups) if (g.isNotEmpty()) out.add(g.removeAt(0))
        return out
    }

    /** Preview of the next interval for each rating (for the buttons). */
    fun preview(c: Card): Map<Int, String> {
        val now = Time.now()
        val m = Fsrs.Memory(c.stability, c.difficulty, c.state, c.reps, c.lapses, c.lastReview)
        return (1..4).associateWith { Fsrs.label(Fsrs.review(m, it, now, s.desiredRetention / 100.0).intervalDays) }
    }

    suspend fun rate(c: Card, rating: Int): Card = withContext(Dispatchers.IO) {
        val now = Time.now()
        val r = Fsrs.review(Fsrs.Memory(c.stability, c.difficulty, c.state, c.reps, c.lapses, c.lastReview), rating, now, s.desiredRetention / 100.0)
        val next = c.copy(stability = r.memory.stability, difficulty = r.memory.difficulty, state = r.memory.state, reps = r.memory.reps,
            lapses = r.memory.lapses, lastReview = now, due = r.due)
        db.cards().update(next)
        db.reviews().insert(ReviewLog(cardId = c.id, day = Time.today(), t = now, rating = rating, elapsedDays = r.elapsedDays, stabilityAfter = r.memory.stability))
        if (c.state == Fsrs.NEW) {
            val sp = s.sp
            val n = if (sp.getString("newDay", "") == Time.today()) sp.getInt("newCount", 0) else 0
            sp.edit().putString("newDay", Time.today()).putInt("newCount", n + 1).apply()
        }
        val right = rating > Fsrs.AGAIN
        Progress.bumpNow {
            it.copy(reviews = it.reviews + 1, reviewsRight = it.reviewsRight + if (right) 1 else 0,
                xp = it.xp + if (right) 2 else 1, earnedSec = it.earnedSec + if (right) s.earnPerCardSec else 0)
        }
        next
    }

    /** Takes back the last [rate] call: the card, the log, the count and the XP. */
    suspend fun undo(before: Card, rating: Int) = withContext(Dispatchers.IO) {
        db.cards().update(before)
        db.reviews().deleteLast(before.id)
        if (before.state == Fsrs.NEW) {
            val sp = s.sp
            if (sp.getString("newDay", "") == Time.today()) sp.edit().putInt("newCount", (sp.getInt("newCount", 1) - 1).coerceAtLeast(0)).apply()
        }
        val right = rating > Fsrs.AGAIN
        Progress.bumpNow {
            it.copy(reviews = (it.reviews - 1).coerceAtLeast(0), reviewsRight = (it.reviewsRight - if (right) 1 else 0).coerceAtLeast(0),
                xp = (it.xp - if (right) 2 else 1).coerceAtLeast(0), earnedSec = (it.earnedSec - if (right) s.earnPerCardSec else 0).coerceAtLeast(0))
        }
    }
}
