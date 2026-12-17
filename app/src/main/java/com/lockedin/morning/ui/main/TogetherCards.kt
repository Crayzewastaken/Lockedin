package com.lockedin.morning.ui.main

import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lockedin.morning.App
import com.lockedin.morning.core.Social
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.Study
import com.lockedin.morning.guard.Dates
import com.lockedin.morning.guard.Together
import com.lockedin.morning.ui.lock.rememberStudyStart
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** While the app is open: looks for invites, and starts my timer when the friend says yes. */
@Composable
fun RoomWatch(onCards: Boolean) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val start = rememberUpdatedState(rememberStudyStart())
    val cards = rememberUpdatedState(onCards)
    val on = watch { Social.on }
    LaunchedEffect(on) {
        if (on) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    Together.onScreen = cards.value
                    if (!Study.on()) try {
                        val all = Together.load()
                        Together.news(ctx, all, !cards.value)
                        // Only soon after the "yes". Later, the card has a button.
                        val r = all.firstOrNull { Together.ready(it) && !it.date && (it.startAgo ?: 999) < 120 }
                        if (r != null && !Study.on() && !Guard.lessonHolding()) start.value(kindOf(r), chosenSubject(), r.sec, r)
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
                    delay(if (Together.rooms.value.any { Together.waiting(it) }) 3000 else 15_000)
                }
            } finally { Together.onScreen = false }
        }
    }
}

internal fun kindOf(r: Social.Room) = if (r.silent) Study.SILENT else Study.TIMER
internal fun how(r: Social.Room) = "${r.sec / 60} min, " + if (r.silent) "silent study" else "plain timer"

/** What waits for me now: invites, answers, rooms of my groups, and fixed times that are due or need an answer. */
class Waits(val rooms: List<Social.Room>, val halls: List<Social.Room>, val dates: List<Social.StudyDate>) {
    val any get() = rooms.isNotEmpty() || halls.isNotEmpty() || dates.isNotEmpty()
    /** Changes when there is something new. */
    val key get() = "${rooms.firstOrNull()?.id} ${halls.firstOrNull()?.id} ${dates.firstOrNull()?.id}"
}

@Composable
fun waits(): Waits {
    val rooms by Together.rooms.collectAsState()
    val halls by Together.halls.collectAsState()
    val dates by Dates.list.collectAsState()
    var due by remember { mutableStateOf(Dates.dueNow()) }
    LaunchedEffect(dates) { while (true) { due = Dates.dueNow(); delay(5000) } }
    // The friend is there already: their card has the button.
    return Waits(rooms, halls, dates.filter { d -> !d.accepted && !d.mine || due.any { it.id == d.id } && rooms.none { it.friendId == d.friendId && Together.ready(it) } })
}

@Composable
fun RoomCards(w: Waits) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    w.rooms.forEach { RoomCard(it) }
    w.halls.forEach { HallCard(it) }
    w.dates.forEach { DateNowCard(it) }
}

