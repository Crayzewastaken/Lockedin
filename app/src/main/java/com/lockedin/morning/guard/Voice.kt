package com.lockedin.morning.guard

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.sqrt

/**
 * Hears if people talk. It works on the phone, keeps no sound, and knows no words: it only looks for the pattern of a
 * voice. A voice has a pitch that moves up and down, in short pieces, and it is louder than the room. Page turns,
 * typing, rain and a fan do not have that.
 *
 * Feed it 16 kHz mono sound. [level]: 0 = needs a loud voice close by, 1 = normal, 2 = also hears quiet voices.
 */
class VoiceDetector(level: Int = 1) {
    private val margin = floatArrayOf(14f, 9f, 6f)[level.coerceIn(0, 2)]
    private val need = intArrayOf(28, 20, 15)[level.coerceIn(0, 2)]

    private val win = FloatArray(WIN)
    private var fill = 0
    private var hpIn = 0f
    private var hpOut = 0f

    private var lp = 0f
    private var floor = Float.NaN
    private val db = FloatArray(KEEP) { -100f }
    private val pitch = FloatArray(KEEP) { Float.NaN }
    private var at = 0

    /** Loudness of the last piece above the room, in dB. For the bars on the screen. */
    var loud = 0f
        private set
    var voice = false
        private set

    /** Returns true while somebody talks. */
    fun feed(s: ShortArray, n: Int = s.size): Boolean {
        for (i in 0 until n) {
            // Takes away rumble below about 80 Hz.
            val x = s[i] / 32768f
            hpOut = 0.97f * (hpOut + x - hpIn)
            hpIn = x
            win[fill++] = hpOut
            if (fill == WIN) {
                frame()
                System.arraycopy(win, HOP, win, 0, WIN - HOP)
                fill = WIN - HOP
            }
        }
        return voice
    }

    private fun frame() {
        var e = 0f
        var low = 0f
        for (v in win) { e += v * v; lp += (v - lp) * 0.33f; low += lp * lp }
        val now = 10f * log10(e / WIN + 1e-10f)
        if (floor.isNaN()) floor = now
        floor = if (now < floor) floor + (now - floor) * 0.25f else floor + 0.012f
        if (floor < SILENCE) floor = SILENCE
        loud = now - floor
        db[at] = now
        // Most of a voice is below 1 kHz. Insects, sirens and drops are above it.
        pitch[at] = if (loud > margin && now > QUIETEST && low > e * LOW) pitchOf() else Float.NaN
        at = (at + 1) % KEEP
        voice = decide()
    }

    /** The pitch in semitones, or NaN if this piece of sound has no clear pitch. */
    private fun pitchOf(): Float {
        var best = 0f
        val m = WIN - MAX_LAG
        for (lag in MIN_LAG..MAX_LAG) {
            var ac = 0f
            var en = 1e-9f
            for (i in 0 until m) {
                val a = win[i]
                val b = win[i + lag]
                ac += a * b
                en += a * a + b * b
            }
            val c = 2f * ac / en
            corr[lag] = c
            if (c > best) best = c
        }
        if (best < CLEAR) return Float.NaN
        // The first high peak is the pitch. Later ones are multiples of it.
        for (lag in MIN_LAG + 1 until MAX_LAG) {
            if (corr[lag] >= best * 0.88f && corr[lag] >= corr[lag - 1] && corr[lag] >= corr[lag + 1])
                return 12f * log2(RATE.toFloat() / lag)
        }
        return Float.NaN
    }
    private val corr = FloatArray(MAX_LAG + 2)

    /** Enough pieces with a pitch, and the pitch glides the way a voice does. */
    private fun decide(): Boolean {
        var voiced = 0; var long = 0; var moves = 0; var smooth = 0
        var run = 0
        var sum = 0f; var sq = 0f
        var travel = 0f
        var last = Float.NaN
        for (k in 0 until KEEP) {
            val p = pitch[(at + k) % KEEP]
            if (!p.isNaN()) {
                voiced++; run++
                sum += p; sq += p * p
                // A clock tick or a key is shorter than a syllable.
                if (run == SYLLABLE) long += SYLLABLE else if (run > SYLLABLE) long++
                if (!last.isNaN()) { moves++; val d = abs(p - last); if (d < 1.2f) { smooth++; travel += d } }
            } else run = 0
            last = p
        }
        val hold = if (voice) need * 2 / 3 else need
        if (long < hold) return false
        val spread = sqrt((sq / voiced - (sum / voiced) * (sum / voiced)).coerceAtLeast(0f))
        val glide = if (smooth > 0) travel / smooth else 0f
        // Talking goes up and down in loudness. A machine stays the same.
        val sorted = db.sortedArray()
        val swing = sorted[KEEP * 9 / 10] - sorted[KEEP / 10]
        return swing >= SWING && smooth >= moves * 0.75f && spread in 0.5f..7f && glide in 0.06f..0.6f
    }

    companion object {
        const val RATE = 16_000
        private const val WIN = 640
        private const val HOP = 320
        private const val MIN_LAG = 40   // 400 Hz
        private const val MAX_LAG = 200  // 80 Hz
        /** Remembers 1.5 seconds. */
        private const val KEEP = 75
        private const val CLEAR = 0.6f
        /** 5 pieces are a tenth of a second. */
        private const val SYLLABLE = 5
        private const val LOW = 0.4f
        private const val SWING = 9f
        private const val SILENCE = -75f
        private const val QUIETEST = -62f
    }
}
