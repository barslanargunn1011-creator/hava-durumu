package com.barslan.sistem

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

internal class Pal(dark: Boolean) {
    val bg = if (dark) Color.Black else Color(0xFFF2F2F7)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val ink = if (dark) Color.White else Color.Black
    val muted = Color(0xFF8E8E93)
    val line = if (dark) Color(0xFF38383A) else Color(0xFFE5E5EA)
    val track = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
}

internal val tnum = TextStyle(fontFeatureSettings = "tnum")
private val ACCENT = Color(0xFF0A84FF)
/** Sekme kimliği → ad; şeritte bu sırayla görünür. */
private val TABS = listOf(0 to "Canlı", 1 to "Donanım", 2 to "Sistem", 3 to "Pil ve depolama", 4 to "Ağ", 10 to "Kamera ve ses", 11 to "Medya",
    12 to "Güvenlik", 5 to "Sensörler", 6 to "Uygulamalar", 7 to "Erişim", 8 to "Hız testi", 9 to "Rapor")

data class Batt(
    val level: Int, val status: Int, val plugged: Int, val health: Int, val tempC: Float, val voltageMv: Int,
    val tech: String, val currentMa: Int?, val chargeMah: Int?, val designMah: Int?, val cycles: Int?
)

data class AppRow(val name: String, val version: String, val perms: Int)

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

// ---- Erişim: pasif kontroller (cihaza komut gönderilmez) ----

private val SU_PATHS = listOf(
    "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
    "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su", "/data/local/su"
)

private fun suFiles(): List<String> = SU_PATHS.filter { File(it).exists() }

private fun packageInstalled(c: Context, pkg: String): Boolean =
    runCatching { c.packageManager.getPackageInfo(pkg, 0) }.isSuccess

private fun globalOn(c: Context, key: String): Boolean =
    runCatching { AndroidSettings.Global.getInt(c.contentResolver, key, 0) == 1 }.getOrDefault(false)

// ---- Sensörler, ağ arayüzleri, uygulamalar ----

private fun sensorRows(c: Context): List<Pair<String, String>> {
    val sm = c.getSystemService(SensorManager::class.java) ?: return emptyList()
    return sm.getSensorList(Sensor.TYPE_ALL)
        .distinctBy { it.name }
        .sortedBy { it.stringType }
        .map { it.name to "${it.vendor} · ${it.stringType.substringAfterLast('.')}" }
}

private fun ifaceRows(): List<Pair<String, String>> = runCatching {
    java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())
        .filter { it.isUp }
        .flatMap { ni -> java.util.Collections.list(ni.inetAddresses).map { ni.name to (it.hostAddress ?: "—") } }
}.getOrDefault(emptyList())

/** IP adresini rapora yazarken kısaltır: 192.168.1.23 → 192.168.1.x */
private fun maskIp(ip: String) = when {
    ip.contains(':') -> ip.substringBefore(':') + ":••••"
    ip.count { it == '.' } == 3 -> ip.substringBeforeLast('.') + ".x"
    else -> ip
}

private fun loadUserApps(c: Context): List<AppRow> {
    val pm = c.packageManager
    return runCatching {
        pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) return@mapNotNull null
            AppRow(ai.loadLabel(pm).toString(), pi.versionName ?: "—", pi.requestedPermissions?.size ?: 0)
        }.sortedBy { it.name.lowercase(Locale("tr")) }.take(150)
    }.getOrDefault(emptyList())
}

// ---- Hız testi (yalnızca kullanıcı başlattığında; yaklaşık 12 MB) ----

private suspend fun measureDown(): Double? = withContext(Dispatchers.IO) {
    runCatching {
        val conn = java.net.URL("https://speed.cloudflare.com/__down?bytes=8000000").openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 8000; conn.readTimeout = 15000
        val start = System.nanoTime()
        var total = 0L
        conn.inputStream.use { ins ->
            val buf = ByteArray(65536)
            while (true) { val n = ins.read(buf); if (n < 0) break; total += n }
        }
        total * 8.0 / ((System.nanoTime() - start) / 1e9) / 1e6
    }.getOrNull()
}

