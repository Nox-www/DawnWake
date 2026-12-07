import React, { useState } from 'react';
import {
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Switch,
  Text,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import {
  BUILTIN_SOUNDS,
  LIGHT_CURVES,
  LightCurveId,
  VIBRATION_MODES,
  VibrationModeId,
} from '../data/sounds';
import { DawnCurveSvg } from '../components/DawnCurveSvg';
import { GlassTimePickerSheet } from '../components/GlassTimePickerSheet';
import { HelpTipButton, LiquidGlassSurface } from '../components/LiquidGlass';
import { Colors, Type } from '../theme/tokens';

export interface WakeConfigState {
  hour: number;
  minute: number;
  enabled: boolean;
  repeatDays: number[];
  lightDurationMinutes: number;
  curve: LightCurveId;
  soundId: string;
  customMp3Name: string | null;
  customMp3Uri: string | null;
  headphoneOnlyAlarm: boolean;
  autoHeadphoneVolume: number;
  vibrationEnabled: boolean;
  vibrationMode: VibrationModeId;
  vibrationAmplitude: number;
  vibrationChildLock: boolean;
}

const DAY_LABELS = [
  { id: 1, label: '一' },
  { id: 2, label: '二' },
  { id: 3, label: '三' },
  { id: 4, label: '四' },
  { id: 5, label: '五' },
  { id: 6, label: '六' },
  { id: 7, label: '日' },
];

export function WakeScreen({
  config,
  playingSoundId,
  demoProgress,
  onUpdate,
  onPreviewSound,
  onPickMp3,
  onGoToLab,
  onGoToGuard,
}: {
  config: WakeConfigState;
  playingSoundId: string | null;
  demoProgress: number | null;
  onUpdate: (patch: Partial<WakeConfigState>) => void;
  onPreviewSound: (soundId: string, customUri?: string | null) => void;
  onPickMp3: () => void;
  onGoToLab: () => void;
  onGoToGuard: () => void;
}) {
  const [timeSheetOpen, setTimeSheetOpen] = useState(false);
  const [soundSheetOpen, setSoundSheetOpen] = useState(false);

  const timeStr = `${String(config.hour).padStart(2, '0')}:${String(config.minute).padStart(2, '0')}`;
  const lightStartStr = (() => {
    let total = config.hour * 60 + config.minute - config.lightDurationMinutes;
    if (total < 0) total += 24 * 60;
    return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
  })();

  const activeSoundTitle =
    config.soundId === 'custom_mp3'
      ? config.customMp3Name ?? '已导入本地音频'
      : BUILTIN_SOUNDS.find((s) => s.id === config.soundId)?.title ?? '晨曦电钢';

  const isCurrentSoundPlaying = playingSoundId === config.soundId;

  return (
    <ScrollView
      showsVerticalScrollIndicator={false}
      contentContainerStyle={styles.scrollContent}
    >
      {/* 顶部标题 */}
      <View style={styles.topHeader}>
        <View>
          <Text style={[Type.pageTitle, { color: Colors.textPrimary }]}>晨曦光唤醒</Text>
          <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
            OPPO 4 档手电筒生物钟调光 · 闹钟仅耳机输出
          </Text>
        </View>
        <Pressable onPress={onGoToGuard} style={styles.guardPill}>
          <Ionicons name="shield-checkmark" size={14} color={Colors.safeSage} />
          <Text style={[Type.microTag, { color: Colors.safeSage, marginLeft: 5 }]}>守护就绪</Text>
        </Pressable>
      </View>

      {/* 核心主卡：巨型时间 + 开关 + 晨曦光弧 */}
      <View style={styles.card}>
        <View style={styles.timeRow}>
          <Pressable
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
              setTimeSheetOpen(true);
            }}
            style={({ pressed }) => [pressed && { opacity: 0.78 }]}
          >
            <View style={styles.timeTapRow}>
              <Text
                style={[
                  Type.heroTime,
                  { color: config.enabled ? Colors.textPrimary : Colors.textSecondary },
                ]}
              >
                {timeStr}
              </Text>
              <Ionicons
                name="chevron-down"
                size={18}
                color={Colors.dawnAmber}
                style={{ marginLeft: 8, marginTop: 10 }}
              />
            </View>
            <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
              {lightStartStr} 自动 1 档启光 · 点按时间打开滚轮调节
            </Text>
          </Pressable>

          <Switch
            value={config.enabled}
            onValueChange={(v) => {
              Haptics.selectionAsync().catch(() => {});
              onUpdate({ enabled: v });
            }}
            trackColor={{ false: '#2A2E3D', true: Colors.dawnAmber }}
            thumbColor="#FFFFFF"
          />
        </View>

        <View style={{ marginTop: 18 }}>
          <DawnCurveSvg
            curve={config.curve}
            durationMinutes={config.lightDurationMinutes}
            lightStartLabel={lightStartStr}
            alarmTimeLabel={timeStr}
            activeProgress={demoProgress}
          />
        </View>

        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 12 }]}>
          睡前将手机屏幕朝下平放，背面手电筒朝天花板漫反射最柔和护眼。
        </Text>

        <View style={styles.divider} />

        {/* 重复星期 */}
        <View style={styles.daysRow}>
          {DAY_LABELS.map((d) => {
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
                style={[styles.dayCircle, active && styles.dayCircleActive]}
              >
                <Text
                  style={[
                    Type.microTag,
                    { color: active ? '#1A1104' : Colors.textSecondary, fontWeight: active ? '700' : '500' },
                  ]}
                >
                  {d.label}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </View>

      {/* 光唤醒曲线卡片 */}
      <View style={styles.card}>
        <View style={styles.cardHeader}>
          <View style={styles.cardTitleRow}>
            <Ionicons name="sunny" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              光唤醒节律
            </Text>
          </View>
          <Text style={[Type.hint, { color: Colors.dawnAmber }]}>
            提前 {config.lightDurationMinutes} 分钟
          </Text>
        </View>

        <View style={styles.chipRow}>
          {[15, 20, 30, 45].map((m) => {
            const active = config.lightDurationMinutes === m;
            return (
              <Pressable
                key={m}
                onPress={() => {
                  Haptics.selectionAsync().catch(() => {});
                  onUpdate({ lightDurationMinutes: m });
                }}
                style={[styles.choiceChip, active && styles.choiceChipActive]}
              >
                <Text style={[Type.optionLabel, { fontSize: 14, color: active ? Colors.dawnAmber : Colors.textPrimary }]}>
                  {m} 分
                </Text>
              </Pressable>
            );
          })}
        </View>

        <View style={{ gap: 8, marginTop: 12 }}>
          {LIGHT_CURVES.map((c) => {
            const active = config.curve === c.id;
            return (
              <Pressable
                key={c.id}
                onPress={() => {
                  Haptics.selectionAsync().catch(() => {});
                  onUpdate({ curve: c.id });
                }}
                style={[styles.optionBox, active && styles.optionBoxActive]}
              >
                <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>{c.title}</Text>
                <Text style={[Type.hint, { color: active ? Colors.dawnAmber : Colors.textHint, marginTop: 3 }]}>
                  {c.hint}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </View>

      {/* 闹钟铃声卡片（10 首内置高质量 + MP3 导入 + 无需耳机直接试听） */}
      <View style={styles.card}>
        <View style={styles.cardHeader}>
          <View style={styles.cardTitleRow}>
            <Ionicons name="musical-notes" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              闹钟铃声（10 首内置 + MP3）
            </Text>
          </View>
        </View>

        {/* 当前已选铃声行 */}
        <Pressable
          onPress={() => setSoundSheetOpen(true)}
          style={styles.soundSelectorRow}
        >
          <View style={{ flex: 1 }}>
            <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>{activeSoundTitle}</Text>
            <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
              点此展开 10 首高品质内置音色或导入本地 MP3
            </Text>
          </View>
          <Ionicons name="chevron-forward" size={18} color={Colors.textSecondary} />
        </Pressable>

        {/* 精简试听按钮 + 旁边 ? 提示 */}
        <View style={styles.actionWithHelp}>
          <Pressable
            onPress={() => onPreviewSound(config.soundId, config.customMp3Uri)}
            style={({ pressed }) => [
              styles.secondaryBtn,
              isCurrentSoundPlaying && styles.secondaryBtnActive,
              pressed && { opacity: 0.85 },
            ]}
          >
            <Ionicons
              name={isCurrentSoundPlaying ? 'stop' : 'play'}
              size={16}
              color={isCurrentSoundPlaying ? Colors.cautionCoral : Colors.dawnAmber}
            />
            <Text
              style={[
                Type.buttonLabel,
                {
                  color: isCurrentSoundPlaying ? Colors.cautionCoral : Colors.textPrimary,
                  marginLeft: 8,
                },
              ]}
            >
              {isCurrentSoundPlaying ? '停止试听' : '直接试听铃声'}
            </Text>
          </Pressable>
          <HelpTipButton
            title="试听与防外放规则"
            body="试听铃声不需要连接耳机，直接通过当前扬声器或耳机播放方便你挑歌。真正到点响闹钟时，仍会严格校验蓝牙/有线耳机——未戴耳机时自动静音，绝不外放。"
          />
        </View>

        <View style={styles.divider} />

        {/* 仅耳机响铃开关 */}
        <View style={styles.toggleRow}>
          <View style={{ flex: 1, paddingRight: 12 }}>
            <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>闹钟仅耳机媒体通道播放</Text>
            <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
              只走媒体通道，耳机断开毫秒级静音
            </Text>
          </View>
          <Switch
            value={config.headphoneOnlyAlarm}
            onValueChange={(v) => onUpdate({ headphoneOnlyAlarm: v })}
            trackColor={{ false: '#2A2E3D', true: Colors.dawnAmber }}
            thumbColor="#FFFFFF"
          />
        </View>
      </View>

      {/* 震动频率卡片 */}
      <View style={styles.card}>
        <View style={styles.cardHeader}>
          <View style={styles.cardTitleRow}>
            <Ionicons name="pulse" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              震动频率与节律
            </Text>
          </View>
          <Text style={[Type.hint, { color: config.vibrationChildLock ? Colors.safeSage : Colors.textHint }]}>
            {config.vibrationChildLock ? '已锁定 · ' : ''}振幅 {config.vibrationAmplitude}/255
          </Text>
        </View>

        <View style={{ gap: 8 }}>
          {VIBRATION_MODES.map((m) => {
            const active = config.vibrationMode === m.id;
            return (
              <Pressable
                key={m.id}
                onPress={() => {
                  Haptics.selectionAsync().catch(() => {});
                  onUpdate({ vibrationMode: m.id });
                }}
                style={[styles.optionBox, active && styles.optionBoxActive]}
              >
                <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>{m.title}</Text>
                <Text style={[Type.hint, { color: active ? Colors.dawnAmber : Colors.textHint, marginTop: 3 }]}>
                  {m.hint}
                </Text>
              </Pressable>
            );
          })}
        </View>

        <Pressable onPress={onGoToLab} style={styles.linkBtn}>
          <Text style={[Type.buttonLabel, { fontSize: 14, color: Colors.dawnAmber }]}>
            去「设备自测」调节振幅（10~255）与儿童锁 →
          </Text>
        </Pressable>
      </View>

      {/* 自定义液态玻璃时间滚轮抽屉 */}
      <GlassTimePickerSheet
        visible={timeSheetOpen}
        hour={config.hour}
        minute={config.minute}
        lightDurationMinutes={config.lightDurationMinutes}
        onClose={() => setTimeSheetOpen(false)}
        onConfirm={(h, m) => {
          onUpdate({ hour: h, minute: m, enabled: true });
          setTimeSheetOpen(false);
        }}
      />

      {/* 10 首高质量铃声 + MP3 导入液态玻璃抽屉 */}
      <Modal
        visible={soundSheetOpen}
        transparent
        animationType="slide"
        onRequestClose={() => setSoundSheetOpen(false)}
      >
        <Pressable style={styles.sheetBackdrop} onPress={() => setSoundSheetOpen(false)}>
          <Pressable onPress={(e) => e.stopPropagation()} style={styles.soundSheetWrap}>
            <LiquidGlassSurface intensity={74} radius={30} style={styles.soundSheet}>
              <View style={styles.grabber} />
              <View style={styles.soundSheetHeader}>
                <View>
                  <Text style={[Type.sectionTitle, { color: Colors.textPrimary }]}>选择闹钟铃声</Text>
                  <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
                    10 首柔和原创音色 · 无需戴耳机即可直接点播试听
                  </Text>
                </View>
                <Pressable onPress={() => setSoundSheetOpen(false)} style={styles.doneChip}>
                  <Text style={[Type.hint, { color: Colors.dawnAmber, fontWeight: '600' }]}>完成</Text>
                </Pressable>
              </View>

              <ScrollView style={{ maxHeight: 420 }} showsVerticalScrollIndicator={false}>
                <View style={{ gap: 8, paddingBottom: 12 }}>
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
                        style={[styles.soundRow, selected && styles.optionBoxActive]}
                      >
                        <View style={{ flex: 1, paddingRight: 10 }}>
                          <View style={styles.soundTitleLine}>
                            <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>
                              {item.title}
                            </Text>
                            <View style={styles.catBadge}>
                              <Text style={[Type.microTag, { color: Colors.textSecondary }]}>
                                {item.category}
                              </Text>
                            </View>
                          </View>
                          <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
                            {item.hint}
                          </Text>
                        </View>
                        <View style={[styles.playMiniBtn, playing && styles.playMiniBtnActive]}>
                          <Ionicons
                            name={playing ? 'stop' : 'play'}
                            size={14}
                            color={playing ? '#1A1104' : Colors.dawnAmber}
                          />
                        </View>
                      </Pressable>
                    );
                  })}

                  {/* 导入自定义 MP3 */}
                  <Pressable
                    onPress={() => {
                      onPickMp3();
                    }}
                    style={[
                      styles.soundRow,
                      config.soundId === 'custom_mp3' && styles.optionBoxActive,
                    ]}
                  >
                    <View style={{ flex: 1, paddingRight: 10 }}>
                      <Text style={[Type.optionLabel, { color: Colors.dawnAmber }]}>
                        + 导入本地音频（MP3 / M4A / WAV）
                      </Text>
                      <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
                        {config.customMp3Name
                          ? `当前已选：${config.customMp3Name}`
                          : '从手机文件夹选择你喜欢的清晨音乐'}
                      </Text>
                    </View>
                    <Ionicons name="folder-open-outline" size={20} color={Colors.dawnAmber} />
                  </Pressable>
                </View>
              </ScrollView>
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
  topHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 2,
  },
  guardPill: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 16,
    backgroundColor: Colors.safeSageSoft,
    borderWidth: 1,
    borderColor: 'rgba(91, 196, 137, 0.28)',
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
    marginBottom: 12,
  },
  cardTitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  timeRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  timeTapRow: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  divider: {
    height: 1,
    backgroundColor: Colors.hairline,
    marginVertical: 14,
  },
  daysRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  dayCircle: {
    width: 38,
    height: 38,
    borderRadius: 19,
    backgroundColor: Colors.bgCardSubtle,
    alignItems: 'center',
    justifyContent: 'center',
  },
  dayCircleActive: {
    backgroundColor: Colors.dawnAmber,
  },
  chipRow: {
    flexDirection: 'row',
    gap: 8,
  },
  choiceChip: {
    flex: 1,
    height: 40,
    borderRadius: 12,
    backgroundColor: Colors.bgCardSubtle,
    borderWidth: 1,
    borderColor: 'transparent',
    alignItems: 'center',
    justifyContent: 'center',
  },
  choiceChipActive: {
    backgroundColor: Colors.dawnAmberSoft,
    borderColor: Colors.dawnAmberBorder,
  },
  optionBox: {
    backgroundColor: Colors.bgCardSubtle,
    borderRadius: 14,
    borderWidth: 1,
    borderColor: 'transparent',
    paddingHorizontal: 14,
    paddingVertical: 12,
  },
  optionBoxActive: {
    backgroundColor: Colors.dawnAmberSoft,
    borderColor: Colors.dawnAmberBorder,
  },
  soundSelectorRow: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: Colors.bgCardSubtle,
    borderRadius: 14,
    paddingHorizontal: 14,
    paddingVertical: 13,
    marginBottom: 10,
  },
  actionWithHelp: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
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
  secondaryBtnActive: {
    borderColor: 'rgba(240, 123, 103, 0.45)',
    backgroundColor: Colors.cautionCoralSoft,
  },
  toggleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  linkBtn: {
    marginTop: 12,
    height: 42,
    borderRadius: 12,
    backgroundColor: Colors.dawnAmberSoft,
    alignItems: 'center',
    justifyContent: 'center',
  },
  sheetBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(4, 5, 9, 0.62)',
    justifyContent: 'flex-end',
  },
  soundSheetWrap: {
    paddingHorizontal: 12,
    paddingBottom: 16,
  },
  soundSheet: {
    paddingHorizontal: 18,
    paddingTop: 12,
    paddingBottom: 18,
  },
  grabber: {
    width: 38,
    height: 4,
    borderRadius: 2,
    backgroundColor: 'rgba(255,255,255,0.24)',
    alignSelf: 'center',
    marginBottom: 12,
  },
  soundSheetHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 14,
  },
  doneChip: {
    paddingHorizontal: 14,
    paddingVertical: 6,
    borderRadius: 12,
    backgroundColor: Colors.dawnAmberSoft,
  },
  soundRow: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: 'rgba(255,255,255,0.05)',
    borderRadius: 14,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.06)',
    paddingHorizontal: 14,
    paddingVertical: 11,
  },
  soundTitleLine: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  catBadge: {
    paddingHorizontal: 7,
    paddingVertical: 2,
    borderRadius: 6,
    backgroundColor: 'rgba(255,255,255,0.08)',
  },
  playMiniBtn: {
    width: 34,
    height: 34,
    borderRadius: 17,
    backgroundColor: Colors.dawnAmberSoft,
    alignItems: 'center',
    justifyContent: 'center',
  },
  playMiniBtnActive: {
    backgroundColor: Colors.dawnAmber,
  },
});
