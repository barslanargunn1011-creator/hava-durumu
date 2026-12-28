package com.barslan.paylas

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Dosya Yöneticisi'nden seçilen dosyaları yakındaki telefona gönderir; dosya verilmezse alma/gönderme ekranı açılır. */
fun sendToPhone(c: Context, files: List<File>, web: Boolean = false) {
    PaylasActivity.web = web
    PaylasActivity.chosen.value = files.filter { it.isFile }.map { f ->
        Item(f.name, f.length(), android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream", path = f.path)
    }
    c.startActivity(Intent(c, PaylasActivity::class.java))
}

class PaylasActivity : ComponentActivity() {
    companion object { var web = false; val chosen = mutableStateOf<List<Item>>(emptyList()) }
    /** Ekran kapatılınca telefon görünmez olur; süren aktarım varsa bitene kadar kalır. */
    override fun onDestroy() { super.onDestroy(); if (isFinishing && !Hub.busy) stopService(Intent(this, HubService::class.java)) }

    private val shared = mutableStateOf<List<Uri>>(emptyList())
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Hub.init(this)
        if (savedInstanceState == null) take(intent)
        setContent { AppTheme(Color(0xFF14A08C)) { App(shared) } }
    }
    override fun onStart() { super.onStart(); runCatching { startForegroundService(Intent(this, HubService::class.java)) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }
    @Suppress("DEPRECATION")
    private fun take(i: Intent) {
        val l = when (i.action) { Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)); Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty(); else -> emptyList() }
        if (l.isNotEmpty()) shared.value = l
    }
}

private enum class Page { HOME, SEND, APPS, WEB }

@Composable
private fun App(shared: MutableState<List<Uri>>) {
    val c = LocalContext.current; val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(Page.HOME) }
    var picked by remember { mutableStateOf<List<Item>>(emptyList()) }
    var reading by remember { mutableStateOf(false) }
    fun load(u: List<Uri>) {
        if (u.isEmpty()) return
        reading = true
        scope.launch {
            val l = withContext(Dispatchers.IO) { Hub.items(u) }; reading = false
            if (l.isEmpty()) Toast.makeText(c, "Dosya okunamadı", Toast.LENGTH_SHORT).show() else { picked = l; page = Page.SEND }
        }
    }
    LaunchedEffect(shared.value) { if (shared.value.isNotEmpty()) { load(shared.value); shared.value = emptyList() } }
    LaunchedEffect(PaylasActivity.chosen.value) { val l = PaylasActivity.chosen.value; if (l.isNotEmpty()) { picked = l; page = if (PaylasActivity.web) Page.WEB else Page.SEND; PaylasActivity.chosen.value = emptyList() } }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) perm.launch(Manifest.permission.POST_NOTIFICATIONS) }
    BackHandler(page != Page.HOME) { page = if (page == Page.WEB && picked.isNotEmpty()) Page.SEND else Page.HOME }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        when (page) {
            Page.HOME -> Home(reading, ::load, { page = Page.APPS }) { picked = emptyList(); page = Page.WEB }
            Page.SEND -> Send(picked, { page = Page.HOME }) { page = Page.WEB }
            Page.APPS -> AppList({ page = Page.HOME }) { picked = it; page = Page.SEND }
            Page.WEB -> Web(picked) { page = if (picked.isNotEmpty()) Page.SEND else Page.HOME }
        }
    }
    Hub.offer?.let { o ->
        AlertDialog(onDismissRequest = {}, title = { Text("${o.from} dosya gönderiyor") },
            text = { Text(o.names.take(5).joinToString("\n") + (if (o.names.size > 5) "\nve ${o.names.size - 5} dosya daha" else "") + "\n\nToplam ${Formatter.formatShortFileSize(c, o.total)}") },
            confirmButton = { TextButton({ Hub.answer(true) }) { Text("Kabul et") } }, dismissButton = { TextButton({ Hub.answer(false) }) { Text("Reddet") } })
    }
    Hub.job?.let { JobSheet(it) }
}

