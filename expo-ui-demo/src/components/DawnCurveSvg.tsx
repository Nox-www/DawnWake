import React, { useMemo } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Svg, { Circle, Defs, Line, LinearGradient as SvgGradient, Path, Stop } from 'react-native-svg';
import { LightCurveId } from '../data/sounds';
import { Colors, Type } from '../theme/tokens';

function continuousIntensity(p: number, curve: LightCurveId): number {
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

function buildSteps(curve: LightCurveId, levels = 4, durationMinutes = 30) {
  const bounds: number[] = [0];
  for (let i = 1; i < levels; i++) {
    const target = i / levels;
    if (curve === 'natural') {
      const a = 3.2;
      bounds.push(Math.log(1 + target * (Math.exp(a) - 1)) / a);
    } else if (curve === 'linear') {
      bounds.push(target);
    } else {
      let lo = 0;
      let hi = 1;
      for (let k = 0; k < 20; k++) {
        const mid = (lo + hi) * 0.5;
        if (continuousIntensity(mid, 'sigmoid') < target) lo = mid;
        else hi = mid;
      }
      bounds.push((lo + hi) * 0.5);
    }
  }
  bounds.push(1);
  return Array.from({ length: levels }, (_, idx) => ({
    level: idx + 1,
    start: bounds[idx],
    end: bounds[idx + 1],
    mins: Math.round((bounds[idx + 1] - bounds[idx]) * durationMinutes),
  }));
}

export function DawnCurveSvg({
  curve,
  durationMinutes,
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
  const H = 112;
  const padT = 12;
  const padB = 8;
  const usableH = H - padT - padB;
  const levels = 4;

  const { curveD, fillD, stepD, steps } = useMemo(() => {
    const st = buildSteps(curve, levels, durationMinutes);
    let cD = '';
    let fD = `M 0 ${H - padB}`;
    for (let i = 0; i <= 40; i++) {
      const p = i / 40;
      const x = p * W;
      const y = padT + usableH * (1 - continuousIntensity(p, curve));
      cD += `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)} `;
      fD += ` L ${x.toFixed(1)} ${y.toFixed(1)}`;
    }
    fD += ` L ${W} ${H - padB} Z`;

    let sD = '';
    st.forEach((step, i) => {
      const x1 = step.start * W;
      const x2 = step.end * W;
      const y = padT + usableH * (1 - step.level / levels);
      sD += `${i === 0 ? 'M' : 'L'} ${x1.toFixed(1)} ${y.toFixed(1)} L ${x2.toFixed(1)} ${y.toFixed(1)} `;
    });

    return { curveD: cD, fillD: fD, stepD: sD, steps: st };
  }, [curve, durationMinutes, usableH]);

  return (
    <View>
      <Svg width="100%" height={H} viewBox={`0 0 ${W} ${H}`}>
        <Defs>
          <SvgGradient id="dawnFill" x1="0" y1="0" x2="0" y2="1">
            <Stop offset="0" stopColor={Colors.dawnAmber} stopOpacity="0.34" />
            <Stop offset="1" stopColor={Colors.dawnAmber} stopOpacity="0" />
          </SvgGradient>
        </Defs>

        {[1, 2, 3, 4].map((lvl) => {
          const y = padT + usableH * (1 - lvl / levels);
          return (
            <Line
              key={lvl}
              x1={0}
              y1={y}
              x2={W}
              y2={y}
              stroke="rgba(255,248,235,0.08)"
              strokeDasharray="4 5"
              strokeWidth={1}
            />
          );
        })}

        <Path d={fillD} fill="url(#dawnFill)" />
        <Path d={curveD} stroke="rgba(245,166,66,0.45)" strokeWidth={1.5} fill="none" />
        <Path d={stepD} stroke={Colors.dawnAmber} strokeWidth={2.5} strokeLinecap="round" fill="none" />

        {steps.map((s) => (
          <Circle
            key={s.level}
            cx={s.start * W}
            cy={padT + usableH * (1 - s.level / levels)}
            r={3.5}
            fill={Colors.dawnAmber}
          />
        ))}

        {activeProgress !== null && (
          <Line
            x1={activeProgress * W}
            y1={padT}
            x2={activeProgress * W}
            y2={H - padB}
            stroke={Colors.textPrimary}
            strokeWidth={1.5}
          />
        )}
      </Svg>

      <View style={styles.axisRow}>
        <Text style={[Type.hint, { color: Colors.textHint }]}>启光 {lightStartLabel}</Text>
        <Text style={[Type.hint, { color: Colors.dawnAmber }]}>
          {steps.map((s) => `${s.level}档 ${s.mins}分`).join(' · ')}
        </Text>
        <Text style={[Type.hint, { color: Colors.textHint }]}>峰值 {alarmTimeLabel}</Text>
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
