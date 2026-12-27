package com.barslan.tarayici

import android.content.Context
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.pow

/** Yazarken arama kutusunun altında çıkan yanıt. [git]: dokununca açılacak pano; boşsa sonuç kopyalanır. */
class Cevap(val ust: String, val sonuc: String, val not: String = "", val git: String = "")

object Anlik {
    /** "1.250,5" ve "1250.5" biçimlerini okur. */
    fun sayiOku(s: String): Double? = (if (',' in s) s.replace(".", "").replace(',', '.') else if (Regex("[1-9]\\d{0,2}(\\.\\d{3})+").matches(s)) s.replace(".", "") else s).toDoubleOrNull()
    fun yaz(d: Double): String { if (d.isNaN() || d.isInfinite()) return "Tanımsız"; if (d != 0.0 && (Math.abs(d) >= 1e15 || Math.abs(d) < 1e-6)) return "%.4e".format(TR, d)
        return java.text.DecimalFormat("#,##0.######", java.text.DecimalFormatSymbols(TR)).format(d) }

    /** Dört işlem, üs, yüzde ve parantez. İşlem yoksa null. */
    fun hesap(q: String): Double? {
        val t = q.trim().trimEnd('=').replace('×', '*').replace('x', '*').replace('X', '*').replace('÷', '/').replace('−', '-').replace(" ", "").replace(Regex("(^|[-+*/(])%([\\d.,]+)"), "$1$2%")
        if (t.length < 3 || !t.all { it.isDigit() || it in "+-*/^%().," } || t.none { it.isDigit() } || t.drop(1).none { it in "+-*/^%" }) return null
        if (Regex("\\d{1,2}[./-]\\d{1,2}[./-]\\d{2,4}|[\\d-]+").matches(t) && t.count { it == '-' || it == '/' } > 1) return null
        return runCatching { Coz(t).hepsi() }.getOrNull()
    }
    private class Coz(val t: String) {
        var i = 0
        fun hepsi(): Double { val d = topla(); require(i == t.length); return d }
        fun topla(): Double { var a = carp(); while (i < t.length && t[i] in "+-") { val o = t[i++]; val b0 = i; val b = carp(); val yuzde = Regex("[\\d.,]+%").matches(t.substring(b0, i)); val e = if (yuzde) a * b else b; a = if (o == '+') a + e else a - e }; return a }
        fun carp(): Double { var a = us(); while (i < t.length && t[i] in "*/") { val o = t[i++]; val b = us(); a = if (o == '*') a * b else a / b }; return a }
        fun us(): Double { if (i < t.length && t[i] == '-') { i++; return -us() }; val a = tek(); return if (i < t.length && t[i] == '^') { i++; a.pow(us()) } else a }
        fun tek(): Double {
            var a = if (t[i] == '(') { i++; topla().also { require(t[i++] == ')') } } else { val b = i; while (i < t.length && (t[i].isDigit() || t[i] in ".,")) i++; sayiOku(t.substring(b, i))!! }
            while (i < t.length && t[i] == '%') { i++; a /= 100 }; return a
        }
    }

