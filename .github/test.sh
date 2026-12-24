adb install -r -g dosya/build/outputs/apk/debug/dosya-debug.apk
adb shell appops set --uid com.barslan.dosyalar MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p /sdcard/Deneme/Klasor1 "/sdcard/Deneme/Uzun\ adli\ bir\ klasor\ ornegi" /sdcard/Deneme/Belgeler
for i in 1 2 3 4; do convert -size 900x600 plasma:fractal p$i.jpg; adb push p$i.jpg /sdcard/Deneme/foto$i.jpg; done
adb push ornek.mp4 /sdcard/Deneme/ornek.mp4; adb push .github/test.sh /sdcard/Deneme/notlar.txt; adb push p1.jpg /sdcard/Deneme/cok_uzun_adli_bir_belge_dosyasi_2026.pdf
mkdir -p shots; adb shell am start -W -n com.barslan.dosyalar/.MainActivity; sleep 8
python3 .github/dokun.py kay kay kay Deneme cek:1liste xy:594,141 cek:2menu Izgara cek:3izgara xy:594,141 "Büyük ızgara" cek:4buyuk xy:594,141 "Sık liste" cek:5sik xy:594,141 Izgara
adb shell input swipe 180 700 180 700 900; sleep 2
python3 .github/dokun.py cek:6uzunbas Seç cek:7secim
adb shell am force-stop com.barslan.dosyalar; adb shell am start -W -n com.barslan.dosyalar/.MainActivity; sleep 6
python3 .github/dokun.py kay kay kay cek:8kalici "Son açılanlar"
adb logcat -d -b crash | sed "s/^/COKME /" | head -30
for f in shots/*.png; do convert $f -resize 360x -quality 60 /tmp/x.jpg; echo "RESIM $(basename $f .png) $(base64 -w0 /tmp/x.jpg)"; done
