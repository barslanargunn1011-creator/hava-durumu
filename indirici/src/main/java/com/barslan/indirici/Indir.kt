package com.barslan.indirici

import android.content.ContentValues
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** Bir indirme. [durum]: bekle, iniyor, duraklat, bitti, hata. */
data class Is(
    val id: String, val url: String, var ad: String, var toplam: Long = -1, var indi: Long = 0,
    var durum: String = "bekle", var hata: String = "", var uri: String = "", var hiz: Long = 0
)

/** Parçalı, duraklatılabilir, kuyruklu indirme motoru. */
object Indirici {
    val isler = mutableStateListOf<Is>()
    private val ana = Handler(Looper.getMainLooper())
    private val durdurulan = ConcurrentHashMap.newKeySet<String>()
    private val calisan = ConcurrentHashMap.newKeySet<String>()
    private const val EN_COK_ES = 3
    private const val PARCA_MAKS = 8
    private const val MB = 1024L * 1024L
    private lateinit var klasor: File
    private lateinit var dosya: File

    fun yukle(c: Context) {
        if (::klasor.isInitialized) return
        klasor = File(c.filesDir, "indirme").apply { mkdirs() }
        dosya = File(c.filesDir, "isler.json")
        if (dosya.exists()) runCatching {
            val a = JSONArray(dosya.readText())
            for (k in 0 until a.length()) {
                val o = a.getJSONObject(k)
                val d = o.getString("durum")
                isler.add(Is(o.getString("id"), o.getString("url"), o.getString("ad"), o.getLong("toplam"), o.getLong("indi"),
                    if (d == "bitti" || d == "hata") d else "duraklat", o.optString("hata"), o.optString("uri")))
            }
        }
    }

    private fun kaydet() {
        val a = JSONArray()
        isler.forEach { i -> a.put(JSONObject().put("id", i.id).put("url", i.url).put("ad", i.ad).put("toplam", i.toplam)
            .put("indi", i.indi).put("durum", i.durum).put("hata", i.hata).put("uri", i.uri)) }
        runCatching { dosya.writeText(a.toString()) }
    }

    private fun guncelle(id: String, f: (Is) -> Unit) {
        ana.post {
            val i = isler.firstOrNull { it.id == id } ?: return@post
            f(i)
            kaydet()
        }
    }

    /** Bağlantıyı kuyruğa ekler; yer doluysa sıraya girer. */
    fun ekle(c: Context, url: String): Boolean {
        yukle(c)
        val adres = url.trim()
        if (!adres.startsWith("http://") && !adres.startsWith("https://")) return false
        val ad = adres.substringBefore('?').substringAfterLast('/').ifBlank { "indirme" }
        isler.add(0, Is(UUID.randomUUID().toString(), adres, ad))
        kaydet()
        siradakiBaslat(c)
        return true
    }

    fun duraklat(id: String) {
        durdurulan.add(id)
        guncelle(id) { it.durum = "duraklat"; it.hiz = 0 }
    }

    fun devam(c: Context, id: String) {
        durdurulan.remove(id)
        guncelle(id) { it.durum = "bekle"; it.hata = "" }
        ana.postDelayed({ siradakiBaslat(c) }, 300)
    }

    fun sil(c: Context, id: String) {
        durdurulan.add(id)
        isler.removeAll { it.id == id }
        klasor.listFiles { f -> f.name.startsWith(id) }?.forEach { it.delete() }
        kaydet()
    }

