package com.dawnwake.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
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
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Shield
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
import com.dawnwake.app.data.WakeAlarmConfig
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
    private lateinit var vibrationEngine: MicroVibrationEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = AlarmRepository(applicationContext)
        alarmScheduler = AlarmScheduler(applicationContext)
        torchController = TorchController(applicationContext)
        headphoneGuard = HeadphoneRouteGuard(applicationContext)
        vibrationEngine = MicroVibrationEngine(applicationContext)
        headphoneGuard.startMonitoring()

        setContent {
            DawnWakeTheme {
                DawnWakeRoot()
            }
        }
    }

    override fun onDestroy() {
        torchController.turnOff()
        vibrationEngine.stop()
        headphoneGuard.stopMonitoring()
        super.onDestroy()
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
        var selectedTab by remember { mutableIntStateOf(0) }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            guardSnapshot = PermissionGuardHelper.inspect(this)
            headphoneGuard.refresh()
        }

        // 从系统设置页返回时自动刷新体检状态与耳机状态
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    guardSnapshot = PermissionGuardHelper.inspect(this@MainActivity)
                    headphoneGuard.refresh()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

        Scaffold(
            containerColor = palette.surfaceBase,
            bottomBar = {
                NavigationBar(
                    containerColor = palette.surfaceElevated
                ) {
                    val tabs = listOf(
                        Triple(0, "闹钟", Icons.Rounded.Alarm),
                        Triple(1, "调光测试", Icons.Rounded.FlashlightOn),
                        Triple(2, "次日守护", Icons.Rounded.Shield)
                    )
                    tabs.forEach { (idx, label, icon) ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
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
                        guardSnapshot = guardSnapshot,
                        onUpdateConfig = saveAndSchedule,
                        onDismissActiveWake = {
                            startService(
                                Intent(this@MainActivity, WakeForegroundService::class.java).apply {
                                    action = WakeForegroundService.ACTION_DISMISS
                                }
                            )
                        },
                        onNavigateToGuard = { selectedTab = 2 }
                    )

                    1 -> LightTestScreen(
                        config = config,
                        runtimeState = runtimeState,
                        torchInfo = torchController.hardwareInfo,
                        headphoneStatus = headphoneStatus,
                        onSetManualTorchLevel = { level -> torchController.setTorchLevel(level) },
                        onStart15SecDemo = {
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
                        onPlayQuietVibrationTest = { amp ->
                            vibrationEngine.playQuietTest(amp)
                        }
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
