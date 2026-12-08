import React, { useMemo } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Svg, { Circle, Defs, Line, LinearGradient as SvgGradient, Path, Stop } from 'react-native-svg';
import { LightCurveId } from '../data/sounds';
import { Colors, Type } from '../theme/tokens';

export function continuousIntensity(p: number, curve: LightCurveId): number {
  const x = Math.max(0, Math.min(1, p));
  if (curve === 'natural') {
    const a = 3.2;
    return (Math.exp(a * x) - 1) / (Math.exp(a) - 1);
  }
  if (curve === 'sigmoid') {
    const k = 7.5;
    const raw = 1 / (1 + Math.exp(-k * (x - 0.55)));
    const mn = 1 / (1 + Math.exp(-k * (0 - 0.55)));
    const mx = 1 / (1 + Math.exp(-k * (1 - 0.55)));
    return (raw - mn) / (mx - mn);
  }
  return x;
}

/**
 * 屏幕日出无级调光 + 1600K→5600K 色温渐变曲线可视化
 */
export function DawnCurveSvg({
  curve,
  lightStartLabel,
  alarmTimeLabel,
  activeProgress,
}: {
  curve: LightCurveId;
  durationMinutes: number;
  lightStartLabel: string;
  alarmTimeLabel: string;
  activeProgress: number | null;
}) {
  const W = 310;
  const H = 104;
  const padT = 12;
  const padB = 8;
  const usableH = H - padT - padB;

  const { curveD, fillD } = useMemo(() => {
    let cD = '';
    let fD = `M 0 ${H - padB}`;
    for (let i = 0; i <= 48; i++) {
      const p = i / 48;
      const x = p * W;
      const y = padT + usableH * (1 - continuousIntensity(p, curve));
      cD += `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)} `;
      fD += ` L ${x.toFixed(1)} ${y.toFixed(1)}`;
    }
    fD += ` L ${W} ${H - padB} Z`;
    return { curveD: cD, fillD: fD };
  }, [curve, usableH]);

  const activeY =
    activeProgress !== null
      ? padT + usableH * (1 - continuousIntensity(activeProgress, curve))
      : null;

  return (
    <View>
      <Svg width="100%" height={H} viewBox={`0 0 ${W} ${H}`}>
        <Defs>
          {/* 1600K 深红 → 2600K 暖橙 → 4200K 琥珀 → 5600K 晨白 */}
          <SvgGradient id="kelvinStroke" x1="0" y1="0" x2="1" y2="0">
            <Stop offset="0%" stopColor="#9E2A1C" />
            <Stop offset="35%" stopColor="#E06D32" />
            <Stop offset="72%" stopColor="#F5B056" />
            <Stop offset="100%" stopColor="#FFF4E0" />
          </SvgGradient>
          <SvgGradient id="kelvinFill" x1="0" y1="0" x2="1" y2="0">
            <Stop offset="0%" stopColor="#9E2A1C" stopOpacity="0.16" />
            <Stop offset="50%" stopColor="#E06D32" stopOpacity="0.24" />
            <Stop offset="100%" stopColor="#FFF4E0" stopOpacity="0.34" />
          </SvgGradient>
        </Defs>

        {[0.25, 0.5, 0.75, 1].map((mark) => {
          const y = padT + usableH * (1 - mark);
          return (
            <Line
              key={mark}
              x1={0}
              y1={y}
              x2={W}
              y2={y}
              stroke="rgba(255,255,255,0.08)"
              strokeDasharray="3 5"
              strokeWidth={1}
            />
          );
        })}

        <Path d={fillD} fill="url(#kelvinFill)" />
        <Path d={curveD} stroke="url(#kelvinStroke)" strokeWidth={3} strokeLinecap="round" fill="none" />

        {/* 起点（1600K）与终点（5600K）柔和端点 */}
        <Circle cx={2} cy={H - padB} r={3.5} fill="#C84B2E" />
        <Circle cx={W - 2} cy={padT} r={4} fill="#FFF4E0" />

        {activeProgress !== null && activeY !== null && (
          <>
            <Line
              x1={activeProgress * W}
              y1={padT}
              x2={activeProgress * W}
              y2={H - padB}
              stroke="rgba(255,255,255,0.55)"
              strokeWidth={1.2}
            />
            <Circle cx={activeProgress * W} cy={activeY} r={5} fill="#FFFFFF" />
          </>
        )}
      </Svg>

      <View style={styles.axisRow}>
        <Text style={[Type.hint, { color: Colors.textHint }]}>{lightStartLabel} · 1600K</Text>
        <Text style={[Type.hint, { color: Colors.dawnAmber }]}>无级色温亮度渐变</Text>
        <Text style={[Type.hint, { color: Colors.textPrimary }]}>{alarmTimeLabel} · 5600K</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  axisRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginTop: 6,
  },
});