private suspend fun measureUp(): Double? = withContext(Dispatchers.IO) {
    runCatching {
        val conn = java.net.URL("https://speed.cloudflare.com/__up").openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"; conn.doOutput = true
        conn.connectTimeout = 8000; conn.readTimeout = 20000
        val data = ByteArray(4_000_000)
        conn.setFixedLengthStreamingMode(data.size)
        val start = System.nanoTime()
        conn.outputStream.use { it.write(data) }
        conn.responseCode
        data.size * 8.0 / ((System.nanoTime() - start) / 1e9) / 1e6
    }.getOrNull()
}

// ---- PDF raporu ----

private fun buildReport(
    c: Context, b: Batt, ram: ActivityManager.MemoryInfo, total: Long, free: Long,
    su: List<String>, shizuku: Boolean, ifaces: List<Pair<String, String>>, sensorCount: Int, ek: List<Pair<String, Rows>>
): List<String> {
    val now = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr")).format(java.util.Date())
    return listOf(
        "Sistem Bilgisi raporu",
        "Oluşturulma: $now",
        "",
        "CİHAZ",
        "Marka ve model: ${Build.MANUFACTURER} ${Build.MODEL}",
        "Cihaz kodu: ${Build.DEVICE}",
        "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "Güvenlik yaması: ${Build.VERSION.SECURITY_PATCH}",
        "Yapı: ${Build.DISPLAY}",
        "Açık kalma süresi: ${uptime()}",
        "",
        "PİL",
        "Seviye: %${b.level}",
        "Sağlık: ${b.health}",
        "Sıcaklık: ${String.format(Locale("tr"), "%.1f", b.tempC)} °C",
        "Voltaj: ${b.voltageMv} mV",
        "Teknoloji: ${b.tech}",
        "Tahmini tam kapasite: ${b.designMah?.let { "$it mAh" } ?: "bilinmiyor"}",
        "Şarj döngüsü: ${b.cycles?.toString() ?: "bilinmiyor"}",
        "",
        "BELLEK VE DEPOLAMA",
        "Toplam RAM: ${gb(ram.totalMem)}",
        "Boş RAM: ${gb(ram.availMem)}",
        "Depolama: ${gb(total - free)} / ${gb(total)}",
        "",
        "ERİŞİM",
        "Root (su dosyaları): ${if (su.isEmpty()) "bulunamadı" else "bulundu"}",
        "Shizuku: ${if (shizuku) "kurulu" else "kurulu değil"}",
        "",
        "AĞ ARAYÜZLERİ",
    ) + ifaces.map { "${it.first}: ${maskIp(it.second)}" } + listOf(
        "",
        "SENSÖRLER: $sensorCount"
    ) + ek.filter { it.second.isNotEmpty() }.flatMap { (baslik, rows) -> listOf("", baslik) + rows.map { "${it.first}: ${it.second}" } }
}

private fun savePdf(c: Context, uri: Uri, lines: List<String>) {
    val doc = PdfDocument()
    val body = Paint().apply { textSize = 12f; isAntiAlias = true }
    val head = Paint(body).apply { textSize = 16f; isFakeBoldText = true }
    val wrapped = lines.flatMap { if (it.isEmpty()) listOf("") else it.chunked(95) }
    wrapped.chunked(46).forEachIndexed { idx, page ->
        val pg = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, idx + 1).create())
        var y = 56f
        page.forEach { line ->
            val isHead = line.isNotEmpty() && line.all { ch -> ch.isUpperCase() || !ch.isLetter() }
            pg.canvas.drawText(line, 40f, y, if (isHead) head else body)
            y += 17f
        }
        doc.finishPage(pg)
    }
    val ok = runCatching { c.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) } }.isSuccess
    doc.close()
    Toast.makeText(c, if (ok) "Rapor kaydedildi" else "Rapor kaydedilemedi", Toast.LENGTH_SHORT).show()
}

