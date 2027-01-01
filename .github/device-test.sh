set -o pipefail
P=com.workpaylog.app
clear() { adb shell pm clear $P; adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null || true; }
run() { adb shell am instrument -w -e class $P.$1 $P.test/androidx.test.runner.AndroidJUnitRunner | tee -a out/device-test.txt; }
screen() { adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml; }
# A frozen emulator launcher must not put its own dialog over the app.
adb shell settings put global hide_error_dialogs 1
adb shell mkdir -p /sdcard/Documents /data/local/tmp/shots
adb shell chmod 777 /data/local/tmp/shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
clear; run FullFlowTest
adb exec-out 'cat /sdcard/Documents/*/*.md' > out/note.md
clear; run UpgradeTest
# With a phone PIN set: turn the lock on, then check that it opens with the PIN and stays shut without it.
adb shell locksettings set-pin 2580
run LockTest
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 5
for try in 1 2 3; do
  adb shell input text 2580; adb shell input keyevent ENTER; sleep 5
  screen > out/unlocked.xml
  # Back at the app's own login page: press its button, as a person would.
  B=$(grep -o 'text="फिंगरप्रिंट या PIN से खोलें"[^>]*bounds="[^"]*"' out/unlocked.xml | grep -oE '[0-9]+' | tail -4 | tr '\n' ' ')
  [ -z "$B" ] && break
  echo "LOCK-TRY $try" | tee -a out/device-test.txt
  set -- $B; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 4
done
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 5
adb shell input keyevent BACK; sleep 2; adb shell input keyevent BACK; sleep 3
screen > out/locked.xml
adb exec-out screencap -p > out/lock-shut.png
adb shell locksettings clear --old 2580
mkdir -p out/shots && adb pull /data/local/tmp/shots out/; mv out/lock-*.png out/shots/
adb logcat -d -t 400 '*:W' > out/logcat.txt
if grep -q "10h" out/locked.xml; then echo "LOCK: shows records while locked"; L=1; elif grep -q "10h" out/unlocked.xml; then echo "LOCK: ok"; L=0; else echo "LOCK: did not open with the PIN"; L=1; fi | tee -a out/device-test.txt
# The release APK is the one that gets installed: check that it starts too.
adb uninstall $P.test; adb uninstall $P
adb install out/WorkPayLog.apk
adb logcat -c; adb shell am start -W -n $P/.MainActivity; sleep 6
adb exec-out screencap -p > out/shots/release-start.png
adb shell pidof $P && ! adb logcat -d | grep -q "FATAL EXCEPTION" && [ "$(grep -c '^OK (1 test)' out/device-test.txt)" = 3 ] && grep -q "LOCK: ok" out/device-test.txt
