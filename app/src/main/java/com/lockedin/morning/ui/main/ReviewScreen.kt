package com.lockedin.morning.ui.main

import androidx.compose.material.icons.rounded.Style
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.Study
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Homework
import com.lockedin.morning.learn.Plans
import com.lockedin.morning.learn.Practice
import com.lockedin.morning.learn.Texts
import com.lockedin.morning.ui.review.ReviewSession
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.More
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.Stat
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch

/** The Study tab: your cards and the timer, what is coming up, the plan, and the ways to learn. */
@Composable
fun ReviewScreen(pad: PaddingValues, onOpen: (String) -> Unit) {
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var session by remember { mutableStateOf(0) }

    if (running) {
        BackHandler { running = false }
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = pad.calculateBottomPadding())) {
            ReviewSession(limit = 30) { n, right ->
                running = false
                result = n to right
                session++
            }
        }
        return
    }

    val now = remember(session) { System.currentTimeMillis() }
    val due by App.db.cards().dueCount(now).collectAsState(0)
    val fresh by App.db.cards().newCount().collectAsState(0)
    val total by App.db.cards().total().collectAsState(0)
    val mature by App.db.cards().mature().collectAsState(0)
    val retention by produceState<Int?>(null, session) {
        val from = Time.daysAgo(30)
        val n = App.db.reviews().countSince(from)
        value = if (n < 5) null else App.db.reviews().rightSince(from) * 100 / n
    }

    val date = Time.todayDate()
    val exams = watch { Exams.coming() }
    val tasks = watch { Homework.open() }
    val texts = watch { Texts.all() }
    val plans = watch { Plans.all().filter { !it.done } }
    val sessions by App.db.study().all().collectAsState(emptyList())
    val plan = planOf(sessions, minute())
    val done = watch(App.lock) { Study.todaySec() / 60 }
    val studyOn = watch(App.lock) { App.lock.studyOn }
    val waits = waits()
    var add by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("Study", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.statusBarsPadding().padding(top = 12.dp)) }
        result?.let { (n, right) ->
            item { Banner(if (n == 0) "Nothing is due" else "$right of $n right", if (n == 0) "Your cards come back when it is time." else "+${right * 2 + (n - right)} XP. The others come back soon.", tone.Mint, null) {} }
        }
        if (waits.any && !studyOn) item { RoomCards(waits) }
        item {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Half("${due + fresh}", when { total == 0 -> "no cards yet"; due + fresh == 0 -> "cards are due"; fresh > 0 && due > 0 -> "cards, $fresh new"; fresh > 0 -> "new cards"; else -> "cards are due" },
                    if (due + fresh > 0) "Review" else "Review early", total > 0, due + fresh > 0) { result = null; running = true }
                Half("$done", "min studied today", if (studyOn) "See the timer" else "Set the timer", true, due + fresh == 0) { if (studyOn) Guard.open(ctx, Guard.SCREEN_STUDY) else onOpen("study") }
            }
        }
        if (total == 0) item { Text("Finish a lesson, write down what you studied or photograph a book page. Each makes cards.", style = MaterialTheme.typography.bodyMedium, color = extra.muted) }
        item {
            SectionTitle("Coming up", action = "Week", onAction = { onOpen("week") }, second = "Add", onSecond = { add = true })
            ExamSeason(exams, date, onOpen)
            Group {
                val rows = (exams.map { it.day to it } + tasks.map { it.day to it }).sortedBy { it.first }
                if (rows.isEmpty()) LineRow(Icons.Rounded.EventNote, "Add an exam or homework", "The app divides the work over the days that are left.", onClick = { add = true }, end = { More() })
                rows.take(6).forEachIndexed { i, (_, x) ->
                    if (i > 0) GroupLine()
                    if (x is Exams.Exam) LineRow(Icons.Rounded.School, x.title, x.say(date), onClick = { onOpen("exam/${x.id}") }, end = { Days(x.daysLeft(date)) })
                    else if (x is Homework.Task) LineRow(Icons.AutoMirrored.Rounded.Assignment, x.title, listOf(x.subject, if (x.left > 0) "${x.left} min left" else "ready to hand in").filter { it.isNotEmpty() }.joinToString(", "), tint = tone.Flame, onClick = { onOpen("homework") }, end = { Days(x.daysLeft(date)) })
                }
                if (rows.size > 6) { GroupLine(); LineRow(null, "${rows.size - 6} more", onClick = { onOpen("homework") }, end = { More() }) }
            }
        }
        item {
            SectionTitle("Plan")
            Group {
                val b = plan.blocks.firstOrNull()
                LineRow(Icons.Rounded.CalendarMonth, "Timetable", b?.let { "Next: ${it.need.name.substringAfter(' ')} at ${Time.hhmm(it.start)}" } ?: "Your classes, and study around them", onClick = { onOpen("timetable") }, end = { More() })
                GroupLine()
                val best = watch { App.settings.bestHour }
                LineRow(Icons.Rounded.WbTwilight, "Best hours", if (best >= 0) "You study best at ${Time.hhmm(best * 60)}" else "Find the hour at which you study best", onClick = { onOpen("hours") }, end = { More() })
                GroupLine()
                LineRow(Icons.AutoMirrored.Rounded.MenuBook, "Reading plans", plans.lastOrNull()?.let { "Next: ${it.next()}" } ?: "Read a book step by step", onClick = { onOpen(if (plans.isEmpty()) "plan" else "study") }, end = { More() })
            }
        }
        item {
            SectionTitle("Ways to learn")
            Group {
                val last = watch { Practice.scores("").lastOrNull() }
                LineRow(Icons.Rounded.RecordVoiceOver, "Explain it back", "Say a topic in your own words, and see what you left out", onClick = { onOpen("explain") }, end = { More() })
                GroupLine()
                LineRow(Icons.Rounded.Lightbulb, "Teach it back", "Explain it simply, answer student questions, then refine", onClick = { onOpen("teach") }, end = { More() })
                GroupLine()
                LineRow(Icons.Rounded.Quiz, "Practice test", last?.let { "Last score: ${it.percent}%" } ?: "Questions from your cards, with a score at the end", onClick = { onOpen("test") }, end = { More() })
                GroupLine()
                LineRow(Icons.Rounded.Headphones, "Read aloud", "Hear your cards while you walk", onClick = { onOpen("listen") }, end = { More() })
                GroupLine()
                val open = texts.count { it.learned.isEmpty() }
                LineRow(Icons.Rounded.FormatQuote, "Learn by heart", if (texts.isEmpty()) "A verse, a poem or a definition" else "${texts.size - open} learned" + if (open > 0) ", $open in progress" else "", onClick = { onOpen("texts") }, end = { More() })
                GroupLine()
                LineRow(Icons.Rounded.PhotoCamera, "Cards from a book page", "Photograph it, and your phone reads the text", onClick = { onOpen("photo") }, end = { More() })
            }
        }
        if (total > 0) item {
            SectionTitle("Memory")
            AppCard(Modifier.fillMaxWidth()) {
                Row {
                    Stat("$total", "cards", Modifier.weight(1f))
                    Stat("$mature", "known well", Modifier.weight(1f), color = tone.Mint)
                    Stat(retention?.let { "$it%" } ?: "–", "right in 30 days", Modifier.weight(1f))
                }
                Forecast()
            }
            val hard by remember { App.db.cards().hard(com.lockedin.morning.learn.Hard.LAPSES) }.collectAsState(emptyList())
            val total by remember { App.db.cards().total() }.collectAsState(0)
            Group(Modifier.padding(top = 12.dp)) {
                LineRow(Icons.Rounded.Style, "All cards", if (total == 0) "Write your own cards" else "$total cards. Search, change or write new ones", onClick = { onOpen("cards") }, end = { More() })
                if (hard.isNotEmpty()) {
                    GroupLine()
                    LineRow(Icons.Rounded.Healing, "Hard cards", if (hard.size == 1) "1 card you keep forgetting. Make it easier." else "${hard.size} cards you keep forgetting. Make them easier.", tint = tone.Rose, onClick = { onOpen("hard") }, end = { More() })
                }
            }
        }
    }
    if (add) AlertDialog(
        onDismissRequest = { add = false },
        title = { Text("What is coming up?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Homework") { add = false; onOpen("homework") }
                GhostButton("An exam") { add = false; onOpen("exam") }
            }
        },
        confirmButton = { TextButton(onClick = { add = false }) { Text("Cancel") } },
    )
}

