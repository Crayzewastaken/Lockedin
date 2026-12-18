package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Dates
import com.lockedin.morning.guard.FocusSchedule
import com.lockedin.morning.guard.Study
import com.lockedin.morning.ui.main.studySubjects
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * Your classes in a week, and a study plan for today that fits around them. The plan comes from your exams, your goals
 * for subjects and today's classes. It is made again all the time, so a late start moves it and breaks nothing.
 */
object Timetable {
    /** [days]: bit 0 = Monday. The same class at another time is another entry. */
    data class Lesson(val id: String, val name: String, val days: Int, val start: Int, val end: Int) {
        fun on(dow: Int) = (days and (1 shl dow)) != 0
    }

    /** Something to study today. [key] is a subject for [Study.start]. */
    data class Need(val key: String, val name: String, val min: Int, val why: String)
    data class Block(val start: Int, val min: Int, val need: Need) { val end get() = start + min }
    data class Plan(val blocks: List<Block>, /** Minutes that do not fit today. */ val left: Int)

    private const val LONGEST = 45
    private const val SHORTEST = 15
    private const val REST = 10
    private const val RECAP = 15

    private val s get() = App.settings
    fun all(): List<Lesson> = read(s.classes)
    fun read(json: String): List<Lesson> = try {
        val a = JSONArray(json)
        (0 until a.length()).map { a.getJSONObject(it) }.map { Lesson(it.getString("id"), it.getString("name"), it.getInt("days"), it.getInt("start"), it.getInt("end")) }.filter { it.end > it.start }
    } catch (_: Exception) { emptyList() }
    fun write(l: List<Lesson>): String = JSONArray().apply {
        l.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("days", it.days).put("start", it.start).put("end", it.end)) }
    }.toString()
    @Synchronized fun save(c: Lesson) {
        val n = if (c.id.isEmpty()) c.copy(id = java.lang.Long.toString(Time.now(), 36)) else c
        s.classes = write(all().filter { it.id != n.id } + n)
    }
    @Synchronized fun remove(id: String) { s.classes = write(all().filter { it.id != id }) }

    /** For the blocker: in class, distracting apps stay closed, if you want that. */
    fun schedules(): List<FocusSchedule> = if (!s.classBlock) emptyList() else all().map { FocusSchedule("class-${it.id}", it.name, it.start, it.end, it.days) }

    // ------------------------------------------------------------------ the plan

    private fun plain(t: String) = t.dropWhile { !it.isLetterOrDigit() }.trim()
    private fun up5(n: Int) = (n + 4) / 5 * 5

    /** The free time between [from] and [to], without [busy] and a short rest around it. */
    fun free(from: Int, to: Int, busy: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        var at = from
        for ((a, b) in busy.sortedBy { it.first }) {
            if (a - REST - at >= SHORTEST) out.add(at to minOf(a - REST, to))
            at = maxOf(at, b + REST)
        }
        if (to - at >= SHORTEST) out.add(at to to)
        return out.filter { it.second - it.first >= SHORTEST }
    }

    /** Puts [needs] into the free time, the most important first. Long work becomes blocks with a rest between them. */
    fun fit(needs: List<Need>, from: Int, to: Int, busy: List<Pair<Int, Int>>, most: Int): Plan {
        val gaps = free(from, to, busy).toMutableList()
        val blocks = mutableListOf<Block>()
        var room = most
        var missed = 0
        for (n in needs) {
            var todo = n.min
            while (todo > 0) {
                val g = gaps.firstOrNull()
                val size = minOf(todo, LONGEST, room).let { if (todo - it in 1 until SHORTEST && it == LONGEST) it - SHORTEST else it }
                if (g == null || size < minOf(SHORTEST, n.min)) { missed += todo; break }
                val min = minOf(size, g.second - g.first)
                blocks.add(Block(g.first, min, n))
                todo -= min; room -= min
                val next = g.first + min + REST
                gaps[0] = next to g.second
                if (g.second - next < SHORTEST) gaps.removeAt(0)
                if (todo in 1 until SHORTEST) todo = 0
            }
        }
        return Plan(blocks, missed)
    }

    /** The same, but the first block of an exam or of homework goes to your best hour, if that hour is free. */
    fun fitPeak(needs: List<Need>, from: Int, to: Int, busy: List<Pair<Int, Int>>, most: Int, peak: Int?): Plan {
        val hard = needs.firstOrNull { it.key.startsWith("exam:") || it.key.startsWith("task:") }
        if (peak == null || hard == null) return fit(needs, from, to, busy, most)
        val size = minOf(hard.min, LONGEST, most)
        val at = free(from, to, busy).firstNotNullOfOrNull { (a, b) -> maxOf(a, peak * 60).takeIf { it < peak * 60 + 60 && it + size <= b } }
        if (at == null || size < SHORTEST) return fit(needs, from, to, busy, most)
        val b = Block(at, size, hard)
        val rest = needs.mapNotNull { n -> if (n !== hard) n else (n.min - size).takeIf { it >= SHORTEST }?.let { n.copy(min = it) } }
        val p = fit(rest, from, to, busy + (b.start to b.end), most - size)
        return Plan((p.blocks + b).sortedBy { it.start }, p.left)
    }

    /**
     * What to study today. [keys]: subject keys with their names. [week] and [done]: minutes of this week and of today by
     * subject name, where the week has today in it.
     */
    fun needs(today: LocalDate, classes: List<Lesson>, exams: List<Exams.Exam>, goals: Map<String, Int>, week: Map<String, Int>, done: Map<String, Int>,
              keys: Map<String, String>, tasks: List<Homework.Task> = emptyList()): List<Need> {
        val out = mutableListOf<Need>()
        fun add(key: String, name: String, min: Int, why: String) {
            if (min >= 5 && out.none { plain(it.name).equals(plain(name), true) }) out.add(Need(key, name, up5(min), why))
        }
        for (e in exams.filter { it.daysLeft(today) in 0..60 }.sortedBy { it.date }) {
            val n = e.daysLeft(today)
            val name = "${Exams.EMOJI} ${e.title}"
            val todo = e.todo(today)
            if (todo.isEmpty() && e.open.isNotEmpty()) continue // today's chapters are done
            val want = if (n <= 3) 60 else if (todo.isEmpty()) 20 else 30
            add(e.key, name, want - (done[name] ?: 0), "Exam ${Exams.inDays(n)}" + (todo.firstOrNull()?.let { ": ${it.name}" } ?: ": review"))
        }
        for (t in tasks.filter { it.open }.sortedBy { it.due }) {
            // The same words as in the list of sessions, so that the minutes of today count.
            add(t.key, t.label(), t.today(today, done[t.label()] ?: 0), t.dueIn(today).replaceFirstChar { it.uppercase() })
        }
        val left = 8 - today.dayOfWeek.value
        for ((name, goal) in goals) {
            val had = done[name] ?: 0
            val before = (week[name] ?: 0) - had
            val quota = up5((goal - before + left - 1) / left)
            if (goal > before) add(keys[name] ?: name, name, (quota - had).coerceAtMost(90), "Your goal for this week")
        }
        val dow = today.dayOfWeek.value - 1
        for (c in classes.filter { it.on(dow) }.distinctBy { it.name.lowercase() }) {
            val (name, key) = keys.entries.firstOrNull { plain(it.key).equals(c.name, true) }?.let { it.key to it.value } ?: "✏️ ${c.name}".let { it to it }
            if ((done[name] ?: 0) < 10) add(key, name, RECAP, "Go over today’s class")
        }
        return out
    }

    /** Subject names with the key that starts them. */
    fun keys(): Map<String, String> = studySubjects().filter { !it.startsWith("task:") }.associateBy { Subjects.of(Study.label(it)) }

    /** The plan for the rest of today. */
    fun today(all: List<StudySession>): Plan {
        val day = Time.todayDate()
        val now = Time.minuteOfDay()
        val dow = day.dayOfWeek.value - 1
        val classes = all()
        val done = all.filter { it.day == Time.format(day) }.groupBy { Subjects.of(it.subject) }.mapValues { (_, l) -> l.sumOf { it.sec } / 60 }
        val byTask = all.filter { it.day == Time.format(day) && it.subject.startsWith(Homework.EMOJI) && ':' in it.subject }.groupBy { it.subject }.mapValues { (_, l) -> l.sumOf { it.sec } / 60 }
        val needs = needs(day, classes, Exams.coming(), Subjects.goals(), Subjects.week(all, Subjects.monday(day)), done + byTask, keys(), Homework.open())
        val dates = Dates.list.value.filter { it.accepted }.map { Dates.local(it, Instant.ofEpochMilli(Time.now()), Time.zone()) to it.sec / 60 }
            .filter { (d, _) -> (d.first and (1 shl dow)) != 0 }.map { (d, min) -> d.second to d.second + min }
        val from = maxOf(s.planFrom, up5(now))
        // A recap can only come after its class.
        val ready = needs.filter { n -> classes.none { it.on(dow) && it.end > now && plain(n.name).equals(it.name, true) && n.why.startsWith("Go over") } }
        val later = needs - ready.toSet()
        val busy = classes.filter { it.on(dow) }.map { it.start to it.end } + dates
        val most = (s.planMost - done.values.sum()).coerceAtLeast(0)
        val peak = s.bestHour.takeIf { s.planPeak && it >= 0 }
        if (later.isEmpty()) return fitPeak(ready, from, s.planTo, busy, most, peak)
        // Before the last class: first the work that is ready, then the recaps after all classes.
        val last = classes.filter { it.on(dow) }.maxOf { it.end } + REST
        val a = fitPeak(ready, from, s.planTo, busy, most, peak)
        val b = fit(later, maxOf(from, last), s.planTo, busy + a.blocks.map { it.start to it.end }, most - a.blocks.sumOf { it.min })
        return Plan((a.blocks + b.blocks).sortedBy { it.start }, a.left + b.left)
    }

    /** One notice for each subject and day, when its time comes. Null = nothing now. */
    fun notice(p: Plan, now: Int): Block? {
        if (!s.planTell || all().isEmpty() && Homework.open().isEmpty()) return null
        val b = p.blocks.firstOrNull() ?: return null
        val day = Time.today()
        val told = s.sp.getString("planTold", "").orEmpty().split("\n").let { if (it.first() == day) it.drop(1) else emptyList() }
        if (now < b.start - 2 || b.need.name in told) return null
        // Not two at once: the next one waits for half an hour.
        val last = s.sp.getLong("planToldAt", 0L)
        if (Time.now() - last in 0 until 30 * 60_000L) return null
        s.sp.edit().putString("planTold", (listOf(day) + told + b.need.name).joinToString("\n")).putLong("planToldAt", Time.now()).apply()
        return b
    }
}
