package com.barslan.maclar

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
fun Serit(ad: String, alt: String, renkler: List<Color>, ikonZemin: Color, m: Modifier = Modifier, geri: (() -> Unit)? = null, dugme: @Composable () -> Unit = {}) =
    Box(m.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(renkler))) {
        Box(Modifier.align(Alignment.TopEnd).wrapContentSize(Alignment.TopEnd, unbounded = true).offset(6.dp, (-22).dp).rotate(-12f).size(116.dp).clip(RoundedCornerShape(31.dp)).background(ikonZemin), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(174.dp))
        }
        if (geri != null) Row(Modifier.align(Alignment.CenterStart).padding(start = 13.dp, end = 122.dp), verticalAlignment = Alignment.CenterVertically) {
            SeritDugme(Ik.GERI, bas = geri); Spacer(Modifier.width(11.dp))
            Text(ad, color = Color.White, fontSize = if (ad.length > 24) 14.sp else if (ad.length > 14) 16.sp else 19.sp, lineHeight = if (ad.length > 24) 17.sp else if (ad.length > 14) 19.sp else 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        } else Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 128.dp)) {
            Text(ad, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(alt, color = Color(0xE0FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalSerit provides true) { Row(Modifier.align(Alignment.CenterEnd).padding(end = 13.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { dugme() } }
    }
