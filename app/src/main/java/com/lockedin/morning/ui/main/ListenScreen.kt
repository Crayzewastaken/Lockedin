package com.lockedin.morning.ui.main

import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.lockedin.morning.ui.theme.tone
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Listen
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Fsrs
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

/** The phone reads your cards to you. It goes on with the screen off. */
@Composable
fun ListenScreen(onBack: () -> Unit) = GrowPage("Read aloud", onBack) { pad ->
    val now by Listen.now.collectAsState()
    val n = now
    if (n == null || n.error != null || n.done) ListenSetup(n, Modifier.padding(pad)) else Player(n, Modifier.padding(pad))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListenSetup(last: Listen.Now?, modifier: Modifier) {
    val ctx = LocalContext.current
    val s = App.settings
    val scope = rememberCoroutineScope()
    var source by rememberSaveable { mutableStateOf("") }
    val exams = watch { Exams.coming().filter { it.notes.isNotEmpty() } }
    val max = watch { s.listenMax }
    val n by produceState<Int?>(null, source, max, last) { value = Listen.cards(source, max).size }
    val texts by produceState(false) { value = Listen.cards("text", 1).isNotEmpty() }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        last?.error?.let {
            Banner("No voice", it, tone.Rose, "Settings") { try { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
            Spacer(Modifier.height(14.dp))
        }
        if (last?.done == true) {
            val right = last.rated.values.count { it > Fsrs.AGAIN }
            Banner("You heard ${last.cards.size} cards", if (last.rated.isEmpty()) "You rated none, so they stay in Review." else "You knew $right of the ${last.rated.size} that you rated.", tone.Mint, null) {}
            Spacer(Modifier.height(14.dp))
        }
        Text("Put in your headphones and go for a walk. You hear the question, then you have time to think, then you hear the answer.", color = extra.muted)
        OneCard(watch { s.listenThink }, watch { s.listenSpeed })
        SectionTitle("Which cards", Modifier.padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("🧠 Review", source == "") { source = "" }
            if (texts) SelectChip("❤️ By heart", source == "text") { source = "text" }
            exams.forEach { e -> SelectChip("${Exams.EMOJI} ${e.title}", source == e.id) { source = e.id } }
        }
        SectionTitle("How many", Modifier.padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(10, 20, 50).forEach { k -> SelectChip("$k", max == k) { s.listenMax = k } } }
        SectionTitle("Time to think", Modifier.padding(top = 12.dp))
        val think = watch { s.listenThink }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(3, 5, 8, 12).forEach { k -> SelectChip("$k s", think == k) { s.listenThink = k } } }
        SectionTitle("Speed", Modifier.padding(top = 12.dp))
        val speed = watch { s.listenSpeed }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(80 to "Slow", 100 to "Normal", 125 to "Fast").forEach { (k, t) -> SelectChip(t, speed == k) { s.listenSpeed = k } } }
        Spacer(Modifier.height(24.dp))
        val empty = n == 0
        BigButton(if (empty) "No cards yet" else n?.let { if (it == 1) "Start, 1 card" else "Start, $it cards" } ?: "Start", enabled = (n ?: 0) > 0) {
            scope.launch { Listen.start(ctx, Listen.cards(source, max)) }
        }
        Text(if (empty) "Finish a lesson, or make cards from a book page or your study notes." else "It goes on when the screen is off. The buttons on your headphones work too.",
            style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
    }
}

@Composable
private fun Player(n: Listen.Now, modifier: Modifier) {
    val c = n.card ?: return
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Bar((n.i + 1) / n.cards.size.toFloat(), Modifier.weight(1f), color = MaterialTheme.colorScheme.tertiary)
            Text("  ${n.i + 1}/${n.cards.size}", style = MaterialTheme.typography.labelLarge, color = extra.muted)
        }
        AnimatedContent(n.i, Modifier.weight(1f), label = "card") { i ->
            val card = n.cards.getOrNull(i) ?: c
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(card.front, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(22.dp))
                if (n.step == Listen.Step.ANSWER && i == n.i) Text(Listen.answer(card), style = MaterialTheme.typography.titleLarge, color = tone.Mint, textAlign = TextAlign.Center)
                else Text(if (!n.playing) "Paused" else if (n.step == Listen.Step.THINK) "Think…" else "Listen", style = MaterialTheme.typography.titleMedium, color = extra.muted)
            }
        }
        Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.Rounded.SkipPrevious, "Back", 60.dp, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface) { Listen.skip(-1) }
            Round(if (n.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (n.playing) "Pause" else "Play", 84.dp, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) { Listen.toggle() }
            Round(Icons.Rounded.SkipNext, "Next", 60.dp, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface) { Listen.skip(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Forgot", Modifier.weight(1f), color = tone.Rose) { Listen.rate(false) }
            GhostButton("I knew it", Modifier.weight(1f), color = tone.Mint) { Listen.rate(true) }
        }
        Text("You do not have to rate. Cards without a rating stay in Review.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
        Text("Stop", style = MaterialTheme.typography.labelLarge, color = extra.muted, modifier = Modifier.clip(CircleShape).clickable { Listen.stop() }.padding(horizontal = 24.dp, vertical = 14.dp))
    }
}

@Composable
private fun Round(icon: ImageVector, name: String, size: Dp, color: Color, tint: Color, onClick: () -> Unit) =
    Box(Modifier.size(size).clip(CircleShape).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, name, Modifier.size(size / 2), tint = tint) }


