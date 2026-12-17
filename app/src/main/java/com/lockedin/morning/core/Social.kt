package com.lockedin.morning.core

import com.lockedin.morning.App
import com.lockedin.morning.learn.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.SecureRandom

/**
 * Friends, global weekly leagues and cheers. The server is a set of li_* functions in Supabase
 * (see supabase/lockedin.sql). There is no sign-in: this phone has a random secret, and the
 * server keeps only its hash. Only a name, an emoji, XP numbers
 * and the times of challenges and study with a friend leave the phone.
 */
object Social {
    private const val URL = "https://hxoxivbfxzrkszwevjin.supabase.co/rest/v1/rpc/"
    // Publishable key: safe to ship. It can only call the li_* functions.
    const val KEY = "sb_publishable_ZwFMJsLW-qd_Xy5GEfB3YQ_wGksAlmf"
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Serializable
    data class Person(
        val id: String,
        val name: String,
        val emoji: String,
        val tier: Int = 0,
        val streak: Int = 0,
        val level: Int = 1,
        @SerialName("total_xp") val totalXp: Long = 0,
        @SerialName("today_xp") val todayXp: Int = 0,
        @SerialName("lesson_today") val lessonToday: Boolean = false,
        @SerialName("week_xp") val weekXp: Int = 0,
        @SerialName("last_seen") val lastSeen: String = "",
        val me: Boolean = false,
        /** My accountability partner (only in the friends list). */
        val partner: Boolean = false,
    )

    @Serializable
    data class League(val tier: Int, val week: String, val ends: String, val members: List<Person>)

    @Serializable
    data class Cheer(val name: String, val emoji: String, @SerialName("from_emoji") val fromEmoji: String, val at: String,
                     /** Set for partner alerts, for example "used the emergency exit". */
                     val note: String? = null)

    @Serializable
    data class Group(val id: Long, val name: String, val code: String, val owner: Boolean = false, val members: List<Person> = emptyList())

    /** Both do the morning lock for 7 days. [start] null = not accepted yet. [mine] = I asked. */
    @Serializable
    data class Challenge(val id: Long, @SerialName("friend_id") val friendId: String, val name: String, val emoji: String, val mine: Boolean,
                         val start: String? = null, val me: List<String> = emptyList(), val them: List<String> = emptyList())

    /**
     * Study at the same time as a friend (see guard/Together.kt and supabase/lockedin_study.sql).
     * [me] and [them]: wait, asked, no, in, run, stop, done or left.
     */
    @Serializable
    data class Room(val id: Long, val mine: Boolean, @SerialName("friend_id") val friendId: String, val name: String, val emoji: String,
                    val sec: Int, val silent: Boolean, @SerialName("asked_ago") val askedAgo: Int = 0,
                    /** Seconds since the friend said yes. Null = no answer yet. */
                    @SerialName("start_ago") val startAgo: Int? = null,
                    val me: String, val them: String, @SerialName("them_sec") val themSec: Int = 0, @SerialName("them_ago") val themAgo: Int = 0,
                    /** It came from a fixed time (see [StudyDate]). */
                    val date: Boolean = false,
                    /** A room of a group: [name] is the group and [people] are the others in it. [me] "asked" = I can join. */
                    val hall: Boolean = false, val people: List<Mate> = emptyList(),
                    /** When this phone got the answer (elapsedRealtime). */
                    val at: Long = 0L)

    /** One person in a group room. [state]: run, stop, done or left. [ago] = seconds since their last news. */
    @Serializable
    data class Mate(val id: String, val name: String, val emoji: String, val state: String, val sec: Int = 0, val ago: Int = 0)

    /** A fixed time each week to study with a friend (guard/Dates.kt). [days]: bit 0 = Monday. [atMin] is in the zone [tz]. */
    @Serializable
    data class StudyDate(val id: Long, val mine: Boolean, @SerialName("friend_id") val friendId: String, val name: String, val emoji: String,
                         val days: Int, @SerialName("at_min") val atMin: Int, val tz: String, val sec: Int, val silent: Boolean, val accepted: Boolean,
                         /** Goes up with each change. */ val rev: Int = 1, /** Planned days in a row on which both studied. */ val streak: Int = 0,
                         @SerialName("me_last") val meLast: String? = null, @SerialName("them_last") val themLast: String? = null)

    /** All that waits for me. */
    @Serializable
    data class StudyAll(val studies: List<Room> = emptyList(), val halls: List<Room> = emptyList(), val dates: List<StudyDate> = emptyList())

    class SocialError(msg: String) : Exception(msg)

