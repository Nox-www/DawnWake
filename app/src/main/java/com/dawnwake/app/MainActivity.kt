package com.dawnwake.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dawnwake.app.data.AlarmRepository
import com.dawnwake.app.data.AlarmSoundPreset
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.engine.HeadphoneOnlyAlarmPlayer
import com.dawnwake.app.engine.HeadphoneRouteGuard
import com.dawnwake.app.engine.MicroVibrationEngine
import com.dawnwake.app.engine.TorchController
import com.dawnwake.app.scheduler.AlarmScheduler
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.system.PermissionGuardHelper
import com.dawnwake.app.ui.screens.GuardCenterScreen
import com.dawnwake.app.ui.screens.LightTestScreen
import com.dawnwake.app.ui.screens.WakeHomeScreen
import com.dawnwake.app.ui.theme.DawnWakeTheme
import com.dawnwake.app.ui.theme.LocalDawnPalette
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repository: AlarmRepository
    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var torchController: TorchController
    private lateinit var headphoneGuard: HeadphoneRouteGuard
    private lateinit var previewAudioPlayer: HeadphoneOnlyAlarmPlayer
    private lateinit var vibrationEngine: MicroVibrationEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = AlarmRepository(applicationContext)
        alarmScheduler = AlarmScheduler(applicationContext)
        torchController = TorchController(applicationContext)
        headphoneGuard = HeadphoneRouteGuard(applicationContext)
        previewAudioPlayer = HeadphoneOnlyAlarmPlayer(applicationContext, headphoneGuard)
        vibrationEngine = MicroVibrationEngine(applicationContext)

        setContent {
            DawnWakeTheme {
                DawnWakeRoot()
            }
        }
    }

    override fun onDestroy() {
        previewAudioPlayer.stop()
        torchController.turnOff()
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
    private fun DawnWakeRoot() {
        val palette = LocalDawnPalette.current
        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current

        val config by repository.alarmConfigFlow.collectAsState(initial = WakeAlarmConfig())
        val runtimeState by WakeForegroundService.runtimeState.collectAsState()
        val headphoneStatus by headphoneGuard.status.collectAsState()

        var guardSnapshot by remember { mutableStateOf(PermissionGuardHelper.inspect(this)) }
        var mediaVolPct by remember { mutableIntStateOf(previewAudioPlayer.currentMediaVolumePercent()) }
        var isPreviewPlaying by remember { mutableStateOf(false) }
        var selectedTab by remember { mutableIntStateOf(0) }

        val stopPreview: () -> Unit = {
            previewAudioPlayer.stop()
            vibrationEngine.stop()
            isPreviewPlaying = false
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            guardSnapshot = PermissionGuardHelper.inspect(this)
            headphoneGuard.refresh()
        }

        val saveAndSchedule: (WakeAlarmConfig) -> Unit = { updated ->
            scope.launch {
                repository.saveAlarmConfig(updated)
                if (updated.enabled) {
                    alarmScheduler.schedule(updated)
                } else {
                    alarmScheduler.cancel(updated.id)
                }
            }
        }

        val audioPickerLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val fileName = resolveDisplayName(uri)
                stopPreview()
                saveAndSchedule(
                    config.copy(
                        soundPreset = AlarmSoundPreset.CUSTOM_MP3,
                        customAudioUri = uri.toString(),
                        customAudioName = fileName
                    )
                )
            }
        }

        val togglePreviewSound: () -> Unit = {
            if (isPreviewPlaying) {
                stopPreview()
            } else if (headphoneGuard.isConnectedNow()) {
                isPreviewPlaying = true
                if (config.microVibrationEnabled) {
                    vibrationEngine.startWakeVibration(
                        scope = scope,
                        mode = config.vibrationMode,
                        amplitude = config.vibrationAmplitude
                    )
                }
                previewAudioPlayer.start(
                    scope = scope,
                    preset = config.soundPreset,
                    customAudioUri = config.customAudioUri,
                    fadeInSeconds = 2,
                    autoVolumePercent = 0,
                    onMelodyEnergy = { energy ->
                        if (config.microVibrationEnabled) {
                            vibrationEngine.feedMelodyEnergy(energy)
                        }
                    }
                )
            }
        }

        DisposableEffect(lifecycleOwner) {
            headphoneGuard.startMonitoring(onHeadphoneLost = {
                stopPreview()
            })
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    guardSnapshot = PermissionGuardHelper.inspect(this@MainActivity)
                    headphoneGuard.refresh()
                    mediaVolPct = previewAudioPlayer.currentMediaVolumePercent()
                } else if (event == Lifecycle.Event.ON_PAUSE) {
                    stopPreview()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        Scaffold(
            containerColor = palette.surfaceBase,
            bottomBar = {
                NavigationBar(
                    containerColor = palette.surfaceElevated
                ) {
                    val tabs = listOf(
                        Triple(0, "闹钟", Icons.Rounded.Alarm),
                        Triple(1, "设备自测", Icons.Rounded.Tune),
                        Triple(2, "次日守护", Icons.Rounded.Shield)
                    )
                    tabs.forEach { (idx, label, icon) ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = {
                                if (selectedTab != idx) stopPreview()
                                selectedTab = idx
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = palette.dawnAmber,
                                selectedTextColor = palette.dawnAmber,
                                unselectedIconColor = palette.textSecondary,
                                unselectedTextColor = palette.textSecondary,
                                indicatorColor = palette.dawnAmberSoft
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> WakeHomeScreen(
                        config = config,
                        runtimeState = runtimeState,
                        torchInfo = torchController.hardwareInfo,
                        headphoneStatus = headphoneStatus,
                        mediaVolumePercent = mediaVolPct,
                        isPreviewPlaying = isPreviewPlaying,
                        guardSnapshot = guardSnapshot,
                        onUpdateConfig = { updated ->
                            if (updated.soundPreset != config.soundPreset ||
                                updated.vibrationMode != config.vibrationMode
                            ) {
                                stopPreview()
                            }
                            saveAndSchedule(updated)
                        },
                        onPickCustomAudio = {
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        onTogglePreviewSound = togglePreviewSound,
                        onDismissActiveWake = {
                            startService(
                                Intent(this@MainActivity, WakeForegroundService::class.java).apply {
                                    action = WakeForegroundService.ACTION_DISMISS
                                }
                            )
                        },
                        onNavigateToLab = {
                            stopPreview()
                            selectedTab = 1
                        },
                        onNavigateToGuard = {
                            stopPreview()
                            selectedTab = 2
                        }
                    )

                    1 -> LightTestScreen(
                        config = config,
                        runtimeState = runtimeState,
                        torchInfo = torchController.hardwareInfo,
                        headphoneStatus = headphoneStatus,
                        mediaVolumePercent = mediaVolPct,
                        isPreviewPlaying = isPreviewPlaying,
                        onSetManualTorchLevel = { level -> torchController.setTorchLevel(level) },
                        onStart15SecDemo = {
                            stopPreview()
                            ContextCompat.startForegroundService(
                                this@MainActivity,
                                Intent(this@MainActivity, WakeForegroundService::class.java).apply {
                                    action = WakeForegroundService.ACTION_START_DEMO
                                }
                            )
                        },
                        onStopDemo = {
                            startService(
                                Intent(this@MainActivity, WakeForegroundService::class.java).apply {
                                    action = WakeForegroundService.ACTION_DISMISS
                                }
                            )
                        },
                        onUpdateVibrationAmplitude = { amp ->
                            saveAndSchedule(config.copy(vibrationAmplitude = amp))
                        },
                        onToggleVibrationChildLock = { locked ->
                            saveAndSchedule(config.copy(vibrationChildLock = locked))
                        },
                        onPlayVibrationTest = {
                            stopPreview()
                            vibrationEngine.playPreviewTest(
                                scope = scope,
                                mode = config.vibrationMode,
                                amplitude = config.vibrationAmplitude
                            )
                        },
                        onTogglePreviewSound = togglePreviewSound
                    )

                    2 -> GuardCenterScreen(
                        snapshot = guardSnapshot,
                        onActionClick = { id ->
                            when (id) {
                                "exact_alarm" -> PermissionGuardHelper.openExactAlarmSettings(this@MainActivity)
                                "battery_opt" -> PermissionGuardHelper.openIgnoreBatteryOptimization(this@MainActivity)
                                "notifications" -> permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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
        }
    }
}
