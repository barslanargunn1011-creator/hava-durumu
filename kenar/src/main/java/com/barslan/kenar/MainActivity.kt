package com.barslan.kenar

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var tik by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(lightColorScheme(primary = Yesil)) { Ekran(tik) } }
    }
    override fun onResume() { super.onResume(); tik++ }
}

private val xiaomi = Build.MANUFACTURER.lowercase() in listOf("xiaomi", "redmi", "poco")
private fun ac(c: Context, vararg adaylar: Intent) { for (i in adaylar) if (runCatching { c.startActivity(i) }.isSuccess) return }
private fun bilgi(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

@Composable
private fun Ayarli(ad: String, alt: String, k: String, ilk: Boolean) {
    val c = LocalContext.current
    var v by remember { mutableStateOf(ilk) }
    Anahtar(ad, alt, v) { v = it; Ayar.p(c).edit().putBoolean(k, it).apply() }
}

@Composable
private fun Ekran(tik: Int) {
    val c = LocalContext.current
    val ustte = remember(tik) { Settings.canDrawOverlays(c) }
    val erisim = remember(tik) { Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.contains(c.packageName + "/") == true }
    val uygulamalar = remember(tik) { Ayar.gorulen(c).map { it to uygulamaAdi(c, it) }.sortedBy { it.second.lowercase() } }
    var sure by remember { mutableIntStateOf(Ayar.sure(c)) }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFDDD3FF), Color(0xFFECEBFA), Color(0xFFF4F4FA))))
        .verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Kenar Işığı", color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        if (!ustte || !erisim || xiaomi) Kart {
            Izin("Bildirim erişimi", if (erisim) "Verildi" else "Bildirim gelince ışığı yakabilmek için", erisim) { ac(c, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            Cizgi()
            Izin("Diğer uygulamaların üstünde göster", if (ustte) "Verildi" else "Işık ekranda görünebilsin", ustte) { ac(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")), bilgi(c)) }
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
        Kart {
            Ayarli("Kenar Işığı açık", "Rahatsız Etme açıkken yanmaz", "acik", Ayar.acik(c, "acik")); Cizgi()
            Ayarli("Telefonu kullanırken", "Işık ekranın çevresinde dolaşır", "ekranAcik", Ayar.acik(c, "ekranAcik")); Cizgi()
            Ayarli("Ekran kapalıyken", "Ekran açılır, saat ve bildirim görünür", "ekranKapali", Ayar.acik(c, "ekranKapali")); Cizgi()
            Ayarli("Kilitliyken içeriği göster", "Kapalıyken yalnızca uygulama adı görünür", "icerik", Ayar.icerik(c))
        }
        Kart {
            Text("Ne kadar yansın", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(4, 6, 10, 15).forEach { s ->
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (s == sure) Yesil else Color.White)
                        .clickable(role = Role.RadioButton) { sure = s; Ayar.p(c).edit().putInt("sure", s).apply() }, contentAlignment = Alignment.Center) {
                        Text("$s sn", color = if (s == sure) Color.White else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Text("Uygulama renkleri", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        Kart {
            if (uygulamalar.isEmpty()) Text("Bildirim gönderen uygulamalar burada sıralanır.", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 18.dp))
            uygulamalar.forEachIndexed { i, (pkg, ad) -> if (i > 0) Cizgi(); key(pkg) { UygulamaSatiri(pkg, ad) } }
        }
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(Ink)
            .clickable(role = Role.Button) { if (ustte) Katman.goster(c, RENKLER.random(), sure * 1000L) else ac(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}"))) }, contentAlignment = Alignment.Center) {
            Text("Şimdi dene", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun UygulamaSatiri(pkg: String, ad: String) {
    val c = LocalContext.current
    var no by remember { mutableIntStateOf(Ayar.renkNo(c, pkg)) }
    var kapali by remember { mutableStateOf(Ayar.kapali(c, pkg)) }
    var acik by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().clickable { acik = !acik }.padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(ad, Modifier.weight(1f), color = Ink, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (kapali) Text("Kapalı", color = Muted, fontSize = 15.sp) else Nokta(no, false, 28)
        }
        if (acik) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RENKLER.indices.forEach { i -> Box(Modifier.clickable(onClickLabel = "Renk ${i + 1}") { no = i; Ayar.p(c).edit().putInt("renk_$pkg", i).apply() }.padding(vertical = 6.dp)) { Nokta(i, i == no, 34) } }
            }
            Text(if (kapali) "Bu uygulamada yaksın" else "Bu uygulamada yanmasın", Modifier.clickable { kapali = !kapali; Ayar.p(c).edit().putBoolean("kapali_$pkg", kapali).apply() }.padding(vertical = 12.dp),
                color = Yesil, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Nokta(i: Int, secili: Boolean, boy: Int) = Box(Modifier.size(boy.dp).border(if (secili) 3.dp else 1.dp, if (secili) Ink else Color(0x33000000), CircleShape).padding(if (secili) 5.dp else 0.dp).clip(CircleShape).background(Color(RENKLER[i.coerceIn(RENKLER.indices)])))
