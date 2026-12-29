package com.barslan.maclar

import android.graphics.Bitmap
import android.graphics.Color
import coil.size.Size
import coil.transform.Transformation

/** Beyaz kutuyla gelen logoların zeminini saydam yapar. Yalnız kenardan başlayan beyaz silinir; armanın içindeki beyaz kalır. */
object BeyazSil : Transformation {
    override val cacheKey = "beyaz-sil-1"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; if (w < 8 || h < 8) return input
        val b = if (input.config == Bitmap.Config.ARGB_8888) input else input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h)
        fun koyuluk(c: Int) = 255 - minOf(Color.red(c), Color.green(c), Color.blue(c))
        fun beyaz(c: Int) = Color.alpha(c) > 250 && koyuluk(c) <= 14
        if (listOf(0, w - 1, (h - 1) * w, h * w - 1).any { !beyaz(p[it]) }) return input
        val sil = BooleanArray(w * h); val sira = IntArray(w * h); var son = 0
        fun ekle(i: Int) { if (!sil[i] && beyaz(p[i])) { sil[i] = true; sira[son++] = i } }
        for (x in 0 until w) { ekle(x); ekle((h - 1) * w + x) }; for (y in 0 until h) { ekle(y * w); ekle(y * w + w - 1) }
        var n = 0
        while (n < son) { val i = sira[n++]; val x = i % w; if (x > 0) ekle(i - 1); if (x < w - 1) ekle(i + 1); if (i >= w) ekle(i - w); if (i < w * (h - 1)) ekle(i + w) }
        if (w * h - son < w * h * .12f) return input // geriye neredeyse bir şey kalmıyorsa logo zaten beyazdır
        for (i in p.indices) { if (sil[i]) { p[i] = 0; continue }
            val x = i % w; val kenar = x > 0 && sil[i - 1] || x < w - 1 && sil[i + 1] || i >= w && sil[i - w] || i < w * (h - 1) && sil[i + w]; if (!kenar) continue
            // Kenardaki yarı beyaz pikselden beyaz payı çıkarılır, açık renkli çerçeve kalmaz
            val c = p[i]; val a = (koyuluk(c) / 110f).coerceIn(0f, 1f); if (a >= 1f) continue; if (a <= .02f) { p[i] = 0; continue }
            fun r(v: Int) = ((v - 255 * (1 - a)) / a).toInt().coerceIn(0, 255)
            p[i] = Color.argb((a * 255).toInt(), r(Color.red(c)), r(Color.green(c)), r(Color.blue(c))) }
        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888)
    }
}

/** Kaynakta logosu olmayan takımların kendi sitesinden alınan logosu (assets/logo/<takım numarası>.png). */
object Logolar { private val var_ by lazy { runCatching { Depo.logoListesi().mapNotNull { it.substringBefore('.').toIntOrNull() }.toSet() }.getOrDefault(emptySet()) }
    fun sec(id: Int, url: String) = if (id in var_) "file:///android_asset/logo/$id.png" else url }

/** Kulüp fotoğrafları kimi yerde boydan, kimi yerde üstü boş gelir. Zemini saydam olanlarda kişinin başı bulunup kare olarak kırpılır; ötekilere dokunulmaz. */
object YuzKirp : Transformation {
    override val cacheKey = "yuz-kirp-1"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; if (!input.hasAlpha() || w < 24 || h < 24) return input
        val b = if (input.config == Bitmap.Config.ARGB_8888) input else input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h); fun dolu(x: Int, y: Int) = Color.alpha(p[y * w + x]) > 110
        val ust = (0 until h).firstOrNull { y -> (0 until w).count { dolu(it, y) } >= maxOf(3, w / 50) } ?: return input
        if (dolu(0, ust) && dolu(w - 1, ust)) return input // zemini dolu
        var sol = w; var sag = 0; for (y in ust until h step 2) for (x in 0 until w) if (dolu(x, y)) { if (x < sol) sol = x; if (x > sag) sag = x }
        val en = sag - sol; if (en < 16) return input
        var t = 0L; var n = 0; for (y in ust until minOf(h, ust + en / 4)) for (x in 0 until w) if (dolu(x, y)) { t += x; n++ }
        if (n == 0) return input
        val k = (en * .66f).toInt().coerceIn(12, minOf(w, h)); val x = ((t / n).toInt() - k / 2).coerceIn(0, w - k); val y = (ust - k / 14).coerceIn(0, h - k)
        return Bitmap.createBitmap(b, x, y, k, k)
    }
}
