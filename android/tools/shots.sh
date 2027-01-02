#!/bin/bash
# 시험용: 에뮬레이터에 앱을 깔고 화면을 찍어 shots/ 에 모아요 (android-shots.yml 이 써요)
P=io.github.jejubadang28.mybasewidget
APK=android/app/build/outputs/apk/release/app-release.apk
mkdir -p shots
adb install -r "$APK"
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
adb logcat -c
shot() { sleep "${2:-4}"; echo "shot $1"; timeout 30 adb exec-out screencap -p > "shots/$1.png" || echo "screencap timeout $1"; }
down() { adb shell input swipe 540 1700 540 500 400; }
# 화면에서 글자로 단추를 찾아 눌러요 (보기: tap "Add to home screen|Add|추가"). 둘째 값을 주면 그만큼(ms) 꾹 눌러요
tap() {
  rm -f /tmp/ui.xml
  for _ in 1 2 3; do
    adb shell rm -f /sdcard/ui.xml
    timeout 25 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 && break
    sleep 1
  done
  [ -f /tmp/ui.xml ] || { echo "dump failed $1"; return; }
  python3 - "$1" "${2:-0}" <<'PY'
import re, sys, subprocess, html
pat = re.compile(sys.argv[1], re.I)
hold = int(sys.argv[2])
xml = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', xml):
    n = m.group(0)
    t = re.search(r' text="([^"]*)"', n); d = re.search(r'content-desc="([^"]*)"', n)
    label = (t.group(1) if t else '') or (d.group(1) if d else '')
    label = html.unescape(label).replace('\u2060', '')   # 앱 글자의 '붙여 쓰기' 표시는 빼고 견줘요
    if label and pat.fullmatch(label.strip()):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        x = (int(b.group(1)) + int(b.group(3))) // 2; y = (int(b.group(2)) + int(b.group(4))) // 2
        print('tap', label, x, y)
        if hold: subprocess.call(['adb', 'shell', 'input', 'swipe', str(x), str(y), str(x), str(y), str(hold)])
        else: subprocess.call(['adb', 'shell', 'input', 'tap', str(x), str(y)])
        break
else:
    print('not found', sys.argv[1])
PY
}
timeout 30 adb shell am start -W -n $P/.ExtrasActivity; shot 01-extras 6
down; shot 02-extras-down
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/alarm" -n $P/.ExtrasActivity; shot 03-alarms
adb shell input keyevent KEYCODE_BACK
timeout 30 adb shell am start -W -n $P/.ExtrasActivity --ei tab 2; shot 04-log
adb shell input keyevent KEYCODE_BACK
timeout 30 adb shell am start -W -n $P/.SettingsActivity; shot 05-settings 6
down; shot 06-settings-down
adb shell input keyevent KEYCODE_BACK
# 위젯을 홈 화면에 놓아 봐요
adb shell input keyevent KEYCODE_HOME; sleep 2
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/pin" -n $P/.ExtrasActivity; sleep 4
shot 07-pin-dialog 1
tap "Add to home screen|Add|추가|홈 화면에 추가"; sleep 5
shot 08-after-pin 1
tap "저장하고 위젯에 적용"; sleep 3
adb shell input keyevent KEYCODE_HOME; shot 09-home-widget 5
adb shell cmd uimode night yes; shot 10-home-widget-night 6
adb shell cmd uimode night no; sleep 3
# 앱처럼 쓰는 위젯: 시험용 가짜 연결(받아 오기는 실패해요)로 칸을 띄우고 메모를 써 봐요
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d "'mybasewidget://connect?u=https://script.google.com/macros/s/AKfyShotsTest/exec&k=shots-test-only-key'" -n $P/.ExtrasActivity; sleep 4
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/pin-tab" -n $P/.ExtrasActivity; sleep 4
shot 12-tab-pin-dialog 1
tap "Add to home screen|Add|추가|홈 화면에 추가"; sleep 5
adb shell input keyevent KEYCODE_HOME; shot 13-tab-home 5
tap "새 메모"; sleep 3; adb shell input text "Buy%smilk%sand%seggs"; shot 14-memo-add 2
tap "저장"; sleep 2
tap "새 메모"; sleep 3; adb shell input text "Call%sgrandma%sat%s7"; tap "저장"; sleep 3
shot 15-tab-memos 2
tap "Buy milk and eggs"; shot 16-memo-checked 3
tap "Call grandma at 7 고치기"; shot 17-memo-edit 4
tap "꾹 눌러 지우기" 300; shot 18-memo-hold-short 1
tap "꾹 눌러 지우기" 1200; shot 19-memo-deleted 3
tap "일정"; shot 20-tab-sched 3
tap "캘린더"; shot 21-tab-cal 3
tap "다음 달"; shot 22-tab-cal-next 3
# 일정 탭 하루 보기: 시험용 보기 일정(지금 시각 둘레)을 넣고, 캘린더에서 오늘을 누르면 일정 탭으로 가요
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/shots-events" -n $P/.ExtrasActivity; sleep 3
adb shell input keyevent KEYCODE_HOME; sleep 3
tap "지난달"; sleep 3
tap "[0-9]+월 [0-9]+일, 일정 [0-9]+개"; shot 22a-sched-day 4
adb shell cmd uimode night yes; shot 22b-sched-day-night 6
adb shell cmd uimode night no; sleep 3
tap "다음 날"; shot 22c-sched-next-day 3
tap "전날"; sleep 2
tap "메모"; sleep 2
adb shell cmd uimode night yes; shot 23-tab-night 6
adb shell cmd uimode night no; sleep 3
# 알람: 학습 계획 알람을 넣고, 시각마다 따로 예약됐는지 봐요(기상 8 + 다이어리 1 + 주말 1)
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d "mybasewidget://extras/alarm" -n $P/.ExtrasActivity; sleep 3
shot 24-alarm-list 1
for _ in 1 2 3; do adb shell input swipe 540 1900 540 700 300; sleep 1; done
tap "넣기|다시 넣기"; sleep 3
for _ in 1 2 3 4; do adb shell input swipe 540 700 540 1900 300; sleep 1; done
shot 25-alarm-preset 1
adb shell dumpsys alarm > /tmp/alarm.txt 2>/dev/null || true
{ echo "ALARM_FIRE 예약 수: $(grep -c 'ALARM_FIRE' /tmp/alarm.txt)"; grep -B3 -A4 'ALARM_FIRE' /tmp/alarm.txt | head -120; } > shots/alarms.txt || true
timeout 40 adb shell am start -W -n $P/.MainActivity; shot 11-launch 10
adb shell dumpsys package $P | grep -iE "DelegationService|NotificationPermission" > shots/services.txt || true
adb logcat -d -s AndroidRuntime:E > shots/crash.txt || true
adb logcat -d | grep -iE "RemoteViews|AppWidget|mybasewidget|ListView|RemoteCollection" | tail -200 > shots/log.txt || true
ls -la shots
