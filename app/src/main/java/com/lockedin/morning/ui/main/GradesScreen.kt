package com.lockedin.morning.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Grades
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch
import kotlin.math.roundToInt

/** Grade target calculator: enter coursework marks and see what you need on the final exam. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradesScreen(id: String, onBack: () -> Unit) = GrowPage("Grade goal", onBack) { pad ->
    val e = remember(id) { Exams.byId(id) }
    val plan = watch { Grades.plan(id) }
    val calc = remember(plan) { Grades.calc(plan) }

    var name by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var mark by rememberSaveable { mutableStateOf("") }
    var whatIf by rememberSaveable { mutableIntStateOf(75) }

    val wInt = weight.toIntOrNull()
    val mInt = mark.toIntOrNull()
    val canAdd = name.isNotBlank() && wInt != null && wInt in 1..100 && mInt != null && mInt in 0..100 && plan.items.size < Grades.MAX_ITEMS

    Column(
        Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (e != null) Text(e.title, style = MaterialTheme.typography.headlineSmall)
        HeroCard(calc)

        SectionTitle("Target course grade")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Grades.TARGET_PRESETS.forEach { t -> SelectChip("$t%", plan.target == t) { Grades.setTarget(id, t) } }
        }
        AppCard(Modifier.fillMaxWidth()) {
            IntSlider("Exact target", plan.target, 40..100, format = { "$it%" }) { Grades.setTarget(id, it) }
        }

        if (calc.weightLeft > 0) {
            SectionTitle("What if you score…")
            AppCard(Modifier.fillMaxWidth()) {
                val predicted = Grades.finalWith(plan, whatIf)
                val hit = predicted >= calc.target
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$whatIf% on the final", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("→ $predicted%", style = MaterialTheme.typography.titleLarge, color = if (hit) tone.Mint else tone.Gold)
                }
                Slider(
                    value = whatIf.toFloat(),
                    onValueChange = { whatIf = it.roundToInt() },
                    valueRange = 0f..100f,
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    ),
                )
                Text(
                    if (calc.weightDone == 0) "Add your marks below so this counts the rest of the course."
                    else "Based on ${calc.weightDone}% graded and ${calc.weightLeft}% left for the final.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted,
                )
            }
        }

        SectionTitle("Graded so far")
        if (plan.items.isNotEmpty()) Group {
            plan.items.forEachIndexed { idx, item ->
                if (idx > 0) GroupLine(16.dp)
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text("${item.weight}% weight · ${item.mark}% mark", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                    IconButton(onClick = { Grades.removeItem(id, idx) }) {
                        Icon(Icons.Rounded.Close, "Remove ${item.name}", Modifier.size(18.dp), tint = extra.muted)
                    }
                }
            }
        }

        AppCard(Modifier.fillMaxWidth()) {
            Text("Add an assignment or test", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                name,
                { name = it.replace("\n", "").take(40) },
                Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Name, for example Midterm") },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val num = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(
                    weight,
                    { weight = it.filter(Char::isDigit).take(3) },
                    Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Weight") },
                    suffix = { Text("%") },
                    keyboardOptions = num,
                )
                OutlinedTextField(
                    mark,
                    { mark = it.filter(Char::isDigit).take(3) },
                    Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Mark") },
                    suffix = { Text("%") },
                    keyboardOptions = num,
                )
            }
            Spacer(Modifier.height(12.dp))
            BigButton("Add mark", enabled = canAdd) {
                Grades.addItem(id, name, wInt!!, mInt!!)
                name = ""
                weight = ""
                mark = ""
            }
        }
    }
}

@Composable
private fun HeroCard(c: Grades.Calc) {
    val ringColor = when {
        c.overWeight -> tone.Rose
        c.complete -> if ((c.currentAverage ?: 0) >= c.target) tone.Mint else tone.Gold
        c.lockedIn -> tone.Mint
        c.impossible -> tone.Rose
        (c.neededOnFinal ?: 0) <= 75 -> tone.Mint
        (c.neededOnFinal ?: 0) <= 92 -> tone.Gold
        else -> tone.Rose
    }
    val ringValue = when {
        c.complete -> (c.currentAverage ?: 0) / 100f
        c.lockedIn -> 1f
        c.impossible -> 1f
        else -> (c.neededOnFinal ?: 0) / 100f
    }
    val ringText = when {
        c.overWeight -> "!"
        c.complete -> "${c.currentAverage}%"
        c.lockedIn -> "✓"
        c.impossible -> "${c.maxPossible}%"
        else -> "${c.neededOnFinal}%"
    }
    val headline = when {
        c.overWeight -> "Weights go over 100%"
        c.complete -> if ((c.currentAverage ?: 0) >= c.target) "Target reached" else "Course finished"
        c.lockedIn -> "Target already locked in"
        c.impossible -> "Above 100% needed"
        else -> "Need ${c.neededOnFinal}% on final"
    }
    val detail = when {
        c.overWeight -> "Your items add up to ${c.weightDone}%. Remove or fix one."
        c.complete -> "Your total weighted mark is ${c.currentAverage}%."
        c.lockedIn -> "Even 0% on the remaining ${c.weightLeft}% keeps you at or above ${c.target}%."
        c.impossible -> "With ${c.weightLeft}% left, the highest final mark is ${c.maxPossible}%."
        c.weightDone == 0 -> "No coursework added yet, so the whole course counts."
        else -> "Current average: ${c.currentAverage}% across ${c.weightDone}%. ${c.weightLeft}% left."
    }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(ringValue, Modifier.size(92.dp), color = ringColor, stroke = 9.dp) {
                Text(ringText, style = MaterialTheme.typography.titleLarge, color = ringColor)
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(headline, style = MaterialTheme.typography.titleLarge)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
