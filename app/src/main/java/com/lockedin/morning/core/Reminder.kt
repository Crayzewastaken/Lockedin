package com.lockedin.morning.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lockedin.morning.App
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.main.MainActivity
import java.util.concurrent.TimeUnit

/** Evening nudge (once a day, after 7pm): "your streak is at risk" or "cards are due". */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val s = App.settings
        weekly()
        cheers()
        recap()
        exam()
        Pocket.maybe(applicationContext)
        homework()
        com.lockedin.morning.learn.Hours.refresh()
        Pro.refresh()
        Pro.autoBackup()
        com.lockedin.morning.learn.Lessons.prefetchAsync()
        if (!s.onboarded || !s.eveningReminder || s.isPaused() || com.lockedin.morning.guard.Guard.inWorkHours() || Time.hour() < 19) return Result.success()
        if (s.sp.getString("remindedDay", "") == Time.today()) return Result.success()
        val streak = Progress.streak()
        com.lockedin.morning.learn.Exams.refresh()
        val due = App.db.cards().dueReviews(Time.now(), 50).size
        val text = when {
            streak.atRisk -> "Your ${streak.days}-day streak ends at midnight. Review 10 cards or finish a lesson to keep it." to "🔥 Keep your streak"
            !streak.doneToday && due > 0 -> "$due cards are ready. Ten minutes now keeps them in your head for weeks." to "🧠 Time to review"
            else -> return Result.success()
        }
        notify(applicationContext, text.second, text.first)
        s.sp.edit().putString("remindedDay", Time.today()).apply()
        return Result.success()
    }

    /** An exam is near. At most one notice a day. */
    private fun exam() {
        val s = App.settings
        if (!s.onboarded || s.isPaused() || Time.hour() !in 8..20 || s.sp.getString("examDay", "") == Time.today()) return
        val n = com.lockedin.morning.learn.Exams.run { notice(Time.todayDate(), coming()) } ?: return
        s.sp.edit().putString("examDay", Time.today()).apply()
        notify(applicationContext, n.first, n.second, open = "study", id = 26)
    }

    /** Homework that is due tomorrow, today or late. Once a day, from 3pm. */
    private fun homework() {
        val s = App.settings
        if (!s.onboarded || s.isPaused() || Time.hour() !in 15..20 || s.sp.getString("taskDay", "") == Time.today()) return
        val n = com.lockedin.morning.learn.Homework.run { notice(Time.todayDate(), open()) } ?: return
        s.sp.edit().putString("taskDay", Time.today()).apply()
        notify(applicationContext, n.first, n.second, open = "homework", id = 32)
    }

    /** New cheers from friends, and keep this phone's numbers on the leaderboard fresh. */
    private suspend fun cheers() {
        if (!Social.on) return
        try {
            Social.syncNow()
            Push.send()
            inbox(applicationContext)
            challenge(applicationContext)
            league()
        } catch (_: Exception) {}
    }

    /** You dropped places in your league since the last check. At most once a day. */
    private suspend fun league() {
        val s = App.settings
        if (!s.leagueNotify || Time.hour() < 10 || Time.hour() >= 22) return
        val lg = Social.loadLeague()
        val i = lg.members.indexOfFirst { it.me }
        if (i < 0) return
        val rank = i + 1
        val key = lg.week
        val last = if (s.sp.getString("leagueWeek", "") == key) s.sp.getInt("leagueRank", rank) else rank
        s.sp.edit().putString("leagueWeek", key).putInt("leagueRank", rank).apply()
        if (rank <= last || s.sp.getString("leagueNotified", "") == Time.today()) return
        val ahead = lg.members[i - 1]
        val gap = ahead.weekXp - lg.members[i].weekXp + 1
        notify(applicationContext, "📉 You're #$rank in your league", "${ahead.name} passed you. $gap XP takes your place back.", open = "friends", id = 15)
        s.sp.edit().putString("leagueNotified", Time.today()).apply()
    }

    /** From 9pm, once a day: one line about the day. */
    private suspend fun recap() {
        val s = App.settings
        if (!s.onboarded || !s.dailyRecap || s.isPaused() || Time.hour() < 21) return
        if (s.sp.getString("recapDay", "") == Time.today()) return
        // On Sunday the weekly report already sums up the day: one notice is enough.
        if (s.sp.getString("reportDay", "") == Time.today()) return
        val d = App.db.days().get(Time.today())
        val learn = ((d?.watchSec ?: 0) + (d?.reviews ?: 0) * 10) / 60
        val distract = (d?.distractSec ?: 0) / 60
        val text = "$learn min learning, $distract min distracting, ${Pickups.today()} pickups"
        // People who use Grow get the evening check-in in the same notice, not a second one.
        val grow = App.db.grow()
        val ask = grow.checkin(Time.today()) == null && (grow.habitsNow().isNotEmpty() || grow.checkinsNow(Time.daysAgo(30)).isNotEmpty())
        notify(applicationContext, if (learn >= distract) "🌙 Good day" else "🌙 Your day", if (ask) "$text\nHow was it? Tap to check in." else text,
            open = if (ask) "grow" else null, id = 14)
        s.sp.edit().putString("recapDay", Time.today()).apply()
    }

    /** Sunday from 6pm, once a week: the weekly report. */
    private suspend fun weekly() {
        val s = App.settings
        if (!s.onboarded || !s.weeklyReport || s.isPaused()) return
        if (Time.todayDate().dayOfWeek != java.time.DayOfWeek.SUNDAY || Time.hour() < 18) return
        if (s.sp.getString("reportDay", "") == Time.today()) return
        val w = com.lockedin.morning.learn.Report.build()
        notify(applicationContext, "📊 Your week in Locked In", com.lockedin.morning.learn.Report.headline(w), open = "report", id = 12)
        s.sp.edit().putString("reportDay", Time.today()).apply()
    }

    companion object {
        private const val CHANNEL = "reminders"

        /** New cheers, and alerts of the person whose partner you are. */
        suspend fun inbox(ctx: Context) {
            val all = Social.inbox()
            all.filter { it.note != null }.lastOrNull()?.let { a ->
                notify(ctx, "🚨 ${a.fromEmoji} ${a.name} ${a.note}", "You are their accountability partner. Send a cheer to help them get back on track.",
                    open = "friends", id = 18)
            }
            val c = all.filter { it.note == null }
            if (c.isNotEmpty() && App.settings.cheerNotify) {
                val who = c.map { it.name }.distinct()
                val title = if (c.size == 1) "${c[0].emoji} ${c[0].name} cheered you on" else "${c.last().emoji} ${c.size} cheers from friends"
                notify(ctx, title, "From ${who.joinToString(", ")}. Keep going!", open = "friends", id = 13)
            }
        }

        /** A friend asked you for a 7-day morning challenge, or said yes to yours. One notice for each. */
        suspend fun challenge(ctx: Context) {
            val s = App.settings
            val all = Social.loadChallenges()
            all.filter { it.mine && it.start != null && it.start > Time.today() }.forEach { c ->
                if (com.lockedin.morning.guard.Together.fresh("c${c.id}"))
                    notify(ctx, "☀️ ${c.emoji} ${c.name} said yes", "Your 7 days of the morning lock start tomorrow.", open = "friends", id = 20)
            }
            val c = all.filter { it.start == null && !it.mine && it.id > s.sp.getLong("challengeSeen", 0L) }.maxByOrNull { it.id } ?: return
            s.sp.edit().putLong("challengeSeen", c.id).apply()
            notify(ctx, "☀️ ${c.emoji} ${c.name} challenges you", "7 days of the morning lock, both of you. Tap to answer.", open = "friends", id = 20)
        }

        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("reminder", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS).build())
        }

        fun notify(ctx: Context, title: String, text: String, open: String? = null, id: Int = 11, /** On top of the app you use now. */ loud: Boolean = false) {
            if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            val ch = if (loud) "invites" else CHANNEL
            nm.createNotificationChannel(if (loud) NotificationChannel(ch, "Study invites", NotificationManager.IMPORTANCE_HIGH) else NotificationChannel(ch, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .apply { if (open != null) putExtra(MainActivity.EXTRA_OPEN, open) },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(id, NotificationCompat.Builder(ctx, ch).setSmallIcon(com.lockedin.morning.R.drawable.ic_stat)
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi).setAutoCancel(true).build())
        }
    }
}
