package com.barslan.sistem

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.view.Display
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { refreshSysWidgets(this) }
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) { Screen(dark) }
        }
    }
}

private class Pal(dark: Boolean) {
    val bg = if (dark) Color.Black else Color(0xFFF2F2F7)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val ink = if (dark) Color.White else Color.Black
    val muted = Color(0xFF8E8E93)
    val line = if (dark) Color(0xFF38383A) else Color(0xFFE5E5EA)
    val track = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
}

private val tnum = TextStyle(fontFeatureSettings = "tnum")

data class Batt(
    val level: Int, val status: Int, val plugged: Int, val health: Int, val tempC: Float, val voltageMv: Int,
    val tech: String, val currentMa: Int?, val chargeMah: Int?, val designMah: Int?, val cycles: Int?
)

fun readBattery(c: Context): Batt {
    val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val bm = c.getSystemService(BatteryManager::class.java)
    val level = i?.let { x -> val l = x.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val s = x.getIntExtra(BatteryManager.EXTRA_SCALE, 100); if (l >= 0) l * 100 / s else -1 } ?: -1
    // Akım: cihazlar µA ya da mA verebilir; büyükse µA kabul et
    val raw = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)?.takeIf { it != Int.MIN_VALUE && it != 0 }
    val ma = raw?.let { if (abs(it) > 20000) it / 1000 else it }
    val cc = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 }?.let { if (it > 100000) it / 1000 else it }
    val design = readInt("/sys/class/power_supply/battery/charge_full_design")?.let { if (it > 100000) it / 1000 else it }
        ?: if (cc != null && level > 5) cc * 100 / level else null
    val cycles = if (Build.VERSION.SDK_INT >= 34) i?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
    else readInt("/sys/class/power_supply/battery/cycle_count")
    return Batt(
        level, i?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0, i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0,
        i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0, (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
        i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0, i?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "—",
        ma, cc, design, cycles
    )
}

private fun readInt(path: String): Int? = runCatching { File(path).readText().trim().toInt() }.getOrNull()?.takeIf { it > 0 }

private const val BATT_LOG = "battlog"

/** Günde bir nokta: tahmini tam kapasite (mAh). Yalnızca pil %50 üstündeyken kaydedilir; en fazla 120 gün tutulur. */
fun logBatteryHealth(c: Context, b: Batt) {
    val full = b.designMah ?: return
    if (b.level < 50) return
    val day = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
    val prefs = c.getSharedPreferences(BATT_LOG, Context.MODE_PRIVATE)
    val list = prefs.getString("log", "").orEmpty().split(';').filter { it.isNotBlank() }.toMutableList()
    val entry = "$day,$full"
    if (list.lastOrNull()?.startsWith("$day,") == true) list[list.lastIndex] = entry else list.add(entry)
    if (list.size > 120) list.subList(0, list.size - 120).clear()
    prefs.edit().putString("log", list.joinToString(";")).apply()
}

/** Kaydedilmiş (gün, tahmini tam kapasite mAh) çiftleri. */
fun batteryLog(c: Context): List<Pair<String, Int>> =
    c.getSharedPreferences(BATT_LOG, Context.MODE_PRIVATE).getString("log", "").orEmpty()
        .split(';').mapNotNull { e -> val parts = e.split(','); parts.getOrNull(1)?.toIntOrNull()?.let { parts[0] to it } }

fun gb(b: Long) = String.format(Locale("tr"), "%.1f GB", b / 1_000_000_000.0)

fun mb(b: Long) = "${b / 1_000_000} MB"

fun uptime(): String {
    val s = SystemClock.elapsedRealtime() / 1000
    val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
    return (if (d > 0) "$d gün " else "") + "$h sa $m dk"
}

private fun copyValue(c: Context, label: String, value: String) {
    c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(c, "$label kopyalandı", Toast.LENGTH_SHORT).show()
}

