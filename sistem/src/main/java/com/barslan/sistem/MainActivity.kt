package com.barslan.sistem

import android.app.ActivityManager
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
import android.util.DisplayMetrics
import android.view.Display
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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

fun gb(b: Long) = String.format(Locale("tr"), "%.1f GB", b / 1_000_000_000.0)

fun uptime(): String {
    val s = SystemClock.elapsedRealtime() / 1000
    val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
    return (if (d > 0) "$d gün " else "") + "$h sa $m dk"
}

@Composable
private fun Screen(dark: Boolean) {
    val c = LocalContext.current
    val p = remember(dark) { Pal(dark) }
    var b by remember { mutableStateOf(readBattery(c)) }
    var ram by remember { mutableStateOf(ActivityManager.MemoryInfo()) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            b = readBattery(c)
            val mi = ActivityManager.MemoryInfo(); c.getSystemService(ActivityManager::class.java)?.getMemoryInfo(mi); ram = mi
            tick++
            delay(2000)
        }
    }
    val stat = remember(tick / 15) { StatFs(Environment.getDataDirectory().path) }
    val total = stat.totalBytes; val free = stat.availableBytes

    LazyColumn(Modifier.fillMaxSize().background(p.bg), contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Sistem Bilgisi", color = p.ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text("${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}", color = p.muted, fontSize = 15.sp)
            }
        }
        // Halkalar
        item {
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.card).padding(vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                val bc = when { b.level <= 15 -> Color(0xFFFF453A); b.level <= 30 -> Color(0xFFFF9F0A); else -> Color(0xFF30D158) }
                Ring("Pil", b.level / 100f, "%${b.level}", bc, p)
                Ring("Depolama", (total - free).toFloat() / total, "%${((total - free) * 100 / total)}", Color(0xFF0A84FF), p)
                Ring("RAM", if (ram.totalMem > 0) (ram.totalMem - ram.availMem).toFloat() / ram.totalMem else 0f,
                    "%${if (ram.totalMem > 0) (ram.totalMem - ram.availMem) * 100 / ram.totalMem else 0}", Color(0xFFBF5AF2), p)
            }
        }
        item { Head("Pil", p) }
        item {
            Card(p) {
                val charging = b.status == BatteryManager.BATTERY_STATUS_CHARGING
                Row2("Durum", when (b.status) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> "Şarj oluyor" + when (b.plugged) {
                        BatteryManager.BATTERY_PLUGGED_AC -> " (adaptör)"; BatteryManager.BATTERY_PLUGGED_USB -> " (USB)"
                        BatteryManager.BATTERY_PLUGGED_WIRELESS -> " (kablosuz)"; else -> "" }
                    BatteryManager.BATTERY_STATUS_FULL -> "Dolu"
                    BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Şarjda değil"
                    else -> "Bilinmiyor"
                }, p)
                b.currentMa?.let { ma ->
                    val w = abs(ma) * b.voltageMv / 1_000_000f
                    Row2(if (charging) "Şarj hızı" else "Tüketim", "${abs(ma)} mA · ${String.format(Locale("tr"), "%.1f", w)} W", p)
                }
                Row2("Sağlık", when (b.health) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> "İyi"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Aşırı ısınmış"
                    BatteryManager.BATTERY_HEALTH_DEAD -> "Ölü"; BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Aşırı voltaj"
                    BatteryManager.BATTERY_HEALTH_COLD -> "Soğuk"; else -> "Bilinmiyor"
                }, p)
                Row2("Sıcaklık", "${String.format(Locale("tr"), "%.1f", b.tempC)} °C", p, warn = b.tempC >= 42f)
                Row2("Voltaj", "${String.format(Locale("tr"), "%.2f", b.voltageMv / 1000f)} V", p)
                b.chargeMah?.let { Row2("Kalan kapasite", "$it mAh", p) }
                b.designMah?.let { Row2("Tahmini tam kapasite", "$it mAh", p) }
                b.cycles?.let { Row2("Şarj döngüsü", "$it", p) }
                Row2("Teknoloji", b.tech, p, last = true)
            }
        }
        item { Head("Depolama ve bellek", p) }
        item {
            Card(p) {
                Row2("Depolama", "${gb(total - free)} / ${gb(total)}", p)
                Row2("Boş alan", gb(free), p)
                Row2("RAM", "${gb(ram.totalMem - ram.availMem)} / ${gb(ram.totalMem)}", p)
                Row2("Boş RAM", gb(ram.availMem) + if (ram.lowMemory) " · düşük!" else "", p, last = true)
            }
        }
        item { Head("Cihaz", p) }
        item {
            val dm = c.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            val met = c.resources.displayMetrics
            val hz = dm?.refreshRate?.let { Math.round(it) }
            Card(p) {
                Row2("Model", "${Build.MODEL} (${Build.DEVICE})", p)
                Row2("Marka", Build.BRAND.replaceFirstChar { it.uppercase() }, p)
                Row2("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", p)
                Row2("Güvenlik yaması", Build.VERSION.SECURITY_PATCH, p)
                Row2("İşlemci", if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE, p)
                Row2("Çekirdek", "${Runtime.getRuntime().availableProcessors()} · ${Build.SUPPORTED_ABIS.firstOrNull() ?: ""}", p)
                Row2("Ekran", "${met.widthPixels}×${met.heightPixels} · ${met.densityDpi} dpi" + (hz?.let { " · $it Hz" } ?: ""), p)
                Row2("Yazılım", Build.DISPLAY, p)
                Row2("Açık kalma süresi", uptime(), p, last = true)
            }
        }
        item { Head("Ağ", p) }
        item {
            val cm = c.getSystemService(ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            Card(p) {
                Row2("Bağlantı", when {
                    caps == null -> "Yok"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil veri"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "Diğer"
                }, p)
                caps?.let {
                    Row2("İndirme kapasitesi", "${it.linkDownstreamBandwidthKbps / 1000} Mbps", p)
                    Row2("Yükleme kapasitesi", "${it.linkUpstreamBandwidthKbps / 1000} Mbps", p)
                }
                Row2("Ölçülü bağlantı", if (cm?.isActiveNetworkMetered == true) "Evet" else "Hayır", p, last = true)
            }
        }
        item {
            Text("Pil kapasitesi ve döngü sayısını bazı telefonlar paylaşmaz; o zaman tahmini değer gösterilir.",
                color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(20.dp))
        }
    }
}

@Composable
private fun Ring(label: String, frac: Float, value: String, color: Color, p: Pal) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
        Text(label, color = p.muted, fontSize = 13.sp)
    }
}

@Composable
private fun Head(t: String, p: Pal) =
    Text(t.uppercase(Locale("tr")), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 6.dp))

@Composable
private fun Card(p: Pal, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card), content = content)

@Composable
private fun Row2(k: String, v: String, p: Pal, last: Boolean = false, warn: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(k, color = p.ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(v, color = if (warn) Color(0xFFFF453A) else p.muted, fontSize = 16.sp, style = tnum)
    }
    if (!last) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(p.line))
}

@Suppress("unused")
private fun unusedMetrics() = DisplayMetrics()