/** One of the two big tiles: a number, what it is, and the button. */
@Composable
private fun RowScope.Half(number: String, label: String, button: String, enabled: Boolean, strong: Boolean, onClick: () -> Unit) =
    AppCard(Modifier.weight(1f).fillMaxHeight(), padding = PaddingValues(16.dp)) {
        Text(number, style = MaterialTheme.typography.displaySmall, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = extra.muted)
        Spacer(Modifier.height(14.dp))
        Spacer(Modifier.weight(1f))
        if (strong) BigButton(button, enabled = enabled, height = 48.dp, onClick = onClick)
        else BigButton(button, enabled = enabled, height = 48.dp, color = extra.cardHigh, textColor = MaterialTheme.colorScheme.onSurface, onClick = onClick)
    }

/** How many days are left. Red when it is tomorrow or sooner. */
@Composable
internal fun Days(n: Int) = Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 40.dp)) {
    val c = if (n <= 1) tone.Rose else MaterialTheme.colorScheme.onSurface
    if (n < 0) Text("late", style = MaterialTheme.typography.titleSmall, color = c)
    else if (n == 0) Text("today", style = MaterialTheme.typography.titleSmall, color = c)
    else { Text("$n", style = MaterialTheme.typography.headlineSmall, color = c); Text(if (n == 1) "day" else "days", style = MaterialTheme.typography.labelSmall, color = extra.muted) }
}


