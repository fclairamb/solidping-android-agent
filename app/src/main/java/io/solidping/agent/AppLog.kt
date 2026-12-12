package io.solidping.agent

// Pure logic of the lines the app adds to the log, kept free of Android classes so that JVM unit
// tests cover it (app/src/test).

object AppLog {
    const val PREFIX = "[app] "

    fun line(text: String): String = PREFIX + text

    /**
     * Written when the agent process starts. Under Warning or Error the agent itself stays silent
     * while all is well, so the line says so: an empty log then means nothing is wrong.
     */
    fun started(level: LogLevel): String = when (level) {
        LogLevel.DEBUG, LogLevel.INFO -> "agent started (log level ${level.label})"
        LogLevel.WARN, LogLevel.ERROR ->
            "agent started (log level ${level.label}: the agent only writes warnings and errors, " +
                "the app tells you when it is connected)"
    }

    /** Written when the connection to the server comes up or drops, as seen by the health probe. */
    fun healthChange(previous: Health, next: Health): String? = when {
        next.connected && !previous.connected -> "connected to the server"
        previous.connected && next.kind == Health.Kind.NOT_CONNECTED -> "connection to the server lost, reconnecting"
        else -> null
    }
}
