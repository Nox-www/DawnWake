import React, { useEffect, useRef, useState } from 'react';
import {
  AccessibilityInfo,
  Animated,
  Modal,
  Platform,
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
 * 苹果液态玻璃（Liquid Glass）通用容器 —— 仅用于悬浮功能层（TabBar / 灵动胶囊 / 抽屉 / 提示窗）
 */
export function LiquidGlassSurface({
  children,
  style,
  intensity = 42,
  radius = 28,
}: {
  children: React.ReactNode;
  style?: StyleProp<ViewStyle>;
  intensity?: number;
  radius?: number;
}) {
  const [reduceTransparency, setReduceTransparency] = useState(false);

  useEffect(() => {
    AccessibilityInfo.isReduceTransparencyEnabled?.()
      .then((val) => setReduceTransparency(Boolean(val)))
      .catch(() => {});
  }, []);

  if (reduceTransparency) {
    return (
      <View
        style={[
          styles.glassOuter,
          { borderRadius: radius, backgroundColor: Colors.glassFillOpaque },
          style,
        ]}
      >
        {children}
      </View>
    );
  }

  return (
    <View style={[styles.glassOuter, { borderRadius: radius }, style]}>
      <BlurView
        intensity={intensity}
        tint="dark"
        experimentalBlurMethod="dimezisBlurView"
        style={StyleSheet.absoluteFill}
      />
      {/* 顶缘镜面折射高光渐变 */}
      <LinearGradient
        colors={['rgba(255, 250, 240, 0.14)', 'rgba(255, 250, 240, 0.03)', 'rgba(10, 12, 18, 0.32)']}
        start={{ x: 0.2, y: 0 }}
        end={{ x: 0.8, y: 1 }}
        style={StyleSheet.absoluteFill}
        pointerEvents="none"
      />
      {/* 1px 顶部高光折射边 */}
      <View
        pointerEvents="none"
        style={[
          styles.specularTop,
          { borderTopLeftRadius: radius, borderTopRightRadius: radius },
        ]}
      />
      {children}
    </View>
  );
}

/**
 * 底部悬浮液态玻璃药丸导航栏（带水滴弹性滑动胶囊）
 */
export interface GlassTabItem {
  key: string;
  label: string;
  icon: keyof typeof Ionicons.glyphMap;
  activeIcon: keyof typeof Ionicons.glyphMap;
}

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
      damping: 18,
      stiffness: 220,
      mass: 0.8,
    }).start();
  }, [activeIndex, tabW, slideX]);

  return (
    <View
      pointerEvents="box-none"
      style={[styles.tabDock, { paddingBottom: Math.max(bottomInset, 14) }]}
    >
      <LiquidGlassSurface
        intensity={54}
        radius={34}
        style={styles.tabPillShadow}
      >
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
                colors={['rgba(245, 166, 66, 0.30)', 'rgba(245, 166, 66, 0.12)']}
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
                      fontWeight: active ? '600' : '500',
                    },
                  ]}
                >
                  {tab.label}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </LiquidGlassSurface>
    </View>
  );
}

/**
 * 按钮旁边的精致「?」图标 + 点击弹出液态玻璃小说明浮窗（彻底解决长文案在按钮里截断的问题）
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
          pressed && { transform: [{ scale: 0.92 }], opacity: 0.85 },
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
            <LiquidGlassSurface intensity={65} radius={24} style={styles.tipCard}>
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
            </LiquidGlassSurface>
          </Pressable>
        </Pressable>
      </Modal>
    </>
  );
}

const styles = StyleSheet.create({
  glassOuter: {
    overflow: 'hidden',
    backgroundColor: Colors.glassFill,
    borderWidth: 1,
    borderColor: Colors.glassBorder,
  },
  specularTop: {
    position: 'absolute',
    top: 0,
    left: 14,
    right: 14,
    height: 1,
    backgroundColor: Colors.glassHighlightTop,
  },
  tabDock: {
    position: 'absolute',
    left: 20,
    right: 20,
    bottom: 0,
  },
  tabPillShadow: {
    ...Platform.select({
      ios: {
        shadowColor: '#000',
        shadowOpacity: 0.45,
        shadowRadius: 20,
        shadowOffset: { width: 0, height: 10 },
      },
      android: {
        elevation: 14,
      },
    }),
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
    backgroundColor: Colors.bgCardSubtle,
    borderWidth: 1,
    borderColor: Colors.hairline,
    alignItems: 'center',
    justifyContent: 'center',
  },
  tipBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(5, 6, 10, 0.56)',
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
    backgroundColor: 'rgba(255,255,255,0.08)',
    alignItems: 'center',
    justifyContent: 'center',
  },
});
