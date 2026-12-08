package com.dawnwake.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.dawnwake.app.DawnWakeApp
import com.dawnwake.app.data.AlarmRepository
import com.dawnwake.app.data.LightSourceMode
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.data.WakeRuntimeState
import com.dawnwake.app.engine.HeadphoneOnlyAlarmPlayer
import com.dawnwake.app.engine.HeadphoneRouteGuard
import com.dawnwake.app.engine.LightCurveEngine
import com.dawnwake.app.engine.MicroVibrationEngine
import com.dawnwake.app.engine.TorchController
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import com.dawnwake.app.scheduler.AlarmScheduler
import com.dawnwake.app.ui.wake.WakeAlarmActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 微光核心前台服务（支持默认「屏幕日出光 1600K→5600K」与可选「手电筒 4 档光」）
 */
class WakeForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var repository: AlarmRepository
    private lateinit var torchController: TorchController
    private lateinit var headphoneGuard: HeadphoneRouteGuard
    private lateinit var audioPlayer: HeadphoneOnlyAlarmPlayer
    private lateinit var vibrationEngine: MicroVibrationEngine

    private var wakeLock: PowerManager.WakeLock? = null
    private var rampJob: Job? = null
    private var isDemoSession: Boolean = false

    override fun onCreate() {
        super.onCreate()
        repository = AlarmRepository(applicationContext)
        torchController = TorchController(applicationContext)
        headphoneGuard = HeadphoneRouteGuard(applicationContext)
        audioPlayer = HeadphoneOnlyAlarmPlayer(applicationContext, headphoneGuard)
        vibrationEngine = MicroVibrationEngine(applicationContext)

        headphoneGuard.startMonitoring(onHeadphoneLost = {
            audioPlayer.stop()
            updateHeadphoneInState()
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_LIGHT_WAKE -> {
                isDemoSession = false
                val targetMillis = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, 0L)
                val startMillis = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, System.currentTimeMillis())
                startAsForeground(buildNotification("微光日出已启动", "正在执行无级屏幕日出唤醒...", fullScreen = true))
                acquireWakeLock(timeoutMs = 75 * 60 * 1000L)
                serviceScope.launch {
                    val config = repository.getAlarmConfig()
                    runSunriseRamp(config, startMillis, targetMillis)
                }
            }

            ACTION_TRIGGER_ALARM_BACKUP -> {
                if (_runtimeState.value.phase == WakePhase.ALARM_RINGING) {
                    return START_NOT_STICKY
                }
                isDemoSession = false
                startAsForeground(buildNotification("微光 · 到达唤醒时间", "已达日出峰值，点击关闭", fullScreen = true))
                acquireWakeLock(timeoutMs = 20 * 60 * 1000L)
                serviceScope.launch {
                    val config = repository.getAlarmConfig()
                    enterPeakAlarmPhase(config)
                }
            }

            ACTION_START_DEMO -> {
                isDemoSession = true
                startAsForeground(buildNotification("微光 · 15 秒屏幕日出演示", "1600K 深红 → 5600K 晨白", fullScreen = true))
                acquireWakeLock(timeoutMs = 2 * 60 * 1000L)
                serviceScope.launch {
                    val config = repository.getAlarmConfig()
                    val now = System.currentTimeMillis()
                    runSunriseRamp(config, startMillis = now, targetMillis = now + 15_000L)
                }
            }

            ACTION_SNOOZE -> startFiveMinuteSnooze()
            ACTION_DISMISS -> dismissAllAndStop()
        }
        return START_NOT_STICKY
    }

    private fun runSunriseRamp(config: WakeAlarmConfig, startMillis: Long, targetMillis: Long) {
        rampJob?.cancel()
        val maxLevel = torchController.hardwareInfo.maxStrengthLevel
        val effectiveTarget = if (targetMillis > System.currentTimeMillis()) {
            targetMillis
        } else {
            System.currentTimeMillis() + config.lightDurationMinutes * 60_000L
        }
        val effectiveStart = startMillis.coerceAtMost(effectiveTarget - 1_000L)
        val totalSpanMs = (effectiveTarget - effectiveStart).coerceAtLeast(1_000L)

        // 屏幕日出模式：启光瞬间立即点亮锁屏全屏画布
        if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
            launchWakeActivity()
        }

        val tickMs = if (isDemoSession) 120L else 1000L

        rampJob = serviceScope.launch {
            var lastAppliedLevel = -1

            while (isActive) {
                val now = System.currentTimeMillis()
                val elapsed = (now - effectiveStart).coerceAtLeast(0L)
                val progress = (elapsed.toFloat() / totalSpanMs.toFloat()).coerceIn(0f, 1f)
                val remainingSec = ((effectiveTarget - now).coerceAtLeast(0L) / 1000L).toInt()

                val targetLevel = LightCurveEngine.torchLevelForProgress(
                    progress = progress,
                    maxLevel = maxLevel,
                    curveType = config.curveType
                )

                if (config.lightSourceMode == LightSourceMode.TORCH_FLASH && targetLevel != lastAppliedLevel) {
                    torchController.setTorchLevel(targetLevel)
                    lastAppliedLevel = targetLevel
                }

                val hp = headphoneGuard.refresh()
                _runtimeState.value = WakeRuntimeState(
                    phase = WakePhase.LIGHT_RAMPING,
                    progress = progress,
                    currentTorchLevel = targetLevel,
                    maxTorchLevel = maxLevel,
                    lightSourceMode = config.lightSourceMode,
                    curveType = config.curveType,
                    headphoneConnected = hp.isConnected,
                    headphoneName = hp.deviceName,
                    alarmTimeLabel = if (isDemoSession) "15秒演示" else config.formattedTime(),
                    remainingSecondsToAlarm = remainingSec
                )

                if (!isDemoSession) {
                    val minLeft = remainingSec / 60
                    val secLeft = remainingSec % 60
                    val timeStr = if (minLeft > 0) "${minLeft}分${secLeft}秒" else "${secLeft}秒"
                    updateNotification(
                        buildNotification(
                            title = if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                                "微光屏幕日出 · ${(progress * 100).toInt()}%"
                            } else {
                                "微光手电筒 · 第 $targetLevel / $maxLevel 档"
                            },
                            body = "距离闹钟还有 $timeStr · ${if (hp.isConnected) "耳机已就绪" else "未接耳机将保持静音"}",
                            fullScreen = false
                        )
                    )
                }

                if (now >= effectiveTarget) break
                delay(tickMs)
            }

            enterPeakAlarmPhase(config)
        }
    }

    private fun enterPeakAlarmPhase(config: WakeAlarmConfig) {
        val maxLevel = torchController.hardwareInfo.maxStrengthLevel
        if (config.lightSourceMode == LightSourceMode.TORCH_FLASH) {
            torchController.setTorchLevel(maxLevel)
        }

        val hp = headphoneGuard.refresh()
        _runtimeState.value = WakeRuntimeState(
            phase = WakePhase.ALARM_RINGING,
            progress = 1f,
            currentTorchLevel = maxLevel,
            maxTorchLevel = maxLevel,
            lightSourceMode = config.lightSourceMode,
            curveType = config.curveType,
            headphoneConnected = hp.isConnected,
            headphoneName = hp.deviceName,
            alarmTimeLabel = if (isDemoSession) "日出达峰" else config.formattedTime(),
            remainingSecondsToAlarm = 0
        )

        if (config.microVibrationEnabled) {
            vibrationEngine.startWakeVibration(
                scope = serviceScope,
                mode = config.vibrationMode,
                amplitude = config.vibrationAmplitude
            )
        }

        if (config.headphoneAudioEnabled && hp.isConnected) {
            audioPlayer.start(
                scope = serviceScope,
                preset = config.soundPreset,
                customAudioUri = config.customAudioUri,
                fadeInSeconds = if (isDemoSession) 4 else config.audioFadeInSeconds,
                autoVolumePercent = config.autoHeadphoneVolumePercent,
                allowSpeakerForPreview = false,
                onMelodyEnergy = { energy ->
                    if (config.microVibrationEnabled) {
                        vibrationEngine.feedMelodyEnergy(energy)
                    }
                }
            )
        }

        updateNotification(
            buildNotification(
                title = "早安 · ${config.label}",
                body = if (hp.isConnected) "日出已达峰值 · 耳机轻柔响铃中" else "日出已达峰值 · 未接耳机已保持静音",
                fullScreen = true
            )
        )

        launchWakeActivity()
    }

    private fun startFiveMinuteSnooze() {
        rampJob?.cancel()
        audioPlayer.stop()
        vibrationEngine.stop()

        val maxLevel = torchController.hardwareInfo.maxStrengthLevel
        val snoozeMs = 5 * 60_000L
        val target = System.currentTimeMillis() + snoozeMs

        rampJob = serviceScope.launch {
            val config = repository.getAlarmConfig()
            if (config.lightSourceMode == LightSourceMode.TORCH_FLASH) {
                torchController.setTorchLevel(1)
            }
            while (isActive) {
                val remSec = ((target - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt()
                val hp = headphoneGuard.refresh()
                _runtimeState.value = WakeRuntimeState(
                    phase = WakePhase.LIGHT_RAMPING,
                    progress = 0.25f,
                    currentTorchLevel = 1,
                    maxTorchLevel = maxLevel,
                    lightSourceMode = config.lightSourceMode,
                    curveType = config.curveType,
                    headphoneConnected = hp.isConnected,
                    headphoneName = hp.deviceName,
                    alarmTimeLabel = "小睡中",
                    remainingSecondsToAlarm = remSec
                )
                val min = remSec / 60
                val sec = remSec % 60
                updateNotification(
                    buildNotification(
                        title = "小睡 5 分钟 · 保持微光",
                        body = "还有 ${min}分${sec}秒 再次唤醒",
                        fullScreen = false
                    )
                )
                if (remSec <= 0) break
                delay(1000L)
            }
            enterPeakAlarmPhase(config)
        }
    }

    private fun dismissAllAndStop() {
        rampJob?.cancel()
        rampJob = null
        audioPlayer.stop()
        vibrationEngine.stop()
        torchController.turnOff()

        _runtimeState.value = WakeRuntimeState(
            phase = WakePhase.IDLE,
            maxTorchLevel = torchController.hardwareInfo.maxStrengthLevel
        )

        if (!isDemoSession) {
            serviceScope.launch {
                val config = repository.getAlarmConfig()
                if (config.repeatDays.isEmpty()) {
                    repository.saveAlarmConfig(config.copy(enabled = false))
                    AlarmScheduler(applicationContext).cancel(config.id)
                } else if (config.enabled) {
                    AlarmScheduler(applicationContext).schedule(config)
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun launchWakeActivity() {
        val activityIntent = Intent(this, WakeAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        runCatching { startActivity(activityIntent) }
    }

    private fun updateHeadphoneInState() {
        val hp = headphoneGuard.status.value
        _runtimeState.value = _runtimeState.value.copy(
            headphoneConnected = hp.isConnected,
            headphoneName = hp.deviceName
        )
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(notification: Notification) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(title: String, body: String, fullScreen: Boolean): Notification {
        val channelId = if (fullScreen) {
            DawnWakeApp.CHANNEL_ALARM_FULLSCREEN
        } else {
            DawnWakeApp.CHANNEL_LIGHT_WAKE
        }

        val wakeIntent = Intent(this, WakeAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            10,
            wakeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, WakeForegroundService::class.java).apply {
            action = ACTION_DISMISS
        }
        val dismissPending = PendingIntent.getService(
            this,
            11,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (fullScreen) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .addAction(0, "关闭微光", dismissPending)
            .setSilent(true)

        if (fullScreen) {
            builder.setFullScreenIntent(contentPending, true)
        }
        return builder.build()
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Glimmer:SunriseService").apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) runCatching { lock.release() }
        }
        wakeLock = null
    }

    override fun onDestroy() {
        rampJob?.cancel()
        audioPlayer.stop()
        vibrationEngine.stop()
        torchController.turnOff()
        headphoneGuard.stopMonitoring()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_LIGHT_WAKE = "com.dawnwake.app.service.START_LIGHT_WAKE"
        const val ACTION_TRIGGER_ALARM_BACKUP = "com.dawnwake.app.service.TRIGGER_ALARM_BACKUP"
        const val ACTION_START_DEMO = "com.dawnwake.app.service.START_DEMO"
        const val ACTION_SNOOZE = "com.dawnwake.app.service.SNOOZE"
        const val ACTION_DISMISS = "com.dawnwake.app.service.DISMISS"

        private const val NOTIFICATION_ID = 7001

        private val _runtimeState = MutableStateFlow(WakeRuntimeState())
        val runtimeState: StateFlow<WakeRuntimeState> = _runtimeState.asStateFlow()
    }
}