    class Birim(val tur: String, val ad: String, val kat: Double, vararg val adlar: String)
    val BIRIMLER = listOf(
        Birim("Uzunluk", "milimetre", 0.001, "mm"), Birim("Uzunluk", "santimetre", 0.01, "cm", "santim"), Birim("Uzunluk", "metre", 1.0, "m", "mt"), Birim("Uzunluk", "kilometre", 1000.0, "km"),
        Birim("Uzunluk", "inç", 0.0254, "inch", "inc", "in"), Birim("Uzunluk", "fit", 0.3048, "feet", "ft", "ayak"), Birim("Uzunluk", "yarda", 0.9144, "yard", "yd"), Birim("Uzunluk", "mil", 1609.344, "mile", "mi"),
        Birim("Ağırlık", "gram", 0.001, "g", "gr"), Birim("Ağırlık", "kilogram", 1.0, "kg", "kilo"), Birim("Ağırlık", "ton", 1000.0), Birim("Ağırlık", "libre", 0.45359237, "pound", "lb", "lbs"), Birim("Ağırlık", "ons", 0.028349523, "oz"),
        Birim("Alan", "metrekare", 1.0, "m2", "m²"), Birim("Alan", "dönüm", 1000.0, "donum", "dekar"), Birim("Alan", "hektar", 10_000.0, "ha"), Birim("Alan", "kilometrekare", 1e6, "km2", "km²"),
        Birim("Hacim", "mililitre", 0.001, "ml"), Birim("Hacim", "litre", 1.0, "lt", "l"), Birim("Hacim", "metreküp", 1000.0, "m3", "m³"), Birim("Hacim", "galon", 3.785411784, "gallon"),
        Birim("Hız", "km/sa", 1.0, "km/h", "kmh", "km/s"), Birim("Hız", "mph", 1.609344), Birim("Hız", "m/sn", 3.6, "m/s"), Birim("Hız", "knot", 1.852),
        Birim("Veri", "MB", 1.0, "megabayt"), Birim("Veri", "GB", 1024.0, "gigabayt"), Birim("Veri", "TB", 1048576.0, "terabayt"),
        Birim("Süre", "saniye", 1.0, "sn"), Birim("Süre", "dakika", 60.0, "dk"), Birim("Süre", "saat", 3600.0, "sa"), Birim("Süre", "gün", 86400.0, "gun"), Birim("Süre", "hafta", 604800.0),
        Birim("Sıcaklık", "°C", 1.0, "santigrat", "derece", "celsius", "c"), Birim("Sıcaklık", "°F", 1.0, "fahrenhayt", "fahrenheit", "f"))
    fun cevir(d: Double, a: Birim, b: Birim) = if (a.tur == "Sıcaklık") (if (a === b) d else if (a.ad == "°C") d * 9 / 5 + 32 else (d - 32) * 5 / 9) else d * a.kat / b.kat
    private fun birim(s: String) = BIRIMLER.firstOrNull { it.ad.lowercase(TR) == s || s in it.adlar }

    val PARALAR = listOf(Triple("USD", "Dolar", listOf("dolar", "usd", "$")), Triple("EUR", "Euro", listOf("euro", "avro", "eur", "€")), Triple("GBP", "Sterlin", listOf("sterlin", "gbp", "£")), Triple("CHF", "İsviçre frangı", listOf("frank", "chf")),
        Triple("SAR", "Riyal", listOf("riyal", "sar")), Triple("AZN", "Manat", listOf("manat", "azn")), Triple("RUB", "Ruble", listOf("ruble", "rub")), Triple("gram-altin", "Gram altın", listOf("gram altın", "altın", "gr altın")), Triple("ceyrek-altin", "Çeyrek altın", listOf("çeyrek altın", "çeyrek")))
    private fun para(s: String) = PARALAR.firstOrNull { s in it.third }

    private val cevirme = Regex("([\\d.,]+)\\s*([^\\d\\s][^\\s]*(?: altın)?)(?:\\s+(?:kaç\\s+)?([^\\s?]+))?(?:\\s+(?:eder|yapar|kaç))?\\s*\\??")

