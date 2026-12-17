package com.lockedin.morning.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.lockedin.morning.App
import com.lockedin.morning.R
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Fsrs
import com.lockedin.morning.learn.Lessons
import com.lockedin.morning.learn.Texts
import com.lockedin.morning.ui.main.MainActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Reads your cards to you: the question, time to think, then the answer. It uses the voice of the phone. */
object Listen {
    enum class Step { ASK, THINK, ANSWER }
    data class Now(val cards: List<Card>, val i: Int = 0, val step: Step = Step.ASK, val playing: Boolean = false, val rated: Map<Long, Int> = emptyMap(),
                   val error: String? = null, val done: Boolean = false) { val card get() = cards.getOrNull(i) }

    val now = MutableStateFlow<Now?>(null)
    internal var service: ListenService? = null

    /** Where the cards come from: "" = Review, "text" = by heart, else the id of an exam. */
    suspend fun cards(source: String, max: Int): List<Card> = withContext(Dispatchers.IO) {
        val c = App.db.cards()
        when (source) {
            "" -> Lessons.reviewQueue(max).ifEmpty { c.soonest(max) }
            "text" -> c.all().filter { Texts.isText(it.videoId) && !it.suspended }.sortedBy { it.due }
            else -> Exams.byId(source)?.notes.orEmpty().let { n -> c.all().filter { it.videoId in n && !it.suspended }.sortedBy { it.due } }
        }.take(max)
    }

    fun start(ctx: Context, cards: List<Card>) {
        if (cards.isEmpty()) return
        now.value = Now(cards)
        try { service?.play() ?: ctx.startForegroundService(Intent(ctx, ListenService::class.java)) }
        catch (_: Exception) { now.value = null }
    }
    fun toggle() { service?.toggle() }
    fun skip(by: Int) { service?.skip(by) }
    fun stop() { service?.stopSelf() ?: run { now.value = null } }

    /** You can rate a card while you listen. Cards without a rating stay as they are. */
    fun rate(good: Boolean) {
        val n = now.value ?: return
        val c = n.card ?: return
        if (c.id in n.rated) return
        now.value = n.copy(rated = n.rated + (c.id to if (good) Fsrs.GOOD else Fsrs.AGAIN))
        App.scope.launch { Lessons.rate(c, if (good) Fsrs.GOOD else Fsrs.AGAIN) }
        service?.skip(1)
    }

    /** Words that a voice can read: a gap becomes "blank", and signs go away. */
    fun speakable(t: String): String = t.replace(Regex("_{2,}"), " blank ").replace("→", ", then ").replace("&", " and ").replace(Regex("[*#`•]+"), " ")
        .filter { Character.getType(it).toByte() !in setOf(Character.SURROGATE, Character.OTHER_SYMBOL) }.replace(Regex("\\s+"), " ").trim()

    fun answer(c: Card): String = if (c.kind == CardKind.MCQ) c.optionList().getOrNull(c.answer) ?: c.back else c.back
    /** A text to say by heart needs time to say all of it. */
    fun thinkMs(c: Card, sec: Int): Long = sec * 1000L + if (Texts.isText(c.videoId)) Texts.words(c.back).size * 450L else 0L
}

class ListenService : Service() {
    companion object { private const val ID = 31; private const val CHANNEL = "listen" }

