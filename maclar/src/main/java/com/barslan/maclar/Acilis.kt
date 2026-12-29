package com.barslan.maclar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Açılış: saha ortadan açılır, "2 1" kartları ve canlı etiketi merkeze yerleşir, sonra ana ekrana geçilir. */
@Composable
fun AcilisEkrani(bitti: () -> Unit) {
    val r = R_
    val saha = remember { Animatable(0f) }
    val kart = remember { Animatable(0f) }
    val etiket = remember { Animatable(0f) }
    val nokta = rememberInfiniteTransition(label = "nokta").animateFloat(
        initialValue = 1f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "nokta")
    LaunchedEffect(Unit) {
        saha.animateTo(1f, tween(1000, easing = FastOutSlowInEasing))
        kart.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        etiket.animateTo(1f, tween(500))
        delay(1200)
        bitti()
    }
    Box(Modifier.fillMaxSize().background(if (r.koyu) Color(0xFF161D25) else Color.White), contentAlignment = Alignment.Center) {
        Box(Modifier.size(280.dp, 180.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height; val cx = w / 2f; val cy = h / 2f
                withTransform({ scale(saha.value, saha.value, pivot = Offset(cx, cy)) }) {
                    drawRect(Color(0xFF1B4D32), topLeft = Offset(0f, 0f), size = Size(w, h))
                    drawRect(Color.White, topLeft = Offset(w * 0.07f, h * 0.06f), size = Size(w * 0.86f, h * 0.88f), style = Stroke(3f))
                    drawLine(Color.White, Offset(cx, h * 0.06f), Offset(cx, h * 0.94f), strokeWidth = 3f)
                    drawCircle(Color.White, radius = h * 0.14f, center = Offset(cx, cy), style = Stroke(3f))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.graphicsLayer { scaleX = kart.value; scaleY = kart.value; alpha = kart.value }) {
                    Box(Modifier.size(34.dp, 46.dp).background(Color(0xFFFA4448), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                        Text("2", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.size(34.dp, 46.dp).background(Color(0xFF1F2933), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                        Text("1", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.graphicsLayer { scaleX = etiket.value; alpha = etiket.value }
                        .background(Color(0xFF161D25), androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Box(Modifier.size(8.dp).graphicsLayer { alpha = nokta.value }.background(Color(0xFFFA4448), androidx.compose.foundation.shape.CircleShape))
                    Text("HER ANI TABELA'DA...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
