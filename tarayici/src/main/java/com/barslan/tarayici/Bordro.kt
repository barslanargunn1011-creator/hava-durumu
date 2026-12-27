package com.barslan.tarayici

import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

/**
 * Bordro hesapları (mesai/ modülündeki Bordro.kt ile aynı; katsayı değişince ikisi de güncellenir).
 * Bir yılın katsayıları; Ayarlar > Katsayılar'dan değiştirilebilir.
 * [limits]: ücretler için gelir vergisi dilimlerinin üst sınırları (%15, 20, 27, 35; üstü %40).
 */
data class Params(val year: Int, val minGross: Double, val kidem1: Double, val kidem2: Double, val limits: List<Double>, val pending: String = "") {
    val sgkCap get() = minGross * 9
}

object Bordro {
    const val SGK = 0.14
    const val ISSIZLIK = 0.01
    const val DAMGA = 0.00759
    val RATES = listOf(0.15, 0.20, 0.27, 0.35, 0.40)
    private val L2026 = listOf(190_000.0, 400_000.0, 1_500_000.0, 5_300_000.0)

    /** 2026: resmî. 2027: asgari ücret resmî (22.12.2026); dilimler ve kıdem tavanı henüz açıklanmadı, 2026 değerleri duruyor. */
    val DEFAULTS = listOf(
        Params(2026, 33_030.0, 64_948.77, 73_729.87, L2026),
        Params(2027, 42_966.0, 73_729.87, 73_729.87, L2026,
            "2027 vergi dilimleri ve kıdem tavanı henüz açıklanmadı; 2026 değerleri kullanılıyor.")
    )

    fun tax(matrah: Double, p: Params): Double {
        var t = 0.0; var low = 0.0
        for (i in RATES.indices) {
            val up = p.limits.getOrElse(i) { Double.MAX_VALUE }
            if (matrah <= low) break
            t += (minOf(matrah, up) - low) * RATES[i]
            low = up
        }
        return t
    }

    data class Pay(val gross: Double, val sgk: Double, val unemp: Double, val tax: Double, val stamp: Double, val matrah: Double) {
        val net get() = gross - sgk - unemp - tax - stamp
    }

    /** [cum]: yılbaşından bu aya kadarki vergi matrahı, [month]: 1..12 (asgari ücret istisnası aya göre değişir). */
    fun pay(gross: Double, cum: Double, month: Int, p: Params): Pay {
        val base = minOf(gross, p.sgkCap)
        val sgk = base * SGK; val un = base * ISSIZLIK
        val matrah = gross - sgk - un
        val minM = p.minGross * (1 - SGK - ISSIZLIK)
        val exempt = tax(minM * month, p) - tax(minM * (month - 1), p)
        val t = maxOf(0.0, tax(cum + matrah, p) - tax(cum, p) - exempt)
        return Pay(gross, sgk, un, t, maxOf(0.0, gross - p.minGross) * DAMGA, matrah)
    }

    fun yearFromGross(gross: Double, p: Params): List<Pay> {
        var cum = 0.0
        return (1..12).map { m -> pay(gross, cum, m, p).also { cum += it.matrah } }
    }

    fun grossFor(net: Double, cum: Double, month: Int, p: Params): Double {
        var lo = 0.0; var hi = net * 2.5 + 1
        repeat(80) { val mid = (lo + hi) / 2; if (pay(mid, cum, month, p).net < net) lo = mid else hi = mid }
        return hi
    }

    fun yearFromNet(net: Double, p: Params): List<Pay> {
        var cum = 0.0
        return (1..12).map { m -> pay(grossFor(net, cum, m, p), cum, m, p).also { cum += it.matrah } }
    }

    data class Severance(val period: Period, val base: Double, val cap: Double, val kidemGross: Double, val kidemNet: Double,
                         val noticeDays: Int, val ihbarGross: Double, val ihbarNet: Double)

    /** [gross]: giydirilmiş aylık brüt; [rate]: ihbarın gireceği gelir vergisi dilimi. */
    fun severance(start: LocalDate, end: LocalDate, gross: Double, rate: Double, p: Params): Severance {
        val per = Period.between(start, end)
        val cap = if (end.monthValue <= 6) p.kidem1 else p.kidem2
        val base = minOf(gross, cap)
        val rest = ChronoUnit.DAYS.between(start.plusYears(per.years.toLong()), end)
        val k = if (per.years < 1) 0.0 else base * (per.years + rest / 365.0)
        val months = per.toTotalMonths()
        val days = when { months < 6 -> 14; months < 18 -> 28; months < 36 -> 42; else -> 56 }
        val i = gross / 30 * days
        return Severance(per, base, cap, k, k * (1 - DAMGA), days, i, i * (1 - DAMGA - rate))
    }

    /** İşsizlik ödeneği: son 4 ayın brüt ortalamasının %40'ı, en çok brüt asgari ücretin %80'i. */
    fun unemployment(avg: Double, p: Params) = minOf(avg * 0.40, p.minGross * 0.80) * (1 - DAMGA)
    fun unemploymentMonths(primDays: Int) = when { primDays >= 1080 -> 10; primDays >= 900 -> 8; primDays >= 600 -> 6; else -> 0 }

    /** Kısa çalışma ödeneği: son 12 ayın brüt ortalamasının %60'ı, en çok brüt asgari ücretin %150'si. */
    fun shortWork(avg: Double, p: Params) = minOf(avg * 0.60, p.minGross * 1.50) * (1 - DAMGA)

    /**
     * Rapor parası (hastalık): son 12 ayın brüt ortalaması; ayakta 2/3, yatarak 1/2. İlk 2 gün ödenmez.
     * Günlük kazanç brüt asgari ücretin 7,5 katını, son yılda 180 günden az primi olanlarda 2 katını geçemez.
     */
    fun sickPay(avg: Double, days: Int, inpatient: Boolean, few: Boolean, p: Params): Pair<Double, Int> {
        val daily = (avg / 30).coerceIn(p.minGross / 30, p.minGross / 30 * if (few) 2.0 else 7.5)
        return daily * (if (inpatient) 0.5 else 2.0 / 3) to maxOf(0, days - 2)
    }

    /** Yıllık ücretli izin hakkı (İş Kanunu 53): 5 yıla kadar 14, 15 yıldan az 20, sonrası 26 gün. */
    fun annualLeave(years: Int) = when { years < 1 -> 0; years <= 5 -> 14; years < 15 -> 20; else -> 26 }
}
