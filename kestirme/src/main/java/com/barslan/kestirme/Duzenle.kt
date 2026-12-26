package com.barslan.kestirme

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@SuppressLint("MissingPermission")
private fun cihazlar(c: Context): List<Pair<String, String>> = runCatching {
    c.getSystemService(BluetoothManager::class.java).adapter.bondedDevices.map { it.address to (it.name ?: it.address) }.sortedBy { it.second }
}.getOrDefault(emptyList())

private fun uygulamalar(c: Context): List<Pair<String, String>> = c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    .map { it.activityInfo.packageName to it.loadLabel(c.packageManager).toString() }.distinctBy { it.first }.sortedBy { it.second.lowercase() }

private fun saatSec(c: Context, v: String, sec: (String) -> Unit) {
    val p = v.split(":").mapNotNull { it.toIntOrNull() }
    TimePickerDialog(c, { _, s, d -> sec("%02d:%02d".format(s, d)) }, p.getOrElse(0) { 8 }, p.getOrElse(1) { 0 }, true).show()
}

@Composable
fun Duzenle(ilk: Kestirme, tik: Int, kapat: () -> Unit) {
    val c = LocalContext.current
    val var1 = Depo.liste.any { it.id == ilk.id }
    var k by remember { mutableStateOf(ilk) }
    var secici by remember { mutableStateOf<Pair<List<Pair<String, String>>, (Pair<String, String>) -> Unit>?>(null) }
    var baslik by remember { mutableStateOf("") }
    var uyari by remember { mutableStateOf("") }
    var silSor by remember { mutableStateOf(false) }
    BackHandler(onBack = kapat)
    fun sec(t: String, l: List<Pair<String, String>>, f: (Pair<String, String>) -> Unit) { baslik = t; secici = l to f }
    fun btSec() = sec("Cihazı seç", cihazlar(c)) { k = k.copy(deger = it.first + "|" + it.second) }
    val btIzin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) btSec() else uyari = "Bluetooth izni verilmeden cihaz seçilemez" }
    val bilIzin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun is1(i: Int, e: Eylem) { k = k.copy(isler = k.isler.toMutableList().also { it[i] = e }) }

    Column(Modifier.fillMaxSize().background(ZEMIN).imePadding().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Yuvarlak(Icons.Outlined.Close, "Vazgeç", kapat)
            Text(if (var1) "Düzenle" else "Yeni kestirme", Modifier.weight(1f).padding(start = 14.dp), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (var1) Yuvarlak(Icons.Outlined.Delete, "Sil") { silSor = true }
        }
        OutlinedTextField(k.ad, { k = k.copy(ad = it.take(30)) }, Modifier.fillMaxWidth().padding(top = 16.dp), label = { Text("Adı") }, singleLine = true, shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White))
        SIMGELER.withIndex().chunked(6).forEach { s ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) { s.forEach { (i, v) ->
                Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(if (i == k.simge) RENK[k.renk] else Color.White.copy(alpha = 0.8f)).clickable { k = k.copy(simge = i) }, contentAlignment = Alignment.Center) {
                    Icon(v, "Simge ${i + 1}", Modifier.size(27.dp), tint = if (i == k.simge) Color.White else Ink)
                }
            } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) { RENK.forEachIndexed { i, r ->
            Box(Modifier.size(50.dp).clip(CircleShape).clickable(onClickLabel = "Renk ${i + 1}") { k = k.copy(renk = i) }.border(if (i == k.renk) 3.dp else 0.dp, if (i == k.renk) Ink else Color.Transparent, CircleShape).padding(7.dp).clip(CircleShape).background(r))
        } }

        Baslik("Ne zaman çalışsın")
        Kart {
            Izin(k.tetik.ad, if (k.tetik == Tetik.DOKUN) "Uygulamadan ya da ana ekrandan" else "Kendiliğinden", null) {
                sec("Ne zaman çalışsın", Tetik.entries.map { it.name to it.ad }) { s ->
                    val t = Tetik.valueOf(s.first)
                    k = k.copy(tetik = t, deger = when (t) { Tetik.SAAT -> "08:00"; Tetik.PIL -> "20"; else -> "" })
                }
            }
            when (k.tetik) {
                Tetik.SAAT -> { Cizgi(); Izin("Saat ${k.deger}", gunYazisi(k.gunler), null) { saatSec(c, k.deger) { k = k.copy(deger = it) } }
                    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("P", "S", "Ç", "P", "C", "C", "P").forEachIndexed { i, g -> val on = k.gunler and (1 shl i) != 0
                            Box(Modifier.size(42.dp).clip(CircleShape).background(if (on) Yesil else Color.White).clickable(role = Role.Checkbox) { (k.gunler xor (1 shl i)).let { if (it != 0) k = k.copy(gunler = it) } }, contentAlignment = Alignment.Center) {
                                Text(g, color = if (on) Color.White else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } } } }
                Tetik.BT_BAG, Tetik.BT_KOP -> { Cizgi(); Izin(k.deger.substringAfter("|", "").ifBlank { "Cihaz seç" }, "Araba, kulaklık ya da hoparlör", null) {
                    if (Build.VERSION.SDK_INT >= 31 && c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) btIzin.launch(Manifest.permission.BLUETOOTH_CONNECT) else btSec() } }
                Tetik.PIL -> { Cizgi(); Secenek(listOf("10" to "%10", "15" to "%15", "20" to "%20", "30" to "%30"), k.deger) { k = k.copy(deger = it) } }
                else -> {}
            }
        }

        Baslik("Ne yapsın")
        Kart {
            k.isler.forEachIndexed { i, e ->
                if (i > 0) Cizgi()
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(yazi(e), Modifier.weight(1f), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable { k = k.copy(isler = k.isler.filterIndexed { j, _ -> j != i }) }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.RemoveCircleOutline, "Çıkar", tint = Color(0xFFB3261E)) }
                }
                when (e.tur) {
                    Is.MEDYA, Is.ZIL, Is.PARLAK -> Slider((e.deger.toFloatOrNull() ?: 50f), { is1(i, e.copy(deger = (Math.round(it / 5f) * 5).toString())) }, valueRange = 0f..100f)
                    Is.MOD -> Secenek(listOf("sesli" to "Sesli", "titresim" to "Titreşim", "sessiz" to "Sessiz"), e.deger) { is1(i, e.copy(deger = it)) }
                    Is.RAHAT, Is.FENER -> Secenek(listOf("ac" to "Aç", "kapat" to "Kapat"), e.deger) { is1(i, e.copy(deger = it)) }
                    Is.BEKLE -> Secenek(listOf("3" to "3 sn", "5" to "5 sn", "10" to "10 sn", "30" to "30 sn"), e.deger) { is1(i, e.copy(deger = it)) }
                    Is.UYGULAMA -> Bag(if (e.deger.isBlank()) "Uygulama seç" else "Başka uygulama seç") { sec("Uygulama seç", uygulamalar(c)) { is1(i, e.copy(deger = it.first + "|" + it.second)) } }
                    Is.ALARM -> Bag("Saati değiştir") { saatSec(c, e.deger) { is1(i, e.copy(deger = it)) } }
                    Is.YOL, Is.HABER -> OutlinedTextField(e.deger, { is1(i, e.copy(deger = it)) }, Modifier.fillMaxWidth().padding(bottom = 12.dp), singleLine = true, label = { Text(if (e.tur == Is.YOL) "Adres" else "Yazı") }, shape = RoundedCornerShape(14.dp))
                    else -> {}
                }
            }
            if (k.isler.isNotEmpty()) Cizgi()
            Bag("İş ekle") { sec("Ne yapsın", Is.entries.map { it.name to it.ad }) { k = k.copy(isler = k.isler + Eylem(Is.valueOf(it.first))) } }
        }

        // Yalnızca bu kestirmenin gerektirdiği eksik izinler
        val eksik = remember(k, tik) { eksikler(c, k) }
        if (eksik.isNotEmpty()) { Baslik("Gereken izinler"); Kart { eksik.forEachIndexed { i, (ad, alt, git) -> if (i > 0) Cizgi(); Izin(ad, alt, false) { if (git == null) bilIzin.launch(Manifest.permission.POST_NOTIFICATIONS) else runCatching { c.startActivity(git) } } } } }

        if (uyari.isNotBlank()) Text(uyari, Modifier.padding(top = 14.dp), color = Color(0xFFB3261E), fontSize = 16.sp)
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Buyuk("Dene", Color.White, Ink, Modifier.weight(1f)) { Calistirici.calistir(c, k) }
            Buyuk("Kaydet", Yesil, Color.White, Modifier.weight(1f)) {
                uyari = when {
                    k.ad.isBlank() -> "Bir ad yaz"
                    k.isler.isEmpty() -> "En az bir iş ekle"
                    k.isler.any { (it.tur == Is.UYGULAMA || it.tur == Is.YOL) && it.deger.isBlank() } -> "Uygulama ya da adres boş kaldı"
                    k.tetik in listOf(Tetik.BT_BAG, Tetik.BT_KOP) && k.deger.isBlank() -> "Bluetooth cihazını seç"
                    else -> ""
                }
                if (uyari.isBlank()) { Depo.kaydet(c, k); kapat() }
            }
        }
        if (var1) Buyuk("Ana ekrana ekle", Color.White, Ink, Modifier.fillMaxWidth().padding(top = 12.dp)) { anaEkrana(c, k) }
        Spacer(Modifier.height(30.dp))
    }

    secici?.let { (l, f) ->
        AlertDialog(onDismissRequest = { secici = null }, title = { Text(baslik) }, confirmButton = { TextButton({ secici = null }) { Text("Vazgeç") } }, text = {
            if (l.isEmpty()) Text("Kayıtlı cihaz yok. Önce telefonun Bluetooth ayarından eşleştir.")
            else LazyColumn(Modifier.heightIn(max = 440.dp)) { items(l) { o -> Text(o.second, Modifier.fillMaxWidth().clickable { secici = null; f(o) }.padding(vertical = 14.dp), fontSize = 17.sp, color = Ink) } }
        })
    }
    if (silSor) AlertDialog(onDismissRequest = { silSor = false }, text = { Text("${ilk.ad} silinsin mi?") }, confirmButton = { TextButton({ Depo.sil(c, ilk); kapat() }) { Text("Sil", color = Color(0xFFB3261E)) } }, dismissButton = { TextButton({ silSor = false }) { Text("Vazgeç") } })
}

