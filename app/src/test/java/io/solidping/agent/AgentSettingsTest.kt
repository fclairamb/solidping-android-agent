package io.solidping.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSettingsTest {
    @Test
    fun `title carries both versions`() {
        assertEquals("SolidPing Agent v0.67.0 / Android v0.4.0", AgentSettings.title("0.67.0", "0.4.0"))
    }

    @Test
    fun `empty fields mean the defaults`() {
        assertEquals("https://solidping.io", AgentSettings.serverUrl("  "))
        assertEquals("https://acme.example", AgentSettings.serverUrl(" https://acme.example/ "))
        assertNull(AgentSettings.agentName(""))
        assertEquals("Office phone", AgentSettings.agentName(" Office phone "))
    }

    @Test
    fun `env values round-trip and unknown ones fall back`() {
        for (level in LogLevel.entries) assertEquals(level, LogLevel.fromEnv(level.env))
        assertEquals(LogLevel.INFO, LogLevel.fromEnv(null))
        assertEquals(LogLevel.INFO, LogLevel.fromEnv("verbose"))
        for (idle in MaxIdle.entries) assertEquals(idle, MaxIdle.fromEnv(idle.env))
        assertEquals(MaxIdle.DEFAULT, MaxIdle.fromEnv("7m"))
    }

    @Test
    fun `offline delay is five windows, at least five minutes`() {
        assertEquals(300, AgentSettings.offlineAfterSeconds(MaxIdle.DEFAULT))
        assertEquals(300, AgentSettings.offlineAfterSeconds(MaxIdle.ONE_MINUTE))
        assertEquals(1200, AgentSettings.offlineAfterSeconds(MaxIdle.FOUR_MINUTES))
        assertEquals(9000, AgentSettings.offlineAfterSeconds(MaxIdle.THIRTY_MINUTES))
        assertEquals("20 min", AgentSettings.formatSeconds(1200))
        assertEquals("2.5 min", AgentSettings.formatSeconds(150))
        assertEquals("45 s", AgentSettings.formatSeconds(45))
    }

    private fun change(
        enrolled: Boolean,
        server: String = S,
        name: String? = null,
        level: LogLevel = LogLevel.INFO,
        idle: MaxIdle = MaxIdle.DEFAULT,
    ) = AgentSettings.change(enrolled, S, null, LogLevel.INFO, MaxIdle.DEFAULT, server, name, level, idle)

    @Test
    fun `nothing changed, nothing to restart`() {
        assertEquals(AgentSettings.Change(S, null, false), change(enrolled = true))
    }

    @Test
    fun `an enrolled agent keeps its server until reset`() {
        val c = change(enrolled = true, server = "https://acme.example")
        assertEquals(S, c.serverUrl)
        assertEquals("https://acme.example", c.pendingServerUrl)
        assertFalse(c.restart)
    }

    @Test
    fun `before enrollment the server applies at once`() {
        val c = change(enrolled = false, server = "https://acme.example")
        assertEquals("https://acme.example", c.serverUrl)
        assertNull(c.pendingServerUrl)
    }

    @Test
    fun `name, level and idle changes restart the agent`() {
        assertTrue(change(enrolled = true, name = "Office phone").restart)
        assertTrue(change(enrolled = true, level = LogLevel.DEBUG).restart)
        assertTrue(change(enrolled = true, idle = MaxIdle.FOUR_MINUTES).restart)
    }

    private companion object {
        const val S = "https://solidping.io"
    }
}
