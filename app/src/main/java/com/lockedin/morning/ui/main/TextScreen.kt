package com.lockedin.morning.ui.main

import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.semantics
import com.lockedin.morning.ui.theme.tone
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.learn.Texts
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

/** The texts that you learn by heart. */
@Composable
fun TextsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) = GrowPage("Learn by heart", onBack) { pad ->
    val all = watch { Texts.all() }
    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("First you read it. Then words go away, a few more each time, until you say it all from memory.", color = extra.muted)
            Spacer(Modifier.height(14.dp))
            Fading()
            Spacer(Modifier.height(14.dp))
            BigButton("Add a text") { onOpen("newtext") }
            Spacer(Modifier.height(8.dp))
        }
        items(all.sortedBy { it.learned.isNotEmpty() }, key = { it.id }) { t ->
            AppCard(Modifier.fillMaxWidth(), onClick = { onOpen("text/${t.id}") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(t.fraction, Modifier.size(48.dp), color = tone.Mint, stroke = 5.dp) { com.lockedin.morning.ui.theme.Pic(if (t.learned.isNotEmpty()) "✅" else "🧠", 20.dp, tint = tone.Mint) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (t.learned.isNotEmpty()) "Learned. It comes back in Review." else "Step ${t.step + 1} of ${t.steps.size}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
            }
        }
    }
}

