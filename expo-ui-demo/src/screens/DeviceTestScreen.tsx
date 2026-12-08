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
import { HelpTipButton, SoftFrostSurface } from '../components/LiquidGlass';
import { Colors, Type } from '../theme/tokens';
import { WakeConfigState } from './WakeScreen';

export function DeviceTestScreen({
  config,
  playingSoundId,
  onStartScreenSunriseDemo,
  onUpdate,
  onTogglePreviewSound,
}: {
  config: WakeConfigState;
  playingSoundId: string | null;
  onStartScreenSunriseDemo: (durationSec: number) => void;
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
      ? '3 米静音参考区（极轻触感，几乎无床板共振）'
      : config.vibrationAmplitude <= 120
        ? '轻中度提醒区（建议放床头实地听测）'
        : '强震区（硬木板或金属床架可能产生明显共振声）';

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
          屏幕日出实测、全区间震动儿童锁与 10 首铃声直听 · 点「?」看说明
        </Text>
      </View>

      {/* 卡片 1：全屏屏幕日出光（替代手电筒） */}
      <SoftFrostSurface intensity={34} radius={28} style={styles.card}>
        <View style={styles.cardTitleRow}>
          <Ionicons name="sunny" size={18} color={Colors.dawnAmber} />
          <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
            屏幕日出光实测（1600K → 5600K）
          </Text>
        </View>
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 4, marginBottom: 14 }]}>
          调用屏幕真实亮度从 2% 无级拉升至 100%（800 nit），退出自动恢复原亮度
        </Text>

        {/* 色温阶段一览 */}
        <View style={styles.kelvinRow}>
          {[
            { k: '1600K', label: '深红启光', color: '#8E250E' },
            { k: '2600K', label: '暖橙过渡', color: '#D96B27' },
            { k: '4200K', label: '琥珀晨金', color: '#F3B45A' },
            { k: '5600K', label: '日光暖白', color: '#FFF3DF' },
          ].map((item) => (
            <View key={item.k} style={styles.kelvinChip}>
              <View style={[styles.kelvinDot, { backgroundColor: item.color }]} />
              <Text style={[Type.microTag, { color: Colors.textPrimary, marginTop: 4 }]}>{item.k}</Text>
              <Text style={[Type.microTag, { color: Colors.textHint, fontSize: 10 }]}>{item.label}</Text>
            </View>
          ))}
        </View>

        <View style={styles.actionRow}>
          <Pressable
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium).catch(() => {});
              onStartScreenSunriseDemo(15);
            }}
            style={({ pressed }) => [styles.primaryBtn, pressed && { opacity: 0.88 }]}
          >
            <Ionicons name="play" size={17} color="#1A1104" />
            <Text style={[Type.buttonLabel, { color: '#1A1104', marginLeft: 8 }]}>
              开始 15 秒全屏日出
            </Text>
          </Pressable>
          <HelpTipButton
            title="屏幕日出全屏实测"
            body="今晚拉上床帘关灯后，把手机正面朝你放 30~50cm 处，点此按钮闭眼体验 15 秒：屏幕会从 2% 深红微光丝滑渐变到 100% 晨白，达峰时自动播放你选好的铃声。退出后屏幕亮度会自动恢复。"
          />
        </View>
      </SoftFrostSurface>

      {/* 卡片 2：振幅全区间（10~255）+ 儿童锁 */}
      <SoftFrostSurface intensity={34} radius={28} style={styles.card}>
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
            style={[styles.lockChip, config.vibrationChildLock && styles.lockChipLocked]}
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
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 3 }]}>{zoneTip}</Text>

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
            maximumTrackTintColor="rgba(255,255,255,0.16)"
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
            title="宿舍 3 米静音校准与儿童锁"
            body={`当前模式：${modeTitle}。\n\n把手机平放在床铺枕边后点「床头试震」，确认不会引起床架共振吵到上下铺室友。调好后点右上角「儿童锁」锁死滑块，防误触。`}
          />
        </View>
      </SoftFrostSurface>

      {/* 卡片 3：铃声免耳机直听 */}
      <SoftFrostSurface intensity={34} radius={28} style={styles.card}>
        <View style={styles.cardTitleRow}>
          <Ionicons name="headset" size={18} color={Colors.safeSage} />
          <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
            铃声直听测试
          </Text>
        </View>
        <Text style={[Type.optionLabel, { color: Colors.textPrimary, marginTop: 10 }]}>
          当前铃声：{activeSoundName}
        </Text>
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 3, marginBottom: 12 }]}>
          试听不限耳机；正式闹钟到点仍仅走耳机媒体通道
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
            title="免耳机试听与防外放"
            body="支持不戴耳机直接试听 10 首内置柔和音色与本地 MP3。正式闹钟触发时则会自动检测蓝牙/有线耳机，未连耳机时保持 100% 静音。"
          />
        </View>
      </SoftFrostSurface>

      {/* 儿童锁二次确认柔光玻璃弹窗 */}
      <Modal
        visible={unlockConfirmOpen}
        transparent
        animationType="fade"
        onRequestClose={() => setUnlockConfirmOpen(false)}
      >
        <Pressable style={styles.modalBackdrop} onPress={() => setUnlockConfirmOpen(false)}>
          <Pressable onPress={(e) => e.stopPropagation()} style={styles.modalWrap}>
            <SoftFrostSurface intensity={66} radius={28} variant="sheet" style={styles.modalCard}>
              <Text style={[Type.sectionTitle, { color: Colors.textPrimary }]}>解除振幅儿童锁？</Text>
              <Text style={[Type.hint, { color: Colors.textSecondary, fontSize: 13, lineHeight: 20, marginTop: 8 }]}>
                解锁后可自由拖动 10~255 全区间振幅滑块。调好后建议重新锁定，防止夜间误触调成强震。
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
            </SoftFrostSurface>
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
  kelvinRow: {
    flexDirection: 'row',
    gap: 8,
    marginBottom: 14,
  },
  kelvinChip: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 16,
    backgroundColor: 'rgba(255,255,255,0.06)',
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.08)',
    alignItems: 'center',
  },
  kelvinDot: {
    width: 14,
    height: 14,
    borderRadius: 7,
  },
  actionRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  primaryBtn: {
    flex: 1,
    height: 46,
    borderRadius: 15,
    backgroundColor: Colors.dawnAmber,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
  secondaryBtn: {
    flex: 1,
    height: 44,
    borderRadius: 15,
    backgroundColor: 'rgba(255,255,255,0.08)',
    borderWidth: 1,
    borderColor: Colors.frostStroke,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
  secondaryBtnStop: {
    borderColor: 'rgba(242, 132, 114, 0.5)',
    backgroundColor: Colors.cautionCoralSoft,
  },
  lockChip: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 12,
    backgroundColor: 'rgba(255,255,255,0.08)',
    borderWidth: 1,
    borderColor: Colors.frostStroke,
  },
  lockChipLocked: {
    backgroundColor: Colors.safeSageSoft,
    borderColor: 'rgba(106, 212, 155, 0.44)',
  },
  modalBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(5, 7, 14, 0.60)',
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
    borderRadius: 14,
    backgroundColor: 'rgba(255,255,255,0.09)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  modalConfirm: {
    flex: 1,
    height: 42,
    borderRadius: 14,
    backgroundColor: Colors.dawnAmber,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
