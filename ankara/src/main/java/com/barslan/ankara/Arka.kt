package com.barslan.ankara

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser

private const val ANITKABIR = "M33,38h21a1,1 0 0,1 1,1v3a1,1 0 0,1 -1,1h-21a1,1 0 0,1 -1,-1v-3a1,1 0 0,1 1,-1zM28,43h31a1,1 0 0,1 1,1v4a1,1 0 0,1 -1,1h-31a1,1 0 0,1 -1,-1v-4a1,1 0 0,1 1,-1zM28.5,49h2.7v16h-2.7zM32.4,49h2.7v16h-2.7zM36.3,49h2.7v16h-2.7zM40.2,49h2.7v16h-2.7zM44.1,49h2.7v16h-2.7zM48.0,49h2.7v16h-2.7zM51.9,49h2.7v16h-2.7zM55.8,49h2.7v16h-2.7zM25.8,65h35.4a0.8,0.8 0 0,1 0.8,0.8v5.9a0.8,0.8 0 0,1 -0.8,0.8h-35.4a0.8,0.8 0 0,1 -0.8,-0.8v-5.9a0.8,0.8 0 0,1 0.8,-0.8z"
private const val ATAKULE = "M71.4,43h5.2l1.6,29.5h-8.4zM68,37.7h12l-2.4,5.3h-7.2zM67.6,32.8h12.8a2.1,2.1 0 0,1 2.1,2.1v0.0a2.1,2.1 0 0,1 -2.1,2.1h-12.8a2.1,2.1 0 0,1 -2.1,-2.1v-0.0a2.1,2.1 0 0,1 2.1,-2.1zM68,31.9a6,6 0 0,1 12,0zM73.2,26l.5,-6.5h.6l.5,6.5z"
private const val CAMI = "M-9,0V-7a9,8 0 0,1 18,0V0zM-.35,-14v-4h.7v4zM-13.4,0V-21l.9,-4l.9,4V0zM-14.0,-17h3v1.1h-3zM11.6,0V-21l.9,-4l.9,4V0zM11.0,-17h3v1.1h-3z"

/** Arka plan seçenekleri. */
val ARKALAR = listOf("Kırmızı", "Mavi", "Sade")

/** Üstte açık gökyüzü, ortada Ankara silüeti, altta seçilen renge akan geçiş. Çizim uygulamaya özeldir. */
@Composable
fun AnkaraArka(p: Pal, secim: Int) {
    val yollar = remember { listOf(ANITKABIR, ATAKULE, CAMI).map { PathParser().parsePathString(it).toPath() } }
    val renk = if (secim == 1) Color(0xFF2456C4) else Color(0xFFE0304E)
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height; val zemin = h * .60f; val k = w / 100f
        val ust = if (p.dark) Color(0xFF0E1015) else Color(0xFFFDFDFF); val ufuk = if (p.dark) lerp(Color(0xFF141926), renk, .10f) else Color(0xFFE4EDF9)
        val alt = if (p.dark) lerp(Color(0xFF0E1015), renk, .42f) else lerp(Color.White, renk, .62f)
        val orta = if (p.dark) lerp(Color(0xFF0E1015), renk, .16f) else lerp(Color.White, renk, .16f)
        drawRect(Brush.verticalGradient(0f to ust, .34f to ust, .6f to ufuk, startY = 0f, endY = h))
        drawRect(Brush.verticalGradient(listOf(orta, alt), zemin, h), Offset(0f, zemin), Size(w, h - zemin))
        fun t(c: Color, a: Float) = c.copy(alpha = if (p.dark) a * .5f else a)
        val uzak = t(Color(0xFF9DBCE8), .75f); val mavi = t(Color(0xFF4F86D9), .85f); val lacivert = t(Color(0xFF2B4F9E), .9f); val sari = t(Color(0xFFF5B041), .95f); val turuncu = t(Color(0xFFEE7F33), .95f)
        fun bina(x: Float, en: Float, boy: Float, c: Color) = drawRoundRect(c, Offset(x * k, zemin - boy * k), Size(en * k, boy * k), CornerRadius(.6f * k))
        fun pencere(x: Float, en: Float, boy: Float) { var y = boy - 2.2f; while (y > 2f) { drawRect(Color.White.copy(alpha = if (p.dark) .16f else .38f), Offset((x + 1) * k, zemin - y * k), Size((en - 2) * k, .7f * k)); y -= 2.3f } }
        // Uzak sıra
        listOf(0f to 14f, 7f to 19f, 15f to 12f, 22f to 17f, 31f to 22f, 40f to 13f, 49f to 18f, 58f to 24f, 67f to 15f, 76f to 21f, 85f to 26f, 93f to 16f).forEach { (x, b) -> bina(x, 7.6f, b, uzak) }
        // Yakın kuleler
        for ((x, en, b) in listOf(Triple(3f, 6f, 15f), Triple(26f, 5f, 20f), Triple(63f, 6f, 18f), Triple(90f, 7f, 20f))) { bina(x, en, b, mavi); pencere(x, en, b) }
        for ((x, en, b) in listOf(Triple(10f, 5f, 11f), Triple(70f, 5.4f, 13f))) { bina(x, en, b, turuncu); pencere(x, en, b) }
        sekil(yollar[0], lacivert, 21f, zemin, .42f, 43.5f, 72.5f, k); sekil(yollar[2], sari, 47f, zemin, .72f, 0f, 0f, k); sekil(yollar[1], turuncu, 82f, zemin, .62f, 74f, 72.5f, k)
        // Sudaki yansıma
        drawRect(Brush.verticalGradient(listOf(t(Color(0xFF7FA8E3), .38f), Color.Transparent), zemin, zemin + 11 * k), Offset(0f, zemin), Size(w, 11 * k))
        for ((x, en, y) in listOf(Triple(6f, 20f, 2.4f), Triple(38f, 26f, 3.6f), Triple(72f, 18f, 2.6f), Triple(18f, 16f, 6f), Triple(56f, 22f, 6.6f))) drawRoundRect(Color.White.copy(alpha = if (p.dark) .08f else .4f), Offset(x * k, zemin + y * k), Size(en * k, .5f * k), CornerRadius(k))
    }
}

private fun DrawScope.sekil(yol: Path, c: Color, x: Float, zemin: Float, olcek: Float, ox: Float, oy: Float, k: Float) =
    withTransform({ translate(x * k, zemin); scale(olcek * k, olcek * k, Offset.Zero); translate(-ox, -oy) }) { drawPath(yol, c) }
