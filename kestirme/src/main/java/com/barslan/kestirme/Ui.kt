package com.barslan.kestirme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF141A26)
val Muted = Color(0xFF4B5568)
val Yesil = Color(0xFF1F5FD0)

@Composable
fun Kart(icerik: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.7f))
    .border(1.dp, Color.White, RoundedCornerShape(26.dp)).padding(horizontal = 18.dp), content = icerik)

@Composable
fun Cizgi() = Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD3DDD9)))

@Composable
fun Anahtar(ad: String, alt: String, on: Boolean, degis: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = degis).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ad, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(alt, color = Muted, fontSize = 14.sp)
        }
        Switch(on, null)
    }

/** var: true verildi, false eksik, null telefondan okunamıyor (Xiaomi). */
@Composable
fun Izin(ad: String, alt: String, tamam: Boolean?, tikla: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = tikla).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ad, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(alt, color = Muted, fontSize = 14.sp)
        }
        Text(when (tamam) { true -> "Tamam"; false -> "İzin ver"; null -> "Aç" }, color = if (tamam == false) Color(0xFFB3400F) else Yesil, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
