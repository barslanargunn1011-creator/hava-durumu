package com.barslan.magaza

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Store'un iki rengi. */
val MOR = Color(0xFF6761E0); val SEFTALI = Color(0xFFFFF0EC)

/** Mor zemin, sağda kavisli şeftali parça: üst şeritle alt çubuk aynı çizimi kullanır. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.ikiRenk(sinir: Float) {
    drawRect(MOR); val x = size.width * sinir; val h = size.height
    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(x + h * .10f, 0f); cubicTo(x - h * .06f, h * .16f, x - h * .06f, h * .34f, x, h * .5f); lineTo(x + h * .14f, h); lineTo(size.width, h); lineTo(size.width, 0f); close() }, SEFTALI)
}

/** Ana ekranın üstündeki isim şeridi: uygulamanın adı, kısa özet, varsa düğmeler ve sağ köşeden taşan ikon. */
@Composable
fun IsimSeridi(ad: String, alt: String, sol: Long, sag: Long, m: Modifier = Modifier, geri: (() -> Unit)? = null, dugme: @Composable RowScope.() -> Unit = {}) {
    Box(m.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).drawBehind { ikiRenk(.765f) }) {
        Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null, Modifier.align(Alignment.CenterEnd).wrapContentSize(unbounded = true).offset(8.dp).size(122.dp))
        Row(Modifier.fillMaxSize().padding(start = if (geri == null) 18.dp else 13.dp, end = 100.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // İçerideki sayfalarda en solda geri düğmesi
            if (geri != null) SeritDugme(geri) { androidx.compose.foundation.Canvas(Modifier.size(20.dp)) { val u = size.width / 24f; val p = androidx.compose.ui.graphics.Path().apply { moveTo(15 * u, 5 * u); lineTo(8 * u, 12 * u); lineTo(15 * u, 19 * u) }
                drawPath(p, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) } }
            Column(Modifier.weight(1f)) {
                Text(ad, color = Color.White, fontSize = if (geri == null) (if (ad.length > 10) 18.5.sp else 23.sp) else if (ad.length > 24) 14.sp else if (ad.length > 14) 16.sp else 19.sp, fontWeight = FontWeight.ExtraBold, lineHeight = if (geri == null) 28.sp else if (ad.length > 24) 17.sp else 21.sp, maxLines = if (geri != null && alt.isEmpty()) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (alt.isNotEmpty()) Text(alt, color = Color(0xE6FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalSerit provides true) { dugme() }
        }
    }
}

/** Şeridin üstündeki yuvarlak düğme. */
@Composable
fun SeritDugme(tik: () -> Unit, simge: @Composable () -> Unit) =
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x38FFFFFF)).clickable(onClick = tik), contentAlignment = Alignment.Center) { simge() }

/** Şeridin içinde mi: ortak düğmeler orada saydam cam olur. */
val LocalSerit = androidx.compose.runtime.staticCompositionLocalOf { false }
/** Üstteki sabit şeritte yazacaklar. [geri] yoksa ana sekmedir. */
class SayfaBasligi(val ad: String, val alt: String, val geri: (() -> Unit)?, val sag: @Composable RowScope.() -> Unit)
object Baslik { var su by androidx.compose.runtime.mutableStateOf<SayfaBasligi?>(null) }
/** Kendisi çizilmez; sayfanın adını ve düğmelerini sabit şeride verir. */
@Composable
fun SeritBaslik(ad: String, alt: String = "", geri: (() -> Unit)? = null, sag: @Composable RowScope.() -> Unit = {}) = androidx.compose.runtime.SideEffect { Baslik.su = SayfaBasligi(ad, alt, geri, sag) }
