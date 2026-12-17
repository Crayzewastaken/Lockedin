package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * Learn a verse, a poem or a definition by heart. Words go away step by step, and then you say or write it all.
 * After that it is a card in Review, so you do not forget it.
 */
object Texts {
    private const val PREFIX = "text-"
    const val MAX_CHARS = 1200
    const val XP = 10
    /** This much must be right at the end. */
    const val PASS = 90
    private const val PART_WORDS = 30
    fun isText(videoId: String) = videoId.startsWith(PREFIX)

    /** What a step shows. */
    enum class Show { READ, SOME, MOST, LETTERS, NONE }
    data class Step(val show: Show, /** The part of the text, counted from 0, or -1 for all of it. */ val part: Int)

    /** [step] = where you are. [learned] = the day on which you knew it, or empty. */
    data class Text(val id: String, val title: String, val text: String, val step: Int = 0, val learned: String = "") {
        val parts get() = parts(text)
        val steps get() = steps(parts.size)
        val fraction get() = if (learned.isNotEmpty()) 1f else step / steps.size.toFloat()
    }

    fun words(t: String) = t.split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** Short parts of about [PART_WORDS] words. A part ends at the end of a sentence, or else at a comma. */
    fun parts(text: String): List<String> {
        fun split(t: String, at: Regex) = t.split(at).map { it.trim() }.filter { it.isNotEmpty() }
        val bits = split(text, Regex("(?<=[.!?][”\"’]?)\\s+|\\n+")).flatMap { s ->
            if (words(s).size <= PART_WORDS) listOf(s) else split(s, Regex("(?<=[,;:])\\s+")).flatMap { c -> words(c).chunked(PART_WORDS).map { it.joinToString(" ") } }
        }
        val out = mutableListOf<String>()
        for (b in bits) {
            val last = out.lastOrNull()
            if (last != null && words(last).size + words(b).size <= PART_WORDS) out[out.lastIndex] = "$last $b" else out.add(b)
        }
        return out
    }

    fun steps(parts: Int): List<Step> = (0 until parts).flatMap { p -> listOf(Show.READ, Show.SOME, Show.MOST, Show.LETTERS).map { Step(it, if (parts == 1) -1 else p) } } +
        (if (parts > 1) listOf(Step(Show.LETTERS, -1)) else emptyList()) + Step(Show.NONE, -1)

    /** True = this word is hidden. The words that go first stay away in the next step. */
    fun hidden(words: List<String>, show: Show): List<Boolean> {
        val n = when (show) { Show.READ -> 0; Show.SOME -> (words.size + 2) / 3; Show.MOST -> (words.size * 2 + 2) / 3; else -> words.size }
        val gone = words.indices.shuffled(Random(words.joinToString(" ").hashCode())).take(n).toSet()
        return words.indices.map { it in gone }
    }

    private fun plain(w: String) = w.lowercase().filter { it.isLetterOrDigit() }

