package com.dawnwake.app.data

/**
 * 光唤醒递增曲线类型
 */
enum class LightCurveType(
    val title: String,
    val subtitle: String,
    val scienceNote: String
) {
    NATURAL_SUNRISE(
        title = "自然日出（推荐）",
        subtitle = "韦伯-费希纳对数感知 · 前慢后快",
        scienceNote = "依据人眼对光强的对数感知规律（Weber-Fechner Law），1 档微光持续最长（约 43% 时长）温和抑制褪黑素，临近醒来时逐级加速至峰值，最贴近真实日出。"
    ),
    CIRCADIAN_SIGMOID(
        title = "生物钟温和",
        subtitle = "皮质醇觉醒 S 型曲线 · 浅睡友好",
        scienceNote = "模拟晨间皮质醇觉醒反应（CAR）的 S 型节律，起步极缓、中段平稳过渡、尾段提早稳定在最高档，适合对光线变化敏感的浅睡人群。"
    ),
    PHYSICAL_LINEAR(
        title = "物理等距",
        subtitle = "各档位时间均分",
        scienceNote = "将唤醒窗口按物理时间均匀切分给每个手电筒档位（例如 4 档各占 25% 时长）。"
    )
}

/**
 * 手电筒单个档位的调度区间
 */
data class TorchLevelStep(
    val level: Int,
    val maxLevel: Int,
    val startFraction: Float, // [0f, 1f)
    val endFraction: Float,   // (0f, 1f]
    val startMinuteOffset: Float, // 距离启光开始的分钟数
    val endMinuteOffset: Float
)

/**
 * 单个光唤醒闹钟配置
 */
data class WakeAlarmConfig(
    val id: Int = 1,
    val hour: Int = 7,
    val minute: Int = 0,
    val enabled: Boolean = false,
    val repeatDays: Set<Int> = setOf(1, 2, 3, 4, 5), // 1=周一 .. 7=周日，空集合代表仅一次
    val lightDurationMinutes: Int = 30,              // 提前多少分钟开始光唤醒（默认30分钟）
    val curveType: LightCurveType = LightCurveType.NATURAL_SUNRISE,
    val screenWarmGlowEnabled: Boolean = true,       // 可选：屏幕暖光辅助填补4档手电筒阶跃感
    val headphoneAudioEnabled: Boolean = true,       // 仅耳机媒体通道响铃（绝不外放）
    val audioFadeInSeconds: Int = 25,                // 耳机铃声渐强时长
    val microVibrationEnabled: Boolean = true,       // 3米外不可闻的极微震动
    val vibrationAmplitude: Int = 24,                // 极微振幅 12..50（默认 24 / 255 ≈ 9.4%）
    val label: String = "晨曦唤醒"
) {
    fun formattedTime(): String = "%02d:%02d".format(hour, minute)

    fun lightStartFormatted(): String {
        var totalMinutes = hour * 60 + minute - lightDurationMinutes
        if (totalMinutes < 0) totalMinutes += 24 * 60
        return "%02d:%02d".format(totalMinutes / 60, totalMinutes % 60)
    }
}

/**
 * 当前运行中的唤醒阶段（用于 UI 与服务同步）
 */
enum class WakePhase {
    IDLE,
    LIGHT_RAMPING, // 正在执行闹钟前的渐亮光唤醒
    ALARM_RINGING  // 已到达闹钟时间（顶峰亮度 + 仅耳机音频 + 极微震动）
}

data class WakeRuntimeState(
    val phase: WakePhase = WakePhase.IDLE,
    val progress: Float = 0f,           // 0f..1f
    val currentTorchLevel: Int = 0,
    val maxTorchLevel: Int = 4,
    val headphoneConnected: Boolean = false,
    val headphoneName: String? = null,
    val alarmTimeLabel: String = "07:00",
    val remainingSecondsToAlarm: Int = 0
)
