package io.solidping.agent

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Shake-to-report, with the same thresholds as the dashboard (solidping
 * web/dash0/src/components/feedback/shake.ts): three strong jolts within a second open the bug
 * report. A single bump (the phone put down on a table) is one jolt and does not count.
 * Fed with accelerometer samples, gravity included (m/s²).
 */
class ShakeDetector {
    private val jolts = ArrayDeque<Long>()
    private var above = false
    private var lastShake = Long.MIN_VALUE / 2

    /** True once per shake. */
    fun onSample(x: Float, y: Float, z: Float, nowMillis: Long): Boolean {
        val magnitude = abs(sqrt((x * x + y * y + z * z).toDouble()) - GRAVITY)
        val isAbove = magnitude > JOLT_THRESHOLD
        val rising = isAbove && !above
        above = isAbove
        if (!rising) return false

        while (jolts.isNotEmpty() && nowMillis - jolts.first() >= JOLT_WINDOW_MILLIS) jolts.removeFirst()
        jolts.addLast(nowMillis)
        if (jolts.size < JOLTS_PER_SHAKE || nowMillis - lastShake < DEBOUNCE_MILLIS) return false

        jolts.clear()
        lastShake = nowMillis
        return true
    }

    companion object {
        private const val GRAVITY = 9.81
        private const val JOLT_THRESHOLD = 15.0
        private const val JOLTS_PER_SHAKE = 3
        private const val JOLT_WINDOW_MILLIS = 1000L
        private const val DEBOUNCE_MILLIS = 2000L
    }
}
