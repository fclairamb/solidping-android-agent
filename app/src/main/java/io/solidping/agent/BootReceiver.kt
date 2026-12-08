package io.solidping.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restarts the agent after a reboot or an app update, when it was running. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val config = AgentConfig(context)
                if (config.enabled && config.startable) {
                    AgentService.start(context)
                }
            }
        }
    }
}
