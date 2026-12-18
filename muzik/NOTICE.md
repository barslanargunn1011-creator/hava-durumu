# Bildirim ve atıf (NOTICE)

Bu klasördeki müzik uygulaması (`muzik` modülü) **GNU General Public License v3** altındadır. Tam metin: [`LICENSE`](LICENSE).

## BitChord'dan alınan dosyalar

Aşağıdaki dosyalar [BitChord](https://github.com/kushagrasinghx/BitChord) projesinden (GPLv3, telif: kushagrasinghx ve katkıcıları) alınmış ve bu modüle uyarlanmıştır:

| Dosya | Ne işe yarar | Değişiklik |
|---|---|---|
| `src/main/java/com/barslan/muzik/ContinuousCornerShape.kt` | iOS tarzı sürekli köşeli (squircle) şekiller | Paket adı değiştirildi; BitChord'a özgü `SquirclePillShape` dalı çıkarıldı |
| `src/main/java/com/barslan/muzik/EmbeddedLyrics.kt` | Ses dosyasının içindeki gömülü sözleri okur (ID3, MP4, FLAC, Vorbis, Matroska) | Paket adı değiştirildi; `DebugLog` yerine `android.util.Log`; söz satırı tipi bu modülün `LyricLine` sınıfına uyarlandı; arka plan vokali ayrıştırma ve çevrimiçi LRCLIB istemcisi çıkarıldı |
| `src/main/java/com/barslan/muzik/IosOverscroll.kt` | iOS tarzı yaylanan kaydırma efekti | Paket adı değiştirildi; deneysel Foundation API'si için `OptIn` eklendi |

## Üst kaynaklar

`IosOverscroll.kt` dosyası, BitChord'a da kaynak olan [Convx](https://github.com/cosmictaserdev-creator/Convx) projesinin GPL-3.0 kodundan uyarlanmıştır. Bu atıf dosyanın başında da yer alır.

Bu dosyalar değiştirilmiştir ve her birinin başında da bu bilgi yer alır. Değişiklikleri ve orijinal dosyaları karşılaştırmak için BitChord deposuna bakabilirsiniz.

## Kaynak kodu

Bu modülün kaynak kodu, GPLv3'ün gerektirdiği şekilde bu depoda herkese açıktır.
