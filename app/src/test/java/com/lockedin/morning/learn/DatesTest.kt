package com.lockedin.morning.learn

import com.lockedin.morning.core.Social
import com.lockedin.morning.guard.Dates
import com.lockedin.morning.guard.Together
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DatesTest {
    private val bne = ZoneId.of("Australia/Brisbane")
    private val lon = ZoneId.of("Europe/London")
    private fun date(days: Int, at: Int, last: String? = null, ok: Boolean = true, tz: ZoneId = bne) =
        Social.StudyDate(1, true, "x", "Ana", "🦊", days, at, tz.id, 1800, true, ok, meLast = last)
    // Thursday 17 December 2026
    private fun at(h: Int, m: Int, day: Int = 17, z: ZoneId = bne) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, z).toInstant()
    private val thu = 1 shl 3

    @Test fun `it is due for one hour, on its days`() {
        val d = date(thu, 19 * 60)
        assertNull(Dates.due(d, at(18, 59)))
        assertEquals(LocalDate.of(2026, 12, 17), Dates.due(d, at(19, 0)))
        assertEquals(LocalDate.of(2026, 12, 17), Dates.due(d, at(19, 59)))
        assertNull(Dates.due(d, at(20, 0)))
        assertNull(Dates.due(d, at(19, 0, 18)))
    }

    @Test fun `not due when it is done or has no yes`() {
        assertNull(Dates.due(date(127, 19 * 60, "2026-12-17"), at(19, 5)))
        assertEquals(LocalDate.of(2026, 12, 17), Dates.due(date(127, 19 * 60, "2026-12-16"), at(19, 5)))
        assertNull(Dates.due(date(127, 19 * 60, ok = false), at(19, 5)))
    }

    @Test fun `a time before midnight is still due after it`() {
        assertEquals(LocalDate.of(2026, 12, 17), Dates.due(date(thu, 23 * 60 + 40), at(0, 10, 18)))
        assertNull(Dates.due(date(1 shl 4, 23 * 60 + 40), at(0, 10, 18)))
    }

    @Test fun `a friend in another zone gets the same moment`() {
        // 07:00 on Thursday in Brisbane is 21:00 on Wednesday in London.
        assertEquals((1 shl 2) to 21 * 60, Dates.local(date(thu, 7 * 60), at(12, 0), lon))
        assertEquals((1 shl 6) to 21 * 60, Dates.local(date(1, 7 * 60), at(12, 0), lon))
        assertEquals(thu to 7 * 60, Dates.local(date(thu, 7 * 60), at(12, 0), bne))
        assertEquals(LocalDate.of(2026, 12, 17), Dates.due(date(thu, 7 * 60), at(21, 5, 16, lon)))
    }

    @Test fun `people in a group room`() {
        val r = Social.Room(1, true, "", "Maths", "👥", sec = 1200, silent = true, me = "run", them = "run", hall = true, at = 10_000L,
            people = listOf(Social.Mate("a", "Ana", "🦊", "run", 100, 5), Social.Mate("b", "Ben", "🐼", "done", 3, 900)))
        assertEquals(Together.Friend(Together.Is.RUNS, 107), Together.friend(r, r.people[0], 12_000L))
        assertEquals(Together.Friend(Together.Is.LOST, 100), Together.friend(r, r.people[0], 70_000L))
        assertEquals(Together.Friend(Together.Is.DONE, 1200), Together.friend(r, r.people[1], 70_000L))
        assertEquals(3600, Social.unpack(Social.pack(r))!!.people[0].ago)
    }

    @Test fun `the answer of the server`() {
        val l = Social.unpackDates("""[{"id": 1, "tz": "Europe/London", "rev": 2, "sec": 1200, "days": 21, "mine": true, "name": "Ana", "emoji": "x", "at_min": 700, "silent": false, "streak": 0, "me_last": null, "accepted": false, "friend_id": "f", "them_last": "2026-12-17"}]""")
        assertEquals(700, l.single().atMin)
        assertEquals(l, Social.unpackDates(Social.packDates(l)))
    }
}
