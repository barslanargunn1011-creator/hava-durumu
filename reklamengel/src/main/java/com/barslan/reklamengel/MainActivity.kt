package com.barslan.reklamengel

import android.app.Activity
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.Manifest
import android.net.VpnService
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App() } }
    }
}

class Ui(val snap: Stats.Snap, val running: Boolean, val count: Int, val updating: Boolean, val last: Long)

private fun readUi() = Ui(Stats.snap(), DnsVpn.running, Store.listCount, Store.updating, Store.lastUpdate)

private val Dim = Color.White.copy(alpha = 0.6f)
private val Red = Color(0xFFFF7A7A)
private val Green = Color(0xFF4ADE80)
private val TR = Locale.forLanguageTag("tr")

private fun fmt(n: Long) = String.format(TR, "%,d", n)

private fun runUpdate(ctx: Context, done: (String) -> Unit) {
    if (Store.updating) return
    val app = ctx.applicationContext
    Store.updating = true
    thread {
        val m = Store.update(app)
        Handler(Looper.getMainLooper()).post { done(m) }
    }
}

private fun openSettings(ctx: Context, action: String) {
    try { ctx.startActivity(Intent(action)) } catch (_: Exception) {
        Toast.makeText(ctx, "Ayar açılamadı", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var ui by remember { mutableStateOf(readUi()) }
    var ver by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { ui = readUi(); delay(1000) } }
    val toast: (String) -> Unit = { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        // Koruma açık olmalıyken kapanmışsa (sistem kapattıysa) yeniden başlat.
        if (Store.want(ctx) && !DnsVpn.running && VpnService.prepare(ctx) == null) DnsVpn.start(ctx)
    }
    val startVpn: () -> Unit = {
        Store.setWant(ctx, true)
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        DnsVpn.start(ctx)
        if (Store.lastUpdate == 0L) runUpdate(ctx, toast)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) startVpn() else toast("VPN izni verilmedi")
    }
    val toggle: () -> Unit = {
        if (DnsVpn.running) {
            Store.setWant(ctx, false)
            DnsVpn.stop(ctx)
        } else {
            val i = VpnService.prepare(ctx)
            if (i != null) launcher.launch(i) else startVpn()
        }
    }
    val pad = WindowInsets.systemBars.asPaddingValues()
    Box(Modifier.fillMaxSize().background(Color(0xFF0D0E12))) {
        Aurora()
        Box(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            when (tab) {
                0 -> Dashboard(ui, toggle)
                1 -> LogScreen(ui, { ver++ }, toast)
                2 -> ListsScreen(ui, ver, { ver++ }, toast)
                else -> SettingsScreen()
            }
        }
        PillNav(tab, { tab = it }, Modifier.align(Alignment.BottomCenter).padding(bottom = pad.calculateBottomPadding() + 14.dp))
    }
}

@Composable
private fun Screen(title: String, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) }
        content()
    }
}

@Composable
private fun Panel(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) Text(title, color = Dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun GlassButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) { Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) Color.White.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    ) { Text(text, color = if (selected) Color.White else Dim, fontSize = 13.sp) }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String) {
    Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp), elevation = 2.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
        if (value.isEmpty()) Text(hint, color = Dim, fontSize = 15.sp)
        BasicTextField(
            value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Color.White),
        )
    }
}

