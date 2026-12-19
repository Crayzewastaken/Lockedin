package com.lockedin.morning.ui.main

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Mistakes
import com.lockedin.morning.learn.Mistakes.Why
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

/** Log the questions you got wrong and why. See the main reasons in a chart. Turn a mistake into a card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MistakesScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit) = GrowPage("Mistake notebook", onBack) { pad ->
    val e = remember(id) { Exams.byId(id) }
    if (e == null) {
        Text("This exam is gone.", Modifier.padding(pad).padding(20.dp))
        return@GrowPage
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val all = watch { Mistakes.list(id) }
    val counts = remember(all) { Why.values().associateWith { w -> all.count { !it.fixed && it.why == w } } }
    val top = counts.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key
    var topic by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var why by rememberSaveable { mutableStateOf(Why.Careless.name) }

    Column(
        Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(e.title, style = MaterialTheme.typography.headlineSmall)

        AppCard(Modifier.fillMaxWidth()) {
            if (top == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Notebook(Modifier.size(width = 72.dp, height = 56.dp))
                    Text("No mistakes logged yet. Do a past paper, then log what went wrong.", color = extra.muted, modifier = Modifier.padding(start = 16.dp))
                }
            } else {
                Text("Why you lose marks", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                ReasonBars(counts)
                Text(Mistakes.advice(top), style = MaterialTheme.typography.titleSmall, color = tone.Gold, modifier = Modifier.padding(top = 10.dp))
            }
        }

        if (all.isNotEmpty()) {
            Group {
                Mistakes.ordered(all).forEachIndexed { i, m ->
                    if (i > 0) GroupLine()
                    val sub = listOf(m.why.label, m.note.take(60).let { if (m.note.length > 60) "$it…" else it }).filter { it.isNotEmpty() }.joinToString(", ")
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).alpha(if (m.fixed) 0.55f else 1f)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(m.topic, style = MaterialTheme.typography.titleMedium)
                                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                            }
                            IconButton({ Mistakes.remove(id, m.id) }, Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, "Remove ${m.topic}", Modifier.size(16.dp), tint = extra.muted.copy(alpha = 0.55f))
                            }
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectChip(if (m.fixed) "✓ Fixed" else "Fixed", m.fixed) { Mistakes.toggleFixed(id, m.id) }
                            SelectChip("Make a card", false) {
                                scope.launch {
                                    Mistakes.makeCard(id, m)
                                    Toast.makeText(ctx, "Card made", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }

        AppCard(Modifier.fillMaxWidth()) {
            Text("Add a mistake", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                topic, { topic = it.replace("\n", "").take(Mistakes.MAX_TOPIC) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Topic") }, placeholder = { Text("For example Quadratic equations") },
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Why.values().forEach { w -> SelectChip(w.label, why == w.name) { why = w.name } }
            }
            Text(Why.valueOf(why).hint, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                note, { note = it.take(Mistakes.MAX_NOTE) }, Modifier.fillMaxWidth(), minLines = 2,
                label = { Text("Note (optional)") }, placeholder = { Text("What was the right answer?") },
            )
            Spacer(Modifier.height(12.dp))
            BigButton("Add to notebook", enabled = topic.isNotBlank()) {
                Mistakes.add(id, topic, note, Why.valueOf(why))
                topic = ""
                note = ""
            }
        }
    }
}

@Composable
private fun reasonColor(w: Why) = when (w) {
    Why.Careless -> tone.Rose
    Why.Gap -> tone.Gold
    Why.Misread -> tone.Sky
    Why.Time -> tone.Mint
    Why.Method -> tone.Iris
}

/** One horizontal bar for each reason. The label is on the left and the count on the right. */
@Composable
private fun ReasonBars(counts: Map<Why, Int>) {
    val measurer = rememberTextMeasurer()
    val track = extra.stroke
    val label = MaterialTheme.typography.labelMedium.copy(color = extra.muted)
    val colors = Why.values().associateWith { reasonColor(it) }
    val max = (counts.values.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        val rows = Why.values().size
        val rowH = size.height / rows
        val labelW = 104.dp.toPx()
        val countW = 28.dp.toPx()
        val barH = 14.dp.toPx()
        val barW = size.width - labelW - countW
        Why.values().forEachIndexed { i, w ->
            val cy = i * rowH + rowH / 2
            val lt = measurer.measure(w.label, label)
            drawText(lt, topLeft = Offset(0f, cy - lt.size.height / 2f))
            drawRoundRect(track, Offset(labelW, cy - barH / 2), Size(barW, barH), CornerRadius(7.dp.toPx()))
            val n = counts[w] ?: 0
            if (n > 0) drawRoundRect(colors.getValue(w), Offset(labelW, cy - barH / 2), Size((barW * n / max).coerceAtLeast(barH), barH), CornerRadius(7.dp.toPx()))
            val ct = measurer.measure("$n", label)
            drawText(ct, topLeft = Offset(size.width - ct.size.width, cy - ct.size.height / 2f))
        }
    }
}

/** An open notebook: two pages with lines. */
@Composable
private fun Notebook(modifier: Modifier) {
    val line = extra.stroke
    val page = extra.card
    val ink = tone.Sky
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val gap = 3.dp.toPx()
        val pw = w / 2 - gap
        val sw = 2.dp.toPx()
        drawRoundRect(page, Offset(0f, 0f), Size(pw, h), CornerRadius(6.dp.toPx()))
        drawRoundRect(page, Offset(w / 2 + gap, 0f), Size(pw, h), CornerRadius(6.dp.toPx()))
        drawRoundRect(ink, Offset(0f, 0f), Size(pw, h), CornerRadius(6.dp.toPx()), style = Stroke(sw))
        drawRoundRect(ink, Offset(w / 2 + gap, 0f), Size(pw, h), CornerRadius(6.dp.toPx()), style = Stroke(sw))
        for (k in 1..4) {
            val y = h * k / 5f
            drawLine(line, Offset(8.dp.toPx(), y), Offset(pw - 8.dp.toPx(), y), sw, StrokeCap.Round)
            drawLine(line, Offset(w / 2 + gap + 8.dp.toPx(), y), Offset(w - 8.dp.toPx(), y), sw, StrokeCap.Round)
        }
    }
}
