package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.core.Social
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.OneLine
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

val AVATARS = listOf("🙂", "😎", "🦊", "🐼", "🐯", "🦁", "🐸", "🐙", "🦉", "🐺", "🐲", "🚀", "⚡", "🔥", "🌱", "🎯", "🧠", "📚")
private val CHEERS = listOf("👏", "🔥", "💪", "🧠", "🚀", "🏆")

@Composable
fun FriendsScreen(pad: PaddingValues, onSettings: () -> Unit) {
    val on = watch { Social.on }
    if (!on) JoinPane(pad) else SocialPane(pad, onSettings)
}

/** First visit: pick a name and an emoji, then turn friends on. */
@Composable
private fun JoinPane(pad: PaddingValues) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(App.settings.socialName.ifBlank { App.settings.name }.take(24)) }
    var emoji by remember { mutableStateOf(App.settings.socialEmoji) }
    var busy by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Friends", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.statusBarsPadding().padding(top = 12.dp, bottom = 12.dp))
            Town(Modifier.fillMaxWidth().height(170.dp).clip(MaterialTheme.shapes.large))
            Text("Learn with friends", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            Text("See who is up and studying, and cheer them on. Each week you also join a league of 20 learners. The top 5 go up on Monday.", color = extra.muted)
        }
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Text("Your name", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(name, { name = it.take(24) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("A name friends know") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                Spacer(Modifier.height(14.dp))
                Text("Your emoji", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                EmojiPicker(emoji) { emoji = it }
            }
        }
        item {
            BigButton(if (busy) "Joining…" else "Turn on friends", enabled = !busy && name.isNotBlank()) {
                busy = true
                scope.launch {
                    try { Social.join(name.trim(), emoji) }
                    catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Could not join", Toast.LENGTH_LONG).show() }
                    busy = false
                }
            }
        }
        item {
            Text("Only your name, emoji, streak and XP go to the server, your finished mornings if you join a challenge, and your timer when you study with a friend or a group. Notices come through Google, with no names and no text in them. Your apps, notes and screen time stay on this phone. " +
                "You can turn friends off at any time, and that deletes your data from the server.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
    }
}

@Composable
fun EmojiPicker(selected: String, onPick: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AVATARS) { e ->
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(if (e == selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else extra.cardHigh)
                    .border(2.dp, if (e == selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                    .clickable { onPick(e) },
                contentAlignment = Alignment.Center,
            ) { Text(e, fontSize = 24.sp) }
        }
    }
}

@Composable
private fun SocialPane(pad: PaddingValues, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val friends by Social.friends.collectAsState()
    val league by Social.league.collectAsState()
    val groups by Social.groups.collectAsState()
    val challenges by Social.challenges.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(0) }
    var cheers by remember { mutableStateOf<List<Social.Cheer>>(emptyList()) }
    var picked by remember { mutableStateOf<Social.Person?>(null) }
    var study by remember { mutableStateOf<Social.Person?>(null) }
    val waits = waits()
    var weekly by remember { mutableStateOf<Social.Person?>(null) }
    val code = watch { App.settings.socialCode }

    fun reload() {
        loading = true
        scope.launch {
            error = try { Social.refresh(); null } catch (e: Exception) { e.message }
            try { cheers = Social.inbox() + cheers } catch (_: Exception) {}
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.statusBarsPadding().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Friends", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                else IconButton(onClick = { reload() }) { Icon(Icons.Rounded.Refresh, "Refresh") }
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
            }
        }
        error?.let { e ->
            item { AppCard(Modifier.fillMaxWidth(), color = tone.Rose.copy(alpha = 0.15f)) { Text(e, color = tone.Rose) } }
        }
        if (cheers.isNotEmpty()) item {
            AppCard(Modifier.fillMaxWidth(), color = tone.Gold.copy(alpha = 0.15f)) {
                Text(if (cheers.any { it.note != null }) "News from friends" else "New cheers", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                cheers.takeLast(5).forEach { c ->
                    Text(if (c.note != null) "🚨  ${c.fromEmoji} ${c.name} ${c.note}" else "${c.emoji}  ${c.fromEmoji} ${c.name} cheered you on",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (waits.any) item { RoomCards(waits) }
        items(challenges, key = { "c${it.id}" }) { ChallengeCard(it) }
        item { CodeCard(code) { reload() } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Friends", tab == 0, Modifier.weight(1f)) { tab = 0 }
                SelectChip("League", tab == 1, Modifier.weight(1f)) { tab = 1 }
                SelectChip("Groups", tab == 2, Modifier.weight(1f)) { tab = 2 }
            }
        }
        if (tab == 0) {
            val list = friends
            if (list == null) item { Loading() }
            else {
                if (list.size <= 1) item {
                    Text("No friends yet. Share your code, or add a friend's code above.",
                        style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(vertical = 8.dp))
                }
                item { SectionTitle("This week") }
                itemsIndexed(list, key = { _, p -> p.id }) { i, p -> PersonRow(i + 1, p, zone = null) { if (!p.me) picked = p } }
            }
        } else if (tab == 2) {
            item { GroupForms() }
            val gs = groups
            if (gs == null) item { Loading() }
            else if (gs.isEmpty()) item {
                Text("No groups yet. Join one with a code, or make one with Pro.",
                    style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(vertical = 8.dp))
            }
            else gs.forEach { g ->
                item(key = "g${g.id}") { GroupHeader(g) }
                itemsIndexed(g.members, key = { _, p -> "g${g.id}-${p.id}" }) { i, p ->
                    PersonRow(i + 1, p, zone = null) { if (!p.me && friends?.any { it.id == p.id } == true) picked = p }
                }
            }
        } else {
            val lg = league
            if (lg == null) item { Loading() }
            else {
                item { LeagueHeader(lg) }
                val n = lg.members.size
                itemsIndexed(lg.members, key = { _, p -> "l" + p.id }) { i, p ->
                    val zone = when {
                        i < 5 && p.weekXp > 0 -> tone.Mint
                        n >= 10 && i >= n - 5 -> tone.Rose
                        else -> null
                    }
                    PersonRow(i + 1, p, zone) { if (!p.me && friends?.any { it.id == p.id } == true) picked = p }
                }
                item {
                    Text("Green: moves up on Monday. Red: moves down. Leagues fill as more people join.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
            }
        }
    }

    study?.let { p -> AskDialog(App.settings.studyMin, App.settings.studyKind, p.id, onFriends = { study = null }) { study = null } }
    weekly?.let { p -> DateDialog(p.id, App.settings.studyMin, App.settings.studyKind, onFriends = { weekly = null }) { weekly = null } }
    picked?.let { p ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("${p.emoji} ${p.name}") },
            text = {
                Column {
                    com.lockedin.morning.ui.theme.PicText("🔥 ${p.streak} day streak, Level ${p.level}, ${p.totalXp} XP", style = MaterialTheme.typography.bodyMedium)
                    Text(if (p.lessonToday) "Did today's lesson ✓" else "No lesson yet today", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    val isPartner = friends?.firstOrNull { it.id == p.id }?.partner == true
                    Spacer(Modifier.height(10.dp))
                    Text(if (isPartner) "🤝 Your accountability partner. They get a notice when you give up early."
                        else "An accountability partner gets a notice when you use the emergency exit or end focus early.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    TextButton(onClick = {
                        if (!isPartner && !com.lockedin.morning.core.Pro.active) { picked = null; openPro() }
                        else scope.launch {
                            val msg = try { Social.setPartner(if (isPartner) null else p.id); if (isPartner) "Partner removed" else "${p.name} is your partner now" } catch (x: Exception) { x.message }
                            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                            picked = null
                        }
                    }) {
                        Text(if (isPartner) "Stop being partners" else "Make accountability partner")
                        if (!isPartner && !com.lockedin.morning.core.Pro.active) { Spacer(Modifier.width(6.dp)); ProBadge() }
                    }
                    TextButton(onClick = { picked = null; study = p }) { com.lockedin.morning.ui.theme.PicText("📖 Study together now") }
                    TextButton(onClick = { picked = null; weekly = p }) { com.lockedin.morning.ui.theme.PicText("📅 Study together each week") }
                    if (challenges.none { it.friendId == p.id }) {
                        Text("Both of you do the morning lock for 7 days. Each of you sees the other's days.",
                            style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
                        TextButton(onClick = {
                            picked = null
                            scope.launch {
                                val msg = try { Social.askChallenge(p.id); "Challenge sent to ${p.name}" } catch (x: Exception) { x.message }
                                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                            }
                        }) { com.lockedin.morning.ui.theme.PicText("☀️ Start a 7-day morning challenge") }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Send a cheer", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CHEERS.forEach { e ->
                            Box(Modifier.size(42.dp).clip(CircleShape).background(extra.cardHigh).clickable {
                                scope.launch {
                                    val msg = try { Social.cheer(p.id, e); "Sent $e to ${p.name}" } catch (x: Exception) { x.message }
                                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                                }
                                picked = null
                            }, contentAlignment = Alignment.Center) { Text(e, fontSize = 22.sp) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text("Close") } },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch { try { Social.removeFriend(p.id) } catch (x: Exception) { Toast.makeText(ctx, x.message, Toast.LENGTH_SHORT).show() } }
                    picked = null
                }) { Text("Remove friend", color = tone.Rose) }
            },
        )
    }
}

/** One 7-day morning challenge: an invite, a wait, or two rows of days. */
@Composable
private fun ChallengeCard(c: Social.Challenge) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var stop by remember { mutableStateOf(false) }
    val lockOn = watch { App.settings.morningLock }
    fun answer(yes: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                Social.answerChallenge(c.id, yes)
                if (yes && !App.settings.morningLock) com.lockedin.morning.guard.Morning.setOn(true)
            } catch (e: Exception) { Toast.makeText(ctx, e.message, Toast.LENGTH_SHORT).show() }
            busy = false
        }
    }
    AppCard(Modifier.fillMaxWidth()) {
        com.lockedin.morning.ui.theme.PicText("☀️ Morning challenge with ${c.emoji} ${c.name}", style = MaterialTheme.typography.titleMedium)
        val start = c.start?.let { Time.parse(it) }
        when {
            start == null && c.mine -> {
                Text("Waiting for ${c.name} to say yes.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                TextButton(onClick = { answer(false) }, enabled = !busy) { Text("Take it back") }
            }
            start == null -> {
                Text("Both of you do the morning lock for 7 days. It starts tomorrow." + if (!lockOn) " If you accept, your morning lock turns on: ${App.settings.morningMin} minutes." else "",
                    style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                Spacer(Modifier.height(10.dp))
                BigButton("Accept", enabled = !busy, height = 48.dp) { answer(true) }
                TextButton(onClick = { answer(false) }, enabled = !busy) { Text("No, thank you") }
            }
            else -> {
                val today = Time.todayDate()
                val day = (today.toEpochDay() - start.toEpochDay()).toInt() + 1
                val over = day > 7
                Text(when {
                    over -> if (c.me.size == 7 && c.them.size == 7) "🎉 You both did all 7 days!" else "Finished: you ${c.me.size} of 7, ${c.name} ${c.them.size} of 7."
                    day < 1 -> "It starts tomorrow."
                    else -> "Day $day of 7"
                }, style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                Spacer(Modifier.height(8.dp))
                DayDots("You", start, c.me, today)
                DayDots(c.name, start, c.them, today)
                if (!lockOn && !over) Text("Your morning lock is off. Turn it on in Settings → Morning lock.", color = tone.Rose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                TextButton(onClick = { if (over) answer(false) else stop = true }, enabled = !busy) { Text(if (over) "Clear" else "Stop the challenge") }
            }
        }
    }
    if (stop) AlertDialog(
        onDismissRequest = { stop = false },
        title = { Text("Stop the challenge?") },
        text = { Text("It stops for ${c.name} too.") },
        confirmButton = { TextButton(onClick = { stop = false; answer(false) }) { Text("Stop", color = tone.Rose) } },
        dismissButton = { TextButton(onClick = { stop = false }) { Text("Keep going") } },
    )
}

@Composable
private fun DayDots(name: String, start: java.time.LocalDate, done: List<String>, today: java.time.LocalDate) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        (0L..6L).forEach { i ->
            val d = start.plusDays(i)
            val ok = Time.format(d) in done
            Box(Modifier.padding(start = 6.dp).size(24.dp).clip(CircleShape)
                .background(if (ok) tone.Mint else if (d.isBefore(today)) tone.Rose.copy(alpha = 0.25f) else extra.cardHigh), contentAlignment = Alignment.Center) {
                Text(if (ok) "✓" else if (d.isBefore(today)) "✕" else "", fontSize = 12.sp, color = if (ok) Brand.Ink else extra.muted)
            }
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
private fun CodeCard(code: String, onAdded: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var add by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun submit() {
        if (add.isBlank() || busy) return
        busy = true
        scope.launch {
            val msg = try { val p = Social.addFriend(add); add = ""; onAdded(); "${p.emoji} ${p.name} is now your friend" } catch (e: Exception) { e.message }
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            busy = false
        }
    }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your friend code", style = MaterialTheme.typography.titleSmall, color = extra.muted)
                Text(code, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, letterSpacing = 4.sp,
                    modifier = Modifier.clickable {
                        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Friend code", code))
                        Toast.makeText(ctx, "Code copied", Toast.LENGTH_SHORT).show()
                    })
            }
            Pill("Share", filled = true, modifier = Modifier.clickable {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, Social.inviteText()), "Invite a friend"))
            })
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(add, { add = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6) }, singleLine = true,
                modifier = Modifier.weight(1f), placeholder = { Text("Friend's code") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }))
            Spacer(Modifier.width(10.dp))
            BigButton(if (busy) "…" else "Add", Modifier.width(84.dp), enabled = add.length == 6 && !busy, height = 52.dp) { submit() }
        }
    }
}

