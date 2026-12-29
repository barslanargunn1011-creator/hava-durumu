package com.barslan.maclar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Açılış: "2 1" kartları yerine oturur, adı ve slogan belirir, sonra ana ekrana geçilir. */
const val SLOGAN = "Skorlar senden önce, tablolar senin elinde."

@Composable
fun AcilisEkrani(bitti: () -> Unit) {
    val r = R_
    val kart = remember { Animatable(-180f) }
    val ad = remember { Animatable(0f) }
    val slogan = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kart.animateTo(0f, tween(600, easing = FastOutSlowInEasing))
        ad.animateTo(1f, tween(350))
        slogan.animateTo(1f, tween(400))
        delay(900)
        bitti()
    }
    Box(Modifier.fillMaxSize().background(if (r.koyu) Color(0xFF161D25) else Color.White), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(painterResource(if (r.koyu) R.drawable.serit_logo_acik else R.drawable.serit_logo), null,
                Modifier.requiredSize(160.dp).offset(y = kart.value.dp))
            Text("Tabela", color = if (r.koyu) Color.White else Color(0xFF161D25), fontSize = 30.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.alpha(ad.value))
            Text(SLOGAN, color = if (r.koyu) Color(0xFFB8C2CC) else Color(0xFF5B6673), fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.alpha(slogan.value).padding(horizontal = 32.dp))
        }
    }
}
