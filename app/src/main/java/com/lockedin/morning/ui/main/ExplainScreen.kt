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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lockedin.morning.learn.Explain
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.More
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import kotlinx.coroutines.launch

/** Choose a topic, explain it with no notes, and see which points you left out. [first] = the id of a topic, or empty. */
@Composable
fun ExplainScreen(first: String, onBack: () -> Unit, onReview: () -> Unit) {
    val topics by produceState<List<Explain.Topic>?>(null) { value = Explain.topics() }
    var id by rememberSaveable { mutableStateOf(first) }
    val t = topics?.firstOrNull { it.id == id }
    val leave = { if (t != null && first.isEmpty()) id = "" else onBack() }
    BackHandler(enabled = t != null && first.isEmpty()) { leave() }
    GrowPage("Explain it back", leave) { pad ->
        val l = topics
        if (l == null) return@GrowPage
        if (t != null) Talk(t, Modifier.padding(pad), leave, onReview)
        else LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("If you can explain it, you know it. Choose a topic and explain it as if to a friend, with no notes.", color = extra.muted)
                SectionTitle(if (l.isEmpty()) "No topics yet" else "Choose a topic", Modifier.padding(top = 8.dp))
                if (l.isEmpty()) Text("A topic needs ${Explain.MIN_CARDS} cards. Finish a lesson, or write what you learned after a study session.")
                else Group {
                    l.take(40).forEachIndexed { i, x ->
                        if (i > 0) GroupLine(16.dp)
                        LineRow(null, x.title, "${minOf(x.cards.size, Explain.MAX_POINTS)} points", onClick = { id = x.id }, end = { More() })
                    }
                }
            }
        }
    }
}

@Composable
private fun Talk(t: Explain.Topic, modifier: Modifier, onBack: () -> Unit, onReview: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(t.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Explain.Result?>(null) }
    var xp by remember { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        val r = result
        Text(t.title, style = MaterialTheme.typography.headlineSmall)
        if (r == null) {
            Text("What is it about? Say all that you remember, in your own words.", color = extra.muted, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            OutlinedTextField(text, { text = it.take(Explain.MAX_CHARS) }, Modifier.fillMaxWidth(), minLines = 8, placeholder = { Text("It is about…") },
                trailingIcon = { MicButton { said -> text = "$text $said".trim().take(Explain.MAX_CHARS) } })
            Spacer(Modifier.height(14.dp))
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Text("Comparing it with your cards…") }
            else BigButton("Compare it with my cards", enabled = text.trim().length >= 20) {
                busy = true
                scope.launch { try { val x = Explain.check(t, text); xp = Explain.finish(t, x); result = x } finally { busy = false } }
            }
            return@Column
        }
        Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Ring(r.percent / 100f, Modifier.size(92.dp), color = if (r.percent >= 70) tone.Mint else tone.Gold, stroke = 9.dp) { Text("${r.hit}/${r.points.size}", style = MaterialTheme.typography.headlineSmall) }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(when { r.hit == r.points.size -> "You said it all"; r.percent >= 70 -> "You know this well"; r.hit == 0 -> "Read it once more, then try again"; else -> "A good start" }, style = MaterialTheme.typography.titleLarge)
                if (xp > 0) Text("+$xp XP", style = MaterialTheme.typography.titleSmall, color = tone.Gold)
            }
        }
        if (r.feedback.isNotEmpty()) Text(r.feedback, modifier = Modifier.padding(bottom = 8.dp))
        r.error?.let { Text("The AI did not answer ($it). The app compared the words.", style = MaterialTheme.typography.bodySmall, color = tone.Gold, modifier = Modifier.padding(bottom = 8.dp)) }
        val (yes, no) = r.points.partition { it.second }
        if (no.isNotEmpty()) {
            SectionTitle("You left out")
            Group { no.forEachIndexed { i, (c, _) -> if (i > 0) GroupLine(); LineRow(Icons.Rounded.Close, c.front, Explain.answer(c), tint = tone.Rose) } }
            Text("These cards are due now. Review them, then explain the topic again.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
        }
        if (yes.isNotEmpty()) {
            SectionTitle("You explained")
            Group { yes.forEachIndexed { i, (c, _) -> if (i > 0) GroupLine(); LineRow(Icons.Rounded.Check, c.front, Explain.answer(c), tint = tone.Mint) } }
        }
        Spacer(Modifier.height(18.dp))
        if (no.isNotEmpty()) BigButton("Review my cards", onClick = onReview) else BigButton("Done", onClick = onBack)
        TextButton(onClick = { result = null; text = "" }, Modifier.align(Alignment.CenterHorizontally)) { Text("Explain it again") }
        Spacer(Modifier.height(20.dp))
    }
}
