mkdir -p ekran; P=com.barslan.ankara
c() { sleep "$2"; adb exec-out screencap -p > "ekran/$1.png"; }
v() { adb shell am start -W -a android.intent.action.VIEW -d "$1" $P; }
adb install -g ankara/build/outputs/apk/debug/ankara-debug.apk
adb shell cmd location set-location-enabled true
adb emu geo fix 32.8541 39.9208
adb shell am start -W -n $P/.MainActivity; c 1-rota 8
adb shell input tap 400 2130; c 2-yakin 20
v "ankara://durak/12206"; c 3-durak 12
v "ankara://durak/M1"; c 4-istasyon 12
v "ankara://hat/413"; c 5-hat 35
v "ankara://hat/M1-D"; c 6-metro 30
adb emu geo fix 32.8541 39.9208
v "geo:39.8917,32.7780"; c 7-sonuc 40
adb shell input tap 540 1000; c 8-yol 30
adb shell input tap 540 1250; c 9-takip 8
adb shell cmd statusbar expand-notifications; c 10-bildirim 4
adb shell cmd statusbar collapse; adb shell cmd uimode night yes; c 11-koyu 8
adb logcat -d | grep -E "AndroidRuntime|$P|System.err" | tail -200 > ekran/log.txt
