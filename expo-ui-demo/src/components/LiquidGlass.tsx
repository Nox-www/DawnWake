import React, { useEffect, useRef, useState } from 'react';
import {
  AccessibilityInfo,
  Animated,
  Modal,
  Pressable,
  StyleProp,
  StyleSheet,
  Text,
  View,
  ViewStyle,
} from 'react-native';
import { BlurView } from 'expo-blur';
import { LinearGradient } from 'expo-linear-gradient';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { Colors, Type } from '../theme/tokens';

/**
 * 柔光玻璃（Soft Frosted Glass）基础表面
 *
 * 特点：半透明柔白填充 + 真实背景高斯模糊 + 1px 细白高光描边 + 大圆角，
 * 不依赖厚重阴影，透出下方「破晓微醺」4 色弥散渐变的柔和微光。
 */
export function SoftFrostSurface({
  children,
  style,
  intensity = 34,
  radius = 28,
  variant = 'card',
}: {
  children: React.ReactNode;
  style?: StyleProp<ViewStyle>;
  intensity?: number;
  radius?: number;
  variant?: 'card' | 'floating' | 'sheet';
}) {
  const [reduceTransparency, setReduceTransparency] = useState(false);

  useEffect(() => {
    AccessibilityInfo.isReduceTransparencyEnabled?.()
      .then((val) => setReduceTransparency(Boolean(val)))
      .catch(() => {});
  }, []);

  const fillBg =
    variant === 'sheet'
      ? Colors.frostFillSheet
      : variant === 'floating'
        ? Colors.frostFillStrong
        : Colors.frostFill;

  if (reduceTransparency) {
    return (
      <View
        style={[
          styles.frostOuter,
          {
            borderRadius: radius,
            backgroundColor: Colors.frostFillOpaque,
            borderColor: Colors.frostStroke,
          },
          style,
        ]}
      >
        {children}
      </View>
    );
  }

  return (
    <View
      style={[
        styles.frostOuter,
        {
          borderRadius: radius,
          backgroundColor: fillBg,
          borderColor: variant === 'card' ? Colors.frostStrokeSubtle : Colors.frostStroke,
        },
        style,
      ]}
    >
      <BlurView
        intensity={intensity}
        tint="dark"
        experimentalBlurMethod="dimezisBlurView"
        style={StyleSheet.absoluteFill}
      />
      {/* 极轻的柔光斜向高光雾面（告别“硬塑料感”） */}
      <LinearGradient
        colors={[
          'rgba(255, 255, 255, 0.13)',
          'rgba(255, 255, 255, 0.03)',
          'rgba(255, 255, 255, 0.01)',
        ]}
        start={{ x: 0, y: 0 }}
        end={{ x: 0.9, y: 1 }}
        style={StyleSheet.absoluteFill}
        pointerEvents="none"
      />
      {/* 顶部细白折射高光线 */}
      <View
        pointerEvents="none"
        style={[
          styles.topSpecular,
          { borderTopLeftRadius: radius, borderTopRightRadius: radius },
        ]}
      />
      {children}
    </View>
  );
}

// 兼容旧名导出
export const LiquidGlassSurface = SoftFrostSurface;

export interface GlassTabItem {
  key: string;
  label: string;
  icon: keyof typeof Ionicons.glyphMap;
  activeIcon: keyof typeof Ionicons.glyphMap;
}

/**
 * 底部悬浮柔光玻璃药丸导航栏（无厚重阴影，靠细白描边与高透柔光与背景自然分离）
 */
