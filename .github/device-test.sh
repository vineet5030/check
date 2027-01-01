set -o pipefail
P=com.workpaylog.app
run() { adb shell pm clear $P; adb shell am instrument -w -e class $P.$1 $P.test/androidx.test.runner.AndroidJUnitRunner | tee -a out/device-test.txt; }
adb shell mkdir -p /sdcard/Documents /data/local/tmp/shots
adb shell chmod 777 /data/local/tmp/shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
run FullFlowTest
adb exec-out 'cat /sdcard/Documents/*/*.md' > out/note.md
run UpgradeTest
# With a phone PIN set, the app must stay shut until the PIN is entered.
adb shell am force-stop $P
adb shell locksettings set-pin 2580
adb shell am start -W -n $P/.MainActivity; sleep 4
adb exec-out screencap -p > out/lock-asks.png
adb shell input keyevent BACK; sleep 2
adb exec-out screencap -p > out/lock-shut.png
adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml > out/locked.xml
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 4
adb shell input text 2580; adb shell input keyevent ENTER; sleep 4
adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml > out/unlocked.xml
adb exec-out screencap -p > out/lock-open.png
adb shell locksettings clear --old 2580
mkdir -p out/shots && adb pull /data/local/tmp/shots out/; mv out/lock-*.png out/shots/
adb logcat -d -t 400 '*:W' > out/logcat.txt
if grep -q "10h" out/locked.xml; then echo "LOCK: shows records while locked"; L=1; elif grep -q "10h" out/unlocked.xml; then echo "LOCK: ok"; L=0; else echo "LOCK: did not open with the PIN"; L=1; fi | tee -a out/device-test.txt
# The release APK is the one that gets installed: check that it starts too.
adb uninstall $P.test; adb uninstall $P
adb install out/WorkPayLog.apk
adb logcat -c; adb shell am start -W -n $P/.MainActivity; sleep 6
adb exec-out screencap -p > out/shots/release-start.png
adb shell pidof $P && ! adb logcat -d | grep -q "FATAL EXCEPTION" && [ "$(grep -c '^OK (1 test)' out/device-test.txt)" = 2 ] && grep -q "LOCK: ok" out/device-test.txt
