package com.lockedin.morning.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lockedin.morning.App
import com.lockedin.morning.data.Genres
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.ui.main.InstalledApp
import com.lockedin.morning.ui.main.LENGTH_PRESETS
import com.lockedin.morning.ui.main.PermRow
import com.lockedin.morning.ui.main.ignoringBattery
import com.lockedin.morning.ui.main.installedApps
import com.lockedin.morning.ui.main.openAccessibility
import com.lockedin.morning.ui.main.openUrl
import com.lockedin.morning.ui.main.requestBattery
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Step { WELCOME, THEME, NAME, HELP, GOAL, GENRE, LENGTH, APPS, STUDY, NIGHT, MORNING, HABITS, AI, PERMS }

/** Only the steps that fit what you want help with. */
private fun stepsFor(help: Set<String>): List<Step> = Step.entries.filter {
    when (it) {
        Step.GOAL, Step.GENRE, Step.LENGTH, Step.AI -> "learn" in help
        Step.APPS -> "scroll" in help || "focus" in help
        Step.STUDY -> "focus" in help
        Step.NIGHT -> "sleep" in help
        Step.MORNING -> "sleep" in help || "scroll" in help
        Step.HABITS -> "habits" in help
        else -> true
    }
}

/** The main switches follow your choice. Everything stays available in Settings. */
private fun applyHelp(help: Set<String>) {
    val s = App.settings
    s.lessonLock = "learn" in help
    s.gateEnabled = "scroll" in help
    s.bankEnabled = "scroll" in help && "learn" in help
    if ("focus" !in help) s.studyDaily = false
    if ("sleep" !in help) s.nightLock = false
    if ("sleep" !in help && "scroll" !in help) s.morningLock = false
}

/** First-run setup. Every step can be changed later in Settings. */
@Composable
fun Onboarding() {
    var step by remember { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }
    val steps = stepsFor(watch { App.settings.helpWith })
    val next: () -> Unit = { if (step < steps.size - 1) step++ else { App.settings.seenBuild = com.lockedin.morning.core.Updater.currentBuild(App.ctx); App.settings.onboarded = true } }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        if (step > 0) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("‹ Back", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { step-- }.padding(6.dp))
                Spacer(Modifier.width(12.dp))
                Bar(step / (steps.size - 1f), Modifier.weight(1f))
            }
        }
        AnimatedContent(
            step, modifier = Modifier.weight(1f), label = "step",
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(280)) { it / 4 * dir } + fadeIn(tween(280))) togetherWith (slideOutHorizontally(tween(200)) { -it / 4 * dir } + fadeOut(tween(200)))
            },
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                when (steps.getOrNull(s)) {
                    Step.WELCOME -> Welcome(next)
                    Step.THEME -> ThemeStep(next)
                    Step.NAME -> NameStep(next)
                    Step.HELP -> HelpStep(next)
                    Step.GOAL -> GoalStep(next)
                    Step.GENRE -> GenreStep(next)
                    Step.LENGTH -> LengthStep(next)
                    Step.APPS -> AppsStep(next)
                    Step.STUDY -> StudyStep(next)
                    Step.NIGHT -> NightStep(next)
                    Step.MORNING -> MorningStep(next)
                    Step.HABITS -> HabitsStep(next)
                    Step.AI -> AiStep(next)
                    Step.PERMS, null -> PermStep(next)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Head(emoji: String, title: String, sub: String) {
    Spacer(Modifier.height(20.dp))
    Box(
        Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = 32.sp) }
    Spacer(Modifier.height(16.dp))
    Text(title, style = MaterialTheme.typography.headlineLarge)
    Text(sub, color = extra.muted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp, bottom = 22.dp))
}