/** One card as you hear it: the question, a quiet gap to think, then the answer. The gap follows the time to think. */
@Composable
private fun OneCard(think: Int, speed: Int) {
    val voice = MaterialTheme.colorScheme.primary; val answer = tone.Mint; val quiet = extra.stroke
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val label = MaterialTheme.typography.labelMedium.copy(color = extra.muted)
    val q = 4f * 100 / speed; val a = 2.5f * 100 / speed
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().padding(top = 16.dp).height(64.dp)
        .semantics { contentDescription = "Each card: the question, $think seconds to think, then the answer." }) {
        val total = q + think + a; val gap = 8.dp.toPx()
        val w = size.width - 2 * gap
        val mid = 22.dp.toPx()
        fun wave(x0: Float, x1: Float, c: androidx.compose.ui.graphics.Color, seed: Int) {
            val step = 5.dp.toPx(); var x = x0 + step / 2; var i = seed
            while (x < x1) {
                val h = (6 + (kotlin.math.abs(kotlin.math.sin(i * 1.7f) * 13 + kotlin.math.sin(i * 0.6f) * 5))).dp.toPx()
                drawLine(c, androidx.compose.ui.geometry.Offset(x, mid - h / 2), androidx.compose.ui.geometry.Offset(x, mid + h / 2), 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                x += step; i++
            }
        }
        val x1 = w * q / total; val x2 = x1 + gap + w * think / total; val x3 = size.width
        wave(0f, x1, voice, 1)
        drawLine(quiet, androidx.compose.ui.geometry.Offset(x1 + gap, mid), androidx.compose.ui.geometry.Offset(x2, mid), 2.dp.toPx(),
            androidx.compose.ui.graphics.StrokeCap.Round, androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
        wave(x2 + gap, x3, answer, 7)
        val y = mid + 22.dp.toPx()
        drawText(measure, "question", androidx.compose.ui.geometry.Offset(0f, y), style = label)
        val t = measure.measure("think $think s", label)
        drawText(t, topLeft = androidx.compose.ui.geometry.Offset(((x1 + x2) / 2 - t.size.width / 2).coerceAtLeast(0f), y))
        val r = measure.measure("answer", label)
        drawText(r, topLeft = androidx.compose.ui.geometry.Offset(size.width - r.size.width, y))
    }
}
