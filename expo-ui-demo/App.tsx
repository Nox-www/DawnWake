import React, { useEffect, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { SafeAreaProvider, SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import { setAudioModeAsync, useAudioPlayer, AudioSource } from 'expo-audio';
import * as DocumentPicker from 'expo-document-picker';
import {
  useFonts,
  PlusJakartaSans_300Light,
  PlusJakartaSans_400Regular,
  PlusJakartaSans_500Medium,
  PlusJakartaSans_600SemiBold,
  PlusJakartaSans_700Bold,
} from '@expo-google-fonts/plus-jakarta-sans';
import { BUILTIN_SOUNDS } from './src/data/sounds';
import { DiffusedMeshBackground } from './src/components/DiffusedMeshBackground';
import { FloatingGlassTabBar, GlassTabItem } from './src/components/LiquidGlass';
import { ScreenSunriseModal } from './src/components/ScreenSunriseModal';
import { WakeConfigState, WakeScreen } from './src/screens/WakeScreen';
import { DeviceTestScreen } from './src/screens/DeviceTestScreen';
import { GuardScreen } from './src/screens/GuardScreen';
import { FrostStudyScreen } from './src/screens/FrostStudyScreen';
import { Colors, Type } from './src/theme/tokens';

const TABS: GlassTabItem[] = [
  { key: 'wake', label: '微光', icon: 'alarm-outline', activeIcon: 'alarm' },
  { key: 'test', label: '设备自测', icon: 'options-outline', activeIcon: 'options' },
  { key: 'guard', label: '次日守护', icon: 'shield-outline', activeIcon: 'shield-checkmark' },
];

function GlimmerAppShell() {
  const insets = useSafeAreaInsets();
  const [activeTab, setActiveTab] = useState(0);
  const [config, setConfig] = useState<WakeConfigState>({
    hour: 7,
    minute: 0,
    enabled: true,
    repeatDays: [1, 2, 3, 4, 5],
    lightDurationMinutes: 30,
    curve: 'natural',
    soundId: 'rhodes_dawn',
    customMp3Name: null,
    customMp3Uri: null,
    headphoneOnlyAlarm: true,
    autoHeadphoneVolume: 35,
    vibrationEnabled: true,
    vibrationMode: 'melody',
    vibrationAmplitude: 24,
    vibrationChildLock: false,
  });

  const [playingSoundId, setPlayingSoundId] = useState<string | null>(null);
  const [sunriseModalVisible, setSunriseModalVisible] = useState(false);
  const [sunriseDurationSec, setSunriseDurationSec] = useState(15);
  const [studyMode, setStudyMode] = useState(true); // 默认先进入「磨砂玻璃材质示例」供验收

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

  // 试听铃声无需连接耳机，直接播放 10 首内置高质量音频或自定义 MP3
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

  const timeLabel = `${String(config.hour).padStart(2, '0')}:${String(config.minute).padStart(2, '0')}`;

  if (studyMode) {
    return (
      <View style={styles.root}>
        <StatusBar style="auto" />
        <FrostStudyScreen
          topInset={insets.top}
          onEnterFullApp={() => setStudyMode(false)}
          onStartScreenSunrise={() => {
            stopSound();
            setSunriseDurationSec(15);
            setSunriseModalVisible(true);
          }}
        />
        <ScreenSunriseModal
          visible={sunriseModalVisible}
          durationSeconds={sunriseDurationSec}
          curve={config.curve}
          alarmTimeLabel={timeLabel}
          onReachPeak={() => previewSound(config.soundId, config.customMp3Uri)}
          onClose={() => {
            stopSound();
            setSunriseModalVisible(false);
          }}
        />
      </View>
    );
  }

  return (
    <View style={styles.root}>
      <StatusBar style="light" />

      {/* 「破晓微醺」4 色自然弥散渐变背景 */}
      <DiffusedMeshBackground />

      <SafeAreaView style={{ flex: 1 }} edges={['top', 'left', 'right']}>
        {activeTab === 0 && (
          <WakeScreen
            config={config}
            playingSoundId={playingSoundId}
            onUpdate={(patch) => setConfig((prev) => ({ ...prev, ...patch }))}
            onPreviewSound={previewSound}
            onPickMp3={handlePickMp3}
            onStartScreenSunriseDemo={() => {
              stopSound();
              setSunriseDurationSec(15);
              setSunriseModalVisible(true);
            }}
            onGoToLab={() => setActiveTab(1)}
            onGoToGuard={() => setActiveTab(2)}
          />
        )}

        {activeTab === 1 && (
          <DeviceTestScreen
            config={config}
            playingSoundId={playingSoundId}
            onStartScreenSunriseDemo={(sec) => {
              stopSound();
              setSunriseDurationSec(sec);
              setSunriseModalVisible(true);
            }}
            onUpdate={(patch) => setConfig((prev) => ({ ...prev, ...patch }))}
            onTogglePreviewSound={() => previewSound(config.soundId, config.customMp3Uri)}
          />
        )}

        {activeTab === 2 && <GuardScreen />}
      </SafeAreaView>

      {/* 底部悬浮柔光玻璃药丸导航栏 */}
      <FloatingGlassTabBar
        tabs={TABS}
        activeIndex={activeTab}
        onSelect={setActiveTab}
        bottomInset={insets.bottom}
      />

      {/* 全屏屏幕日出光实测（真实调节屏幕亮度 + 1600K→5600K 色温渐变） */}
      <ScreenSunriseModal
        visible={sunriseModalVisible}
        durationSeconds={sunriseDurationSec}
        curve={config.curve}
        alarmTimeLabel={timeLabel}
        onReachPeak={() => {
          previewSound(config.soundId, config.customMp3Uri);
        }}
        onClose={() => {
          stopSound();
          setSunriseModalVisible(false);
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
          <Text style={[Type.sectionTitle, { color: Colors.cautionCoral }]}>渲染异常</Text>
          <Text style={[Type.hint, { color: Colors.textSecondary, marginTop: 8 }]}>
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
      <SafeAreaProvider style={{ backgroundColor: Colors.meshBase }}>
        <GlimmerAppShell />
      </SafeAreaProvider>
    </RootErrorBoundary>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    backgroundColor: Colors.meshBase,
  },
});
