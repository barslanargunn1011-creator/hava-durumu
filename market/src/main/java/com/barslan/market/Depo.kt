package com.barslan.market

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

const val TARAYICI = "MarketFiyatlari/1.0 (Android)"
class Konum(val ad: String, val lat: Double, val lon: Double)
/** Hazır semtler; uygulama ilkiyle açılır. */
val SEMTLER = listOf(Konum("Karakaya", 40.0395, 32.8485), Konum("Pursaklar", 40.0390, 32.9000), Konum("Keçiören", 39.9795, 32.8670), Konum("Altındağ", 39.9560, 32.8770), Konum("Yenimahalle", 39.9650, 32.8110), Konum("Etlik", 39.9680, 32.8390), Konum("Kızılay", 39.9208, 32.8541), Konum("Mamak", 39.9420, 32.9230), Konum("Batıkent", 39.9680, 32.7300), Konum("Etimesgut", 39.9570, 32.6780), Konum("Sincan", 39.9660, 32.5770), Konum("Gölbaşı", 39.7890, 32.8080))

/** Fiyatlar: TÜBİTAK BİLGEM'in herkese açık Market Fiyatı servisi (marketfiyati.org.tr). Belgelenmemiştir, habersiz değişebilir. */
object Servis {
    private const val ADRES = "https://api.marketfiyati.org.tr/api/v2/"
    class Hata(m: String) : IOException(m)

    private fun sor(yol: String, g: JSONObject): String {
        val c = URL(ADRES + yol).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 12_000; c.readTimeout = 20_000; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Accept", "application/json"); c.setRequestProperty("User-Agent", TARAYICI)
            c.outputStream.use { it.write(g.toString().toByteArray()) }
            if (c.responseCode == 429) throw Hata("Fiyat servisi şu an yoğun, biraz sonra yeniden dene")
            if (c.responseCode != 200) throw Hata("Fiyat servisi yanıt vermedi (${c.responseCode})")
            return c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
        } catch (e: Hata) { throw e } catch (e: IOException) { throw Hata("İnternete bağlanılamadı") } finally { c.disconnect() }
    }

    fun subeler(k: Konum, km: Int): List<Sube> = JSONArray(sor("nearest", JSONObject().put("latitude", k.lat).put("longitude", k.lon).put("distance", km))).let { a ->
        List(a.length()) { a.getJSONObject(it) }.map { Sube(it.getString("id"), it.optString("sellerName"), it.optString("marketName"), it.optDouble("distance", 0.0)) } }

    /** Şube listesi boş gönderilirse servis konumu yok sayıp İstanbul fiyatı döndürüyor; bu yüzden önce şubeler alınır. */
    private fun taban(k: Konum, km: Int, s: List<Sube>) = JSONObject().put("latitude", k.lat).put("longitude", k.lon).put("distance", km).put("depots", JSONArray(s.map { it.id }))
    fun ara(q: String, sayfa: Int, k: Konum, km: Int, s: List<Sube>): Pair<List<Urun>, Int> { val o = JSONObject(sor("search", taban(k, km, s).put("keywords", q).put("pages", sayfa).put("size", 24))); return urunler(o) to o.optInt("numberOfFound") }
    fun tek(id: String, k: Konum, km: Int, s: List<Sube>): Urun? = urunler(JSONObject(sor("searchByIdentity", taban(k, km, s).put("identity", id).put("identityType", "id").put("keywords", "")))).firstOrNull { it.id == id }
    fun benzer(u: Urun, k: Konum, km: Int, s: List<Sube>) = urunler(JSONObject(sor("searchSmilarProduct", taban(k, km, s).put("id", u.id).put("keywords", u.ad)))).filter { it.id != u.id && it.enUcuz != null }.take(12)

    private fun urunler(o: JSONObject): List<Urun> { val a = o.optJSONArray("content") ?: return emptyList(); return List(a.length()) { a.optJSONObject(it) }.filterNotNull().mapNotNull { runCatching { urun(it) }.getOrNull() } }
    private fun yazi(o: JSONObject, k: String) = if (o.isNull(k)) "" else o.optString(k)
    private fun urun(o: JSONObject): Urun { val a = o.optJSONArray("productDepotInfoList") ?: JSONArray()
        return Urun(o.getString("id"), yazi(o, "title"), yazi(o, "brand"), yazi(o, "imageUrl"), yazi(o, "refinedVolumeOrWeight").ifEmpty { yazi(o, "refinedQuantityUnit") }, List(a.length()) { a.getJSONObject(it) }.map { f ->
            val p = f.optDouble("price", 0.0); val e = f.optDouble("discountlessPrice", 0.0)
            Fiyat(yazi(f, "marketAdi"), yazi(f, "depotName"), yazi(f, "depotId"), if (p.isNaN()) 0.0 else p, if (e.isNaN() || e <= p) 0.0 else e, yazi(f, "unitPrice"), f.optDouble("unitPriceValue", 0.0).let { if (it.isNaN()) 0.0 else it }, f.optDouble("latitude", 0.0), f.optDouble("longitude", 0.0), yazi(f, "indexTime")) }) }
}

