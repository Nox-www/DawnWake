package com.dawnwake.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.dawnwake.app.service.WakeForegroundService

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_START_LIGHT_WAKE &&
            action != ACTION_TRIGGER_ALARM_BACKUP &&
            action != ACTION_LOCKSCREEN_DEMO
        ) return

        val target = intent.getLongExtra(EXTRA_TARGET_ALARM_MILLIS, 0L)
        val lightStart = intent.getLongExtra(EXTRA_LIGHT_START_MILLIS, 0L)
        val expected = if (action == ACTION_TRIGGER_ALARM_BACKUP) target else lightStart
        val delivered = System.currentTimeMillis()
        Log.i("AlarmTriggerReceiver", "Delivery action=$action expected=$expected actual=$delivered target=$target")

        // 短暂持有 WakeLock 确保从广播安全交接到前台服务
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val handoffLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DawnWake:ReceiverHandoff")
        handoffLock.acquire(10_000L)

        try {
            val serviceIntent = Intent(context, WakeForegroundService::class.java).apply {
                this.action = when (action) {
                    ACTION_START_LIGHT_WAKE -> WakeForegroundService.ACTION_START_LIGHT_WAKE
                    ACTION_LOCKSCREEN_DEMO -> WakeForegroundService.ACTION_START_DEMO
                    else -> WakeForegroundService.ACTION_TRIGGER_ALARM_BACKUP
                }
                putExtra(EXTRA_TARGET_ALARM_MILLIS, target)
                putExtra(EXTRA_LIGHT_START_MILLIS, lightStart)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
            // startForegroundService is asynchronous. Keep the bounded lock alive
            // across onReceive's return so the service can acquire its own lock.
        } catch (error: RuntimeException) {
            if (handoffLock.isHeld) runCatching { handoffLock.release() }
            Log.e("AlarmTriggerReceiver", "Could not start alarm service for $action", error)
        }
    }

    companion object {
        const val ACTION_START_LIGHT_WAKE = "com.dawnwake.app.action.START_LIGHT_WAKE"
        const val ACTION_TRIGGER_ALARM_BACKUP = "com.dawnwake.app.action.TRIGGER_ALARM_BACKUP"
        const val ACTION_LOCKSCREEN_DEMO = "com.dawnwake.app.action.LOCKSCREEN_DEMO"
        const val EXTRA_TARGET_ALARM_MILLIS = "extra_target_alarm_millis"
        const val EXTRA_LIGHT_START_MILLIS = "extra_light_start_millis"
    }
}
