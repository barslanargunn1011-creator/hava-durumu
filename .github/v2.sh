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
sed -i 's/"kod":"413","ad":"413"/"kod":"297-7","ad":"297-7"/' ankara.xml; adb push ankara.xml /data/local/tmp/ankara.xml; adb shell "run-as $P sh -c 'cp /data/local/tmp/ankara.xml shared_prefs/ankara.xml'"
adb shell am start -W -n $P/.MainActivity; adb emu geo fix 32.8541 39.9208; sleep 25
v "ankara://widget/x"; sleep 25; adb shell input swipe 540 1900 540 300 300; adb shell input swipe 540 1900 540 300 300; c 1-w 3
for i in 2 3 4 5 6 7; do adb shell input swipe 540 1700 540 600 500; c $i-w 2; done
v "ankara://ana/x"; c 8-ana 20
adb logcat -d | grep -E "FATAL|E AndroidRuntime|DUYURU" | tail -80 > ekran/log.txt
true
