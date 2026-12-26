package com.barslan.ankara

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Favoriler, ev/iş ve son aramalar; yalnızca telefonda durur. */
object Depo {
    private lateinit var p: SharedPreferences
    var duraklar by mutableStateOf<List<Durak>>(emptyList()); private set
    var hatlar by mutableStateOf<List<Pair<String, String>>>(emptyList()); private set
    var ev by mutableStateOf<Yer?>(null); private set
    var isYeri by mutableStateOf<Yer?>(null); private set
    var sonlar by mutableStateOf<List<Yer>>(emptyList()); private set

    var rotalar by mutableStateOf<List<FavRota>>(emptyList()); private set
    /** 0: sistem, 1: açık, 2: koyu */
    var tema by mutableStateOf(0); private set
    var arka by mutableStateOf(0); private set
    var harita3b by mutableStateOf(true); private set
    var kart by mutableStateOf(Kart.TAM); private set
    /** Kullanıcının elle düzelttiği ücretler; yoksa null. */
    var ozelBinis by mutableStateOf<Double?>(null); private set
    var ozelAktarma by mutableStateOf<Double?>(null); private set
    /** Kullanıcının yazdığı tutardan yürütülen tahmini bakiye; null: hiç yazılmadı. */
    var bakiye by mutableStateOf<Double?>(null); private set
    var hareketler by mutableStateOf<List<Hareket>>(emptyList()); private set
    var otoDus by mutableStateOf(true); private set
    var abonmanSon by mutableStateOf<String?>(null); private set
    var uyariDurak by mutableStateOf(1); private set
    var sonDk by mutableStateOf(20); private set

