package com.barslan.hesap

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.*

/**
 * İfade hesaplayıcı. Gösterimde × ÷ − , kullanılır.
 * Desteklenen: + − × ÷ ^ % ! ( ) √ sin cos tan asin acos atan ln log π e
 */
class Calc(private val deg: Boolean) {
    private var s = ""
    private var i = 0

    fun eval(expr: String): Double? = runCatching {
        s = normalize(expr); i = 0
        if (s.isBlank()) return null
        val v = sum()
        if (i < s.length) error("fazla: ${s.substring(i)}")
        v
    }.getOrNull()?.takeIf { !it.isNaN() }

    private fun normalize(e: String): String {
        var t = e.replace("×", "*").replace("÷", "/").replace("−", "-").replace(".", "").replace(",", ".")
            .replace("π", "p").replace("√", "r").replace(" ", "")
        // Açık kalan parantezleri kapat
        val open = t.count { it == '(' } - t.count { it == ')' }
        if (open > 0) t += ")".repeat(open)
        // Sondaki operatörü yok say (canlı sonuç için)
        while (t.isNotEmpty() && t.last() in "+-*/^") t = t.dropLast(1)
        return t
    }

    private fun peek() = if (i < s.length) s[i] else '\u0000'

    private fun sum(): Double {
        var v = product()
        while (true) {
            v = when (peek()) {
                '+' -> { i++; val r = product(); v + r }
                '-' -> { i++; val r = product(); v - r }
                else -> return v
            }
        }
    }

    private fun product(): Double {
        var v = power()
        while (true) {
            val ch = peek()
            v = when {
                ch == '*' -> { i++; v * power() }
                ch == '/' -> { i++; val d = power(); if (d == 0.0) error("sıfıra bölme"); v / d }
                // örtük çarpım: 2π, 3(4), 2√9
                ch == '(' || ch == 'p' || ch == 'e' || ch == 'r' || ch.isLetter() -> v * power()
                else -> return v
            }
        }
    }

    private fun power(): Double {
        val b = unary()
        if (peek() == '^') { i++; return b.pow(power()) }
        return b
    }

    private fun unary(): Double {
        if (peek() == '-') { i++; return -unary() }
        if (peek() == '+') { i++; return unary() }
        return postfix(atom())
    }

    private fun postfix(x: Double): Double {
        var v = x
        while (true) {
            when (peek()) {
                '%' -> { i++; v /= 100.0 }
                '!' -> { i++; v = fact(v) }
                else -> return v
            }
        }
    }

    private fun fact(n: Double): Double {
        if (n < 0 || n != floor(n) || n > 170) error("faktöriyel")
        var r = 1.0; for (k in 2..n.toInt()) r *= k; return r
    }

    private fun atom(): Double {
        val ch = peek()
        if (ch == '(') { i++; val v = sum(); if (peek() == ')') i++; return v }
        if (ch.isDigit() || ch == '.') {
            val st = i
            while (peek().isDigit() || peek() == '.') i++
            if (peek() == 'E') { i++; if (peek() == '-' || peek() == '+') i++; while (peek().isDigit()) i++ }
            return s.substring(st, i).toDouble()
        }
        if (ch == 'p') { i++; return PI }
        if (ch == 'r') { i++; return sqrt(postfix(atom())) }
        if (ch.isLetter()) {
            val st = i
            while (peek().isLetter()) i++
            val name = s.substring(st, i)
            if (name == "e") return E
            val arg = postfix(atom())
            val a = if (deg) Math.toRadians(arg) else arg
            fun inv(x: Double) = if (deg) Math.toDegrees(x) else x
            return when (name) {
                "sin" -> clean(sin(a)); "cos" -> clean(cos(a)); "tan" -> clean(tan(a))
                "asin" -> inv(asin(arg)); "acos" -> inv(acos(arg)); "atan" -> inv(atan(arg))
                "ln" -> ln(arg); "log" -> log10(arg)
                else -> error("bilinmeyen: $name")
            }
        }
        error("beklenmeyen")
    }

    private fun clean(x: Double) = if (abs(x) < 1e-12) 0.0 else x
}

private val sym = DecimalFormatSymbols(Locale("tr")).apply { decimalSeparator = ','; groupingSeparator = '.' }

