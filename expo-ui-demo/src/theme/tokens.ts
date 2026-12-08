/* finesse · register=h5+product · design-language=apple · apple-mode=spatial
 * 微光 · Glimmer — 「破晓微醺」4 色弥散渐变 + 柔光玻璃 + Plus Jakarta Sans 全站统一字体 */

import { TextStyle } from 'react-native';

export const FontFamily = {
  light: 'PlusJakartaSans_300Light',
  regular: 'PlusJakartaSans_400Regular',
  medium: 'PlusJakartaSans_500Medium',
  semiBold: 'PlusJakartaSans_600SemiBold',
  bold: 'PlusJakartaSans_700Bold',
} as const;

export const Colors = {
  // 「破晓微醺」4 色弥散渐变基底
  meshBase: '#0A0D18',      // 深夜靛蓝
  meshViolet: '#2E1F47',    // 暮光紫罗兰
  meshCoral: '#8C3B2B',     // 地平线暖珊瑚
  meshAmber: '#E59A4B',     // 初升琥珀金

  // 柔光玻璃（Soft Frosted Glass）—— 半透明白填 + 细白描边 + 大圆角，不靠厚重阴影
  frostFill: 'rgba(255, 255, 255, 0.075)',
  frostFillStrong: 'rgba(255, 255, 255, 0.115)',
  frostFillSheet: 'rgba(22, 24, 38, 0.72)',
  frostFillOpaque: '#181B29',
  frostStroke: 'rgba(255, 255, 255, 0.18)',
  frostStrokeSubtle: 'rgba(255, 255, 255, 0.11)',
  frostHighlightTop: 'rgba(255, 255, 255, 0.30)',

  // 文本层级（暗室高对比度，且选项与提示清晰分层）
  textPrimary: '#F7F4EE',
  textSecondary: 'rgba(247, 244, 238, 0.72)',
  textHint: 'rgba(247, 244, 238, 0.50)',

  // 语义强调色
  dawnAmber: '#F5B056',
  dawnAmberSoft: 'rgba(245, 176, 86, 0.18)',
  dawnAmberBorder: 'rgba(245, 176, 86, 0.48)',

  safeSage: '#6AD49B',
  safeSageSoft: 'rgba(106, 212, 155, 0.16)',

  cautionCoral: '#F28472',
  cautionCoralSoft: 'rgba(242, 132, 114, 0.18)',
} as const;

export const Type: Record<
  'heroTime' | 'pageTitle' | 'sectionTitle' | 'optionLabel' | 'buttonLabel' | 'hint' | 'microTag',
  TextStyle
> = {
  // 全站统一 Plus Jakarta Sans：大号时钟用 300 Light，极简呼吸感
  heroTime: {
    fontFamily: FontFamily.light,
    fontSize: 70,
    lineHeight: 76,
    letterSpacing: -2.2,
    fontVariant: ['tabular-nums'],
  },
  pageTitle: {
    fontFamily: FontFamily.bold,
    fontSize: 26,
    lineHeight: 33,
    letterSpacing: -0.4,
  },
  sectionTitle: {
    fontFamily: FontFamily.semiBold,
    fontSize: 17,
    lineHeight: 23,
  },
  optionLabel: {
    fontFamily: FontFamily.medium,
    fontSize: 15,
    lineHeight: 21,
  },
  buttonLabel: {
    fontFamily: FontFamily.semiBold,
    fontSize: 15,
    lineHeight: 20,
  },
  hint: {
    fontFamily: FontFamily.regular,
    fontSize: 12,
    lineHeight: 18,
  },
  microTag: {
    fontFamily: FontFamily.medium,
    fontSize: 11,
    lineHeight: 15,
  },
};
