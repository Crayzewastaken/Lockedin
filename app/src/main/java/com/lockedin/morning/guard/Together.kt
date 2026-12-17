package com.lockedin.morning.guard

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import com.lockedin.morning.App
import com.lockedin.morning.core.ReminderWorker
import com.lockedin.morning.core.Social
import com.lockedin.morning.core.Time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Study with a friend, or in a room of a group. Each phone runs its own timer (see [Study]). While it runs, the phone sends its time every
 * 10 seconds and reads the time of the friend. With no internet, the timer still works and the friend shows "no signal".
 * An invite arrives with a push (core/Push.kt). The guard service also asks for news each minute, for phones that get no push.
 */
object Together {
    private const val ID_INVITE = 24
    private const val ID_FRIEND = 25
    private const val ID_HALL = 27
    private const val EVERY = 10_000L
    /** After my end, the phone still reads the friend's time for this long. */
    private const val AFTER = 30 * 60_000L
    const val STALE_SEC = 45

    private val l get() = App.lock

    /** Invites and answers that wait for me. */
    val rooms = MutableStateFlow<List<Social.Room>>(emptyList())
    /** Rooms of my groups that I can join now. */
    val halls = MutableStateFlow<List<Social.Room>>(emptyList())
    /** The friend (or the group) in this session, or in the one that just ended. */
    val with = MutableStateFlow<Social.Room?>(null)

    enum class Is { COMING, RUNS, STOPPED, DONE, LEFT, LOST }
    data class Friend(val state: Is, val sec: Int)

    /** What the friend does at [now] (elapsedRealtime). Between two answers of the server, their clock goes on here. */
    fun friend(r: Social.Room, now: Long): Friend = friend(r, r.them, r.themSec, r.themAgo, now)
    fun friend(r: Social.Room, m: Social.Mate, now: Long): Friend = friend(r, m.state, m.sec, m.ago, now)

    private fun friend(r: Social.Room, them: String, sec: Int, ago: Int, now: Long): Friend {
        val quiet = ((now - r.at) / 1000).coerceAtLeast(0)
        val age = ago + quiet
        return when (them) {
            "done" -> Friend(Is.DONE, r.sec)
            "left", "no" -> Friend(Is.LEFT, sec)
            "run" -> if (age > STALE_SEC) Friend(Is.LOST, sec) else Friend(Is.RUNS, (sec + age).toInt().coerceAtMost(r.sec))
            "stop" -> Friend(if (age > STALE_SEC) Is.LOST else Is.STOPPED, sec)
            // They did not start yet, or my phone is offline and I cannot know.
            else -> Friend(if (quiet > STALE_SEC) Is.LOST else Is.COMING, 0)
        }
    }

    // ------------------------------------------------------------------ invites

    /** The friend said yes, and I did not start yet. */
    fun ready(r: Social.Room) = r.me == "wait" && r.startAgo != null && r.them != "no" && r.id > l.roomLast
    fun asksMe(r: Social.Room) = r.me == "asked"
    fun waiting(r: Social.Room) = r.me == "wait" && r.startAgo == null && r.them == "asked"

    suspend fun load(): List<Social.Room> {
        // A session that runs, or that I left without internet, is not an invite.
        try { Dates.send() } catch (_: Social.SocialError) {}
        val got = Social.studyAll()
        Dates.set(got.dates)
        halls.value = got.halls
        if (got.halls.isEmpty()) unnotify(ID_HALL)
        val all = got.studies.filter { asksMe(it) || waiting(it) || ready(it) || it.them == "no" }
        rooms.value = all
        // The invite is over: its notice goes too.
        if (all.isEmpty()) unnotify()
        return all
    }

    private fun unnotify(id: Int = ID_INVITE) { App.ctx.getSystemService(NotificationManager::class.java)?.cancel(id) }

    /** True the first time for each [key]. */
    @Synchronized fun fresh(key: String): Boolean {
        val seen = l.roomNews.split(",").filter { it.isNotEmpty() }
        if (key in seen) return false
        l.roomNews = (seen + key).takeLast(80).joinToString(",")
        return true
    }

    /** Rooms of groups, and questions for a fixed time. */
    private fun moreNews(ctx: Context, show: Boolean) {
        for (h in halls.value) if (fresh("h${h.id}") && show && h.askedAgo < 900)
            ReminderWorker.notify(ctx, "👥 ${h.people.firstOrNull()?.name ?: "Somebody"} studies now in ${h.name}", "${h.sec / 60} min. Tap to join.", open = "study", id = ID_HALL)
        for (d in Dates.list.value) if (!d.mine && !d.accepted && fresh("d${d.id}:${d.rev}") && show)
            ReminderWorker.notify(ctx, "📅 ${d.emoji} ${d.name} wants to study with you each week", "${Dates.label(d)}, ${d.sec / 60} min. Tap to answer.", open = "study", id = Dates.ID)
        for (d in Dates.list.value) if (d.mine && d.accepted && fresh("y${d.id}:${d.rev}") && show)
            ReminderWorker.notify(ctx, "📅 ${d.emoji} ${d.name} said yes", "You study together: ${Dates.label(d)}.", open = "study", id = Dates.ID)
    }

