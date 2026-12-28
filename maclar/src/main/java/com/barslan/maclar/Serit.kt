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
fun Serit(ad: String, alt: String, renkler: List<Color>, ikonZemin: Color, m: Modifier = Modifier, dugme: @Composable () -> Unit = {}) =
    Box(m.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(renkler))) {
        Row(Modifier.fillMaxSize().padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ad, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                Text(alt, color = Color(0xE0FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.width(112.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).offset(0.dp, (-22).dp).rotate(-12f).size(116.dp).clip(RoundedCornerShape(31.dp)).background(ikonZemin), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(174.dp))
                }
            }
            Box(Modifier.padding(start = 6.dp, end = 14.dp)) { dugme() }
        }
    }
