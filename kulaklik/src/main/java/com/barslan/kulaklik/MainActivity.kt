package com.barslan.kulaklik

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var tick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App(tick) } }
    }

    override fun onResume() {
        super.onResume()
        tick++
    }
}

private val Accent = Color(0xFF3D7BF0)
private val Sub = Color.White.copy(alpha = 0.6f)
private val STYLES = listOf("Kulak içi", "Kulak üstü", "AirPods / Beats", "Huawei FreeBuds")

@Composable
fun App(tick: Int) {
    val c = LocalContext.current
    var saved by remember { mutableStateOf(Store.all(c)) }
    var showAll by remember { mutableStateOf(Store.showAll(c)) }
    var seconds by remember { mutableIntStateOf(Store.seconds(c)) }
    var permTick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val key = tick * 1000 + permTick
    val hasBt = remember(key) { Bt.hasConnect(c) }
    val hasScan = remember(key) { Bt.hasScan(c) }
    val overlay = remember(key) { Popup.allowed(c) }
    val bonded = remember(key, saved) { Bt.bonded(c) }
    val needScan = saved.any { it.style == 2 }
    var testLog by remember { mutableStateOf<String?>(null) }
    var tester by remember { mutableStateOf<HuaweiBuds?>(null) }
    val ui = remember { Handler(Looper.getMainLooper()) }
    fun endTest() { tester?.stop(); tester = null; testLog = null }
    fun runTest(address: String) {
        val dev = Bt.device(c, address)
        if (dev == null) { Toast.makeText(c, "Önce Bluetooth izni ver.", Toast.LENGTH_LONG).show(); return }
        tester?.stop()
        testLog = "Kulaklık kutudan çıkarılmış ve bağlı olmalı.\n"
        tester = HuaweiBuds(
            dev,
            { p -> ui.post { testLog = (testLog ?: return@post) + "→ Sol %${p.left}, Sağ %${p.right}, Kutu %${p.case}\n" } },
            { m -> ui.post { testLog = (testLog ?: return@post) + m + "\n" } },
        ).also { it.start() }
    }

    testLog?.let { log ->
        AlertDialog(
            onDismissRequest = { endTest() },
            confirmButton = { TextButton(onClick = { endTest() }) { Text("Kapat") } },
            title = { Text("Huawei testi") },
            text = { Text(log, fontSize = 12.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
        )
    }

    fun askBt() = launcher.launch(
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    )

    Box(Modifier.fillMaxSize().background(Color(0xFF0D0D12))) {
        Aurora()
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = WindowInsets.systemBars.asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("Kulaklık", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text("Bağlanınca açılan pil penceresi", color = Sub, fontSize = 14.sp)
                }
            }

            if (!hasBt || !overlay || (needScan && !hasScan)) item {
                GlassCard {
                    Text("İzinler", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    if (!hasBt) PermRow("Bluetooth", "Eşleşmiş kulaklıkları görmek ve bağlanınca anlamak için.") { askBt() }
                    if (!overlay) PermRow("Diğer uygulamaların üzerinde göster", "Pencerenin her ekranda açılabilmesi için.") {
                        tryStart(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)))
                    }
                    if (hasBt && needScan && !hasScan) PermRow("Yakındaki cihazlar", "AirPods'un sol/sağ pilini okumak için.") { askBt() }
                }
            }

            if (isXiaomi()) item {
                GlassCard {
                    Text("Xiaomi / HyperOS", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Pencerenin arka planda açılabilmesi için: izinlerde “Arka planda çalışırken açılır pencereleri göster”i, ayrıca Otomatik başlatmayı aç.", color = Sub, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Açılır pencere", Accent) { miuiPerms(c) }
                        Pill("Otomatik başlat", Accent) { miuiAutostart(c) }
                    }
                }
            }

            item { Section("Kayıtlı kulaklıklar") }
            if (saved.isEmpty()) item {
                GlassCard { Text("Henüz kayıt yok. Aşağıdaki listeden kulaklığını kaydet.", color = Sub, fontSize = 14.sp) }
            }
            items(saved, key = { "s" + it.address }) { s ->
                val con = bonded.firstOrNull { it.address == s.address }?.connected == true
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (con) "Bağlı" else s.address, color = if (con) Color(0xFF34C759) else Sub, fontSize = 12.sp)
                        }
                        Switch(checked = s.enabled, onCheckedChange = { e -> Store.put(c, s.copy(enabled = e)); saved = Store.all(c) })
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        STYLES.forEachIndexed { i, label ->
                            Chip(label, s.style == i) { Store.put(c, s.copy(style = i)); saved = Store.all(c) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Önizle", Accent) {
                            if (!Popup.preview(c, s.name, s.style))
                                Toast.makeText(c, "Önce “Diğer uygulamaların üzerinde göster” iznini ver.", Toast.LENGTH_LONG).show()
                        }
                        if (s.style == 3) Pill("Huawei testi") { runTest(s.address) }
                        Pill("Kaldır") { Store.remove(c, s.address); saved = Store.all(c) }
                    }
                }
            }

            item { Section("Bluetooth'ta eşleşmiş cihazlar") }
            val rest = bonded.filter { b -> saved.none { it.address == b.address } }
            if (!hasBt) item {
                GlassCard {
                    Text("Listeyi görmek için Bluetooth izni ver.", color = Sub, fontSize = 14.sp)
                    Pill("İzin ver", Accent) { askBt() }
                }
            } else if (rest.isEmpty()) item {
                GlassCard {
                    Text(
                        if (bonded.isEmpty()) "Eşleşmiş cihaz yok. Önce kulaklığını telefonun Bluetooth ayarlarından eşleştir." else "Eşleşmiş bütün cihazlar kayıtlı.",
                        color = Sub, fontSize = 14.sp,
                    )
                }
            }
            items(rest, key = { "b" + it.address }) { b ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(b.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (b.audio) "Kulaklık / ses cihazı" else "Diğer cihaz") + (if (b.connected) " · Bağlı" else ""), color = Sub, fontSize = 12.sp)
                        }
                        Pill("Kaydet", Accent) { Store.put(c, Saved(b.address, b.name, b.style, true)); saved = Store.all(c) }
                    }
                }
            }

            item { Section("Ayarlar") }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Kayıtsız kulaklıklarda da aç", color = Color.White, fontSize = 15.sp)
                            Text("Kaydetmediğin ses cihazları bağlanınca da göster", color = Sub, fontSize = 12.sp)
                        }
                        Switch(checked = showAll, onCheckedChange = { showAll = it; Store.setShowAll(c, it) })
                    }
                    Text("Pencere kaç saniye açık kalsın", color = Color.White, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 8, 12, 20).forEach { n -> Chip("$n sn", seconds == n) { seconds = n; Store.setSeconds(c, n) } }
                    }
                }
            }
            item {
                Text(
                    "Sol, sağ ve kutu pili ayrı ayrı yalnızca AirPods / Beats ve Huawei FreeBuds'ta okunabiliyor. Diğer kulaklıklar Android'e tek bir pil değeri gönderiyor; pencerede o görünür. Huawei'de AI Life o anda kulaklığa bağlıysa ayrı piller gelmeyebilir.",
                    color = Sub, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun Pill(text: String, bg: Color = Color.White.copy(alpha = 0.12f), onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (on) Color(0xFF8DB4FF) else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(text, color = if (on) Color(0xFF0D0D12) else Color.White, fontSize = 13.sp)
    }
}

@Composable
fun Section(t: String) {
    Text(t, color = Sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 24.dp, top = 8.dp))
}

@Composable
fun PermRow(title: String, desc: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(desc, color = Sub, fontSize = 12.sp)
        }
        Pill("İzin ver", Accent, onClick)
    }
}

fun isXiaomi() = Build.MANUFACTURER.lowercase().let { "xiaomi" in it || "redmi" in it || "poco" in it }

private fun tryStart(c: Context, i: Intent) = try { c.startActivity(i); true } catch (_: Exception) { false }

private fun appDetails(c: Context) = tryStart(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)))

private fun miuiPerms(c: Context) {
    val i = Intent("miui.intent.action.APP_PERM_EDITOR")
        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
        .putExtra("extra_pkgname", c.packageName)
    if (!tryStart(c, i)) appDetails(c)
}

private fun miuiAutostart(c: Context) {
    val i = Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
    if (!tryStart(c, i)) appDetails(c)
}
