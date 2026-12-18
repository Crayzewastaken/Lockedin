package com.lockedin.morning.ui.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Kit
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch

/** A packing list for the exam. The bag fills as you tick things. */
@Composable
fun KitScreen(id: String, onBack: () -> Unit) = GrowPage("Exam-day kit", onBack) { pad ->
    val e = remember(id) { Exams.byId(id) }
    if (e == null) { Text("This exam is gone.", Modifier.padding(pad).padding(20.dp)); return@GrowPage }
    val list = watch { Kit.items(id) }
    val ticked = list.count { it.ticked }
    val total = list.size
    var text by remember { mutableStateOf("") }
    val add = { Kit.add(id, text); text = "" }
    LazyColumn(Modifier.fillMaxSize().padding(pad).imePadding(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Bag(if (total == 0) 0f else ticked / total.toFloat(), Modifier.size(width = 96.dp, height = 84.dp))
                Spacer(Modifier.width(18.dp))
                Column {
                    Text("$ticked of $total packed", style = MaterialTheme.typography.headlineSmall)
                    Text(if (total > 0 && ticked == total) "All packed. Good luck." else e.title,
                        color = if (total > 0 && ticked == total) tone.Mint else extra.muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        item {
            Group {
                list.forEachIndexed { i, it ->
                    if (i > 0) GroupLine(start = 54.dp)
                    LineRow(null, it.item, faded = it.ticked, onClick = { Kit.toggle(id, it.item) },
                        lead = { Tick(it.ticked) },
                        end = {
                            IconButton({ Kit.remove(id, it.item) }, Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, "Remove ${it.item}", Modifier.size(16.dp), tint = extra.muted.copy(alpha = 0.55f))
                            }
                        })
                }
                if (list.isEmpty()) Text("The list is empty. Add what you need.", color = extra.muted, modifier = Modifier.padding(16.dp))
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    text, { text = it }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("Add an item") }, shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                )
                IconButton({ add() }, enabled = text.isNotBlank()) { Icon(Icons.Rounded.Add, "Add an item") }
            }
        }
        item {
            GhostButton("Untick all", Modifier.padding(top = 16.dp)) { Kit.reset(id) }
            Text("Untick all when you pack for the next exam.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun Tick(on: Boolean) {
    val line = extra.stroke
    Box(
        Modifier.size(24.dp).clip(CircleShape).then(if (on) Modifier.background(tone.Mint) else Modifier.border(1.5.dp, line, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.background) }
}

/** A pencil case. The colour rises from the bottom as [share] grows. */
@Composable
private fun Bag(share: Float, modifier: Modifier) {
    val level by animateFloatAsState(share.coerceIn(0f, 1f), label = "bag")
    val line = extra.stroke
    val fill = tone.Mint
    val card = extra.card
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val sw = 3.dp.toPx()
        val body = Path().apply { addRoundRect(RoundRect(sw, sw, w - sw, h - sw, CornerRadius(22.dp.toPx()))) }
        drawPath(body, card)
        clipPath(body) {
            drawRect(fill.copy(alpha = 0.85f), Offset(0f, h * (1f - level)), Size(w, h * level))
        }
        drawPath(body, if (level > 0f) fill else line, style = Stroke(sw))
        // The zip, and its pull.
        val zy = h * 0.32f
        drawLine(line.copy(alpha = 0.9f), Offset(w * 0.14f, zy), Offset(w * 0.86f, zy), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(line, 4.dp.toPx(), Offset(w * 0.78f, zy))
    }
}
