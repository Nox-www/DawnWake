import React, { useEffect, useRef } from 'react';
import { Animated, Easing, StyleSheet, View } from 'react-native';
import Svg, { Defs, RadialGradient, Rect, Stop } from 'react-native-svg';
import { Colors } from '../theme/tokens';

/**
 * 「破晓微醺」4 色自然弥散渐变背景（Diffused Mesh Gradient）
 *
 * 采用多层超大半径 SVG 径向柔光光斑自然重叠融合（深夜靛蓝 + 暮光紫罗兰 + 暖珊瑚 + 琥珀金），
 * 彻底消除线性渐变容易出现的色带与明显颜色分界，让上方的柔光玻璃卡片透出细腻的晨曦微光。
 */
export function DiffusedMeshBackground() {
  const driftA = useRef(new Animated.Value(0)).current;
  const driftB = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    const loopA = Animated.loop(
      Animated.sequence([
        Animated.timing(driftA, {
          toValue: 1,
          duration: 7000,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(driftA, {
          toValue: 0,
          duration: 7000,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ])
    );
    const loopB = Animated.loop(
      Animated.sequence([
        Animated.timing(driftB, {
          toValue: 1,
          duration: 9500,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(driftB, {
          toValue: 0,
          duration: 9500,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ])
    );
    loopA.start();
    loopB.start();
    return () => {
      loopA.stop();
      loopB.stop();
    };
  }, [driftA, driftB]);

  const orb1Y = driftA.interpolate({ inputRange: [0, 1], outputRange: [-14, 18] });
  const orb2X = driftB.interpolate({ inputRange: [0, 1], outputRange: [-18, 18] });

  return (
    <View pointerEvents="none" style={[StyleSheet.absoluteFill, { backgroundColor: Colors.meshBase }]}>
      {/* 基础静止弥散层：深夜靛蓝底 + 暮光紫 + 底部微暖 */}
      <Svg width="100%" height="100%" style={StyleSheet.absoluteFill} preserveAspectRatio="none">
        <Defs>
          <RadialGradient id="violetOrb" cx="15%" cy="22%" r="68%">
            <Stop offset="0%" stopColor={Colors.meshViolet} stopOpacity="0.92" />
            <Stop offset="45%" stopColor={Colors.meshViolet} stopOpacity="0.45" />
            <Stop offset="100%" stopColor={Colors.meshBase} stopOpacity="0" />
          </RadialGradient>

          <RadialGradient id="coralOrb" cx="84%" cy="38%" r="62%">
            <Stop offset="0%" stopColor={Colors.meshCoral} stopOpacity="0.62" />
            <Stop offset="50%" stopColor={Colors.meshCoral} stopOpacity="0.22" />
            <Stop offset="100%" stopColor={Colors.meshBase} stopOpacity="0" />
          </RadialGradient>

          <RadialGradient id="lowVioletOrb" cx="30%" cy="86%" r="64%">
            <Stop offset="0%" stopColor={Colors.meshViolet} stopOpacity="0.65" />
            <Stop offset="55%" stopColor={Colors.meshViolet} stopOpacity="0.20" />
            <Stop offset="100%" stopColor={Colors.meshBase} stopOpacity="0" />
          </RadialGradient>
        </Defs>
        <Rect x="0" y="0" width="100%" height="100%" fill="url(#violetOrb)" />
        <Rect x="0" y="0" width="100%" height="100%" fill="url(#coralOrb)" />
        <Rect x="0" y="0" width="100%" height="100%" fill="url(#lowVioletOrb)" />
      </Svg>

      {/* 缓慢漂浮的琥珀日出光斑（为柔光玻璃提供流动折射光源） */}
      <Animated.View
        style={[
          StyleSheet.absoluteFill,
          { transform: [{ translateY: orb1Y }] },
        ]}
      >
        <Svg width="100%" height="100%" preserveAspectRatio="none">
          <Defs>
            <RadialGradient id="amberOrb" cx="56%" cy="10%" r="58%">
              <Stop offset="0%" stopColor={Colors.meshAmber} stopOpacity="0.52" />
              <Stop offset="38%" stopColor={Colors.meshCoral} stopOpacity="0.24" />
              <Stop offset="75%" stopColor={Colors.meshViolet} stopOpacity="0.08" />
              <Stop offset="100%" stopColor={Colors.meshBase} stopOpacity="0" />
            </RadialGradient>
          </Defs>
          <Rect x="0" y="0" width="100%" height="100%" fill="url(#amberOrb)" />
        </Svg>
      </Animated.View>

      {/* 底部柔光呼吸光斑（让底部悬浮柔光玻璃 TabBar 映出淡淡微暖） */}
      <Animated.View
        style={[
          StyleSheet.absoluteFill,
          { transform: [{ translateX: orb2X }] },
        ]}
      >
        <Svg width="100%" height="100%" preserveAspectRatio="none">
          <Defs>
            <RadialGradient id="bottomWarmOrb" cx="76%" cy="92%" r="52%">
              <Stop offset="0%" stopColor={Colors.meshAmber} stopOpacity="0.34" />
              <Stop offset="50%" stopColor={Colors.meshCoral} stopOpacity="0.14" />
              <Stop offset="100%" stopColor={Colors.meshBase} stopOpacity="0" />
            </RadialGradient>
          </Defs>
          <Rect x="0" y="0" width="100%" height="100%" fill="url(#bottomWarmOrb)" />
        </Svg>
      </Animated.View>
    </View>
  );
}
