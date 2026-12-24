mkdir -p results
timeout 120 adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell am start -W -n com.abdo.myaccounts/.MainActivity
sleep 30
adb exec-out screencap -p > results/1-home.png
adb shell input tap 540 800
sleep 8
adb exec-out screencap -p > results/2-section.png
adb shell input swipe 540 1600 540 900 300
sleep 4
adb exec-out screencap -p > results/3-scrolled.png
adb shell input keyevent 4; sleep 5
adb exec-out screencap -p > results/4-back-home.png
adb shell input tap 540 800; sleep 6
adb exec-out screencap -p > results/5-again.png
echo "pid: $(adb shell pidof com.abdo.myaccounts)" > results/top.txt
adb logcat -d -b crash > results/crash.txt
adb logcat -d | grep -i -E "myaccounts|chromium|drawing cache|too large|tile memory|FATAL|Fatal signal" | tail -150 > results/log.txt
