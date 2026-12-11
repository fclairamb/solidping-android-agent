package io.solidping.agent

import android.content.Context
import android.os.Build
import java.io.File

/** What the user typed on the main and settings screens, kept in app-private preferences. */
class AgentConfig(private val context: Context) {
    private val prefs = context.getSharedPreferences("agent", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        set(value) = prefs.edit().putString(KEY_SERVER_URL, value.trim()).apply()

    /** One-shot enrollment token. Wiped once the agent has written its identity. */
    var enrollmentToken: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TOKEN, value.trim()).apply()

    var agentName: String
        get() = customAgentName ?: defaultName()
        set(value) {
            customAgentName = value
        }

    /** The name the user typed, or null to use the device name. */
    var customAgentName: String?
        get() = prefs.getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }
        set(value) {
            val name = value?.trim().orEmpty()
            prefs.edit().apply { if (name.isEmpty()) remove(KEY_NAME) else putString(KEY_NAME, name) }.apply()
        }

    /**
     * A server chosen in the settings while enrolled on another one. An identity belongs to one
     * server: it applies after "Reset identity".
     */
    var pendingServerUrl: String?
        get() = prefs.getString(KEY_PENDING_SERVER_URL, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply { if (value.isNullOrBlank()) remove(KEY_PENDING_SERVER_URL) else putString(KEY_PENDING_SERVER_URL, value) }.apply()
        }

    var logLevel: LogLevel
        get() = LogLevel.fromEnv(prefs.getString(KEY_LOG_LEVEL, null))
        set(value) = prefs.edit().putString(KEY_LOG_LEVEL, value.env).apply()

    var maxIdle: MaxIdle
        get() = MaxIdle.fromEnv(prefs.getString(KEY_MAX_IDLE, null))
        set(value) {
            prefs.edit().apply { if (value.env == null) remove(KEY_MAX_IDLE) else putString(KEY_MAX_IDLE, value.env) }.apply()
        }

    /** Whether the agent should run; read by the boot receiver. */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    /** The agent's private identity (Ed25519 + X25519). Never backed up. */
    val keysFile: File get() = File(context.filesDir, "agent-keys.json")

    val enrolled: Boolean get() = keysFile.isFile && keysFile.length() > 0

    /** True when there is enough to start: an identity, or a token to create one. */
    val startable: Boolean
        get() = serverUrl.isNotBlank() && (enrolled || enrollmentToken.isNotBlank())

    val binary: File get() = File(context.applicationInfo.nativeLibraryDir, BINARY_NAME)

    /** The environment of the agent process. See specs/done/2026/12/2026-12-08-01-android-agent-app.md. */
    fun environment(): Map<String, String> {
        val env = mutableMapOf(
            "SP_NODE_ROLE" to "agent",
            "SP_AGENT_SERVER_URL" to serverUrl,
            "SP_AGENT_KEYS_FILE" to keysFile.absolutePath,
            "SP_AGENT_NAME" to agentName,
            // A downloaded binary cannot be executed from app storage, and restarting the
            // process runs the same binary: updates come with the APK.
            "SP_AGENT_SELF_UPDATE" to "false",
            "SP_AGENT_IGNORE_VERSION_DRIFT" to "true",
            "SP_SERVER_LISTEN" to "127.0.0.1:$HEALTH_PORT",
            // Shown on the agents pages next to the agent's system (solidping spec
            // 2026-12-09-02): this app and its version, and the Android release, which the
            // binary cannot read (no /etc/os-release). Older binaries ignore them.
            "SP_AGENT_WRAPPER_NAME" to WRAPPER_NAME,
            "SP_AGENT_WRAPPER_VERSION" to BuildConfig.VERSION_NAME,
            "SP_AGENT_OS_NAME" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "SP_LOG_LEVEL" to logLevel.env,
            "HOME" to context.filesDir.absolutePath,
            "TMPDIR" to context.cacheDir.absolutePath,
        )
        // An http:// URL is the user's explicit choice of cleartext (a LAN server, a test).
        if (serverUrl.startsWith("http://", ignoreCase = true)) {
            env["SP_AGENT_ALLOW_INSECURE_SERVER"] = "true"
        }
        maxIdle.env?.let { env["SP_AGENT_MAX_IDLE"] = it }
        if (!enrolled && enrollmentToken.isNotBlank()) {
            env["SP_AGENT_ENROLLMENT_TOKEN"] = enrollmentToken
        }
        return env
    }

    /** Deletes the identity: the agent must be revoked in the dashboard and enrolled again. */
    fun resetIdentity() {
        keysFile.delete()
        pendingServerUrl?.let {
            serverUrl = it
            pendingServerUrl = null
        }
    }

    companion object {
        const val DEFAULT_SERVER_URL = "https://solidping.io"
        const val BINARY_NAME = "libsolidping.so"
        const val HEALTH_PORT = 47800
        /** The wrapper name the dashboard knows and labels "Android app". */
        const val WRAPPER_NAME = "android"
        private const val KEY_SERVER_URL = "serverUrl"
        private const val KEY_TOKEN = "enrollmentToken"
        private const val KEY_NAME = "agentName"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PENDING_SERVER_URL = "pendingServerUrl"
        private const val KEY_LOG_LEVEL = "logLevel"
        private const val KEY_MAX_IDLE = "maxIdle"

        fun defaultName(): String {
            val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            val model = Build.MODEL
            return if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
        }
    }
}
