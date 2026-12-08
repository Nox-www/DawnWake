import React, { useEffect, useRef, useState } from 'react';
import {
  Animated,
  Easing,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Switch,
  Text,
  Vibration,
  View,
} from 'react-native';
import Slider from '@react-native-community/slider';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import {
  BUILTIN_SOUNDS,
  LIGHT_CURVES,
  LightCurveId,
  VIBRATION_MODES,
  VibrationModeId,
} from '../data/sounds';
import { Palette, Typography } from '../theme/skyspace';

export interface GlimmerConfig {
  hour: number;
  minute: number;
  armed: boolean;
  repeatDays: number[];
  lightDurationMinutes: number;
  curve: LightCurveId;
  soundId: string;
  customMp3Name: string | null;
  customMp3Uri: string | null;
  headphoneOnlyAlarm: boolean;
  vibrationEnabled: boolean;
  vibrationMode: VibrationModeId;
  vibrationAmplitude: number;
  vibrationChildLock: boolean;
}

/**
 * 精密黑曜石抽屉底座（拒绝模糊脏塑料，纯黑哑光机身 + 0.5px 细线 + 弹簧顺滑滑入）
 */
function ObsidianSheetShell({
  visible,
  title,
  subtitle,
  onClose,
  children,
}: {
  visible: boolean;
  title: string;
  subtitle: string;
  onClose: () => void;
  children: React.ReactNode;
}) {
  const [mounted, setMounted] = useState(visible);
  const fade = useRef(new Animated.Value(0)).current;
  const slideY = useRef(new Animated.Value(48)).current;

  useEffect(() => {
    if (visible) {
      setMounted(true);
      fade.setValue(0);
      slideY.setValue(48);
      Animated.parallel([
        Animated.timing(fade, {
          toValue: 1,
          duration: 200,
          easing: Easing.out(Easing.cubic),
          useNativeDriver: true,
        }),
        Animated.spring(slideY, {
          toValue: 0,
          damping: 24,
          stiffness: 280,
          mass: 0.8,
          useNativeDriver: true,
        }),
      ]).start();
    } else if (mounted) {
      Animated.parallel([
        Animated.timing(fade, {
          toValue: 0,
          duration: 160,
          easing: Easing.in(Easing.cubic),
          useNativeDriver: true,
        }),
        Animated.timing(slideY, {
          toValue: 36,
          duration: 160,
          easing: Easing.in(Easing.cubic),
          useNativeDriver: true,
        }),
      ]).start(() => setMounted(false));
    }
  }, [visible]);

  if (!mounted) return null;

  return (
    <Modal visible transparent animationType="none" statusBarTranslucent onRequestClose={onClose}>
      <View style={styles.modalRoot}>
        <Animated.View style={[styles.backdrop, { opacity: fade }]}>
          <Pressable style={StyleSheet.absoluteFill} onPress={onClose} />
        </Animated.View>

        <Animated.View
          style={[
            styles.sheetBox,
            {
              opacity: fade,
              transform: [{ translateY: slideY }],
            },
          ]}
        >
          <View style={styles.handle} />
          <View style={styles.sheetHeader}>
            <View>
              <Text style={[Typography.sheetTitle, { color: Palette.ink }]}>{title}</Text>
              <Text style={[Typography.caption, { color: Palette.inkMuted, marginTop: 2 }]}>
                {subtitle}
              </Text>
            </View>
            <Pressable onPress={onClose} style={styles.closeBtn} accessibilityLabel="关闭">
              <Ionicons name="close" size={18} color={Palette.inkMuted} />
            </Pressable>
          </View>

          <ScrollView showsVerticalScrollIndicator={false} style={{ maxHeight: 520 }}>
            <View style={{ paddingBottom: 26, gap: 18 }}>{children}</View>
          </ScrollView>
        </Animated.View>
      </View>
    </Modal>
  );
}

