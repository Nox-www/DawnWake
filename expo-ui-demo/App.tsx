import React, { useEffect, useRef, useState } from 'react';
import {
  Animated,
  Easing,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaProvider, SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import { LinearGradient } from 'expo-linear-gradient';
import { setAudioModeAsync, useAudioPlayer, AudioSource } from 'expo-audio';
import * as DocumentPicker from 'expo-document-picker';
import { Ionicons } from '@expo/vector-icons';
import { BUILTIN_SOUNDS } from './src/data/sounds';
import { FloatingGlassTabBar, GlassTabItem, LiquidGlassSurface } from './src/components/LiquidGlass';
import { WakeConfigState, WakeScreen } from './src/screens/WakeScreen';
import { DeviceTestScreen } from './src/screens/DeviceTestScreen';
import { GuardScreen } from './src/screens/GuardScreen';
import { Colors, Type } from './src/theme/tokens';

const TABS: GlassTabItem[] = [
  { key: 'wake', label: '闹钟', icon: 'alarm-outline', activeIcon: 'alarm' },
  { key: 'test', label: '设备自测', icon: 'options-outline', activeIcon: 'options' },
  { key: 'guard', label: '次日守护', icon: 'shield-outline', activeIcon: 'shield-checkmark' },
];

function DawnWakeAppShell() {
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

  const [manualTorchLevel, setManualTorchLevel] = useState(0);
  const [demoProgress, setDemoProgress] = useState<number | null>(null);
  const [playingSoundId, setPlayingSoundId] = useState<string | null>(null);

  const player = useAudioPlayer(BUILTIN_SOUNDS[0].source);
  const demoTimerRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const auraOpacity = useRef(new Animated.Value(0.65)).current;

  // 顶部日出光晕缓慢呼吸（滚动时从底部液态玻璃栏后方透出微光）
  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(auraOpacity, {
          toValue: 0.95,
          duration: 3800,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(auraOpacity, {
          toValue: 0.50,
          duration: 3800,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ])
    );
    loop.start();
    return () => loop.stop();
  }, [auraOpacity]);

  useEffect(() => {
    setAudioModeAsync({
      playsInSilentMode: true,
    }).catch(() => {});
    return () => {
      try {
        player.pause();
      } catch {}
      if (demoTimerRef.current) clearInterval(demoTimerRef.current);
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
        await previewSound('custom_mp3', asset.uri);
      }
    } catch {}
  };

  const toggle15SecDemo = () => {
    if (demoProgress !== null) {
      if (demoTimerRef.current) clearInterval(demoTimerRef.current);
      demoTimerRef.current = null;
      setDemoProgress(null);
      setManualTorchLevel(0);
      stopSound();
      return;
    }

    const start = Date.now();
    setDemoProgress(0);
    setManualTorchLevel(1);
    demoTimerRef.current = setInterval(() => {
      const elapsed = Date.now() - start;
      const p = Math.min(1, elapsed / 15000);
      setDemoProgress(p);
      const lvl = p < 0.43 ? 1 : p < 0.70 ? 2 : p < 0.88 ? 3 : 4;
      setManualTorchLevel(lvl);
      if (p >= 1) {
        if (demoTimerRef.current) clearInterval(demoTimerRef.current);
        demoTimerRef.current = null;
        previewSound(config.soundId, config.customMp3Uri);
      }
    }, 200);
  };

  const glowIntensity =
    demoProgress !== null
      ? 0.45 + demoProgress * 0.55
      : manualTorchLevel > 0
        ? 0.35 + manualTorchLevel * 0.16
        : 0.72;

  return (
    <View style={styles.root}>
      <StatusBar style="light" />

      {/* 背景暗室日出光晕（使用嵌套 opacity 避免 Animated.multiply 传数字在 RN New Arch 下崩溃） */}
      <View pointerEvents="none" style={[styles.ambientAura, { opacity: glowIntensity }]}>
        <Animated.View style={[StyleSheet.absoluteFill, { opacity: auraOpacity }]}>
          <LinearGradient
            colors={['rgba(245, 166, 66, 0.42)', 'rgba(186, 88, 52, 0.16)', 'rgba(9, 11, 16, 0)']}
            start={{ x: 0.5, y: 0 }}
            end={{ x: 0.5, y: 1 }}
            style={StyleSheet.absoluteFill}
          />
        </Animated.View>
      </View>

      <SafeAreaView style={{ flex: 1 }} edges={['top', 'left', 'right']}>
        {/* 顶部悬浮液态玻璃灵动胶囊（仅在 15 秒演示运行或手动试灯时浮出） */}
        {(demoProgress !== null || manualTorchLevel > 0) && (
          <View style={styles.floatingBannerWrap}>
            <LiquidGlassSurface intensity={58} radius={22} style={styles.floatingBanner}>
              <Ionicons name="sunny" size={18} color={Colors.dawnAmber} />
              <Text style={[Type.optionLabel, { color: Colors.textPrimary, flex: 1, marginLeft: 10 }]}>
                {demoProgress !== null
                  ? demoProgress >= 1
                    ? '日出演示达峰 · 第 4/4 档'
                    : `日出模拟渐亮 · 第 ${manualTorchLevel}/4 档`
                  : `手动试灯 · 第 ${manualTorchLevel}/4 档`}
              </Text>
              <Pressable
                onPress={() => {
                  if (demoProgress !== null) toggle15SecDemo();
                  else setManualTorchLevel(0);
                }}
                style={styles.bannerStopBtn}
              >
                <Text style={[Type.microTag, { color: '#1A1104', fontWeight: '700' }]}>关闭</Text>
              </Pressable>
            </LiquidGlassSurface>
          </View>
        )}

        {activeTab === 0 && (
          <WakeScreen
            config={config}
            playingSoundId={playingSoundId}
            demoProgress={demoProgress}
            onUpdate={(patch) => setConfig((prev) => ({ ...prev, ...patch }))}
            onPreviewSound={previewSound}
            onPickMp3={handlePickMp3}
            onGoToLab={() => setActiveTab(1)}
            onGoToGuard={() => setActiveTab(2)}
          />
        )}

        {activeTab === 1 && (
          <DeviceTestScreen
            config={config}
            manualTorchLevel={manualTorchLevel}
            demoRunning={demoProgress !== null}
            playingSoundId={playingSoundId}
            onSetManualTorch={setManualTorchLevel}
            onToggleDemo={toggle15SecDemo}
            onUpdate={(patch) => setConfig((prev) => ({ ...prev, ...patch }))}
            onTogglePreviewSound={() => previewSound(config.soundId, config.customMp3Uri)}
          />
        )}

        {activeTab === 2 && <GuardScreen />}
      </SafeAreaView>

      {/* 底部悬浮液态玻璃药丸导航栏 */}
      <FloatingGlassTabBar
        tabs={TABS}
        activeIndex={activeTab}
        onSelect={setActiveTab}
        bottomInset={insets.bottom}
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
  return (
    <RootErrorBoundary>
      <SafeAreaProvider style={{ backgroundColor: Colors.bgBase }}>
        <DawnWakeAppShell />
      </SafeAreaProvider>
    </RootErrorBoundary>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    backgroundColor: Colors.bgBase,
  },
  ambientAura: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    height: 360,
  },
  floatingBannerWrap: {
    paddingHorizontal: 18,
    paddingTop: 6,
    paddingBottom: 4,
  },
  floatingBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 14,
    paddingVertical: 11,
  },
  bannerStopBtn: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 12,
    backgroundColor: Colors.dawnAmber,
  },
});