@Composable
private fun JobSheet(j: Job) {
    val c = LocalContext.current; val p = LocalPal.current
    AlertDialog(onDismissRequest = { Hub.dismissJob() },
        title = { Text(when (j.phase) { Phase.DONE -> "Tamamlandı"; Phase.FAILED -> "Olmadı"; Phase.WAITING -> "Bekleniyor"; else -> if (j.out) "Gönderiliyor" else "Alınıyor" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${j.peer} · ${j.count} dosya")
                if (j.phase == Phase.WAITING) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (j.phase == Phase.RUNNING) {
                    LinearProgressIndicator({ if (j.total > 0) (j.sent.toDouble() / j.total).toFloat() else 0f }, Modifier.fillMaxWidth())
                    Text(j.file, maxLines = 1, overflow = TextOverflow.Ellipsis, color = p.muted, fontSize = 13.sp)
                    Text("${Formatter.formatShortFileSize(c, j.sent)} / ${Formatter.formatShortFileSize(c, j.total)} · ${Formatter.formatShortFileSize(c, j.speed)}/sn", color = p.muted, fontSize = 13.sp)
                }
                if (j.note.isNotEmpty()) Text(j.note, color = if (j.phase == Phase.FAILED) p.red else p.muted)
            }
        },
        confirmButton = { if (!Hub.busy) TextButton({ Hub.dismissJob() }) { Text("Tamam") } else if (j.out) TextButton({ Hub.cancelSend() }) { Text("İptal") } })
}

@Composable
private fun Header(t: String, onBack: () -> Unit, tail: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    RoundIcon(Line.BACK, onClick = onBack); Title(t, Modifier.padding(start = 12.dp).weight(1f)); tail()
}

@Composable
private fun Home(reading: Boolean, load: (List<Uri>) -> Unit, onApps: () -> Unit, onWeb: () -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { load(it) }
    val media = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { load(it) }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(Hub.name) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK) { (c as? android.app.Activity)?.finish() }; Title("Telefon", Modifier.padding(start = 12.dp)) } }
        item {
            Row(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) { LineIcon(Line.PHONE_DEVICE, Color.White, 26.dp) }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp).clickable { naming = true }) {
                    Text(name, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (Hub.visible) "Görünür, dosya alabilir" else "Kapalı, dosya alamaz", color = p.muted, fontSize = 13.sp)
                }
                Switch(Hub.visible, { on -> val i = Intent(c, HubService::class.java); if (on) c.startForegroundService(i) else c.stopService(i) })
            }
        }
        item { Label("Gönder", Modifier) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Line.PHOTO, "Fotoğraf", Modifier.weight(1f)) { media.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
                Tile(Line.FILE, "Dosya", Modifier.weight(1f)) { files.launch(arrayOf("*/*")) }
                Tile(Line.GRID, "Uygulama", Modifier.weight(1f), onApps)
            }
        }
        if (reading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item {
            Row(Modifier.fillMaxWidth().glass(p).clickable(onClick = onWeb).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(Line.GLOBE, p.accent, 26.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text("iPhone veya bilgisayardan al", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text("QR kodla, karşı tarafta uygulama gerekmez", color = p.muted, fontSize = 13.sp)
                }
                LineIcon(Line.NEXT, p.muted, 16.dp)
            }
        }
        if (Hub.history.isNotEmpty()) {
            item { Row(verticalAlignment = Alignment.CenterVertically) { Label("Alınanlar", Modifier.weight(1f)); TextButton({ Hub.clearHistory() }) { Text("Listeyi temizle") } } }
            items(Hub.history) { g ->
                Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { open(c, g) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(when { g.mime.startsWith("image/") -> Line.PHOTO; g.mime.startsWith("video/") -> Line.VIDEO; g.mime.contains("package-archive") -> Line.GRID; g.mime.contains("zip") -> Line.ZIP; else -> Line.FILE }, p.accent, 24.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(g.name, color = p.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${g.from} · ${Formatter.formatShortFileSize(c, g.size)}", color = p.muted, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        } else item { Hint("Diğer telefonda da Dosya Yöneticisi › Gönder ve al › Telefon'i aç, iki telefon aynı Wi-Fi'da olsun. Gelen dosyalar İndirilenler/Paylaş klasörüne kaydedilir.", Modifier.padding(8.dp)) }
    }
    if (naming) AlertDialog(onDismissRequest = { naming = false }, title = { Text("Bu telefonun adı") }, text = { OutlinedTextField(name, { name = it.take(30) }, singleLine = true) },
        confirmButton = { TextButton({ if (name.isNotBlank()) Hub.name = name; name = Hub.name; naming = false }) { Text("Kaydet") } })
}

private fun open(c: Context, g: Got) {
    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(g.uri), g.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        .onFailure { Toast.makeText(c, "Bu dosya açılamadı (silinmiş olabilir)", Toast.LENGTH_SHORT).show() }
}

@Composable
private fun Tile(i: Line, t: String, m: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Column(m.glass(p).clickable(onClick = onClick).padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) { LineIcon(i, p.accent, 30.dp); Text(t, Modifier.padding(top = 8.dp), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Send(l: List<Item>, onBack: () -> Unit, onWeb: () -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current
    var ip by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Header("Kime gönderilsin?", onBack) { RoundIcon(Line.REFRESH) { Hub.rescan() } }
        Hint((if (l.size == 1) l[0].name else "${l.size} dosya") + " · " + Formatter.formatShortFileSize(c, l.sumOf { it.size }), Modifier.padding(start = 6.dp))
        Hub.peers.forEach { x ->
            Row(Modifier.fillMaxWidth().glass(p).clickable { Hub.send(x, l) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) { Text(x.name.take(1).uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(x.name, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text(x.host, color = p.muted, fontSize = 12.sp) }
                LineIcon(Line.SEND, p.accent, 22.dp)
            }
        }
        if (Hub.peers.isEmpty()) Row(Modifier.fillMaxWidth().glass(p).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Text("Yakındaki telefonlar aranıyor…", Modifier.padding(start = 14.dp), color = p.muted, fontSize = 14.sp)
        }
        Hint("Diğer telefonda Dosya Yöneticisi › Gönder ve al › Telefon açık ve aynı Wi-Fi'da olmalı.", Modifier.padding(start = 6.dp))
        Btn("Uygulaması yoksa QR kodla gönder", Modifier.fillMaxWidth(), Line.GLOBE, onClick = onWeb)
        Label("Listede yoksa IP adresi")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(ip, { ip = it.trim() }, Modifier.weight(1f), placeholder = { Text("192.168.1.20") }, singleLine = true, shape = RoundedCornerShape(22.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Btn("Gönder", enabled = ip.isNotBlank()) { Hub.send(Peer("", ip, ip.substringBefore(':'), ip.substringAfter(':', "").toIntOrNull() ?: 8799), l) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private class Apk(val label: String, val pkg: String, val file: String, val size: Long, val icon: Bitmap?)

@Composable
private fun AppList(onBack: () -> Unit, onDone: (List<Item>) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current
    val sel = remember { mutableStateListOf<String>() }
    val l by produceState<List<Apk>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = c.packageManager
            // Parçalı (split) kurulan uygulamalar tek APK olarak gönderilince açılmaz
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
                .filter { it.splitSourceDirs.isNullOrEmpty() && it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 }
                .map { a -> Apk(pm.getApplicationLabel(a).toString(), a.packageName, a.sourceDir, File(a.sourceDir).length(), runCatching { pm.getApplicationIcon(a).toBitmap(96, 96) }.getOrNull()) }.sortedBy { it.label.lowercase() }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Header("Uygulama seç", onBack)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Hint("Parça parça kurulan bazı mağaza uygulamaları tek dosya olarak gönderilemediği için listede yok.", Modifier.padding(6.dp)) }
            items(l.orEmpty(), key = { it.pkg }) { a ->
                val on = a.pkg in sel
                Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { if (on) sel -= a.pkg else sel += a.pkg }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    a.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(42.dp)) }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(a.label, color = p.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(Formatter.formatShortFileSize(c, a.size), color = p.muted, fontSize = 12.sp) }
                    if (on) LineIcon(Line.CHECK, p.accent, 24.dp)
                }
            }
            if (l == null) item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        }
        Btn(if (sel.isEmpty()) "Uygulama seç" else "${sel.size} uygulamayı gönder", Modifier.fillMaxWidth().padding(vertical = 12.dp), Line.SEND, enabled = sel.isNotEmpty()) {
            onDone(l.orEmpty().filter { it.pkg in sel }.map { Item(it.label.replace('/', '-') + ".apk", it.size, "application/vnd.android.package-archive", path = it.file) })
        }
    }
}

private fun qr(t: String): Bitmap {
    val m = QRCodeWriter().encode(t, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8"))
    return Bitmap.createBitmap(IntArray(m.width * m.height) { if (m[it % m.width, it / m.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }, m.width, m.height, Bitmap.Config.ARGB_8888)
}

@Composable
private fun Qr(t: String) = Image(remember(t) { qr(t) }.asImageBitmap(), "QR kod", Modifier.fillMaxWidth(0.72f).aspectRatio(1f).clip(RoundedCornerShape(24.dp)), filterQuality = FilterQuality.None)

private class Hotspot(val ssid: String, val pass: String, val ip: String?)

@Composable
private fun Web(l: List<Item>, onBack: () -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val scope = rememberCoroutineScope()
    val token = remember { Hub.openWeb(l) }
    var ips by remember { mutableStateOf(Hub.addresses()) }
    var spot by remember { mutableStateOf<Hotspot?>(null) }
    var res by remember { mutableStateOf<WifiManager.LocalOnlyHotspotReservation?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false; Hub.closeWeb(); runCatching { res?.close() }; if (res != null) Hub.rescan() } }
    LaunchedEffect(Unit) { while (true) { delay(3000); ips = Hub.addresses() } }

    fun startSpot() {
        err = null
        val before = Hub.addresses().toSet(); val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        try {
            wm.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                @Suppress("DEPRECATION")
                override fun onStarted(r: WifiManager.LocalOnlyHotspotReservation) {
                    res = r
                    val (s, k) = if (Build.VERSION.SDK_INT >= 30) r.softApConfiguration.let { it.ssid.orEmpty() to it.passphrase.orEmpty() } else r.wifiConfiguration.let { it?.SSID.orEmpty() to it?.preSharedKey.orEmpty() }
                    scope.launch {
                        // Erişim noktasının adresi birkaç saniyede oluşur
                        var ip: String? = null
                        repeat(20) { if (ip == null) { delay(400); ip = Hub.addresses().firstOrNull { it !in before } } }
                        spot = Hotspot(s, k, ip ?: Hub.addresses().firstOrNull()); Hub.rescan()
                    }
                }
                override fun onStopped() { spot = null; res = null }
                override fun onFailed(r: Int) { err = "Erişim noktası açılamadı. Wi-Fi'ı ve varsa kendi hotspot'unu kapatıp yeniden dene." }
            }, null)
        } catch (e: Exception) { err = "Erişim noktası açılamadı. Konum kapalıysa aç ve yeniden dene." }
    }
    val need = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) startSpot() else err = "Erişim noktası için izin gerekiyor." }

    val s = spot; val ip = s?.ip ?: ips.firstOrNull()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header(if (l.isEmpty()) "Dosya al" else "QR ile gönder", onBack)
        if (s != null) {
            fun q(x: String) = x.replace(Regex("([\\\\;,:\"])"), "\\\\$1")
            Text("1. Karşı cihaz bu Wi-Fi'a bağlansın", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Qr("WIFI:T:WPA;S:${q(s.ssid)};P:${q(s.pass)};;"); Hint("${s.ssid} · ${s.pass}")
        }
        if (ip != null) {
            val url = "http://$ip:${Hub.port}/w/$token/"
            Text(if (s != null) "2. Sonra bu kodu okutsun" else "Karşı cihazın kamerasıyla okut", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Qr(url)
            Text(url, color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Hint("İki cihaz aynı Wi-Fi'da olmalı. Bağlantı bu ekran açıkken çalışır; kodu okutan herkes dosyaları indirebilir ve bu telefona dosya gönderebilir.")
        } else Text("Telefon bir Wi-Fi ağına bağlı değil. İnternet gerekmeden paylaşmak için aşağıdan erişim noktası aç.", color = p.ink, textAlign = TextAlign.Center)
        err?.let { Text(it, color = p.red, fontSize = 14.sp, textAlign = TextAlign.Center) }
        if (s == null) Btn("Ortak Wi-Fi yoksa erişim noktası aç", Modifier.fillMaxWidth(), Line.WIFI, filled = false) { if (c.checkSelfPermission(need) == PackageManager.PERMISSION_GRANTED) startSpot() else ask.launch(need) }
        Spacer(Modifier.height(20.dp))
    }
}