@Composable
private fun RoomCard(r: Social.Room) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val start = rememberStudyStart()
    var busy by remember(r.id, r.me, r.them) { mutableStateOf(false) }
    fun go(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { Toast.makeText(ctx, (e as? Social.SocialError)?.message ?: "The server did not answer. Try again.", Toast.LENGTH_SHORT).show() }
            try { if (!Study.on()) Together.load() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
            busy = false
        }
    }
    fun yes(kind: String) {
        if (Study.on()) { Toast.makeText(ctx, "Finish your study first.", Toast.LENGTH_SHORT).show(); return }
        start.mic(kind) { go { Social.answerRoom(r.id, true)?.let { start(kind, chosenSubject(), it.sec, it) } } }
    }
    fun no() = go { Social.answerRoom(r.id, false) }

    AppCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.emoji, fontSize = 34.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(when {
                    Together.asksMe(r) -> "${r.name} wants to study with you"
                    Together.ready(r) -> if (r.date) "${r.name} is ready" else "${r.name} said yes"
                    r.them == "no" -> "${r.name} cannot study now"
                    else -> "Waiting for ${r.name}"
                }, style = MaterialTheme.typography.titleMedium)
                Text(when {
                    Together.asksMe(r) -> "Now: ${how(r)}. Both timers start, and you see each other's timer."
                    Together.ready(r) -> "Their timer is on. Start yours."
                    r.them == "no" -> "Ask again later, or start alone."
                    else -> "${how(r)}. They get a notice when they use their phone. Both timers start when they say yes. The invite ends in ${(15 - r.askedAgo / 60).coerceAtLeast(1)} min."
                }, style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
        when {
            Together.asksMe(r) -> {
                Spacer(Modifier.height(12.dp))
                BigButton("Study now", enabled = !busy, height = 50.dp) { yes(kindOf(r)) }
                FlowRowButtons {
                    if (r.silent) TextButton(onClick = { yes(Study.TIMER) }, enabled = !busy) { Text("Use the plain timer") }
                    TextButton(onClick = { no() }, enabled = !busy) { Text("Not now", color = extra.muted) }
                }
            }
            Together.ready(r) -> {
                Spacer(Modifier.height(12.dp))
                BigButton("Start ${r.sec / 60} min", enabled = !busy, height = 50.dp) { start(kindOf(r), chosenSubject(), r.sec, r) }
                TextButton(onClick = { no() }, enabled = !busy) { Text("Not now", color = extra.muted) }
            }
            r.them == "no" -> TextButton(onClick = { no() }, enabled = !busy) { Text("OK") }
            else -> {
                // The timer can start by itself only while this screen is on.
                val view = LocalView.current
                DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
                FlowRowButtons {
                    TextButton(onClick = {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Social.roomInviteText(r.sec / 60)), "Tell ${r.name}"))
                    }) { Text("Send them a message") }
                    TextButton(onClick = { no() }, enabled = !busy) { Text("Take it back", color = extra.muted) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowButtons(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { content() }

/** Asks a friend: who, how long and how. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskDialog(minutes: Int, kind0: String, friend: String? = null, onFriends: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val start = rememberStudyStart()
    val list by Social.friends.collectAsState()
    val friends = list?.filter { !it.me }
    var who by remember { mutableStateOf(friend) }
    var min by remember { mutableIntStateOf(minutes) }
    var kind by remember { mutableStateOf(kind0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val on = Social.on
    LaunchedEffect(Unit) {
        if (on && list == null) try { Social.refresh() } catch (e: Exception) { error = e.message }
    }
    LaunchedEffect(friends) { if (who == null) who = friends?.singleOrNull()?.id }
    val none = !on || friends?.isEmpty() == true
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study with a friend") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (none) Text("Add a friend first. You both need Locked In with Friends turned on.")
                else {
                    Text("When they say yes, both timers start. You see each other's timer, and when one of you stops early.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                    Spacer(Modifier.height(14.dp))
                    if (friends == null) Text(error ?: "Loading your friends…", style = MaterialTheme.typography.bodyMedium)
                    else Chips { friends.forEach { p -> SelectChip("${p.emoji} ${p.name}", p.id == who) { who = p.id } } }
                    Spacer(Modifier.height(14.dp))
                    Chips { (listOf(10, 20, 30, 45, 60, 90) + minutes).distinct().sorted().forEach { m -> SelectChip("$m min", m == min) { min = m } } }
                    Spacer(Modifier.height(14.dp))
                    Chips {
                        SelectChip("🤫 Silent study", kind == Study.SILENT) { kind = Study.SILENT }
                        SelectChip("⏱️ Plain timer", kind == Study.TIMER) { kind = Study.TIMER }
                    }
                    if (friends != null) error?.let { Text(it, color = Brand.Rose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
                }
            }
        },
        confirmButton = {
            if (none) TextButton(onClick = onFriends) { Text("Open Friends") }
            else TextButton(enabled = !busy && friends?.any { it.id == who } == true, onClick = {
                if (Study.on()) error = "Finish your study first."
                else start.mic(kind) {
                    busy = true; error = null
                    scope.launch {
                        try { Social.askRoom(who!!, min * 60, kind == Study.SILENT); Together.load(); onClose() }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { error = (e as? Social.SocialError)?.message ?: "The server did not answer. Try again." }
                        busy = false
                    }
                }
            }) { Text("Ask") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** The friend's timer, on the study screen and on the "done" screen. */
@Composable
fun FriendTimer(modifier: Modifier = Modifier) {
    val r = Together.with.collectAsState().value ?: return
    if (r.hall) return HallTimers(r, modifier)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(1000) } }
    val f = Together.friend(r, now)
    val color = when (f.state) {
        Together.Is.RUNS, Together.Is.DONE -> Brand.Mint
        Together.Is.STOPPED, Together.Is.LEFT -> Brand.Rose
        else -> extra.muted
    }
    val left = Time.clock(r.sec - f.sec)
    AppCard(modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(f.sec / r.sec.toFloat(), Modifier.size(52.dp), color = color, stroke = 5.dp) { Text(r.emoji, fontSize = 22.sp) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(when (f.state) {
                    Together.Is.COMING -> "Not here yet"
                    Together.Is.RUNS -> "Studying · $left left"
                    Together.Is.STOPPED -> "Timer stopped · $left left"
                    Together.Is.DONE -> "Done ✓ ${r.sec / 60} min"
                    Together.Is.LEFT -> "Stopped early, after " + if (f.sec < 60) "${f.sec} s" else "${f.sec / 60} of ${r.sec / 60} min"
                    Together.Is.LOST -> "No signal · $left left"
                }, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
    }
}
