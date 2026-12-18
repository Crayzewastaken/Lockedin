package com.lockedin.morning.ui.main

import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Card
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Fsrs
import com.lockedin.morning.learn.Hard
import com.lockedin.morning.learn.Mine
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import kotlinx.coroutines.launch

private enum class Show(val label: String) { ALL("All"), DUE("Due"), WEAK("Weak"), NEW("New"), HARD("Hard"), PAUSED("Paused") }

/** How strong a memory is, for the colour and the summary bar. */
private fun band(r: Double?): Int = when { r == null -> 3; r >= 0.9 -> 0; r >= 0.7 -> 1; else -> 2 }

@Composable
private fun bandColor(b: Int) = when (b) { 0 -> tone.Mint; 1 -> tone.Gold; 2 -> tone.Rose; else -> extra.muted }

/** Every card in one list: search, filter, change, pause or delete. */
@Composable
fun CardsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) = GrowPage("All cards", onBack) { pad ->
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by remember { App.db.cards().watchAll() }.collectAsState(null)
    var q by rememberSaveable { mutableStateOf("") }
    var show by rememberSaveable { mutableStateOf(Show.ALL) }
    var open by remember { mutableStateOf<Card?>(null) }
    val list = all ?: return@GrowPage
    val now = remember(list) { Time.now() }
    val strength = remember(list) { list.associate { it.id to Mine.strength(it, now) } }
    val active = list.filter { !it.suspended }

    fun keep(c: Card) = when (show) {
        Show.ALL -> !c.suspended
        Show.DUE -> !c.suspended && c.state != Fsrs.NEW && c.due <= now
        Show.WEAK -> !c.suspended && band(strength[c.id]) == 2
        Show.NEW -> !c.suspended && c.state == Fsrs.NEW
        Show.HARD -> Hard.isHard(c)
        Show.PAUSED -> c.suspended
    }
    val words = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val shown = remember(list, q, show) {
        list.filter { c -> keep(c) && words.all { w -> c.front.lowercase().contains(w) || Hard.answer(c).lowercase().contains(w) } }
            .sortedWith(compareBy<Card> { if (show == Show.WEAK || show == Show.ALL) strength[it.id] ?: 2.0 else 0.0 }.thenBy { it.due })
    }

    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${active.size}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                Text(if (active.size == 1) "  card" else "  cards", style = MaterialTheme.typography.titleMedium, color = extra.muted, modifier = Modifier.padding(bottom = 10.dp))
            }
            Mix(active.map { band(strength[it.id]) })
            Spacer(Modifier.height(14.dp))
            BigButton("Write a new card") { onOpen("newcard") }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(q, { q = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Search the cards") }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Show.entries.forEach { s -> SelectChip(s.label, show == s) { show = s } }
            }
        }
        if (shown.isEmpty()) item {
            Text(
                when {
                    list.isEmpty() -> "No cards yet. Finish a lesson, write what you learned after a study session, or write a card here."
                    words.isNotEmpty() -> "No card has these words."
                    else -> "No cards here."
                },
                color = extra.muted, modifier = Modifier.padding(top = 12.dp),
            )
        }
        items(shown.take(400), key = { it.id }) { c -> CardRow(c, strength[c.id], now) { open = c } }
        if (shown.isNotEmpty()) item {
            TextButton(onClick = { shareList(ctx, "My cards", shown) }) {
                Text(if (shown.size == 1) "Share this card as a list" else "Share these ${shown.size} cards as a list")
            }
        }
        if (shown.size > 400) item { Text("Only the first 400 are shown. Search to find the others.", style = MaterialTheme.typography.bodySmall, color = extra.muted) }
    }

    open?.let { c ->
        CardSheet(c, onClose = { open = null },
            onSave = { f, b -> scope.launch { Mine.edit(c, f, b) }; open = null },
            onPause = { scope.launch { Hard.pause(c, !c.suspended) }; open = null },
            onDelete = { scope.launch { Mine.delete(c); Toast.makeText(ctx, "Card deleted", Toast.LENGTH_SHORT).show() }; open = null })
    }
}

/** One bar for all cards: strong, so-so, weak and new, in proportion. */
@Composable
private fun Mix(bands: List<Int>) {
    if (bands.isEmpty()) return
    val n = IntArray(4).also { a -> bands.forEach { a[it]++ } }
    val colors = (0..3).map { bandColor(it) }
    val names = listOf("strong", "so-so", "weak", "new")
    val say = (0..3).filter { n[it] > 0 }.joinToString(", ") { "${n[it]} ${names[it]}" }
    Canvas(Modifier.fillMaxWidth().height(14.dp).padding(top = 4.dp).semantics { contentDescription = say }) {
        val gap = 3.dp.toPx()
        val used = (0..3).filter { n[it] > 0 }
        val room = size.width - gap * (used.size - 1)
        var x = 0f
        used.forEach { i ->
            val w = room * n[i] / bands.size
            drawRoundRect(colors[i], Offset(x, 0f), Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            x += w + gap
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        (0..3).filter { n[it] > 0 }.forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(colors[i]))
                Text(" ${n[i]} ${names[i]}", style = MaterialTheme.typography.labelMedium, color = extra.muted)
            }
        }
    }
}

