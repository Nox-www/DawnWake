import React, { useEffect, useRef } from 'react';
import { Animated, Easing, StyleSheet, View } from 'react-native';
import Svg, { Circle, Defs, Line, RadialGradient, Rect, Stop } from 'react-native-svg';
import { Palette } from '../theme/skyspace';

/**
 * James Turrell 风格「天光地平线」光学背景
 *
 * - 纯黑 OLED 基底（#050507），宿舍暗室零多余漏光；
 * - 中央仅保留一轮随「闹钟开关状态」与「日出进度」实时呼吸的炽热日出光晕；
 * - 极细 0.5px 光学刻度线贯穿地平线，建立精密光影仪器感。
 */
export function TurrellHorizonCanvas({
  armed,
  intensity = 0.65,
}: {
  armed: boolean;
  intensity?: number;
}) {
  const breathe = useRef(new Animated.Value(0.84)).current;

  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(breathe, {
          toValue: 1,
          duration: armed ? 3600 : 5400,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(breathe, {
          toValue: armed ? 0.72 : 0.45,
          duration: armed ? 3600 : 5400,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ])
    );
    loop.start();
    return () => loop.stop();
  }, [armed, breathe]);

  const masterOpacity = armed ? Math.max(0.45, Math.min(1, intensity)) : 0.22;

  return (
    <View pointerEvents="none" style={[StyleSheet.absoluteFill, { backgroundColor: Palette.void }]}>
      <View style={[StyleSheet.absoluteFill, { opacity: masterOpacity }]}>
        <Animated.View style={[StyleSheet.absoluteFill, { opacity: breathe }]}>
          <Svg width="100%" height="100%" preserveAspectRatio="xMidYMid slice">
            <Defs>
              {/* 核心日出光球：1600K 深橙红 → 3200K 炽琥珀 → 彻底隐入纯黑 OLED */}
              <RadialGradient id="turrellSun" cx="50%" cy="42%" r="54%">
                <Stop offset="0%" stopColor="#FFF0D6" stopOpacity="0.92" />
                <Stop offset="16%" stopColor="#FF9A3C" stopOpacity="0.72" />
                <Stop offset="42%" stopColor="#E84B1C" stopOpacity="0.32" />
                <Stop offset="72%" stopColor="#52140C" stopOpacity="0.10" />
                <Stop offset="100%" stopColor="#050507" stopOpacity="0" />
              </RadialGradient>
            </Defs>

            <Rect x="0" y="0" width="100%" height="100%" fill="url(#turrellSun)" />

            {/* 精密光学同心圆刻度（Leica / Braun 仪器隐喻） */}
            <Circle
              cx="50%"
              cy="42%"
              r="142"
              stroke="rgba(255, 240, 214, 0.14)"
              strokeWidth={0.75}
              fill="none"
            />
            <Circle
              cx="50%"
              cy="42%"
              r="176"
              stroke="rgba(255, 240, 214, 0.06)"
              strokeWidth={0.75}
              strokeDasharray="2 7"
              fill="none"
            />

            {/* 地平线水平基准线 */}
            <Line
              x1="8%"
              y1="42%"
              x2="24%"
              y2="42%"
              stroke="rgba(255, 240, 214, 0.20)"
              strokeWidth={0.75}
            />
            <Line
              x1="76%"
              y1="42%"
              x2="92%"
              y2="42%"
              stroke="rgba(255, 240, 214, 0.20)"
              strokeWidth={0.75}
            />
          </Svg>
        </Animated.View>
      </View>
    </View>
  );
}
