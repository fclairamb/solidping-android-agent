package io.solidping.agent

// Pure logic of the settings screen (server, name, log level, max idle delay), kept free of
// Android classes so that JVM unit tests cover it (app/src/test).

/** The agent's log level, passed as SP_LOG_LEVEL. */
enum class LogLevel(val env: String, val label: String) {
    DEBUG("debug", "Debug"),
    INFO("info", "Info"),
    WARN("warn", "Warning"),
    ERROR("error", "Error");

    companion object {
        val DEFAULT = INFO

        fun fromEnv(value: String?): LogLevel = entries.firstOrNull { it.env == value } ?: DEFAULT
    }
}

/**
 * The longest silence the agent asks for on its websocket, passed as SP_AGENT_MAX_IDLE
 * (solidping PR 1355). [env] null keeps the server's default cadence. Binaries that predate the
 * variable ignore it. There is no "auto" choice: the agent refuses it ("invalid
 * SP_AGENT_MAX_IDLE") and would never start; a stored "auto" reads back as [DEFAULT].
 */
enum class MaxIdle(val env: String?, val label: String, val seconds: Int) {
    DEFAULT(null, "Server default", 0),
    ONE_MINUTE("1m", "1 min", 60),
    TWO_MINUTES("2m", "2 min", 120),
    FOUR_MINUTES("4m", "4 min", 240),
    TEN_MINUTES("10m", "10 min", 600),
    THIRTY_MINUTES("30m", "30 min", 1800);

    companion object {
        fun fromEnv(value: String?): MaxIdle = entries.firstOrNull { it.env == value } ?: DEFAULT
    }
}

object AgentSettings {
    /** The toolbar title: both versions, so a screenshot says what runs. */
    fun title(solidpingVersion: String, appVersion: String): String =
        "SolidPing Agent v$solidpingVersion / Android v$appVersion"

    /** The server URL to save: the typed one, or the default when the field is left empty. */
    fun serverUrl(typed: String): String =
        typed.trim().trimEnd('/').ifEmpty { AgentConfig.DEFAULT_SERVER_URL }

    /** The custom agent name, or null for the device name. */
    fun agentName(typed: String): String? = typed.trim().ifEmpty { null }

    /** How long the dashboard waits before it calls an agent with this window offline. */
    fun offlineAfterSeconds(maxIdle: MaxIdle): Int = maxOf(300, 5 * maxIdle.seconds)

    /** "45 s", "2 min", "2.5 min" (for the help texts). */
    fun formatSeconds(seconds: Int): String = when {
        seconds < 60 -> "$seconds s"
        seconds % 60 == 0 -> "${seconds / 60} min"
        else -> "${seconds / 60}.${seconds % 60 * 10 / 60} min"
    }

    /** What a save changes, compared with the saved state. */
    data class Change(
        /** The server to use now (unchanged when the agent is enrolled elsewhere). */
        val serverUrl: String,
        /** A server kept for after "Reset identity": an identity belongs to one server. */
        val pendingServerUrl: String?,
        /** Whether a running agent must restart to pick the new environment up. */
        val restart: Boolean,
    )

    fun change(
        enrolled: Boolean,
        savedServer: String,
        savedName: String?,
        savedLevel: LogLevel,
        savedIdle: MaxIdle,
        server: String,
        name: String?,
        level: LogLevel,
        idle: MaxIdle,
    ): Change {
        val serverChanged = server != savedServer
        val pending = if (enrolled && serverChanged) server else null
        val effectiveServer = if (pending != null) savedServer else server
        val restart = name != savedName || level != savedLevel || idle != savedIdle ||
            (serverChanged && pending == null)
        return Change(effectiveServer, pending, restart)
    }
}