@Composable
private fun Screen(dark: Boolean) {
    val c = LocalContext.current
    val p = remember(dark) { Pal(dark) }
    var b by remember { mutableStateOf(readBattery(c)) }
    var ram by remember { mutableStateOf(ActivityManager.MemoryInfo()) }
    var tick by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf("") }
    val closed = remember { mutableStateListOf<String>() }
    fun isOpen(key: String) = key !in closed
    fun toggle(key: String) { if (key in closed) closed.remove(key) else closed.add(key) }

    LaunchedEffect(b.level) { logBatteryHealth(c, b) }
    val log = remember(tick / 60) { batteryLog(c) }
    LaunchedEffect(Unit) {
        while (true) {
            b = readBattery(c)
            val mi = ActivityManager.MemoryInfo(); c.getSystemService(ActivityManager::class.java)?.getMemoryInfo(mi); ram = mi
            now = java.text.SimpleDateFormat("HH:mm:ss", Locale("tr")).format(java.util.Date())
            tick++
            delay(2000)
        }
    }
    val stat = remember(tick / 15) { StatFs(Environment.getDataDirectory().path) }
    val total = stat.totalBytes; val free = stat.availableBytes
    val ramUsed = ram.totalMem - ram.availMem

    val met = c.resources.displayMetrics
    val hz = c.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.let { Math.round(it) }
    val cm = c.getSystemService(ConnectivityManager::class.java)
    val caps = cm?.getNetworkCapabilities(cm.activeNetwork)

    val durum = when (b.status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "Şarj oluyor" + when (b.plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> " (adaptör)"; BatteryManager.BATTERY_PLUGGED_USB -> " (USB)"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> " (kablosuz)"; else -> "" }
        BatteryManager.BATTERY_STATUS_FULL -> "Dolu"
        BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Şarjda değil"
        else -> "Bilinmiyor"
    }
    val saglik = when (b.health) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "İyi"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Aşırı ısınmış"
        BatteryManager.BATTERY_HEALTH_DEAD -> "Ölü"; BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Aşırı voltaj"
        BatteryManager.BATTERY_HEALTH_COLD -> "Soğuk"; else -> "Bilinmiyor"
    }
    val sarjda = b.status == BatteryManager.BATTERY_STATUS_CHARGING

    LazyColumn(
        Modifier.fillMaxSize().background(p.bg),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Sistem Bilgisi", color = p.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp))
        }
        item { Hero(p) }
        item { LiveCard(b, ram, total, free, now, p) }
        item {
            Panel("İşletim sistemi", "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
                Icons.Rounded.Settings, Color(0xFF0A84FF), p, isOpen("os"), { toggle("os") }) {
                InfoRow("Android sürümü", Build.VERSION.RELEASE, p)
                InfoRow("API seviyesi", "${Build.VERSION.SDK_INT}", p)
                InfoRow("Güvenlik yaması", Build.VERSION.SECURITY_PATCH, p)
                InfoRow("Yapı kimliği", Build.ID, p)
                InfoRow("Yapı görüntüsü", Build.DISPLAY, p)
                InfoRow("Yapı türü ve etiketler", "${Build.TYPE} / ${Build.TAGS}", p)
                InfoRow("Yapı parmak izi", Build.FINGERPRINT, p)
                InfoRow("Çalışma zamanı", "ART ${System.getProperty("java.vm.version") ?: "—"}", p, last = true)
            }
        }
        item {
            Panel("Cihaz", "${Build.BRAND.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
                Icons.Rounded.PhoneAndroid, Color(0xFFBF5AF2), p, isOpen("cihaz"), { toggle("cihaz") }) {
                InfoRow("Marka", Build.BRAND.replaceFirstChar { it.uppercase() }, p)
                InfoRow("Model", Build.MODEL, p)
                InfoRow("Cihaz kodu", Build.DEVICE, p)
                InfoRow("Ürün adı", Build.PRODUCT, p)
                InfoRow("Donanım", Build.HARDWARE, p)
                InfoRow("Açık kalma süresi", uptime(), p, last = true)
            }
        }
        item {
            Panel("İşlemci ve ekran", "${Runtime.getRuntime().availableProcessors()} çekirdek · ${met.widthPixels}×${met.heightPixels}",
                Icons.Rounded.Memory, Color(0xFFFF9F0A), p, isOpen("islemci"), { toggle("islemci") }) {
                InfoRow("İşlemci", if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE, p)
                InfoRow("Çekirdek sayısı", "${Runtime.getRuntime().availableProcessors()}", p)
                InfoRow("Mimari", Build.SUPPORTED_ABIS.firstOrNull() ?: "—", p)
                InfoRow("Ekran çözünürlüğü", "${met.widthPixels}×${met.heightPixels}", p)
                InfoRow("Yoğunluk", "${met.densityDpi} dpi", p)
                InfoRow("Yenileme hızı", hz?.let { "$it Hz" } ?: "—", p, last = true)
            }
        }
        item {
            Panel("Bellek ve depolama", "${gb(ramUsed)} / ${gb(ram.totalMem)} bellek · ${gb(total - free)} / ${gb(total)} depolama",
                Icons.Rounded.Storage, Color(0xFF0A84FF), p, isOpen("bellek"), { toggle("bellek") }) {
                InfoRow("Toplam RAM", gb(ram.totalMem), p)
                InfoRow("Kullanılan RAM", gb(ramUsed), p)
                InfoRow("Boş RAM", gb(ram.availMem) + if (ram.lowMemory) " · düşük" else "", p, warn = ram.lowMemory)
                InfoRow("Düşük bellek eşiği", mb(ram.threshold), p)
                InfoRow("Toplam depolama", gb(total), p)
                InfoRow("Kullanılan depolama", gb(total - free), p)
                InfoRow("Boş depolama", gb(free), p, last = true)
            }
        }
        item {
            Panel("Pil", "%${b.level} · $durum", Icons.Rounded.BatteryChargingFull, Color(0xFF30D158), p, isOpen("pil"), { toggle("pil") }) {
                InfoRow("Durum", durum, p)
                b.currentMa?.let { ma ->
                    val w = abs(ma) * b.voltageMv / 1_000_000f
                    InfoRow(if (sarjda) "Şarj hızı" else "Tüketim", "${abs(ma)} mA · ${String.format(Locale("tr"), "%.1f", w)} W", p)
                }
                InfoRow("Sağlık", saglik, p)
                InfoRow("Sıcaklık", "${String.format(Locale("tr"), "%.1f", b.tempC)} °C", p, warn = b.tempC >= 42f)
                InfoRow("Voltaj", "${String.format(Locale("tr"), "%.2f", b.voltageMv / 1000f)} V", p)
                b.chargeMah?.let { InfoRow("Kalan kapasite", "$it mAh", p) }
                b.designMah?.let { InfoRow("Tahmini tam kapasite", "$it mAh", p) }
                b.cycles?.let { InfoRow("Şarj döngüsü", "$it", p) }
                InfoRow("Teknoloji", b.tech, p, last = true)
                BatteryTrend(log, p)
            }
        }
        item {
            Panel("Ağ", when {
                caps == null -> "Bağlantı yok"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil veri"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Diğer"
            }, Icons.Rounded.Wifi, Color(0xFF64D2FF), p, isOpen("ag"), { toggle("ag") }) {
                InfoRow("Bağlantı", when {
                    caps == null -> "Yok"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil veri"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "Diğer"
                }, p)
                caps?.let {
                    InfoRow("İndirme kapasitesi", "${it.linkDownstreamBandwidthKbps / 1000} Mbps", p)
                    InfoRow("Yükleme kapasitesi", "${it.linkUpstreamBandwidthKbps / 1000} Mbps", p)
                }
                InfoRow("Ölçülü bağlantı", if (cm?.isActiveNetworkMetered == true) "Evet" else "Hayır", p, last = true)
            }
        }
        item {
            Text("Pil kapasitesi ve döngü sayısını bazı telefonlar paylaşmaz; o zaman tahmini değer gösterilir. Değerlerin yanındaki simgeye dokunarak kopyalayabilirsin.",
                color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        }
    }
}