@Composable
private fun CardRow(c: Card, r: Double?, now: Long, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.front, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (c.suspended) TextDecoration.LineThrough else null)
                Text(Hard.answer(c), style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                Text(
                    when {
                        c.suspended -> "Paused"
                        c.state == Fsrs.NEW -> "New. Comes in a review soon"
                        c.due <= now -> "Due now"
                        else -> "Comes back in " + Fsrs.label((c.due - now) / 86_400_000.0)
                    },
                    style = MaterialTheme.typography.labelSmall, color = if (!c.suspended && c.state != Fsrs.NEW && c.due <= now) MaterialTheme.colorScheme.primary else extra.muted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Strength(r, c.state == Fsrs.NEW)
        }
    }
}

/** An arc that is as full as the chance that you know the card now. */
@Composable
private fun Strength(r: Double?, new: Boolean) {
    val col = bandColor(band(r))
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.size(44.dp).semantics { contentDescription = if (r == null) "New card" else "${(r * 100).toInt()}% sure" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val st = 4.dp.toPx()
            val inset = st / 2
            val arc = Size(size.width - st, size.height - st)
            drawArc(track, 135f, 270f, false, Offset(inset, inset), arc, style = Stroke(st, cap = StrokeCap.Round))
            if (r != null) drawArc(col, 135f, (270f * r.toFloat()).coerceAtLeast(4f), false, Offset(inset, inset), arc, style = Stroke(st, cap = StrokeCap.Round))
        }
        Text(if (new || r == null) "new" else "${(r * 100).toInt()}", style = MaterialTheme.typography.labelSmall, color = if (r == null) extra.muted else col)
    }
}

