package com.lockedin.morning.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.core.Updater
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val s = App.settings
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    watch { 0 } // re-read settings whenever one changes
    var pickApps by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp)) {
            item {
                Group("Appearance") { Column(Modifier.padding(vertical = 6.dp)) { com.lockedin.morning.ui.theme.ThemePicker() } }
                Group("Daily lesson") {
                    SwitchRow("Lock the phone to a daily lesson", s.lessonLock, "Your first unlock in the time window opens a lesson.") { s.lessonLock = it }
                    IntSlider("Starts from", s.windowStartHour, 0..23, format = { Time.hhmm(it * 60) }) { s.windowStartHour = it.coerceAtMost(s.windowEndHour - 1) }
                    IntSlider("Until", s.windowEndHour, 1..24, format = { Time.hhmm(it * 60) }) { s.windowEndHour = it.coerceAtLeast(s.windowStartHour + 1) }
                    IntSlider("Wait if an alarm is due within", s.alarmBufferMin, 0..240, step = 30, format = { "${it} min" }) { s.alarmBufferMin = it }
                    Text("Video length", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LENGTH_PRESETS.forEach { (name, lo, hi) ->
                            SelectChip("$name · $lo–${if (hi >= 240) "240" else hi}m", s.minMinutes == lo && s.maxMinutes == hi) { s.minMinutes = lo; s.maxMinutes = hi }
                        }
                    }
                    IntSlider("Videos per lesson", s.videosPerSession, 1..4) { s.videosPerSession = it }
                    IntSlider("Quiz questions (most)", s.quizQuestions, 3..15) { s.quizQuestions = it }
                    IntSlider("Score needed to pass", s.passPercent, 50..100, step = 5, format = { "$it%" }) { s.passPercent = it }
                    IntSlider("Break time per lesson", s.breakMinutes, 0..30, step = 5, format = { "$it min" }) { s.breakMinutes = it }
                    IntSlider("Safety: unlock by itself after", s.maxLockMin, 30..600, step = 15, format = { "$it min" }) { s.maxLockMin = it }
                    IntSlider("Message time during a lesson", s.messagingBudgetSec / 60, 0..20, format = { "$it min" }) { s.messagingBudgetSec = it * 60 }
                }
                Group("Work or school hours") {
                    SwitchRow("No lesson lock during these hours", s.workEnabled) { s.workEnabled = it }
                    if (s.workEnabled) {
                        IntSlider("From", s.workStartMin / 30, 0..47, format = { Time.hhmm(it * 30) }) { s.workStartMin = it * 30 }
                        IntSlider("To", s.workEndMin / 30, 1..48, format = { Time.hhmm(it * 30) }) { s.workEndMin = it * 30 }
                        SwitchRow("Weekdays only", s.workWeekdaysOnly) { s.workWeekdaysOnly = it }
                    }
                }
                Group("Mindful gate") {
                    SwitchRow("Pause before distracting apps", s.gateEnabled, "A short breathing pause and a choice before the app opens.") { s.gateEnabled = it }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { pickApps = true }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Distracting apps", style = MaterialTheme.typography.titleSmall)
                            Text("${s.gatedApps.size} chosen", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                        Text("Choose", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                    IntSlider("Pause on the first open", s.gateBaseSec, 3..20, format = { "$it s" }) { s.gateBaseSec = it }
                    IntSlider("Extra pause per open today", s.gateGrowSec, 0..10, format = { "+$it s" }) { s.gateGrowSec = it }
                    SwitchRow("Screen-time bank", s.bankEnabled, "Time in distracting apps spends minutes you earn by learning.") { s.bankEnabled = it }
                    if (s.bankEnabled) {
                        IntSlider("Free minutes each day", s.bankFreeMin, 0..120, step = 5, format = { "$it min" }) { s.bankFreeMin = it }
                        IntSlider("Earned per lesson", s.earnPerLessonMin, 5..60, step = 5, format = { "$it min" }) { s.earnPerLessonMin = it }
                        IntSlider("Earned per right review card", s.earnPerCardSec, 0..120, step = 15, format = { "$it s" }) { s.earnPerCardSec = it }
                    }
                    SwitchRow("Block YouTube Shorts (experimental)", s.blockShorts, "Leaves the Shorts player as soon as it opens.") { s.blockShorts = it }
                    SwitchRow("Block Instagram Reels (experimental)", s.blockReels, "May stop working when Instagram updates.") { s.blockReels = it }
                }
                Group("AI (optional, your own free keys)") {
                    Text("AI writes your notes, quiz and flashcards, and grades \"explain it back\". Without a key, a simpler built-in quiz is used.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(bottom = 8.dp))
                    KeyField("Gemini key (recommended, free)", "aistudio.google.com/apikey", s.geminiKey, "Gemini") { s.geminiKey = it }
                    KeyField("Groq key (free)", "console.groq.com/keys", s.groqKey, "Groq") { s.groqKey = it }
                    KeyField("OpenRouter key (free models)", "openrouter.ai/keys", s.openRouterKey, "OpenRouter") { s.openRouterKey = it }
                    KeyField("Claude key (paid)", "console.anthropic.com", s.claudeKey, "Claude") { s.claudeKey = it }
                    KeyField("YouTube Data API key (optional)", "console.cloud.google.com", s.youtubeKey, null) { s.youtubeKey = it }
                }
                Group("Review") {
                    IntSlider("Target recall", s.desiredRetention, 80..95, format = { "$it%" }) { s.desiredRetention = it }
                    Text("Higher means more reviews, but you remember more.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    IntSlider("New cards per day", s.newCardsPerDay, 5..50, step = 5) { s.newCardsPerDay = it }
                    IntSlider("Daily XP goal", s.dailyXpGoal, 10..200, step = 10, format = { "$it XP" }) { s.dailyXpGoal = it }
                }
                Group("Pause Locked In") {
                    if (s.isPaused()) {
                        Text("Paused until ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(s.pausedUntil)}.",
                            style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        GhostButton("Resume now", color = Brand.Mint) { Guard.resume() }
                    } else {
                        Text("No lesson lock, no gate, no focus blocking while paused.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1 to "1 hour", 4 to "4 hours", 24 to "1 day", 72 to "3 days", 168 to "1 week").forEach { (h, label) ->
                                SelectChip(label, false) { Guard.pause(h); Toast.makeText(ctx, "Paused for $label", Toast.LENGTH_SHORT).show() }
                            }
                        }
                    }
                }
                Permissions()
                Updates()
                Group("About") {
                    Text("Locked In · build ${Updater.currentBuild(ctx)}", style = MaterialTheme.typography.titleSmall)
                    Text("Spaced review uses FSRS-6. Your data stays on this phone. AI requests go straight from your phone to the provider whose key you added.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(8.dp))
                    GhostButton("Source code on GitHub") { openUrl(ctx, "https://github.com/Crayzewastaken/Lockedin") }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }

    if (pickApps) AppPicker(onDismiss = { pickApps = false })
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    SectionTitle(title, Modifier.padding(top = 10.dp))
    AppCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 10.dp)) { content() }
}

@Composable
private fun KeyField(label: String, where: String, value: String, test: String?, onSave: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(value) { mutableStateOf(value) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.trim(); onSave(it.trim()); status = null },
            label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Get one: $where", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).clickable { openUrl(ctx, "https://$where") }.padding(vertical = 6.dp))
            if (test != null && text.isNotBlank()) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp))
                else TextButton(onClick = {
                    busy = true
                    scope.launch {
                        status = try { withContext(Dispatchers.IO) { Ai.test(test) } } catch (e: Exception) { "Failed: ${e.message?.take(120)}" }
                        busy = false
                    }
                }) { Text("Test") }
            }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Works")) Brand.Mint else Brand.Rose) }
    }
}

