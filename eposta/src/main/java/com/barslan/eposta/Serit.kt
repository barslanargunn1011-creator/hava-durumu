package com.barslan.eposta

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
fun Serit(ad: String, alt: String, renkler: List<Color>, ikonZemin: Color, m: Modifier = Modifier, geri: (() -> Unit)? = null, sag: (@Composable RowScope.() -> Unit)? = null) =
    Box(m.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(renkler))) {
        Box(Modifier.align(Alignment.TopEnd).wrapContentSize(Alignment.TopEnd, unbounded = true).offset(6.dp, (-22).dp).rotate(-12f).size(116.dp).clip(RoundedCornerShape(31.dp)).background(ikonZemin), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(174.dp))
        }
        Row(Modifier.align(Alignment.CenterStart).padding(start = if (geri == null) 18.dp else 13.dp, end = 124.dp), verticalAlignment = Alignment.CenterVertically) {
            // İçerideki sayfalarda en solda geri düğmesi
            if (geri != null) { androidx.compose.foundation.layout.Box(Modifier.size(42.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0x33FFFFFF)).clickable(onClick = geri), contentAlignment = Alignment.Center) { Simge(Im.GERI, Color.White, 21.dp) }; Spacer(Modifier.width(10.dp)) }
        Column {
            Text(ad, color = Color.White, fontSize = if (geri == null) 23.sp else if (ad.length > 14) 17.sp else 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = if (geri != null && alt.isEmpty()) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (alt.isNotEmpty()) Text(alt, color = Color(0xE0FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } }
        // Düğmeler sağda, ikonun üstünde cam bir hapta durur
        if (sag != null) Row(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x8C0C1016)), verticalAlignment = Alignment.CenterVertically) { sag() }
    }
