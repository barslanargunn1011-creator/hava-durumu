package com.barslan.eposta

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.mail.Flags
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Yazılmakta olan ileti. */
data class Taslak(
    val hesap: String, val kime: String = "", val bilgi: String = "", val gizli: String = "", val konu: String = "", val metin: String = "",
    val ekler: List<File> = emptyList(), val yanitId: String = "", val referans: String = "",
    // Sunucudaki bir taslak açıldıysa yeri; kaydedince ya da gönderince eskisi silinir
    val taslakKlasor: String = "", val taslakUid: Long = 0
) {
    fun gonderi() = Gonderi(kime, bilgi, gizli, konu, metin, ekler, yanitId, referans)
}

enum class Sayfa { LISTE, HESAP_EKLE, AYAR, TEMIZLIK }

/** Ekranların ortak durumu. Uygulama açık kaldıkça yaşar; ekran dönünce kaybolmaz. */
@SuppressLint("StaticFieldLeak") // yalnızca uygulama bağlamı tutulur
object M {
    lateinit var c: Context
    private val is_ = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var hesaplar by mutableStateOf<List<Hesap>>(emptyList())
    var secili by mutableStateOf<String?>(null)      // null: bütün hesaplar
    var kutu by mutableStateOf(Kutu.GELEN)
    var kategori by mutableStateOf<Kategori?>(null)
    var etiket by mutableStateOf<Triple<String, String, String>?>(null)      // hesap, klasör, görünen ad
    var etiketler by mutableStateOf<List<Triple<String, String, String>>?>(null)
    var giden by mutableStateOf<List<Bekleyen>>(emptyList())
    var geriAlinir by mutableStateOf<String?>(null)
    var liste by mutableStateOf<List<Ileti>>(emptyList())
    var gruplar by mutableStateOf<List<Grup>>(emptyList())
    var sayilar by mutableStateOf<Map<Kutu, Int>>(emptyMap())
    var yukleniyor by mutableStateOf(false)
    var hata by mutableStateOf<String?>(null)
    var arama by mutableStateOf("")
    var aramada by mutableStateOf(false)
    var acik by mutableStateOf<Ileti?>(null)
    var govde by mutableStateOf<Govde?>(null)
    var govdeHata by mutableStateOf<String?>(null)
    var taslak by mutableStateOf<Taslak?>(null)
    var gonderiliyor by mutableStateOf(false)
    var ekMesgul by mutableStateOf(false)
    var sayfa by mutableStateOf(Sayfa.LISTE)
    var adet by mutableIntStateOf(50)
    private var listeIsi: Job? = null
    /** Kutular arasında gezerken son hâli hemen görünsün; uygulama kapanınca silinir. */
    private val bellek = HashMap<List<Any?>, List<Ileti>>()
    private val govdeler = object : LinkedHashMap<String, Govde>(16, 0.75f, true) { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Govde>?) = size > 12 }
    private var okumaIsi: Job? = null

    fun baslat(ctx: Context) {
        if (::c.isInitialized) return
        c = ctx.applicationContext
        hesaplar = Hesaplar.oku(c)
        if (hesaplar.isEmpty()) sayfa = Sayfa.HESAP_EKLE else yenile()
        gidenDegisti()
    }

    fun hesap(id: String) = hesaplar.firstOrNull { it.id == id }
    fun mesaj(s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()
    private fun gorunen() = secili?.let { s -> hesaplar.filter { it.id == s } } ?: hesaplar

    val baslik get() = etiket?.third ?: kategori?.ad ?: kutu.ad
    fun gmailVar() = gorunen().any { it.gmail }

    fun sec(id: String?, k: Kutu, kat: Kategori? = null, et: Triple<String, String, String>? = null) { if (id != secili) { gruplar = emptyList(); sayilar = emptyMap() }; secili = id; kutu = k; kategori = kat; etiket = et; adet = 50; arama = ""; aramada = false; liste = emptyList(); yenile() }

    fun yenile() {
        listeIsi?.cancel()
        val kat = kategori; val et = etiket
        val hs = if (et != null) hesaplar.filter { it.id == et.first } else gorunen().filter { kat == null || it.gmail }
        val k = kutu; val n = adet; val soz = arama.trim().takeIf { aramada && it.length >= 2 }
        if (hs.isEmpty()) return
        val yer = listOf(secili, k, kat, et)
        if (soz == null && liste.isEmpty()) bellek[yer]?.let { liste = it }
        listeIsi = is_.launch {
            yukleniyor = true; hata = null
            if (soz == null && kat == null && et == null && liste.isEmpty()) liste = withContext(Dispatchers.IO) { hs.flatMap { Onbellek.oku(c, it.id, k) } }.sortedByDescending { it.tarih }
            // Bir hesap hata verirse ötekiler yine görünür
            val sonuc = hs.map { h ->
                async(Dispatchers.IO) { h to runCatching { when { soz != null -> Posta.ara(h, k, soz); et != null -> Posta.klasorListesi(h, et.second, n); kat != null -> Posta.kategori(h, kat, n); k == Kutu.GELEN && h.gmail -> runCatching { Posta.birincil(h, n) }.getOrNull()?.also { Onbellek.yaz(c, h.id, k, it) } ?: Posta.liste(h, k, n)
                    else -> Posta.liste(h, k, n).also { Onbellek.yaz(c, h.id, k, it) } } } }
            }.awaitAll()
            val eski = liste
            liste = sonuc.flatMap { (h, r) -> r.getOrElse { if (soz == null) eski.filter { it.hesap == h.id } else emptyList() } }.sortedByDescending { it.tarih }
            if (soz == null) bellek[yer] = liste
            if (k == Kutu.GELEN && soz == null) sayilariGetir()
            if (k == Kutu.GELEN && soz == null && kat == null && et == null) launch { val g = hs.filter { it.gmail }.map { h -> async(Dispatchers.IO) { runCatching { Posta.gruplar(h) }.getOrNull() } }.awaitAll(); if (g.all { it != null }) gruplar = g.filterNotNull().flatten().groupBy { it.kategori }.map { (g, l) -> Grup(g, l.sumOf { it.yeni }, l.maxOf { it.son }, l.flatMap { it.kimden }.distinct()) }.sortedByDescending { it.son } }
            hata = sonuc.firstNotNullOfOrNull { (h, r) -> r.exceptionOrNull()?.let { (if (hs.size > 1) "${h.adres}: " else "") + Posta.hata(it) } }
            yukleniyor = false
        }
    }

    /** Yan menü açılırken sayılar tazelenir. */
    fun sayilariGetir() { val hs = gorunen(); is_.launch { withContext(Dispatchers.IO) { runCatching { hs.map { Posta.sayilar(it) } } }.onSuccess { l -> sayilar = l.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() } } } }

    fun dahaFazla() { if (!yukleniyor && !aramada && liste.size >= adet) { adet += 50; yenile() } }

    /** Silmeden önce sorulacak gerçek sayı; listede yalnızca son 50 ileti görünür. */
    fun copSay(sonuc: (Int) -> Unit) { is_.launch { val hs = gorunen(); withContext(Dispatchers.IO) { runCatching { hs.sumOf { Posta.copSay(it) } } }.onSuccess(sonuc).onFailure { mesaj(Posta.hata(it)) } } }
    var bosaltiliyor by mutableStateOf(false)
    fun copBosalt() {
        if (bosaltiliyor) return
        bosaltiliyor = true; val hs = gorunen()
        is_.launch {
            val r = hs.map { h -> async(Dispatchers.IO) { runCatching { Posta.copBosalt(h) } } }.awaitAll()
            r.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { mesaj(Posta.hata(it)) } ?: mesaj("${r.sumOf { it.getOrDefault(0) }} e-posta kalıcı olarak silindi")
            bosaltiliyor = false; if (kutu == Kutu.COP) { secimTemizle(); if (r.all { it.isSuccess }) liste = emptyList(); yenile() }
        }
    }

    /** Arka planda yeni posta bulununca, liste açıksa tazelenir. */
    fun yeniGeldi() { is_.launch { if (::c.isInitialized && kutu == Kutu.GELEN && !aramada && etiket == null && !yukleniyor) yenile() } }

    fun etiketleriGetir() { is_.launch {
        etiketler = null
        etiketler = withContext(Dispatchers.IO) { hesaplar.flatMap { h -> runCatching { Posta.etiketler(h).map { Triple(h.id, it.first, it.second) } }.getOrDefault(emptyList()) } }
    } }

    fun etiketle(i: Ileti, klasor: String, ad: String) {
        val h = hesap(i.hesap) ?: return
        is_.launch { withContext(Dispatchers.IO) { runCatching { Posta.etiketle(h, i, klasor) } }
            .onSuccess { mesaj(if (h.gmail) "$ad etiketi eklendi" else "$ad klasörüne taşındı"); if (!h.gmail) { kapat(); yenile() } }.onFailure { mesaj(Posta.hata(it)) } }
    }

    fun ac(i: Ileti) {
        if (kutu == Kutu.TASLAK && !aramada) { taslakAc(i); return }
        acik = i; govde = null; govdeHata = null
        Kontrol.kaldir(c, i)
        okumaIsi?.cancel()
        govdeler[i.anahtar]?.let { govde = it; if (!i.okundu) bayrak(i, okundu = true); return }
        okumaIsi = is_.launch {
            val h = hesap(i.hesap) ?: return@launch
            val r = withContext(Dispatchers.IO) { runCatching { Posta.oku(h, i) } }
            r.onSuccess { govde = it; govdeler[i.anahtar] = it; degistir(i) { x -> x.copy(okundu = true) } }.onFailure { govdeHata = Posta.hata(it) }
        }
    }

    fun kapat() { okumaIsi?.cancel(); acik = null; govde = null; govdeHata = null }

    private fun degistir(i: Ileti, f: (Ileti) -> Ileti) {
        liste = liste.map { if (it.anahtar == i.anahtar) f(it) else it }
        acik?.let { if (it.anahtar == i.anahtar) acik = f(it) }
    }

    fun bayrak(i: Ileti, okundu: Boolean? = null, yildiz: Boolean? = null) {
        val h = hesap(i.hesap) ?: return
        degistir(i) { it.copy(okundu = okundu ?: it.okundu, yildiz = yildiz ?: it.yildiz) }
        is_.launch {
            withContext(Dispatchers.IO) { runCatching {
                okundu?.let { Posta.isaretle(h, i, Flags.Flag.SEEN, it) }
                yildiz?.let { Posta.isaretle(h, i, Flags.Flag.FLAGGED, it) }
            } }.onFailure { degistir(i) { _ -> i }; mesaj(Posta.hata(it)) }
        }
    }

    /** Listeden hemen kaldırır, sunucuda taşır; olmazsa geri koyar. */
    fun tasi(i: Ileti, hedef: Kutu, bilgi: String) = cikar(i, bilgi) { h -> Posta.tasi(h, i, hedef) }
    fun kaliciSil(i: Ileti) = cikar(i, "Kalıcı olarak silindi") { h -> Posta.kaliciSil(h, i) }

    // ---- Toplu seçim (uzun basınca) ----

    var secilenler by mutableStateOf<Set<String>>(emptySet())

    fun secimAc(i: Ileti) { secilenler = secilenler + i.anahtar }
    fun secimDegistir(i: Ileti) { secilenler = if (i.anahtar in secilenler) secilenler - i.anahtar else secilenler + i.anahtar }
    fun secimTemizle() { secilenler = emptySet() }

    /** Seçilenleri siler: çöp kutusundakiler kalıcı silinir, diğerleri çöpe taşınır. */
    fun topluSil() = toplu("kalıcı olarak silindi", { h, k, u -> Posta.topluKaliciSil(h, k, u) })
    fun hepsiniSec(l: Set<String>) { secilenler = l }
    fun topluTasi(hedef: Kutu) = toplu(when (hedef) { Kutu.COP -> "çöp kutusuna taşındı"; Kutu.ARSIV -> "arşivlendi"; Kutu.SPAM -> "spam kutusuna taşındı"; else -> "gelen kutusuna taşındı" }, { h, k, u -> Posta.topluTasi(h, k, u, hedef) })
    /** Seçilenleri okundu/okunmadı ya da yıldızlı/yıldızsız yapar. */
    fun topluBayrak(okundu: Boolean? = null, yildiz: Boolean? = null) {
        val s = liste.filter { it.anahtar in secilenler }; secimTemizle(); if (s.isEmpty()) return
        val a = s.map { it.anahtar }.toSet(); liste = liste.map { if (it.anahtar in a) it.copy(okundu = okundu ?: it.okundu, yildiz = yildiz ?: it.yildiz) else it }
        is_.launch { withContext(Dispatchers.IO) { runCatching { s.groupBy { it.hesap to it.klasor }.forEach { (y, l) -> hesap(y.first)?.let { h -> val u = l.map { x -> x.uid }; okundu?.let { Posta.topluBayrak(h, y.second, u, Flags.Flag.SEEN, it) }; yildiz?.let { Posta.topluBayrak(h, y.second, u, Flags.Flag.FLAGGED, it) } } } } }
            .onSuccess { if (okundu == true) s.forEach { Kontrol.kaldir(c, it) } }.onFailure { mesaj(Posta.hata(it)); yenile() } }
    }
    /** Seçilenler listeden hemen kalkar, sunucuda tek seferde işlenir; olmazsa geri gelir. */
    private fun toplu(bilgi: String, yap: (Hesap, String, List<Long>) -> Unit) {
        val s = liste.filter { it.anahtar in secilenler }; secimTemizle(); if (s.isEmpty()) return
        val a = s.map { it.anahtar }.toSet(); liste = liste.filter { it.anahtar !in a }
        is_.launch {
            withContext(Dispatchers.IO) { runCatching { s.groupBy { it.hesap to it.klasor }.forEach { (y, l) -> hesap(y.first)?.let { yap(it, y.second, l.map { x -> x.uid }) } } } }
                .onSuccess { s.forEach { Kontrol.kaldir(c, it) }; mesaj("${s.size} e-posta $bilgi"); if (!aramada) yenile() }
                .onFailure { mesaj(Posta.hata(it)); yenile() }
        }
    }

    private fun cikar(i: Ileti, bilgi: String, yap: (Hesap) -> Unit) {
        val h = hesap(i.hesap) ?: return
        liste = liste.filter { it.anahtar != i.anahtar }
        if (acik?.anahtar == i.anahtar) kapat()
        is_.launch {
            withContext(Dispatchers.IO) { runCatching { yap(h) } }
                .onSuccess { Kontrol.kaldir(c, i); mesaj(bilgi) }
                .onFailure { liste = (liste + i).distinctBy { x -> x.anahtar }.sortedByDescending { x -> x.tarih }; mesaj(Posta.hata(it)) }
        }
    }

    // ---- Yazma ----

    fun yeni(kime: String = "", konu: String = "", metin: String = "", ekler: List<File> = emptyList(), bilgi: String = "", gizli: String = "") {
        val h = hesap(secili.orEmpty()) ?: hesaplar.firstOrNull() ?: return
        taslak = Taslak(h.id, kime, bilgi, gizli, konu, metin + imza(h), ekler)
    }

    private fun imza(h: Hesap) = if (h.imza.isBlank()) "" else "\n\n${h.imza}"

    fun yanitla(i: Ileti, g: Govde, herkese: Boolean) {
        val h = hesap(i.hesap) ?: return
        val kime = if (i.kimdenAdres.equals(h.adres, true)) g.kime else g.yanit
        val bilgi = if (!herkese) emptyList() else (g.kime + g.bilgi).distinct().filter { a -> !a.equals(h.adres, true) && kime.none { it.equals(a, true) } }
        taslak = Taslak(h.id, kime.joinToString(", "), bilgi.joinToString(", "), "", onek("Re: ", i.konu),
            imza(h) + "\n\n${tamTarih(i.tarih)}, ${i.kimden} yazdı:\n" + duzMetin(g).lines().joinToString("\n") { "> $it" }, emptyList(), g.mesajId, g.referans)
    }

    fun ilet(i: Ileti, g: Govde) {
        val h = hesap(i.hesap) ?: return
        val metin = imza(h) + "\n\n---------- İletilen e-posta ----------\nKimden: ${i.kimden} <${i.kimdenAdres}>\nTarih: ${tamTarih(i.tarih)}\nKonu: ${i.konu}\nKime: ${g.kime.joinToString(", ")}\n\n" + duzMetin(g)
        if (g.ekler.isEmpty()) { taslak = Taslak(h.id, konu = onek("Fwd: ", i.konu), metin = metin); return }
        is_.launch {
            ekMesgul = true; mesaj("Ekler hazırlanıyor")
            withContext(Dispatchers.IO) { runCatching { g.ekler.map { e -> Posta.ekIndir(h, i, e, ekDosyasi(e.ad)) } } }
                .onSuccess { taslak = Taslak(h.id, konu = onek("Fwd: ", i.konu), metin = metin, ekler = it) }.onFailure { mesaj(Posta.hata(it)) }
            ekMesgul = false
        }
    }

    private fun onek(o: String, konu: String) = if (konu.startsWith(o, true)) konu else o + konu
    private fun duzMetin(g: Govde) = g.duz.ifEmpty { android.text.Html.fromHtml(g.html.orEmpty().replace(Regex("(?is)<(style|script|head).*?</\\1>"), ""), 0).toString().trim() }

    // ---- Temizlik ve abonelikler ----

    var gonderenler by mutableStateOf<List<Gonderen>?>(null)
    var temizleniyor by mutableStateOf<String?>(null)
    var cikilan by mutableStateOf<Set<String>>(emptySet())

    fun gonderenleriGetir() { is_.launch {
        gonderenler = null
        val r = gorunen().map { h -> async(Dispatchers.IO) { runCatching { Posta.gonderenler(h) } } }.awaitAll()
        r.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { mesaj(Posta.hata(it)) }
        gonderenler = r.flatMap { it.getOrDefault(emptyList()) }.sortedByDescending { it.sayi }
    } }

    /** Silmeden önce gerçek sayıyı sunucudan sorar. */
    fun gonderenSay(hesapId: String, adres: String, sonuc: (Int?) -> Unit) {
        val h = hesap(hesapId) ?: return
        is_.launch { withContext(Dispatchers.IO) { runCatching { Posta.gonderenSay(h, adres) } }.onSuccess { sonuc(it) }.onFailure { mesaj(Posta.hata(it)); sonuc(null) } }
    }

    fun gonderenTemizle(hesapId: String, adres: String) {
        val h = hesap(hesapId) ?: return
        if (temizleniyor != null) return
        temizleniyor = adres
        is_.launch {
            withContext(Dispatchers.IO) { runCatching { Posta.gonderenTemizle(h, adres) } }.onSuccess { n ->
                mesaj("$n e-posta çöp kutusuna taşındı")
                gonderenler = gonderenler?.filter { !(it.hesap == hesapId && it.adres.equals(adres, true)) }
                if (acik?.kimdenAdres.equals(adres, true)) kapat()
                yenile()
            }.onFailure { mesaj(Posta.hata(it)) }
            temizleniyor = null
        }
    }

    fun abonelikBitir(hesapId: String, adres: String, x: Cikis) {
        val h = hesap(hesapId) ?: return
        is_.launch {
            withContext(Dispatchers.IO) { runCatching { Posta.abonelikBitir(h, x) } }.onSuccess { oldu ->
                if (oldu) { cikilan = cikilan + adres.lowercase(); mesaj("Abonelikten çıkma isteği gönderildi") } else siteyiAc(x)
            }.onFailure { if (x.adres != null) siteyiAc(x) else mesaj(Posta.hata(it)) }
        }
    }

    private fun siteyiAc(x: Cikis) {
        mesaj("Çıkmak için açılan sayfada onayla")
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(x.adres)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { mesaj("Sayfa açılamadı") }
    }

    // ---- Taslaklar ----

    private fun taslakAc(i: Ileti) {
        val h = hesap(i.hesap) ?: return
        if (ekMesgul) return
        is_.launch {
            ekMesgul = true
            withContext(Dispatchers.IO) { runCatching {
                val g = Posta.oku(h, i)
                Taslak(h.id, g.kime.joinToString(", "), g.bilgi.joinToString(", "), g.gizli.joinToString(", "), if (i.konu == "(konu yok)") "" else i.konu, duzMetin(g),
                    g.ekler.map { e -> Posta.ekIndir(h, i, e, ekDosyasi(e.ad)) }, g.yanitId, g.referans, i.klasor, i.uid)
            } }.onSuccess { taslak = it }.onFailure { mesaj(Posta.hata(it)) }
            ekMesgul = false
        }
    }

    fun taslakKaydet(t: Taslak) {
        val h = hesap(t.hesap) ?: return
        if (gonderiliyor) return
        gonderiliyor = true
        is_.launch {
            withContext(Dispatchers.IO) { runCatching { Posta.taslakKaydet(h, t.gonderi(), t.taslakKlasor, t.taslakUid) } }
                .onSuccess { mesaj("Taslaklar'a kaydedildi"); birak(); if (kutu == Kutu.TASLAK) yenile() }
                .onFailure { mesaj("Taslak kaydedilemedi. " + Posta.hata(it)) }
            gonderiliyor = false
        }
    }

    /** Yazma ekranını kapatır; yarım kalan yazının telefondaki kopyası da silinir. */
    fun birak() { taslak = null; kurtarma().delete() }

    private fun kurtarma() = File(c.filesDir, "yarim.json")
    /** Uygulama kapanırsa yazılan kaybolmasın. */
    fun sakla(t: Taslak) { is_.launch(Dispatchers.IO) { runCatching { if (taslak != null) kurtarma().writeText(Giden.yaz(t).toString()) } } }
    fun kurtar() {
        if (taslak != null || !kurtarma().exists()) return
        runCatching { Giden.oku(org.json.JSONObject(kurtarma().readText())) }.getOrNull()?.takeIf { hesap(it.hesap) != null }?.let { taslak = it; mesaj("Yarım kalan e-postan açıldı") }
    }

    // ---- Gönderme ----

    fun gidenDegisti() { if (::c.isInitialized) is_.launch { giden = withContext(Dispatchers.IO) { Giden.liste(c) }.filter { it.id != geriAlinir } } }

    fun geriAl(id: String) { is_.launch {
        val t = withContext(Dispatchers.IO) { runCatching { Giden.geriAl(c, id) }.getOrNull() }
        if (geriAlinir == id) geriAlinir = null
        if (t != null) taslak = t else mesaj("E-posta gönderilmiş, geri alınamadı")
        gidenDegisti()
    } }

    /** [zaman] verilmezse kısa bir geri alma süresinden sonra gönderilir. */
    fun gonder(t: Taslak, zaman: Long? = null) {
        if (hesap(t.hesap) == null || gonderiliyor) return
        gonderiliyor = true
        is_.launch {
            withContext(Dispatchers.IO) { runCatching {
                // Hatalı adres şimdi söylenir, gönderim anında değil
                javax.mail.internet.InternetAddress.parse(listOf(t.kime, t.bilgi, t.gizli).map { it.replace(';', ',').trim().trim(',', ' ') }.filter { it.isNotEmpty() }.joinToString(","), false).forEach { it.validate() }
                Giden.ekle(c, t, zaman ?: (System.currentTimeMillis() + Giden.GERI_AL))
            } }
                .onSuccess { id ->
                    birak(); File(c.cacheDir, "gonderilecek").deleteRecursively()
                    if (zaman != null) { mesaj("Gönderim zamanlandı: ${tamTarih(zaman)}"); gidenDegisti() }
                    else { geriAlinir = id; launch { kotlinx.coroutines.delay(Giden.GERI_AL); if (geriAlinir == id) geriAlinir = null; gidenDegisti() } }
                }
                .onFailure { mesaj(Posta.hata(it)) }
            gonderiliyor = false
        }
    }

    private fun ekDosyasi(ad: String): File {
        val temiz = ad.replace(Regex("[/\\\\:*?\"<>|\\p{Cntrl}]"), "_").trim('.', ' ').ifEmpty { "ek" }
        return File(File(c.cacheDir, "gonderilecek/${System.nanoTime()}").apply { mkdirs() }, temiz)
    }

    /** Seçilen ya da paylaşılan dosyayı, gönderilene kadar uygulamanın içine kopyalar. */
    fun kopyala(u: Uri): File? = runCatching {
        val ad = c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: u.lastPathSegment ?: "ek"
        ekDosyasi(ad).also { f -> c.contentResolver.openInputStream(u)!!.use { g -> f.outputStream().use { g.copyTo(it) } } }
    }.getOrNull()

    fun ekEkle(us: List<Uri>) { is_.launch {
        ekMesgul = true
        val l = withContext(Dispatchers.IO) { us.mapNotNull { kopyala(it) } }
        if (l.size < us.size) mesaj("Bazı dosyalar eklenemedi")
        taslak = taslak?.let { it.copy(ekler = it.ekler + l) }
        ekMesgul = false
    } }

    /** Eki İndirilenler'e kaydeder ve açar. */
    fun ekAc(i: Ileti, e: Ek) {
        val h = hesap(i.hesap) ?: return
        if (ekMesgul) return
        is_.launch {
            ekMesgul = true; mesaj("İndiriliyor: ${e.ad}")
            withContext(Dispatchers.IO) { runCatching {
                val f = Posta.ekIndir(h, i, e, ekDosyasi(e.ad))
                val tur = if (e.tur == "application/octet-stream") Posta.turBul(e.ad) else e.tur
                val u = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, f.name); put(MediaStore.Downloads.MIME_TYPE, tur)
                })!!
                c.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
                f.parentFile?.deleteRecursively()
                u to tur
            } }.onSuccess { (u, tur) ->
                val ac = Intent(Intent.ACTION_VIEW).setDataAndType(u, tur).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { c.startActivity(ac) }.onSuccess { mesaj("İndirilenler'e kaydedildi") }.onFailure { mesaj("İndirilenler'e kaydedildi. Açacak uygulama yok.") }
            }.onFailure { mesaj(Posta.hata(it)) }
            ekMesgul = false
        }
    }

    // ---- Hesaplar ----

    fun hesapEkle(h: Hesap, bitti: (String?) -> Unit) { is_.launch {
        withContext(Dispatchers.IO) { runCatching { Posta.dene(h) } }.onSuccess {
            kaydet(hesaplar.filter { !it.adres.equals(h.adres, true) } + h)
            sayfa = Sayfa.LISTE; Kontrol.kur(c); Dinle.baslat(c); sec(null, Kutu.GELEN); bitti(null)
        }.onFailure { bitti(Posta.hata(it)) }
    } }

    fun kaydet(l: List<Hesap>) { hesaplar = l; Hesaplar.yaz(c, l); Dinle.baslat(c) }

    fun hesapSil(h: Hesap) {
        kaydet(hesaplar.filter { it.id != h.id })
        is_.launch(Dispatchers.IO) { Posta.kopar(h.id); Onbellek.sil(c, h.id) }
        if (hesaplar.isEmpty()) { liste = emptyList(); sayfa = Sayfa.HESAP_EKLE } else sec(null, Kutu.GELEN)
    }
}

private val tr = Locale("tr", "TR")
fun kisaTarih(t: Long): String {
    val z = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()); val b = java.time.LocalDate.now()
    return when {
        z.toLocalDate() == b -> z.format(DateTimeFormatter.ofPattern("HH:mm"))
        z.toLocalDate() == b.minusDays(1) -> "Dün"
        z.year == b.year -> z.format(DateTimeFormatter.ofPattern("d MMM", tr))
        else -> z.format(DateTimeFormatter.ofPattern("d.MM.yyyy"))
    }
}
fun tamTarih(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM yyyy HH:mm", tr))
fun boyut(b: Long) = when { b >= 1_048_576 -> "%.1f MB".format(tr, b / 1_048_576.0); b >= 1024 -> "${b / 1024} KB"; else -> "$b B" }