@Composable
private fun CardSheet(c: Card, onClose: () -> Unit, onSave: (String, String) -> Unit, onPause: () -> Unit, onDelete: () -> Unit) {
    var front by remember { mutableStateOf(c.front) }
    var back by remember { mutableStateOf(Hard.answer(c)) }
    var sure by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Change the card") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("A fix to the text keeps what you remember. The card comes back on the same day.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(front, { front = it.take(Mine.MAX) }, Modifier.fillMaxWidth(), label = { Text("Question") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(back, { back = it.take(Mine.MAX) }, Modifier.fillMaxWidth(), label = { Text("Answer") })
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onPause) { Text(if (c.suspended) "Bring back" else "Pause") }
                    TextButton(onClick = { if (sure) onDelete() else sure = true }) { Text(if (sure) "Tap again to delete" else "Delete", color = tone.Rose) }
                }
            }
        },
        confirmButton = { TextButton(enabled = front.isNotBlank() && back.isNotBlank(), onClick = { onSave(front, back) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

// ------------------------------------------------------------------ write a card

/** Write a card yourself: a question and an answer, or a sentence with gaps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewCardScreen(onBack: () -> Unit) = GrowPage("New card", onBack) { pad ->
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // 0: a question and an answer, 1: gaps in a sentence, 2: a list, one card on each line.
    var mode by rememberSaveable { mutableStateOf(0) }
    var list by rememberSaveable { mutableStateOf("") }
    var both by rememberSaveable { mutableStateOf(false) }
    var front by rememberSaveable { mutableStateOf("") }
    var back by rememberSaveable { mutableStateOf("") }
    var sentence by rememberSaveable { mutableStateOf("") }
    var hidden by remember { mutableStateOf(setOf<Int>()) }
    val exams = remember { Exams.coming() }
    var examId by rememberSaveable { mutableStateOf(exams.firstOrNull()?.id ?: "") }
    val words = remember(sentence) { Mine.words(sentence) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val done = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done)
    val hide = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() })
    androidx.compose.runtime.LaunchedEffect(Unit) {
        // A list from someone else: not for one of your exams unless you pick it.
        Mine.incoming.value?.let { list = it.take(20_000); mode = 2; examId = ""; Mine.incoming.value = null }
    }
    val parsed = remember(list) { Mine.parseList(list) }
    val base = when (mode) {
        1 -> Mine.gaps(sentence, hidden)
        2 -> parsed.cards
        else -> listOf(Mine.QA(front, back)).filter { it.front.isNotBlank() && it.back.isNotBlank() }
    }
    val made = if (both && mode != 1) Mine.both(base) else base

    fun save() {
        val exam = exams.firstOrNull { it.id == examId }
        scope.launch {
            val n = Mine.add(exam, made)
            Toast.makeText(ctx, if (n == 1) "Card saved. It comes in your next review." else "$n cards saved. They come in your next review.", Toast.LENGTH_SHORT).show()
            front = ""; back = ""; sentence = ""; hidden = emptySet(); list = ""
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("Question and answer", mode == 0) { mode = 0 }
            SelectChip("Gaps in a sentence", mode == 1) { mode = 1 }
            SelectChip("A list", mode == 2) { mode = 2 }
        }
        Spacer(Modifier.height(16.dp))
        if (mode == 2) {
            OutlinedTextField(list, { list = it.take(20_000) }, Modifier.fillMaxWidth(), label = { Text("One card on each line") },
                placeholder = { Text("der Hund - the dog\nH2O; water") }, minLines = 6, maxLines = 14, shape = RoundedCornerShape(16.dp))
            Text(
                when {
                    list.isBlank() -> "Paste a list from your notes or a word list. Put the question, then a dash, a semicolon, an equals sign or a tab, then the answer."
                    parsed.skipped > 0 -> "${parsed.cards.size} cards. ${parsed.skipped} ${if (parsed.skipped == 1) "line has" else "lines have"} no answer, so ${if (parsed.skipped == 1) "it is" else "they are"} not used."
                    else -> "${parsed.cards.size} ${if (parsed.cards.size == 1) "card" else "cards"}."
                },
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp),
            )
            parsed.cards.take(3).forEach { m ->
                AppCard(Modifier.fillMaxWidth().padding(top = 8.dp), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(m.front, style = MaterialTheme.typography.titleSmall)
                    Text(m.back, style = MaterialTheme.typography.bodyMedium, color = tone.Gold, modifier = Modifier.padding(top = 2.dp))
                }
            }
        } else if (mode == 0) {
            OutlinedTextField(front, { front = it.take(Mine.MAX) }, Modifier.fillMaxWidth(), label = { Text("Question") }, minLines = 2, shape = RoundedCornerShape(16.dp))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(back, { back = it.take(Mine.MAX) }, Modifier.fillMaxWidth(), label = { Text("Answer") }, minLines = 2, shape = RoundedCornerShape(16.dp),
                keyboardOptions = done, keyboardActions = hide)
            Text("Ask for one thing only. A short answer is easier to remember, and you can type it in a review.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
        } else {
            OutlinedTextField(sentence, { sentence = it.take(Mine.MAX); hidden = emptySet() }, Modifier.fillMaxWidth(), label = { Text("A sentence from your notes") },
                minLines = 2, shape = RoundedCornerShape(16.dp), keyboardOptions = done, keyboardActions = hide)
            if (words.isNotEmpty()) {
                Text("Tap the words to hide. Each hidden word makes one card.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    words.forEachIndexed { i, w ->
                        val on = i in hidden
                        val can = Mine.canHide(w)
                        Box(
                            Modifier.clip(RoundedCornerShape(10.dp))
                                .background(if (on) tone.Gold.copy(alpha = 0.22f) else extra.card)
                                .border(1.5.dp, if (on) tone.Gold else extra.stroke, RoundedCornerShape(10.dp))
                                .clickable(enabled = can) { focus.clearFocus(); hidden = if (on) hidden - i else hidden + i }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) { Text(w, style = MaterialTheme.typography.bodyLarge, color = if (on) tone.Gold else MaterialTheme.colorScheme.onSurface) }
                    }
                }
            } else Text("Paste or type one sentence. Then tap the words that you must remember.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            made.firstOrNull()?.let { m ->
                Spacer(Modifier.height(16.dp))
                Text(if (made.size == 1) "The card" else "The first of ${made.size} cards", style = MaterialTheme.typography.labelLarge, color = extra.muted)
                AppCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(m.front, style = MaterialTheme.typography.titleMedium)
                    Text(m.back, style = MaterialTheme.typography.bodyMedium, color = tone.Gold, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (mode != 1) Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ask both ways", style = MaterialTheme.typography.titleSmall)
                Text("Also a card from the answer to the question. Good for words in another language.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            androidx.compose.material3.Switch(both, { both = it })
        }
        if (exams.isNotEmpty()) {
            Text("For an exam", style = MaterialTheme.typography.labelLarge, color = extra.muted, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                exams.forEach { e -> SelectChip(e.title, examId == e.id) { examId = e.id } }
                SelectChip("No exam", examId == "") { examId = "" }
            }
        }
        Spacer(Modifier.height(24.dp))
        BigButton(when { made.size > 1 -> "Save ${made.size} cards"; else -> "Save the card" }, enabled = made.isNotEmpty()) { save() }
        Spacer(Modifier.height(8.dp))
        GhostButton("Done", Modifier.fillMaxWidth()) { onBack() }
    }
}

/** Sends cards as text. A friend can paste them into New card, A list. */
internal fun shareList(ctx: android.content.Context, title: String, cards: List<Card>) {
    val text = Mine.asList(cards)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_SUBJECT, title).putExtra(android.content.Intent.EXTRA_TEXT, text)
    ctx.startActivity(android.content.Intent.createChooser(send, "Share the cards")
        // Not back into this app: its share target makes a lesson from text.
        .putExtra(android.content.Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(ctx, MainActivity::class.java))))
}
