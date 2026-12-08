/* finesse · register=h5+brand · design-language=apple · apple-mode=editorial
 * 微光 · Glimmer — Skyspace Instrument Edition
 * Radical OLED obsidian (#050507) + Incandescent Solar Spectrum + Leica/Braun precision reticles */

import { TextStyle } from 'react-native';

export const Font = {
  light: 'PlusJakartaSans_300Light',
  regular: 'PlusJakartaSans_400Regular',
  medium: 'PlusJakartaSans_500Medium',
  semiBold: 'PlusJakartaSans_600SemiBold',
  bold: 'PlusJakartaSans_700Bold',
} as const;

export const Palette = {
  // True OLED Obsidian — unlit pixels emit 0 nits in a curtained dorm bed
  void: '#050507',
  chassis: '#0C0D11',
  chassisRaised: '#14161D',
  hairline: 'rgba(255, 246, 232, 0.12)',
  hairlineStrong: 'rgba(255, 246, 232, 0.26)',

  // High-contrast instrument inks
  ink: '#FAF5EC',
  inkMuted: 'rgba(250, 245, 236, 0.56)',
  inkFaint: 'rgba(250, 245, 236, 0.34)',

  // Incandescent Blackbody Solar Spectrum (1600K -> 5600K)
  ember: '#FF4E1A',      // 1600K deep ember
  solar: '#FF9A3C',      // 3200K warm sunrise
  daylight: '#FFF3DF',   // 5600K morning white
  solarDim: 'rgba(255, 154, 60, 0.16)',

  // Signal green (strictly for Armed / Ready / Locked)
  signalGreen: '#4ADE80',
  signalGreenDim: 'rgba(74, 222, 128, 0.14)',
  signalRed: '#FF6B57',
  signalRedDim: 'rgba(255, 107, 87, 0.15)',
} as const;

export const Typography: Record<
  'monolith' | 'sheetTitle' | 'itemTitle' | 'button' | 'micro' | 'caption',
  TextStyle
> = {
  // Monumental 92px Light clock numerals
  monolith: {
    fontFamily: Font.light,
    fontSize: 92,
    lineHeight: 98,
    letterSpacing: -3.5,
    fontVariant: ['tabular-nums'],
  },
  sheetTitle: {
    fontFamily: Font.semiBold,
    fontSize: 20,
    lineHeight: 26,
    letterSpacing: -0.3,
  },
  itemTitle: {
    fontFamily: Font.medium,
    fontSize: 15,
    lineHeight: 21,
  },
  button: {
    fontFamily: Font.semiBold,
    fontSize: 14,
    lineHeight: 19,
    letterSpacing: 0.2,
  },
  caption: {
    fontFamily: Font.regular,
    fontSize: 12,
    lineHeight: 18,
  },
  micro: {
    fontFamily: Font.medium,
    fontSize: 10,
    lineHeight: 14,
    letterSpacing: 1.4,
  },
};
