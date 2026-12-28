package com.barslan.hesap

import kotlin.math.pow

/** Kredi ve taksit hesapları. Oranlar aylık yüzde. */
object Para {
    enum class Tur(val ad: String, val vergi: Double) { IHTIYAC("İhtiyaç", 0.30), TASIT("Taşıt", 0.30), KONUT("Konut", 0.0) }

    class Satir(val no: Int, val taksit: Double, val anapara: Double, val faiz: Double, val vergi: Double, val kalan: Double)
    class Kredi(val taksit: Double, val toplam: Double, val faiz: Double, val vergi: Double, val plan: List<Satir>)

    /** Eşit taksit; KKDF ve BSMV her ayın faizine eklenir. */
    fun kredi(tutar: Double, ay: Int, oran: Double, vergi: Double): Kredi {
        val r = oran / 100 * (1 + vergi); val t = taksit(tutar, ay, r)
        var k = tutar; var tf = 0.0; var tv = 0.0
        val l = (1..ay).map { i -> val f = k * oran / 100; val v = f * vergi; val a = t - f - v; k -= a; tf += f; tv += v; Satir(i, t, a, f, v, if (i == ay) 0.0 else k) }
        return Kredi(t, t * ay, tf, tv, l)
    }
    fun taksit(tutar: Double, ay: Int, r: Double) = if (r == 0.0) tutar / ay else tutar * r / (1 - (1 + r).pow(-ay))

    /** Taksitlerin bugünkü değeri; ilk taksit bir ay sonra. */
    fun bugunku(taksit: Double, ay: Int, oran: Double): Double { val r = oran / 100; return if (r == 0.0) taksit * ay else taksit * (1 - (1 + r).pow(-ay)) / r }

    /** Taksitli fiyatın içindeki gizli aylık faiz (yüzde). Taksit toplamı peşinden az ya da eşitse 0. */
    fun gizliFaiz(pesin: Double, taksit: Double, ay: Int): Double {
        if (taksit * ay <= pesin * 1.0000001) return 0.0
        var a = 0.0; var b = 10000.0
        repeat(200) { val o = (a + b) / 2; if (bugunku(taksit, ay, o) > pesin) a = o else b = o }
        return (a + b) / 2
    }
}
