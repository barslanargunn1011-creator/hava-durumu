package com.barslan.surus

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToInt

private val Beyaz = Color.White
private val Soluk = Color(0xFFB8C4D6)
private val Mavi = Color(0xFF1D66E0)
private val CAM = Color(0x21FFFFFF)

class MainActivity : ComponentActivity() {
    private val muzik by lazy { Muzik(applicationContext) }
    private var hiz by mutableStateOf<Int?>(null)
    private var tik by mutableIntStateOf(0)
    private val konum = LocationListener { l -> if (l.hasSpeed()) hiz = (l.speed * 3.6f).roundToInt().let { if (it < 3) 0 else it } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setShowWhenLocked(true); setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars()) }
        Bekci.ayarla(this)
        setContent { MaterialTheme(darkColorScheme(primary = Color(0xFF5B9BFF))) { Surus(muzik, hiz, tik, ::kilitAc) { konumBasla() } } }
    }
    /** Kişiler ve uygulamalar ekran kilitliyken açılmaz. */
    private fun kilitAc(sonra: () -> Unit) {
        val k = getSystemService(KeyguardManager::class.java)
        if (!k.isKeyguardLocked) sonra() else k.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() = sonra() })
    }
    @SuppressLint("MissingPermission")
    private fun konumBasla() { if (izin(this, Manifest.permission.ACCESS_FINE_LOCATION)) runCatching { getSystemService(LocationManager::class.java).requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, konum) } }
    override fun onResume() { super.onResume(); DonDugmesi.gizle(); tik++; muzik.basla(); konumBasla() }
    override fun onStop() { super.onStop(); muzik.bitir(); hiz = null; getSystemService(LocationManager::class.java).removeUpdates(konum) }
}

