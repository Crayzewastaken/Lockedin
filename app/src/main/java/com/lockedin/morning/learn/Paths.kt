package com.lockedin.morning.learn

import com.lockedin.morning.App
import org.json.JSONArray
import org.json.JSONObject

/** One step of a learning path. [query] is what we search YouTube for. */
data class PathUnit(val title: String, val query: String)

/** An ordered course: each daily lesson takes the next unit. */
data class LearningPath(val id: String, val title: String, val emoji: String, val about: String, val units: List<PathUnit>)

object Paths {
    private val s get() = App.settings

    private fun p(id: String, title: String, emoji: String, about: String, vararg u: Pair<String, String>) =
        LearningPath(id, title, emoji, about, u.map { PathUnit(it.first, it.second) })

    val BUILT_IN = listOf(
        p("money", "Personal finance", "💰", "Budget, save, invest and avoid debt.",
            "Why money habits matter" to "personal finance basics explained",
            "Make a budget" to "how to make a budget that works explained",
            "Emergency fund" to "emergency fund explained how much to save",
            "Good and bad debt" to "good debt vs bad debt explained",
            "Compound interest" to "compound interest explained simply",
            "Index funds" to "index funds explained for beginners",
            "Retirement accounts" to "retirement accounts explained for beginners",
            "Taxes basics" to "how income tax works explained simply",
            "Investing mistakes" to "common investing mistakes beginners make",
            "Build wealth over time" to "how to build wealth slowly explained"),
        p("mind", "How your brain learns", "🧠", "Memory, focus, habits and better study.",
            "How memory works" to "how memory works explained neuroscience",
            "Spaced repetition" to "spaced repetition explained",
            "Active recall" to "active recall study technique explained",
            "Deep focus" to "how to focus deeply science explained",
            "Dopamine and phones" to "dopamine and smartphone addiction explained",
            "Building habits" to "how habits form science explained",
            "Sleep and learning" to "how sleep affects learning and memory",
            "Note-taking that works" to "best note taking method explained",
            "Learning anything faster" to "how to learn anything faster explained"),
        p("health", "Body and health", "💪", "Sleep, food, exercise and stress, from the science.",
            "Sleep basics" to "sleep science explained how to sleep better",
            "Nutrition basics" to "nutrition basics explained macronutrients",
            "Why exercise matters" to "benefits of exercise on the brain explained",
            "Strength training" to "strength training for beginners explained",
            "Cardio and the heart" to "how cardio affects the heart explained",
            "Stress" to "what stress does to your body explained",
            "Gut health" to "gut microbiome explained",
            "Sunlight and rhythm" to "circadian rhythm explained light"),
        p("code", "Coding from zero", "💻", "How computers and programs work, then your first code.",
            "How computers work" to "how computers work explained simply",
            "What is code" to "what is programming explained for beginners",
            "Variables and types" to "variables and data types programming explained",
            "If and loops" to "if statements and loops explained beginners",
            "Functions" to "functions in programming explained beginners",
            "How the internet works" to "how the internet works explained",
            "Python first steps" to "python for absolute beginners first program",
            "Debugging" to "how to debug code beginners explained",
            "Algorithms" to "what is an algorithm explained simply",
            "What to build next" to "beginner programming projects ideas explained"),
        p("science", "Big ideas in science", "🔭", "The ideas that explain the universe.",
            "Atoms" to "what are atoms made of explained",
            "Energy" to "what is energy physics explained simply",
            "Gravity" to "how gravity works explained",
            "Light" to "what is light explained physics",
            "Evolution" to "evolution by natural selection explained",
            "DNA" to "how DNA works explained",
            "The Big Bang" to "the big bang explained",
            "Black holes" to "black holes explained",
            "Climate" to "how the greenhouse effect works explained"),
        p("business", "Business and startups", "🚀", "How companies start, sell and grow.",
            "What a business is" to "how businesses make money explained",
            "Finding an idea" to "how to find a startup idea explained",
            "Talking to customers" to "how to talk to customers the mom test explained",
            "Product-market fit" to "product market fit explained",
            "Pricing" to "how to price a product explained",
            "Marketing basics" to "marketing basics explained for beginners",
            "Sales basics" to "sales basics explained for beginners",
            "Unit economics" to "unit economics explained startups",
            "Raising money" to "how startup funding works explained"),
        p("history", "World history", "🏛️", "From the first cities to the modern world.",
            "First civilisations" to "mesopotamia first civilization explained",
            "Ancient Egypt" to "ancient egypt history explained",
            "Ancient Greece" to "ancient greece history explained",
            "The Roman Empire" to "rise and fall of the roman empire explained",
            "The Middle Ages" to "middle ages history explained",
            "The Renaissance" to "the renaissance explained",
            "The Industrial Revolution" to "industrial revolution explained",
            "World War I" to "world war 1 explained",
            "World War II" to "world war 2 explained",
            "The Cold War" to "the cold war explained"),
        p("think", "Thinking clearly", "🧭", "Logic, decisions and not being fooled.",
            "Cognitive biases" to "cognitive biases explained",
            "Logical fallacies" to "logical fallacies explained",
            "Probability" to "probability explained intuitively",
            "Statistics traps" to "how statistics can mislead explained",
            "Mental models" to "mental models explained decision making",
            "Making decisions" to "how to make better decisions explained",
            "Stoicism" to "stoicism explained",
            "Critical thinking" to "critical thinking explained"),
    )

    // ------------------------------------------------------------------ state

