package com.lockedin.morning.ui.main

import android.widget.Toast
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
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
fun LearnScreen(pad: PaddingValues, onNote: () -> Unit, onPhoto: () -> Unit, onVideo: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Path", "Queue", "Notes", "Genres")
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
            0 -> PathPane(content)
            1 -> UpNext(content, onNote, onPhoto, onVideo)
            2 -> Library(content, onNote, onPhoto, onVideo)
            else -> GenresPane(content)
        }
    }
}

@Composable
private fun UpNext(content: PaddingValues, onNote: () -> Unit, onPhoto: () -> Unit, onVideo: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val queue by App.db.videos().queue().collectAsState(emptyList())
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<com.lockedin.morning.learn.YouTube.Candidate>?>(null) }
    val isLink = link.contains("youtu", ignoreCase = true) || link.startsWith("http")
    fun go() {
        if (link.isBlank() || busy) return
        if (isLink && !link.contains("youtu", ignoreCase = true)) {
            com.lockedin.morning.learn.Notes.shared.value = com.lockedin.morning.learn.Notes.Draft("", link.trim(), "Your notes")
            link = ""; onNote()
            return
        }
        busy = true
        scope.launch {
            if (isLink) {
                val n = Lessons.enqueue(link)
                if (n > 0) link = ""
                Toast.makeText(ctx, if (n > 0) "Added $n to your queue" else "No new YouTube video in that link", Toast.LENGTH_SHORT).show()
            } else {
                val s = App.settings
                results = try {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.lockedin.morning.learn.YouTube.searchTopic(link.trim(), 120, maxOf(s.maxMinutes, 20) * 60).take(15)
                    }
                } catch (_: Exception) { emptyList() }
            }
            busy = false
        }
    }
    LazyColumn(contentPadding = content, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Text("Add a video", style = MaterialTheme.typography.titleMedium)
                Text("Search a topic, paste a YouTube link, or share a video to Locked In from the YouTube app. Queued videos come before your genres.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search a topic or paste a link") }, singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { go() }, onDone = { go() }))
                Spacer(Modifier.height(10.dp))
                BigButton(when { busy -> if (isLink) "Adding…" else "Searching…"; isLink || link.isBlank() -> "Add to queue"; else -> "Search" },
                    enabled = link.isNotBlank() && !busy, height = 50.dp) { go() }
            }
        }
        item { FromNotes(onNote); Spacer(Modifier.height(12.dp)); FromPhoto(onPhoto) }
        results?.let { list ->
            item { SectionTitle("Results · ${list.size}", action = "Close") { results = null } }
            if (list.isEmpty()) item { Text("No videos found. Try other words.", color = extra.muted) }
            items(list, key = { "r" + it.id }) { c ->
                val queued = queue.any { it.id == c.id }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(extra.card).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Thumb(c.id, Modifier.width(112.dp), corner = 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(c.channel + if (c.lengthSec > 0) " · " + Time.hm(c.lengthSec.toLong()) else "", style = MaterialTheme.typography.bodySmall,
                            color = extra.muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Pill(if (queued) "Added" else "+ Add", filled = !queued, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = !queued) {
                        scope.launch { Lessons.enqueueFound(c) }
                    })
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

/** Opens the screen that makes a lesson from your own text, link or PDF. */
@Composable
private fun FromNotes(onNote: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onNote) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📄", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Make a lesson from your notes", style = MaterialTheme.typography.titleMedium)
                Text("Text, a web page or a PDF becomes a quiz and flashcards.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
}

/** Opens the screen that makes flashcards from photos of a book. */
@Composable
private fun FromPhoto(onPhoto: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onPhoto) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📷", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Make cards from a book page", style = MaterialTheme.typography.titleMedium)
                Text("Photograph a page. Your phone reads it, and you get flashcards.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
}

/** Your notes library: every finished lesson, searchable, with export to Markdown and Anki. */
@Composable
private fun Library(content: PaddingValues, onNote: () -> Unit, onPhoto: () -> Unit, onVideo: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val done by App.db.videos().done().collectAsState(emptyList())
    var q by rememberSaveable { mutableStateOf("") }
    fun say(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    val md = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri != null) scope.launch {
            try { say("Saved ${kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.lockedin.morning.core.Export.markdown(ctx, uri) }} lessons") }
            catch (e: Exception) { say("Couldn't save: ${e.message}") }
        }
    }
    val anki = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            try { say("Saved ${kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.lockedin.morning.core.Export.anki(ctx, uri) }} cards. In Anki: File → Import.") }
            catch (e: Exception) { say("Couldn't save: ${e.message}") }
        }
    }
    val words = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val shown = if (words.isEmpty()) done else done.filter { v ->
        val hay = "${v.title} ${v.channel} ${v.summary} ${v.takeaways} ${v.notes}".lowercase()
        words.all { it in hay }
    }
    LazyColumn(contentPadding = content, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { FromNotes(onNote); Spacer(Modifier.height(12.dp)); FromPhoto(onPhoto) }
        if (done.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📚", fontSize = 48.sp)
                Text("No notes yet", style = MaterialTheme.typography.titleLarge)
                Text("Finished lessons land here with notes and flashcards.", style = MaterialTheme.typography.bodyMedium, color = extra.muted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        } else {
            item {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Search your notes") },
                    leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Search, null) })
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.lockedin.morning.ui.theme.GhostButton("Export notes", Modifier.weight(1f)) { md.launch("LockedIn-notes-${Time.today()}.md") }
                    com.lockedin.morning.ui.theme.GhostButton("Cards for Anki", Modifier.weight(1f)) { anki.launch("LockedIn-cards-${Time.today()}.txt") }
                }
            }
            item { SectionTitle(if (words.isEmpty()) if (done.size == 1) "1 lesson or note" else "${done.size} lessons and notes" else "${shown.size} of ${done.size} match") }
        }
        items(shown, key = { it.id }) { v ->
            val score = if (v.quizTotal > 0) "${v.quizScore}/${v.quizTotal} right" else "no quiz"
            val snippet = v.summary.ifBlank { v.takeaways.lineSequence().firstOrNull { it.isNotBlank() } ?: "" }.ifBlank { if (com.lockedin.morning.learn.Recall.isStudy(v.id)) v.notes else "" }.trim()
            VideoRow(v, sub = if (snippet.isNotEmpty()) snippet else "${v.channel} · $score · ${Time.dayOf(v.completedAt)}") { onVideo(v.id) }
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
            Text(v.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(sub, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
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

// ---------------------------------------------------------------------- learning path

/** Choose a learning path, or follow your current one on a map of units. */
@Composable
private fun PathPane(content: PaddingValues) {
    val ctx = LocalContext.current
    val path = watch { com.lockedin.morning.learn.Paths.current() }
    val unit = watch { App.settings.pathUnit }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var jumpTo by remember { mutableStateOf<Int?>(null) }
    if (path == null || choosing) {
        PathPicker(content, hasPath = path != null) { choosing = false }
        return
    }
    val done = unit >= path.units.size
    LazyColumn(contentPadding = content, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(path.emoji, fontSize = 34.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(path.title, style = MaterialTheme.typography.titleLarge)
                        Text(if (done) "Finished · ${path.units.size} units" else "Unit ${unit + 1} of ${path.units.size}",
                            style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                com.lockedin.morning.ui.theme.Bar(unit.toFloat() / path.units.size.coerceAtLeast(1), color = Brand.Mint)
                Spacer(Modifier.height(12.dp))
                if (done) {
                    Text("🎓 You finished this path. Pick a new one to keep going.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Next lesson: ${path.units[unit].title}", style = MaterialTheme.typography.titleSmall)
                    Text("Your daily lesson uses this unit. If no video fits, it uses your genres that day.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.height(12.dp))
                    BigButton("Learn this unit now", height = 50.dp) { com.lockedin.morning.guard.Guard.startLesson(ctx, locking = false) }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.lockedin.morning.ui.theme.GhostButton("Change path", Modifier.weight(1f)) { choosing = true }
                    com.lockedin.morning.ui.theme.GhostButton("Stop path", Modifier.weight(1f), color = Brand.Rose) { com.lockedin.morning.learn.Paths.stop() }
                }
            }
        }
        item { SectionTitle("Units · tap one to jump to it") }
        items(path.units.size) { i -> UnitNode(i, path.units[i].title, unit) { jumpTo = i } }
    }
    jumpTo?.let { i ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { jumpTo = null },
            title = { Text("Go to unit ${i + 1}?") },
            text = { Text("\"${path.units[i].title}\" becomes your next lesson.") },
            confirmButton = { TextButton(onClick = { com.lockedin.morning.learn.Paths.goTo(i); jumpTo = null }) { Text("Go") } },
            dismissButton = { TextButton(onClick = { jumpTo = null }) { Text("Cancel") } },
        )
    }
}

/** One stop on the map. The nodes zigzag down the screen. */
@Composable
private fun UnitNode(i: Int, title: String, current: Int, onClick: () -> Unit) {
    val offsets = listOf(0, 44, 70, 44, 0, -44, -70, -44)
    val state = when { i < current -> 0; i == current -> 1; else -> 2 }
    val color = when (state) { 0 -> Brand.Mint; 1 -> MaterialTheme.colorScheme.primary; else -> extra.stroke }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.padding(start = (offsets[i % offsets.size] + 70).dp, end = (70 - offsets[i % offsets.size]).dp)
                .size(if (state == 1) 76.dp else 64.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (state == 2) extra.card else color.copy(alpha = if (state == 1) 1f else 0.9f))
                .border(3.dp, color, androidx.compose.foundation.shape.CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(when (state) { 0 -> "✓"; 1 -> "▶"; else -> "${i + 1}" }, fontSize = if (state == 1) 26.sp else 22.sp,
                color = if (state == 2) extra.muted else Color.White, fontWeight = FontWeight.Bold)
        }
        Text(title, style = MaterialTheme.typography.labelLarge, color = if (state == 2) extra.muted else MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp, start = (offsets[i % offsets.size] + 40).coerceAtLeast(0).dp,
                end = (40 - offsets[i % offsets.size]).coerceAtLeast(0).dp))
    }
}

@Composable
private fun PathPicker(content: PaddingValues, hasPath: Boolean, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var topic by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val hasAi = remember { com.lockedin.morning.learn.Ai.configured() }
    LazyColumn(contentPadding = content, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Pick a learning path", style = MaterialTheme.typography.titleLarge)
            Text("Your daily lessons follow the path in order, one unit a day. You can stop or change it at any time.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            if (hasPath) TextButton(onClick = onDone) { Text("Keep my current path") }
        }
        item {
            val saved = remember { com.lockedin.morning.learn.Paths.library() }
            if (saved.isNotEmpty()) {
                SectionTitle("Your saved paths")
                saved.forEach { (p, u) ->
                    AppCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { com.lockedin.morning.learn.Paths.resume(p.id); onDone() }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.emoji, fontSize = 28.sp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.titleMedium)
                                Text(if (u >= p.units.size) "Finished" else "Go on at unit ${u + 1} of ${p.units.size}",
                                    style = MaterialTheme.typography.bodySmall, color = extra.muted)
                            }
                        }
                    }
                }
            } else if (!com.lockedin.morning.core.Pro.active) {
                ProHint("Pro saves every path you start, with your place in each one.")
            }
        }
        items(com.lockedin.morning.learn.Paths.BUILT_IN, key = { it.id }) { p ->
            AppCard(Modifier.fillMaxWidth(), onClick = { com.lockedin.morning.learn.Paths.choose(p); onDone() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.emoji, fontSize = 28.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium)
                        Text("${p.about} ${p.units.size} units.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
            }
        }
        item {
            SectionTitle("Make your own")
            AppCard(Modifier.fillMaxWidth()) {
                Text("Any topic: Spanish, chess, photography, Roman history…", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(topic, { topic = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("What do you want to learn?") })
                Spacer(Modifier.height(10.dp))
                BigButton(if (busy) "Writing your path…" else "Create with AI", enabled = hasAi && topic.isNotBlank() && !busy, height = 50.dp) {
                    busy = true; error = null
                    scope.launch {
                        try {
                            val p = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.lockedin.morning.learn.Paths.generate(topic.trim()) }
                            com.lockedin.morning.learn.Paths.choose(p); onDone()
                        } catch (e: Exception) { error = e.message ?: "Something went wrong" }
                        busy = false
                    }
                }
                if (!hasAi) Text("Needs a free AI key (Settings → Daily lesson) or Pro.", style = MaterialTheme.typography.bodySmall,
                    color = extra.muted, modifier = Modifier.padding(top = 8.dp))
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Brand.Rose, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
    }
}
