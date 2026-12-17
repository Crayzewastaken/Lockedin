package com.lockedin.morning.guard

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Timetable
import org.json.JSONArray
import org.json.JSONObject

/**
 * A recurring focus block, for example "Study, Mon–Thu, 7–9pm" or "Bedtime, 11pm–7am".
 * While one is on, distracting apps and sites are blocked, the same as a focus session.
 * [days]: bit 0 = Monday … bit 6 = Sunday. The range can run past midnight.
 */
data class FocusSchedule(
    val id: String,
    val name: String,
    val startMin: Int,
    val endMin: Int,
    val days: Int,
    val on: Boolean = true,
)

object Schedules {
    val PRESETS = listOf(
        FocusSchedule("", "Study", 19 * 60, 21 * 60, 0b0001111),
        FocusSchedule("", "Bedtime", 23 * 60, 7 * 60, 0b1111111),
        FocusSchedule("", "Morning", 6 * 60, 8 * 60, 0b0011111),
    )

    fun all(): List<FocusSchedule> = try {
        val a = JSONArray(App.settings.focusSchedules)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            FocusSchedule(o.optString("id"), o.optString("name", "Focus"), o.optInt("start"), o.optInt("end"), o.optInt("days", 0x7F), o.optBoolean("on", true))
        }
    } catch (_: Exception) { emptyList() }

    fun save(list: List<FocusSchedule>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("start", it.startMin).put("end", it.endMin).put("days", it.days).put("on", it.on)) }
        App.settings.focusSchedules = a.toString()
    }

    fun upsert(f: FocusSchedule) {
        val list = all().toMutableList()
        val withId = if (f.id.isEmpty()) f.copy(id = System.currentTimeMillis().toString(36)) else f
        val i = list.indexOfFirst { it.id == withId.id }
        if (i >= 0) list[i] = withId else list.add(withId)
        save(list)
    }

    fun delete(id: String) = save(all().filterNot { it.id == id })

    /** The schedule or the class that is on right now, if any. */
    fun activeNow(): FocusSchedule? = (all() + Timetable.schedules()).firstOrNull { it.on && inRange(it.startMin, it.endMin, it.days) }

    /** A schedule that starts in 1..[within] minutes today, and how many minutes until it starts. */
    fun startingSoon(within: Int = 15): Pair<FocusSchedule, Int>? {
        val m = Time.minuteOfDay()
        val dow = Time.todayDate().dayOfWeek.value - 1
        return (all() + Timetable.schedules()).filter { it.on && (it.days and (1 shl dow)) != 0 }
            .map { it to (it.startMin - m) }.firstOrNull { it.second in 1..within }
    }

    /** When the active schedule ends, as a timestamp. */
    fun endsAt(f: FocusSchedule): Long {
        val now = java.time.ZonedDateTime.now(Time.zone())
        var end = now.withHour(f.endMin / 60 % 24).withMinute(f.endMin % 60).withSecond(0).withNano(0)
        if (!end.isAfter(now)) end = end.plusDays(1)
        return end.toInstant().toEpochMilli()
    }

    /** True if now is inside [start, end) on one of [mask]'s days. Handles ranges past midnight. */
    fun inRange(start: Int, end: Int, mask: Int): Boolean {
        if (start == end) return false
        val m = Time.minuteOfDay()
        val dow = Time.todayDate().dayOfWeek.value - 1 // Monday = 0
        fun on(d: Int) = (mask and (1 shl ((d + 7) % 7))) != 0
        return if (start < end) m in start until end && on(dow)
        else (m >= start && on(dow)) || (m < end && on(dow - 1))
    }

    fun daysLabel(mask: Int): String = when (mask and 0x7F) {
        0x7F -> "Every day"
        0x1F -> "Mon–Fri"
        0x60 -> "Weekends"
        0 -> "No days"
        else -> (0..6).filter { (mask and (1 shl it)) != 0 }.joinToString(" ") { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[it] }
    }
}
