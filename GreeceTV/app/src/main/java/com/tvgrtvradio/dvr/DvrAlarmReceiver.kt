package com.tvgrtvradio.dvr

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tvgrtvradio.app
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Fires at a recording's start time, and re-arms everything after a reboot. */
class DvrAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val dvr = context.app.dvr
        when (intent.action) {
            ACTION_START -> {
                val id = intent.getStringExtra(EXTRA_ID) ?: return
                runCatching { dvr.startNow(id) }.onFailure { e ->
                    dvr.store.updateRecordingBlocking(id) {
                        it.copy(status = RecStatus.FAILED, error = "Android blocked the recording from starting (${e.javaClass.simpleName}). Allow \"Alarms & reminders\" for this app.")
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED,
            android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try { dvr.reconcile(serviceRunning = false) } finally { pending.finish() }
                }
            }
        }
    }

    companion object {
        const val ACTION_START = "com.tvgrtvradio.dvr.START"
        const val EXTRA_ID = "recording_id"
    }
}
