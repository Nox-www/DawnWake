import React, { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { Palette, Typography } from '../theme/skyspace';

/**
 * 原地直调巨型时钟（彻底取消丑陋弹窗，直接在主屏天光光圈内顺手调时间）
 *
 * - 点按「时」或「分」选中对应位，上下轻触微调按钮单步增减（带精密棘轮触感）；
 * - 底部一行精密刻度微调键（-15m / -5m / +5m / +15m）单手盲操极快。
 */
export function InlineTimeDial({
  hour,
  minute,
  armed,
  lightDurationMinutes,
  onChangeTime,
}: {
  hour: number;
  minute: number;
  armed: boolean;
  lightDurationMinutes: number;
  onChangeTime: (h: number, m: number) => void;
}) {
  const [editing, setEditing] = useState<'none' | 'hour' | 'minute'>('none');

  const shiftMinutes = (delta: number) => {
    let total = (hour * 60 + minute + delta) % (24 * 60);
    if (total < 0) total += 24 * 60;
    Haptics.selectionAsync().catch(() => {});
    onChangeTime(Math.floor(total / 60), total % 60);
  };

  const stepActiveUnit = (dir: 1 | -1) => {
    Haptics.selectionAsync().catch(() => {});
    if (editing === 'hour') {
      const nextH = (hour + dir + 24) % 24;
      onChangeTime(nextH, minute);
    } else if (editing === 'minute') {
      const nextM = (minute + dir + 60) % 60;
      onChangeTime(hour, nextM);
    }
  };

  const lightStart = (() => {
    let total = hour * 60 + minute - lightDurationMinutes;
    if (total < 0) total += 24 * 60;
    return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
  })();

  const digitColor = armed ? Palette.ink : Palette.inkMuted;

  return (
    <View style={styles.container}>
      {/* 顶部微光遥测读数 */}
      <Text style={[Typography.micro, { color: armed ? Palette.solar : Palette.inkFaint }]}>
        {armed ? `SUNRISE ${lightStart}  ·  1600K → 5600K` : 'STANDBY  ·  TAP DIGITS TO TUNE'}
      </Text>

      {/* 巨型 92px 等宽时间数字（点击小时或分钟原地高亮进入微调） */}
      <View style={styles.clockRow}>
        <Pressable
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
            setEditing((prev) => (prev === 'hour' ? 'none' : 'hour'));
          }}
          style={[styles.digitSlot, editing === 'hour' && styles.digitSlotActive]}
        >
          <Text style={[Typography.monolith, { color: digitColor }]}>
            {String(hour).padStart(2, '0')}
          </Text>
        </Pressable>

        <Text style={[Typography.monolith, { color: armed ? Palette.solar : Palette.inkFaint, marginHorizontal: 2 }]}>
          :
        </Text>

        <Pressable
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
            setEditing((prev) => (prev === 'minute' ? 'none' : 'minute'));
          }}
          style={[styles.digitSlot, editing === 'minute' && styles.digitSlotActive]}
        >
          <Text style={[Typography.monolith, { color: digitColor }]}>
            {String(minute).padStart(2, '0')}
          </Text>
        </Pressable>
      </View>

      {/* 原地步进控制器：选中时/分显示 ±1 精密棘轮；平时显示 -15/-5/+5/+15 快捷刻度 */}
      {editing !== 'none' ? (
        <View style={styles.inlineStepper}>
          <Pressable onPress={() => stepActiveUnit(-1)} style={styles.stepBtn}>
            <Ionicons name="remove" size={18} color={Palette.ink} />
            <Text style={[Typography.caption, { color: Palette.ink, marginLeft: 4 }]}>
              {editing === 'hour' ? '-1 时' : '-1 分'}
            </Text>
          </Pressable>

          <Pressable onPress={() => setEditing('none')} style={styles.doneStepBtn}>
            <Text style={[Typography.caption, { color: Palette.void, fontWeight: '600' }]}>完成</Text>
          </Pressable>

          <Pressable onPress={() => stepActiveUnit(1)} style={styles.stepBtn}>
            <Text style={[Typography.caption, { color: Palette.ink, marginRight: 4 }]}>
              {editing === 'hour' ? '+1 时' : '+1 分'}
            </Text>
            <Ionicons name="add" size={18} color={Palette.ink} />
          </Pressable>
        </View>
      ) : (
        <View style={styles.quickBar}>
          {[
            { label: '-15m', delta: -15 },
            { label: '-5m', delta: -5 },
            { label: '+5m', delta: 5 },
            { label: '+15m', delta: 15 },
          ].map((item) => (
            <Pressable
              key={item.label}
              onPress={() => shiftMinutes(item.delta)}
              style={({ pressed }) => [styles.tickPill, pressed && styles.tickPillPressed]}
            >
              <Text style={[Typography.caption, { color: Palette.inkMuted }]}>{item.label}</Text>
            </Pressable>
          ))}
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    alignItems: 'center',
  },
  clockRow: {
    flexDirection: 'row',
    alignItems: 'center',
    marginTop: 10,
  },
  digitSlot: {
    paddingHorizontal: 10,
    paddingVertical: 2,
    borderRadius: 18,
    borderWidth: 1,
    borderColor: 'transparent',
  },
  digitSlotActive: {
    backgroundColor: 'rgba(255, 154, 60, 0.14)',
    borderColor: 'rgba(255, 154, 60, 0.55)',
  },
  quickBar: {
    flexDirection: 'row',
    gap: 8,
    marginTop: 18,
  },
  tickPill: {
    paddingHorizontal: 14,
    height: 34,
    borderRadius: 17,
    backgroundColor: 'rgba(255, 246, 232, 0.06)',
    borderWidth: 0.75,
    borderColor: Palette.hairline,
    alignItems: 'center',
    justifyContent: 'center',
  },
  tickPillPressed: {
    backgroundColor: Palette.solarDim,
    borderColor: Palette.solar,
  },
  inlineStepper: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    marginTop: 18,
  },
  stepBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 16,
    height: 38,
    borderRadius: 19,
    backgroundColor: Palette.chassisRaised,
    borderWidth: 0.75,
    borderColor: Palette.hairlineStrong,
  },
  doneStepBtn: {
    paddingHorizontal: 18,
    height: 38,
    borderRadius: 19,
    backgroundColor: Palette.solar,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
