package com.dawnwake.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 可选：无障碍夜间防冻结守护服务
 *
 * 隐私边界：
 * - canRetrieveWindowContent = false
 * - 不读取屏幕内容、不监听用户输入、不执行点击
 * 仅用于在 ColorOS 等深度省电 ROM 中降低进程夜间被冻结的概率。
 */
class WakeGuardAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 刻意留空：不收集或解析任何事件数据
    }

    override fun onInterrupt() {
        // 无操作
    }
}