private fun eksikler(c: Context, k: Kestirme): List<Triple<String, String, Intent?>> {
    val nm = c.getSystemService(NotificationManager::class.java)
    val pkg = Uri.parse("package:${c.packageName}")
    val t = k.isler.map { it.tur }.toSet()
    return buildList {
        if (Is.PARLAK in t && !Settings.System.canWrite(c)) add(Triple("Sistem ayarlarını değiştirme", "Parlaklık için", Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg)))
        val sessiz = Is.RAHAT in t || k.isler.any { it.tur == Is.MOD && it.deger == "sessiz" } || Is.ZIL in t || Is.MOD in t
        if (sessiz && !nm.isNotificationPolicyAccessGranted) add(Triple("Rahatsız Etme erişimi", "Zil sesi ve sessiz mod için", Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)))
        if (k.tetik != Tetik.DOKUN && t.any { it in listOf(Is.UYGULAMA, Is.YOL, Is.ALARM) } && !Settings.canDrawOverlays(c)) add(Triple("Üstte gösterme", "Kendiliğinden uygulama açabilmek için", Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)))
        if (Is.HABER in t && !nm.areNotificationsEnabled()) add(Triple("Bildirim", "Bildirim gösterebilmek için", if (Build.VERSION.SDK_INT >= 33) null else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)))
    }
}

@Composable
private fun Secenek(l: List<Pair<String, String>>, v: String, sec: (String) -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    l.forEach { (d, ad) -> Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(if (d == v) Yesil else Color.White).clickable(role = Role.RadioButton) { sec(d) }, contentAlignment = Alignment.Center) {
        Text(ad, color = if (d == v) Color.White else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
}
@Composable
private fun Bag(t: String, tikla: () -> Unit) = Text(t, Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = tikla).padding(vertical = 15.dp), color = Yesil, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
@Composable
private fun Buyuk(t: String, zemin: Color, yazi: Color, m: Modifier, tikla: () -> Unit) = Box(m.height(56.dp).clip(RoundedCornerShape(28.dp)).background(zemin).clickable(role = Role.Button, onClick = tikla), contentAlignment = Alignment.Center) { Text(t, color = yazi, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
