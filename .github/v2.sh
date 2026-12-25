mkdir -p ekran; P=com.barslan.ankara
c() { sleep "$2"; adb exec-out screencap -p > "ekran/$1.png"; }
v() { adb shell am start -W -a android.intent.action.VIEW -d "$1" $P; }
adb install -g ankara/build/outputs/apk/debug/ankara-debug.apk
adb shell cmd location set-location-enabled true; adb emu geo fix 32.8541 39.9208
v "ankara://kart/x"; c 1-kart 20
adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml > ekran/u.xml
nokta() { python3 -c "
import re,sys;s=open('ekran/u.xml').read()
m=re.search(r'text=\"$1[^\"]*\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',s);a=list(map(int,m.groups()));print((a[0]+a[2])//2,(a[1]+a[3])//2)"; }
adb shell input tap $(nokta "Kartındaki bakiye"); sleep 2; adb shell input text 90; sleep 1
adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml > ekran/u.xml
adb shell input tap $(nokta "Kaydet"); c 2-kaydet 3
adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml > ekran/u.xml
adb shell input tap $(nokta "Biniş ekle"); c 3-binis 3
adb shell input swipe 540 1900 540 500 500; c 4-asagi 4
adb shell input swipe 540 1900 540 500 500; c 5-asagi 4
adb shell cmd uimode night yes; c 8-koyu 5; adb shell cmd uimode night no; sleep 3; adb shell input keyevent BACK; c 6-ana 15
v "ankara://kart/x"; sleep 3; adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml > ekran/u.xml
adb shell input tap $(nokta "Bakiye yükle"); c 7-yukle 12
adb shell dumpsys activity activities | grep -m2 -iE "topResumed|baskentulasim" > ekran/ust.txt
adb logcat -d | grep -E "FATAL|E AndroidRuntime" | tail -80 > ekran/log.txt
true
