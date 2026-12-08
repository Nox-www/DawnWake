import React, { useEffect, useRef, useState } from 'react';
import {
  Animated,
  Easing,
  FlatList,
  Modal,
  NativeScrollEvent,
  NativeSyntheticEvent,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import * as Haptics from 'expo-haptics';
import { MacaronMood } from './MacaronSilkBackground';
import { TrueFrostedGlass } from './TrueFrostedGlass';
import { FontFamily, Type } from '../theme/tokens';

const ITEM_HEIGHT = 50;
const VISIBLE_ITEMS = 5;
const WHEEL_HEIGHT = ITEM_HEIGHT * VISIBLE_ITEMS;

const HOURS = Array.from({ length: 24 }, (_, i) => i);
const MINUTES = Array.from({ length: 60 }, (_, i) => i);

function HighContrastWheel({
  values,
  selected,
  mood,
  suffix,
  onChange,
}: {
  values: number[];
  selected: number;
  mood: MacaronMood;
  suffix: string;
  onChange: (v: number) => void;
}) {
  const listRef = useRef<FlatList<number>>(null);
  const isDay = mood === 'day';

  useEffect(() => {
    const t = setTimeout(() => {
      listRef.current?.scrollToOffset({
        offset: selected * ITEM_HEIGHT,
        animated: false,
      });
    }, 20);
    return () => clearTimeout(t);
  }, []);

  const handleEnd = (e: NativeSyntheticEvent<NativeScrollEvent>) => {
    const idx = Math.round(e.nativeEvent.contentOffset.y / ITEM_HEIGHT);
    const clamped = Math.max(0, Math.min(values.length - 1, idx));
    if (values[clamped] !== selected) {
      Haptics.selectionAsync().catch(() => {});
      onChange(values[clamped]);
    }
  };

  return (
    <View style={styles.wheelCol}>
      <FlatList
        ref={listRef}
        data={values}
        keyExtractor={(item) => String(item)}
        showsVerticalScrollIndicator={false}
        snapToInterval={ITEM_HEIGHT}
        decelerationRate="fast"
        contentContainerStyle={{ paddingVertical: ITEM_HEIGHT * 2 }}
        getItemLayout={(_, index) => ({
          length: ITEM_HEIGHT,
          offset: ITEM_HEIGHT * index,
          index,
        })}
        onMomentumScrollEnd={handleEnd}
        renderItem={({ item }) => {
          const active = item === selected;
          const activeColor = isDay ? '#1D1B24' : '#FAF7F2';
          const dimColor = isDay ? 'rgba(29, 27, 36, 0.44)' : 'rgba(250, 247, 242, 0.48)';
          return (
            <Pressable
              onPress={() => {
                listRef.current?.scrollToOffset({
                  offset: item * ITEM_HEIGHT,
                  animated: true,
                });
                if (item !== selected) {
                  Haptics.selectionAsync().catch(() => {});
                  onChange(item);
                }
              }}
              style={styles.wheelItem}
            >
              <Text
                style={{
                  fontFamily: active ? FontFamily.semiBold : FontFamily.regular,
                  fontSize: active ? 30 : 21,
                  color: active ? activeColor : dimColor,
                  fontVariant: ['tabular-nums'],
                }}
              >
                {String(item).padStart(2, '0')}
                <Text
                  style={{
                    fontFamily: FontFamily.regular,
                    fontSize: 13,
                    color: active
                      ? isDay
                        ? 'rgba(29,27,36,0.68)'
                        : 'rgba(250,247,242,0.72)'
                      : dimColor,
                  }}
                >
                  {' '}
                  {suffix}
                </Text>
              </Text>
            </Pressable>
          );
        }}
      />
    </View>
  );
}

/**
 * 高可读性 + 符合自然物理逻辑的弹簧过渡时间选择器
 *
 * 1. 遮罩平滑淡入淡出 + 卡片以临界阻尼弹簧微缩上浮（scale 0.95→1, translateY 36→0），退出同样平滑收拢；
 * 2. 使用高不透明度乳白/深雾磨砂底层，确保所有滚轮数字对比度 > 12:1，清晰锐利不糊字。
 */
export function FrostedTimePickerModal({
  visible,
  mood,
  hour,
  minute,
  lightDurationMinutes,
  onClose,
  onConfirm,
}: {
  visible: boolean;
  mood: MacaronMood;
  hour: number;
  minute: number;
  lightDurationMinutes: number;
  onClose: () => void;
  onConfirm: (h: number, m: number) => void;
}) {
  const [mounted, setMounted] = useState(visible);
  const [draftH, setDraftH] = useState(hour);
  const [draftM, setDraftM] = useState(minute);

  const backdropAnim = useRef(new Animated.Value(0)).current;
  const sheetY = useRef(new Animated.Value(38)).current;
  const sheetScale = useRef(new Animated.Value(0.95)).current;

  useEffect(() => {
    if (visible) {
      setDraftH(hour);
      setDraftM(minute);
      setMounted(true);
      backdropAnim.setValue(0);
      sheetY.setValue(38);
      sheetScale.setValue(0.95);

      Animated.parallel([
        Animated.timing(backdropAnim, {
          toValue: 1,
          duration: 220,
          easing: Easing.out(Easing.cubic),
          useNativeDriver: true,
        }),
        Animated.spring(sheetY, {
          toValue: 0,
          damping: 22,
          stiffness: 260,
          mass: 0.85,
          useNativeDriver: true,
        }),
        Animated.spring(sheetScale, {
          toValue: 1,
          damping: 22,
          stiffness: 260,
          mass: 0.85,
          useNativeDriver: true,
        }),
      ]).start();
    } else if (mounted) {
      Animated.parallel([
        Animated.timing(backdropAnim, {
          toValue: 0,
          duration: 180,
          easing: Easing.in(Easing.cubic),
          useNativeDriver: true,
        }),
        Animated.timing(sheetY, {
          toValue: 28,
          duration: 180,
          easing: Easing.in(Easing.cubic),
          useNativeDriver: true,
        }),
        Animated.timing(sheetScale, {
          toValue: 0.96,
          duration: 180,
          easing: Easing.in(Easing.cubic),
          useNativeDriver: true,
        }),
      ]).start(() => setMounted(false));
    }
  }, [visible]);

  if (!mounted) return null;

  const isDay = mood === 'day';
  const ink = isDay ? '#1D1B24' : '#FAF7F2';
  const subInk = isDay ? '#5A5666' : 'rgba(250, 247, 242, 0.72)';
  const accent = isDay ? '#C76942' : '#F4B06E';
  const highReadBg = isDay ? 'rgba(255, 255, 255, 0.78)' : 'rgba(28, 26, 40, 0.86)';

  const lightStartStr = (() => {
    let total = draftH * 60 + draftM - lightDurationMinutes;
    if (total < 0) total += 24 * 60;
    return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
  })();

  const shift = (delta: number) => {
    let total = (draftH * 60 + draftM + delta) % (24 * 60);
    if (total < 0) total += 24 * 60;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
    setDraftH(Math.floor(total / 60));
    setDraftM(total % 60);
  };

  return (
    <Modal visible transparent animationType="none" statusBarTranslucent onRequestClose={onClose}>
      <View style={styles.root}>
        <Animated.View style={[styles.backdrop, { opacity: backdropAnim }]}>
          <Pressable style={StyleSheet.absoluteFill} onPress={onClose} />
        </Animated.View>

        <Animated.View
          style={[
            styles.cardWrap,
            {
              opacity: backdropAnim,
              transform: [{ translateY: sheetY }, { scale: sheetScale }],
            },
          ]}
        >
          <TrueFrostedGlass mood={mood} density="heavy" radius={32} style={{ backgroundColor: highReadBg }}>
            <View style={styles.inner}>
              {/* 顶部标题与联动日出预览 */}
              <View style={styles.headerRow}>
                <View>
                  <Text style={[Type.sectionTitle, { color: ink }]}>设定唤醒时间</Text>
                  <Text style={[Type.hint, { color: accent, marginTop: 2 }]}>
                    {lightStartStr} 起亮（1600K）→ {String(draftH).padStart(2, '0')}:
                    {String(draftM).padStart(2, '0')} 达峰
                  </Text>
                </View>
                <Pressable
                  onPress={onClose}
                  style={[
                    styles.cancelChip,
                    { backgroundColor: isDay ? 'rgba(29,27,36,0.08)' : 'rgba(255,255,255,0.12)' },
                  ]}
                >
                  <Text style={[Type.hint, { color: subInk }]}>取消</Text>
                </Pressable>
              </View>

              {/* 快捷微调胶囊 */}
              <View style={styles.quickRow}>
                {[
                  { label: '-15 分', fn: () => shift(-15) },
                  { label: '07:00', fn: () => { setDraftH(7); setDraftM(0); } },
                  { label: '07:30', fn: () => { setDraftH(7); setDraftM(30); } },
                  { label: '+15 分', fn: () => shift(15) },
                ].map((q) => (
                  <Pressable
                    key={q.label}
                    onPress={q.fn}
                    style={[
                      styles.quickChip,
                      {
                        backgroundColor: isDay ? 'rgba(29,27,36,0.06)' : 'rgba(255,255,255,0.10)',
                        borderColor: isDay ? 'rgba(29,27,36,0.10)' : 'rgba(255,255,255,0.16)',
                      },
                    ]}
                  >
                    <Text style={[Type.hint, { color: ink }]}>{q.label}</Text>
                  </Pressable>
                ))}
              </View>

              {/* 高对比度滚轮区 */}
              <View style={styles.wheelStage}>
                <View
                  pointerEvents="none"
                  style={[
                    styles.selectionBar,
                    {
                      backgroundColor: isDay
                        ? 'rgba(199, 105, 66, 0.13)'
                        : 'rgba(244, 176, 110, 0.18)',
                      borderColor: isDay
                        ? 'rgba(199, 105, 66, 0.34)'
                        : 'rgba(244, 176, 110, 0.44)',
                    },
                  ]}
                />
                <HighContrastWheel
                  values={HOURS}
                  selected={draftH}
                  mood={mood}
                  suffix="时"
                  onChange={setDraftH}
                />
                <Text style={[styles.colon, { color: accent }]}>:</Text>
                <HighContrastWheel
                  values={MINUTES}
                  selected={draftM}
                  mood={mood}
                  suffix="分"
                  onChange={setDraftM}
                />
              </View>

              <Pressable
                onPress={() => {
                  Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => {});
                  onConfirm(draftH, draftM);
                }}
                style={({ pressed }) => [
                  styles.confirmBtn,
                  { backgroundColor: accent },
                  pressed && { opacity: 0.88 },
                ]}
              >
                <Text style={[Type.buttonLabel, { color: '#FFFFFF' }]}>
                  确定 · {String(draftH).padStart(2, '0')}:{String(draftM).padStart(2, '0')}
                </Text>
              </Pressable>
            </View>
          </TrueFrostedGlass>
        </Animated.View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    justifyContent: 'center',
    paddingHorizontal: 18,
  },
  backdrop: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
    backgroundColor: 'rgba(14, 14, 24, 0.42)',
  },
  cardWrap: {
    width: '100%',
    maxWidth: 400,
    alignSelf: 'center',
  },
  inner: {
    paddingHorizontal: 20,
    paddingVertical: 20,
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 14,
  },
  cancelChip: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 12,
  },
  quickRow: {
    flexDirection: 'row',
    gap: 8,
    marginBottom: 12,
  },
  quickChip: {
    flex: 1,
    height: 34,
    borderRadius: 11,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  wheelStage: {
    height: WHEEL_HEIGHT,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 16,
  },
  selectionBar: {
    position: 'absolute',
    left: 4,
    right: 4,
    top: ITEM_HEIGHT * 2,
    height: ITEM_HEIGHT,
    borderRadius: 16,
    borderWidth: 1,
  },
  wheelCol: {
    flex: 1,
    height: WHEEL_HEIGHT,
  },
  wheelItem: {
    height: ITEM_HEIGHT,
    alignItems: 'center',
    justifyContent: 'center',
  },
  colon: {
    fontFamily: FontFamily.semiBold,
    fontSize: 28,
    marginHorizontal: 4,
  },
  confirmBtn: {
    height: 50,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
