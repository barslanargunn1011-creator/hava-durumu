package com.barslan.dosyalar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
fun IsimSeridi(ad: String, alt: String, sol: Long, sag: Long, m: Modifier = Modifier, dugme: (@Composable RowScope.() -> Unit)? = null) {
    val c = LocalContext.current
    Box(m.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(listOf(Color(sol), Color(sag))))) {
        // Sırayla: yazı, ikon, en sonda düğmeler. Düğme yoksa ikon köşeden taşar
        Row(Modifier.fillMaxSize().padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ad, color = Color.White, fontSize = if (ad.length > 14) 18.5.sp else 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(alt, color = Color(0xE6FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.width(if (dugme == null) 106.dp else 112.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).offset(if (dugme == null) 1.dp else 0.dp, (-22).dp).rotate(-12f).size(116.dp).clip(RoundedCornerShape(31.dp)), contentAlignment = Alignment.Center) {
                    Image(remember { ikonCiz(c) }, null, Modifier.requiredSize(174.dp))
                }
            }
            if (dugme != null) Row(Modifier.padding(start = 6.dp, end = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { dugme() }
        }
    }
}

/** Şeridin üstündeki yuvarlak düğme. */
@Composable
fun SeritDugme(tik: () -> Unit, simge: @Composable () -> Unit) =
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x38FFFFFF)).clickable(onClick = tik), contentAlignment = Alignment.Center) { simge() }
