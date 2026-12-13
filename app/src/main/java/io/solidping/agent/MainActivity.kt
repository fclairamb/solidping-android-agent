package io.solidping.agent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.core.view.drawToBitmap
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.solidping.agent.databinding.ActivityMainBinding
import java.io.ByteArrayOutputStream
import java.util.Date

class MainActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var binding: ActivityMainBinding
    private lateinit var config: AgentConfig
    private val handler = Handler(Looper.getMainLooper())
    /** The state the options menu was built for: enrolled, and stopped. */
    private var menuState: Pair<Boolean, Boolean>? = null
    private val shake = ShakeDetector()
    private var sensors: SensorManager? = null
    /** Whether the logs follow new lines: true until the user scrolls up (see LogFollow). */
    private var followLogs = true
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
        supportActionBar?.setDisplayShowTitleEnabled(false)
        binding.toolbarTitle.text = AgentSettings.title(BuildConfig.SOLIDPING_VERSION, BuildConfig.VERSION_NAME)
        config = AgentConfig(this)
        sensors = getSystemService(SensorManager::class.java)

        binding.token.setText(config.enrollmentToken)
        binding.start.setOnClickListener { start() }
        binding.battery.setOnClickListener { requestBatteryExemption() }
        binding.logsScroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            followLogs = LogFollow.atBottom(scrollY, binding.logsScroll.height, binding.logs.height)
        }

        if (BuildConfig.DEBUG) applyDebugExtras(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        // Nothing to reset before enrollment; stopping replaces the start button while running.
        menu.findItem(R.id.action_reset)?.isVisible = config.enrolled
        menu.findItem(R.id.action_stop)?.isVisible = AgentState.phase != AgentState.Phase.STOPPED
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_settings -> {
            startActivity(Intent(this, SettingsActivity::class.java))
            true
        }
        R.id.action_stop -> {
            AgentService.stop(this)
            true
        }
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
                binding.token.setText(config.enrollmentToken)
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
        binding.token.setText(config.enrollmentToken)
        if (extras.getBoolean("start") && config.startable) AgentService.start(this)
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresher)
        sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        sensors?.unregisterListener(this)
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        if (shake.onSample(v[0], v[1], v[2], System.currentTimeMillis())) reportBug()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Shake-to-report: the screen as it is, then the report form. */
    private fun reportBug() {
        val png = try {
            val out = ByteArrayOutputStream()
            binding.root.drawToBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        } catch (e: Exception) {
            null // Not laid out yet: the report goes without a screenshot.
        }
        BugReportActivity.open(this, png)
    }

    private fun start() {
        // Once enrolled the token field is hidden; the server and name come from the settings.
        if (!config.enrolled) config.enrollmentToken = binding.token.text.toString()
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
        val details = AgentStatus.details(enrolled = enrolled, restarts = state.restarts)
        binding.statusDetails.text = details.joinToString("\n")
        binding.statusDetails.visibility = visibleIf(details.isNotEmpty())

        val stopped = state.phase == AgentState.Phase.STOPPED
        binding.start.visibility = visibleIf(stopped)
        binding.tokenLayout.visibility = visibleIf(!enrolled && stopped)
        val menu = enrolled to stopped
        if (menuState != menu) {
            menuState = menu
            invalidateOptionsMenu()
        }

        binding.battery.visibility = visibleIf(!batteryExempt())
        // Only on a change: setting the same text every second re-laid the view out and threw the
        // reader back while they scrolled.
        val logs = state.logs()
        if (binding.logs.text.toString() != logs) {
            binding.logs.text = logs
            if (followLogs) scrollLogsToBottom()
        }
    }

    private fun scrollLogsToBottom() {
        // After the layout pass, so the new height is known. scrollTo, not fullScroll: fullScroll
        // moves the focus, which the selectable text view would take.
        binding.logsScroll.post { binding.logsScroll.scrollTo(0, binding.logs.height) }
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
