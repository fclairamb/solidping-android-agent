package io.solidping.agent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import io.solidping.agent.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var config: AgentConfig
    private val handler = Handler(Looper.getMainLooper())
    private val refresher = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        config = AgentConfig(this)

        binding.serverUrl.setText(config.serverUrl)
        binding.agentName.setText(config.agentName)
        binding.token.setText(config.enrollmentToken)

        binding.startStop.setOnClickListener { toggle() }
        binding.battery.setOnClickListener { requestBatteryExemption() }
        binding.oemHelp.setOnClickListener { openOemHelp() }
        binding.privacy.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
        }
        binding.reset.setOnClickListener {
            AgentService.stop(this)
            config.resetIdentity()
            Toast.makeText(this, R.string.reset_done, Toast.LENGTH_LONG).show()
        }

        if (BuildConfig.DEBUG) applyDebugExtras(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (BuildConfig.DEBUG) applyDebugExtras(intent)
    }

    /**
     * Debug builds only: configure and start from adb, for the end-to-end test.
     * `adb shell am start -n io.solidping.agent/.MainActivity --es serverUrl URL --es token spe_... --ez start true`
     */
    private fun applyDebugExtras(intent: Intent?) {
        val extras = intent?.extras ?: return
        extras.getString("serverUrl")?.let { config.serverUrl = it; binding.serverUrl.setText(it) }
        extras.getString("token")?.let { config.enrollmentToken = it; binding.token.setText(it) }
        extras.getString("name")?.let { config.agentName = it; binding.agentName.setText(it) }
        if (extras.getBoolean("start") && config.startable) AgentService.start(this)
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresher)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    private fun toggle() {
        if (AgentState.phase != AgentState.Phase.STOPPED) {
            AgentService.stop(this)
            return
        }
        config.serverUrl = binding.serverUrl.text.toString()
        config.agentName = binding.agentName.text.toString().ifBlank { AgentConfig.defaultName() }
        config.enrollmentToken = binding.token.text.toString()
        if (!config.startable) {
            Toast.makeText(this, R.string.missing_config, Toast.LENGTH_LONG).show()
            return
        }
        AgentService.start(this)
    }

    private fun render() {
        val state = AgentState
        val status = when (state.phase) {
            AgentState.Phase.STOPPED -> "Stopped"
            AgentState.Phase.STARTING -> "Starting…"
            AgentState.Phase.RUNNING -> if (state.connected) {
                "Connected, up " + DateUtils.formatElapsedTime((System.currentTimeMillis() - state.startedAtMillis) / 1000)
            } else {
                "Running, connecting…"
            }
            AgentState.Phase.BACKING_OFF -> "Restarting (${state.lastExit})"
        }
        val enrolled = if (config.enrolled) "enrolled" else "not enrolled"
        binding.status.text = "$status · $enrolled · ${state.restarts} restarts · SolidPing ${BuildConfig.SOLIDPING_VERSION}"
        binding.startStop.setText(if (state.phase == AgentState.Phase.STOPPED) R.string.start else R.string.stop)
        binding.tokenLayout.visibility = if (config.enrolled) View.GONE else View.VISIBLE
        binding.battery.visibility = if (batteryExempt()) View.GONE else View.VISIBLE
        binding.logs.text = state.logs()
    }

    private fun batteryExempt(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val power = getSystemService(PowerManager::class.java)
        return power.isIgnoringBatteryOptimizations(packageName)
    }

    // Opens the system list rather than asking directly: Google Play restricts the
    // REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission. The user picks the app there.
    private fun requestBatteryExemption() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        Toast.makeText(this, R.string.battery_hint, Toast.LENGTH_LONG).show()
    }

    private fun openOemHelp() {
        val vendor = Build.MANUFACTURER.lowercase().replace(' ', '-')
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/$vendor")))
    }
}

private const val PRIVACY_POLICY_URL = "https://www.solidping.io/legal/android-agent"
