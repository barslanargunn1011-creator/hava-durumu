package com.barslan.magaza

import android.content.Context
import android.content.Intent
import android.graphics.Canvas as ACanvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HOME = 0
private const val MINE = 1 // bildirim de bu sayfayı açar
private const val SEARCH = 2

class MainActivity : ComponentActivity() {
    private var startTab = mutableIntStateOf(HOME)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startTab.intValue = intent.getIntExtra("tab", HOME)
        Store.schedule(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { Root(startTab) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startTab.intValue = intent.getIntExtra("tab", startTab.intValue)
    }

    override fun onStart() { super.onStart(); Store.visible = true }
    override fun onStop() { super.onStop(); Store.visible = false }
    override fun onPause() { super.onPause(); Store.screen = null }

    override fun onResume() {
        super.onResume()
        Store.screen = this
        Store.resumed(this)
        Store.tick.value++ // kurulum/kaldırma sonrası durumlar yenilensin
        Pending.update(applicationContext)
    }
}

/** Ana sayfanın üstüne açılan sayfalar. */
private sealed interface Page {
    data class Detail(val app: App) : Page
    data class Shelf(val title: String, val apps: List<App>) : Page
    data object Prefs : Page
}

// ---- Raflar ----
private val FEATURED = listOf("com.barslan.havadurumu", "com.barslan.muziktube", "com.barslan.galeri", "com.barslan.notlar", "com.barslan.sifre", "com.barslan.saat")
    .mapNotNull { k -> CATALOG.firstOrNull { it.pkg == k } }

/** Az uygulamalı kategoriler tek rafta toplanır; yeni bir kategori eklenirse kendi rafı kendiliğinden oluşur. */
private val SHELVES: List<Page.Shelf> = run {
    fun of(title: String, vararg cats: String) = Page.Shelf(title, CATALOG.filter { it.category in cats })
    val known = setOf("İletişim", "Medya", "Araçlar", "Güvenlik", "Verimlilik", "Finans", "Sağlık", "TV")
    val tv = CATALOG.filter { it.category == "TV" || it.pkg == "com.barslan.kumanda" || it.pkg == "com.barslan.yansitma" }
    (listOf(
        of("Arama ve mesajlaşma", "İletişim"),
        of("Müzik, video ve fotoğraf", "Medya"),
        of("Telefonun için araçlar", "Araçlar"),
        of("Güvenlik", "Güvenlik"),
        of("Günlük işlerin", "Verimlilik", "Finans", "Sağlık"),
        Page.Shelf("Televizyon", tv),
    ) + CATALOG.map { it.category }.distinct().filter { it !in known }.map { of(it, it) }).filter { it.apps.isNotEmpty() }
}

private fun catIcon(k: String) = when (k) {
    "Araçlar" -> Line.SPARKLE
    "Medya" -> Line.PLAY
    "İletişim" -> Line.CHAT
    "Verimlilik" -> Line.LIST_CHECK
    "Finans" -> Line.CHART
    "Sağlık" -> Line.HEART
    "Güvenlik" -> Line.SHIELD
    "TV" -> Line.TV
    else -> Line.APPS
}

private val TR = Locale("tr")

/** Türkçe harf yazmadan da bulunsun: "muz" -> MüzikTube, "sifre" -> Şifreler. */
private fun plain(s: String) = java.text.Normalizer.normalize(s.trim().lowercase(TR).replace('ı', 'i'), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
private fun matches(a: App, q: String) = plain(q).let { k -> listOf(a.name, a.about, a.category).any { plain(it).contains(k) } }

/** Tema seçimi: -1 henüz okunmadı, 0 sistem, 1 açık, 2 koyu. */
private val temaMod = mutableIntStateOf(-1)

@Composable
private fun Root(startTab: MutableIntState) {
    val c = LocalContext.current
    if (temaMod.intValue < 0) temaMod.intValue = c.getSharedPreferences("magaza", 0).getInt("tema", 0)
    val dark = when (temaMod.intValue) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val p = remember(dark) { Pal(dark) }
    var tab by startTab
    var section by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val stack = remember { mutableStateListOf<Page>() }
    var refresh by remember { mutableIntStateOf(0) }
    val open = { a: App -> Store.markSeen(c.applicationContext, a.pkg); stack.add(Page.Detail(a)); Unit }

    LaunchedEffect(refresh) {
        Store.loading.value = true
        if (Store.remote.isEmpty()) Store.loadCached(c)
        val ok = withContext(Dispatchers.IO) { runCatching { Store.fetch(c) }.getOrDefault(false) }
        if (!ok && Store.remote.isEmpty()) Store.error.value = "Uygulama listesi alınamadı. İnternet bağlantısını kontrol et."
        Store.loading.value = false
    }
    val t = Store.tick.value // durum değişince yeniden çiz
    val remote = Store.remote.toMap()
    val updates = remember(t, remote) { Store.updates(c) }
    val lists = List(5) { rememberLazyListState() }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = p.accent) else lightColorScheme(primary = p.accent)) {
        BackHandler(enabled = tab != HOME && stack.isEmpty()) { tab = HOME }
        BackHandler(enabled = stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }
        Box(Modifier.fillMaxSize()) {
            val haze = remember { HazeState() }
            val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val head = when (tab) { HOME -> 120.dp; SEARCH -> 72.dp; else -> 64.dp }
            val pad = PaddingValues(top = status + head + 8.dp, bottom = nav + 104.dp)

            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                Aurora(p)
                when (tab) {
                    HOME -> LazyColumn(state = lists[section], contentPadding = pad, modifier = Modifier.fillMaxSize()) {
                        notices(p)
                        when (section) {
                            0 -> forYou(p, updates, { tab = MINE }, open) { stack.add(it) }
                            1 -> item { Categories(p) { stack.add(it) } }
                            else -> item { Panel(p, CATALOG.sortedWith(compareBy(java.text.Collator.getInstance(TR)) { it.name }), open) }
                        }
                    }
                    MINE -> LazyColumn(state = lists[3], contentPadding = pad, modifier = Modifier.fillMaxSize()) {
                        notices(p); mine(p, updates, { refresh++ }, open)
                    }
                    else -> LazyColumn(state = lists[4], contentPadding = pad, modifier = Modifier.fillMaxSize().imePadding()) {
                        search(p, query, { query = it }, open)
                    }
                }
            }

            // Üst çubuk: içerik altından bulanık geçer
            Column(Modifier.fillMaxWidth().frost(p, haze, RectangleShape, border = false).statusBarsPadding().height(head)) {
                when (tab) {
                    HOME -> {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(p.card).clickable { tab = SEARCH }.padding(start = 8.dp, end = 16.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(CATALOG.first { it.pkg == "com.barslan.magaza" }, 36)
                                Text("Uygulama ara", Modifier.weight(1f).padding(start = 12.dp), color = p.muted, fontSize = 16.sp)
                                if (Store.loading.value) CircularProgressIndicator(Modifier.size(18.dp), color = p.accent, strokeWidth = 2.dp)
                                else LineIcon(Line.SEARCH, p.muted, 21.dp)
                            }
                            IconBtn(p, Line.GEAR, "Ayarlar") { stack.add(Page.Prefs) }
                        }
                        Spacer(Modifier.weight(1f))
                        Tabs(p, listOf("Sana özel", "Kategoriler", "Tümü"), section) { section = it }
                    }
                    SEARCH -> SearchField(p, query) { query = it }
                    else -> Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Uygulamalarım", Modifier.weight(1f), color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        IconBtn(p, Line.GEAR, "Ayarlar") { stack.add(Page.Prefs) }
                    }
                }
            }

            NavPill(p, haze, tab, updates.size, Modifier.align(Alignment.BottomCenter)) { tab = it }

            AnimatedContent(stack.lastOrNull(), label = "sayfa", transitionSpec = {
                (slideInHorizontally { it / 5 } + fadeIn()) togetherWith (slideOutHorizontally { it / 5 } + fadeOut())
            }) { page ->
                val back = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex); Unit }
                when (page) {
                    is Page.Detail -> Detail(p, page.app, back, open)
                    is Page.Shelf -> Overlay(p, page.title, back) { item { Panel(p, page.apps, open) } }
                    Page.Prefs -> Overlay(p, "Ayarlar", back) { item { Prefs(p) } }
                    null -> Box(Modifier)
                }
            }
        }
    }
}

