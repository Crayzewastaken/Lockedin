package com.lockedin.morning.ui.main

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
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BarChart
import com.lockedin.morning.ui.theme.Brand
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
fun YouScreen(pad: PaddingValues, onSettings: () -> Unit, onReport: () -> Unit = {}, onYear: () -> Unit = {}) {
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

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(Modifier.statusBarsPadding().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name.ifBlank { "You" }, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
            }
        }
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(lvl.fraction, Modifier.size(110.dp), color = Brand.Gold, stroke = 12.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("LEVEL", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                            Text("${lvl.level}", style = MaterialTheme.typography.displaySmall)
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text("$totalXp XP", style = MaterialTheme.typography.headlineSmall, color = Brand.Gold)
                        Text("${lvl.xpForLevel - lvl.xpInLevel} XP to level ${lvl.level + 1}", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                        Spacer(Modifier.height(8.dp))
                        Text("🔥 ${streak?.days ?: 0} day streak · best ${maxOf(Progress.bestStreak(), streak?.days ?: 0)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Row {
                    Stat("$lessons", "lessons", Modifier.weight(1f), emoji = "🎬")
                    Stat(Time.hm(watchSec), "watched", Modifier.weight(1f), emoji = "⏳")
                    Stat("$reviews", "reviews", Modifier.weight(1f), emoji = "🧠")
                }
                Spacer(Modifier.height(16.dp))
                Row {
                    Stat(Time.hm(focus * 60L), "focus", Modifier.weight(1f), emoji = "🎯")
                    Stat("$backOuts", "back-outs", Modifier.weight(1f), emoji = "🚪")
                    Stat("${streak?.freezes ?: 0}", "freezes", Modifier.weight(1f), emoji = "🧊")
                }
            }
        }
        item {
            AppCard(Modifier.fillMaxWidth(), onClick = onReport) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📊", fontSize = 28.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Weekly report", style = MaterialTheme.typography.titleMedium)
                        Text("Learning vs screen time, top apps and your reasons", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = extra.muted)
                }
            }
        }
        item { YearCard(onYear) }
        // With friends on, the real league is on the Friends tab.
        if (!socialOn) league?.let { lg ->
            item {
                SectionTitle("Personal league")
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Progress.TIER_EMOJI[lg.tier], fontSize = 34.sp)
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
                    Bar(lg.weekXp.toFloat() / lg.target.coerceAtLeast(1), color = if (lg.weekXp >= lg.target) Brand.Mint else MaterialTheme.colorScheme.primary)
                    Text(if (lg.weekXp >= lg.target) "On track to move up on Monday." else "Reach ${lg.target} XP by Sunday to move up.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(14.dp))
                    BarChart((lg.lastWeeks + lg.weekXp).map { it.toFloat() }, listOf("−4w", "−3w", "−2w", "−1w", "Now"))
                }
            }
        }
        item {
            SectionTitle("Last 16 weeks")
            AppCard(Modifier.fillMaxWidth()) {
                val byDay = history.associateBy { it.day }
                val start = Time.weekStart(15)
                val total = 7 * 16
                val cells = (0 until total).map { i ->
                    val d = start.plusDays(i.toLong())
                    if (d.isAfter(Time.todayDate())) 0f else ((byDay[Time.format(d)]?.xp ?: 0).toFloat() / goal.coerceAtLeast(1)).coerceAtMost(1f)
                }
                Heatmap(cells, color = Brand.Mint)
                Text("Each square is a day. Brighter = closer to your $goal XP goal.", style = MaterialTheme.typography.bodySmall,
                    color = extra.muted, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item { Insights() }
        item {
            SectionTitle("Distracting apps · last 7 days")
            AppCard(Modifier.fillMaxWidth()) {
                val byDay = history.associateBy { it.day }
                val last7 = (6 downTo 0).map { Time.todayDate().minusDays(it.toLong()) }
                val mins = last7.map { ((byDay[Time.format(it)]?.distractSec ?: 0) / 60f) }
                Text("${mins.sum().toInt()} min this week · ${byDay.values.filter { it.day >= from7 }.sumOf { it.backOuts }} back-outs",
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                BarChart(mins, last7.map { it.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }, color = Brand.Rose)
                val perApp = appTimes.groupBy { it.pkg }.mapValues { (_, l) -> l.sumOf { it.sec } to l.sumOf { it.opens } }
                    .entries.sortedByDescending { it.value.first }.take(5)
                if (perApp.isNotEmpty()) Spacer(Modifier.height(12.dp))
                perApp.forEach { (pkg, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(Guard.appName(ctx, pkg), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${v.first / 60} min · ${v.second} opens", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
            }
        }
        item {
            SectionTitle("Badges")
            val badges = Progress.badges(Progress.Totals(lessons, reviews, watchSec, backOuts, focus,
                maxOf(Progress.bestStreak(), streak?.days ?: 0), Progress.perfectQuizzes()))
            AppCard(Modifier.fillMaxWidth()) {
                badges.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        row.forEach { b ->
                            Column(Modifier.weight(1f).alpha(if (b.earned) 1f else 0.35f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(b.emoji, fontSize = 30.sp)
                                Text(b.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                                Text(b.about, style = MaterialTheme.typography.labelSmall, color = extra.muted, textAlign = TextAlign.Center, maxLines = 2)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (events.isNotEmpty()) item { SectionTitle("History") }
        items(events, key = { it.id }) { e ->
            val fmt = remember { DateTimeFormatter.ofPattern("d MMM, HH:mm") }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(extra.card).padding(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(e.text, style = MaterialTheme.typography.bodyMedium)
                    if (e.detail.isNotBlank()) Text(e.detail, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
                Text(java.time.Instant.ofEpochMilli(e.t).atZone(Time.zone()).format(fmt), style = MaterialTheme.typography.labelSmall, color = extra.muted)
            }
        }
    }
}

/** Pro: 6 months of learning against distracting time, and your best day of the week. */
@Composable
private fun Insights() {
    SectionTitle("Insights · 6 months")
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
            Text("■ ", color = Brand.Mint); Text("learning   ", style = MaterialTheme.typography.labelSmall, color = extra.muted)
            Text("■ ", color = Brand.Rose); Text("distracting", style = MaterialTheme.typography.labelSmall, color = extra.muted)
        }
        rows.forEach { (m, l, d) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.width(40.dp))
                Column(Modifier.weight(1f)) {
                    Bar(l.toFloat() / top, color = Brand.Mint)
                    Spacer(Modifier.height(3.dp))
                    Bar(d.toFloat() / top, color = Brand.Rose)
                }
                Text("${l}m · ${d}m", style = MaterialTheme.typography.labelSmall, color = extra.muted,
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