    val friends = MutableStateFlow<List<Person>?>(null)
    val league = MutableStateFlow<League?>(null)
    val groups = MutableStateFlow<List<Group>?>(null)
    val challenges = MutableStateFlow<List<Challenge>>(emptyList())

    val on get() = App.settings.socialOn && App.settings.socialSecret.isNotEmpty()

    fun call(fn: String, args: JsonObject): String {
        try {
            return Http.post(URL + fn, args.toString(), mapOf("apikey" to KEY, "Content-Type" to "application/json"), timeoutSec = 20)
        } catch (e: Http.HttpError) {
            val msg = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(e.message ?: "")?.groupValues?.get(1)
            throw SocialError(msg ?: "The server did not answer. Try again.")
        } catch (e: java.io.IOException) {
            throw SocialError("No internet connection.")
        }
    }

    private fun args(vararg extra: Pair<String, Any?>) = buildJsonObject {
        put("p_secret", App.settings.socialSecret)
        for ((k, v) in extra) when (v) {
            is List<*> -> put(k, kotlinx.serialization.json.JsonArray(v.map { kotlinx.serialization.json.JsonPrimitive(it.toString()) }))
            is String -> put(k, v); is Int -> put(k, v); is Long -> put(k, v); is Boolean -> put(k, v)
            null -> put(k, kotlinx.serialization.json.JsonNull)
        }
    }

    /** Turn friends on: make a secret and register. Returns the friend code. */
    suspend fun join(name: String, emoji: String): String = withContext(Dispatchers.IO) {
        val s = App.settings
        if (s.socialSecret.isEmpty()) {
            val b = ByteArray(32).also { SecureRandom().nextBytes(it) }
            s.socialSecret = b.joinToString("") { "%02x".format(it) }
        }
        val r = json.parseToJsonElement(call("li_register", args("p_name" to name, "p_emoji" to emoji))).jsonObject
        s.socialCode = r["code"]!!.jsonPrimitive.content
        s.socialId = r["id"]!!.jsonPrimitive.content
        s.socialEmoji = emoji
        s.socialName = name
        s.pushSent = ""
        s.socialOn = true
        // Before the next call that waits: the join screen closes now, and that stops this function.
        Push.register(App.ctx)
        syncNow(force = true)
        s.socialCode
    }

    suspend fun setProfile(name: String, emoji: String) = withContext(Dispatchers.IO) {
        call("li_profile", args("p_name" to name, "p_emoji" to emoji))
        App.settings.socialEmoji = emoji
        App.settings.socialName = name
        refresh()
    }

    /** Turn friends off and delete this phone's data from the server. Throws if the server did not delete it: then nothing changes. */
    suspend fun leave() = withContext(Dispatchers.IO) {
        try { call("li_delete", args()) } catch (e: SocialError) { if (e.message != "not registered") throw e }
        val s = App.settings
        s.socialOn = false; s.socialSecret = ""; s.socialCode = ""; s.socialId = ""
        friends.value = null; league.value = null; groups.value = null; challenges.value = emptyList()
        com.lockedin.morning.guard.Together.rooms.value = emptyList(); com.lockedin.morning.guard.Together.halls.value = emptyList()
        com.lockedin.morning.App.lock.dateMarks = ""; com.lockedin.morning.guard.Dates.set(emptyList())
        Push.off(App.ctx)
    }

    private var lastSync = 0L

