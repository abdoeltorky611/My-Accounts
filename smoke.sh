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
adb logcat -d -b crash > results/crash.txt
