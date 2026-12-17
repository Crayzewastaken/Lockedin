package com.lockedin.morning.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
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
import com.lockedin.morning.ui.main.MainActivity

class StudyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = StudyWidget()
}

/** Today's study minutes and the next subject. One tap on Start begins the session. */
class StudyWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 48.dp), DpSize(230.dp, 48.dp), DpSize(230.dp, 100.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Widget.load()
        provideContent {
            val d by Widget.state.collectAsState()
            Content(d)
        }
    }
}

private val white = ColorProvider(day = Color.White, night = Color.White)

@Composable
private fun Content(d: WidgetData) {
    val ctx = LocalContext.current
    // Each button needs its own action, or Android gives both the same intent.
    fun go(route: String) = actionStartActivity(Intent(ctx, MainActivity::class.java).setAction("open.$route")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.EXTRA_OPEN, route))
    val wide = LocalSize.current.width >= 230.dp
    val tall = LocalSize.current.height >= 100.dp
    val min = if (d.studyGoal > 0) "${d.studyMin} of ${d.studyGoal} min" else "${d.studyMin} min today"
    val done = d.studyGoal in 1..d.studyMin
    Column(
        GlanceModifier.fillMaxSize().background(if (d.clear) clearBg else bg).cornerRadius(22.dp).padding(horizontal = 14.dp, vertical = 8.dp).clickable(go("study")),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text(if (wide) "📖 $min" else min, style = TextStyle(color = if (done) mint else fg, fontSize = if (wide) 16.sp else 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                if (wide) Text(d.studySubject, style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(GlanceModifier.height(40.dp).background(iris).cornerRadius(20.dp).padding(horizontal = if (wide) 18.dp else 12.dp).clickable(go("@study")), contentAlignment = Alignment.Center) {
                Text(if (d.studyOn) "Open" else "Start", style = TextStyle(color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            }
        }
        if (!tall) return@Column
        if (d.studyGoal > 0) {
            Spacer(GlanceModifier.height(10.dp))
            LinearProgressIndicator((d.studyMin.toFloat() / d.studyGoal).coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(6.dp), color = if (done) mint else iris, backgroundColor = track)
        }
        if (d.exam.isNotEmpty()) {
            Spacer(GlanceModifier.height(8.dp))
            Text("🎓 ${d.exam}", style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
        }
    }
}