    fun current(): LearningPath? = try { if (s.pathJson.isBlank()) null else fromJson(JSONObject(s.pathJson)) } catch (_: Exception) { null }

    /** The unit the next lesson uses, or null when no path is active or it is finished. */
    fun currentUnit(): PathUnit? = current()?.units?.getOrNull(s.pathUnit)

    fun choose(p: LearningPath) {
        if (library().any { it.first.id == p.id }) { resume(p.id); return }
        shelveCurrent()
        s.pathJson = toJson(p).toString()
        s.pathUnit = 0
        Progress.log("path", "Started a learning path: ${p.title}")
    }

    fun stop() { shelveCurrent(); s.pathJson = ""; s.pathUnit = 0 }

    // ------------------------------------------------------------------ library (Pro)

    /** Saved paths with the unit you reached in each. Newest first. */
    fun library(): List<Pair<LearningPath, Int>> = try {
        val a = org.json.JSONArray(s.pathLibrary)
        (0 until a.length()).map { val o = a.getJSONObject(it); fromJson(o.getJSONObject("path")) to o.optInt("unit") }
    } catch (_: Exception) { emptyList() }

    private fun saveLibrary(list: List<Pair<LearningPath, Int>>) {
        s.pathLibrary = org.json.JSONArray(list.take(30).map { JSONObject().put("path", toJson(it.first)).put("unit", it.second) }).toString()
    }

    /** Pro: keep the current path and your place in it before it is replaced. */
    private fun shelveCurrent() {
        val c = current() ?: return
        if (!com.lockedin.morning.core.Pro.active) return
        saveLibrary(listOf(c to s.pathUnit) + library().filter { it.first.id != c.id })
    }

    /** Switch to a saved path, at the unit where you stopped. */
    fun resume(id: String) {
        val e = library().firstOrNull { it.first.id == id } ?: return
        shelveCurrent()
        saveLibrary(library().filter { it.first.id != id })
        s.pathJson = toJson(e.first).toString()
        s.pathUnit = e.second
        Progress.log("path", "Back to a learning path: ${e.first.title}")
    }

    fun forget(id: String) = saveLibrary(library().filter { it.first.id != id })

    fun goTo(unit: Int) { current()?.let { s.pathUnit = unit.coerceIn(0, it.units.size) } }

    /** A lesson for [videoId] passed. If it was the path's current unit, move on. */
    fun onVideoDone(genreTag: String) {
        val p = current() ?: return
        if (genreTag != tag(p, s.pathUnit)) return
        s.pathUnit = s.pathUnit + 1
        if (s.pathUnit >= p.units.size) {
            Progress.log("path", "Finished the path: ${p.title} 🎓")
            Progress.award(50)
        }
    }

    /** Saved on the video, so we know which unit it was for. */
    fun tag(p: LearningPath, unit: Int) = "path:${p.id}:$unit"

    // ------------------------------------------------------------------ picking

    /** A video for the current unit, or null (then the lesson uses your genres). */
    fun pick(minSec: Int, maxSec: Int, seen: Set<String>): Pair<YouTube.Picked, String>? {
        val p = current() ?: return null
        val u = p.units.getOrNull(s.pathUnit) ?: return null
        // Accept a little more length range: topic videos vary more than a channel's.
        val lo = (minSec * 2 / 3).coerceAtLeast(180)
        val hi = maxSec + maxSec / 2
        val list = YouTube.searchTopic(u.query, lo, hi).filter { it.id !in seen }.take(10)
        var fallback: YouTube.Picked? = null
        for (c in list) {
            try {
                val v = YouTube.verify(c, lo, hi)
                if (v.transcript.length >= 1500) return v to tag(p, s.pathUnit)
                if (fallback == null) fallback = v
            } catch (_: Exception) {}
        }
        return fallback?.let { it to tag(p, s.pathUnit) }
    }

    // ------------------------------------------------------------------ custom paths (AI)

    /** Writes a path for any topic with your AI key. */
    fun generate(topic: String): LearningPath {
        val prompt = """
            Make a beginner learning path about: "$topic".
            Give 8 to 10 units in a sensible order, from basics to more advanced.
            For each unit, give a short title (max 5 words) and a YouTube search query that finds one good explainer video (5 to 8 words, include "explained" where it fits).
            Reply with JSON only: {"title": "...", "emoji": "one emoji", "about": "one short sentence", "units": [{"title": "...", "query": "..."}]}
        """.trimIndent()
        val raw = Ai.ask(prompt)
        val j = JSONObject(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1))
        val units = j.getJSONArray("units").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            .map { PathUnit(it.getString("title").trim(), it.getString("query").trim()) }
            .filter { it.title.isNotEmpty() && it.query.isNotEmpty() }.take(12)
        if (units.size < 3) throw Exception("The AI didn't return enough units. Try again.")
        return LearningPath("ai-" + System.currentTimeMillis().toString(36), j.optString("title", topic).take(40),
            j.optString("emoji", "✨").take(4), j.optString("about", ""), units)
    }

    private fun toJson(p: LearningPath) = JSONObject().put("id", p.id).put("title", p.title).put("emoji", p.emoji).put("about", p.about)
        .put("units", JSONArray().apply { p.units.forEach { put(JSONObject().put("title", it.title).put("query", it.query)) } })

    private fun fromJson(j: JSONObject) = LearningPath(j.getString("id"), j.getString("title"), j.optString("emoji", "📘"), j.optString("about"),
        j.getJSONArray("units").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { PathUnit(it.getString("title"), it.getString("query")) } })
}
