package io.solidping.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BugReportTest {
    @Test
    fun `the server API only when the server offers it`() {
        assertEquals(BugReportRoute.SERVER, BugReport.route(true))
        assertEquals(BugReportRoute.EMAIL, BugReport.route(false))
        // Unknown (old server, no network): email still works.
        assertEquals(BugReportRoute.EMAIL, BugReport.route(null))
    }

    @Test
    fun `last log lines`() {
        val logs = (1..300).joinToString("\n") { "line $it" }
        val lines = BugReport.lastLines(logs)
        assertEquals(200, lines.size)
        assertEquals("line 101", lines.first())
        assertEquals(emptyList<String>(), BugReport.lastLines(""))
    }

    @Test
    fun `context is the dashboard's shape and escapes the log`() {
        val json = BugReport.contextJson("0.4.0", "0.67.1", "14", 34, "Google Pixel 8", "en-US", listOf("a \"quoted\" \\ line", "tab\there"))
        assertEquals(
            "{\"userAgent\":\"SolidPing Agent Android 0.4.0 (agent 0.67.1; Google Pixel 8)\"," +
                "\"platform\":\"Android 14 (API 34)\",\"language\":\"en-US\",\"build\":\"0.4.0\"," +
                "\"recentErrors\":[\"a \\\"quoted\\\" \\\\ line\",\"tab\\there\"]}",
            json,
        )
        assertTrue(!BugReport.contextJson("v", "s", "r", 1, "d", "l", emptyList()).contains("recentErrors"))
    }

    @Test
    fun `control characters are escaped`() {
        assertEquals("\"a\\u0001b\\nc\"", BugReport.quote("a\u0001b\nc"))
    }

    @Test
    fun `email body`() {
        val body = BugReport.emailBody("  ", "0.4.0", "0.67.1", "14", 34, "Google Pixel 8", "https://solidping.io")
        assertTrue(body.startsWith("(no comment)\n\n--\n"))
        assertTrue(body.contains("Server: https://solidping.io"))
    }
}
