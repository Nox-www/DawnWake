package com.dawnwake.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dawnwake.app.system.GuardCheckItem
import com.dawnwake.app.system.GuardSnapshot
import com.dawnwake.app.ui.theme.LocalDawnPalette

/**
 * 次日必响权限体检与 OPPO ColorOS 专项防杀引导中心
 */
@Composable
fun GuardCenterScreen(
    snapshot: GuardSnapshot,
    onActionClick: (String) -> Unit,
    onOpenColorOsAutoStart: () -> Unit,
    onOpenAppDetails: () -> Unit
) {
    val palette = LocalDawnPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surfaceBase)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "次日必响守护中心",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary
        )
        Text(
            text = "设备：${snapshot.deviceDisplayName}。我们已在底层使用系统最高优先级 AlarmClock 与 WakeLock 调度，配合以下权限即可确保明早稳定点亮。",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )

        // 总览状态卡
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (snapshot.allRequiredReady) palette.safeSageSoft else palette.cautionCoralSoft)
                .border(
                    width = 1.dp,
                    color = (if (snapshot.allRequiredReady) palette.safeSage else palette.cautionCoral).copy(alpha = 0.45f),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (snapshot.allRequiredReady) Icons.Rounded.Shield else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (snapshot.allRequiredReady) palette.safeSage else palette.cautionCoral,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = if (snapshot.allRequiredReady) {
                        "核心守护全部就绪（${snapshot.requiredGrantedCount}/${snapshot.requiredCount}）"
                    } else {
                        "核心守护待完成（${snapshot.requiredGrantedCount}/${snapshot.requiredCount}）"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = if (snapshot.allRequiredReady) {
                        "明早手电筒渐亮与耳机闹钟可穿透深度休眠准时触发。"
                    } else {
                        "请依次点按下方未开启项，完成后返回即自动刷新状态。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        }

        // 逐项权限体检清单
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.separator, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            snapshot.items.forEachIndexed { index, item ->
                GuardRow(item = item, onClick = { onActionClick(item.id) })
                if (index < snapshot.items.lastIndex) {
                    HorizontalDivider(color = palette.separator)
                }
            }
        }

        // OPPO ColorOS 专属防杀指南卡片
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.separator, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = palette.dawnAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (snapshot.isColorOsFamily) {
                        "OPPO ColorOS 15 专属防杀三步"
                    } else {
                        "国产系统夜间防杀三步（ColorOS 通用）"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }

            Text(
                text = "1. 允许自启动：在应用管理中打开「允许自启动」与「允许关联启动」。\n" +
                    "2. 耗电管理：进入「应用耗电管理」→ 开启「允许完全后台行为」与「允许后台运行」。\n" +
                    "3. 多任务加锁：在最近任务界面点击本应用右上角「⋮」→ 选择「锁定」，避免夜间被一键清理。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenColorOsAutoStart,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.dawnAmber)
                ) {
                    Text("跳转自启动管理")
                }
                OutlinedButton(
                    onClick = onOpenAppDetails,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("应用详情/耗电", color = palette.textPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun GuardRow(
    item: GuardCheckItem,
    onClick: () -> Unit
) {
    val palette = LocalDawnPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (item.isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = if (item.isGranted) "已开启" else "未开启",
                tint = when {
                    item.isGranted -> palette.safeSage
                    item.isRequired -> palette.cautionCoral
                    else -> palette.textSecondary
                },
                modifier = Modifier.padding(top = 2.dp).size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        }

        if (item.isGranted) {
            Text(
                text = "已就绪",
                style = MaterialTheme.typography.labelMedium,
                color = palette.safeSage
            )
        } else {
            OutlinedButton(onClick = onClick) {
                Text(text = item.actionLabel, color = palette.dawnAmber)
            }
        }
    }
}
