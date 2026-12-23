package com.barslan.magaza

import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var startTab = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startTab.intValue = intent.getIntExtra("tab", 0)
        Store.schedule(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { Root(startTab) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startTab.intValue = intent.getIntExtra("tab", startTab.intValue)
    }

    override fun onPause() { super.onPause(); Store.screen = null }

    override fun onResume() {
        super.onResume()
        Store.screen = this
        Store.resumed(this)
        Store.tick.value++ // kurulum/kaldırma sonrası durumlar yenilensin
    }
}

private class Pal(dark: Boolean) {
    val bg = if (dark) Color(0xFF0E1015) else Color(0xFFF4F6FB)
    val card = if (dark) Color(0xFF1A1D24) else Color.White
    val ink = if (dark) Color.White else Color(0xFF111318)
    val muted = if (dark) Color(0xFF9097A3) else Color(0xFF6B7280)
    val line = if (dark) Color(0x22FFFFFF) else Color(0x14000000)
    val accent = Color(0xFF2F7BF6)
}

@Composable
private fun Root(startTab: MutableIntState) {
    val dark = isSystemInDarkTheme()
    val p = remember(dark) { Pal(dark) }
    val c = LocalContext.current
    var tab by startTab
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Tümü") }
    var detail by remember { mutableStateOf<App?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(refresh) {
        Store.loading.value = true
        if (Store.remote.isEmpty()) Store.loadCached(c)
        val ok = withContext(Dispatchers.IO) { Store.fetch(c) }
        if (!ok && Store.remote.isEmpty()) Store.error.value = "Uygulama listesi alınamadı. İnternet bağlantısını kontrol et."
        Store.loading.value = false
    }
    val t = Store.tick.value // durum değişince yeniden çiz
    val updates = remember(t, Store.remote.size, Store.busy.size) { Store.updates(c) }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = p.accent) else lightColorScheme(primary = p.accent)) {
        Box(Modifier.fillMaxSize().background(
            if (dark) Brush.verticalGradient(listOf(p.bg, p.bg)) else Brush.verticalGradient(listOf(Color(0xFFE6ECFF), Color(0xFFF3EEFF), Color(0xFFF7F8FC)))
        )) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                // Başlık
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).shadow(8.dp, RoundedCornerShape(15.dp)).clip(RoundedCornerShape(15.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF2F7BF6), Color(0xFF8E5CF6), Color(0xFFEC4899)))),
                        contentAlignment = Alignment.Center) { Text("B", color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp) }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text("Burak Store", color = p.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("Uygulamaları tek yerden yükle ve güncelle", color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(44.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(p.card).clickable { refresh++ }, contentAlignment = Alignment.Center) {
                        if (Store.loading.value) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Refresh, "Yenile", tint = p.ink, modifier = Modifier.size(22.dp))
                    }
                }
                // Arama
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.card)
                    .padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null, tint = p.muted, modifier = Modifier.size(20.dp))
                    Box(Modifier.padding(start = 10.dp).weight(1f)) {
                        if (query.isEmpty()) Text("Uygulama ara", color = p.muted, fontSize = 16.sp)
                        BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = p.ink, fontSize = 16.sp),
                            cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth())
                    }
                }
                if (!Store.hasPermission(c)) PermissionCard(p)
                Store.error.value?.let { e ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x22FF453A))
                        .clickable { Store.error.value = null }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = Color(0xFFFF453A), modifier = Modifier.size(18.dp))
                        Text(e, Modifier.padding(start = 8.dp).weight(1f), color = p.ink, fontSize = 13.sp)
                        Icon(Icons.Rounded.Close, null, tint = p.muted, modifier = Modifier.size(16.dp))
                    }
                }
                when (tab) {
                    0 -> Home(p, query, cat, updates, { cat = it }) { detail = it }
                    1 -> Updates(p, updates) { detail = it }
                    else -> SettingsPage(p)
                }
            }
            // Alt menü: gradyan vurgulu ikonlu hap
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 40.dp, vertical = 12.dp).fillMaxWidth()
                .shadow(14.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp)).background(p.card).padding(6.dp)) {
                listOf(Triple(Icons.Rounded.Apps, "Uygulamalar", 0), Triple(Icons.Rounded.Download, "Güncellemeler", 1), Triple(Icons.Rounded.Settings, "Ayarlar", 2)).forEach { (ic, label, i) ->
                    val on = tab == i
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .then(if (on) Modifier.background(Brush.linearGradient(listOf(Color(0xFF2F7BF6), Color(0xFF8E5CF6)))) else Modifier)
                        .clickable { tab = i }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Icon(ic, label, tint = if (on) Color.White else p.muted, modifier = Modifier.size(22.dp))
                            if (i == 1 && updates.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-4).dp).size(16.dp).clip(CircleShape)
                                .background(Color(0xFFFF3B30)), contentAlignment = Alignment.Center) {
                                Text("${updates.size}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(label, color = if (on) Color.White else p.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            detail?.let { DetailSheet(p, it) { detail = null } }
        }
    }
}

