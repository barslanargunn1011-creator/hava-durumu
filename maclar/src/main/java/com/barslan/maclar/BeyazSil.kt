package com.barslan.maclar

import android.graphics.Bitmap
import android.graphics.Color
import coil.size.Size
import coil.transform.Transformation

/** Beyaz kutuyla gelen logoların zeminini saydam yapar. Yalnız kenardan başlayan beyaz silinir; armanın içindeki beyaz kalır. */
object BeyazSil : Transformation {
    override val cacheKey = "beyaz-sil-2"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; if (w < 8 || h < 8) return input
        val b = if (input.config == Bitmap.Config.ARGB_8888) input else input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h)
        fun koyuluk(c: Int) = 255 - minOf(Color.red(c), Color.green(c), Color.blue(c))
        fun beyaz(c: Int) = Color.alpha(c) > 250 && koyuluk(c) <= 26
        if (listOf(0, w - 1, (h - 1) * w, h * w - 1).any { !beyaz(p[it]) }) return input
        val sil = BooleanArray(w * h); val sira = IntArray(w * h); var son = 0
        fun ekle(i: Int) { if (!sil[i] && beyaz(p[i])) { sil[i] = true; sira[son++] = i } }
        for (x in 0 until w) { ekle(x); ekle((h - 1) * w + x) }; for (y in 0 until h) { ekle(y * w); ekle(y * w + w - 1) }
        var n = 0
        while (n < son) { val i = sira[n++]; val x = i % w; if (x > 0) ekle(i - 1); if (x < w - 1) ekle(i + 1); if (i >= w) ekle(i - w); if (i < w * (h - 1)) ekle(i + w) }
        if (son == w * h) error("Boş logo") // bembeyaz görsel: yerine kısa ad yazılır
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
    private val lig_ by lazy { runCatching { Depo.varlikListesi("ligl").map { it.substringBefore('.') }.toSet() }.getOrDefault(emptySet()) }
    const val LIG = "file:///android_asset/ligl/"
    /** Ligin güncel logosu (assets/ligl/<lig>.png); koyu temada varsa <lig>k.png kullanılır. */
    fun lig(id: Int): String? = "${kotlin.math.abs(id)}".let { if (it in lig_) "$LIG$it.png" else null }
    fun ligKoyu(url: String, koyu: Boolean): String = if (koyu && url.startsWith(LIG)) url.removePrefix(LIG).removeSuffix(".png").let { if (it + "k" in lig_) "$LIG${it}k.png" else url } else url
    private val tff_ by lazy { runCatching { Depo.logoListesi().filter { it.startsWith("t") }.map { it.substringBefore('.').drop(1) }.toSet() }.getOrDefault(emptySet()) }
    /** Alt lig takımları federasyondaki kulüp numarasıyla (assets/logo/t<numara>.png). */
    fun tff(id: Int) = if ("$id" in tff_) "file:///android_asset/logo/t$id.png" else ""
    fun sec(id: Int, url: String) = if (id in var_) "file:///android_asset/logo/$id.png" else if ("team-image" in url) "" else url }

/** Kulüp fotoğrafları kimi yerde boydan, kimi yerde üstü boş gelir. Zemini saydam olanlarda kişinin başı bulunup kare olarak kırpılır; ötekilere dokunulmaz. */
object YuzKirp : Transformation {
    override val cacheKey = "yuz-kirp-2"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; if (!input.hasAlpha() || w < 24 || h < 24) return input
        val b = if (input.config == Bitmap.Config.ARGB_8888) input else input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h); fun dolu(x: Int, y: Int) = Color.alpha(p[y * w + x]) > 110
        val ust = (0 until h).firstOrNull { y -> (0 until w).count { dolu(it, y) } >= maxOf(3, w / 50) } ?: return input
        if (ust <= h / 100 && dolu(0, ust) && dolu(w - 1, ust)) return input // zemini dolu
        var sol = w; var sag = 0; for (y in ust until h step 2) for (x in 0 until w) if (dolu(x, y)) { if (x < sol) sol = x; if (x > sag) sag = x }
        val en = sag - sol; if (en < 16) return input
        // Çevresi saydam ama kendisi dikdörtgen, zeminli fotoğraf: zemin renginden ayrılan ilk satır baş sayılır, çerçevenin dışına taşılmaz
        val yu = minOf(h - 1, ust + 2); val ilk = (0 until w).firstOrNull { dolu(it, yu) } ?: 0; val son = (w - 1 downTo 0).firstOrNull { dolu(it, yu) } ?: 0
        if (son - ilk > en * .8f) {
            val alt = (h - 1 downTo ust).firstOrNull { dolu((ilk + son) / 2, it) } ?: (h - 1); val gen = son - ilk - 1; val boy = alt - yu; if (boy < 16) return input
            val zem = p[minOf(alt, yu + boy / 40) * w + ilk + gen / 30]; fun ayri(x: Int, y: Int): Boolean { val c = p[y * w + x]; return kotlin.math.abs(Color.red(c) - Color.red(zem)) + kotlin.math.abs(Color.green(c) - Color.green(zem)) + kotlin.math.abs(Color.blue(c) - Color.blue(zem)) > 75 }
            val orta = ilk + gen / 5..son - gen / 5; val bas = (yu..alt).firstOrNull { y -> orta.count { ayri(it, y) } >= maxOf(3, gen / 12) } ?: yu
            var tt = 0L; var nn = 0; for (y in bas until minOf(alt, bas + gen / 4)) for (x in orta) if (ayri(x, y)) { tt += x; nn++ }
            val kk = minOf((gen * .86f).toInt(), boy); val xx = ((if (nn > 0) (tt / nn).toInt() else (ilk + son) / 2) - kk / 2).coerceIn(ilk + 1, ilk + 1 + gen - kk); val yy = (bas - kk / 10).coerceIn(yu, yu + boy - kk)
            return Bitmap.createBitmap(b, xx, yy, kk, kk)
        }
        var t = 0L; var n = 0; for (y in ust until minOf(h, ust + en / 4)) for (x in 0 until w) if (dolu(x, y)) { t += x; n++ }
        if (n == 0) return input
        val k = (en * .66f).toInt().coerceIn(12, minOf(w, h)); val x = ((t / n).toInt() - k / 2).coerceIn(0, w - k); val y = (ust - k / 14).coerceIn(0, h - k)
        return Bitmap.createBitmap(b, x, y, k, k)
    }
}

