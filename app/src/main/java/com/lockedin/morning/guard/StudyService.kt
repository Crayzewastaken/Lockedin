package com.lockedin.morning.guard

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.lockedin.morning.App
import com.lockedin.morning.R
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Time
import com.lockedin.morning.ui.main.MainActivity

/**
 * Listens during silent study, also when the screen is off. It looks at each tenth of a second of sound once, and then
 * forgets it. No sound is saved or sent.
 */
class StudyService : Service() {
    companion object {
        @Volatile var running = false
            private set
        private const val CHANNEL = "study"
        private const val ID = 23
        private const val BLOCK = VoiceDetector.RATE / 10

        fun allowed(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        /** Call this only while a screen of the app is open. */
        fun start(ctx: Context) {
            if (running || !allowed(ctx)) return
            try { ctx.startForegroundService(Intent(ctx, StudyService::class.java)) } catch (_: Exception) { blocked() }
        }
        fun stop(ctx: Context) { try { ctx.stopService(Intent(ctx, StudyService::class.java)) } catch (_: Exception) {} }
        private fun blocked() { Study.live.value = Study.Live(Study.Mic.BLOCKED) }
    }

    @Volatile private var alive = false
    private var thread: Thread? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (alive) return START_NOT_STICKY
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Study timer", NotificationManager.IMPORTANCE_LOW))
        try {
            val n = note(Study.live.value.mic)
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(ID, n)
        } catch (_: Exception) { blocked(); stopSelf(); return START_NOT_STICKY }
        if (!App.lock.studyOn || !Study.silent()) { stopSelf(); return START_NOT_STICKY }
        // A clock that was left from before a crash must not count the time in between.
        App.lock.studySince = 0L
        alive = true
        running = true
        thread = Thread({ listen() }, "study-mic").apply { start() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // Not after the change to the plain timer: that clock already runs.
        if (alive && Study.silent()) Study.hold()
        alive = false
        running = false
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        val wake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lockedin:study-mic")
        wake?.acquire(App.lock.studyGoalSec * 1000L + 4 * 3_600_000L)
        val s = App.settings
        val ear = VoiceDetector(s.studySense)
        val gate = QuietGate(s.studyQuietSec * 1000L)
        val buf = ShortArray(BLOCK)
        var rec: AudioRecord? = null
        var saved = 0L
        var shown: Study.Mic? = null
        try {
            while (alive) {
                val r = rec ?: open().also { rec = it }
                val n = r?.read(buf, 0, BLOCK) ?: -1
                val now = SystemClock.elapsedRealtime()
                if (n <= 0) { // Another app has the microphone, or it does not work. Try again in a second.
                    r?.release(); rec = null
                    show(Study.Mic.BLOCKED, 0f, 0); if (shown != Study.Mic.BLOCKED) { Study.hold(); shown = Study.Mic.BLOCKED; notifyNow(shown) }
                    Thread.sleep(1000)
                    Study.tick()
                    continue
                }
                val dead = inCall() || silenced(r!!, buf, n, now)
                val voice = ear.feed(buf, n)
                val open = gate.feed(voice || dead, now) && !dead
                val mic = when { Study.onBreak() -> Study.Mic.BREAK; dead -> Study.Mic.BLOCKED; voice -> Study.Mic.VOICE; !open -> Study.Mic.WAITING; else -> Study.Mic.QUIET }
                if (!alive || !Study.silent()) break
                if (open && !Study.running() && !Study.onBreak()) { Study.resume(); if (shown != null && s.studyBuzz) Haptics.tick(this) }
                if (!open && Study.running()) { Study.hold(voices = voice); if (s.studyBuzz) Haptics.tick(this) }
                show(mic, ear.loud, ((gate.waitLeft(now) + 999) / 1000).toInt())
                if (mic != shown) { shown = mic; notifyNow(mic) }
                if (now - saved > 5000) { saved = now; Study.save() }
                Study.tick()
            }
        } catch (_: InterruptedException) {
        } finally {
            try { rec?.stop() } catch (_: Exception) {}
            rec?.release()
            if (wake?.isHeld == true) wake.release()
        }
    }

    /** You talk in a call, so this is not silent study. A call that only rings does not count. */
    private fun inCall() = getSystemService(AudioManager::class.java)?.mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }

    private var zeroSince = 0L
    /** A call uses the microphone, or it is switched off: Android then gives only zeros. */
    private fun silenced(r: AudioRecord, buf: ShortArray, n: Int, now: Long): Boolean {
        if (Build.VERSION.SDK_INT >= 29) return r.activeRecordingConfiguration?.isClientSilenced == true
        for (k in 0 until n) if (buf[k].toInt() != 0) { zeroSince = 0L; return false }
        if (zeroSince == 0L) zeroSince = now
        return now - zeroSince >= 2000
    }

    private fun show(mic: Study.Mic, loud: Float, back: Int) { Study.live.value = Study.Live(mic, loud, back) }

    @SuppressLint("MissingPermission")
    private fun open(): AudioRecord? {
        return try {
            val min = AudioRecord.getMinBufferSize(VoiceDetector.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            // This source has no automatic volume, so a quiet room stays quiet.
            val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, VoiceDetector.RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, BLOCK * 8))
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return null }
            r.startRecording()
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) { r.release(); return null }
            r
        } catch (_: Exception) { null }
    }

    private fun notifyNow(mic: Study.Mic) {
        if (alive) try { getSystemService(NotificationManager::class.java)?.notify(ID, note(mic)) } catch (_: Exception) {}
    }

    private fun note(mic: Study.Mic): Notification {
        val pi = PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MainActivity.EXTRA_OPEN, "study"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setOngoing(true).setContentIntent(pi)
            .setContentTitle(when (mic) {
                Study.Mic.QUIET -> "Silent study: the timer runs"
                Study.Mic.BLOCKED -> "The timer is stopped: no microphone"
                Study.Mic.STARTING -> "Silent study"
                Study.Mic.BREAK -> "Break"
                else -> "The timer is stopped: voices"
            })
        val left = Study.leftSec()
        if (mic == Study.Mic.QUIET) b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(Time.now() + left * 1000L).setShowWhen(true)
        else b.setContentText("${Time.clock(left)} left")
        return b.build()
    }
}
