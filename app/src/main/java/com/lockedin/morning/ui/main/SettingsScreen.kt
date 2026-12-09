package com.lockedin.morning.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Work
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
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.core.Updater
import com.lockedin.morning.data.Settings
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.ThemePicker
import com.lockedin.morning.ui.theme.Themes
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings reads that recompose this scope when any setting changes. */
@Composable
private fun live(): Settings {
    App.settings.changes.collectAsState().value
    return App.settings
}

/** One tile on the Settings home. Grouped under [group]. */
private enum class Sec(val title: String, val icon: ImageVector, val tint: Color, val group: String) {
    DAILY("Daily lesson", Icons.Rounded.School, Brand.Iris, "Learning"),
    REVIEW("Review", Icons.Rounded.Style, Brand.Mint, "Learning"),
    WORK("Work & school", Icons.Rounded.Work, Brand.Sky, "Focus"),
    GATE("Mindful gate", Icons.Rounded.SelfImprovement, Brand.Flame, "Focus"),
    BANK("Screen-time bank", Icons.Rounded.Savings, Brand.Gold, "Focus"),
    BLOCK("Shorts & Reels", Icons.Rounded.Block, Brand.Rose, "Focus"),
    LOOK("Appearance", Icons.Rounded.Palette, Brand.Iris, "Personal"),
    AI("AI keys", Icons.Rounded.AutoAwesome, Brand.Sky, "Personal"),
    PAUSE("Pause", Icons.Rounded.PauseCircle, Brand.Gold, "App"),
    PERMS("Permissions", Icons.Rounded.Shield, Brand.Mint, "App"),
    UPDATES("Updates", Icons.Rounded.SystemUpdate, Brand.Sky, "App"),
    ABOUT("About", Icons.Rounded.Info, Brand.Flame, "App"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    val open = openName?.let { n -> Sec.entries.firstOrNull { it.name == n } }
    BackHandler(enabled = open != null) { openName = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(open?.title ?: "Settings", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { if (open != null) openName = null else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        AnimatedContent(
            targetState = open,
            transitionSpec = {
                val dir = if (targetState != null) 1 else -1
                (fadeIn() + slideInHorizontally { dir * it / 8 }) togetherWith fadeOut()
            },
            modifier = Modifier.fillMaxSize().padding(pad),
            label = "settings",
        ) { sec ->
            if (sec == null) Home { openName = it.name } else Detail(sec)
        }
    }
}

// ---------- Home: a grid of tiles ----------

@Composable
private fun Home(onOpen: (Sec) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Two tiles a row on phones; more on tablets and in landscape. One only on very narrow screens.
        val usable = maxWidth - 32.dp
        val cols = when {
            usable < 280.dp -> 1
            else -> (usable / 170.dp).toInt().coerceIn(2, 4)
        }
        val groups = Sec.entries.groupBy { it.group }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp)) {
            item { StatusCard() }
            groups.forEach { (name, list) ->
                item(key = "h-$name") { SectionTitle(name, Modifier.padding(top = 14.dp, start = 4.dp)) }
                list.chunked(cols).forEachIndexed { i, row ->
                    item(key = "r-$name-$i") {
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { Tile(it, Modifier.weight(1f).fillMaxHeight()) { onOpen(it) } }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** Shows what Locked In is doing right now, at the top of Settings. */
@Composable
private fun StatusCard() {
    val s = live()
    val (title, text, color) = when {
        !GuardService.isRunning() -> Triple("Not running", "Turn on the accessibility service in Permissions.", Brand.Rose)
        s.isPaused() -> Triple("Paused", "No lesson lock, gate or blocking until you resume.", Brand.Gold)
        Guard.inWorkHours() -> Triple("Quiet hours", "Work or school time. Nothing will bother you until ${Time.hhmm(s.workEndMin)}.", Brand.Sky)
        else -> Triple("Active", "The lesson, the gate and your blockers are on.", Brand.Mint)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.13f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = color)
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun tintFor(c: Color): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) lerp(c, Color.Black, 0.3f) else c

@Composable
private fun Tile(sec: Sec, modifier: Modifier, onClick: () -> Unit) {
    val (summary, on) = summary(sec)
    val tint = tintFor(sec.tint)
    AppCard(modifier.heightIn(min = 120.dp), padding = PaddingValues(14.dp), onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(sec.tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Icon(sec.icon, null, tint = tint, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.weight(1f))
            if (on != null) {
                Box(Modifier.padding(top = 4.dp).size(9.dp).clip(CircleShape).background(if (on) extra.success else extra.stroke))
            }
        }
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.weight(1f))
        Text(sec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(summary, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Short live summary for a tile, plus on/off (null when the tile has no on/off state). */
@Composable
private fun summary(sec: Sec): Pair<String, Boolean?> {
    val s = live()
    val ctx = LocalContext.current
    return when (sec) {
        Sec.DAILY -> (if (s.lessonLock) "${Time.hhmm(s.windowStartHour * 60)}–${Time.hhmm(s.windowEndHour * 60)}" else "Lock is off") to s.lessonLock
        Sec.REVIEW -> "${s.newCardsPerDay} new a day · ${s.dailyXpGoal} XP goal" to null
        Sec.WORK -> (if (s.workEnabled) "${Time.hhmm(s.workStartMin)}–${Time.hhmm(s.workEndMin)} · ${daysLabel(s.workDayMask())}" else "Off") to s.workEnabled
        Sec.GATE -> (if (s.gateEnabled) "${s.gatedApps.size} apps · ${s.gateBaseSec}s pause" else "Off") to s.gateEnabled
        Sec.BANK -> (if (s.bankEnabled) "${s.bankFreeMin} free min a day" else "Off") to s.bankEnabled
        Sec.BLOCK -> (listOfNotNull("Shorts".takeIf { s.blockShorts }, "Reels".takeIf { s.blockReels }).joinToString(" + ").ifEmpty { "Off" }) to (s.blockShorts || s.blockReels)
        Sec.LOOK -> "${Themes.MODES.firstOrNull { it.first == s.themeMode }?.second ?: "System"} · ${if (s.accent == "dynamic") "Wallpaper" else Themes.accent(s.accent).name}" to null
        Sec.AI -> {
            val n = listOf(s.geminiKey, s.groqKey, s.openRouterKey, s.claudeKey).count { it.isNotBlank() }
            (if (n == 0) "Not set up · built-in quiz" else "$n key${if (n > 1) "s" else ""} added") to (n > 0)
        }
        Sec.PAUSE -> (if (s.isPaused()) "Paused" else "Running") to !s.isPaused()
        Sec.PERMS -> {
            val list = permStates(ctx)
            val ok = list.count { it }
            (if (ok == list.size) "All on" else "$ok of ${list.size} on") to (ok == list.size)
        }
        Sec.UPDATES -> "Build ${Updater.currentBuild(ctx)}" to null
        Sec.ABOUT -> "Privacy and source" to null
    }
}

private fun permStates(ctx: android.content.Context): List<Boolean> = buildList {
    add(GuardService.isRunning())
    if (Build.VERSION.SDK_INT >= 33) add(ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    add(ignoringBattery(ctx))
}

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")
private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

private fun daysLabel(mask: Int): String = when (mask and 0x7F) {
    0x7F -> "Every day"
    0x1F -> "Mon–Fri"
    0x60 -> "Weekends"
    0 -> "No days"
    else -> (0..6).filter { mask and (1 shl it) != 0 }.joinToString(" ") { DAY_NAMES[it] }
}

// ---------- Detail pages ----------

@Composable
private fun Detail(sec: Sec) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp)) {
        item {
            when (sec) {
                Sec.DAILY -> DailyPage()
                Sec.REVIEW -> ReviewPage()
                Sec.WORK -> WorkPage()
                Sec.GATE -> GatePage()
                Sec.BANK -> BankPage()
                Sec.BLOCK -> BlockPage()
                Sec.LOOK -> Card(null) { ThemePicker() }
                Sec.AI -> AiPage()
                Sec.PAUSE -> PausePage()
                Sec.PERMS -> Permissions()
                Sec.UPDATES -> Updates()
                Sec.ABOUT -> AboutPage()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A titled card on a detail page. */
@Composable
private fun Card(title: String?, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) SectionTitle(title, Modifier.padding(top = 8.dp, start = 4.dp)) else Spacer(Modifier.height(8.dp))
    AppCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), content = content)
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(vertical = 4.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyPage() {
    Card("Lock") {
        val s = live()
        SwitchRow("Lock the phone to a daily lesson", s.lessonLock, "Your first unlock in the time window opens a lesson.") { s.lessonLock = it }
        IntSlider("Starts from", s.windowStartHour, 0..23, format = { Time.hhmm(it * 60) }) { s.windowStartHour = it.coerceAtMost(s.windowEndHour - 1) }
        IntSlider("Until", s.windowEndHour, 1..24, format = { Time.hhmm(it * 60) }) { s.windowEndHour = it.coerceAtLeast(s.windowStartHour + 1) }
        IntSlider("Wait if an alarm is due within", s.alarmBufferMin, 0..240, step = 30, format = { "$it min" }) { s.alarmBufferMin = it }
    }
    Card("Videos") {
        val s = live()
        Text("Video length", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LENGTH_PRESETS.forEach { (name, lo, hi) ->
                SelectChip("$name · $lo–${if (hi >= 240) "240" else hi}m", s.minMinutes == lo && s.maxMinutes == hi) { s.minMinutes = lo; s.maxMinutes = hi }
            }
        }
        Spacer(Modifier.height(6.dp))
        IntSlider("Videos per lesson", s.videosPerSession, 1..4) { s.videosPerSession = it }
    }
    Card("Quiz") {
        val s = live()
        IntSlider("Quiz questions (most)", s.quizQuestions, 3..15) { s.quizQuestions = it }
        IntSlider("Score needed to pass", s.passPercent, 50..100, step = 5, format = { "$it%" }) { s.passPercent = it }
    }
    Card("Limits") {
        val s = live()
        IntSlider("Break time per lesson", s.breakMinutes, 0..30, step = 5, format = { "$it min" }) { s.breakMinutes = it }
        IntSlider("Message time during a lesson", s.messagingBudgetSec / 60, 0..20, format = { "$it min" }) { s.messagingBudgetSec = it * 60 }
        IntSlider("Safety: unlock by itself after", s.maxLockMin, 30..600, step = 15, format = { "$it min" }) { s.maxLockMin = it }
    }
}

@Composable
private fun ReviewPage() {
    Card(null) {
        val s = live()
        IntSlider("Target recall", s.desiredRetention, 80..95, format = { "$it%" }) { s.desiredRetention = it }
        Hint("Higher means more reviews, but you remember more.")
        IntSlider("New cards per day", s.newCardsPerDay, 5..50, step = 5) { s.newCardsPerDay = it }
        IntSlider("Daily XP goal", s.dailyXpGoal, 10..200, step = 10, format = { "$it XP" }) { s.dailyXpGoal = it }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkPage() {
    var picking by remember { mutableStateOf<String?>(null) } // "start" or "end"
    Card(null) {
        val s = live()
        SwitchRow("Quiet during work or school", s.workEnabled,
            "In these hours, Locked In does not lock, gate, block or remind you.") { s.workEnabled = it }
    }
    Card("Hours") {
        val s = live()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeBox("Starts", s.workStartMin, Modifier.weight(1f).fillMaxHeight()) { picking = "start" }
            TimeBox("Ends", s.workEndMin, Modifier.weight(1f).fillMaxHeight()) { picking = "end" }
        }
        when {
            s.workStartMin == s.workEndMin -> Hint("The start and the end are the same. Pick a different end time.")
            s.workEndMin < s.workStartMin -> Hint("Runs overnight. It ends at ${Time.hhmm(s.workEndMin)} the next day.")
            else -> Hint("Tap a time to change it.")
        }
    }
    Card("Days") {
        val s = live()
        val mask = s.workDayMask()
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DAY_LETTERS.forEachIndexed { i, letter ->
                val on = mask and (1 shl i) != 0
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .border(1.5.dp, if (on) MaterialTheme.colorScheme.primary else extra.stroke, RoundedCornerShape(12.dp))
                        .clickable { s.workDays = mask xor (1 shl i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(letter, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        FlowRow(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Mon–Fri" to 0x1F, "Every day" to 0x7F, "Weekends" to 0x60).forEach { (label, m) ->
                SelectChip(label, mask == m) { s.workDays = m }
            }
        }
    }
    Card(null) {
        val s = live()
        val now = Guard.inWorkHours()
        Text(if (now) "Quiet right now." else if (s.workEnabled) "Not in quiet hours right now." else "Quiet hours are off.",
            style = MaterialTheme.typography.titleSmall, color = if (now) Brand.Sky else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(vertical = 6.dp))
        Hint("A focus session that you start yourself still runs in quiet hours.")
    }

    picking?.let { which ->
        val s = App.settings
        TimeDialog(if (which == "start") "Quiet hours start" else "Quiet hours end",
            if (which == "start") s.workStartMin else s.workEndMin,
            onDismiss = { picking = null }) { if (which == "start") s.workStartMin = it else s.workEndMin = it }
    }
}

@Composable
private fun TimeBox(label: String, minutes: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = extra.muted)
        }
        Spacer(Modifier.height(4.dp))
        Text(Time.hhmm(minutes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Clock dial on normal screens; typed input on narrow screens or with large text. The user can switch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, minutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val state = rememberTimePickerState(minutes / 60 % 24, minutes % 60, android.text.format.DateFormat.is24HourFormat(ctx))
    val small = LocalConfiguration.current.screenWidthDp < 360 || LocalConfiguration.current.screenHeightDp < 600 || LocalDensity.current.fontScale > 1.3f
    var typed by rememberSaveable { mutableStateOf(small) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { typed = !typed }) {
                    Icon(if (typed) Icons.Rounded.Schedule else Icons.Rounded.Keyboard, if (typed) "Use the clock" else "Type the time")
                }
            }
        },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (typed) TimeInput(state) else TimePicker(state)
            }
        },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GatePage() {
    var pickApps by remember { mutableStateOf(false) }
    Card(null) {
        val s = live()
        SwitchRow("Pause before distracting apps", s.gateEnabled, "A short breathing pause and a choice before the app opens.") { s.gateEnabled = it }
    }
    Card("Apps") {
        val s = live()
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { pickApps = true }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Distracting apps", style = MaterialTheme.typography.titleSmall)
                Text("${s.gatedApps.size} chosen", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Text("Choose", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
    Card("Pause length") {
        val s = live()
        IntSlider("Pause on the first open", s.gateBaseSec, 3..20, format = { "$it s" }) { s.gateBaseSec = it }
        IntSlider("Extra pause per open today", s.gateGrowSec, 0..10, format = { "+$it s" }) { s.gateGrowSec = it }
    }
    if (pickApps) AppPicker(onDismiss = { pickApps = false })
}

@Composable
private fun BankPage() {
    Card(null) {
        val s = live()
        SwitchRow("Screen-time bank", s.bankEnabled, "Time in distracting apps spends minutes you earn by learning.") { s.bankEnabled = it }
    }
    Card("Minutes") {
        val s = live()
        IntSlider("Free minutes each day", s.bankFreeMin, 0..120, step = 5, format = { "$it min" }) { s.bankFreeMin = it }
        IntSlider("Earned per lesson", s.earnPerLessonMin, 5..60, step = 5, format = { "$it min" }) { s.earnPerLessonMin = it }
        IntSlider("Earned per right review card", s.earnPerCardSec, 0..120, step = 15, format = { "$it s" }) { s.earnPerCardSec = it }
        if (!s.bankEnabled) Hint("Turn on the bank to use these.")
    }
}

@Composable
private fun BlockPage() {
    Card(null) {
        val s = live()
        SwitchRow("Block YouTube Shorts", s.blockShorts, "Leaves the Shorts player as soon as it opens.") { s.blockShorts = it }
        SwitchRow("Block Instagram Reels", s.blockReels, "May stop working when Instagram updates.") { s.blockReels = it }
        Hint("Experimental. These need the accessibility service.")
    }
}

@Composable
private fun AiPage() {
    Card(null) {
        Hint("AI writes your notes, quiz and flashcards, and grades \"explain it back\". Without a key, a simpler built-in quiz is used.")
    }
    Card("Keys") {
        val s = live()
        KeyField("Gemini key (recommended, free)", "aistudio.google.com/apikey", s.geminiKey, "Gemini") { s.geminiKey = it }
        KeyField("Groq key (free)", "console.groq.com/keys", s.groqKey, "Groq") { s.groqKey = it }
        KeyField("OpenRouter key (free models)", "openrouter.ai/keys", s.openRouterKey, "OpenRouter") { s.openRouterKey = it }
        KeyField("Claude key (paid)", "console.anthropic.com", s.claudeKey, "Claude") { s.claudeKey = it }
    }
    Card("Video search") {
        val s = live()
        KeyField("YouTube Data API key (optional)", "console.cloud.google.com", s.youtubeKey, null) { s.youtubeKey = it }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PausePage() {
    val ctx = LocalContext.current
    Card(null) {
        val s = live()
        if (s.isPaused()) {
            Text("Paused until ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(s.pausedUntil)}.",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 6.dp))
            GhostButton("Resume now", color = Brand.Mint) { Guard.resume() }
            Spacer(Modifier.height(6.dp))
        } else {
            Hint("No lesson lock, no gate, no focus blocking while paused.")
            Spacer(Modifier.height(6.dp))
            FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "1 hour", 4 to "4 hours", 24 to "1 day", 72 to "3 days", 168 to "1 week").forEach { (h, label) ->
                    SelectChip(label, false) { Guard.pause(h); Toast.makeText(ctx, "Paused for $label", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }
}

@Composable
private fun AboutPage() {
    val ctx = LocalContext.current
    Card(null) {
        Text("Locked In · build ${Updater.currentBuild(ctx)}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        Hint("Spaced review uses FSRS-6. Your data stays on this phone. AI requests go straight from your phone to the provider whose key you added.")
        Spacer(Modifier.height(4.dp))
        GhostButton("Source code on GitHub") { openUrl(ctx, "https://github.com/Crayzewastaken/Lockedin") }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun KeyField(label: String, where: String, value: String, test: String?, onSave: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(value) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.trim(); onSave(it.trim()); status = null },
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Get one: $where", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable { openUrl(ctx, "https://$where") }.padding(vertical = 12.dp))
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
    // Re-check when you come back from the system settings.
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); tick++ } }
    Card(null) {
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
    Card(null) {
        Text("You have build ${Updater.currentBuild(ctx)}.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        status?.let { Hint(it) }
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
        Spacer(Modifier.height(8.dp))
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
    val maxList = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Distracting apps") },
        text = {
            val list = apps
            if (list == null) CircularProgressIndicator()
            else LazyColumn(Modifier.heightIn(max = maxList)) {
                val sorted = list.sortedBy { if (it.pkg in s.gatedApps) 0 else 1 }
                items(sorted, key = { it.pkg }) { a ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { chosen = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (a.icon != null) Image(a.icon, null, Modifier.size(32.dp)) else Spacer(Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(a.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Checkbox(checked = a.pkg in chosen, onCheckedChange = { c -> chosen = if (c) chosen + a.pkg else chosen - a.pkg })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { s.gatedApps = chosen; onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