    private val scope: CoroutineScope = MainScope()
    private var job: Job? = null
    private var tts: TextToSpeech? = null
    private var ready = CompletableDeferred<Boolean>()
    private var session: MediaSession? = null
    private var silence: AudioTrack? = null
    private var focus: AudioFocusRequest? = null
    private var wake: PowerManager.WakeLock? = null
    private var resumeLater = false
    private val am by lazy { getSystemService(AudioManager::class.java) }
    private val speech = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    override fun onBind(i: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        Listen.service = this
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(NotificationChannel(CHANNEL, "Read aloud", NotificationManager.IMPORTANCE_LOW))
        session = MediaSession(this, "lockedin").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = play()
                override fun onPause() = pause()
                override fun onSkipToNext() = skip(1)
                override fun onSkipToPrevious() = skip(-1)
                override fun onStop() = stopSelf()
            })
            isActive = true
        }
        tts = TextToSpeech(this) { ready.complete(it == TextToSpeech.SUCCESS) }
        registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, note())
        } catch (_: Exception) { stopSelf(); return START_NOT_STICKY }
        when (i?.action) {
            null -> if (Listen.now.value == null) stopSelf() else play()
            "toggle" -> toggle()
            "next" -> skip(1)
            "back" -> skip(-1)
            "stop" -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        hush()
        scope.cancel()
        tts?.shutdown()
        session?.release()
        silence?.release()
        focus?.let { am?.abandonAudioFocusRequest(it) }
        unregisterReceiver(unplugged)
        Listen.service = null
        // The last screen stays, so you can see how it went.
        Listen.now.value = Listen.now.value?.takeIf { it.done || it.error != null }
        super.onDestroy()
    }

    /** The app was swiped away while nothing plays. */
    override fun onTaskRemoved(i: Intent?) { if (Listen.now.value?.playing != true) stopSelf() }

    fun toggle() { if (Listen.now.value?.playing == true) pause() else play() }

    fun pause() { resumeLater = false; hush() }

    private fun hush() {
        job?.cancel(); job = null
        tts?.stop()
        try { silence?.pause() } catch (_: Exception) {}
        if (wake?.isHeld == true) wake?.release()
        set { it.copy(playing = false) }
    }

    fun skip(by: Int) {
        val n = Listen.now.value ?: return
        val i = n.i + by
        if (i >= n.cards.size) { finish(); return }
        val was = n.playing
        hush()
        set { it.copy(i = i.coerceAtLeast(0), step = Listen.Step.ASK) }
        if (was) play()
    }

    private fun finish() { hush(); set { it.copy(done = true) }; stopSelf() }

    fun play() {
        val n = Listen.now.value ?: return
        if (n.done || !takeFocus()) return
        job?.cancel()
        tts?.stop()
        hold()
        set { it.copy(playing = true, error = null) }
        job = scope.launch {
            if (!ready.await()) { hush(); set { it.copy(error = "Your phone has no voice for reading. Install “Speech Recognition & Synthesis” from Google.") }; stopSelf(); return@launch }
            tts?.setAudioAttributes(speech)
            tts?.setSpeechRate(App.settings.listenSpeed / 100f)
            while (true) {
                val c = Listen.now.value?.card ?: break
                set { it.copy(step = Listen.Step.ASK) }
                if (!say(c.front)) { hush(); set { it.copy(error = "The voice of your phone does not answer. Check it in Android Settings → Text-to-speech.") }; stopSelf(); return@launch }
                set { it.copy(step = Listen.Step.THINK) }
                delay(Listen.thinkMs(c, App.settings.listenThink))
                set { it.copy(step = Listen.Step.ANSWER) }
                say(Listen.answer(c))
                delay(1200)
                val now = Listen.now.value ?: break
                if (now.i + 1 >= now.cards.size) { finish(); return@launch }
                set { it.copy(i = it.i + 1) }
            }
        }
    }

    private var count = 0
    /** False = the voice gave an error. */
    private suspend fun say(text: String): Boolean = suspendCancellableCoroutine { c ->
        val id = "c${count++}"
        fun end(u: String?, ok: Boolean) { if (u == id && c.isActive) c.resume(ok) }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String?) {}
            override fun onDone(u: String?) = end(u, true)
            @Deprecated("Deprecated in Java") override fun onError(u: String?) = end(u, false)
            override fun onError(u: String?, code: Int) = end(u, false)
        })
        val words = Listen.speakable(text).ifEmpty { "Picture" }.take(TextToSpeech.getMaxSpeechInputLength() - 1)
        if (tts?.speak(words, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) end(id, false)
    }

    private fun set(f: (Listen.Now) -> Listen.Now) {
        val old = Listen.now.value ?: return
        val new = f(old)
        if (new == old) return
        Listen.now.value = new
        session?.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP)
            .setState(if (new.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
        if (new.i != old.i || new.playing != old.playing || new.step == Listen.Step.ANSWER != (old.step == Listen.Step.ANSWER)) {
            session?.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title(new)).putString(MediaMetadata.METADATA_KEY_ARTIST, "Card ${new.i + 1} of ${new.cards.size}").build())
            try { getSystemService(NotificationManager::class.java)?.notify(ID, note()) } catch (_: Exception) {}
        }
    }

    private fun title(n: Listen.Now) = n.card?.let { if (n.step == Listen.Step.ANSWER) Listen.answer(it) else it.front }?.take(120) ?: "Read aloud"

    private fun takeFocus(): Boolean {
        val f = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(speech).setWillPauseWhenDucked(true).setOnAudioFocusChangeListener { c ->
            when (c) {
                AudioManager.AUDIOFOCUS_GAIN -> if (resumeLater) { resumeLater = false; play() }
                AudioManager.AUDIOFOCUS_LOSS -> pause()
                else -> if (Listen.now.value?.playing == true) { hush(); resumeLater = true }
            }
        }.build().also { focus = it }
        return am?.requestAudioFocus(f) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    /** The voice runs in another app. A silent sound of our own makes the buttons on headphones come to us. */
    private fun hold() {
        val t = silence ?: try {
            val n = 8000
            AudioTrack.Builder().setAudioAttributes(speech).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(n * 2)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(n).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).build()
                .also { it.write(ShortArray(n), 0, n); it.setLoopPoints(0, n, -1); silence = it }
        } catch (_: Exception) { null }
        try { t?.play() } catch (_: Exception) {}
        val w = wake ?: getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lockedin:listen")?.apply { setReferenceCounted(false) }?.also { wake = it }
        w?.acquire(2 * 3_600_000L)
    }

    private val unplugged = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { pause() } }

    private fun note(): Notification {
        fun act(a: String, icon: Int, name: String) = Notification.Action.Builder(Icon.createWithResource(this, icon), name,
            PendingIntent.getService(this, a.hashCode(), Intent(this, ListenService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build()
        val n = Listen.now.value
        val on = n?.playing == true
        val open = PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.EXTRA_OPEN, "listen"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setOngoing(on).setContentIntent(open)
            .setContentTitle(n?.let { title(it) } ?: "Read aloud").setContentText(n?.let { "Card ${it.i + 1} of ${it.cards.size}" })
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(act("back", android.R.drawable.ic_media_previous, "Back"))
            .addAction(act("toggle", if (on) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, if (on) "Pause" else "Play"))
            .addAction(act("next", android.R.drawable.ic_media_next, "Next"))
            .addAction(act("stop", android.R.drawable.ic_menu_close_clear_cancel, "Stop"))
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 2)).build()
    }
}
