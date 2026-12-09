package io.solidping.agent

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI
import java.util.Locale

// Pure logic of the status shown to the user, kept free of Android classes so that JVM unit
// tests cover it (app/src/test).

/** What one call to the agent's loopback health endpoint answered. */
sealed class ProbeResult {
    /** 200: the agent's websocket to the server is up. */
    object Connected : ProbeResult()

    /** 503: the agent runs but is not connected to the server (yet). */
    object NotConnected : ProbeResult()

    /** Anything else: an exception, a refused connection, an unexpected HTTP code. */
    data class Failed(val reason: String) : ProbeResult()

    companion object {
        fun fromCode(code: Int): ProbeResult = when (code) {
            HttpURLConnection.HTTP_OK -> Connected
            HttpURLConnection.HTTP_UNAVAILABLE -> NotConnected
            else -> Failed("HTTP $code")
        }

        fun fromException(e: Throwable): ProbeResult =
            Failed(e.message?.let { "${e.javaClass.simpleName}: $it" } ?: e.javaClass.simpleName)
    }
}

/** Calls the agent's health endpoint (`/api/mgmt/health`) and classifies the answer. */
class HealthProbe(private val url: String, private val timeoutMillis: Int = 2000) {
    fun probe(): ProbeResult = try {
        // Loopback never goes through a proxy, whatever the network settings say.
        val conn = URI(url).toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
        conn.connectTimeout = timeoutMillis
        conn.readTimeout = timeoutMillis
        try {
            ProbeResult.fromCode(conn.responseCode)
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        ProbeResult.fromException(e)
    }

    companion object {
        fun loopback(port: Int) = HealthProbe("http://127.0.0.1:$port/api/mgmt/health")
    }
}

/** The connection to the server as seen through the health endpoint. */
data class Health(
    val kind: Kind = Kind.UNKNOWN,
    /** When the connection came up; 0 unless [kind] is [Kind.CONNECTED]. */
    val connectedSinceMillis: Long = 0,
    /** Why the last probe failed; null unless [kind] is [Kind.PROBE_FAILED]. */
    val failure: String? = null,
) {
    enum class Kind { UNKNOWN, CONNECTED, NOT_CONNECTED, PROBE_FAILED }

    val connected: Boolean get() = kind == Kind.CONNECTED

    /** The health after [result]. A connection that stays up keeps its start time. */
    fun next(result: ProbeResult, nowMillis: Long): Health = when (result) {
        ProbeResult.Connected -> if (connected) this else Health(Kind.CONNECTED, connectedSinceMillis = nowMillis)
        ProbeResult.NotConnected -> Health(Kind.NOT_CONNECTED)
        is ProbeResult.Failed -> Health(Kind.PROBE_FAILED, failure = result.reason)
    }

    /** The line to add to the app's log on the way from [previous] to this, if any. */
    fun logLineFrom(previous: Health): String? = when {
        failure != null && failure != previous.failure -> "health probe failed: $failure"
        kind != previous.kind && previous.kind == Kind.PROBE_FAILED -> "health probe answers again"
        else -> null
    }
}

object AgentStatus {
    /**
     * The one-line state shown in the notification and as the title of the main screen.
     * [formatTime] renders a wall-clock time. [withDuration] adds the time connected, left out
     * of the notification, which is not refreshed every second.
     */
    fun headline(
        phase: AgentState.Phase,
        health: Health,
        lastExit: String?,
        nowMillis: Long,
        formatTime: (Long) -> String,
        withDuration: Boolean,
    ): String = when (phase) {
        AgentState.Phase.STOPPED -> "Stopped"
        AgentState.Phase.STARTING -> "Starting…"
        AgentState.Phase.RUNNING -> when (health.kind) {
            Health.Kind.CONNECTED -> {
                val since = "Connected since ${formatTime(health.connectedSinceMillis)}"
                if (withDuration) {
                    "$since (${formatDuration((nowMillis - health.connectedSinceMillis) / 1000)})"
                } else {
                    since
                }
            }
            Health.Kind.PROBE_FAILED -> "Running, status unknown (see logs)"
            Health.Kind.UNKNOWN, Health.Kind.NOT_CONNECTED -> "Connecting…"
        }
        AgentState.Phase.BACKING_OFF -> if (lastExit != null) "Restarting after $lastExit" else "Restarting…"
    }

    /** Detail lines under the headline, one fact per line so a narrow screen never cuts one. */
    fun details(
        enrolled: Boolean,
        serverUrl: String,
        agentName: String,
        restarts: Int,
        solidpingVersion: String,
    ): List<String> = buildList {
        if (enrolled) {
            add("Server: $serverUrl")
            add("Name: $agentName")
        } else {
            add("Not enrolled")
        }
        if (restarts > 0) add(if (restarts == 1) "1 restart" else "$restarts restarts")
        add("SolidPing $solidpingVersion")
    }

    /** "45s", "12m 03s", "3h 05m", "2d 4h". */
    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return when {
            s < 60 -> "${s}s"
            s < 3600 -> String.format(Locale.ROOT, "%dm %02ds", s / 60, s % 60)
            s < 86400 -> String.format(Locale.ROOT, "%dh %02dm", s / 3600, s % 3600 / 60)
            else -> String.format(Locale.ROOT, "%dd %dh", s / 86400, s % 86400 / 3600)
        }
    }
}
