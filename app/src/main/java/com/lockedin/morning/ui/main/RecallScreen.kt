package com.lockedin.morning.ui.main

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.learn.Recall
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.launch

/** For a session from the list on the Study page. */
@Composable
fun RecallScreen(t: Long, onBack: () -> Unit) = GrowPage("What you learned", onBack) { pad ->
    val row by produceState<StudySession?>(null, t) { value = App.db.study().at(t) }
    row?.let { RecallForm(it, Modifier.padding(pad).imePadding(), onBack) }
}

/** First you write what you learned. Then you check the cards, and then you save them. */
@Composable
fun RecallForm(row: StudySession, modifier: Modifier = Modifier, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(Recall.drafts[row.t] ?: "") }
    var cards by remember { mutableStateOf<List<Recall.QA>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    fun write(t: String) { text = t.take(Recall.MAX_CHARS); Recall.drafts[row.t] = text }
    LaunchedEffect(cards == null) { scroll.scrollTo(0) }

    Column(modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp)) {
        val list = cards
        Spacer(Modifier.height(12.dp))
        if (list == null) {
            Text("What did you learn?", style = MaterialTheme.typography.headlineMedium)
            Text("${row.subject}. Close the book. Write 1 to 3 things that you remember.", color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(text, ::write, Modifier.fillMaxWidth(), enabled = !busy, minLines = 6, shape = RoundedCornerShape(18.dp),
                placeholder = { Text("One idea in each sentence") }, trailingIcon = { MicButton { write("$text $it".trim()) } })
            Text(if (Ai.configured()) "Your text goes to your AI, and it writes the cards. You can change them before you save." else "The app makes a simple card from each sentence. You can change them before you save.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Text("Making your cards…")
            } else {
                BigButton("Make flashcards", enabled = text.count { it.isLetter() } >= 10) {
                    busy = true
                    scope.launch {
                        val m = Recall.cards(row.subject, text)
                        cards = m.cards.ifEmpty { listOf(Recall.QA("", "")) }; error = m.error; busy = false
                    }
                }
                Spacer(Modifier.height(10.dp))
                GhostButton("Not now", color = extra.muted, onClick = onClose)
            }
        } else {
            CheckCards(list, error, { cards = it }) { good ->
                // The save also finishes when a lock closes this screen.
                App.scope.launch { Recall.save(row, text, good) }
                Toast.makeText(ctx, "Saved · +${Recall.XP} XP. Your cards are in Review.", Toast.LENGTH_LONG).show()
                onClose()
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** You correct the cards before they are saved. [onChange] with null = back to the text. */
@Composable
fun CheckCards(list: List<Recall.QA>, error: String?, onChange: (List<Recall.QA>?) -> Unit, onSave: (List<Recall.QA>) -> Unit) {
    BackHandler { onChange(null) }
    val good = list.filter { it.front.isNotBlank() && it.back.isNotBlank() }
    Text("Check your cards", style = MaterialTheme.typography.headlineMedium)
    Text("Correct them if you need to. They come back in Review just before you forget them.", color = extra.muted, modifier = Modifier.padding(top = 6.dp))
    error?.let { Text("The AI did not write the cards ($it). The app made simple ones.", style = MaterialTheme.typography.bodySmall, color = Brand.Gold, modifier = Modifier.padding(top = 8.dp)) }
    Spacer(Modifier.height(14.dp))
    list.forEachIndexed { i, c ->
        fun edit(n: Recall.QA) { onChange(list.toMutableList().also { it[i] = n }) }
        AppCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CARD ${i + 1}", style = MaterialTheme.typography.labelSmall, color = extra.muted, modifier = Modifier.weight(1f))
                IconButton(onClick = { onChange(list.filterIndexed { k, _ -> k != i }) }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "Remove card ${i + 1}", tint = extra.muted) }
            }
            OutlinedTextField(c.front, { edit(c.copy(front = it.take(400))) }, Modifier.fillMaxWidth(), label = { Text("Question") })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(c.back, { edit(c.copy(back = it.take(400))) }, Modifier.fillMaxWidth(), label = { Text("Answer") })
        }
    }
    if (list.size < Recall.MAX_CARDS) GhostButton("+ Add a card") { onChange(list + Recall.QA("", "")) }
    Spacer(Modifier.height(12.dp))
    var saved by remember { mutableStateOf(false) }
    BigButton(if (good.size == 1) "Save 1 card" else "Save ${good.size} cards", enabled = good.isNotEmpty() && !saved) { saved = true; onSave(good) }
}
