package com.lockedin.morning.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.lockedin.morning.App
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Rain, waves or noise while the study timer runs. The phone makes the sound itself (see [Noise]) and plays it in a loop.
 * In silent study it plays only with headphones, because the phone listens to the room.
 */
object Sounds {
    private val exec = Executors.newSingleThreadScheduledExecutor { Thread(it, "study-sound").apply { isDaemon = true } }
    private val am get() = App.ctx.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    /** The kind that plays now, or empty. */
    val playing = MutableStateFlow("")

    // Only the "study-sound" thread uses these.
    private var track: AudioTrack? = null
    private var kind = ""
    private var focus: AudioFocusRequest? = null
    private var tryUntil = 0L
    /** A call or another player took the sound, or the headphones came out. */
    @Volatile private var taken = false

    private val HEAD = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID, 26 /* TYPE_BLE_HEADSET, Android 12 */)
    fun headphones(): Boolean = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { it.type in HEAD } == true

    private fun wanted(): String {
        val s = App.settings.studySound
        return if (s.isNotEmpty() && Study.running() && (!Study.silent() || headphones())) s else ""
    }

    private fun run(f: () -> Unit) { exec.execute { try { f() } catch (_: Exception) { drop() } } }

    /** Plays or stops, as the timer and the settings want it. [fresh]: you chose it now, so it may take the sound back. */
    fun sync(fresh: Boolean = false) = run {
        if (fresh && taken) { drop(); taken = false }
        val w = if (taken) "" else wanted()
        when {
            w.isNotEmpty() -> play(w)
            !Study.on() || App.settings.studySound.isEmpty() -> { drop(); taken = false }
            else -> quiet()
        }
    }

    /** A few seconds of a sound, when you choose it. */
    fun tryOut(k: String) = run {
        if (k.isEmpty()) { drop(); return@run }
        if (taken) { drop(); taken = false }
        tryUntil = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        play(k)
        exec.schedule({ if (System.nanoTime() >= tryUntil && !Study.on()) run { quiet(); drop() } }, 5100, TimeUnit.MILLISECONDS)
    }

    private fun play(k: String) {
        if (focus == null) {
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener { c ->
                when (c) {
                    AudioManager.AUDIOFOCUS_GAIN -> { taken = false; sync() }
                    AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { taken = true; run { quiet() } }
                }
            }.build().also { am?.requestAudioFocus(it) }
            App.ctx.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }
        if (am?.mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }) return
        var t = track
        if (t == null || kind != k) {
            t?.release(); track = null
            val pcm = Noise.make(k)
            t = AudioTrack.Builder().setAudioAttributes(attrs).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Noise.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).build()
            t.write(pcm, 0, pcm.size)
            t.setLoopPoints(0, pcm.size, -1)
            track = t; kind = k
        } else if (t.playState == AudioTrack.PLAYSTATE_PLAYING) return
        t.setVolume(0f); t.play()
        for (i in 1..12) { t.setVolume(i / 12f); Thread.sleep(40) }
        playing.value = k
    }

    private fun quiet() {
        val t = track ?: return
        if (t.playState != AudioTrack.PLAYSTATE_PLAYING) return
        for (i in 9 downTo 0) { t.setVolume(i / 10f); Thread.sleep(25) }
        t.pause()
        playing.value = ""
    }

    private fun drop() {
        playing.value = ""
        try { track?.release() } catch (_: Exception) {}
        track = null; kind = ""
        focus?.let { am?.abandonAudioFocusRequest(it); try { App.ctx.unregisterReceiver(unplugged) } catch (_: Exception) {} }
        focus = null
    }

    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { taken = true; run { quiet() } }
    }
}
