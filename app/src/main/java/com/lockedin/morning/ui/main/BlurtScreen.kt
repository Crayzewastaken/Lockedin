package com.lockedin.morning.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockedin.morning.data.Card
import com.lockedin.morning.learn.Blurt
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.review.ReviewSession
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.Medal
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Write all that you remember about an exam. Then see which cards your text holds, and review the rest. */
@Composable
fun BlurtScreen(id: String, onBack: () -> Unit) = GrowPage("Blurt", onBack) { pad ->
    val e = remember(id) { Exams.byId(id) }
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var check by remember { mutableStateOf<Blurt.Check?>(null) }
    var checking by remember { mutableStateOf(false) }
    // 0 write, 1 result, 2 review the missed cards, 3 done
    var phase by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().padding(pad)) {
        if (e == null) { Text("This exam is gone.", Modifier.padding(20.dp)); return@Box }
        val c = check
        when {
            phase == 0 || c == null -> Write(e.title, text, checking, onText = { text = it }) {
                checking = true
                scope.launch {
                    val r = Blurt.check(text, Blurt.cards(e))
                    if (r.total > 0) {
                        Blurt.save(e.id, r.percent)
                        Progress.log("review", "Blurt: ${r.hit.size} of ${r.total} cards in your text", e.title)
                    }
                    check = r; checking = false; phase = 1
                }
            }
            phase == 1 -> Result(c, onReview = { phase = 2 }, onAgain = { text = ""; check = null; phase = 0 })
            phase == 2 -> Column(Modifier.fillMaxSize()) {
                ReviewSession(limit = c.miss.size, modifier = Modifier.weight(1f), repeatMissed = true, load = { c.miss.shuffled() }) { _, _ -> phase = 3 }
            }
            else -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Medal("🧠", tint = tone.Mint)
                Spacer(Modifier.height(14.dp))
                Text("Gaps filled", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text("You went through the ${c.miss.size} cards that were not in your text. Blurt again tomorrow, and see the ring grow.",
                    color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(24.dp))
                BigButton("Done", Modifier.fillMaxWidth(), onClick = onBack)
            }
        }
    }
}

@Composable
private fun Write(title: String, text: String, checking: Boolean, onText: (String) -> Unit, onCheck: () -> Unit) {
    var left by remember { mutableIntStateOf(Blurt.SECONDS) }
    LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- } }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("All you know about $title", style = MaterialTheme.typography.headlineSmall)
                Text(if (left > 0) "No notes, no help. Single words are fine." else "Time is up. Finish your sentence, then check.",
                    color = if (left > 0) extra.muted else tone.Gold, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.width(12.dp))
            Timer(left, Blurt.SECONDS)
        }
        OutlinedTextField(
            text, onText, Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp),
            placeholder = { Text("Write names, words, dates, how things work …") },
            shape = MaterialTheme.shapes.large,
        )
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$words ${if (words == 1) "word" else "words"}", style = MaterialTheme.typography.labelLarge, color = extra.muted, modifier = Modifier.weight(1f))
            MicButton { said -> onText(if (text.isBlank()) said else "$text $said") }
        }
        BigButton(if (checking) "Checking …" else "Check my text", Modifier.fillMaxWidth().padding(vertical = 12.dp), enabled = text.isNotBlank() && !checking, onClick = onCheck)
    }
}

/** The time that is left, as a ring that empties. */
@Composable
private fun Timer(left: Int, total: Int) {
    val track = extra.stroke
    val color = if (left > 60) MaterialTheme.colorScheme.primary else tone.Gold
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 6.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            val at = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, at, box, style = Stroke(w))
            drawArc(color, -90f, 360f * left / total, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("%d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Result(c: Blurt.Check, onReview: () -> Unit, onAgain: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Ring(c.share, c.percent)
                Text(
                    when {
                        c.total == 0 -> "This exam has no cards yet"
                        c.miss.isEmpty() -> "Your text holds all ${c.total} cards"
                        else -> "Your text holds ${c.hit.size} of ${c.total} cards"
                    },
                    style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    if (c.miss.isEmpty()) "You remember it all without help. That is the best sign before an exam."
                    else "The cards that are not in your text are your gaps. Review them now, while they are fresh.",
                    color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
                )
                if (c.miss.isNotEmpty()) BigButton("Review the ${c.miss.size} missed ${if (c.miss.size == 1) "card" else "cards"}", Modifier.fillMaxWidth(), onClick = onReview)
                GhostButton("Write again", Modifier.fillMaxWidth().padding(top = 6.dp), onClick = onAgain)
            }
        }
        if (c.miss.isNotEmpty()) {
            item { SectionTitle("Not in your text") }
            item { Cards(c.miss, tone.Rose) }
        }
        if (c.hit.isNotEmpty()) {
            item { SectionTitle("In your text") }
            item { Cards(c.hit, tone.Mint) }
        }
    }
}

@Composable
private fun Cards(list: List<Card>, dot: Color) = Group {
    list.forEachIndexed { i, card ->
        if (i > 0) GroupLine(start = 38.dp)
        LineRow(null, card.front.take(140), Blurt.answer(card).take(140),
            lead = { Box(Modifier.size(10.dp).background(dot, CircleShape)) })
    }
}

/** How much of the exam your text holds, as a ring. */
@Composable
private fun Ring(share: Float, percent: Int) {
    val track = extra.stroke
    val mint = tone.Mint
    Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 18.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            val at = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, at, box, style = Stroke(w))
            if (share > 0f) drawArc(mint, -90f, 360f * share, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$percent", style = MaterialTheme.typography.displayMedium)
                Text("%", style = MaterialTheme.typography.titleLarge, color = extra.muted, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp))
            }
            Text("of the cards", style = MaterialTheme.typography.labelLarge, color = extra.muted)
        }
    }
}
