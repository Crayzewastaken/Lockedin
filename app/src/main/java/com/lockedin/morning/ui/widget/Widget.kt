package com.lockedin.morning.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.size
import com.lockedin.morning.R
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lockedin.morning.App
import com.lockedin.morning.guard.Study
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.ui.main.chosenSubject
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Paths
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.main.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What the widget shows. */
data class WidgetData(
    val streak: Int = 0,
    val xp: Int = 0,
    val goal: Int = 50,
    val lessonDone: Boolean = false,
    /** Left the lesson today without a pass. */
    val lessonSkipped: Boolean = false,
    val bankMin: Int = 0,
    val bankOn: Boolean = true,
    val next: String = "",
    /** Last 7 days, oldest first: true on a good day. */
    val week: List<Boolean> = emptyList(),
    /** Pro see-through style. */
    val clear: Boolean = false,
    val studyMin: Int = 0,
    /** Minutes of the daily plan, or 0. */
    val studyGoal: Int = 0,
    val studySubject: String = "",
    val studyOn: Boolean = false,
    /** "Biology in 12 days". */
    val exam: String = "",
)

object Widget {
    val state = MutableStateFlow(WidgetData())
    private var job: Job? = null

    suspend fun load(): WidgetData {
        val s = App.settings
        val d = App.db.days().get(Time.today())
        val st = try { Progress.streak().days } catch (_: Exception) { 0 }
        val good = App.db.days().sinceNow(Time.format(Time.todayDate().minusDays(6)))
            .filter { Progress.isGood(it) }.map { it.day }.toSet()
        val week = (6 downTo 0).map { Time.format(Time.todayDate().minusDays(it.toLong())) in good }
        return WidgetData(
            streak = st, xp = d?.xp ?: 0, goal = s.dailyXpGoal,
            lessonDone = (d?.lessons ?: 0) > 0,
            lessonSkipped = (d?.lessons ?: 0) == 0 && App.lock.completedDay == Time.today(),
            bankMin = Progress.bankLeft(d) / 60, bankOn = s.bankEnabled,
            next = Paths.currentUnit()?.title ?: "",
            week = week,
            clear = s.widgetStyle == "clear" && com.lockedin.morning.core.Pro.active,
            studyMin = Study.todaySec() / 60, studyGoal = if (s.studyDaily) s.studyMin else 0,
            studySubject = Study.label(chosenSubject()), studyOn = App.lock.studyOn,
            exam = Exams.coming().firstOrNull()?.let { "${it.title} ${Exams.inDays(it.daysLeft(Time.todayDate()))}" } ?: "",
        ).also { state.value = it }
    }

    /** Reload and redraw, a moment after the last change (many changes come in a row). */
    fun refreshSoon() {
        job?.cancel()
        job = App.scope.launch {
            delay(2000)
            try { load(); LockedInWidget().updateAll(App.ctx); StudyWidget().updateAll(App.ctx); SkyWidget().updateAll(App.ctx) } catch (_: Exception) {}
        }
    }
}

class LockedInWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = LockedInWidget()
}

class LockedInWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Widget.load()
        provideContent {
            val d by Widget.state.collectAsState()
            Content(d)
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 48.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

internal val bg = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF14213A))
internal val fg = ColorProvider(day = Color(0xFF14213A), night = Color(0xFFEAF0FA))
internal val muted = ColorProvider(day = Color(0xFF53627C), night = Color(0xFF9FB0CC))
private val flame = ColorProvider(day = Color(0xFFB8470E), night = Color(0xFFFF9D5C))
internal val mint = ColorProvider(day = Color(0xFF0B7A4F), night = Color(0xFF5FD6A0))
internal val light = ColorProvider(day = Color(0xFF1F4E96), night = Color(0xFFFFC765))
internal val onLight = ColorProvider(day = Color.White, night = Color(0xFF14213A))
internal val clearBg = ColorProvider(day = Color(0x66FFFFFF), night = Color(0x66000000))
internal val track = ColorProvider(day = Color(0x261F4E96), night = Color(0x33FFFFFF))

@Composable
private fun Content(d: WidgetData) {
    val open = GlanceModifier.clickable(actionStartActivity<MainActivity>())
    val wide = LocalSize.current.width >= 200.dp && LocalSize.current.height >= 100.dp
    Column(
        GlanceModifier.fillMaxSize().background(if (d.clear) clearBg else bg).cornerRadius(22.dp).padding(horizontal = 14.dp, vertical = 10.dp).then(open),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.ic_w_flame), "Days in a row", GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(flame))
            Text(" ${d.streak}", style = TextStyle(color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.width(10.dp))
            Image(ImageProvider(R.drawable.ic_w_bolt), "XP today", GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(light))
            Text(" ${d.xp} of ${d.goal}", style = TextStyle(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium))
            if (wide) {
                Spacer(GlanceModifier.defaultWeight())
                if (d.week.isEmpty()) Text("Locked In", style = TextStyle(color = muted, fontSize = 12.sp))
                else Row {
                    d.week.forEachIndexed { i, on ->
                        // Glance keeps 10 children per row at most: pad the dots, no spacers.
                        Text("●", GlanceModifier.padding(start = if (i == 0) 0.dp else 3.dp),
                            style = TextStyle(color = if (on) light else if (i == 6) muted else track, fontSize = 11.sp))
                    }
                }
            } else {
                Spacer(GlanceModifier.width(10.dp))
                if (d.lessonDone) Image(ImageProvider(R.drawable.ic_w_check), "Lesson done", GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(mint))
            }
        }
        if (!wide) return@Column
        Spacer(GlanceModifier.height(8.dp))
        LinearProgressIndicator(
            progress = (d.xp.toFloat() / d.goal.coerceAtLeast(1)).coerceIn(0f, 1f),
            modifier = GlanceModifier.fillMaxWidth().height(6.dp), color = light, backgroundColor = track,
        )
        Spacer(GlanceModifier.height(10.dp))
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text("Lesson", style = TextStyle(color = muted, fontSize = 11.sp))
                Text(if (d.lessonDone) "Done" else if (d.lessonSkipped) "Skipped" else "Waiting", style = TextStyle(color = if (d.lessonDone) mint else fg, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            }
            if (d.bankOn) Column(GlanceModifier.defaultWeight()) {
                Text("Screen-time bank", style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                Text("${d.bankMin} min", style = TextStyle(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            }
        }
        if (d.next.isNotEmpty()) {
            Spacer(GlanceModifier.height(6.dp))
            Text("Next: ${d.next}", style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
        }
    }
}
