package com.barslan.magaza

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/** Burak Store'daki bir uygulama. */
data class App(
    val pkg: String, val apk: String, val name: String, val about: String, val color: Long, val category: String
)

/** Uygulamalarımız (TV uygulamaları telefonda kurulmadığı için yok). */
val CATALOG = listOf(
    App("com.barslan.havadurumu", "hava-durumu.apk", "Hava Durumu", "Reklamsız hava durumu, widget'lar, uyarılar ve yağış radarı", 0xFF2F7BF6, "Araçlar"),
    App("com.barslan.galeri", "galeri.apk", "Galeri", "Fotoğraf ve videolar, albümler, Yerler haritası, AI düzenleme", 0xFFFF9F0A, "Medya"),
    App("com.barslan.dosyalar", "dosyalar.apk", "Dosya Yöneticisi", "Dosyalar, temizlik, bulut, telefona ve TV'ye gönderme, zip/rar", 0xFF34C759, "Araçlar"),
    App("com.barslan.notlar", "notlar.apk", "Notlar", "Notlar ve yapılacaklar, #etiketler, hatırlatıcılar", 0xFFFFCC00, "Verimlilik"),
    App("com.barslan.video", "video-oynatici.apk", "Video Oynatıcı", "Kaldığın yerden devam, otomatik sıradaki video", 0xFFFF453A, "Medya"),
    App("com.barslan.iptv", "prizma-tv.apk", "Prizma TV", "IPTV oynatıcı: canlı TV, film ve diziler; altyazı çevirisi, kayıt, telefon ve TV eşit", 0xFF6A5BFF, "Medya"),
    App("com.barslan.okey", "okey.apk", "Okey", "101 ve normal okey: bilgisayara karşı ya da aynı Wi-Fi'da, reklamsız", 0xFF1F7A58, "Oyun"),
    App("com.barslan.harfiyen", "harfiyen.apk", "Harfiyen", "Türkçe kelime oyunu: günün kelimesi, harf çemberi ve aynı Wi-Fi'da yarış; reklamsız", 0xFF1F5C57, "Oyun"),
    App("com.barslan.muziktube", "muziktube.apk", "MüzikTube", "Reklamsız YouTube ve müzik, telefondaki şarkılar", 0xFFFF2D55, "Medya"),
    App("com.barslan.telefon", "telefon.apk", "Telefon", "Aramalar, favoriler, engelleme, widget", 0xFF34C759, "İletişim"),
    App("com.barslan.kisiler", "kisiler.apk", "Kişiler", "Rehber, gruplar, favoriler", 0xFF8E8E93, "İletişim"),
    App("com.barslan.mesajlar", "mesajlar.apk", "Mesajlar", "SMS ve MMS, spam filtresi, zamanlanmış mesaj", 0xFF2F7BF6, "İletişim"),
    App("com.barslan.eposta", "eposta.apk", "Mektup", "Gmail ve diğer hesapların tek yerde: reklamsız, ekli gönderme, arama ve bildirim", 0xFFD93A54, "İletişim"),
    App("com.barslan.takvim", "takvim.apk", "Takvim", "Takvim, maçlar, resmi tatiller, doğum günleri", 0xFFFF3B30, "Verimlilik"),
    App("com.barslan.saat", "saat.apk", "Saat", "Alarmlar, zamanlayıcı, dünya saati, kronometre, uyku zamanı", 0xFFFF9F0A, "Araçlar"),
    App("com.barslan.anaekran", "ana-ekran-tv.apk", "Prizma Home", "TV ana ekranı: uygulama kısayolları, Ekran yansıtma", 0xFF3D7BF0, "TV"),
    App("com.barslan.yansitma", "telefon-yansitma.apk", "Telefon Yansıtma", "Telefonu TV'ye yansıt, Chromecast'e bağlan", 0xFF0EA5E9, "Araçlar"),
    App("com.barslan.tvtarayici", "tv-tarayici.apk", "TV Tarayıcı", "TV'de kumandayla gezilebilen basit internet tarayıcı", 0xFF3B82F6, "TV"),
    App("com.barslan.hesap", "hesap-makinesi.apk", "Hesap Makinesi", "Hesap makinesi, birim ve döviz çevirici", 0xFF636366, "Araçlar"),
    App("com.barslan.piyasa", "altin-doviz.apk", "Altın ve Döviz", "Canlı kurlar, grafik ve fiyat alarmı", 0xFFD4A017, "Finans"),
    App("com.barslan.market", "market-fiyatlari.apk", "Market Fiyatları", "Aynı ürün hangi markette ucuz: karşılaştırma, fiyat takibi ve sepet", 0xFF0E8F74, "Finans"),
    App("com.barslan.kurgu", "video-duzenleyici.apk", "Video Düzenleyici", "Fotoğraf ve videoları birleştir, müzik ve yazı ekle; filigran yok", 0xFFFF4D6D, "Medya"),
    App("com.barslan.macskor", "maclar.apk", "Tabela", "Canlı skor, kadro, istatistik, puan durumu ve gol bildirimi", 0xFF1FAE63, "Spor"),
    App("com.barslan.abonelik", "abonelikler.apk", "Ödemeler", "Abonelik ve fatura takibi, hatırlatma", 0xFF5E5CE6, "Finans"),
    App("com.barslan.saglik", "saglik.apk", "Sağlık", "Adım sayar ve su takibi, widget'lar", 0xFFFF2D55, "Sağlık"),
    App("com.barslan.kulaklik", "kulaklik.apk", "Kulaklık", "Bağlanınca kulaklık ve pil penceresi", 0xFF0A84FF, "Araçlar"),
    App("com.barslan.spamengel", "spam-engel.apk", "Spam Engel", "Spam SMS filtreleri", 0xFFFF453A, "Güvenlik"),
    App("com.barslan.sistem", "sistem-bilgisi.apk", "Sistem Bilgisi", "Pil, RAM, depolama ve cihaz bilgisi", 0xFF8E5CF6, "Araçlar"),
    App("com.barslan.yedek", "yedekle.apk", "Yedekle", "Uygulama verilerini yedekle ve geri yükle", 0xFF64D2FF, "Araçlar"),
    App("com.barslan.kumanda", "tv-kumandasi.apk", "TV Kumandası", "Android TV ve Google TV'yi telefondan yönet, TV'ye yazı yaz", 0xFF2563EB, "Araçlar"),
    App("com.barslan.duvar", "duvar-kagidi.apk", "Duvar Kâğıdı", "Çizimler ve fotoğraflar, kendiliğinden değişen duvar kâğıdı", 0xFF7C5CFF, "Medya"),
    App("com.barslan.sifre", "sifreler.apk", "Şifreler", "Şifrelerin telefonunda, Google'a bağlı kalmadan; sitelerde ve uygulamalarda kendiliğinden doldurur", 0xFF1F3B73, "Güvenlik"),
    App("com.barslan.ankara", "ankara-ulasim.apk", "Ankara Ulaşım", "Ankara'da otobüs, metro ve Ankaray ile yol tarifi, canlı otobüsler, inme uyarısı", 0xFFE0304E, "Araçlar"),
    App("com.barslan.mesai", "mesai.apk", "Mesailerim", "Mesai, izin, vardiya ve gider takibi; maaş, tazminat ve rapor parası hesapları", 0xFF0B8A7B, "Finans"),
    App("com.barslan.arac", "arac-takip.apk", "Araç Takip", "Yakıt tüketimi, bakım, muayene, sigorta, masraf ve park yeri", 0xFF0F7A55, "Araçlar"),
    App("com.barslan.ev", "ev-masraflari.apk", "Ev Masrafları", "Evin bütçesi ve harcamaları; eşinle ortak, fişten okuma", 0xFF1F66C9, "Finans"),
    App("com.barslan.tarayici", "tarayici.apk", "Tarayıcı", "Reklamsız internet tarayıcısı: çerezleri kendiliğinden reddeder, izleyicileri engeller", 0xFF1F6FEB, "Araçlar"),
    App("com.barslan.sarj", "sarj-ekrani.apk", "Şarj Ekranı", "Şarja takınca ışıldayan halka, yüzde ve dolma süresi; yatayda büyük saat", 0xFF0B7F5C, "Araçlar"),
    App("com.barslan.klavye", "klavye.apk", "Klavye", "Gboard tarzı Türkçe klavye: kaydırarak yazma, öneriler, kısayollar, pano, temalar", 0xFF2B5BE0, "Araçlar"),
    App("com.barslan.belge", "belge.apk", "Belge Görüntüleyici", "PDF, Word, Excel, PowerPoint ve metin dosyalarını açar", 0xFF5AC8FA, "Araçlar"),
    App("com.barslan.magaza", "burak-store.apk", "Burak Store", "Uygulamaları yükle ve güncelle", 0xFF5E5CE6, "Araçlar"),
)

