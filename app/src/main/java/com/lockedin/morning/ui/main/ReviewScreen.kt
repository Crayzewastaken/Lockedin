package com.lockedin.morning.ui.main

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Practice
import com.lockedin.morning.learn.Texts
import com.lockedin.morning.ui.review.ReviewSession
import com.lockedin.morning.ui.theme.watch
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.Stat
import com.lockedin.morning.ui.theme.extra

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

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                Text("Review", style = MaterialTheme.typography.headlineLarge)
            }
        }
        result?.let { (n, right) ->
            item {
                AppCard(Modifier.fillMaxWidth(), color = Brand.Mint.copy(alpha = 0.14f)) {
                    Text(if (n == 0) "All caught up" else "Session done", style = MaterialTheme.typography.titleLarge, color = Brand.Mint)
                    if (n > 0) Text("$right of $n right · +${right * 2 + (n - right)} XP", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(if (due + fresh == 0) 1f else 0f, Modifier.size(96.dp), color = Brand.Mint) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${due + fresh}", style = MaterialTheme.typography.headlineMedium)
                            Text("ready", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        }
                    }
                    Spacer(Modifier.size(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("$due due", style = MaterialTheme.typography.titleMedium)
                        Text("$fresh new", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Up to 30 per session, mixed across videos.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
                Spacer(Modifier.height(16.dp))
                BigButton(if (due + fresh > 0) "Start review" else "Review anyway", enabled = total > 0) { result = null; running = true }
            }
        }
        item {
            val texts = watch { Texts.all() }
            SectionTitle("More ways to learn")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val last = watch { Practice.scores("").lastOrNull() }
                WayCard("🎧", "Read aloud", "Hear your cards while you walk, with the screen off") { onOpen("listen") }
                WayCard("📝", "Practice test", last?.let { "Last score: ${it.percent}%" } ?: "Questions from your cards, with a score at the end") { onOpen("test") }
                val open = texts.count { it.learned.isEmpty() }
                WayCard("🧠", "Learn by heart", if (texts.isEmpty()) "A verse, a poem or a definition, word by word" else "${texts.size - open} learned" + if (open > 0) " · $open in progress" else "") { onOpen("texts") }
            }
        }
        item {
            SectionTitle("Memory")
            AppCard(Modifier.fillMaxWidth()) {
                Row {
                    Stat("$total", "cards", Modifier.weight(1f))
                    Stat("$mature", "mature (21d+)", Modifier.weight(1f), color = Brand.Mint)
                    Stat(retention?.let { "$it%" } ?: "—", "recall, 30 days", Modifier.weight(1f), color = Brand.Sky)
                }
            }
        }
        if (total == 0) item {
            Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🃏", fontSize = 48.sp)
                Text("Finish a lesson to make your first cards.", style = MaterialTheme.typography.bodyMedium, color = extra.muted, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun WayCard(emoji: String, title: String, text: String, onClick: () -> Unit) = AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 26.sp)
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
    }
}
