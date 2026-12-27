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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector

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

    var aranan by remember { mutableStateOf<Saved?>(null) }
    aranan?.let { s -> BulPenceresi(s) { aranan = null } }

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
        val connected = saved.count { s -> bonded.any { it.address == s.address && it.connected } }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = WindowInsets.systemBars.asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Üst bilgi: başlık ve kısa özet
            item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF3D7BF0), Color(0xFF8E5CF6)))),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Headphones, null, tint = Color.White, modifier = Modifier.size(28.dp)) }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text("Kulaklık", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text("${saved.size} kayıtlı · $connected bağlı", color = Sub, fontSize = 14.sp)
                    }
                }
            }

            // Kurulum: eksik olan adımlar tek kartta
            if (!hasBt || !overlay || (needScan && !hasScan) || isXiaomi()) item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, null, tint = Accent, modifier = Modifier.size(20.dp))
                        Text("Kurulum", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                    }
                    if (!hasBt) PermRow("Bluetooth", "Eşleşmiş kulaklıkları görmek ve bağlanınca anlamak için.") { askBt() }
                    if (!overlay) PermRow("Diğer uygulamaların üzerinde göster", "Pencerenin her ekranda açılabilmesi için.") {
                        tryStart(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)))
                    }
                    if (hasBt && needScan && !hasScan) PermRow("Yakındaki cihazlar", "AirPods'un sol/sağ pilini okumak için.") { askBt() }
                    if (isXiaomi()) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        Text("Xiaomi'de pencere arka planda açılsın diye:", color = Sub, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Açılır pencere", Accent) { miuiPerms(c) }
                            Pill("Otomatik başlat", Accent) { miuiAutostart(c) }
                        }
                    }
                }
            }

            // Kayıtlı kulaklıklar
            item { Section("Kayıtlı kulaklıklar") }
            if (saved.isEmpty()) item {
                GlassCard { Text("Henüz kayıt yok. Aşağıdaki listeden kulaklığını kaydet.", color = Sub, fontSize = 14.sp) }
            }
            items(saved, key = { "s" + it.address }) { s ->
                val con = bonded.firstOrNull { it.address == s.address }?.connected == true
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                                .background(if (con) Color(0x2634C759) else Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(styleIcon(s.style), null, tint = if (con) Color(0xFF34C759) else Color.White, modifier = Modifier.size(24.dp)) }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(s.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (con) "Bağlı" else "Bağlı değil", color = if (con) Color(0xFF34C759) else Sub, fontSize = 12.sp)
                        }
                        Switch(checked = s.enabled, onCheckedChange = { e -> Store.put(c, s.copy(enabled = e)); saved = Store.all(c) })
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        STYLES.forEachIndexed { i, label ->
                            Chip(label, s.style == i) { Store.put(c, s.copy(style = i)); saved = Store.all(c) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconAction(Icons.Rounded.Visibility, "Önizle") {
                            if (!Popup.preview(c, s.name, s.style))
                                Toast.makeText(c, "Önce “Diğer uygulamaların üzerinde göster” iznini ver.", Toast.LENGTH_LONG).show()
                        }
                        IconAction(Icons.Rounded.NotificationsActive, "Bul") { aranan = s }
                        if (s.style == 3) IconAction(Icons.Rounded.Science, "Huawei testi") { runTest(s.address) }
                        IconAction(Icons.Rounded.Delete, "Kaldır", Color(0xFFFF6B6B)) { Store.remove(c, s.address); saved = Store.all(c) }
                    }
                }
            }

            // Eşleşmiş ama kaydedilmemiş cihazlar: tek kartta liste
            item { Section("Eşleşmiş cihazlar") }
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
            if (rest.isNotEmpty()) item {
                GlassCard {
                    rest.forEachIndexed { idx, b ->
                        if (idx > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Bluetooth, null, tint = Accent, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(b.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text((if (b.audio) "Kulaklık / ses" else "Diğer cihaz") + (if (b.connected) " · Bağlı" else ""), color = Sub, fontSize = 12.sp)
                            }
                            Pill("Kaydet", Accent) { Store.put(c, Saved(b.address, b.name, b.style, true)); saved = Store.all(c) }
                        }
                    }
                }
            }

            // Ayarlar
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
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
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

/** Kulaklık türüne göre ikon. */
fun styleIcon(style: Int): ImageVector = when (style) {
    0 -> Icons.Rounded.Headset
    1 -> Icons.Rounded.Headphones
    2 -> Icons.Rounded.Bluetooth
    else -> Icons.Rounded.Devices
}

/** İkon + altında kısa yazı; tek dokunuşla eylem. */
@Composable
fun IconAction(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, color = tint, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
