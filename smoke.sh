mkdir -p results
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell am start -W -n com.abdo.myaccounts/.MainActivity
sleep 25
adb exec-out screencap -p > results/1-home.png
# open the first section card, then scroll
adb shell input tap 540 800
sleep 5
adb exec-out screencap -p > results/2-section.png
for i in 1 2 3; do
  adb shell input keyevent 4; sleep 3; adb shell input tap 540 800; sleep 4
done
adb exec-out screencap -p > results/3-again.png
adb shell input keyevent 4; sleep 3
adb shell input tap 180 2225; sleep 4
adb exec-out screencap -p > results/4-settings.png
adb shell dumpsys activity activities | grep -m3 -E "ResumedActivity" > results/top.txt
echo "pid: $(adb shell pidof com.abdo.myaccounts)" >> results/top.txt
adb logcat -d -b crash > results/crash.txt
adb logcat -d | grep -i -E "myaccounts|chromium|render process|crash|FATAL|SIGSEGV|Fatal signal" | tail -150 > results/log.txt
