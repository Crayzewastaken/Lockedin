package com.lockedin.morning.core

import android.content.Context
import android.net.Uri
import com.lockedin.morning.App
import com.lockedin.morning.data.CardKind

/** Exports your lesson notes as Markdown, and your cards for Anki. */
object Export {
    /** All finished lessons with their notes, as one Markdown file. Returns the number of lessons. */
    suspend fun markdown(ctx: Context, uri: Uri): Int {
        val videos = App.db.videos().doneNow()
        val cards = App.db.cards().all().groupBy { it.videoId }
        val md = buildString {
            append("# Locked In notes\n\nExported ${Time.today()} · ${videos.size} lessons\n")
            for (v in videos) {
                append("\n---\n\n## ${v.title}\n\n")
                append("*${v.channel}* · ${Time.dayOf(v.completedAt)} ${if (com.lockedin.morning.learn.Notes.isNote(v.id)) "" else " · https://youtu.be/${v.id}"}\n")
                if (v.quizTotal > 0) append("\nQuiz: ${v.quizScore}/${v.quizTotal}\n")
                if (v.summary.isNotBlank()) append("\n### Summary\n\n${v.summary.trim()}\n")
                val take = v.takeaways.lines().filter { it.isNotBlank() }
                if (take.isNotEmpty()) append("\n### Key points\n\n").append(take.joinToString("\n") { "- ${it.trim().removePrefix("- ")}" }).append("\n")
                if (v.notes.isNotBlank()) append("\n### My notes\n\n${v.notes.trim()}\n")
                if (v.explainText.isNotBlank()) append("\n### Explained in my words\n\n${v.explainText.trim()}\n")
                val cs = cards[v.id].orEmpty().filter { it.kind == CardKind.FLASH }
                if (cs.isNotEmpty()) append("\n### Flashcards\n\n").append(cs.joinToString("\n") { "- **${it.front.trim()}** — ${it.back.trim()}" }).append("\n")
            }
        }
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(md.toByteArray()) } ?: throw Exception("Couldn't open the file")
        return videos.size
    }

    /**
     * Cards as a tab-separated file that Anki imports (File → Import): front, back, tags.
     * Returns the number of cards.
     */
    suspend fun anki(ctx: Context, uri: Uri): Int {
        val titles = App.db.videos().doneNow().associate { it.id to it.title }
        val cards = App.db.cards().all().filter { !it.suspended }
        fun clean(s: String) = s.replace("\t", " ").replace("\r", "").replace("\n", "<br>").trim()
        fun tag(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(40)
        val txt = buildString {
            append("#separator:tab\n#html:true\n#tags column:3\n")
            for (c in cards) {
                val back = if (c.kind == CardKind.MCQ && c.explain.isNotBlank()) "${c.back}<br><br><i>${clean(c.explain)}</i>" else c.back
                append(clean(c.front)).append('\t').append(clean(back)).append('\t')
                append("lockedin ").append(tag(titles[c.videoId] ?: c.videoId)).append('\n')
            }
        }
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray()) } ?: throw Exception("Couldn't open the file")
        return cards.size
    }
}
