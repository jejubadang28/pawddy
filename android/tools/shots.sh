#!/bin/bash
# 시험용: 에뮬레이터에 앱을 깔고 화면을 찍어 shots/ 에 모아요 (android-shots.yml 이 써요)
P=io.github.jejubadang28.mybasewidget
APK=android/app/build/outputs/apk/release/app-release.apk
mkdir -p shots
adb install -r "$APK"
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "shots/$1.png"; }
down() { adb shell input swipe 540 1700 540 500 400; }
adb shell am start -W -n $P/.ExtrasActivity; shot 01-extras 6
down; shot 02-extras-down
adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/alarm" -n $P/.ExtrasActivity; shot 03-alarms
adb shell input keyevent KEYCODE_BACK
adb shell am start -W -n $P/.ExtrasActivity --ei tab 2; shot 04-log
adb shell input keyevent KEYCODE_BACK
adb shell am start -W -n $P/.SettingsActivity; shot 05-settings 6
down; shot 06-settings-down
down; shot 07-settings-down2
adb shell input keyevent KEYCODE_BACK
adb shell cmd uimode night yes; sleep 2
adb shell am start -W -n $P/.SettingsActivity; shot 08-settings-night 6
adb shell am start -W -n $P/.ExtrasActivity; shot 09-extras-night
adb shell cmd uimode night no; sleep 2
timeout 40 adb shell am start -W -n $P/.MainActivity; shot 10-launch 10
adb logcat -d -s AndroidRuntime:E > shots/crash.txt || true
ls -la shots
