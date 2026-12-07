import React, { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { HelpTipButton } from '../components/LiquidGlass';
import { Colors, Type } from '../theme/tokens';

interface GuardItem {
  id: string;
  title: string;
  hint: string;
  required: boolean;
}

const GUARD_ITEMS: GuardItem[] = [
  { id: 'exact', title: '精确闹钟调度', hint: '提前 30 分钟穿透 Doze 休眠准时启光', required: true },
  { id: 'battery', title: '忽略电池优化', hint: '防止锁屏数小时后系统冻结调光进程', required: true },
  { id: 'notify', title: '通知与锁屏全屏', hint: '到达峰值时弹出翻转关闭与小睡界面', required: true },
  { id: 'bt', title: '蓝牙耳机路由检测', hint: '闹钟仅耳机播放，断开毫秒级静音', required: true },
  { id: 'a11y', title: '无障碍防冻结守护（可选）', hint: '不读取任何屏幕内容，仅用于极端省电防杀', required: false },
];

export function GuardScreen() {
  const [grantedIds, setGrantedIds] = useState<string[]>(['exact', 'battery', 'notify', 'bt']);

  const reqTotal = GUARD_ITEMS.filter((i) => i.required).length;
  const reqDone = GUARD_ITEMS.filter((i) => i.required && grantedIds.includes(i.id)).length;
  const allReady = reqDone === reqTotal;

  const toggleDemoGrant = (id: string) => {
    Haptics.selectionAsync().catch(() => {});
    setGrantedIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  };

  return (
    <ScrollView showsVerticalScrollIndicator={false} contentContainerStyle={styles.scrollContent}>
      <View>
        <Text style={[Type.pageTitle, { color: Colors.textPrimary }]}>次日守护</Text>
        <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>
          OPPO Find X8 Ultra · ColorOS 15 夜间防杀体检中心
        </Text>
      </View>

      {/* 总览状态卡 */}
      <View
        style={[
          styles.summaryCard,
          {
            backgroundColor: allReady ? Colors.safeSageSoft : Colors.cautionCoralSoft,
            borderColor: allReady ? 'rgba(91,196,137,0.35)' : 'rgba(240,123,103,0.38)',
          },
        ]}
      >
        <Ionicons
          name={allReady ? 'shield-checkmark' : 'warning'}
          size={26}
          color={allReady ? Colors.safeSage : Colors.cautionCoral}
        />
        <View style={{ flex: 1, marginLeft: 12 }}>
          <Text style={[Type.sectionTitle, { color: Colors.textPrimary }]}>
            {allReady ? `核心守护已全部就绪（${reqDone}/${reqTotal}）` : `尚有 ${reqTotal - reqDone} 项待开启`}
          </Text>
          <Text style={[Type.hint, { color: Colors.textSecondary, marginTop: 2 }]}>
            {allReady
              ? '明早手电筒渐亮与耳机闹钟可稳定穿透休眠准时运行'
              : '请依次点按下方未开启项完成系统授权'}
          </Text>
        </View>
      </View>

      {/* 权限列表 */}
      <View style={styles.card}>
        {GUARD_ITEMS.map((item, idx) => {
          const ok = grantedIds.includes(item.id);
          return (
            <View key={item.id}>
              <View style={styles.guardRow}>
                <Ionicons
                  name={ok ? 'checkmark-circle' : 'alert-circle'}
                  size={20}
                  color={ok ? Colors.safeSage : item.required ? Colors.cautionCoral : Colors.textHint}
                  style={{ marginTop: 2 }}
                />
                <View style={{ flex: 1, marginLeft: 10, paddingRight: 10 }}>
                  <Text style={[Type.optionLabel, { color: Colors.textPrimary }]}>{item.title}</Text>
                  <Text style={[Type.hint, { color: Colors.textHint, marginTop: 2 }]}>{item.hint}</Text>
                </View>
                <Pressable
                  onPress={() => toggleDemoGrant(item.id)}
                  style={[styles.stateChip, ok && styles.stateChipOk]}
                >
                  <Text style={[Type.microTag, { color: ok ? Colors.safeSage : Colors.dawnAmber }]}>
                    {ok ? '已就绪' : '去开启'}
                  </Text>
                </Pressable>
              </View>
              {idx < GUARD_ITEMS.length - 1 && <View style={styles.divider} />}
            </View>
          );
        })}
      </View>

      {/* OPPO ColorOS 专属防杀指引 */}
      <View style={styles.card}>
        <View style={styles.colorOsHeader}>
          <View style={styles.titleRow}>
            <Ionicons name="phone-portrait-outline" size={18} color={Colors.dawnAmber} />
            <Text style={[Type.sectionTitle, { color: Colors.textPrimary, marginLeft: 8 }]}>
              ColorOS 15 专属防杀三步
            </Text>
          </View>
          <HelpTipButton
            title="为什么要做这三步？"
            body="国产深度定制系统在深夜连续锁屏超过 4 小时后会进入深度清理阶段。开启自启动、允许完全后台行为并在多任务加锁后，配合系统的 setAlarmClock 接口，可实现接近 100% 的次日必响。"
          />
        </View>
        <Text style={[Type.hint, { color: Colors.textSecondary, lineHeight: 20, marginTop: 8 }]}>
          1. 允许自启动：应用管理 → 打开「允许自启动」与「关联启动」{'\n'}
          2. 耗电管理：应用耗电管理 → 开启「允许完全后台行为」{'\n'}
          3. 多任务加锁：最近任务右上角「⋮」→ 选择「锁定」防夜间清理
        </Text>
      </View>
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
  summaryCard: {
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 20,
    borderWidth: 1,
    padding: 16,
  },
  card: {
    backgroundColor: Colors.bgCard,
    borderRadius: 24,
    borderWidth: 1,
    borderColor: Colors.hairline,
    padding: 18,
  },
  guardRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
  },
  divider: {
    height: 1,
    backgroundColor: Colors.hairline,
    marginVertical: 12,
  },
  stateChip: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 10,
    backgroundColor: Colors.dawnAmberSoft,
  },
  stateChipOk: {
    backgroundColor: Colors.safeSageSoft,
  },
  colorOsHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  titleRow: {
    flexDirection: 'row',
    alignItems: 'center',
  },
});
