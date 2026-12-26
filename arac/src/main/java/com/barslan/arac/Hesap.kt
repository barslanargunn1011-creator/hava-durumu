package com.barslan.arac

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Veri türleri ve hesaplar. Android'e bağlı değildir. */
enum class Fuel(val ad: String) { BENZIN("Benzin"), LPG("LPG"), MAZOT("Mazot") }

/** Yakıt alımı. [to]: dolumdan sonra hangi yakıtla gidildiği (yalnızca iki yakıtlı araçta). [missed]: arada kaydedilmeyen alım var. */
data class Fill(val id: Long, val date: Long, val km: Int, val fuel: Fuel, val litre: Double, val price: Double, val total: Double,
                val full: Boolean = true, val missed: Boolean = false, val to: Fuel? = null)
data class Gecis(val id: Long, val date: Long, val km: Int, val to: Fuel)
data class Maint(val id: Long, val name: String, val everyKm: Int, val everyMonths: Int, val lastKm: Int, val lastDate: Long)
data class DateItem(val id: Long, val name: String, val date: Long)
data class Expense(val id: Long, val date: Long, val cat: String, val amount: Double, val km: Int = 0, val shop: String = "", val note: String = "")
data class Doc(val id: Long, val name: String, val file: String, val date: Long)
data class Park(val lat: Double, val lng: Double, val time: Long, val acc: Int, val note: String = "")

data class Car(
    val id: Long, val name: String, val plate: String = "", val fuels: List<Fuel> = listOf(Fuel.BENZIN), val km: Int = 0,
    val petrolGuess: Double = 0.0, val mtv: Double = 0.0, val mtvOn: Boolean = true, val mtvPaid: Set<String> = emptySet(),
    val fills: List<Fill> = emptyList(), val switches: List<Gecis> = emptyList(), val maints: List<Maint> = emptyList(),
    val dates: List<DateItem> = emptyList(), val expenses: List<Expense> = emptyList(), val docs: List<Doc> = emptyList(), val park: Park? = null
) {
    val dual get() = fuels.size > 1
    /** Bilinen en yüksek kilometre. */
    val curKm: Int get() = maxOf(km, fills.maxOfOrNull { it.km } ?: 0, switches.maxOfOrNull { it.km } ?: 0, expenses.maxOfOrNull { it.km } ?: 0)
}

val EXPENSE_CATS = listOf("Bakım", "Tamir", "Lastik", "Yıkama", "Otopark", "HGS", "Vergi", "Sigorta", "Muayene", "Ceza", "Diğer")
val SERVICE_CATS = setOf("Bakım", "Tamir", "Lastik")

/** İki full depo arası. */
data class Interval(val fillId: Long, val date: Long, val litre: Double, val dist: Int) { val per100 get() = litre * 100 / dist }

object Hesap {
    /** [a] ile [b] kilometreleri arasında [f] ile gidilen yol; iki yakıtlı araçta geçişler bilinmiyorsa null. */
    fun distance(car: Car, f: Fuel, a: Int, b: Int): Int? {
        if (!car.dual) return b - a
        val ev = (car.fills.filter { it.to != null }.map { Gecis(it.id, it.date, it.km, it.to!!) } + car.switches).sortedWith(compareBy({ it.km }, { it.date }, { it.id }))
        var cur = ev.lastOrNull { it.km <= a }?.to ?: return null
        var pos = a; var sum = 0
        ev.filter { it.km in (a + 1) until b }.forEach { if (cur == f) sum += it.km - pos; pos = it.km; cur = it.to }
        if (cur == f) sum += b - pos
        return sum
    }

    /** Full depodan full depoya aralıklar; yarım depoların litresi bir sonraki fulle eklenir. */
    fun intervals(car: Car, f: Fuel): List<Interval> {
        val out = ArrayList<Interval>(); var start = -1; var litre = 0.0
        car.fills.filter { it.fuel == f }.sortedWith(compareBy({ it.km }, { it.date }, { it.id })).forEach { x ->
            if (x.missed) start = -1
            litre += x.litre
            if (x.full) {
                val d = if (start >= 0) distance(car, f, start, x.km) else null
                if (d != null && d > 0) out += Interval(x.id, x.date, litre, d)
                start = x.km; litre = 0.0
            }
        }
        return out
    }

    fun average(car: Car, f: Fuel): Double? = intervals(car, f).let { l -> if (l.isEmpty()) null else l.sumOf { it.litre } * 100 / l.sumOf { it.dist } }
    fun lastPrice(car: Car, f: Fuel): Double? = car.fills.filter { it.fuel == f && it.price > 0 }.maxByOrNull { it.date * 10_000_000L + it.km }?.price

