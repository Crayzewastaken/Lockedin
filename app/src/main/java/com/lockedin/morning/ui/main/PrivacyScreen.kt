package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Crash
import com.lockedin.morning.core.Pro
import com.lockedin.morning.core.Social
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

/** The privacy policy. PRIVACY.md in the repository has the same text: change both together. */
object Privacy {
    const val URL = "https://github.com/Pingobytes/Lockedin/blob/main/PRIVACY.md"
    const val UPDATED = "17 December 2026"
    val TEXT = listOf(
        "The short version" to "Locked In has no ads and no trackers. Your data stays on your phone. It goes to a server only if you turn on a feature that needs one, and this page names each of them.",
        "What stays on your phone" to "Your lessons, notes, cards, habits, goals, check-ins, study times, reading plans, exams and your marks, screen time, app list, settings and history.",
        "The accessibility service" to "It sees which app is open, so that it can lock the phone, show the pause and block apps. In a browser it reads the address bar, to find the sites that you block. For the Shorts and Reels blocker it checks which screen is open. It does not save what is on your screen, and it sends none of it anywhere.",
        "The microphone (only for silent study)" to "While the timer runs, your phone checks the sound for voices. It looks at a short piece of sound and then forgets it. It does not save it, send it or understand words. The microphone is off when the session ends. Android shows a green dot while it is on. Without silent study, the app never uses it.",
        "Voice: read aloud and speech to text" to "Read aloud gives the text of your cards to the voice app (text-to-speech) on your phone. The microphone button in a text field opens the speech app on your phone, and Locked In gets only the words. These apps are not part of Locked In. They can use the internet, and they have their own privacy policies.",
        "Friends (off until you turn it on)" to "The server gets your name, emoji, XP, streak, level and if you did today's lesson. It also keeps your friends, groups and cheers. If you join a morning challenge, it gets the days on which you finished the morning lock. If you study with a friend or a group, it gets the length, your timer and if you ended early. That friend or group sees this, the server never gets the subject, and it deletes this data after about a day. If you plan a fixed time with a friend, it keeps the days, the time, your time zone and the days on which you studied, until one of you stops the plan. Friends and people in your league or groups can see this. There is no email and no password: your phone has a random key.",
        "Instant notices (only with Friends)" to "Friends uses Firebase Cloud Messaging from Google, so that a notice arrives at once. Google gives the app on your phone a random ID, and our server keeps it. When there is news, our server sends one word to that ID, for example \"study\". The message has no names and no text. Your phone then gets the news from our server. Google can see when a message arrives and your internet address. When you turn Friends off, our server deletes the ID and the app stops this. If Friends was never on, the app does not ask Google for an ID.",
        "AI" to "If you add your own AI key, the text of a lesson, your answers, what you write after a study session, the text of a book page that you photograph, what you say in Explain it back or Teach it back with the cards of that topic, your goal and the numbers for the coach go from your phone to that company (Google, Groq, OpenRouter or Anthropic). With Pro and no Gemini key, they go through our server to Google. Our server counts the requests and does not save the text. Check-in notes are never sent.",
        "Videos and web pages" to "Lessons load from YouTube. If you make a lesson from a link, your phone opens that page. These sites see your internet address, the same as in a browser.",
        "Pro" to "The server keeps your licence key and a code made from your phone's ID, to limit a key to 3 phones and the trial to once. If you buy Pro, Stripe handles the payment. We get your email address, to send you the key with Resend, and never your card number. The cloud backup is locked on your phone with your key. We cannot read it.",
        "Crash reports" to "If the app crashes, it asks you before it sends anything. A report has the error, the app build, the Android version and the phone model. It has no name and no ID. Reports are deleted 90 days after the last time they happen.",
        "Photos of book pages" to "When you make cards from a book page, your phone reads the text from the picture itself, with a text reader from Google that is part of the app. The picture is never sent. The app deletes its own photo when the text is read. Google can get technical data about the reader, for example its speed and errors, but not your picture or text.",
        "Barcode scanner" to "The scanner is part of Google Play services. Locked In gets only the code, not the picture. The code stays on your phone.",
        "Where the server is" to "We use Supabase for the server. We do not sell your data or share it for ads.",
        "Delete your data" to "Settings → Privacy → Delete my server data. This deletes your friends profile with all that belongs to it, and your cloud backup. Your Pro licence stays, because Pro needs it. To delete the data on your phone, uninstall the app.",
        "Children" to "Friends and Pro are for people of 13 years and older.",
        "Questions" to "Send an email to pingobytes@gmail.com.",
    )
}

@Composable
fun PrivacyPage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val friends = watch { App.settings.socialOn }
    val key = watch { App.settings.proKey.isNotEmpty() }
    AppCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("Your data on the server", style = MaterialTheme.typography.titleMedium)
        Text(when {
            friends && key -> "Friends is on, and you have a Pro key. The server has your friends profile and maybe a cloud backup."
            friends -> "Friends is on. The server has your friends profile."
            key -> "You have a Pro key. The server can have a cloud backup."
            else -> "Friends is off and you have no Pro key. The server has no data about you."
        }, style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
        if (friends || key) {
            Spacer(Modifier.height(12.dp))
            GhostButton(if (busy) "Deleting…" else "Delete my server data", color = tone.Rose) { if (!busy) ask = true }
        }
    }
    AppCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text("Privacy policy", style = MaterialTheme.typography.titleLarge)
        Text("Last change: ${Privacy.UPDATED}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        Privacy.TEXT.forEach { (t, b) ->
            Text(t, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
            Text(b, style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.height(14.dp))
        GhostButton("Open on the web") { openUrl(ctx, Privacy.URL) }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Delete your server data?") },
        text = { Text("This deletes your friends profile, friends, groups, challenges and league place, and your cloud backup. It also turns off Friends and the daily cloud backup. The data on this phone stays. You cannot undo this.") },
        confirmButton = {
            TextButton(onClick = {
                ask = false; busy = true
                scope.launch {
                    val msg = try {
                        Pro.deleteCloudBackup()
                        if (App.settings.socialSecret.isNotEmpty()) Social.leave()
                        "Your server data is deleted"
                    } catch (e: Exception) { "Not deleted: ${e.message} Try again." }
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    busy = false
                }
            }) { Text("Delete", color = tone.Rose) }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
    )
}

/** After a crash: shows the report and asks before it is sent. */
@Composable
fun CrashDialog() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var trace by remember { mutableStateOf(Crash.pending(ctx)) }
    var show by remember { mutableStateOf(false) }
    val t = trace ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Locked In stopped last time") },
        text = {
            Column {
                Text("Sorry about that. Send the error, so that it can be fixed? It has the error, the app build, the Android version and the phone model. It has no name and no ID.")
                TextButton(onClick = { show = !show }) { Text(if (show) "Hide the report" else "Show the report") }
                if (show) Text(t, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = extra.muted,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                trace = null
                App.scope.launch {
                    val ok = try { Crash.send(ctx, t); true } catch (_: Exception) { false }
                    scope.launch { Toast.makeText(ctx, if (ok) "Thank you. The report is sent." else "No connection. The app asks again next time.", Toast.LENGTH_LONG).show() }
                }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = { Crash.clear(ctx); trace = null }) { Text("Do not send") } },
    )
}
