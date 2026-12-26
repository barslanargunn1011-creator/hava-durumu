P=com.barslan.ada; mkdir -p sonuc
s(){ adb exec-out screencap -p > sonuc/$1.png; }
h(){ adb shell input keyevent HOME; }
d(){ adb shell am start -W -n $P/.MainActivity --es dene $1 >/dev/null; sleep 2; h; sleep 3; }
adb install -r ada/build/outputs/apk/debug/ada-debug.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell cmd overlay enable com.android.internal.display.cutout.emulation.tall
sleep 15; h; sleep 5
adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 5; h; sleep 5; adb logcat -c
d hap; s hap
adb shell input swipe 540 160 540 420 150; sleep 2; s muzik
adb shell input tap 540 620; sleep 1; s durdu
adb shell input swipe 540 330 540 160 150; sleep 2; s toplandi; adb shell input tap 540 160; sleep 2; s dokun; sleep 26; s bos
d arama; s arama; sleep 26
adb shell cmd notification allow_listener $P/$P.IslandListener; sleep 12
adb shell "cmd notification post -S bigtext -t 'Ayse' t1 'Aksam 8de sahilde bulusuyoruz, gec kalma'"; sleep 2; s bildirim
sleep 9; s bos2
adb logcat -d | grep -E "AndroidRuntime|FATAL|at com.barslan" | tail -60 > sonuc/log.txt
