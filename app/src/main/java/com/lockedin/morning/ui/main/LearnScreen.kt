package com.lockedin.morning.ui.main

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Genres
import com.lockedin.morning.data.Video
import com.lockedin.morning.learn.Lessons
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.Thumb
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

@Composable
fun LearnScreen(pad: PaddingValues, onVideo: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Up next", "Library", "Genres")
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            Text("Learn", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { i, t ->
                    SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), activeContentColor = MaterialTheme.colorScheme.primary)) { Text(t) }
                }
            }
        }
        val content = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = pad.calculateBottomPadding() + 24.dp)
        when (tab) {
            0 -> UpNext(content, onVideo)
            1 -> Library(content, onVideo)
            else -> GenresPane(content)
        }
    }
}

@Composable
private fun UpNext(content: PaddingValues, onVideo: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val queue by App.db.videos().queue().collectAsState(emptyList())
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = content, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Text("Add a video", style = MaterialTheme.typography.titleMedium)
                Text("Paste a YouTube link, or share a video to Locked In from the YouTube app. Queued videos come before your genres.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), placeholder = { Text("https://youtu.be/…") }, singleLine = true,
                    shape = RoundedCornerShape(14.dp))
                Spacer(Modifier.height(10.dp))
                BigButton(if (busy) "Adding…" else "Add to queue", enabled = link.isNotBlank() && !busy, height = 50.dp) {
                    busy = true
                    scope.launch {
                        val n = Lessons.enqueue(link)
                        busy = false
                        if (n > 0) link = ""
                        Toast.makeText(ctx, if (n > 0) "Added $n to your queue" else "No new YouTube video in that link", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        if (queue.isEmpty()) item {
            Text("Your queue is empty. Lessons come from your genres.", style = MaterialTheme.typography.bodyMedium, color = extra.muted,
                modifier = Modifier.padding(vertical = 12.dp))
        } else item { SectionTitle("Queue · ${queue.size}") }
        items(queue, key = { it.id }) { v -> VideoRow(v, sub = v.channel.ifBlank { "Queued" }) { onVideo(v.id) } }
    }
}

@Composable
private fun Library(content: PaddingValues, onVideo: (String) -> Unit) {
    val done by App.db.videos().done().collectAsState(emptyList())
    LazyColumn(contentPadding = content, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (done.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📚", fontSize = 48.sp)
                Text("No lessons yet", style = MaterialTheme.typography.titleLarge)
                Text("Finished videos land here with AI notes and flashcards.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
            }
        } else item { SectionTitle("${done.size} lessons finished") }
        items(done, key = { it.id }) { v ->
            val score = if (v.quizTotal > 0) "${v.quizScore}/${v.quizTotal} right" else "no quiz"
            VideoRow(v, sub = "${v.channel} · $score · ${Time.dayOf(v.completedAt)}") { onVideo(v.id) }
        }
    }
}

@Composable
fun VideoRow(v: Video, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(extra.card).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(v.id, Modifier.width(128.dp), corner = 12.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(v.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Text(sub, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 2)
            if (v.durationSec > 0) Text(Time.hm(v.durationSec.toLong()), style = MaterialTheme.typography.labelSmall, color = extra.muted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenresPane(content: PaddingValues) {
    val s = App.settings
    val selected = watch { s.genres }
    val minM = watch { s.minMinutes }
    val maxM = watch { s.maxMinutes }
    val perSession = watch { s.videosPerSession }
    var custom by remember { mutableStateOf(s.customChannels) }
    LazyColumn(contentPadding = content, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Genres · tap to switch on or off") }
        items(Genres.all(), key = { it.id }) { g ->
            val on = g.id in selected
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else extra.card)
                    .border(1.5.dp, if (on) MaterialTheme.colorScheme.primary else extra.stroke, RoundedCornerShape(18.dp))
                    .clickable { s.genres = if (on) selected - g.id else selected + g.id; App.settings.sp.edit().putLong("poolAt", 0L).apply() }
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.emoji, fontSize = 22.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(g.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (on) Pill("ON", color = MaterialTheme.colorScheme.primary)
                }
                if (g.about.isNotBlank()) Text(g.about, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                Text(g.channels.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall, color = extra.muted,
                    modifier = Modifier.padding(top = 6.dp), maxLines = 2)
            }
        }
        item {
            SectionTitle("Your own YouTubers")
            AppCard(Modifier.fillMaxWidth()) {
                Text("Channel names, separated by commas. Added on top of your genres.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(custom, { custom = it }, Modifier.fillMaxWidth(), placeholder = { Text("Alex Hormozi, Veritasium") },
                    shape = RoundedCornerShape(14.dp))
                if (custom != s.customChannels) TextButton(onClick = { s.customChannels = custom; s.sp.edit().putLong("poolAt", 0L).apply() }) { Text("Save") }
            }
        }
        item {
            SectionTitle("Video length")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LENGTH_PRESETS.forEach { (name, lo, hi) ->
                    SelectChip("$name · ${lo}–${if (hi >= 240) "240" else hi} min", minM == lo && maxM == hi) { s.minMinutes = lo; s.maxMinutes = hi }
                }
            }
            if (LENGTH_PRESETS.none { it.second == minM && it.third == maxM }) {
                Text("Custom: $minM–$maxM min", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item {
            SectionTitle("Videos per lesson")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..4).forEach { n -> SelectChip("$n", perSession == n, Modifier.weight(1f)) { s.videosPerSession = n } }
            }
            Text("Each video has its own quiz. Short videos + more per lesson = variety.", style = MaterialTheme.typography.bodySmall,
                color = extra.muted, modifier = Modifier.padding(top = 8.dp))
        }
        item { Box(Modifier.height(8.dp)) }
    }
}

@Composable
fun ScoreLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Brand.Mint)
    }
}
