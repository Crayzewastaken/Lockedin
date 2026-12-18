package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.core.Social
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Dates
import com.lockedin.morning.guard.Study
import com.lockedin.morning.guard.Together
import com.lockedin.morning.ui.lock.rememberStudyStart
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun words(e: Exception) = (e as? Social.SocialError)?.message ?: "The server did not answer. Try again."

/** Does one request at a time, shows what went wrong, and then looks for news. */
@Composable
private fun rememberGo(): Pair<Boolean, (suspend () -> Unit) -> Unit> {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    return busy to { block ->
        if (!busy) {
            busy = true
            scope.launch {
                try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { Toast.makeText(ctx, words(e), Toast.LENGTH_SHORT).show() }
                try { if (!Study.on()) Together.load() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
                busy = false
            }
        }
    }
}

/** A group studies now. */
@Composable
fun HallCard(r: Social.Room) {
    val start = rememberStudyStart()
    val ctx = LocalContext.current
    val (busy, go) = rememberGo()
    fun join(kind: String) {
        if (Study.on()) { Toast.makeText(ctx, "Finish your study first.", Toast.LENGTH_SHORT).show(); return }
        start.mic(kind) { go { start(kind, chosenSubject(), r.sec, Social.joinHall(r.id)) } }
    }
    AppCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.lockedin.morning.ui.theme.Pic("👥", 32.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("${r.name} studies now", style = MaterialTheme.typography.titleMedium)
                Text(r.people.filter { it.state == "run" || it.state == "stop" }.joinToString(", ") { "${it.emoji} ${it.name}" } + ", ${how(r)}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        BigButton("Join", enabled = !busy, height = 50.dp) { join(kindOf(r)) }
        if (r.silent) TextButton(onClick = { join(Study.TIMER) }, enabled = !busy) { Text("Use the plain timer") }
    }
}

/** It is time for a fixed time, or a friend asks for one. */
@Composable
fun DateNowCard(d: Social.StudyDate) {
    val start = rememberStudyStart()
    val ctx = LocalContext.current
    val (busy, go) = rememberGo()
    AppCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.emoji, fontSize = 34.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (d.accepted) "Time to study with ${d.name}" else "${d.name} wants to study with you each week", style = MaterialTheme.typography.titleMedium)
                Text("${Dates.label(d)}, ${d.sec / 60} min, ${if (d.silent) "silent study" else "plain timer"}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                if (!d.accepted) Text("If you say yes, both phones ask you at that time.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                if (d.streak > 0) com.lockedin.morning.ui.theme.PicText("🔥 ${d.streak} in a row together", style = MaterialTheme.typography.bodySmall, color = tone.Flame)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (d.accepted) {
            fun begin(kind: String) {
                if (Study.on()) { Toast.makeText(ctx, "Finish your study first.", Toast.LENGTH_SHORT).show(); return }
                start.mic(kind) { go { start(kind, chosenSubject(), d.sec, Social.joinDate(d.id)) } }
            }
            BigButton("Start ${d.sec / 60} min", enabled = !busy, height = 50.dp) { begin(if (d.silent) Study.SILENT else Study.TIMER) }
            if (d.silent) TextButton(onClick = { begin(Study.TIMER) }, enabled = !busy) { Text("Use the plain timer") }
        } else {
            BigButton("Yes", enabled = !busy, height = 50.dp) { go { Social.answerDate(d.id, true) } }
            TextButton(onClick = { go { Social.answerDate(d.id, false) } }, enabled = !busy) { Text("No", color = extra.muted) }
        }
    }
}

/** A fixed time, in the list on the Study page. */
@Composable
fun DateCard(d: Social.StudyDate) {
    var open by remember { mutableStateOf(false) }
    var change by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val (busy, go) = rememberGo()
    AppCard(Modifier.fillMaxWidth(), onClick = { open = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.emoji, fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("${d.name}, ${d.sec / 60} min", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Dates.label(d), style = MaterialTheme.typography.bodySmall, color = extra.muted)
                if (!d.accepted) Text(if (d.mine) "Waiting for a yes" else "Waiting for your answer", style = MaterialTheme.typography.bodySmall, color = tone.Gold)
                else Text(if (d.streak > 0) "🔥 ${d.streak} in a row together" else "The streak starts when both of you study on a day", style = MaterialTheme.typography.bodySmall, color = if (d.streak > 0) tone.Flame else extra.muted)
            }
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false; sure = false },
        title = { Text("Study with ${d.name}") },
        text = {
            Column {
                Text("${Dates.label(d)}, ${d.sec / 60} min.", style = MaterialTheme.typography.bodyMedium)
                Text("A day counts when each of you studies for ${d.sec / 60} min on that day. It does not have to be at the same time. Other days do not break the streak.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
                TextButton(onClick = { open = false; change = true }) { Text("Change the days or the time") }
            }
        },
        confirmButton = { TextButton(onClick = { open = false; sure = false }) { Text("Done") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { if (sure) go { Social.answerDate(d.id, false); open = false } else sure = true }) { Text(if (sure) "Tap again to stop" else "Stop", color = tone.Rose) } },
    )
    if (change) DateDialog(d.friendId, d.sec / 60, if (d.silent) Study.SILENT else Study.TIMER, onFriends = { change = false }) { change = false }
}

/** Asks a friend for a fixed time: who, which days, when, how long and how. */
@Composable
fun DateDialog(friend: String?, minutes: Int, kind0: String, onFriends: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val list by Social.friends.collectAsState()
    val dates by Dates.list.collectAsState()
    val friends = list?.filter { !it.me }
    var who by remember { mutableStateOf(friend) }
    val old = remember { dates.firstOrNull { it.friendId == friend }?.let { Dates.local(it, java.time.Instant.ofEpochMilli(Time.now()), Time.zone()) } }
    var days by remember { mutableIntStateOf(old?.first ?: 0x1F) }
    var at by remember { mutableIntStateOf(old?.second ?: (19 * 60)) }
    var min by remember { mutableIntStateOf(minutes) }
    var kind by remember { mutableStateOf(kind0) }
    var clock by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (Social.on && list == null) try { Social.refresh() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = words(e) } }
    LaunchedEffect(friends) { if (who == null) who = friends?.singleOrNull()?.id }
    val none = !Social.on || friends?.isEmpty() == true
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study together each week") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (none) Text("Add a friend first. You both need Locked In with Friends turned on.")
                else {
                    Text("At this time, both phones ask you to study. You build a streak together.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                    Spacer(Modifier.height(14.dp))
                    if (friends == null) Text(error ?: "Loading your friends…", style = MaterialTheme.typography.bodyMedium)
                    else Chips { friends.filter { friend == null || it.id == friend }.forEach { p -> SelectChip("${p.emoji} ${p.name}", p.id == who) { who = p.id } } }
                    Spacer(Modifier.height(10.dp))
                    DayPicker(days) { if (it != 0) days = it }
                    Spacer(Modifier.height(6.dp))
                    TimeBox("Time", at, Modifier.fillMaxWidth()) { clock = true }
                    Spacer(Modifier.height(14.dp))
                    Chips { (listOf(10, 20, 30, 45, 60, 90) + minutes).distinct().sorted().forEach { m -> SelectChip("$m min", m == min) { min = m } } }
                    Spacer(Modifier.height(14.dp))
                    Chips {
                        SelectChip("🤫 Silent study", kind == Study.SILENT) { kind = Study.SILENT }
                        SelectChip("⏱️ Plain timer", kind == Study.TIMER) { kind = Study.TIMER }
                    }
                    if (who != null && friend == null && dates.any { it.friendId == who }) Text("You have a fixed time with this friend already. This changes it.", style = MaterialTheme.typography.bodySmall, color = tone.Gold, modifier = Modifier.padding(top = 10.dp))
                    if (friends != null) error?.let { Text(it, color = tone.Rose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
                }
            }
        },
        confirmButton = {
            if (none) TextButton(onClick = onFriends) { Text("Open Friends") }
            else TextButton(enabled = !busy && friends?.any { it.id == who } == true, onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        Social.askDate(who!!, days, at, min * 60, kind == Study.SILENT)
                        try { Together.load() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
                        onClose()
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = words(e) }
                    busy = false
                }
            }) { Text("Ask") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    if (clock) TimeDialog("Study time", at, { clock = false }) { at = it }
}

/** Opens a room for a group. My timer starts now, and the others can join. */
@Composable
fun HallDialog(minutes: Int, kind0: String, group: Long?, onFriends: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val start = rememberStudyStart()
    val groups by Social.groups.collectAsState()
    var id by remember { mutableStateOf(group) }
    var min by remember { mutableIntStateOf(minutes) }
    var kind by remember { mutableStateOf(kind0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (Social.on && groups == null) try { Social.loadGroups() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = words(e) } }
    LaunchedEffect(groups) { if (id == null) id = groups?.singleOrNull()?.id }
    val none = !Social.on || groups?.isEmpty() == true
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study with a group") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (none) Text("You have no group yet. Join one with a code in Friends → Groups.")
                else {
                    Text("Your timer starts now. Up to 7 others can join, and you see everyone's timer.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                    Spacer(Modifier.height(14.dp))
                    val gs = groups
                    if (gs == null) Text(error ?: "Loading your groups…", style = MaterialTheme.typography.bodyMedium)
                    else Chips { gs.filter { group == null || it.id == group }.forEach { g -> SelectChip("👥 ${g.name}", g.id == id) { id = g.id } } }
                    Spacer(Modifier.height(14.dp))
                    Chips { (listOf(10, 20, 30, 45, 60, 90) + minutes).distinct().sorted().forEach { m -> SelectChip("$m min", m == min) { min = m } } }
                    Spacer(Modifier.height(14.dp))
                    Chips {
                        SelectChip("🤫 Silent study", kind == Study.SILENT) { kind = Study.SILENT }
                        SelectChip("⏱️ Plain timer", kind == Study.TIMER) { kind = Study.TIMER }
                    }
                    if (gs != null) error?.let { Text(it, color = tone.Rose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
                }
            }
        },
        confirmButton = {
            if (none) TextButton(onClick = onFriends) { Text("Open Friends") }
            else TextButton(enabled = !busy && groups?.any { it.id == id } == true, onClick = {
                if (Study.on()) error = "Finish your study first."
                else start.mic(kind) {
                    busy = true; error = null
                    scope.launch {
                        try { val r = Social.openHall(id!!, min * 60, kind == Study.SILENT); start(kind, chosenSubject(), r.sec, r); onClose() }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { error = words(e) }
                        busy = false
                    }
                }
            }) { Text("Start") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** All timers of a group room, on the study screen and on the "done" screen. */
@Composable
fun HallTimers(r: Social.Room, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(1000) } }
    AppCard(modifier.fillMaxWidth(), padding = PaddingValues(14.dp)) {
        com.lockedin.morning.ui.theme.PicText("👥 ${r.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (r.people.isEmpty()) Text("Nobody else is here yet. Your group sees that you study, and they can join.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
        r.people.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { m ->
                    val f = Together.friend(r, m, now)
                    val color = when (f.state) {
                        Together.Is.RUNS, Together.Is.DONE -> tone.Mint
                        Together.Is.STOPPED, Together.Is.LEFT -> tone.Rose
                        else -> extra.muted
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Ring(f.sec / r.sec.toFloat(), Modifier.size(52.dp), color = color, stroke = 5.dp) { Text(m.emoji, fontSize = 22.sp) }
                        Text(m.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        Text(when (f.state) {
                            Together.Is.RUNS -> Time.clock(r.sec - f.sec)
                            Together.Is.STOPPED -> "Stopped"
                            Together.Is.DONE -> "Done ✓"
                            Together.Is.LEFT -> "Left"
                            else -> "No signal"
                        }, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
