package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.data.VideoStatus
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.Thumb
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.launch

@Composable
fun VideoScreen(id: String, onBack: () -> Unit, onQuiz: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val video by App.db.videos().watch(id).collectAsState(null)
    val cards by App.db.cards().forVideo(id).collectAsState(emptyList())
    var notes by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(video?.notes) { if (notes == null && video != null) notes = video?.notes }
    val v = video
    val study = com.lockedin.morning.learn.Recall.isStudy(id)
    var sure by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text(if (v?.status == VideoStatus.QUEUED) "Queued video" else if (study) "Study note" else "Lesson", style = MaterialTheme.typography.titleLarge)
        }
        if (v == null) return
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                if (!study) {
                    Thumb(v.id, Modifier.fillMaxWidth(), corner = 20.dp)
                    Spacer(Modifier.height(12.dp))
                }
                Text(v.title, style = MaterialTheme.typography.headlineSmall)
                Text(if (study) "Study, ${com.lockedin.morning.core.Time.dayOf(v.completedAt)}" else v.channel, style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (v.quizTotal > 0) Pill("Quiz ${v.quizScore}/${v.quizTotal}", color = tone.Mint)
                    if (v.explainScore >= 0) Pill("Explained ${v.explainScore}/100", color = tone.Sky)
                    if (cards.isNotEmpty()) Pill("${cards.size} cards")
                }
                Spacer(Modifier.height(14.dp))
                val hasQuiz = remember(v.status, v.quizTotal) { v.status == VideoStatus.DONE && com.lockedin.morning.learn.Lessons.loadPack(v.id) != null }
                if (hasQuiz) {
                    BigButton(if (v.quizTotal > 0) "Take the quiz again" else "Take the quiz", height = 50.dp, onClick = onQuiz)
                    Spacer(Modifier.height(10.dp))
                }
                if (!com.lockedin.morning.learn.Notes.isNote(v.id)) GhostButton("Open on YouTube") { openUrl(ctx, "https://www.youtube.com/watch?v=${v.id}") }
                if (v.status == VideoStatus.QUEUED) {
                    Spacer(Modifier.height(10.dp))
                    BigButton("Remove from queue", color = tone.Rose.copy(alpha = 0.2f), textColor = tone.Rose, height = 50.dp) {
                        scope.launch { App.db.videos().delete(v.id); onBack() }
                    }
                }
            }
            if (v.summary.isNotBlank() || v.takeaways.isNotBlank()) item {
                SectionTitle("Key points")
                AppCard(Modifier.fillMaxWidth()) {
                    if (v.summary.isNotBlank()) Text(v.summary, style = MaterialTheme.typography.bodyLarge)
                    v.takeaways.lines().filter { it.isNotBlank() }.forEach { t ->
                        Row(Modifier.padding(top = 10.dp)) {
                            Text("•", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.width(10.dp))
                            Text(t, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (v.explainText.isNotBlank()) item {
                SectionTitle("Your explanation")
                AppCard(Modifier.fillMaxWidth()) {
                    Text("“${v.explainText}”", style = MaterialTheme.typography.bodyMedium)
                    if (v.explainFeedback.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(v.explainFeedback, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
            }
            item {
                SectionTitle("Your notes")
                OutlinedTextField(notes ?: "", { notes = it }, Modifier.fillMaxWidth().height(140.dp),
                    placeholder = { Text("What will you do with this?") }, shape = RoundedCornerShape(16.dp))
                if ((notes ?: "") != v.notes) TextButton(onClick = { scope.launch { App.db.videos().update(v.copy(notes = notes ?: "")) } }) { Text("Save notes") }
            }
            if (cards.isNotEmpty()) item {
                SectionTitle("Cards", action = "Share") { shareList(ctx, v.title, cards) }
            }
            items(cards, key = { it.id }) { c ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(extra.card).padding(14.dp)) {
                    Text(if (c.kind == CardKind.MCQ) "QUIZ" else "FLASHCARD", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    Text(c.front, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                    Text("→ ${c.back}", style = MaterialTheme.typography.bodyMedium, color = tone.Mint, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (study) item {
                GhostButton(if (sure) "Tap again to delete" else "Delete this note and its cards", color = tone.Rose) {
                    if (sure) scope.launch { com.lockedin.morning.learn.Recall.delete(v.id); onBack() } else sure = true
                }
            }
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}
