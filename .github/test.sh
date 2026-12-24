set -x
adb install -r -g dosya/build/outputs/apk/debug/dosya-debug.apk
adb install -r -g dosya/build/outputs/apk/androidTest/debug/dosya-debug-androidTest.apk
adb shell appops set --uid com.barslan.dosyalar MANAGE_EXTERNAL_STORAGE allow
adb push ornek.mp4 /sdcard/Download/ornek.mp4
mkdir -p shots; adb logcat -c
adb shell am instrument -w com.barslan.dosyalar.test/androidx.test.runner.AndroidJUnitRunner | tee sonuc.txt
adb shell am start -W -n com.barslan.dosyalar/.MainActivity; sleep 8
python3 .github/dokun.py cek:ana kay cek:ana2 "Akıllı koleksiyonlar" cek:koleksiyon Faturalar cek:fatura geri geri kay Araçlar cek:araclar "PDF böl" cek:sec geri geri kay "Sohbet temizliği" "Tüm zamanlar" cek:sohbet geri kay "Kilitli kasa" cek:kasa
adb logcat -d -b crash > shots/crash.txt; adb logcat -d | grep -E "AndroidRuntime|TestRunner" > shots/log.txt
ls -l dosya/build/outputs/apk/debug/*.apk; sed "s/^/COKME /" shots/crash.txt | head -30
set +x; for f in shots/*.png; do convert $f -resize 360x -quality 60 /tmp/x.jpg; echo "RESIM $(basename $f .png) $(base64 -w0 /tmp/x.jpg)"; done
grep -q "^OK" sonuc.txt
