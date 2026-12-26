package com.barslan.ankara

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Widget resimleri: durak sahnesi ve üstündeki yazılar. Ölçüler dp. */
object WCiz {
    private val TR = ZoneId.of("Europe/Istanbul")
    private val resimler = HashMap<Int, Bitmap>()
    private fun resim(c: Context, id: Int) = synchronized(resimler) { resimler.getOrPut(id) { BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false }) } }

    /** Ankara'da güneşin batıp batmadığı; yaklaşık hesap, birkaç dakika sapabilir. */
    fun gece(gun: Int = LocalDate.now(TR).dayOfYear, saat: Double = LocalTime.now(TR).let { it.hour + it.minute / 60.0 }): Boolean {
        val b = Math.toRadians(360.0 / 365 * (gun - 81)); val egim = Math.toRadians(23.44 * sin(b)); val ogle = 12.81 - (9.87 * sin(2 * b) - 7.53 * cos(b) - 1.5 * sin(b)) / 60
        val yari = Math.toDegrees(acos(-tan(Math.toRadians(39.93)) * tan(egim))) / 15
        return saat < ogle - yari || saat > ogle + yari
    }

    private fun Canvas.resimCiz(b: Bitmap, x: Float, y: Float, en: Float) = drawBitmap(b, null, RectF(x, y, x + en, y + en * b.height / b.width), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))

    private fun sahne(c: Context, cv: Canvas, w: Float, h: Float, n: Boolean, otobus: Float?, gok: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h, if (n) intArrayOf(0xFF0D1430.toInt(), 0xFF1B2650.toInt(), 0xFF36406F.toInt()) else intArrayOf(0xFF5FA8EE.toInt(), 0xFFA9D3F8.toInt(), 0xFFFCE9CF.toInt()), floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p); p.shader = null
        val kisa = h < 100; val s = if (kisa) 1f else min(h / 165f, 1.15f).coerceIn(.62f, 1.15f); val y = if (kisa) h + 3 else h - 30 * s
        if (n) { val r = java.util.Random(11); p.color = -1; repeat((w * h / 1400).toInt()) { val x = r.nextFloat() * w; val yy = r.nextFloat() * (y - 34); val a = r.nextFloat(); if (x > w * .62f || yy > min(h * .5f, 120f)) { p.alpha = (80 + r.nextFloat() * 150).toInt(); cv.drawCircle(x, yy, .35f + a * a * .9f, p) } } }
        if (gok) { val x = w - 44; val yy = 34f; p.shader = RadialGradient(x, yy, 30f, 0x80FFF3D0.toInt(), 0x00FFF3D0, Shader.TileMode.CLAMP); cv.drawCircle(x, yy, 30f, p); p.shader = null
            p.color = if (n) 0xFFF4EBD2.toInt() else 0xFFFFE07A.toInt(); cv.drawCircle(x, yy, 11f, p); if (n) { p.color = 0xFFDCCFAE.toInt(); cv.drawCircle(x - 3.3f, yy - 2.2f, 2.6f, p); cv.drawCircle(x + 3.8f, yy + 3.3f, 1.9f, p); cv.drawCircle(x + 2.2f, yy - 5, 1.3f, p) } }
        val sehir = resim(c, if (n) R.drawable.w_sehir_gece else R.drawable.w_sehir_gunduz); val sen = max(w, 400f * s).coerceAtMost(460f); cv.resimCiz(sehir, 0f, y - sen * 60 / 440, sen); if (sen < w) cv.resimCiz(sehir, sen, y - sen * 60 / 440, sen)
        if (kisa) return
        fun kutu(a: Float, b: Float, d: Float, e: Float, r: Int) { p.color = r; cv.drawRect(a, b, d, e, p) }
        kutu(0f, y - 2 * s, w, y + 7 * s, if (n) 0xFF4A4E62.toInt() else 0xFFC9CEDA.toInt())
        p.shader = LinearGradient(0f, y, 0f, h, if (n) 0xFF3A3D4C.toInt() else 0xFF8D93A1.toInt(), if (n) 0xFF1C1F2B.toInt() else 0xFF6B7080.toInt(), Shader.TileMode.CLAMP); cv.drawRect(0f, y + 7 * s, w, h, p); p.shader = null
        val dx = w - (if (w < 250) 104 else 112) * s
        cv.resimCiz(resim(c, if (n) R.drawable.w_durak_gece else R.drawable.w_durak_gunduz), dx - 28 * s, y + (2 - 66) * s, 140 * s)
        kutu(0f, y + 6 * s, w, y + 9.4f * s, if (n) 0xFFD9D6CC.toInt() else -1); var x = 0f; while (x < w) { kutu(x, y + 6 * s, x + 11 * s, y + 9.4f * s, if (n) 0xFFE8B63A.toInt() else 0xFFF7C531.toInt()); x += 22 * s }
        // Otobüs ne kadar yakınsa durağa o kadar yaklaşır
        if (otobus != null) { val bas = if (w < 250) 30f else 60f; val on = bas + (dx + 10 - bas) * otobus; cv.resimCiz(resim(c, if (n) R.drawable.w_otobus_gece else R.drawable.w_otobus_gunduz), on - 134 * s, h - (11 + 46) * s, 220 * s) }
    }

    fun ciz(c: Context, t: WTur, v: WVeri?, wDp: Int, hDp: Int): Bitmap {
        val d = min(c.resources.displayMetrics.density, 3f); val w = wDp.toFloat(); val h = hDp.toFloat()
        val ham = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888); val cv = Canvas(ham); cv.scale(d, d)
        val n = gece(); val simdi = System.currentTimeMillis(); val genis = w >= 250; val kisa = h < 100; val buyuk = h > 250; val dortlu = t == WTur.ROTA && genis
        val l = v?.satirlar.orEmpty().filter { it.an == 0L || it.an > simdi - 20_000 }
        fun dk(x: WSatir) = ((x.an - simdi) / 60_000).toInt().coerceAtLeast(0)
        val ilk = l.firstOrNull { it.an > 0 }
        val yakinlik = when { t == WTur.ROTA -> if (genis) .45f else .1f; t == WTur.HAT && ilk != null && !rayli(ilk.kod) -> 1 - dk(ilk).coerceAtMost(12) / 12f; else -> null }
        cv.save(); cv.clipPath(Path().apply { val r = if (kisa) min(26f, h / 2) else 26f; addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
        sahne(c, cv, w, h, n, yakinlik, genis && !dortlu)

        val ink = if (n) -1 else 0xFF0E1836.toInt(); val soluk = if (n) 0xD9FFFFFF.toInt() else 0xD90E1836.toInt()
        val kalin = Typeface.create("sans-serif", Typeface.BOLD); val orta = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val y = TextPaint(Paint.ANTI_ALIAS_FLAG); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun olc(s: String, boy: Float, f: Typeface = kalin): Float { y.typeface = f; y.textSize = boy; return y.measureText(s) }
        fun yaz(s: String, x: Float, yy: Float, boy: Float, renk: Int = ink, f: Typeface = kalin, en: Float = w - x - 14, sag: Boolean = false) {
            y.typeface = f; y.textSize = boy; y.color = renk; val e = TextUtils.ellipsize(s, y, en, TextUtils.TruncateAt.END).toString(); cv.drawText(e, if (sag) x - y.measureText(e) else x, yy, y)
        }
        /** Hat etiketi; genişliğini döndürür. [ust]: üst kenar. */
        fun etiket(kod: String, x: Float, ust: Float, k: Float = 1f): Float {
            val s = hatAdi(kod); val en = max(36 * k, olc(s, 12.5f * k) + 13 * k); p.color = hatRengi(kod).toArgb()
            cv.drawRoundRect(RectF(x, ust, x + en, ust + 18 * k), 6.5f * k, 6.5f * k, p); y.color = -1; cv.drawText(s, x + (en - y.measureText(s)) / 2, ust + 13.6f * k, y); return en
        }
        fun sure(x: WSatir) = if (x.an == 0L) x.ek else (if (x.canli) "" else "~") + if (dk(x) == 0) "şimdi" else if (dk(x) < 60) "${dk(x)} dk" else saat(x.an)
        val sol = 15f; val sagK = w - 15

        if (dortlu) {
            val ara = 8f; val en = (w - 24 - 3 * ara) / 4; val boy = min(72f, h * .43f)
            listOf(Triple(0, "Rota oluştur", false), Triple(1, if (Depo.ev == null) "Ev ekle" else "Ev", false), Triple(2, if (Depo.isYeri == null) "İş ekle" else "İş", false), Triple(3, Depo.hatlar.firstOrNull()?.let { hatAdi(it.first) } ?: "Hat ekle", false)).forEach { (i, ad, _) ->
                val x = 12 + i * (en + ara); p.color = 0xEEEEF1F8.toInt(); cv.drawRoundRect(RectF(x, 12f, x + en, 12 + boy), 17f, 17f, p)
                simge(cv, i, x + en / 2, 12 + boy * .4f, boy * .33f); val b = min(12f, 12f * (en - 6) / olc(ad, 12f)); yaz(ad, x + (en - olc(ad, b)) / 2, 12 + boy * .84f, b, 0xFF131A33.toInt(), en = en)
            }
        } else if (v == null) { yaz(t.ad, sol, 31f, 16f); yaz("Yükleniyor", sol, 49f, 12f, soluk, orta) }
        else if (v.bos || (t == WTur.ROTA)) { val b = if (t == WTur.ROTA && !v.bos) 30f else 16f; yaz(v.baslik, sol, 14 + b, b); yaz(v.alt, sol, 14 + b + 18, 12.5f, soluk, orta) }
        else if (t == WTur.HAT) {
            val x = l.firstOrNull()
            if (x == null || x.an == 0L) { val kod = v.hedef.substringAfterLast('/'); etiket(kod, sol, 14f, 1.1f); yaz("Yaklaşan araç yok", sol, 54f, 15f); yaz(v.baslik, sol, 71f, 12f, soluk, orta) }
            else {
                val ana = if (rayli(x.kod) || v.kalan < 0) (if (dk(x) == 0) "Şimdi" else "${dk(x)} dk") else if (v.kalan == 0) "Durakta" else "${v.kalan} durak" + if (genis) " uzakta" else ""
                val alt = if (rayli(x.kod)) "~${saat(x.an)} · ${v.alt}" else "${sure(x)} · ${saat(x.an)}"
                if (genis) { val e = etiket(x.kod, sol, 14f, 1.15f); yaz(ana, sol + e + 10, 31f, 19f, en = w * .6f - e); yaz(v.baslik, sol, 53f, 13f, soluk, orta, w * .66f); yaz(alt, sol, 71f, 13f, ink, kalin, w * .66f) }
                else { etiket(x.kod, sol, 13f, 1.05f); yaz(ana, sol, 53f, 20f); yaz(sure(x) + " · " + saat(x.an), sol, 70f, 12f, soluk, orta) }
            }
        } else {
            val ust = if (buyuk) 20f else 16f; val bYer = if (kisa) h * .4f else 14 + ust * .95f
            yaz(v.baslik, sol, bYer, ust, en = if (genis) w - 100 else w - 28)
            var yy = bYer + 8
            if ((genis || l.isEmpty()) && v.alt.isNotEmpty() && !kisa) { yaz(v.alt, sol, yy + 9, 12f, soluk, orta, w - sol - 60); yy += 15 }
            val s = min(h / 165f, 1.15f).coerceIn(.62f, 1.15f)
            val dip = if (kisa) h - 6 else if (buyuk) h - 96 * s else if (genis) h - 33 * s else h - 78 * s
            val panel = buyuk || t == WTur.YAKIN; val satir = if (buyuk) 38f else if (t == WTur.YAKIN) 25f else 24f
            val kac = max(1, ((dip - yy + 5) / satir).toInt()); val son = if (genis && !buyuk) w - 128 * s else sagK
            // Dar yerde aynı hattın ikinci otobüsü yerine başka hat gösterilir
            val secili = (if (buyuk || t == WTur.YAKIN) l else l.distinctBy { (if (genis) it.kod else hatAdi(it.kod)) + it.ek }).take(kac)
            for (x in secili) {
                val oy = yy + satir / 2
                if (panel) { p.color = if (n) 0xA80B1230.toInt() else 0xB8FFFFFF.toInt(); cv.drawRoundRect(RectF(sol - 4, yy + 1.5f, son + 4, yy + satir - 1.5f), 11f, 11f, p) }
                val sagda = if (t == WTur.YAKIN) (if (x.an == 0L) "veri yok" else hatAdi(x.kod) + " · " + sure(x)) else sure(x); val f = 13.5f; val sEn = olc(sagda, f)
                if (t == WTur.YAKIN) { val (ad, m) = x.ad.split('\n').let { it[0] to it.getOrElse(1) { "" } }; val mEn = olc(m, 11f, orta); val adEn = min(olc(ad, 13f), son - sol - sEn - mEn - 22); yaz(ad, sol + 5, oy + 4.6f, 13f, en = adEn + 1); yaz(m, sol + 11 + adEn, oy + 4.6f, 11f, soluk, orta) ; yaz(sagda, son - 3, oy + 4.6f, 13f, sag = true, en = 200f) }
                else if (t == WTur.DURUM) { p.color = if (x.ek == "duyuru var") 0xFFF5A524.toInt() else 0xFF34D27B.toInt(); val e = etiket(x.kod, sol, oy - 9); cv.drawCircle(sol + e + 12, oy, 4.5f, p.apply { color = if (x.ek == "duyuru var") 0xFFF5A524.toInt() else 0xFF34D27B.toInt() }); yaz(x.ek.replaceFirstChar { it.uppercase() }, sol + e + 22, oy + 4.6f, 13f, f = orta) }
                else {
                    val b = if (panel) sol + 5 else sol; val e = etiket(x.kod, b, oy - 9); val r = if (panel) son - 3 else son; yaz(sagda, r, oy + 4.8f, 14f, sag = true, en = 90f)
                    val yer = r - sEn - (b + e) - 18; val or = if (buyuk || (t == WTur.RAYLI && genis)) (if (buyuk) "${saat(x.an)} · " else "") + x.ad.replace(Regex("^\\([^)]*\\) *| *(Metro )?İstasyonu$"), "") else saat(x.an); if (yer > 28) yaz(or, b + e + 9, oy + 4.4f, 12.5f, soluk, orta, yer)
                }
                yy += satir
            }
        }
        cv.restore(); return ham
    }

    private fun saat(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(TR).toLocalTime().let { String.format(java.util.Locale.ROOT, "%02d:%02d", it.hour, it.minute) }

    /** 0: artı, 1: ev, 2: çanta, 3: kalp; [b] kenar. */
    private fun simge(cv: Canvas, i: Int, x: Float, y: Float, b: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF131A33.toInt() }; cv.save(); cv.translate(x - b / 2, y - b / 2); cv.scale(b / 24, b / 24)
        val ak = Paint(p).apply { color = 0xFFEEF1F8.toInt() }
        when (i) {
            0 -> { cv.drawCircle(12f, 12f, 11f, p); cv.drawRoundRect(6.4f, 10.8f, 17.6f, 13.2f, 1.2f, 1.2f, ak); cv.drawRoundRect(10.8f, 6.4f, 13.2f, 17.6f, 1.2f, 1.2f, ak) }
            1 -> { cv.drawPath(Path().apply { moveTo(12f, 2f); lineTo(23f, 11.6f); lineTo(19.8f, 11.6f); lineTo(19.8f, 21.5f); lineTo(4.2f, 21.5f); lineTo(4.2f, 11.6f); lineTo(1f, 11.6f); close() }, p); cv.drawRect(9.8f, 14.5f, 14.2f, 21.5f, ak) }
            2 -> { cv.drawRoundRect(1.5f, 6.8f, 22.5f, 21f, 2.6f, 2.6f, p); val s = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f }; cv.drawRoundRect(8f, 3.4f, 16f, 10f, 2f, 2f, s); cv.drawRect(1.5f, 13f, 22.5f, 14.4f, ak); cv.drawRoundRect(10f, 12f, 14f, 16f, 1f, 1f, p) }
            else -> cv.drawPath(Path().apply { moveTo(12f, 21.8f); cubicTo(4f, 15.6f, 1f, 12.4f, 1f, 8.2f); cubicTo(1f, 1.6f, 9.4f, .8f, 12f, 5.8f); cubicTo(14.6f, .8f, 23f, 1.6f, 23f, 8.2f); cubicTo(23f, 12.4f, 20f, 15.6f, 12f, 21.8f); close() }, p)
        }
        cv.restore()
    }
}
