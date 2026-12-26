mkdir -p ekran; P=com.barslan.ankara
c() { sleep "$2"; adb exec-out screencap -p > "ekran/$1.png"; }
v() { adb shell am start -W -a android.intent.action.VIEW -d "$1" $P >/dev/null; }
# metne dokun: t "yazı" [sıra]
t() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; XY=$(python3 - "$1" "${2:-0}" <<'P'
import re,sys
l=[tuple(map(int,m)) for s,*m in re.findall(r'(?:text|content-desc)="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',open('u.xml').read()) if sys.argv[1].lower() in s.lower()]
if len(l)>int(sys.argv[2]): a,b,c,d=l[int(sys.argv[2])]; print((a+c)//2,(b+d)//2)
P
); echo "dokun $1: $XY" >> ekran/adim.txt; [ -n "$XY" ] && adb shell input tap $XY; }
adb install -g ankara/build/outputs/apk/debug/ankara-debug.apk
adb shell cmd location set-location-enabled true; adb emu geo fix 32.8541 39.9208
cat > ankara.xml <<'X'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<string name="duraklar">[{"no":"12224","ad":"Kızılay"},{"no":"M1","ad":"Kızılay Metro"},{"no":"30119","ad":"Kurtuluş"}]</string>
<string name="hatlar">[{"kod":"413","ad":"413"},{"kod":"M1-D","ad":"Metro"}]</string>
<string name="ev">{"ad":"Ev","lat":39.955,"lng":32.81}</string>
<string name="sonKonum">39.9208 32.8541</string>
</map>
X
adb push ankara.xml /data/local/tmp/ankara.xml; adb shell run-as $P mkdir -p shared_prefs; adb shell "run-as $P sh -c 'cp /data/local/tmp/ankara.xml shared_prefs/ankara.xml'"
adb shell am start -W -n $P/.MainActivity; adb emu geo fix 32.8541 39.9208; sleep 25
v "ankara://widget/x"; sleep 12; t "Kurtulu"; sleep 3; t "4×2 ekle"; sleep 4; t "Add to home"; sleep 4; adb shell input keyevent HOME; c 1-ev 12
v "ankara://hat/297-7"; sleep 30; c 2-hat 1; adb shell input swipe 540 1700 540 300 400
for i in 3 4 5 6; do c $i-hat 2; adb shell input swipe 540 1900 540 500 600; done
v "ankara://yer/ev"; sleep 35; t "En hızlı"; c 7-yol 20
v "ankara://ayar/x"; c 8-ayar 5
adb root; sleep 3; adb shell settings put global auto_time 0; adb shell date $(TZ=UTC date +%m%d)1930$(date +%Y); adb shell cmd uimode night yes
v "ankara://widget/x"; c 9-gece 15; adb shell input swipe 540 1900 540 300 400; c 10-gece 3; adb shell input swipe 540 1900 540 300 400; c 11-gece 3; adb shell input swipe 540 1900 540 300 400; c 12-gece 3; adb shell input swipe 540 1900 540 300 400; c 13-gece 3
adb shell input keyevent HOME; c 14-ev 12
adb logcat -d | grep -E "FATAL|E AndroidRuntime|DUYURU" | tail -80 > ekran/log.txt
true