    /** One notice for each piece of news. With [show] false the news is on the screen already. */
    fun news(ctx: Context, all: List<Social.Room>, show: Boolean) {
        moreNews(ctx, show)
        val new = all.mapNotNull { r ->
            val k = when { asksMe(r) -> "ask"; ready(r) -> "yes"; r.them == "no" -> "no"; else -> null }
            k?.let { r to "${r.id}$it" }
        }.filter { fresh(it.second) }
        if (new.isEmpty()) return
        if (!show) return
        val (r, k) = new.first()
        val min = r.sec / 60
        when {
            k.endsWith("ask") -> ReminderWorker.notify(ctx, "📖 ${r.emoji} ${r.name} wants to study with you", "$min min, now. Tap to answer.", open = "study", id = ID_INVITE, loud = true)
            k.endsWith("yes") -> ReminderWorker.notify(ctx, "📖 ${r.emoji} ${r.name} " + if (r.date) "is ready" else "said yes", "Tap to start your $min min.", open = "study", id = ID_INVITE, loud = true)
            else -> ReminderWorker.notify(ctx, "${r.emoji} ${r.name} cannot study now", "Ask again later, or start alone.", open = "study", id = ID_INVITE)
        }
    }

    @Volatile private var asking = false
    private var lastAsk = 0L
    /** The guard service calls this every second. */
    fun tick(ctx: Context, screenOn: Boolean) {
        keep()
        if (!open() || asking) return
        val mine = rooms.value.any { waiting(it) }
        if (!screenOn && !mine) return
        val now = SystemClock.elapsedRealtime()
        if (lastAsk != 0L && now - lastAsk < if (mine) EVERY else 60_000L) return
        lastAsk = now
        asking = true
        App.scope.launch(Dispatchers.IO) {
            try { news(ctx, load(), !onScreen) } catch (_: Exception) {}
            asking = false
        }
    }
    /** False while an invite would disturb you. It comes later, if it is still good. */
    private fun open() = Social.on && App.settings.studyInvites && !Study.on() && !App.settings.isPaused() && !Guard.inWorkHours() &&
        !Guard.lessonHolding() && !Morning.holding() && !Night.holding()

    /** A push says that there is news. */
    suspend fun check(ctx: Context) { if (open()) news(ctx, load(), !onScreen) }

    /** The app shows the invites now, so a notice is not necessary. */
    @Volatile var onScreen = false

    // ------------------------------------------------------------------ the session

    private var job: Job? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)

    /** [Study] calls this at each start. Null = I study alone. */
    fun begin(r: Social.Room?) {
        job?.cancel(); job = null
        l.studyWithEnd = ""
        with.value = r
        l.studyWith = r?.let { Social.pack(it) } ?: ""
        if (r == null) return
        if (r.hall) { halls.value = halls.value.filter { it.id != r.id }; unnotify(ID_HALL) }
        else { l.roomLast = maxOf(l.roomLast, r.id); rooms.value = rooms.value.filter { it.id != r.id }; unnotify() }
        if (r.date) unnotify(Dates.ID)
        follow()
    }

    /** Goes on after the app was killed. Called often. */
    fun keep() { if (l.studyWith.isNotEmpty()) follow() }

    /** My timer started or stopped: tell the friend soon. */
    fun poke() { if (l.studyWith.isNotEmpty()) wake.trySend(Unit) }

    fun end(done: Boolean, sec: Int) {
        if (l.studyWith.isEmpty()) return
        l.studyWithSec = sec
        l.studyWithEndAt = Time.now()
        l.studyWithEnd = if (done) "done" else "left"
        poke()
    }

    @Synchronized private fun follow() {
        if (job?.isActive == true) return
        val first = Social.unpack(l.studyWith) ?: run { l.studyWith = ""; return }
        if (with.value.let { it?.id != first.id || it.hall != first.hall }) with.value = first
        job = App.scope.launch(Dispatchers.IO) {
            while (true) {
                val end = l.studyWithEnd
                // The app was killed at a bad moment: the session is gone, but it has no end.
                if (end.isEmpty() && !Study.on()) { l.studyWith = ""; break }
                try {
                    val sec = if (end.isEmpty()) (Study.elapsedMs() / 1000).toInt() else l.studyWithSec
                    val r = Social.putRoom(first, end.ifEmpty { if (Study.running()) "run" else "stop" }, sec)
                    if (!isActive) break
                    val before = with.value
                    with.value = r
                    if (before?.them != r.them) tell(r)
                    val over = if (r.hall) r.people.all { it.state in setOf("done", "left") || it.ago > 600 } else r.them in setOf("done", "left", "wait")
                    if (end.isNotEmpty() && over) { l.studyWith = ""; break }
                } catch (e: Social.SocialError) {
                    if (e.message == "This study is over." || e.message == "not registered") { l.studyWith = ""; break }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e
                } catch (_: Exception) {}
                if (end.isNotEmpty() && Time.now() - l.studyWithEndAt !in 0..AFTER) { l.studyWith = ""; break }
                delay(1500)
                withTimeoutOrNull(EVERY - 1500) { wake.receive() }
            }
        }
    }

    private fun tell(r: Social.Room) {
        val min = r.themSec / 60
        if (r.them == "left" && Study.on()) ReminderWorker.notify(App.ctx, "${r.emoji} ${r.name} stopped early",
            (if (min < 1) "They did less than a minute." else "They did $min of ${r.sec / 60} min.") + " You can still finish.", open = "study", id = ID_FRIEND)
        if (r.them == "done") ReminderWorker.notify(App.ctx, "✅ ${r.emoji} ${r.name} is done",
            if (Study.on()) "Keep going. You have ${(Study.leftSec() + 59) / 60} min left." else "${r.sec / 60} min each. Well done, both of you.", open = "study", id = ID_FRIEND)
    }
}
