package com.barslan.ankara

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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

private fun arkaRenk(secim: Int) = if (secim == 1) Color(0xFF2456C4) else Color(0xFFE0304E)

@Composable
private fun yollar() = remember { listOf(ANITKABIR, ATAKULE, CAMI).map { PathParser().parsePathString(it).toPath() } }

/** Üstte açık gökyüzünden altta seçilen renge geçiş; en altta yazıları bastırmayan soluk silüet. */
@Composable
fun AnkaraArka(p: Pal, secim: Int) {
    val y = yollar(); val renk = arkaRenk(secim)
    Canvas(Modifier.fillMaxSize()) {
        val koyu = Color(0xFF0E1015)
        fun ton(a: Float) = if (p.dark) lerp(koyu, renk, a * .7f) else lerp(Color.White, renk, a)
        drawRect(Brush.verticalGradient(0f to if (p.dark) koyu else Color(0xFFFDFDFF), .3f to if (p.dark) koyu else Color(0xFFF1F5FC), .55f to ton(.13f), 1f to ton(.52f)))
        val s = Color.White.copy(alpha = if (p.dark) .05f else .26f)
        siluet(y, size.height, size.width / 100f * 1.25f) { s }
    }
}

/** Ana sayfadaki renkli Ankara silüeti. */
@Composable
fun SiluetBandi(modifier: Modifier = Modifier, tek: Color? = null) {
    val p = LocalPal.current; val y = yollar()
    Canvas(modifier.fillMaxWidth().aspectRatio(100f / 40f)) {
        val k = size.width / 100f; val zemin = 34 * k
        if (tek != null) { siluet(y, size.height, k) { tek }; return@Canvas }
        siluet(y, zemin, k) { if (p.dark) it.copy(alpha = it.alpha * .6f) else it }
        drawRect(Brush.verticalGradient(listOf(Color(0xFF7FA8E3).copy(alpha = if (p.dark) .16f else .36f), Color.Transparent), zemin, size.height), Offset(0f, zemin), Size(size.width, size.height - zemin))
        for ((x, en, b) in listOf(Triple(6f, 20f, 1.6f), Triple(38f, 26f, 2.4f), Triple(72f, 18f, 1.8f), Triple(18f, 16f, 4f), Triple(56f, 22f, 4.4f)))
            drawRoundRect(Color.White.copy(alpha = if (p.dark) .1f else .5f), Offset(x * k, zemin + b * k), Size(en * k, .45f * k), CornerRadius(k))
    }
}

private fun DrawScope.siluet(yollar: List<Path>, zemin: Float, k: Float, renk: (Color) -> Color) {
    val uzak = renk(Color(0xBF9DBCE8)); val mavi = renk(Color(0xD94F86D9)); val lacivert = renk(Color(0xE62B4F9E)); val sari = renk(Color(0xF2F5B041)); val turuncu = renk(Color(0xF2EE7F33)); val cam = renk(Color(0x61FFFFFF))
    fun bina(x: Float, en: Float, boy: Float, c: Color) = drawRoundRect(c, Offset(x * k, zemin - boy * k), Size(en * k, boy * k), CornerRadius(.6f * k))
    fun pencere(x: Float, en: Float, boy: Float) { var y = boy - 2.2f; while (y > 2f) { drawRect(cam, Offset((x + 1) * k, zemin - y * k), Size((en - 2) * k, .7f * k)); y -= 2.3f } }
    listOf(0f to 14f, 7f to 19f, 15f to 12f, 22f to 17f, 31f to 22f, 40f to 13f, 49f to 18f, 58f to 24f, 67f to 15f, 76f to 21f, 85f to 26f, 93f to 16f).forEach { (x, b) -> bina(x, 7.6f, b, uzak) }
    for ((x, en, b) in listOf(Triple(3f, 6f, 15f), Triple(26f, 5f, 20f), Triple(63f, 6f, 18f), Triple(90f, 7f, 20f))) { bina(x, en, b, mavi); pencere(x, en, b) }
    for ((x, en, b) in listOf(Triple(10f, 5f, 11f), Triple(70f, 5.4f, 13f))) { bina(x, en, b, turuncu); pencere(x, en, b) }
    sekil(yollar[0], lacivert, 21f, zemin, .42f, 43.5f, 72.5f, k); sekil(yollar[2], sari, 47f, zemin, .72f, 0f, 0f, k); sekil(yollar[1], turuncu, 82f, zemin, .62f, 74f, 72.5f, k)
}

private fun DrawScope.sekil(yol: Path, c: Color, x: Float, zemin: Float, olcek: Float, ox: Float, oy: Float, k: Float) =
    withTransform({ translate(x * k, zemin); scale(olcek * k, olcek * k, Offset.Zero); translate(-ox, -oy) }) { drawPath(yol, c) }
