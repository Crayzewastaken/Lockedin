package com.lockedin.morning.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.learn.Grow
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val STARTERS = listOf("I keep picking up my phone. What can I do?", "Help me plan tomorrow.", "I lost my motivation.", "What should I work on first?")

/** Tips from your own numbers, and a chat when there is an AI. Chats live only while the screen is open. */
@Composable
fun CoachScreen(onBack: () -> Unit, onSettings: () -> Unit) = GrowPage("Coach", onBack) { pad ->
    val scope = rememberCoroutineScope()
    val tips by produceState(emptyList<Pair<String, String>>()) { value = Grow.tips() }
    val ai = watch { Ai.configured() }
    var chat by remember { mutableStateOf(emptyList<Grow.Msg>()) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(chat.size, busy) { if (chat.isNotEmpty()) list.animateScrollToItem(Int.MAX_VALUE) }

    fun reply() {
        busy = true; error = null
        scope.launch {
            try { chat = chat + Grow.Msg(false, withContext(Dispatchers.IO) { Grow.coach(chat) }) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = "The coach did not answer (${e.message?.lineSequence()?.firstOrNull()?.take(90)})." }
            busy = false
        }
    }
    fun send(t: String) {
        if (t.isBlank() || busy) return
        chat = chat + Grow.Msg(true, t.trim()); text = ""
        reply()
    }

    Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Text("From your last 7 days", style = MaterialTheme.typography.titleMedium)
                    tips.forEach { (e, t) ->
                        Row(Modifier.padding(top = 10.dp)) {
                            Text(e, modifier = Modifier.widthIn(min = 30.dp))
                            Text(t, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (!ai) item {
                AppCard(Modifier.fillMaxWidth()) {
                    Text("Chat with the coach", style = MaterialTheme.typography.titleMedium)
                    Text("Chat needs an AI. Add a free Gemini key in Settings → Daily lesson, or use Locked In Pro.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(12.dp))
                    GhostButton("Open Settings", onClick = onSettings)
                }
            }
            if (ai && chat.isEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    STARTERS.forEach { SelectChip(it, false) { send(it) } }
                    Text("Your app numbers, habits and goal go to your AI. Your check-in notes do not. The coach can be wrong. It is not a doctor or a therapist.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
            items(chat) { m ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (m.me) Alignment.CenterEnd else Alignment.CenterStart) {
                    Text(m.text, style = MaterialTheme.typography.bodyLarge, color = if (m.me) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(20.dp))
                            .background(if (m.me) MaterialTheme.colorScheme.primary else extra.card).padding(horizontal = 16.dp, vertical = 12.dp))
                }
            }
            if (busy) item { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
            error?.let { e -> item {
                Text(e, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                GhostButton("Try again") { reply() }
            } }
        }
        if (ai) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(text, { text = it.take(1000) }, Modifier.weight(1f), placeholder = { Text("Ask or tell me anything") }, maxLines = 5, shape = RoundedCornerShape(22.dp),
                trailingIcon = { MicButton { t -> text = "$text $t".trim().take(1000) } })
            IconButton(onClick = { send(text) }, enabled = text.isNotBlank() && !busy, modifier = Modifier.padding(bottom = 4.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Send, "Send")
            }
        }
    }
}

// ---------------------------------------------------------------------- breathing

/** Seconds: in, hold, out, hold. */
private data class Breath(val name: String, val about: String, val beats: List<Int>)

private val BREATHS = listOf(
    Breath("Slow", "To calm down. In for 5, out for 5.", listOf(5, 0, 5, 0)),
    Breath("Box", "For focus before hard work. 4 in, hold 4, 4 out, hold 4.", listOf(4, 4, 4, 4)),
    Breath("4-7-8", "Before sleep. 4 in, hold 7, 8 out.", listOf(4, 7, 8, 0)),
)
private val PHASES = listOf("Breathe in", "Hold", "Breathe out", "Hold")
private const val CALM_SEC = 120

@Composable
fun CalmScreen(onBack: () -> Unit) = GrowPage("Breathe", onBack) { pad ->
    val ctx = LocalContext.current
    val view = LocalView.current
    var kind by remember { mutableStateOf(BREATHS[0]) }
    var running by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var phase by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(CALM_SEC) }
    val size = remember { Animatable(0.55f) }

    // The screen stays on while you breathe.
    DisposableEffect(running) { view.keepScreenOn = running; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(running) {
        if (!running) { size.animateTo(0.55f, tween(400)); return@LaunchedEffect }
        left = CALM_SEC
        val end = System.currentTimeMillis() + CALM_SEC * 1000L
        launch { while (left > 0) { delay(250); left = ((end - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0) } }
        // Always finish the breath you are in.
        while (System.currentTimeMillis() < end) for (i in 0..3) {
            val sec = kind.beats[i]
            if (sec == 0) continue
            phase = i
            Haptics.tick(ctx)
            when (i) {
                0 -> size.animateTo(1f, tween(sec * 1000, easing = LinearEasing))
                2 -> size.animateTo(0.55f, tween(sec * 1000, easing = LinearEasing))
                else -> delay(sec * 1000L)
            }
        }
        running = false; done = true
        Grow.calmDone()
    }

    Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!running) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { BREATHS.forEach { b -> SelectChip(b.name, b == kind) { kind = b; done = false } } }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(270.dp).graphicsLayer { scaleX = size.value; scaleY = size.value }.clip(CircleShape).background(Brand.Sky.copy(alpha = 0.25f)))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (running) PHASES[phase] else if (done) "Well done" else "Ready?", style = MaterialTheme.typography.headlineSmall)
                if (running) Text(Time.clock(left), style = MaterialTheme.typography.bodyMedium, color = extra.muted)
            }
        }
        Text(if (running) "If you feel dizzy, stop and breathe normally." else kind.about, style = MaterialTheme.typography.bodyMedium, color = extra.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        if (running) GhostButton("Stop", Modifier.padding(bottom = 24.dp)) { running = false }
        else BigButton(if (done) "Again" else "Start", Modifier.padding(bottom = 24.dp)) { done = false; running = true }
    }
}
