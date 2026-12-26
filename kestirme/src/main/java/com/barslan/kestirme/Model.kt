package com.barslan.kestirme

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** Ne zaman çalışacağı. */
enum class Tetik(val ad: String) {
    DOKUN("Ben dokununca"), SAAT("Belirli saatte"), BT_BAG("Bluetooth bağlanınca"), BT_KOP("Bluetooth kopunca"),
    SARJ("Şarja takılınca"), SARJ_CIK("Şarjdan çıkınca"), PIL("Pil azalınca"), KULAKLIK("Kulaklık ya da AUX takılınca")
}

/** Ne yapacağı. */
enum class Is(val ad: String, val ilk: String) {
    MEDYA("Müzik sesini ayarla", "50"), ZIL("Zil sesini ayarla", "70"), MOD("Zil modunu değiştir", "titresim"), RAHAT("Rahatsız Etme", "ac"),
    PARLAK("Parlaklığı ayarla", "40"), CAL("Müziği başlat", ""), DUR("Müziği durdur", ""), UYGULAMA("Uygulama aç", ""),
    YOL("Yol tarifi aç", ""), FENER("Fener", "ac"), ALARM("Alarm kur", "07:30"), HABER("Bildirim göster", "Hatırlatma"), BEKLE("Bekle", "3")
}

data class Eylem(val tur: Is, val deger: String = tur.ilk)
data class Kestirme(val id: Long, val ad: String, val simge: Int, val renk: Int, val tetik: Tetik = Tetik.DOKUN, val deger: String = "", val gunler: Int = 127, val isler: List<Eylem> = emptyList(), val acik: Boolean = true)

object Depo {
    val liste = mutableStateListOf<Kestirme>()
    private var yuklu = false
    private fun p(c: Context) = c.getSharedPreferences("kestirme", Context.MODE_PRIVATE)

    fun yukle(c: Context): List<Kestirme> {
        if (!yuklu) {
            yuklu = true
            val s = p(c).getString("liste", null)
            liste.clear()
            if (s == null) { HAZIR.take(2).forEachIndexed { i, k -> liste.add(k.copy(id = 1L + i)) }; yaz(c) }
            else runCatching {
                val a = JSONArray(s)
                for (i in 0 until a.length()) runCatching { liste.add(coz(a.getJSONObject(i))) }
            }
        }
        return liste.toList()
    }
    private fun coz(o: JSONObject): Kestirme {
        val e = o.getJSONArray("isler")
        return Kestirme(o.getLong("id"), o.getString("ad"), o.getInt("simge"), o.getInt("renk"), Tetik.valueOf(o.getString("tetik")), o.getString("deger"), o.getInt("gunler"),
            (0 until e.length()).map { e.getJSONObject(it) }.map { Eylem(Is.valueOf(it.getString("t")), it.getString("d")) }, o.getBoolean("acik"))
    }
    private fun yaz(c: Context) {
        val a = JSONArray()
        liste.forEach { k ->
            a.put(JSONObject().put("id", k.id).put("ad", k.ad).put("simge", k.simge).put("renk", k.renk).put("tetik", k.tetik.name).put("deger", k.deger).put("gunler", k.gunler).put("acik", k.acik)
                .put("isler", JSONArray().apply { k.isler.forEach { put(JSONObject().put("t", it.tur.name).put("d", it.deger)) } }))
        }
        p(c).edit().putString("liste", a.toString()).apply()
    }
    fun kaydet(c: Context, k: Kestirme) {
        yukle(c)
        val i = liste.indexOfFirst { it.id == k.id }
        if (i >= 0) liste[i] = k else liste.add(k)
        yaz(c); Kurucu.kur(c)
    }
    fun sil(c: Context, k: Kestirme) { liste.removeAll { it.id == k.id }; yaz(c); Kurucu.iptal(c, k.id); Kurucu.kur(c) }
}

