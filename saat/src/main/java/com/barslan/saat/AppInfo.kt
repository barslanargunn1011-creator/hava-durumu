package com.barslan.saat

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun zaman(ms: Long) = SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale("tr", "TR")).format(Date(ms))

/** Yükleme kaynağının adı (ör. "Paket yükleyici"); bilinmiyorsa "Bilinmiyor". */
private fun yuklemeKaynagi(pm: PackageManager, pkg: String): String {
    val kaynak = runCatching {
        if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
    }.getOrNull() ?: return "Bilinmiyor"
    return runCatching { pm.getApplicationLabel(pm.getApplicationInfo(kaynak, 0)).toString() }.getOrDefault(kaynak)
}

/** Ekranda gösterilecek (ad, değer) satırları. */
fun uygulamaBilgisi(c: Context): List<Pair<String, String>> = runCatching {
    val pm = c.packageManager
    val info = pm.getPackageInfo(c.packageName, 0)
    val surumKodu = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toString() else @Suppress("DEPRECATION") info.versionCode.toString()
    listOf(
        "Uygulama adı" to pm.getApplicationLabel(c.applicationInfo).toString(),
        "Uygulama sürümü" to (info.versionName ?: "-"),
        "Sürüm kodu" to surumKodu,
        "APK adı" to c.packageName,
        "Yükleme kaynağı" to yuklemeKaynagi(pm, c.packageName),
        "Yükleme zamanı" to zaman(info.firstInstallTime),
        "Son güncelleme zamanı" to zaman(info.lastUpdateTime),
    )
}.getOrDefault(listOf("Hata" to "Bilgi okunamadı"))

/** Tam ekran "Uygulama bilgisi" sayfası. */
@Composable
fun AppInfoScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val satirlar = remember { uygulamaBilgisi(c) }
    BackHandler { onBack() }
    Column(
        Modifier.fillMaxSize().background(L.bg).statusBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(L.card).clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) { Text("‹", color = L.ink, fontSize = 30.sp) }
        Spacer(Modifier.height(18.dp))
        Text("Uygulama bilgisi", color = L.ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        satirlar.forEach { (ad, deger) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(ad, color = L.ink, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(deger, color = L.muted, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(L.muted.copy(alpha = 0.2f)))
        }
    }
}
