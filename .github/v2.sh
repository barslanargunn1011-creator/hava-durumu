mkdir -p ekran; P=com.barslan.ankara
c() { sleep "$2"; adb exec-out screencap -p > "ekran/$1.png"; }
v() { adb shell am start -W -a android.intent.action.VIEW -d "$1" $P; }
adb install -g ankara/build/outputs/apk/debug/ankara-debug.apk
adb shell cmd location set-location-enabled true; adb emu geo fix 32.8541 39.9208
adb shell am start -W -n $P/.MainActivity; adb emu geo fix 32.8541 39.9208; c 1-ana 40
adb shell input swipe 540 1900 540 700 400; c 2-ana 4
v "ankara://hatlar/x"; c 3-hatlar 14
adb shell input tap 540 1500; c 4-hat 22
adb shell input swipe 540 1700 540 500 400; c 5-hat 5
v "ankara://hat/413"; c 6-hat 35
adb shell input swipe 540 1700 540 300 400; sleep 2; adb shell input swipe 540 1700 540 500 400; c 7-hat 5
v "ankara://harita/x"; c 8-harita 25
adb shell input swipe 900 1950 200 1950 250; c 9-harita 15
v "ankara://duyuru/x"; c 10-duyuru 15
adb shell input tap 540 900; c 11-duyuru 3
v "ankara://rota/39.9550,32.8100(Deneme)"; sleep 40; adb shell input tap 540 1150; c 12-yol 25
adb shell input swipe 540 1900 540 500 400; c 13-yol 4
adb shell input swipe 540 1900 540 300 400; c 14-yol 4
v "ankara://duyuru/x"; adb shell cmd uimode night yes; c 15-koyu 8; v "ankara://hatlar/x"; c 16-koyu 10
adb logcat -d | grep -E "FATAL|E AndroidRuntime|DUYURU" | tail -80 > ekran/log.txt
true
