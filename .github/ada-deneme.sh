P=com.barslan.ada; mkdir -p sonuc
s(){ adb exec-out screencap -p > sonuc/$1.png; }
h(){ adb shell input keyevent HOME; }
d(){ adb shell am start -W -n $P/.MainActivity --es dene $1 >/dev/null; sleep 2; h; sleep 3; }
adb install -r ada/build/outputs/apk/debug/ada-debug.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell cmd overlay enable com.android.internal.display.cutout.emulation.tall
sleep 15; h; sleep 5
adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 5; h; sleep 5; adb logcat -c
d hap; s hap
adb shell input tap 540 160; sleep 2; s muzik
adb shell log -t AdaDokunus dokun1; adb shell input tap 540 614; sleep 3; s durdu
adb shell log -t AdaDokunus dokun2; adb shell input tap 540 614; sleep 2; s devam
adb shell log -t AdaDokunus ileri; adb shell input tap 780 614; sleep 1; s ileri
adb shell log -t AdaDokunus sar; adb shell input tap 1000 482; sleep 1; s sar
for x in indirme-hap indirme sayac-hap sayac suren-hap suren; do d $x; s $x; done
adb logcat -d | grep -E "AndroidRuntime|FATAL|at com.barslan|AdaDokunus" | tail -90 > sonuc/log.txt
