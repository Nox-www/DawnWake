import React, { useEffect, useRef, useState } from 'react';
import {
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
import { LiquidGlassSurface } from './LiquidGlass';
import { Colors, FontFamily, Type } from '../theme/tokens';

const ITEM_HEIGHT = 48;
const VISIBLE_ITEMS = 5;
const WHEEL_HEIGHT = ITEM_HEIGHT * VISIBLE_ITEMS;

const HOURS = Array.from({ length: 24 }, (_, i) => i);
const MINUTES = Array.from({ length: 60 }, (_, i) => i);

function WheelColumn({
  values,
  selected,
  onChange,
  suffix,
}: {
  values: number[];
  selected: number;
  onChange: (v: number) => void;
  suffix: string;
}) {
  const listRef = useRef<FlatList<number>>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      listRef.current?.scrollToOffset({
        offset: selected * ITEM_HEIGHT,
        animated: false,
      });
    }, 30);
    return () => clearTimeout(t);
  }, []);

  const handleMomentumEnd = (e: NativeSyntheticEvent<NativeScrollEvent>) => {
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
        contentContainerStyle={{
          paddingVertical: ITEM_HEIGHT * 2,
        }}
        getItemLayout={(_, index) => ({
          length: ITEM_HEIGHT,
          offset: ITEM_HEIGHT * index,
          index,
        })}
        onMomentumScrollEnd={handleMomentumEnd}
        renderItem={({ item }) => {
          const isSelected = item === selected;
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
                style={[
                  styles.wheelText,
                  isSelected ? styles.wheelTextActive : styles.wheelTextDim,
                ]}
              >
                {String(item).padStart(2, '0')}
                <Text style={styles.wheelSuffix}> {suffix}</Text>
              </Text>
            </Pressable>
          );
        }}
      />
    </View>
  );
}

/**
 * 全新自定义液态玻璃滚轮时间选择器（替代安卓原生钟表盘）
 */
