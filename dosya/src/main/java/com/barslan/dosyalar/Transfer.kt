package com.barslan.dosyalar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barslan.paylas.sendToPhone
import java.io.File

/**
 * Bütün aktarımların tek kapısı. [files] doluysa onları gönderir: telefon, iPhone/bilgisayar (QR), TV.
 * Boşsa gönderme ve alma birlikte: telefon, bilgisayar ve TV.
 */
@Composable
fun TransferScreen(files: List<File>, onTvSend: () -> Unit, onTvFiles: () -> Unit, onLan: () -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    val muted = Color(0xFF9C9CA6)
    BackHandler(onBack = onBack)
    val rows: List<Pair<Triple<Line, String, String>, () -> Unit>> = if (files.isNotEmpty()) listOf(
        Triple(Line.PHONE_DEVICE, "Yakındaki telefona", "Karşı telefonda da Gönder ve al › Telefon açık olsun") to { sendToPhone(c, files); onBack() },
        Triple(Line.GLOBE, "iPhone'a veya bilgisayara", "QR kodu okutur, dosya tarayıcıdan iner") to { sendToPhone(c, files, web = true); onBack() },
        Triple(Line.TV, "TV'ye", "Prizma Home kurulu TV'ye; fotoğraf ve video TV'de hemen açılır") to onTvSend,
    ) else listOf(
        Triple(Line.PHONE_DEVICE, "Telefon", "Yakındaki telefona gönder ya da ondan al") to { sendToPhone(c, emptyList()) },
        Triple(Line.GLOBE, "iPhone, iPad veya bilgisayar", "Tarayıcıdan telefonundaki dosyaları aç, indir, yükle") to onLan,
        Triple(Line.TV, "Dosyalardan TV'ye gönder", "Dosyaları seç, sonra Gönder'e dokun") to onBack,
        Triple(Line.TV, "TV'den al", "TV'ye gelen dosyaları telefona indir") to onTvFiles,
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TextButton(onClick = onBack, Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { Text("‹", fontSize = 28.sp, color = Color.White) }
        Text(if (files.isEmpty()) "Gönder ve al" else "Nereye gönderilsin?", Modifier.padding(horizontal = 24.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            when (files.size) { 0 -> "Kablosuz, aynı Wi-Fi üzerinden"; 1 -> files[0].name; else -> "${files.size} dosya" },
            Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 10.dp), fontSize = 13.sp, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        rows.forEach { (t, action) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).glass(RoundedCornerShape(22.dp), elevation = 6.dp).clickable(onClick = action)
                .padding(horizontal = 18.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(t.first, Color.White, 28.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(t.second, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(t.third, color = muted, fontSize = 13.sp)
                }
                LineIcon(Line.NEXT, muted, 20.dp)
            }
        }
        if (files.isEmpty()) Text("TV'ye göndermek için dosyanın yanındaki üç noktadan Gönder'e dokun.", Modifier.padding(24.dp, 10.dp), color = muted, fontSize = 13.sp)
    }
}
