mkdir -p results
pip install -q websocket-client
timeout 120 adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.abdo.myaccounts/.MainActivity
sleep 30
adb forward tcp:9222 localabstract:webview_devtools_remote_$(adb shell pidof com.abdo.myaccounts | tr -d '\r')
timeout 500 python3 ci-test.py 2>&1 | tee results/report.txt
adb logcat -d -b crash > results/crash.txt
adb logcat -d | grep -i -E "tile memory|drawing cache|Fatal signal|FATAL EXCEPTION|render process" | tail -40 > results/log.txt
