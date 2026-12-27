package com.barslan.iptv

import java.net.InetAddress
import org.junit.Assert.*
import org.junit.Test

class SafTest {
    private val liste = """#EXTM3U x-tvg-url="http://a/epg.xml.gz"
#EXTINF:-1 tvg-id="TRT1.tr" tvg-logo="http://l/1.png" group-title="Ulusal, Genel" catchup="default" catchup-days="3" catchup-source="http://a/arc?s={utc}&d={duration}",TR: TRT 1 FHD
#EXTVLCOPT:http-user-agent=VLC
http://a/live/1.ts
#EXTINF:-1 group-title="Filmler",Bir Film (2020)
http://a/movie/u/p/2.mkv
#EXTINF:-1 group-title="Diziler",Bir Dizi S01 E02
http://a/series/u/p/3.mp4
#EXTINF:-1 group-title="Diziler",Bir Dizi S01 E03
http://a/series/u/p/4.mp4
#EXTINF:-1 tvg-id="",Kanal 24x7
http://a/k.m3u8|User-Agent=X%20Y&Referer=http://r/
"""
    @Test fun m3u() {
        val l = ArrayList<Oge>(); val m = M3u("k"); m.oku(liste.reader().buffered()) { l.add(it) }
        assertEquals("http://a/epg.xml.gz", m.epg); assertEquals(6, l.size)
        val t = l[0]; assertEquals("Ulusal, Genel", t.grup); assertEquals("TR: TRT 1 FHD", t.ad); assertEquals("VLC", t.ua); assertEquals("trt1.tr", t.epg); assertEquals(3, t.arsiv)
        assertEquals("http://a/arc?s=100&d=50", M3u.arsivAdresi(t, 100, 150, 999))
        assertEquals(listOf(CANLI, FILM, DIZI, BOLUM, BOLUM, CANLI), l.map { it.tur })
        assertEquals("Bir Dizi", l[2].ad); assertEquals(l[2].anahtar, l[3].ust); assertEquals(3, l[4].bolum)
        assertEquals("http://a/k.m3u8", l[5].url); assertEquals("X Y", l[5].ua); assertEquals("http://r/", l[5].referer)
        assertEquals(6, l.map { it.anahtar }.toSet().size)
    }
    @Test fun adlar() {
        assertEquals("TRT 1", Metin.temizAd("TR: TRT 1 FHD")); assertEquals("BEIN SPORTS 1", Metin.temizAd("|TR| BEIN SPORTS 1 ᶠᴴᴰ HEVC")); assertEquals("ATV", Metin.temizAd("ATV")); assertEquals("TRT HABER", Metin.temizAd("TRT HABER"))
        assertEquals("FHD", Metin.kalite("TRT 1 FHD")); assertEquals("HD", Metin.kalite("ATV HD")); assertEquals("", Metin.kalite("HDTurk"))
        assertEquals("isik cagri", Metin.ara("IŞIK, Çağrı!"))
        assertTrue(Metin.yetiskin("TR | XXX")); assertTrue(Metin.yetiskin("FOR ADULTS")); assertFalse(Metin.yetiskin("Ulusal 180"))
        assertEquals(Triple("Dizi", 2, 14), Metin.bolumAyir("Dizi - 2. Sezon 14. Bölüm"))
        assertNull(Metin.bolumAyir("Kanal 24"))
        assertTrue(Metin.macMi("Beşiktaş - Galatasaray")); assertTrue(Metin.macMi("Türkiye vs İtalya")); assertFalse(Metin.macMi("Beşiktaş Haberleri")); assertFalse(Metin.macMi("Beşiktaş - Göztepe Maç Özeti"))
        assertEquals(Triple("http://h:80", "u", "p"), M3u.xtreamMi("http://h:80/get.php?username=u&password=p&type=m3u_plus"))
    }
    @Test fun epg() {
        assertEquals(1798392600000, Xmltv.zaman("20261227203000 +0300"))
        val p = ArrayList<Program>(); val k = HashMap<String, List<String>>()
        Xmltv.oku("""<?xml version="1.0"?><!DOCTYPE tv SYSTEM "xmltv.dtd"><tv><channel id="A.tr"><display-name>A &amp; B</display-name></channel><programme start="20261227203000 +0300" stop="20261227213000 +0300" channel="A.tr"><title>Haber</title><desc>x</desc></programme></tv>""".byteInputStream(), { a, b -> k[a] = b }, { p.add(it) })
        assertEquals(listOf("A & B"), k["a.tr"]); assertEquals("Haber", p[0].ad); assertEquals(3_600_000, p[0].bit - p[0].bas)
    }
    @Test fun altyazi() {
        val l = Altyazi.coz("1\r\n00:00:01,500 --> 00:00:03,000\r\n<i>Merhaba</i>\r\nDünya\r\n\r\n2\r\n00:00:04,000 --> 00:00:05,000\r\nİki\r\n")
        assertEquals("Merhaba\nDünya", Altyazi.simdi(l, 2000)); assertEquals("", Altyazi.simdi(l, 3500)); assertEquals("İki", Altyazi.simdi(l, 4000))
        assertEquals("şğı", Altyazi.yaziya("şğı".toByteArray(charset("windows-1254"))))
        assertEquals("Selam", Altyazi.simdi(Altyazi.coz("WEBVTT\n\n00:01.000 --> 00:02.000\nSelam\n"), 1500))
    }
    @Test fun esitleme() {
        val a = Kayit("k", "1", 5); assertTrue(Birlestir.yeni(null, a)); assertFalse(Birlestir.yeni(a, a)); assertTrue(Birlestir.yeni(a, a.copy(t = 6, s = true)))
        val b = a.copy(v = "2"); assertTrue(Birlestir.yeni(a, b) != Birlestir.yeni(b, a))
        val kod = Kilit.yeniKod(); val s = Takas(Kilit(kod)) { x, _ -> "yankı:$x" }; val p = s.ac(0)
        assertEquals("yankı:selam", Takas.sor(Kilit(kod.lowercase()), InetAddress.getLoopbackAddress(), p, "selam"))
        assertThrows(Exception::class.java) { Takas.sor(Kilit("AAAABBBBCCCC"), InetAddress.getLoopbackAddress(), p, "selam") }
        s.kapat()
    }
}
