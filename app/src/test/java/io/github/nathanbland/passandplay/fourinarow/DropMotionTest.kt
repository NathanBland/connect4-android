package io.github.nathanbland.passandplay.fourinarow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DropMotionTest {
    @Test fun `starts at full height, lands, and comes to rest`() {
        for (d in 1..ROWS) {
            assertEquals(d.toFloat(), DropMotion.height(d, 0f), 0f)
            assertEquals(0f, DropMotion.height(d, DropMotion.landMillis(d).toFloat()), 0.05f)
            assertEquals(0f, DropMotion.height(d, DropMotion.totalMillis(d) + 1f), 0.01f)
        }
    }

    @Test fun `never sinks through the floor or bounces high`() {
        for (d in 1..ROWS) for (t in 0..1000) {
            val h = DropMotion.height(d, t.toFloat())
            assertTrue("d=$d t=$t h=$h", h >= 0f && h <= d)
            if (t > DropMotion.landMillis(d) + 1) assertTrue(h < d * 0.1f)
        }
    }

    @Test fun `longer falls take longer but stay quick`() {
        val times = (1..ROWS).map(DropMotion::landMillis)
        assertEquals(times.sorted(), times)
        assertTrue(DropMotion.totalMillis(ROWS) < 700)
    }
}
