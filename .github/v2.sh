mkdir -p ekran; P=com.barslan.ankara
c() { sleep "$2"; adb exec-out screencap -p > "ekran/$1.png"; }
v() { adb shell am start -W -a android.intent.action.VIEW -d "$1" $P; }
adb install -g ankara/build/outputs/apk/debug/ankara-debug.apk
adb shell cmd location set-location-enabled true; adb emu geo fix 32.8541 39.9208
adb shell am start -W -n $P/.MainActivity; c 1-ana 25
v "ankara://harita/x"; c 2-harita 30
v "ankara://harita/12206"; c 3-otobusler 30
v "ankara://hat/442"; c 4-hat 40
v "ankara://rota/39.8917,32.7780"; c 5-rotalar 40
adb shell input tap 540 1130; c 6-yol 35
adb shell input swipe 540 2000 540 1300 400; c 7-yol2 4
adb shell input swipe 540 2000 540 900 400; c 8-yol3 4
adb shell am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://maps.google.com/?q=39.9088,32.7836" $P; c 12-paylas 35
v "ankara://hat/M1-D"; c 9-metro 25
v "ankara://ayar/x"; c 10-ayar 6
v "ankara://durak/12206"; c 14-durak 10
v "ankara://hatlar/x"; c 11-hatlar 15
adb shell cmd uimode night yes; v "ankara://harita/x"; c 13-koyu 30
adb logcat -d | grep -E "FATAL|AndroidRuntime|Mbgl|$P" | tail -150 > ekran/log.txt
true
