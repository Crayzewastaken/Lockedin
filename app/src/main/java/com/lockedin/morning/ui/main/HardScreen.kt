package com.lockedin.morning.ui.main

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.data.Card
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.learn.Hard
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import kotlinx.coroutines.launch

/** Cards that you forget again and again, and ways to make them easier. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HardScreen(onBack: () -> Unit) = GrowPage("Hard cards", onBack) { pad ->
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val hard by remember { App.db.cards().hard(Hard.LAPSES) }.collectAsState(null)
    val paused by remember { App.db.cards().paused() }.collectAsState(emptyList())
    var edit by remember { mutableStateOf<Card?>(null) }
    var busy by remember { mutableStateOf<Long?>(null) }
    val ai = remember { Ai.configured() }
    val list = hard ?: return@GrowPage

    fun run(c: Card, done: String, job: suspend () -> Unit) {
        busy = c.id
        scope.launch {
            try { job(); Toast.makeText(ctx, done, Toast.LENGTH_SHORT).show() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { Toast.makeText(ctx, "That did not work: ${e.message?.lineSequence()?.firstOrNull()?.take(80)}", Toast.LENGTH_LONG).show() }
            busy = null
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(
                if (list.isEmpty()) "No hard cards" else if (list.size == 1) "1 card you keep forgetting" else "${list.size} cards you keep forgetting",
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                if (list.isEmpty()) "A card comes here when you forget it ${Hard.LAPSES} times. Then more reviews do not help much, but a better card does."
                else "More reviews do not help these cards much. Make them shorter, split them, or add a memory hook. A changed card starts again as a new card.",
                color = extra.muted, modifier = Modifier.padding(top = 6.dp),
            )
        }
        list.forEach { c ->
            item(key = c.id) {
                AppCard(Modifier.fillMaxWidth()) {
                    Forgot(c.lapses)
                    Spacer(Modifier.height(10.dp))
                    Text(c.front, style = MaterialTheme.typography.titleMedium)
                    Text(Hard.answer(c), style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                    if (c.explain.isNotBlank()) Text(c.explain, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp), maxLines = 3)
                    Spacer(Modifier.height(6.dp))
                    if (busy == c.id) Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("The AI is working", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    } else FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { edit = c }) { Text("Change") }
                        if (ai) TextButton(onClick = { run(c, "Split into smaller cards") { Hard.split(c) } }) { Text("Split") }
                        if (ai) TextButton(onClick = { run(c, "Memory hook added") { Hard.hook(c) } }) { Text("Memory hook") }
                        TextButton(onClick = { scope.launch { Hard.pause(c) } }) { Text("Pause", color = extra.muted) }
                    }
                }
            }
        }
        if (list.isNotEmpty() && !ai) item {
            Text("Add an AI key in Settings, then the app can split cards and find memory hooks for you.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        if (paused.isNotEmpty()) item {
            SectionTitle("Paused")
            Group {
                paused.take(20).forEachIndexed { i, c ->
                    if (i > 0) GroupLine(16.dp)
                    LineRow(null, c.front, Hard.answer(c), faded = true, end = { TextButton(onClick = { scope.launch { Hard.pause(c, false) } }) { Text("Bring back") } })
                }
            }
        }
    }
    edit?.let { c -> EditCard(c, onClose = { edit = null }) { f, b -> scope.launch { Hard.save(c, f, b) }; edit = null } }
}

/** A dot for each time that you forgot the card. */
@Composable
private fun Forgot(n: Int) = Row(Modifier.semantics { contentDescription = "Forgotten $n times" }, verticalAlignment = Alignment.CenterVertically) {
    repeat(n.coerceAtMost(8)) { Box(Modifier.padding(end = 4.dp).size(8.dp).clip(CircleShape).background(tone.Rose)) }
    Spacer(Modifier.width(4.dp))
    Text("Forgotten $n times", style = MaterialTheme.typography.labelMedium, color = tone.Rose)
}

@Composable
private fun EditCard(c: Card, onClose: () -> Unit, onSave: (String, String) -> Unit) {
    var front by remember { mutableStateOf(c.front) }
    var back by remember { mutableStateOf(Hard.answer(c)) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Change the card") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Ask for one thing only. A short answer is easier to remember.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(front, { front = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Question") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(back, { back = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Answer") })
                if (c.kind == com.lockedin.morning.data.CardKind.MCQ) Text("The card becomes a flashcard.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(enabled = front.isNotBlank() && back.isNotBlank(), onClick = { onSave(front, back) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