@Composable
private fun Surus(m: Muzik, hiz: Int?, tik: Int, kilitAc: (() -> Unit) -> Unit, konumBasla: () -> Unit) {
    val c = LocalContext.current; val act = c as ComponentActivity
    var sayfa by remember { mutableStateOf(if (Ayar.p(c).getBoolean("kuruldu", false)) "" else "ayar") }
    var adaylar by remember { mutableStateOf<List<Kisi>?>(null) }
    var saat by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { saat = Date(); delay(60_000 - System.currentTimeMillis() % 60_000) } }
    fun de(t: String) = Toast.makeText(c, t, Toast.LENGTH_LONG).show()
    fun yap(k: Komut) { when (k) {
        is Komut.Git -> kilitAc { if (!git(c, k.adres)) de("Harita uygulaması açılamadı") }
        is Komut.Ara -> when (k.adaylar.size) { 0 -> de("Rehberde ${k.soz} bulunamadı"); 1 -> kilitAc { ara(c, k.adaylar[0].numara) }; else -> kilitAc { adaylar = k.adaylar } }
        Komut.Cal -> m.cal(); Komut.Dur -> m.dur(); Komut.Sonraki -> m.sonraki(); Komut.Onceki -> m.onceki()
        Komut.EvYok -> { de("Önce ev adresini yaz"); sayfa = "ayar" }; Komut.IsYok -> { de("Önce iş adresini yaz"); sayfa = "ayar" }
        is Komut.Anlamadim -> de("Anlamadım: ${k.soz}")
    } }
    val dinle = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { yap(coz(c, it)) } }
    fun sesle() = kilitAc { runCatching { dinle.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Eve git, Ahmet'i ara, sonraki şarkı")) }.onFailure { de("Telefonda sesli yazma yok") } }
    fun bitir() { DonDugmesi.gizle(); act.finish() }

    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF16304F), Color(0xFF0A0F18), Color(0xFF0A0F18))))) {
        if (sayfa == "ayar") { Ayarlar(tik, konumBasla) { Ayar.p(c).edit().putBoolean("kuruldu", true).apply(); sayfa = "" }; return@Box }
        val a = adaylar
        if (a != null) { Kisiler(a, { adaylar = null }) { adaylar = null; ara(c, it.numara) }; return@Box }
        BoxWithConstraints(Modifier.fillMaxSize().displayCutoutPadding().padding(16.dp)) {
            val ev = Ayar.ev(c)
            val ust: @Composable (Modifier) -> Unit = { mod -> Row(mod, verticalAlignment = Alignment.CenterVertically) {
                Text(SimpleDateFormat("HH:mm", TR).format(saat), color = Beyaz, fontSize = 42.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Box(Modifier.padding(start = 6.dp).size(56.dp).clip(CircleShape).clickable { sayfa = "ayar" }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Settings, "Ayarlar", Modifier.size(28.dp), tint = Soluk) }
                Spacer(Modifier.weight(1f))
                Text(hiz?.toString() ?: "–", color = Beyaz, fontSize = 50.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text(" km/sa", color = Soluk, fontSize = 18.sp, maxLines = 1)
            } }
            val yol: @Composable (Modifier) -> Unit = { mod -> Column(mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Buton(Icons.Outlined.Home, "Eve git", if (ev.isBlank()) "Önce adresini yaz" else "Yol tarifini başlat", Mavi, Beyaz, Modifier.weight(1.5f).fillMaxWidth()) { yap(if (ev.isBlank()) Komut.EvYok else Komut.Git(ev)) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Buton(Icons.Outlined.Work, "İşe git", "", CAM, Color(0xFF8FBBFF), Modifier.weight(1f).fillMaxHeight()) { yap(Ayar.isYeri(c).let { if (it.isBlank()) Komut.IsYok else Komut.Git(it) }) }
                    Buton(Icons.Outlined.Map, "Harita", "", CAM, Color(0xFF8FBBFF), Modifier.weight(1f).fillMaxHeight()) { kilitAc { if (!haritaAc(c)) de("Harita uygulaması açılamadı") } }
                }
            } }
            val muz: @Composable (Modifier) -> Unit = { mod -> Column(mod.clip(RoundedCornerShape(28.dp)).background(CAM).border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(28.dp)).padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                Column { Text(m.ad.ifBlank { "Müzik" }, color = Beyaz, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (m.kisi.isNotBlank()) Text(m.kisi, color = Soluk, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    Kumanda(Icons.Rounded.SkipPrevious, "Önceki", 50) { m.onceki() }; Kumanda(if (m.caliyor) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (m.caliyor) "Duraklat" else "Çal", 64) { m.calDur() }; Kumanda(Icons.Rounded.SkipNext, "Sonraki", 50) { m.sonraki() }
                }
            } }
            val alt: @Composable (Modifier) -> Unit = { mod -> Row(mod, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Buton(Icons.Outlined.Phone, "Ara", "", CAM, Color(0xFF5FE39C), Modifier.weight(1f).fillMaxHeight()) { kilitAc { val l = kisiler(c, true); if (l.isEmpty()) de(if (izin(c, Manifest.permission.READ_CONTACTS)) "Rehberde yıldızlı kişi yok" else "Ayarlardan rehber iznini ver") else adaylar = l.take(12) } }
                Buton(Icons.Outlined.Mic, "Sesle söyle", "", CAM, Color(0xFFFFBD66), Modifier.weight(1f).fillMaxHeight()) { sesle() }
            } }
            val son: @Composable (Modifier) -> Unit = { mod -> Box(mod.height(60.dp).clip(RoundedCornerShape(30.dp)).background(CAM).clickable { bitir() }, contentAlignment = Alignment.Center) { Text("Sürüşü bitir", color = Beyaz, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) } }

            if (maxWidth > maxHeight) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { ust(Modifier.fillMaxWidth()); yol(Modifier.weight(1f).fillMaxWidth()) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { muz(Modifier.weight(1.3f).fillMaxWidth()); alt(Modifier.weight(1f).fillMaxWidth()); son(Modifier.fillMaxWidth()) }
            } else Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ust(Modifier.fillMaxWidth()); yol(Modifier.weight(2.4f).fillMaxWidth()); muz(Modifier.weight(1.4f).fillMaxWidth()); alt(Modifier.weight(1.1f).fillMaxWidth()); son(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Buton(i: ImageVector, ad: String, alt: String, zemin: Color, renk: Color, m: Modifier, tikla: () -> Unit) =
    BoxWithConstraints(m.clip(RoundedCornerShape(28.dp)).background(zemin).border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(28.dp)).clickable(onClick = tikla)) {
        val kisa = maxHeight < 104.dp; val yuksek = maxHeight
        if (kisa) Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(i, null, Modifier.size(36.dp), tint = renk); Text(ad, Modifier.padding(start = 12.dp), color = Beyaz, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        else Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(i, null, Modifier.size(if (yuksek > 170.dp) 58.dp else 42.dp), tint = renk)
            Column { Text(ad, color = Beyaz, fontSize = if (yuksek > 170.dp) 30.sp else 21.sp, fontWeight = FontWeight.Bold, maxLines = 1); if (alt.isNotBlank() && yuksek > 150.dp) Text(alt, color = Beyaz, fontSize = 17.sp, maxLines = 1) }
        }
    }

@Composable
private fun Kumanda(i: ImageVector, ad: String, boy: Int, tikla: () -> Unit) = Box(Modifier.size((boy + 14).dp).clip(CircleShape).clickable(onClick = tikla), contentAlignment = Alignment.Center) { Icon(i, ad, Modifier.size(boy.dp), tint = Beyaz) }

@Composable
private fun Kisiler(l: List<Kisi>, kapat: () -> Unit, sec: (Kisi) -> Unit) {
    BackHandler(onBack = kapat)
    Column(Modifier.fillMaxSize().displayCutoutPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(60.dp).clip(CircleShape).background(CAM).clickable(onClick = kapat), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Kapat", Modifier.size(32.dp), tint = Beyaz) }
            Text("Kimi arayayım?", Modifier.padding(start = 16.dp), color = Beyaz, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        LazyVerticalGrid(GridCells.Adaptive(300.dp), Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(l) { k -> Row(Modifier.fillMaxWidth().height(78.dp).clip(RoundedCornerShape(24.dp)).background(CAM).clickable { sec(k) }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(k.ad, color = Beyaz, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(k.numara, color = Soluk, fontSize = 15.sp, maxLines = 1) }
                Icon(Icons.Outlined.Phone, null, Modifier.size(32.dp), tint = Color(0xFF5FE39C)) } }
        }
    }
}

private fun ac(c: Context, vararg l: Intent) { for (i in l) if (runCatching { c.startActivity(i) }.isSuccess) return }

@Composable
private fun Ayarlar(tik: Int, konumBasla: () -> Unit, tamam: () -> Unit) {
    val c = LocalContext.current
    var ev by remember { mutableStateOf(Ayar.ev(c)) }; var isy by remember { mutableStateOf(Ayar.isYeri(c)) }; var oto by remember { mutableIntStateOf(Ayar.oto(c)) }; var yenile by remember { mutableIntStateOf(0) }
    fun kaydet() { Ayar.p(c).edit().putString("ev", ev.trim()).putString("is", isy.trim()).putInt("oto", oto).apply(); Bekci.ayarla(c); tamam() }
    BackHandler { kaydet() }
    val iste = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { yenile++; konumBasla() }
    val temel = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
    val pkg = Uri.parse("package:${c.packageName}")
    val d = remember(tik, yenile) { Triple(temel.all { izin(c, it) }, Settings.canDrawOverlays(c), Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.contains(c.packageName + "/") == true) }
    Column(Modifier.fillMaxSize().displayCutoutPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 30.dp).widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sürüş Ekranı", color = Beyaz, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(ev, { ev = it }, Modifier.fillMaxWidth(), label = { Text("Ev adresi") }, singleLine = true, shape = RoundedCornerShape(18.dp))
        OutlinedTextField(isy, { isy = it }, Modifier.fillMaxWidth(), label = { Text("İş adresi") }, singleLine = true, shape = RoundedCornerShape(18.dp))
        Text("Kendiliğinden açılsın", Modifier.padding(top = 8.dp), color = Beyaz, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        listOf(0 to "Kapalı", 1 to "AUX ve şarj birlikte takılınca", 2 to "Yalnız AUX takılınca, kulaklıkta da açılır").forEach { (k, t) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (oto == k) Mavi else CAM).clickable { oto = k }.padding(horizontal = 18.dp, vertical = 16.dp)) { Text(t, color = Beyaz, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        }
        Text("İzinler", Modifier.padding(top = 8.dp), color = Beyaz, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        IzinSatiri("Konum, rehber ve arama", "Hız ve yıldızlı kişiler için", d.first) { iste.launch(temel.toTypedArray()) }
        IzinSatiri("Müzik erişimi", "Çalan şarkının adını göstermek için", d.third) { ac(c, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        IzinSatiri("Üstte gösterme", "Haritadan geri dönme düğmesi ve kendiliğinden açılma için", d.second) { ac(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }
        if (Build.MANUFACTURER.lowercase() in listOf("xiaomi", "redmi", "poco")) IzinSatiri("Arka planda açılma", "Kendiliğinden açılması için Xiaomi'nin izin sayfası", null) {
            ac(c, Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", c.packageName), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(60.dp).clip(RoundedCornerShape(30.dp)).background(Beyaz).clickable { kaydet() }, contentAlignment = Alignment.Center) { Text("Kaydet ve başla", color = Color(0xFF0A0F18), fontSize = 19.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun IzinSatiri(ad: String, alt: String, var1: Boolean?, tikla: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CAM).clickable(onClick = tikla).padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 10.dp)) { Text(ad, color = Beyaz, fontSize = 17.sp, fontWeight = FontWeight.SemiBold); Text(alt, color = Soluk, fontSize = 14.sp) }
    Text(when (var1) { true -> "Verildi"; false -> "İzin ver"; null -> "Aç" }, color = if (var1 == true) Color(0xFF5FE39C) else Color(0xFFFFBD66), fontSize = 16.sp, fontWeight = FontWeight.Bold)
}