    /** Uygulamanın gördüğü son yer; widget'lar arka planda konum isteyemediği için bunu kullanır. */
    val sonKonum: Nokta? get() = p.getString("sonKonum", null)?.split(' ')?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 2 }?.let { Nokta(it[0], it[1]) }
    fun sonKonumYap(n: Nokta) { if (::p.isInitialized) p.edit().putString("sonKonum", "${n.lat} ${n.lng}").apply() }

    @Synchronized
    fun hazirla(c: Context) {
        if (::p.isInitialized) return
        p = c.applicationContext.getSharedPreferences("ankara", Context.MODE_PRIVATE)
        duraklar = liste("duraklar") { Durak(it.getString("no"), it.getString("ad")) }
        hatlar = liste("hatlar") { it.getString("kod") to it.getString("ad") }
        sonlar = liste("sonlar", ::yer)
        ev = tek("ev"); isYeri = tek("is")
        rotalar = liste("rotalar") { FavRota(it.optJSONObject("bas")?.let(::yer), yer(it.getJSONObject("son"))) }
        bakiye = p.getString("bakiye", null)?.toDoubleOrNull(); otoDus = p.getBoolean("otoDus", true); abonmanSon = p.getString("abonman", null)
        hareketler = liste("hareketler") { Hareket(it.getString("ad"), it.getDouble("t"), it.getLong("z")) }
        arka = p.getInt("arka", 0); tema = p.getInt("tema", 0); harita3b = p.getBoolean("3b", true); uyariDurak = p.getInt("uyari", 1); sonDk = p.getInt("sonDk", 20)
        kart = Kart.entries.firstOrNull { it.name == p.getString("kart", null) } ?: Kart.TAM
        ozelBinis = p.getString("binis", null)?.toDoubleOrNull(); ozelAktarma = p.getString("aktarma", null)?.toDoubleOrNull()
    }

    fun durakDegistir(d: Durak) {
        duraklar = if (duraklar.any { it.no == d.no }) duraklar.filter { it.no != d.no } else duraklar + Durak(d.no, d.ad)
        yaz("duraklar", duraklar) { JSONObject().put("no", it.no).put("ad", it.ad) }
    }

    fun hatDegistir(kod: String, ad: String) {
        hatlar = if (hatlar.any { it.first == kod }) hatlar.filter { it.first != kod } else hatlar + (kod to ad)
        yaz("hatlar", hatlar) { JSONObject().put("kod", it.first).put("ad", it.second) }
    }

    fun rotaDegistir(r: FavRota) {
        rotalar = if (rotalar.any { it.ayni(r) }) rotalar.filter { !it.ayni(r) } else rotalar + r
        yaz("rotalar", rotalar) { JSONObject().put("bas", it.bas?.let(::json)).put("son", json(it.son)) }
    }
    fun temaYap(i: Int) { tema = i; p.edit().putInt("tema", i).apply() }
    fun bakiyeYap(b: Double) { bakiye = b; p.edit().putString("bakiye", b.toString()).apply() }
    fun hareketEkle(ad: String, tutar: Double) {
        val b = bakiye ?: return
        bakiyeYap(Math.round((b + tutar) * 100) / 100.0); hareketleriYaz((listOf(Hareket(ad, tutar, System.currentTimeMillis())) + hareketler).take(60))
    }
    fun hareketGeriAl() { val h = hareketler.firstOrNull() ?: return; bakiye?.let { bakiyeYap(Math.round((it - h.tutar) * 100) / 100.0) }; hareketleriYaz(hareketler.drop(1)) }
    private fun hareketleriYaz(l: List<Hareket>) { hareketler = l; yaz("hareketler", l) { JSONObject().put("ad", it.ad).put("t", it.tutar).put("z", it.zaman) } }
    fun otoDusYap(b: Boolean) { otoDus = b; p.edit().putBoolean("otoDus", b).apply() }
    fun abonmanYap(t: String) { abonmanSon = t; p.edit().putString("abonman", t).apply() }
    fun arkaYap(i: Int) { arka = i; p.edit().putInt("arka", i).apply() }
    fun harita3bYap(b: Boolean) { harita3b = b; p.edit().putBoolean("3b", b).apply() }
    fun uyariYap(i: Int) { uyariDurak = i; p.edit().putInt("uyari", i).apply() }
    fun sonDkYap(i: Int) { sonDk = i; p.edit().putInt("sonDk", i).apply() }
    fun kartYap(k: Kart) { kart = k; ucretYap(null, null); p.edit().putString("kart", k.name).apply() }
    fun ucretYap(b: Double?, a: Double?) { ozelBinis = b; ozelAktarma = a; p.edit().putString("binis", b?.toString()).putString("aktarma", a?.toString()).apply() }

    fun evYap(y: Yer?) { ev = y; p.edit().putString("ev", y?.let { json(it).toString() }).apply() }
    fun isYap(y: Yer?) { isYeri = y; p.edit().putString("is", y?.let { json(it).toString() }).apply() }

    fun sonEkle(y: Yer) {
        sonlar = (listOf(y) + sonlar.filter { it.ad != y.ad }).take(8)
        yaz("sonlar", sonlar, ::json)
    }

    private fun json(y: Yer) = JSONObject().put("ad", y.ad).put("lat", y.nokta.lat).put("lng", y.nokta.lng)
    private fun yer(o: JSONObject) = Yer(o.getString("ad"), Nokta(o.getDouble("lat"), o.getDouble("lng")))
    private fun tek(k: String) = runCatching { p.getString(k, null)?.let { yer(JSONObject(it)) } }.getOrNull()
    private fun <T> liste(k: String, f: (JSONObject) -> T): List<T> = runCatching {
        val a = JSONArray(p.getString(k, "[]")); (0 until a.length()).map { f(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())
    private fun <T> yaz(k: String, l: List<T>, f: (T) -> JSONObject) =
        p.edit().putString(k, JSONArray().apply { l.forEach { put(f(it)) } }.toString()).apply()
}

/** Favori rota; [bas] null ise o anki konumdan. */
data class FavRota(val bas: Yer?, val son: Yer) {
    fun ayni(o: FavRota) = bas?.nokta == o.bas?.nokta && son.nokta == o.son.nokta
}