@Composable
private fun PillNav(tab: Int, set: (Int) -> Unit, modifier: Modifier) {
    Row(modifier.glass(RoundedCornerShape(50), strong = true, elevation = 16.dp).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("Panel", "Kayıt", "Listeler", "Ayarlar").forEachIndexed { i, t ->
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (tab == i) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { set(i) }.padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(t, color = if (tab == i) Color.White else Dim, fontSize = 14.sp, fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, color: Color = Color.White) {
    Column(modifier.glass().padding(16.dp)) {
        Text(value, color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = Dim, fontSize = 12.sp)
    }
}

@Composable
private fun TopList(title: String, list: List<Pair<String, Int>>, color: Color) {
    Panel(title) {
        if (list.isEmpty()) Text("Henüz yok", color = Dim, fontSize = 13.sp)
        list.forEach { (d, n) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(fmt(n.toLong()), color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Dashboard(ui: Ui, toggle: () -> Unit) {
    val s = ui.snap
    val pct = if (s.total > 0) s.blocked * 100.0 / s.total else 0.0
    Screen("Reklam Engel") {
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(if (ui.running) listOf(Color(0xFF16A34A), Color(0xFF0EA5E9)) else listOf(Color(0xFF3A3D4A), Color(0xFF1B1D25))))
                    .clickable { toggle() }.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(if (ui.running) Green.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) { Text(if (ui.running) "✓" else "–", color = if (ui.running) Green else Dim, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (ui.running) "Koruma açık" else "Koruma kapalı", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (ui.running) "Reklam ve izleyiciler engelleniyor" else "Açmak için dokun", color = Dim, fontSize = 13.sp)
                }
                Switch(checked = ui.running, onCheckedChange = { toggle() })
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Toplam sorgu", fmt(s.total), Modifier.weight(1f))
                Stat("Engellenen", fmt(s.blocked), Modifier.weight(1f), Red)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Engelleme oranı", String.format(TR, "%%%.1f", pct), Modifier.weight(1f))
                Stat("Listedeki alan adı", if (ui.updating) "…" else fmt(ui.count.toLong()), Modifier.weight(1f))
            }
        }
        item { TopList("En çok engellenen", s.topBlocked, Red) }
        item { TopList("En çok sorgulanan", s.topAllowed, Green) }
    }
}

@Composable
private fun LogScreen(ui: Ui, onChange: () -> Unit, toast: (String) -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var only by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf<Stats.Entry?>(null) }
    val tf = remember { SimpleDateFormat("HH:mm:ss", TR) }
    val needle = q.trim().lowercase()
    val list = ui.snap.log.filter { (needle.isEmpty() || it.domain.contains(needle)) && (only == 0 || (only == 1) == it.blocked) }
    Screen("Sorgu kaydı") {
        item { Field(q, { q = it }, "Alan adı ara") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Hepsi", "Engellenen", "İzin verilen").forEachIndexed { i, t -> Chip(t, only == i) { only = i } }
            }
        }
        if (list.isEmpty()) item { Text("Kayıt yok. Koruma açıkken sorgular burada görünür.", color = Dim, modifier = Modifier.padding(8.dp)) }
        items(list.take(300)) { e ->
            Row(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp), elevation = 4.dp).clickable { sel = e }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (e.blocked) Red else Green))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.domain, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (e.blocked) "Engellendi" else "İzin verildi", color = Dim, fontSize = 12.sp)
                }
                Text(tf.format(Date(e.time)), color = Dim, fontSize = 12.sp)
            }
        }
    }
    sel?.let { e ->
        AlertDialog(
            onDismissRequest = { sel = null },
            title = { Text(e.domain) },
            text = { Text(if (e.blocked) "Bu alan adı engellendi. İzin verirsen beyaz listeye eklenir." else "Bu alan adına izin verildi. Engellersen kara listeye eklenir.") },
            confirmButton = {
                TextButton({
                    if (e.blocked) Store.allow(ctx, e.domain) else Store.deny(ctx, e.domain)
                    onChange()
                    toast(if (e.blocked) "Beyaz listeye eklendi" else "Kara listeye eklendi")
                    sel = null
                }) { Text(if (e.blocked) "İzin ver" else "Engelle") }
            },
            dismissButton = { TextButton({ sel = null }) { Text("Kapat") } },
        )
    }
}

