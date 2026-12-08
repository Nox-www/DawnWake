import React, { useEffect, useRef, useState } from 'react';
import { Modal, Pressable, StyleSheet, Text, View } from 'react-native';
import * as Brightness from 'expo-brightness';
import * as Haptics from 'expo-haptics';
import { LinearGradient } from 'expo-linear-gradient';
import { LightCurveId } from '../data/sounds';
import { continuousIntensity } from './DawnCurveSvg';
import { SoftFrostSurface } from './LiquidGlass';
import { Colors, Type } from '../theme/tokens';

function lerp(a: number, b: number, t: number) {
  return Math.round(a + (b - a) * t);
}

function rgbToHex(r: number, g: number, b: number) {
  return `#${[r, g, b].map((v) => Math.max(0, Math.min(255, v)).toString(16).padStart(2, '0')).join('')}`;
}

/**
 * 物理黑体日出色温映射：1600K 深红余烬 → 2400K 暖橙 → 3800K 琥珀金 → 5600K 清晨暖白
 */
function sunriseColorsForIntensity(u: number): { top: string; bottom: string; kelvin: number } {
  const stops: [number, [number, number, number], [number, number, number], number][] = [
    [0.0, [20, 6, 4], [8, 3, 4], 1600],
    [0.25, [142, 37, 14], [64, 15, 10], 2100],
    [0.55, [232, 118, 36], [176, 62, 22], 3200],
    [0.82, [252, 206, 126], [242, 162, 76], 4500],
    [1.0, [255, 249, 238], [255, 235, 204], 5600],
  ];

  const x = Math.max(0, Math.min(1, u));
  for (let i = 0; i < stops.length - 1; i++) {
    const [p0, t0, b0, k0] = stops[i];
    const [p1, t1, b1, k1] = stops[i + 1];
    if (x >= p0 && x <= p1) {
      const local = (x - p0) / (p1 - p0 || 1);
      return {
        top: rgbToHex(lerp(t0[0], t1[0], local), lerp(t0[1], t1[1], local), lerp(t0[2], t1[2], local)),
        bottom: rgbToHex(lerp(b0[0], b1[0], local), lerp(b0[1], b1[1], local), lerp(b0[2], b1[2], local)),
        kelvin: lerp(k0, k1, local),
      };
    }
  }
  return { top: '#FFF9EE', bottom: '#FFEACC', kelvin: 5600 };
}

/**
 * 全屏屏幕日出光唤醒界面（专为宿舍床帘场景打造）
 *
 * 实时调用 expo-brightness 从极微弱亮度无级拉升至手机最高全局亮度（OPPO Find X8 Ultra ~800 nit），
 * 同时将全屏色温从 1600K 深红自然演进到 5600K 晨白；退出时自动恢复用户原有亮度。
 */
export function ScreenSunriseModal({
  visible,
  durationSeconds,
  curve,
  alarmTimeLabel,
  onReachPeak,
  onClose,
}: {
  visible: boolean;
  durationSeconds: number;
  curve: LightCurveId;
  alarmTimeLabel: string;
  onReachPeak: () => void;
  onClose: () => void;
}) {
  const [progress, setProgress] = useState(0);
  const [controlsVisible, setControlsVisible] = useState(true);
  const prevBrightnessRef = useRef<number | null>(null);
  const peakFiredRef = useRef(false);

  useEffect(() => {
    if (!visible) return;
    peakFiredRef.current = false;
    setProgress(0);
    setControlsVisible(true);

    let active = true;
    Brightness.getBrightnessAsync()
      .then((b) => {
        if (active) prevBrightnessRef.current = b;
      })
      .catch(() => {});

    Brightness.setBrightnessAsync(0.02).catch(() => {});

    const startMs = Date.now();
    const totalMs = Math.max(3000, durationSeconds * 1000);
    const timer = setInterval(() => {
      const p = Math.min(1, (Date.now() - startMs) / totalMs);
      setProgress(p);
      const u = continuousIntensity(p, curve);
      // 真实硬件屏幕亮度从 2% 无级拉升至 100%
      const hwBrightness = Math.max(0.02, Math.min(1, 0.02 + u * 0.98));
      Brightness.setBrightnessAsync(hwBrightness).catch(() => {});

      if (p >= 1 && !peakFiredRef.current) {
        peakFiredRef.current = true;
        onReachPeak();
      }
    }, 120);

    return () => {
      active = false;
      clearInterval(timer);
      if (prevBrightnessRef.current !== null) {
        Brightness.setBrightnessAsync(prevBrightnessRef.current).catch(() => {});
      }
    };
  }, [visible, durationSeconds, curve]);

  const u = continuousIntensity(progress, curve);
  const { top, bottom, kelvin } = sunriseColorsForIntensity(u);
  const isBright = u > 0.65;
  const textColor = isBright ? '#1D140B' : '#F7F4EE';
  const subColor = isBright ? 'rgba(29, 20, 11, 0.68)' : 'rgba(247, 244, 238, 0.72)';

  return (
    <Modal visible={visible} animationType="fade" statusBarTranslucent onRequestClose={onClose}>
      <Pressable
        style={styles.fullScreen}
        onPress={() => setControlsVisible((v) => !v)}
      >
        <LinearGradient colors={[top, bottom]} style={StyleSheet.absoluteFill} />

        <View style={styles.centerInfo}>
          <Text style={[Type.heroTime, { color: textColor, fontSize: 78, lineHeight: 86 }]}>
            {alarmTimeLabel}
          </Text>
          <Text style={[Type.optionLabel, { color: subColor, marginTop: 8 }]}>
            {progress >= 1
              ? `日出已达峰值 · ${kelvin}K · 100% 亮度`
              : `屏幕日出渐亮中 · ${kelvin}K · ${Math.round(2 + u * 98)}% 亮度`}
          </Text>
          <Text style={[Type.hint, { color: subColor, marginTop: 6 }]}>
            轻触屏幕可隐藏 / 显示控制栏（保护 OLED）
          </Text>
        </View>

        {controlsVisible && (
          <View style={styles.bottomDock}>
            <SoftFrostSurface intensity={45} radius={28} variant="sheet" style={styles.controlCard}>
              <Pressable
                onPress={() => {
                  Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => {});
                  onClose();
                }}
                style={styles.dismissBtn}
              >
                <Text style={[Type.buttonLabel, { color: '#1A1104' }]}>
                  我醒了 · 关闭屏幕日出并恢复亮度
                </Text>
              </Pressable>
            </SoftFrostSurface>
          </View>
        )}
      </Pressable>
    </Modal>
  );
}

const styles = StyleSheet.create({
  fullScreen: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: 24,
  },
  centerInfo: {
    alignItems: 'center',
  },
  bottomDock: {
    position: 'absolute',
    left: 20,
    right: 20,
    bottom: 34,
  },
  controlCard: {
    padding: 12,
  },
  dismissBtn: {
    height: 52,
    borderRadius: 18,
    backgroundColor: Colors.dawnAmber,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
