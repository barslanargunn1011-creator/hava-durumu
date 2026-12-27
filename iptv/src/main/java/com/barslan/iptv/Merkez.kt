package com.barslan.iptv

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

class Uygulama : Application(), coil.ImageLoaderFactory {
    override fun onCreate() { super.onCreate(); Merkez.kur(this) }
    override fun newImageLoader() = coil.ImageLoader.Builder(this).crossfade(true).respectCacheHeaders(false)
        .okHttpClient { okhttp3.OkHttpClient.Builder().addInterceptor { z -> z.proceed(z.request().newBuilder().header("User-Agent", Ag0.UA).build()) }.build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(File(cacheDir, "resim")).maxSizeBytes(120L * 1024 * 1024).build() }.build()
}

/** Uygulamanın ortak durumu: kaynaklar, favoriler, geçmiş, ayarlar. */
object Merkez {
    lateinit var ctx: Context; private set
    lateinit var kat: Katalog; private set
    lateinit var kay: Kayitlar; private set
    var tv = false
    /** Kayıtlar ya da katalog değişince artar; ekranlar buna bakıp yenilenir. */
    var surum by mutableIntStateOf(0); private set
    var katSurum by mutableIntStateOf(0); private set
    var durum by mutableStateOf(""); private set
    var hata by mutableStateOf("")
    var kilitAcik by mutableStateOf(false); private set
    val ana = Handler(Looper.getMainLooper()); private val is1 = Executors.newSingleThreadExecutor(); val havuz = Executors.newCachedThreadPool()
    private val yerel get() = ctx.getSharedPreferences("yerel", Context.MODE_PRIVATE)