export function GlassTimePickerSheet({
  visible,
  hour,
  minute,
  lightDurationMinutes,
  onClose,
  onConfirm,
}: {
  visible: boolean;
  hour: number;
  minute: number;
  lightDurationMinutes: number;
  onClose: () => void;
  onConfirm: (h: number, m: number) => void;
}) {
  const [draftH, setDraftH] = useState(hour);
  const [draftM, setDraftM] = useState(minute);

  useEffect(() => {
    if (visible) {
      setDraftH(hour);
      setDraftM(minute);
    }
  }, [visible, hour, minute]);

  const computeLightStart = () => {
    let total = draftH * 60 + draftM - lightDurationMinutes;
    if (total < 0) total += 24 * 60;
    return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
  };

  const shiftMinutes = (delta: number) => {
    let total = (draftH * 60 + draftM + delta) % (24 * 60);
    if (total < 0) total += 24 * 60;
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
    setDraftH(Math.floor(total / 60));
    setDraftM(total % 60);
  };

  return (
    <Modal visible={visible} transparent animationType="slide" onRequestClose={onClose}>
      <Pressable style={styles.backdrop} onPress={onClose}>
        <Pressable onPress={(e) => e.stopPropagation()} style={styles.sheetWrap}>
          <LiquidGlassSurface intensity={72} radius={32} style={styles.sheet}>
            <View style={styles.grabber} />

            {/* 顶部标题与联动日出时间预览 */}
            <View style={styles.headerRow}>
              <View>
                <Text style={[Type.sectionTitle, { color: Colors.textPrimary }]}>设定唤醒时间</Text>
                <Text style={[Type.hint, { color: Colors.dawnAmber, marginTop: 2 }]}>
                  {computeLightStart()} 屏幕起亮（1600K）→ {String(draftH).padStart(2, '0')}:
                  {String(draftM).padStart(2, '0')} 达峰（5600K）
                </Text>
              </View>
              <Pressable onPress={onClose} style={styles.cancelChip}>
                <Text style={[Type.hint, { color: Colors.textSecondary }]}>取消</Text>
              </Pressable>
            </View>

            {/* 快捷微调胶囊 */}
            <View style={styles.quickRow}>
              {[
                { label: '-15 分', fn: () => shiftMinutes(-15) },
                { label: '07:00', fn: () => { setDraftH(7); setDraftM(0); } },
                { label: '07:30', fn: () => { setDraftH(7); setDraftM(30); } },
                { label: '+15 分', fn: () => shiftMinutes(15) },
              ].map((q) => (
                <Pressable key={q.label} onPress={q.fn} style={styles.quickChip}>
                  <Text style={[Type.hint, { color: Colors.textPrimary }]}>{q.label}</Text>
                </Pressable>
              ))}
            </View>

            {/* 双滚轮 + 中央液态玻璃选定镜片 */}
            <View style={styles.wheelStage}>
              <View pointerEvents="none" style={styles.glassLens} />
              <WheelColumn values={HOURS} selected={draftH} onChange={setDraftH} suffix="时" />
              <Text style={styles.colon}>:</Text>
              <WheelColumn values={MINUTES} selected={draftM} onChange={setDraftM} suffix="分" />
            </View>

            {/* 底部确认主按钮 */}
            <Pressable
              onPress={() => {
                Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => {});
                onConfirm(draftH, draftM);
              }}
              style={({ pressed }) => [styles.confirmBtn, pressed && { opacity: 0.88 }]}
            >
              <Text style={[Type.buttonLabel, { color: '#1A1104' }]}>
                保存并开启 {String(draftH).padStart(2, '0')}:{String(draftM).padStart(2, '0')} 晨曦唤醒
              </Text>
            </Pressable>
          </LiquidGlassSurface>
        </Pressable>
      </Pressable>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: {
    flex: 1,
    backgroundColor: 'rgba(4, 5, 9, 0.62)',
    justifyContent: 'flex-end',
  },
  sheetWrap: {
    paddingHorizontal: 12,
    paddingBottom: 16,
  },
  sheet: {
    paddingHorizontal: 20,
    paddingTop: 12,
    paddingBottom: 22,
  },
  grabber: {
    width: 38,
    height: 4,
    borderRadius: 2,
    backgroundColor: 'rgba(255,255,255,0.24)',
    alignSelf: 'center',
    marginBottom: 14,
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
    backgroundColor: 'rgba(255,255,255,0.07)',
  },
  quickRow: {
    flexDirection: 'row',
    gap: 8,
    marginBottom: 14,
  },
  quickChip: {
    flex: 1,
    height: 34,
    borderRadius: 11,
    backgroundColor: 'rgba(255,255,255,0.07)',
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.08)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  wheelStage: {
    height: WHEEL_HEIGHT,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 18,
  },
  glassLens: {
    position: 'absolute',
    left: 6,
    right: 6,
    top: ITEM_HEIGHT * 2,
    height: ITEM_HEIGHT,
    borderRadius: 16,
    backgroundColor: 'rgba(245, 166, 66, 0.14)',
    borderWidth: 1,
    borderColor: Colors.dawnAmberBorder,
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
  wheelText: {
    fontVariant: ['tabular-nums'],
  },
  wheelTextActive: {
    fontFamily: FontFamily.semiBold,
    fontSize: 30,
    color: Colors.textPrimary,
  },
  wheelTextDim: {
    fontFamily: FontFamily.light,
    fontSize: 21,
    color: 'rgba(247, 244, 238, 0.36)',
  },
  wheelSuffix: {
    fontSize: 13,
    fontWeight: '400',
    color: Colors.textHint,
  },
  colon: {
    fontSize: 26,
    fontWeight: '600',
    color: Colors.dawnAmber,
    marginHorizontal: 4,
  },
  confirmBtn: {
    height: 52,
    borderRadius: 18,
    backgroundColor: Colors.dawnAmber,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
