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
import android.provider.Settings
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
import kotlin.math.abs

/**
 * 微光核心前台服务（v2.0.0 三重锁屏点亮架构）
 *
 * 解决 Android 14~17 / ColorOS 17 后台息屏不亮屏的全部四个根因：
 * 1. 同步初始化 _runtimeState 为 LIGHT_RAMPING 再拉起界面，杜绝 Activity 首帧见到 IDLE 自毁；
 * 2. 发送 FullScreenIntent (ID=7002) 前【绝不】提前调用 ACQUIRE_CAUSES_WAKEUP，保证 !pm.isInteractive 为真，
 *    让系统 SystemUI 正确触发全屏拉起而非降级为横幅；650ms 后再申请屏幕唤醒锁物理点亮屏幕；
 * 3. 若后台 Activity 仍被厂商 ROM 拦截且已开悬浮窗权限，自动挂载 SunriseOverlayController 全屏锁屏日出层；
 * 4. 幂等会话去重，支持 setAlarmClock 直拉 Activity 与 +1.2s 广播双通道协同。
 */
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
    private var isDemoSession: Boolean = false
    private var activeSessionTargetMillis: Long = -1L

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
            ACTION_START_LIGHT_WAKE -> {
                val now = System.currentTimeMillis()
                val startMillis = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, now)
                    .takeIf { it > 0L } ?: now
                val targetMillis = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, 0L)

                // 幂等保护：若直拉 Activity 已启动了同一场日出，则仅确保屏幕唤醒，不重置进度
                if (!isDemoSession &&
                    rampJob?.isActive == true &&
                    targetMillis > 0L &&
                    abs(activeSessionTargetMillis - targetMillis) < 3_000L
                ) {
                    if (!WakeAlarmActivity.isCurrentlyVisible) {
                        ensureScreenAwakeFallback()
                    }
                    return START_NOT_STICKY
                }

                isDemoSession = false
                // 毫秒级同步标记进入 LIGHT_RAMPING，彻底消除 DataStore 异步读取期间的 IDLE 空窗期
                _runtimeState.value = _runtimeState.value.copy(phase = WakePhase.LIGHT_RAMPING)
                // 关键修复（v2.0.2）：首条前台通知直接携带 FullScreenIntent！
                // 绝不先发普通通知，防止 ColorOS「锁屏来通知时亮屏」先点亮锁屏导致后续 FullScreenIntent 被降级为通知卡片！
                startAsForeground(
                    buildFullScreenWakeNotification(
                        title = "微光 · 屏幕日出已点亮",
                        body = "1600K 深红 → 5600K 晨白正在渐亮"
                    )
                )
                if (!WakeAlarmActivity.isCurrentlyVisible && Settings.canDrawOverlays(this)) {
                    runCatching { startActivity(createWakeActivityIntent()) }
                }
                acquireCpuWakeLock(timeoutMs = 75 * 60 * 1000L)
                serviceScope.launch {
                    val config = repository.getAlarmConfig()
                    runSunriseRamp(config, startMillis, targetMillis)
                }
            }

            ACTION_TRIGGER_ALARM_BACKUP -> {
                if (_runtimeState.value.phase == WakePhase.ALARM_RINGING) {
                    if (!WakeAlarmActivity.isCurrentlyVisible) {
                        wakeScreenAndLaunchActivity("微光 · 到达唤醒时间", "日出已达峰值，点击关闭")
                    }
                    return START_NOT_STICKY
                }
                isDemoSession = false
                startAsForeground(
                    buildFullScreenWakeNotification(
                        title = "微光 · 到达唤醒时间",
                        body = "已达日出峰值，点击关闭"
                    )
                )
                if (!WakeAlarmActivity.isCurrentlyVisible && Settings.canDrawOverlays(this)) {
                    runCatching { startActivity(createWakeActivityIntent()) }
                }
                acquireCpuWakeLock(timeoutMs = 20 * 60 * 1000L)
                serviceScope.launch {
                    val config = repository.getAlarmConfig()
                    enterPeakAlarmPhase(config)
                }
            }

            ACTION_START_DEMO -> {
                val now = System.currentTimeMillis()
                val startMillis = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, now)
                    .takeIf { it > 0L } ?: now
                val targetMillis = intent.getLongExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, 0L)
                    .takeIf { it > startMillis } ?: (startMillis + 15_000L)

                if (isDemoSession &&
                    rampJob?.isActive == true &&
                    abs(activeSessionTargetMillis - targetMillis) < 3_000L
                ) {
                    if (!WakeAlarmActivity.isCurrentlyVisible) {
                        ensureScreenAwakeFallback()
                    }
                    return START_NOT_STICKY
                }

                isDemoSession = true
                _runtimeState.value = _runtimeState.value.copy(
                    phase = WakePhase.LIGHT_RAMPING,
                    alarmTimeLabel = "15秒演示"
                )
                startAsForeground(
                    buildFullScreenWakeNotification(
                        title = "微光 · 15 秒屏幕日出演示",
                        body = "1600K 深红 → 5600K 晨白"
                    )
                )
                if (!WakeAlarmActivity.isCurrentlyVisible && Settings.canDrawOverlays(this)) {
                    runCatching { startActivity(createWakeActivityIntent()) }
                }
                acquireCpuWakeLock(timeoutMs = 2 * 60 * 1000L)
                serviceScope.launch {
                    val config = repository.getAlarmConfig()
                    runSunriseRamp(config, startMillis = startMillis, targetMillis = targetMillis)
                }
            }

            ACTION_NOTIFY_ACTIVITY_VISIBLE -> {
                // WakeAlarmActivity 已成功显示在锁屏前台，立即收起悬浮窗兜底层避免双窗口重叠
                overlayController.hide()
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
        activeSessionTargetMillis = effectiveTarget

        // 1. 【关键修复】先同步把 _runtimeState 置为 LIGHT_RAMPING，再拉起界面！
        val initialHp = headphoneGuard.refresh()
        val initialRemaining = ((effectiveTarget - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt()
        _runtimeState.value = WakeRuntimeState(
            phase = WakePhase.LIGHT_RAMPING,
            progress = ((System.currentTimeMillis() - effectiveStart).coerceAtLeast(0L).toFloat() / totalSpanMs.toFloat()).coerceIn(0f, 1f),
            currentTorchLevel = 1,
            maxTorchLevel = maxLevel,
            lightSourceMode = config.lightSourceMode,
            curveType = config.curveType,
            headphoneConnected = initialHp.isConnected,
            headphoneName = initialHp.deviceName,
            alarmTimeLabel = if (isDemoSession) "15秒演示" else config.formattedTime(),
            remainingSecondsToAlarm = initialRemaining
        )

        // 2. 屏幕日出模式：首条前台通知已在 0ms 携带 FullScreenIntent，此处仅启动唤醒锁与界面兜底接力
        if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
            if (!WakeAlarmActivity.isCurrentlyVisible) {
                scheduleWakeHandoffFallback(
                    title = "微光 · 屏幕日出已点亮",
                    body = "1600K 深红 → 5600K 晨白正在渐亮"
                )
            } else {
                acquirePhysicalScreenWakeLock()
            }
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

        if (!WakeAlarmActivity.isCurrentlyVisible) {
            wakeScreenAndLaunchActivity(
                title = "早安 · ${config.label}",
                body = if (hp.isConnected) "日出已达峰值 · 耳机轻柔响铃中" else "日出已达峰值 · 未接耳机已保持静音"
            )
            if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE && overlayController.isShowing) {
                overlayController.showOrUpdate(peakState)
            }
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
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(0, "关闭微光", dismissPending)
            .build()
    }

    private fun scheduleWakeHandoffFallback(title: String, body: String) {
        val wakeIntent = createWakeActivityIntent()
        serviceScope.launch {
            delay(350L)
            acquirePhysicalScreenWakeLock()
            if (!WakeAlarmActivity.isCurrentlyVisible) {
                runCatching { startActivity(wakeIntent) }
            }
            delay(400L)
            ensureScreenAwakeFallback()
            delay(850L)
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive && _runtimeState.value.phase != WakePhase.IDLE) {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val fsiNotification = buildFullScreenWakeNotification(title, body)
                manager.cancel(NOTIFICATION_ID_FULLSCREEN)
                manager.notify(NOTIFICATION_ID_FULLSCREEN, fsiNotification)
                delay(200L)
                acquirePhysicalScreenWakeLock()
                if (!WakeAlarmActivity.isCurrentlyVisible) {
                    runCatching { startActivity(wakeIntent) }
                }
            }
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
        rampJob?.cancel()
        audioPlayer.stop()
        vibrationEngine.stop()
        cancelFullScreenNotification()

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
                val remSec = ((target - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt()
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
                if (remSec <= 0) break
                delay(1000L)
            }
            enterPeakAlarmPhase(config)
        }
    }

    private fun dismissAllAndStop() {
        rampJob?.cancel()
        rampJob = null
        activeSessionTargetMillis = -1L
        audioPlayer.stop()
        vibrationEngine.stop()
        torchController.turnOff()
        overlayController.hide()
        cancelFullScreenNotification()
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
        cancelFullScreenNotification()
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
