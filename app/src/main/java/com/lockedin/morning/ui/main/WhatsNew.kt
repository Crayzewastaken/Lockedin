package com.lockedin.morning.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lockedin.morning.App
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.extra

/**
 * The popup after an update. Add a [Note] for every release that users should hear about.
 * Builds with no note (small fixes) show nothing.
 */
object WhatsNew {
    data class Item(val emoji: String, val title: String, val text: String)
    data class Note(val build: Int, val items: List<Item>)
    data class Section(val title: String, val items: List<Item>)

    /** Newest first. */
    val NOTES = listOf(
        Note(53, listOf(
            Item("🎉", "What's new", "After each update, this screen shows what changed. To see it again, open Settings → Backup & about."),
            Item("🧭", "Feature tour", "To see every feature, tap All features in Settings → Backup & about."),
        )),
        Note(51, listOf(
            Item("🟢", "Week dots on the widget", "The large widget shows the last 7 days. Green is a good day."),
            Item("🌙", "One notice on Sunday", "On Sunday the weekly report comes, and the daily recap does not."),
        )),
        Note(50, listOf(
            Item("↩️", "Undo in Review", "Tapped the wrong rating? Tap Undo."),
            Item("🟢", "Week dots", "Today shows the last 7 days. A lesson or 10 reviews makes a day green."),
            Item("⏭️", "Skipped today", "If you leave the lesson without a pass, Today says so. Tap Do it now."),
        )),
        Note(49, listOf(
            Item("🔕", "Silence during focus", "Turn on Do Not Disturb during focus. Settings → Reminders."),
            Item("⏰", "Schedule heads-up", "A notice comes 15 minutes before a schedule starts."),
            Item("⏱️", "Gate minutes", "The gate shows your time in that app today."),
            Item("📤", "Share your week", "Send your weekly report as a short text."),
            Item("⚙️", "Fewer settings", "14 tiles instead of 18. Quiet hours are in Schedules. AI keys are in Daily lesson."),
        )),
    )

    val TOUR = listOf(
        Section("The daily lesson", listOf(
            Item("🔒", "Morning lesson", "In the morning, your phone locks to a short video and a quiz. Get 70% right to unlock it."),
            Item("☕", "Breaks", "You get 15 minutes of breaks per lesson. The lesson comes back when the timer ends."),
            Item("🆘", "Emergency exit", "Hold the exit button for 2 seconds. Calls and alarms always work."),
            Item("🔎", "Pick your video", "In Learn, search a topic or paste a YouTube link. You can also share a video from YouTube."),
            Item("🗺️", "Paths", "In Learn, type any topic. With an AI key, you get a course with one unit a day."),
        )),
        Section("Remember it", listOf(
            Item("🧠", "Review", "Each lesson makes flashcards. They come back just before you would forget them."),
            Item("🔥", "Streak", "Do a lesson or 10 reviews each day. Each 7 days in a row earns a freeze."),
            Item("⚡", "XP and quests", "Get XP for lessons, reviews, focus and back-outs. Do 3 small quests each day."),
        )),
        Section("Less scrolling", listOf(
            Item("🌬️", "Mindful gate", "A breathing pause before distracting apps and sites. It grows each time."),
            Item("🏦", "Screen-time bank", "20 free minutes a day. Earn more with lessons and right cards."),
            Item("⌛", "Daily limits", "Set a time limit per app or site. At the limit, it locks until midnight."),
            Item("🚫", "Shorts & Reels", "Block Shorts and Reels, and keep the rest of the app."),
            Item("🎯", "Focus", "Start a focus session from Today, the Quick Settings tile or the app icon. Distracting apps are blocked."),
            Item("📅", "Schedules", "Repeating focus blocks, for example Study or Bedtime. Quiet hours are here too."),
            Item("🛡️", "Strict mode", "Make the exit harder: hold, type a phrase, or wait."),
            Item("⏸️", "Pause", "Turn everything off for a while, for example on a sick day."),
        )),
        Section("Progress and friends", listOf(
            Item("📊", "Weekly report", "In You: learning time, distracting time, top apps and your reasons."),
            Item("👋", "Friends", "Add friends with a code. Cheer them on and join a weekly league."),
            Item("🔔", "Reminders", "Streak at risk, a 9 pm recap and a Sunday report. Each one has a switch."),
            Item("📱", "Widget", "Long-press the home screen → Widgets → Locked In."),
            Item("💾", "Backup", "Settings → Backup & about. One file moves everything to a new phone."),
        )),
    )

    /** Notes newer than [seen], up to [current]. */
    fun since(seen: Int, current: Int) = NOTES.filter { it.build in (seen + 1)..current }

    /** What to show at app start, or null. A user who never saw this popup gets the full tour. */
    fun pending(current: Int): Pair<List<Note>, Boolean>? {
        val seen = App.settings.seenBuild
        if (current <= 0 || seen >= current) return null
        if (seen == 0) return NOTES.filter { it.build <= current }.take(1) to true
        val notes = since(seen, current)
        if (notes.isEmpty()) { App.settings.seenBuild = current; return null }
        return notes to false
    }
}

@Composable
fun WhatsNewDialog(notes: List<WhatsNew.Note>, tour: Boolean, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 28.dp, bottom = 12.dp)) {
                    Text(if (notes.isEmpty() && tour) "All features" else "What's new", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (notes.isNotEmpty()) {
                        Text(if (notes.size == 1) "Build ${notes[0].build}" else "Builds ${notes.last().build}–${notes.first().build}",
                            style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                        Spacer(Modifier.height(12.dp))
                        notes.flatMap { it.items }.forEach { Entry(it) }
                    }
                    if (tour) WhatsNew.TOUR.forEach { sec ->
                        Text(sec.title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                        sec.items.forEach { Entry(it) }
                    }
                }
                BigButton("Got it", Modifier.padding(vertical = 16.dp), onClick = onClose)
            }
        }
    }
}

@Composable
private fun Entry(i: WhatsNew.Item) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Text(i.emoji, fontSize = 22.sp, modifier = Modifier.widthIn(min = 36.dp))
        Spacer(Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(i.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(i.text, style = MaterialTheme.typography.bodyMedium, color = extra.muted)
        }
    }
}
