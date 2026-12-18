package com.lockedin.morning.ui.main

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Morning
import com.lockedin.morning.learn.Morning.Kind
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.More
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch

/** The morning of an exam, worked out backwards from the start time. Change a number, and the times change. */
@Composable
fun MorningScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit) = GrowPage("Exam morning", onBack) { pad ->
    val e = remember(id) { Exams.byId(id) }
    if (e == null) { Text("This exam is gone.", Modifier.padding(pad).padding(20.dp)); return@GrowPage }
    val plan = watch { Morning.plan(id) }
    val steps = Morning.steps(plan, e.title).filter { it.kind != Kind.Ready }
    val wake = Morning.wake(plan)
    val ctx = LocalContext.current
    fun change(p: Morning.Plan) = Morning.save(id, p)

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
        Hero(wake, plan.start)

        SectionTitle("Your morning")
        Group {
            steps.forEachIndexed { i, s ->
                val open = s.kind == Kind.Review
                TimelineRow(s, first = i == 0, last = i == steps.lastIndex, onClick = if (open) { { onOpen("cram/$id") } } else null)
            }
        }

        SectionTitle("Adjust")
        Group {
            Stepper("Exam starts at", Morning.clock(plan.start), plan.start > Morning.START.first, plan.start < Morning.START.last, { change(plan.copy(start = Morning.bump(plan.start, -Morning.START_STEP, Morning.START))) },
                { change(plan.copy(start = Morning.bump(plan.start, Morning.START_STEP, Morning.START))) })
            GroupLine(16.dp)
            Stepper("Travel", min(plan.travel), plan.travel > Morning.TRAVEL.first, plan.travel < Morning.TRAVEL.last,
                { change(plan.copy(travel = Morning.bump(plan.travel, -Morning.TRAVEL_STEP, Morning.TRAVEL))) },
                { change(plan.copy(travel = Morning.bump(plan.travel, Morning.TRAVEL_STEP, Morning.TRAVEL))) })
            GroupLine(16.dp)
            Stepper("Arrive early", min(plan.early), plan.early > Morning.EARLY.first, plan.early < Morning.EARLY.last,
                { change(plan.copy(early = Morning.bump(plan.early, -Morning.EARLY_STEP, Morning.EARLY))) },
                { change(plan.copy(early = Morning.bump(plan.early, Morning.EARLY_STEP, Morning.EARLY))) })
            GroupLine(16.dp)
            Stepper("Light review", if (plan.review == 0) "Off" else min(plan.review), plan.review > Morning.REVIEW.first, plan.review < Morning.REVIEW.last,
                { change(plan.copy(review = Morning.bump(plan.review, -Morning.REVIEW_STEP, Morning.REVIEW))) },
                { change(plan.copy(review = Morning.bump(plan.review, Morning.REVIEW_STEP, Morning.REVIEW))) })
            GroupLine(16.dp)
            Stepper("Breakfast", if (plan.breakfast == 0) "Off" else min(plan.breakfast), plan.breakfast > Morning.BREAKFAST.first, plan.breakfast < Morning.BREAKFAST.last,
                { change(plan.copy(breakfast = Morning.bump(plan.breakfast, -Morning.BREAKFAST_STEP, Morning.BREAKFAST))) },
                { change(plan.copy(breakfast = Morning.bump(plan.breakfast, Morning.BREAKFAST_STEP, Morning.BREAKFAST))) })
            GroupLine(16.dp)
            Stepper("Get ready", min(plan.ready), plan.ready > Morning.READY.first, plan.ready < Morning.READY.last,
                { change(plan.copy(ready = Morning.bump(plan.ready, -Morning.READY_STEP, Morning.READY))) },
                { change(plan.copy(ready = Morning.bump(plan.ready, Morning.READY_STEP, Morning.READY))) })
        }

        if (wake < 0) Text("This wake-up is before midnight. Start the exam later, or make a step shorter.",
            style = MaterialTheme.typography.bodySmall, color = tone.Rose, modifier = Modifier.padding(top = 10.dp))

        BigButton("Set alarm for ${Morning.clock(wake)}", Modifier.padding(top = 20.dp)) {
            Morning.save(id, plan)
            val alarm = Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, Morning.hourOf(wake))
                .putExtra(AlarmClock.EXTRA_MINUTES, Morning.minuteOf(wake))
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Exam: ${e.title}")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            try { ctx.startActivity(alarm) }
            catch (_: ActivityNotFoundException) { Toast.makeText(ctx, "No clock app found", Toast.LENGTH_SHORT).show() }
        }
        Text("Your clock app sets the alarm. You can check it there.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun min(n: Int) = "$n min"

/** The wake-up time over a sunrise. An earlier wake-up gives a lower sun. */
@Composable
private fun Hero(wake: Int, start: Int) {
    val sun by animateFloatAsState(Morning.sunHeight(wake), label = "sun")
    val gold = Color(0xFFFFB454)
    val line = extra.stroke
    val ground = extra.stroke.copy(alpha = 0.35f)
    AppCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val w = size.width; val h = size.height
            val horizon = h * 0.78f
            // The sun: from just above the horizon line (early) to high in the sky (late).
            val r = 20.dp.toPx()
            val c = Offset(w * 0.68f, horizon - r * 0.4f - (horizon - r * 2.4f - 12.dp.toPx()) * sun)
            // The ground, under the horizon.
            drawRect(ground, Offset(0f, horizon), androidx.compose.ui.geometry.Size(w, h - horizon))
            clipRect(bottom = horizon) {
                // A soft glow: a fade and two rings.
                drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.55f), Color.Transparent), c, r * 3.6f), r * 3.6f, c)
                drawCircle(gold.copy(alpha = 0.22f), r * 2.2f, c)
                drawCircle(gold.copy(alpha = 0.38f), r * 1.6f, c)
                drawCircle(gold, r, c)
            }
            // The path of dots, from the left to the sun.
            val a = Offset(w * 0.08f, horizon)
            val ctrl = Offset(w * 0.40f, c.y + (horizon - c.y) * 0.15f - 24.dp.toPx())
            val n = 14
            for (i in 0..n) {
                val t = i / n.toFloat()
                val x = (1 - t) * (1 - t) * a.x + 2 * (1 - t) * t * ctrl.x + t * t * (c.x - r * 1.9f)
                val y = (1 - t) * (1 - t) * a.y + 2 * (1 - t) * t * ctrl.y + t * t * c.y
                drawCircle(gold.copy(alpha = 0.25f + 0.6f * t), 2.5.dp.toPx(), Offset(x, y))
            }
            drawLine(line, Offset(0f, horizon), Offset(w, horizon), 2.dp.toPx(), StrokeCap.Round)
        }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp, top = 2.dp)) {
            Text(Morning.clock(wake), style = MaterialTheme.typography.displayMedium, color = tone.Gold)
            Text("Wake up", style = MaterialTheme.typography.titleMedium)
            Text("The exam starts at ${Morning.clock(start)}", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** One step: the time, a dot on the line, then the title and a short line. */
@Composable
private fun TimelineRow(s: Morning.Step, first: Boolean, last: Boolean, onClick: (() -> Unit)?) {
    val line = extra.stroke
    val card = extra.card
    val fill = when (s.kind) { Kind.Wake -> tone.Sky; Kind.Exam -> tone.Gold; else -> null }
    val a11y = "${Morning.clock(s.minute)}, ${s.title}"
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Open the review", onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(start = 16.dp, end = 16.dp),
    ) {
        Text(Morning.clock(s.minute), style = MaterialTheme.typography.titleMedium, color = if (fill != null) fill else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(52.dp).padding(top = 18.dp))
        Box(
            Modifier.width(30.dp).fillMaxHeight().drawBehind {
                val x = size.width / 2
                val y = 28.dp.toPx()
                val sw = 2.dp.toPx()
                drawLine(line, Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height), sw)
                if (fill != null) drawCircle(fill, 8.dp.toPx(), Offset(x, y))
                else { drawCircle(card, 8.dp.toPx(), Offset(x, y)); drawCircle(line, 8.dp.toPx(), Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(sw)) }
            },
        )
        Column(Modifier.weight(1f).padding(vertical = 14.dp)) {
            Text(s.title, style = MaterialTheme.typography.titleMedium)
            Text(s.sub, style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        if (onClick != null) { Spacer(Modifier.width(10.dp)); Box(Modifier.align(Alignment.CenterVertically)) { More() } }
    }
}

/** A name, then minus, the value and plus. */
@Composable
private fun Stepper(label: String, value: String, canLess: Boolean, canMore: Boolean, onLess: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        RoundButton(Icons.Rounded.Remove, "Less: $label", canLess, onLess)
        Text(value, style = MaterialTheme.typography.titleMedium, color = tone.Gold, maxLines = 1,
            modifier = Modifier.width(68.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        RoundButton(Icons.Rounded.Add, "More: $label", canMore, onMore)
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).alpha(if (enabled) 1f else 0.35f).clip(CircleShape).border(1.dp, extra.stroke, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, Modifier.size(20.dp)) }
}
