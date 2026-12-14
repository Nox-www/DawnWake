# 微光 Glimmer

Android 13 及以上系统的渐亮闹钟。可以用屏幕模拟日出，也可以使用设备支持的手电筒亮度档位。

[下载最新版](https://github.com/Nox-www/DawnWake/releases/latest) · [版本说明](releases/v2.1.0.md)

## 第一次使用

1. 点击首页的小时或分钟调节时间，也可用快捷按钮前后移动 5 或 15 分钟。调节时间会开启闹钟。
2. 在「唤醒设置」选择重复日期和提前起亮时间。取消所有重复日期表示仅响一次。首页显示下一次响铃和起亮计划。
3. 在「次日守护」检查精确闹钟和锁屏通知等权限，点击「10 秒熄屏测试」后立即锁屏，观察是否出现渐亮画面。系统策略因设备而异，首次验证前建议保留备用闹钟。
4. 正式响铃按耳机连接状态决定是否播放音乐。手动试听可能使用扬声器。可单独关闭唤醒振动。

## 安装与升级

v2.1.0 起使用正式包名 `com.dawnwake.app` 和独立签名。旧 GitHub 调试包可以保留，设置不会自动迁移。请在新版重新设置权限、时间和重复日期，避免同时开启两份闹钟。

## 开发与验证

原生工程位于 `app/`，使用 Kotlin 与 Jetpack Compose。`expo-ui-demo/` 为独立概念演示。构建环境为 JDK 17、Gradle 8.10.2、Android SDK 35，Windows 建议使用纯英文工作路径。

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
gradle :app:assembleRelease
```

Debug 版在桌面显示为「微光测试」。Release 构建生成未签名 APK，发布者在本地签名，私钥不进入仓库。发布新版本时，先将签名包 `Glimmer-vX.Y.Z.apk` 单独存入 `distribution/vX.Y.Z` 分支根目录，再在源代码提交的 `releases/` 下提供同名 `.sha256` 校验文件和 `vX.Y.Z.md` 说明。版本标签触发 GitHub Actions，在单元测试、Android 14 模拟器熄屏测试和校验值比对通过后创建 Release。