@Composable
private fun Permissions() {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    Group("Permissions") {
        val acc = remember(tick) { GuardService.isRunning() }
        PermRow("Accessibility service", "Needed for the lesson lock, the gate and focus mode.", acc) { openAccessibility(ctx) }
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = remember(tick) { ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
            PermRow("Notifications", "Timers and the evening streak reminder.", granted) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        val bat = remember(tick) { ignoringBattery(ctx) }
        PermRow("Run in the background", "Stops the phone from closing Locked In to save battery.", bat) { requestBattery(ctx); tick++ }
    }
}

@Composable
fun PermRow(title: String, desc: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        Spacer(Modifier.width(10.dp))
        if (ok) Text("✓ On", color = Brand.Mint, style = MaterialTheme.typography.labelLarge)
        else TextButton(onClick = onFix) { Text("Turn on") }
    }
}

@Composable
private fun Updates() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Updater.Release?>(null) }
    Group("Updates") {
        Text("You have build ${Updater.currentBuild(ctx)}.", style = MaterialTheme.typography.bodyMedium)
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(8.dp))
        val f = found
        if (f != null) {
            GhostButton("Download build ${f.build}", color = Brand.Mint) {
                if (!Updater.canInstall(ctx)) {
                    Toast.makeText(ctx, "Allow installs from Locked In, then tap again", Toast.LENGTH_LONG).show()
                    Updater.openInstallPermission(ctx)
                } else Updater.download(ctx, f)
            }
        } else {
            GhostButton("Check for updates") {
                status = "Checking…"
                scope.launch {
                    try {
                        val r = withContext(Dispatchers.IO) { Updater.latest() }
                        if (r.build > Updater.currentBuild(ctx)) { found = r; status = "Build ${r.build} is out." }
                        else status = "You're up to date."
                    } catch (e: Exception) { status = "Couldn't reach GitHub. Try again on Wi-Fi." }
                }
            }
        }
    }
}

/** Pick which installed apps get the mindful gate. */
@Composable
fun AppPicker(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s = App.settings
    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var chosen by remember { mutableStateOf(s.gatedApps) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { installedApps(ctx) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Distracting apps") },
        text = {
            val list = apps
            if (list == null) CircularProgressIndicator()
            else LazyColumn(Modifier.heightIn(max = 420.dp)) {
                val sorted = list.sortedBy { if (it.pkg in s.gatedApps) 0 else 1 }
                items(sorted, key = { it.pkg }) { a ->
                    Row(Modifier.fillMaxWidth().clickable { chosen = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (a.icon != null) Image(a.icon, null, Modifier.size(32.dp)) else Spacer(Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(a.label, Modifier.weight(1f), maxLines = 1)
                        Checkbox(checked = a.pkg in chosen, onCheckedChange = { c -> chosen = if (c) chosen + a.pkg else chosen - a.pkg })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { s.gatedApps = chosen; onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
