/* finesse · register=h5+product · design-language=apple · apple-mode=spatial
 * Bedroom dark-first palette with strict typography separation between options and hints. */

import { TextStyle } from 'react-native';

export const Colors = {
  // Content layer (matte, high contrast, never glass)
  bgBase: '#090B10',
  bgCard: '#141720',
  bgCardSubtle: '#1B1F2B',
  hairline: 'rgba(255, 248, 235, 0.09)',

  // Text hierarchy
  textPrimary: '#F4F0E8',   // 16.5:1 on bgBase
  textSecondary: '#A8A39B', // 7.1:1 on bgCard
  textHint: '#858078',      // 4.8:1 on bgCard (clearly quieter than options)

  // Semantic accents
  dawnAmber: '#F5A642',
  dawnAmberDeep: '#C96A0A',
  dawnAmberSoft: 'rgba(245, 166, 66, 0.16)',
  dawnAmberBorder: 'rgba(245, 166, 66, 0.42)',

  safeSage: '#5BC489',
  safeSageSoft: 'rgba(91, 196, 137, 0.15)',

  cautionCoral: '#F07B67',
  cautionCoralSoft: 'rgba(240, 123, 103, 0.15)',

  // Functional Liquid Glass layer tokens
  glassFill: 'rgba(24, 27, 38, 0.62)',
  glassFillHigh: 'rgba(28, 32, 46, 0.78)',
  glassFillOpaque: '#1B1E2A',
  glassHighlightTop: 'rgba(255, 250, 240, 0.24)',
  glassBorder: 'rgba(255, 248, 236, 0.14)',
  glassPillActive: 'rgba(245, 166, 66, 0.22)',
} as const;

export const Type: Record<
  'heroTime' | 'pageTitle' | 'sectionTitle' | 'optionLabel' | 'buttonLabel' | 'hint' | 'microTag',
  TextStyle
> = {
  // 巨型等宽时钟
  heroTime: {
    fontSize: 60,
    lineHeight: 66,
    fontWeight: '600',
    letterSpacing: -1.8,
    fontVariant: ['tabular-nums'],
  },
  // 页面大标题
  pageTitle: {
    fontSize: 26,
    lineHeight: 32,
    fontWeight: '700',
    letterSpacing: -0.4,
  },
  // 卡片区块标题
  sectionTitle: {
    fontSize: 17,
    lineHeight: 23,
    fontWeight: '600',
  },
  // 选项名称（与提示文字明确拉开字号与字重）
  optionLabel: {
    fontSize: 15,
    lineHeight: 21,
    fontWeight: '500',
  },
  // 按钮文字
  buttonLabel: {
    fontSize: 15,
    lineHeight: 20,
    fontWeight: '600',
  },
  // 辅助提示文字（明显更小、更轻、更克制）
  hint: {
    fontSize: 12,
    lineHeight: 18,
    fontWeight: '400',
  },
  // 微型胶囊标签
  microTag: {
    fontSize: 11,
    lineHeight: 15,
    fontWeight: '500',
  },
};
