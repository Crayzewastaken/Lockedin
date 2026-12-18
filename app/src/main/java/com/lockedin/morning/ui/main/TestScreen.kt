package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Card
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Practice
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A practice test: choose the length, answer, and then see the score. [exam] is empty for a test from all cards. */
@Composable
fun TestScreen(exam: String, onBack: () -> Unit, onReview: () -> Unit) {
    var pool by remember { mutableStateOf<List<Card>?>(null) }
    var titles by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var test by remember { mutableStateOf<List<Practice.Q>?>(null) }
    var picks by remember { mutableStateOf<List<Int>>(emptyList()) }
    var limit by remember { mutableIntStateOf(0) }
    var ended by remember { mutableStateOf<Int?>(null) } // the XP, or null before the end
    var before by remember { mutableStateOf<Practice.Score?>(null) }
    var sure by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(exam) { val p = Practice.pool(exam); titles = Practice.titles(p); pool = p }
    val name = if (exam.isEmpty()) "Practice test" else "Test: ${Exams.byId(exam)?.title ?: "exam"}"
    val runs = test != null && ended == null

    BackHandler(runs) { sure = true }
    GrowPage(name, { if (runs) sure = true else onBack() }) { pad ->
        val p = pool ?: return@GrowPage
        val q = test
        val xp = ended
        val m = Modifier.padding(pad)
        when {
            q == null -> Setup(exam, p, m) { n, timed ->
                val made = Practice.build(p, titles, n)
                if (made.isNotEmpty()) { test = made; picks = List(made.size) { -1 }; limit = if (timed) made.size * Practice.SEC_EACH else 0; ended = null }
            }
            xp == null -> Run(q, picks, limit, m, { i, a -> picks = picks.toMutableList().also { it[i] = a } }) {
                before = Practice.scores(exam).lastOrNull()
                val (qs, ps) = q to picks
                // The save also finishes when a lock closes this screen.
                scope.launch { ended = App.scope.async { Practice.finish(exam, qs, ps) }.await() }
            }
            else -> Result(q, picks, before, xp, m, onAgain = { test = null; ended = null }, onReview = onReview)
        }
    }
    if (sure) AlertDialog(
        onDismissRequest = { sure = false },
        title = { Text("Stop the test?") },
        text = { Text("Your answers are not saved.") },
        confirmButton = { TextButton(onClick = { sure = false; onBack() }) { Text("Stop") } },
        dismissButton = { TextButton(onClick = { sure = false }) { Text("Go on") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Setup(exam: String, pool: List<Card>, modifier: Modifier, onStart: (Int, Boolean) -> Unit) {
    // Some cards cannot become a question, for example two cards with the same answer.
    val most = remember(pool) { Practice.build(pool, emptyMap(), 50).size }
    var n by remember(most) { mutableIntStateOf(minOf(20, most)) }
    var timed by remember { mutableStateOf(true) }
    val scores = remember { Practice.scores(exam) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        if (pool.size < Practice.MIN_CARDS || most < Practice.MIN_CARDS) {
            AppCard(Modifier.fillMaxWidth()) {
                Text("You need ${Practice.MIN_CARDS} cards or more", style = MaterialTheme.typography.titleMedium)
                Text(if (exam.isEmpty()) "Finish a lesson, or make cards from a book page or from your study notes. Then come back."
                    else "This exam has ${pool.size} now. Make cards from a book page, or write what you learned after a study session for this exam.",
                    style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            }
            return@Column
        }
        Text("Questions from your own cards. You see the score at the end, as in a real exam.", color = extra.muted)
        Sheet(n, if (timed) n * Practice.SEC_EACH else 0, scores.lastOrNull()?.percent)
        SectionTitle("How many questions", Modifier.padding(top = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(10, 20, 30, 50).filter { it < most } + most).forEach { k -> SelectChip(if (k == most && most < 50) "All $k" else "$k", n == k) { n = k } }
        }
        SectionTitle("Time", Modifier.padding(top = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("⏱️ ${Time.clock(n * Practice.SEC_EACH)} min", timed) { timed = true }
            SelectChip("No limit", !timed) { timed = false }
        }
        Spacer(Modifier.height(24.dp))
        BigButton("Start the test") { onStart(n, timed) }
        if (scores.isNotEmpty()) {
            SectionTitle("Your scores", Modifier.padding(top = 18.dp))
            AppCard(Modifier.fillMaxWidth()) {
                scores.takeLast(6).asReversed().forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Time.dayOf(r.t).let { if (it == Time.today()) "Today" else it }, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.width(92.dp))
                        Bar(r.percent / 100f, Modifier.weight(1f), color = colorOf(r.percent))
                        Text("${r.percent}%", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The test that you are about to take: a dot for each question, the time, and your last score. */
@Composable
private fun Sheet(n: Int, sec: Int, last: Int?) {
    val dot = MaterialTheme.colorScheme.primary
    com.lockedin.morning.ui.theme.AppCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("$n", style = MaterialTheme.typography.displaySmall)
                Text("questions", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Column(Modifier.weight(1f)) {
                Text(if (sec > 0) Time.clock(sec) else "–", style = MaterialTheme.typography.displaySmall)
                Text(if (sec > 0) "minutes" else "no time limit", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            if (last != null) Column(Modifier.weight(1f)) {
                Text("$last%", style = MaterialTheme.typography.displaySmall, color = colorOf(last))
                Text("last time", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        // Ten dots in a row, as the lines on a test paper.
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height((((n + 9) / 10) * 16).dp)) {
            val step = size.width / 10; val r = 4.dp.toPx()
            repeat(n) { i -> drawCircle(dot, r, androidx.compose.ui.geometry.Offset(step * (i % 10) + step / 2, (i / 10) * 16.dp.toPx() + 8.dp.toPx())) }
        }
    }
}

@Composable private fun colorOf(percent: Int) = if (percent >= 80) tone.Mint else if (percent >= 50) tone.Gold else tone.Rose

@Composable
private fun Run(q: List<Practice.Q>, picks: List<Int>, limit: Int, modifier: Modifier, onPick: (Int, Int) -> Unit, onEnd: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    var over by remember { mutableStateOf(false) }
    val start = remember { android.os.SystemClock.elapsedRealtime() }
    fun end() { if (!over) { over = true; onEnd() } }
    val left by produceState(limit) {
        while (limit > 0 && value > 0) { value = (limit - ((android.os.SystemClock.elapsedRealtime() - start) / 1000).toInt()).coerceAtLeast(0); delay(250) }
        if (limit > 0) end()
    }
    val c = q[i]
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Bar((i + 1) / q.size.toFloat(), Modifier.weight(1f), color = MaterialTheme.colorScheme.tertiary)
            Text("  ${i + 1}/${q.size}", style = MaterialTheme.typography.labelLarge, color = extra.muted)
            if (limit > 0) Text("  ⏱ ${Time.clock(left)}", style = MaterialTheme.typography.labelLarge, color = if (left < 30) tone.Rose else extra.muted)
        }
        key(i) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(10.dp))
                Text(c.card.front, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(20.dp))
                c.options.forEachIndexed { k, o ->
                    val on = picks[i] == k
                    val col = MaterialTheme.colorScheme.primary
                    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(if (on) col.copy(alpha = 0.16f) else extra.card)
                        .border(1.5.dp, if (on) col else extra.stroke, RoundedCornerShape(16.dp)).clickable(enabled = !over) { onPick(i, k) }.heightIn(min = 56.dp).padding(16.dp),
                        contentAlignment = Alignment.CenterStart) { Text(o, style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (i > 0) GhostButton("Back", Modifier.weight(1f)) { i-- }
            val empty = picks.count { it < 0 }
            if (i < q.lastIndex) BigButton(if (picks[i] < 0) "Skip" else "Next", Modifier.weight(2f), height = 52.dp) { i++ }
            else BigButton(if (empty > 0) "Finish ($empty empty)" else "Finish", Modifier.weight(2f), color = tone.Mint, height = 52.dp, enabled = !over) { end() }
        }
    }
}

@Composable
private fun Result(q: List<Practice.Q>, picks: List<Int>, before: Practice.Score?, xp: Int, modifier: Modifier, onAgain: () -> Unit, onReview: () -> Unit) {
    val right = q.indices.count { picks[it] == q[it].answer }
    val percent = right * 100 / q.size
    val sets = Practice.sets(q, picks)
    val wrong = q.indices.filter { picks[it] != q[it].answer }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(percent / 100f, Modifier.size(104.dp), color = colorOf(percent)) { Text("$percent%", style = MaterialTheme.typography.headlineSmall) }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("$right of ${q.size} right", style = MaterialTheme.typography.titleLarge)
                        Text(when {
                            before == null -> "Your first score"
                            percent > before.percent -> "${percent - before.percent} points better than last time"
                            percent == before.percent -> "The same as last time"
                            else -> "Last time: ${before.percent}%"
                        } + if (xp > 0) ", +$xp XP" else "", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (wrong.isNotEmpty()) BigButton("Review my mistakes", onClick = onReview)
            else Text("Everything was right. Well done!", style = MaterialTheme.typography.titleMedium, color = tone.Mint)
            Spacer(Modifier.height(10.dp))
            GhostButton("New test", onClick = onAgain)
            if (sets.size > 1) {
                SectionTitle("By chapter or lesson", Modifier.padding(top = 14.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    sets.take(8).forEach { (name, r, n) ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Row {
                                Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("$r of $n", style = MaterialTheme.typography.labelLarge, color = extra.muted)
                            }
                            Bar(r / n.toFloat(), Modifier.padding(top = 4.dp), color = colorOf(r * 100 / n))
                        }
                    }
                }
            }
            if (wrong.isNotEmpty()) {
                SectionTitle("What you missed", Modifier.padding(top = 14.dp))
                Text("These cards are in Review now.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
        items(wrong) { i ->
            val c = q[i]
            AppCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Text(c.card.front, style = MaterialTheme.typography.titleSmall)
                Text("✓ ${c.options[c.answer]}", color = tone.Mint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                Text(if (picks[i] < 0) "No answer" else "✗ ${c.options[picks[i]]}", color = if (picks[i] < 0) extra.muted else tone.Rose, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                if (c.card.explain.isNotBlank()) Text(c.card.explain, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