export function FloatingGlassTabBar({
  tabs,
  activeIndex,
  onSelect,
  bottomInset,
}: {
  tabs: GlassTabItem[];
  activeIndex: number;
  onSelect: (index: number) => void;
  bottomInset: number;
}) {
  const [barWidth, setBarWidth] = useState(0);
  const slideX = useRef(new Animated.Value(0)).current;

  const pad = 6;
  const tabW = barWidth > 0 ? (barWidth - pad * 2) / tabs.length : 0;

  useEffect(() => {
    if (tabW <= 0) return;
    Animated.spring(slideX, {
      toValue: activeIndex * tabW,
      useNativeDriver: true,
      damping: 19,
      stiffness: 230,
      mass: 0.8,
    }).start();
  }, [activeIndex, tabW, slideX]);

  return (
    <View
      pointerEvents="box-none"
      style={[styles.tabDock, { paddingBottom: Math.max(bottomInset, 14) }]}
    >
      <SoftFrostSurface intensity={52} radius={34} variant="floating">
        <View
          style={styles.tabRow}
          onLayout={(e) => setBarWidth(e.nativeEvent.layout.width)}
        >
          {tabW > 0 && (
            <Animated.View
              pointerEvents="none"
              style={[
                styles.activeDroplet,
                {
                  width: tabW,
                  transform: [{ translateX: slideX }],
                },
              ]}
            >
              <LinearGradient
                colors={['rgba(245, 176, 86, 0.28)', 'rgba(245, 176, 86, 0.10)']}
                style={StyleSheet.absoluteFill}
              />
            </Animated.View>
          )}
          {tabs.map((tab, idx) => {
            const active = idx === activeIndex;
            return (
              <Pressable
                key={tab.key}
                accessibilityRole="tab"
                accessibilityState={{ selected: active }}
                accessibilityLabel={tab.label}
                onPress={() => {
                  if (!active) {
                    Haptics.selectionAsync().catch(() => {});
                    onSelect(idx);
                  }
                }}
                style={styles.tabButton}
              >
                <Ionicons
                  name={active ? tab.activeIcon : tab.icon}
                  size={20}
                  color={active ? Colors.dawnAmber : Colors.textSecondary}
                />
                <Text
                  style={[
                    Type.microTag,
                    {
                      color: active ? Colors.dawnAmber : Colors.textSecondary,
                      marginTop: 3,
                    },
                  ]}
                >
                  {tab.label}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </SoftFrostSurface>
    </View>
  );
}

/**
 * 按钮旁边的精致「?」图标 + 柔光玻璃小说明浮窗
 */
export function HelpTipButton({
  title,
  body,
}: {
  title: string;
  body: string;
}) {
  const [open, setOpen] = useState(false);

  return (
    <>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={`${title} 说明`}
        onPress={() => {
          Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
          setOpen(true);
        }}
        style={({ pressed }) => [
          styles.helpIconBtn,
          pressed && { transform: [{ scale: 0.92 }], opacity: 0.82 },
        ]}
      >
        <Ionicons name="help" size={16} color={Colors.textSecondary} />
      </Pressable>

      <Modal
        visible={open}
        transparent
        animationType="fade"
        onRequestClose={() => setOpen(false)}
      >
        <Pressable style={styles.tipBackdrop} onPress={() => setOpen(false)}>
          <Pressable onPress={(e) => e.stopPropagation()} style={styles.tipCardWrap}>
            <SoftFrostSurface intensity={64} radius={26} variant="sheet" style={styles.tipCard}>
              <View style={styles.tipHeader}>
                <View style={styles.tipTitleRow}>
                  <Ionicons name="sparkles-outline" size={16} color={Colors.dawnAmber} />
                  <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
                    {title}
                  </Text>
                </View>
                <Pressable
                  onPress={() => setOpen(false)}
                  accessibilityLabel="关闭说明"
                  style={styles.tipCloseBtn}
                >
                  <Ionicons name="close" size={18} color={Colors.textSecondary} />
                </Pressable>
              </View>
              <Text style={[Type.hint, { color: Colors.textSecondary, fontSize: 13, lineHeight: 20 }]}>
                {body}
              </Text>
            </SoftFrostSurface>
          </Pressable>
        </Pressable>
      </Modal>
    </>
  );
}

const styles = StyleSheet.create({
  frostOuter: {
    overflow: 'hidden',
    borderWidth: 1,
  },
  topSpecular: {
    position: 'absolute',
    top: 0,
    left: 18,
    right: 18,
    height: 1,
    backgroundColor: Colors.frostHighlightTop,
  },
  tabDock: {
    position: 'absolute',
    left: 20,
    right: 20,
    bottom: 0,
  },
  tabRow: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 6,
    height: 64,
  },
  activeDroplet: {
    position: 'absolute',
    top: 6,
    bottom: 6,
    left: 6,
    borderRadius: 26,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: Colors.dawnAmberBorder,
  },
  tabButton: {
    flex: 1,
    height: 52,
    alignItems: 'center',
    justifyContent: 'center',
  },
  helpIconBtn: {
    width: 44,
    height: 44,
    borderRadius: 22,
    backgroundColor: 'rgba(255, 255, 255, 0.08)',
    borderWidth: 1,
    borderColor: Colors.frostStroke,
    alignItems: 'center',
    justifyContent: 'center',
  },
  tipBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(6, 8, 16, 0.56)',
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: 28,
  },
  tipCardWrap: {
    width: '100%',
    maxWidth: 360,
  },
  tipCard: {
    padding: 20,
  },
  tipHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 10,
  },
  tipTitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  tipCloseBtn: {
    width: 32,
    height: 32,
    borderRadius: 16,
    backgroundColor: 'rgba(255,255,255,0.10)',
    alignItems: 'center',
    justifyContent: 'center',
  },
});