    /** Bütün yakıtlarla km başına yaklaşık yakıt masrafı: ilk alımdan sonrakiler / arada gidilen yol. */
    fun costPerKm(car: Car): Double? {
        val l = car.fills.sortedWith(compareBy({ it.km }, { it.id })); if (l.size < 2) return null
        val d = l.last().km - l.first().km
        return if (d <= 0) null else l.drop(1).sumOf { it.total } / d
    }

    fun inMonth(date: Long, ym: YearMonth) = YearMonth.from(LocalDate.ofEpochDay(date)) == ym
    fun fuelSpend(car: Car, ym: YearMonth) = car.fills.filter { inMonth(it.date, ym) }.sumOf { it.total }
    fun otherSpend(car: Car, ym: YearMonth) = car.expenses.filter { inMonth(it.date, ym) }.sumOf { it.amount }

    class Saving(val amount: Double, val estimated: Boolean)
    /** LPG'nin benzine göre kazancı. Benzin ortalaması ölçülmediyse araçta yazan tahmin kullanılır. */
    fun saving(car: Car, ym: YearMonth?): Saving? {
        val lpg = average(car, Fuel.LPG) ?: return null
        val measured = average(car, Fuel.BENZIN)
        val petrol = measured ?: car.petrolGuess.takeIf { it > 0 } ?: return null
        val price = lastPrice(car, Fuel.BENZIN) ?: return null
        val l = car.fills.filter { it.fuel == Fuel.LPG && (ym == null || inMonth(it.date, ym)) }
        if (l.isEmpty()) return null
        return Saving(l.sumOf { it.litre } / lpg * petrol * price - l.sumOf { it.total }, measured == null)
    }

    class Abnormal(val fuel: Fuel, val last: Interval, val usual: Double) { val percent get() = Math.round((last.per100 / usual - 1) * 100).toInt() }
    /** Son depo, önceki en az üç deponun ortalamasından %20 fazla yaktıysa. */
    fun abnormal(car: Car): List<Abnormal> = car.fuels.mapNotNull { f ->
        val l = intervals(car, f); if (l.size < 4) return@mapNotNull null
        val prev = l.dropLast(1).takeLast(10); val u = prev.sumOf { it.litre } * 100 / prev.sumOf { it.dist }
        if (l.last().per100 > u * 1.2) Abnormal(f, l.last(), u) else null
    }

    /** Aynı ya da farklı gündeki kayıtlara ters düşen kilometreyi bulur. */
    fun kmConflict(car: Car, date: Long, km: Int, skip: Long): Pair<Long, Int>? =
        (car.fills.filter { it.id != skip }.map { it.date to it.km } + car.switches.filter { it.id != skip }.map { it.date to it.km })
            .firstOrNull { (d, k) -> (d < date && k > km) || (d > date && k < km) }

    // ---- Yaklaşan işler ----

    class Mtv(val key: String, val title: String, val nominal: LocalDate, val due: LocalDate)
    private fun workday(d: LocalDate) = when (d.dayOfWeek) { DayOfWeek.SATURDAY -> d.plusDays(2); DayOfWeek.SUNDAY -> d.plusDays(1); else -> d }
    /** Ödenmemiş ilk MTV taksiti; 30 günden eskisi sorulmaz. */
    fun mtv(car: Car, today: LocalDate): Mtv? = if (!car.mtvOn) null else (today.year..today.year + 1).flatMap { y ->
        listOf(1, 2).map { t -> LocalDate.of(y, if (t == 1) 1 else 7, 31).let { Mtv("$y-$t", "MTV $t. taksit", it, workday(it)) } }
    }.firstOrNull { it.key !in car.mtvPaid && !it.due.isBefore(today.minusDays(30)) }

    /** [page]: dokununca açılacak ekran. [days]/[km] eksi ise geçmiştir. */
    class Due(val key: String, val title: String, val days: Long?, val km: Int?, val page: String) {
        val late get() = (days != null && days < 0) || (km != null && km <= 0)
        val soon get() = late || (days != null && days <= 30) || (km != null && km <= 1000)
        val text: String get() = listOfNotNull(
            km?.let { if (it > 0) "%,d km kaldı".format(TR, it) else "%,d km geçti".format(TR, -it) },
            days?.let { if (it > 0) "$it gün kaldı" else if (it == 0L) "Bugün son gün" else "${-it} gün geçti" }).joinToString(" · ")
        /** Aynı aşama için tek bildirim: 30, 15, 7, 3, 1, 0 gün; geçince haftada bir; km'de yaklaşınca ve gelince birer kez. */
        val stages: List<String> get() = listOfNotNull(
            days?.let { d -> if (d < 0) "$key:g${-d / 7}" else listOf(0L, 1L, 3L, 7L, 15L, 30L).firstOrNull { d <= it }?.let { "$key:$it" } },
            km?.let { if (it <= 0) "$key:kgeldi" else if (it <= 1000) "$key:kyakin" else null })
    }

