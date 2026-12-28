package com.barslan.kurgu

import kotlin.math.max
import kotlin.math.min

enum class Tur { VIDEO, FOTO }
enum class Gecis(val ad: String) { YOK("Yok"), ERI("Eriyerek"), SIYAH("Siyahtan"), BEYAZ("Beyazdan"), SOLA("Sola"), SAGA("Sağa"), YUKARI("Yukarı"), YAKIN("Yakınlaş"), DON("Dönerek") }
enum class Canlan(val ad: String) { YOK("Yok"), BELIR("Belirme"), YUKSEL("Yükselme"), BUYU("Büyüme") }
enum class Oran(val ad: String, val en: Int, val boy: Int) { ILK("İlk kare", 0, 0), DIK("9:16", 9, 16), YATAY("16:9", 16, 9), KARE("1:1", 1, 1), POST("4:5", 4, 5), UCDORT("3:4", 3, 4), DORTUC("4:3", 4, 3) }

const val GECIS_MS = 600L
const val EN_KISA = 200L

/** Zaman çizgisindeki bir video ya da fotoğraf. [bas] ve [son] kaynaktaki milisaniyelerdir. */
data class Klip(
    val id: Long, val uri: String, val tur: Tur, val en: Int, val boy: Int, val kaynak: Long, val bas: Long, val son: Long,
    val sesli: Boolean = true, val hiz: Float = 1f, val ses: Float = 1f, val donus: Int = 0, val ters: Boolean = false,
    val olcek: Float = 1f, val kayX: Float = 0f, val kayY: Float = 0f, val doldur: Boolean = false,
    val filtre: Int = 0, val parlak: Float = 0f, val kontrast: Float = 0f, val doygun: Float = 0f, val sicak: Float = 0f,
    val gecis: Gecis = Gecis.YOK, val hareket: Boolean = false
) {
    val sure: Long get() = max(1L, if (tur == Tur.FOTO) son - bas else ((son - bas) / hiz).toLong())
    /** Klibin başından [ms] sonra kaynakta hangi andayız. */
    fun kaynakta(ms: Long) = if (tur == Tur.FOTO) 0L else bas + (ms * hiz).toLong()
}

/** Videonun üstündeki yazı ya da çıkartma; x ve y tuvalin 0..1 oranı, [boyut] tuval eninin oranı. */
data class Yazi(
    val id: Long, val metin: String, val bas: Long, val son: Long, val x: Float = .5f, val y: Float = .5f, val boyut: Float = .08f, val aci: Float = 0f,
    val renk: Int = -1, val zemin: Int = 0, val font: Int = 0, val cikartma: Boolean = false, val canlan: Canlan = Canlan.BELIR
)

data class Muzik(val uri: String, val ad: String, val sure: Long, val bas: Long = 0, val ses: Float = .7f, val kis: Boolean = true)

data class Proje(val id: Long, val klipler: List<Klip> = emptyList(), val yazilar: List<Yazi> = emptyList(), val muzik: Muzik? = null, val oran: Oran = Oran.DIK, val zemin: Int = 0, val degisti: Long = 0) {
    val toplam: Long get() = klipler.sumOf { it.sure }
    fun baslangic(i: Int): Long { var t = 0L; for (k in 0 until min(i, klipler.size)) t += klipler[k].sure; return t }
    /** [ms] anındaki klibin sırası; sonda son klip. */
    fun sira(ms: Long): Int { var t = 0L; klipler.forEachIndexed { i, k -> t += k.sure; if (ms < t) return i }; return klipler.lastIndex }
    fun boyut(kisa: Int): Pair<Int, Int> {
        val (a, b) = if (oran.en > 0) oran.en.toFloat() to oran.boy.toFloat() else klipler.firstOrNull()?.let { if (it.donus % 180 == 0) it.en.toFloat() to it.boy.toFloat() else it.boy.toFloat() to it.en.toFloat() } ?: (9f to 16f)
        val o = (a / b).coerceIn(.42f, 2.4f); fun cift(x: Float) = (x / 2).toInt() * 2
        return if (o <= 1) kisa to cift(kisa / o) else cift(kisa * o) to kisa
    }

    fun klip(id: Long, f: (Klip) -> Klip) = copy(klipler = klipler.map { if (it.id == id) f(it) else it })
    fun yazi(id: Long, f: (Yazi) -> Yazi) = copy(yazilar = yazilar.map { if (it.id == id) f(it) else it })