/** Hazır olanlar: dokununca düzenleme ekranında açılır. */
val HAZIR = listOf(
    Kestirme(0, "Uyku zamanı", 1, 1, isler = listOf(Eylem(Is.DUR), Eylem(Is.MOD, "titresim"), Eylem(Is.PARLAK, "5"))),
    Kestirme(0, "Yola çıkıyorum", 0, 0, isler = listOf(Eylem(Is.MEDYA, "80"), Eylem(Is.MOD, "sesli"), Eylem(Is.CAL))),
    Kestirme(0, "Araba bağlanınca", 0, 0, Tetik.BT_BAG, isler = listOf(Eylem(Is.MEDYA, "70"), Eylem(Is.CAL))),
    Kestirme(0, "Gece sessizi", 1, 1, Tetik.SAAT, "23:30", isler = listOf(Eylem(Is.MOD, "titresim"), Eylem(Is.PARLAK, "10"))),
    Kestirme(0, "Günaydın", 5, 3, Tetik.SAAT, "07:30", isler = listOf(Eylem(Is.MOD, "sesli"), Eylem(Is.ZIL, "80"), Eylem(Is.PARLAK, "60"))),
    Kestirme(0, "Pil azaldı", 6, 4, Tetik.PIL, "20", isler = listOf(Eylem(Is.PARLAK, "20"), Eylem(Is.HABER, "Pil azaldı, pil tasarrufunu açmayı unutma"))),
    Kestirme(0, "Kulaklık takılınca", 4, 5, Tetik.KULAKLIK, isler = listOf(Eylem(Is.MEDYA, "40"), Eylem(Is.CAL))),
    Kestirme(0, "Toplantı", 7, 2, isler = listOf(Eylem(Is.RAHAT, "ac"), Eylem(Is.DUR))),
)

fun ozet(k: Kestirme): String = k.isler.joinToString(", ") { yazi(it) }.ifBlank { "Henüz iş eklenmedi" }
fun yazi(e: Eylem): String = when (e.tur) {
    Is.MEDYA -> "Müzik sesi %${e.deger}"; Is.ZIL -> "Zil sesi %${e.deger}"; Is.PARLAK -> "Parlaklık %${e.deger}"
    Is.MOD -> when (e.deger) { "sesli" -> "Sesli mod"; "sessiz" -> "Sessiz mod"; else -> "Titreşim modu" }
    Is.RAHAT -> if (e.deger == "ac") "Rahatsız Etme açılır" else "Rahatsız Etme kapanır"
    Is.FENER -> if (e.deger == "ac") "Fener açılır" else "Fener kapanır"
    Is.CAL -> "Müzik başlar"; Is.DUR -> "Müzik durur"
    Is.UYGULAMA -> if (e.deger.isBlank()) "Uygulama seç" else e.deger.substringAfter("|") + " açılır"
    Is.YOL -> if (e.deger.isBlank()) "Adres yaz" else "Yol tarifi: ${e.deger}"
    Is.ALARM -> "Alarm ${e.deger}"; Is.HABER -> "Bildirim: ${e.deger}"; Is.BEKLE -> "${e.deger} sn bekle"
}
private val GUN = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
fun gunYazisi(g: Int) = when (g) { 127 -> "Her gün"; 31 -> "Hafta içi"; 96 -> "Hafta sonu"; else -> GUN.filterIndexed { i, _ -> g and (1 shl i) != 0 }.joinToString(" ") }
fun tetikYazisi(k: Kestirme): String = when (k.tetik) {
    Tetik.SAAT -> "${gunYazisi(k.gunler)} ${k.deger}"
    Tetik.BT_BAG -> k.deger.substringAfter("|", "").ifBlank { "Bluetooth cihazı" } + " bağlanınca"
    Tetik.BT_KOP -> k.deger.substringAfter("|", "").ifBlank { "Bluetooth cihazı" } + " kopunca"
    Tetik.PIL -> "Pil %${k.deger.ifBlank { "20" }} olunca"
    else -> k.tetik.ad
}
