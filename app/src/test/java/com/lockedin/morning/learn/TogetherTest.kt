package com.lockedin.morning.learn

import com.lockedin.morning.core.Social
import com.lockedin.morning.guard.Together
import com.lockedin.morning.guard.Together.Is
import org.junit.Assert.assertEquals
import org.junit.Test

class TogetherTest {
    private fun room(them: String, sec: Int = 100, ago: Int = 5) =
        Social.Room(1, true, "x", "Ana", "🦊", sec = 1200, silent = true, me = "run", them = them, themSec = sec, themAgo = ago, at = 10_000L)

    @Test fun `their clock goes on between two answers`() {
        assertEquals(Together.Friend(Is.RUNS, 105), Together.friend(room("run"), 10_000L))
        assertEquals(Together.Friend(Is.RUNS, 112), Together.friend(room("run"), 17_000L))
    }

    @Test fun `it never passes the full time`() = assertEquals(1200, Together.friend(room("run", sec = 1195), 30_000L).sec)

    @Test fun `a clock that is stopped stays`() = assertEquals(Together.Friend(Is.STOPPED, 100), Together.friend(room("stop"), 17_000L))

    @Test fun `no news for a while is no signal, and the time stays`() {
        assertEquals(Together.Friend(Is.LOST, 100), Together.friend(room("run"), 60_000L))
        assertEquals(Is.LOST, Together.friend(room("stop"), 60_000L).state)
    }

    @Test fun `an end stays an end`() {
        assertEquals(Together.Friend(Is.DONE, 1200), Together.friend(room("done"), 9_000_000L))
        assertEquals(Together.Friend(Is.LEFT, 100), Together.friend(room("left"), 9_000_000L))
    }

    @Test fun `a friend who did not start is not here yet, if my phone is online`() {
        assertEquals(Is.COMING, Together.friend(room("wait", 0, ago = 600), 12_000L).state)
        assertEquals(Is.LOST, Together.friend(room("wait", 0), 60_000L).state)
    }

    @Test fun `a saved room comes back, with old time`() {
        val r = Social.unpack(Social.pack(room("run")))!!
        assertEquals("Ana", r.name)
        assertEquals(Is.LOST, Together.friend(r, 20_000L).state)
        assertEquals(null, Social.unpack(""))
    }
}