@Composable
private fun DomainPanel(title: String, list: List<String>, add: (String) -> Unit, remove: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Panel(title) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Field(text, { text = it }, "ornek.com") }
            Spacer(Modifier.width(8.dp))
            GlassButton("Ekle") {
                val d = text.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').trimEnd('.')
                if ('.' in d) { add(d); text = "" }
            }
        }
        if (list.isEmpty()) Text("Boş", color = Dim, fontSize = 13.sp)
        list.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton({ remove(d) }) { Text("Kaldır", color = Red) }
            }
        }
    }
}

@Composable
private fun ListsScreen(ui: Ui, ver: Int, onChange: () -> Unit, toast: (String) -> Unit) {
    val ctx = LocalContext.current
    val enabled = remember(ver) { Store.enabled(ctx) }
    val custom = remember(ver) { Store.custom(ctx) }
    val deny = remember(ver) { Filter.deny.sorted() }
    val allow = remember(ver) { Filter.allow.sorted() }
    var url by remember { mutableStateOf("") }
    val df = remember { SimpleDateFormat("d MMM yyyy HH:mm", TR) }
    val sources = DEFAULT_SOURCES + custom.sorted().map { Source(try { URL(it).host } catch (_: Exception) { it }, it) }
    Screen("Listeler") {
        item {
            Panel("Engel listeleri") {
                Text(
                    fmt(ui.count.toLong()) + " alan adı • " + if (ui.last == 0L) "henüz indirilmedi" else "güncelleme: " + df.format(Date(ui.last)),
                    color = Color.White, fontSize = 14.sp,
                )
                GlassButton(if (ui.updating) "Güncelleniyor…" else "Listeleri güncelle") { runUpdate(ctx, toast) }
            }
        }
        items(sources) { src ->
            Row(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp), elevation = 4.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(src.name, color = Color.White, fontSize = 15.sp)
                    Text(src.url, color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (src.url in custom) TextButton({ Store.removeCustom(ctx, src.url); onChange() }) { Text("Sil", color = Red) }
                Switch(checked = src.url in enabled, onCheckedChange = { Store.setEnabled(ctx, src.url, it); onChange() })
            }
        }
        item {
            Panel("Liste ekle (hosts ya da alan adı listesi adresi)") {
                Field(url, { url = it }, "https://…")
                GlassButton("Ekle") {
                    val u = url.trim()
                    if (u.startsWith("https://") || u.startsWith("http://")) {
                        Store.addCustom(ctx, u); url = ""; onChange(); toast("Eklendi. Listeleri güncelle.")
                    } else toast("Geçerli bir adres gir")
                }
            }
        }
        item { DomainPanel("Kara liste (her zaman engelle, alt alan adları dahil)", deny, { Store.deny(ctx, it); onChange() }, { Store.remove(ctx, it); onChange() }) }
        item { DomainPanel("Beyaz liste (asla engelleme, alt alan adları dahil)", allow, { Store.allow(ctx, it); onChange() }, { Store.remove(ctx, it); onChange() }) }
    }
}

