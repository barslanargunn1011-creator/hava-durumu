package com.barslan.baslatici

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BG = Color(0xFFF7F7F9)
private val INK = Color(0xFF1C1C1E)
private val MUTED = Color(0xFF8A8A8E)
private val BLUE = Color(0xFF0D84FF)

class SettingsActivity : ComponentActivity() {
    val tick = mutableIntStateOf(0)

    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick.intValue++ }

    private val pickWall = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) saveWall(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LiveService.start(this)
        setContent { SettingsScreen(this) }
    }

    override fun onResume() {
        super.onResume()
        tick.intValue++
    }

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) perms.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
    }

    fun askBluetooth() {
        if (Build.VERSION.SDK_INT >= 31) perms.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
    }

    fun pickLockWallpaper() = pickWall.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    private fun saveWall(uri: Uri) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            val target = resources.displayMetrics.heightPixels.coerceAtLeast(1200)
            while (opts.outHeight / (sample * 2) >= target && opts.outWidth / (sample * 2) >= target / 2) sample *= 2
            val bmp = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return
            File(filesDir, "lock.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            tick.intValue++
        }
    }

    fun removeWall() {
        File(filesDir, "lock.jpg").delete()
        tick.intValue++
    }

    fun hasWall() = File(filesDir, "lock.jpg").exists()

    fun isDefaultHome(): Boolean {
        val r = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        return r?.activityInfo?.packageName == packageName
    }

    fun hasListener() = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
    fun hasOverlay() = Settings.canDrawOverlays(this)
    fun hasNotify() = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun hasBt() = Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun go(i: Intent) = runCatching { startActivity(i) }.isSuccess

    fun openHomeSettings() {
        if (!go(Intent(Settings.ACTION_HOME_SETTINGS))) go(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }

    fun openOverlay() = go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    fun openListener() = go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    /** Xiaomi'ye özel izinler: kilit ekranında göster, arka planda pencere aç. */
    fun openMiuiPerms() {
        val i = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity"))
            .putExtra("extra_pkgname", packageName)
        if (!go(i)) go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    fun openBattery() {
        if (!go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))) {
            go(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    fun previewLock() = go(Intent(this, LockActivity::class.java))
}

@Composable
fun SettingsScreen(a: SettingsActivity) {
    val tick = a.tick.intValue
    val p = remember { Prefs(a) }
    var v by remember { mutableIntStateOf(0) }
    val r = tick + v // okuma: değişince yeniden çizilir
    var dialog by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    BackHandler(dialog.isNotEmpty()) { dialog = "" }

    fun set(block: () -> Unit) { block(); v++ }

    Box(Modifier.fillMaxSize().background(BG)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Text("Başlatıcı", color = INK, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 4.dp))
            Text("HyperOS 4 tarzı ana ekran ve kilit ekranı", color = MUTED, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, bottom = 16.dp))

            key(r) {
                val missing = listOf(
                    !a.isDefaultHome(), !a.hasOverlay(), !a.hasListener(), !a.hasNotify()
                ).count { it }
                Group("İzinler" + if (missing > 0) "  ·  $missing eksik" else "") {
                    PermRow("Varsayılan ana ekran yap", "Ana ekran tuşu bu başlatıcıyı açar", a.isDefaultHome()) { a.openHomeSettings() }
                    PermRow("Diğer uygulamaların üzerinde göster", "Kilit ekranı, şarj ve kulaklık animasyonları için", a.hasOverlay()) { a.openOverlay() }
                    PermRow("Bildirim erişimi", "Kilit ekranında bildirimler, müzik ve simge rozetleri", a.hasListener()) { a.openListener() }
                    PermRow("Bildirim izni", "Canlı skor ve gol bildirimi", a.hasNotify()) { a.askNotifications() }
                    PermRow("Erişilebilirlik", "Çift dokunarak ekranı kapatmak için", LockA11y.enabled(a)) { LockA11y.ask(a) }
                    PermRow("Yakındaki cihazlar", "Bluetooth kulaklığın pil yüzdesi", a.hasBt()) { a.askBluetooth() }
                    NavRow("Xiaomi ek izinleri", "\"Kilit ekranında göster\" ve \"Arka planda çalışırken açılır pencere\" izinlerini aç") { a.openMiuiPerms() }
                    NavRow("Pil kısıtlaması", "Arka planda kapanmaması için \"Kısıtlama yok\" seç") { a.openBattery() }
                }

                Group("Ana ekran") {
                    Segment("Sütun sayısı", listOf("4", "5"), if (p.cols == 5) 1 else 0) { set { p.cols = if (it == 1) 5 else 4 } }
                    Segment("Satır sayısı", listOf("5", "6", "7"), (p.rows - 5).coerceIn(0, 2)) { set { p.rows = 5 + it } }
                    SwitchRow("Çift dokunarak ekranı kapat", "Boş bir yere iki kez dokun", p.dblTap) { set { p.dblTap = it } }
                    Segment("Simge boyutu", listOf("Küçük", "Orta", "Büyük"), when { p.iconScale < 95 -> 0; p.iconScale > 105 -> 2; else -> 1 }) {
                        set { p.iconScale = listOf(88, 100, 114)[it] }
                    }
                    SwitchRow("Uygulama adlarını göster", null, p.labels) { set { p.labels = it } }
                    SwitchRow("Tematik simgeler", "Android 13+ tek renk simge desteği olan uygulamalar", p.themed) { set { p.themed = it } }
                    SwitchRow("Bildirim rozetleri", "Okunmamış bildirimi olan simgede kırmızı nokta", p.badges) { set { p.badges = it } }
                    NavRow("Otomatik klasörle", "Uygulamaları ada göre TV, Google, Araçlar, Alışveriş ve Faturalar klasörlerine koyar") {
                        scope.launch {
                            Apps.load(a, p.themed)
                            val n = AutoFolder.run(a)
                            android.widget.Toast.makeText(a, if (n == 0) "Eşleşen uygulama bulunamadı" else "$n uygulama klasörlendi", android.widget.Toast.LENGTH_SHORT).show()
                            v++
                        }
                    }
                    NavRow("Duvar kağıdı", "Sistem duvar kağıdı seçicisini aç") {
                        a.go(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Duvar kağıdı"))
                    }
                    Text(
                        "Widget eklemek için boş bir yere uzun bas › Widget'lar. Simgeyi basılı tutup sürükle; başka simgenin üstüne bırakınca klasör olur. Klasöre uzun basıp büyük/küçük yapabilirsin.",
                        color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(16.dp)
                    )
                }

                Group("Kilit ekranı") {
                    SwitchRow("Özel kilit ekranı", "Ekran açılınca HyperOS tarzı kilit ekranı gelir", p.lockOn) { set { p.lockOn = it } }
                    Text("Saat stili", color = INK, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LOCK_STYLES.forEachIndexed { i, name ->
                            val on = p.lockStyle == i
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.noRippleClick { set { p.lockStyle = i } }) {
                                Box(
                                    Modifier.size(104.dp, 190.dp).clip(RoundedCornerShape(18.dp))
                                        .background(Brush.verticalGradient(listOf(Color(0xFF34558B), Color(0xFF8A6FB0), Color(0xFFE0A188))))
                                        .border(if (on) 3.dp else 0.dp, if (on) BLUE else Color.Transparent, RoundedCornerShape(18.dp))
                                        .padding(top = 18.dp, start = 6.dp, end = 6.dp)
                                ) {
                                    LockClock(i, Color(LOCK_COLORS.getOrElse(p.lockColor) { 0xFFFFFFFF }), System.currentTimeMillis(), Bus.weather.value, 0.3f)
                                }
                                Text(name, color = if (on) BLUE else INK, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                    Text("Saat rengi", color = INK, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp))
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LOCK_COLORS.forEachIndexed { i, c ->
                            Box(
                                Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                                    .border(if (p.lockColor == i) 3.dp else 1.dp, if (p.lockColor == i) BLUE else Color(0x22000000), CircleShape)
                                    .noRippleClick { set { p.lockColor = i } }
                            )
                        }
                    }
                    NavRow("Kilit ekranı duvar kağıdı", if (a.hasWall()) "Özel resim seçili" else "Ana ekran duvar kağıdı kullanılıyor") { a.pickLockWallpaper() }
                    if (a.hasWall()) NavRow("Özel resmi kaldır", null) { a.removeWall() }
                    SwitchRow("Bildirimleri göster", null, p.lockNotifs) { set { p.lockNotifs = it } }
                    SwitchRow("Üst ve alt gölge", "Saat her duvar kağıdında okunur", p.lockDim) { set { p.lockDim = it } }
                    NavRow("Önizle", "Kilit ekranını şimdi aç") { a.previewLock() }
                }

                Group("Animasyonlar") {
                    SwitchRow("Şarj animasyonu", "Şarja takınca ortada yüzde halkası", p.chargeAnim) { set { p.chargeAnim = it } }
                    SwitchRow("Kulaklık kartı", "Kulaklık bağlanınca iOS tarzı kart ve pil", p.headsetCard) { set { p.headsetCard = it } }
                }

                Group("Hava durumu") {
                    NavRow("Şehir", if (p.cityChosen) p.city else "Seçilmedi") { dialog = "city" }
                }

                Group("Canlı skor") {
                    NavRow("Takım", if (p.teamName.isBlank()) "Seçilmedi" else p.teamName) { dialog = "team" }
                    SwitchRow("Canlı skor bildirimi", "Maç günü bildirim panelinde ve kilit ekranında skor kartı", p.scoreNotif) { set { p.scoreNotif = it } }
                    SwitchRow("Gol bildirimi", "Skor değişince sesli bildirim", p.goalAlert) { set { p.goalAlert = it } }
                    if (p.teamName.isNotBlank()) NavRow("Takımı kaldır", null) {
                        set { p.teamId = ""; p.teamName = ""; p.teamSlug = ""; p.teamLogo = ""; Bus.scoreKick.value++ }
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }

        when (dialog) {
            "city" -> CityDialog(a, p) { dialog = ""; v++ }
            "team" -> TeamDialog(p) { dialog = ""; v++ }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White).padding(vertical = 4.dp), content = content)
}

@Composable
private fun SwitchRow(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().noRippleClick { onChange(!on) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = INK, fontSize = 16.sp)
            if (sub != null) Text(sub, color = MUTED, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        HyperSwitch(on)
    }
}

@Composable
fun HyperSwitch(on: Boolean) {
    val x by androidx.compose.animation.core.animateDpAsState(if (on) 20.dp else 2.dp, label = "x")
    Box(Modifier.size(48.dp, 28.dp).clip(CircleShape).background(if (on) BLUE else Color(0xFFE3E3E8))) {
        Box(Modifier.padding(start = x, top = 2.dp).size(24.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun NavRow(title: String, sub: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().noRippleClick(onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = INK, fontSize = 16.sp)
            if (sub != null) Text(sub, color = MUTED, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = Color(0xFFC4C4C7), fontSize = 22.sp)
    }
}

@Composable
private fun PermRow(title: String, sub: String, ok: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().noRippleClick { if (!ok) onClick() }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = INK, fontSize = 16.sp)
            Text(sub, color = MUTED, fontSize = 12.sp)
        }
        Text(
            if (ok) "Açık" else "Aç", color = if (ok) Color(0xFF34C759) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).background(if (ok) Color(0x1A34C759) else BLUE).padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun Segment(title: String, options: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = INK, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Row(Modifier.clip(CircleShape).background(Color(0xFFEFEFF2)).padding(3.dp)) {
            options.forEachIndexed { i, o ->
                Text(
                    o, color = if (i == sel) INK else MUTED, fontSize = 13.sp, fontWeight = if (i == sel) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.clip(CircleShape).background(if (i == sel) Color.White else Color.Transparent)
                        .noRippleClick { onSel(i) }.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).noRippleClick(onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.8f)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color.White).noRippleClick { }
                .navigationBarsPadding().imePadding().padding(16.dp)
        ) {
            Text(title, color = INK, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 12.dp))
            content()
        }
    }
}

@Composable
private fun SearchBox(q: String, hint: String, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF0F0F3)).padding(14.dp)) {
        if (q.isEmpty()) Text(hint, color = MUTED, fontSize = 16.sp)
        BasicTextField(q, onChange, singleLine = true, textStyle = TextStyle(color = INK, fontSize = 16.sp), cursorBrush = SolidColor(BLUE), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun CityDialog(a: SettingsActivity, p: Prefs, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Triple<String, Float, Float>>>(emptyList()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(q) {
        if (q.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(350)
        results = Weather.searchCity(q.trim())
    }
    Sheet("Şehir seç", onClose) {
        SearchBox(q, "Şehir veya ilçe yaz") { q = it }
        LazyColumn(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            items(results) { (name, lat, lon) ->
                Text(
                    name, color = INK, fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth().noRippleClick {
                        p.city = name.substringBefore(" ·")
                        p.cityChosen = true
                        p.lat = lat
                        p.lon = lon
                        p.weatherTime = 0
                        scope.launch { Weather.refresh(a, force = true) }
                        onClose()
                    }.padding(vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun TeamDialog(p: Prefs, onClose: () -> Unit) {
    var league by remember { mutableStateOf<Pair<String, String>?>(null) }
    var teams by remember { mutableStateOf<List<Score.TeamItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    LaunchedEffect(league) {
        val l = league ?: return@LaunchedEffect
        loading = true
        teams = Score.teams(l.first)
        loading = false
    }
    Sheet(league?.second ?: "Lig seç", { if (league != null) league = null else onClose() }) {
        val lg = league
        if (lg == null) {
            LazyColumn {
                items(Score.LEAGUES) { l ->
                    Text(l.second, color = INK, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().noRippleClick { league = l }.padding(vertical = 14.dp))
                }
            }
        } else {
            SearchBox(q, "Takım ara") { q = it }
            if (loading) Text("Yükleniyor…", color = MUTED, modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.padding(top = 8.dp)) {
                items(teams.filter { q.isBlank() || it.name.lowercase(TR).contains(q.lowercase(TR)) }) { t ->
                    Row(
                        Modifier.fillMaxWidth().noRippleClick {
                            p.teamId = t.id; p.teamName = t.name; p.teamSlug = lg.first; p.teamLogo = t.logo
                            Bus.live.value = null
                            Bus.scoreKick.value++
                            onClose()
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NetImage(t.logo, Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(t.name, color = INK, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
