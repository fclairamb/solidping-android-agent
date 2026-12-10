package io.solidping.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ShakeDetectorTest {
    private val rest = floatArrayOf(0f, 0f, 9.81f)
    private val jolt = floatArrayOf(20f, 5f, 15f)

    private fun ShakeDetector.feed(sample: FloatArray, t: Long) = onSample(sample[0], sample[1], sample[2], t)

    /** Shakes reported while alternating jolt and rest every [stepMillis], [count] jolts from [start]. */
    private fun ShakeDetector.shake(start: Long, count: Int, stepMillis: Long = 100): Int {
        var shakes = 0
        for (i in 0 until count) {
            if (feed(jolt, start + i * 2 * stepMillis)) shakes++
            feed(rest, start + i * 2 * stepMillis + stepMillis)
        }
        return shakes
    }

    @Test
    fun `three jolts within a second make one shake`() {
        assertEquals(1, ShakeDetector().shake(0, 3))
    }

    @Test
    fun `a phone at rest or one bump is not a shake`() {
        val d = ShakeDetector()
        for (t in 0L..2000L step 20) assertFalse(d.feed(rest, t))
        assertEquals(0, d.shake(3000, 1))
    }

    @Test
    fun `a jolt held over several samples counts once`() {
        val d = ShakeDetector()
        for (t in 0L..500L step 20) assertFalse(d.feed(jolt, t))
    }

    @Test
    fun `jolts spread over more than a second do not add up`() {
        assertEquals(0, ShakeDetector().shake(0, 3, stepMillis = 300))
    }

    @Test
    fun `a second shake within two seconds is ignored`() {
        val d = ShakeDetector()
        assertEquals(1, d.shake(0, 3))
        assertEquals(0, d.shake(700, 3))
        assertEquals(1, d.shake(3000, 3))
    }
}