    /** Which words of [text] are in [said], in the right order. */
    fun check(text: String, said: String): List<Boolean> {
        val a = words(text).map(::plain)
        val b = words(said).map(::plain).filter { it.isNotEmpty() }
        val len = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed())
            len[i][j] = if (a[i].isNotEmpty() && a[i] == b[j]) len[i + 1][j + 1] + 1 else maxOf(len[i + 1][j], len[i][j + 1])
        val ok = BooleanArray(a.size) { a[it].isEmpty() } // a dash on its own is not a word
        var i = 0; var j = 0
        while (i < a.size && j < b.size) when {
            a[i].isNotEmpty() && a[i] == b[j] -> { ok[i] = true; i++; j++ }
            len[i + 1][j] >= len[i][j + 1] -> i++
            else -> j++
        }
        return ok.toList()
    }
    fun percent(ok: List<Boolean>) = if (ok.isEmpty()) 0 else ok.count { it } * 100 / ok.size

    // ------------------------------------------------------------------ the list

    private val s get() = App.settings
    fun all(): List<Text> = read(s.texts)
    fun byId(id: String) = all().firstOrNull { it.id == id }

    fun read(json: String): List<Text> = try {
        val a = JSONArray(json)
        (0 until a.length()).map { a.getJSONObject(it) }.map { Text(it.getString("id"), it.getString("title"), it.getString("text"), it.optInt("step"), it.optString("learned")) }
            .filter { it.text.isNotBlank() }
    } catch (_: Exception) { emptyList() }
    fun write(l: List<Text>): String = JSONArray().apply {
        l.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("text", it.text).put("step", it.step).put("learned", it.learned)) }
    }.toString()

    @Synchronized fun add(title: String, text: String): Text {
        val t = Text(java.lang.Long.toString(Time.now(), 36), title.trim(), text.trim())
        s.texts = write(all() + t)
        Progress.log("review", "Started to learn by heart", t.title)
        return t
    }
    @Synchronized private fun edit(id: String, f: (Text) -> Text) { s.texts = write(all().map { if (it.id == id) f(it) else it }) }
    fun setStep(id: String, step: Int) = edit(id) { it.copy(step = step.coerceIn(0, it.steps.lastIndex)) }
    @Synchronized fun remove(id: String) {
        s.texts = write(all().filter { it.id != id })
        App.scope.launch(Dispatchers.IO) { App.db.cards().deleteForVideo(PREFIX + id) }
    }

    /** You knew it. The first time, it becomes a card that comes back in a few days. Returns the XP. */
    suspend fun learned(id: String): Int = withContext(Dispatchers.IO) {
        val t = byId(id) ?: return@withContext 0
        if (t.learned.isNotEmpty()) return@withContext 0
        edit(id) { it.copy(learned = Time.today()) }
        val now = Time.now()
        val r = Fsrs.review(Fsrs.Memory(0.0, 0.0, Fsrs.NEW, 0, 0, 0L), Fsrs.EASY, now, s.desiredRetention / 100.0)
        App.db.cards().insertAll(listOf(Card(videoId = PREFIX + id, kind = CardKind.FLASH, front = "Say it from memory: ${t.title}", back = t.text, createdAt = now,
            due = r.due, stability = r.memory.stability, difficulty = r.memory.difficulty, reps = r.memory.reps, lapses = r.memory.lapses, state = r.memory.state, lastReview = now)))
        Progress.award(XP)
        Progress.log("review", "Learned by heart (+$XP XP)", t.title)
        XP
    }

    /** Verses to start with, from the World English Bible. It is in the public domain. */
    val VERSES = listOf(
        "Genesis 1:1" to "In the beginning, God created the heavens and the earth.",
        "John 3:16" to "For God so loved the world, that he gave his one and only Son, that whoever believes in him should not perish, but have eternal life.",
        "Philippians 4:13" to "I can do all things through Christ, who strengthens me.",
        "Psalm 119:105" to "Your word is a lamp to my feet, and a light for my path.",
        "Psalm 23:1-3" to "Yahweh is my shepherd: I shall lack nothing. He makes me lie down in green pastures. He leads me beside still waters. He restores my soul. He guides me in the paths of righteousness for his name’s sake.",
        "Psalm 46:10" to "Be still, and know that I am God. I will be exalted among the nations. I will be exalted in the earth.",
        "Proverbs 3:5-6" to "Trust in Yahweh with all your heart, and don’t lean on your own understanding. In all your ways acknowledge him, and he will make your paths straight.",
        "Isaiah 40:31" to "But those who wait for Yahweh will renew their strength. They will mount up with wings like eagles. They will run, and not be weary. They will walk, and not faint.",
        "Joshua 1:9" to "Haven’t I commanded you? Be strong and courageous. Don’t be afraid. Don’t be dismayed, for Yahweh your God is with you wherever you go.",
        "Matthew 6:33" to "But seek first God’s Kingdom, and his righteousness; and all these things will be given to you as well.",
        "Matthew 11:28" to "Come to me, all you who labor and are heavily burdened, and I will give you rest.",
        "Romans 8:28" to "We know that all things work together for good for those who love God, to those who are called according to his purpose.",
        "Romans 12:2" to "Don’t be conformed to this world, but be transformed by the renewing of your mind, so that you may prove what is the good, well-pleasing, and perfect will of God.",
        "1 Corinthians 13:4-7" to "Love is patient and is kind; love doesn’t envy. Love doesn’t brag, is not proud, doesn’t behave itself inappropriately, doesn’t seek its own way, is not provoked, takes no account of evil; doesn’t rejoice in unrighteousness, but rejoices with the truth; bears all things, believes all things, hopes all things, endures all things.",
        "Galatians 5:22-23" to "But the fruit of the Spirit is love, joy, peace, patience, kindness, goodness, faith, gentleness, and self-control. Against such things there is no law.",
        "Ephesians 2:8-9" to "For by grace you have been saved through faith, and that not of yourselves; it is the gift of God, not of works, that no one would boast.",
        "2 Timothy 1:7" to "For God didn’t give us a spirit of fear, but of power, love, and self-control.",
    )
}
