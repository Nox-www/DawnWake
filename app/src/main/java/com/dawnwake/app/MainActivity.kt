package com.dawnwake.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawnwake.app.data.AlarmRepository
import com.dawnwake.app.data.AlarmSoundPreset
import com.dawnwake.app.data.CustomAudioTrack
import com.dawnwake.app.data.withImportedTracks
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.engine.HeadphoneOnlyAlarmPlayer
import com.dawnwake.app.engine.HeadphoneRouteGuard
import com.dawnwake.app.engine.MicroVibrationEngine
import com.dawnwake.app.scheduler.AlarmScheduler
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.system.PermissionGuardHelper
import com.dawnwake.app.ui.screens.SkyspaceMainScreen
import com.dawnwake.app.ui.theme.DawnWakeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MainActivity : ComponentActivity() {

    private lateinit var repository: AlarmRepository
    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var headphoneGuard: HeadphoneRouteGuard
    private lateinit var previewAudioPlayer: HeadphoneOnlyAlarmPlayer
    private lateinit var vibrationEngine: MicroVibrationEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = AlarmRepository(applicationContext)
        alarmScheduler = AlarmScheduler(applicationContext)
        headphoneGuard = HeadphoneRouteGuard(applicationContext)
        previewAudioPlayer = HeadphoneOnlyAlarmPlayer(applicationContext, headphoneGuard)
        vibrationEngine = MicroVibrationEngine(applicationContext)

        if (BuildConfig.DEBUG && intent?.getBooleanExtra(EXTRA_E2E_LOCKSCREEN_TEST, false) == true) {
            alarmScheduler.scheduleLockscreenWakeTest(delaySeconds = 8)
        }

        setContent {
            GlimmerRoot()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_E2E_LOCKSCREEN_TEST, false)) {
            alarmScheduler.scheduleLockscreenWakeTest(delaySeconds = 8)
        }
    }

    override fun onDestroy() {
        previewAudioPlayer.stop()
        vibrationEngine.stop()
        headphoneGuard.stopMonitoring()
        super.onDestroy()
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "已导入音频"
    }

    @Composable
    private fun GlimmerRoot() {
        val systemDark = isSystemInDarkTheme()
        var themeOverride by remember { mutableStateOf<Boolean?>(null) }
        val isDark = themeOverride ?: systemDark

        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current

        val config by repository.alarmConfigFlow.collectAsState(initial = WakeAlarmConfig())
        val runtimeState by WakeForegroundService.runtimeState.collectAsState()
        val headphoneStatus by headphoneGuard.status.collectAsState()

        var guardSnapshot by remember { mutableStateOf(PermissionGuardHelper.inspect(this)) }
        var playingPreset by remember { mutableStateOf<AlarmSoundPreset?>(null) }

        var previewUri by remember { mutableStateOf<String?>(null) }
        val stopPreview: () -> Unit = {
            previewUri = null
            previewAudioPlayer.stop()
            vibrationEngine.stop()
            playingPreset = null
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            guardSnapshot = PermissionGuardHelper.inspect(this)
            headphoneGuard.refresh()
        }

        val saveLock = remember { Mutex() }
        val saveAndSchedule: (WakeAlarmConfig) -> Unit = { updated ->
            scope.launch {
                saveLock.withLock {
                    val previous = repository.getAlarmConfig()
                    if (updated == previous) return@withLock
                    val needsSchedule = AlarmScheduler.needsReschedule(previous, updated)
                    val saved = if (needsSchedule && updated.enabled && alarmScheduler.schedule(updated) == null) {
                        Toast.makeText(this@MainActivity, "闹钟未开启，请在次日守护中检查精确闹钟权限", Toast.LENGTH_LONG).show()
                        updated.copy(enabled = false)
                    } else updated
                    if (needsSchedule && !saved.enabled) alarmScheduler.cancel(updated.id)
                    try {
                        repository.saveAlarmConfig(saved)
                    } catch (error: java.io.IOException) {
                        if (needsSchedule) alarmScheduler.schedule(previous)
                        Toast.makeText(this@MainActivity, "设置保存失败，请检查存储空间后重试", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        // Use the latest persisted model after the picker returns. It may have replaced
        // the Activity and the initial Compose snapshot may still contain defaults.
        suspend fun editLibrary(transform: (WakeAlarmConfig) -> WakeAlarmConfig): Int? {
            return try {
                saveLock.withLock {
                    val previous = repository.getAlarmConfig()
                    val edited = transform(previous)
                    if (edited != previous) {
                        repository.saveAlarmConfig(edited)
                        val kept = edited.customAudioTracks.mapTo(hashSetOf()) { it.uri }
                        withContext(Dispatchers.IO) {
                            previous.customAudioTracks.filterNot { it.uri in kept }.forEach {
                                runCatching {
                                    contentResolver.releasePersistableUriPermission(
                                        Uri.parse(it.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    )
                                }
                            }
                        }
                    }
                    edited.customAudioTracks.size - previous.customAudioTracks.size
                }
            } catch (error: java.io.IOException) {
                Toast.makeText(this@MainActivity, "铃声列表保存失败，请重试", Toast.LENGTH_LONG).show()
                null
            }
        }

        val audioPickerLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->
            if (uris.isNotEmpty()) {
                stopPreview()
                scope.launch {
                    val selected = uris.distinct()
                    val imported = withContext(Dispatchers.IO) {
                        selected.mapNotNull { uri ->
                            // Only keep durable grants: a temporary grant may be gone by morning.
                            runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                                CustomAudioTrack(uri.toString(), resolveDisplayName(uri))
                            }.getOrNull()
                        }
                    }
                    val added = if (imported.isEmpty()) 0 else {
                        editLibrary { it.withImportedTracks(imported) } ?: return@launch
                    }
                    val result = buildList {
                        if (added > 0) add("已添加 $added 首")
                        if (imported.size > added) add("已跳过 ${imported.size - added} 首重复铃声")
                        if (selected.size > imported.size) add("${selected.size - imported.size} 首无法保留访问权限，请从本机文件重新选择")
                    }
                    Toast.makeText(this@MainActivity, result.joinToString("，"), Toast.LENGTH_LONG).show()
                }
            }
        }

        DisposableEffect(lifecycleOwner) {
            headphoneGuard.startMonitoring()
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    guardSnapshot = PermissionGuardHelper.inspect(this@MainActivity)
                    headphoneGuard.refresh()
                } else if (event == Lifecycle.Event.ON_PAUSE) {
                    stopPreview()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        DawnWakeTheme(darkTheme = isDark) {
            SkyspaceMainScreen(
                config = config,
                runtimeState = runtimeState,
                headphoneStatus = headphoneStatus,
                guardSnapshot = guardSnapshot,
                playingPreset = playingPreset,
                previewUri = previewUri,
                onEditCustomAudio = { transform ->
                    stopPreview()
                    scope.launch { editLibrary(transform) }
                },
                isDarkTheme = isDark,
                onToggleThemePreview = { themeOverride = !isDark },
                onUpdateConfig = saveAndSchedule,
                onPickCustomAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                onPreviewSound = { preset, uri ->
                    if (playingPreset == preset && previewUri == uri) {
                        stopPreview()
                    } else {
                        stopPreview()
                        playingPreset = preset
                        previewUri = uri
                        previewAudioPlayer.start(
                            scope = scope,
                            preset = preset,
                            customAudioUri = uri,
                            fadeInSeconds = 1,
                            allowSpeakerForPreview = true, // 试听不限耳机，正式闹钟仍严格仅耳机
                            onMelodyEnergy = { energy ->
                                if (config.microVibrationEnabled) {
                                    vibrationEngine.feedMelodyEnergy(energy)
                                }
                            }
                        )
                    }
                },
                onStopPreviewSound = stopPreview,
                onPlayVibrationTest = {
                    stopPreview()
                    vibrationEngine.playPreviewTest(
                        scope = scope,
                        mode = config.vibrationMode,
                        amplitude = config.vibrationAmplitude
                    )
                },
                onStart15SecSunriseDemo = {
                    stopPreview()
                    ContextCompat.startForegroundService(
                        this@MainActivity,
                        Intent(this@MainActivity, WakeForegroundService::class.java).apply {
                            action = WakeForegroundService.ACTION_START_DEMO
                        }
                    )
                },
                onSchedule10SecLockscreenTest = {
                    stopPreview()
                    val ok = alarmScheduler.scheduleLockscreenWakeTest(10)
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "请立即按电源键熄屏，10 秒后检查能否进入日出页" else "请先开启「精确闹钟调度」权限",
                        Toast.LENGTH_LONG
                    ).show()
                    if (ok) {
                        moveTaskToBack(true)
                    }
                },
                onDismissActiveWake = {
                    startService(
                        Intent(this@MainActivity, WakeForegroundService::class.java).apply {
                            action = WakeForegroundService.ACTION_DISMISS
                        }
                    )
                },
                onRefreshGuard = {
                    guardSnapshot = PermissionGuardHelper.inspect(this@MainActivity)
                    headphoneGuard.refresh()
                },
                onGuardActionClick = { id ->
                    when (id) {
                        "exact_alarm" -> PermissionGuardHelper.openExactAlarmSettings(this@MainActivity)
                        "battery_opt" -> PermissionGuardHelper.openIgnoreBatteryOptimization(this@MainActivity)
                        "notifications" -> permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        "overlay" -> PermissionGuardHelper.openOverlaySettings(this@MainActivity)
                        "alarm_channel" -> PermissionGuardHelper.openAlarmChannelSettings(this@MainActivity)
                        "fullscreen_intent" -> PermissionGuardHelper.openFullScreenIntentSettings(this@MainActivity)
                        "bluetooth" -> permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        "accessibility" -> PermissionGuardHelper.openAccessibilitySettings(this@MainActivity)
                    }
                },
                onOpenColorOsAutoStart = { PermissionGuardHelper.openColorOsAutoStart(this@MainActivity) },
                onOpenAppDetails = { PermissionGuardHelper.openAppDetails(this@MainActivity) }
            )
        }
    }

    companion object {
        const val EXTRA_E2E_LOCKSCREEN_TEST = "e2e_lockscreen_test"
    }
}