@Composable
private fun Welcome(next: () -> Unit) {
    val hero = com.lockedin.morning.ui.theme.LocalHero.current
    Spacer(Modifier.height(40.dp))
    // App mark: lock + play on the theme gradient.
    Box(
        Modifier.size(84.dp).clip(RoundedCornerShape(26.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(hero)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Lock, null,
            tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(44.dp))
    }
    Spacer(Modifier.height(22.dp))
    Text("Locked In", style = MaterialTheme.typography.displaySmall)
    Text("Turn your phone into your best teacher.", style = MaterialTheme.typography.titleLarge, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
    Spacer(Modifier.height(26.dp))
    listOf(
        Triple(androidx.compose.material.icons.Icons.Rounded.PlayCircle, "A daily lesson", "A video from channels you pick, then a short quiz. Your phone unlocks when you pass."),
        Triple(androidx.compose.material.icons.Icons.Rounded.Psychology, "You remember it", "What you learn becomes flashcards that come back just before you'd forget."),
        Triple(androidx.compose.material.icons.Icons.Rounded.Air, "Less scrolling", "A breathing pause before Instagram, TikTok and co. Spend minutes you earn by learning."),
        Triple(androidx.compose.material.icons.Icons.Rounded.HealthAndSafety, "Always a way out", "Hold the exit button for 2 seconds, any time."),
    ).forEach { (icon, title, body) ->
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(extra.card)
                .border(1.dp, extra.stroke, RoundedCornerShape(18.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = extra.muted)
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    BigButton("Get started", onClick = next)
}

@Composable
private fun ThemeStep(next: () -> Unit) {
    Head("🎨", "Make it yours", "Pick a look. You can change it any time in Settings.")
    com.lockedin.morning.ui.theme.ThemePicker()
    Spacer(Modifier.height(24.dp))
    BigButton("Continue", onClick = next)
}

@Composable
private fun NameStep(next: () -> Unit) {
    var name by remember { mutableStateOf(App.settings.name) }
    Head("👋", "What should we call you?", "Optional. Used for greetings only.")
    OutlinedTextField(name, { name = it }, label = { Text("Your first name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
    Spacer(Modifier.height(24.dp))
    BigButton("Continue") { App.settings.name = name.trim(); next() }
}

@Composable
private fun HelpStep(next: () -> Unit) {
    val s = App.settings
    val help = watch { s.helpWith }
    Head("🧭", "What do you want help with?", "Pick one or more. Only these parts turn on. You can change it later in Settings.")
    listOf(
        Triple("sleep", "😴  Sleep better", "Lock the phone at bedtime until your alarm."),
        Triple("scroll", "📵  Scroll less", "A pause before distracting apps, and a phone-free start of the day."),
        Triple("learn", "📚  Learn something", "A short video and quiz each morning, then flashcards."),
        Triple("focus", "🎯  Focus on work or study", "Block distracting apps, and study each day without your phone."),
        Triple("habits", "🌱  Build good habits", "Small daily habits and one goal at a time."),
    ).forEach { (id, title, sub) ->
        Choice(title, sub, id in help) { s.helpWith = if (id in help) help - id else help + id }
    }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", enabled = help.isNotEmpty()) { applyHelp(help); next() }
}

@Composable
private fun NightStep(next: () -> Unit) {
    val s = App.settings
    val on = watch { s.nightLock }
    val from = watch { s.nightFromMin }
    val until = watch { s.nightUntilMin }
    val night = com.lockedin.morning.guard.Night
    Head("🌙", "Lock the phone at night?", "The phone locks at bedtime and opens when your last alarm rings. Calls, alarms and emergency numbers always work.")
    Choice("Yes, lock it at night", "From ${com.lockedin.morning.core.Time.hhmm(from)}. It opens at your alarm, or at ${com.lockedin.morning.core.Time.hhmm(until)} at the latest.", on) { night.setOn(true) }
    Choice("Not now", "You can turn it on later in Settings → Night lock.", !on) { night.setOn(false) }
    if (on) {
        Stepper("Bedtime", from) { d -> night.setTimes((from + d + 1440) % 1440, until) }
        Stepper("Opens by", until) { d -> night.setTimes(from, (until + d + 1440) % 1440) }
    }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", enabled = !on || (until - from + 1440) % 1440 in 30..720, onClick = next)
}

@Composable
private fun Stepper(label: String, min: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        GhostButton("−", Modifier.width(56.dp)) { onChange(-30) }
        Text(com.lockedin.morning.core.Time.hhmm(min), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(96.dp))
        GhostButton("+", Modifier.width(56.dp)) { onChange(30) }
    }
}

@Composable
private fun StudyStep(next: () -> Unit) {
    val s = App.settings
    val on = watch { s.studyDaily }
    val min = watch { s.studyMin }
    val at = watch { s.studyAtMin }
    val study = com.lockedin.morning.guard.Study
    Head("📖", "Study every day?", "At your time, the phone locks and you study from a book. Silent study has a timer that stops when people talk. Calls, alarms and emergency numbers always work.")
    listOf(10, 20, 30).forEach { m -> Choice("$m minutes a day", if (m == 20) "A good start for most people" else if (m == 10) "Easy" else "Strong", on && min == m) { s.studyMin = m; study.setDaily(true) } }
    Choice("Not now", "You can turn it on later in Settings → Study.", !on) { study.setDaily(false) }
    if (on) Stepper("Starts at", at) { d -> study.setAt((at + d + 1440) % 1440) }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", onClick = next)
}

@Composable
private fun MorningStep(next: () -> Unit) {
    val s = App.settings
    val on = watch { s.morningLock }
    val min = watch { s.morningMin }
    val morning = com.lockedin.morning.guard.Morning
    Head("☀️", "Start the day without your phone?", "The phone is locked for the first minutes after you get up. It waits for your last alarm. Calls, alarms and emergency numbers always work.")
    listOf(10, 20, 30).forEach { m -> Choice("First $m minutes", if (m == 20) "A good start for most people" else if (m == 10) "Easy" else "Strong", on && min == m) { s.morningMin = m; morning.setOn(true) } }
    Choice("Not now", "You can turn it on later in Settings → Morning lock.", !on) { morning.setOn(false) }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", onClick = next)
}

@Composable
private fun HabitsStep(next: () -> Unit) {
    val dao = App.db.grow()
    var picked by remember { mutableStateOf(setOf<Int>()) }
    Head("🌱", "Pick 1 to 3 small habits", "Small is best. You tick them on the Today screen. Add your own later in Today → Grow.")
    com.lockedin.morning.learn.Grow.HABIT_IDEAS.forEachIndexed { i, h ->
        Choice("${h.emoji}  ${h.name}", "After ${h.cue}", i in picked) { picked = if (i in picked) picked - i else if (picked.size < 3) picked + i else picked }
    }
    Spacer(Modifier.height(20.dp))
    BigButton(if (picked.isEmpty()) "Skip for now" else "Continue") {
        val chosen = picked.map { com.lockedin.morning.learn.Grow.HABIT_IDEAS[it] }
        App.scope.launch {
            // Going back and forward must not add a habit twice.
            val have = dao.habitsNow().map { it.name }
            chosen.filter { it.name !in have }.forEach {
                dao.upsert(com.lockedin.morning.data.Habit(name = it.name, emoji = it.emoji, cue = it.cue, createdDay = com.lockedin.morning.core.Time.today()))
            }
        }
        next()
    }
}

@Composable
private fun GoalStep(next: () -> Unit) {
    val s = App.settings
    val goal = watch { s.dailyXpGoal }
    Head("🎯", "Pick a daily goal", "XP comes from lessons, reviews, focus time and backing out of distracting apps.")
    listOf(Triple("Casual", 20, "About 10 min a day"), Triple("Regular", 50, "About 20 min a day"),
        Triple("Serious", 100, "About 40 min a day"), Triple("Intense", 150, "An hour or more")).forEach { (name, xp, about) ->
        Choice("$name · $xp XP", about, goal == xp) { s.dailyXpGoal = xp }
    }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", onClick = next)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenreStep(next: () -> Unit) {
    val s = App.settings
    val chosen = watch { s.genres }
    Head("📺", "What do you want to learn?", "Pick a few. Each brings hand-picked YouTube channels. The list updates itself.")
    Genres.all().forEach { g ->
        Choice("${g.emoji}  ${g.name}", g.channels.take(4).joinToString(", ") { it.name }, g.id in chosen) {
            s.genres = if (g.id in chosen) chosen - g.id else chosen + g.id
        }
    }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", enabled = chosen.isNotEmpty() || s.customChannels.isNotBlank(), onClick = next)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LengthStep(next: () -> Unit) {
    val s = App.settings
    val range = watch { s.minMinutes to s.maxMinutes }
    Head("⏱️", "How long should lessons be?", "You can mix it up later, or watch several short videos in one lesson.")
    LENGTH_PRESETS.forEach { (name, lo, hi) ->
        Choice(name, "$lo–${if (hi >= 240) "240+" else hi} minutes", range == lo to hi) { s.minMinutes = lo; s.maxMinutes = hi }
    }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", onClick = next)
}

@Composable
private fun AppsStep(next: () -> Unit) {
    val ctx = LocalContext.current
    val s = App.settings
    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    val chosen = watch { s.gatedApps }
    LaunchedEffect(Unit) {
        val list = withContext(Dispatchers.IO) { installedApps(ctx) }
        // Start with the well-known distracting apps that are actually installed.
        val installed = list.map { it.pkg }.toSet()
        if (s.sp.getBoolean("gatedPicked", false).not()) {
            s.gatedApps = s.gatedApps.filter { it in installed }.toSet()
            s.sp.edit().putBoolean("gatedPicked", true).apply()
        }
        apps = list.sortedBy { if (it.pkg in s.gatedApps) 0 else 1 }
    }
    Head("🌬️", "Which apps pull you in?", "Focus mode blocks them. If you want to scroll less, they also get a short breathing pause before they open.")
    val list = apps
    if (list == null) CircularProgressIndicator()
    else list.take(60).forEach { a ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { s.gatedApps = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg }
            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (a.icon != null) Image(a.icon, null, Modifier.size(34.dp)) else Spacer(Modifier.size(34.dp))
            Spacer(Modifier.width(14.dp))
            Text(a.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Checkbox(a.pkg in chosen, { c -> s.gatedApps = if (c) chosen + a.pkg else chosen - a.pkg })
        }
    }
    Spacer(Modifier.height(20.dp))
    BigButton("Continue", onClick = next)
}

@Composable
private fun AiStep(next: () -> Unit) {
    val ctx = LocalContext.current
    val s = App.settings
    var key by remember { mutableStateOf(s.geminiKey) }
    Head("✨", "Smarter lessons with AI", "Optional and free. A Gemini key lets the app write notes, quizzes and flashcards from each video — even ones without captions.")
    Text("1. Open Google AI Studio and sign in.\n2. Tap \"Create API key\".\n3. Copy it and paste it here.", style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(14.dp))
    GhostButton("Open aistudio.google.com/apikey", color = MaterialTheme.colorScheme.primary) { openUrl(ctx, "https://aistudio.google.com/apikey") }
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(key, { key = it.trim() }, label = { Text("Gemini API key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
    Text("Groq, OpenRouter and Claude keys can be added in Settings.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(24.dp))
    BigButton(if (key.isBlank()) "Skip for now" else "Save and continue") { s.geminiKey = key; next() }
}

@Composable
private fun PermStep(next: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); tick++ } }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    Head("🔐", "Last step: permissions", "Locked In needs these to work. It checks which app is open (and, for the Shorts/Reels blocker, which screen). It never reads your text or messages, and what it sees stays on your phone.")
    val acc = remember(tick) { GuardService.isRunning() }
    PermRow("Accessibility service", "Settings → Accessibility → Locked In → On. Runs the lesson lock, the gate and focus mode.", acc) { openAccessibility(ctx) }
    if (Build.VERSION.SDK_INT >= 33) {
        val granted = remember(tick) { ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
        PermRow("Notifications", "Timers and an evening reminder when your streak is at risk.", granted) { notif.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
    val bat = remember(tick) { ignoringBattery(ctx) }
    PermRow("Run in the background", "So the phone doesn't close Locked In to save battery.", bat) { requestBattery(ctx) }
    Spacer(Modifier.height(24.dp))
    BigButton(if (acc) "Start" else "Finish (turn on accessibility later)", color = if (acc) Brand.Mint else MaterialTheme.colorScheme.primary,
        textColor = if (acc) androidx.compose.ui.graphics.Color(0xFF00281A) else MaterialTheme.colorScheme.onPrimary, onClick = next)
}

@Composable
private fun Choice(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    val stroke = if (selected) MaterialTheme.colorScheme.primary else extra.stroke
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else extra.card)
            .border(1.5.dp, stroke, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 2)
    }
}
