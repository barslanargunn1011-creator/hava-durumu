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
    val ekler: List<File> = emptyList(), val yanitId: String = "", val referans: String = ""
)

enum class Sayfa { LISTE, HESAP_EKLE, AYAR }

/** Ekranların ortak durumu. Uygulama açık kaldıkça yaşar; ekran dönünce kaybolmaz. */
@SuppressLint("StaticFieldLeak") // yalnızca uygulama bağlamı tutulur
object M {
    lateinit var c: Context
    private val is_ = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var hesaplar by mutableStateOf<List<Hesap>>(emptyList())
    var secili by mutableStateOf<String?>(null)      // null: bütün hesaplar
    var kutu by mutableStateOf(Kutu.GELEN)
    var liste by mutableStateOf<List<Ileti>>(emptyList())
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
    private var okumaIsi: Job? = null

    fun baslat(ctx: Context) {
        if (::c.isInitialized) return
        c = ctx.applicationContext
        hesaplar = Hesaplar.oku(c)
        if (hesaplar.isEmpty()) sayfa = Sayfa.HESAP_EKLE else yenile()
    }

    fun hesap(id: String) = hesaplar.firstOrNull { it.id == id }
    fun mesaj(s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()
    private fun gorunen() = secili?.let { s -> hesaplar.filter { it.id == s } } ?: hesaplar

    fun sec(id: String?, k: Kutu) { secili = id; kutu = k; adet = 50; arama = ""; aramada = false; liste = emptyList(); yenile() }

    fun yenile() {
        listeIsi?.cancel()
        val hs = gorunen(); val k = kutu; val n = adet; val soz = arama.trim().takeIf { aramada && it.length >= 2 }
        if (hs.isEmpty()) return
        listeIsi = is_.launch {
            yukleniyor = true; hata = null
            if (soz == null && liste.isEmpty()) liste = withContext(Dispatchers.IO) { hs.flatMap { Onbellek.oku(c, it.id, k) } }.sortedByDescending { it.tarih }
            // Bir hesap hata verirse ötekiler yine görünür
            val sonuc = hs.map { h ->
                async(Dispatchers.IO) { h to runCatching { if (soz != null) Posta.ara(h, k, soz) else Posta.liste(h, k, n).also { Onbellek.yaz(c, h.id, k, it) } } }
            }.awaitAll()
            val eski = liste
            liste = sonuc.flatMap { (h, r) -> r.getOrElse { if (soz == null) eski.filter { it.hesap == h.id } else emptyList() } }.sortedByDescending { it.tarih }
            hata = sonuc.firstNotNullOfOrNull { (h, r) -> r.exceptionOrNull()?.let { (if (hs.size > 1) "${h.adres}: " else "") + Posta.hata(it) } }
            yukleniyor = false
        }
    }

    fun dahaFazla() { if (!yukleniyor && !aramada && liste.size >= adet) { adet += 50; yenile() } }

    fun ac(i: Ileti) {
        acik = i; govde = null; govdeHata = null
        Kontrol.kaldir(c, i)
        okumaIsi?.cancel()
        okumaIsi = is_.launch {
            val h = hesap(i.hesap) ?: return@launch
            val r = withContext(Dispatchers.IO) { runCatching { Posta.oku(h, i) } }
            r.onSuccess { govde = it; degistir(i) { x -> x.copy(okundu = true) } }.onFailure { govdeHata = Posta.hata(it) }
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

    fun gonder(t: Taslak) {
        val h = hesap(t.hesap) ?: return
        if (gonderiliyor) return
        gonderiliyor = true
        is_.launch {
            withContext(Dispatchers.IO) { runCatching { Posta.gonder(h, Gonderi(t.kime, t.bilgi, t.gizli, t.konu, t.metin, t.ekler, t.yanitId, t.referans)) } }
                .onSuccess { mesaj("Gönderildi"); taslak = null; File(c.cacheDir, "gonderilecek").deleteRecursively() }
                .onFailure { mesaj(if (it is javax.mail.internet.AddressException) "Alıcı adresi hatalı." else Posta.hata(it)) }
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
            sayfa = Sayfa.LISTE; Kontrol.kur(c); sec(null, Kutu.GELEN); bitti(null)
        }.onFailure { bitti(Posta.hata(it)) }
    } }

    fun kaydet(l: List<Hesap>) { hesaplar = l; Hesaplar.yaz(c, l) }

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
