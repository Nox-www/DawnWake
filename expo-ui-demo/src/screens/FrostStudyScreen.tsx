import React, { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Switch, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { MacaronMood, MacaronSilkBackground } from '../components/MacaronSilkBackground';
import { FrostDensity, TrueFrostedGlass } from '../components/TrueFrostedGlass';
import { FrostedTimePickerModal } from '../components/FrostedTimePickerModal';
import { Type } from '../theme/tokens';

/**
 * 磨砂玻璃材质与马卡龙连续渐变示例页（先体验验收，再全局应用）
 */
export function FrostStudyScreen({
  topInset,
  onEnterFullApp,
  onStartScreenSunrise,
}: {
  topInset: number;
  onEnterFullApp: () => void;
  onStartScreenSunrise: () => void;
}) {
  const [mood, setMood] = useState<MacaronMood>('day');
  const [density, setDensity] = useState<FrostDensity>('medium');
  const [hour, setHour] = useState(7);
  const [minute, setMinute] = useState(0);
  const [enabled, setEnabled] = useState(true);
  const [pickerOpen, setPickerOpen] = useState(false);

  const isDay = mood === 'day';
  const ink = isDay ? '#1D1B24' : '#FAF7F2';
  const subInk = isDay ? 'rgba(29, 27, 36, 0.64)' : 'rgba(250, 247, 242, 0.68)';
  const accent = isDay ? '#C76942' : '#F4B06E';

  const timeStr = `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;
  const lightStart = (() => {
    let total = hour * 60 + minute - 30;
    if (total < 0) total += 24 * 60;
    return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
  })();

  return (
    <View style={styles.root}>
      <MacaronSilkBackground mood={mood} />

      <ScrollView
        showsVerticalScrollIndicator={false}
        contentContainerStyle={[styles.scroll, { paddingTop: topInset + 14 }]}
      >
        {/* 顶部标题 + 切换至完整应用 */}
        <View style={styles.topRow}>
          <View>
            <Text style={[Type.pageTitle, { color: ink }]}>微光 · 材质示例</Text>
            <Text style={[Type.hint, { color: subInk, marginTop: 2 }]}>
              真·磨砂颗粒玻璃 + 连续马卡龙丝绸渐变
            </Text>
          </View>
          <Pressable
            onPress={onEnterFullApp}
            style={[
              styles.switchAppBtn,
              {
                backgroundColor: isDay ? 'rgba(255,255,255,0.56)' : 'rgba(255,255,255,0.14)',
                borderColor: isDay ? 'rgba(255,255,255,0.85)' : 'rgba(255,255,255,0.26)',
              },
            ]}
          >
            <Text style={[Type.microTag, { color: ink }]}>切回完整页</Text>
          </Pressable>
        </View>

        {/* 控制条：马卡龙色系切换（日间亮柔 vs 暮色护眼）+ 磨砂浓度切换 */}
        <TrueFrostedGlass mood={mood} density={density} radius={26} style={styles.card}>
          <Text style={[Type.optionLabel, { color: ink }]}>1. 连续马卡龙色系（无孤立色块）</Text>
          <Text style={[Type.hint, { color: subInk, marginTop: 2, marginBottom: 10 }]}>
            柔桃粉 · 奶油杏 · 雾薰衣草 · 粉晴空蓝 自然衔接流动
          </Text>
          <View style={styles.segRow}>
            {[
              { id: 'day' as const, label: '晨雾马卡龙（亮柔）' },
              { id: 'dusk' as const, label: '暮色马卡龙（宿舍护眼）' },
            ].map((m) => {
              const active = mood === m.id;
              return (
                <Pressable
                  key={m.id}
                  onPress={() => {
                    Haptics.selectionAsync().catch(() => {});
                    setMood(m.id);
                  }}
                  style={[
                    styles.segBtn,
                    active && { backgroundColor: accent, borderColor: accent },
                    !active && {
                      backgroundColor: isDay ? 'rgba(255,255,255,0.42)' : 'rgba(255,255,255,0.10)',
                      borderColor: isDay ? 'rgba(255,255,255,0.75)' : 'rgba(255,255,255,0.18)',
                    },
                  ]}
                >
                  <Text style={[Type.hint, { color: active ? '#FFFFFF' : ink }]}>{m.label}</Text>
                </Pressable>
              );
            })}
          </View>

          <Text style={[Type.optionLabel, { color: ink, marginTop: 14 }]}>2. 磨砂颗粒与雾度浓度</Text>
          <View style={[styles.segRow, { marginTop: 8 }]}>
            {[
              { id: 'light' as const, label: '轻霜' },
              { id: 'medium' as const, label: '标准磨砂' },
              { id: 'heavy' as const, label: '浓雾玻璃' },
            ].map((d) => {
              const active = density === d.id;
              return (
                <Pressable
                  key={d.id}
                  onPress={() => {
                    Haptics.selectionAsync().catch(() => {});
                    setDensity(d.id);
                  }}
                  style={[
                    styles.segBtn,
                    active && { backgroundColor: accent, borderColor: accent },
                    !active && {
                      backgroundColor: isDay ? 'rgba(255,255,255,0.42)' : 'rgba(255,255,255,0.10)',
                      borderColor: isDay ? 'rgba(255,255,255,0.75)' : 'rgba(255,255,255,0.18)',
                    },
                  ]}
                >
                  <Text style={[Type.hint, { color: active ? '#FFFFFF' : ink }]}>{d.label}</Text>
                </Pressable>
              );
            })}
          </View>
        </TrueFrostedGlass>

        {/* 示例主卡：磨砂玻璃闹钟卡片 + 点击测试全新弹簧时间选择器 */}
        <TrueFrostedGlass mood={mood} density={density} radius={30} style={styles.card}>
          <View style={styles.heroRow}>
            <Pressable
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
                setPickerOpen(true);
              }}
              style={({ pressed }) => [pressed && { opacity: 0.72 }]}
            >
              <View style={styles.timeLine}>
                <Text style={[Type.heroTime, { color: ink }]}>{timeStr}</Text>
                <Ionicons name="chevron-down" size={18} color={accent} style={{ marginLeft: 8, marginTop: 14 }} />
              </View>
              <Text style={[Type.hint, { color: subInk, marginTop: 2 }]}>
                {lightStart} 屏幕起亮（1600K）· 点时间测弹簧弹窗
              </Text>
            </Pressable>

            <Switch
              value={enabled}
              onValueChange={setEnabled}
              trackColor={{ false: 'rgba(120,120,140,0.3)', true: accent }}
              thumbColor="#FFFFFF"
            />
          </View>

          <Pressable
            onPress={onStartScreenSunrise}
            style={({ pressed }) => [
              styles.sunriseBtn,
              { backgroundColor: accent },
              pressed && { opacity: 0.88 },
            ]}
          >
            <Ionicons name="sunny-outline" size={17} color="#FFFFFF" />
            <Text style={[Type.buttonLabel, { color: '#FFFFFF', marginLeft: 8 }]}>
              全屏实测 15 秒屏幕日出
            </Text>
          </Pressable>
        </TrueFrostedGlass>

        {/* 材质说明卡 */}
        <TrueFrostedGlass mood={mood} density={density} radius={26} style={styles.card}>
          <Text style={[Type.optionLabel, { color: ink }]}>这版材质做了什么改变？</Text>
          <Text style={[Type.hint, { color: subInk, marginTop: 6, lineHeight: 20 }]}>
            • 叠加真实微米级蚀刻磨砂颗粒图（frost-grain.png），消除塑料光滑反光感{'\n'}
            • 乳白漫散射斜向柔光 + 1.1px 细白高光描边 + 大圆角，彻底去掉厚重阴影{'\n'}
            • 4 色马卡龙改用全屏连续斜向渐变 + 丝带晕染，不再是随机孤立色块{'\n'}
            • 时间弹窗改用高对比度浓雾玻璃 + 临界阻尼弹簧微缩展开，字迹清晰、过渡顺滑
          </Text>
        </TrueFrostedGlass>
      </ScrollView>

      <FrostedTimePickerModal
        visible={pickerOpen}
        mood={mood}
        hour={hour}
        minute={minute}
        lightDurationMinutes={30}
        onClose={() => setPickerOpen(false)}
        onConfirm={(h, m) => {
          setHour(h);
          setMinute(m);
          setEnabled(true);
          setPickerOpen(false);
        }}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
  },
  scroll: {
    paddingHorizontal: 18,
    paddingTop: 14,
    paddingBottom: 42,
    gap: 14,
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 4,
  },
  switchAppBtn: {
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderRadius: 16,
    borderWidth: 1,
  },
  card: {
    padding: 18,
  },
  segRow: {
    flexDirection: 'row',
    gap: 8,
  },
  segBtn: {
    flex: 1,
    height: 38,
    borderRadius: 13,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  heroRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 16,
  },
  timeLine: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  sunriseBtn: {
    height: 46,
    borderRadius: 16,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
});
