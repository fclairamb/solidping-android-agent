package io.solidping.agent

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * The probe against a real HTTP server on loopback, then through to the status text: the bug of
 * 2026-12-08 was a status stuck on "Connecting…" while the health endpoint answered 200.
 */
class HealthProbeTest {
    private var server: ServerSocket? = null

    @After
    fun tearDown() {
        server?.close()
    }

    /**
     * A health endpoint answering [code], like the agent's `/api/mgmt/health`. A plain socket
     * server: unit tests compile against android.jar, which has no `com.sun.net.httpserver`.
     */
    private fun healthEndpoint(code: Int): HealthProbe {
        val s = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        server = s
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val socket = try { s.accept() } catch (_: Exception) { break }
                socket.use {
                    val reader = it.getInputStream().bufferedReader()
                    // The request line and headers, up to the blank line.
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val body = """{"status":"ok"}"""
                    val response = "HTTP/1.1 $code Status\r\n" +
                        "Content-Type: application/json\r\n" +
                        "Content-Length: ${body.length}\r\n" +
                        "Connection: close\r\n\r\n" + body
                    it.getOutputStream().apply {
                        write(response.toByteArray())
                        flush()
                    }
                }
            }
        }
        return HealthProbe.loopback(s.localPort)
    }

    private fun headline(health: Health) = AgentStatus.headline(
        phase = AgentState.Phase.RUNNING,
        health = health,
        lastExit = null,
        nowMillis = 1_000_000,
        formatTime = { "12:00" },
        withDuration = false,
    )

    @Test
    fun `200 shows connected, not connecting`() {
        val result = healthEndpoint(200).probe()
        assertEquals(ProbeResult.Connected, result)

        val health = Health().next(result, nowMillis = 1_000_000)
        val status = headline(health)
        assertFalse("status says connecting while health answers 200: $status", status.contains("onnecting"))
        assertEquals("Connected since 12:00", status)
    }

    @Test
    fun `503 shows connecting`() {
        val result = healthEndpoint(503).probe()
        assertEquals(ProbeResult.NotConnected, result)
        assertEquals("Connecting…", headline(Health().next(result, nowMillis = 1_000_000)))
    }

    @Test
    fun `unexpected code is a probe failure`() {
        val result = healthEndpoint(404).probe()
        assertEquals(ProbeResult.Failed("HTTP 404"), result)
    }

    @Test
    fun `refused connection is logged, not shown as connecting`() {
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val result = HealthProbe.loopback(port).probe()
        assertTrue("expected a failure, got $result", result is ProbeResult.Failed)

        val previous = Health()
        val health = previous.next(result, nowMillis = 1_000_000)
        assertEquals(Health.Kind.PROBE_FAILED, health.kind)
        assertFalse(headline(health).contains("onnecting"))
        val line = health.logLineFrom(previous)
        assertNotNull(line)
        assertTrue(line!!.startsWith("health probe failed: "))
    }
}
