mkdir -p ekran; P=com.barslan.ankara
c() { sleep "$2"; adb exec-out screencap -p > "ekran/$1.png"; }
v() { adb shell am start -W -a android.intent.action.VIEW -d "$1" $P; }
adb install -g ankara/build/outputs/apk/debug/ankara-debug.apk
adb shell cmd location set-location-enabled true; adb emu geo fix 32.8541 39.9208
v "ankara://kart/x"; sleep 15
adb shell input tap 330 1362; sleep 2; adb shell input text 90; sleep 1
adb shell input tap 880 1362; c 1-kaydet 3
adb shell input tap 200 1300; c 2-binis 3
adb shell input swipe 540 1700 540 900 500; c 3-asagi 3
v "ankara://harita/x"; sleep 3; adb shell input keyevent BACK; adb shell input keyevent BACK; c 4-ana 12
adb shell am force-stop $P; v "ankara://kart/x"; c 5-yeniden 12
adb logcat -d | grep -E "FATAL|E AndroidRuntime" | tail -80 > ekran/log.txt
true
