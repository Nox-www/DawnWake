import React, { useState } from 'react';
import {
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  Vibration,
  View,
} from 'react-native';
import Slider from '@react-native-community/slider';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { BUILTIN_SOUNDS, VIBRATION_MODES } from '../data/sounds';
import { HelpTipButton, LiquidGlassSurface } from '../components/LiquidGlass';
import { Colors, Type } from '../theme/tokens';
import { WakeConfigState } from './WakeScreen';

export function DeviceTestScreen({
  config,
  manualTorchLevel,
  demoRunning,
  playingSoundId,
  onSetManualTorch,
  onToggleDemo,
  onUpdate,
  onTogglePreviewSound,
}: {
  config: WakeConfigState;
  manualTorchLevel: number;
  demoRunning: boolean;
  playingSoundId: string | null;
  onSetManualTorch: (level: number) => void;
  onToggleDemo: () => void;
  onUpdate: (patch: Partial<WakeConfigState>) => void;
  onTogglePreviewSound: () => void;
}) {
  const [unlockConfirmOpen, setUnlockConfirmOpen] = useState(false);

  const activeSoundName =
    config.soundId === 'custom_mp3'
      ? config.customMp3Name ?? '已导入本地 MP3'
      : BUILTIN_SOUNDS.find((s) => s.id === config.soundId)?.title ?? '晨曦电钢';

  const modeTitle = VIBRATION_MODES.find((m) => m.id === config.vibrationMode)?.title ?? '跟随旋律起伏';

  const zoneTip =
    config.vibrationAmplitude <= 45
      ? '3 米静音参考区（极轻触感，几乎无桌面共振）'
      : config.vibrationAmplitude <= 120
        ? '轻中度提醒区（建议放床头走开 3 米实测）'
        : '强震区（硬木桌面可能产生明显共振声）';

  const triggerTestVibration = () => {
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
    <ScrollView showsVerticalScrollIndicator={false} contentContainerStyle={styles.scrollContent}>
      <View>
        <Text style={[Type.pageTitle, { color: Colors.textPrimary }]}>设备自测</Text>
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
          手电筒档位、震动儿童锁与 10 首铃声一站式联测 · 点击旁侧「?」查看细节
        </Text>
      </View>

      {/* 卡片 1：手电筒档位 & 15 秒日出演示 */}
      <View style={styles.card}>
        <View style={styles.cardTitleRow}>
          <Ionicons name="flashlight" size={18} color={Colors.dawnAmber} />
          <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
            手电筒多档试灯（4 档）
          </Text>
        </View>
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 4, marginBottom: 12 }]}>
          Expo Go 演示模式模拟 4 档光晕反馈；原生 APK 将直接驱动 OPPO 硬件 1~4 档闪光灯
        </Text>

        <View style={styles.torchRow}>
          {[0, 1, 2, 3, 4].map((lvl) => {
            const active = manualTorchLevel === lvl;
            return (
              <Pressable
                key={lvl}
                onPress={() => {
                  Haptics.selectionAsync().catch(() => {});
                  onSetManualTorch(lvl);
                }}
                style={[styles.torchBtn, active && styles.torchBtnActive]}
              >
                <Text
                  style={[
                    Type.optionLabel,
                    { color: active ? '#1A1104' : Colors.textPrimary, fontWeight: active ? '700' : '500' },
                  ]}
                >
                  {lvl === 0 ? '关' : `${lvl}档`}
                </Text>
              </Pressable>
            );
          })}
        </View>

        {/* 短按钮 + 旁边 ? 图标（绝不截断文字） */}
        <View style={styles.actionRow}>
          <Pressable
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium).catch(() => {});
              onToggleDemo();
            }}
            style={({ pressed }) => [
              styles.primaryBtn,
              demoRunning && { backgroundColor: Colors.cautionCoral },
              pressed && { opacity: 0.88 },
            ]}
          >
            <Ionicons name={demoRunning ? 'stop' : 'play'} size={17} color="#1A1104" />
            <Text style={[Type.buttonLabel, { color: '#1A1104', marginLeft: 8 }]}>
              {demoRunning ? '停止 15 秒演示' : '开始 15 秒日出演示'}
            </Text>
          </Pressable>
          <HelpTipButton
            title="15 秒日出全流程演示"
            body="将原本 30 分钟的生物钟调光曲线浓缩为 15 秒：依次经历 1 档微光 → 2 档 → 3 档 → 4 档峰值，到达终点后自动触发你选中的铃声与旋律震动，方便睡前快速验收效果。"
          />
        </View>
      </View>

      {/* 卡片 2：振幅全区间（10~255）+ 儿童锁 + 短按钮/? */}
      <View style={styles.card}>
        <View style={styles.cardHeader}>
          <View style={styles.cardTitleRow}>
            <Ionicons name="pulse" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              震动幅度（10~255）
            </Text>
          </View>

          <Pressable
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
              if (config.vibrationChildLock) {
                setUnlockConfirmOpen(true);
              } else {
                onUpdate({ vibrationChildLock: true });
              }
            }}
            style={[
              styles.lockChip,
              config.vibrationChildLock && styles.lockChipLocked,
            ]}
          >
            <Ionicons
              name={config.vibrationChildLock ? 'lock-closed' : 'lock-open-outline'}
              size={14}
              color={config.vibrationChildLock ? Colors.safeSage : Colors.textSecondary}
            />
            <Text
              style={[
                Type.microTag,
                {
                  color: config.vibrationChildLock ? Colors.safeSage : Colors.textPrimary,
                  marginLeft: 5,
                },
              ]}
            >
              {config.vibrationChildLock ? '已锁定' : '儿童锁'}
            </Text>
          </Pressable>
        </View>

        <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>
          当前 {config.vibrationAmplitude} / 255（{Math.round((config.vibrationAmplitude / 255) * 100)}%）
        </Text>
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 3 }]}>
          {zoneTip}
        </Text>

        <View style={{ marginVertical: 10 }}>
          <Slider
            value={config.vibrationAmplitude}
            minimumValue={10}
            maximumValue={255}
            step={1}
            disabled={config.vibrationChildLock}
            onValueChange={(v) => {
              if (!config.vibrationChildLock) {
                onUpdate({ vibrationAmplitude: Math.round(v) });
              }
            }}
            minimumTrackTintColor={config.vibrationChildLock ? Colors.textHint : Colors.dawnAmber}
            maximumTrackTintColor="#2A2E3D"
            thumbTintColor={config.vibrationChildLock ? Colors.textSecondary : Colors.dawnAmber}
          />
        </View>

        <View style={styles.actionRow}>
          <Pressable
            onPress={triggerTestVibration}
            style={({ pressed }) => [styles.secondaryBtn, pressed && { opacity: 0.84 }]}
          >
            <Ionicons name="radio-button-on" size={16} color={Colors.dawnAmber} />
            <Text style={[Type.buttonLabel, { color: Colors.textPrimary, marginLeft: 8 }]}>
              床头试震 2.5 秒
            </Text>
          </Pressable>
          <HelpTipButton
            title="3 米静音校准与儿童锁"
            body={`当前模式：${modeTitle}。\n\n把手机平放在床头柜后点「床头试震」，走开 3 米听一听是否完全无共振声。调到满意数值后点击右上角「儿童锁」，滑块将被锁死，防止夜间误触调成强震。`}
          />
        </View>
      </View>

      {/* 卡片 3：铃声免耳机直听测试 */}
      <View style={styles.card}>
        <View style={styles.cardTitleRow}>
          <Ionicons name="headset" size={18} color={Colors.safeSage} />
          <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
            铃声与旋律测试
          </Text>
        </View>
        <Text style={[Type.optionLabel, { color: Colors.textPrimary, marginTop: 10 }]}>
          当前铃声：{activeSoundName}
        </Text>
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 3, marginBottom: 12 }]}>
          试听不限耳机；正式闹钟到点时仍严格仅耳机媒体通道输出
        </Text>

        <View style={styles.actionRow}>
          <Pressable
            onPress={onTogglePreviewSound}
            style={({ pressed }) => [
              styles.secondaryBtn,
              Boolean(playingSoundId) && styles.secondaryBtnStop,
              pressed && { opacity: 0.85 },
            ]}
          >
            <Ionicons
              name={playingSoundId ? 'stop' : 'play'}
              size={16}
              color={playingSoundId ? Colors.cautionCoral : Colors.dawnAmber}
            />
            <Text
              style={[
                Type.buttonLabel,
                { color: playingSoundId ? Colors.cautionCoral : Colors.textPrimary, marginLeft: 8 },
              ]}
            >
              {playingSoundId ? '停止试听' : '立即试听铃声'}
            </Text>
          </Pressable>
          <HelpTipButton
            title="铃声试听说明"
            body="支持直接试听全部 10 首内置高品质柔和音色，以及你导入的本地 MP3。你可以随时不戴耳机试听挑选，而在真正早晨触发闹钟时，App 会检测蓝牙/有线耳机路由，未接耳机则保持 100% 静音。"
          />
        </View>
      </View>

      {/* 儿童锁二次确认液态玻璃弹窗 */}
      <Modal
        visible={unlockConfirmOpen}
        transparent
        animationType="fade"
        onRequestClose={() => setUnlockConfirmOpen(false)}
      >
        <Pressable style={styles.modalBackdrop} onPress={() => setUnlockConfirmOpen(false)}>
          <Pressable onPress={(e) => e.stopPropagation()} style={styles.modalWrap}>
            <LiquidGlassSurface intensity={68} radius={26} style={styles.modalCard}>
              <Text style={[Type.sectionTitle, { color: Colors.textPrimary }]}>解除振幅儿童锁？</Text>
              <Text style={[Type.hint, { color: Colors.textSecondary, fontSize: 13, lineHeight: 20, marginTop: 8 }]}>
                解锁后可自由拖动 10~255 全区间振幅滑块。调好后建议重新点击锁定，防止误触调成强震。
              </Text>
              <View style={styles.modalBtns}>
                <Pressable onPress={() => setUnlockConfirmOpen(false)} style={styles.modalCancel}>
                  <Text style={[Type.buttonLabel, { fontSize: 14, color: Colors.textSecondary }]}>保持锁定</Text>
                </Pressable>
                <Pressable
                  onPress={() => {
                    onUpdate({ vibrationChildLock: false });
                    setUnlockConfirmOpen(false);
                  }}
                  style={styles.modalConfirm}
                >
                  <Text style={[Type.buttonLabel, { fontSize: 14, color: '#1A1104' }]}>确认解锁</Text>
                </Pressable>
              </View>
            </LiquidGlassSurface>
          </Pressable>
        </Pressable>
      </Modal>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  scrollContent: {
    paddingHorizontal: 18,
    paddingTop: 12,
    paddingBottom: 112,
    gap: 14,
  },
  card: {
    backgroundColor: Colors.bgCard,
    borderRadius: 24,
    borderWidth: 1,
    borderColor: Colors.hairline,
    padding: 18,
  },
  cardHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 10,
  },
  cardTitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  torchRow: {
    flexDirection: 'row',
    gap: 8,
    marginBottom: 12,
  },
  torchBtn: {
    flex: 1,
    height: 46,
    borderRadius: 13,
    backgroundColor: Colors.bgCardSubtle,
    alignItems: 'center',
    justifyContent: 'center',
  },
  torchBtnActive: {
    backgroundColor: Colors.dawnAmber,
  },
  actionRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  primaryBtn: {
    flex: 1,
    height: 46,
    borderRadius: 14,
    backgroundColor: Colors.dawnAmber,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
  secondaryBtn: {
    flex: 1,
    height: 44,
    borderRadius: 14,
    backgroundColor: Colors.bgCardSubtle,
    borderWidth: 1,
    borderColor: Colors.hairline,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
  secondaryBtnStop: {
    borderColor: 'rgba(240, 123, 103, 0.45)',
    backgroundColor: Colors.cautionCoralSoft,
  },
  lockChip: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 10,
    backgroundColor: Colors.bgCardSubtle,
    borderWidth: 1,
    borderColor: Colors.hairline,
  },
  lockChipLocked: {
    backgroundColor: Colors.safeSageSoft,
    borderColor: 'rgba(91, 196, 137, 0.42)',
  },
  modalBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(5, 6, 10, 0.58)',
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: 28,
  },
  modalWrap: {
    width: '100%',
    maxWidth: 350,
  },
  modalCard: {
    padding: 20,
  },
  modalBtns: {
    flexDirection: 'row',
    gap: 10,
    marginTop: 18,
  },
  modalCancel: {
    flex: 1,
    height: 42,
    borderRadius: 12,
    backgroundColor: 'rgba(255,255,255,0.08)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  modalConfirm: {
    flex: 1,
    height: 42,
    borderRadius: 12,
    backgroundColor: Colors.dawnAmber,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