@Composable
private fun PermissionCard(p: Pal) {
    val c = LocalContext.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.accent.copy(alpha = 0.12f)).padding(14.dp)) {
        Text("Uygulama yükleme izni gerekli", color = p.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("Burak Store'un uygulamaları kurabilmesi için bir kez izin ver.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        Text("İzin ver", Modifier.padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(p.accent).clickable {
            runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))) }
        }.padding(horizontal = 16.dp, vertical = 8.dp), color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

private val FEATURED = listOf("com.barslan.havadurumu", "com.barslan.reklamengel", "com.barslan.yedek", "com.barslan.kumanda", "com.barslan.muziktube")

/** Kategori kutusunun iki renkli gradyanı. */
private fun catColors(k: String): Pair<Color, Color> = when (k) {
    "Araçlar" -> Color(0xFF8E5CF6) to Color(0xFF5E5CE6)
    "Medya" -> Color(0xFFF97316) to Color(0xFFFB923C)
    "İletişim" -> Color(0xFF0EA5E9) to Color(0xFF0284C7)
    "Verimlilik" -> Color(0xFFF59E0B) to Color(0xFFD97706)
    "Finans" -> Color(0xFF22C55E) to Color(0xFF15803D)
    "Sağlık" -> Color(0xFF14B8A6) to Color(0xFF0D9488)
    "Güvenlik" -> Color(0xFFEF4444) to Color(0xFFB91C1C)
    "TV" -> Color(0xFF3D7BF0) to Color(0xFF1E40AF)
    else -> Color(0xFF2F7BF6) to Color(0xFF8E5CF6)
}

@Composable
private fun StoreHero(installed: Int, updates: Int) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().shadow(12.dp, RoundedCornerShape(26.dp))
        .clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF2F7BF6), Color(0xFF8E5CF6), Color(0xFFEC4899)))).padding(18.dp)) {
        Text("${CATALOG.size} uygulama, tek yerden", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Reklamsız, kendi yaptığımız uygulamalar", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(Modifier.weight(1f), "${CATALOG.size}", "Uygulama")
            StatTile(Modifier.weight(1f), "$installed", "Yüklü")
            StatTile(Modifier.weight(1f), "$updates", "Güncelleme")
        }
    }
}

@Composable
private fun StatTile(m: Modifier, value: String, label: String) {
    Column(m.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.2f)).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
    }
}

