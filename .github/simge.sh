mkdir -p ekran; P=com.barslan.ankara
c() { sleep "$2"; adb exec-out screencap -p > "ekran/$1.png"; }
adb install -g ankara/build/outputs/apk/debug/ankara-debug.apk
adb shell input keyevent HOME; sleep 2; adb shell input swipe 540 1900 540 500 300; c 1-cekmece 4
adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $P | tee ekran/log.txt
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1; sleep 7
adb shell input tap 880 2130; c 2-favori 5
adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml > ekran/u.xml
XY=$(python3 -c "
import re;s=open('ekran/u.xml').read()
m=re.search(r'text=\"Kart\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',s);a=list(map(int,m.groups()));print((a[0]+a[2])//2,a[1]-90)")
adb shell input tap $XY; c 3-secildi 2
sleep 12; adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $P | tee -a ekran/log.txt
adb shell input keyevent HOME; sleep 2; adb shell input swipe 540 1900 540 500 300; c 4-cekmece 4
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 | tee -a ekran/log.txt; c 5-acilis 6
true