/** Uygulamanın kaydı ve durumu; dosyada tek JSON. */
object Depo {
    private lateinit var dosya: AtomicFile
    var konum by mutableStateOf<Konum?>(SEMTLER[0]); private set
    var km by mutableStateOf(5); private set
    var takip by mutableStateOf<List<Takip>>(emptyList()); private set
    var sepet by mutableStateOf<List<Kalem>>(emptyList()); private set
    var aranan by mutableStateOf<List<String>>(emptyList()); private set
    /** Takip ve sepetin son fiyat yenilemesi (ms). */
    var yenilendi by mutableStateOf(0L); private set
    private var subeler: List<Sube> = emptyList(); private var subeZaman = 0L

    @Synchronized fun kur(c: Context) {
        if (::dosya.isInitialized) return
        dosya = AtomicFile(File(c.applicationContext.filesDir, "veri.json"))
        runCatching { val o = JSONObject(String(dosya.readFully()))
            o.optJSONObject("konum")?.let { konum = Konum(it.getString("ad"), it.getDouble("lat"), it.getDouble("lon")) }; km = o.optInt("km", 5); yenilendi = o.optLong("yenilendi")
            takip = dizi(o.optJSONArray("takip")).map { Takip(oku(it.getJSONObject("u")), it.getDouble("ilk"), it.optDouble("hedef", 0.0), dizi2(it.optJSONArray("g")), it.optDouble("b", 0.0)) }
            sepet = dizi(o.optJSONArray("sepet")).map { Kalem(oku(it.getJSONObject("u")), it.getInt("n")) }
            aranan = o.optJSONArray("aranan")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty() }
    }
    private fun dizi(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getJSONObject(it) }
    private fun dizi2(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getJSONArray(it).let { x -> x.getLong(0) to x.getDouble(1) } }
    private fun yaz(u: Urun) = JSONObject().put("id", u.id).put("ad", u.ad).put("m", u.marka).put("r", u.resim).put("q", u.miktar).put("f", JSONArray(u.fiyatlar.map { JSONArray(listOf(it.market, it.sube, it.subeId, it.fiyat, it.eski, it.birim, it.birimDeger, it.lat, it.lon, it.zaman)) }))
    private fun oku(o: JSONObject) = Urun(o.getString("id"), o.getString("ad"), o.optString("m"), o.optString("r"), o.optString("q"), o.getJSONArray("f").let { a -> List(a.length()) { a.getJSONArray(it) }.map { x -> Fiyat(x.getString(0), x.getString(1), x.getString(2), x.getDouble(3), x.getDouble(4), x.getString(5), x.getDouble(6), x.getDouble(7), x.getDouble(8), x.getString(9)) } })
    @Synchronized private fun kaydet() {
        val o = JSONObject().put("km", km).put("yenilendi", yenilendi).put("aranan", JSONArray(aranan))
        konum?.let { o.put("konum", JSONObject().put("ad", it.ad).put("lat", it.lat).put("lon", it.lon)) }
        o.put("takip", JSONArray(takip.map { JSONObject().put("u", yaz(it.urun)).put("ilk", it.ilk).put("hedef", it.hedef).put("b", it.bildirilen).put("g", JSONArray(it.gecmis.map { g -> JSONArray(listOf(g.first, g.second)) })) }))
        o.put("sepet", JSONArray(sepet.map { JSONObject().put("u", yaz(it.urun)).put("n", it.adet) }))
        val s = dosya.startWrite(); try { s.write(o.toString().toByteArray()); dosya.finishWrite(s) } catch (e: Exception) { dosya.failWrite(s) }
    }
    fun konumYaz(k: Konum) { konum = k; subeler = emptyList(); yenilendi = 0; kaydet() }
    fun kmYaz(n: Int) { km = n; subeler = emptyList(); yenilendi = 0; kaydet() }
    fun arandi(q: String) { aranan = (listOf(q) + aranan.filter { !it.equals(q, true) }).take(8); kaydet() }
    fun arananSil() { aranan = emptyList(); kaydet() }

