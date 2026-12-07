package com.dawnwake.app.engine

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 极微静音震动引擎（3 米外不可闻设计）
 *
 * 传统闹钟震动在桌面会产生强烈的低频共振噪音。本引擎通过：
 * 1. 将硬件线性马达振幅压低至极微区间（默认 24 / 255 ≈ 9.4%，范围 10..60）
 * 2. 采用极短脉冲（85ms 轻触）+ 长静默（1500ms）的低占空比节律，避免持续共振嗡鸣
 * 3. 在不支持振幅调节的老旧设备上退化为最短单次点击，绝不使用高强度连震
 */
class MicroVibrationEngine(context: Context) {

    private val vibrator: Vibrator = run {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    }

    val supportsAmplitudeControl: Boolean
        get() = vibrator.hasVibrator() && vibrator.hasAmplitudeControl()

    /**
     * 启动持续的极微唤醒触觉脉冲
     */
    fun startMicroWakePulse(amplitude: Int = DEFAULT_AMPLITUDE) {
        if (!vibrator.hasVibrator()) return
        stop()

        val safeAmp = amplitude.coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE)
        val attrs = VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_ALARM)
            .build()

        val effect = if (vibrator.hasAmplitudeControl()) {
            // 节律：停顿 300ms -> 极轻触 85ms -> 停顿 220ms -> 极轻触 65ms -> 长静默 1600ms
            // 双轻点心跳感，床边可感知，3 米外无共振噪音
            VibrationEffect.createWaveform(
                longArrayOf(300L, 85L, 220L, 65L, 1600L),
                intArrayOf(0, safeAmp, 0, (safeAmp * 0.85f).toInt().coerceAtLeast(MIN_AMPLITUDE), 0),
                0
            )
        } else {
            VibrationEffect.createWaveform(
                longArrayOf(400L, 45L, 1800L),
                0
            )
        }

        vibrator.vibrate(effect, attrs)
    }

    /**
     * 3 米静音自测：播放 2 组极微触觉脉冲供用户实地验证听不见
     */
    fun playQuietTest(amplitude: Int = DEFAULT_AMPLITUDE) {
        if (!vibrator.hasVibrator()) return
        stop()

        val safeAmp = amplitude.coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE)
        val attrs = VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_TOUCH)
            .build()

        val effect = if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(
                longArrayOf(0L, 85L, 220L, 65L, 900L, 85L, 220L, 65L),
                intArrayOf(
                    0,
                    safeAmp,
                    0,
                    (safeAmp * 0.85f).toInt().coerceAtLeast(MIN_AMPLITUDE),
                    0,
                    safeAmp,
                    0,
                    (safeAmp * 0.85f).toInt().coerceAtLeast(MIN_AMPLITUDE)
                ),
                -1
            )
        } else {
            VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
        }

        vibrator.vibrate(effect, attrs)
    }

    fun stop() {
        runCatching { vibrator.cancel() }
    }

    companion object {
        const val MIN_AMPLITUDE = 10
        const val DEFAULT_AMPLITUDE = 24 // 约 9.4% 强度，OPPO X 轴线性马达下极轻柔
        const val MAX_AMPLITUDE = 60     // 上限锁死在 60/255（23.5%），杜绝误调成强震
    }
}