/** Üst kart: cihaz adı, Android sürümü ve güvenlik yaması. */
@Composable
private fun Hero(p: Pal) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0B4AA8), Color(0xFF0A84FF)))).padding(20.dp)
    ) {
        Text(Build.MANUFACTURER.uppercase(Locale("tr")), color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
        Text(Build.MODEL, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text("${Build.PRODUCT} · ${Build.DEVICE}", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, style = tnum)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroChip("Android", "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}", Modifier.weight(1f))
            HeroChip("Güvenlik yaması", Build.VERSION.SECURITY_PATCH, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroChip(title: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.25f)).padding(12.dp)) {
        Text(title, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = tnum)
    }
}

/** Anlık durum: bellek, depolama ve pil halkaları. */
@Composable
private fun LiveCard(b: Batt, ram: ActivityManager.MemoryInfo, total: Long, free: Long, now: String, p: Pal) {
    val ramFrac = if (ram.totalMem > 0) (ram.totalMem - ram.availMem).toFloat() / ram.totalMem else 0f
    val diskFrac = if (total > 0) (total - free).toFloat() / total else 0f
    val bc = when { b.level <= 15 -> Color(0xFFFF453A); b.level <= 30 -> Color(0xFFFF9F0A); else -> Color(0xFF30D158) }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(20.dp)) {
        Text("Anlık durum", color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text("Güncellendi $now", color = p.muted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Ring("Bellek", ramFrac, "%${(ramFrac * 100).toInt()}",
                "${gb(ram.totalMem - ram.availMem)} / ${gb(ram.totalMem)}", Color(0xFFBF5AF2), p)
            Ring("Depolama", diskFrac, "%${(diskFrac * 100).toInt()}",
                "${gb(total - free)} / ${gb(total)}", Color(0xFF0A84FF), p)
            Ring("Pil", b.level / 100f, "%${b.level}", b.chargeMah?.let { "$it mAh" } ?: "", bc, p)
        }
    }
}

@Composable
private fun Ring(label: String, frac: Float, value: String, sub: String, color: Color, p: Pal) {
    Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 10.dp.toPx()
                val tl = Offset(sw / 2, sw / 2); val sz = Size(size.width - sw, size.height - sw)
                drawArc(p.track, 0f, 360f, false, tl, sz, style = Stroke(sw))
                drawArc(color, -90f, 360f * frac.coerceIn(0f, 1f), false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
            }
            Text(value, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, style = tnum)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(sub, color = p.muted, fontSize = 11.sp, textAlign = TextAlign.Center, style = tnum)
    }
}

