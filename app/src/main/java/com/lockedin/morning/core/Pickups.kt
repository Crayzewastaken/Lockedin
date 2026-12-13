package com.lockedin.morning.core

import com.lockedin.morning.App

/** How many times you unlock your phone each day. Kept for 30 days. */
object Pickups {
    private val sp get() = App.settings.sp
    private fun key(day: String) = "pickups_$day"

    fun today(): Int = on(Time.today())
    fun on(day: String): Int = sp.getInt(key(day), 0)

    fun add() {
        val day = Time.today()
        val e = sp.edit().putInt(key(day), on(day) + 1)
        if (sp.getString("pickupsPruned", "") != day) {
            val cutoff = Time.daysAgo(30)
            sp.all.keys.filter { it.startsWith("pickups_2") && it.removePrefix("pickups_") < cutoff }.forEach { e.remove(it) }
            e.putString("pickupsPruned", day)
        }
        e.apply()
    }

    /** Totals for the [n] days ending [daysAgo] days back (0 = through today). */
    fun total(n: Int, daysAgo: Int = 0): Int = (daysAgo until daysAgo + n).sumOf { on(Time.daysAgo(it.toLong())) }
}
