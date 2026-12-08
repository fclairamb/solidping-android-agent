package io.solidping.agent

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Foreground service that runs the SolidPing binary in agent mode (SP_NODE_ROLE=agent) as a
 * child process, restarts it with backoff when it exits, and keeps the CPU and Wi-Fi awake.
 */
class AgentService : Service() {
    @Volatile private var running = false
    @Volatile private var process: Process? = null
    private var supervisor: Thread? = null
    private var healthPoller: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AgentConfig(this).enabled = false
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)

        if (!running) {
            running = true
            acquireLocks()
            supervisor = Thread(::superviseLoop, "agent-supervisor").also { it.start() }
            healthPoller = Thread(::healthLoop, "agent-health").also { it.start() }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        supervisor?.interrupt()
        healthPoller?.interrupt()
        // Off the main thread: the grace period would block it for up to 10 seconds.
        Thread(::stopProcess, "agent-stop").start()
        releaseLocks()
        AgentState.phase = AgentState.Phase.STOPPED
        AgentState.connected = false
        super.onDestroy()
    }

    /** Starts the agent, waits for it to exit, and starts it again with backoff. */
    private fun superviseLoop() {
        var backoffSeconds = MIN_BACKOFF_SECONDS
        while (running) {
            val config = AgentConfig(this)
            if (!config.binary.canExecute()) {
                Log.e(LOG_TAG, "agent binary missing at ${config.binary}")
                AgentState.log("agent binary missing at ${config.binary} (build it with `make agent`)")
                AgentState.phase = AgentState.Phase.STOPPED
                stopSelf()
                return
            }

            val startedAt = System.currentTimeMillis()
            try {
                AgentState.phase = AgentState.Phase.STARTING
                val builder = ProcessBuilder(config.binary.absolutePath, "serve")
                    .directory(filesDir)
                    .redirectErrorStream(true)
                builder.environment().putAll(config.environment())
                val proc = builder.start()
                process = proc
                AgentState.startedAtMillis = startedAt
                AgentState.phase = AgentState.Phase.RUNNING

                proc.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        AgentState.log(line)
                        Log.i(LOG_TAG, line)
                        // The enrollment token is one-shot: drop it once the identity exists.
                        if (config.enrollmentToken.isNotEmpty() && config.enrolled) {
                            config.enrollmentToken = ""
                        }
                    }
                }
                val code = proc.waitFor()
                AgentState.lastExit = "exit code $code"
                AgentState.log("agent exited with code $code")
                Log.w(LOG_TAG, "agent exited with code $code")
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                AgentState.lastExit = e.toString()
                AgentState.log("agent failed: $e")
                Log.e(LOG_TAG, "agent failed", e)
            } finally {
                process = null
                AgentState.connected = false
            }

            if (!running) break

            // A process that ran for a while is not crash-looping: restart quickly.
            if (System.currentTimeMillis() - startedAt > TimeUnit.MINUTES.toMillis(10)) {
                backoffSeconds = MIN_BACKOFF_SECONDS
            }
            AgentState.restarts++
            AgentState.phase = AgentState.Phase.BACKING_OFF
            updateNotification()
            try {
                Thread.sleep(TimeUnit.SECONDS.toMillis(backoffSeconds))
            } catch (e: InterruptedException) {
                break
            }
            backoffSeconds = (backoffSeconds * 2).coerceAtMost(MAX_BACKOFF_SECONDS)
        }
    }

    /** Polls the agent's loopback health endpoint: 200 means connected to the server. */
    private fun healthLoop() {
        while (running) {
            val connected = process != null && probeHealth()
            if (connected != AgentState.connected) {
                AgentState.connected = connected
                Log.i(LOG_TAG, if (connected) "health: connected" else "health: not connected")
                updateNotification()
            }
            try {
                Thread.sleep(TimeUnit.SECONDS.toMillis(HEALTH_INTERVAL_SECONDS))
            } catch (e: InterruptedException) {
                return
            }
        }
    }

    private fun probeHealth(): Boolean = try {
        val url = URL("http://127.0.0.1:${AgentConfig.HEALTH_PORT}/api/mgmt/health")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000
        try {
            conn.responseCode == HttpURLConnection.HTTP_OK
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        false
    }

    private fun stopProcess() {
        val proc = process ?: return
        proc.destroy() // SIGTERM: the agent finishes the job it holds and closes its socket.
        val exited = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            proc.waitFor(STOP_GRACE_SECONDS, TimeUnit.SECONDS)
        } else {
            Thread.sleep(TimeUnit.SECONDS.toMillis(STOP_GRACE_SECONDS))
            false
        }
        if (!exited && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            proc.destroyForcibly()
        }
    }

    @SuppressLint("WakelockTimeout") // Held for as long as the agent runs, by design.
    private fun acquireLocks() {
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SolidPing:agent").apply {
            setReferenceCounted(false)
            acquire()
        }
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wifi.createWifiLock(mode, "SolidPing:agent").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseLocks() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wifiLock?.takeIf { it.isHeld }?.release()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = when {
            AgentState.connected -> "Connected"
            AgentState.phase == AgentState.Phase.BACKING_OFF -> "Restarting after ${AgentState.lastExit}"
            else -> "Connecting…"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_agent)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification())
    }

    companion object {
        const val LOG_TAG = "SolidPingAgent"
        private const val CHANNEL_ID = "agent"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "io.solidping.agent.STOP"
        private const val MIN_BACKOFF_SECONDS = 5L
        private const val MAX_BACKOFF_SECONDS = 300L
        private const val HEALTH_INTERVAL_SECONDS = 10L
        private const val STOP_GRACE_SECONDS = 10L

        fun start(context: Context) {
            AgentConfig(context).enabled = true
            ContextCompat.startForegroundService(context, Intent(context, AgentService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, AgentService::class.java).setAction(ACTION_STOP))
        }
    }
}