@Composable
private fun FeaturedCard(app: App, onClick: () -> Unit) {
    val base = Color(app.color)
    Column(Modifier.width(248.dp).height(172.dp).shadow(10.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.55f)))).clickable(onClick = onClick).padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, 52)
            Text(app.category, Modifier.padding(start = 10.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.22f))
                .padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Column {
            Text(app.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.about, color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun CategoryGrid(cats: List<String>, onCat: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cats.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { k ->
                    val n = CATALOG.count { it.category == k }
                    val (a, b) = catColors(k)
                    Column(Modifier.weight(1f).height(92.dp).clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(a, b))).clickable { onCat(k) }.padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween) {
                        Text(k, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("$n uygulama", color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Home(p: Pal, query: String, cat: String, updates: List<App>, onCat: (String) -> Unit, onOpen: (App) -> Unit) {
    val c = LocalContext.current
    val t = Store.tick.value
    val cats = listOf("Tümü") + CATALOG.map { it.category }.distinct()
    val matchQ = { a: App -> query.isBlank() || a.name.contains(query, true) || a.about.contains(query, true) }
    val phone = CATALOG.filter { it.category != "TV" && (cat == "Tümü" || it.category == cat) && matchQ(it) }
    val tv = CATALOG.filter { (it.category == "TV" || it.pkg == "com.barslan.kumanda") && (cat == "Tümü" || cat == "TV") && matchQ(it) }
    val list = (phone + tv).distinctBy { it.pkg }
    val notInstalled = remember(t, list) { list.filter { Store.installed(c, it.pkg) == null } }
    val installedCount = remember(t) { CATALOG.count { Store.installed(c, it.pkg) != null } }
    val featured = CATALOG.filter { it.pkg in FEATURED }
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        if (query.isBlank()) item { StoreHero(installedCount, updates.size) }
        if (query.isBlank() && updates.isNotEmpty()) item {
            Row(Modifier.padding(16.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2F7BF6), Color(0xFF8E5CF6)))).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${updates.size} güncelleme var", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(updates.joinToString(", ") { it.name }, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text("Tümünü güncelle", Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { updateAll(c, updates) }
                    .padding(horizontal = 14.dp, vertical = 9.dp), color = Color(0xFF2F7BF6), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        if (query.isBlank()) item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cats) { k ->
                    val on = k == cat
                    Text(k, Modifier.clip(RoundedCornerShape(50)).background(if (on) p.accent else p.card).clickable { onCat(k) }
                        .padding(horizontal = 14.dp, vertical = 8.dp), color = if (on) Color.White else p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (query.isBlank() && cat == "Tümü") {
            item { Section(p, "Öne çıkanlar") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(featured) { app -> FeaturedCard(app) { onOpen(app) } }
                }
            }
            item { Section(p, "Kategoriler") }
            item { CategoryGrid(cats.drop(1), onCat) }
        }
        if (query.isBlank() && notInstalled.isNotEmpty()) {
            item { Section(p, "Henüz yüklemediklerin") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(notInstalled) { app ->
                        Column(Modifier.width(96.dp).clip(RoundedCornerShape(18.dp)).clickable { onOpen(app) }.padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            AppIcon(app, 72)
                            Text(app.name, Modifier.padding(top = 6.dp), color = p.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.category, color = p.muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        if (phone.isNotEmpty()) {
            item { Section(p, "Telefon", "${phone.size} uygulama") }
            items(phone, key = { "p-" + it.pkg }) { app -> AppRow(p, app) { onOpen(app) } }
        }
        if (tv.isNotEmpty()) {
            item { Section(p, "TV", "${tv.size} uygulama") }
            items(tv, key = { "t-" + it.pkg }) { app -> AppRow(p, app) { onOpen(app) } }
        }
        if (list.isEmpty()) item { Text("Bulunamadı.", Modifier.padding(24.dp), color = p.muted) }
        item {
            Text("Burak Store · ${CATALOG.size} uygulama", Modifier.fillMaxWidth().padding(24.dp), color = p.muted, fontSize = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun Updates(p: Pal, updates: List<App>, onOpen: (App) -> Unit) {
    val c = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        item {
            Column(Modifier.padding(16.dp, 8.dp).fillMaxWidth().shadow(10.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2F7BF6), Color(0xFF8E5CF6)))).padding(18.dp)) {
                val last = Store.lastCheck(c)
                Text(if (updates.isEmpty()) "Her şey güncel" else "${updates.size} güncelleme", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(if (last > 0) "Son kontrol: " + android.text.format.DateUtils.getRelativeTimeSpanString(last) else "Henüz kontrol edilmedi", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                if (updates.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Tümünü güncelle", Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { updateAll(c, updates) }
                        .padding(horizontal = 16.dp, vertical = 9.dp), color = Color(0xFF2F7BF6), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        items(updates, key = { it.pkg }) { app ->
            Column {
                AppRow(p, app) { onOpen(app) }
                Store.remote[app.pkg]?.change?.takeIf { it.isNotBlank() }?.let {
                    Text("Yeni: $it", Modifier.padding(start = 92.dp, end = 20.dp, bottom = 10.dp), color = p.muted, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (updates.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(80.dp).clip(CircleShape).background(Color(0x2234C759)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF34C759), modifier = Modifier.size(40.dp)) }
                Text("Tüm uygulamaların güncel", Modifier.padding(top = 14.dp), color = p.muted, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun SettingsPage(p: Pal) {
    val c = LocalContext.current
    var auto by remember { mutableStateOf(Store.autoUpdate(c)) }
    var wifi by remember { mutableStateOf(Store.wifiOnly(c)) }
    Column(Modifier.padding(16.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.card)) {
            SwitchRow(p, "Otomatik güncelle", "Altı saatte bir kontrol eder, yeni sürümleri kendi kurar", auto) { auto = it; Store.setAutoUpdate(c, it) }
            HorizontalDivider(Modifier.padding(start = 16.dp), color = p.line)
            SwitchRow(p, "Yalnızca Wi-Fi'de", "Mobil veri harcamasın", wifi) { wifi = it; Store.setWifiOnly(c, it) }
        }
        Text("İlk güncellemede Android bir kez \"Güncelle\" onayı isteyebilir. Burak Store'dan kurulan uygulamalar (Android 12 ve üstü) sonraki güncellemelerde onaysız güncellenir.\n\nXiaomi'de otomatik güncellemenin kaçmaması için: Ayarlar › Uygulamalar › Burak Store › Otomatik başlatma'yı aç ve pil kısıtlamasını kaldır.",
            Modifier.padding(8.dp, 14.dp), color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun SwitchRow(p: Pal, title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = p.muted, fontSize = 13.sp)
        }
        Switch(on, set)
    }
}

@Composable
private fun Section(p: Pal, title: String, sub: String? = null) = Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
    verticalAlignment = Alignment.Bottom) {
    Text(title, color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    sub?.let { Text(it, Modifier.padding(start = 8.dp, bottom = 1.dp), color = p.muted, fontSize = 13.sp) }
}

@Composable
private fun AppRow(p: Pal, app: App, onClick: () -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().shadow(4.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp))
        .background(p.card).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app, 56)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(app.category.uppercase(), color = Color(app.color), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(app.name, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(app.about, color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
        }
        ActionButton(p, app)
    }
}

/** Yükle / Güncelle / Aç düğmesi (indirirken yüzde). */
@Composable
private fun ActionButton(p: Pal, app: App, wide: Boolean = false) {
    val c = LocalContext.current
    val t = Store.tick.value
    val busy = Store.busy[app.pkg]
    val state = remember(t, Store.remote[app.pkg], busy) { Store.state(c, app) }
    val m = if (wide) Modifier.fillMaxWidth() else Modifier
    if (busy != null) {
        // Onay penceresi kaybolduysa dokununca kurulum ekranı yeniden açılır
        val waiting = busy == Store.WAIT
        Row(m.clip(RoundedCornerShape(18.dp)).background(p.accent.copy(alpha = if (waiting) 1f else 0.14f)).clickable(enabled = waiting) {
            Store.openSystemInstaller(c.applicationContext, app.pkg, Store.targetVersion(app.pkg))
        }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (!waiting) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Text(if (waiting) "Kur" else busy.removePrefix("İndiriliyor ").takeIf { it.startsWith("%") } ?: busy, Modifier.padding(horizontal = 6.dp), color = if (waiting) Color.White else p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    val (label, filled) = when (state) {
        State.NOT_INSTALLED -> "Yükle" to true
        State.UPDATE -> "Güncelle" to true
        State.CURRENT -> "Aç" to false
    }
    Text(label, m.clip(RoundedCornerShape(18.dp)).background(if (filled) p.accent else p.accent.copy(alpha = 0.14f)).clickable {
        if (state == State.CURRENT) Store.open(c, app.pkg)
        else if (!Store.hasPermission(c)) runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))) }
        else Thread { Store.install(c.applicationContext, app) }.start()
    }.padding(horizontal = 18.dp, vertical = 8.dp), color = if (filled) Color.White else p.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

private fun updateAll(c: android.content.Context, list: List<App>) {
    if (!Store.hasPermission(c)) { runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))) }; return }
    // Burak Store en sona: kendini güncelleyince kapanır
    Thread { list.sortedBy { it.pkg == c.packageName }.forEach { Store.install(c.applicationContext, it) } }.start()
}

/** Kuruluysa uygulamanın kendi simgesi, değilse renkli harf. */
@Composable
private fun AppIcon(app: App, size: Int) {
    val c = LocalContext.current
    val t = Store.tick.value
    val icon = remember(app.pkg, t) {
        runCatching { c.packageManager.getApplicationIcon(app.pkg) }.getOrNull()?.let { d: Drawable -> d.toBitmap(192, 192).asImageBitmap() }
    }
    if (icon != null) Image(icon, app.name, Modifier.size(size.dp).clip(RoundedCornerShape((size / 4.2f).dp)))
    else Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 4.2f).dp))
        .background(Brush.linearGradient(listOf(Color(app.color), Color(app.color).copy(alpha = 0.7f)))), contentAlignment = Alignment.Center) {
        Text(app.name.take(1), color = Color.White, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailSheet(p: Pal, app: App, onClose: () -> Unit) {
    val c = LocalContext.current
    val r = Store.remote[app.pkg]
    ModalBottomSheet(onDismissRequest = onClose, containerColor = p.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 30.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app, 84)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(app.name, color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(app.category + " · Burak", color = p.accent, fontSize = 14.sp)
                }
            }
            Row(Modifier.padding(vertical = 18.dp).fillMaxWidth()) {
                Info(p, "Sürüm", r?.versionName?.ifBlank { null } ?: "—", Modifier.weight(1f))
                Info(p, "Boyut", r?.size?.takeIf { it > 0 }?.let { android.text.format.Formatter.formatShortFileSize(c, it) } ?: "—", Modifier.weight(1f))
                Info(p, "Reklam", "Yok", Modifier.weight(1f))
            }
            ActionButton(p, app, wide = true)
            if (!r?.shots.isNullOrEmpty()) Shots(r!!.shots)
            Text("Hakkında", Modifier.padding(top = 20.dp), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(app.about, Modifier.padding(top = 4.dp), color = p.muted, fontSize = 14.sp)
            r?.change?.takeIf { it.isNotBlank() }?.let {
                Text("Son değişiklik", Modifier.padding(top = 16.dp), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(it + (r.date.takeIf { d -> d.isNotBlank() }?.let { d -> "\n$d" } ?: ""), Modifier.padding(top = 4.dp), color = p.muted, fontSize = 14.sp)
            }
            if (Store.installed(c, app.pkg) != null && app.pkg != c.packageName) Text("Kaldır", Modifier.padding(top = 20.dp).clip(RoundedCornerShape(14.dp))
                .clickable { Store.uninstall(c, app.pkg); onClose() }.padding(vertical = 8.dp), color = Color(0xFFFF453A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Info(p: Pal, label: String, value: String, m: Modifier) {
    Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = p.muted, fontSize = 12.sp)
    }
}

/** Ekran görüntüleri; dokununca büyür. */
@Composable
private fun Shots(urls: List<String>) {
    var big by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LazyRow(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(urls) { u ->
            val c = LocalContext.current
            val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, u) { value = withContext(Dispatchers.IO) { Store.image(c, u)?.asImageBitmap() } }
            Box(Modifier.height(300.dp).width(135.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x22808080)).clickable(enabled = img != null) { big = img }) {
                img?.let { Image(it, "Ekran görüntüsü", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
            }
        }
    }
    big?.let { b -> androidx.compose.ui.window.Dialog({ big = null }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable { big = null }.padding(24.dp), contentAlignment = Alignment.Center) { Image(b, "Ekran görüntüsü", Modifier.fillMaxSize()) }
    } }
}
