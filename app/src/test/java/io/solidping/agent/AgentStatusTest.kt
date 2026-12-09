package io.solidping.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentStatusTest {
    private fun headline(
        phase: AgentState.Phase,
        health: Health = Health(),
        lastExit: String? = null,
        now: Long = 0,
        withDuration: Boolean = false,
    ) = AgentStatus.headline(phase, health, lastExit, now, { "t$it" }, withDuration)

    @Test
    fun `every phase has its own text`() {
        assertEquals("Stopped", headline(AgentState.Phase.STOPPED))
        assertEquals("Starting…", headline(AgentState.Phase.STARTING))
        assertEquals("Connecting…", headline(AgentState.Phase.RUNNING))
        assertEquals("Connecting…", headline(AgentState.Phase.RUNNING, Health(Health.Kind.NOT_CONNECTED)))
        assertEquals("Restarting after exit code 2", headline(AgentState.Phase.BACKING_OFF, lastExit = "exit code 2"))
        assertEquals("Restarting…", headline(AgentState.Phase.BACKING_OFF))
    }

    @Test
    fun `connected shows since when, and for how long on the main screen`() {
        val health = Health(Health.Kind.CONNECTED, connectedSinceMillis = 1000)
        assertEquals("Connected since t1000", headline(AgentState.Phase.RUNNING, health, now = 1000 + 125_000))
        assertEquals(
            "Connected since t1000 (2m 05s)",
            headline(AgentState.Phase.RUNNING, health, now = 1000 + 125_000, withDuration = true),
        )
    }

    @Test
    fun `a connection that stays up keeps its start time`() {
        val first = Health().next(ProbeResult.Connected, nowMillis = 10)
        val second = first.next(ProbeResult.Connected, nowMillis = 20)
        assertEquals(10L, second.connectedSinceMillis)
        val again = second.next(ProbeResult.NotConnected, 30).next(ProbeResult.Connected, 40)
        assertEquals(40L, again.connectedSinceMillis)
    }

    @Test
    fun `a probe failure is logged once, and its end too`() {
        val failed = Health().next(ProbeResult.Failed("boom"), 1)
        assertEquals("health probe failed: boom", failed.logLineFrom(Health()))
        val stillFailed = failed.next(ProbeResult.Failed("boom"), 2)
        assertNull(stillFailed.logLineFrom(failed))
        val other = failed.next(ProbeResult.Failed("other"), 3)
        assertEquals("health probe failed: other", other.logLineFrom(failed))
        val ok = other.next(ProbeResult.Connected, 4)
        assertEquals("health probe answers again", ok.logLineFrom(other))
        assertNull(ok.next(ProbeResult.NotConnected, 5).logLineFrom(ok))
    }

    @Test
    fun `probe codes`() {
        assertEquals(ProbeResult.Connected, ProbeResult.fromCode(200))
        assertEquals(ProbeResult.NotConnected, ProbeResult.fromCode(503))
        assertEquals(ProbeResult.Failed("HTTP 500"), ProbeResult.fromCode(500))
    }

    @Test
    fun `details put one fact per line`() {
        val enrolled = AgentStatus.details(true, "https://solidping.io", "Pixel 8", 0, "0.66.0")
        assertEquals(listOf("Server: https://solidping.io", "Name: Pixel 8", "SolidPing 0.66.0"), enrolled)
        enrolled.forEach { assertFalse(it.contains("·")) }

        val notEnrolled = AgentStatus.details(false, "https://solidping.io", "Pixel 8", 3, "0.66.0")
        assertEquals(listOf("Not enrolled", "3 restarts", "SolidPing 0.66.0"), notEnrolled)
        assertTrue(AgentStatus.details(true, "u", "n", 1, "v").contains("1 restart"))
    }

    @Test
    fun `durations`() {
        assertEquals("0s", AgentStatus.formatDuration(-5))
        assertEquals("45s", AgentStatus.formatDuration(45))
        assertEquals("12m 03s", AgentStatus.formatDuration(723))
        assertEquals("3h 05m", AgentStatus.formatDuration(3 * 3600 + 5 * 60 + 9))
        assertEquals("2d 4h", AgentStatus.formatDuration(2 * 86400 + 4 * 3600 + 59))
    }
}
