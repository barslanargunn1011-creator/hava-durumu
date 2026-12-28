package com.barslan.sarj

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF12201A)
private val Muted = Color(0xFF43554D)
private val Yesil = Color(0xFF0B7F5C)

class MainActivity : ComponentActivity() {
    private var tik by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SarjServis.ayarla(this)
        setContent { MaterialTheme(lightColorScheme(primary = Yesil)) { key(tik) { Ekran() } } }
    }
    override fun onResume() { super.onResume(); tik++ }   // izin ekranından dönünce yenile
}

private val xiaomi = Build.MANUFACTURER.lowercase() in listOf("xiaomi", "redmi", "poco")

private fun ac(c: Context, vararg adaylar: Intent) {
    for (i in adaylar) if (runCatching { c.startActivity(i) }.isSuccess) return
}
private fun bilgi(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

@Composable
private fun Ekran() {
    val c = LocalContext.current
    var acik by remember { mutableStateOf(Ayar.acik(c)) }
    var kullanirken by remember { mutableStateOf(Ayar.kullanirken(c)) }
    var yatay by remember { mutableStateOf(Ayar.yatayKalsin(c)) }
    var sure by remember { mutableIntStateOf(Ayar.sure(c)) }
    val ustte = Settings.canDrawOverlays(c)
    val bildirim = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val iste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { SarjServis.ayarla(c) }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFCFF3E1), Color(0xFFE6F2F0), Color(0xFFF2F6F8))))
        .verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        IsimSeridi("Şarj Ekranı", if (acik) "Şarja takınca açılır" else "Kapalı", 0xFF0B7F5C, 0xFF3FC48F)
        Kart {
            Anahtar("Şarja takınca aç", "Halka, yüzde ve dolma süresi", acik) { acik = it; Ayar.yaz(c, "acik", it); SarjServis.ayarla(c) }
            Cizgi()
            Anahtar("Telefonu kullanırken de aç", "Kapalıyken yalnızca kilitliyken açılır", kullanirken) { kullanirken = it; Ayar.yaz(c, "kullanirken", it) }
            Cizgi()
            Anahtar("Yatayda saat açık kalsın", "Telefon yan durdukça büyük saat görünür", yatay) { yatay = it; Ayar.yaz(c, "yatay", it) }
        }
        Kart {
            Text("Ne kadar açık kalsın", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
            val cam = rememberSiviCam()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(28.dp)).background(Color.White).padding(4.dp).siviCam(cam, listOf(10, 30, 60, 0).indexOf(sure), Yesil, false)) {
                listOf(10 to "10 sn", 30 to "30 sn", 60 to "1 dk", 0 to "Hep").forEach { (s, ad) ->
                    val sec = s == sure
                    Box(Modifier.weight(1f).height(46.dp).camYer(cam, listOf(10, 30, 60, 0).indexOf(s)).clip(RoundedCornerShape(24.dp))
                        .clickable(role = Role.RadioButton) { sure = s; Ayar.sureYaz(c, s) }, contentAlignment = Alignment.Center) {
                        Text(ad, color = if (sec) Yesil else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Text("Gereken izinler", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        Kart {
            Izin("Diğer uygulamaların üstünde göster", if (ustte) "Verildi" else "Bu olmadan kendiliğinden açılmaz", ustte) {
                ac(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")), bilgi(c))
            }
            if (!bildirim) { Cizgi(); Izin("Bildirim", "Arka planda hazır bekleyebilsin", false) { iste.launch(Manifest.permission.POST_NOTIFICATIONS) } }
            if (xiaomi) {
                Cizgi()
                Izin("Kilit ekranında göster", "Açılan sayfada bunu ve arka planda açılan pencereleri aç", null) {
                    ac(c, Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", c.packageName), bilgi(c))
                }
                Cizgi()
                Izin("Otomatik başlatma", "Telefon yeniden açılınca da çalışsın", null) {
                    ac(c, Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")), bilgi(c))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(Ink)
            .clickable(role = Role.Button) { c.startActivity(Intent(c, SarjActivity::class.java).putExtra("dene", true)) }, contentAlignment = Alignment.Center) {
            Text("Şimdi dene", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Kart(icerik: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.7f))
    .border(1.dp, Color.White, RoundedCornerShape(26.dp)).padding(horizontal = 18.dp), content = icerik)

@Composable
private fun Cizgi() = Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD3DDD9)))

@Composable
private fun Anahtar(ad: String, alt: String, on: Boolean, degis: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = degis).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ad, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(alt, color = Muted, fontSize = 14.sp)
        }
        Switch(on, null)
    }

/** var: true verildi, false eksik, null telefondan okunamıyor (Xiaomi). */
@Composable
private fun Izin(ad: String, alt: String, tamam: Boolean?, tikla: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = tikla).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ad, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(alt, color = Muted, fontSize = 14.sp)
        }
        Text(when (tamam) { true -> "Tamam"; false -> "İzin ver"; null -> "Aç" }, color = if (tamam == false) Color(0xFFB3400F) else Yesil, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