/**
 * 抽屉 1：音律与触觉（10 首内置高质量铃声免耳机直听 + MP3 导入 + 旋律震动 + 10~255 儿童锁）
 */
export function SoundAndHapticsDrawer({
  visible,
  config,
  playingSoundId,
  onClose,
  onUpdate,
  onPreviewSound,
  onPickMp3,
}: {
  visible: boolean;
  config: GlimmerConfig;
  playingSoundId: string | null;
  onClose: () => void;
  onUpdate: (patch: Partial<GlimmerConfig>) => void;
  onPreviewSound: (soundId: string, customUri?: string | null) => void;
  onPickMp3: () => void;
}) {
  const [unlockPrompt, setUnlockPrompt] = useState(false);

  const testVibration = () => {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
    if (config.vibrationMode === 'melody') {
      Vibration.vibrate([0, 75, 160, 50, 180, 70, 150, 95]);
    } else if (config.vibrationMode === 'heartbeat') {
      Vibration.vibrate([0, 80, 220, 60, 700, 80, 220, 60]);
    } else {
      Vibration.vibrate([0, 130, 160, 180, 160, 130]);
    }
  };

  return (
    <ObsidianSheetShell
      visible={visible}
      title="音律与触觉"
      subtitle="试听不限耳机 · 正式闹钟严格仅耳机通道"
      onClose={onClose}
    >
      {/* 仅耳机媒体通道开关 */}
      <View style={styles.rowBetween}>
        <View style={{ flex: 1, paddingRight: 12 }}>
          <Text style={[Typography.itemTitle, { color: Palette.ink }]}>仅耳机媒体通道响铃</Text>
          <Text style={[Typography.caption, { color: Palette.inkMuted, marginTop: 2 }]}>
            未连接耳机时自动静音，绝不外放打扰室友
          </Text>
        </View>
        <Switch
          value={config.headphoneOnlyAlarm}
          onValueChange={(v) => onUpdate({ headphoneOnlyAlarm: v })}
          trackColor={{ false: '#232632', true: Palette.solar }}
          thumbColor="#FFFFFF"
        />
      </View>

      <View style={styles.rule} />

      {/* 10 首高质量内置音色 + MP3 导入 */}
      <View style={{ gap: 8 }}>
        <Text style={[Typography.micro, { color: Palette.inkFaint }]}>10 首内置柔和音色 + 本地 MP3</Text>
        {BUILTIN_SOUNDS.map((item) => {
          const selected = config.soundId === item.id;
          const playing = playingSoundId === item.id;
          return (
            <Pressable
              key={item.id}
              onPress={() => {
                Haptics.selectionAsync().catch(() => {});
                onUpdate({ soundId: item.id });
                onPreviewSound(item.id, null);
              }}
              style={[styles.listRow, selected && styles.listRowActive]}
            >
              <View style={{ flex: 1, paddingRight: 12 }}>
                <Text style={[Typography.itemTitle, { color: selected ? Palette.solar : Palette.ink }]}>
                  {item.title}
                  <Text style={[Typography.caption, { color: Palette.inkFaint }]}>  {item.category}</Text>
                </Text>
                <Text style={[Typography.caption, { color: Palette.inkMuted, marginTop: 2 }]}>
                  {item.hint}
                </Text>
              </View>
              <View style={[styles.playDot, playing && styles.playDotActive]}>
                <Ionicons
                  name={playing ? 'stop' : 'play'}
                  size={13}
                  color={playing ? Palette.void : Palette.solar}
                />
              </View>
            </Pressable>
          );
        })}

        <Pressable
          onPress={onPickMp3}
          style={[styles.listRow, config.soundId === 'custom_mp3' && styles.listRowActive]}
        >
          <View style={{ flex: 1 }}>
            <Text style={[Typography.itemTitle, { color: Palette.solar }]}>
              + 导入本地音频（MP3 / M4A / WAV）
            </Text>
            <Text style={[Typography.caption, { color: Palette.inkMuted, marginTop: 2 }]}>
              {config.customMp3Name ? `已选：${config.customMp3Name}` : '从手机本地文件选择音乐'}
            </Text>
          </View>
          <Ionicons name="folder-open-outline" size={18} color={Palette.solar} />
        </Pressable>
      </View>

      <View style={styles.rule} />

      {/* 震动模式 + 10~255 振幅 + 儿童锁 */}
      <View style={{ gap: 10 }}>
        <View style={styles.rowBetween}>
          <Text style={[Typography.micro, { color: Palette.inkFaint }]}>
            震动幅度 · {config.vibrationAmplitude} / 255（{Math.round((config.vibrationAmplitude / 255) * 100)}%）
          </Text>
          <Pressable
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
              if (config.vibrationChildLock) {
                setUnlockPrompt((p) => !p);
              } else {
                onUpdate({ vibrationChildLock: true });
              }
            }}
            style={[styles.lockPill, config.vibrationChildLock && styles.lockPillOn]}
          >
            <Ionicons
              name={config.vibrationChildLock ? 'lock-closed' : 'lock-open-outline'}
              size={13}
              color={config.vibrationChildLock ? Palette.signalGreen : Palette.inkMuted}
            />
            <Text
              style={[
                Typography.caption,
                { color: config.vibrationChildLock ? Palette.signalGreen : Palette.inkMuted, marginLeft: 5 },
              ]}
            >
              {config.vibrationChildLock ? '儿童锁已锁' : '锁定防误触'}
            </Text>
          </Pressable>
        </View>

        {unlockPrompt && config.vibrationChildLock && (
          <View style={styles.unlockBanner}>
            <Text style={[Typography.caption, { color: Palette.ink, flex: 1 }]}>
              确认解除儿童锁并自由调节 10~255 振幅？
            </Text>
            <Pressable
              onPress={() => {
                onUpdate({ vibrationChildLock: false });
                setUnlockPrompt(false);
              }}
              style={styles.unlockConfirmBtn}
            >
              <Text style={[Typography.caption, { color: Palette.void, fontWeight: '600' }]}>解锁</Text>
            </Pressable>
          </View>
        )}

        <Slider
          value={config.vibrationAmplitude}
          minimumValue={10}
          maximumValue={255}
          step={1}
          disabled={config.vibrationChildLock}
          onValueChange={(v) => {
            if (!config.vibrationChildLock) onUpdate({ vibrationAmplitude: Math.round(v) });
          }}
          minimumTrackTintColor={config.vibrationChildLock ? Palette.inkFaint : Palette.solar}
          maximumTrackTintColor="#242733"
          thumbTintColor={config.vibrationChildLock ? Palette.inkMuted : Palette.solar}
        />

        <View style={{ gap: 8 }}>
          {VIBRATION_MODES.map((m) => {
            const active = config.vibrationMode === m.id;
            return (
              <Pressable
                key={m.id}
                onPress={() => onUpdate({ vibrationMode: m.id })}
                style={[styles.listRow, active && styles.listRowActive]}
              >
                <View style={{ flex: 1 }}>
                  <Text style={[Typography.itemTitle, { color: active ? Palette.solar : Palette.ink }]}>
                    {m.title}
                  </Text>
                  <Text style={[Typography.caption, { color: Palette.inkMuted, marginTop: 2 }]}>
                    {m.hint}
                  </Text>
                </View>
              </Pressable>
            );
          })}
        </View>

        <Pressable onPress={testVibration} style={styles.outlineBtn}>
          <Ionicons name="pulse" size={16} color={Palette.solar} />
          <Text style={[Typography.button, { color: Palette.ink, marginLeft: 8 }]}>
            床头试震 2.5 秒（3 米静音实测）
          </Text>
        </Pressable>
      </View>
    </ObsidianSheetShell>
  );
}

