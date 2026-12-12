package io.solidping.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLogTest {
    @Test
    fun `app lines are marked`() {
        assertEquals("[app] agent stopped", AppLog.line("agent stopped"))
    }

    @Test
    fun `a quiet log level says why the log stays empty`() {
        assertEquals("agent started (log level Info)", AppLog.started(LogLevel.INFO))
        assertTrue(AppLog.started(LogLevel.WARN).contains("only writes warnings and errors"))
        assertTrue(AppLog.started(LogLevel.ERROR).contains("only writes warnings and errors"))
    }

    @Test
    fun `connection changes are written, probe noise is not`() {
        val unknown = Health()
        val up = Health(Health.Kind.CONNECTED, connectedSinceMillis = 1)
        val down = Health(Health.Kind.NOT_CONNECTED)
        val failed = Health(Health.Kind.PROBE_FAILED, failure = "refused")
        assertEquals("connected to the server", AppLog.healthChange(unknown, up))
        assertEquals("connected to the server", AppLog.healthChange(down, up))
        assertEquals("connection to the server lost, reconnecting", AppLog.healthChange(up, down))
        assertNull(AppLog.healthChange(unknown, down))
        assertNull(AppLog.healthChange(up, failed))
    }

    @Test
    fun `a stored auto idle reads back as the server default`() {
        assertEquals(MaxIdle.DEFAULT, MaxIdle.fromEnv("auto"))
    }
}
