package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.WbSunny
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
import com.lockedin.morning.guard.FocusSchedule
import com.lockedin.morning.guard.Schedules
import com.lockedin.morning.core.Backup
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.EXIT_PHRASE
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.ThemePicker
import com.lockedin.morning.ui.theme.Themes
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.More
import androidx.compose.material.icons.rounded.Search
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings reads that recompose this scope when any setting changes. */
@Composable
private fun live(): Settings {
    App.settings.changes.collectAsState().value
    return App.settings
}

/** One row on the Settings home, under [group]. */
private enum class Sec(val title: String, val icon: ImageVector, val group: String, /** More words for the search. */ val words: String) {
    DAILY("Daily lesson", Icons.Rounded.School, "Learning", "video quiz ai key window alarm"),
    REVIEW("Review", Icons.Rounded.Style, "Learning", "cards xp goal new type typing answer"),
    SCHED("Schedules", Icons.Rounded.EventAvailable, "Focus", "block bedtime work school quiet hours focus"),
    MORNING("Morning lock", Icons.Rounded.WbSunny, "Focus", "lock alarm wake steps barcode"),
    NIGHT("Night lock", Icons.Rounded.Bedtime, "Focus", "sleep bed lock"),
    STUDY("Study", Icons.AutoMirrored.Rounded.MenuBook, "Focus", "timer silent microphone sound break"),
    GATE("Mindful gate", Icons.Rounded.SelfImprovement, "Focus", "apps sites pause breathe block distracting"),
    LIMITS("Daily limits", Icons.Rounded.HourglassBottom, "Focus", "minutes apps time"),
    BANK("Screen-time bank", Icons.Rounded.Savings, "Focus", "earn minutes screen"),
    BLOCK("Shorts & Reels", Icons.Rounded.Block, "Focus", "shorts reels youtube instagram"),
    STRICT("Strict mode", Icons.Rounded.Lock, "Focus", "exit type wait"),
    LOOK("Appearance", Icons.Rounded.Palette, "Personal", "theme dark light colour color widget sky"),
    FRIENDS("Friends", Icons.Rounded.Group, "Personal", "social league cheer partner name emoji"),
    PAUSE("Pause", Icons.Rounded.PauseCircle, "App", "stop holiday"),
    PERMS("Permissions", Icons.Rounded.Shield, "App", "accessibility battery notifications"),
    NOTIFS("Reminders", Icons.Rounded.Notifications, "App", "notices recap weekly report evening pocket cards notification"),
    PRIVACY("Privacy", Icons.Rounded.PrivacyTip, "App", "data delete policy"),
    ABOUT("Backup & about", Icons.Rounded.Info, "App", "export import update anki restore version"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, start: String? = null) {
    var openName by rememberSaveable { mutableStateOf(start) }
    val open = openName?.let { n -> Sec.entries.firstOrNull { it.name == n } }
    BackHandler(enabled = open != null && start == null) { openName = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(open?.title ?: "Settings", style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { if (open != null && start == null) openName = null else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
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

// ---------- Home: one list, in groups ----------

@Composable
private fun Home(onOpen: (Sec) -> Unit) {
    var find by rememberSaveable { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp)) {
        item {
            OutlinedTextField(find, { find = it.take(30) }, Modifier.fillMaxWidth().padding(bottom = 12.dp), singleLine = true, placeholder = { Text("Find a setting") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = RoundedCornerShape(14.dp))
        }
        val hits = if (find.isBlank()) null else Sec.entries.filter { x -> (x.title + " " + x.words).split(" ").any { it.startsWith(find.trim(), true) } || x.title.contains(find.trim(), true) }
        if (hits == null) {
            item { StatusCard() }
            item { ProBanner() }
        } else if (hits.isEmpty()) item { Text("No setting with “${find.trim()}”. Try another word, for example sound or colour.", color = extra.muted) }
        (hits?.let { mapOf("" to it) } ?: Sec.entries.groupBy { it.group }).forEach { (name, list) ->
            if (list.isNotEmpty()) item(key = "g-$name") {
                if (name.isNotEmpty()) SectionTitle(name, Modifier.padding(top = 8.dp))
                Group {
                    list.forEachIndexed { i, sec ->
                        val (sum, on) = summary(sec)
                        if (i > 0) GroupLine()
                        LineRow(sec.icon, sec.title, sum, tint = if (on == false) extra.muted else MaterialTheme.colorScheme.primary, onClick = { onOpen(sec) }, end = { More() })
                    }
                }
            }
        }
    }
}

/** Opens the Pro screen. Shows the trial or the days left. */
@Composable
private fun ProBanner() {
    live()
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(20.dp)).background(tone.Gold.copy(alpha = 0.13f))
            .clickable { openPro() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProBadge()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Locked In Pro", style = MaterialTheme.typography.titleSmall)
            Text(if (com.lockedin.morning.core.Pro.active) com.lockedin.morning.core.Pro.status() else "AI with no key, cloud backup, study groups and more. Try it free.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = extra.muted)
    }
}

/** Shows what Locked In is doing right now, at the top of Settings. */
@Composable
private fun StatusCard() {
    val s = live()
    val (title, text, color) = when {
        !GuardService.isRunning() -> Triple("Not running", "Turn on the accessibility service in Permissions.", tone.Rose)
        s.isPaused() -> Triple("Paused", "No lesson lock, gate or blocking until you resume.", tone.Gold)
        Guard.inWorkHours() -> Triple("Quiet hours", "Nothing will bother you until ${Time.hhmm(s.workEndMin)}.", tone.Sky)
        else -> Triple("Active", "The lesson, the gate and your blockers are on.", tone.Mint)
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

/** Short live summary for a tile, plus on/off (null when the tile has no on/off state). */
@Composable
private fun summary(sec: Sec): Pair<String, Boolean?> {
    val s = live()
    val ctx = LocalContext.current
    return when (sec) {
        Sec.DAILY -> (if (s.lessonLock) "${Time.hhmm(s.windowStartHour * 60)}–${Time.hhmm(s.windowEndHour * 60)}" else "Lock is off") to s.lessonLock
        Sec.REVIEW -> "${s.newCardsPerDay} new a day, ${s.dailyXpGoal} XP goal" to null
        Sec.SCHED -> {
            val list = Schedules.all().filter { it.on }
            val parts = list.map { it.name } + listOfNotNull("Quiet hours".takeIf { s.workEnabled })
            (parts.joinToString(", ").ifEmpty { "None set" }) to parts.isNotEmpty()
        }
        Sec.STRICT -> when (s.exitMode) { "type" -> "Type to exit"; "wait" -> "${s.exitWaitMin}-min wait"; else -> "Hold to exit" } to (s.exitMode != "hold")
        Sec.NOTIFS -> listOfNotNull("Evening".takeIf { s.eveningReminder }, "Pocket cards".takeIf { s.pocketCards }, "Recap".takeIf { s.dailyRecap }, "Weekly".takeIf { s.weeklyReport }).joinToString(" + ").ifEmpty { "Off" } to (s.eveningReminder || s.weeklyReport)
        Sec.LIMITS -> Guard.limits().size.let { n -> (if (n == 0) "None set" else "$n app${if (n == 1) "" else "s"}") to (n > 0) }
        Sec.FRIENDS -> (if (s.socialOn) "On, code ${s.socialCode}" else "Off") to s.socialOn
        Sec.GATE -> (if (s.gateEnabled) "${s.gatedApps.size} apps, ${if (s.siteBlocking) s.gatedSites.size else 0} sites" else "Off") to s.gateEnabled
        Sec.MORNING -> (if (s.morningLock) "First ${s.morningMin} min of the day" else "Off") to s.morningLock
        Sec.NIGHT -> (if (s.nightLock) "${Time.hhmm(s.nightFromMin)} to your alarm" else "Off") to s.nightLock
        Sec.STUDY -> (if (s.studyDaily) "${s.studyMin} min at ${Time.hhmm(s.studyAtMin)}" else "Not every day") to s.studyDaily
        Sec.PRIVACY -> "Policy and your data" to null
        Sec.BANK -> (if (s.bankEnabled) "${s.bankFreeMin} free min a day" else "Off") to s.bankEnabled
        Sec.BLOCK -> (listOfNotNull("Shorts".takeIf { s.blockShorts }, "Reels".takeIf { s.blockReels }).joinToString(" + ").ifEmpty { "Off" }) to (s.blockShorts || s.blockReels)
        Sec.LOOK -> "${Themes.MODES.firstOrNull { it.first == s.themeMode }?.second ?: "System"}, ${if (s.accent == "dynamic") "Wallpaper" else Themes.accent(s.accent).name}" to null
        Sec.PAUSE -> (if (s.isPaused()) "Paused" else "Running") to !s.isPaused()
        Sec.PERMS -> {
            val list = permStates(ctx)
            val ok = list.count { it }
            (if (ok == list.size) "All on" else "$ok of ${list.size} on") to (ok == list.size)
        }
        Sec.ABOUT -> "Backup, build ${Updater.currentBuild(ctx)}" to null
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
                Sec.DAILY -> { DailyPage(); SectionTitle("AI quiz (optional)", Modifier.padding(top = 8.dp, start = 4.dp)); AiPage() }
                Sec.REVIEW -> ReviewPage()
                Sec.SCHED -> { SchedulesPage(); SectionTitle("Quiet hours", Modifier.padding(top = 8.dp, start = 4.dp)); WorkPage() }
                Sec.STRICT -> StrictPage()
                Sec.NOTIFS -> NotifsPage()
                Sec.LIMITS -> LimitsPage()
                Sec.FRIENDS -> FriendsPage()
                Sec.GATE -> GatePage()
                Sec.MORNING -> MorningPage()
                Sec.NIGHT -> NightPage()
                Sec.STUDY -> StudyPage()
                Sec.PRIVACY -> PrivacyPage()
                Sec.BANK -> BankPage()
                Sec.BLOCK -> BlockPage()
                Sec.LOOK -> { Card(null) { ThemePicker() }; WidgetCard() }
                Sec.PAUSE -> PausePage()
                Sec.PERMS -> Permissions()
                Sec.ABOUT -> { BackupPage(); Updates(); AboutPage() }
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
                SelectChip("$name, $lo–${if (hi >= 240) "240" else hi}m", s.minMinutes == lo && s.maxMinutes == hi) { s.minMinutes = lo; s.maxMinutes = hi }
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
        SwitchRow("Type the answer", s.typeAnswers, "Flashcards with a short answer ask you to type it. Typing makes you remember better than reading.") { s.typeAnswers = it }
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
        DayPicker(mask) { s.workDays = it }
        FlowRow(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DAY_PRESETS.forEach { (label, m) -> SelectChip(label, mask == m) { s.workDays = m } }
        }
    }
    Card(null) {
        val s = live()
        val now = Guard.inWorkHours()
        Text(if (now) "Quiet right now." else if (s.workEnabled) "Not in quiet hours right now." else "Quiet hours are off.",
            style = MaterialTheme.typography.titleSmall, color = if (now) tone.Sky else MaterialTheme.colorScheme.onSurface,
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

private val DAY_PRESETS = listOf("Mon–Fri" to 0x1F, "Every day" to 0x7F, "Weekends" to 0x60)

/** Seven day toggles, Monday first. */
@Composable
internal fun DayPicker(mask: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DAY_LETTERS.forEachIndexed { i, letter ->
            val on = (mask and (1 shl i)) != 0
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .border(1.5.dp, if (on) MaterialTheme.colorScheme.primary else extra.stroke, RoundedCornerShape(12.dp))
                    .clickable { onChange(mask xor (1 shl i)) },
                contentAlignment = Alignment.Center,
            ) {
                Text(letter, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
internal fun TimeBox(label: String, minutes: Int, modifier: Modifier, onClick: () -> Unit) {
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
internal fun TimeDialog(title: String, minutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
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
    SitesCard()
    Card("Pause length") {
        val s = live()
        IntSlider("Pause on the first open", s.gateBaseSec, 3..20, format = { "$it s" }) { s.gateBaseSec = it }
        IntSlider("Extra pause per open today", s.gateGrowSec, 0..10, format = { "+$it s" }) { s.gateGrowSec = it }
    }
    if (pickApps) AppPicker("Distracting apps", App.settings.gatedApps, { App.settings.gatedApps = it }) { pickApps = false }
}

@Composable
private fun MorningPage() {
    var time by remember { mutableStateOf<String?>(null) }
    val running = remember { com.lockedin.morning.guard.GuardService.isRunning() }
    Card(null) {
        val s = live()
        SwitchRow("Morning lock", s.morningLock, "Your whole phone is locked for the first minutes after you get up.") { com.lockedin.morning.guard.Morning.setOn(it) }
        if (s.morningLock && !running) Hint("This needs the accessibility service. Turn it on in Settings → Permissions.")
        IntSlider("Locked for", s.morningMin, 5..60, step = 5, format = { "$it min" }) { s.morningMin = it }
        Hint("Calls, alarms and emergency numbers always work. You can also hold the exit button.")
    }
    Card("When you are really up") {
        val s = live()
        IntSlider("Wait if another alarm is due within", s.alarmBufferMin, 0..240, step = 30, format = { "$it min" }) { s.alarmBufferMin = it }
        Hint("With alarms at 5:30 and 6:30, the lock starts after the 6:30 one. If you only check the time at night, it waits for your alarm. " +
            "If you go back to sleep and a new alarm rings, it starts again. The daily lesson uses this setting too.")
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeBox("Starts from", s.morningFromMin, Modifier.weight(1f)) { time = "from" }
            TimeBox("Until", s.morningUntilMin, Modifier.weight(1f)) { time = "until" }
        }
        Hint("Alarms after the end time do not count. If you have a reminder alarm in the morning, set the end time before it.")
    }
    RoutineCard()
    ProofCard()
    AllowedCard()
    time?.let { w ->
        val s = App.settings
        TimeDialog(if (w == "from") "Starts from" else "Until", if (w == "from") s.morningFromMin else s.morningUntilMin, onDismiss = { time = null }) {
            if (w == "from") s.morningFromMin = it.coerceAtMost(s.morningUntilMin - 30).coerceAtLeast(0) else s.morningUntilMin = it.coerceAtLeast(s.morningFromMin + 30)
            time = null
        }
    }
}

/** Which habits show on the morning lock. */
@Composable
private fun RoutineCard() {
    val habits by App.db.grow().habits().collectAsState(initial = emptyList())
    Card("Morning routine") {
        val s = live()
        Hint("These habits show on the lock screen. Tick them all, and the phone opens ${com.lockedin.morning.guard.Morning.BONUS_MIN} minutes early.")
        if (habits.isEmpty()) Hint("You have no habits yet. Add them in Today → Grow.")
        else {
            habits.forEach { h ->
                val id = h.id.toString()
                SwitchRow("${h.emoji} ${h.name}", id in s.routineHabits) { on -> s.routineHabits = if (on) s.routineHabits + id else s.routineHabits - id }
            }
            if (s.routineHabits.isEmpty()) Hint("None chosen: your first 3 habits of the day show.")
        }
    }
}

/** End the lock early by walking or by scanning a barcode in another room. */
@Composable
private fun ProofCard() {
    val ctx = LocalContext.current
    fun scan() {
        (ctx as? android.app.Activity)?.let { a ->
            com.lockedin.morning.guard.Scan.start(a) { code, msg ->
                if (code != null) { App.settings.morningCode = code; App.settings.morningProof = "code" }
                (if (code != null) "Barcode saved" else msg)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
            }
        }
    }
    Card("Prove you are up") {
        val s = live()
        Hint("End the lock early when you show that you are out of bed.")
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("Off", s.morningProof == "", Modifier.weight(1f)) { s.morningProof = "" }
            SelectChip("Walk", s.morningProof == "steps", Modifier.weight(1f)) { s.morningProof = "steps" }
            SelectChip("Barcode", s.morningProof == "code", Modifier.weight(1f)) { if (s.morningCode.isEmpty()) scan() else s.morningProof = "code" }
        }
        when (s.morningProof) {
            "steps" -> Hint("Walk ${com.lockedin.morning.guard.Steps.GOAL} steps with the phone in your hand.")
            "code" -> {
                Hint("Scan the barcode that you saved. Pick something far from your bed, for example your toothpaste.")
                GhostButton("Save a different barcode") { scan() }
                Spacer(Modifier.height(6.dp))
            }
            else -> Hint("The lock runs for the full time.")
        }
    }
}

@Composable
private fun NightPage() {
    var time by remember { mutableStateOf<String?>(null) }
    val running = remember { GuardService.isRunning() }
    Card(null) {
        val s = live()
        SwitchRow("Night lock", s.nightLock, "Your whole phone is locked from bedtime until your alarm.") { com.lockedin.morning.guard.Night.setOn(it) }
        if (s.nightLock && !running) Hint("This needs the accessibility service. Turn it on in Settings → Permissions.")
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeBox("Bedtime", s.nightFromMin, Modifier.weight(1f)) { time = "from" }
            TimeBox("Opens by", s.nightUntilMin, Modifier.weight(1f)) { time = "until" }
        }
        Hint("With more than one alarm, the phone opens at the last one. With no alarm, or with a later alarm, it opens at the \"Opens by\" time.")
        Hint("Calls, alarms and emergency numbers always work. You can also hold the exit button.")
        Hint("If you change this during the night, the change starts the next night.")
    }
    Card(null) {
        val s = live()
        SwitchRow("Remind me 15 minutes before", s.scheduleHeadsUp, "The same switch as for schedules.") { s.scheduleHeadsUp = it }
    }
    AllowedCard()
    time?.let { w ->
        val s = App.settings
        TimeDialog(if (w == "from") "Bedtime" else "Opens by", if (w == "from") s.nightFromMin else s.nightUntilMin, onDismiss = { time = null }) {
            val f = if (w == "from") it else s.nightFromMin
            val u = if (w == "from") s.nightUntilMin else it
            // At most 12 hours, so that a wrong time cannot lock the phone for a whole day.
            if ((u - f + 1440) % 1440 in 30..720) com.lockedin.morning.guard.Night.setTimes(f, u)
            else Toast.makeText(App.ctx, "The night must be 30 minutes to 12 hours long", Toast.LENGTH_LONG).show()
            time = null
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyPage() {
    val ctx = LocalContext.current
    var time by remember { mutableStateOf(false) }
    var pickApps by remember { mutableStateOf(false) }
    var add by remember { mutableStateOf(false) }
    val running = remember { GuardService.isRunning() }
    val study = com.lockedin.morning.guard.Study
    Card(null) {
        val s = live()
        SwitchRow("Study every day", s.studyDaily, "Put your phone away and study, at the same time each day.") { study.setDaily(it) }
        IntSlider("Minutes a day", s.studyMin, 5..120, step = 5, format = { "$it min" }) { s.studyMin = it }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { TimeBox("Starts at", s.studyAtMin, Modifier.weight(1f)) { time = true } }
        DayPicker(s.studyDays) { if (it != 0) s.studyDays = it }
        SwitchRow("Lock the phone at that time", s.studyLock, "It asks you to start. You can take ${study.SNOOZE_MIN} more minutes, ${study.SNOOZES} times a day. Off: only a reminder.") { s.studyLock = it }
        if (s.studyDaily && s.studyLock && !running) Hint("This needs the accessibility service. Turn it on in Settings → Permissions.")
        Hint("If you studied earlier that day, those minutes count. If today's time is already over, the first day is tomorrow.")
    }
    Card("What and how") {
        val s = live()
        FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val chosen = chosenSubject()
            studySubjects().forEach { SelectChip(study.label(it), it == chosen) { s.studySubject = it } }
            SelectChip("+ Add", false) { add = true }
        }
        val own = s.studySubject in s.studySubjects.split("\n")
        if (own) TextButton(onClick = {
            s.studySubjects = s.studySubjects.split("\n").filter { it.isNotBlank() && it != s.studySubject }.joinToString("\n")
            s.studySubject = study.SUBJECTS[1]
        }) { Text("Remove \"${s.studySubject}\"") }
        FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("🤫 Silent study", s.studyKind == study.SILENT) { s.studyKind = study.SILENT }
            SelectChip("⏱️ Plain timer", s.studyKind == study.TIMER) { s.studyKind = study.TIMER }
        }
    }
    Card("Silent study") {
        val s = live()
        Hint("The timer stops when it hears voices. Which voices stop it?")
        FlowRow(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Only loud ones", "Normal", "Quiet ones too").forEachIndexed { i, t -> SelectChip(t, s.studySense == i) { s.studySense = i } }
        }
        IntSlider("Runs again after", s.studyQuietSec, 3..30, format = { "$it s of quiet" }) { s.studyQuietSec = it }
        SwitchRow("Buzz", s.studyBuzz, "A short buzz when the timer stops and when it runs again.") { s.studyBuzz = it }
        Hint("TV, songs and animals can stop it too. If you read out loud, use the plain timer.")
        Hint("Your phone checks the sound itself. It does not save it, send it or understand words.")
        if (!com.lockedin.morning.guard.StudyService.allowed(ctx)) Hint("It asks for the microphone the first time you start.")
    }
    Card("Study with others") {
        val s = live()
        SwitchRow("Study invites", s.studyInvites, "A notice when a friend asks you to study, or when a group studies. At night, a phone that is not in use stays quiet.") { s.studyInvites = it; com.lockedin.morning.core.Push.sendSoon() }
        Hint("To ask a friend or a group: Study → Set the timer → With others. You need Friends for this.")
    }
    Card("During study") {
        val s = live()
        SwitchRow("Keep the screen on", s.studyScreenOn, "Shows the timer. The screen gets dark after 20 seconds.") { s.studyScreenOn = it }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { pickApps = true }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Allowed apps", style = MaterialTheme.typography.titleSmall)
                Text(if (s.studyAllowed.isEmpty()) "None. Add a Bible or textbook app if you study on your phone." else "${s.studyAllowed.size} chosen", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Text("Choose", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
        Hint("Calls, alarms and emergency numbers always work. You can also hold the exit button. The minutes you did are saved.")
    }
    if (time) TimeDialog("Starts at", App.settings.studyAtMin, onDismiss = { time = false }) { study.setAt(it); time = false }
    if (pickApps) AppPicker("Allowed apps", App.settings.studyAllowed, { App.settings.studyAllowed = it }) { pickApps = false }
    if (add) AddSubject { add = false }
}

/** Shared by the morning and the night lock. */
@Composable
private fun AllowedCard() {
    var pickApps by remember { mutableStateOf(false) }
    Card("Apps that still open") {
        val s = live()
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { pickApps = true }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Allowed apps", style = MaterialTheme.typography.titleSmall)
                Text(if (s.morningAllowed.isEmpty()) "None. Add a health or smart-home app if you need one." else "${s.morningAllowed.size} chosen", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Text("Choose", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
    Hint("The same list for the morning lock and the night lock.")
    if (pickApps) AppPicker("Allowed apps", App.settings.morningAllowed, { App.settings.morningAllowed = it }) { pickApps = false }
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
        if (com.lockedin.morning.core.Pro.active) Hint("Pro: with no Gemini key, Locked In AI is used. Your own key comes first.")
        else ProHint("Pro gives you AI with no key.")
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
            GhostButton("Resume now", color = tone.Mint) { Guard.resume() }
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
        Text("Locked In, build ${Updater.currentBuild(ctx)}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        Hint("Spaced review uses FSRS-6. Your data stays on this phone, unless you turn on something that needs a server. See Settings → Privacy.")
        Spacer(Modifier.height(4.dp))
        var show by remember { mutableStateOf<Boolean?>(null) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("What's new", Modifier.weight(1f)) { show = false }
            GhostButton("All features", Modifier.weight(1f)) { show = true }
        }
        show?.let { tour ->
            WhatsNewDialog(if (tour) emptyList() else WhatsNew.NOTES.filter { it.build <= Updater.currentBuild(ctx) }.take(3), tour) { show = null }
        }
        Spacer(Modifier.height(8.dp))
        GhostButton("Source code on GitHub") { openUrl(ctx, "https://github.com/Pingobytes/Lockedin") }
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
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Works")) tone.Mint else tone.Rose) }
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
        if (ok) Text("✓ On", color = tone.Mint, style = MaterialTheme.typography.labelLarge)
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
            GhostButton("Download build ${f.build}", color = tone.Mint) {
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

/** Pick from the installed apps. */
@Composable
fun AppPicker(title: String, start: Set<String>, onSave: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var chosen by remember { mutableStateOf(start) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { installedApps(ctx) } }
    val maxList = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            val list = apps
            if (list == null) CircularProgressIndicator()
            else LazyColumn(Modifier.heightIn(max = maxList)) {
                val sorted = list.sortedBy { if (it.pkg in start) 0 else 1 }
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
        confirmButton = { TextButton(onClick = { onSave(chosen); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------- Focus schedules

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchedulesPage() {
    var editing by remember { mutableStateOf<FocusSchedule?>(null) }
    Card(null) {
        Hint("Recurring focus blocks. While one is on, your distracting apps and sites are blocked, the same as a focus session. A schedule runs in quiet hours too.")
    }
    Card("Your schedules") {
        live()
        val list = Schedules.all()
        if (list.isEmpty()) Hint("No schedules yet. Add one below.")
        list.forEach { f ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).clickable { editing = f }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.titleSmall)
                    Text("${Time.hhmm(f.startMin)}–${Time.hhmm(f.endMin)}, ${Schedules.daysLabel(f.days)}",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
                androidx.compose.material3.Switch(checked = f.on, onCheckedChange = { Schedules.upsert(f.copy(on = it)) })
            }
        }
        Text("Tap a schedule to change or delete it.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(bottom = 6.dp))
    }
    Card("Add") {
        FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val full = !com.lockedin.morning.core.Pro.active && Schedules.all().size >= com.lockedin.morning.core.Pro.FREE_SCHEDULES
            fun add(f: FocusSchedule) { if (full) openPro() else editing = f }
            Schedules.PRESETS.forEach { p -> SelectChip("+ ${p.name}", false) { add(p) } }
            SelectChip("+ Custom", false) { add(FocusSchedule("", "Focus", 9 * 60, 12 * 60, 0x1F)) }
        }
        if (!com.lockedin.morning.core.Pro.active) ProHint("Free has ${com.lockedin.morning.core.Pro.FREE_SCHEDULES} schedules. Pro has no limit.")
    }
    editing?.let { e -> ScheduleDialog(e, onDismiss = { editing = null }) }
}

@Composable
private fun ScheduleDialog(start: FocusSchedule, onDismiss: () -> Unit) {
    var f by remember { mutableStateOf(start) }
    var picking by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id.isEmpty()) "New schedule" else "Edit schedule") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                OutlinedTextField(f.name, { f = f.copy(name = it.take(24)) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
                    shape = RoundedCornerShape(14.dp))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeBox("Starts", f.startMin, Modifier.weight(1f).fillMaxHeight()) { picking = "start" }
                    TimeBox("Ends", f.endMin, Modifier.weight(1f).fillMaxHeight()) { picking = "end" }
                }
                if (f.endMin < f.startMin) Hint("Runs overnight. It ends at ${Time.hhmm(f.endMin)} the next day.")
                DayPicker(f.days) { f = f.copy(days = it) }
                if (start.id.isNotEmpty()) TextButton(onClick = { Schedules.delete(start.id); onDismiss() }) { Text("Delete schedule", color = tone.Rose) }
            }
        },
        confirmButton = {
            TextButton(enabled = f.name.isNotBlank() && f.startMin != f.endMin && f.days != 0,
                onClick = { Schedules.upsert(f.copy(name = f.name.trim())); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    picking?.let { which ->
        TimeDialog(if (which == "start") "Starts" else "Ends", if (which == "start") f.startMin else f.endMin, onDismiss = { picking = null }) {
            f = if (which == "start") f.copy(startMin = it) else f.copy(endMin = it)
        }
    }
}

// ---------- Strict mode

@Composable
private fun StrictPage() {
    Card(null) {
        Hint("Makes the emergency exit harder during a lesson or a focus block. Calls and alarms always work, and the safety time limit still unlocks the phone by itself.")
    }
    Card("Exit") {
        val s = live()
        listOf(
            Triple("hold", "Hold to exit", "Hold the button for 2 seconds and pick a reason."),
            Triple("type", "Type to exit", "Also type \"$EXIT_PHRASE\"."),
            Triple("wait", "Wait to exit", "Also wait a few minutes before the phone unlocks."),
        ).forEach { (id, title, desc) ->
            val locked = id != "hold" && !com.lockedin.morning.core.Pro.active
            val pick = { if (locked) openPro() else s.exitMode = id }
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).clickable { pick() }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.RadioButton(selected = s.exitMode == id, onClick = { pick() })
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        if (locked) { Spacer(Modifier.width(6.dp)); ProBadge() }
                    }
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
            }
        }
        if (s.exitMode == "wait") IntSlider("Wait time", s.exitWaitMin, 2..30, format = { "$it min" }) { s.exitWaitMin = it }
    }
}

// ---------- Reminders

@Composable
private fun NotifsPage() {
    Card(null) {
        val s = live()
        SwitchRow("Evening reminder", s.eveningReminder, "After 7pm, if your streak is at risk or cards are due.") { s.eveningReminder = it }
        SwitchRow("Daily recap", s.dailyRecap, "9pm: minutes learning, minutes distracting and pickups.") { s.dailyRecap = it }
        SwitchRow("Weekly report", s.weeklyReport, "Sunday evening: your week in learning and screen time.") { s.weeklyReport = it }
        val pctx = LocalContext.current
        SwitchRow("Pocket cards", s.pocketCards, "One due card in a notification, between 9am and 9pm. Show the answer and rate it there.") {
            s.pocketCards = it
            if (it) com.lockedin.morning.App.scope.launch {
                val sent = com.lockedin.morning.core.Pocket.first(pctx.applicationContext)
                if (!sent) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    android.widget.Toast.makeText(pctx, "No card is due now. The first one comes when a card is due.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        if (s.pocketCards) IntSlider("A card every", s.pocketHours, 2..6, format = { "$it hours" }) { s.pocketHours = it }
        SwitchRow("Schedule heads-up", s.scheduleHeadsUp, "15 min before a schedule starts.") { s.scheduleHeadsUp = it }
        val ctx = LocalContext.current
        SwitchRow("Silence during focus", s.focusDnd, "Turns on Do Not Disturb while a focus or study session runs.") {
            s.focusDnd = it
            if (it && !com.lockedin.morning.guard.Dnd.allowed()) com.lockedin.morning.guard.Dnd.ask(ctx)
        }
        if (s.focusDnd && !com.lockedin.morning.guard.Dnd.allowed()) Hint("Allow Do Not Disturb access for Locked In.")
        Hint("No reminders in quiet hours or while paused.")
    }
}

// ---------- Daily limits

@Composable
private fun LimitsPage() {
    val ctx = LocalContext.current
    val s = live()
    val limits = Guard.limits()
    val pm = ctx.packageManager
    val keys = (s.gatedApps.filter { pm.getLaunchIntentForPackage(it) != null } +
        (if (s.siteBlocking) s.gatedSites.map { Guard.SITE + it } else emptyList()) + limits.keys).distinct()
    val used by androidx.compose.runtime.produceState(emptyMap<String, Int>()) {
        val day = Time.today()
        value = App.db.appTime().sinceNow(day).filter { it.day == day }.groupBy { it.pkg }.mapValues { (_, l) -> l.sumOf { it.sec } }
    }
    Card(null) {
        Hint("Set a time limit for each day. When you reach it, the app or site is blocked until midnight. " +
            "The list shows the apps and sites in your mindful gate.")
    }
    if (keys.isEmpty()) {
        Card(null) { Hint("Add apps or sites to the mindful gate first.") }
        return
    }
    Card(null) {
        keys.forEach { k ->
            val lim = limits[k] ?: 0
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Guard.appName(ctx, k), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${(used[k] ?: 0) / 60} min today", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
                IconButton(onClick = { Guard.setLimit(k, lim - 15) }, enabled = lim > 0) { Text("−", style = MaterialTheme.typography.titleLarge) }
                Text(if (lim == 0) "Off" else Time.hm(lim * 60L), style = MaterialTheme.typography.titleSmall,
                    color = if (lim == 0) extra.muted else tone.Rose, modifier = Modifier.width(64.dp), textAlign = TextAlign.Center)
                IconButton(onClick = { Guard.setLimit(k, (lim + 15).coerceAtMost(600)) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

// ---------- Friends

@Composable
private fun FriendsPage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = live()
    if (!s.socialOn) {
        Card(null) {
            Hint("Friends is off. Open the Friends tab to turn it on.")
        }
        return
    }
    var name by remember { mutableStateOf(s.socialName.ifBlank { s.name.ifBlank { "Learner" } }) }
    var emoji by remember { mutableStateOf(s.socialEmoji) }
    var leave by remember { mutableStateOf(false) }
    Card("Profile") {
        OutlinedTextField(name, { name = it.take(24) }, label = { Text("Name friends see") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        EmojiPicker(emoji) { emoji = it }
        Spacer(Modifier.height(10.dp))
        GhostButton("Save profile") {
            scope.launch {
                val msg = try { com.lockedin.morning.core.Social.setProfile(name.trim(), emoji); "Saved" } catch (e: Exception) { e.message }
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }
    Card("Notifications") {
        SwitchRow("Cheers", s.cheerNotify, "When a friend cheers you on.") { s.cheerNotify = it }
        SwitchRow("League", s.leagueNotify, "When someone passes you in your league. Once a day at most.") { s.leagueNotify = it }
    }
    Card("Leave") {
        Hint("Your friend code is ${s.socialCode}. Turn friends off to delete your name, emoji and XP from the server.")
        GhostButton("Turn off friends", color = tone.Rose) { leave = true }
    }
    if (leave) AlertDialog(
        onDismissRequest = { leave = false },
        title = { Text("Turn off friends?") },
        text = { Text("This deletes your friends data from the server and removes you from your friends' lists and your league.") },
        confirmButton = { TextButton(onClick = { leave = false; scope.launch {
            try { com.lockedin.morning.core.Social.leave() } catch (e: Exception) { Toast.makeText(ctx, "Friends is still on: ${e.message}", Toast.LENGTH_LONG).show() }
        } }) { Text("Turn off", color = tone.Rose) } },
        dismissButton = { TextButton(onClick = { leave = false }) { Text("Cancel") } },
    )
}

// ---------- Backup

@Composable
private fun BackupPage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<android.net.Uri?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = "Saving…"
        scope.launch {
            status = try { withContext(Dispatchers.IO) { Backup.export(ctx, uri) }; "Backup saved." } catch (e: Exception) { "Couldn't save: ${e.message}" }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) confirm = uri }
    Card(null) {
        Hint("One file with everything: your videos, notes, cards, stats, streak, history and settings. Use it to move to a new phone.")
        Hint("The file also has your AI keys. Keep it private.")
        Spacer(Modifier.height(6.dp))
        GhostButton("Save a backup") { save.launch(Backup.fileName()) }
        Spacer(Modifier.height(8.dp))
        GhostButton("Restore from a backup") { open.launch(arrayOf("application/zip", "application/octet-stream")) }
        status?.let { Hint(it) }
        Spacer(Modifier.height(8.dp))
    }
    confirm?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Restore this backup?") },
            text = { Text("This replaces everything in Locked In with the backup. The app then restarts.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null; status = "Restoring…"
                    scope.launch {
                        try { withContext(Dispatchers.IO) { Backup.restore(ctx, uri) } } catch (e: Exception) { status = "Couldn't restore: ${e.message}" }
                    }
                }) { Text("Restore", color = tone.Rose) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

// ---------- Websites (part of the Mindful gate page)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SitesCard() {
    var text by remember { mutableStateOf("") }
    Card("Websites") {
        val s = live()
        SwitchRow("Gate websites too", s.siteBlocking, "Works in Chrome, Samsung Internet, Firefox, Edge, Brave, Opera and DuckDuckGo.") { s.siteBlocking = it }
        if (s.siteBlocking) {
            FlowRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.gatedSites.sorted().forEach { site ->
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(extra.cardHigh).clickable { s.gatedSites = s.gatedSites - site }
                            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(site, style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.Rounded.Close, "Remove $site", Modifier.padding(start = 4.dp).size(16.dp), tint = extra.muted)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it.trim() }, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("example.com") })
                IconButton(onClick = {
                    val site = text.lowercase().substringAfter("://").removePrefix("www.").trimEnd('/')
                    if (site.contains('.')) { s.gatedSites = s.gatedSites + site; text = "" }
                }) { Icon(Icons.Rounded.Add, "Add website") }
            }
            Hint("Tap a site to remove it. Add a path to gate only part of a site, for example youtube.com/shorts.")
        }
    }
}

// ---------- Home-screen widget (part of the Appearance page)

@Composable
private fun WidgetCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun pin(cls: Class<out androidx.glance.appwidget.GlanceAppWidgetReceiver>) = scope.launch {
        val ok = try { androidx.glance.appwidget.GlanceAppWidgetManager(ctx).requestPinGlanceAppWidget(cls) } catch (_: Exception) { false }
        if (!ok) Toast.makeText(ctx, "Long-press your home screen, tap Widgets, then find Locked In.", Toast.LENGTH_LONG).show()
    }
    Card("Home-screen widgets") {
        Hint("Three widgets: your streak and XP, your study minutes, and the sky of today with your plan on it.")
        Spacer(Modifier.height(6.dp))
        val s = live()
        if (com.lockedin.morning.core.Pro.active) {
            SwitchRow("See-through background", s.widgetStyle == "clear", "Shows your wallpaper behind the widget.") {
                s.widgetStyle = if (it) "clear" else "solid"
                com.lockedin.morning.ui.widget.Widget.refreshSoon()
            }
        } else ProHint("Pro adds a see-through widget.")
        GhostButton("Add streak widget") { pin(com.lockedin.morning.ui.widget.LockedInWidgetReceiver::class.java) }
        GhostButton("Add sky widget") { pin(com.lockedin.morning.ui.widget.SkyWidgetReceiver::class.java) }
        Spacer(Modifier.height(8.dp))
    }
}