    fun dues(car: Car, today: LocalDate): List<Due> {
        val now = today.toEpochDay(); val out = ArrayList<Due>()
        car.maints.forEach { m ->
            if (m.lastKm == 0 && m.lastDate == 0L) return@forEach
            val km = if (m.everyKm > 0 && m.lastKm > 0) m.lastKm + m.everyKm - car.curKm else null
            val d = if (m.everyMonths > 0 && m.lastDate > 0) LocalDate.ofEpochDay(m.lastDate).plusMonths(m.everyMonths.toLong()).toEpochDay() - now else null
            if (km != null || d != null) out += Due("b${m.id}:${m.lastKm}:${m.lastDate}", m.name, d, km, "yapildi:${m.id}")
        }
        car.dates.forEach { out += Due("t${it.id}:${it.date}", it.name, it.date - now, null, "tarih:${it.id}") }
        mtv(car, today)?.let { out += Due("mtv${it.key}", it.title, ChronoUnit.DAYS.between(today, it.due), null, "mtv") }
        // Kilometre güne kabaca çevrilir (günde 40 km) ki liste tek sırada dizilsin
        return out.sortedBy { minOf(it.days ?: Long.MAX_VALUE, it.km?.let { k -> k / 40L } ?: Long.MAX_VALUE) }
    }
}

/** Yakıt fişindeki yazıdan bulunabilenler. Emin olunmayan alan boş kalır. */
data class Receipt(val fuel: Fuel? = null, val litre: Double? = null, val price: Double? = null, val total: Double? = null, val date: LocalDate? = null) {
    val empty get() = this == Receipt()
}

object Fis {
    private val NUM = Regex("\\d{1,3}(?:\\.\\d{3})*,\\d{1,3}|\\d+[.,]\\d{1,3}")
    private fun value(s: String): Double? = (if (s.contains(',')) s.replace(".", "").replace(',', '.') else s).toDoubleOrNull()

    fun parse(text: String, today: LocalDate): Receipt {
        val t = text.uppercase(TR).replace('İ', 'I').replace('Ş', 'S').replace('Ü', 'U').replace('Ö', 'O').replace('Ğ', 'G').replace('Ç', 'C')
            .replace(Regex("(\\d)\\s*([.,])\\s*(\\d)"), "$1$2$3")
        val fuel = when {
            Regex("OTOGAZ|\\bLPG\\b|AUTOGAZ").containsMatchIn(t) -> Fuel.LPG
            Regex("MOTORIN|DIZEL|DIESEL|EURODIESEL|MAZOT").containsMatchIn(t) -> Fuel.MAZOT
            Regex("KURSUNSUZ|BENZIN|K\\.?\\s?BENZ").containsMatchIn(t) -> Fuel.BENZIN
            else -> null
        }
        // 26.12.2026, 26/12/2026, 26-12-2026
        val date = Regex("\\b(\\d{2})[./-](\\d{2})[./-](20\\d{2})\\b").findAll(t).mapNotNull { m ->
            runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull() }
            .firstOrNull { !it.isAfter(today) && it.isAfter(today.minusYears(2)) }
        val body = t.replace(Regex("\\b\\d{2}[./-]\\d{2}[./-]20\\d{2}\\b"), " ")
        val nums = NUM.findAll(body).mapNotNull { m -> value(m.value)?.let { m.value to it } }.toList()
        val unitLitre = Regex("(${NUM.pattern})\\s*(?:LT|LITRE|L)\\b").find(body)?.let { value(it.groupValues[1]) }?.takeIf { it in 0.5..500.0 }
        val totalLine = Regex("(?:GENEL TOPLAM|\\bTOPLAM|TUTAR)[^\\d\\n]*\\n?[^\\d\\n]*(${NUM.pattern})").findAll(body).mapNotNull { value(it.groupValues[1]) }.maxOrNull()
        // litre × fiyat = tutar olan üçlü, okunan sayıların doğru olduğunu gösterir
        var best: Triple<Double, Double, Double>? = null
        for ((sa, a) in nums) for ((_, b) in nums) for ((_, c) in nums) {
            if (a !in 0.5..500.0 || b !in 5.0..500.0 || c < 20 || kotlin.math.abs(a * b - c) > maxOf(0.06, c * 0.0006)) continue
            val litreSure = if (unitLitre != null) a == unitLitre else sa.substringAfterLast(',').substringAfterLast('.').length == 3
            if (litreSure && (best == null || c == totalLine)) best = Triple(a, b, c)
        }
        best?.let { return Receipt(fuel, it.first, it.second, it.third, date) }
        val price = if (unitLitre != null && totalLine != null && totalLine > unitLitre) Math.round(totalLine / unitLitre * 100) / 100.0 else null
        return Receipt(fuel, unitLitre, price?.takeIf { it in 5.0..500.0 }, totalLine, date)
    }
}
