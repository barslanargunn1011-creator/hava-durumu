package com.barslan.indirici

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/** İndirme klasöründeki bir dosya: tarayıcı ya da başka uygulama indirmiş olabilir. */
data class Dosya(val ad: String, val boyut: Long, val tarih: Long, val uri: Uri, val gecici: Boolean)

private const val AYAR = "indirici_ayar"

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

private fun tarihYazi(t: Long): String = SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(t)

private fun uzanti(ad: String): String = ad.substringAfterLast('.', "").uppercase().take(4).ifBlank { "DOS" }

/** Tüm dosyalara erişim (Android 11+) ya da eski sürümlerde okuma izni var mı? */
private fun izinVar(c: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
    else ContextCompat.checkSelfPermission(c, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

/** İndirilenler klasörünü doğrudan okur; tarayıcı ve diğer uygulamaların dosyaları burada. */
private fun indirmeListele(c: Context): List<Dosya> {
    val klasor = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    return (klasor.listFiles() ?: emptyArray<File>()).filter { it.isFile }.map { f ->
        val ad = f.name
        val gecici = ad.endsWith(".crdownload") || ad.endsWith(".part") || ad.endsWith(".download")
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.fileprovider", f)
        Dosya(ad, f.length(), f.lastModified(), uri, gecici)
    }.sortedByDescending { it.tarih }
}

private fun dosyaAc(c: Context, uri: Uri, ad: String) {
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ad.substringAfterLast('.', "").lowercase()) ?: "*/*"
    c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun dosyaPaylas(c: Context, uri: Uri, ad: String) {
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ad.substringAfterLast('.', "").lowercase()) ?: "*/*"
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Paylaş"))
}

private enum class Filtre(val ad: String) { TUMU("Tümü"), DEVAM("Devam eden"), BITTI("Tamamlanan") }

@Composable
private fun Rozet(ad: String, aktif: Boolean) {
    val renk = if (aktif) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val yazi = if (aktif) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    Box(Modifier.size(46.dp).clip(CircleShape).background(renk), contentAlignment = Alignment.Center) {
        Text(ad, color = yazi, fontSize = if (ad.length > 3) 10.sp else 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun IndirimKarti(ad: String, ust: String, ilerleme: Float?, rozet: String, aktif: Boolean, eylemler: @Composable RowScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Rozet(rozet, aktif)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(ad, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(ust, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            }
            if (ilerleme != null) LinearProgressIndicator({ ilerleme }, Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(4.dp)))
            if (eylemler != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                eylemler()
            }
        }
    }
}

@Composable
fun IndiriciEkrani() {
    val c = LocalContext.current
    val pano = LocalClipboardManager.current
    var adres by remember { mutableStateOf("") }
    var mesaj by remember { mutableStateOf("") }
    var filtre by remember { mutableStateOf(Filtre.TUMU) }
    var izin by remember { mutableStateOf(izinVar(c)) }
    Indirici.yukle(c)

    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { izin = izinVar(c) }
    val ayarAc = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { izin = izinVar(c) }

    val klasor by produceState(initialValue = emptyList<Dosya>(), izin) {
        while (true) {
            izin = izinVar(c)
            value = if (izin) withContext(Dispatchers.IO) { runCatching { indirmeListele(c) }.getOrDefault(emptyList()) } else emptyList()
            delay(2000)
        }
    }

    val kendi = Indirici.isler.filter {
        when (filtre) { Filtre.TUMU -> true; Filtre.DEVAM -> it.durum != "bitti"; Filtre.BITTI -> it.durum == "bitti" }
    }
    val kendiAdlar = Indirici.isler.map { it.ad }.toSet()
    val disari = klasor.filter { it.ad !in kendiAdlar }.filter {
        when (filtre) { Filtre.TUMU -> true; Filtre.DEVAM -> it.gecici; Filtre.BITTI -> !it.gecici }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("İndirmeler", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("${Indirici.isler.count { it.durum != "bitti" } + klasor.count { it.gecici }} devam eden · ${Indirici.isler.count { it.durum == "bitti" } + klasor.count { !it.gecici }} tamamlanan",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(14.dp)) {
                    OutlinedTextField(adres, { adres = it; mesaj = "" }, Modifier.fillMaxWidth(), singleLine = true,
                        shape = RoundedCornerShape(16.dp), label = { Text("Bağlantı") }, placeholder = { Text("https://...") },
                        leadingIcon = { Icon(Icons.Filled.Download, null) })
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({
                            if (Indirici.ekle(c, adres)) { adres = ""; mesaj = "İndirme başladı" } else mesaj = "Geçerli bir http(s) bağlantısı gir"
                        }, Modifier.weight(1f)) { Text("İndir") }
                        FilledTonalButton({
                            val p = pano.getText()?.text.orEmpty()
                            mesaj = if (Indirici.ekle(c, p)) "Panodaki bağlantı indiriliyor" else "Panoda bağlantı yok"
                        }, Modifier.weight(1f)) {
                            Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Panodan")
                        }
                    }
                    if (mesaj.isNotEmpty()) Text(mesaj, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filtre.entries.forEach { f ->
                    FilterChip(selected = filtre == f, onClick = { filtre = f }, label = { Text(f.ad) })
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Bu uygulamadan", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }

        if (kendi.isEmpty()) item { Text("Bu uygulamadan indirme yok.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp) }
        items(kendi, key = { it.id }) { i ->
            IndirimKarti(i.ad, durumYazi(i), if (i.toplam > 0 && (i.durum == "iniyor" || i.durum == "duraklat")) (i.indi.toFloat() / i.toplam).coerceIn(0f, 1f) else null,
                uzanti(i.ad), aktif = i.durum != "bitti") {
                when (i.durum) {
                    "iniyor", "bekle" -> FilledTonalIconButton({ Indirici.duraklat(i.id) }) { Icon(Icons.Filled.Pause, "Duraklat") }
                    "duraklat", "hata" -> FilledTonalIconButton({ Indirici.devam(c, i.id) }) { Icon(Icons.Filled.PlayArrow, "Devam") }
                    "bitti" -> {
                        FilledTonalIconButton({ runCatching { c.startActivity(Indirici.ac(c, i)) }.onFailure { mesaj = "Dosya açılamadı" } }) { Icon(Icons.Filled.OpenInNew, "Aç") }
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Spacer(Modifier.width(6.dp))
                IconButton({ Indirici.sil(c, i.id) }) { Icon(Icons.Filled.Delete, "Sil") }
            }
        }

        item {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tarayıcı ve diğer uygulamalar", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                if (izin) Text("İndirilenler", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!izin) item {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(16.dp)) {
                    Text("Tarayıcı ve diğer uygulamaların indirdiklerini (İndirilenler klasörü) görmek için dosya erişimine izin ver.", fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Button({
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:${c.packageName}"))
                            runCatching { ayarAc.launch(i) }.onFailure { ayarAc.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                        } else izinIste.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }) { Icon(Icons.Filled.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("İzin ver") }
                }
            }
        }
        if (izin && disari.isEmpty()) item { Text("Gösterilecek dosya yok.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp) }
        items(disari, key = { it.uri.toString() }) { d ->
            IndirimKarti(d.ad, if (d.gecici) "Tarayıcıda iniyor · ${boyut(d.boyut)}" else "${boyut(d.boyut)} · ${tarihYazi(d.tarih)}",
                null, uzanti(d.ad), aktif = d.gecici) {
                if (!d.gecici) {
                    FilledTonalIconButton({ dosyaAc(c, d.uri, d.ad) }) { Icon(Icons.Filled.OpenInNew, "Aç") }
                    Spacer(Modifier.width(6.dp))
                    IconButton({ dosyaPaylas(c, d.uri, d.ad) }) { Icon(Icons.Filled.Share, "Paylaş") }
                }
            }
        }
    }
}