    /** Bitmiş dosyayı açmak için Intent. */
    fun ac(c: Context, i: Is): android.content.Intent {
        val tip = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(i.ad.substringAfterLast('.', "").lowercase()) ?: "*/*"
        return android.content.Intent(android.content.Intent.ACTION_VIEW)
            .setDataAndType(android.net.Uri.parse(i.uri), tip)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Çalışan ve sıradaki indirme sayısı. */
    fun aktif(): Int = calisan.size + isler.count { it.durum == "bekle" && !calisan.contains(it.id) }

    /** Kuyruktaki boş yerlere yeni işler alır (ana iş parçacığında çağrılır). */
    private fun siradakiBaslat(c: Context) {
        if (aktif() > 0) IndirServisi.baslat(c)
        val bos = EN_COK_ES - calisan.size
        if (bos <= 0) return
        isler.filter { it.durum == "bekle" && !calisan.contains(it.id) }.take(bos).forEach { i ->
            calisan.add(i.id)
            val url = i.url; val id = i.id
            thread {
                try { indir(c, id, url) }
                catch (e: Exception) { if (!durdurulan.contains(id)) guncelle(id) { it.durum = "hata"; it.hata = e.message ?: "Bilinmeyen hata" } }
                finally { calisan.remove(id); ana.post { siradakiBaslat(c) } }
            }
        }
    }

    private fun baglan(url: String, aralik: String?): HttpURLConnection {
        val con = URL(url).openConnection() as HttpURLConnection
        con.setRequestProperty("User-Agent", "IndiriciBarslan/1.0")
        if (aralik != null) con.setRequestProperty("Range", aralik)
        con.connectTimeout = 15_000
        con.readTimeout = 30_000
        return con
    }

    private fun indir(c: Context, id: String, url: String) {
        // Sunucu parça (Range) destekliyor mu, dosya ne kadar?
        val prob = baglan(url, "bytes=0-0")
        val parcali = prob.responseCode == 206
        val toplam = if (parcali) prob.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L else prob.contentLengthLong
        val gelenAd = prob.getHeaderField("Content-Disposition")?.substringAfter("filename=", "")?.trim('"', ' ', ';')
        prob.disconnect()
        if (!gelenAd.isNullOrBlank()) guncelle(id) { it.ad = gelenAd }

        val parcaSayi = if (parcali && toplam > 0) (toplam / (2 * MB)).toInt().coerceIn(1, PARCA_MAKS) else 1
        val bas = LongArray(parcaSayi) { k -> if (parcaSayi == 1) 0L else k * toplam / parcaSayi }
        val bit = LongArray(parcaSayi) { k -> if (parcaSayi == 1) (if (toplam > 0) toplam - 1 else -1L) else (k + 1) * toplam / parcaSayi - 1 }
        val sayac = AtomicLongArray(parcaSayi)
        for (k in 0 until parcaSayi) sayac.set(k, File(klasor, "$id.s$k").let { if (it.exists()) it.length() else 0L })
        if (!parcali) { File(klasor, "$id.s0").let { f -> if (f.exists()) { f.delete(); sayac.set(0, 0) } } }
        guncelle(id) { it.toplam = toplam; it.durum = "iniyor" }

        val hata = AtomicReference<Throwable?>(null)
        val iscilar = (0 until parcaSayi).map { k -> thread { parcaIndir(id, url, k, bas[k], bit[k], parcali, sayac, hata) } }
        var sonBayt = 0L
        var sonZaman = System.currentTimeMillis()
        while (iscilar.any { it.isAlive }) {
            Thread.sleep(400)
            val indi = (0 until parcaSayi).sumOf { sayac.get(it) }
            val simdi = System.currentTimeMillis()
            val hiz = (indi - sonBayt) * 1000 / (simdi - sonZaman).coerceAtLeast(1)
            sonBayt = indi; sonZaman = simdi
            guncelle(id) { it.indi = indi; it.hiz = hiz }
        }
        iscilar.forEach { it.join() }
        if (durdurulan.contains(id)) { guncelle(id) { it.durum = "duraklat"; it.hiz = 0 }; return }
        hata.get()?.let { throw it }
        birlestir(c, id, parcaSayi)
    }

    private fun parcaIndir(id: String, url: String, k: Int, bas: Long, bit: Long, parcali: Boolean, sayac: AtomicLongArray, hata: AtomicReference<Throwable?>) {
        val dosyaK = File(klasor, "$id.s$k")
        for (deneme in 1..4) {
            try {
                val alinan = sayac.get(k)
                val beklenen = if (bit >= 0) bit - bas + 1 else -1L
                if (beklenen > 0 && alinan >= beklenen) return
                val aralik = if (parcali) "bytes=${bas + alinan}-${if (bit >= 0) bit.toString() else ""}" else null
                val con = baglan(url, aralik)
                val kod = con.responseCode
                if (kod != 200 && kod != 206) throw IOException("Sunucu hatası: $kod")
                con.inputStream.use { giris ->
                    FileOutputStream(dosyaK, true).use { cikis ->
                        val tampon = ByteArray(64 * 1024)
                        while (true) {
                            if (durdurulan.contains(id)) return
                            val n = giris.read(tampon)
                            if (n < 0) break
                            cikis.write(tampon, 0, n)
                            sayac.addAndGet(k, n.toLong())
                        }
                    }
                }
                if (beklenen > 0 && sayac.get(k) < beklenen) throw IOException("Bağlantı yarıda kaldı")
                return
            } catch (e: Exception) {
                if (durdurulan.contains(id)) return
                if (deneme == 4) { hata.compareAndSet(null, e); return }
                Thread.sleep(1500L * deneme)
            }
        }
    }

    /** Parçaları sırayla Downloads klasörüne yazar. */
    private fun birlestir(c: Context, id: String, parcaSayi: Int) {
        val i = isler.firstOrNull { it.id == id } ?: return
        val cv = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, i.ad)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw IOException("Kayıt yapılamadı")
        c.contentResolver.openOutputStream(uri)?.use { o ->
            for (k in 0 until parcaSayi) File(klasor, "$id.s$k").inputStream().use { it.copyTo(o) }
        }
        cv.clear()
        cv.put(MediaStore.Downloads.IS_PENDING, 0)
        c.contentResolver.update(uri, cv, null, null)
        for (k in 0 until parcaSayi) File(klasor, "$id.s$k").delete()
        guncelle(id) { it.durum = "bitti"; it.hiz = 0; it.uri = uri.toString(); it.indi = it.toplam.coerceAtLeast(it.indi) }
    }
}
