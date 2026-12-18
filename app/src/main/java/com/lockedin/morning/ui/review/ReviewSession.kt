package com.lockedin.morning.ui.review

import com.lockedin.morning.ui.theme.tone
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.learn.Fsrs
import com.lockedin.morning.learn.Lessons
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.launch

/**
 * A spaced-review session: due cards first, then new ones, mixed across videos.
 * Flashcards: think, flip, rate yourself. Multiple choice: pick; right = Good, wrong = Again.
 * [limit] caps the number of cards. [onFinish] gets (reviewed, right).
 */
@Composable
fun ReviewSession(limit: Int, modifier: Modifier = Modifier, repeatMissed: Boolean = false, load: (suspend () -> List<Card>)? = null, onFinish: (Int, Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var cards by remember { mutableStateOf<List<Card>?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    val requeued = remember { mutableStateListOf<Long>() }
    // The last rating, so a mis-tap can be taken back: (card before, rating, was it put back in the queue).
    var last by remember { mutableStateOf<Triple<Card, Int, Boolean>?>(null) }

    LaunchedEffect(limit) { cards = load?.invoke() ?: Lessons.reviewQueue(limit) }

    val list = cards
    if (list == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (list.isEmpty()) {
        Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            com.lockedin.morning.ui.theme.Medal("🎉", tint = tone.Mint)
            Spacer(Modifier.height(12.dp))
            Text("Nothing to review right now", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text("Finish a lesson to get new cards. Cards come back just before you'd forget them.",
                style = MaterialTheme.typography.bodyMedium, color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(24.dp))
            BigButton("Done") { onFinish(0, 0) }
        }
        return
    }
    if (index >= list.size) {
        LaunchedEffect(Unit) { onFinish(list.size, right) }
        return
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Bar(index.toFloat() / list.size, Modifier.weight(1f), color = MaterialTheme.colorScheme.tertiary)
            Text("  ${index + 1}/${list.size}", style = MaterialTheme.typography.labelLarge, color = extra.muted)
            last?.let { (before, rating, requeuedIt) ->
                Text("  Undo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        last = null
                        scope.launch {
                            Lessons.undo(before, rating)
                            if (rating > Fsrs.AGAIN) right--
                            if (requeuedIt) { requeued.remove(before.id); cards = list.dropLast(1) }
                            index--
                        }
                    })
            }
        }
        AnimatedContent(
            targetState = index,
            transitionSpec = { (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(200))) },
            label = "card",
            modifier = Modifier.weight(1f),
        ) { i ->
            val card = list[i]
            CardView(card) { rating ->
                scope.launch {
                    val updated = Lessons.rate(card, rating)
                    if (rating > Fsrs.AGAIN) right++
                    if (card.lapses < com.lockedin.morning.learn.Hard.LAPSES && updated.lapses >= com.lockedin.morning.learn.Hard.LAPSES)
                        android.widget.Toast.makeText(ctx, "You forgot this card ${updated.lapses} times. Make it easier later: Study, then Hard cards.", android.widget.Toast.LENGTH_LONG).show()
                    // A missed card comes back once more at the end of this session (in cram mode: until you know it).
                    val again = rating == Fsrs.AGAIN && (repeatMissed || card.id !in requeued)
                    if (again) {
                        requeued.add(card.id)
                        cards = list + updated
                    }
                    last = Triple(card, rating, again)
                    index++
                }
            }
        }
    }
}