    fun kur(c: Context) {
        ctx = c.applicationContext; kat = Katalog(ctx); kay = Kayitlar(ctx)
        profilId = yerel.getString("profil", "").orEmpty()
        olu = yerel.getStringSet("olu", emptySet()).orEmpty().toSet()
        tv = (ctx.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION || ctx.packageManager.hasSystemFeature("android.software.leanback") || yerel.getBoolean("tv", false)
        Indir.yukle(); havuz.execute { runCatching { kay.budama(); kat.eskiAkisiSil() } }
    }
    fun tvYap(v: Boolean) { tv = v; yerel.edit().putBoolean("tv", v).apply() }
    val cihazAdi: String get() = Settings.Global.getString(ctx.contentResolver, "device_name") ?: android.os.Build.MODEL

    // ---- yazma: her değişiklik hem kaydedilir hem öteki cihaza gider ----
    fun yaz(k: String, v: String?) { kay.yaz(k, v); degisti(); Ag.gonder() }
    fun degisti() = ana.post { surum++ }.let { }
    fun ileti(s: String) { ana.post { Toast.makeText(ctx, s, Toast.LENGTH_LONG).show() } }

    // ---- ayarlar ----
    /** Ortak ayar: telefonda değişince TV'de de değişir. */
    fun ayar(k: String, v: String = "") = kay.oku("ayar:$k") ?: v
    fun ayarYaz(k: String, v: String) = yaz("ayar:$k", v)
    /** Yalnızca bu cihaza ait ayar (tampon, biçim gibi). */
    fun yerel(k: String, v: String = "") = yerel.getString(k, v) ?: v
    fun yerelYaz(k: String, v: String) { yerel.edit().putString(k, v).apply(); degisti() }
    val temizle get() = ayar("temiz", "1") == "1"
    val yetiskinGizle get() = ayar("yetiskin", "1") == "1"
    fun ad(o: Oge) = if (temizle && o.tur != BOLUM) Metin.temizAd(o.ad) else o.ad

    // ---- kilit ----
    val pinVar get() = ayar("pin").isNotEmpty()
    fun pinKoy(p: String) { ayarYaz("pin", if (p.isEmpty()) "" else M3u.iz("bariptv$p")) ; if (p.isEmpty()) kilitAcik = false }
    fun kilitAc(p: String): Boolean { val t = M3u.iz("bariptv$p") == ayar("pin"); if (t) { kilitAcik = true; ana.post { surum++; katSurum++ } }; return t }
    fun kilitle() { kilitAcik = false; surum++; katSurum++ }
    fun gizliGruplar(): List<String> = kay.hepsi("gizli:").map { it.k.substring(6) } + if (kilitAcik) emptyList() else kay.hepsi("kilit:").map { it.k.substring(6) }
    fun grupDurum(tur: Int, g: String) = if (kay.oku("gizli:$tur|$g") != null) 1 else if (kay.oku("kilit:$tur|$g") != null) 2 else 0
    fun grupYaz(tur: Int, g: String, d: Int) { kay.yaz("gizli:$tur|$g", if (d == 1) "1" else null); kay.yaz("kilit:$tur|$g", if (d == 2) "1" else null); ana.post { surum++; katSurum++ }; Ag.gonder() }

    // ---- kaynaklar ----
    val kaynaklar: List<Kaynak> get() = kay.hepsi("kaynak:").map { val j = JSONObject(it.v); Kaynak(it.k.substring(7), j.optString("ad"), j.optString("tur"), j.optString("url"), j.optString("kul"), j.optString("sif"), j.optString("epg"), j.optString("ua"), j.optBoolean("acik", true)) }.sortedBy { it.id }
    fun kaynakYaz(k: Kaynak) { yaz("kaynak:" + k.id, JSONObject().put("ad", k.ad).put("tur", k.tur).put("url", k.url).put("kul", k.kullanici).put("sif", k.sifre).put("epg", k.epg).put("ua", k.ua).put("acik", k.acik).toString()); ana.post { katSurum++ } }
    fun kaynakSil(k: Kaynak) { yaz("kaynak:" + k.id, null); is1.execute { kat.sil(k.id); File(ctx.filesDir, "liste-${k.id}.m3u").delete(); ana.post { katSurum++ } } }

    /** Yeni kaynağı dener, içeriğini indirir; başarılıysa kaydeder. */
    fun kaynakEkle(k0: Kaynak, bitti: (String?) -> Unit) = is1.execute {
        val s = runCatching {
            var k = k0
            // Xtream sağlayıcısının M3U adresi: hesap olarak açınca yayın akışı, dizi ve arşiv de gelir
            if (k.tur == "m3u") M3u.xtreamMi(k.url)?.let { (u, a, p) -> val x = k.copy(tur = "xtream", url = u, kullanici = a, sifre = p); if (runCatching { Xtream(x).hesap() }.isSuccess) k = x }
            indir(k); ana.post { kaynakYaz(k) }; epgIndir(k)
        }
        durumYaz(""); val h = s.exceptionOrNull()?.let { hataYazisi(it) }; ana.post { bitti(h); katSurum++ }
    }
    fun yenile(k: Kaynak) = is1.execute { runCatching { indir(k); epgIndir(k) }.onFailure { e -> ana.post { hata = "${k.ad}: ${hataYazisi(e)}" } }; durumYaz("") }
    fun epgYenile() = kaynaklar.filter { it.acik }.forEach { k -> is1.execute { runCatching { epgIndir(k) }; durumYaz("") } }

    /** Açılışta: içeriği hiç olmayan (TV'ye yeni eşitlenen) ya da eskimiş kaynakları yeniler. */
    fun gerekeniYenile() = is1.execute {
        val saat = ayar("yenile", "24").toLongOrNull() ?: 24
        kaynaklar.filter { it.acik }.forEach { k ->
            val son = yerel.getLong("y-" + k.id, 0); val eski = saat > 0 && System.currentTimeMillis() - son > saat * 3_600_000
            if (son == 0L || eski || yerel.getString("iz-" + k.id, "") != iz(k)) runCatching { indir(k) }.onFailure { e -> ana.post { hata = "${k.ad}: ${hataYazisi(e)}" } }
            if (System.currentTimeMillis() - yerel.getLong("e-" + k.id, 0) > 12 * 3_600_000) runCatching { epgIndir(k) }
        }
        runCatching { bitisTara() }; runCatching { takimTara() }; runCatching { bolumTara() }; runCatching { Indir.kuralTara() }
        durumYaz("")
    }
    private fun iz(k: Kaynak) = M3u.iz(k.url + k.kullanici + k.sifre)
    private fun durumYaz(s: String) { ana.post { durum = s } }
    fun hataYazisi(e: Throwable) = when (e) { is java.net.UnknownHostException -> "Sunucu bulunamadı. Adresi ve interneti kontrol et."; is java.net.SocketTimeoutException -> "Sunucu yanıt vermedi."; is java.net.ConnectException -> "Sunucuya bağlanılamadı."; is java.net.MalformedURLException -> "Adres hatalı."; else -> e.message ?: "Bilinmeyen hata" }

    private fun indir(k: Kaynak) {
        durumYaz("${k.ad}: liste alınıyor…"); var son = 0L; var n = 0; var epg = ""
        kat.yenile(k.id) { ekle ->
            val ver = { o: Oge -> n++; ekle(o); val t = System.currentTimeMillis(); if (t - son > 400) { son = t; durumYaz("${k.ad}: %,d".format(Metin.TR, n)) } }
            if (k.xtream) { val x = Xtream(k); x.hesap(); x.doldur({ durumYaz(it) }, ver) }
            else {
                val m = M3u(k.id)
                val d = File(ctx.filesDir, "liste-${k.id}.m3u")
                if (k.url.startsWith("dosya:")) { if (!d.exists()) throw IllegalStateException("Dosya bu cihazda yok. Listeyi adresiyle eklersen TV'ye de geçer."); d.bufferedReader().use { m.oku(it, ver) } }
                else Ag0.akis(k.url, k.ua) { m.oku(Xmltv.ac(it).bufferedReader(), ver) }
                epg = m.epg }
        }
        yerel.edit().putLong("y-" + k.id, System.currentTimeMillis()).putString("iz-" + k.id, iz(k)).putString("epg-" + k.id, epg).remove("e-" + k.id).apply()
        ana.post { katSurum++ }
    }
    private fun epgIndir(k: Kaynak) {
        val u = k.epg.ifEmpty { if (k.xtream) Xtream(k).epgAdresi else yerel.getString("epg-" + k.id, "").orEmpty() }; if (u.isEmpty()) return
        durumYaz("${k.ad}: yayın akışı alınıyor…")
        kat.epgYaz(k.id) { kanal, prog -> Ag0.akis(u, k.ua) { Xmltv.oku(Xmltv.ac(it), kanal, prog) } }
        yerel.edit().putLong("e-" + k.id, System.currentTimeMillis()).apply(); ana.post { katSurum++ }
    }
    fun dosyaKaynagi(u: Uri, ad: String, bitti: (String?) -> Unit) { val id = yeniId(); havuz.execute { runCatching { ctx.contentResolver.openInputStream(u)!!.use { i -> File(ctx.filesDir, "liste-$id.m3u").outputStream().use { i.copyTo(it) } } }.onSuccess { kaynakEkle(Kaynak(id, ad, "m3u", "dosya:$id"), bitti) }.onFailure { ana.post { bitti("Dosya okunamadı") } } } }
    fun yeniId() = java.lang.Long.toString(System.currentTimeMillis(), 36)

    // ---- profiller: favori, geçmiş ve hatırlatmalar kişiye özel ----
    data class Profil(val id: String, val ad: String, val cocuk: Boolean, val dk: Int = 0, /** "h:3" hazır karakter, "a:adres" afiş, "f:…" fotoğraf (küçük JPEG); */ val resim: String = "", val renk: Int = 0)
    var profilId by mutableStateOf(""); private set
    private val pk get() = if (profilId.isEmpty()) "" else "p$profilId:"
    val profiller: List<Profil> get() = listOf(Profil("", ayar("anaprofil", "Ben"), false, 0, ayar("anaresim", "h:1"), ayar("anarenk", "0").toIntOrNull() ?: 0)) + kay.hepsi("profil:").map { val j = JSONObject(it.v); Profil(it.k.substring(7), j.optString("ad"), j.optBoolean("cocuk"), j.optInt("dk"), j.optString("r").ifEmpty { "h:" + (Math.floorMod(it.k.hashCode(), 16) + 1) }, j.optInt("re")) }.sortedBy { it.id }
    val profil get() = profiller.firstOrNull { it.id == profilId } ?: profiller[0]
    val cocuk get() = profilId.isNotEmpty() && profil.cocuk
    fun profilSec(id: String) { profilId = id; yerel.edit().putString("profil", id).apply(); ana.post { surum++; katSurum++ }; Hatirlat.kur(ctx) }
    fun profilYaz(p: Profil) { if (p.id.isEmpty()) { ayarYaz("anaprofil", p.ad); ayarYaz("anaresim", p.resim); ayarYaz("anarenk", "${p.renk}") } else yaz("profil:" + p.id, JSONObject().put("ad", p.ad).put("cocuk", p.cocuk).put("dk", p.dk).put("r", p.resim).put("re", p.renk).toString()) }
    fun profilSil(p: Profil) { if (profilId == p.id) profilSec(""); kay.hepsi("p${p.id}:").forEach { kay.yaz(it.k, null) }; yaz("profil:" + p.id, null) }

    // ---- takip: yeni bölüm ve takım maçları ----
    fun hatirSil(h: Hatir) = kay.yaz(hk(h.oge, h.p), null)
    /** Yayın akışında takımın maçlarını bulur ve hatırlatma kurar. Kullanıcının kaldırdığı hatırlatma geri gelmez. */
    fun takimTara() {
        val takimlar = ayar("takim").split(',').map { it.trim() }.filter { it.length > 1 }; if (takimlar.isEmpty()) return
        val t = System.currentTimeMillis(); val saatler = hatirlar().map { it.p.bas / 1_800_000 }.toHashSet(); var n = 0
        for (x in takimlar) for ((p, o) in kat.progAra(x)) {
            if (p.bas < t || p.bas > t + 4 * 86_400_000L || !Metin.macMi(p.ad)) continue
            val k = hk(o, p); if (kay.gorulduMu(k) || !saatler.add(p.bas / 1_800_000)) continue
            kay.yaz(k, o.json().put("pb", p.bas).put("pt", p.bit).put("pa", p.ad).toString()); n++
        }
        if (n > 0) { degisti(); Ag.gonder(); Hatirlat.kur(ctx) }
    }
    /** Listeye eklenen dizilere yeni bölüm gelmiş mi? Günde iki kez bakar. */
    fun bolumTara() {
        val t = System.currentTimeMillis(); if (t - yerel.getLong("bolumTara", 0) < 12 * 3_600_000L) return; yerel.edit().putLong("bolumTara", t).apply()
        favoriler(DIZI).take(40).forEach { d -> runCatching {
            val k = kaynak(d); if (k?.xtream == true) { val l = Xtream(k).diziBilgi(d).second; if (l.isNotEmpty()) kat.bolumEkle(l) }
            val l = kat.bolumler(d.anahtar); val a = "bs-" + d.anahtar; val e = yerel.getInt(a, -1); if (l.isEmpty()) return@runCatching
            yerel.edit().putInt(a, l.size).apply()
            if (e in 1 until l.size) Hatirlat.bildir(ctx, a.hashCode(), "Yeni bölüm: " + ad(d), l.last().let { "${it.sezon}. sezon ${it.bolum}. bölüm geldi" }, "hatir", d.anahtar)
        } }
    }
    // ---- sana göre ----
    private var oneriGun = ""; private var oneriler: List<Oge> = emptyList()
    /** İzlenen ve listeye eklenenlere bakarak kitaplıktan öneri; günde bir yenilenir. */
    fun oneri(): List<Oge> {
        val iz = (sonlar().map { it.oge } + favoriler()).filter { it.tur != CANLI }.map { o -> if (o.tur == BOLUM) kat.bul(o.ust) ?: o else o }.distinctBy { it.anahtar }
        val gun = "${java.time.LocalDate.now()}$profilId${iz.size}"; if (gun == oneriGun) return oneriler
        if (iz.isEmpty()) return emptyList()
        val gorulen = iz.map { it.anahtar }.toHashSet(); val puan = HashMap<String, Float>(); val oge = HashMap<String, Oge>()
        // Benzer filmler (TMDB) listende varsa en öne
        iz.take(4).forEachIndexed { s, o -> Tmdb.benzerAdlar(o).forEachIndexed { i, ad -> kat.tamAd(ad, o.tur)?.let { x -> oge[x.anahtar] = x; puan.merge(x.anahtar, 8f - s - i * 0.2f, Float::plus) } } }
        // En çok izlediğin grupların yüksek puanlıları
        val r = java.util.Random(gun.hashCode().toLong())
        iz.groupingBy { it.tur to it.grup }.eachCount().entries.sortedByDescending { it.value }.take(4).forEach { (g, n) -> kat.getir(g.first, g.second, 3, adet = 40).forEach { x -> oge[x.anahtar] = x; puan.merge(x.anahtar, minOf(n, 5) * 0.6f + (x.puan.toFloatOrNull() ?: 5f) * 0.25f + r.nextFloat() * 1.5f, Float::plus) } }
        oneriler = puan.entries.filter { it.key !in gorulen }.sortedByDescending { it.value }.mapNotNull { oge[it.key] }.distinctBy { Metin.ara(it.ad) }.take(24); oneriGun = gun; return oneriler
    }

    // ---- dizide açılış: bir kez işaretlenir, sonraki bölümlerde düğme çıkar ----
    data class Acilis(val bas: Long, val bit: Long, val oto: Boolean)
    fun acilis(dizi: String): Acilis? = kay.oku("acilis:$dizi")?.let { JSONObject(it) }?.let { Acilis(it.optLong("b"), it.optLong("s"), it.optBoolean("o")) }
    fun acilisYaz(dizi: String, a: Acilis?) = yaz("acilis:$dizi", a?.let { JSONObject().put("b", it.bas).put("s", it.bit).put("o", it.oto).toString() })

    /** Süresi bitmek üzere olan hesaplar için ana sayfada görünen uyarı. */
    var bitis by mutableStateOf(""); private set
    fun bitisTara() {
        val bugun = java.time.LocalDate.now(); val u = ArrayList<String>()
        kaynaklar.filter { it.acik && it.xtream }.forEach { k -> runCatching {
            if (yerel.getString("btg-" + k.id, "") != "$bugun") { val s = Xtream(k).hesap().getJSONObject("user_info").optString("exp_date").toLongOrNull() ?: 0; yerel.edit().putLong("bt-" + k.id, s).putString("btg-" + k.id, "$bugun").apply() }
            val s = yerel.getLong("bt-" + k.id, 0); if (s == 0L) return@runCatching
            val gun = java.time.temporal.ChronoUnit.DAYS.between(bugun, java.time.Instant.ofEpochSecond(s).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).toInt(); if (gun > 7) return@runCatching
            val y = if (gun < 0) "${k.ad} aboneliğinin süresi doldu" else if (gun == 0) "${k.ad} aboneliği bugün bitiyor" else "${k.ad} aboneliğinin bitmesine $gun gün kaldı"; u.add(y)
            val esik = if (gun <= 0) 0 else if (gun == 1) 1 else if (gun <= 3) 3 else 7
            if (yerel.getString("btu-" + k.id, "") != "$s-$esik") { yerel.edit().putString("btu-" + k.id, "$s-$esik").apply(); Hatirlat.bildir(ctx, ("bt" + k.id).hashCode(), "Abonelik", y, "hatir") }
        } }
        ana.post { bitis = u.joinToString("\n") }
    }

    // ---- izleme sayacı: günlük sınır, aylık özet, saate göre alışkanlık (bu cihazda) ----
    private val gunAnahtar get() = "sg-$profilId-${java.time.LocalDate.now()}"
    val bugunDk get() = yerel.getInt(gunAnahtar, 0)
    fun kalanDk(): Int? { val p = profil; return if (p.cocuk && p.dk > 0) (p.dk + yerel.getInt("ek$gunAnahtar", 0) - bugunDk).coerceAtLeast(0) else null }
    fun sureEkle(dk: Int) { yerel.edit().putInt("ek$gunAnahtar", yerel.getInt("ek$gunAnahtar", 0) + dk).apply() }
    /** Oynarken dakikada bir çağrılır. */
    fun izlendi(o: Oge) {
        val ay = java.time.YearMonth.now(); val e = yerel.edit(); fun art(k: String) { e.putInt(k, yerel.getInt(k, 0) + 1) }
        art(gunAnahtar); art("ay-$profilId-$ay-${if (o.tur == BOLUM) DIZI else o.tur}"); val ad = if (o.tur == BOLUM) kat.bul(o.ust)?.let { ad(it) } ?: o.ad else ad(o); art("ad-$profilId-$ay-$ad")
        if (o.tur == CANLI) art("al-$profilId-${java.time.LocalTime.now().hour}-${o.anahtar}")
        e.apply()
    }
    /** Bu saatlerde en çok izlenen kanallar (en az 20 dakika). */
    fun aliskin(): List<Oge> { val s = java.time.LocalTime.now().hour; val n = HashMap<String, Int>(); val on = listOf(s, (s + 1) % 24, (s + 23) % 24).map { "al-$profilId-$it-" }
        yerel.all.forEach { (k, v) -> on.firstOrNull { k.startsWith(it) }?.let { n.merge(k.removePrefix(it), v as? Int ?: 0, Int::plus) } }
        return n.entries.filter { it.value >= 20 }.sortedByDescending { it.value }.take(10).mapNotNull { kat.bul(it.key) } }
    fun aylikOzet(): String? { val ay = java.time.YearMonth.now()
        fun t(i: Int) = yerel.getInt("ay-$profilId-$ay-$i", 0)
        val c = t(CANLI); val f = t(FILM); val d = t(DIZI); if (c + f + d < 5) return null
        fun s(m: Int) = if (m >= 60) "${m / 60} sa ${m % 60} dk" else "$m dk"
        val on = "ad-$profilId-$ay-"; val en = yerel.all.filter { it.key.startsWith(on) }.maxByOrNull { it.value as? Int ?: 0 }?.key?.removePrefix(on)
        return "Bu ay ${s(c + f + d)} izledin\nCanlı ${s(c)} · Film ${s(f)} · Dizi ${s(d)}" + if (en != null) "\nEn çok: $en" else "" }

    // ---- kendi gruplarım ----
    data class Grubum(val id: String, val ad: String, val l: List<String>)
    fun gruplarim(): List<Grubum> = kay.hepsi("grubum:").map { val j = JSONObject(it.v); val a = j.optJSONArray("l") ?: JSONArray(); Grubum(it.k.substring(7), j.optString("ad"), (0 until a.length()).map { i -> a.getString(i) }) }.sortedBy { it.id }
    fun grubumYaz(g: Grubum) = yaz("grubum:" + g.id, JSONObject().put("ad", g.ad).put("l", JSONArray(g.l)).toString())
    fun grubumSil(g: Grubum) = yaz("grubum:" + g.id, null)

    // ---- çalışmayan kanallar ----
    var olu: Set<String> = emptySet(); private set
    var tarama by mutableStateOf(""); private set
    @Volatile private var taramaNo = 0
    fun oluKoy(s: Set<String>) { olu = s; yerel.edit().putStringSet("olu", s).apply(); ana.post { katSurum++ } }
    fun taramaDur() { taramaNo++; ana.post { tarama = "" } }
    /** Kanalları tek tek açar; iki denemede de veri gelmeyenler çalışmıyor sayılır. Yayın izlenirken bekler. */
    fun olulariBul(l: List<Oge>, bitti: (List<Oge>) -> Unit) { val n = ++taramaNo; havuz.execute {
        val b = ArrayList<Oge>()
        for ((i, o) in l.withIndex()) {
            while (n == taramaNo && Motor.oynuyor) Thread.sleep(1000)
            if (n != taramaNo) return@execute
            ana.post { tarama = "${i + 1} / ${l.size} denendi · ${b.size} çalışmıyor" }
            val c = (0..1).any { d -> if (d == 1) Thread.sleep(800); runCatching { val u = adres(o) ?: return@runCatching false; val k = Ag0.ac(u, o.ua, 8000); try { k.inputStream.read(ByteArray(512)) > 0 } finally { k.disconnect() } }.getOrDefault(false) }
            if (!c) b.add(o)
        }
        ana.post { if (n == taramaNo) { tarama = ""; bitti(b) } } } }

    /** Aynı kanalın listedeki başka kopyaları (başka kalite ya da başka sağlayıcı). */
    fun yedekler(o: Oge): List<Oge> { val iz = Metin.kanalIzi(o.ad); return kat.ara(Metin.temizAd(o.ad), CANLI, 200).filter { it.anahtar != o.anahtar && Metin.kanalIzi(it.ad) == iz } }

    // ---- favoriler ve geçmiş ----
    fun favori(o: Oge) = kay.oku(pk + "fav:" + o.anahtar) != null
    fun favoriCevir(o: Oge) = yaz(pk + "fav:" + o.anahtar, if (favori(o)) null else o.json().put("sira", System.currentTimeMillis()).toString())
    fun favoriler(tur: Int? = null): List<Oge> = kay.hepsi(pk + "fav:").map { JSONObject(it.v) }.sortedBy { it.optLong("sira") }.map { ogeden(it) }.filter { tur == null || it.tur == tur }
    fun favoriTasi(o: Oge, yon: Int) {
        val l = favoriler(o.tur); val i = l.indexOfFirst { it.anahtar == o.anahtar }; val y = i + yon
        if (i < 0 || y !in l.indices) return
        val a = favSira(l[i]); val b = favSira(l[y])
        kay.yaz(pk + "fav:" + l[i].anahtar, l[i].json().put("sira", b).toString())
        yaz(pk + "fav:" + l[y].anahtar, l[y].json().put("sira", a).toString())
    }
    private fun favSira(x: Oge) = JSONObject(kay.oku(pk + "fav:" + x.anahtar) ?: "{}").optLong("sira")

    data class Son(val oge: Oge, val konum: Long, val sure: Long, val zaman: Long) { val oran get() = if (sure > 0) (konum.toFloat() / sure).coerceIn(0f, 1f) else 0f; val bitti get() = sure > 0 && konum > sure * 0.94 }
    private fun son(x: Kayit) = JSONObject(x.v).let { Son(ogeden(it), it.optLong("ko"), it.optLong("su"), x.t) }
    fun son(anahtar: String) = kay.hepsi(pk + "son:$anahtar").firstOrNull { it.k == pk + "son:$anahtar" }?.let { son(it) }
    fun sonYaz(o: Oge, konum: Long, sure: Long) = yaz(pk + "son:" + o.anahtar, o.json().put("ko", konum).put("su", sure).put("z", System.currentTimeMillis() / 60_000).toString())
    fun sonSil(o: Oge) = yaz(pk + "son:" + o.anahtar, null)
    fun sonlar(): List<Son> = kay.hepsi(pk + "son:").sortedByDescending { it.t }.map { son(it) }
    /** Devam et: yarım filmler ve her dizinin en son bölümü. */
    fun devam(): List<Son> = sonlar().filter { it.oge.tur != CANLI }.distinctBy { if (it.oge.tur == BOLUM) it.oge.ust else it.oge.anahtar }.filter { !it.bitti && it.konum > 15_000 }.take(20)
    fun gecmisiSil() { kay.hepsi(pk + "son:").forEach { kay.yaz(it.k, null) }; degisti(); Ag.gonder() }

    // ---- hatırlatmalar ----
    data class Hatir(val oge: Oge, val p: Program)
    private fun hk(o: Oge, p: Program) = pk + "hat:${o.anahtar}|${p.bas}"
    fun hatirli(o: Oge, p: Program) = kay.oku(hk(o, p)) != null
    fun hatirCevir(o: Oge, p: Program) { yaz(hk(o, p), if (hatirli(o, p)) null else o.json().put("pb", p.bas).put("pt", p.bit).put("pa", p.ad).toString()); Hatirlat.kur(ctx) }
    fun hatirlar(): List<Hatir> = kay.hepsi(pk + "hat:").map { JSONObject(it.v) }.map { Hatir(ogeden(it), Program(it.optString("e"), it.optLong("pb"), it.optLong("pt"), it.optString("pa"))) }.sortedBy { it.p.bas }

    // ---- oynatma adresi ----
    fun kaynak(o: Oge) = kaynaklar.firstOrNull { it.id == o.kaynak }
    fun adres(o: Oge, hls: Boolean = false): String? { val k = kaynak(o); return if (k?.xtream == true) Xtream(k).adres(o, hls) else kat.bul(o.anahtar)?.url?.ifEmpty { null } ?: o.url.ifEmpty { null } }
    /** Arşiv adresi; ağ isteği yapabilir. */
    fun arsivAdresi(o: Oge, p: Program): String? { val k = kaynak(o); return if (k?.xtream == true) Xtream(k).arsiv(o, p.bas / 1000, p.bit / 1000) else M3u.arsivAdresi(o, p.bas / 1000, p.bit / 1000, System.currentTimeMillis() / 1000) }
    fun arsivde(o: Oge, p: Program) = o.arsiv > 0 && p.bit < System.currentTimeMillis() && p.bas > System.currentTimeMillis() - o.arsiv * 86_400_000L

    /** Kanalın akışı; veritabanında yoksa Xtream'den tek kanal sorulur. */
    fun akis(o: Oge, bas: Long, bit: Long, tam: Boolean = false): List<Program> {
        val l = kat.akis(o.epg, bas, bit); if (l.isNotEmpty()) return l
        val k = kaynak(o)?.takeIf { it.xtream } ?: return l
        val id = o.epg.ifEmpty { "x-" + o.anahtar }
        return runCatching { val y = Xtream(k).akis(o, tam).map { it.copy(kanal = id) }; if (o.epg.isNotEmpty()) kat.progEkle(k.id, id, y); y.filter { it.bit > bas && it.bas < bit } }.getOrDefault(emptyList())
    }
    private val ayrintilar = HashMap<String, Ayrinti>()
    fun ayrinti(o: Oge): Ayrinti = ayrintilar[o.anahtar] ?: run {
        val k = kaynak(o); var a = Ayrinti()
        if (k?.xtream == true) runCatching { if (o.tur == FILM) a = Xtream(k).film(o) else { val (b, l) = Xtream(k).diziBilgi(o); a = b; if (l.isNotEmpty()) kat.bolumEkle(l) } }
        if (a.konu.isEmpty() || a.arka.isEmpty()) Tmdb.bul(o)?.let { a = a.tamamla(it) }
        a.also { if (it != Ayrinti()) ayrintilar[o.anahtar] = it }
    }

    fun disaAktar(): String = JSONArray().apply { kay.disari().forEach { put(JSONObject().put("k", it.k).put("v", it.v).put("t", it.t).put("s", it.s)) } }.toString()
    fun iceAktar(j: JSONArray): Boolean {
        val l = (0 until j.length()).map { j.getJSONObject(it) }.map { Kayit(it.getString("k"), it.optString("v"), it.optLong("t"), it.optBoolean("s")) }
        val n = kay.birlestir(l); if (n.isEmpty()) return false
        ana.post { surum++ }
        if (n.any { "hat:" in it }) Hatirlat.kur(ctx)
        if (n.any { it.startsWith("kaynak:") }) { n.filter { it.startsWith("kaynak:") && kay.oku(it) == null }.forEach { k -> is1.execute { kat.sil(k.substring(7)) } }; gerekeniYenile() }
        if (n.any { it.startsWith("kaynak:") || it.startsWith("gizli:") || it.startsWith("kilit:") || it.startsWith("ayar:") }) ana.post { katSurum++ }
        return true
    }
}