    /** İnternet gerektirmeyenler. */
    fun yerel(q0: String): Cevap? {
        val q = q0.trim().lowercase(TR)
        hesap(q)?.let { return Cevap(q0.trim().trimEnd('='), yaz(it), "Kopyalamak için dokun") }
        Regex("([\\d.,]+)\\S*\\s+(?:yüzde\\s*|%\\s*)([\\d.,]+)\\S*").matchEntire(q)?.let { m -> val a = sayiOku(m.groupValues[1]); val b = sayiOku(m.groupValues[2]); if (a != null && b != null) return Cevap("${yaz(a)} × %${yaz(b)}", yaz(a * b / 100), "Kopyalamak için dokun") }
        cevirme.matchEntire(q)?.let { m ->
            val d = sayiOku(m.groupValues[1]) ?: return@let; val a = birim(m.groupValues[2]) ?: return@let; val b = birim(m.groupValues[3]) ?: return@let
            if (a.tur == b.tur && a !== b) return Cevap("${yaz(d)} ${a.ad}", "${yaz(cevir(d, a, b))} ${b.ad}", "Kopyalamak için dokun")
        }
        return null
    }
    /** İnternetten bakılanlar; yalnızca açıkça sorulunca çalışır. */
    suspend fun ag(c: Context, q0: String, il: Il): Cevap? {
        val q = q0.trim().lowercase(TR).trimEnd('?').trim()
        val m = cevirme.matchEntire(q); val p1 = para(q.removeSuffix(" kaç tl").removeSuffix(" kuru").removeSuffix(" fiyatı")); val p2 = m?.let { para(it.groupValues[2]) }; val hedef = m?.groupValues?.get(3).orEmpty()
        if (p1 != null || (p2 != null && hedef in setOf("", "tl", "₺", "lira", "try"))) {
            val p = p1 ?: p2!!; val k = Bilgi.kurlar(c)?.get(p.first) ?: return null; val d = if (p1 != null) 1.0 else sayiOku(m!!.groupValues[1]) ?: return null
            return Cevap("${yaz(d)} ${p.second}", para(d * k), "Satış fiyatı. Kopyalamak için dokun")
        }
        if (m != null && hedef.isNotEmpty() && m.groupValues[2] in setOf("tl", "₺", "lira")) para(hedef)?.let { p -> val d = sayiOku(m.groupValues[1]) ?: return null; val k = Bilgi.kurlar(c)?.get(p.first) ?: return null; return Cevap("${yaz(d)} TL", "${"%,.2f".format(TR, d / k)} ${p.second}", "Kopyalamak için dokun") }
        val yer = ILLER.firstOrNull { q.startsWith(it.ad.lowercase(TR)) }; val kalan = if (yer != null) q.removePrefix(yer.ad.lowercase(TR)).trim() else q; val y = yer ?: il
        val pano = { ad: String -> if (y.ad == il.ad) ad else "" }
        if (kalan in setOf("hava", "hava durumu", "hava nasıl", "kaç derece")) return Bilgi.hava(c, y)?.let { h -> Cevap("${y.ad} hava durumu", "${h.derece}° ${Bilgi.havaAdi(h.kod)}", h.gunler.firstOrNull()?.let { "Bugün en çok ${it.cok}°, en az ${it.az}°" }.orEmpty(), pano("hava")) }
        if (kalan in setOf("namaz", "namaz vakti", "namaz vakitleri", "ezan", "ezan vakti", "ezan vakitleri", "ezan saatleri", "ezan kaçta", "iftar", "iftar vakti", "iftar saati", "imsak", "imsak vakti", "sahur", "sahur vakti")) return Bilgi.namaz(c, y)?.let { n ->
            val s = n.siradaki(LocalDateTime.now(ISTANBUL)); val f = DateTimeFormatter.ofPattern("HH:mm"); Cevap("${y.ad}, sıradaki vakit", "${s.first} ${s.second.format(f)}", n.vakitler.joinToString("  ") { "${it.first} ${it.second.format(f)}" }, pano("namaz")) }
        if (q in setOf("deprem", "son depremler", "deprem mi oldu", "deprem oldu mu", "son deprem", "afad")) return Bilgi.depremler(c)?.firstOrNull()?.let { Cevap("Son deprem", "${"%.1f".format(TR, it.buyukluk)}  ${it.yer}", once(it.zaman) + " · AFAD", "afet") }
        if (q in setOf("fikstür", "süper lig", "maçlar", "maç sonuçları", "süper lig fikstürü", "puan durumu", "beşiktaş", "bjk", "beşiktaş maçı")) return Bilgi.maclar(c)?.let { l -> siradakiMac(l)?.let { Cevap(macZamani(it), "${it.ev} ${it.skor.ifEmpty { "-" }} ${it.dep}", "Süper Lig haftasını aç", "mac") } }
        if (q == "resmi gazete" || q == "resmî gazete") return Cevap("Resmî Gazete", "Bugünün başlıkları", "Açmak için dokun", "gazete")
        Regex("(.{2,40}?)\\s+(?:ne demek|anlamı|nedir tdk|tdk|ne anlama gelir)").matchEntire(q)?.groupValues?.get(1)?.let { k -> return Bilgi.sozluk(c, k)?.let { a -> Cevap("$k (TDK)", a.first(), a.drop(1).mapIndexed { i, x -> "${i + 2}. $x" }.joinToString("\n")) } }
        return null
    }
}
/** Önce Beşiktaş'ın maçı, yoksa ligin sıradaki maçı. */
fun siradakiMac(l: List<Mac>): Mac? { val z = LocalDateTime.now(ISTANBUL).minusHours(2); val gelen = l.filter { it.skor.isEmpty() && it.zaman > z }; return gelen.firstOrNull { "Beşiktaş" in it.ev || "Beşiktaş" in it.dep } ?: gelen.firstOrNull() ?: l.lastOrNull() }
fun macZamani(m: Mac): String = m.zaman.format(DateTimeFormatter.ofPattern(if (m.saatli) "d MMMM EEEE HH:mm" else "d MMMM EEEE", TR))
