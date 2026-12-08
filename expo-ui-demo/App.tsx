import React, { useEffect, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import { setAudioModeAsync, useAudioPlayer, AudioSource } from 'expo-audio';
import * as DocumentPicker from 'expo-document-picker';
import * as Haptics from 'expo-haptics';
import { Ionicons } from '@expo/vector-icons';
import {
  useFonts,
  PlusJakartaSans_300Light,
  PlusJakartaSans_400Regular,
  PlusJakartaSans_500Medium,
  PlusJakartaSans_600SemiBold,
  PlusJakartaSans_700Bold,
} from '@expo-google-fonts/plus-jakarta-sans';
import { BUILTIN_SOUNDS } from './src/data/sounds';
import { TurrellHorizonCanvas } from './src/components/TurrellHorizonCanvas';
import { InlineTimeDial } from './src/components/InlineTimeDial';
import {
  GlimmerConfig,
  RhythmAndGuardDrawer,
  SoundAndHapticsDrawer,
} from './src/components/ObsidianDrawers';
import { ScreenSunriseModal } from './src/components/ScreenSunriseModal';
import { Palette, Typography } from './src/theme/skyspace';

function SkyspaceInstrumentShell() {
  const insets = useSafeAreaInsets();
  const [config, setConfig] = useState<GlimmerConfig>({
    hour: 7,
    minute: 0,
    armed: true,
    repeatDays: [1, 2, 3, 4, 5],
    lightDurationMinutes: 30,
    curve: 'natural',
    soundId: 'rhodes_dawn',
    customMp3Name: null,
    customMp3Uri: null,
    headphoneOnlyAlarm: true,
    vibrationEnabled: true,
    vibrationMode: 'melody',
    vibrationAmplitude: 24,
    vibrationChildLock: false,
  });

  const [soundDrawerOpen, setSoundDrawerOpen] = useState(false);
  const [guardDrawerOpen, setGuardDrawerOpen] = useState(false);
  const [sunriseVisible, setSunriseVisible] = useState(false);
  const [playingSoundId, setPlayingSoundId] = useState<string | null>(null);

  const player = useAudioPlayer(BUILTIN_SOUNDS[0].source);

  useEffect(() => {
    setAudioModeAsync({ playsInSilentMode: true }).catch(() => {});
    return () => {
      try {
        player.pause();
      } catch {}
    };
  }, [player]);

  const stopSound = () => {
    try {
      player.pause();
    } catch {}
    setPlayingSoundId(null);
  };

  const previewSound = (soundId: string, customUri?: string | null) => {
    if (playingSoundId === soundId) {
      stopSound();
      return;
    }
    try {
      let source: AudioSource = BUILTIN_SOUNDS[0].source!;
      if (soundId === 'custom_mp3' && customUri) {
        source = { uri: customUri };
      } else {
        source = BUILTIN_SOUNDS.find((s) => s.id === soundId)?.source ?? BUILTIN_SOUNDS[0].source!;
      }
      player.replace(source);
      player.loop = true;
      player.volume = 0.9;
      player.play();
      setPlayingSoundId(soundId);
    } catch {
      setPlayingSoundId(null);
    }
  };

  const handlePickMp3 = async () => {
    try {
      const res = await DocumentPicker.getDocumentAsync({
        type: 'audio/*',
        copyToCacheDirectory: true,
      });
      if (!res.canceled && res.assets && res.assets.length > 0) {
        const asset = res.assets[0];
        setConfig((prev) => ({
          ...prev,
          soundId: 'custom_mp3',
          customMp3Name: asset.name,
          customMp3Uri: asset.uri,
        }));
        previewSound('custom_mp3', asset.uri);
      }
    } catch {}
  };

  const updateConfig = (patch: Partial<GlimmerConfig>) => {
    setConfig((prev) => ({ ...prev, ...patch }));
  };

  const soundTitle =
    config.soundId === 'custom_mp3'
      ? config.customMp3Name ?? '自定义 MP3'
      : BUILTIN_SOUNDS.find((s) => s.id === config.soundId)?.title ?? '晨曦电钢';

  const timeLabel = `${String(config.hour).padStart(2, '0')}:${String(config.minute).padStart(2, '0')}`;

  return (
    <View style={styles.root}>
      <StatusBar style="light" />

      {/* 全屏 James Turrell 天光地平线背景（纯黑 OLED + 炽热日出光球） */}
      <TurrellHorizonCanvas armed={config.armed} />

      {/* 顶部极简仪器栏 */}
      <View style={[styles.topBar, { paddingTop: insets.top + 14 }]}>
        <View style={styles.brandGroup}>
          <Text style={[Typography.itemTitle, { color: Palette.ink, letterSpacing: 1.2 }]}>
            微光
          </Text>
          <Text style={[Typography.micro, { color: Palette.inkFaint, marginLeft: 8 }]}>
            GLIMMER
          </Text>
        </View>

        <View style={styles.statusChip}>
          <View
            style={[
              styles.statusDot,
              { backgroundColor: config.armed ? Palette.solar : Palette.inkFaint },
            ]}
          />
          <Text
            style={[
              Typography.micro,
              { color: config.armed ? Palette.ink : Palette.inkFaint, marginLeft: 6 },
            ]}
          >
            {config.armed ? 'ARMED' : 'STANDBY'}
          </Text>
        </View>
      </View>

      {/* 中央绝对主角：无弹窗、原地直调的 92px 巨型天光时钟 */}
      <View style={styles.centerStage}>
        <InlineTimeDial
          hour={config.hour}
          minute={config.minute}
          armed={config.armed}
          lightDurationMinutes={config.lightDurationMinutes}
          onChangeTime={(h, m) => updateConfig({ hour: h, minute: m, armed: true })}
        />

        {/* 一行极简光学遥测胶囊 + 15 秒全屏屏幕日出实测入口 */}
        <Pressable
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium).catch(() => {});
            stopSound();
            setSunriseVisible(true);
          }}
          style={({ pressed }) => [styles.sunriseTestPill, pressed && { opacity: 0.78 }]}
        >
          <Ionicons name="sunny" size={14} color={Palette.solar} />
          <Text style={[Typography.caption, { color: Palette.ink, marginLeft: 7 }]}>
            15 秒全屏实测屏幕日出
          </Text>
          <Ionicons name="arrow-forward" size={13} color={Palette.inkMuted} style={{ marginLeft: 6 }} />
        </Pressable>

        <Text style={[Typography.caption, { color: Palette.inkFaint, marginTop: 14 }]}>
          {soundTitle} · 振幅 {config.vibrationAmplitude}
          {config.vibrationChildLock ? ' (锁)' : ''} · {config.headphoneOnlyAlarm ? '仅耳机' : '不限输出'}
        </Text>
      </View>

      {/* 底部雕塑感实体仪器控制坞（彻底抛弃传统 3-Tab 导航栏） */}
      <View style={[styles.instrumentDock, { paddingBottom: Math.max(insets.bottom, 22) }]}>
        {/* 左键：音律与震动抽屉 */}
        <Pressable
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
            setSoundDrawerOpen(true);
          }}
          style={({ pressed }) => [styles.sideDialBtn, pressed && styles.btnPressed]}
        >
          <Ionicons name="musical-notes-outline" size={20} color={Palette.ink} />
          <Text style={[Typography.micro, { color: Palette.inkMuted, marginTop: 5 }]}>音律</Text>
        </Pressable>

        {/* 中央巨型光环主开关（ARM / STANDBY） */}
        <Pressable
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy).catch(() => {});
            updateConfig({ armed: !config.armed });
          }}
          style={({ pressed }) => [
            styles.armRing,
            config.armed && styles.armRingActive,
            pressed && { transform: [{ scale: 0.94 }] },
          ]}
          accessibilityLabel={config.armed ? '关闭闹钟' : '开启闹钟'}
        >
          <View style={[styles.armCore, config.armed && styles.armCoreActive]}>
            <Ionicons
              name={config.armed ? 'sunny' : 'moon-outline'}
              size={26}
              color={config.armed ? Palette.void : Palette.inkMuted}
            />
          </View>
        </Pressable>

        {/* 右键：节律与 ColorOS 守护抽屉 */}
        <Pressable
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
            setGuardDrawerOpen(true);
          }}
          style={({ pressed }) => [styles.sideDialBtn, pressed && styles.btnPressed]}
        >
          <Ionicons name="options-outline" size={20} color={Palette.ink} />
          <Text style={[Typography.micro, { color: Palette.inkMuted, marginTop: 5 }]}>节律</Text>
        </Pressable>
      </View>

      {/* 精密黑曜石抽屉（纯黑哑光高对比度，绝不糊字） */}
      <SoundAndHapticsDrawer
        visible={soundDrawerOpen}
        config={config}
        playingSoundId={playingSoundId}
        onClose={() => {
          stopSound();
          setSoundDrawerOpen(false);
        }}
        onUpdate={updateConfig}
        onPreviewSound={previewSound}
        onPickMp3={handlePickMp3}
      />

      <RhythmAndGuardDrawer
        visible={guardDrawerOpen}
        config={config}
        onClose={() => setGuardDrawerOpen(false)}
        onUpdate={updateConfig}
      />

      {/* 全屏 1600K→5600K 真实亮度屏幕日出 */}
      <ScreenSunriseModal
        visible={sunriseVisible}
        durationSeconds={15}
        curve={config.curve}
        alarmTimeLabel={timeLabel}
        onReachPeak={() => previewSound(config.soundId, config.customMp3Uri)}
        onClose={() => {
          stopSound();
          setSunriseVisible(false);
        }}
      />
    </View>
  );
}

