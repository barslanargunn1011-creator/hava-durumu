package com.barslan.dosyalar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Environment
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Araçlar, arama dizini, koleksiyonlar ve kasa gerçek dosyalarla. "Tüm dosyalara erişim" izni verilmiş olmalı. */
@RunWith(AndroidJUnit4::class)
class AraclarTest {
    private val c = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = Environment.getExternalStorageDirectory()
    private val dir = File(root, "Download/deneme")

    @Before fun hazirla() { assertTrue("izin yok", Environment.isExternalStorageManager()); dir.mkdirs() }

    private fun txt(name: String, text: String) = File(dir, name).apply { writeText(text) }
    private fun pdfOf(name: String, text: String) = textToPdf(c, txt(name, text)).files.single()
    private fun pages(f: File, pw: String = "") = PDDocument.load(f, pw).use { it.numberOfPages }
    private fun picture(name: String, text: String): File = File(dir, name).apply {
        val b = Bitmap.createBitmap(1200, 700, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(Color.WHITE); drawText(text, 60f, 350f, Paint().apply { textSize = 90f; color = Color.BLACK }) }
        outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }

    @Test fun pdfAraclari() {
        val long = pdfOf("uzun.txt", (1..200).joinToString("\n") { "Satır $it: ığüşöç İĞÜŞÖÇ" })
        val n = pages(long)
        assertTrue(n >= 3)
        val short = pdfOf("kisa.txt", "Merhaba")
        assertEquals(n + 1, pages(pdfMerge(c, listOf(long, short)).files.single()))
        assertEquals(2, pages(pdfSplit(c, long, "1, 3").files.single()))
        assertEquals(n, pdfSplit(c, long, "").files.size)
        assertEquals(n - 1, pages(pdfPages(c, long, "2", false).files.single()))
        PDDocument.load(pdfPages(c, long, "1", true).files.single()).use { assertEquals(90, it.getPage(0).rotation) }
        assertEquals(n, pages(pdfWatermark(c, long, "GİZLİ ÖRNEK").files.single()))
        assertEquals(n, pdfToImages(c, long).files.size)
        val locked = pdfLock(c, long, "abcd1234").files.single()
        assertThrows(Exception::class.java) { pages(locked) }
        assertThrows(ToolError::class.java) { pdfUnlock(c, locked, "yanlis") }
        assertThrows(ToolError::class.java) { pdfMerge(c, listOf(locked, short)) }
        assertEquals(n, pages(pdfUnlock(c, locked, "abcd1234").files.single()))
        assertThrows(ToolError::class.java) { pdfSplit(c, short, "1-9") }
    }

    @Test fun resimAraclari() {
        val a = picture("a.jpg", "DENEME YAZISI")
        val b = picture("b.jpg", "IKINCI RESIM")
        // Gürültülü büyük fotoğraf: sıkıştırma gerçekten küçültmeli
        val noise = File(dir, "gurultu.jpg").apply {
            val bmp = Bitmap.createBitmap(2000, 2000, Bitmap.Config.ARGB_8888)
            val r = java.util.Random(1); bmp.setPixels(IntArray(4_000_000) { r.nextInt() or (0xFF shl 24) }, 0, 2000, 0, 0, 2000, 2000)
            outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        }
        val big = imagesToPdf(c, listOf(noise, a)).files.single()
        assertEquals(2, pages(big))
        assertTrue(pdfCompress(c, big, true).files.single().length() < big.length() / 2)
        listOf("jpg", "png", "webp").forEach { assertEquals(1200, decodeImage(convertImages(c, listOf(a), it).files.single(), 4000).width) }
        (0..2).forEach { assertTrue(joinImages(c, listOf(a, b), it).files.single().length() > 0) }
        assertTrue(imagesToText(listOf(a)).text!!.contains("DENEME"))
        val hidden = decodeImage(hideAreas(c, a, listOf(RectF(0f, 0f, 1f, 1f)), true).files.single(), 4000)
        assertTrue(Color.red(hidden.getPixel(600, 330)) < 10)
        assertThrows(ToolError::class.java) { imagesToText(listOf(File(dir, "bos.png").apply { outputStream().use { Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) } })) }
    }

    @Test fun videoAraclari() {
        val v = File(root, "Download/ornek.mp4")
        assumeTrue("örnek video yok", v.exists())
        val len = videoLength(v)
        val cut = cutVideo(c, v, 2000, 5000, video = true, audio = true).files.single()
        assertTrue("kesit ${videoLength(cut)}", videoLength(cut) in 2500..5500 && videoLength(cut) < len)
        assertNotNull(videoFrame(cut, 0))
        assertTrue(videoLength(cutVideo(c, v, 0, Long.MAX_VALUE / 2000, video = true, audio = false).files.single()) > len - 1000)
        assertTrue(videoLength(cutVideo(c, v, 0, Long.MAX_VALUE / 2000, video = false, audio = true).files.single()) > len - 1000)
    }

    @Test fun aramaVeKoleksiyon() = runBlocking {
        val inside = pdfOf("belge17.txt", "Sayın abone, son ödeme tarihi 12.01.2027. İGDAŞ doğalgaz. zürafakelime")
        txt("Kira Sözleşmesi 2026.txt", "x"); txt("notebook fiyat.txt", "x"); txt("Elektrik FATURASI.txt", "x")
        val wa = File(root, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents").apply { mkdirs() }
        val old = File(wa, "eski.txt").apply { writeText("x".repeat(5000)); setLastModified(System.currentTimeMillis() - 200L * 86_400_000) }
        picture("ekran.jpg", "KANGURU 4455")
        TextIndex.update(c, root)
        assertTrue(smartSearch(c, root, "ZÜRAFAKELİME").any { it.file == inside && it.snippet.contains("zürafakelime") })
        assertTrue(smartSearch(c, root, "kanguru").any { it.file.name == "ekran.jpg" })
        assertTrue(smartSearch(c, root, "eski").any { it.file == old })
        val s = sortCollections(c, root).associateBy { it.file.name }
        assertEquals(BillKind.GAS, s[inside.name]?.bill)
        assertEquals(BillKind.POWER, s["Elektrik FATURASI.txt"]?.bill)
        assertEquals(Coll.CONTRACT, s["Kira Sözleşmesi 2026.txt"]?.coll)
        assertNull(s["notebook fiyat.txt"])
        assertTrue(oldChatBytes(root, 90) >= 5000)
    }

    @Test fun kasa() {
        val f = txt("gizli.txt", "sir")
        Vault.setPin(c, "1357")
        assertNull(Vault.check(c, "1357"))
        assertNotNull(Vault.check(c, "0000"))
        assertTrue(Vault.add(c, f)); assertFalse(f.exists())
        val kept = Vault.list(c).single { it.name == "gizli.txt" }
        noteOpened(c, kept); assertTrue(openedFiles(c).none { it.first == kept })
        // Dış uygulamayla açabilmek için paylaşım adresi üretilebilmeli
        assertNotNull(androidx.core.content.FileProvider.getUriForFile(c, "com.barslan.dosyalar.files", kept))
        assertEquals("sir", Vault.takeOut(c, kept)!!.readText()); assertTrue(f.exists())
        repeat(5) { Vault.check(c, "0000") }
        assertNotNull("bekleme çalışmıyor", Vault.check(c, "1357"))
        c.getSharedPreferences("kasa", 0).edit().clear().commit()
    }
}
