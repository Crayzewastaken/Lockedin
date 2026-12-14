package com.lockedin.morning.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Pro
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

/** Open the Pro screen from anywhere in the main app. */
fun openPro() { MainActivity.openRoute.value = "pro" }

/** A small "PRO" chip. */
@Composable
fun ProBadge() {
    Text("PRO", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Brand.Gold).padding(horizontal = 6.dp, vertical = 2.dp))
}

/** One line that says what Pro adds here. Tap to open the Pro screen. */
@Composable
fun ProHint(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { openPro() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ProBadge()
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = extra.muted)
    }
}

private val FEATURES = listOf(
    Triple("🤖", "AI with no key", "Notes, quizzes, flashcards and paths, with no AI key of your own."),
    Triple("🗺️", "Unlimited paths", "Every path you start is saved, with your place in each one."),
    Triple("📈", "Insights", "6 months of trends: learning against distracting time, and your best day."),
    Triple("☁️", "Cloud backup", "An encrypted backup every day. Move to a new phone with your key."),
    Triple("🤝", "Accountability partner", "A friend gets a notice when you give up early."),
    Triple("👥", "Study groups", "Private weekly boards with your own friends. Anyone can join with the code."),
    Triple("📅", "More schedules and strict modes", "Free has 2 schedules and Hold to exit. Pro has no limit, plus Type and Wait to exit."),
    Triple("🎨", "Themes and widget styles", "More colours and a see-through widget."),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProScreen(onBack: () -> Unit) {
    val s = App.settings
    val ctx = LocalContext.current
    val until = watch { s.proUntil }
    val active = until > System.currentTimeMillis()
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var lastCloud by remember { mutableStateOf<Long?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (active) try { lastCloud = Pro.cloudInfo() } catch (_: Exception) {} }

    fun run(block: suspend () -> String?) {
        busy = true; msg = null
        scope.launch {
            msg = try { block() } catch (e: Exception) { e.message ?: "Something went wrong" }
            busy = false
        }
    }

    androidx.compose.material3.Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Locked In Pro") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            AppCard(Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProBadge()
                    Spacer(Modifier.width(10.dp))
                    Text(Pro.status(), style = MaterialTheme.typography.titleMedium)
                }
                if (!active) {
                    Spacer(Modifier.height(12.dp))
                    Text("Try every Pro feature free for 7 days. No card needed.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                    Spacer(Modifier.height(12.dp))
                    BigButton(if (busy) "Starting…" else "Start the free trial", enabled = !busy, height = 52.dp) {
                        run { Pro.startTrial(); "Your 7-day trial is on." }
                    }
                    if (Pro.SHOP_URL.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        GhostButton("Get Pro") { openUrl(ctx, Pro.SHOP_URL) }
                    }
                }
            }

            SectionTitle("What you get", Modifier.padding(top = 16.dp, start = 4.dp))
            AppCard(Modifier.fillMaxWidth()) {
                FEATURES.forEach { (e, t, d) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                        Text(e, fontSize = 22.sp, modifier = Modifier.widthIn(min = 36.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(t, style = MaterialTheme.typography.titleSmall)
                            Text(d, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                    }
                }
            }

            if (active) {
                SectionTitle("Cloud backup", Modifier.padding(top = 16.dp, start = 4.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    Text(lastCloud?.let { "Last backup: " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(it) }
                        ?: "No cloud backup yet.", style = MaterialTheme.typography.bodyMedium)
                    Text("The app backs up once a day by itself. The backup is locked with your key, so only you can open it.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton("Back up now", Modifier.weight(1f)) {
                            run { val kb = Pro.cloudBackup(); lastCloud = System.currentTimeMillis(); "Backed up ($kb KB)." }
                        }
                        GhostButton("Restore", Modifier.weight(1f)) { confirmRestore = true }
                    }
                }
            }

            SectionTitle(if (active) "Your key" else "Have a key?", Modifier.padding(top = 16.dp, start = 4.dp))
            AppCard(Modifier.fillMaxWidth()) {
                if (active && s.proKey.isNotEmpty() && !Pro.trial) {
                    Text(s.proKey, style = MaterialTheme.typography.titleMedium)
                    Text("Keep this key. Type it on a new phone to get Pro and your cloud backup back.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                } else {
                    OutlinedTextField(key, { key = it.uppercase().take(20) }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("LI-XXXX-XXXX-XXXX") }, shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(10.dp))
                    BigButton("Use this key", enabled = key.length >= 14 && !busy, height = 50.dp) {
                        run { Pro.redeem(key); key = ""; "Pro is on. Thank you!" }
                    }
                }
            }

            if (busy) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            msg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp, start = 4.dp)) }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (confirmRestore) AlertDialog(
        onDismissRequest = { confirmRestore = false },
        title = { Text("Restore from the cloud?") },
        text = { Text("This replaces everything in Locked In with your last cloud backup. The app then restarts.") },
        confirmButton = { TextButton(onClick = { confirmRestore = false; run { Pro.cloudRestore(); null } }) { Text("Restore") } },
        dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
    )
}
