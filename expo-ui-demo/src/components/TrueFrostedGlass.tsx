import React from 'react';
import { Image, StyleProp, StyleSheet, View, ViewStyle } from 'react-native';
import { BlurView } from 'expo-blur';
import { LinearGradient } from 'expo-linear-gradient';
import { MacaronMood } from './MacaronSilkBackground';

const FROST_GRAIN = require('../../assets/frost-grain.png');

export type FrostDensity = 'light' | 'medium' | 'heavy';

/**
 * 真·磨砂玻璃材质组件（True Etched Frosted Glass）
 *
 * 为什么不再像“透明塑料”？四层真实物理光学叠加：
 * 1. 高半径背景高斯模糊（BlurView + dimezisBlurView）
 * 2. 乳白漫散射柔光层（斜向渐变，模拟磨砂玻璃内部光线散射）
 * 3. 无缝细颗粒蚀刻磨砂肌理图（frost-grain.png，彻底消除光滑塑料/亚克力感）
 * 4. 方向性细白高光描边（顶左亮、底右轻柔收边，零厚重黑阴影）
 */
export function TrueFrostedGlass({
  children,
  mood,
  density = 'medium',
  radius = 28,
  style,
}: {
  children: React.ReactNode;
  mood: MacaronMood;
  density?: FrostDensity;
  radius?: number;
  style?: StyleProp<ViewStyle>;
}) {
  const isDay = mood === 'day';

  const blurIntensity = density === 'light' ? 50 : density === 'heavy' ? 92 : 74;

  const gradientColors: [string, string, string] = isDay
    ? density === 'light'
      ? ['rgba(255,255,255,0.46)', 'rgba(255,255,255,0.28)', 'rgba(255,255,255,0.22)']
      : density === 'heavy'
        ? ['rgba(255,255,255,0.78)', 'rgba(255,255,255,0.62)', 'rgba(255,255,255,0.54)']
        : ['rgba(255,255,255,0.62)', 'rgba(255,255,255,0.44)', 'rgba(255,255,255,0.36)']
    : density === 'light'
      ? ['rgba(255,255,255,0.14)', 'rgba(255,255,255,0.07)', 'rgba(255,255,255,0.05)']
      : density === 'heavy'
        ? ['rgba(255,255,255,0.26)', 'rgba(255,255,255,0.16)', 'rgba(255,255,255,0.12)']
        : ['rgba(255,255,255,0.20)', 'rgba(255,255,255,0.11)', 'rgba(255,255,255,0.08)'];

  const grainOpacity = isDay
    ? density === 'light'
      ? 0.055
      : density === 'heavy'
        ? 0.095
        : 0.075
    : density === 'light'
      ? 0.045
      : density === 'heavy'
        ? 0.085
        : 0.065;

  const borderColor = isDay ? 'rgba(255, 255, 255, 0.72)' : 'rgba(255, 255, 255, 0.24)';
  const topHighlight = isDay ? 'rgba(255, 255, 255, 0.92)' : 'rgba(255, 255, 255, 0.42)';

  return (
    <View
      style={[
        styles.outer,
        {
          borderRadius: radius,
          borderColor,
        },
        style,
      ]}
    >
      {/* 1. 背景实时高斯模糊 */}
      <BlurView
        intensity={blurIntensity}
        tint={isDay ? 'light' : 'dark'}
        experimentalBlurMethod="dimezisBlurView"
        style={StyleSheet.absoluteFill}
      />

      {/* 2. 乳白漫散射柔光层 */}
      <LinearGradient
        colors={gradientColors}
        start={{ x: 0, y: 0 }}
        end={{ x: 0.95, y: 1 }}
        style={StyleSheet.absoluteFill}
        pointerEvents="none"
      />

      {/* 3. 磨砂细颗粒物理肌理（消灭“透明塑料感”的关键） */}
      <Image
        source={FROST_GRAIN}
        resizeMode="repeat"
        pointerEvents="none"
        style={[StyleSheet.absoluteFill, { opacity: grainOpacity }]}
      />

      {/* 4. 顶缘细白高光线 */}
      <View
        pointerEvents="none"
        style={[
          styles.topRim,
          {
            backgroundColor: topHighlight,
            borderTopLeftRadius: radius,
            borderTopRightRadius: radius,
          },
        ]}
      />

      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  outer: {
    overflow: 'hidden',
    borderWidth: 1.1,
  },
  topRim: {
    position: 'absolute',
    top: 0,
    left: 20,
    right: 20,
    height: 1.2,
  },
});
