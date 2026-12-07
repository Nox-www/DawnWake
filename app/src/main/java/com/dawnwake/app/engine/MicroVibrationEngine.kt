package com.dawnwake.app.engine

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.dawnwake.app.data.VibrationPatternMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 线性马达震动引擎（支持 10~255 全范围开放 + 跟随旋律实时变频震动）
 *
 * - FOLLOW_MELODY：实时接收铃声/MP3 的旋律能量（0f..1f），将音符起伏映射为线性马达的脉冲频率与细腻强弱。
 * - MICRO_HEARTBEAT：经典 3 米外不可闻短脉冲双轻点。
 * - GENTLE_BREATH：舒缓呼吸渐强渐弱波。
 */
class MicroVibrationEngine(context: Context) {

    private val vibrator: Vibrator = run {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    }

    private var melodyDriverJob: Job? = null
    @Volatile
    private var latestMelodyEnergy: Float = 0f
    @Volatile
    private var hasExternalMelodyFeed: Boolean = false

    val supportsAmplitudeControl: Boolean
        get() = vibrator.hasVibrator() && vibrator.hasAmplitudeControl()

    /**
     * 供音频播放器实时推送当前旋律能量（0f..1f）
     */
    fun feedMelodyEnergy(energy: Float) {
        hasExternalMelodyFeed = true
        latestMelodyEnergy = energy.coerceIn(0f, 1f)
    }

    /**
     * 启动唤醒震动
     */
    fun startWakeVibration(
        scope: CoroutineScope,
        mode: VibrationPatternMode,
        amplitude: Int
    ) {
        if (!vibrator.hasVibrator()) return
        stop()

        val safeAmp = amplitude.coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE)
        val attrs = VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_ALARM)
            .build()

        when (mode) {
            VibrationPatternMode.FOLLOW_MELODY -> {
                startMelodySyncedLoop(scope, safeAmp, attrs)
            }

            VibrationPatternMode.MICRO_HEARTBEAT -> {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(
                        longArrayOf(300L, 85L, 220L, 65L, 1600L),
                        intArrayOf(0, safeAmp, 0, (safeAmp * 0.8f).toInt().coerceAtLeast(MIN_AMPLITUDE), 0),
                        0
                    )
                } else {
                    VibrationEffect.createWaveform(longArrayOf(400L, 50L, 1700L), 0)
                }
                vibrator.vibrate(effect, attrs)
            }

            VibrationPatternMode.GENTLE_BREATH -> {
                val low = (safeAmp * 0.35f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                val mid = (safeAmp * 0.68f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(
                        longArrayOf(400L, 140L, 160L, 180L, 160L, 140L, 1200L),
                        intArrayOf(0, low, mid, safeAmp, mid, low, 0),
                        0
                    )
                } else {
                    VibrationEffect.createWaveform(longArrayOf(400L, 120L, 1200L), 0)
                }
                vibrator.vibrate(effect, attrs)
            }
        }
    }

    /**
     * 旋律随动驱动循环：
     * 能量高于阈值时触发与旋律强度成比例的短促线性触感，并动态调节脉冲间隔（强音密、弱音疏）。
     */
    private fun startMelodySyncedLoop(
        scope: CoroutineScope,
        maxAmp: Int,
        attrs: VibrationAttributes
    ) {
        hasExternalMelodyFeed = false
        latestMelodyEnergy = 0f

        melodyDriverJob = scope.launch(Dispatchers.Default) {
            var prevEnergy = 0f
            var virtualTick = 0

            while (isActive) {
                val energy = if (hasExternalMelodyFeed) {
                    latestMelodyEnergy
                } else {
                    // 未戴耳机静音时，按虚拟五声旋律节拍轻柔律动，保证仍能温和唤醒
                    val pattern = floatArrayOf(0.85f, 0.25f, 0.65f, 0.20f, 0.95f, 0.15f, 0.10f, 0.10f)
                    pattern[virtualTick % pattern.size].also { virtualTick++ }
                }

                val isBeatOnset = energy > 0.22f && (energy >= prevEnergy - 0.08f)
                prevEnergy = energy

                if (isBeatOnset) {
                    val pulseAmp = (maxAmp * (0.35f + 0.65f * energy))
                        .toInt()
                        .coerceIn(MIN_AMPLITUDE, maxAmp)
                    val pulseMs = (42L + (energy * 75L).toLong()).coerceIn(40L, 120L)

                    val effect = if (vibrator.hasAmplitudeControl()) {
                        VibrationEffect.createOneShot(pulseMs, pulseAmp)
                    } else {
                        VibrationEffect.createOneShot(pulseMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                    runCatching { vibrator.vibrate(effect, attrs) }

                    // 旋律越强，间隔越紧凑；旋律舒缓时拉长留白
                    val restMs = (240L - (energy * 110L).toLong()).coerceIn(120L, 260L)
                    delay(pulseMs + restMs)
                } else {
                    delay(90L)
                }
            }
        }
    }

    /**
     * 实地试震：按用户当前所选模式与振幅播放约 2.5 秒演示
     */
    fun playPreviewTest(
        scope: CoroutineScope,
        mode: VibrationPatternMode,
        amplitude: Int
    ) {
        if (!vibrator.hasVibrator()) return
        stop()

        val safeAmp = amplitude.coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE)
        val attrs = VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_TOUCH)
            .build()

        when (mode) {
            VibrationPatternMode.FOLLOW_MELODY -> {
                // 演示一段 5 音符强弱律动（强-弱-中-强-收尾）
                val a1 = (safeAmp * 0.90f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                val a2 = (safeAmp * 0.50f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                val a3 = (safeAmp * 0.72f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                val a4 = safeAmp
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 80L, 160L, 55L, 180L, 70L, 150L, 100L, 220L, 50L),
                        intArrayOf(0, a1, 0, a2, 0, a3, 0, a4, 0, a2),
                        -1
                    )
                } else {
                    VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect, attrs)
            }

            VibrationPatternMode.MICRO_HEARTBEAT -> {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 85L, 220L, 65L, 900L, 85L, 220L, 65L),
                        intArrayOf(
                            0, safeAmp, 0, (safeAmp * 0.8f).toInt().coerceAtLeast(MIN_AMPLITUDE),
                            0, safeAmp, 0, (safeAmp * 0.8f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                        ),
                        -1
                    )
                } else {
                    VibrationEffect.createOneShot(50L, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect, attrs)
            }

            VibrationPatternMode.GENTLE_BREATH -> {
                val low = (safeAmp * 0.35f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                val mid = (safeAmp * 0.70f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 150L, 160L, 200L, 160L, 150L),
                        intArrayOf(0, low, mid, safeAmp, mid, low),
                        -1
                    )
                } else {
                    VibrationEffect.createOneShot(100L, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect, attrs)
            }
        }
    }

    fun stop() {
        melodyDriverJob?.cancel()
        melodyDriverJob = null
        hasExternalMelodyFeed = false
        latestMelodyEnergy = 0f
        runCatching { vibrator.cancel() }
    }

    companion object {
        const val MIN_AMPLITUDE = 10
        const val DEFAULT_AMPLITUDE = 24
        const val MAX_AMPLITUDE = 255 // 全面开放至硬件 100% 振幅，由儿童锁防止误触
    }
}