/** Koyu renkli logolar koyu zeminde kaybolmasın: lig logosunun siyah ve lacivert yazıları beyaza döner; armaya dokunulmaz, çevresine ince açık bir çizgi çekilir. Arkaya zemin konmaz. */
class KoyudaAc(private val lig: Boolean) : Transformation {
    override val cacheKey = "koyuda-ac-1-$lig"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; val b = input.copy(Bitmap.Config.ARGB_8888, true) ?: return input
        if (lig) { val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h); var dolu = 0; var ak = 0
            for (c in p) if (Color.alpha(c) > 128) { dolu++; if (minOf(Color.red(c), Color.green(c), Color.blue(c)) > 215) ak++ }
            if (ak < dolu * .1f) { for (i in p.indices) { val c = p[i]; if (Color.alpha(c) == 0) continue; val u = maxOf(Color.red(c), Color.green(c), Color.blue(c)); val a = minOf(Color.red(c), Color.green(c), Color.blue(c))
                    if (u < 125 && u - a < 85) p[i] = Color.argb(Color.alpha(c), 255 - a / 3, 255 - a / 3, 255 - a / 3) }
                b.setPixels(p, 0, w, 0, 0, w, h); return b } }
        val k = maxOf(1.2f, maxOf(w, h) * .02f); val s = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val t = android.graphics.Canvas(s); val golge = b.extractAlpha()
        val r = android.graphics.Paint(3).apply { color = 0xFFE3E9F0.toInt() }; t.translate(k, k); t.scale((w - 2 * k) / w, (h - 2 * k) / h)
        for (i in 0 until 16) { val a = Math.PI * i / 8; t.drawBitmap(golge, (k * Math.cos(a)).toFloat(), (k * Math.sin(a)).toFloat(), r) }
        t.drawBitmap(b, 0f, 0f, android.graphics.Paint(3)); return s
    }
}

/** Liglerin bu sezonki resmî adları, isim sponsorlarıyla (2026-27). */
val LIG_AD = mapOf(18 to "Trendyol Süper Lig", 130 to "Trendyol 1. Lig", 976 to "Nesine 2. Lig", 971 to "Nesine 3. Lig", 19 to "Ziraat Türkiye Kupası", 39 to "UEFA Şampiyonlar Ligi", 46 to "UEFA Avrupa Ligi", 410 to "UEFA Konferans Ligi", 4 to "UEFA Uluslar Ligi", 418 to "2026 Dünya Kupası", 17 to "Premier League", 60 to "LaLiga EA Sports", 20 to "Serie A Enilive", 11 to "Bundesliga", 88 to "Ligue 1 McDonald's", 56 to "Liga Portugal Betclic", 1 to "VriendenLoterij Eredivisie", 31 to "Sky Bet Championship", 34 to "Emirates FA Cup", 23 to "Carabao Cup", 62 to "Jersey Mike's Trophy", 93 to "DFB-Pokal", 6 to "İspanya Kral Kupası", 9001 to "Coppa Italia Frecciarossa", 411 to "Coupe de France", 9011 to "Roshn Suudi Ligi", 9012 to "Doha Bank Stars League", 9013 to "ADNOC Pro League", 9014 to "Mısır Premier Ligi", 9015 to "Botola Pro Inwi", 9016 to "Tunus Ligue 1", 61 to "Ligue 1 Mobilis", 57 to "Allianz Cup", 53 to "UNIQA ÖFB Cup", 63 to "Betano Pokalen", 3 to "Copa Libertadores", 72 to "AFC Şampiyonlar Ligi Elite", 117 to "Afrika Uluslar Kupası", 102 to "William Hill Championship", 82 to "Superettan", 76 to "Brasileirão Série B Superbet", 55 to "Isuzu UTE A-League", 10 to "2. Bundesliga", 8 to "LaLiga Hypermotion", 40 to "Serie BKT", 12 to "Ligue 2 BKT", 15 to "Jupiler Pro League", 24 to "Sky Bet League One", 101 to "Sky Bet League Two", 103 to "Liga Portugal Meu Super", 79 to "William Hill Premiership", 65 to "Stoiximan Super League", 85 to "Admiral Bundesliga", 100 to "Brack Super League", 95 to "Ukrayna Premier Ligi", 54 to "Romanya Superliga", 96 to "SuperSport HNL", 84 to "Allsvenskan", 87 to "Eliteserien", 83 to "SSE Airtricity Premier Division", 14 to "MLS", 9 to "Liga MX", 408 to "Torneo Mercado Libre", 89 to "Uruguay Copa Coca-Cola", 91 to "Liga de Primera Mercado Libre", 92 to "Meiji Yasuda J1 League", 74 to "Çin Süper Ligi", 7 to "Rusya Premier Ligi", 16 to "Brasileirão")
