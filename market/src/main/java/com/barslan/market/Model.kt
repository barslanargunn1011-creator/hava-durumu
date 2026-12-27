package com.barslan.market

/** Bir marketteki fiyat. [eski]: indirimden önceki fiyat, yoksa 0. */
data class Fiyat(val market: String, val sube: String, val subeId: String, val fiyat: Double, val eski: Double, val birim: String, val birimDeger: Double, val lat: Double, val lon: Double, val zaman: String)
data class Urun(val id: String, val ad: String, val marka: String, val resim: String, val miktar: String, val fiyatlar: List<Fiyat>) {
    /** Her marketin en ucuzu, ucuzdan pahalıya. */
    val marketler: List<Fiyat> = fiyatlar.filter { it.fiyat > 0 }.groupBy { it.market }.map { (_, l) -> l.minBy { it.fiyat } }.sortedBy { it.fiyat }
    val enUcuz get() = marketler.firstOrNull()
}
data class Sube(val id: String, val ad: String, val market: String, val metre: Double)

/** Takip edilen ürün. [gecmis]: gün (epoch) ve o günkü en ucuz fiyat. [hedef] 0 ise yok. */
data class Takip(val urun: Urun, val ilk: Double, val hedef: Double = 0.0, val gecmis: List<Pair<Long, Double>> = emptyList(), val bildirilen: Double = 0.0) {
    val son get() = urun.enUcuz?.fiyat ?: gecmis.lastOrNull()?.second ?: ilk

    /** Yeni fiyatlarla günceller. İkincisi: bildirilecekse yazısı. Aynı fiyat iki kez bildirilmez. */
    fun yenile(y: Urun, gun: Long): Pair<Takip, String?> {
        val f = y.enUcuz ?: return this to null; val once = son
        val g = (gecmis.filter { it.first != gun } + (gun to (gecmis.firstOrNull { it.first == gun }?.second?.let { minOf(it, f.fiyat) } ?: f.fiyat))).takeLast(400)
        val yazi = when {
            f.fiyat == bildirilen -> null
            hedef > 0 -> if (f.fiyat <= hedef) "Hedefine indi: ${lira(f.fiyat)}, ${marketAdi(f.market)}" else null
            f.fiyat <= once * .99 -> "${lira(once)} yerine ${lira(f.fiyat)}, ${marketAdi(f.market)}"
            else -> null
        }
        return copy(urun = y, gecmis = g, bildirilen = if (yazi != null) f.fiyat else if (f.fiyat > bildirilen) 0.0 else bildirilen) to yazi
    }
}

data class Kalem(val urun: Urun, val adet: Int)
/** Sepetin bir marketteki tutarı; [eksik]: o markette bulunmayan ürünler. */
data class Toplam(val market: String, val tutar: Double, val eksik: List<String>)

object Sepet {
    /** Önce eksiği az olan, sonra ucuz olan. */
    fun marketler(l: List<Kalem>): List<Toplam> = l.flatMap { it.urun.marketler.map { f -> f.market } }.distinct().map { m ->
        var t = 0.0; val yok = ArrayList<String>()
        for (k in l) { val f = k.urun.marketler.firstOrNull { it.market == m }; if (f == null) yok += k.urun.ad else t += f.fiyat * k.adet }
        Toplam(m, t, yok)
    }.sortedWith(compareBy({ it.eksik.size }, { it.tutar }))
    /** Her ürünü en ucuz olduğu yerden alınca tutar ve gidilecek marketler. */
    fun karma(l: List<Kalem>): Pair<Double, List<String>> = l.sumOf { (it.urun.enUcuz?.fiyat ?: 0.0) * it.adet } to l.mapNotNull { it.urun.enUcuz?.market }.distinct()
}

private val ADLAR = mapOf("bim" to "BİM", "a101" to "A101", "sok" to "ŞOK", "migros" to "Migros", "carrefour" to "CarrefourSA", "tarim_kredi" to "Tarım Kredi", "hakmar" to "Hakmar")
fun marketAdi(m: String) = ADLAR[m] ?: m.replace('_', ' ').replaceFirstChar { it.uppercase() }
fun lira(d: Double): String { val k = Math.round(d * 100); val t = (k / 100).toString().reversed().chunked(3).joinToString(".").reversed(); return if (k % 100 == 0L) "$t ₺" else "$t,${(k % 100).toString().padStart(2, '0')} ₺" }