    /** [ms] anında klibi ikiye böler; kenara çok yakınsa null. */
    fun bol(ms: Long, yeniId: Long): Proje? {
        val i = sira(ms); val k = klipler.getOrNull(i) ?: return null; val ic = ms - baslangic(i)
        if (ic < EN_KISA || k.sure - ic < EN_KISA) return null
        val o = if (k.tur == Tur.FOTO) k.bas + ic else k.kaynakta(ic)
        return copy(klipler = klipler.toMutableList().apply { set(i, k.copy(son = o, gecis = Gecis.YOK)); add(i + 1, k.copy(id = yeniId, bas = o)) })
    }
    fun sil(id: Long) = copy(klipler = klipler.filter { it.id != id }).topla()
    fun tasi(id: Long, yon: Int): Proje {
        val i = klipler.indexOfFirst { it.id == id }; val j = i + yon; if (i < 0 || j !in klipler.indices) return this
        return copy(klipler = klipler.toMutableList().apply { add(j, removeAt(i)) })
    }
    fun cogalt(id: Long, yeniId: Long): Proje { val i = klipler.indexOfFirst { it.id == id }; if (i < 0) return this; return copy(klipler = klipler.toMutableList().apply { add(i + 1, get(i).copy(id = yeniId)) }) }
    /** Video kısalınca yazılar dışarıda kalmasın. */
    fun topla(): Proje { val t = toplam; return copy(yazilar = yazilar.mapNotNull { y -> if (t <= 0) null else if (y.bas >= t - EN_KISA) y.copy(bas = max(0, t - (y.son - y.bas)), son = t) else y.copy(son = min(y.son, t)) }) }

    /** i. klipten sonrakine geçişin süresi; kısa kliplerde kısalır. */
    fun gecisMs(i: Int): Long { val a = klipler.getOrNull(i) ?: return 0; val b = klipler.getOrNull(i + 1) ?: return 0; return if (a.gecis == Gecis.YOK) 0 else min(GECIS_MS, min(a.sure, b.sure) / 2) }
}

/** Geçişte önceki klibin son karesinin durumu. x, y tuval oranında kayma. */
class GecisHali(val saydam: Float, val x: Float = 0f, val y: Float = 0f, val olcek: Float = 1f, val aci: Float = 0f)
private fun yumusa(p: Float) = p * p * (3 - 2 * p)

/** Yeni klibin üstünde duran eski kare; [p] 0..1. Siyah ve beyaz geçişte eski kare kullanılmaz. */
fun gecisHali(g: Gecis, p: Float): GecisHali? {
    if (p !in 0f..1f) return null; val q = yumusa(p)
    return when (g) {
        Gecis.ERI -> GecisHali(1 - q); Gecis.SOLA -> GecisHali(1f, x = -q); Gecis.SAGA -> GecisHali(1f, x = q); Gecis.YUKARI -> GecisHali(1f, y = -q)
        Gecis.YAKIN -> GecisHali(1 - q, olcek = 1 + q * .8f); Gecis.DON -> GecisHali(1 - q, olcek = 1 - q * .5f, aci = q * 50); else -> null
    }
}
/** Siyah ya da beyaz perdenin örtme gücü: önceki klibin son yarısı ve yeni klibin ilk yarısı. */
fun perde(p: Proje, ms: Long): Pair<Int, Float> {
    val i = p.sira(ms); if (i < 0) return 0 to 0f; val t0 = p.baslangic(i)
    fun renk(g: Gecis) = if (g == Gecis.SIYAH) 0xFF000000.toInt() else if (g == Gecis.BEYAZ) -1 else 0
    p.klipler.getOrNull(i - 1)?.let { val g = p.gecisMs(i - 1) / 2f; if (renk(it.gecis) != 0 && ms - t0 < g) return renk(it.gecis) to 1 - (ms - t0) / g }
    val g = p.gecisMs(i) / 2f; val kalan = t0 + p.klipler[i].sure - ms
    if (renk(p.klipler[i].gecis) != 0 && kalan < g) return renk(p.klipler[i].gecis) to (1 - kalan / g).coerceIn(0f, 1f)
    return 0 to 0f
}

