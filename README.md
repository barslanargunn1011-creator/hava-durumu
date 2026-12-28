# Hava Durumu

Türkiye için ücretsiz, reklamsız Android hava durumu uygulaması.
Veri: [Open-Meteo](https://open-meteo.com/) (CC BY 4.0).

APK: Releases bölümünden indir.

Aynı depoda reklamsız **Galeri** (`galeri/`) ve **Dosyalar** (`dosya/`) uygulamaları da var.

**Prizma Home** (`tv/`, eski adları BuGök ve TV Başlatıcı): Android TV için sade, reklamsız ana ekran. HyperOS 4 "Soft Light Glass" tarzı; saat/tarih/Wi-Fi hızı, tam adresli hava durumu, bildirimler, profil paneli, 12+12 seçilebilir uygulama, izlemeye devam et, kendi ayarlar ekranı. "İzlemeye devam et" kaydının bir kısmı MIT lisanslı açık kaynak koddan uyarlanmıştır (© Yiğit Can Polat); lisans metni `tv/THIRD_PARTY_LICENSE.txt` dosyasında.

**Kulaklık** (`kulaklik/`): Bluetooth kulaklık bağlanınca iOS tarzı animasyonlu pil penceresi. AirPods/Beats (BLE) ve Huawei FreeBuds (SPP, protokol [OpenFreebuds](https://github.com/melianmiko/OpenFreebuds) çalışmasından) için sol/sağ/kutu pili.

**Ödemeler** (`abonelik/`): Reklamsız abonelik ve fatura takibi. Aylık/yıllık toplam, bütçe, ay ay ödeme kontrolü (ödendi işaretleme, geciken ödemeler), aile üyeleri, ücretsiz deneme takibi, iptal sayfası bağlantısı, kategori/kişi dağılımı, ödeme hatırlatma bildirimleri ("Ödendi" düğmeli), döviz (USD/EUR/GBP), ana ekran aracı ve JSON yedek. Veriler yalnızca telefonda.

**Spam Engel** (`spamengel/`): Junkman benzeri reklamsız spam SMS engelleyici, tamamen cihaz içinde çalışır. Akıllı Filtre (Normal / Spam / İşlem / Promosyon), Proaktif Filtre (bahis, casino, sahte kargo/e-Devlet), İzinli / Engelli / İşlem / Promosyon kural listeleri (gönderen veya içerik, regex), zaman çizelgesi, "Saldırı Altındayım" modu, yapılandırma testi, engellenenler kaydı ve JSON yedek. Mesajlar varsayılan SMS uygulamasıysa spam doğrudan Spam klasörüne düşer; başka SMS uygulamasında (Xiaomi/Google/Samsung) bildirim erişimiyle spam bildirimleri kaldırılır.

**TV Kumandası** (`kumanda/`): Android TV / Google TV kumandası. TV'ye uygulama kurmak gerekmez; TV'lerde hazır gelen Android TV Remote v2 servisini kullanır (protokol [androidtvremote2](https://github.com/tronikos/androidtvremote2) çalışmasından). Yön halkası, dokunmatik alan, klavye, rakamlar, uygulama açma, telefonun ses tuşlarıyla TV sesi.

**Duvar Kâğıdı** (`duvar/`): Telefonda çizilen duvar kâğıtları, Wikimedia Commons seçkin fotoğrafları, favoriler ve kendiliğinden değişim.

**Telefona gönder** (`dosya/` içinde): Aynı Wi-Fi'daki telefonlar arasında dosya, fotoğraf ve uygulama gönderme (alıcı onaylı). QR kodla iPhone ve bilgisayar tarayıcısından gönderip alma; ortak ağ yoksa geçici erişim noktası.

**Şifreler** (`sifre/`): Google Şifre Yöneticisi yerine çevrimdışı şifre kasası. İnternet izni yoktur. AES-256-GCM, ana şifre (PBKDF2-HMAC-SHA256, 600.000 tur) ve parmak izi; Google/Chrome/Firefox/Bitwarden CSV içe aktarma, Android otomatik doldurma ve kaydetme, iki adımlı giriş kodları (TOTP, `Otp.kt`; Google Authenticator aktarma karesi okunur), şifre üretici, tekrar/zayıflık kontrolü, şifreli yedek.

**Ankara Ulaşım** (`ankara/`): Ankara için toplu taşıma. Otobüs, metro, Ankaray ve Başkentray ile doğrudan ya da tek aktarmalı yol tarifi, 3B haritada canlı otobüsler, dakika çizgisi, Hatlar, favoriler, adım adım yürüyüş, ücret ve aylık yol parası hesabı, kilit ekranında yolculuk takibi ve son sefer hatırlatması, EGO duyuruları ve 13 ana ekran widget'ı (`Widgetlar.kt`, `WidgetCiz.kt`). EGO'nun resmî uygulaması değildir; veri EGO'nun belgelenmemiş mobil servisinden gelir ve habersiz değişebilir. Ücret tarifesi `Ucret.kt` içindedir, zamda oradan güncellenir. Servis notları, yolculuk arama yöntemi ve istasyon verisi [egomac](https://github.com/byigitt/egomac) çalışmasından (MIT, `ankara/THIRD_PARTY_LICENSE.txt`). Harita: MapLibre (BSD-2) ve OpenFreeMap © OpenMapTiles, veri © OpenStreetMap katkıcıları (ODbL). Yürüyüş tarifi: FOSSGIS OSRM sunucusu.

**Mesailerim** (`mesai/`): Reklamsız mesai takibi. Takvimden mesai, izin, vardiya ve gider girişi, sayaç, yıllık izin bakiyesi, PDF/Excel (CSV) rapor, akşam hatırlatması, ana ekran aracı; brüt-net, kıdem/ihbar, işsizlik, rapor parası, kısa çalışma ve zam hesapları. İnternet izni yoktur. Yıllık katsayılar `Bordro.kt`, dinî bayramlar `Model.kt` içindedir.

**Araç Takip** (`arac/`): Benzin, LPG ve mazot için litre/km hesabı, fişten okuma, bakım, muayene, sigorta ve MTV hatırlatması, masraflar, yol hesabı, park yeri, belgeler, birden fazla araç ve PDF bakım geçmişi. Hesaplar `Hesap.kt` içindedir. MTV istenirse Ödemeler'e eklenir.

**Ev Masrafları** (`ev/`): Evin ortak bütçesi ve harcamaları. İki telefon 12 haneli aile koduyla eşleşir; aynı Wi-Fi'da ya da kilitli dosyayla birleşir (`Esitle.kt`, AES-GCM), sunucu yoktur. Fişten okuma, her ay tekrarlanan giderler, Ödemeler'den fatura alma.

**Okey** (`okey/`): Reklamsız 101 ve normal okey, telefon için. Bilgisayara karşı ya da aynı Wi-Fi'da (`Ag.kt`, sunucu yok). Kurallar `Oyun.kt`, en iyi dizilim `Tas.kt`, bilgisayar oyuncu `Bot.kt` içindedir; bu üçü Android'e bağlı değildir.

**Market Fiyatları** (`market/`): Zincir marketlerin fiyat karşılaştırması, takip ve sepet. Veri marketfiyati.org.tr'nin (TÜBİTAK BİLGEM) belgelenmemiş herkese açık servisinden gelir, habersiz değişebilir (`Depo.kt`, `Servis`). Şube listesi boş gönderilirse servis konumu yok sayar.

**Video Düzenleyici** (`kurgu/`): Fotoğraf ve video birleştirme; kesme, hız, müzik, yazı, çıkartma, filtre, geçiş. Önizleme ExoPlayer ve Compose ile (`Oynat.kt`, `EditorEkrani.kt`), kayıt Media3 Transformer ile (`Kayit.kt`). Yer, renk ve geçiş hesapları `Model.kt` içinde ortaktır; ikisi aynı görünsün diye oradan değiştir.

**Maçlar** (`maclar/`): Canlı skor, maç ayrıntısı, ligler, takımlar, oyuncular. Veri beinsports.com.tr'nin belgelenmemiş sayfa ve adreslerinden gelir, habersiz değişebilir (`Depo.kt`, ayrıştırma `Model.kt`). Favori takımın maçında `Planci` saat kurar, `CanliServis` skoru izleyip bildirir (`Bildirim.kt`). Takım logosu ve oyuncu fotoğrafları depoya konmaz, telefonda siteden açılır.

**Harfiyen** (`harfiyen/`): Reklamsız Türkçe kelime oyunu: günün kelimesi, harf çemberi, serbest oyun ve aynı Wi-Fi'da yarış (`Yaris.kt`, sunucu yok). Gizli kelimeler elle seçilir (`uret/kelimeler.txt`); `uret/uret.py` kelime dosyalarını ve çember bölümlerini üretir. Yeni kelime eklenince günün kelimesinin sırası değişir.

**Şarj Ekranı** (`sarj/`): Şarja takınca açılan tam ekran halka, yüzde ve kalan süre; yatayda büyük saat. Şarjı dinlemek için sessiz bir servis açık kalır (`SarjServis.kt`).


**Tarayıcı** (`tarayici/`): Android WebView tabanlı telefon tarayıcısı. Reklam, izleyici ve sosyal medya engeli (`Koruma.kt`), çerez pencerelerini reddeden betik (`assets/cerez.js`), HTTPS yükseltme, ayrı profilli gizli sekme, okuma modu, ana sayfada bilgi kartları (`Evim.kt`, `Sayfalar.kt`; kaynaklar `Bilgi.kt`: Open-Meteo, Aladhan, TFF, TRT Haber, AFAD, Resmî Gazete, Truncgil, TDK), anlık yanıtlar (`Anlik.kt`), Tor (Orbot) ya da kendi sunucun üzerinden bağlantı. Engel listeleri: StevenBlack hosts (MIT), sıkı modda HaGeZi (GPL-3.0); ikisi de telefonda indirilir.

**Yedekle** (`yedek/`): Uygulama verilerinin parolalı yedeği ve yeni telefona taşıma (`Tasima.kt`: aynı Wi-Fi'da doğrudan, AES-256-GCM, sunucu yok). Android Keystore ile kilitlenen veriler (e-posta şifreleri, kart numaraları) telefona özeldir, taşınmaz.

**E-posta** (`eposta/`): Gmail, Yahoo, iCloud, Yandex ve diğer IMAP hesapları için reklamsız e-posta. Doğrudan IMAP/SMTP (TLS) ile bağlanır, arada sunucu yoktur; uygulama şifresi Android Keystore ile kilitlenir. İleti içinde JavaScript kapalı, uzak resimler izinle açılır. Yeni posta IMAP IDLE ile anında (`Dinle.kt`), yedek olarak 15 dakikada bir (`Kontrol.kt`) denetlenir. Geri alma ve zamanlı gönderme `Giden.kt` içindedir.

**Prizma TV** (`iptv/`): Telefon ve Android TV için tek APK'lı IPTV oynatıcı. Kanal içermez; kullanıcının kendi M3U ya da Xtream listesini oynatır. Yayın akışı (`Epg.kt`), geriye dönük izleme, kayıt ve indirme (`Indir.kt`), cihazda altyazı çevirisi (ML Kit, `Motor.kt`), çoklu ekran, profiller. Telefon ve TV aynı Wi-Fi'da eşleştirme koduyla şifreli eşitlenir (`Takas.kt`, `Ag.kt`), sunucu yoktur. Film ayrıntıları TMDB'den gelir.

**Klavye** (`klavye/`): Gboard tarzı Türkçe klavye. [Expressive Keyboard](https://github.com/kotlalipopus/Expressive-Keyboard) (MIT, `klavye/LICENSE`) temelli; Türkçe arayüz ve çevrimdışı Türkçe sözlük, Türkçe–İngilizce birlikte yazma, kısayollar, hazır yanıtlar, çevrimdışı mod ve düzenlenebilir 4 kare paneli eklendi. Kendi Gradle projesidir (`klavye/settings.gradle.kts`).
