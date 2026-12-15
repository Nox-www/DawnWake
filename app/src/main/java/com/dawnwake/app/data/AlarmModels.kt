package com.dawnwake.app.data

import com.dawnwake.app.R

/**
 * 光唤醒光源模式（默认：屏幕日出光 1600K→5600K 无级亮度）
 */
enum class LightSourceMode(
    val title: String,
    val subtitle: String
) {
    SCREEN_SUNRISE(
        title = "屏幕日出光（推荐）",
        subtitle = "1600K 深红 → 5600K 晨白无级调光，宿舍床帘柔和零漏光"
    ),
    TORCH_FLASH(
        title = "手电筒 4 档光",
        subtitle = "背面闪光灯按曲线 1→4 档递增（适合手机屏幕朝下放）"
    )
}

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
        scienceNote = "依据人眼对光强的对数感知规律（Weber-Fechner Law），前段 1600K 微光持续更久温和抑制褪黑素，临近醒来时平滑加速至峰值。"
    ),
    CIRCADIAN_SIGMOID(
        title = "生物钟温和",
        subtitle = "皮质醇觉醒 S 型曲线 · 浅睡友好",
        scienceNote = "模拟晨间皮质醇觉醒反应（CAR）的 S 型节律，起步极缓、中段平稳过渡、尾段柔和收束，适合浅睡敏感人群。"
    ),
    PHYSICAL_LINEAR(
        title = "物理等距",
        subtitle = "亮度与色温按时间匀速递增",
        scienceNote = "将唤醒窗口按物理时间线性均匀递增至 100% 峰值。"
    )
}

/**
 * 10 首内置高品质原创柔和音色 + 自定义本地 MP3 导入
 */
enum class AlarmSoundPreset(
    val title: String,
    val category: String,
    val subtitle: String,
    val rawResId: Int?
) {
    RHODES_DAWN("晨曦电钢", "器乐", "温暖 FM 电钢和弦与轻柔颤音", R.raw.sound_01_rhodes_dawn),
    CELTIC_HARP("竖琴晨露", "器乐", "清透拨弦竖琴琶音与大厅混响", R.raw.sound_02_celtic_harp),
    KALIMBA_GLOW("拇指琴微光", "器乐", "木质共鸣箱拨片音色，温柔不刺耳", R.raw.sound_03_kalimba_glow),
    MORNING_GUITAR("晨光木吉他", "器乐", "尼龙弦指弹分解和弦，自然放松", R.raw.sound_04_morning_guitar),
    SINGING_BOWL("喜马拉雅颂钵", "疗愈", "悠长泛音共振，深度温和唤醒", R.raw.sound_05_singing_bowl),
    CELESTA_BOX("水晶八音盒", "器乐", "钢片琴般晶莹剔透的轻盈旋律", R.raw.sound_06_celesta_box),
    AURORA_PAD("极光暖合成器", "疗愈", "慢速呼吸式模拟合成器铺底", R.raw.sound_07_aurora_pad),
    FOREST_BIRDS("林间晨鸟", "自然", "清晨树林清脆鸟啼与微风铺底", R.raw.sound_08_forest_birds),
    RAIN_CHIMES("细雨风铃", "自然", "柔和细雨白噪伴随远处玻璃风铃", R.raw.sound_09_rain_chimes),
    WARM_MARIMBA("木琴节拍", "器乐", "轻快温暖的木琴律动", R.raw.sound_10_warm_marimba),
    CUSTOM_MP3("本地铃声", "自定义", "支持多选 MP3、M4A、WAV 等音频", null)
}

/**
 * 震动频率与节律模式
 */
enum class VibrationPatternMode(
    val title: String,
    val subtitle: String
) {
    FOLLOW_MELODY("跟随旋律起伏（推荐）", "震动频率与强弱实时贴合当前铃声或 MP3 节奏"),
    MICRO_HEARTBEAT("极微心跳脉冲", "短促双轻点 + 长静默，最大限度消除床板共振"),
    GENTLE_BREATH("舒缓呼吸波", "慢节奏渐强渐弱呼吸感，柔和提醒")
}

data class TorchLevelStep(
    val level: Int,
    val maxLevel: Int,
    val startFraction: Float,
    val endFraction: Float,
    val startMinuteOffset: Float,
    val endMinuteOffset: Float
)

data class WakeAlarmConfig(
    val id: Int = 1,
    val hour: Int = 7,
    val minute: Int = 0,
    val enabled: Boolean = false,
    val repeatDays: Set<Int> = setOf(1, 2, 3, 4, 5),
    val lightSourceMode: LightSourceMode = LightSourceMode.SCREEN_SUNRISE,
    val lightDurationMinutes: Int = 30,
    val curveType: LightCurveType = LightCurveType.NATURAL_SUNRISE,
    val headphoneAudioEnabled: Boolean = true,
    val soundPreset: AlarmSoundPreset = AlarmSoundPreset.RHODES_DAWN,
    val customAudioUri: String? = null,
    val customAudioName: String? = null,
    val autoHeadphoneVolumePercent: Int = 35,
    val audioFadeInSeconds: Int = 25,
    val microVibrationEnabled: Boolean = true,
    val vibrationMode: VibrationPatternMode = VibrationPatternMode.FOLLOW_MELODY,
    val vibrationAmplitude: Int = 24,
    val vibrationChildLock: Boolean = false,
    val label: String = "微光唤醒",
    val customAudioTracks: List<CustomAudioTrack> = emptyList(),
    val shuffleCustomAudio: Boolean = false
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
    val lightSourceMode: LightSourceMode = LightSourceMode.SCREEN_SUNRISE,
    val curveType: LightCurveType = LightCurveType.NATURAL_SUNRISE,
    val headphoneConnected: Boolean = false,
    val headphoneName: String? = null,
    val alarmTimeLabel: String = "07:00",
    val remainingSecondsToAlarm: Int = 0
)
