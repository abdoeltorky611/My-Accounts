#!/usr/bin/env bash
# Runs the instrumented tests, then launches the minified release APK as a smoke test.
set -u
mkdir -p results/shots
PKG=com.abdo.myaccounts.app
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee results/instrument.txt
for f in $(adb shell run-as $PKG ls files/shots 2>/dev/null | tr -d '\r'); do
  adb exec-out run-as $PKG cat files/shots/$f > results/shots/$f
done
adb uninstall $PKG.test
adb uninstall $PKG
adb install app/build/outputs/apk/release/app-release.apk || exit 1
adb logcat -c
adb shell am start -W -n $PKG/com.abdo.myaccounts.MainActivity
sleep 6
adb exec-out screencap -p > results/shots/release-launch.png
adb logcat -d -b crash > results/crash.txt
if ! grep -q "^OK (" results/instrument.txt; then echo "TESTS FAILED"; exit 1; fi
if grep -q "FATAL EXCEPTION" results/crash.txt; then echo "RELEASE CRASHED"; cat results/crash.txt; exit 1; fi
