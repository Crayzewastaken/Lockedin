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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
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
import com.lockedin.morning.learn.Teach
import com.lockedin.morning.ui.theme.AppCard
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

/**
 * Teach it back (Feynman mode):
 * 1. Explain a topic simply, as if to a 12-year-old.
 * 2. See clarity checks (jargon, sentence length, examples, missing cards) and 3 student questions.
 * 3. Write or speak a simpler second draft and compare your clarity jump.
 */
@Composable
fun TeachScreen(first: String, onBack: () -> Unit, onReview: () -> Unit) {
    val topics by produceState<List<Explain.Topic>?>(null) { value = Explain.topics() }
    var chosenId by rememberSaveable { mutableStateOf(first) }
    var customTitle by rememberSaveable { mutableStateOf("") }
    var customActive by rememberSaveable { mutableStateOf(false) }

    val selected = if (customActive) {
        Explain.Topic("custom:${customTitle.lowercase().trim()}", customTitle.trim(), emptyList())
    } else {
        topics?.firstOrNull { it.id == chosenId }
    }

    val leave: () -> Unit = {
        if (selected != null && first.isEmpty()) {
            chosenId = ""
            customActive = false
        } else {
            onBack()
        }
    }
    BackHandler(enabled = selected != null && first.isEmpty()) { leave() }

    GrowPage("Teach it back", leave) { pad ->
        if (selected != null) {
            Studio(selected, Modifier.padding(pad), leave, onReview)
            return@GrowPage
        }
        val list = topics
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Teach a topic as if to a 12-year-old. Find hard words, answer follow-up questions, then say it simpler.",
                    color = extra.muted,
                )
            }
            item {
                SectionTitle("Any topic", Modifier.padding(top = 6.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        customTitle,
                        { customTitle = it.replace("\n", "").take(60) },
                        Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("What do you want to teach?") },
                        placeholder = { Text("For example Photosynthesis") },
                    )
                    Spacer(Modifier.height(12.dp))
                    BigButton("Start teaching", enabled = customTitle.trim().length >= 2) {
                        customActive = true
                    }
                }
            }
            if (!list.isNullOrEmpty()) item {
                SectionTitle("Or pick from your cards")
                Group {
                    list.take(40).forEachIndexed { i, t ->
                        if (i > 0) GroupLine(16.dp)
                        val best = Teach.best(t.id)
                        val sub = listOfNotNull(
                            "${minOf(t.cards.size, Explain.MAX_POINTS)} points",
                            best?.let { "Best clarity: $it%" },
                        ).joinToString(" · ")
                        LineRow(null, t.title, sub, onClick = { chosenId = t.id }, end = { More() })
                    }
                }
            }
        }
    }
}

