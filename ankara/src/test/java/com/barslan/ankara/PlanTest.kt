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

    @Test fun ucret() {
        fun u(k: Kart, vararg s: String) = Ucret.yolculuk(k, s.map { "1" to t(it) })
        assertEquals(60.0, u(Kart.TAM, "12:00", "12:30"), 0.0); assertEquals(32.0, u(Kart.INDIRIMLI, "12:00", "12:30"), 0.0)
        assertEquals(80.0, u(Kart.TAM, "12:00", "13:20"), 0.0)                    // 75 dk geçti
        assertEquals(120.0, u(Kart.TAM, "12:00", "12:20", "12:40", "13:00"), 0.0) // üçüncü aktarma tam
        assertEquals(92.0, u(Kart.KREDI, "12:00", "12:30"), 0.0); assertEquals(30.0, u(Kart.TAM, "06:20"), 0.0)
        assertEquals(1760.0, Ucret.aylik(Kart.TAM, 2, 0, 22, false), 0.0); assertEquals(2640.0, Ucret.aylik(Kart.TAM, 2, 1, 22, false), 0.0)
        assertEquals(33, Ucret.basabas(20.0)); assertEquals("1.760 TL", Ucret.yaz(1760.0)); assertEquals("17,50 TL", Ucret.yaz(17.5))
    }

    @Test fun geceGunduz() {
        assertTrue(WCiz.gece(360, 17.8)); assertFalse(WCiz.gece(360, 17.0)); assertFalse(WCiz.gece(172, 20.0)); assertTrue(WCiz.gece(172, 21.0)); assertTrue(WCiz.gece(360, 7.5))
    }

    @Test fun duyurudakiHatlar() {
        val b = setOf("413", "297", "100", "221-3")
        assertEquals(listOf("413", "221-3"), duyuruHatlari("413 ve 221-3 numaralı hatlar 100 metre ilerideki durağı kullanacak. Tel: 0312 507 10 00", b))
        assertEquals(listOf("M1"), duyuruHatlari("M1 metrosunda 297 kişi", b))
        assertEquals("a\nb & c", duzMetin("<p>a</p><b>b</b> &amp; c"))
    }

    @Test fun duyuruBasligi() {
        assertEquals("373 numaralı otobüs hattında geçici güzergâh değişikliği", cumle("373 NUMARALI OTOBÜS HATTINDA GEÇİCİ GÜZERGÂH DEĞİŞİKLİĞİ."))
        assertEquals("EGO genel müdürlüğünde yangın", cumle("EGO GENEL MÜDÜRLÜĞÜNDE YANGIN"))
        assertTrue(Duyuru("1", "373 numaralı otobüs hattımız normal güzergâhına dönmüştür", "", "").bitti)
    }

    @Test fun cekimler() {
        val l = Ucret.cekimler(Kart.TAM, listOf("413" to 600, "M1-D" to 630, "442" to 660)); assertEquals(listOf(40.0, 20.0, 150.0), l.map { it.tutar }); assertEquals(listOf(0, 1, 0), l.map { it.aktarma })
    }

    @Test fun paylasilanKonum() {
        assertEquals(Nokta(39.9251, 32.8369), Paylas.nokta("https://www.google.com/maps/place/An%C4%B1t/@39.92,32.83,17z/data=!3d39.9251!4d32.8369"))
        assertEquals(Nokta(39.9208, 32.8541), Paylas.nokta("https://maps.google.com/?q=39.9208%2C32.8541")); assertNull(Paylas.nokta("Kızılay, Ankara"))
        assertEquals("Kuğulu Park", Paylas.ad("https://www.google.com/maps/place/Ku%C4%9Fulu+Park/data=x"))
    }

    @Test fun digerHatlar() {
        val b = Bacak("A", d("1", 60), d("3", 60), t("08:00"), false, 2, 6, "", null)
        assertEquals(listOf("C"), Plan.digerleri(b, mapOf("A" to r1, "B" to r2, "C" to r1, "D" to r1.reversed())))
    }

    @Test fun kartBakiyesi() {
        assertEquals(3, KartIsleri.kacBinis(120.0, 40.0)); assertEquals(2, KartIsleri.kacBinis(119.0, 40.0)); assertEquals(0, KartIsleri.kacBinis(50.0, 0.0))
        assertTrue(KartIsleri.az(79.0, 40.0)); assertFalse(KartIsleri.az(80.0, 40.0)); assertFalse(KartIsleri.bakiyeli(Kart.ABONMAN))
    }

    @Test fun adlar() {
        assertEquals("ODTÜ Metro İstasyonu", duzgun("ODTÜ METRO İSTASYONU")); assertEquals("15 Temmuz Kızılay", duzgun("15 TEMMUZ KIZILAY"))
        assertEquals("M1", hatAdi("M1-D")); assertEquals("220-7", hatAdi("220-7"))
    }
}
