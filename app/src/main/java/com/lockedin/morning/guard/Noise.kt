package com.lockedin.morning.guard

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Makes the study sounds. Each one is a loop with no click: its end goes softly into its start. */
object Noise {
    const val RATE = 32_000
    const val RAIN = "rain"
    const val WAVES = "waves"
    const val DEEP = "deep"
    const val SOFT = "soft"
    /** Kind, symbol, name. */
    val ALL = listOf(Triple(RAIN, "🌧️", "Rain"), Triple(WAVES, "🌊", "Waves"), Triple(DEEP, "🟤", "Deep noise"), Triple(SOFT, "⚪", "Soft noise"))

    private const val SEC = 12
    private const val JOIN = RATE // one second

    fun make(kind: String, seed: Int = 7): ShortArray {
        val rnd = Random(seed)
        val n = SEC * RATE
        val raw = when (kind) {
            DEEP -> brown(n + JOIN, rnd)
            SOFT -> pink(n + JOIN, rnd)
            RAIN -> rain(n + JOIN, rnd)
            else -> pink(n + JOIN, rnd)
        }
        // The last second goes over into the sound that was before the first one. Equal power, so the loudness does not change.
        val out = FloatArray(n) { raw[it + JOIN] }
        for (i in 0 until JOIN) {
            val a = i / JOIN.toFloat() * (PI / 2).toFloat()
            out[n - JOIN + i] = raw[n + i] * cos(a) + raw[i] * sin(a)
        }
        if (kind == WAVES) waves(out)
        val loud = sqrt(out.sumOf { (it * it).toDouble() } / n).toFloat()
        val gain = minOf(TARGET / loud, 0.95f / out.maxOf { abs(it) })
        return ShortArray(n) { (out[it] * gain * Short.MAX_VALUE).toInt().toShort() }
    }
    private const val TARGET = 0.14f

    /** Like a fan or a plane. */
    private fun brown(n: Int, r: Random): FloatArray {
        var v = 0f
        return FloatArray(n) { v = v * 0.992f + (r.nextFloat() * 2 - 1) * 0.1f; v }
    }

    /** Paul Kellet's filter for pink noise. */
    private fun pink(n: Int, r: Random): FloatArray {
        var a = 0f; var b = 0f; var c = 0f
        return FloatArray(n) {
            val w = r.nextFloat() * 2 - 1
            a = 0.99765f * a + w * 0.0990460f
            b = 0.96300f * b + w * 0.2965164f
            c = 0.57000f * c + w * 1.0526913f
            (a + b + c + w * 0.1848f) * 0.1f
        }
    }

    /** A soft rush, and many small drops. */
    private fun rain(n: Int, r: Random): FloatArray {
        val bed = pink(n, r)
        var low = 0f
        val out = FloatArray(n) { low += (bed[it] - low) * 0.06f; (bed[it] - low) * 0.9f }
        repeat(n / RATE * 70) {
            val at = r.nextInt(n)
            val hz = 900f + r.nextFloat() * 3200f
            val loud = 0.03f + r.nextFloat() * r.nextFloat() * 0.22f
            val len = (RATE * (0.004f + r.nextFloat() * 0.012f)).toInt()
            for (i in 0 until minOf(len * 4, n - at)) out[at + i] += loud * exp(-i / len.toFloat()) * sin(2 * PI.toFloat() * hz * i / RATE)
        }
        return out
    }

    /** Two waves in a loop: slow up, slower down, and darker between them. */
    private fun waves(x: FloatArray) {
        val n = x.size
        fun swell(i: Int): Float {
            val p = (i % (n / 2)) / (n / 2f)
            val up = if (p < 0.38f) p / 0.38f else 1 - (p - 0.38f) / 0.62f
            return up * up * (3 - 2 * up)
        }
        var low = 0f
        // First one wave without output, so the filter has the same state at the start and at the end.
        for (i in n / 2 until n) low += (x[i] - low) * (0.04f + 0.5f * swell(i))
        for (i in 0 until n) { val s = swell(i); low += (x[i] - low) * (0.04f + 0.5f * s); x[i] = low * (0.16f + 0.84f * s) }
    }
}