class YaziHali(val saydam: Float, val olcek: Float, val y: Float)
fun yaziHali(y: Yazi, ms: Long): YaziHali? {
    if (ms < y.bas || ms >= y.son) return null
    val s = min(300f, (y.son - y.bas) / 3f); val g = ((ms - y.bas) / s).coerceIn(0f, 1f); val c = ((y.son - ms) / s).coerceIn(0f, 1f); val a = yumusa(min(g, c))
    return when (y.canlan) { Canlan.YOK -> YaziHali(1f, 1f, 0f); Canlan.BELIR -> YaziHali(a, 1f, 0f); Canlan.YUKSEL -> YaziHali(a, 1f, (1 - yumusa(g)) * .06f); Canlan.BUYU -> YaziHali(a, .5f + .5f * yumusa(g), 0f) }
}

// ---------- Renk ----------

/** Android ColorMatrix sırasında 4×5 matris; ötelemeler 0..255. */
object Renk {
    val BIR = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
    private fun carp(a: FloatArray, b: FloatArray): FloatArray { val r = FloatArray(20)   // önce b, sonra a
        for (i in 0..3) for (j in 0..4) { var t = 0f; for (k in 0..3) t += a[i * 5 + k] * b[k * 5 + j]; if (j == 4) t += a[i * 5 + 4]; r[i * 5 + j] = t }; return r }
    fun doygunluk(s: Float): FloatArray { val r = .213f * (1 - s); val g = .715f * (1 - s); val b = .072f * (1 - s); return floatArrayOf(r + s, g, b, 0f, 0f, r, g + s, b, 0f, 0f, r, g, b + s, 0f, 0f, 0f, 0f, 0f, 1f, 0f) }
    fun kazanc(r: Float, g: Float, b: Float, o: Float = 0f, og: Float = o, ob: Float = o) = floatArrayOf(r, 0f, 0f, 0f, o, 0f, g, 0f, 0f, og, 0f, 0f, b, 0f, ob, 0f, 0f, 0f, 1f, 0f)
    fun karsit(c: Float) = kazanc(c, c, c, 127.5f * (1 - c))
    private fun zincir(vararg m: FloatArray) = m.fold(BIR) { a, x -> carp(x, a) }
    val FILTRELER: List<Pair<String, FloatArray>> = listOf(
        "Orijinal" to BIR, "Canlı" to zincir(doygunluk(1.35f), karsit(1.08f)), "Sıcak" to zincir(kazanc(1.1f, 1.02f, .86f, 4f), doygunluk(1.1f)), "Soğuk" to zincir(kazanc(.9f, 1f, 1.14f, 2f), doygunluk(1.02f)),
        "Sinema" to zincir(karsit(1.14f), kazanc(1.06f, .98f, .94f, 0f, 3f, 12f), doygunluk(.9f)), "Retro" to zincir(doygunluk(.55f), kazanc(1.08f, .98f, .8f, 14f, 10f, 12f)), "Soluk" to zincir(doygunluk(.75f), karsit(.82f), kazanc(1f, 1f, 1f, 10f)),
        "Pembe" to zincir(kazanc(1.08f, .95f, 1.04f, 6f, 0f, 8f), doygunluk(1.08f)), "Gece" to zincir(kazanc(.78f, .86f, 1.12f), karsit(1.1f)), "Siyah beyaz" to doygunluk(0f), "Noir" to zincir(doygunluk(0f), karsit(1.45f)))
    fun matris(k: Klip): FloatArray = zincir(FILTRELER.getOrElse(k.filtre) { FILTRELER[0] }.second, doygunluk(1 + k.doygun), karsit(1 + k.kontrast * .6f), kazanc(1 + k.sicak * .16f, 1f, 1 - k.sicak * .2f, k.parlak * 70f))
}

/** Klibin tuvaldeki yeri, piksel. en ve boy döndürülmeden önceki ölçülerdir. */
class Yer(val en: Float, val boy: Float, val x: Float, val y: Float)
fun yer(k: Klip, w: Float, h: Float, ilerleme: Float = 0f): Yer {
    val yan = k.donus % 180 != 0; val rw = if (yan) k.boy else k.en; val rh = if (yan) k.en else k.boy
    val s = (if (k.doldur) max(w / rw, h / rh) else min(w / rw, h / rh)) * k.olcek * (if (k.hareket) 1 + .12f * ilerleme else 1f)
    return Yer(k.en * s, k.boy * s, k.kayX * w, k.kayY * h)
}
