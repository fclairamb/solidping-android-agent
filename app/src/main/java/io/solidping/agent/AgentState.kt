package io.solidping.agent

import java.util.ArrayDeque

/** Process-wide status shared by the service (writer) and the activity (reader). */
object AgentState {
    enum class Phase { STOPPED, STARTING, RUNNING, BACKING_OFF }

    @Volatile var phase: Phase = Phase.STOPPED
    /** What the agent's loopback health endpoint last answered: connected to the server or not. */
    @Volatile var health: Health = Health()
    @Volatile var restarts: Int = 0
    @Volatile var startedAtMillis: Long = 0
    @Volatile var lastExit: String? = null

    private const val MAX_LINES = 200
    private val lines = ArrayDeque<String>(MAX_LINES)

    fun log(line: String) {
        synchronized(lines) {
            if (lines.size == MAX_LINES) lines.removeFirst()
            lines.addLast(line)
        }
    }

    fun logs(): String = synchronized(lines) { lines.joinToString("\n") }
}
