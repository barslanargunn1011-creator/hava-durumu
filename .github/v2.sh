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
adb shell am start -W -n $P/.MainActivity; adb emu geo fix 32.8541 39.9208; c 1-ana 30
v "ankara://widget/x"; c 2-galeri 25
adb shell input swipe 540 1900 540 500 400; c 3-galeri 4
adb shell input swipe 540 1900 540 300 400; c 4-galeri 4
adb shell input swipe 540 1900 540 300 400; c 5-galeri 4
v "ankara://ana/x"; v "ankara://widget/x"; sleep 6; t "4×2 ekle"; sleep 4; c 6-ekle 1; t "Add to home"; sleep 3; c 7-sec 2; t "Kızılay"; sleep 8; adb shell input keyevent HOME; c 8-ev 8
v "ankara://widget/x"; sleep 4; t "2×2 ekle"; sleep 4; t "Add to home"; sleep 3; t "Kurtulu"; sleep 5; adb shell input keyevent HOME; c 9-ev 12
v "ankara://hatlar/x"; sleep 10; adb shell input swipe 540 1100 540 400 300; c 10-hatlar 3
v "ankara://hat/413"; sleep 30; adb shell input swipe 540 1700 540 300 400; c 11-hat 4
adb shell input swipe 540 1700 540 600 400; c 12-hat 4
v "ankara://harita/x"; sleep 20; adb shell input swipe 900 1950 200 1950 250; c 13-harita 15
v "ankara://duyuru/x"; sleep 8; t "Devam" 1; c 16-duyuru 6
v "ankara://yer/ev"; sleep 35; t "En hızlı"; c 14-yol 20
adb shell input swipe 540 1900 540 500 400; adb shell input swipe 540 1900 540 300 400; c 15-yol 4
adb logcat -d | grep -E "FATAL|E AndroidRuntime|DUYURU" | tail -80 > ekran/log.txt
true
