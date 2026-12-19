package com.lockedin.morning.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Ready
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.More
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch

/** Unified exam readiness hub: one 0..100 score built from chapters, re-reads, cards, recall checks and logistics. */
@Composable
fun ReadyScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit) = GrowPage("Exam readiness", onBack) { pad ->
    val e = watch { Exams.byId(id) }
    if (e == null) {
        Text("This exam is gone.", Modifier.padding(pad).padding(20.dp))
        return@GrowPage
    }
    val today = Time.todayDate()
    val kits = watch { com.lockedin.morning.App.settings.kits }
    val mornings = watch { com.lockedin.morning.App.settings.mornings }
    val rereads = watch { com.lockedin.morning.App.settings.rereads }
    val tests = watch { com.lockedin.morning.App.settings.tests }
    val papers = watch { com.lockedin.morning.App.settings.papers }
    val blurts = watch { com.lockedin.morning.App.settings.blurts }
    val taught = watch { com.lockedin.morning.App.settings.taught }
    val report by produceState<Ready.Report?>(null, e, today, kits, mornings, rereads, tests, papers, blurts, taught) {
        value = Ready.load(e, today)
    }
    val r = report ?: return@GrowPage
    val color = when {
        r.score >= 85 -> tone.Mint
        r.score >= 60 -> tone.Gold
        else -> tone.Rose
    }

    Column(
        Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(e.title, style = MaterialTheme.typography.headlineSmall)
        AppCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(r.score / 100f, Modifier.size(96.dp), color = color, stroke = 10.dp) {
                    Text("${r.score}", style = MaterialTheme.typography.headlineMedium, color = color)
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.label, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (e.past(today)) "Exam day has passed."
                        else "${Exams.inDays(e.daysLeft(today)).replaceFirstChar { it.uppercase() }}. Built from your study data on this phone.",
                        style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        r.next?.let { next ->
            BigButton("Next: ${next.title}") {
                if (next.route == "exam/${e.id}") onBack() else onOpen(next.route)
            }
        }

        SectionTitle("Breakdown")
        Group {
            r.parts.forEachIndexed { idx, part ->
                if (idx > 0) GroupLine(68.dp)
                val pColor = when {
                    part.percent >= 85 -> tone.Mint
                    part.percent >= 50 -> tone.Gold
                    else -> tone.Rose
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { if (part.route == "exam/${e.id}") onBack() else onOpen(part.route) }
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Ring(part.percent / 100f, Modifier.size(38.dp), color = pColor, stroke = 4.dp) {
                        Text(if (part.done) "✓" else "${part.percent}", style = MaterialTheme.typography.labelSmall, color = pColor)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(part.title, style = MaterialTheme.typography.titleMedium)
                        Text(part.detail, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                    Spacer(Modifier.width(10.dp))
                    More()
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            "Weights: chapters 35%, card memory 20%, recall check 20%, re-reads 15%, exam-day prep 10%.",
            style = MaterialTheme.typography.bodySmall, color = extra.muted,
        )
    }
}
