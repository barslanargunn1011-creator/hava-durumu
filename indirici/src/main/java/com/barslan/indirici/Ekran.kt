package com.barslan.indirici

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val MAVI = androidx.compose.ui.graphics.Color(0xFF0A84FF)

fun boyut(b: Long): String = when {
    b < 0 -> "?"
    b >= 1L shl 30 -> "%.2f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.1f MB".format(b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}

private fun durumYazi(i: Is): String = when (i.durum) {
    "bekle" -> "Sırada"
    "iniyor" -> "${boyut(i.indi)} / ${boyut(i.toplam)} · ${boyut(i.hiz)}/sn" + if (i.hiz > 0 && i.toplam > 0) " · ${kalan(i)}" else ""
    "duraklat" -> "Duraklatıldı · ${boyut(i.indi)} / ${boyut(i.toplam)}"
    "bitti" -> "Tamamlandı · ${boyut(i.toplam)}"
    else -> "Hata: ${i.hata}"
}

private fun kalan(i: Is): String {
    val saniye = ((i.toplam - i.indi) / i.hiz.coerceAtLeast(1)).coerceAtLeast(0)
    return if (saniye >= 3600) "${saniye / 3600} sa ${(saniye % 3600) / 60} dk" else if (saniye >= 60) "${saniye / 60} dk ${saniye % 60} sn" else "$saniye sn"
}

@Composable
fun IndiriciEkrani() {
    val c = LocalContext.current
    val pano = LocalClipboardManager.current
    var adres by remember { mutableStateOf("") }
    var mesaj by remember { mutableStateOf("") }
    Indirici.yukle(c)

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("İndirme Yöneticisi", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(adres, { adres = it; mesaj = "" }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Bağlantı") }, placeholder = { Text("https://...") })
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                if (Indirici.ekle(c, adres)) { adres = ""; mesaj = "İndirme başladı" } else mesaj = "Geçerli bir http(s) bağlantısı gir"
            }, Modifier.weight(1f)) { Text("İndir") }
            OutlinedButton({
                val p = pano.getText()?.text.orEmpty()
                if (Indirici.ekle(c, p)) mesaj = "Panodaki bağlantı indiriliyor" else mesaj = "Panoda bağlantı yok"
            }, Modifier.weight(1f)) { Text("Panodan") }
        }
        if (mesaj.isNotEmpty()) Text(mesaj, Modifier.padding(top = 6.dp), color = MAVI, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (Indirici.isler.isEmpty()) item { Text("Henüz indirme yok.", color = androidx.compose.ui.graphics.Color.Gray) }
            items(Indirici.isler, key = { it.id }) { i ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(i.ad, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(durumYazi(i), fontSize = 13.sp, color = androidx.compose.ui.graphics.Color.Gray, maxLines = 2)
                        if (i.toplam > 0 && (i.durum == "iniyor" || i.durum == "duraklat")) {
                            LinearProgressIndicator({ (i.indi.toFloat() / i.toplam).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (i.durum) {
                                "iniyor", "bekle" -> OutlinedButton({ Indirici.duraklat(i.id) }) { Text("Duraklat") }
                                "duraklat", "hata" -> Button({ Indirici.devam(c, i.id) }) { Text("Devam") }
                                "bitti" -> Button({ runCatching { c.startActivity(Indirici.ac(c, i)) }.onFailure { mesaj = "Dosya açılamadı" } }) { Text("Aç") }
                            }
                            TextButton({ Indirici.sil(c, i.id) }) { Text("Sil") }
                        }
                    }
                }
            }
        }
    }
}