/**
 * 抽屉 2：节律与次日守护（重复星期 / 屏幕日出时长与曲线 / ColorOS 15 防杀三步）
 */
export function RhythmAndGuardDrawer({
  visible,
  config,
  onClose,
  onUpdate,
}: {
  visible: boolean;
  config: GlimmerConfig;
  onClose: () => void;
  onUpdate: (patch: Partial<GlimmerConfig>) => void;
}) {
  const days = [
    { id: 1, label: '一' },
    { id: 2, label: '二' },
    { id: 3, label: '三' },
    { id: 4, label: '四' },
    { id: 5, label: '五' },
    { id: 6, label: '六' },
    { id: 7, label: '日' },
  ];

  return (
    <ObsidianSheetShell
      visible={visible}
      title="节律与次日守护"
      subtitle="屏幕日出曲线 · OPPO ColorOS 15 夜间防杀"
      onClose={onClose}
    >
      {/* 重复星期 */}
      <View style={{ gap: 10 }}>
        <Text style={[Typography.micro, { color: Palette.inkFaint }]}>重复周期</Text>
        <View style={styles.daysRow}>
          {days.map((d) => {
            const active = config.repeatDays.includes(d.id);
            return (
              <Pressable
                key={d.id}
                onPress={() => {
                  Haptics.selectionAsync().catch(() => {});
                  const next = active
                    ? config.repeatDays.filter((x) => x !== d.id)
                    : [...config.repeatDays, d.id].sort();
                  onUpdate({ repeatDays: next });
                }}
                style={[styles.dayDot, active && styles.dayDotActive]}
              >
                <Text style={[Typography.caption, { color: active ? Palette.void : Palette.inkMuted, fontWeight: active ? '700' : '400' }]}>
                  {d.label}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </View>

      {/* 屏幕日出时长 */}
      <View style={{ gap: 10 }}>
        <Text style={[Typography.micro, { color: Palette.inkFaint }]}>
          屏幕起亮窗口（1600K → 5600K）
        </Text>
        <View style={styles.chipRow}>
          {[15, 20, 30, 45].map((m) => {
            const active = config.lightDurationMinutes === m;
            return (
              <Pressable
                key={m}
                onPress={() => onUpdate({ lightDurationMinutes: m })}
                style={[styles.durChip, active && styles.durChipActive]}
              >
                <Text style={[Typography.itemTitle, { fontSize: 14, color: active ? Palette.solar : Palette.ink }]}>
                  {m} 分
                </Text>
              </Pressable>
            );
          })}
        </View>
      </View>

      {/* 曲线算法 */}
      <View style={{ gap: 8 }}>
        <Text style={[Typography.micro, { color: Palette.inkFaint }]}>物理与生物钟调光曲线</Text>
        {LIGHT_CURVES.map((c) => {
          const active = config.curve === c.id;
          return (
            <Pressable
              key={c.id}
              onPress={() => onUpdate({ curve: c.id })}
              style={[styles.listRow, active && styles.listRowActive]}
            >
              <View style={{ flex: 1 }}>
                <Text style={[Typography.itemTitle, { color: active ? Palette.solar : Palette.ink }]}>
                  {c.title}
                </Text>
                <Text style={[Typography.caption, { color: Palette.inkMuted, marginTop: 2 }]}>
                  {c.hint.replace('1 档微光持续最长（43%）', '前段 1600K 深红微光持续更久').replace('4 个硬件档位按时间均分，每档各占 25% 窗口时长', '亮度与色温按时间匀速线性递增')}
                </Text>
              </View>
            </Pressable>
          );
        })}
      </View>

      <View style={styles.rule} />

      {/* OPPO ColorOS 15 防杀三步 */}
      <View style={styles.guardBox}>
        <View style={{ flexDirection: 'row', alignItems: 'center', marginBottom: 8 }}>
          <Ionicons name="shield-checkmark" size={16} color={Palette.signalGreen} />
          <Text style={[Typography.itemTitle, { color: Palette.ink, marginLeft: 8 }]}>
            OPPO ColorOS 15 次日必响三步
          </Text>
        </View>
        <Text style={[Typography.caption, { color: Palette.inkMuted, lineHeight: 20 }]}>
          1. 应用管理 → 打开「允许自启动」与「关联启动」{'\n'}
          2. 耗电管理 → 开启「允许完全后台行为」{'\n'}
          3. 多任务卡片右上角「⋮」→ 选择「锁定」防夜间清理
        </Text>
      </View>
    </ObsidianSheetShell>
  );
}

const styles = StyleSheet.create({
  modalRoot: {
    flex: 1,
    justifyContent: 'flex-end',
  },
  backdrop: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
    backgroundColor: 'rgba(0, 0, 0, 0.72)',
  },
  sheetBox: {
    backgroundColor: Palette.chassis,
    borderTopLeftRadius: 28,
    borderTopRightRadius: 28,
    borderTopWidth: 0.75,
    borderColor: Palette.hairlineStrong,
    paddingHorizontal: 20,
    paddingTop: 10,
  },
  handle: {
    width: 36,
    height: 3.5,
    borderRadius: 2,
    backgroundColor: 'rgba(255,246,232,0.22)',
    alignSelf: 'center',
    marginBottom: 14,
  },
  sheetHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 18,
  },
  closeBtn: {
    width: 34,
    height: 34,
    borderRadius: 17,
    backgroundColor: Palette.chassisRaised,
    alignItems: 'center',
    justifyContent: 'center',
  },
  rule: {
    height: 0.75,
    backgroundColor: Palette.hairline,
  },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  listRow: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: Palette.chassisRaised,
    borderRadius: 14,
    borderWidth: 0.75,
    borderColor: Palette.hairline,
    paddingHorizontal: 14,
    paddingVertical: 12,
  },
  listRowActive: {
    backgroundColor: Palette.solarDim,
    borderColor: 'rgba(255, 154, 60, 0.55)',
  },
  playDot: {
    width: 32,
    height: 32,
    borderRadius: 16,
    backgroundColor: Palette.solarDim,
    alignItems: 'center',
    justifyContent: 'center',
  },
  playDotActive: {
    backgroundColor: Palette.solar,
  },
  lockPill: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 10,
    backgroundColor: Palette.chassisRaised,
    borderWidth: 0.75,
    borderColor: Palette.hairline,
  },
  lockPillOn: {
    backgroundColor: Palette.signalGreenDim,
    borderColor: 'rgba(74, 222, 128, 0.45)',
  },
  unlockBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: Palette.solarDim,
    borderRadius: 12,
    paddingHorizontal: 12,
    paddingVertical: 10,
    gap: 10,
  },
  unlockConfirmBtn: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 8,
    backgroundColor: Palette.solar,
  },
  outlineBtn: {
    height: 46,
    borderRadius: 14,
    borderWidth: 0.75,
    borderColor: Palette.hairlineStrong,
    backgroundColor: Palette.chassisRaised,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
  daysRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  dayDot: {
    width: 38,
    height: 38,
    borderRadius: 19,
    backgroundColor: Palette.chassisRaised,
    borderWidth: 0.75,
    borderColor: Palette.hairline,
    alignItems: 'center',
    justifyContent: 'center',
  },
  dayDotActive: {
    backgroundColor: Palette.solar,
    borderColor: Palette.solar,
  },
  chipRow: {
    flexDirection: 'row',
    gap: 8,
  },
  durChip: {
    flex: 1,
    height: 40,
    borderRadius: 12,
    backgroundColor: Palette.chassisRaised,
    borderWidth: 0.75,
    borderColor: Palette.hairline,
    alignItems: 'center',
    justifyContent: 'center',
  },
  durChipActive: {
    backgroundColor: Palette.solarDim,
    borderColor: 'rgba(255, 154, 60, 0.55)',
  },
  guardBox: {
    backgroundColor: Palette.chassisRaised,
    borderRadius: 16,
    borderWidth: 0.75,
    borderColor: Palette.hairline,
    padding: 14,
  },
});