/** Sonucu Türkçe biçimde yazar: 1.234,5 · çok büyük/küçükse bilimsel. */
fun fmt(v: Double, maxDigits: Int = 12): String {
    if (v.isInfinite()) return "Tanımsız"
    if (v == 0.0) return "0"
    val a = abs(v)
    if (a >= 1e15 || a < 1e-9) {
        val bd = BigDecimal(v).round(MathContext(8, RoundingMode.HALF_UP))
        val e = String.format(Locale.US, "%.7E", bd.toDouble())
        val (m, ex) = e.split("E")
        return m.trimEnd('0').trimEnd('.').replace('.', ',') + "e" + ex.toInt()
    }
    val bd = BigDecimal(v).round(MathContext(maxDigits, RoundingMode.HALF_UP)).stripTrailingZeros()
    val df = DecimalFormat("#,##0.##########", sym)
    df.maximumFractionDigits = 10
    return df.format(bd)
}

/** Kullanıcının yazdığı sayıları gruplar: 1234567,8 → 1.234.567,8 */
fun prettyExpr(e: String): String {
    val sb = StringBuilder(); var num = StringBuilder()
    fun flush() {
        if (num.isEmpty()) return
        val parts = num.toString().split(",", limit = 2)
        val intp = parts[0]
        val g = if (intp.length > 3 && intp.all { it.isDigit() }) intp.reversed().chunked(3).joinToString(".").reversed() else intp
        sb.append(g); if (parts.size > 1) sb.append(",").append(parts[1])
        num = StringBuilder()
    }
    for (ch in e) { if (ch.isDigit() || ch == ',') num.append(ch) else { flush(); sb.append(ch) } }
    flush()
    return sb.toString()
}

// ---------- Birim çevirici ----------

data class Birim(val name: String, val sym: String, val toBase: (Double) -> Double, val fromBase: (Double) -> Double)

private fun lin(name: String, sym: String, f: Double) = Birim(name, sym, { it * f }, { it / f })

val UNIT_GROUPS: List<Pair<String, List<Birim>>> = listOf(
    "Uzunluk" to listOf(lin("Milimetre", "mm", 0.001), lin("Santimetre", "cm", 0.01), lin("Metre", "m", 1.0), lin("Kilometre", "km", 1000.0),
        lin("İnç", "in", 0.0254), lin("Fit", "ft", 0.3048), lin("Yarda", "yd", 0.9144), lin("Mil", "mi", 1609.344), lin("Deniz mili", "nmi", 1852.0)),
    "Ağırlık" to listOf(lin("Miligram", "mg", 1e-6), lin("Gram", "g", 0.001), lin("Kilogram", "kg", 1.0), lin("Ton", "t", 1000.0),
        lin("Ons", "oz", 0.028349523125), lin("Pound", "lb", 0.45359237), lin("Karat", "ct", 0.0002)),
    "Sıcaklık" to listOf(Birim("Celsius", "°C", { it }, { it }), Birim("Fahrenheit", "°F", { (it - 32) * 5 / 9 }, { it * 9 / 5 + 32 }),
        Birim("Kelvin", "K", { it - 273.15 }, { it + 273.15 })),
    "Alan" to listOf(lin("Metrekare", "m²", 1.0), lin("Dönüm", "dönüm", 1000.0), lin("Hektar", "ha", 10000.0), lin("Kilometrekare", "km²", 1e6),
        lin("Santimetrekare", "cm²", 1e-4), lin("Fitkare", "ft²", 0.09290304), lin("Akre", "ac", 4046.8564224)),
    "Hacim" to listOf(lin("Mililitre", "ml", 0.001), lin("Litre", "L", 1.0), lin("Metreküp", "m³", 1000.0), lin("Çay bardağı", "bardak", 0.1),
        lin("Su bardağı", "su b.", 0.2), lin("Yemek kaşığı", "y.k.", 0.015), lin("Galon (ABD)", "gal", 3.785411784)),
    "Hız" to listOf(lin("km/sa", "km/sa", 1 / 3.6), lin("m/sn", "m/sn", 1.0), lin("mil/sa", "mph", 0.44704), lin("Knot", "kn", 0.514444)),
    "Zaman" to listOf(lin("Saniye", "sn", 1.0), lin("Dakika", "dk", 60.0), lin("Saat", "sa", 3600.0), lin("Gün", "gün", 86400.0),
        lin("Hafta", "hf", 604800.0), lin("Yıl", "yıl", 31557600.0)),
    "Veri" to listOf(lin("Bayt", "B", 1.0), lin("Kilobayt", "KB", 1024.0), lin("Megabayt", "MB", 1048576.0), lin("Gigabayt", "GB", 1073741824.0),
        lin("Terabayt", "TB", 1099511627776.0)),
    "Yakıt" to listOf(lin("L/100 km", "L/100km", 1.0), Birim("km/L", "km/L", { 100 / it }, { 100 / it }), Birim("mil/galon", "mpg", { 235.214583 / it }, { 235.214583 / it }))
)
