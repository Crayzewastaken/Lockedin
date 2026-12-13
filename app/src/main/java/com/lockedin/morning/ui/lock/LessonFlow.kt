package com.lockedin.morning.ui.lock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.learn.Lessons
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.Thumb
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The daily lesson: find a video → intro → watch → quiz → explain it back → done. */
@Composable
fun LessonFlow(onExit: () -> Unit, onDone: (DoneInfo) -> Unit) {
    val l = App.lock
    val phase = watch(l) { l.phase }
    when (phase) {
        Guard.PHASE_PICKING -> Picking(onExit)
        Guard.PHASE_VIDEO -> VideoPhase(onExit)
        Guard.PHASE_QUIZ -> QuizPhase(onExit, onDone)
        Guard.PHASE_EXPLAIN -> ExplainPhase(onExit, onDone)
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

data class DoneInfo(val emoji: String, val title: String, val message: String, val xp: Int = 0, val earnedMin: Int = 0)

// ---------------------------------------------------------------------- picking

@Composable
private fun Picking(onExit: () -> Unit) {
    val l = App.lock
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        l.pickError = ""
        try {
            val p = Lessons.pickNext()
            Lessons.start(p)
            l.videoId = p.id; l.videoTitle = p.title; l.videoChannel = p.channel; l.videoDuration = p.lengthSec
            l.positionSec = 0; l.watchedSec = 0; l.quizJson = ""; l.quizRound = 0
            l.phase = Guard.PHASE_VIDEO
        } catch (e: Exception) {
            error = e.message ?: "Something went wrong"
            l.pickError = error ?: ""
        }
    }
    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            if (error == null) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(20.dp))
                Text("Finding today's lesson…", style = MaterialTheme.typography.titleLarge)
                Text("Picking a fresh video from your channels.", color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            } else {
                Text("📡", fontSize = 48.sp)
                Spacer(Modifier.height(12.dp))
                Text("Couldn't find a video", style = MaterialTheme.typography.titleLarge)
                Text(error!!, color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                Text("Check your internet. Wi-Fi settings are unlocked while this screen shows.",
                    color = extra.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(24.dp))
                BigButton("Try again") { attempt++ }
            }
        }
    }
}

// ---------------------------------------------------------------------- video

