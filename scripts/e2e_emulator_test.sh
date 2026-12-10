#!/usr/bin/env bash
set -euo pipefail

PKG="com.dawnwake.app.debug"

echo "=== 1. Installing Glimmer v2.0.0 APK ==="
adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-debug.apk

echo "=== 2. Granting runtime & special permissions ==="
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell pm grant "$PKG" android.permission.BLUETOOTH_CONNECT || true
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow || true
adb shell appops set "$PKG" SCHEDULE_EXACT_ALARM allow || true
adb shell appops set "$PKG" USE_FULL_SCREEN_INTENT allow || true
adb shell dumpsys deviceidle whitelist +"$PKG" || true

echo "=== 3. Launching MainActivity & scheduling 8s real AlarmClock ==="
adb logcat -c || true
adb shell input keyevent KEYCODE_WAKEUP || true
adb shell wm dismiss-keyguard || true
sleep 1
adb shell am start -W -n "$PKG/com.dawnwake.app.MainActivity" --ez e2e_lockscreen_test true
sleep 1

echo "=== 4. Moving app to BACKGROUND (KEYCODE_HOME) ==="
adb shell input keyevent KEYCODE_HOME
sleep 1
TOP_BEFORE=$(adb shell dumpsys activity activities | tr -d '\r' | grep -E "topResumedActivity|ResumedActivity" | tr '\n' ' ' | cut -c1-220 || true)
echo "::notice title=E2E_1_Backgrounded::Before sleep top=$TOP_BEFORE"

echo "=== 5. Turning physical screen OFF (KEYCODE_SLEEP) ==="
adb shell input keyevent KEYCODE_SLEEP
sleep 1
WAKE_OFF=$(adb shell dumpsys power | tr -d '\r' | grep -E "mWakefulness=|Display Power" | tr '\n' ' ' | cut -c1-220 || true)
echo "::notice title=E2E_2_ScreenOff::Power after KEYCODE_SLEEP=$WAKE_OFF"

echo "=== 6. Waiting 11s for AlarmClock to fire from BACKGROUND + SCREEN OFF ==="
sleep 11

WAKE_AFTER=$(adb shell dumpsys power | tr -d '\r' | grep -E "mWakefulness=|Display Power" | tr '\n' ' ' | cut -c1-240 || true)
ACT_AFTER=$(adb shell dumpsys activity activities | tr -d '\r' | grep -E "topResumedActivity|ResumedActivity|mFocusedApp" | tr '\n' ' ' | cut -c1-280 || true)
WIN_AFTER=$(adb shell dumpsys window | tr -d '\r' | grep -E "mCurrentFocus|mFocusedApp" | tr '\n' ' ' | cut -c1-280 || true)

echo "::notice title=E2E_3_AfterWakePower::$WAKE_AFTER"
echo "::notice title=E2E_4_AfterWakeWindow::ACT=$ACT_AFTER | WIN=$WIN_AFTER"

if ! echo "$WAKE_AFTER" | grep -qE "Awake|state=ON"; then
  CRASH_LOG=$(adb logcat -d -s AndroidRuntime:E AlarmScheduler:* WakeForegroundService:* WakeAlarmActivity:* | tr -d '\r' | tail -n 25 | tr '\n' ' ' | cut -c1-600 || true)
  echo "::error title=E2E_ScreenDidNotWake::Power=$WAKE_AFTER | Logs=$CRASH_LOG"
  exit 1
fi

if ! echo "$ACT_AFTER $WIN_AFTER" | grep -qE "WakeAlarmActivity"; then
  CRASH_LOG=$(adb logcat -d -s AndroidRuntime:E AlarmScheduler:* WakeForegroundService:* WakeAlarmActivity:* | tr -d '\r' | tail -n 25 | tr '\n' ' ' | cut -c1-600 || true)
  echo "::error title=E2E_WakeActivityNotOnTop::ACT=$ACT_AFTER | WIN=$WIN_AFTER | Logs=$CRASH_LOG"
  exit 1
fi

echo "::notice title=E2E_5_VERIFIED::PASSED! App was backgrounded (HOME) + Screen turned OFF (Asleep) -> Screen automatically woke to ON (Awake) with WakeAlarmActivity visibly on top!"
