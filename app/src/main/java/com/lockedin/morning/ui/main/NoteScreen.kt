package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.learn.Lessons
import com.lockedin.morning.learn.Notes
import com.lockedin.morning.ui.lock.OptionRow
import com.lockedin.morning.ui.lock.OptionState
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.launch

/** Make a lesson from your own material: paste text or a link, or pick a PDF. */
@Composable
fun NoteScreen(onBack: () -> Unit, onDone: (String) -> Unit) = GrowPage("From your notes", onBack) { pad ->
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("Your notes") }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val shared by Notes.shared.collectAsState()
    val sharedError by Notes.sharedError.collectAsState()
    fun take(d: Notes.Draft) { title = d.title; text = d.text; from = d.from; error = null }
    LaunchedEffect(shared) { shared?.let { take(it); Notes.shared.value = null } }
    LaunchedEffect(sharedError) { sharedError?.let { error = it; Notes.sharedError.value = null } }

    fun run(label: String, f: suspend () -> Unit) {
        if (busy != null) return
        busy = label; error = null
        scope.launch {
            try { f() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Something went wrong" }
            busy = null
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run("Reading the PDF…") { take(Notes.fromPdf(ctx, uri)) }
    }
    val link = Notes.linkIn(text)
    Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("Turn your own material into a quiz and flashcards. Paste text or a link, or pick a PDF. You can also share a page or a PDF to Locked In from another app.",
            style = MaterialTheme.typography.bodyMedium, color = extra.muted)
        Spacer(Modifier.height(14.dp))
        GhostButton("📄 Pick a PDF") { pdf.launch(arrayOf("application/pdf")) }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Title (optional)") }, singleLine = true, shape = RoundedCornerShape(14.dp))
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(text, { text = it.take(Notes.MAX_CHARS) }, Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 320.dp),
            label = { Text("Text or a link") }, shape = RoundedCornerShape(14.dp))
        Text(when {
            link != null -> "A link. The app opens the page and reads the text."
            text.isBlank() -> ""
            text.length < Notes.MIN_CHARS -> "${text.length} of at least ${Notes.MIN_CHARS} characters"
            else -> "${text.split(Regex("\\s+")).size} words, about ${Notes.questions(text)} questions"
        }, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
        error?.let { Text(it, color = tone.Rose, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp)) }
        Spacer(Modifier.height(14.dp))
        BigButton(busy ?: if (link != null) "Read the page" else "Make my lesson", enabled = busy == null && (link != null || text.length >= Notes.MIN_CHARS)) {
            if (link != null) run("Reading the page…") { take(Notes.fromLink(link)) }
            else run("Writing your lesson…") { onDone(Notes.make(Notes.Draft(title, text, from))) }
        }
        Text(if (Ai.configured()) "The text goes to your AI (${Ai.providerNames().first()}) to write the lesson. Do not use private documents."
            else "With no AI key, you get a simple fill-in-the-blank quiz, and the text stays on this phone. For better questions, add a free key in Settings → Daily lesson, or get Pro.",
            style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}

/** The quiz of a saved lesson, again or for the first time. It never locks the phone. */
@Composable
fun QuizScreen(id: String, onBack: () -> Unit) = GrowPage("Quiz", onBack) { pad ->
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var round by remember { mutableIntStateOf(0) }
    val qs = remember(id, round) {
        Lessons.loadPack(id)?.questions?.shuffled()?.map { q -> val i = q.options.indices.shuffled(); q.copy(options = i.map { q.options[it] }, answer = i.indexOf(q.answer)) } ?: emptyList()
    }
    var index by remember(round) { mutableIntStateOf(0) }
    var picked by remember(round, index) { mutableIntStateOf(-1) }
    var right by remember(round) { mutableIntStateOf(0) }
    var xp by remember(round) { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        if (qs.isEmpty()) { Text("The quiz of this lesson is gone.", color = extra.muted); return@Column }
        if (index >= qs.size) {
            com.lockedin.morning.ui.theme.Medal(if (right == qs.size) "🎉" else "🔁", tint = if (right == qs.size) tone.Mint else tone.Gold)
            Text("$right of ${qs.size} right", style = MaterialTheme.typography.headlineMedium)
            Text(xp?.takeIf { it > 0 }?.let { "+$it XP. The cards are in Review now." } ?: "The cards come back in Review.", color = extra.muted, modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
            BigButton("Done", onClick = onBack)
            Spacer(Modifier.height(10.dp))
            GhostButton("Try again") { round++ }
            return@Column
        }
        val q = qs[index]
        Bar(index / qs.size.toFloat(), Modifier.fillMaxWidth(), color = tone.Mint)
        Spacer(Modifier.height(18.dp))
        Text(q.q, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        q.options.forEachIndexed { i, o ->
            OptionRow(o, when { picked < 0 -> OptionState.Idle; i == q.answer -> OptionState.Right; i == picked -> OptionState.Wrong; else -> OptionState.Faded }) {
                if (picked < 0) { picked = i; if (i == q.answer) { right++; Haptics.tick(ctx) } }
            }
        }
        if (picked >= 0) {
            if (q.explain.isNotBlank()) Text(q.explain, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(extra.card).padding(14.dp))
            BigButton(if (index == qs.lastIndex) "See result" else "Next") {
                if (index == qs.lastIndex) { val r = right; App.scope.launch { val x = Notes.quizDone(id, r, qs.size); scope.launch { xp = x } } }
                index++
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}