    /** Yakındaki şubeler; yarım gün saklanır. Ağ ister. */
    @Synchronized fun subeler(): List<Sube> {
        val k = konum ?: throw Servis.Hata("Önce konumunu seç")
        if (subeler.isEmpty() || System.currentTimeMillis() - subeZaman > 12 * 3_600_000L) { subeler = Servis.subeler(k, km); subeZaman = System.currentTimeMillis() }
        if (subeler.isEmpty()) throw Servis.Hata("$km km içinde market bulunamadı. Ayarlar'dan mesafeyi artır.")
        return subeler
    }
    fun mesafe(id: String) = subeler.firstOrNull { it.id == id }?.metre
    fun ara(q: String, sayfa: Int) = Servis.ara(q, sayfa, konum ?: throw Servis.Hata("Önce konumunu seç"), km, subeler())
    fun benzer(u: Urun) = Servis.benzer(u, konum!!, km, subeler())

    private fun gun() = LocalDate.now().toEpochDay()
    fun takipte(id: String) = takip.firstOrNull { it.urun.id == id }
    fun takipEt(u: Urun) { val f = u.enUcuz?.fiyat ?: return; if (takipte(u.id) == null) { takip = listOf(Takip(u, f, gecmis = listOf(gun() to f))) + takip; kaydet() } }
    fun takipBirak(id: String) { takip = takip.filter { it.urun.id != id }; kaydet() }
    fun hedef(id: String, h: Double) { takip = takip.map { if (it.urun.id == id) it.copy(hedef = h, bildirilen = 0.0) else it }; kaydet() }
    fun adet(u: Urun, n: Int) { sepet = if (n <= 0) sepet.filter { it.urun.id != u.id } else if (sepet.any { it.urun.id == u.id }) sepet.map { if (it.urun.id == u.id) Kalem(u, n) else it } else sepet + Kalem(u, n); kaydet() }
    fun sepetBosalt() { sepet = emptyList(); kaydet() }

    /** Takip ve sepetteki fiyatları tazeler; servisi yormamak için tek tek ve aralıklı sorar. Dönen: bildirilecekler (ürün adı, yazı). */
    fun yenile(): List<Pair<Urun, String>> {
        val k = konum ?: return emptyList(); val idler = (takip.map { it.urun.id } + sepet.map { it.urun.id }).distinct(); if (idler.isEmpty()) return emptyList()
        val s = subeler(); val yeni = HashMap<String, Urun>()
        for ((i, id) in idler.withIndex()) { if (i > 0) Thread.sleep(350); Servis.tek(id, k, km, s)?.let { if (it.enUcuz != null) yeni[id] = it } }
        val b = ArrayList<Pair<Urun, String>>()
        synchronized(this) {
            takip = takip.map { t -> val u = yeni[t.urun.id] ?: return@map t; val (y, yazi) = t.yenile(u, gun()); if (yazi != null) b += u to yazi; y }
            sepet = sepet.map { x -> yeni[x.urun.id]?.let { Kalem(it, x.adet) } ?: x }
            yenilendi = System.currentTimeMillis(); kaydet()
        }
        return b
    }
}