    /** Send today's numbers. Runs at most once every 3 minutes unless [force]. */
    suspend fun syncNow(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!on) return@withContext
        if (!force && Time.now() - lastSync < 3 * 60_000) return@withContext
        lastSync = Time.now()
        val days = App.db.days()
        val week = days.sinceNow(Time.format(Time.weekStart(0))).sumOf { it.xp }
        val total = days.totalXpNow()
        val today = days.get(Time.today())
        val streak = try { Progress.streak().days } catch (_: Exception) { 0 }
        call("li_sync", args(
            "p_week_xp" to week, "p_streak" to streak, "p_level" to Progress.level(total).level,
            "p_total_xp" to total.toLong(), "p_today_xp" to (today?.xp ?: 0),
            "p_lesson_today" to (App.lock.completedDay == Time.today() || (today?.lessons ?: 0) > 0),
        ))
    }

    private var job: kotlinx.coroutines.Job? = null

    /** Sync a little after XP changes (many changes come in a row). Never throws. */
    fun syncSoon() {
        if (!on) return
        job?.cancel()
        job = App.scope.launch {
            delay(5000)
            try { syncNow() } catch (_: Exception) {}
        }
    }

    /** Sync, then load friends and the league. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (!on) return@withContext
        try { syncNow(force = true) } catch (e: SocialError) {
            // The server lost this phone (for example, the data was deleted). Register again with the same secret.
            if (e.message != "not registered") throw e
            join(App.settings.socialName.ifBlank { App.settings.name.ifBlank { "Learner" } }, App.settings.socialEmoji)
        }
        friends.value = json.decodeFromString<List<Person>>(call("li_friends", args()))
        league.value = json.decodeFromString<League>(call("li_league", args()))
        try { loadGroups() } catch (_: SocialError) {}
        try { loadChallenges() } catch (_: SocialError) {}
    }

    // ------------------------------------------------------------------ challenge: 7 days of morning locks, with a friend

    private fun doneDays() = App.lock.mornDoneDays.split(",").filter { it.isNotEmpty() }

    /** Sends my finished days first, so that nothing is lost when the phone was offline. */
    suspend fun loadChallenges(): List<Challenge> = withContext(Dispatchers.IO) {
        if (!on) return@withContext emptyList()
        doneDays().let { if (it.isNotEmpty()) call("li_challenge_mark", args("p_days" to it)) }
        json.decodeFromString<List<Challenge>>(call("li_challenges", args())).also { challenges.value = it }
    }

    suspend fun askChallenge(friend: String) = withContext(Dispatchers.IO) {
        call("li_challenge_ask", args("p_to" to friend, "p_day" to Time.today()))
        loadChallenges()
    }

    /** Accept, or (with false) refuse, take back or stop. */
    suspend fun answerChallenge(id: Long, yes: Boolean) = withContext(Dispatchers.IO) {
        call("li_challenge_answer", args("p_id" to id, "p_yes" to yes, "p_day" to Time.today()))
        loadChallenges()
    }

    /** A morning lock is done. Never throws. */
    fun markMorning() {
        if (!on) return
        App.scope.launch { try { loadChallenges() } catch (_: Exception) {} }
    }

    // ------------------------------------------------------------------ study with a friend

    private fun room(t: String): Room? = if (t.trim() == "null") null else json.decodeFromString<Room>(t).copy(at = android.os.SystemClock.elapsedRealtime())
    fun pack(r: Room): String = json.encodeToString(Room.serializer(), r)
    /** A room from before a restart. Its time is old, so the friend shows "no signal" until the server answers. */
    fun unpack(t: String): Room? = try { json.decodeFromString<Room>(t).copy(at = 0L, themAgo = 3600).let { r -> r.copy(people = r.people.map { it.copy(ago = 3600) }) } } catch (_: Exception) { null }

    suspend fun studyAll(): StudyAll = withContext(Dispatchers.IO) {
        if (!on) return@withContext StudyAll()
        val r = json.decodeFromString<StudyAll>(call("li_study_all", args()))
        val at = android.os.SystemClock.elapsedRealtime()
        r.copy(studies = r.studies.map { it.copy(at = at) }, halls = r.halls.map { it.copy(at = at) })
    }

    suspend fun askRoom(friend: String, sec: Int, silent: Boolean): Room = withContext(Dispatchers.IO) {
        room(call("li_study_ask", args("p_to" to friend, "p_sec" to sec, "p_silent" to silent)))!!
    }

    suspend fun answerRoom(id: Long, yes: Boolean): Room? = withContext(Dispatchers.IO) {
        room(call("li_study_answer", args("p_id" to id, "p_yes" to yes)))
    }

    /** Sends my timer and gives back the friend's timer. */
    fun putRoom(r: Room, state: String, sec: Int): Room = putRoom(r.id, state, sec, if (r.hall) "li_hall_put" else "li_study_put")
    private fun putRoom(id: Long, state: String, sec: Int, fn: String): Room = room(call(fn, args("p_id" to id, "p_state" to state, "p_sec" to sec)))!!

    /** Starts a room for a group, or joins one. My timer starts right after. */
    suspend fun openHall(group: Long, sec: Int, silent: Boolean): Room = withContext(Dispatchers.IO) {
        room(call("li_hall_open", args("p_group" to group, "p_sec" to sec, "p_silent" to silent)))!!
    }
    suspend fun joinHall(id: Long): Room = withContext(Dispatchers.IO) { room(call("li_hall_join", args("p_id" to id)))!! }

    fun packDates(l: List<StudyDate>): String = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(StudyDate.serializer()), l)
    fun unpackDates(t: String): List<StudyDate> = try { json.decodeFromString<List<StudyDate>>(t) } catch (_: Exception) { emptyList() }

    /** Asks for a fixed time, or changes the one that we have. The friend must say yes. */
    suspend fun askDate(friend: String, days: Int, atMin: Int, sec: Int, silent: Boolean) = withContext(Dispatchers.IO) {
        call("li_date_ask", args("p_to" to friend, "p_days" to days, "p_at" to atMin, "p_tz" to Time.zone().id, "p_sec" to sec, "p_silent" to silent)); Unit
    }
    /** Yes, or (with false) no, take back or stop. */
    suspend fun answerDate(id: Long, yes: Boolean) = withContext(Dispatchers.IO) { call("li_date_answer", args("p_id" to id, "p_yes" to yes)); Unit }
    fun dateDone(id: Long, day: String) { call("li_date_done", args("p_id" to id, "p_day" to day)) }
    /** It is time: opens the session, or gives the one that the friend opened. */
    suspend fun joinDate(id: Long): Room = withContext(Dispatchers.IO) { room(call("li_date_join", args("p_id" to id)))!! }

    fun roomInviteText(min: Int): String =
        "Study with me now for $min min! Open Locked In and say yes.\n" +
            "Get the app: https://github.com/Pingobytes/Lockedin/releases/latest/download/LockedIn.apk"

    // ------------------------------------------------------------------ Pro: partner and groups

    /** Pick [id] as accountability partner, or null to stop. Needs Pro to pick. */
    suspend fun setPartner(id: String?) = withContext(Dispatchers.IO) {
        call("li_set_partner", args("p_key" to App.settings.proKey, "p_id" to id))
        friends.value = friends.value?.map { it.copy(partner = it.id == id) }
    }

    /** Tell my partner that I gave up early. Never throws, never blocks. */
    fun alertPartner(note: String) {
        if (!on) return
        App.scope.launch(Dispatchers.IO) { try { call("li_alert", args("p_note" to note)) } catch (_: Exception) {} }
    }

    suspend fun loadGroups(): List<Group> = withContext(Dispatchers.IO) {
        json.decodeFromString<List<Group>>(call("li_groups", args())).also { groups.value = it }
    }

    /** Needs Pro. Returns the join code. */
    suspend fun createGroup(name: String): String = withContext(Dispatchers.IO) {
        val r = json.parseToJsonElement(call("li_group_create", args("p_key" to App.settings.proKey, "p_name" to name))).jsonObject
        loadGroups()
        r["code"]!!.jsonPrimitive.content
    }

    suspend fun joinGroup(code: String) = withContext(Dispatchers.IO) {
        call("li_group_join", args("p_code" to code.trim().uppercase()))
        loadGroups()
    }

    suspend fun leaveGroup(id: Long) = withContext(Dispatchers.IO) {
        call("li_group_leave", args("p_id" to id))
        groups.value = groups.value?.filterNot { it.id == id }
    }

    fun groupInviteText(g: Group): String =
        "Join my study group \"${g.name}\" on Locked In. The code is ${g.code}.\n" +
            "Get the app: https://github.com/Pingobytes/Lockedin/releases/latest/download/LockedIn.apk"

    /** Just the league (no sync). */
    suspend fun loadLeague(): League = withContext(Dispatchers.IO) {
        json.decodeFromString<League>(call("li_league", args())).also { league.value = it }
    }

    suspend fun addFriend(code: String): Person = withContext(Dispatchers.IO) {
        val p = json.decodeFromString<Person>(call("li_add_friend", args("p_code" to code.trim().uppercase())))
        try { refresh() } catch (_: SocialError) {}
        p
    }

    suspend fun removeFriend(id: String) = withContext(Dispatchers.IO) {
        call("li_remove_friend", args("p_id" to id))
        friends.value = friends.value?.filterNot { it.id == id }
    }

    suspend fun cheer(id: String, emoji: String) = withContext(Dispatchers.IO) {
        call("li_cheer", args("p_to" to id, "p_emoji" to emoji))
    }

    suspend fun inbox(): List<Cheer> = withContext(Dispatchers.IO) {
        if (!on) emptyList() else json.decodeFromString<List<Cheer>>(call("li_inbox", args()))
    }

    /** Where our server sends "there is news" for this phone. [study] = with study invites. */
    fun pushSet(id: String, study: Boolean) { call("li_push_set", args("p_fid" to id, "p_study" to study)) }

    /** Text to share so a friend can add you. */
    fun inviteText(): String =
        "Add me on Locked In: my friend code is ${App.settings.socialCode}.\n" +
            "Get the app: https://github.com/Pingobytes/Lockedin/releases/latest/download/LockedIn.apk"

    fun minutesAgo(iso: String): Long? = try {
        (Time.now() - java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli()) / 60_000
    } catch (_: Exception) { null }

    fun seen(iso: String): String {
        val m = minutesAgo(iso) ?: return ""
        return when {
            m < 5 -> "active now"
            m < 60 -> "active ${m}m ago"
            m < 60 * 24 -> "active ${m / 60}h ago"
            else -> "active ${m / 1440}d ago"
        }
    }

}
