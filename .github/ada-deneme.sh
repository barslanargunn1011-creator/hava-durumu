P=com.barslan.ada; mkdir -p sonuc
s(){ adb exec-out screencap -p > sonuc/$1.png; }
d(){ adb shell am start -n $P/.MainActivity --es dene $1 >/dev/null; }
adb install -r ada/build/outputs/apk/debug/ada-debug.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener $P/$P.IslandListener
adb shell cmd overlay enable com.android.internal.display.cutout.emulation.tall
sleep 4; adb logcat -c
d muzik; sleep 5; s ayar; sleep 7
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 4; d hap; sleep 1
adb shell input keyevent HOME; sleep 2; s hap
adb shell input swipe 540 120 540 420 120; sleep 1; s muzik
adb shell input swipe 540 500 540 150 120; sleep 1; s toplandi; sleep 8
d arama; sleep 1; adb shell input keyevent HOME; sleep 2; s arama; sleep 9
adb shell input keyevent HOME; sleep 1
adb shell cmd notification post -S bigtext -t "Ayse" t1 "Aksam 8de sahilde bulusuyoruz"; sleep 2; s bildirim
sleep 6; s bos
adb shell dumpsys window windows | grep -A3 "$P" > sonuc/pencere.txt
adb logcat -d | grep -E "AndroidRuntime|FATAL|$P" | tail -80 > sonuc/log.txt
