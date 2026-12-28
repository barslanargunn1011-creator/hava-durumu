package com.barslan.harfiyen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private var ikon: ImageBitmap? = null
/** Uygulama ikonunun zemini ve önü tek resimde; bir kez çizilir. */
private fun ikonCiz(c: Context): ImageBitmap = ikon ?: Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888).also { b ->
    val t = Canvas(b)
    listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground).forEach { r -> c.getDrawable(r)?.mutate()?.apply { setBounds(0, 0, 432, 432); draw(t) } }
}.asImageBitmap().also { ikon = it }

/** Ana ekranın üstündeki isim şeridi: uygulamanın adı, kısa özet, varsa düğmeler ve sağ köşeden taşan ikon. */
@Composable
fun IsimSeridi(ad: String, alt: String, sol: Long, sag: Long, m: Modifier = Modifier, geri: (() -> Unit)? = null, dugme: @Composable RowScope.() -> Unit = {}) {
    val c = LocalContext.current
    Box(m.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(listOf(Color(sol), Color(sag))))) {
        Box(Modifier.align(Alignment.TopEnd).wrapContentSize(Alignment.TopEnd, unbounded = true).offset(6.dp, (-22).dp).rotate(-12f).size(116.dp).clip(RoundedCornerShape(31.dp)), contentAlignment = Alignment.Center) {
            Image(remember { ikonCiz(c) }, null, Modifier.requiredSize(174.dp))
        }
        Row(Modifier.fillMaxSize().padding(start = if (geri == null) 18.dp else 13.dp, end = 124.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // İçerideki sayfalarda en solda geri düğmesi
            if (geri != null) SeritDugme(geri) { androidx.compose.foundation.Canvas(Modifier.size(20.dp)) { val u = size.width / 24f; val p = androidx.compose.ui.graphics.Path().apply { moveTo(15 * u, 5 * u); lineTo(8 * u, 12 * u); lineTo(15 * u, 19 * u) }
                drawPath(p, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) } }
            Column(Modifier.weight(1f)) {
                Text(ad, color = Color.White, fontSize = if (geri == null) (23.sp) else if (ad.length > 24) 14.sp else if (ad.length > 14) 16.sp else 19.sp, fontWeight = FontWeight.ExtraBold, lineHeight = if (geri == null) 28.sp else if (ad.length > 24) 17.sp else 21.sp, maxLines = if (geri != null && alt.isEmpty()) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (alt.isNotEmpty()) Text(alt, color = Color(0xE6FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // Düğmeler sağda, ikonun üstünde saydam durur
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 13.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { androidx.compose.runtime.CompositionLocalProvider(LocalSerit provides true) { dugme() } }
    }
}

/** Şeridin üstündeki yuvarlak düğme. */
@Composable
fun SeritDugme(tik: () -> Unit, simge: @Composable () -> Unit) =
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xA60C1016)).border(1.dp, Color(0x55FFFFFF), CircleShape).clickable(onClick = tik), contentAlignment = Alignment.Center) { simge() }

/** Şeridin içinde mi: ortak düğmeler orada saydam cam olur. */
val LocalSerit = androidx.compose.runtime.staticCompositionLocalOf { false }
/** Üstteki sabit şeritte yazacaklar. [geri] yoksa ana sekmedir. */
class SayfaBasligi(val ad: String, val alt: String, val geri: (() -> Unit)?, val sag: @Composable RowScope.() -> Unit)
object Baslik { var su by androidx.compose.runtime.mutableStateOf<SayfaBasligi?>(null) }
/** Kendisi çizilmez; sayfanın adını ve düğmelerini sabit şeride verir. */
@Composable
fun SeritBaslik(ad: String, alt: String = "", geri: (() -> Unit)? = null, sag: @Composable RowScope.() -> Unit = {}) = androidx.compose.runtime.SideEffect { Baslik.su = SayfaBasligi(ad, alt, geri, sag) }

/** Ayarlar: üç sürgü. */
@Composable
fun AyarSimgesi() = androidx.compose.foundation.Canvas(Modifier.size(20.dp)) { val u = size.width / 24f; val r = androidx.compose.ui.graphics.StrokeCap.Round
    listOf(5f to 16f, 12f to 8f, 19f to 15f).forEach { (y, x) -> drawLine(Color.White, androidx.compose.ui.geometry.Offset(3 * u, y * u), androidx.compose.ui.geometry.Offset(21 * u, y * u), 2 * u, r); drawCircle(Color.White, 3.2f * u, androidx.compose.ui.geometry.Offset(x * u, y * u)) } }
