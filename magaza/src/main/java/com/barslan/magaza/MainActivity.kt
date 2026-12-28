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
    /** Yedekle'nin "Yeni telefona taşı" ekranından gelen, bu telefonda eksik uygulamalar. */
    private var kur = mutableStateOf<List<App>>(emptyList())
    private fun kurOku(i: Intent) { val l = i.getStringArrayExtra("kur")?.toSet() ?: return; i.removeExtra("kur"); kur.value = CATALOG.filter { it.pkg in l && it.category != "TV" && Store.installed(this, it.pkg) == null } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startTab.intValue = intent.getIntExtra("tab", HOME); kurOku(intent)
        Store.schedule(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { Root(startTab, kur) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startTab.intValue = intent.getIntExtra("tab", startTab.intValue); kurOku(intent)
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
    val known = setOf("İletişim", "Medya", "Araçlar", "Güvenlik", "Verimlilik", "Finans", "Sağlık", "TV", "Oyun")
    val tv = CATALOG.filter { it.category == "TV" || it.pkg == "com.barslan.kumanda" || it.pkg == "com.barslan.yansitma" }
    (listOf(
        of("Arama ve mesajlaşma", "İletişim"),
        of("Müzik, video ve fotoğraf", "Medya"),
        of("Telefonun için araçlar", "Araçlar"),
        of("Güvenlik", "Güvenlik"),
        of("Günlük işlerin", "Verimlilik", "Finans", "Sağlık"),
        Page.Shelf("Televizyon", tv),
        of("Oyunlar", "Oyun"),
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

/** Türkçe harf yazmadan da bulunsun: "muz" -> MüzikTube, "sifre" -> Kasa. */
private fun plain(s: String) = java.text.Normalizer.normalize(s.trim().lowercase(TR).replace('ı', 'i'), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
private fun matches(a: App, q: String) = plain(q).let { k -> listOf(a.name, a.about, a.category).any { plain(it).contains(k) } }

/** Tema seçimi: -1 henüz okunmadı, 0 sistem, 1 açık, 2 koyu. */
private val temaMod = mutableIntStateOf(-1)

@Composable
private fun Root(startTab: MutableIntState, kur: MutableState<List<App>>) {
    val c = LocalContext.current
    if (kur.value.isNotEmpty()) AlertDialog(onDismissRequest = { kur.value = emptyList() }, title = { Text("${kur.value.size} uygulama kurulsun mu?") },
        text = { Text("Eski telefonunda olup burada olmayanlar: " + kur.value.joinToString(", ") { it.name } + ".\n\nHer biri için Android bir kez onay sorabilir. Bitince Yedekle'ye dön, verileri yerleşsin.") },
        confirmButton = { TextButton({ Store.download(c.applicationContext, kur.value); kur.value = emptyList(); startTab.intValue = HOME }) { Text("Kur") } }, dismissButton = { TextButton({ kur.value = emptyList() }) { Text("Vazgeç") } })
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
                        item { IsimSeridi("Burak Store", if (updates.isNotEmpty()) "${updates.size} güncelleme var" else "${CATALOG.size} uygulama, reklamsız", 0xFF4B49D1, 0xFF7E78F2, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) }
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


@Composable
private fun NavPill(p: Pal, haze: HazeState, tab: Int, badge: Int, m: Modifier, set: (Int) -> Unit) {
    Row(m.navigationBarsPadding().padding(horizontal = 28.dp, vertical = 12.dp).fillMaxWidth().widthIn(max = 420.dp)
        .frost(p, haze, RoundedCornerShape(34.dp)).padding(6.dp)) {
        listOf(Triple(Nav.IZGARA, "Uygulamalar", HOME), Triple(Nav.ARA, "Ara", SEARCH), Triple(Nav.INDIRME, "Uygulamalarım", MINE)).forEach { (ic, label, i) ->
            val on = tab == i
            Column(Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).clickable(role = Role.Tab) { set(i) }.padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    Box(Modifier.size(56.dp, 30.dp).clip(CircleShape).background(if (on) p.accent.copy(alpha = 0.20f) else Color.Transparent), contentAlignment = Alignment.Center) {
                        NavIkon(ic, if (on) p.accent else p.muted, 22.dp)
                    }
                    if (i == MINE && badge > 0) Box(Modifier.align(Alignment.TopEnd).height(17.dp).widthIn(min = 17.dp).clip(CircleShape)
                        .background(Color(0xFFD3302A)).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text("$badge", color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(label, Modifier.padding(top = 2.dp), color = if (on) p.ink else p.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun IconBtn(p: Pal, icon: Line, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        LineIcon(icon, p.ink, 23.dp)
    }
}

@Composable
private fun SearchField(p: Pal, query: String, set: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.isEmpty()) runCatching { focus.requestFocus() } }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(52.dp).glass(p, CircleShape).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        LineIcon(Line.SEARCH, p.muted, 21.dp)
        Box(Modifier.padding(start = 12.dp).weight(1f)) {
            if (query.isEmpty()) Text("Uygulama ara", color = p.muted, fontSize = 16.sp)
            BasicTextField(query, set, singleLine = true, textStyle = TextStyle(color = p.ink, fontSize = 16.sp),
                cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth().focusRequester(focus))
        }
        if (query.isNotEmpty()) IconBtn(p, Line.CLOSE, "Temizle") { set("") }
    }
}

// ---- Sayfalar ----
private fun askPermission(c: Context) {
    runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))) }
}

/** İzin ve hata kutuları. */
private fun LazyListScope.notices(p: Pal) {
    item {
        val c = LocalContext.current
        Store.tick.value
        if (!Store.hasPermission(c)) Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().glass(p).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Yükleme izni gerekli", color = p.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("Uygulamaları kurabilmek için bir kez izin ver.", color = p.muted, fontSize = 13.sp)
            }
            Btn(p, "İzin ver", true) { askPermission(c) }
        }
        Store.error.value?.let { e ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(Line.WARNING, p.bad, 20.dp)
                Text(e, Modifier.padding(horizontal = 10.dp, vertical = 12.dp).weight(1f), color = p.ink, fontSize = 13.sp)
                IconBtn(p, Line.CLOSE, "Kapat") { Store.error.value = null }
            }
        }
    }
}

private fun LazyListScope.forYou(p: Pal, updates: List<App>, onUpdates: () -> Unit, open: (App) -> Unit, page: (Page) -> Unit) {
    if (updates.isNotEmpty()) item {
        val c = LocalContext.current
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().glass(p).clickable(onClick = onUpdates).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text("${updates.size} güncelleme hazır", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(updates.joinToString(", ") { it.name }, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Btn(p, "Tümünü güncelle", true) { updateAll(c, updates) }
        }
    }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            items(FEATURED, key = { it.pkg }) { Banner(it) { open(it) } }
        }
    }
    item { Missing(p, open, page) }
    items(SHELVES, key = { it.title }) { s ->
        ShelfHead(p, s.title) { page(s) }
        ShelfPager(p, s.apps, open)
    }
    item { Spacer(Modifier.height(12.dp)) }
}

/** Play Store'daki gibi ekran görüntülü geniş kart. */
@Composable
private fun Banner(app: App, onClick: () -> Unit) {
    val c = LocalContext.current
    val shape = RoundedCornerShape(28.dp)
    // Beyaz yazı her renkte okunsun diye uygulama rengi koyulaştırılır
    val base = lerp(Color(app.color), Color(0xFF0B1230), 0.42f)
    val url = Store.remote[app.pkg]?.shots?.firstOrNull()
    val img by produceState<ImageBitmap?>(null, url) { value = url?.let { u -> withContext(Dispatchers.IO) { Store.image(c, u)?.asImageBitmap() } } }
    Box(Modifier.size(310.dp, 184.dp).clip(shape).background(base).clickable(onClick = onClick)) {
        Box(Modifier.align(Alignment.TopEnd).padding(end = 18.dp).offset(y = 26.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
            val s = RoundedCornerShape(16.dp)
            if (img != null) Image(img!!, null, Modifier.size(104.dp, 226.dp).iconEdge(s), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else AppIcon(app, 104)
        }
        Column(Modifier.width(172.dp).fillMaxHeight().padding(start = 18.dp, top = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            AppIcon(app, 52)
            Column {
                Text(app.name, color = Color.White, fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.about, Modifier.padding(top = 3.dp), color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Telefonda olmayan uygulamalar: büyük simgeli raf. */
@Composable
private fun Missing(p: Pal, open: (App) -> Unit, page: (Page) -> Unit) {
    val c = LocalContext.current
    val t = Store.tick.value
    val list = remember(t) { CATALOG.filter { Store.installed(c, it.pkg) == null && it.category != "TV" } }
    if (list.isEmpty()) return
    ShelfHead(p, "Henüz yüklemediklerin") { page(Page.Shelf("Henüz yüklemediklerin", list)) }
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
        items(list, key = { it.pkg }) { app ->
            Column(Modifier.width(104.dp).clip(RoundedCornerShape(22.dp)).clickable { open(app) }.padding(8.dp)) {
                AppIcon(app, 88)
                Text(app.name, Modifier.padding(top = 8.dp), color = p.ink, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                size(app)?.let { Text(it, color = p.muted, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun ShelfHead(p: Pal, title: String, onClick: () -> Unit) {
    Row(Modifier.padding(top = 14.dp).fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = p.ink, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold)
        LineIcon(Line.NEXT, p.muted, 18.dp)
    }
}

/** Üçer üçer yana kayan cam liste. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfPager(p: Pal, apps: List<App>, open: (App) -> Unit) {
    val state = rememberLazyListState()
    val pages = remember(apps) { apps.chunked(3) }
    LazyRow(state = state, flingBehavior = rememberSnapFlingBehavior(state), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(pages) { page ->
            Column(Modifier.fillParentMaxWidth(if (pages.size == 1) 1f else 0.92f).glass(p).padding(vertical = 6.dp)) {
                page.forEach { AppRow(p, it) { open(it) } }
                // Son sayfa kısa kalırsa panel aynı boyda dursun
                if (pages.size > 1) repeat(3 - page.size) { Spacer(Modifier.height(ROW)) }
            }
        }
    }
}

@Composable
private fun Panel(p: Pal, apps: List<App>, open: (App) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().glass(p).padding(vertical = 6.dp)) {
        apps.forEach { AppRow(p, it) { open(it) } }
    }
}

@Composable
private fun Categories(p: Pal, page: (Page) -> Unit) {
    val cats = remember { CATALOG.groupBy { it.category }.toList().sortedByDescending { it.second.size } }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().glass(p).padding(vertical = 6.dp)) {
        cats.forEach { (k, apps) ->
            Row(Modifier.fillMaxWidth().clickable { page(Page.Shelf(k, apps)) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { LineIcon(catIcon(k), p.accent, 21.dp) }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(k, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("${apps.size} uygulama", color = p.muted, fontSize = 13.sp)
                }
                LineIcon(Line.NEXT, p.muted, 18.dp)
            }
        }
    }
}

private fun LazyListScope.search(p: Pal, query: String, set: (String) -> Unit, open: (App) -> Unit) {
    if (query.isBlank()) {
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CATALOG.map { it.category }.distinct()) { k ->
                    Row(Modifier.height(42.dp).glass(p, CircleShape).clickable { set(k) }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(catIcon(k), p.accent, 17.dp)
                        Text(k, Modifier.padding(start = 8.dp), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        item { Label(p, "Öneriler") }
        item { Panel(p, FEATURED, open) }
    } else {
        val found = CATALOG.filter { matches(it, query) }.sortedByDescending { plain(it.name).contains(plain(query)) }
        item {
            if (found.isEmpty()) Text("\"${query.trim()}\" için uygulama bulunamadı.", Modifier.padding(24.dp), color = p.muted, fontSize = 15.sp)
            else Panel(p, found, open)
        }
    }
}

private fun LazyListScope.mine(p: Pal, updates: List<App>, onCheck: () -> Unit, open: (App) -> Unit) {
    item {
        val c = LocalContext.current
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().glass(p).padding(18.dp)) {
            val ok = updates.isEmpty()
            Row(verticalAlignment = Alignment.CenterVertically) {
                val tone = if (ok) p.good else p.accent
                Box(Modifier.size(46.dp).clip(CircleShape).background(tone.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { LineIcon(if (ok) Line.CHECK else Line.DOWNLOAD, tone, 23.dp) }
                Column(Modifier.padding(start = 14.dp)) {
                    Text(if (ok) "Tüm uygulamaların güncel" else "${updates.size} güncelleme hazır", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    val last = remember(Store.loading.value) { Store.lastCheck(c) }
                    Text(if (last > 0) "Son kontrol: " + android.text.format.DateUtils.getRelativeTimeSpanString(last) else "Henüz kontrol edilmedi", color = p.muted, fontSize = 13.sp)
                }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val checking = Store.loading.value
                Btn(p, if (checking) "Bakılıyor…" else "Kontrol et", false, Modifier.weight(1f)) { if (!checking) onCheck() }
                if (!ok) Btn(p, "Tümünü güncelle", true, Modifier.weight(1f)) { updateAll(c, updates) }
            }
        }
    }
    if (updates.isNotEmpty()) {
        item { Label(p, "Güncellemeler") }
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(p).padding(vertical = 6.dp)) {
                updates.forEach { app ->
                    AppRow(p, app) { open(app) }
                    Store.remote[app.pkg]?.change?.takeIf { it.isNotBlank() }?.let {
                        Text(it, Modifier.padding(start = 84.dp, end = 18.dp, bottom = 12.dp), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    item {
        val c = LocalContext.current
        val t = Store.tick.value
        val list = remember(t, updates) { CATALOG.filter { Store.installed(c, it.pkg) != null && it !in updates } }
        if (list.isNotEmpty()) {
            Label(p, "Yüklü uygulamalar", "${list.size}")
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(p).padding(vertical = 6.dp)) {
                list.forEach { app -> AppRow(p, app, openButton = app.pkg != c.packageName) { open(app) } }
            }
        }
    }
}

@Composable
private fun Label(p: Pal, title: String, sub: String? = null) = Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    sub?.let { Text(it, Modifier.padding(start = 8.dp), color = p.muted, fontSize = 15.sp) }
}

/** Geri düğmeli, kendi camı olan tam sayfa. */
@Composable
private fun Overlay(p: Pal, title: String, back: () -> Unit, content: LazyListScope.() -> Unit) {
    val haze = remember { HazeState() }
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Alttaki sayfaya dokunuş geçmesin
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            Aurora(p)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = status + 64.dp, bottom = nav + 28.dp), content = content)
        }
        Row(Modifier.fillMaxWidth().frost(p, haze, RectangleShape, border = false).statusBarsPadding().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(p, Line.BACK, "Geri", back)
            Text(title, Modifier.padding(start = 4.dp), color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Detail(p: Pal, app: App, back: () -> Unit, open: (App) -> Unit) = Overlay(p, "", back) {
    item {
        val c = LocalContext.current
        val scope = rememberCoroutineScope()
        var yenileniyor by remember { mutableStateOf(false) }
        // Sayfa açılınca ve "Yenile" dokununca güncel katalog alınır
        fun yenile() { if (!yenileniyor) scope.launch { yenileniyor = true; withContext(Dispatchers.IO) { runCatching { Store.fetch(c) } }; yenileniyor = false } }
        LaunchedEffect(app.pkg) { yenile() }
        val r = Store.remote[app.pkg]
        val busy = Store.busy[app.pkg]
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app, 88)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(app.name, color = p.ink, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Burak", Modifier.padding(top = 2.dp), color = p.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Reklamsız", color = p.muted, fontSize = 13.sp)
                }
            }
            if (busy != null && busy != Store.WAIT) DownloadBar(p, app, busy, Modifier.padding(top = 18.dp))
            Row(Modifier.padding(top = 20.dp).fillMaxWidth().glass(p, RoundedCornerShape(22.dp)).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Info(p, r?.versionName?.ifBlank { null } ?: "—", "Sürüm", Modifier.weight(1f))
                Box(Modifier.size(1.dp, 26.dp).background(p.line))
                Info(p, size(app) ?: "—", "Boyut", Modifier.weight(1f))
                Box(Modifier.size(1.dp, 26.dp).background(p.line))
                Info(p, r?.date?.substringBefore(' ')?.ifBlank { null } ?: "—", "Güncellendi", Modifier.weight(1f))
            }
            Store.tick.value
            Row(Modifier.padding(top = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val here = Store.installed(c, app.pkg) != null
                val self = app.pkg == c.packageName
                if (here && !self && busy == null) Btn(p, "Kaldır", false, Modifier.weight(1f)) { Store.uninstall(c, app.pkg) }
                if (!(self && Store.state(c, app) == State.CURRENT)) ActionButton(p, app, Modifier.weight(1f), openFilled = true)
                Btn(p, if (yenileniyor) "Yenileniyor…" else "Yenile", false, Modifier.weight(1f)) { yenile() }
            }
            Store.error.value?.let { Text(it, Modifier.padding(top = 10.dp), color = p.bad, fontSize = 13.sp) }
        }
        if (!r?.shots.isNullOrEmpty()) Shots(p, r!!.shots)
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp).fillMaxWidth().glass(p).padding(18.dp)) {
            Text("Bu uygulama hakkında", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(app.about, Modifier.padding(top = 6.dp), color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)
            r?.change?.takeIf { it.isNotBlank() }?.let {
                HorizontalDivider(Modifier.padding(vertical = 16.dp), color = p.line)
                Text("Yenilikler", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(it, Modifier.padding(top = 6.dp), color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)
            }
        }
    }
    val near = CATALOG.filter { it.category == app.category && it.pkg != app.pkg }
    if (near.isNotEmpty()) {
        item { Label(p, "Benzer uygulamalar") }
        item { ShelfPager(p, near, open) }
    }
}

@Composable
private fun Info(p: Pal, value: String, label: String, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    Text(label, color = p.muted, fontSize = 12.sp)
}

@Composable
private fun Prefs(p: Pal) {
    val c = LocalContext.current
    var auto by remember { mutableStateOf(Store.autoUpdate(c)) }
    var wifi by remember { mutableStateOf(Store.wifiOnly(c)) }
    Column(Modifier.padding(16.dp)) {
        Column(Modifier.fillMaxWidth().glass(p)) {
            SwitchRow(p, "Otomatik güncelle", "Altı saatte bir kontrol eder, yeni sürümleri kendi kurar", auto) { auto = it; Store.setAutoUpdate(c, it) }
            HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = p.line)
            SwitchRow(p, "Yalnızca Wi-Fi'de", "Mobil veri harcamasın", wifi) { wifi = it; Store.setWifiOnly(c, it) }
        }
        Text("Tema", Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp), color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Sistem", "Açık", "Koyu").forEachIndexed { i, ad ->
                FilterChip(selected = temaMod.intValue == i, onClick = {
                    temaMod.intValue = i
                    c.getSharedPreferences("magaza", 0).edit().putInt("tema", i).apply()
                }, label = { Text(ad) }, modifier = Modifier.weight(1f))
            }
        }
        Store.tick.value // ayarlardan dönünce izin durumu yenilensin
        Text("Başka uygulamadayken", Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp), color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.fillMaxWidth().glass(p)) {
            fun go(vararg l: Intent) { l.any { runCatching { c.startActivity(it) }.isSuccess } }
            val pkgUri = android.net.Uri.parse("package:${c.packageName}")
            SwitchRow(p, "Kur penceresi kendiliğinden açılsın", "İndirme bitince hangi uygulamadaysan üstünde açılır", Store.canPopUp(c)) {
                go(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri))
            }
            if (Build.MANUFACTURER.equals("xiaomi", true)) {
                HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = p.line)
                LinkRow(p, "Xiaomi: arka planda pencere izni", "\"Arka planda çalışırken açılır pencere\" iznini aç") {
                    go(Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", c.packageName), Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = p.line)
            LinkRow(p, "Bildirim ayarları", "Kur bildirimi ekranın üstünden insin diye kayan bildirimi aç") {
                go(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName))
            }
        }
        Text("İlk güncellemede Android bir kez \"Güncelle\" onayı isteyebilir. Burak Store'dan kurulan uygulamalar (Android 12 ve üstü) sonraki güncellemelerde onaysız güncellenir.\n\nXiaomi'de otomatik güncellemenin kaçmaması için: Ayarlar › Uygulamalar › Burak Store › Otomatik başlatma'yı aç ve pil kısıtlamasını kaldır.",
            Modifier.padding(8.dp, 16.dp), color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun LinkRow(p: Pal, title: String, sub: String, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(18.dp)) {
    Text(title, color = p.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Text(sub, color = p.muted, fontSize = 13.sp)
}

@Composable
private fun SwitchRow(p: Pal, title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { set(!on) }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = p.muted, fontSize = 13.sp)
        }
        Switch(on, set, colors = SwitchDefaults.colors(checkedTrackColor = p.fill, checkedThumbColor = Color.White,
            uncheckedTrackColor = p.line, uncheckedBorderColor = p.muted.copy(alpha = 0.5f), uncheckedThumbColor = p.muted))
    }
}

// ---- Uygulama satırı ve düğmeler ----
private val ROW: Dp = 76.dp

@Composable
private fun size(app: App): String? = Store.remote[app.pkg]?.size?.takeIf { it > 0 }?.let { android.text.format.Formatter.formatShortFileSize(LocalContext.current, it) }

private fun percent(busy: String) = busy.substringAfter('%', "").toIntOrNull()

private fun loading(busy: String) = busy == "Sırada" || busy.startsWith("İndiriliyor")

/** İndirme çubuğu: dolan çizgi, altında yüzde ve inen miktar. */
@Composable
private fun DownloadBar(p: Pal, app: App, busy: String, m: Modifier = Modifier) {
    val pct = percent(busy)
    val fill by animateFloatAsState((pct ?: 0) / 100f, label = "indirme")
    Column(m.fillMaxWidth()) {
        val bar = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
        if (pct != null) LinearProgressIndicator({ fill }, bar, color = p.accent, trackColor = p.line, drawStopIndicator = {})
        else LinearProgressIndicator(bar, color = p.accent, trackColor = p.line)
        Text(if (pct != null) listOfNotNull("%$pct", Store.amount[app.pkg]).joinToString(" · ") else busy, Modifier.padding(top = 4.dp), color = p.muted, fontSize = 12.sp, maxLines = 1)
    }
}

/** Simge, ad, tek satır bilgi. Düğme yalnızca yapılacak iş varsa görünür; yüklü ve güncelse "Yüklü" yazar. */
@Composable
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

/** Kurulu uygulamanın ana ekranda görünen simgesi: seçilen simge (Durak) ve günün simgesi (Takvim) dahil. */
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
