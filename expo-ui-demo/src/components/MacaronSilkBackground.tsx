import React from 'react';
import { StyleSheet, View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import Svg, { Defs, Ellipse, LinearGradient as SvgLinear, RadialGradient, Rect, Stop } from 'react-native-svg';

export type MacaronMood = 'day' | 'dusk';

/**
 * 连续流动的马卡龙弥散渐变背景（告别随机散落、互不接续的孤立色块）
 *
 * - day（晨雾马卡龙）：柔桃粉 #F5D5CE → 奶油杏 #FAE7CF → 雾薰衣草 #DFD9F4 → 粉晴空蓝 #CEE4F7
 * - dusk（暮色马卡龙）：烟雾紫 #282438 → 干枯玫瑰粉 #44313D → 暖雾杏 #513D3A → 雾海蓝 #243548
 *
 * 采用全屏斜向主梯度 + 两条首尾相连的超大柔光丝带横贯画面，色彩鲜明、低饱和、自然衔接。
 */
export function MacaronSilkBackground({ mood }: { mood: MacaronMood }) {
  if (mood === 'day') {
    return (
      <View pointerEvents="none" style={StyleSheet.absoluteFill}>
        {/* 1. 全屏连续 4 色斜向马卡龙底幕（保证画面任意两处都平滑接续） */}
        <LinearGradient
          colors={['#F5D5CE', '#FAE7CF', '#E3DCF4', '#CEE4F7']}
          locations={[0, 0.34, 0.68, 1]}
          start={{ x: 0.05, y: 0 }}
          end={{ x: 0.95, y: 1 }}
          style={StyleSheet.absoluteFill}
        />

        {/* 2. 连续 S 形丝绸柔光带（超大半径重叠，自然拉出明暗流动层次） */}
        <Svg width="100%" height="100%" style={StyleSheet.absoluteFill} preserveAspectRatio="none">
          <Defs>
            <RadialGradient id="dayPeachRibbon" cx="22%" cy="18%" rx="78%" ry="46%">
              <Stop offset="0%" stopColor="#F9C5B8" stopOpacity="0.65" />
              <Stop offset="55%" stopColor="#FBE2C6" stopOpacity="0.28" />
              <Stop offset="100%" stopColor="#FAE7CF" stopOpacity="0" />
            </RadialGradient>
            <RadialGradient id="dayLavenderBridge" cx="76%" cy="50%" rx="82%" ry="48%">
              <Stop offset="0%" stopColor="#D6CCF2" stopOpacity="0.72" />
              <Stop offset="55%" stopColor="#CBE1F6" stopOpacity="0.30" />
              <Stop offset="100%" stopColor="#E3DCF4" stopOpacity="0" />
            </RadialGradient>
            <RadialGradient id="dayMintSky" cx="28%" cy="88%" rx="84%" ry="44%">
              <Stop offset="0%" stopColor="#BFE0F5" stopOpacity="0.70" />
              <Stop offset="55%" stopColor="#D8D2F2" stopOpacity="0.26" />
              <Stop offset="100%" stopColor="#CEE4F7" stopOpacity="0" />
            </RadialGradient>
            <SvgLinear id="softVeil" x1="0" y1="0" x2="0" y2="1">
              <Stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.14" />
              <Stop offset="100%" stopColor="#FFFFFF" stopOpacity="0.04" />
            </SvgLinear>
          </Defs>
          <Ellipse cx="22%" cy="18%" rx="78%" ry="46%" fill="url(#dayPeachRibbon)" />
          <Ellipse cx="76%" cy="50%" rx="82%" ry="48%" fill="url(#dayLavenderBridge)" />
          <Ellipse cx="28%" cy="88%" rx="84%" ry="44%" fill="url(#dayMintSky)" />
          <Rect x="0" y="0" width="100%" height="100%" fill="url(#softVeil)" />
        </Svg>
      </View>
    );
  }

  // 暮色马卡龙（低明度护眼版，保留鲜明低饱和马卡龙色相，适合宿舍关灯）
  return (
    <View pointerEvents="none" style={StyleSheet.absoluteFill}>
      <LinearGradient
        colors={['#3A2B36', '#463638', '#2E2B42', '#223346']}
        locations={[0, 0.34, 0.68, 1]}
        start={{ x: 0.05, y: 0 }}
        end={{ x: 0.95, y: 1 }}
        style={StyleSheet.absoluteFill}
      />
      <Svg width="100%" height="100%" style={StyleSheet.absoluteFill} preserveAspectRatio="none">
        <Defs>
          <RadialGradient id="duskPeach" cx="24%" cy="16%" rx="80%" ry="46%">
            <Stop offset="0%" stopColor="#A66B68" stopOpacity="0.48" />
            <Stop offset="55%" stopColor="#9C7860" stopOpacity="0.20" />
            <Stop offset="100%" stopColor="#3A2B36" stopOpacity="0" />
          </RadialGradient>
          <RadialGradient id="duskLav" cx="76%" cy="52%" rx="84%" ry="48%">
            <Stop offset="0%" stopColor="#6E6396" stopOpacity="0.46" />
            <Stop offset="55%" stopColor="#4C6582" stopOpacity="0.20" />
            <Stop offset="100%" stopColor="#2E2B42" stopOpacity="0" />
          </RadialGradient>
          <RadialGradient id="duskSky" cx="26%" cy="88%" rx="82%" ry="44%">
            <Stop offset="0%" stopColor="#4D7896" stopOpacity="0.44" />
            <Stop offset="55%" stopColor="#5D5882" stopOpacity="0.18" />
            <Stop offset="100%" stopColor="#223346" stopOpacity="0" />
          </RadialGradient>
        </Defs>
        <Ellipse cx="24%" cy="16%" rx="80%" ry="46%" fill="url(#duskPeach)" />
        <Ellipse cx="76%" cy="52%" rx="84%" ry="48%" fill="url(#duskLav)" />
        <Ellipse cx="26%" cy="88%" rx="82%" ry="44%" fill="url(#duskSky)" />
      </Svg>
    </View>
  );
}
