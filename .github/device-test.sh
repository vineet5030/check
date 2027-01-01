set -o pipefail
adb shell mkdir -p /sdcard/Documents /data/local/tmp/shots
adb shell chmod 777 /data/local/tmp/shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.workpaylog.app.test/androidx.test.runner.AndroidJUnitRunner | tee out/device-test.txt
mkdir -p out/shots && adb pull /data/local/tmp/shots out/
adb logcat -d -t 400 '*:W' > out/logcat.txt
adb exec-out 'cat /sdcard/Documents/*/*.md' > out/note.md
# The release APK is the one that gets installed: check that it starts too.
adb uninstall com.workpaylog.app.test; adb uninstall com.workpaylog.app
adb install out/WorkPayLog.apk
adb logcat -c; adb shell am start -W -n com.workpaylog.app/.MainActivity; sleep 6
adb exec-out screencap -p > out/shots/9-release-start.png
adb shell pidof com.workpaylog.app && ! adb logcat -d | grep -q "FATAL EXCEPTION" && grep -q "^OK (" out/device-test.txt