@Composable
private fun SettingsScreen() {
    val ctx = LocalContext.current
    var up by remember { mutableStateOf(Store.upstream) }
    val crashFile = remember { File(ctx.filesDir, "crash.txt") }
    var crash by remember { mutableStateOf(if (crashFile.exists()) crashFile.readText() else "") }
    val pm = ctx.getSystemService(PowerManager::class.java)!!
    var today by remember { mutableStateOf(Stats.blockedToday(ctx)) }
    var allTime by remember { mutableStateOf(Stats.blockedAll(ctx)) }
    var daily by remember { mutableStateOf(ReklamDaily.enabled(ctx)) }
    var confirmReset by remember { mutableStateOf(false) }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Sayaçlar sıfırlansın mı?") },
        text = { Text("Bugün ve toplam engellenen reklam sayıları sıfırlanır. Koruma ve listeler etkilenmez.") },
        confirmButton = {
            TextButton(onClick = {
                Stats.reset()
                today = 0; allTime = 0L; confirmReset = false
                Toast.makeText(ctx, "Sayaçlar sıfırlandı", Toast.LENGTH_SHORT).show()
            }) { Text("Sıfırla", color = Red) }
        },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Vazgeç") } }
    )
    Screen("Ayarlar") {
        item {
            Panel("Sayaçlar ve bildirim") {
                Text("Bugün $today · toplam ${fmt(allTime)} reklam engellendi.", color = Color.White, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(if (daily) "Günlük özeti kapat" else "Günlük özeti aç") {
                        daily = !daily
                        ReklamDaily.setEnabled(ctx, daily)
                    }
                    GlassButton("Sayaçları sıfırla") { confirmReset = true }
                }
            }
        }
        item {
            Panel("Arka planda kapanmasın") {
                val free = pm.isIgnoringBatteryOptimizations(ctx.packageName)
                Text(
                    (if (free) "Pil kısıtlaması kaldırıldı. " else "") +
                        "Koruma açıkken bildirimde sürekli durur, telefon açılınca ve uygulama güncellenince kendiliğinden başlar. Xiaomi'nin kapatmaması için uygulama bilgisinde “Otomatik başlatma”yı aç ve Pil tasarrufu'nu “Kısıtlama yok” yap. Son uygulamalar ekranında uygulamayı aşağı çekip kilitlemek de işe yarar.",
                    color = Color.White, fontSize = 14.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!free) GlassButton("Pil kısıtlamasını kaldır") {
                        try {
                            ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)))
                        } catch (_: Exception) { openSettings(ctx, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
                    }
                    GlassButton("Uygulama bilgisi") {
                        try {
                            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                        } catch (_: Exception) {}
                    }
                }
            }
        }
        if (crash.isNotEmpty()) item {
            Panel("Son çökme kaydı") {
                Text(crash.take(1500), color = Red, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("Kopyala") {
                        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("hata", crash))
                        Toast.makeText(ctx, "Kopyalandı, bana yapıştır", Toast.LENGTH_SHORT).show()
                    }
                    GlassButton("Sil") { crashFile.delete(); crash = "" }
                }
            }
        }
        item {
            Panel("Üst DNS sunucusu") {
                UPSTREAMS.forEach { (name, ip) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Store.setUpstream(ctx, ip); up = ip },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = up == ip, onClick = { Store.setUpstream(ctx, ip); up = ip })
                        Text(name, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(ip, color = Dim, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
                    }
                }
            }
        }
        item {
            Panel("Her zaman açık") {
                Text("Telefon yeniden başlayınca korumanın kendiliğinden açılması için VPN ayarlarında Reklam Engel'in yanındaki dişliye dokunup “Her zaman açık VPN”i aç.", color = Color.White, fontSize = 14.sp)
                GlassButton("VPN ayarlarını aç") { openSettings(ctx, Settings.ACTION_VPN_SETTINGS) }
            }
        }
        item {
            Panel("Özel DNS ve tarayıcı") {
                Text("Android'in “Özel DNS” ayarı açıksa sorgular bu uygulamayı atlar; “Kapalı” yap (Xiaomi'de: Bağlantı ve paylaşım › Özel DNS). Chrome'da Ayarlar › Gizlilik ve güvenlik › “Güvenli DNS kullan”ı da kapat.", color = Color.White, fontSize = 14.sp)
                GlassButton("Ağ ayarlarını aç") { openSettings(ctx, Settings.ACTION_WIRELESS_SETTINGS) }
            }
        }
        item {
            Panel("Nasıl çalışır") {
                Text("Pi-hole gibi DNS düzeyinde çalışır. Telefonda yerel bir VPN açılır ama yalnızca DNS sorguları ondan geçer; internet trafiğin başka bir sunucuya gitmez. Listedeki alan adlarına 0.0.0.0 döner, diğerleri seçtiğin DNS sunucusuna iletilir. Reklamı içerikle aynı alan adından gelen uygulamalarda (YouTube gibi) işe yaramaz. Başka bir VPN açılırsa bu kapanır.", color = Dim, fontSize = 13.sp)
            }
        }
    }
}
