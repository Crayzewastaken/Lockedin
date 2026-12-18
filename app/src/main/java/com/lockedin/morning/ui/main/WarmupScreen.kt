package com.lockedin.morning.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.review.ReviewSession
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Medal
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone

/** On the day of an exam: a short review of its hardest cards, then good luck. */
@Composable
fun WarmupScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit = {}) = GrowPage("Warm up", onBack) { pad ->
    val e = remember(id) { Exams.byId(id) }
    var result by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    Column(Modifier.fillMaxSize().padding(pad)) {
        if (e == null) { Text("This exam is gone.", Modifier.padding(20.dp)); return@Column }
        val r = result
        if (r == null) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("${e.title}, today", style = MaterialTheme.typography.headlineSmall)
                Text("Up to 10 cards of this exam, the hardest first. Then put the phone away.", color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            }
            ReviewSession(limit = 10, modifier = Modifier.weight(1f), load = { Exams.warmup(e) }) { n, right ->
                if (n > 0) Progress.log("review", "Warm-up for an exam: $right of $n right", e.title)
                Exams.warmedUp(e.id)
                result = n to right
            }
        } else Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Medal("🎓", tint = tone.Gold)
            Spacer(Modifier.height(14.dp))
            Text("Ready for ${e.title}", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(
                (if (r.first > 0) "${r.second} of ${r.first} right. " else "") + "Breathe in slowly, and breathe out slowly. You know more than you think. Good luck!",
                color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
            BigButton("Done", Modifier.fillMaxWidth(), onClick = onBack)
            Spacer(Modifier.height(10.dp))
            GhostButton("Breathe for 1 minute", onClick = { onOpen("calm") })
        }
    }
}