class RootErrorBoundary extends React.Component<
  { children: React.ReactNode },
  { error: Error | null }
> {
  constructor(props: { children: React.ReactNode }) {
    super(props);
    this.state = { error: null };
  }

  static getDerivedStateFromError(error: Error) {
    return { error };
  }

  render() {
    if (this.state.error) {
      return (
        <View style={[styles.root, { justifyContent: 'center', padding: 24 }]}>
          <Text style={[Typography.sheetTitle, { color: Palette.signalRed }]}>渲染异常</Text>
          <Text style={[Typography.caption, { color: Palette.inkMuted, marginTop: 8 }]}>
            {this.state.error.message}
          </Text>
        </View>
      );
    }
    return this.props.children;
  }
}

export default function App() {
  const [fontsLoaded] = useFonts({
    PlusJakartaSans_300Light,
    PlusJakartaSans_400Regular,
    PlusJakartaSans_500Medium,
    PlusJakartaSans_600SemiBold,
    PlusJakartaSans_700Bold,
  });

  if (!fontsLoaded) {
    return <View style={styles.root} />;
  }

  return (
    <RootErrorBoundary>
      <SafeAreaProvider style={{ backgroundColor: Palette.void }}>
        <SkyspaceInstrumentShell />
      </SafeAreaProvider>
    </RootErrorBoundary>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    backgroundColor: Palette.void,
  },
  topBar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 24,
  },
  brandGroup: {
    flexDirection: 'row',
    alignItems: 'baseline',
  },
  statusChip: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 12,
    borderWidth: 0.75,
    borderColor: Palette.hairline,
    backgroundColor: 'rgba(255, 246, 232, 0.04)',
  },
  statusDot: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },
  centerStage: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 24,
    paddingBottom: 24,
  },
  sunriseTestPill: {
    marginTop: 34,
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 16,
    height: 40,
    borderRadius: 20,
    backgroundColor: 'rgba(255, 154, 60, 0.12)',
    borderWidth: 0.75,
    borderColor: 'rgba(255, 154, 60, 0.42)',
  },
  instrumentDock: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 38,
    paddingTop: 10,
  },
  sideDialBtn: {
    width: 62,
    height: 62,
    borderRadius: 31,
    backgroundColor: Palette.chassis,
    borderWidth: 0.75,
    borderColor: Palette.hairlineStrong,
    alignItems: 'center',
    justifyContent: 'center',
  },
  btnPressed: {
    backgroundColor: Palette.chassisRaised,
    transform: [{ scale: 0.95 }],
  },
  armRing: {
    width: 82,
    height: 82,
    borderRadius: 41,
    borderWidth: 1,
    borderColor: Palette.hairlineStrong,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(255, 246, 232, 0.03)',
  },
  armRingActive: {
    borderColor: 'rgba(255, 154, 60, 0.72)',
    backgroundColor: 'rgba(255, 154, 60, 0.14)',
  },
  armCore: {
    width: 64,
    height: 64,
    borderRadius: 32,
    backgroundColor: Palette.chassisRaised,
    alignItems: 'center',
    justifyContent: 'center',
  },
  armCoreActive: {
    backgroundColor: Palette.solar,
  },
});
