package com.lockedin.morning.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.lockedin.morning.App
import com.lockedin.morning.data.Card
import com.lockedin.morning.learn.Fsrs
import com.lockedin.morning.learn.Lessons
import com.lockedin.morning.ui.main.MainActivity
import kotlinx.coroutines.launch

/**
 * Pocket cards: one due flashcard in a notification, every few hours in the day.
 * Show the answer and rate it in the notification. You do not have to open the app.
 */
object Pocket {
    const val ID = 31
    private const val CHANNEL = "pocket_cards"
    const val FIRST_HOUR = 9
    const val LAST_HOUR = 20
    private const val SHOW = "com.lockedin.morning.pocket.SHOW"
    private const val RATE = "com.lockedin.morning.pocket.RATE"
    private const val EXTRA_CARD = "card"
    private const val EXTRA_RATING = "rating"

    /** Is it time for the next card? Pure, for the tests. */
    fun due(now: Long, hour: Int, last: Long, everyHours: Int): Boolean =
        hour in FIRST_HOUR..LAST_HOUR && now - last >= everyHours * 3_600_000L - 5 * 60_000L

    /** Called by the hourly worker. */
    suspend fun maybe(ctx: Context) {
        val s = App.settings
        if (!s.onboarded || !s.pocketCards || s.isPaused() || com.lockedin.morning.guard.Guard.inWorkHours() || com.lockedin.morning.guard.Study.running()) return
        val now = Time.now()
        if (!due(now, Time.hour(), s.sp.getLong("pocketLast", 0L), s.pocketHours)) return
        val card = App.db.cards().pocket(now) ?: return
        if (post(ctx, card, open = false)) s.sp.edit().putLong("pocketLast", now).apply()
    }

    /** When you turn pocket cards on: the first card now, so you see how it works. False: no card is due. */
    suspend fun first(ctx: Context): Boolean {
        val card = App.db.cards().pocket(Time.now()) ?: return false
        if (post(ctx, card, open = false)) App.settings.sp.edit().putLong("pocketLast", Time.now()).apply()
        return true
    }

    private fun allowed(ctx: Context) =
        Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun action(ctx: Context, what: String, card: Long, rating: Int = 0) = PendingIntent.getBroadcast(
        ctx, (what.hashCode() * 31 + rating), Intent(ctx, PocketReceiver::class.java).setAction(what).putExtra(EXTRA_CARD, card).putExtra(EXTRA_RATING, rating),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** [open]: the answer shows, with rating actions. */
    fun post(ctx: Context, card: Card, open: Boolean): Boolean {
        if (!allowed(ctx)) return false
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Pocket cards", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false) })
        val tap = PendingIntent.getActivity(ctx, ID, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.EXTRA_OPEN, "review"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = if (open) "${card.front}\n\n${card.back}" else card.front
        val b = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(com.lockedin.morning.R.drawable.ic_stat)
            .setContentTitle(if (open) "Did you know it?" else "Pocket card")
            .setContentText(if (open) card.back else card.front)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (open) {
            b.addAction(0, "Forgot", action(ctx, RATE, card.id, Fsrs.AGAIN))
            b.addAction(0, "Hard", action(ctx, RATE, card.id, Fsrs.HARD))
            b.addAction(0, "Knew it", action(ctx, RATE, card.id, Fsrs.GOOD))
        } else b.addAction(0, "Show answer", action(ctx, SHOW, card.id))
        nm.notify(ID, b.build())
        return true
    }

    fun handle(ctx: Context, intent: Intent, done: () -> Unit) {
        val id = intent.getLongExtra(EXTRA_CARD, -1L)
        App.scope.launch {
            try {
                val card = App.db.cards().byId(id)
                val nm = ctx.getSystemService(NotificationManager::class.java)
                when {
                    card == null || card.suspended -> nm?.cancel(ID)
                    intent.action == SHOW -> post(ctx, card, open = true)
                    intent.action == RATE -> {
                        // A second tap on an old notification must not rate the card twice.
                        if (card.due <= Time.now()) Lessons.rate(card, intent.getIntExtra(EXTRA_RATING, Fsrs.GOOD))
                        nm?.cancel(ID)
                        com.lockedin.morning.ui.widget.Widget.refreshSoon()
                    }
                }
            } catch (_: Exception) {
            } finally { done() }
        }
    }
}

class PocketReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val p = goAsync()
        Pocket.handle(ctx.applicationContext, intent) { p.finish() }
    }
}
