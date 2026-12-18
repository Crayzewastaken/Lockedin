package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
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
