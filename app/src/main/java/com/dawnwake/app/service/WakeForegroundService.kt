package com.dawnwake.app.service

import android.app.ActivityOptions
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
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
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
import com.dawnwake.app.engine.VisibleLightRamp
import com.dawnwake.app.engine.chooseAlarmAudioUri
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import com.dawnwake.app.scheduler.AlarmScheduler
import com.dawnwake.app.ui.wake.SunriseOverlayController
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

/** 服务同步发布唤醒请求，配置加载与窗口交接可独立取消。 */
class WakeForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var repository: AlarmRepository
    private lateinit var torchController: TorchController
    private lateinit var headphoneGuard: HeadphoneRouteGuard
    private lateinit var audioPlayer: HeadphoneOnlyAlarmPlayer
    private lateinit var vibrationEngine: MicroVibrationEngine
    private lateinit var overlayController: SunriseOverlayController

    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var rampJob: Job? = null
    private var handoffJob: Job? = null
    private var isDemoSession: Boolean = false
    private var activeSessionTargetMillis: Long = -1L
    private var lightRamp = VisibleLightRamp()

    override fun onCreate() {
        super.onCreate()
        repository = AlarmRepository(applicationContext)
        torchController = TorchController(applicationContext)
        headphoneGuard = HeadphoneRouteGuard(applicationContext)
        audioPlayer = HeadphoneOnlyAlarmPlayer(applicationContext, headphoneGuard)
        vibrationEngine = MicroVibrationEngine(applicationContext)
        overlayController = SunriseOverlayController(
            context = applicationContext,
            onSnooze = { startFiveMinuteSnooze() },
            onDismiss = { dismissAllAndStop() }
        )

        headphoneGuard.startMonitoring(onHeadphoneLost = {
            audioPlayer.stop()
            updateHeadphoneInState()
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_LIGHT_WAKE, ACTION_START_DEMO, ACTION_TRIGGER_ALARM_BACKUP -> startWake(intent)
            ACTION_NOTIFY_ACTIVITY_VISIBLE -> if (WakeAlarmActivity.isCurrentlyVisible) {
                cancelHandoff()
                overlayController.hide()
            }
            ACTION_SNOOZE -> startFiveMinuteSnooze()
            ACTION_DISMISS -> dismissAllAndStop()
        }
        return START_NOT_STICKY
    }

    private fun startWake(intent: Intent) {
        val demo = intent.action == ACTION_START_DEMO
        val peak = intent.action == ACTION_TRIGGER_ALARM_BACKUP
        val now = System.currentTimeMillis()
        val start = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, now)
            .takeIf { it > 0L } ?: now
        val target = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, 0L)
            .takeIf { it > 0L } ?: if (demo) start + 15_000L else 0L
        Log.i("WakeForegroundService", "Start wake action=${intent.action} actual=$now lightStart=$start target=$target")
        // 广播与延迟直达请求可能在配置读取完成之前先后送达。
        val sameSession = demo == isDemoSession && target > 0 && target == activeSessionTargetMillis
        if (sameSession && _runtimeState.value.phase != WakePhase.IDLE &&
            (!peak || _runtimeState.value.phase == WakePhase.ALARM_RINGING)) return

        rampJob?.cancel()
        cancelHandoff()
        isDemoSession = demo
        activeSessionTargetMillis = target
        val ringing = peak || target in 1L..now
        if (!sameSession) lightRamp = VisibleLightRamp(if (demo) 15_000L else 60_000L)
        val initial = if (sameSession) _runtimeState.value else WakeRuntimeState(
            alarmTimeLabel = if (demo) "15秒演示" else "微光"
        )
        _runtimeState.value = initial.copy(
            phase = if (ringing) WakePhase.ALARM_RINGING else WakePhase.LIGHT_RAMPING,
            progress = if (ringing) 1f else lightRamp.progress
        )
        val title = when {
            ringing -> "微光 · 到达唤醒时间"
            demo -> "微光 · 15 秒屏幕日出演示"
            else -> "微光 · 日出唤醒"
        }
        val body = if (ringing) "点击查看或关闭闹钟" else "点击查看渐亮进度"
        startAsForeground(buildFullScreenWakeNotification(title, body))
        acquireCpuWakeLock(timeoutMs = when {
            demo -> 120_000L
            ringing -> 20 * 60_000L
            else -> 75 * 60_000L
        })
        if (!WakeAlarmActivity.isCurrentlyVisible) scheduleWakeHandoffFallback(title, body)
        rampJob = serviceScope.launch {
            val config = repository.getAlarmConfig()
            if (ringing || target in 1L..System.currentTimeMillis()) {
                enterPeakAlarmPhase(config, requestWindow = false)
            } else {
                runSunriseRamp(config, start, target)
            }
        }
    }

    private suspend fun runSunriseRamp(config: WakeAlarmConfig, startMillis: Long, targetMillis: Long) {
        val maxLevel = torchController.hardwareInfo.maxStrengthLevel
        val effectiveTarget = if (targetMillis > 0L) {
            targetMillis
        } else {
            System.currentTimeMillis() + config.lightDurationMinutes * 60_000L
        }
        val effectiveStart = startMillis.coerceAtMost(effectiveTarget - 1_000L)
        activeSessionTargetMillis = effectiveTarget

        val tickMs = if (isDemoSession) 120L else 1000L

        var lastAppliedLevel = -1

        while (true) {
            val now = System.currentTimeMillis()
            val elapsed = (now - effectiveStart).coerceAtLeast(0L)
            if (now >= effectiveTarget) break
            val remainingMs = effectiveTarget - now
            val progress = sampleLight(config, remainingMs)
            val remainingSec = ((remainingMs + 999L) / 1000L).toInt()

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
            val currentState = WakeRuntimeState(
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
            _runtimeState.value = currentState

            // 若 Activity 被后台拦截未能显示，由悬浮窗实时渲染无级日出亮度与色温
            if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                if (WakeAlarmActivity.isCurrentlyVisible) {
                    if (overlayController.isShowing) overlayController.hide()
                } else if (elapsed >= 650L && Settings.canDrawOverlays(this@WakeForegroundService)) {
                    overlayController.showOrUpdate(currentState)
                }
            }

            // 仅在手电筒模式，或屏幕日出界面已经成功亮起显示后，才更新静默进度通知，避免覆盖首条 FullScreenIntent
            if (!isDemoSession &&
                (config.lightSourceMode == LightSourceMode.TORCH_FLASH || WakeAlarmActivity.isCurrentlyVisible)
            ) {
                val minLeft = remainingSec / 60
                val secLeft = remainingSec % 60
                val timeStr = if (minLeft > 0) "${minLeft}分${secLeft}秒" else "${secLeft}秒"
                updateOngoingNotification(
                    title = if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                        "微光屏幕日出 · ${(progress * 100).toInt()}%"
                    } else {
                        "微光手电筒 · 第 $targetLevel / $maxLevel 档"
                    },
                    body = "距离闹钟还有 $timeStr · ${if (hp.isConnected) "耳机已就绪" else "未接耳机将保持静音"}"
                )
            }

            delay(minOf(tickMs, (effectiveTarget - System.currentTimeMillis()).coerceAtLeast(0L)))
        }

        enterPeakAlarmPhase(config)
    }

    private fun sampleLight(config: WakeAlarmConfig, remainingMs: Long): Float {
        val visible = config.lightSourceMode == LightSourceMode.TORCH_FLASH ||
            WakeAlarmActivity.isCurrentlyVisible || overlayController.isPresenting
        return lightRamp.sample(SystemClock.uptimeMillis(), remainingMs, visible)
    }

    // 到了闹钟时间就优先叫醒，不补做已经错过的渐亮。
    private fun enterPeakAlarmPhase(config: WakeAlarmConfig, requestWindow: Boolean = true) {
        val maxLevel = torchController.hardwareInfo.maxStrengthLevel
        val target = activeSessionTargetMillis
        val substantiallyLate = !isDemoSession && target > 0L &&
            System.currentTimeMillis() - target >= 5_000L
        val hp = headphoneGuard.refresh()
        val peakState = WakeRuntimeState(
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
        _runtimeState.value = peakState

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
                customAudioUri = chooseAlarmAudioUri(config),
                fadeInSeconds = when {
                    substantiallyLate -> 0
                    isDemoSession -> 4
                    else -> config.audioFadeInSeconds
                },
                autoVolumePercent = config.autoHeadphoneVolumePercent,
                allowSpeakerForPreview = false,
                onMelodyEnergy = if (config.microVibrationEnabled) vibrationEngine::feedMelodyEnergy else null
            )
        }

        if (requestWindow && !WakeAlarmActivity.isCurrentlyVisible) {
            wakeScreenAndLaunchActivity(
                title = "早安 · ${config.label}",
                body = if (hp.isConnected && config.headphoneAudioEnabled) "已到唤醒时间 · 耳机轻柔响铃中" else "已到唤醒时间 · 保持静音"
            )
        }
        if (config.lightSourceMode == LightSourceMode.TORCH_FLASH) {
            torchController.setTorchLevel(maxLevel)
        } else if (overlayController.isShowing) {
            overlayController.showOrUpdate(peakState)
        }
    }

    private fun createWakeActivityIntent(): Intent {
        return Intent(this, WakeAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
        }
    }

    private fun buildFullScreenWakeNotification(title: String, body: String): Notification {
        val wakeIntent = createWakeActivityIntent()
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val fullScreenPending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentCreatorBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                PendingIntent.getActivity(this, 20, wakeIntent, piFlags, opts.toBundle())
            }.getOrElse {
                PendingIntent.getActivity(this, 20, wakeIntent, piFlags)
            }
        } else {
            PendingIntent.getActivity(this, 20, wakeIntent, piFlags)
        }

        val dismissIntent = Intent(this, WakeForegroundService::class.java).apply {
            action = ACTION_DISMISS
        }
        val dismissPending = PendingIntent.getService(
            this,
            21,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, DawnWakeApp.CHANNEL_ALARM_FULLSCREEN)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPending)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(0, "关闭微光", dismissPending)
            .build()
    }

    private fun cancelHandoff() {
        handoffJob?.cancel()
        handoffJob = null
        cancelFullScreenNotification()
    }

    private fun scheduleWakeHandoffFallback(title: String, body: String) {
        handoffJob?.cancel()
        handoffJob = serviceScope.launch {
            if (Settings.canDrawOverlays(this@WakeForegroundService)) {
                runCatching { startActivity(createWakeActivityIntent()) }
            }
            // 给系统处理首条全屏通知的机会。锁屏卡片也会亮屏，不能用 isInteractive 判断成功。
            delay(750L)
            if (WakeAlarmActivity.isCurrentlyVisible) return@launch
            ensureScreenAwakeFallback()
            delay(850L)
            if (WakeAlarmActivity.isCurrentlyVisible) return@launch
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID_FULLSCREEN, buildFullScreenWakeNotification(title, body))
        }
    }

    private fun wakeScreenAndLaunchActivity(title: String, body: String) {
        val fsiNotification = buildFullScreenWakeNotification(title, body)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID_FULLSCREEN)
        manager.notify(NOTIFICATION_ID_FULLSCREEN, fsiNotification)
        scheduleWakeHandoffFallback(title, body)
    }

    private fun ensureScreenAwakeFallback() {
        acquirePhysicalScreenWakeLock()
        val cur = _runtimeState.value
        if (cur.phase != WakePhase.IDLE &&
            cur.lightSourceMode == LightSourceMode.SCREEN_SUNRISE &&
            !WakeAlarmActivity.isCurrentlyVisible &&
            Settings.canDrawOverlays(this)
        ) {
            overlayController.showOrUpdate(cur)
        }
    }

    @Suppress("DEPRECATION")
    private fun acquirePhysicalScreenWakeLock() {
        releaseScreenWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        screenWakeLock = pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "Glimmer:ScreenWakeHandoff"
        ).apply {
            setReferenceCounted(false)
            acquire(20_000L)
        }
    }

    private fun startFiveMinuteSnooze() {
        AlarmScheduler(applicationContext).apply {
            cancelDelayedLaunch(isDemoSession)
            if (!isDemoSession && activeSessionTargetMillis > System.currentTimeMillis()) {
                cancelRingingDeadline()
            }
        }
        rampJob?.cancel()
        audioPlayer.stop()
        vibrationEngine.stop()
        cancelHandoff()

        val maxLevel = torchController.hardwareInfo.maxStrengthLevel
        val snoozeMs = 5 * 60_000L
        val target = System.currentTimeMillis() + snoozeMs
        activeSessionTargetMillis = target

        rampJob = serviceScope.launch {
            val config = repository.getAlarmConfig()
            if (config.lightSourceMode == LightSourceMode.TORCH_FLASH) {
                torchController.setTorchLevel(1)
            }
            while (isActive) {
                val remainingMs = target - System.currentTimeMillis()
                if (remainingMs <= 0L) break
                val remSec = ((remainingMs + 999L) / 1000L).toInt()
                val hp = headphoneGuard.refresh()
                val snoozeState = WakeRuntimeState(
                    phase = WakePhase.LIGHT_RAMPING,
                    progress = 0.20f,
                    currentTorchLevel = 1,
                    maxTorchLevel = maxLevel,
                    lightSourceMode = config.lightSourceMode,
                    curveType = config.curveType,
                    headphoneConnected = hp.isConnected,
                    headphoneName = hp.deviceName,
                    alarmTimeLabel = "小睡中",
                    remainingSecondsToAlarm = remSec
                )
                _runtimeState.value = snoozeState
                if (overlayController.isShowing) {
                    overlayController.showOrUpdate(snoozeState)
                }
                val min = remSec / 60
                val sec = remSec % 60
                updateOngoingNotification(
                    title = "小睡 5 分钟 · 保持微光",
                    body = "还有 ${min}分${sec}秒 再次唤醒"
                )
                delay(minOf(1000L, (target - System.currentTimeMillis()).coerceAtLeast(0L)))
            }
            enterPeakAlarmPhase(config)
        }
    }

    private fun dismissAllAndStop() {
        AlarmScheduler(applicationContext).cancelDelayedLaunch(isDemoSession)
        rampJob?.cancel()
        rampJob = null
        activeSessionTargetMillis = -1L
        audioPlayer.stop()
        vibrationEngine.stop()
        torchController.turnOff()
        overlayController.hide()
        cancelHandoff()
        releaseScreenWakeLock()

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

    private fun cancelFullScreenNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID_FULLSCREEN)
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
                NOTIFICATION_ID_ONGOING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID_ONGOING, notification)
        }
    }

    private fun updateOngoingNotification(title: String, body: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID_ONGOING, buildOngoingNotification(title, body))
    }

    private fun buildOngoingNotification(title: String, body: String): Notification {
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

        return NotificationCompat.Builder(this, DawnWakeApp.CHANNEL_LIGHT_WAKE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .addAction(0, "关闭微光", dismissPending)
            .setSilent(true)
            .build()
    }

    private fun acquireCpuWakeLock(timeoutMs: Long) {
        releaseCpuWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        cpuWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Glimmer:SunriseCpu").apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }
    }

    private fun releaseCpuWakeLock() {
        cpuWakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        cpuWakeLock = null
    }

    private fun releaseScreenWakeLock() {
        screenWakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        screenWakeLock = null
    }

    override fun onDestroy() {
        rampJob?.cancel()
        audioPlayer.stop()
        vibrationEngine.stop()
        torchController.turnOff()
        overlayController.hide()
        headphoneGuard.stopMonitoring()
        cancelHandoff()
        releaseScreenWakeLock()
        releaseCpuWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_LIGHT_WAKE = "com.dawnwake.app.service.START_LIGHT_WAKE"
        const val ACTION_TRIGGER_ALARM_BACKUP = "com.dawnwake.app.service.TRIGGER_ALARM_BACKUP"
        const val ACTION_START_DEMO = "com.dawnwake.app.service.START_DEMO"
        const val ACTION_NOTIFY_ACTIVITY_VISIBLE = "com.dawnwake.app.service.NOTIFY_ACTIVITY_VISIBLE"
        const val ACTION_SNOOZE = "com.dawnwake.app.service.SNOOZE"
        const val ACTION_DISMISS = "com.dawnwake.app.service.DISMISS"

        private const val NOTIFICATION_ID_ONGOING = 7001
        private const val NOTIFICATION_ID_FULLSCREEN = 7002

        private val _runtimeState = MutableStateFlow(WakeRuntimeState())
        val runtimeState: StateFlow<WakeRuntimeState> = _runtimeState.asStateFlow()

        internal fun resetStateForTesting() {
            _runtimeState.value = WakeRuntimeState()
        }
    }
}
