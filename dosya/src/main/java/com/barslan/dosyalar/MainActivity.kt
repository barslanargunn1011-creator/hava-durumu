@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.barslan.dosyalar

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import android.content.ClipData
import androidx.core.content.FileProvider
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BG = Color(0xFF0D0D10)
private val CARD = Color(0xFF1D1D22)
private val MUTED = Color(0xFF9C9CA6)
private val ACCENT = Color(0xFF8FA8FF)
private val turkish = Locale("tr", "TR")

class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)
    private var request by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = intent?.getStringExtra("open")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = ACCENT, surface = CARD)) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) { Explorer(resumes, request) { request = null } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = intent.getStringExtra("open")
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

/** Başka uygulamalar "dosya seç" dediğinde açılır; seçilen dosyalar o uygulamaya geri verilir. */
class PickActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val multiple = intent?.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) == true
        Toast.makeText(this, if (multiple) "Dosyaya dokun ya da basılı tutup birkaç tane seç" else "Göndermek için bir dosyaya dokun", Toast.LENGTH_SHORT).show()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = ACCENT, surface = CARD)) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) {
                    Explorer(resumes, null, onPick = { files -> deliver(if (multiple) files else files.take(1)) }) {}
                }
            }
        }
    }

    private fun deliver(files: List<File>) {
        val uris = files.mapNotNull { f -> runCatching { FileProvider.getUriForFile(this, "com.barslan.dosyalar.files", f) }.getOrNull() }
        if (uris.isEmpty()) { setResult(RESULT_CANCELED); finish(); return }
        val result = Intent().setData(uris[0]).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val type = contentResolver.getType(uris[0])
        if (type != null) result.setDataAndType(uris[0], type)
        result.clipData = ClipData.newUri(contentResolver, files[0].name, uris[0]).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        setResult(RESULT_OK, result)
        finish()
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

/** Dosya listesinin görünümü; seçim kayıtlı kalır. */
private enum class ViewMode(val title: String, val columns: Int, val icon: Line) {
    LIST("Liste", 1, Line.LIST), COMPACT("Sık liste", 1, Line.LIST_CHECK), GRID("Izgara", 3, Line.GRID), LARGE("Büyük ızgara", 2, Line.PHOTO)
}

private data class Item(val file: File, val dir: Boolean, val modified: Long, val count: Int, val size: Long)

private fun describe(files: List<File>) = files.map {
    val dir = it.isDirectory
    Item(
        it, dir, it.lastModified(),
        if (dir) it.list()?.count { n -> !n.startsWith(".") } ?: 0 else 0,
        if (dir) 0 else it.length()
    )
}

private fun dayTitle(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when {
        day == today -> "Bugün"
        day == today.minusDays(1) -> "Dün"
        else -> day.format(
            DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", turkish)
        )
    }
}

private val HOME_PAGES = listOf("Özet", "Araçlar", "Klasörler")
private const val PAGE_FOLDERS = 2

@Composable
private fun Explorer(resumes: Int, request: String?, onPick: ((List<File>) -> Unit)? = null, onHandled: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = remember { Environment.getExternalStorageDirectory() }
    var allowed by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var tab by remember { mutableIntStateOf(1) }
    var dir by remember { mutableStateOf(root) }
    // Depolama ana ekranı: yana kaydırmalı üç sayfa. Dosya seçerken doğrudan klasörler açılır.
    val pager = rememberPagerState(initialPage = if (onPick != null) PAGE_FOLDERS else 0) { HOME_PAGES.size }
    var kind by remember { mutableStateOf<Kind?>(null) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Item>>(emptyList()) }
    var tvFiles by remember { mutableStateOf<List<File>?>(null) }
    var tvBrowse by remember { mutableStateOf(false) }
    // Gönder ve al ekranı: null kapalı, boş liste genel, dolu liste seçilen dosyalar
    var transfer by remember { mutableStateOf<List<File>?>(null) }
    // Yeniden açılışta (resumes) yeniden kontrol edilir; ZArchiver silinmişse menü ve açılış otomatik değişir.
    val zInstalled = remember(resumes) { zarchiverPackage(context) != null }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var clipboard by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var details by remember { mutableStateOf<Item?>(null) }
    var hiddenOn by remember { mutableStateOf(showHidden) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var creating by remember { mutableStateOf(false) }
    var cleaning by remember { mutableStateOf(false) }
    var usage by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var deletingMany by remember { mutableStateOf(false) }
    var cloud by remember { mutableStateOf(false) }
    var lan by remember { mutableStateOf(false) }
    var archive by remember { mutableStateOf<File?>(null) }
    var viewing by remember { mutableStateOf<File?>(null) }
    val openInApp: (File) -> Unit = { noteOpened(context, it); viewing = it }
    var lanDir by remember { mutableStateOf<File?>(null) }
    // Araçlar ve kasa: null kapalı, boş liste genel, dolu liste seçilen dosyalar
    var tools by remember { mutableStateOf<List<File>?>(null) }
    var vault by remember { mutableStateOf<List<File>?>(null) }
    var collections by remember { mutableStateOf(false) }
    var collection by remember { mutableStateOf<Coll?>(null) }
    var chats by remember { mutableStateOf(false) }
    val viewPrefs = remember { context.getSharedPreferences("gorunum", android.content.Context.MODE_PRIVATE) }
    var view by remember { mutableStateOf(ViewMode.entries.firstOrNull { it.name == viewPrefs.getString("mod", null) } ?: ViewMode.LIST) }
    var oldChats by remember { mutableLongStateOf(0L) }
    var trashBytes by remember { mutableLongStateOf(0L) }
    var snippets by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var sizes by remember { mutableStateOf<Map<Kind, Long>>(emptyMap()) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LaunchedEffect(resumes) { allowed = Environment.isExternalStorageManager() }

    if (!allowed) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            FolderIcon(96.dp)
            Spacer(Modifier.height(16.dp))
            Text("Dosyalarını yönetebilmem için \"Tüm dosyalara erişim\" izni gerekiyor.", color = Color.White)
            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }) { Text("İzin ver") }
        }
        return
    }

    // PDF ve fotoğrafların içini yalnız arama ya da koleksiyon ekranı açıkken okur; kaldığı yerden sürer
    val readInside = searching || collections
    LaunchedEffect(readInside) { if (readInside) TextIndex.update(context, root) }

    LaunchedEffect(request) {
        when (request) {
            "clean" -> cleaning = true
            "downloads" -> {
                cleaning = false; tab = 1; kind = null; searching = false
                dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            }
            "home" -> { cleaning = false; tab = 1; kind = null; dir = root }
            "cloud" -> { cleaning = false; lan = false; cloud = true }
            "lan" -> { cleaning = false; cloud = false; transfer = emptyList() }
        }
        if (request != null) onHandled()
    }

    if (cleaning) {
        Cleaner(root) { cleaning = false; reload++ }
        return
    }
    if (usage) {
        FolderUsage(root) { usage = false }
        return
    }
    if (cloud) { CloudScreen { cloud = false; reload++ }; return }
    tvFiles?.let { list -> TvSendScreen(list) { tvFiles = null; picked = emptySet() }; return }
    if (tvBrowse) { TvFilesScreen { tvBrowse = false; reload++ }; return }
    if (lan) { LanScreen(lanDir ?: if (tab == 1 && kind == null) dir else root) { lan = false; lanDir = null; reload++ }; return }
    transfer?.let { list ->
        TransferScreen(list, onTvSend = { tvFiles = list; transfer = null }, onTvFiles = { tvBrowse = true }, onLan = { lan = true }) { transfer = null; picked = emptySet(); reload++ }
        return
    }
    viewing?.let { f -> FileViewer(f) { viewing = null }; return }
    val openAny: (File) -> Unit = { f ->
        if (isArchive(f)) { if (!openWithZArchiver(context, f)) archive = f } else if (viewerKind(f) != null) openInApp(f) else openFile(context, f)
    }
    val showIn: (File) -> Unit = { d -> collections = false; collection = null; searching = false; query = ""; kind = null; tab = 1; items = emptyList(); dir = d
        if (d == root) scope.launch { pager.scrollToPage(PAGE_FOLDERS) } }
    vault?.let { list -> VaultScreen(list, resumes, onPendingDone = { vault = emptyList(); picked = emptySet() }) { vault = null; reload++ }; return }
    if (archive == null) {
        tools?.let { list -> ToolsScreen(root, list, openAny) { tools = null; picked = emptySet(); reload++ }; return }
        if (chats) { ChatCleaner(root, openAny) { chats = false; reload++ }; return }
        if (collections) { CollectionsScreen(root, collection, { collection = it }, openAny, showIn) { collections = false }; return }
    }
    archive?.let { a ->
        ArchiveScreen(a, onBack = { archive = null }) { out -> archive = null; tools = null; chats = false; collections = false; searching = false; query = ""; kind = null; tab = 1; dir = out; reload++ }
        return
    }

    val indexTick = if (searching) TextIndex.version else 0
    LaunchedEffect(tab, dir, kind, query, searching, reload, resumes, indexTick) {
        loading = true
        if (searching && query.isNotBlank()) delay(300)
        val k = kind
        val d = dir
        items = withContext(Dispatchers.IO) {
            // Son açılanlar: dosyanın açılma zamanı, sıralama ve gün başlıkları için kullanılır
            val openedAt = if (tab == 0) openedFiles(context).associate { it.first.path to it.second } else emptyMap<String, Long>()
            runCatching {
            describe(
                when {
                    searching && query.isNotBlank() -> smartSearch(context, root, query.trim()).also { hits ->
                        snippets = hits.filter { it.snippet.isNotBlank() }.associate { it.file.path to it.snippet } }.map { it.file }
                    searching -> emptyList()
                    tab == 3 -> emptyList()
                    k != null -> findByType(root, k.exts)
                    tab == 0 -> openedAt.keys.map { File(it) }
                    tab == 2 -> { purgeTrash(context, root); trashItems(root) }
                    else -> d.listFiles().orEmpty()
                        .filter { hiddenOk(it.name) && !(d == root && it.name == TRASH_NAME) }
                        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                }
            ).distinctBy { it.file.path }
                .let { list -> if (tab == 0 && k == null && !searching)
                    list.map { it.copy(modified = openedAt[it.file.path] ?: it.modified) }.sortedByDescending { it.modified } else list }
            }.getOrDefault(emptyList())
        }
        loading = false
    }

    fun restoreOne(files: List<File>) {
        busy = true
        scope.launch {
            val failed = withContext(Dispatchers.IO) { files.count { !restoreFromTrash(context, it, root) } }
            busy = false; picked = emptySet()
            toast(if (failed == 0) "Geri yüklendi." else "$failed öge geri yüklenemedi.")
            reload++
        }
    }

    fun go(target: File) {
        items = emptyList()
        dir = target
    }

    val atHome = tab == 1 && dir == root && kind == null && !searching
    val selecting = picked.isNotEmpty()
    LaunchedEffect(dir, kind, tab, searching) { picked = emptySet() }
    BackHandler(enabled = selecting) { picked = emptySet() }
    BackHandler(enabled = atHome && !selecting && onPick == null && pager.currentPage != 0) { scope.launch { pager.animateScrollToPage(0) } }
    // Görünüm, gizli dosyalar ve yeni klasör düğmeleri yalnız dosya listesi görünürken işe yarar
    val listing = !atHome || pager.currentPage == PAGE_FOLDERS
    BackHandler(enabled = !atHome && !selecting) {
        when {
            searching -> { searching = false; query = "" }
            kind != null -> kind = null
            tab == 0 -> tab = 1
            tab == 2 -> tab = 3
            tab == 3 -> tab = 1
            else -> go(dir.parentFile ?: root)
        }
    }
    LaunchedEffect(reload, resumes) {
        withContext(Dispatchers.IO) { runCatching { oldChatBytes(root, 90) to folderBytes(File(root, TRASH_NAME)) }.getOrNull() }?.let { oldChats = it.first; trashBytes = it.second }
    }
    LaunchedEffect(reload, resumes) { sizes = withContext(Dispatchers.IO) { runCatching { categorySizes(root) }.getOrDefault(emptyMap()) } }

    Box(Modifier.fillMaxSize()) {
    Aurora()
    Column(Modifier.fillMaxSize()) {
        if (atHome && !selecting) IsimSeridi("Dosya Yöneticisi", remember(reload, resumes) { runCatching { Formatter.formatShortFileSize(context, android.os.StatFs(root.path).availableBytes) + " boş" }.getOrDefault("Dosyaların tek yerde") }, 0xFF168A3C, 0xFF35B95D, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) { SeritDugme({ searching = true }) { SearchIcon(Color.White, 21.dp) } }
        // Üst çubuk: özet ve araçlarda gereken tek düğme arama, o da şeritte
        if (!atHome || selecting || listing) Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (searching) {
                TextButton(onClick = { searching = false; query = "" }) { Text("‹", fontSize = 28.sp, color = Color.White) }
                TextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Ad, içerik ya da \"dün pdf\"…") }, singleLine = true,
                    modifier = Modifier.weight(1f).glass(RoundedCornerShape(26.dp), elevation = 6.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent
                    )
                )
            } else {
                if (!atHome) {
                    TextButton(onClick = {
                        when {
                            kind != null -> kind = null
                            tab == 0 -> tab = 1
                            tab == 2 -> tab = 3
                            tab == 3 -> tab = 1
                            else -> go(dir.parentFile ?: root)
                        }
                    }) { Text("‹", fontSize = 28.sp, color = Color.White) }
                }
                Spacer(Modifier.weight(1f))
                if (!atHome || selecting) IconBox({ searching = true }) { SearchIcon(Color.White, 24.dp) }
                if (tab != 3 && listing) Box {
                    var choosing by remember { mutableStateOf(false) }
                    IconBox({ choosing = true }) { LineIcon(view.icon, Color.White, 24.dp) }
                    DropdownMenu(choosing, { choosing = false }, shape = RoundedCornerShape(24.dp), containerColor = Color(0xF0262A33), border = BorderStroke(0.8.dp, Color(0x2EFFFFFF))) {
                        ViewMode.entries.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.title, color = if (m == view) ACCENT else Color.White, fontSize = 16.sp) },
                                leadingIcon = { LineIcon(m.icon, if (m == view) ACCENT else Color.White, 22.dp) },
                                trailingIcon = { if (m == view) LineIcon(Line.CHECK, ACCENT, 20.dp) },
                                onClick = { choosing = false; view = m; viewPrefs.edit().putString("mod", m.name).apply() }
                            )
                        }
                    }
                }
                if (tab == 1 && kind == null && dir != root) {
                    // Bu klasörü favorilere ekle / çıkar
                    val fav = remember(dir, reload) { Favorites.has(context, dir) }
                    IconBox({ Favorites.toggle(context, dir); toast(if (fav) "Favorilerden çıkarıldı" else "Favorilere eklendi"); reload++ }) {
                        LineIcon(if (fav) Line.STAR_ON else Line.STAR, if (fav) Color(0xFFFFCC00) else Color.White, 24.dp)
                    }
                }
                if (tab == 1 && listing) {
                    IconBox({ showHidden = !showHidden; hiddenOn = showHidden; reload++ }) {
                        Text(if (hiddenOn) "Gizli✓" else "Gizli", fontSize = 11.sp, color = Color.White, maxLines = 1)
                    }
                }
                if (tab == 1 && kind == null && listing) {
                    IconBox({ creating = true }) { Text("+", fontSize = 28.sp, color = Color.White) }
                }
            }
        }

        if (selecting) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${picked.size} öge seçildi", Modifier.weight(1f), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                var more by remember { mutableStateOf(false) }
                Box {
                    Text(
                        "Daha fazla seç ▾",
                        Modifier.padding(end = 8.dp).clip(RoundedCornerShape(20.dp)).background(CARD)
                            .clickable { more = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = Color.White, fontSize = 14.sp
                    )
                    DropdownMenu(more, { more = false }) {
                        if (items.any { it.dir }) DropdownMenuItem(text = { Text("Tüm klasörler") }, onClick = {
                            more = false; picked = picked + items.filter { it.dir }.map { it.file.path }
                        })
                        items.filter { !it.dir }.map { kindOf(it.file) }.distinct().forEach { k ->
                            DropdownMenuItem(text = { Text("Tüm ${k.title.lowercase()}") }, onClick = {
                                more = false; picked = picked + items.filter { !it.dir && kindOf(it.file) == k }.map { it.file.path }
                            })
                        }
                        DropdownMenuItem(text = { Text("Seçimi tersine çevir") }, onClick = {
                            more = false; picked = items.map { it.file.path }.toSet() - picked
                        })
                    }
                }
                val all = items.isNotEmpty() && picked.size == items.size
                Text(
                    if (all) "Seçimi kaldır" else "Tümünü seç",
                    Modifier.clip(RoundedCornerShape(20.dp)).background(CARD)
                        .clickable { picked = if (all) emptySet() else items.map { it.file.path }.toSet() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    color = Color.White, fontSize = 14.sp
                )
            }
        } else if (!searching) {
            val title = when {
                kind != null -> kind!!.title
                tab == 0 -> "Son açılanlar"
                tab == 2 -> "Silinenler"
                tab == 3 -> "Kategoriler"
                dir == root -> "Depolama"
                else -> dir.name
            }
            if (!atHome) Text(
                title, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
                fontSize = 30.sp, fontWeight = FontWeight.Bold,
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (atHome) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass(RoundedCornerShape(22.dp), elevation = 4.dp).padding(4.dp)) {
                HOME_PAGES.forEachIndexed { i, name ->
                    val on = pager.currentPage == i
                    Text(
                        name, Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                            .background(if (on) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { scope.launch { pager.animateScrollToPage(i) } }.padding(vertical = 9.dp),
                        color = if (on) Color.White else MUTED, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1
                    )
                }
            }
            if (tab == 2) {
                Text(
                    "Öğeler $TRASH_DAYS gün sonra kalıcı olarak silinir.",
                    Modifier.padding(horizontal = 24.dp), fontSize = 13.sp, color = MUTED
                )
            }
            if (tab == 1 && kind == null && dir != root) {
                val path = dir.path.removePrefix(root.path).trim('/').split('/')
                Text(
                    "Dahili depolama › " + path.joinToString(" › "),
                    Modifier.padding(horizontal = 24.dp), fontSize = 13.sp, color = MUTED,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (searching) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("dün", "bu hafta pdf", "büyük video", "apk", "aralık fotoğraf", "zip").forEach { s ->
                Text(s, Modifier.glass(RoundedCornerShape(18.dp), elevation = 3.dp).clickable { query = s }.padding(horizontal = 14.dp, vertical = 7.dp),
                    color = Color.White, fontSize = 13.sp)
            }
        }
        if (searching) IndexStatus()
        if (busy || loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))

        // page: ana ekranın sayfası (0 özet, 1 araçlar, 2 klasörler); diğer ekranlarda null
        val content: LazyListScope.(Int?) -> Unit = { page ->
            if (tab == 3 && !searching) item {
                // Kategoriler: bütün türler, Temizle ve Silinenler
                Kind.entries.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { k ->
                            Column(Modifier.weight(1f).glass(RoundedCornerShape(24.dp), elevation = 6.dp).clickable { items = emptyList(); tab = 1; kind = k }
                                .padding(16.dp)) {
                                KindIcon(k, 44.dp)
                                Text(k.title, Modifier.padding(top = 10.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(Formatter.formatShortFileSize(context, sizes[k] ?: 0L), color = MUTED, fontSize = 13.sp)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                listOf(Triple(Line.TRASH, "Silinenler", "Silinen dosyalar burada bekler") to { tab = 2 },
                    Triple(Line.BROOM, "Temizle", "Türe göre seç, toplu sil, yer aç") to { cleaning = true },
                    Triple(Line.CHART, "Yer analizi", "Klasörlere göre ne kadar yer kaplıyor") to { usage = true }).forEach { (t, action) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).glass(RoundedCornerShape(24.dp), elevation = 6.dp)
                        .clickable(onClick = action).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(t.first, Color.White, 28.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(t.second, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(t.third, color = MUTED, fontSize = 13.sp)
                        }
                        LineIcon(Line.NEXT, MUTED, 20.dp)
                    }
                }
            }
            if (page == 0) {
                item {
                    StorageCard(root, sizes, resumes + reload, context.contentResolver.persistedUriPermissions.count { android.provider.DocumentsContract.isTreeUri(it.uri) })
                    // Yer açma önerisi: eski sohbet dosyaları, çöp kutusu ve kurulum dosyaları
                    val apks = sizes[Kind.APK] ?: 0L
                    val canFree = oldChats + trashBytes + apks
                    if (canFree > 100L * 1024 * 1024) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass(RoundedCornerShape(26.dp)).padding(18.dp)) {
                        Text("${Formatter.formatShortFileSize(context, canFree)} yer açabilirsin", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        listOf(Triple("3 aydan eski WhatsApp ve Telegram dosyaları", oldChats) { chats = true },
                            Triple("Silinenler", trashBytes) { tab = 2 },
                            Triple("Kurulum dosyaları (APK)", apks) { items = emptyList(); kind = Kind.APK }).filter { it.second > 0 }.forEach { (name, bytes, action) ->
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = action).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(name, Modifier.weight(1f), color = Color.White, fontSize = 15.sp)
                                Text(Formatter.formatShortFileSize(context, bytes) + "  ›", color = MUTED, fontSize = 14.sp)
                            }
                        }
                    }
                    val favs = remember(reload, resumes) { Favorites.list(context).filter { it.isDirectory } }
                    if (favs.isNotEmpty()) {
                        Text("Favoriler", color = MUTED, fontSize = 15.sp, modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp))
                        androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(favs.size) { i ->
                                val f = favs[i]
                                Row(Modifier.glass(RoundedCornerShape(20.dp), elevation = 4.dp).clickable { go(f) }.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    LineIcon(Line.STAR_ON, Color(0xFFFFCC00), 16.dp)
                                    Text(f.name, Modifier.padding(start = 8.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                        Text("Tür", color = MUTED, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(
                            if (more) "Daha az ▴" else "Daha fazla ▾", color = ACCENT, fontSize = 15.sp,
                            modifier = Modifier.clickable { more = !more }
                        )
                    }
                    val kinds = Kind.entries.filter { it != Kind.OTHER }.take(if (more) 6 else 4)
                    kinds.chunked(2).forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { k ->
                                Row(
                                    Modifier.weight(1f).glass(RoundedCornerShape(22.dp), elevation = 6.dp)
                                        .clickable { items = emptyList(); kind = k }
                                        .padding(horizontal = 16.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    KindIcon(k, 38.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(k.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (page == 1) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                            .glass(RoundedCornerShape(22.dp), elevation = 6.dp).clickable { cleaning = true }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LineIcon(Line.BROOM, Color.White, 28.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text("Temizle", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("Türe göre seç, toplu sil, yer aç", color = MUTED, fontSize = 13.sp)
                        }
                        LineIcon(Line.NEXT, MUTED, 20.dp)
                    }
                    listOf(
                        Triple(Line.SPARKLE, "Akıllı koleksiyonlar", "Fatura, bilet, garanti, kimlik kendiliğinden ayrılır") to { collections = true },
                        Triple(Line.GEAR, "Araçlar", "PDF, resim ve video işlemleri") to { tools = emptyList() },
                        Triple(Line.CHAT, "Sohbet temizliği", "WhatsApp ve Telegram'ın eski dosyaları") to { chats = true },
                        Triple(Line.LOCK, "Kilitli kasa", "PIN ile saklanan dosyalar") to { vault = emptyList() },
                        Triple(Line.CLOUD, "Bulut hesapları", "Drive, Dropbox, OneDrive tek yerde") to { cloud = true },
                        Triple(Line.SHARE, "Gönder ve al", "Telefon, iPhone, bilgisayar ve TV ile kablosuz aktarım") to { transfer = emptyList() }
                    ).forEach { (t, action) ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                                .glass(RoundedCornerShape(22.dp), elevation = 6.dp).clickable(onClick = action)
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LineIcon(t.first, Color.White, 28.dp)
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(t.second, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(t.third, color = MUTED, fontSize = 13.sp)
                            }
                            LineIcon(Line.NEXT, MUTED, 20.dp)
                        }
                    }
                }
            }
            if (page == null || page == PAGE_FOLDERS) {
            if (!loading && items.isEmpty()) item {
                Text(
                    if (searching && query.isBlank()) "Aramak için bir ad yaz." else if (tab == 0) "Henüz açtığın bir dosya yok." else "Burada bir şey yok.",
                    Modifier.padding(24.dp), color = MUTED
                )
            }
            val grouped = tab == 0 && kind == null && !searching
            val cell: @Composable (Item, Modifier) -> Unit = { entry, modifier ->
                    FileRow(
                        entry, view, modifier,
                        showFolder = grouped || kind != null || searching,
                        root = root,
                        checked = if (selecting) entry.file.path in picked else null,
                        onToggle = {
                            val p = entry.file.path
                            picked = if (p in picked) picked - p else picked + p
                        },
                        onSelectAll = { picked = items.map { it.file.path }.toSet() },
                        onSelectType = {
                            // Aynı türdeki (ör. tüm APK'lar) ya da klasördeyse tüm klasörler
                            val k = if (entry.dir) null else kindOf(entry.file)
                            picked = picked + items.filter { if (k == null) it.dir else !it.dir && kindOf(it.file) == k }.map { it.file.path }
                        },
                        onOpen = {
                            if (entry.dir) {
                                searching = false; query = ""; kind = null; tab = 1; go(entry.file)
                            } else if (onPick != null) onPick(listOf(entry.file))
                            else if (isArchive(entry.file)) {
                                // ZArchiver kuruluysa arşivi orada açar; silinmişse uygulama içi arşiv ekranı kullanılır.
                                if (!openWithZArchiver(context, entry.file)) archive = entry.file
                            } else if (viewerKind(entry.file) != null) openInApp(entry.file)
                            else openFile(context, entry.file)
                        },
                        onShare = { shareFile(context, entry.file) },
                        onTv = if (!entry.file.isDirectory) ({ transfer = listOf(entry.file) }) else null,
                        onCopy = { clipboard = entry.file to false; toast("Hedef klasöre gidip Yapıştır'a bas.") },
                        onMove = { clipboard = entry.file to true; toast("Hedef klasöre gidip Taşı'ya bas.") },
                        onRename = { renaming = entry.file },
                        onDetails = { details = entry },
                        onReveal = if (searching || kind != null || tab == 0) ({ showIn(entry.file.parentFile ?: root) }) else null,
                        onTools = if (!entry.dir && tab != 2 && onPick == null && hasTools(listOf(entry.file))) ({ tools = listOf(entry.file) }) else null,
                        onVault = if (!entry.dir && tab != 2 && onPick == null) ({ vault = listOf(entry.file) }) else null,
                        onDelete = {
                          if (tab == 2) deleting = entry.file else {
                            busy = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { moveToTrash(context, entry.file, root) }
                                busy = false
                                toast(if (ok) "Silinenler'e taşındı." else "Taşınamadı.")
                                reload++
                            }
                          }
                        },
                        onPermanent = { deleting = entry.file },
                        onRestore = if (tab == 2) ({ restoreOne(listOf(entry.file)) }) else null,
                        snippet = if (searching) snippets[entry.file.path] else null,
                        onApple = { lanDir = if (entry.dir) entry.file else entry.file.parentFile; lan = true },
                        onZArchiver = if (!entry.dir && isArchive(entry.file) && zInstalled) ({ openWithZArchiver(context, entry.file) }) else null
                    )
            }
            // Son açılanlar güne göre bölünür; diğer listeler tek parça
            val sections = if (grouped) items.groupBy { dayTitle(it.modified) }.toList() else listOf("" to items)
            sections.forEach { (day, list) ->
                if (day.isNotEmpty()) item(key = "day-$day") {
                    Text(day, Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), color = ACCENT, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                list.chunked(view.columns).forEach { row ->
                    item(key = row[0].file.path) {
                        if (view.columns == 1) cell(row[0], Modifier)
                        else Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { x -> key(x.file.path) { cell(x, Modifier.weight(1f)) } }
                            repeat(view.columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            }
        }
        val listPadding = PaddingValues(top = 8.dp, bottom = 110.dp)
        if (atHome) HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1, userScrollEnabled = !selecting) { page ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding) { content(page) }
        } else LazyColumn(Modifier.weight(1f), contentPadding = listPadding) { content(null) }

        // Kopyalama / taşıma çubuğu
        val board = clipboard
        if (board != null && tab == 1 && kind == null && !searching) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp)
                    .glass(RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(board.first.name, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { clipboard = null }) { Text("Vazgeç", color = MUTED) }
                Button(enabled = !busy, onClick = {
                    busy = true
                    val target = dir
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { paste(board.first, target, board.second) }
                        busy = false
                        if (ok) clipboard = null else toast("İşlem yapılamadı.")
                        reload++
                    }
                }) { Text(if (board.second) "Buraya taşı" else "Yapıştır") }
            }
        }

    }
        // Alt menü: seçim varken işlem çubuğu, yoksa havada süzülen cam sekme kapsülü
        if (selecting && tab == 2) {
            // Silinenler: Galeri'deki gibi iki büyük işlem — Geri yükle / Kalıcı sil
            val chosen = items.filter { it.file.path in picked }
            Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth()
                .glass(RoundedCornerShape(32.dp), strong = true).padding(vertical = 10.dp)) {
                BigAction("Geri yükle", Modifier.weight(1f), !busy, { RestoreIcon(it, 30.dp) }) { restoreOne(chosen.map { it.file }) }
                BigAction("Kalıcı sil", Modifier.weight(1f), !busy, { TrashIcon(it, 30.dp) }) { deletingMany = true }
            }
        } else if (selecting) {
            val chosen = items.filter { it.file.path in picked }
            Row(Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().glass(strong = true).horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { picked = emptySet() }) { LineIcon(Line.CLOSE, BAR, 18.dp); Text("  Vazgeç", color = BAR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                if (onPick != null && chosen.isNotEmpty() && chosen.none { it.dir }) TextButton(onClick = { onPick(chosen.map { it.file }) }) {
                    LineIcon(Line.CHECK, BAR, 18.dp); Text("  Seç (${chosen.size})", color = BAR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(enabled = chosen.none { it.dir }, onClick = { shareFiles(context, chosen.map { it.file }) }) {
                    LineIcon(Line.SHARE, if (chosen.none { it.dir }) BAR else MUTED, 18.dp); Text("  Paylaş", color = if (chosen.none { it.dir }) BAR else MUTED, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                if (chosen.isNotEmpty() && chosen.none { it.dir }) TextButton(onClick = { transfer = chosen.map { it.file } }) {
                    LineIcon(Line.SEND, BAR, 18.dp); Text("  Gönder", color = BAR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                if (tab == 2) TextButton(enabled = !busy, onClick = { restoreOne(chosen.map { it.file }) }) {
                    LineIcon(Line.UNDO, BAR, 18.dp); Text("  Geri yükle", color = BAR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                if (tab != 2) TextButton(enabled = !busy, onClick = {
                    busy = true
                    val list = chosen.map { it.file }
                    val into = list.first().parentFile ?: root
                    scope.launch {
                        val zip = withContext(Dispatchers.IO) { runCatching { compress(list, into) }.getOrNull() }
                        busy = false; picked = emptySet()
                        toast(if (zip != null) "${zip.name} oluşturuldu" else "Sıkıştırılamadı")
                        reload++
                    }
                }) { LineIcon(Line.ZIP, BAR, 18.dp); Text("  ZIP", color = BAR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                val only = chosen.map { it.file }
                if (onPick == null && chosen.none { it.dir } && hasTools(only)) TextButton(onClick = { tools = only }) {
                    LineIcon(Line.GEAR, BAR, 18.dp); Text("  Araçlar", color = BAR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                if (onPick == null && only.isNotEmpty() && chosen.none { it.dir }) TextButton(onClick = { vault = only }) {
                    LineIcon(Line.LOCK, BAR, 18.dp); Text("  Kasa", color = BAR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = { deletingMany = true }) { LineIcon(Line.TRASH, BAR_RED, 18.dp); Text("  Sil", color = BAR_RED, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            }
        } else Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 14.dp).fillMaxWidth()
            .glass(RoundedCornerShape(34.dp), elevation = 14.dp).padding(5.dp)) {
            NavItem("Son açılanlar", tab == 0, Modifier.weight(1f), {
                ClockIcon(it, 24.dp, Color(0xFF26262C))
            }) { tab = 0; kind = null; searching = false; query = "" }
            NavItem("Depolama", tab == 1 && kind == null, Modifier.weight(1f), {
                PhoneIcon(it, 24.dp, Color(0xFF26262C))
            }) {
                if (atHome) scope.launch { pager.animateScrollToPage(0) } else if (tab == 1 && kind == null) go(root)
                tab = 1; kind = null; searching = false; query = ""
            }
            NavItem("Kategoriler", tab == 3 || tab == 2 || kind != null, Modifier.weight(1f), {
                LineIcon(Line.GRID, it, 24.dp)
            }) { tab = 3; kind = null; searching = false; query = "" }
        }
    }

    if (creating) NameDialog("Yeni klasör", "", { creating = false }) { name ->
        creating = false
        if (!File(dir, name).mkdir()) toast("Klasör oluşturulamadı.")
        reload++
    }

    details?.let { d ->
        val f = d.file
        val zone = ZoneId.systemDefault()
        AlertDialog(
            onDismissRequest = { details = null },
            title = { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    DetailLine("Tür", if (d.dir) "Klasör" else kindOf(f).title)
                    DetailLine("Boyut", if (d.dir) "${d.count} öge" else Formatter.formatShortFileSize(context, d.size))
                    DetailLine("Değiştirilme", DateTimeFormatter.ofPattern("d MMMM yyyy HH:mm", turkish)
                        .format(Instant.ofEpochMilli(d.modified).atZone(zone)))
                    DetailLine("Konum", f.parentFile?.absolutePath ?: "-")
                }
            },
            confirmButton = { TextButton(onClick = { details = null }) { Text("Tamam") } }
        )
    }

    renaming?.let { f ->
        NameDialog("Yeniden adlandır", f.name, { renaming = null }) { name ->
            renaming = null
            val target = File(f.parentFile, name)
            if (target.exists() || !f.renameTo(target)) toast("Adlandırılamadı.")
            reload++
        }
    }

    if (deletingMany) {
        val inTrash = tab == 2
        val chosen = items.filter { it.file.path in picked }
        val size = chosen.sumOf { it.size }
        AlertDialog(
            onDismissRequest = { deletingMany = false },
            title = { Text(if (inTrash) "${chosen.size} öge kalıcı olarak silinsin mi?" else "${chosen.size} öge Silinenler'e taşınsın mı?") },
            text = {
                Text(
                    (if (size > 0) "${Formatter.formatShortFileSize(context, size)} yer kullanılıyor. " else "") +
                        (if (inTrash) "Bu işlem geri alınamaz." else "Silinenler klasöründen geri alabilirsiniz.")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deletingMany = false
                    busy = true
                    val list = chosen.map { it.file }
                    scope.launch {
                        val failed = withContext(Dispatchers.IO) {
                            list.count { if (inTrash) !it.deleteRecursively() else !moveToTrash(context, it, root) }
                        }
                        busy = false
                        picked = emptySet()
                        if (failed > 0) toast("$failed öge silinemedi.")
                        reload++
                    }
                }) { Text("Sil", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { deletingMany = false }) { Text("Vazgeç") } }
        )
    }

    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Kalıcı olarak silinsin mi?") },
            text = { Text("${f.name} geri getirilemeyecek.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { f.deleteRecursively() }
                        busy = false
                        if (!ok) toast("Silinemedi.")
                        reload++
                    }
                }) { Text("Sil", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun IconBox(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun NavItem(
    title: String, selected: Boolean, modifier: Modifier,
    icon: @Composable (Color) -> Unit, onClick: () -> Unit
) {
    val color = if (selected) Color.White else MUTED
    val bg by androidx.compose.animation.animateColorAsState(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent, label = "nav")
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon(color)
        Text(title, color = color, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun FileIcon(item: Item, size: Dp, px: Int = 160) {
    if (item.dir) {
        FolderIcon(size)
        return
    }
    val kind = kindOf(item.file)
    if (kind == Kind.APK) {
        val context = LocalContext.current
        val icon by produceState<Bitmap?>(null, item.file.path) {
            value = withContext(Dispatchers.IO) { apkIcon(context, item.file) }
        }
        icon?.let {
            Image(it.asImageBitmap(), null, Modifier.size(size).padding(size * 0.04f))
            return
        }
    }
    if (kind == Kind.IMAGE || kind == Kind.VIDEO) {
        val bitmap by produceState<Bitmap?>(null, item.file.path) {
            value = withContext(Dispatchers.IO) { thumbnail(item.file, kind, px) }
        }
        val b = bitmap
        if (b != null) {
            Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (kind == Kind.VIDEO) Text("▶", color = Color.White, fontSize = 18.sp)
            }
            return
        }
    }
    KindIcon(kind, size)
}

@Composable
private fun FileRow(
    item: Item, view: ViewMode, modifier: Modifier, showFolder: Boolean, root: File, checked: Boolean?, onToggle: () -> Unit,
    onSelectAll: () -> Unit, onSelectType: () -> Unit,
    onOpen: () -> Unit, onShare: () -> Unit, onCopy: () -> Unit,
    onMove: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, onPermanent: () -> Unit,
    onRestore: (() -> Unit)? = null, snippet: String? = null, onApple: (() -> Unit)? = null, onTv: (() -> Unit)? = null,
    onZArchiver: (() -> Unit)? = null, onDetails: () -> Unit = {},
    onReveal: (() -> Unit)? = null, onTools: (() -> Unit)? = null, onVault: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val menuContent: @Composable () -> Unit = {
            // HyperOS 4 tarzı cam menü: üstte dosya özeti, hızlı işlem daireleri, altta sade liste
            DropdownMenu(
                expanded = menu, onDismissRequest = { menu = false },
                modifier = Modifier.width(292.dp), offset = DpOffset((-6).dp, 4.dp),
                shape = RoundedCornerShape(30.dp), containerColor = Color(0xF0262A33),
                tonalElevation = 0.dp, shadowElevation = 22.dp, border = BorderStroke(0.8.dp, Color(0x2EFFFFFF))
            ) {
                fun act(action: () -> Unit) { menu = false; action() }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FileIcon(item, 42.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(item.file.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (item.dir) "${item.count} öge" else Formatter.formatShortFileSize(context, item.size), color = MUTED, fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (!item.dir) QuickAction("Paylaş", { ShareIcon(it, 22.dp) }) { act(onShare) }
                    QuickAction("Kopyala", { CopyIcon(it, 22.dp) }) { act(onCopy) }
                    QuickAction("Taşı", { MoveIcon(it, 22.dp) }) { act(onMove) }
                    QuickAction("Sil", { TrashIcon(it, 22.dp) }, Color(0xFFFF8A80)) { act(onDelete) }
                }
                HorizontalDivider(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), color = Color(0x1FFFFFFF))
                onTv?.let { t -> MenuLine("Gönder: telefon, iPhone, TV", { PhoneIcon(it, 20.dp, Color(0xFF262A33)) }) { act(t) } }
                onZArchiver?.let { z -> MenuLine("ZArchiver ile aç", { ArchiveIcon(it, 20.dp) }) { act(z) } }
                onApple?.takeIf { item.dir }?.let { a -> MenuLine("Klasörü bilgisayarda aç", { PhoneIcon(it, 20.dp, Color(0xFF262A33)) }) { act(a) } }
                onReveal?.let { r -> MenuLine("Klasörde göster", { LineIcon(Line.FOLDER, it, 20.dp) }) { act(r) } }
                onTools?.let { t -> MenuLine("Araçlar", { LineIcon(Line.GEAR, it, 20.dp) }) { act(t) } }
                onVault?.let { v -> MenuLine("Kasaya taşı", { LineIcon(Line.LOCK, it, 20.dp) }) { act(v) } }
                MenuLine("Adı kopyala", { CopyIcon(it, 20.dp) }) { act { copyPlain(context, item.file.name) } }
                MenuLine("Yolu kopyala", { CopyIcon(it, 20.dp) }) { act { copyPlain(context, item.file.absolutePath) } }
                MenuLine("Ayrıntılar", { LineIcon(Line.INFO, it, 20.dp) }) { act(onDetails) }
                MenuLine("Yeniden adlandır", { PencilIcon(it, 20.dp) }) { act(onRename) }
                MenuLine("Seç", { CheckCircleIcon(it, 20.dp) }) { act(onToggle) }
                MenuLine("Tümünü seç", { CheckCircleIcon(it, 20.dp) }) { act(onSelectAll) }
                onRestore?.let { r -> MenuLine("Geri yükle", { RestoreIcon(it, 20.dp) }) { act(r) } }
                MenuLine("Kalıcı sil", { TrashIcon(it, 20.dp) }, Color(0xFFFF7B72)) { act(onPermanent) }
            }
    }
    if (view.columns > 1) {
        FileTile(item, view.columns == 2, checked, modifier, onToggle, onOpen, { menu = true }, menuContent)
        return
    }
    val tight = view == ViewMode.COMPACT
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = if (tight) 1.dp else 3.dp).clip(RoundedCornerShape(if (tight) 14.dp else 20.dp))
            .background(if (checked == true) Color(0x553D7BFF) else Color(0x1AFFFFFF))
            .combinedClickable(onClick = { if (checked != null) onToggle() else onOpen() }, onLongClick = { if (checked != null) onToggle() else menu = true })
            .padding(start = 12.dp, end = 4.dp, top = if (tight) 3.dp else 9.dp, bottom = if (tight) 3.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onToggle)) { FileIcon(item, if (tight) 32.dp else 52.dp) }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            // Dosya adı: büyük, kalın, en çok iki satır
            Text(
                item.file.name, color = Color.White, fontSize = if (tight) 15.sp else 17.sp, fontWeight = FontWeight.SemiBold,
                lineHeight = 21.sp, maxLines = if (tight) 1 else 2, overflow = TextOverflow.Ellipsis
            )
            val date = SimpleDateFormat("dd/MM/yyyy", turkish).format(Date(item.modified))
            val detail = if (item.dir) "${item.count} öge" else Formatter.formatShortFileSize(context, item.size)
            if (!tight) Text("$date  |  $detail", color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
            if (!snippet.isNullOrBlank()) Text(snippet, Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x22A99BFF))
                .padding(horizontal = 8.dp, vertical = 4.dp), color = Color(0xFFD9D4FF), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (showFolder && !tight) {
                val parent = item.file.parentFile?.path?.removePrefix(root.path)?.trim('/').orEmpty()
                Text(
                    "Klasör: " + parent.ifEmpty { "Dahili depolama" }, color = MUTED, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (checked != null) {
            Box(
                Modifier.padding(end = 12.dp).size(26.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (checked) Color(0xFF3D7BFF) else Color.Transparent)
                    .border(2.dp, if (checked) Color(0xFF3D7BFF) else MUTED, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) { if (checked) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        } else Box {
            if (item.dir) {
                TextButton(onClick = onOpen) { Text("›", fontSize = 28.sp, color = MUTED) }
            } else {
                TextButton(onClick = { menu = true }) { LineIcon(Line.DOTS, MUTED, 22.dp) }
            }
            menuContent()
        }
    }
}

/** Izgara görünümündeki kutu: fotoğraf ve videolar kutuyu doldurur, diğerleri simgeyle görünür. */
@Composable
private fun FileTile(
    item: Item, large: Boolean, checked: Boolean?, modifier: Modifier, onToggle: () -> Unit,
    onOpen: () -> Unit, onMenu: () -> Unit, menuContent: @Composable () -> Unit
) {
    val context = LocalContext.current
    val kind = if (item.dir) null else kindOf(item.file)
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(if (checked == true) Color(0x553D7BFF) else Color(0x1AFFFFFF))
            .combinedClickable(onClick = { if (checked != null) onToggle() else onOpen() }, onLongClick = { if (checked != null) onToggle() else onMenu() })
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            val fill = kind == Kind.IMAGE || kind == Kind.VIDEO
            FileIcon(item, if (fill) maxWidth else maxWidth * 0.6f, if (large) 480 else 320)
            if (checked != null) Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (checked) Color(0xFF3D7BFF) else Color(0x99000000)).border(2.dp, if (checked) Color(0xFF3D7BFF) else Color.White, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { if (checked) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            else Box(Modifier.align(Alignment.TopEnd)) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(if (fill) Color(0x66000000) else Color.Transparent).clickable(onClick = onMenu),
                    contentAlignment = Alignment.Center) { LineIcon(Line.DOTS, Color.White, 18.dp) }
                menuContent()
            }
        }
        Text(item.file.name, Modifier.padding(top = 6.dp), color = Color.White, fontSize = if (large) 15.sp else 13.sp, fontWeight = FontWeight.SemiBold,
            lineHeight = 17.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(if (item.dir) "${item.count} öge" else Formatter.formatShortFileSize(context, item.size), color = MUTED, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, color = MUTED, fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && '/' !in name && name.trim() != "." && name.trim() != "..",
                onClick = { onDone(name.trim()) }
            ) { Text("Tamam") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

/** Alt çubuk yazıları: okunur, ama parlak değil. */
private val BAR = Color(0xFFE5E5EA)
private val BAR_RED = Color(0xFFFF7B72)


/** Depolama kartı: animasyonla dolan, türlere göre renkli çubuk. */
@Composable
private fun StorageCard(root: File, sizes: Map<Kind, Long>, tick: Int, clouds: Int) {
    val context = LocalContext.current
    val stat = remember(tick) { android.os.StatFs(root.path) }
    val total = stat.totalBytes.coerceAtLeast(1)
    val used = total - stat.availableBytes
    var start by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { start = false; kotlinx.coroutines.delay(60); start = true }
    val grow by androidx.compose.animation.core.animateFloatAsState(if (start) 1f else 0f,
        androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "bar")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass(RoundedCornerShape(26.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Dahili depolama", color = MUTED, fontSize = 13.sp)
                Text(Formatter.formatShortFileSize(context, used), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            Text("/ " + Formatter.formatShortFileSize(context, total) + "  ·  %" + (used * 100 / total), color = MUTED, fontSize = 13.sp)
        }
        // Türlere göre dilimli çubuk (ağırlıkların toplamı 1)
        val other = (used - sizes.values.sum()).coerceAtLeast(0)
        val parts = Kind.entries.map { (sizes[it] ?: 0L) to it.color } + listOf(other to Color(0xFF6B7280))
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(0x22FFFFFF))) {
            parts.forEach { (bytes, c) ->
                val f = bytes.toFloat() / total
                if (f > 0.002f) Box(Modifier.weight(f * grow + 0.0001f).fillMaxHeight().background(c))
            }
            Spacer(Modifier.weight((1f - parts.sumOf { it.first }.toFloat() / total * grow).coerceAtLeast(0.0001f)))
        }
        Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            (Kind.entries.filter { (sizes[it] ?: 0L) > 0 }.map { it.title to it.color to (sizes[it] ?: 0L) } +
                listOf("Sistem ve diğer" to Color(0xFF6B7280) to (used - sizes.values.sum()).coerceAtLeast(0))).forEach { (tc, v) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(tc.second))
                    Text(" ${tc.first} " + Formatter.formatShortFileSize(context, v), color = MUTED, fontSize = 12.sp)
                }
            }
        }
        Text(if (clouds > 0) "$clouds bağlı bulut klasörü · doluluk oranını bulut uygulaması gösterir" else "Bulut hesaplarını Araçlar sayfasından bağlayabilirsin",
            Modifier.padding(top = 10.dp), color = MUTED, fontSize = 12.sp)
    }
}


/** Simge üstte, yazı altta büyük işlem düğmesi (Galeri'deki çöp kutusu çubuğu ile aynı). */
@Composable
private fun BigAction(title: String, modifier: Modifier, enabled: Boolean, icon: @Composable (Color) -> Unit, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        icon(if (enabled) Color.White else MUTED)
        Text(title, Modifier.padding(top = 4.dp), color = if (enabled) Color(0xFFE5E5EA) else MUTED, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}


/** Menüdeki yuvarlak hızlı işlem düğmesi: cam daire, altında kısa yazı. */
@Composable
private fun QuickAction(label: String, icon: @Composable (Color) -> Unit, tint: Color = Color.White, onClick: () -> Unit) {
    Column(Modifier.width(64.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x1FFFFFFF))
            .border(0.6.dp, Color(0x1AFFFFFF), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) { icon(tint) }
        Text(label, Modifier.padding(top = 5.dp), color = if (tint == Color.White) Color(0xFFE5E5EA) else tint, fontSize = 12.sp, maxLines = 1)
    }
}

/** Menü satırı: yazı solda, simge sağda (HyperOS tarzı). */
@Composable
private fun MenuLine(title: String, icon: @Composable (Color) -> Unit, tint: Color = Color(0xFFE5E5EA), onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = tint, fontSize = 16.sp)
        icon(if (tint == Color(0xFFE5E5EA)) Color(0xFFB8BCC6) else tint)
    }
}

/** Metni panoya kopyalar ve kısa bilgi verir. */
private fun copyPlain(c: android.content.Context, text: String) {
    val cm = c.getSystemService(android.content.ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(android.content.ClipData.newPlainText("Metin", text))
    android.widget.Toast.makeText(c, "Kopyalandı", android.widget.Toast.LENGTH_SHORT).show()
}
