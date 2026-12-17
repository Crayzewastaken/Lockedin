package com.lockedin.morning.ui.main

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Photo
import com.lockedin.morning.learn.Recall
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.launch

/** Photos of book pages become flashcards. With an [exam], the cards belong to it. */
@Composable
fun PhotoScreen(exam: String?, onBack: () -> Unit) = GrowPage("Cards from a book page", onBack) { pad ->
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val e = remember { exam?.let { Exams.byId(it) } }
    // The phone can close the app while the camera is open, so all of this must come back.
    var title by rememberSaveable { mutableStateOf(e?.open?.firstOrNull()?.name ?: "") }
    var text by rememberSaveable { mutableStateOf("") }
    var pages by rememberSaveable { mutableStateOf(0) }
    var shot by rememberSaveable { mutableStateOf("") }
    var cards by remember { mutableStateOf<List<Recall.QA>?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(cards == null) { scroll.scrollTo(0) }

    fun read(uri: Uri) {
        busy = "Reading the page…"; error = null
        scope.launch {
            try {
                val t = Photo.text(ctx, uri)
                text = (if (text.isBlank()) t else "${text.trimEnd()}\n$t").take(Recall.MAX_PAGE_CHARS)
                pages++
            } catch (x: kotlinx.coroutines.CancellationException) { throw x }
            catch (x: Exception) { error = x.message ?: "The phone could not read this picture." }
            finally { busy = null; Photo.clear(ctx) }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok && shot.isNotEmpty()) read(Uri.parse(shot)) else Photo.clear(ctx); shot = "" }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) read(u) }
    fun take() {
        error = null
        val u = Photo.target(ctx); shot = u.toString()
        try { camera.launch(u) } catch (_: android.content.ActivityNotFoundException) { error = "This phone has no camera app. Choose a picture instead." }
    }
    fun choose() = gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    Column(Modifier.padding(pad).imePadding().fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp)) {
        val list = cards
        Spacer(Modifier.height(8.dp))
        if (list == null) {
            Text(if (pages == 0) "Photograph a page" else "Check the text", style = MaterialTheme.typography.headlineMedium)
            Text(if (pages == 0) "Hold the phone straight above one page, with good light. Your phone reads the text, and you get flashcards." else "Correct wrong words. Delete the parts that you do not need.",
                color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            if (e != null) Text("For your exam: ${e.title}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
            if (pages > 0) {
                OutlinedTextField(title, { title = it.replace("\n", "").take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name, for example Photosynthesis") })
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(text, { text = it.take(Recall.MAX_PAGE_CHARS) }, Modifier.fillMaxWidth().heightIn(max = 340.dp), enabled = busy == null, minLines = 6, shape = RoundedCornerShape(18.dp))
                Text(if (Ai.configured()) "This text goes to your AI, and it writes the cards. The picture does not." else "The app makes simple cards from the sentences. For better cards, add a free AI key in Settings → Daily lesson.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(18.dp))
            }
            error?.let { Text(it, color = Brand.Gold, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 14.dp)) }
            val b = busy
            if (b != null) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Text(b)
            } else {
                if (pages > 0) {
                    BigButton("Make flashcards", enabled = text.count { it.isLetter() } >= 20) {
                        busy = "Making your cards…"
                        scope.launch {
                            val m = Recall.cards(title, text, page = true)
                            cards = m.cards.ifEmpty { listOf(Recall.QA("", "")) }; aiError = m.error; busy = null
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    GhostButton("📷 Add another page", onClick = ::take)
                } else BigButton("📷 Take a photo", onClick = ::take)
                Spacer(Modifier.height(10.dp))
                GhostButton(if (pages > 0) "🖼️ Add a picture" else "🖼️ Choose a picture", onClick = ::choose)
                if (pages == 0) Text("The picture stays on your phone. The app deletes its photo when the text is read.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 10.dp))
            }
        } else CheckCards(list, aiError, { cards = it }) { good ->
            val name = title.trim().ifEmpty { "Book page" }
            val now = Time.now()
            val row = StudySession(day = Time.today(), t = now, subject = if (e != null) "${Exams.EMOJI} ${e.title}: $name" else "📷 $name", kind = "photo", sec = 0, stops = 0, reached = false)
            // The save also finishes when a lock closes this screen.
            App.scope.launch { Recall.save(row, text, good, xp = 0) }
            Toast.makeText(ctx, "Saved. Your cards are in Review.", Toast.LENGTH_LONG).show()
            onBack()
        }
        Spacer(Modifier.height(32.dp))
    }
}
