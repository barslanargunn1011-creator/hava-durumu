mkdir -p shots
for i in 0 1 2 3 4 5 6 7; do
  d=/data/local/tmp/cpu/cpu$i/cpufreq
  m=2000000; [ $i -ge 6 ] && m=2050000
  adb shell "mkdir -p $d; echo 500000 > $d/cpuinfo_min_freq; echo $m > $d/cpuinfo_max_freq; echo $((600000 + i*200000)) > $d/scaling_cur_freq"
done
adb shell chmod -R 755 /data/local/tmp/cpu
adb shell cmd uimode night yes
adb install -r sistem/build/outputs/apk/debug/sistem-debug.apk
adb logcat -c
s() { adb exec-out screencap -p > shots/$1.png; }
git show HEAD:.github/tap.py > /tmp/tap.py
adb shell am start -W -n com.barslan.sistem/.MainActivity; sleep 12; s 01
adb shell input swipe 500 1700 500 500 800; sleep 2; s 02
adb shell input swipe 500 1700 500 500 800; sleep 2; s 03
adb shell input swipe 500 500 500 2500 200; adb shell input swipe 500 500 500 2500 200; sleep 2
n=10
for t in "Donanım" "Sistem" "Ağ" "Kamera ve ses" "Medya" "Güvenlik" "Rapor"; do
  python3 /tmp/tap.py "$t"; sleep 2; s $n; adb shell input swipe 500 1700 500 700 600; sleep 1; s ${n}b
  adb shell input swipe 500 500 500 2500 200; adb shell input swipe 500 500 500 2500 200; sleep 1; n=$((n+1))
done
adb shell cmd uimode night no; sleep 3; python3 /tmp/tap.py Canlı; sleep 3; s 30
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
