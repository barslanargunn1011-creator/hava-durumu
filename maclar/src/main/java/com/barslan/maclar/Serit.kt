package com.barslan.maclar

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ana ekranların üstündeki isim şeridi: uygulamanın adı, kısa özet ve sağ köşeden taşan ikonu. */
@Composable
fun Serit(ad: String, alt: String, renkler: List<Color>, acik: Boolean, m: Modifier = Modifier, geri: (() -> Unit)? = null, logo: (@Composable () -> Unit)? = null, iki: Boolean = false, dugme: @Composable () -> Unit = {}) =
    Box(m.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(renkler)).then(if (acik) Modifier.border(1.dp, Color(0xFFE2E6ED), RoundedCornerShape(24.dp)) else Modifier)) {
        // Sayfanın kendi logosu varsa o, yoksa uygulamanın 2-1 kartları
        if (logo != null) Box(Modifier.align(Alignment.CenterEnd).padding(end = if (iki) 118.dp else 68.dp), contentAlignment = Alignment.Center) { logo() } // düğmeyle arasında 13 dp boşluk
        else Box(Modifier.align(Alignment.TopEnd).wrapContentSize(Alignment.TopEnd, unbounded = true).offset((-44).dp, (-27).dp).rotate(-12f).size(128.dp), contentAlignment = Alignment.Center) {
            Image(painterResource(if (acik) R.drawable.serit_logo_acik else R.drawable.serit_logo), null, Modifier.requiredSize(192.dp))
        }
        if (geri != null) Row(Modifier.align(Alignment.CenterStart).padding(start = 13.dp, end = if (logo != null && iki) 178.dp else 128.dp), verticalAlignment = Alignment.CenterVertically) {
            SeritDugme(Ik.GERI, if (acik) Color(0xFF11151D) else Color.White, if (acik) Color(0xFFEDF0F5) else Color(0x33FFFFFF), geri); Spacer(Modifier.width(11.dp))
            Text(ad, color = if (acik) Color(0xFF11151D) else Color.White, fontSize = if (ad.length > 24) 14.sp else if (ad.length > 14) 16.sp else 19.sp, lineHeight = if (ad.length > 24) 17.sp else if (ad.length > 14) 19.sp else 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        } else Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = if (logo == null) 166.dp else 128.dp)) {
            Text(ad, color = if (acik) Color(0xFF11151D) else Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(alt, color = if (acik) Color(0xFF626B78) else Color(0xE0FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalSerit provides true) { Row(Modifier.align(Alignment.CenterEnd).padding(end = 13.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { dugme() } }
    }
