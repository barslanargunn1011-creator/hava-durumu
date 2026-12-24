set -x
adb install -r -g dosya/build/outputs/apk/debug/dosya-debug.apk
adb install -r -g dosya/build/outputs/apk/androidTest/debug/dosya-debug-androidTest.apk
adb shell appops set --uid com.barslan.dosyalar MANAGE_EXTERNAL_STORAGE allow
adb push ornek.mp4 /sdcard/Download/ornek.mp4
mkdir -p shots; adb logcat -c
adb shell am instrument -w com.barslan.dosyalar.test/androidx.test.runner.AndroidJUnitRunner | tee sonuc.txt
adb shell am start -W -n com.barslan.dosyalar/.MainActivity; sleep 8
python3 .github/dokun.py cek:ana kay cek:ana2 "Akıllı koleksiyonlar" cek:koleksiyon Faturalar cek:fatura geri geri Araçlar cek:araclar "PDF böl" cek:sec geri geri "Sohbet temizliği" "Tüm zamanlar" cek:sohbet geri "Kilitli kasa" cek:kasa
adb logcat -d -b crash > shots/crash.txt; adb logcat -d | grep -E "AndroidRuntime|TestRunner" > shots/log.txt
grep -q "^OK" sonuc.txt
