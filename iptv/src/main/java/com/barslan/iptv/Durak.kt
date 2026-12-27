package com.barslan.iptv

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile

/**
 * Canlı yayını durdurma: duraklatınca yayın telefona/TV'ye yazılmaya başlar, sürdürünce yazılan dosyadan devam edilir.
 * Oynatıcının kendi bağlantısı kapatıldığı için sağlayıcıda ikinci bir bağlantı harcanmaz.
 */
object Durak {
    var aktif by mutableStateOf(false); private set
    /** Duraklatma anı; ne kadar geride olduğumuzu gösterir. */
    var bas by mutableLongStateOf(0L); private set
    @Volatile var yaziyor = false; private set
    @Volatile private var no = 0
    val dosya get() = File(Merkez.ctx.cacheDir, "durak.ts")

    fun basla(o: Oge) {
        bitir(); val n = ++no; aktif = true; bas = System.currentTimeMillis(); yaziyor = true; dosya.delete()
        Merkez.havuz.execute {
            runCatching {
                val u = Merkez.adres(o) ?: throw IOException("Adres yok")
                FileOutputStream(dosya).use { c ->
                    fun dur() = n != no || System.currentTimeMillis() - bas > 3 * 3_600_000L || (dosya.parentFile?.usableSpace ?: 0) < 400_000_000L
                    if (".m3u8" in u) Akitici.hls(u, o.ua, c, { dur() }) { _, _ -> } else Akitici.duz(u, o.ua, c, { dur() }) { }
                }
            }
            if (n == no) yaziyor = false
        }
    }
    fun bitir() { no++; aktif = false; yaziyor = false; runCatching { dosya.delete() } }

    /** Büyümekte olan dosyayı okur: sona gelince yeni veri bekler. */
    class Kaynak : BaseDataSource(true) {
        private var f: RandomAccessFile? = null; private var u: Uri? = null; private val benim = no
        override fun open(d: DataSpec): Long {
            u = d.uri; transferInitializing(d); var t = 0
            while (dosya.length() <= d.position && yaziyor && t++ < 400) bekle()
            f = RandomAccessFile(dosya, "r").apply { seek(d.position) }; transferStarted(d); return C.LENGTH_UNSET.toLong()
        }
        override fun read(b: ByteArray, o: Int, n: Int): Int { if (n == 0) return 0; val r = f ?: throw IOException("Kapalı")
            while (true) { val k = r.read(b, o, n); if (k > 0) { bytesTransferred(k); return k }; if (!yaziyor || benim != no) return C.RESULT_END_OF_INPUT; bekle() } }
        private fun bekle() { try { Thread.sleep(60) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException() } }
        override fun getUri() = u
        override fun close() { if (f != null) { f?.close(); f = null; transferEnded() } }
        class Fabrika : DataSource.Factory { override fun createDataSource() = Kaynak() }
    }
}

/** Yayını dosyaya aktarır: düz akış ya da HLS parçaları. Kayıt, indirme ve durdurma ortak kullanır. */
object Akitici {
    fun duz(u: String, ua: String, c: FileOutputStream, dur: () -> Boolean, ilerle: (Long) -> Unit) {
        var hata = 0; var top = 0L; val b = ByteArray(64 * 1024)
        while (!dur()) try {
            val k = Ag0.ac(u, ua, 20_000)
            try { k.inputStream.use { i -> while (!dur()) { val n = i.read(b); if (n < 0) break; c.write(b, 0, n); top += n; hata = 0; ilerle(top) } } } finally { k.disconnect() }
        } catch (e: IOException) { if (e is java.io.FileNotFoundException || ++hata > 20) throw e; Thread.sleep(if (hata == 1) 300 else 3000) }
    }
    /** [ilerle]: canlıda (bayt, 0), hazır videoda (parça, toplam parça). */
    fun hls(u0: String, ua: String, c: FileOutputStream, dur: () -> Boolean, ilerle: (Long, Long) -> Unit) {
        fun tam(t: String, s: String) = java.net.URL(java.net.URL(t), s.trim()).toString()
        var u = u0; var t = Ag0.yazi(u, ua)
        if ("#EXT-X-STREAM-INF" in t) {
            val l = t.lines(); var iyi = -1L; var sec = ""
            l.forEachIndexed { i, s -> if (s.startsWith("#EXT-X-STREAM-INF")) { val w = Regex("[:,]BANDWIDTH=(\\d+)").find(s)?.groupValues?.get(1)?.toLong() ?: 0; val a = l.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }; if (a != null && w > iyi) { iyi = w; sec = a } } }
            u = tam(u, sec); t = Ag0.yazi(u, ua)
        }
        val alinan = HashSet<String>(); var top = 0L; var hata = 0
        while (!dur()) {
            if (Regex("#EXT-X-KEY:METHOD=(?!NONE)").containsMatchIn(t)) throw IllegalStateException("Şifreli yayın kaydedilemiyor")
            val parca = t.lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { tam(u, it) }; val harita = Regex("#EXT-X-MAP:URI=\"([^\"]+)\"").find(t)?.groupValues?.get(1)?.let { tam(u, it) }
            val hepsi = listOfNotNull(harita) + parca; val vod = "#EXT-X-ENDLIST" in t
            for (s in hepsi) {
                if (dur()) return
                if (s in alinan) continue
                // Yarım inen parça dosyayı bozmasın: önce belleğe alınır
                var d = 0
                while (true) try { val b = Ag0.akis(s, ua) { it.readBytes() }; c.write(b); top += b.size; hata = 0; break } catch (e: IOException) { if (vod && ++d > 5) throw e; if (!vod) { if (++hata > 8) throw e; break }; Thread.sleep(1000L * d) }
                alinan.add(s); ilerle(if (vod) alinan.size.toLong() else top, if (vod) hepsi.size.toLong() else 0)
            }
            if (vod) return
            Thread.sleep(2000); t = runCatching { Ag0.yazi(u, ua) }.getOrElse { if (++hata > 20) throw it; t }
        }
    }
}