/** Bars for the next 14 days: how many cards come back on each day. Late cards count for today. */
@Composable
private fun Forecast() {
    val date = Time.todayDate()
    val until = remember(date) { date.plusDays(14).atStartOfDay(Time.zone()).toInstant().toEpochMilli() }
    val dues by remember(until) { App.db.cards().dueBefore(until) }.collectAsState(emptyList())
    if (dues.isEmpty()) return
    val days = remember(dues, date) {
        val n = IntArray(14)
        dues.forEach { t ->
            val d = java.time.Instant.ofEpochMilli(t).atZone(Time.zone()).toLocalDate()
            n[java.time.temporal.ChronoUnit.DAYS.between(date, d).toInt().coerceIn(0, 13)]++
        }
        n.toList()
    }
    val most = days.max().coerceAtLeast(1)
    val bar = MaterialTheme.colorScheme.primary; val rest = extra.muted.copy(alpha = 0.35f)
    val week = days.take(7).sum()
    Spacer(Modifier.height(18.dp))
    Text("Coming back", style = MaterialTheme.typography.titleSmall)
    Text(if (week == 1) "1 card in the next 7 days" else "$week cards in the next 7 days", style = MaterialTheme.typography.bodySmall, color = extra.muted)
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().height(86.dp).semantics { contentDescription = "Cards due: " + days.take(7).mapIndexed { i, n -> "${date.plusDays(i.toLong()).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())} $n" }.joinToString(", ") },
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom,
    ) {
        days.forEachIndexed { i, n ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (i == 0 || i == days.indexOf(most)) Text("$n", style = MaterialTheme.typography.labelSmall, color = if (i == 0) bar else extra.muted, maxLines = 1)
                Box(Modifier.fillMaxWidth().height((52f * n / most).coerceAtLeast(3f).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (n == 0) rest else if (i < 7) bar else bar.copy(alpha = 0.5f)))
                Text(date.plusDays(i.toLong()).dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = if (i == 0) MaterialTheme.colorScheme.onSurface else extra.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