/** apps.json'daki bilgi: sürüm numarası (her değişiklikte artar), son değişiklik ve boyut. */
data class Remote(val version: Long, val versionName: String, val change: String, val date: String, val size: Long, val shots: List<String> = emptyList())

enum class State { NOT_INSTALLED, UPDATE, CURRENT }

object Store {
    const val REPO = "barslanargunn1011-creator/hava-durumu"
    private const val BASE = "https://github.com/$REPO/releases/latest/download/"

    /** Uygulama ekranının durumu (Compose izler). */
    val remote = mutableStateMapOf<String, Remote>()
    val busy = mutableStateMapOf<String, String>()   // pkg -> "İndiriliyor %40" / "Kuruluyor"
    val loading = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)
    val tick = mutableStateOf(0)

    private fun prefs(c: Context) = c.getSharedPreferences("store", Context.MODE_PRIVATE)
    fun autoUpdate(c: Context) = prefs(c).getBoolean("auto", true)
    fun setAutoUpdate(c: Context, on: Boolean) { prefs(c).edit().putBoolean("auto", on).apply(); schedule(c) }
    fun wifiOnly(c: Context) = prefs(c).getBoolean("wifi", false)
    fun setWifiOnly(c: Context, on: Boolean) { prefs(c).edit().putBoolean("wifi", on).apply(); schedule(c) }
    fun lastCheck(c: Context) = prefs(c).getLong("checked", 0)

    // ---- Kurulu sürüm ----
    fun installed(c: Context, pkg: String): Long? = runCatching {
        val i = c.packageManager.getPackageInfo(pkg, 0)
        if (Build.VERSION.SDK_INT >= 28) i.longVersionCode else @Suppress("DEPRECATION") i.versionCode.toLong()
    }.getOrNull()

    /** MüzikTube kendi sürüm numarasını kullanır: onun için Burak Store'un son kurduğu sürüm saklanır. */
    private fun storedVersion(c: Context, pkg: String) = prefs(c).getLong("v_$pkg", -1)
    private fun ownVersioning(pkg: String) = pkg == "com.barslan.muziktube"

    fun state(c: Context, app: App): State {
        val have = installed(c, app.pkg) ?: return State.NOT_INSTALLED
        val r = remote[app.pkg] ?: return State.CURRENT
        val mine = if (ownVersioning(app.pkg)) storedVersion(c, app.pkg) else have
        return if (mine < r.version) State.UPDATE else State.CURRENT
    }

    fun updates(c: Context) = CATALOG.filter { state(c, it) == State.UPDATE }

    /** Mağazaya sonradan eklenen, henüz kurulmamış ve sayfasına bakılmamış uygulamalar. */
    fun newApps(c: Context): List<App> {
        val seen = prefs(c).getStringSet("gorulen", null)
        if (seen == null) { prefs(c).edit().putStringSet("gorulen", CATALOG.map { it.pkg }.toSet()).apply(); return emptyList() }
        return CATALOG.filter { it.pkg !in seen && it.category != "TV" && remote.containsKey(it.pkg) && installed(c, it.pkg) == null }
    }

    /** Sayfası açılan uygulama artık yeni sayılmaz. */
    fun markSeen(c: Context, pkg: String) {
        val seen = prefs(c).getStringSet("gorulen", null) ?: return
        if (pkg in seen) return
        prefs(c).edit().putStringSet("gorulen", seen + pkg).apply()
        Pending.update(c)
    }

    /** Bir uygulamamız kuruldu, güncellendi ya da silindi. */
    fun packageChanged(c: Context, pkg: String, present: Boolean) {
        val version = if (present) external.remove(pkg) else null
        if (version != null) finished(c, pkg, version, true) else { tick.value++; Pending.update(c) }
    }

    // ---- Katalog ----
    fun fetch(c: Context): Boolean {
        val txt = get(BASE + "apps.json") ?: return false
        val o = JSONObject(txt)
        val map = HashMap<String, Remote>()
        CATALOG.forEach { app ->
            o.optJSONObject(app.apk)?.let { j ->
                map[app.pkg] = Remote(j.optLong("version"), j.optString("versionName"), j.optString("change"), j.optString("date"), j.optLong("size"), j.optJSONArray("shots")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty())
            }
        }
        remote.clear(); remote.putAll(map)
        prefs(c).edit().putLong("checked", System.currentTimeMillis()).putString("cache", txt).apply()
        Pending.update(c)
        return true
    }

    /** Ekran görüntüsü; bir kez indirilir. */
    fun image(c: Context, url: String): android.graphics.Bitmap? = runCatching {
        val dir = File(c.cacheDir, "ekran").apply { mkdirs() }; val f = File(dir, url.substringAfterLast('/').replace('?', '_'))
        if (!f.exists()) {
            val con = URL(url).openConnection() as HttpURLConnection; con.connectTimeout = 15000; con.readTimeout = 20000
            try { val b = con.inputStream.use { it.readBytes() }; val t = File.createTempFile("resim", null, dir); t.writeBytes(b); t.renameTo(f) } finally { con.disconnect() }
        }
        android.graphics.BitmapFactory.decodeFile(f.path)
    }.getOrNull()

    /** İnternet yokken son alınan katalog. */
    fun loadCached(c: Context) {
        val txt = prefs(c).getString("cache", null) ?: return
        runCatching {
            val o = JSONObject(txt)
            CATALOG.forEach { app -> o.optJSONObject(app.apk)?.let { j ->
                remote[app.pkg] = Remote(j.optLong("version"), j.optString("versionName"), j.optString("change"), j.optString("date"), j.optLong("size"), j.optJSONArray("shots")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty())
            } }
        }
    }

    private fun get(url: String): String? = runCatching {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15000; con.readTimeout = 20000; con.instanceFollowRedirects = true
        try { if (con.responseCode == 200) con.inputStream.bufferedReader().use { it.readText() } else null } finally { con.disconnect() }
    }.getOrNull()

    // ---- İndir ve kur ----
    /** APK'yı indirip kurar. [silent]: arka planda (kullanıcı onayı gerekmeyen güncellemeler). */
    fun install(c: Context, app: App, silent: Boolean = false): Boolean = reserve(app.pkg) && installReserved(c, app, silent)

    /** Sıraya alır; aynı uygulama zaten iniyor/kuruluyorsa false. */
    fun reserve(pkg: String): Boolean = synchronized(this) { if (busy.containsKey(pkg)) false else { cancelled -= pkg; busy[pkg] = "Sırada"; true } }
    fun installReserved(c: Context, app: App, silent: Boolean): Boolean = synchronized(QUEUE) { doInstall(c, app, silent) }

    /** Uygulamadan başlatılan indirme: ön plan hizmetinde sürer, başka uygulamaya geçince durmaz. */
    fun download(c: Context, apps: List<App>) {
        val list = apps.filter { reserve(it.pkg) }
        if (list.isEmpty()) return
        runCatching { DownloadService.start(c, list.map { it.pkg }) }
            .onFailure { Thread { list.forEach { installReserved(c, it, false) } }.start() }
    }

    private val cancelled = java.util.concurrent.CopyOnWriteArraySet<String>()
    fun cancel(pkg: String) { if (busy[pkg]?.let { it == "Sırada" || it.startsWith("İndiriliyor") } == true) { cancelled += pkg; busy[pkg] = "İptal ediliyor" } }
    private class Cancelled : Exception()

    /** İnen miktar: "7,1 MB / 15,8 MB". */
    val amount = mutableStateMapOf<String, String>()

    /** Kurulmakta olan sürüm. */
    private val target = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun targetVersion(pkg: String) = target[pkg] ?: remote[pkg]?.version ?: 0L

    /** İndirmeler tek tek yapılır; her indirme kendi geçici dosyasına yazar. */
    private val QUEUE = Any()

    private fun doInstall(c: Context, app: App, silent: Boolean): Boolean {
        if (cancelled.remove(app.pkg)) { busy.remove(app.pkg); return false }
        val version = remote[app.pkg]?.version ?: 0L
        target[app.pkg] = version
        busy[app.pkg] = "İndiriliyor"
        Progress.show(c, app, -1, "Başlıyor")
        val dir = File(c.cacheDir, "apk").apply { mkdirs() }
        val f = File.createTempFile(app.apk.removeSuffix(".apk") + "_", ".apk", dir)
        try {
            val con = URL(BASE + app.apk).openConnection() as HttpURLConnection
            con.connectTimeout = 15000; con.readTimeout = 30000; con.instanceFollowRedirects = true
            try {
                if (con.responseCode != 200) throw Exception("HTTP ${con.responseCode}")
                if (cancelled.remove(app.pkg)) throw Cancelled()
                val total = con.contentLengthLong
                con.inputStream.use { inp -> f.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L; var n: Int; var last = -1
                    fun mb(b: Long) = String.format(java.util.Locale("tr"), "%.1f MB", b / 1048576.0)
                    var shown = 0L
                    while (inp.read(buf).also { n = it } > 0) {
                        if (cancelled.remove(app.pkg)) throw Cancelled()
                        out.write(buf, 0, n); done += n
                        if (total > 0) { val p = (done * 100 / total).toInt(); 
                            if (p != last) {
                                last = p; busy[app.pkg] = "İndiriliyor %$p"; amount[app.pkg] = "${mb(done)} / ${mb(total)}"
                                // Android saniyede birkaç bildirimden fazlasını düşürür
                                val now = android.os.SystemClock.elapsedRealtime()
                                if (now - shown > 400) { shown = now; Progress.show(c, app, p, "%$p · ${amount[app.pkg]}") }
                            }
                        }
                    }
                } }
            } finally { con.disconnect() }
            if (cancelled.remove(app.pkg)) throw Cancelled()
            busy[app.pkg] = "Kuruluyor"; amount.remove(app.pkg)
            Progress.show(c, app, -1, "Kuruluyor")
            // Kurulum engellenirse telefonun yükleyicisi bu kopyayı açar; kurulunca silinir
            f.copyTo(ready(c, app.pkg), overwrite = true)
            val pi = c.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.pkg)
                // Android 12+: Burak Store'un kurduğu uygulamalar sonraki güncellemelerde onay istemeden güncellenir
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                if (Build.VERSION.SDK_INT >= 34) {
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
                    // Burak Store bu uygulamanın güncelleme sahibi olsun: sonraki güncellemeler onaysız
                    setRequestUpdateOwnership(true)
                }
            }
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                f.inputStream().use { inp -> s.openWrite("app.apk", 0, f.length()).use { out -> inp.copyTo(out); s.fsync(out) } }
                val intent = Intent(c, InstallReceiver::class.java).putExtra("pkg", app.pkg).putExtra("silent", silent)
                    .putExtra("version", version)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val done = java.util.concurrent.CountDownLatch(1)
                WAITING[app.pkg] = done
                s.commit(PendingIntent.getBroadcast(c, id, intent, flags).intentSender)
                // Elle başlatılan kurulumda onay penceresi bitene kadar sıradakine geçme (iki pencere birbirini iptal eder).
                // Arka plan güncellemesi beklemez: onay bildirimle sorulur, sıradaki indirme hemen başlar.
                if (!silent) done.await(10L, java.util.concurrent.TimeUnit.MINUTES)
                WAITING.remove(app.pkg)
            }
            return true
        } catch (e: Cancelled) {
            busy.remove(app.pkg)
            return false
        } catch (e: Exception) {
            busy.remove(app.pkg)
            error.value = "${app.name}: ${e.message ?: "indirilemedi"}"
            return false
        } finally {
            // Dosya kurulum oturumuna yazıldı; yer kaplamasın
            f.delete()
            amount.remove(app.pkg)
            if (!DownloadService.running) Progress.clear(c)
        }
    }

    private val WAITING = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.CountDownLatch>()

    private fun ready(c: Context, pkg: String) = File(File(c.cacheDir, "apk"), "hazir_$pkg.apk")

    /** Telefonun kendi yükleyicisinde açılmış, sonucu beklenen kurulumlar: pkg -> sürüm. */
    private val external = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Xiaomi/HyperOS bazen mağazaların kurulumunu "Permission denied" diyerek keser; o zaman telefonun kendi yükleyicisi kullanılır. */
    fun systemInstaller(c: Context, pkg: String): Intent? {
        val f = ready(c, pkg).takeIf { it.exists() } ?: return null
        val uri = androidx.core.content.FileProvider.getUriForFile(c, "com.barslan.magaza.files", f)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openSystemInstaller(c: Context, pkg: String, version: Long): Boolean {
        val i = systemInstaller(c, pkg) ?: return false
        external[pkg] = version; busy[pkg] = WAIT
        // Oturumla kurulum hâlâ bekliyorsa kapat; onun "iptal edildi" sonucu dikkate alınmaz
        clearAsk(c, pkg)
        confirming.remove(pkg)?.let { abandoned += it; runCatching { c.packageManager.packageInstaller.abandonSession(it) } }
        return runCatching { launch(c, i) }.onFailure { external.remove(pkg) }.isSuccess
    }

    const val WAIT = "Onay bekleniyor"
    /** Önde duran mağaza ekranı; Xiaomi arka plandan pencere açtırmadığı için pencereler buradan açılır. */
    @Volatile var screen: android.app.Activity? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val confirming = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val abandoned = java.util.concurrent.CopyOnWriteArraySet<Int>()
    fun isAbandoned(id: Int) = abandoned.remove(id)

    private fun launch(c: Context, i: Intent) {
        val a = screen
        if (a != null) a.startActivity(Intent(i).apply { flags = flags and Intent.FLAG_ACTIVITY_NEW_TASK.inv() }) else c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Android'in onay penceresi; 3 saniyede açılmazsa telefonun kendi yükleyicisi açılır. */
    fun confirm(c: Context, pkg: String, version: Long, session: Int, i: Intent) {
        busy[pkg] = WAIT; confirming[pkg] = session
        runCatching { launch(c, i) }
        main.postDelayed({ if (screen != null && confirming[pkg] == session) openSystemInstaller(c, pkg, version) }, 3000)
    }

    /** Mağaza ekranı görünüyor mu (üstünde onay penceresi olsa da). */
    @Volatile var visible = false

    /** Kur penceresini başka uygulamanın üstünde açma izni. */
    fun canPopUp(c: Context) = android.provider.Settings.canDrawOverlays(c)

    private val pending = java.util.concurrent.ConcurrentHashMap<String, Intent>()
    @Volatile private var popped: String? = null
    @Volatile private var poppedAt = 0L

    /**
     * Kullanıcı başka uygulamadayken kurulum onayı: ekranın üstünden inen "Kur" bildirimi, izin verildiyse
     * onay penceresinin kendisi de. [i] null ise telefonun kendi yükleyicisi kullanılır.
     */
    fun ask(c: Context, pkg: String, version: Long, session: Int, i: Intent?, silent: Boolean) {
        val open = i ?: systemInstaller(c, pkg)
        if (open == null) { finished(c, pkg, 0, false); return }
        busy[pkg] = WAIT
        if (i == null) { confirming.remove(pkg); external[pkg] = version } else confirming[pkg] = session
        val app = CATALOG.firstOrNull { it.pkg == pkg }
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ASK_CHANNEL, "Kurulum onayı", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(c, pkg.hashCode(), Intent(open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val icon = android.graphics.drawable.Icon.createWithResource(c, android.R.drawable.stat_sys_download_done)
        runCatching {
            nm.notify(pkg.hashCode(), Notification.Builder(c, ASK_CHANNEL).setSmallIcon(icon).setLargeIcon(app?.let { iconBitmap(c, it.pkg) })
                .setContentTitle("${app?.name ?: pkg} kurulmaya hazır").setContentText("İndirildi. Kurmak için dokun.")
                .setCategory(Notification.CATEGORY_RECOMMENDATION).setContentIntent(pi).setAutoCancel(true)
                .addAction(Notification.Action.Builder(icon, "Kur", pi).build()).build())
        }
        // Kendiliğinden inen güncellemeler pencere açıp kullanıcıyı bölmez, yalnızca bildirim bırakır
        if (!silent && canPopUp(c)) { pending[pkg] = open; popNext(c) }
        WAITING[pkg]?.countDown()
    }

    /** Pencereler tek tek açılır; iki pencere birbirini iptal eder. */
    private fun popNext(c: Context) {
        synchronized(pending) {
            if (visible || popped != null && System.currentTimeMillis() - poppedAt < 120_000) return
            val (pkg, i) = pending.entries.firstOrNull()?.toPair() ?: return
            pending.remove(pkg); popped = pkg; poppedAt = System.currentTimeMillis()
            runCatching { c.startActivity(Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private const val ASK_CHANNEL = "kurulum"
    private fun clearAsk(c: Context, pkg: String) {
        pending.remove(pkg); if (popped == pkg) popped = null
        c.getSystemService(NotificationManager::class.java).cancel(pkg.hashCode())
    }

    /** Xiaomi kurulumu kestiğinde: mağaza önde ise yükleyiciyi aç, değilse bildirimle sor. */
    fun denied(c: Context, pkg: String, version: Long, silent: Boolean) {
        main.postDelayed({
            if (silent || !visible) ask(c, pkg, version, -1, null, silent)
            else if (!openSystemInstaller(c, pkg, version)) finished(c, pkg, 0, false)
        }, if (visible || silent) 0 else 700)
    }

    fun installedNotice(c: Context, pkg: String) {
        val app = CATALOG.firstOrNull { it.pkg == pkg } ?: return
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("updates", "Güncellemeler", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(c, pkg.hashCode() + 1, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching {
            nm.notify(pkg.hashCode(), Notification.Builder(c, "updates").setSmallIcon(android.R.drawable.stat_sys_download_done).setLargeIcon(iconBitmap(c, pkg))
                .setContentTitle("${app.name} yüklendi").setContentText("Açmak için dokun").setContentIntent(pi).setAutoCancel(true).build())
        }
    }

    /** Mağazaya dönülünce: yükleyicideki kurulum bitmiş ya da vazgeçilmiştir; sıradakine geç. */
    fun resumed(c: Context) {
        external.keys.toList().forEach { pkg ->
            val version = external.remove(pkg) ?: return@forEach
            val updated = runCatching { c.packageManager.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(0L)
            finished(c, pkg, version, updated >= ready(c, pkg).lastModified() && updated > 0)
        }
    }

    fun finished(c: Context, pkg: String, version: Long, ok: Boolean) {
        confirming.remove(pkg)
        clearAsk(c, pkg)
        popNext(c)
        if (ok) ready(c, pkg).delete()
        WAITING[pkg]?.countDown()
        busy.remove(pkg)
        if (ok && version > 0) prefs(c).edit().putLong("v_$pkg", version).apply()
        tick.value++
        Pending.update(c)
    }

    fun uninstall(c: Context, pkg: String) {
        runCatching { c.startActivity(Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun open(c: Context, pkg: String) {
        c.packageManager.getLaunchIntentForPackage(pkg)?.let { runCatching { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    /** Kendiliğinden kurma: açıksa altı saatte bir ve (istenmişse) yalnızca Wi-Fi'da. */
    fun autoInstallDue(c: Context): Boolean {
        if (!autoUpdate(c) || !hasPermission(c)) return false
        if (wifiOnly(c) && c.getSystemService(android.net.ConnectivityManager::class.java).isActiveNetworkMetered) return false
        val now = System.currentTimeMillis()
        if (now - prefs(c).getLong("autoAt", 0) in 0 until 6 * 3600_000L - 600_000L) return false
        prefs(c).edit().putLong("autoAt", now).apply()
        return true
    }

    // ---- Saatte bir kontrol (sabit bildirimdeki sayı için; otomatik güncelleme kapalıyken de) ----
    fun schedule(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java)
        js.schedule(JobInfo.Builder(1, ComponentName(c, UpdateJob::class.java))
            .setPeriodic(3600_000L)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build())
    }

    fun hasPermission(c: Context) = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()
}

/** Kurulum sonucu: onay gerekiyorsa onay ekranını açar (arka plandaysa bildirim). */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val pkg = i.getStringExtra("pkg").orEmpty()
        val silent = i.getBooleanExtra("silent", false)
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                val session = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                val version = i.getLongExtra("version", 0)
                if (silent || !Store.visible) Store.ask(c.applicationContext, pkg, version, session, confirm, silent)
                else Store.confirm(c.applicationContext, pkg, version, session, confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Store.finished(c, pkg, i.getLongExtra("version", 0), true)
                if (!silent && !Store.visible) Store.installedNotice(c, pkg)
            }
            else -> {
                if (Store.isAbandoned(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1))) return
                val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                val denied = msg?.contains("Permission denied", true) == true
                if (denied) { Store.denied(c.applicationContext, pkg, i.getLongExtra("version", 0), silent); return }
                Store.finished(c, pkg, 0, false)
                if (!silent) Store.error.value = "Kurulamadı" + (msg?.let { ": $it" } ?: "")
            }
        }
    }
}

/** Periyodik kontrol: sabit bildirimi yeniler, güncellemeleri indirip kurar (Android 12+ Burak Store'un kurduklarında onaysız). */
class UpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            try {
                if (Store.fetch(this)) {
                    val ups = Store.updates(this)
                    if (ups.isNotEmpty() && Store.autoInstallDue(this)) ups.forEach { Store.install(this, it, silent = true) }
                }
            } finally { jobFinished(params, false) }
        }.start()
        return true
    }
    override fun onStopJob(params: JobParameters) = true
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Store.schedule(c); Pending.update(c) }
}
