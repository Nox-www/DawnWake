package com.dawnwake.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dawnwake.app.data.AlarmRepository
import com.dawnwake.app.scheduler.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 手机夜间自动重启、时区变化、系统时间修改或应用更新后，自动恢复光唤醒闹钟调度。
 */
class BootRescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = AlarmRepository(context.applicationContext)
                val config = repo.getAlarmConfig()
                if (config.enabled) {
                    AlarmScheduler(context.applicationContext).schedule(config)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
