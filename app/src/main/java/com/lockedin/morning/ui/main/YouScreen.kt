package com.lockedin.morning.ui.main

import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SelfImprovement
import com.lockedin.morning.ui.theme.tone
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.Medal
import com.lockedin.morning.ui.theme.More
import com.lockedin.morning.ui.theme.Pic
import com.lockedin.morning.ui.theme.SkyBar
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BarChart
import com.lockedin.morning.ui.theme.Heatmap
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.Stat
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun YouScreen(pad: PaddingValues, onSettings: () -> Unit, onReport: () -> Unit = {}, onYear: () -> Unit = {}, onResults: () -> Unit = {}, onCalm: () -> Unit = {}) {
    val ctx = LocalContext.current
    val days = App.db.days()
    val totalXp by days.totalXp().collectAsState(0)
    val watchSec by days.totalWatch().collectAsState(0L)
    val backOuts by days.totalBackOuts().collectAsState(0)
    val focus by days.totalFocus().collectAsState(0)
    val reviews by days.totalReviews().collectAsState(0)
    val lessons by App.db.videos().doneCount().collectAsState(0)
    val from112 = remember { Time.daysAgo(7L * 16 - 1) }
    val history by days.since(from112).collectAsState(emptyList())
    val from7 = remember { Time.daysAgo(6) }
    val appTimes by App.db.appTime().since(from7).collectAsState(emptyList())
    val events by App.db.events().recent(30).collectAsState(emptyList())
    val today = history.lastOrNull { it.day == Time.today() }
    val streak by produceState<Progress.Streak?>(null, today) { value = Progress.streak().also { Progress.noteStreak(it.days) } }
    val league by produceState<Progress.League?>(null, today) { value = Progress.league() }
    val goal = watch { App.settings.dailyXpGoal }
    val socialOn = watch { com.lockedin.morning.core.Social.on }
    val name = watch { App.settings.name }
    val lvl = Progress.level(totalXp)

    val list = rememberLazyListState()
    val sky by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 420 } }
    LaunchedEffect(sky) { SkyBar.value = sky }
    DisposableEffect(Unit) { onDispose { SkyBar.value = false } }
    var allEvents by rememberSaveable { mutableStateOf(false) }
    val side = Modifier.padding(horizontal = 20.dp)
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Climb(lvl.fraction, Time.minuteOfDay(), Modifier.fillMaxWidth().height(340.dp)) {
                Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name.ifBlank { "You" }, style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.weight(1f))
                        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings", tint = Color.White) }
                    }
                    Text("Level ${lvl.level}", style = MaterialTheme.typography.displaySmall, color = Color.White)
                    Text("${lvl.xpForLevel - lvl.xpInLevel} XP to level ${lvl.level + 1}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
                }
            }
        }
        item {
            AppCard(side.fillMaxWidth()) {
                val rows = listOf(
                    listOf("${streak?.days ?: 0}" to "day streak", "${maxOf(Progress.bestStreak(), streak?.days ?: 0)}" to "best streak", "${streak?.freezes ?: 0}" to "streak freezes"),
                    listOf("$lessons" to "lessons", Time.hm(watchSec) to "watched", "$reviews" to "cards reviewed"),
                    listOf(Time.hm(focus * 60L) to "in focus", "$backOuts" to "times you left an app", "$totalXp" to "XP"),
                )
                rows.forEachIndexed { i, r ->
                    if (i > 0) Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { (v, l) -> Column(Modifier.weight(1f)) {
                        Text(v, style = MaterialTheme.typography.headlineMedium, maxLines = 1, modifier = Modifier.height(40.dp))
                        Text(l, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    } } }
                }
            }
        }
        item {
            Group(side) {
                LineRow(Icons.Rounded.BarChart, "Weekly report", "Learning and screen time, side by side", onClick = onReport, end = { More() })
                GroupLine()
                YearRow(onYear)
                GroupLine()
                LineRow(Icons.Rounded.SelfImprovement, "Calm", "Breathing and a stress check-in", onClick = onCalm, end = { More() })
                if (com.lockedin.morning.learn.Exams.past().isNotEmpty()) {
                    com.lockedin.morning.ui.theme.GroupLine()
                    LineRow(Icons.Rounded.School, "Exam results", "Your marks next to your hours of study", onClick = onResults, end = { More() })
                }
            }
        }
        // With friends on, the real league is on the Friends tab.
        if (!socialOn) league?.let { lg ->
            item {
                SectionTitle("Personal league", side)
                AppCard(side.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Medal("🥇", 48.dp, TIER_COLORS[lg.tier])
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${Progress.TIERS[lg.tier]} league", style = MaterialTheme.typography.titleLarge)
                            Text("You compete with your own recent weeks.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("This week", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text("${lg.weekXp} / ${lg.target} XP", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Bar(lg.weekXp.toFloat() / lg.target.coerceAtLeast(1), color = if (lg.weekXp >= lg.target) tone.Mint else MaterialTheme.colorScheme.primary)
                    Text(if (lg.weekXp >= lg.target) "On track to move up on Monday." else "Reach ${lg.target} XP by Sunday to move up.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(14.dp))
                    BarChart((lg.lastWeeks + lg.weekXp).map { it.toFloat() }, listOf("−4w", "−3w", "−2w", "−1w", "Now"))
                }
            }
        }
        item {
            SectionTitle("Last 16 weeks", side)
            AppCard(side.fillMaxWidth()) {
                val byDay = history.associateBy { it.day }
                val start = Time.weekStart(15)
                val total = 7 * 16
                val cells = (0 until total).map { i ->
                    val d = start.plusDays(i.toLong())
                    if (d.isAfter(Time.todayDate())) 0f else ((byDay[Time.format(d)]?.xp ?: 0).toFloat() / goal.coerceAtLeast(1)).coerceAtMost(1f)
                }
                Heatmap(cells)
                Text("Each square is a day. A bright day is near your goal of $goal XP.", style = MaterialTheme.typography.bodySmall,
                    color = extra.muted, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item { Column(side) { Insights() } }
        item {
            SectionTitle("Distracting apps in the last 7 days", side)
            AppCard(side.fillMaxWidth()) {
                val byDay = history.associateBy { it.day }
                val last7 = (6 downTo 0).map { Time.todayDate().minusDays(it.toLong()) }
                val mins = last7.map { ((byDay[Time.format(it)]?.distractSec ?: 0) / 60f) }
                Text("${mins.sum().toInt()} min this week, ${byDay.values.filter { it.day >= from7 }.sumOf { it.backOuts }} times you left",
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                BarChart(mins, last7.map { it.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }, color = tone.Rose)
                val perApp = appTimes.groupBy { it.pkg }.mapValues { (_, l) -> l.sumOf { it.sec } to l.sumOf { it.opens } }
                    .entries.sortedByDescending { it.value.first }.take(5)
                if (perApp.isNotEmpty()) Spacer(Modifier.height(12.dp))
                perApp.forEach { (pkg, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(Guard.appName(ctx, pkg), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${v.first / 60} min, ${v.second} opens", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
            }
        }
        item {
            val badges = Progress.badges(Progress.Totals(lessons, reviews, watchSec, backOuts, focus,
                maxOf(Progress.bestStreak(), streak?.days ?: 0), Progress.perfectQuizzes()))
            SectionTitle("Badges, ${badges.count { it.earned }} of ${badges.size}", side)
            AppCard(side.fillMaxWidth()) {
                badges.chunked(3).forEachIndexed { i, row ->
                    if (i > 0) Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { b ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (b.earned) Medal(b.emoji, 56.dp, tone.Gold)
                                else Box(Modifier.size(56.dp).border(2.dp, extra.stroke, CircleShape), contentAlignment = Alignment.Center) { Pic(b.emoji, 26.dp, extra.muted.copy(alpha = 0.6f)) }
                                Text(b.title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, color = if (b.earned) MaterialTheme.colorScheme.onSurface else extra.muted, modifier = Modifier.padding(top = 8.dp))
                                Text(b.about, style = MaterialTheme.typography.labelSmall, color = extra.muted, textAlign = TextAlign.Center, maxLines = 3)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (events.isNotEmpty()) item {
            SectionTitle("History", side, action = if (events.size > 6) (if (allEvents) "Show less" else "Show more") else null) { allEvents = !allEvents }
            val fmt = remember { DateTimeFormatter.ofPattern("d MMM, HH:mm") }
            Group(side) {
                events.take(if (allEvents) 30 else 6).forEachIndexed { i, e ->
                    if (i > 0) GroupLine(16.dp)
                    LineRow(null, e.text, e.detail, end = { Text(java.time.Instant.ofEpochMilli(e.t).atZone(Time.zone()).format(fmt), style = MaterialTheme.typography.labelMedium, color = extra.muted) })
                }
            }
        }
    }
    if (!sky) Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
    }
}

/** Bronze, silver, gold, platinum, diamond, master. */
internal val TIER_COLORS = listOf(Color(0xFFD08B5B), Color(0xFFA9B7C9), Color(0xFFF2B33D), Color(0xFF6FC3C9), Color(0xFF6FA8F5), Color(0xFFE58AA8))

/** Pro: 6 months of learning against distracting time, and your best day of the week. */
@Composable
private fun Insights() {
    SectionTitle("The last 6 months")
    AppCard(Modifier.fillMaxWidth()) {
        if (!com.lockedin.morning.core.Pro.active) {
            Text("See your trend month by month: learning against distracting time, your best month and your best day of the week.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted)
            ProHint("Unlock Insights with Pro.")
            return@AppCard
        }
        val start = Time.todayDate().withDayOfMonth(1).minusMonths(5)
        val days by produceState(emptyList<com.lockedin.morning.data.DayStat>()) { value = App.db.days().sinceNow(Time.format(start)) }
        val months = (0..5).map { start.plusMonths(it.toLong()) }
        val byMonth = days.groupBy { it.day.take(7) }
        fun learn(l: List<com.lockedin.morning.data.DayStat>) = l.sumOf { it.watchSec + it.reviews * 10 } / 60
        fun distract(l: List<com.lockedin.morning.data.DayStat>) = l.sumOf { it.distractSec } / 60
        val rows = months.map { m -> val l = byMonth[m.toString().take(7)].orEmpty(); Triple(m, learn(l), distract(l)) }
        val top = rows.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1)
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("■ ", color = tone.Mint); Text("learning   ", style = MaterialTheme.typography.labelSmall, color = extra.muted)
            Text("■ ", color = tone.Rose); Text("distracting", style = MaterialTheme.typography.labelSmall, color = extra.muted)
        }
        rows.forEach { (m, l, d) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.width(40.dp))
                Column(Modifier.weight(1f)) {
                    Bar(l.toFloat() / top, color = tone.Mint)
                    Spacer(Modifier.height(3.dp))
                    Bar(d.toFloat() / top, color = tone.Rose)
                }
                Text("${l}m, ${d}m", style = MaterialTheme.typography.labelSmall, color = extra.muted,
                    modifier = Modifier.width(84.dp), textAlign = TextAlign.End)
            }
        }
        val best = rows.filter { it.second > 0 }.maxByOrNull { it.second }
        val byDow = days.groupBy { java.time.LocalDate.parse(it.day).dayOfWeek }.mapValues { (_, l) -> l.sumOf { it.xp } / l.size.coerceAtLeast(1) }
        val bestDow = byDow.maxByOrNull { it.value }
        Spacer(Modifier.height(8.dp))
        if (best != null) Text("Best month: ${best.first.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}, ${best.second} min learning.",
            style = MaterialTheme.typography.bodyMedium)
        if (bestDow != null && bestDow.value > 0) Text("Best day: ${bestDow.key.getDisplayName(TextStyle.FULL, Locale.getDefault())}s, ${bestDow.value} XP on average.",
            style = MaterialTheme.typography.bodyMedium)
        if (best == null) Text("Not enough data yet. Check back after a few lessons.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
    }
}