@Composable
private fun VideoPhase(onExit: () -> Unit) {
    val l = App.lock
    val videoId = l.videoId
    var started by remember(videoId) { mutableStateOf(l.watchedSec > 0) }
    val packState by Lessons.pack.collectAsState()
    LaunchedEffect(videoId) { Lessons.prepareAsync(videoId) }

    if (!started) {
        Intro(onExit) { started = true }
        return
    }

    val state = remember(videoId) { PlayerState(l.watchedSec, l.positionSec) }
    var controls by remember { mutableStateOf(true) }
    var breakDialog by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    LaunchedEffect(controls, state.playing) {
        if (controls && state.playing) { delay(3500); controls = false }
    }
    LaunchedEffect(state.ended) {
        if (!state.ended) return@LaunchedEffect
        val d = state.duration.coerceAtLeast(1)
        if (state.furthest >= d * 0.95) {
            state.flush()
            l.watchedSec = state.furthest.toInt()
            l.phase = Guard.PHASE_QUIZ
        } else {
            state.ended = false
            state.seek(state.furthest - 3)
            state.play()
        }
    }
    LaunchedEffect(state.error) {
        if (state.error == 0) return@LaunchedEffect
        // This video can't play embedded: skip it and pick another.
        App.db.videos().get(videoId)?.let { App.db.videos().update(it.copy(status = com.lockedin.morning.data.VideoStatus.SKIPPED)) }
        l.phase = Guard.PHASE_PICKING
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        YouTubePlayer(videoId, state, Modifier.fillMaxSize())
        // Tap layer: blocks YouTube's own controls; tap shows/hides ours.
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { controls = !controls })

        AnimatedVisibility(controls || !state.playing, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                // Top bar: title + exit
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)))
                        .lockSafeTop().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(l.videoTitle, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(l.videoChannel, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    Spacer(Modifier.width(10.dp))
                    com.lockedin.morning.ui.theme.HoldToExit(onHeld = onExit)
                }
                // Center play/pause
                Box(
                    Modifier.align(Alignment.Center).size(76.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                        .clickable { state.toggle(); controls = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(40.dp))
                }
                // Bottom: progress + buttons
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                        .lockSafeBottom().padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    val d = state.duration.coerceAtLeast(1)
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                        Box(Modifier.fillMaxWidth((state.furthest / d).toFloat().coerceIn(0f, 1f)).height(6.dp).background(Color.White.copy(alpha = 0.45f)))
                        Box(Modifier.fillMaxWidth((state.current / d).toFloat().coerceIn(0f, 1f)).height(6.dp).background(MaterialTheme.colorScheme.primary))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val behind = state.furthest - state.current > 5
                        Text(
                            if (behind) "${Time.clock(state.current.toInt())} · furthest ${Time.clock(state.furthest.toInt())}"
                            else "${Time.clock(state.furthest.toInt())} / ${Time.clock(d)} · ${Time.clock((d - state.furthest.toInt()).coerceAtLeast(0))} left",
                            color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f),
                        )
                        PackBadge(packState.first == videoId, packState.second)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlButton(Icons.Filled.Replay10, "Back 10s", Modifier.weight(1f)) { state.rewind(10); controls = true }
                        ControlButton(Icons.Filled.FastForward, "To furthest", Modifier.weight(1f), enabled = state.furthest - state.current > 5) { state.jumpToFurthest() }
                        ControlButton(Icons.Filled.Coffee, "Break (${Guard.breakMinutesLeft()}m)", Modifier.weight(1f), enabled = Guard.breakMinutesLeft() >= 5) { breakDialog = true }
                    }
                }
            }
        }
    }

    if (breakDialog) {
        AlertDialog(
            onDismissRequest = { breakDialog = false },
            title = { Text("Take a break") },
            text = { Text("You get ${App.settings.breakMinutes} minutes of breaks per lesson. ${Guard.breakMinutesLeft()} left. The lesson comes back by itself when the timer ends.") },
            confirmButton = {
                Row {
                    listOf(5, 10, 15).filter { it <= Guard.breakMinutesLeft() }.forEach { m ->
                        TextButton(onClick = {
                            breakDialog = false
                            state.pause()
                            if (Guard.startBreak(m)) { Guard.goHome(ctx) }
                        }) { Text("$m min") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { breakDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PackBadge(mine: Boolean, s: Lessons.PackState) {
    val (text, color) = when {
        !mine -> "Preparing quiz" to Color.White.copy(alpha = 0.6f)
        s is Lessons.PackState.Ready -> "Quiz ready ✓" to Brand.Mint
        s is Lessons.PackState.Working -> "Writing quiz…" to Color.White.copy(alpha = 0.7f)
        s is Lessons.PackState.Failed -> "Quiz will retry" to Brand.Gold
        else -> "Preparing quiz" to Color.White.copy(alpha = 0.6f)
    }
    Text(text, color = color, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun ControlButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = if (enabled) 0.14f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun Intro(onExit: () -> Unit, onStart: () -> Unit) {
    val l = App.lock
    val s = App.settings
    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(72.dp))
            // A video from your learning path shows its unit.
            val genre by androidx.compose.runtime.produceState("", l.videoId) { value = App.db.videos().get(l.videoId)?.genre ?: "" }
            val unit = remember(genre) {
                com.lockedin.morning.learn.Paths.current()?.takeIf { genre.startsWith("path:${it.id}:") }?.let { p ->
                    val i = genre.substringAfterLast(':').toIntOrNull() ?: 0
                    "${p.title.uppercase()} · UNIT ${i + 1} OF ${p.units.size}"
                }
            }
            Text(unit ?: if (l.videosDone > 0) "NEXT VIDEO · ${l.videosDone + 1} OF ${s.videosPerSession}" else "TODAY'S LESSON",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(14.dp))
            Thumb(l.videoId, Modifier.fillMaxWidth(), corner = 22.dp)
            Spacer(Modifier.height(18.dp))
            Text(l.videoTitle, style = MaterialTheme.typography.headlineSmall)
            Text(l.videoChannel, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (l.videoDuration > 0) Pill("⏱ ${Time.hm(l.videoDuration.toLong())}")
                Pill("🧠 ${Lessons.quizCount(l.videoDuration)} questions", color = Brand.Mint)
                Pill("⚡ +${(l.videoDuration / 60).coerceAtLeast(1) + 10} XP", color = Brand.Gold)
            }
            Spacer(Modifier.height(22.dp))
            Text("How it works", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Watch to the end. Rewinding is fine; skipping ahead doesn't count.",
                "Then a short quiz. Score ${s.passPercent}% to unlock your phone.",
                "Your answers become flashcards that come back just before you'd forget them.",
                "Need it? Breaks (${s.breakMinutes} min) and the emergency exit are always there.",
            ).forEach { Text("•  $it", color = extra.muted, modifier = Modifier.padding(vertical = 3.dp)) }
            Spacer(Modifier.height(28.dp))
            BigButton("Start watching", onClick = onStart)
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------------------------------------------------------------------- quiz

@Composable
private fun QuizPhase(onExit: () -> Unit, onDone: (DoneInfo) -> Unit) {
    val l = App.lock
    val videoId = l.videoId
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<Lessons.PackState>(Lessons.PackState.Working) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        state = Lessons.PackState.Working
        state = Lessons.prepare(videoId)
    }
    when (val st = state) {
        is Lessons.PackState.Ready -> QuizRunner(st.pack, onExit) { correct, total ->
            scope.launch {
                val xp = Lessons.complete(videoId, correct, total, l.watchedSec)
                l.quizJson = "$correct/$total|$xp"
                l.phase = Guard.PHASE_EXPLAIN
            }
        }
        is Lessons.PackState.Failed -> LockScaffold(onExit) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                Text("✍️", fontSize = 44.sp)
                Spacer(Modifier.height(12.dp))
                Text("Couldn't write the quiz", style = MaterialTheme.typography.titleLarge)
                Text(st.error, color = extra.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(16.dp))
                Text("Write what you learned instead. 40 words or more passes.", color = extra.muted)
                Spacer(Modifier.height(20.dp))
                BigButton("Try the quiz again") { attempt++ }
                Spacer(Modifier.height(10.dp))
                GhostButton("Write a summary instead") {
                    scope.launch {
                        val xp = Lessons.complete(videoId, 0, 0, l.watchedSec)
                        l.quizJson = "summary|$xp"
                        l.phase = Guard.PHASE_EXPLAIN
                    }
                }
            }
        }
        else -> LockScaffold(onExit) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(18.dp))
                Text("Writing your quiz…", style = MaterialTheme.typography.titleLarge)
                Text("Usually under a minute.", color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun QuizRunner(pack: Ai.Pack, onExit: () -> Unit, onPassed: (Int, Int) -> Unit) {
    val s = App.settings
    val l = App.lock
    var round by remember { mutableIntStateOf(l.quizRound) }
    val qs = remember(round) { pack.questions.shuffled().map { q -> val idx = q.options.indices.shuffled(); q.copy(options = idx.map { q.options[it] }, answer = idx.indexOf(q.answer)) } }
    var index by remember(round) { mutableIntStateOf(0) }
    var picked by remember(round, index) { mutableIntStateOf(-1) }
    var correct by remember(round) { mutableIntStateOf(0) }
    val missed = remember(round) { mutableListOf<Ai.Mcq>() }
    var finished by remember(round) { mutableStateOf(false) }
    val need = kotlin.math.round(qs.size * s.passPercent / 100.0).toInt().coerceIn(1, qs.size)

    LockScaffold(onExit) {
        if (finished) {
            val passed = correct >= need
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                Spacer(Modifier.height(80.dp))
                Text(if (passed) "🎉" else "💪", fontSize = 56.sp)
                Text(if (passed) "$correct/${qs.size} — passed!" else "$correct/${qs.size} — not yet", style = MaterialTheme.typography.headlineLarge)
                Text(if (passed) "Nice work." else "You need $need right. Here's what you missed — then go again.",
                    color = extra.muted, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(18.dp))
                missed.forEach { q ->
                    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(extra.card).padding(14.dp)) {
                        Text(q.q, style = MaterialTheme.typography.titleSmall)
                        Text("Answer: ${q.options[q.answer]}", color = Brand.Mint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                        if (q.explain.isNotBlank()) Text(q.explain, color = extra.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        if (q.at.isNotBlank() && q.at !in q.explain) Text("At ${q.at} in the video", color = extra.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (passed) BigButton("Continue", color = Brand.Mint, textColor = Color(0xFF00281A)) { onPassed(correct, qs.size) }
                else BigButton("Try again") { l.quizRound = round + 1; round++ }
                Spacer(Modifier.height(24.dp))
            }
            return@LockScaffold
        }
        val q = qs[index]
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(64.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(progress = { index.toFloat() / qs.size }, modifier = Modifier.weight(1f).height(8.dp).clip(CircleShape),
                    color = Brand.Mint, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
                Text("  ${index + 1}/${qs.size}", style = MaterialTheme.typography.labelLarge, color = extra.muted)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(22.dp))
                Text(q.q, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(20.dp))
                q.options.forEachIndexed { i, opt ->
                    OptionRow(opt, when {
                        picked < 0 -> OptionState.Idle
                        i == q.answer -> OptionState.Right
                        i == picked -> OptionState.Wrong
                        else -> OptionState.Faded
                    }) {
                        if (picked < 0) {
                            picked = i
                            if (i == q.answer) correct++ else missed.add(q)
                        }
                    }
                }
            }
            AnimatedVisibility(picked >= 0) {
                val right = picked == q.answer
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(RoundedCornerShape(20.dp))
                        .background((if (right) Brand.Mint else Brand.Rose).copy(alpha = 0.14f)).padding(16.dp),
                ) {
                    Text(if (right) "Correct!" else "Not quite", color = if (right) Brand.Mint else Brand.Rose, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (q.explain.isNotBlank()) Text(q.explain, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    BigButton(if (index == qs.lastIndex) "See result" else "Next", color = if (right) Brand.Mint else Brand.Rose,
                        textColor = if (right) Color(0xFF00281A) else Color.White) {
                        if (index == qs.lastIndex) finished = true else index++
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

enum class OptionState { Idle, Right, Wrong, Faded }

@Composable
fun OptionRow(text: String, state: OptionState, onClick: () -> Unit) {
    val color = when (state) { OptionState.Right -> Brand.Mint; OptionState.Wrong -> Brand.Rose; else -> extra.stroke }
    Box(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp))
            .background(if (state == OptionState.Right || state == OptionState.Wrong) color.copy(alpha = 0.16f) else extra.card)
            .then(Modifier.background(Color.Transparent))
            .clickable(enabled = state == OptionState.Idle, onClick = onClick)
            .padding(16.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = if (state == OptionState.Faded) extra.muted else MaterialTheme.colorScheme.onSurface)
    }
}

// ---------------------------------------------------------------------- explain it back + finish

@Composable
private fun ExplainPhase(onExit: () -> Unit, onDone: (DoneInfo) -> Unit) {
    val l = App.lock
    val s = App.settings
    val scope = rememberCoroutineScope()
    val videoId = l.videoId
    val isSummary = l.quizJson.startsWith("summary")
    val pack = remember(videoId) { Lessons.loadPack(videoId) }
    var text by remember { mutableStateOf("") }
    var grading by remember { mutableStateOf(false) }
    var grade by remember { mutableStateOf<Ai.Grade?>(null) }
    var gradeError by remember { mutableStateOf<String?>(null) }
    val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    val minWords = if (isSummary) 40 else 15

    fun finish(bonusXp: Int) {
        scope.launch {
            val baseXp = l.quizJson.substringAfter("|").toIntOrNull() ?: 0
            val more = l.videosDone + 1 < s.videosPerSession.coerceIn(1, 4)
            l.videosDone = l.videosDone + 1
            if (more) {
                l.videoId = ""; l.positionSec = 0; l.watchedSec = 0; l.quizJson = ""; l.quizRound = 0
                l.phase = Guard.PHASE_PICKING
                return@launch
            }
            val score = l.quizJson.substringBefore("|")
            val wasHolding = Guard.lessonHolding()
            Guard.finishLesson(if (isSummary) "Wrote a summary" else "Passed ($score)", l.videoTitle)
            val streak = withContext(Dispatchers.IO) { Progress.streak() }
            Progress.noteStreak(streak.days)
            onDone(DoneInfo("🔥", "Lesson complete", "${streak.days}-day streak." + if (wasHolding) " Your phone is unlocked." else " Nice extra work.", baseXp + bonusXp, s.earnPerLessonMin))
        }
    }

    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(72.dp))
            Text(if (isSummary) "WRITE WHAT YOU LEARNED" else "BONUS · EXPLAIN IT BACK", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Text(if (isSummary) "Summarise the video in your own words." else (pack?.explainPrompt ?: "Explain the main idea in your own words."),
                style = MaterialTheme.typography.headlineSmall)
            Text(if (isSummary) "At least $minWords words." else if (Ai.configured()) "Teaching it is the fastest way to remember it. The AI grades it and gives you feedback." else "Teaching it is the fastest way to remember it. Add an AI key in Settings to get feedback.",
                color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.OutlinedTextField(
                value = text, onValueChange = { if (grade == null) text = it }, minLines = 6, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Type like you're explaining it to a friend…") }, shape = RoundedCornerShape(18.dp),
            )
            Text("$words words", color = if (words >= minWords) Brand.Mint else extra.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(16.dp))
            val g = grade
            when {
                g != null -> {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)).padding(16.dp)) {
                        Text("${g.score}/100", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(g.feedback, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    BigButton("Finish") { finish(5 + g.score / 10) }
                }
                grading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp)); Spacer(Modifier.width(12.dp)); Text("Grading…")
                }
                else -> {
                    gradeError?.let { Text(it, color = Brand.Gold, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 10.dp)) }
                    BigButton(if (isSummary || !Ai.configured()) "Submit" else "Submit for feedback", enabled = words >= minWords) {
                        if (isSummary || !Ai.configured() || gradeError != null) {
                            scope.launch { Lessons.saveExplain(videoId, text, null); finish(5) }
                            return@BigButton
                        }
                        grading = true
                        scope.launch {
                            try {
                                val ctxText = buildString {
                                    pack?.let { append(it.summary).append("\n"); it.takeaways.forEach { t -> append("- ").append(t).append("\n") } }
                                    if (isEmpty()) append(Ai.fit(Lessons.readTranscript(videoId), 8000))
                                }
                                val r = withContext(Dispatchers.IO) { Ai.grade(l.videoTitle, pack?.explainPrompt ?: "", text, ctxText) }
                                Lessons.saveExplain(videoId, text, r)
                                grade = r
                            } catch (e: Exception) {
                                gradeError = "Couldn't grade it (${e.message?.take(80)}). Submit again to save it without a grade."
                            }
                            grading = false
                        }
                    }
                    if (!isSummary) {
                        Spacer(Modifier.height(10.dp))
                        GhostButton("Skip") { finish(0) }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
