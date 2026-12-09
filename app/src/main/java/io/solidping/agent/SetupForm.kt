package io.solidping.agent

/** Which parts of the setup form the main screen shows. */
data class SetupForm(
    val token: Boolean,
    val customServerSwitch: Boolean,
    val serverUrl: Boolean,
    val customNameSwitch: Boolean,
    val agentName: Boolean,
) {
    companion object {
        /** Everything is typed before enrollment only; the fields hide behind their switches. */
        fun of(enrolled: Boolean, customServer: Boolean, customName: Boolean) = SetupForm(
            token = !enrolled,
            customServerSwitch = !enrolled,
            serverUrl = !enrolled && customServer,
            customNameSwitch = !enrolled,
            agentName = !enrolled && customName,
        )

        /** The server URL to use: the typed one with the switch on, else the default. */
        fun serverUrl(customServer: Boolean, typed: String): String =
            typed.trim().takeIf { customServer && it.isNotEmpty() } ?: AgentConfig.DEFAULT_SERVER_URL

        /** The custom agent name, or null for the device name. */
        fun agentName(customName: Boolean, typed: String): String? =
            typed.trim().takeIf { customName && it.isNotEmpty() }
    }
}