@Composable
private fun Studio(topic: Explain.Topic, modifier: Modifier, onDone: () -> Unit, onReview: () -> Unit) {
    val scope = rememberCoroutineScope()
    // step: 0 = Draft 1, 1 = Review + questions, 2 = Draft 2, 3 = Final compare
    var step by rememberSaveable(topic.id) { mutableIntStateOf(0) }
    var draft1 by rememberSaveable(topic.id) { mutableStateOf("") }
    var draft2 by rememberSaveable(topic.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var report1 by remember { mutableStateOf<Teach.Report?>(null) }
    var report2 by remember { mutableStateOf<Teach.Report?>(null) }
    var xp by remember { mutableIntStateOf(0) }

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(topic.title, style = MaterialTheme.typography.headlineSmall)
        StepDots(step)

        when (step) {
            0 -> {
                Text(
                    "Step 1: explain this to a 12-year-old who has never heard of it. Use short sentences, everyday words and one example.",
                    color = extra.muted,
                )
                OutlinedTextField(
                    draft1,
                    { draft1 = it.take(Teach.MAX_CHARS) },
                    Modifier.fillMaxWidth(),
                    minLines = 7,
                    placeholder = { Text("Imagine you are …") },
                    trailingIcon = { MicButton { said -> draft1 = "$draft1 $said".trim().take(Teach.MAX_CHARS) } },
                )
                if (busy) BusyRow("Checking clarity and making questions…")
                else BigButton("Check my explanation", enabled = draft1.trim().length >= Teach.MIN_DRAFT_CHARS) {
                    busy = true
                    scope.launch {
                        try {
                            report1 = Teach.check(topic.title, draft1, topic.cards)
                            step = 1
                        } finally {
                            busy = false
                        }
                    }
                }
            }

            1 -> {
                val r = report1 ?: return@Column
                ClarityHero(r, "First draft")
                CheckGroup(r)
                SectionTitle("A student asks")
                Group {
                    r.questions.forEachIndexed { i, q ->
                        if (i > 0) GroupLine()
                        LineRow(Icons.Rounded.HelpOutline, q, tint = tone.Sky)
                    }
                }
                r.aiError?.let {
                    Text(
                        "The AI did not answer ($it). These questions were built on your phone.",
                        style = MaterialTheme.typography.bodySmall, color = tone.Gold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                BigButton("Teach it again, simpler") {
                    if (draft2.isBlank()) draft2 = draft1
                    step = 2
                }
                GhostButton("Finish here") {
                    scope.launch {
                        xp = Teach.finish(topic.id, topic.title, r)
                        report2 = r
                        step = 3
                    }
                }
            }

            2 -> {
                val r1 = report1 ?: return@Column
                Text("Step 3: answer the questions below in simpler words. Cut jargon and keep sentences short.", color = extra.muted)
                Group {
                    r1.questions.forEachIndexed { i, q ->
                        if (i > 0) GroupLine()
                        LineRow(Icons.Rounded.HelpOutline, q, tint = tone.Sky)
                    }
                }
                OutlinedTextField(
                    draft2,
                    { draft2 = it.take(Teach.MAX_CHARS) },
                    Modifier.fillMaxWidth(),
                    minLines = 7,
                    label = { Text("Simpler version") },
                    trailingIcon = { MicButton { said -> draft2 = "$draft2 $said".trim().take(Teach.MAX_CHARS) } },
                )
                if (busy) BusyRow("Comparing both drafts…")
                else BigButton("Check final draft", enabled = draft2.trim().length >= Teach.MIN_DRAFT_CHARS) {
                    busy = true
                    scope.launch {
                        try {
                            val r2 = Teach.analyze(draft2, topic.cards)
                            xp = Teach.finish(topic.id, topic.title, r2)
                            report2 = r2
                            step = 3
                        } finally {
                            busy = false
                        }
                    }
                }
            }

            else -> {
                val r1 = report1
                val r2 = report2 ?: r1 ?: return@Column
                val diff = if (r1 != null && r2 !== r1) r2.clarity - r1.clarity else 0
                ClarityHero(
                    r2,
                    when {
                        diff > 0 -> "+$diff clearer than your first draft"
                        r2.clarity >= 80 -> "Clear enough to teach"
                        else -> "Keep simplifying next time"
                    },
                    xp = xp,
                )
                CheckGroup(r2)
                if (r2.missedCards.isNotEmpty()) {
                    SectionTitle("Still missing")
                    Group {
                        r2.missedCards.forEachIndexed { i, c ->
                            if (i > 0) GroupLine()
                            LineRow(Icons.Rounded.Close, c.front, Explain.answer(c), tint = tone.Rose)
                        }
                    }
                    Text("These cards are due now in Review.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    BigButton("Review my cards", onClick = onReview)
                } else {
                    BigButton("Done", onClick = onDone)
                }
                TextButton(
                    onClick = {
                        step = 0
                        draft1 = ""
                        draft2 = ""
                        report1 = null
                        report2 = null
                        xp = 0
                    },
                    Modifier.align(Alignment.CenterHorizontally),
                ) { Text("Try again") }
            }
        }
    }
}

@Composable
private fun StepDots(step: Int) {
    val active = if (step >= 3) 2 else step
    val labels = listOf("1. Draft", "2. Check", "3. Refine")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { i, name ->
            val c = if (i == active) MaterialTheme.colorScheme.primary else if (i < active) tone.Mint else extra.muted
            Text(name, style = MaterialTheme.typography.labelLarge, color = c)
            if (i < labels.lastIndex) Text("·", color = extra.muted)
        }
    }
}

@Composable
private fun BusyRow(label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    Spacer(Modifier.width(12.dp))
    Text(label)
}

@Composable
private fun ClarityHero(r: Teach.Report, subtitle: String, xp: Int = 0) {
    val color = if (r.clarity >= 80) tone.Mint else if (r.clarity >= 55) tone.Gold else tone.Rose
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(r.clarity / 100f, Modifier.size(88.dp), color = color, stroke = 9.dp) {
                Text("${r.clarity}", style = MaterialTheme.typography.headlineMedium, color = color)
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("Clarity score", style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                if (xp > 0) Text("+$xp XP", style = MaterialTheme.typography.titleSmall, color = tone.Gold, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun CheckGroup(r: Teach.Report) {
    Group {
        LineRow(
            if (r.hardWords.isEmpty()) Icons.Rounded.Check else Icons.Rounded.WarningAmber,
            if (r.hardWords.isEmpty()) "Simple words" else "Hard words to simplify",
            if (r.hardWords.isEmpty()) "No long jargon found." else r.hardWords.joinToString(", "),
            tint = if (r.hardWords.isEmpty()) tone.Mint else tone.Gold,
        )
        GroupLine()
        LineRow(
            if (r.longSentences == 0) Icons.Rounded.Check else Icons.Rounded.WarningAmber,
            if (r.longSentences == 0) "Short sentences" else "${r.longSentences} long ${if (r.longSentences == 1) "sentence" else "sentences"}",
            if (r.longSentences == 0) "Easy to follow." else "Over ${Teach.MAX_SENTENCE_WORDS} words. Split them up.",
            tint = if (r.longSentences == 0) tone.Mint else tone.Gold,
        )
        GroupLine()
        LineRow(
            if (r.hasExample) Icons.Rounded.AutoAwesome else Icons.Rounded.WarningAmber,
            if (r.hasExample) "Includes an example" else "Add an example",
            if (r.hasExample) "Examples make ideas stick." else "Try \"for example\", \"like a\" or \"imagine\".",
            tint = if (r.hasExample) tone.Mint else tone.Gold,
        )
        if (r.totalCards > 0) {
            GroupLine()
            val allHit = r.missedCards.isEmpty()
            LineRow(
                if (allHit) Icons.Rounded.Check else Icons.Rounded.Close,
                "Ideas covered: ${r.coveredCards.size} of ${r.totalCards}",
                if (allHit) "You taught every card." else "Missed cards are listed at the end.",
                tint = if (allHit) tone.Mint else tone.Rose,
            )
        }
    }
}
