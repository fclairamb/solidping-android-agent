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
import android.text.format.DateFormat
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.solidping.agent.databinding.ActivityMainBinding
import java.util.Date

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var config: AgentConfig
    private val handler = Handler(Looper.getMainLooper())
    /** The enrollment state the options menu was built for. */
    private var menuEnrolled: Boolean? = null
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
        setSupportActionBar(binding.toolbar)
        config = AgentConfig(this)

        fillSetupForm()
        binding.customServer.setOnCheckedChangeListener { _, _ -> render() }
        binding.customName.setOnCheckedChangeListener { _, _ -> render() }

        binding.startStop.setOnClickListener { toggle() }
        binding.battery.setOnClickListener { requestBatteryExemption() }

        if (BuildConfig.DEBUG) applyDebugExtras(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    /** Fills the pre-enrollment form from the saved config; switches off mean the defaults. */
    private fun fillSetupForm() {
        binding.token.setText(config.enrollmentToken)
        binding.customServer.isChecked = config.customServer
        binding.serverUrl.setText(if (config.customServer) config.serverUrl else "")
        val customName = config.customAgentName
        binding.customName.isChecked = customName != null
        binding.agentName.setText(customName.orEmpty())
        binding.agentNameLayout.placeholderText = AgentConfig.defaultName()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        // Nothing to reset before enrollment.
        menu.findItem(R.id.action_reset)?.isVisible = config.enrolled
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_reset -> {
            confirmReset()
            true
        }
        R.id.action_privacy -> {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun confirmReset() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_confirm_title)
            .setMessage(R.string.reset_confirm_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.reset_confirm) { _, _ ->
                AgentService.stop(this)
                config.resetIdentity()
                fillSetupForm()
                render()
                Toast.makeText(this, R.string.reset_done, Toast.LENGTH_LONG).show()
            }
            .show()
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
        extras.getString("serverUrl")?.let { config.serverUrl = it }
        extras.getString("token")?.let { config.enrollmentToken = it }
        extras.getString("name")?.let { config.customAgentName = it }
        fillSetupForm()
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
        // Once enrolled the form is hidden: the saved server and name stay as they are.
        if (!config.enrolled) {
            config.serverUrl = SetupForm.serverUrl(binding.customServer.isChecked, binding.serverUrl.text.toString())
            config.customAgentName = SetupForm.agentName(binding.customName.isChecked, binding.agentName.text.toString())
            config.enrollmentToken = binding.token.text.toString()
        }
        if (!config.startable) {
            Toast.makeText(this, R.string.missing_config, Toast.LENGTH_LONG).show()
            return
        }
        AgentService.start(this)
    }

    private fun render() {
        val state = AgentState
        val enrolled = config.enrolled
        val timeFormat = DateFormat.getTimeFormat(this)
        binding.status.text = AgentStatus.headline(
            phase = state.phase,
            health = state.health,
            lastExit = state.lastExit,
            nowMillis = System.currentTimeMillis(),
            formatTime = { timeFormat.format(Date(it)) },
            withDuration = true,
        )
        binding.statusDetails.text = AgentStatus.details(
            enrolled = enrolled,
            serverUrl = config.serverUrl,
            agentName = config.agentName,
            restarts = state.restarts,
            solidpingVersion = BuildConfig.SOLIDPING_VERSION,
        ).joinToString("\n")
        binding.startStop.setText(if (state.phase == AgentState.Phase.STOPPED) R.string.start else R.string.stop)

        val form = SetupForm.of(enrolled, binding.customServer.isChecked, binding.customName.isChecked)
        binding.setupForm.visibility = visibleIf(!enrolled)
        binding.tokenLayout.visibility = visibleIf(form.token)
        binding.customServer.visibility = visibleIf(form.customServerSwitch)
        binding.serverUrlLayout.visibility = visibleIf(form.serverUrl)
        binding.customName.visibility = visibleIf(form.customNameSwitch)
        binding.agentNameLayout.visibility = visibleIf(form.agentName)
        if (menuEnrolled != enrolled) {
            menuEnrolled = enrolled
            invalidateOptionsMenu()
        }

        binding.battery.visibility = visibleIf(!batteryExempt())
        binding.logs.text = state.logs()
    }

    private fun visibleIf(visible: Boolean) = if (visible) View.VISIBLE else View.GONE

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
}

private const val PRIVACY_POLICY_URL = "https://www.solidping.io/legal/android-agent"