@Composable
private fun Screen(dark: Boolean) {
    val c = LocalContext.current
    val p = remember(dark) { Pal(dark) }
    val scope = rememberCoroutineScope()
    var b by remember { mutableStateOf(readBattery(c)) }
    var ram by remember { mutableStateOf(ActivityManager.MemoryInfo()) }
    var cores by remember { mutableStateOf(emptyList<Core>()) }
    var thermal by remember { mutableIntStateOf(-1) }
    val cpuLog = remember { mutableStateListOf<Float>() }
    val netLog = remember { mutableStateListOf<Net>() }
    var tick by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    val closed = remember { mutableStateListOf<String>() }
    fun isOpen(key: String) = key !in closed
    fun toggle(key: String) { if (key in closed) closed.remove(key) else closed.add(key) }

    var apps by remember { mutableStateOf<List<AppRow>?>(null) }
    var dl by remember { mutableStateOf<Double?>(null) }
    var ul by remember { mutableStateOf<Double?>(null) }
    var testing by remember { mutableStateOf(false) }

    LaunchedEffect(b.level) { logBatteryHealth(c, b) }
    val log = remember(tick / 120) { batteryLog(c) }
    LaunchedEffect(Unit) {
        val meter = NetMeter()
        val am = c.getSystemService(ActivityManager::class.java)
        while (true) {
            // Uygulama arka plandayken ölçüm yapılmaz
            if ((c as? ComponentActivity)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) != false) {
                val k = withContext(Dispatchers.IO) { readCores() }
                cores = k
                k.filter { it.cur > 0 && it.max > 0 }.takeIf { it.isNotEmpty() }?.let { l -> cpuLog.add(l.map { it.frac }.average().toFloat()) }
                netLog.add(meter.next())
                if (cpuLog.size > 60) cpuLog.removeAt(0)
                if (netLog.size > 60) netLog.removeAt(0)
                b = readBattery(c)
                val mi = ActivityManager.MemoryInfo(); am?.getMemoryInfo(mi); ram = mi
                thermal = thermalLevel(c)
                tick++
            }
            delay(1000)
        }
    }
    LaunchedEffect(tab) { if (tab == 6 && apps == null) apps = withContext(Dispatchers.IO) { loadUserApps(c) } }

    val stat = remember(tick / 30) { StatFs(Environment.getDataDirectory().path) }
    val total = stat.totalBytes; val free = stat.availableBytes
    val ramUsed = ram.totalMem - ram.availMem

    val ekran = remember { readScreen(c) }
    var gpu by remember { mutableStateOf<Rows>(emptyList()) }
    var kamera by remember { mutableStateOf<Rows>(emptyList()) }
    var kodek by remember { mutableStateOf<Rows>(emptyList()) }
    var guvenlik by remember { mutableStateOf<Rows>(emptyList()) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { gpuRows(c) }.let { gpu = it }
        withContext(Dispatchers.IO) { cameraRows(c) }.let { kamera = it }
        withContext(Dispatchers.IO) { codecRows() }.let { kodek = it }
    }
    LaunchedEffect(tab) { if (tab == 12 || tab == 9) guvenlik = withContext(Dispatchers.IO) { securityRows(c) } }
    val cm = c.getSystemService(ConnectivityManager::class.java)
    val caps = cm?.getNetworkCapabilities(cm.activeNetwork)

    val suFound = remember(tab) { suFiles() }
    val shizukuOk = remember(tab) { packageInstalled(c, "moe.shizuku.privileged.api") }
    val devOn = remember(tab) { globalOn(c, AndroidSettings.Global.DEVELOPMENT_SETTINGS_ENABLED) }
    val adbOn = remember(tab) { globalOn(c, AndroidSettings.Global.ADB_ENABLED) }
    val ifaces = remember(tab) { ifaceRows() }
    val sensors = remember { sensorRows(c) }

    fun rapor() = buildReport(c, b, ram, total, free, suFound, shizukuOk, ifaces, sensors.size, listOf(
        "İŞLEMCİ" to clusterRows(cores), "GRAFİK" to gpu, "EKRAN" to screenRows(c), "KAMERA" to kamera, "SES VE TİTREŞİM" to audioRows(c),
        "MEDYA" to kodek, "GÜVENLİK" to guvenlik, "DİL VE BÖLGE" to localeRows(c)))
    val reportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let { savePdf(c, it, rapor()) }
    }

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
    val agBaslik = when {
        caps == null -> "Bağlantı yok"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil veri"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "Diğer"
    }

    LazyColumn(
        Modifier.fillMaxSize().background(p.bg),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Sistem Bilgisi", color = p.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp))
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TABS.size) { n ->
                    val (i, ad) = TABS[n]
                    val sel = tab == i
                    Text(ad,
                        Modifier.clip(RoundedCornerShape(18.dp)).background(if (sel) ACCENT else p.card)
                            .clickable { tab = i }.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = if (sel) Color.White else p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        when (tab) {
            0 -> {
                item { Hero(p) }
                item { CpuKart(cores, cpuLog.toList(), p) }
                item { RamKart(ramUsed, ram.totalMem, p) }
                item { DepoKart(total - free, total, p) }
                item { PilKart(b, durum, sarjda, p) }
                item { AgKart(agBaslik, netLog.toList(), p) }
                item { tick; IsiKart(thermal, SystemClock.elapsedRealtime(), deepSleepMs(), p) }
            }
            1 -> {
                ekran?.let { e -> item { EkranKart(e, p) } }
                item {
                    Panel("İşlemci", "${Runtime.getRuntime().availableProcessors()} çekirdek",
                        Icons.Rounded.Memory, Color(0xFFFF9F0A), p, isOpen("islemci"), { toggle("islemci") }) {
                        InfoRow("İşlemci", if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE, p)
                        InfoRow("Çekirdek sayısı", "${Runtime.getRuntime().availableProcessors()}", p)
                        clusterRows(cores).forEach { InfoRow(it.first, it.second, p) }
                        InfoRow("Mimari", Build.SUPPORTED_ABIS.firstOrNull() ?: "—", p, last = true)
                    }
                }
                item { RowsPanel("Grafik", gpu.firstOrNull()?.second ?: "Okunuyor…", gpu, Icons.Rounded.Speed, Color(0xFFFF453A), p, isOpen("gpu")) { toggle("gpu") } }
                item { RowsPanel("Ekran özellikleri", ekran?.let { "${it.hz} Hz" } ?: "", screenRows(c), Icons.Rounded.PhoneAndroid, Color(0xFFBF5AF2), p, isOpen("ekran")) { toggle("ekran") } }
                item {
                    Panel("Bellek", "${gb(ramUsed)} / ${gb(ram.totalMem)} kullanımda",
                        Icons.Rounded.Storage, Color(0xFF0A84FF), p, isOpen("bellek"), { toggle("bellek") }) {
                        InfoRow("Toplam RAM", gb(ram.totalMem), p)
                        InfoRow("Kullanılan RAM", gb(ramUsed), p)
                        InfoRow("Boş RAM", gb(ram.availMem), p, warn = ram.lowMemory)
                        InfoRow("Düşük bellek eşiği", mb(ram.threshold), p)
                        InfoRow("Düşük bellek durumu", if (ram.lowMemory) "Evet" else "Hayır", p, last = true)
                    }
                }
            }
            2 -> {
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
                        InfoRow("Çekirdek (kernel)", System.getProperty("os.version") ?: "—", p)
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
                item { RowsPanel("Dil ve bölge", "Dil, saat dilimi, görünüm", localeRows(c), Icons.Rounded.Tune, Color(0xFF30D158), p, isOpen("dil")) { toggle("dil") } }
            }
            3 -> {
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
                    Panel("Depolama", "${gb(total - free)} / ${gb(total)}", Icons.Rounded.Storage, Color(0xFF0A84FF), p, isOpen("depo"), { toggle("depo") }) {
                        InfoRow("Toplam depolama", gb(total), p)
                        InfoRow("Kullanılan depolama", gb(total - free), p)
                        InfoRow("Boş depolama", gb(free), p, last = true)
                    }
                }
            }
            4 -> {
                item {
                    Panel("Ağ", agBaslik, Icons.Rounded.Wifi, Color(0xFF64D2FF), p, isOpen("ag"), { toggle("ag") }) {
                        InfoRow("Bağlantı", agBaslik, p)
                        if (Build.VERSION.SDK_INT >= 29) caps?.let {
                            InfoRow("İndirme kapasitesi", "${it.linkDownstreamBandwidthKbps / 1000} Mbps", p)
                            InfoRow("Yükleme kapasitesi", "${it.linkUpstreamBandwidthKbps / 1000} Mbps", p)
                        }
                        InfoRow("Ölçülü bağlantı", if (cm?.isActiveNetworkMetered == true) "Evet" else "Hayır", p, last = true)
                    }
                }
                item { RowsPanel("SIM ve operatör", "Hücresel bağlantı", simRows(c), Icons.Rounded.PhoneAndroid, Color(0xFF30D158), p, isOpen("sim")) { toggle("sim") } }
                item {
                    Panel("Ağ arayüzleri", "${ifaces.size} adres", Icons.Rounded.Wifi, Color(0xFF64D2FF), p, isOpen("arayuz"), { toggle("arayuz") }) {
                        if (ifaces.isEmpty()) InfoRow("Arayüz", "Bulunamadı", p, last = true)
                        ifaces.forEachIndexed { i, (name, ip) -> InfoRow(name, ip, p, last = i == ifaces.lastIndex) }
                    }
                }
            }
            5 -> {
                item {
                    Panel("Sensörler", "${sensors.size} sensör", Icons.Rounded.Tune, Color(0xFFFF9F0A), p, isOpen("sensor"), { toggle("sensor") }) {
                        if (sensors.isEmpty()) InfoRow("Sensör", "Bulunamadı", p, last = true)
                        sensors.forEachIndexed { i, (name, detail) -> InfoRow(name, detail, p, last = i == sensors.lastIndex) }
                    }
                }
            }
            6 -> {
                item {
                    val list = apps
                    Panel("Kullanıcı uygulamaları", if (list == null) "Yükleniyor…" else "${list.size} uygulama (en fazla 150)",
                        Icons.Rounded.Apps, Color(0xFF5E5CE6), p, isOpen("apps"), { toggle("apps") }) {
                        if (list == null) InfoRow("Durum", "Yükleniyor…", p, last = true)
                        list?.forEachIndexed { i, app ->
                            InfoRow(app.name, "${app.version} · ${app.perms} izin", p, last = i == list.lastIndex)
                        }
                    }
                }
            }
            7 -> {
                item {
                    Panel("Root ve Shizuku", "Pasif kontrol", Icons.Rounded.Security, Color(0xFFFF453A), p, isOpen("root"), { toggle("root") }) {
                        InfoRow("Root (su dosyaları)", if (suFound.isEmpty()) "Bulunamadı" else suFound.first(), p)
                        InfoRow("Shizuku", if (shizukuOk) "Kurulu" else "Kurulu değil", p, last = true)
                    }
                }
                item {
                    Panel("Geliştirici seçenekleri", "Ayarlar durumu", Icons.Rounded.Tune, Color(0xFF8E8E93), p, isOpen("dev"), { toggle("dev") }) {
                        InfoRow("Geliştirici seçenekleri", if (devOn) "Açık" else "Kapalı", p)
                        InfoRow("USB hata ayıklama (ADB)", if (adbOn) "Açık" else "Kapalı", p, last = true)
                    }
                }
            }
            8 -> {
                item {
                    Panel("Hız testi", "İndirme ve yükleme", Icons.Rounded.Speed, ACCENT, p, isOpen("hiz"), { toggle("hiz") }) {
                        Text("Test yalnızca sen başlattığında çalışır, yaklaşık 12 MB veri kullanır ve Cloudflare hız testi sunucularına bağlanır.",
                            color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        Box(
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (testing) p.track else ACCENT)
                                .clickable(enabled = !testing) {
                                    scope.launch {
                                        testing = true; dl = null; ul = null
                                        dl = measureDown()
                                        ul = measureUp()
                                        testing = false
                                    }
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Text(if (testing) "Test sürüyor…" else "Testi başlat", color = if (testing) p.muted else Color.White,
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        InfoRow("İndirme", dl?.let { String.format(Locale("tr"), "%.1f Mbps", it) } ?: "—", p)
                        InfoRow("Yükleme", ul?.let { String.format(Locale("tr"), "%.1f Mbps", it) } ?: "—", p, last = true)
                    }
                }
            }
            9 -> {
                item {
                    Panel("PDF raporu", "Cihaz, pil, bellek, depolama, ağ ve erişim", Icons.Rounded.Description, Color(0xFFFF453A), p, isOpen("rapor"), { toggle("rapor") }) {
                        Text("Raporda IP adresleri kısaltılır (örnek: 192.168.1.x). Rapor cihazda oluşturulur; sen paylaşmadıkça hiçbir yere gönderilmez.",
                            color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        Box(
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
                                .background(ACCENT).clickable { reportLauncher.launch("sistem-raporu.pdf") }
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Text("PDF olarak kaydet", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Metin olarak paylaş", Modifier.clip(RoundedCornerShape(18.dp)).background(p.track).clickable {
                                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, rapor().joinToString("\n"))
                                runCatching { c.startActivity(Intent.createChooser(i, "Raporu paylaş")) }
                            }.padding(horizontal = 18.dp, vertical = 12.dp), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Kopyala", Modifier.clip(RoundedCornerShape(18.dp)).background(p.track)
                                .clickable { copyValue(c, "Rapor", rapor().joinToString("\n")) }
                                .padding(horizontal = 18.dp, vertical = 12.dp), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
            10 -> {
                item { RowsPanel("Kameralar", "${kamera.size} kamera", kamera, Icons.Rounded.PhotoCamera, Color(0xFF30D158), p, isOpen("kamera")) { toggle("kamera") } }
                item { RowsPanel("Ses ve titreşim", "Hoparlör, mikrofon, motor", audioRows(c), Icons.AutoMirrored.Rounded.VolumeUp, Color(0xFFFF9F0A), p, isOpen("ses")) { toggle("ses") } }
            }
            11 -> {
                item { RowsPanel("Kodekler", "Video ve ses biçimleri", kodek, Icons.Rounded.Movie, Color(0xFF5E5CE6), p, isOpen("kodek")) { toggle("kodek") } }
            }
            12 -> {
                item { RowsPanel("Güvenlik", "Kilit, şifreleme, önyükleme", guvenlik, Icons.Rounded.Security, Color(0xFFFF453A), p, isOpen("guv")) { toggle("guv") } }
            }
        }

        item {
            Text("Pil kapasitesi ve döngü sayısını bazı telefonlar paylaşmaz; o zaman tahmini değer gösterilir. Bir satıra dokunarak değeri kopyalayabilirsin.",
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
        Text(Build.MODEL, color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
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

/** Hazır satır listesinden panel. */
@Composable
private fun RowsPanel(title: String, subtitle: String, rows: Rows, icon: ImageVector, tint: Color, p: Pal, open: Boolean, onToggle: () -> Unit) {
    Panel(title, subtitle, icon, tint, p, open, onToggle) {
        if (rows.isEmpty()) InfoRow("Durum", "Bilgi yok", p, last = true)
        rows.forEachIndexed { i, (k, v) -> InfoRow(k, v, p, last = i == rows.lastIndex) }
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
        Row(Modifier.fillMaxWidth().clickable { copyValue(c, label, value) }.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
