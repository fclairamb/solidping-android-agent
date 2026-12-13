package io.solidping.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogFollowTest {
    @Test
    fun `short content is always at the bottom`() {
        assertTrue(LogFollow.atBottom(scrollY = 0, viewportHeight = 500, contentHeight = 300))
    }

    @Test
    fun `scrolled to the end, or within the slack, is at the bottom`() {
        assertTrue(LogFollow.atBottom(scrollY = 1500, viewportHeight = 500, contentHeight = 2000))
        assertTrue(LogFollow.atBottom(scrollY = 1460, viewportHeight = 500, contentHeight = 2000))
    }

    @Test
    fun `scrolled up to read is not at the bottom`() {
        assertFalse(LogFollow.atBottom(scrollY = 0, viewportHeight = 500, contentHeight = 2000))
        assertFalse(LogFollow.atBottom(scrollY = 1400, viewportHeight = 500, contentHeight = 2000))
    }
}