@Composable
private fun CardView(card: Card, onRate: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var revealed by remember(card.id) { mutableStateOf(false) }
    var picked by remember(card.id) { mutableIntStateOf(-1) }
    val preview = remember(card.id) { Lessons.preview(card) }
    val typing = card.kind != CardKind.MCQ && App.settings.typeAnswers && com.lockedin.morning.learn.Typed.fits(card.back)
    var typed by remember(card.id) { mutableStateOf("") }
    // -1: not checked (or not typed). Else Typed.WRONG, CLOSE or RIGHT.
    var result by remember(card.id) { mutableIntStateOf(-1) }
    val suggest = if (result >= 0) com.lockedin.morning.learn.Typed.rating(result) else -1
    fun check() {
        if (typed.isBlank()) return
        result = com.lockedin.morning.learn.Typed.score(typed, card.back)
        haptic.performHapticFeedback(if (result == com.lockedin.morning.learn.Typed.RIGHT) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
        revealed = true
    }
    val title = remember(card.videoId) { mutableStateOf("") }
    LaunchedEffect(card.videoId) { title.value = App.db.videos().get(card.videoId)?.title ?: "" }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(8.dp))
            Text(
                (if (card.state == Fsrs.NEW) "New card. " else "") + title.value,
                style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            Text(card.front, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(20.dp))
            if (card.kind == CardKind.MCQ) {
                card.optionList().forEachIndexed { i, opt ->
                    val state = when {
                        picked < 0 -> 0
                        i == card.answer -> 1
                        i == picked -> 2
                        else -> 3
                    }
                    val bg = when (state) { 1 -> tone.Mint.copy(alpha = 0.18f); 2 -> tone.Rose.copy(alpha = 0.18f); else -> extra.card }
                    val stroke = when (state) { 1 -> tone.Mint; 2 -> tone.Rose; else -> extra.stroke }
                    Box(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(bg)
                            .border(1.5.dp, stroke, RoundedCornerShape(16.dp))
                            .clickable(enabled = picked < 0) {
                                picked = i
                                haptic.performHapticFeedback(if (i == card.answer) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
                            }
                            .heightIn(min = 56.dp).padding(16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { Text(opt, style = MaterialTheme.typography.bodyLarge, color = if (state == 3) extra.muted else MaterialTheme.colorScheme.onSurface) }
                }
                if (picked >= 0 && card.explain.isNotBlank()) {
                    Text(card.explain, style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                }
            } else if (revealed) {
                if (result >= 0) {
                    val (word, col) = when (result) {
                        com.lockedin.morning.learn.Typed.RIGHT -> "Right" to tone.Mint
                        com.lockedin.morning.learn.Typed.CLOSE -> "Almost" to tone.Gold
                        else -> "Not quite" to tone.Rose
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(col.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                            Text(word, style = MaterialTheme.typography.labelLarge, color = col)
                        }
                        Text("  You wrote: $typed", style = MaterialTheme.typography.bodyMedium, color = extra.muted, maxLines = 2)
                    }
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)).padding(18.dp)) {
                    Text(card.back, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
                if (card.at.isNotBlank()) Text("From the video at ${card.at}", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            } else if (typing) {
                androidx.compose.material3.OutlinedTextField(
                    typed, { typed = it.take(120) }, Modifier.fillMaxWidth(),
                    placeholder = { Text("Type or say the answer") }, singleLine = true, shape = RoundedCornerShape(16.dp),
                    trailingIcon = { com.lockedin.morning.ui.main.MicButton { said -> typed = said.take(120); check() } },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { check() }),
                )
                Text("I don't know. Show it.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp).clickable { revealed = true })
            } else {
                Text("Say the answer in your head, then flip.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
            }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 20.dp, top = 8.dp)) {
            when {
                card.kind == CardKind.MCQ && picked >= 0 ->
                    BigButton(if (picked == card.answer) "Correct, next" else "Next", color = if (picked == card.answer) tone.Mint else MaterialTheme.colorScheme.primary,
                        textColor = com.lockedin.morning.ui.theme.onColor(if (picked == card.answer) tone.Mint else MaterialTheme.colorScheme.primary)) {
                        onRate(if (picked == card.answer) Fsrs.GOOD else Fsrs.AGAIN)
                    }
                card.kind == CardKind.MCQ -> {}
                !revealed && typing -> BigButton("Check") { check() }
                !revealed -> BigButton("Show answer") { revealed = true }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RateButton("Forgot", preview[1] ?: "", tone.Rose, Modifier.weight(1f), suggest == Fsrs.AGAIN) { onRate(Fsrs.AGAIN) }
                    RateButton("Hard", preview[2] ?: "", tone.Gold, Modifier.weight(1f), suggest == Fsrs.HARD) { onRate(Fsrs.HARD) }
                    RateButton("Good", preview[3] ?: "", tone.Mint, Modifier.weight(1f), suggest == Fsrs.GOOD) { onRate(Fsrs.GOOD) }
                    RateButton("Easy", preview[4] ?: "", tone.Sky, Modifier.weight(1f)) { onRate(Fsrs.EASY) }
                }
            }
        }
    }
}

@Composable
private fun RateButton(label: String, interval: String, color: Color, modifier: Modifier, /** The typed answer points to this one. */ picked: Boolean = false, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = if (picked) 0.34f else 0.16f))
            .border(if (picked) 2.5.dp else 1.5.dp, color.copy(alpha = if (picked) 1f else 0.6f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
        Text(interval, style = MaterialTheme.typography.labelSmall, color = extra.muted)
    }
}