@Composable
private fun LeagueHeader(lg: Social.League) {
    val endsIn = remember(lg.ends) { Social.minutesAgo(lg.ends)?.let { -it } ?: 0 }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.lockedin.morning.ui.theme.Medal("🥇", 48.dp, TIER_COLORS[lg.tier.coerceIn(0, 5)])
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${Progress.TIERS[lg.tier.coerceIn(0, 5)]} league", style = MaterialTheme.typography.titleLarge)
                Text("${lg.members.size} learners, ends in ${endsIn / 1440}d ${(endsIn % 1440) / 60}h",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
}

@Composable
private fun PersonRow(rank: Int, p: Social.Person, zone: Color?, onClick: () -> Unit) {
    val bg = if (p.me) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else extra.card
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$rank", style = MaterialTheme.typography.titleMedium, color = zone ?: extra.muted,
            modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
        Box(Modifier.size(40.dp).clip(CircleShape).background(extra.cardHigh), contentAlignment = Alignment.Center) { Text(p.emoji, fontSize = 22.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OneLine(if (p.me) "${p.name} (you)" else p.name, style = MaterialTheme.typography.titleSmall)
            OneLine("🔥 ${p.streak}, Lv ${p.level}" + (if (p.lessonToday) ", lesson ✓" else "") + (if (!p.me) ", ${Social.seen(p.lastSeen)}" else ""),
                style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        Text("${p.weekXp} XP", style = MaterialTheme.typography.titleSmall, color = tone.Gold)
    }
}

/** Join a group with a code, or (Pro) make one. */
@Composable
private fun GroupForms() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun go(block: suspend () -> String) {
        busy = true
        scope.launch {
            val msg = try { block() } catch (e: Exception) { e.message }
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            busy = false
        }
    }
    AppCard(Modifier.fillMaxWidth()) {
        Text("Study groups are private weekly boards with people you pick.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(code, { code = it.uppercase().take(6) }, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Group code") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
            Spacer(Modifier.width(8.dp))
            TextButton(enabled = code.length == 6 && !busy, onClick = { go { Social.joinGroup(code); code = ""; "You joined the group" } }) { Text("Join") }
        }
        Spacer(Modifier.height(8.dp))
        if (com.lockedin.morning.core.Pro.active) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(name, { name = it.take(30) }, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("New group name") })
                Spacer(Modifier.width(8.dp))
                TextButton(enabled = name.isNotBlank() && !busy, onClick = { go { val c = Social.createGroup(name.trim()); name = ""; "Group made. The code is $c" } }) { Text("Make") }
            }
        } else ProHint("Pro lets you make your own groups. Anyone can join one.")
    }
}

@Composable
private fun GroupHeader(g: Social.Group) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(g.name, style = MaterialTheme.typography.titleMedium)
            Text("Code ${g.code}, ${g.members.size} ${if (g.members.size == 1) "person" else "people"}, this week", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        TextButton(onClick = {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, Social.groupInviteText(g)), "Invite to ${g.name}"))
        }) { Text("Invite") }
        TextButton(onClick = { leaving = true }) { Text("Leave", color = tone.Rose) }
    }
    var study by remember { mutableStateOf(false) }
    com.lockedin.morning.ui.theme.GhostButton("📖 Study with this group", Modifier.padding(vertical = 6.dp)) { study = true }
    if (study) HallDialog(App.settings.studyMin, App.settings.studyKind, g.id, onFriends = { study = false }) { study = false }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Leave ${g.name}?") },
        text = { Text("You can join again later with the code ${g.code}.") },
        confirmButton = { TextButton(onClick = {
            leaving = false
            scope.launch { try { Social.leaveGroup(g.id) } catch (e: Exception) { Toast.makeText(ctx, e.message, Toast.LENGTH_SHORT).show() } }
        }) { Text("Leave", color = tone.Rose) } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Cancel") } },
    )
}
