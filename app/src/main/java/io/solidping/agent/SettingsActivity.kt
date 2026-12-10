package io.solidping.agent

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import io.solidping.agent.databinding.ActivitySettingsBinding

/** Server, agent name, log level and max idle delay: the agent's environment, behind the menu. */
class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var config: AgentConfig
    private var level = LogLevel.DEFAULT
    private var idle = MaxIdle.DEFAULT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        config = AgentConfig(this)

        level = config.logLevel
        idle = config.maxIdle
        if (savedInstanceState == null) {
            binding.serverUrl.setText(config.pendingServerUrl ?: config.serverUrl)
            binding.agentName.setText(config.customAgentName.orEmpty())
        }
        val device = AgentConfig.defaultName()
        binding.agentNameLayout.placeholderText = device
        binding.agentNameLayout.helperText = getString(R.string.agent_name_hint, device)

        binding.logLevel.setSimpleItems(LogLevel.entries.map { it.label }.toTypedArray())
        binding.logLevel.setText(level.label, false)
        binding.logLevel.setOnItemClickListener { _, _, position, _ -> level = LogLevel.entries[position] }

        binding.maxIdle.setSimpleItems(MaxIdle.entries.map { it.label }.toTypedArray())
        binding.maxIdle.setText(idle.label, false)
        binding.maxIdle.setOnItemClickListener { _, _, position, _ ->
            idle = MaxIdle.entries[position]
            renderIdleHelp()
        }
        renderIdleHelp()

        val pending = config.pendingServerUrl
        binding.enrolledNote.text = when {
            !config.enrolled -> ""
            pending != null -> getString(R.string.enrolled_note, config.serverUrl) + " " +
                getString(R.string.pending_server_note, pending)
            else -> getString(R.string.enrolled_note, config.serverUrl)
        }
        binding.save.setOnClickListener { save() }
    }

    private fun renderIdleHelp() {
        val what = when (idle) {
            MaxIdle.DEFAULT -> getString(R.string.max_idle_default_hint)
            MaxIdle.AUTO -> getString(R.string.max_idle_auto_hint)
            else -> getString(
                R.string.max_idle_fixed_hint,
                AgentSettings.formatSeconds(AgentSettings.offlineAfterSeconds(idle)),
            )
        }
        binding.maxIdleLayout.helperText = what + " " + getString(R.string.max_idle_suffix)
    }

    private fun save() {
        val change = AgentSettings.change(
            enrolled = config.enrolled,
            savedServer = config.serverUrl,
            savedName = config.customAgentName,
            savedLevel = config.logLevel,
            savedIdle = config.maxIdle,
            server = AgentSettings.serverUrl(binding.serverUrl.text.toString()),
            name = AgentSettings.agentName(binding.agentName.text.toString()),
            level = level,
            idle = idle,
        )
        config.serverUrl = change.serverUrl
        config.pendingServerUrl = change.pendingServerUrl
        config.customAgentName = AgentSettings.agentName(binding.agentName.text.toString())
        config.logLevel = level
        config.maxIdle = idle

        val running = AgentState.phase != AgentState.Phase.STOPPED
        val message = when {
            change.pendingServerUrl != null -> R.string.settings_saved_pending
            change.restart && running -> R.string.settings_saved_restart
            else -> R.string.settings_saved
        }
        if (change.restart) AgentService.restart(this)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
