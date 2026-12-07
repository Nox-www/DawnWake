package com.dawnwake.app.engine

import com.dawnwake.app.data.LightCurveType
import com.dawnwake.app.data.TorchLevelStep
import kotlin.math.exp
import kotlin.math.ln

/**
 * 光唤醒生物钟 & 物理曲线计算引擎
 *
 * 针对 OPPO Find X8 Ultra 等仅支持 4 档手电筒（或任意 N 档）的硬件，
 * 将连续的生理光强曲线反解为最优的离散档位切换时间表。
 */
object LightCurveEngine {

    private const val EXPONENTIAL_ALPHA = 3.2 // 契合 Weber-Fechner 对数感知与日出照度指数曲线
    private const val SIGMOID_K = 7.5

    /**
     * 计算归一化进度 progress ∈ [0, 1] 对应的理想连续光强 ∈ [0, 1]
     */
    fun continuousIntensity(progress: Float, curveType: LightCurveType): Float {
        val p = progress.coerceIn(0f, 1f)
        return when (curveType) {
            LightCurveType.NATURAL_SUNRISE -> {
                val num = exp(EXPONENTIAL_ALPHA * p) - 1.0
                val den = exp(EXPONENTIAL_ALPHA) - 1.0
                (num / den).toFloat().coerceIn(0f, 1f)
            }
            LightCurveType.CIRCADIAN_SIGMOID -> {
                val raw = 1.0 / (1.0 + exp(-SIGMOID_K * (p - 0.55)))
                val minVal = 1.0 / (1.0 + exp(-SIGMOID_K * (0.0 - 0.55)))
                val maxVal = 1.0 / (1.0 + exp(-SIGMOID_K * (1.0 - 0.55)))
                ((raw - minVal) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f)
            }
            LightCurveType.PHYSICAL_LINEAR -> p
        }
    }

    /**
     * 根据设备硬件最大档位（OPPO Find X8 Ultra = 4）与窗口时长，生成精确的离散档位时间表。
     *
     * 原理：对于 NATURAL_SUNRISE，将理想光强范围 (0, 1] 均分给 1..maxLevel 档，
     * 通过反函数求解每档的切换时间点，从而使「低档微光持续时间更长、高档逐步加速」，
     * 避免早期突然过亮惊醒。
     */
    fun buildTorchSchedule(
        maxLevel: Int,
        durationMinutes: Int,
        curveType: LightCurveType
    ): List<TorchLevelStep> {
        val levels = maxLevel.coerceAtLeast(1)
        if (levels == 1) {
            return listOf(
                TorchLevelStep(
                    level = 1,
                    maxLevel = 1,
                    startFraction = 0f,
                    endFraction = 1f,
                    startMinuteOffset = 0f,
                    endMinuteOffset = durationMinutes.toFloat()
                )
            )
        }

        // 计算每个档位的边界进度 [0 = b_0, b_1, ..., b_levels = 1]
        val boundaries = FloatArray(levels + 1)
        boundaries[0] = 0f
        boundaries[levels] = 1f

        for (i in 1 until levels) {
            val targetNormalized = i.toDouble() / levels.toDouble()
            boundaries[i] = when (curveType) {
                LightCurveType.NATURAL_SUNRISE -> {
                    // 求解 (e^(αp) - 1)/(e^α - 1) = targetNormalized
                    // 针对 4 档：约为 0.0 -> 0.43 -> 0.70 -> 0.88 -> 1.00
                    val eAlpha = exp(EXPONENTIAL_ALPHA)
                    val p = ln(1.0 + targetNormalized * (eAlpha - 1.0)) / EXPONENTIAL_ALPHA
                    p.toFloat().coerceIn(0.05f, 0.96f)
                }
                LightCurveType.CIRCADIAN_SIGMOID -> {
                    // 二分求解 S 曲线反函数
                    invertMonotonic(targetNormalized.toFloat()) { x ->
                        continuousIntensity(x, LightCurveType.CIRCADIAN_SIGMOID)
                    }
                }
                LightCurveType.PHYSICAL_LINEAR -> targetNormalized.toFloat()
            }
        }

        return (1..levels).map { level ->
            val start = boundaries[level - 1]
            val end = boundaries[level]
            TorchLevelStep(
                level = level,
                maxLevel = levels,
                startFraction = start,
                endFraction = end,
                startMinuteOffset = start * durationMinutes,
                endMinuteOffset = end * durationMinutes
            )
        }
    }

    /**
     * 给定当前进度 progress ∈ [0, 1]，返回应当开启的手电筒硬件档位 [1..maxLevel]
     */
    fun torchLevelForProgress(
        progress: Float,
        maxLevel: Int,
        curveType: LightCurveType
    ): Int {
        val schedule = buildTorchSchedule(maxLevel, durationMinutes = 30, curveType = curveType)
        val p = progress.coerceIn(0f, 1f)
        if (p >= 1f) return maxLevel.coerceAtLeast(1)
        return schedule.firstOrNull { p >= it.startFraction && p < it.endFraction }?.level
            ?: maxLevel.coerceAtLeast(1)
    }

    private fun invertMonotonic(target: Float, fn: (Float) -> Float): Float {
        var lo = 0f
        var hi = 1f
        repeat(24) {
            val mid = (lo + hi) * 0.5f
            if (fn(mid) < target) lo = mid else hi = mid
        }
        return (lo + hi) * 0.5f
    }
}
