#!/bin/bash
# 시험용: 에뮬레이터에 앱을 깔고 화면을 찍어 shots/ 에 모아요 (android-shots.yml 이 써요)
P=io.github.jejubadang28.mybasewidget
APK=android/app/build/outputs/apk/release/app-release.apk
mkdir -p shots
adb install -r "$APK"
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
adb logcat -c
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "shots/$1.png"; }
down() { adb shell input swipe 540 1700 540 500 400; }
# 화면에서 글자로 단추를 찾아 눌러요 (보기: tap "Add to home screen|Add|추가")
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re, sys, subprocess
pat = re.compile(sys.argv[1], re.I)
xml = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', xml):
    n = m.group(0)
    t = re.search(r' text="([^"]*)"', n); d = re.search(r'content-desc="([^"]*)"', n)
    label = (t.group(1) if t else '') or (d.group(1) if d else '')
    if label and pat.fullmatch(label.strip()):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        x = (int(b.group(1)) + int(b.group(3))) // 2; y = (int(b.group(2)) + int(b.group(4))) // 2
        print('tap', label, x, y); subprocess.call(['adb', 'shell', 'input', 'tap', str(x), str(y)]); break
else:
    print('not found', sys.argv[1])
PY
}
adb shell am start -W -n $P/.ExtrasActivity; shot 01-extras 6
down; shot 02-extras-down
adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/alarm" -n $P/.ExtrasActivity; shot 03-alarms
adb shell input keyevent KEYCODE_BACK
adb shell am start -W -n $P/.ExtrasActivity --ei tab 2; shot 04-log
adb shell input keyevent KEYCODE_BACK
adb shell am start -W -n $P/.SettingsActivity; shot 05-settings 6
down; shot 06-settings-down
adb shell input keyevent KEYCODE_BACK
# 위젯을 홈 화면에 놓아 봐요
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/pin" -n $P/.ExtrasActivity; sleep 4
shot 07-pin-dialog 1
tap "Add to home screen|Add|추가|홈 화면에 추가"; sleep 5
shot 08-after-pin 1
tap "저장하고 위젯에 적용"; sleep 3
adb shell input keyevent KEYCODE_HOME; shot 09-home-widget 5
adb shell cmd uimode night yes; shot 10-home-widget-night 6
adb shell cmd uimode night no; sleep 3
timeout 40 adb shell am start -W -n $P/.MainActivity; shot 11-launch 10
adb logcat -d -s AndroidRuntime:E > shots/crash.txt || true
adb logcat -d | grep -iE "RemoteViews|AppWidget|mybasewidget|ListView|RemoteCollection" | tail -200 > shots/log.txt || true
ls -la shots
