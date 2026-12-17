package com.lockedin.morning.learn

import com.lockedin.morning.core.Push
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushTest {
    @Test fun quietOnlyAtNightWithTheScreenOff() {
        for (h in listOf(22, 23, 0, 3, 6)) { assertTrue("$h", Push.quiet(h, false)); assertFalse("$h", Push.quiet(h, true)) }
        for (h in listOf(7, 12, 21)) assertFalse("$h", Push.quiet(h, false))
    }
}
