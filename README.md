# 晨曦光唤醒（DawnWake）

专为 **OPPO Find X8 Ultra（ColorOS 15 / Android 15，4 档手电筒）** 深度设计的原生 Android 光唤醒闹钟应用，界面遵循 Apple Human Interface Guidelines 的基础美学（高对比度暗室友好配色、清晰排版、语义化无障碍与克制层级）。

## 核心特性

1. **生物钟 & 物理规律光唤醒（4 档手电筒精准映射）**
   - 原生调用 Android 13+ `CameraManager.turnOnTorchWithStrengthLevel()`，自动探测硬件真实最大档位（OPPO Find X8 Ultra 自动识别为 4 档）。
   - 提供 **自然日出（Weber-Fechner 韦伯-费希纳指数曲线）**、**生物钟温和（皮质醇觉醒 S 型曲线）**、**物理等距** 三种曲线。
   - 默认在闹钟前 30 分钟启动：1 档微光持续最长（约 13 分钟），温和抑制褪黑素不惊醒；临近闹钟逐档加速至 4 档峰值。
   - 可选叠加「屏幕暖光过渡辅助」，平滑弥补手电筒 4 档阶跃感。

2. **静音级特殊闹钟**
   - **仅耳机媒体通道响铃**：强制使用 `AudioAttributes.USAGE_MEDIA`（绝不使用会强制外放的 `USAGE_ALARM`），实时监测蓝牙（A2DP/LE Audio/SCO）和有线/USB-C 耳机；未接耳机时 100% 静音；响铃中途耳机断开或脱落时毫秒级停播，绝不外放。
   - **3 米外不可闻的极微震动**：振幅上限锁死在 `60/255`（默认 `24/255 ≈ 9.4%`），采用短脉冲低占空比心跳节律，彻底消除床头柜共振嗡鸣；内置「3 米静音自测」功能。

3. **次日必响防杀与 ColorOS 引导**
   - 底层使用系统最高优先级 `AlarmManager.setAlarmClock()` + 正点兜底闹钟 + 前台服务 + `PARTIAL_WAKE_LOCK` + 开机/时间变更自动恢复。
   - 内置「次日守护中心」逐项体检并一键直达：精确闹钟、忽略电池优化、通知与锁屏全屏提醒、蓝牙路由权限、可选无障碍防冻结守护，以及 OPPO ColorOS 专属自启动与耗电管理引导。

## 如何打包安装到手机（二选一）

### 方式一：Android Studio 本地打包（推荐）
1. 安装 [Android Studio](https://developer.android.com/studio)（内置 JDK 17 与 Android SDK）。
2. 打开本文件夹 `d:\antigravity work\光唤醒app`，等待 Gradle 同步完成。
3. 使用数据线连接 OPPO Find X8 Ultra（开启开发者模式与 USB 调试），点击顶部 **Run** 直接安装，或菜单 **Build → Build Bundle(s) / APK(s) → Build APK(s)** 生成 APK 传到手机安装。

### 方式二：零本地环境 · GitHub Actions 云端自动打 APK
1. 将本文件夹推送到你的 GitHub 仓库（私有仓库也可免费使用）。
2. 打开仓库的 **Actions → Build DawnWake APK → Run workflow**。
3. 约 2 分钟后在页面底部 **Artifacts** 下载 `DawnWake-OPPO-debug-apk`，直接发到手机安装。
