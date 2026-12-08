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
import { HelpTipButton, SoftFrostSurface } from '../components/LiquidGlass';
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
  onUpdate,
  onPreviewSound,
  onPickMp3,
  onStartScreenSunriseDemo,
  onGoToLab,
  onGoToGuard,
}: {
  config: WakeConfigState;
  playingSoundId: string | null;
  onUpdate: (patch: Partial<WakeConfigState>) => void;
  onPreviewSound: (soundId: string, customUri?: string | null) => void;
  onPickMp3: () => void;
  onStartScreenSunriseDemo: () => void;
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
    <ScrollView showsVerticalScrollIndicator={false} contentContainerStyle={styles.scrollContent}>
      {/* 顶部简洁品牌头 */}
      <View style={styles.topHeader}>
        <View>
          <View style={styles.brandRow}>
            <Text style={[Type.pageTitle, { color: Colors.textPrimary }]}>微光</Text>
            <Text style={[Type.hint, { color: Colors.dawnAmber, marginLeft: 8, marginTop: 6 }]}>
              Glimmer
            </Text>
          </View>
          <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
            屏幕无级日出光 · 1600K→5600K · 宿舍床帘零打扰
          </Text>
        </View>
        <Pressable onPress={onGoToGuard} style={styles.guardPill}>
          <Ionicons name="shield-checkmark" size={14} color={Colors.safeSage} />
          <Text style={[Type.microTag, { color: Colors.safeSage, marginLeft: 5 }]}>守护</Text>
        </Pressable>
      </View>

      {/* 核心柔光玻璃主卡：大号 Plus Jakarta Sans 300 时钟 + 日出色温曲线 */}
      <SoftFrostSurface intensity={36} radius={30} style={styles.card}>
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
                style={{ marginLeft: 8, marginTop: 12 }}
              />
            </View>
            <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
              {lightStartStr} 起亮（1600K 深红）· 点击时间滚轮调节
            </Text>
          </Pressable>

          <Switch
            value={config.enabled}
            onValueChange={(v) => {
              Haptics.selectionAsync().catch(() => {});
              onUpdate({ enabled: v });
            }}
            trackColor={{ false: 'rgba(255,255,255,0.14)', true: Colors.dawnAmber }}
            thumbColor="#FFFFFF"
          />
        </View>

        <View style={{ marginTop: 18 }}>
          <DawnCurveSvg
            curve={config.curve}
            durationMinutes={config.lightDurationMinutes}
            lightStartLabel={lightStartStr}
            alarmTimeLabel={timeStr}
            activeProgress={null}
          />
        </View>

        <View style={styles.actionWithHelp}>
          <Pressable
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
              onStartScreenSunriseDemo();
            }}
            style={({ pressed }) => [styles.dawnPreviewBtn, pressed && { opacity: 0.86 }]}
          >
            <Ionicons name="sunny-outline" size={16} color="#1A1104" />
            <Text style={[Type.buttonLabel, { color: '#1A1104', marginLeft: 8 }]}>
              全屏实测 15 秒屏幕日出
            </Text>
          </Pressable>
          <HelpTipButton
            title="宿舍床帘摆放建议"
            body="将手机正面朝你放在枕边或床头小支架上（距脸 30~50cm）。屏幕会从 2% 亮度 1600K 深红微光无级渐亮至 100% 5600K 晨白，光线柔和锁在床帘内，绝不漏光打扰室友。"
          />
        </View>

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
                    { color: active ? '#1A1104' : Colors.textSecondary },
                  ]}
                >
                  {d.label}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </SoftFrostSurface>

      {/* 光唤醒节律柔光卡 */}
      <SoftFrostSurface intensity={32} radius={28} style={styles.card}>
        <View style={styles.cardHeader}>
          <View style={styles.cardTitleRow}>
            <Ionicons name="sunny" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              屏幕日出节律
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
                  {c.hint.replace('1 档微光持续最长（43%）', '前段深红微光持续更久').replace('4 个硬件档位按时间均分，每档各占 25% 窗口时长', '屏幕亮度与色温按时间匀速线性递增')}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </SoftFrostSurface>

      {/* 闹钟铃声柔光卡（10 首内置 + MP3 + 无需耳机直接试听） */}
      <SoftFrostSurface intensity={32} radius={28} style={styles.card}>
        <View style={styles.cardHeader}>
          <View style={styles.cardTitleRow}>
            <Ionicons name="musical-notes" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              闹钟铃声（10 首内置 + MP3）
            </Text>
          </View>
        </View>

        <Pressable onPress={() => setSoundSheetOpen(true)} style={styles.soundSelectorRow}>
          <View style={{ flex: 1 }}>
            <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>{activeSoundTitle}</Text>
            <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
              点击切换 10 首柔和音色或导入本地 MP3
            </Text>
          </View>
          <Ionicons name="chevron-forward" size={18} color={Colors.textSecondary} />
        </Pressable>

        <View style={styles.actionWithHelp}>
          <Pressable
            onPress={() => onPreviewSound(config.soundId, config.customMp3Uri)}
            style={({ pressed }) => [
              styles.secondaryBtn,
              isCurrentSoundPlaying && styles.secondaryBtnActive,
              pressed && { opacity: 0.84 },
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
            body="试听铃声无需连接耳机，方便直接选曲。真正早晨到达闹钟时刻，仍会严格校验蓝牙/有线耳机——未戴耳机时自动静音，绝不外放打扰室友。"
          />
        </View>

        <View style={styles.divider} />

        <View style={styles.toggleRow}>
          <View style={{ flex: 1, paddingRight: 12 }}>
            <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>闹钟仅耳机媒体通道播放</Text>
            <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
              只走媒体通道，耳机脱落毫秒级静音
            </Text>
          </View>
          <Switch
            value={config.headphoneOnlyAlarm}
            onValueChange={(v) => onUpdate({ headphoneOnlyAlarm: v })}
            trackColor={{ false: 'rgba(255,255,255,0.14)', true: Colors.dawnAmber }}
            thumbColor="#FFFFFF"
          />
        </View>
      </SoftFrostSurface>

      {/* 震动频率柔光卡 */}
      <SoftFrostSurface intensity={32} radius={28} style={styles.card}>
        <View style={styles.cardHeader}>
          <View style={styles.cardTitleRow}>
            <Ionicons name="pulse" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              震动频率与节律
            </Text>
          </View>
          <Text style={[Type.hint, { color: config.vibrationChildLock ? Colors.safeSage : Colors.textHint }]}>
            {config.vibrationChildLock ? '已锁 · ' : ''}振幅 {config.vibrationAmplitude}/255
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
      </SoftFrostSurface>

      {/* 自定义滚轮时间选择器 */}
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

      {/* 10 首高品质铃声 + MP3 柔光玻璃抽屉 */}
      <Modal
        visible={soundSheetOpen}
        transparent
        animationType="slide"
        onRequestClose={() => setSoundSheetOpen(false)}
      >
        <Pressable style={styles.sheetBackdrop} onPress={() => setSoundSheetOpen(false)}>
          <Pressable onPress={(e) => e.stopPropagation()} style={styles.soundSheetWrap}>
            <SoftFrostSurface intensity={72} radius={30} variant="sheet" style={styles.soundSheet}>
              <View style={styles.grabber} />
              <View style={styles.soundSheetHeader}>
                <View>
                  <Text style={[Type.sectionTitle, { color: Colors.textPrimary }]}>选择闹钟铃声</Text>
                  <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
                    10 首柔和原创音色 · 无需戴耳机即可直接点播试听
                  </Text>
                </View>
                <Pressable onPress={() => setSoundSheetOpen(false)} style={styles.doneChip}>
                  <Text style={[Type.hint, { color: Colors.dawnAmber }]}>完成</Text>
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

                  <Pressable
                    onPress={onPickMp3}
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
  topHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 2,
  },
  brandRow: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  guardPill: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 18,
    backgroundColor: Colors.safeSageSoft,
    borderWidth: 1,
    borderColor: 'rgba(106, 212, 155, 0.34)',
  },
  card: {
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
  dawnPreviewBtn: {
    flex: 1,
    height: 44,
    borderRadius: 15,
    backgroundColor: Colors.dawnAmber,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
  divider: {
    height: 1,
    backgroundColor: 'rgba(255,255,255,0.10)',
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
    backgroundColor: 'rgba(255,255,255,0.08)',
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.10)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  dayCircleActive: {
    backgroundColor: Colors.dawnAmber,
    borderColor: Colors.dawnAmber,
  },
  chipRow: {
    flexDirection: 'row',
    gap: 8,
  },
  choiceChip: {
    flex: 1,
    height: 40,
    borderRadius: 14,
    backgroundColor: 'rgba(255,255,255,0.07)',
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.10)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  choiceChipActive: {
    backgroundColor: Colors.dawnAmberSoft,
    borderColor: Colors.dawnAmberBorder,
  },
  optionBox: {
    backgroundColor: 'rgba(255,255,255,0.06)',
    borderRadius: 16,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.08)',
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
    backgroundColor: 'rgba(255,255,255,0.07)',
    borderRadius: 16,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.10)',
    paddingHorizontal: 14,
    paddingVertical: 13,
    marginBottom: 10,
  },
  actionWithHelp: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    marginTop: 12,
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
  secondaryBtnActive: {
    borderColor: 'rgba(242, 132, 114, 0.5)',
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
    borderRadius: 14,
    backgroundColor: Colors.dawnAmberSoft,
    borderWidth: 1,
    borderColor: Colors.dawnAmberBorder,
    alignItems: 'center',
    justifyContent: 'center',
  },
  sheetBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(5, 7, 14, 0.62)',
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
    backgroundColor: 'rgba(255,255,255,0.28)',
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
    backgroundColor: 'rgba(255,255,255,0.06)',
    borderRadius: 16,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.08)',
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
    backgroundColor: 'rgba(255,255,255,0.10)',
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
