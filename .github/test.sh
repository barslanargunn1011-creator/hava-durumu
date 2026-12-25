mkdir -p shots
adb shell settings put global hide_error_dialogs 1
adb shell cmd uimode night yes
adb shell settings put global window_animation_scale 1
for a in hava-durumu ankara-ulasim takvim saat; do adb install -r $a.apk; done
adb install -r magaza/build/outputs/apk/debug/magaza-debug.apk
adb shell pm grant com.barslan.magaza android.permission.POST_NOTIFICATIONS
adb shell appops set com.barslan.magaza REQUEST_INSTALL_PACKAGES allow
adb logcat -c
s() { adb exec-out screencap -p > shots/$1.png; }
tap() { adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml > /tmp/u.xml
python3 - "$1" "${2:-0}" <<'P'
import re,subprocess,sys
x=open('/tmp/u.xml',encoding='utf-8').read()
m=re.findall(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(sys.argv[1]),x)
if not m: print("YOK",sys.argv[1])
else:
    b=list(map(int,m[int(sys.argv[2])])); subprocess.run(["adb","shell","input","tap",str((b[0]+b[2])//2),str((b[1]+b[3])//2)]); print("ok",sys.argv[1])
P
sleep 3; }
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null; sleep 5
aapt=$(ls $ANDROID_HOME/build-tools/*/aapt2 | tail -1); $aapt dump badging magaza/build/outputs/apk/debug/magaza-debug.apk | head -1 > shots/surum.txt
adb shell am start -W -n com.barslan.magaza/.MainActivity; sleep 12
tap Uygulamalarım; adb shell input swipe 500 1700 500 900 600; sleep 2; s 01
adb shell pm enable com.barslan.ankara/.SimgeKart; adb shell pm disable com.barslan.ankara/.SimgeOtobus; sleep 3
adb shell input keyevent 3; sleep 3; adb shell am start -W -n com.barslan.magaza/.MainActivity; sleep 5; s 02
tap Uygulamalar; tap Tümü; s 03
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