// ---- Çubuklar ----
@Composable
private fun Tabs(p: Pal, names: List<String>, sel: Int, set: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, n ->
            val on = i == sel
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) p.accent else p.card)
                .clickable(role = Role.Tab) { set(i) }, contentAlignment = Alignment.Center) {
                Text(n, color = if (on) Color.White else p.ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

private fun AppRow(p: Pal, app: App, openButton: Boolean = false, onClick: () -> Unit) {
    val c = LocalContext.current
    val t = Store.tick.value
    val busy = Store.busy[app.pkg]
    val state = remember(t, Store.remote[app.pkg], busy) { Store.state(c, app) }
    Row(Modifier.fillMaxWidth().height(ROW).clickable(onClick = onClick).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app, 56)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
            Text(app.name, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (busy != null && busy != Store.WAIT) DownloadBar(p, app, busy, Modifier.padding(top = 6.dp))
            else Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state == State.CURRENT && !openButton) {
                    LineIcon(Line.CHECK, p.good, 13.dp)
                    Text("Yüklü", Modifier.padding(start = 4.dp), color = p.muted, fontSize = 13.sp)
                } else Text(listOfNotNull(app.category, size(app)).joinToString(" · "), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (busy != null || state != State.CURRENT || openButton) ActionButton(p, app)
    }
}

@Composable
private fun Btn(p: Pal, label: String, filled: Boolean, m: Modifier = Modifier, onClick: () -> Unit) {
    Box(m.height(40.dp).clip(CircleShape).background(if (filled) p.fill else p.accent.copy(alpha = 0.15f)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (filled) Color.White else p.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Yükle / Güncelle / Aç düğmesi (indirirken yüzde). */
@Composable
private fun ActionButton(p: Pal, app: App, m: Modifier = Modifier, openFilled: Boolean = false) {
    val c = LocalContext.current
    val t = Store.tick.value
    val busy = Store.busy[app.pkg]
    val state = remember(t, Store.remote[app.pkg], busy) { Store.state(c, app) }
    when {
        // Onay penceresi kaybolduysa dokununca kurulum ekranı yeniden açılır
        busy == Store.WAIT -> Btn(p, "Kur", true, m) { Store.openSystemInstaller(c.applicationContext, app.pkg, Store.targetVersion(app.pkg)) }
        busy != null && loading(busy) -> Btn(p, "İptal", false, m) { Store.cancel(app.pkg) }
        busy != null -> Btn(p, busy, false, m) {}
        state == State.CURRENT -> Btn(p, "Aç", openFilled, m) { Store.open(c, app.pkg) }
        else -> Btn(p, if (state == State.UPDATE) "Güncelle" else "Yükle", true, m) {
            if (!Store.hasPermission(c)) askPermission(c) else Store.download(c.applicationContext, listOf(app))
        }
    }
}

private fun updateAll(c: Context, list: List<App>) {
    if (!Store.hasPermission(c)) { askPermission(c); return }
    // Burak Store en sona: kendini güncelleyince kapanır
    Store.download(c.applicationContext, list.sortedBy { it.pkg == c.packageName })
}

private val ICONS = ConcurrentHashMap<String, ImageBitmap>()
private const val ICON_PX = 256

private fun draw(layers: List<Drawable>, adaptive: Boolean): ImageBitmap {
    val b = android.graphics.Bitmap.createBitmap(ICON_PX, ICON_PX, android.graphics.Bitmap.Config.ARGB_8888)
    val cv = ACanvas(b).apply { if (adaptive) drawColor(android.graphics.Color.BLACK) }
    // Uyarlanabilir simgenin yalnızca görünen orta kısmı çizilir
    val pad = if (adaptive) ICON_PX / 4 else 0
    layers.forEach { it.setBounds(-pad, -pad, ICON_PX + pad, ICON_PX + pad); it.draw(cv) }
    return b.asImageBitmap()
}

/** Bildirimlerde kullanılan simge. */
fun iconBitmap(c: Context, pkg: String): android.graphics.Bitmap? = runCatching { (installedIcon(c, pkg) ?: builtInIcon(c, pkg))?.asAndroidBitmap() }.getOrNull()

/** Kurulu uygulamanın ana ekranda görünen simgesi: seçilen simge (Ankara Ulaşım) ve günün simgesi (Takvim) dahil. */
private fun installedIcon(c: Context, pkg: String): ImageBitmap? = runCatching {
    val pm = c.packageManager
    val info = pm.getPackageInfo(pkg, 0)
    val launcher = pm.getLaunchIntentForPackage(pkg)?.component
    val res = launcher?.let { runCatching { pm.getActivityInfo(it, 0).iconResource }.getOrNull() }?.takeIf { it != 0 } ?: info.applicationInfo!!.icon
    ICONS.getOrPut("$pkg/$res/${info.lastUpdateTime}") {
        val d = pm.getResourcesForApplication(pkg).getDrawable(res, null)
        if (d is AdaptiveIconDrawable) draw(listOfNotNull(d.background, d.foreground), true) else draw(listOf(d), false)
    }
}.getOrNull()

/** Kurulu değilse Store'un içine derlenen simge (uyg_<ad>_background/foreground). */
private fun builtInIcon(c: Context, pkg: String): ImageBitmap? = runCatching {
    val ad = pkg.substringAfterLast('.')
    fun d(k: String) = c.resources.getIdentifier("uyg_${ad}_$k", "drawable", c.packageName).takeIf { it != 0 }?.let { c.getDrawable(it) }
    val fg = d("foreground") ?: return@runCatching null
    ICONS.getOrPut(pkg) { draw(listOfNotNull(d("background"), fg), true) }
}.getOrNull()

@Composable
private fun AppIcon(app: App, size: Int) {
    val c = LocalContext.current
    val t = Store.tick.value // kurulum, güncelleme ya da simge değişince yenilensin
    val img = remember(app.pkg, t) { installedIcon(c, app.pkg) ?: builtInIcon(c, app.pkg) }
    val shape = RoundedCornerShape((size * 0.25f).dp)
    if (img != null) Image(img, null, Modifier.size(size.dp).iconEdge(shape))
    else Box(Modifier.size(size.dp).clip(shape).background(Color(app.color)).iconEdge(shape), contentAlignment = Alignment.Center) {
        Text(app.name.take(1), color = Color.White, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold)
    }
}

/** Ekran görüntüleri; dokununca büyür. */
@Composable
private fun Shots(p: Pal, urls: List<String>) {
    var big by remember { mutableStateOf<ImageBitmap?>(null) }
    LazyRow(Modifier.padding(top = 20.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(urls) { u ->
            val c = LocalContext.current
            val img by produceState<ImageBitmap?>(null, u) { value = withContext(Dispatchers.IO) { Store.image(c, u)?.asImageBitmap() } }
            Box(Modifier.size(135.dp, 300.dp).glass(p, RoundedCornerShape(20.dp)).clickable(enabled = img != null) { big = img }) {
                img?.let { Image(it, "Ekran görüntüsü", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
    big?.let { b -> Dialog({ big = null }, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable { big = null }.padding(24.dp), contentAlignment = Alignment.Center) { Image(b, "Ekran görüntüsü", Modifier.fillMaxSize()) }
    } }
}
