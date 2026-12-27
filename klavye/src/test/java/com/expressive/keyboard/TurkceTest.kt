package com.expressive.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Türkçe harf kuralı, sözlük ve düzeltme denetimi. */
class TurkceTest {
    private fun oku(ad: String) = File("src/main/assets/dict/$ad.txt").readLines().filter { it.isNotBlank() }
    private val tr get() = Languages.byId("tr")!!

    private fun kur() {
        Harf.dil(tr)
        WordPredictorEngine.installDictionary(
            tr, oku("tr"), RareWords.parse(oku("tr_more")),
            oku("tr_typos").map { it.split(' ') }.associate { it[0] to it[1] },
            bigrams = BigramModel(java.nio.ByteBuffer.wrap(File("src/main/assets/dict/tr_bi.txt").readBytes()), false),
            trigrams = BigramModel(java.nio.ByteBuffer.wrap(File("src/main/assets/dict/tr_tri.txt").readBytes()), true),
            names = oku("tr_names").toSet()
        )
    }

    @Test fun harfler() {
        Harf.dil(tr)
        assertEquals("İSTANBUL", "istanbul".buyut())
        assertEquals("IŞIK", "ışık".buyut())
        assertEquals("ışık", "IŞIK".kucult())
        assertEquals("istanbul", "İSTANBUL".kucult())
        Harf.dil(Languages.byId("en")!!)
        assertEquals("INFO", "info".buyut())
        assertEquals("info", "INFO".kucult())
    }

    @Test fun duzeltme() {
        kur()
        for ((yanlis, dogru) in listOf("degil" to "değil", "icin" to "için", "cok" to "çok", "herkez" to "herkes", "guzel" to "güzel", "Istanbul" to "İstanbul")) {
            val s = WordPredictorEngine.predict(yanlis, "", null, tr, false, "NORMAL")!!
            println("DENEME $yanlis -> ${s.chips.map { it.commitWord }}")
            assertTrue("$yanlis: ${s.chips.map { it.commitWord }}", s.chips.any { it.commitWord == dogru })
        }
    }

    @Test fun tamamlamaVeSonraki() {
        kur()
        for (w in listOf("mer", "teş", "gel", "ist", "nas")) println("DENEME $w -> ${WordPredictorEngine.predict(w, "", null, tr, false, "NORMAL")!!.chips.map { it.commitWord }}")
        for (w in listOf("nasıl", "çok", "iyi", "seni", "günaydın")) {
            val s = WordPredictorEngine.predict("", w, null, tr, false, "NORMAL")
            println("DENEME [$w] -> ${s!!.chips.map { it.commitWord }}")
            assertNotNull(s)
        }
    }

    /** Ortadaki öneri hiçbir zaman boş kalmaz; kelime sürüyorsa ortada tamamlanmış hali durur. */
    @Test fun ortaOneri() {
        kur()
        val cumle = "merhaba nasılsın bugün hava çok güzel akşam eve geliyorum tamam görüşürüz xqzw".split(' ')
        for (k in cumle) for (n in 1..k.length) {
            val c = WordPredictorEngine.predict(k.take(n), "", null, tr, false, "NORMAL")!!.chips
            assertTrue("${k.take(n)}: $c", c.size == 3 && c[1].displayText.isNotBlank())
        }
        println("DENEME gel -> ${WordPredictorEngine.predict("gel", "", null, tr, false, "NORMAL")!!.chips.map { it.displayText }}")
    }

    @Test fun sesliMetin() {
        val a = Sesle.Ayar(gonder = true, duzeltmeler = mapOf("banka max" to "Bankamatik"))
        fun h(s: String) = Sesle.hazirla(s, a, mapOf("evadresim" to "Atatürk Cad. 5"), true)
        assertEquals("yarın geliyor musun?", h("ııı yarın geliyor musun").metin)
        assertEquals("tamam, geliyorum", h("tamam virgül geliyorum").metin)
        assertEquals("olur\nİyi günler.", h("olur yeni satır iyi günler nokta").metin)
        assertEquals("Atatürk Cad. 5", h("Ev adresim").metin)
        assertEquals("Bankamatik nerede", h("banka max nerede").metin)
        h("beş dakikaya oradayım mesajı gönder").let { assertEquals("beş dakikaya oradayım", it.metin); assertTrue(it.gonder) }
        h("bunu ona gönderdim").let { assertEquals("bunu ona gönderdim", it.metin); assertTrue(!it.gonder) }
        assertEquals("elli emmi hemen", h("elli emmi hemen").metin)
    }

    @Test fun gboardZip() {
        val b = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(b).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("dictionary.txt"))
            z.write("# Gboard Dictionary version:1\n# Gboard Dictionary format:shortcut\tword\tlanguage_tag\nslm\tSelamün aleyküm\ttr-TR\n\tkuzum\ttr-TR\n".toByteArray())
        }
        val i = Getir.coz(Getir.metin(b.toByteArray().inputStream())) as Getir.Icerik.Gboard
        assertEquals(listOf(Getir.Kayit("slm", "Selamün aleyküm", "tr-TR"), Getir.Kayit("", "kuzum", "tr-TR")), i.kayitlar)
    }

    @Test fun whatsappSohbeti() {
        val s = "26.12.2026 15:12 - Mesajlar uçtan uca şifrelidir.\n26.12.2026 15:12 - Burak: naber la\nikinci satır\n26.12.2026 15:13 - Ali: iyiyim\n[26.12.2026 15:14:05] Burak: <Medya dahil edilmedi>\n26.12.2026 15:15 - Burak: bak https://a.com olur"
        val i = Getir.coz(s) as Getir.Icerik.Sohbet
        assertEquals(setOf("Burak", "Ali"), i.kisiler.keys)
        assertEquals(listOf("naber la", "ikinci satır", "bak .  olur"), i.kisiler["Burak"])
    }

    @Test fun kisayolAnahtari() {
        assertEquals("iban", Kisayollar.duzelt(" İBAN "))
        assertEquals(null, Kisayollar.duzelt("iki kelime"))
    }
}
