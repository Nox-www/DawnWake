import { AVPlaybackSource } from 'expo-av';

export interface AlarmSoundItem {
  id: string;
  title: string;
  category: '器乐' | '自然' | '疗愈' | '自定义';
  hint: string;
  source?: AVPlaybackSource;
  isCustom?: boolean;
}

export const BUILTIN_SOUNDS: AlarmSoundItem[] = [
  {
    id: 'rhodes_dawn',
    title: '晨曦电钢',
    category: '器乐',
    hint: '温暖 FM 电钢和弦与轻柔颤音，如清晨第一缕阳光',
    source: require('../../assets/sounds/01_rhodes_dawn.wav'),
  },
  {
    id: 'celtic_harp',
    title: '竖琴晨露',
    category: '器乐',
    hint: '清透拨弦竖琴琶音，带大厅混响尾音',
    source: require('../../assets/sounds/02_celtic_harp.wav'),
  },
  {
    id: 'kalimba_glow',
    title: '拇指琴微光',
    category: '器乐',
    hint: '木质共鸣箱拨片音色，温柔不刺耳',
    source: require('../../assets/sounds/03_kalimba_glow.wav'),
  },
  {
    id: 'morning_guitar',
    title: '晨光木吉他',
    category: '器乐',
    hint: '尼龙弦指弹分解和弦，自然放松',
    source: require('../../assets/sounds/04_morning_guitar.wav'),
  },
  {
    id: 'singing_bowl',
    title: '喜马拉雅颂钵',
    category: '疗愈',
    hint: '悠长泛音共振，深度温和唤醒',
    source: require('../../assets/sounds/05_singing_bowl.wav'),
  },
  {
    id: 'celesta_box',
    title: '水晶八音盒',
    category: '器乐',
    hint: '钢片琴般晶莹剔透的轻盈旋律',
    source: require('../../assets/sounds/06_celesta_box.wav'),
  },
  {
    id: 'aurora_pad',
    title: '极光暖合成器',
    category: '疗愈',
    hint: '慢速呼吸式模拟合成器铺底（iOS Helios 风格）',
    source: require('../../assets/sounds/07_aurora_pad.wav'),
  },
  {
    id: 'forest_birds',
    title: '林间晨鸟',
    category: '自然',
    hint: '清晨树林清脆鸟啼与微风铺底',
    source: require('../../assets/sounds/08_forest_birds.wav'),
  },
  {
    id: 'rain_chimes',
    title: '细雨风铃',
    category: '自然',
    hint: '柔和细雨白噪伴随远处玻璃风铃',
    source: require('../../assets/sounds/09_rain_chimes.wav'),
  },
  {
    id: 'warm_marimba',
    title: '木琴节拍',
    category: '器乐',
    hint: '轻快温暖的木琴律动，适合容易赖床的早晨',
    source: require('../../assets/sounds/10_warm_marimba.wav'),
  },
];

export type LightCurveId = 'natural' | 'sigmoid' | 'linear';
export type VibrationModeId = 'melody' | 'heartbeat' | 'breath';

export const LIGHT_CURVES: { id: LightCurveId; title: string; hint: string }[] = [
  {
    id: 'natural',
    title: '自然日出（推荐）',
    hint: '遵循韦伯-费希纳人眼对数规律，1 档微光持续最长（43%），临近醒来逐档加速',
  },
  {
    id: 'sigmoid',
    title: '生物钟温和',
    hint: '模拟皮质醇觉醒 S 型曲线，前缓中稳后收，浅睡敏感人群友好',
  },
  {
    id: 'linear',
    title: '物理等距',
    hint: '4 个硬件档位按时间均分，每档各占 25% 窗口时长',
  },
];

export const VIBRATION_MODES: { id: VibrationModeId; title: string; hint: string }[] = [
  {
    id: 'melody',
    title: '跟随旋律起伏（推荐）',
    hint: '震动脉冲与强弱随当前铃声或 MP3 节拍实时变化',
  },
  {
    id: 'heartbeat',
    title: '极微心跳脉冲',
    hint: '短促轻点 + 长静默，最大限度消除床头柜共振声',
  },
  {
    id: 'breath',
    title: '舒缓呼吸波',
    hint: '慢速渐强渐弱呼吸感，柔和提醒',
  },
];
