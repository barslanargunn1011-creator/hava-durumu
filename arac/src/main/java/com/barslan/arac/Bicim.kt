package com.barslan.arac

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

val TR = Locale("tr", "TR")
val trFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)
val trShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", TR)
fun money(d: Double): String = String.format(TR, if (Math.round(d * 100) % 100 == 0L) "%,.0f ₺" else "%,.2f ₺", d)
fun one(d: Double): String = String.format(TR, "%.1f", d)
fun kmText(k: Int): String = String.format(TR, "%,d km", k)
fun day(d: Long): String = LocalDate.ofEpochDay(d).format(trFmt)
fun num(d: Double): String = if (d == 0.0) "" else if (d % 1.0 == 0.0) d.toLong().toString() else String.format(Locale.US, "%.3f", d).trimEnd('0').trimEnd('.').replace('.', ',')
/** "45.000", "45.000,50" ve "45000.50" yazımlarının hepsi kabul edilir. */
fun parseNum(s: String): Double? {
    val t = s.trim().replace(" ", "")
    val n = if (t.contains(',')) t.replace(".", "").replace(',', '.') else if (Regex("\\d{1,3}(\\.\\d{3})+").matches(t)) t.replace(".", "") else t
    return n.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
}
/** Litre ve litre fiyatı: nokta da virgül de ondalıktır (42.350 lt = 42,35 lt). */
fun parseDec(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
fun ymText(ym: YearMonth): String = ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", TR)).replaceFirstChar { it.titlecase(TR) }
