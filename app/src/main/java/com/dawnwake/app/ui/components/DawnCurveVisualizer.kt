package com.dawnwake.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.dawnwake.app.data.LightCurveType
import com.dawnwake.app.engine.LightCurveEngine
import com.dawnwake.app.ui.theme.LocalDawnPalette
import kotlin.math.roundToInt

/**
 * 晨曦光弧与手电筒离散档位可视化组件（Signature Element）
 *
 * 将连续的生物钟日出光强曲线与硬件实际档位（如 OPPO Find X8 Ultra 的 4 档阶跃）叠加呈现，
 * 让用户一眼看清每一档在几点几分自动升档。
 */
@Composable
fun DawnCurveVisualizer(
    curveType: LightCurveType,
    maxTorchLevels: Int,
    durationMinutes: Int,
    lightStartLabel: String,
    alarmTimeLabel: String,
    activeProgress: Float? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalDawnPalette.current
    val schedule = remember(curveType, maxTorchLevels, durationMinutes) {
        LightCurveEngine.buildTorchSchedule(maxTorchLevels, durationMinutes, curveType)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 14.dp.toPx()
            val padBottom = 10.dp.toPx()
            val usableH = h - padTop - padBottom

            // 1. 淡淡的水平档位参考线
            val levels = maxTorchLevels.coerceAtLeast(1)
            for (lvl in 1..levels) {
                val y = padTop + usableH * (1f - lvl.toFloat() / levels.toFloat())
                drawLine(
                    color = palette.separator.copy(alpha = 0.65f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                )
            }

            // 2. 连续生物钟日出光晕填充
            val curvePath = Path()
            val fillPath = Path()
            val samples = 48
            for (i in 0..samples) {
                val p = i.toFloat() / samples
                val intensity = LightCurveEngine.continuousIntensity(p, curveType)
                val x = p * w
                val y = padTop + usableH * (1f - intensity)
                if (i == 0) {
                    curvePath.moveTo(x, y)
                    fillPath.moveTo(x, h - padBottom)
                    fillPath.lineTo(x, y)
                } else {
                    curvePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, h - padBottom)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.dawnAmber.copy(alpha = if (palette.isDark) 0.28f else 0.20f),
                        Color.Transparent
                    ),
                    startY = padTop,
                    endY = h
                )
            )

            // 连续理想曲线（细虚线）
            drawPath(
                path = curvePath,
                color = palette.dawnAmber.copy(alpha = 0.45f),
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // 3. 硬件离散手电筒阶梯线（实线，直观体现 OPPO 4 档映射）
            val stepPath = Path()
            schedule.forEachIndexed { idx, step ->
                val x1 = step.startFraction * w
                val x2 = step.endFraction * w
                val y = padTop + usableH * (1f - step.level.toFloat() / levels.toFloat())
                if (idx == 0) {
                    stepPath.moveTo(x1, y)
                } else {
                    stepPath.lineTo(x1, y)
                }
                stepPath.lineTo(x2, y)

                // 每个档位起点的小光点
                drawCircle(
                    color = palette.dawnAmber,
                    radius = 3.5.dp.toPx(),
                    center = Offset(x1, y)
                )
            }
            drawPath(
                path = stepPath,
                color = palette.dawnAmber,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // 4. 若正在运行，绘制当前进度竖线与高亮节点
            if (activeProgress != null) {
                val p = activeProgress.coerceIn(0f, 1f)
                val cx = p * w
                drawLine(
                    color = palette.textPrimary.copy(alpha = 0.7f),
                    start = Offset(cx, padTop),
                    end = Offset(cx, h - padBottom),
                    strokeWidth = 1.5.dp.toPx()
                )
                val curLevel = LightCurveEngine.torchLevelForProgress(p, levels, curveType)
                val cy = padTop + usableH * (1f - curLevel.toFloat() / levels.toFloat())
                drawCircle(
                    color = palette.textPrimary,
                    radius = 5.5.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 时间轴底栏：启光时刻 -> 各档持续 -> 峰值闹钟时刻
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "启光 $lightStartLabel (1档)",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Text(
                text = schedule.joinToString(" · ") {
                    "${it.level}档 ${(it.endMinuteOffset - it.startMinuteOffset).roundToInt()}分"
                },
                style = MaterialTheme.typography.labelMedium,
                color = palette.dawnAmber
            )
            Text(
                text = "峰值 $alarmTimeLabel",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
        }
    }
}
