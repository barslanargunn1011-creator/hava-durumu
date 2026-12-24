package com.barslan.ankara

import org.junit.Assert.*
import org.junit.Test

class PlanTest {
    private fun rota(vararg d: Pair<String, List<String>>) = d.mapIndexed { i, (no, s) -> HatDurak(i + 1, no, "Durak $no", s.mapNotNull(Saat::oku)) }
    private fun d(no: String, m: Int, vararg h: String) = Durak(no, "Durak $no", Nokta(39.9, 32.8), m, h.toList())
    private fun t(s: String) = Saat.oku(s)!!

    private val r1 = rota("1" to listOf("08:00", "08:30"), "2" to listOf("08:03", "08:33"), "3" to listOf("08:06", "08:36"))
    private val r2 = rota("2" to listOf("08:20", "08:50"), "9" to listOf("08:24", "08:54"))

    @Test fun dogrudan_yurumeSonrasiIlkSefer() {
        val g = Plan.Girdi(listOf(d("1", 300, "A")), listOf(d("3", 60, "A")), mapOf("A" to r1), setOf("A"), setOf("A"), emptyMap())
        val s = Plan.hesapla(g, emptyMap(), t("07:57")).single()   // 5 dk yürüyüş, 08:00 kaçar
        assertEquals(t("08:30"), s.bacaklar[0].kalkis); assertEquals(6, s.bacaklar[0].sure); assertEquals(t("08:37"), s.varis)
        assertEquals(t("08:30"), s.sonSefer)
    }

    @Test fun canliOtobusCizelgeninOnunde() {
        val g = Plan.Girdi(listOf(d("1", 60, "A")), listOf(d("3", 60, "A")), mapOf("A" to r1), setOf("A"), setOf("A"), emptyMap())
        val c = mapOf("1" to listOf(Gelis("A", "", listOf(Otobus("A", "06 A 1", 420, false, null, null, null, null)), null)))
        val s = Plan.hesapla(g, c, t("07:58")).single()
        assertTrue(s.bacaklar[0].canli); assertEquals(t("08:05"), s.bacaklar[0].kalkis)
    }

    @Test fun tersYoneGitmez() {
        val g = Plan.Girdi(listOf(d("3", 60, "A")), listOf(d("1", 60, "A")), mapOf("A" to r1), setOf("A"), setOf("A"), emptyMap())
        assertTrue(Plan.hesapla(g, emptyMap(), t("07:50")).isEmpty())
    }

    @Test fun aktarma() {
        val g = Plan.Girdi(listOf(d("1", 60, "A")), listOf(d("9", 60, "B")), mapOf("A" to r1, "B" to r2), setOf("A"), setOf("B"), emptyMap())
        val s = Plan.hesapla(g, emptyMap(), t("07:55")).single()
        assertEquals(listOf("A", "B"), s.bacaklar.map { it.hat }); assertEquals("2", s.bacaklar[1].bin.no)
        assertEquals(17, s.bekleme); assertEquals(t("08:25"), s.varis)
    }

    @Test fun istasyonaYuruyerekAktarma() {
        val m = rota("M1" to listOf("08:20"), "M2" to listOf("08:23"))
        val g = Plan.Girdi(listOf(d("1", 60, "A")), listOf(d("M2", 60, "M1-D")), mapOf("A" to r1, "M1-D" to m), setOf("A"), setOf("M1-D"), mapOf("2" to listOf("M1")))
        val s = Plan.hesapla(g, emptyMap(), t("07:55")).single()
        assertEquals(4, s.aktarmaYuru); assertTrue(s.aktarmaKesin)
    }

    @Test fun geceYarisiSonrasi() {
        assertTrue(t("00:35") > t("23:50")); assertEquals("00:35", Saat.yaz(t("00:35")))
        val r = rota("1" to listOf("23:50", "00:20"), "2" to listOf("23:55", "00:25"))
        val g = Plan.Girdi(listOf(d("1", 60, "A")), listOf(d("2", 60, "A")), mapOf("A" to r), setOf("A"), setOf("A"), emptyMap())
        assertEquals("00:20", Saat.yaz(Plan.hesapla(g, emptyMap(), t("23:58")).single().bacaklar[0].kalkis))
    }

    @Test fun geceKalanSeferler() {
        val l = listOf("06:00", "23:50", "00:35").map(::t).sorted()
        assertEquals(listOf(t("00:35")), Saat.kalan(l, t("00:10")))
        assertEquals("06:00", Saat.yaz(Saat.kalan(l, t("01:05")).first()))
        assertTrue(Saat.kalan(listOf(t("06:00")), t("23:00")).isEmpty())
    }

    @Test fun sikSeferdeOndekiTreniSaymaz() {
        fun d4(b: Int) = (0..10).map { "08:%02d".format(b + it * 4) }   // 4 dakikada bir tren
        val m = rota("M1" to d4(0), "M25" to d4(2), "M34" to d4(5), "M27" to d4(7), "M24" to d4(9), "M26" to d4(11))
        val g = Plan.Girdi(listOf(d("M1", 60, "M1-G")), listOf(d("M26", 60, "M1-G")), mapOf("M1-G" to m), setOf("M1-G"), setOf("M1-G"), emptyMap())
        assertEquals(11, Plan.hesapla(g, emptyMap(), t("08:07")).single().bacaklar[0].sure)
    }

    @Test fun adlar() {
        assertEquals("ODTÜ Metro İstasyonu", duzgun("ODTÜ METRO İSTASYONU")); assertEquals("15 Temmuz Kızılay", duzgun("15 TEMMUZ KIZILAY"))
        assertEquals("M1", hatAdi("M1-D")); assertEquals("220-7", hatAdi("220-7"))
    }
}