/** How it works, in a picture: one line, four times, with more words gone each time. */
@Composable
private fun Fading() {
    val words = "The Lord is my shepherd; I shall not want.".split(" ")
    val hide = listOf(emptySet(), setOf(2, 5), setOf(1, 2, 4, 5, 7), words.indices.toSet())
    val ink = MaterialTheme.colorScheme.onSurface; val gone = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val style = MaterialTheme.typography.bodyMedium
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    com.lockedin.morning.ui.theme.AppCard(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(116.dp).semantics { contentDescription = "Example: each time, more words of the line are hidden." }) {
            val row = size.height / 4; val gap = 5.dp.toPx()
            hide.forEachIndexed { r, h ->
                var x = 0f
                val y = r * row
                words.forEachIndexed { i, w ->
                    val t = measure.measure(w, style.copy(color = ink))
                    if (x + t.size.width > size.width) return@forEachIndexed
                    if (i in h) {
                        // On the last step the first letter stays, as a small help.
                        val first = if (r == 3) measure.measure(w.take(1), style.copy(color = ink.copy(alpha = 0.6f))) else null
                        if (first != null) drawText(first, topLeft = androidx.compose.ui.geometry.Offset(x, y + (row - first.size.height) / 2))
                        val from = x + (first?.size?.width?.plus(2.dp.toPx()) ?: 0f)
                        drawRoundRect(gone, androidx.compose.ui.geometry.Offset(from, y + row / 2 - 4.dp.toPx()),
                            androidx.compose.ui.geometry.Size((x + t.size.width - from).coerceAtLeast(5.dp.toPx()), 8.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                    } else drawText(t, topLeft = androidx.compose.ui.geometry.Offset(x, y + (row - t.size.height) / 2))
                    x += t.size.width + gap
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewTextScreen(onBack: () -> Unit, onDone: (String) -> Unit) = GrowPage("Add a text", onBack) { pad ->
    var title by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    val have = watch { Texts.all().map { it.title }.toSet() }
    Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        SectionTitle("Your own")
        OutlinedTextField(title, { title = it.replace("\n", "").take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name, for example Newton’s first law") })
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(text, { text = it.take(Texts.MAX_CHARS) }, Modifier.fillMaxWidth(), minLines = 4, label = { Text("The text") },
            supportingText = { Text("${text.length} of ${Texts.MAX_CHARS} letters. A long text is divided into parts.") })
        Spacer(Modifier.height(10.dp))
        BigButton("Start", enabled = title.isNotBlank() && Texts.words(text).size >= 3) { onDone(Texts.add(title, text).id) }
        SectionTitle("Or a Bible verse", Modifier.padding(top = 18.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Texts.VERSES.filter { it.first !in have }.forEach { (t, v) -> SelectChip(t, title == t && text == v) { title = t; text = v } }
        }
        Text("World English Bible. It has no copyright. You can also paste your own translation.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 10.dp, bottom = 24.dp))
    }
}

/** One text, step by step. */
@Composable
fun TextScreen(id: String, onBack: () -> Unit) {
    val t = watch { Texts.byId(id) }
    var again by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    // The result of the last step stays on the screen, also after the text is marked as learned.
    val saying = remember { t != null && t.learned.isEmpty() }
    GrowPage(t?.title ?: "Learn by heart", onBack) { pad ->
        if (t == null) return@GrowPage
        val step = t.steps[t.step.coerceIn(0, t.steps.lastIndex)]
        val part = if (step.part < 0) t.text else t.parts[step.part]
        Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (t.learned.isNotEmpty() && !again && !saying) {
                AppCard(Modifier.fillMaxWidth(), color = tone.Mint.copy(alpha = 0.14f)) {
                    Text("You know it by heart", style = MaterialTheme.typography.titleLarge, color = tone.Mint)
                    Text("It comes back in Review just before you would forget it.", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(16.dp))
                Text(t.text, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(20.dp))
                BigButton("Say it again") { Texts.setStep(id, t.steps.lastIndex); again = true }
                Spacer(Modifier.height(10.dp))
                GhostButton("Learn it again from the start") { Texts.setStep(id, 0); again = true }
            } else {
                Bar((t.step + 1) / t.steps.size.toFloat(), color = tone.Mint)
                Text("Step ${t.step + 1} of ${t.steps.size}" + if (step.part >= 0) ", part ${step.part + 1} of ${t.parts.size}" else if (t.parts.size > 1) ", the whole text" else "",
                    style = MaterialTheme.typography.labelMedium, color = extra.muted, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
                if (step.show == Texts.Show.NONE) Say(t, onFail = { Texts.setStep(id, t.step - 1) }, onBack = onBack, onAgain = { again = false })
                else {
                    Text(when (step.show) {
                        Texts.Show.READ -> "Read it out loud, two or three times."
                        Texts.Show.LETTERS -> "Say it out loud. You see only the first letters."
                        else -> "Say it out loud, with the words that are gone."
                    }, style = MaterialTheme.typography.titleMedium)
                    if (step.show != Texts.Show.READ) Text("Tap a gap to see the word.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    Spacer(Modifier.height(18.dp))
                    Words(part, step.show)
                    Spacer(Modifier.height(26.dp))
                    BigButton(if (step.show == Texts.Show.READ) "Next" else "I said it right") { Texts.setStep(id, t.step + 1) }
                    if (t.step > 0) { Spacer(Modifier.height(10.dp)); GhostButton("One step back", color = extra.muted) { Texts.setStep(id, t.step - 1) } }
                }
            }
            Spacer(Modifier.height(30.dp))
            GhostButton(if (sure) "Tap again to delete" else "Delete this text", color = tone.Rose) { if (sure) { Texts.remove(id); onBack() } else sure = true }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** The words, with gaps. A gap is as wide as its word. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Words(text: String, show: Texts.Show) {
    val words = remember(text) { Texts.words(text) }
    val gone = remember(text, show) { Texts.hidden(words, show) }
    var open by remember(text, show) { mutableStateOf(emptySet<Int>()) }
    val style = MaterialTheme.typography.headlineSmall
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        words.forEachIndexed { i, w ->
            if (!gone[i]) Text(w, style = style)
            else if (i in open) Text(w, style = style, color = tone.Gold)
            else {
                val first = if (show == Texts.Show.LETTERS) w.indexOfFirst { it.isLetterOrDigit() } + 1 else 0
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable { open = open + i }.padding(horizontal = 4.dp)
                    .clearAndSetSemantics { contentDescription = if (first > 0) "Gap, starts with ${w.take(first)}" else "Gap" }) {
                    Text(buildAnnotatedString { append(w.take(first)); withStyle(SpanStyle(color = Color.Transparent)) { append(w.drop(first)) } }, style = style)
                }
            }
        }
    }
}

/** The last step: say or write all of it, and the app checks the words. */
@Composable
private fun Say(t: Texts.Text, onFail: () -> Unit, onBack: () -> Unit, onAgain: () -> Unit) {
    var said by rememberSaveable(t.id) { mutableStateOf("") }
    var ok by remember { mutableStateOf<List<Boolean>?>(null) }
    var xp by remember { mutableStateOf(0) }
    val r = ok
    if (r == null) {
        Text("Now all of it, from memory", style = MaterialTheme.typography.titleMedium)
        Text("Tap the microphone and say it, or type it.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(said, { said = it.take(Texts.MAX_CHARS * 2) }, Modifier.fillMaxWidth(), minLines = 6, shape = RoundedCornerShape(18.dp),
            placeholder = { Text("“${t.title}” says…") }, trailingIcon = { MicButton { said = "$said $it".trim() } })
        Spacer(Modifier.height(16.dp))
        BigButton("Check", enabled = said.isNotBlank()) {
            val c = Texts.check(t.text, said)
            ok = c
            if (Texts.percent(c) >= Texts.PASS) App.scope.launch { xp = Texts.learned(t.id) }
        }
        Spacer(Modifier.height(10.dp))
        GhostButton("One step back", color = extra.muted, onClick = onFail)
        return
    }
    val percent = Texts.percent(r)
    val pass = percent >= Texts.PASS
    Text(if (pass) "You know it: $percent%" else "Almost: $percent%", style = MaterialTheme.typography.headlineSmall, color = if (pass) tone.Mint else tone.Gold)
    Text(if (pass) (if (xp > 0) "+$xp XP. " else "") + "It comes back in Review, so you do not forget it." else "You need ${Texts.PASS}%. The red words were not there, or not in the right place.",
        style = MaterialTheme.typography.bodyMedium, color = extra.muted)
    Spacer(Modifier.height(14.dp))
    val words = Texts.words(t.text)
    Text(buildAnnotatedString {
        words.forEachIndexed { i, w -> if (i > 0) append(" "); if (r[i]) append(w) else withStyle(SpanStyle(color = tone.Rose, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)) { append(w) } }
    }, style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(20.dp))
    if (pass) BigButton("Done", color = tone.Mint) { onAgain(); onBack() }
    else {
        BigButton("Try again") { said = ""; ok = null }
        Spacer(Modifier.height(10.dp))
        GhostButton("One step back", color = extra.muted, onClick = onFail)
    }
}
