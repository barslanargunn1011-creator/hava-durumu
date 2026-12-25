package com.barslan.ankara

import kotlinx.coroutines.CancellationException
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot

data class Nokta(val lat: Double, val lng: Double) {
    fun metre(o: Nokta): Int {
        val x = Math.toRadians(o.lng - lng) * cos(Math.toRadians((lat + o.lat) / 2))
        return (hypot(x, Math.toRadians(o.lat - lat)) * 6_371_000).toInt()
    }
}

/** [no]: otobüs durağında 5 haneli sayı, istasyonda "M1" gibi kod. */
data class Durak(val no: String, val ad: String, val nokta: Nokta? = null, val mesafe: Int? = null, val hatlar: List<String> = emptyList(), val yer: String = "") {
    val istasyon get() = istasyonMu(no)
}

data class Giris(val ad: String?, val nokta: Nokta)
data class HatBilgi(val kod: String, val ad: String, val tur: String, val detay: String)
data class HatDurak(val sira: Int, val no: String, val ad: String, val saatler: List<Int>)
data class Otobus(val hat: String, val plaka: String, val saniye: Int, val gecti: Boolean, val nokta: Nokta?, val sira: Int?, val durakSira: Int?, val doluluk: String?) {
    val kalan get() = if (sira != null && durakSira != null) durakSira - sira else null
}
data class Gelis(val hat: String, val ad: String, val otobusler: List<Otobus>, val not: String?)

enum class Tur(val ad: String, val renk: Long) { OTOBUS("Otobüs", 0xFFE0304E), METRO("Metro", 0xFF2F6FE0), ANKARAY("Ankaray", 0xFF2E9E5B), BASKENTRAY("Başkentray", 0xFFE07B1A) }
fun turu(hat: String) = if (!rayli(hat)) Tur.OTOBUS else when (hat[0]) { 'A' -> Tur.ANKARAY; 'B' -> Tur.BASKENTRAY; else -> Tur.METRO }
fun durakTuru(no: String) = if (!istasyonMu(no)) Tur.OTOBUS else when (no[0]) { 'A' -> Tur.ANKARAY; 'B' -> Tur.BASKENTRAY; else -> Tur.METRO }

/** İki nokta arasındaki yön, kuzeyden saat yönünde derece. */
fun yon(a: Nokta, b: Nokta): Float =
    Math.toDegrees(kotlin.math.atan2((b.lng - a.lng) * cos(Math.toRadians(a.lat)), b.lat - a.lat)).toFloat()

/** Aramada seçilen yer. */
data class Yer(val ad: String, val nokta: Nokta)

fun istasyonMu(no: String) = no.any { !it.isDigit() }

/** Metro (M), Ankaray (A) ve Başkentray (B); EGO her yönü ayrı kodlar: "M1-D" / "M1-G". */
fun rayli(hat: String) = Regex("^[MAB]\\d+-[DG]$").matches(hat)
fun hatAdi(hat: String) = if (rayli(hat)) hat.substringBefore('-') else hat
fun hatTuru(hat: String) = when { !rayli(hat) -> "Otobüs"; hat[0] == 'A' -> "Ankaray"; hat[0] == 'B' -> "Başkentray"; else -> "Metro" }

/** Gece 00-04 arası bir önceki günün servisi sayılır; dakikalar 24:00'ten sonra da artmaya devam eder. */
object Saat {
    const val GUN_BASI = 4 * 60
    fun kaydir(dk: Int) = if (dk < GUN_BASI) dk + 1440 else dk
    fun simdi(): Int = LocalTime.now(ZoneId.of("Europe/Istanbul")).let { kaydir(it.hour * 60 + it.minute) }
    /** Gece yarısı ile 04:00 arası: aynı takvim gününün sabahı hâlâ önümüzde. */
    fun gece() = simdi() >= 1440
    /** Kalan geçişler; gece son araçtan sonra o sabahın geçişleri. */
    fun kalan(l: List<Int>, t: Int): List<Int> = l.filter { it >= t }.ifEmpty { if (t >= 1440) l.filter { it < 1440 } else emptyList() }
    fun yaz(dk: Int): String = String.format(Locale.ROOT, "%02d:%02d", (dk / 60) % 24, dk % 60)
    fun oku(s: String): Int? {
        val p = s.split(':'); if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null; val m = p[1].toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) kaydir(h * 60 + m) else null
    }
    fun sure(dk: Int) = if (dk < 60) "$dk dk" else "${dk / 60} sa" + if (dk % 60 > 0) " ${dk % 60} dk" else ""
    fun gelis(sn: Int) = if (sn < 60) "Şimdi" else "${sn / 60} dk"
}

private val TR = Locale("tr", "TR")
private val KISALTMA = setOf("ODTÜ", "MTA", "OSB", "AŞTİ", "GOP", "TBMM", "TRT", "THY", "AKM", "DSİ", "TOKİ", "ASKİ", "EGO", "ÖHO", "ÖTA", "PTT", "TED", "YHT", "MEB", "MHP", "TCDD", "GATA", "ASO", "II", "III", "IV")

/** EGO'nun BÜYÜK HARFLİ adlarını okunur hale getirir. */
fun duzgun(s: String): String = Regex("[\\p{L}]+").replace(s.trim()) { m ->
    val w = m.value
    if (w in KISALTMA || w.any { it.isLowerCase() }) w else w.take(1) + w.drop(1).lowercase(TR)
}

/** Hata olursa null; iptal ise iptal olarak kalır. */
suspend fun <T> denet(is_: suspend () -> T): T? = try { is_() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
