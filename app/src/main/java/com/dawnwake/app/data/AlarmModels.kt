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
 * 闹钟铃声来源（内置常见音色 + 自定义 MP3 导入）
 */
enum class AlarmSoundPreset(
    val title: String,
    val subtitle: String
) {
    DAWN_CHIME("晨曦风铃", "柔和 C 大调五声风铃，清澈舒缓"),
    FOREST_BIRDS("林间鸟鸣", "清晨自然鸟啼啾鸣，渐进唤醒"),
    WARM_PIANO("柔和钢琴", "温暖电钢分解和弦，优雅不突兀"),
    OCEAN_BREEZE("海浪微风", "潮汐律动白噪与轻柔泛音"),
    SOFT_CLASSIC("经典轻蜂鸣", "传统闹钟滴答节奏，柔和降噪版"),
    CUSTOM_MP3("自定义本地音频（MP3）", "从手机导入任意 MP3 / M4A / WAV 音乐")
}

/**
 * 震动频率与节律模式
 */
enum class VibrationPatternMode(
    val title: String,
    val subtitle: String
) {
    FOLLOW_MELODY("跟随旋律起伏（推荐）", "震动频率与强弱实时贴合当前铃声或 MP3 的旋律节奏"),
    MICRO_HEARTBEAT("极微心跳脉冲", "短促双轻点 + 长静默，最大限度消除桌面共振"),
    GENTLE_BREATH("舒缓呼吸波", "慢节奏渐强渐弱呼吸感，柔和提醒")
}

/**
 * 手电筒单个档位的调度区间
 */
data class TorchLevelStep(
    val level: Int,
    val maxLevel: Int,
    val startFraction: Float,
    val endFraction: Float,
    val startMinuteOffset: Float,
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
    val repeatDays: Set<Int> = setOf(1, 2, 3, 4, 5),
    val lightDurationMinutes: Int = 30,
    val curveType: LightCurveType = LightCurveType.NATURAL_SUNRISE,
    val headphoneAudioEnabled: Boolean = true,
    val soundPreset: AlarmSoundPreset = AlarmSoundPreset.DAWN_CHIME,
    val customAudioUri: String? = null,
    val customAudioName: String? = null,
    val autoHeadphoneVolumePercent: Int = 35, // 0 = 不自动调整，1..100 = 仅耳机响铃时自动校准媒体音量
    val audioFadeInSeconds: Int = 25,
    val microVibrationEnabled: Boolean = true,
    val vibrationMode: VibrationPatternMode = VibrationPatternMode.FOLLOW_MELODY,
    val vibrationAmplitude: Int = 24,         // 开放全范围 10..255，默认 24（3米静音参考值）
    val vibrationChildLock: Boolean = false,  // 振幅儿童锁，防止误触滑块调成强震
    val label: String = "晨曦唤醒"
) {
    fun formattedTime(): String = "%02d:%02d".format(hour, minute)

    fun lightStartFormatted(): String {
        var totalMinutes = hour * 60 + minute - lightDurationMinutes
        if (totalMinutes < 0) totalMinutes += 24 * 60
        return "%02d:%02d".format(totalMinutes / 60, totalMinutes % 60)
    }
}

enum class WakePhase {
    IDLE,
    LIGHT_RAMPING,
    ALARM_RINGING
}

data class WakeRuntimeState(
    val phase: WakePhase = WakePhase.IDLE,
    val progress: Float = 0f,
    val currentTorchLevel: Int = 0,
    val maxTorchLevel: Int = 4,
    val headphoneConnected: Boolean = false,
    val headphoneName: String? = null,
    val alarmTimeLabel: String = "07:00",
    val remainingSecondsToAlarm: Int = 0
)