/** Daraltılabilir bölüm: ikonlu başlık, altında satırlar. */
@Composable
private fun Panel(
    title: String, subtitle: String, icon: ImageVector, tint: Color, p: Pal,
    open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(tint), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = p.muted, fontSize = 13.sp, maxLines = 1)
            }
            Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = p.muted)
        }
        if (open) content()
    }
}

/** Tek satır: etiket, değer ve değeri kopyalayan düğme. */
@Composable
private fun InfoRow(label: String, value: String, p: Pal, warn: Boolean = false, last: Boolean = false) {
    val c = LocalContext.current
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = p.muted, fontSize = 13.sp)
                Text(value, color = if (warn) Color(0xFFFF9F0A) else p.ink, fontSize = 15.sp, style = tnum)
            }
            IconButton(onClick = { copyValue(c, label, value) }) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "$label kopyala", tint = p.muted, modifier = Modifier.size(20.dp))
            }
        }
        if (!last) HorizontalDivider(color = p.line, modifier = Modifier.padding(start = 16.dp))
    }
}

/** Pil sağlığı eğrisi: tahmini tam kapasitenin zaman içindeki değişimi (ilk kayda göre yüzde). */
@Composable
private fun BatteryTrend(log: List<Pair<String, Int>>, p: Pal) {
    if (log.size < 2) {
        Text("Pil sağlığı grafiği, pil %50 üstündeyken her gün kaydedilir. Birkaç gün sonra burada eğilim görünür.",
            color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        return
    }
    val vals = log.map { it.second.toFloat() }
    val lo = vals.minOrNull() ?: 0f
    val hi = vals.maxOrNull() ?: 0f
    val span = (hi - lo).coerceAtLeast(1f)
    val pct = log.last().second * 100 / log.first().second
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tahmini kapasite, başlangıca göre", Modifier.weight(1f), color = p.muted, fontSize = 13.sp)
            Text("%$pct", color = p.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        Canvas(Modifier.fillMaxWidth().height(90.dp).padding(top = 8.dp)) {
            val stepX = size.width / (vals.size - 1)
            val path = Path()
            vals.forEachIndexed { i, v ->
                val x = i * stepX
                val y = size.height - (v - lo) / span * size.height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Color(0xFF30D158), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        Row {
            Text(log.first().first, Modifier.weight(1f), color = p.muted, fontSize = 12.sp)
            Text(log.last().first, color = p.muted, fontSize = 12.sp)
        }
    }
}
