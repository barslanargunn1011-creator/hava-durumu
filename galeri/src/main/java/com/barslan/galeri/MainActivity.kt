@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.barslan.galeri

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.gestures.detectTransformGestures
import kotlin.math.roundToInt
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

open class MainActivity : FragmentActivity() {
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val view = intent?.action == Intent.ACTION_VIEW || intent?.action == "com.android.camera.action.REVIEW"
        val incoming = if (view) intent.data else null
        val type = intent?.type
        ViewPrefs.load(this); AiIndex.load(this); Vault.load(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                    Box(Modifier.safeDrawingPadding()) { Gallery(resumes, incoming, type, false) { finish() } }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

private val permissions = if (Build.VERSION.SDK_INT >= 33) {
    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
} else {
    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun allowed(context: Context): Boolean {
    val list = permissions.toMutableList()
    if (Build.VERSION.SDK_INT >= 34) list.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    return list.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}

private val turkish = Locale("tr", "TR")

@Composable
private fun Gallery(resumes: Int, incoming: Uri?, type: String?, videoMode: Boolean, onExit: () -> Unit) {
    val context = LocalContext.current
    var media by remember { mutableStateOf<List<Media>>(emptyList()) }
    var granted by remember { mutableStateOf(allowed(context)) }
    var tab by remember { mutableIntStateOf(0) }
    val tabPager = rememberPagerState(initialPage = tab) { 2 }
    val tabScope = rememberCoroutineScope()
    LaunchedEffect(tabPager.settledPage) { tab = tabPager.settledPage }
    var album by remember { mutableStateOf<String?>(if (videoMode) "video" else null) }
    var open by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    // Gizli albüm yalnızca parmak izi ile açılır. Ana ekranda yukarıdan aşağı çekilince istenir.
    val activity = context as? FragmentActivity
    // Gizli albüm kilitlenince (uygulama arka plana gidince) o albümü ve açık görüntüleyiciyi kapat
    LaunchedEffect(Vault.unlocked) { if (!Vault.unlocked && album == "vault") { album = null; open = null } }
    // Parmak izi onaylanınca gizli albüm açılır
    LaunchedEffect(Vault.openNow) { if (Vault.openNow) { Vault.openNow = false; album = "vault" } }
    DisposableEffect(activity) {
        Vault.request = { activity?.let { askFingerprint(it) { Vault.unlocked = true; Vault.openNow = true } } }
        onDispose { Vault.request = null }
    }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) Vault.unlocked = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var loaded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Uri>()) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var kind by remember { mutableIntStateOf(0) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Places.version++ }
    val scope = rememberCoroutineScope()
    var handled by remember { mutableStateOf(incoming == null) }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = allowed(context)
        reload++
    }
    LaunchedEffect(Unit) { if (!granted) ask.launch(permissions) }
    LaunchedEffect(resumes, reload) {
        granted = allowed(context)
        if (granted) {
            media = withContext(Dispatchers.IO) { ViewPrefs.sorted(loadMedia(context)) }
            loaded = true
            withContext(Dispatchers.IO) { runCatching { refreshPhotoWidgets(context) } }
        }
    }

    // Sıralama değişince listeyi yeniden diz; fotoğrafları arka planda yapay zekâ ile etiketle
    LaunchedEffect(ViewPrefs.sort) { media = ViewPrefs.sorted(media) }
    LaunchedEffect(loaded, media.size) { if (loaded && media.isNotEmpty()) runCatching { AiIndex.run(context, media) } }
    var viewMenu by remember { mutableStateOf(false) }
    var anilar by remember { mutableStateOf(false) }
    var kolaj by remember { mutableStateOf<List<Media>?>(null) }
    var olustur by remember { mutableStateOf(false) }
    // Kamera ya da başka bir uygulama bir dosya açtırdıysa
    if (incoming != null && !handled) {
        val id = if (incoming.authority == "media") incoming.lastPathSegment?.toLongOrNull() else null
        val found = media.firstOrNull { it.id == id && !it.trashed }
        if (found != null) {
            album = "b:${found.albumId}"
            open = listFor("b:${found.albumId}", media).indexOf(found)
            handled = true
        } else if (!granted || loaded || id == null) {
            BackHandler { onExit() }
            val item = remember { externalMedia(context, incoming, type) }
            Column(Modifier.fillMaxSize()) {
                Text(item.name, Modifier.padding(12.dp), maxLines = 1)
                Box(Modifier.weight(1f)) { if (item.video) VideoPlayer(item) else Zoomable(item) }
            }
        }
        return
    }

    if (!granted) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Fotoğraflarını gösterebilmem için izin gerekiyor.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = { ask.launch(permissions) }) { Text("İzin ver") }
        }
        return
    }

    val live = media.filter { !it.trashed && !Vault.hides(it) }
    if (anilar) { AnilarEkrani(live) { anilar = false; reload++ }; return }
    kolaj?.let { l -> KolajEkrani(l) { ok -> kolaj = null; if (ok) { selected = emptySet(); reload++ } }; return }
    val shown = album?.let { listFor(it, media) } ?: live
    if (open != null && shown.isEmpty()) open = null
    val index = open
    if (index != null && shown.isNotEmpty()) {
        BackHandler { if (incoming != null) onExit() else open = null }
        Viewer(shown, index.coerceAtMost(shown.lastIndex)) { reload++ }
        return
    }

    val selecting = selected.isNotEmpty()
    val resolver = context.contentResolver
    val chosen = media.filter { it.uri in selected }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) selected = emptySet()
        reload++
    }
    fun run(request: PendingIntent) = confirm.launch(IntentSenderRequest.Builder(request.intentSender).build())
    fun toggle(m: Media) { selected = if (m.uri in selected) selected - m.uri else selected + m.uri }
    fun toggleDay(day: List<Media>) {
        val uris = day.map { it.uri }.toSet()
        selected = if (selected.containsAll(uris)) selected - uris else selected + uris
    }
    BackHandler(enabled = selecting || searching) {
        if (selecting) selected = emptySet() else { searching = false; query = "" }
    }

    val currentList = (album?.let { listFor(it, media) } ?: live).filter { KINDS[kind].second(it) }

    @Composable
    fun Header(title: String, back: (() -> Unit)?, subtitle: String? = null, yan: androidx.compose.ui.unit.Dp = 16.dp) {
        Column(Modifier.fillMaxWidth()) {
            if (!selecting && !searching) IsimSeridi(title, subtitle ?: "", 0xFF7443E0, 0xFFE0569A, Modifier.padding(start = yan, end = yan, top = 8.dp, bottom = 8.dp), back) {
                SeritDugme({ searching = true }) { SearchIcon(Color.White) }; SeritDugme({ viewMenu = true }) { LineIcon(Line.DOTS, Color.White, 22.dp) }
            } else Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    selecting -> IconSlot({ selected = emptySet() }) { CloseIcon(Color.White) }
                    back != null -> IconSlot(back) { BackIcon(Color.White) }
                }
                if (searching && !selecting) {
                    TextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text("✦ Ara: kedi, deniz 2024, aralık kar…") },
                        modifier = Modifier.weight(1f).glass(RoundedCornerShape(26.dp), elevation = 6.dp), shape = RoundedCornerShape(26.dp),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent
                        )
                    )
                    IconSlot({ searching = false; query = "" }) { CloseIcon(Color.White) }
                } else {
                    // Sayfanın adı arama ve daha fazla düğmeleriyle aynı hizada
                    Column(Modifier.weight(1f).padding(start = if (back != null || selecting) 8.dp else 14.dp, end = 8.dp)) {
                        Text(if (selecting) "${selected.size} öge seçildi" else title, fontSize = if (back != null || selecting) 25.sp else 33.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null && !selecting) Text(subtitle, color = MUTED, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!selecting) IconSlot({ searching = true }) { SearchIcon(Color.White) }
                    if (!selecting) IconSlot({ viewMenu = true }) { LineIcon(Line.DOTS, Color.White, 22.dp) }
                }
            }
            if (searching && !selecting) {
                // Yapay zekâ araması: öneriler ve tarama durumu
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AI_SUGGESTIONS.forEach { s -> GlassChip(s, query.trim() == s) { query = s } }
                }
                Text(
                    if (AiIndex.total == 0 || AiIndex.indexed >= AiIndex.total) "✦ Yapay zekâ araması hazır · fotoğrafların içindekiler telefonda taranır"
                    else "✦ Fotoğraflar taranıyor: ${AiIndex.indexed} / ${AiIndex.total} · arama tarandıkça gelişir",
                    Modifier.padding(horizontal = 20.dp), color = MUTED, fontSize = 12.sp
                )
            }
            if (tab == 0 || album != null) {
                // Türe göre süz: seçince o türün hepsi tek dokunuşla seçilip silinebilir
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KINDS.forEachIndexed { i, (name, _) ->
                        GlassChip(name, kind == i) { kind = i }
                    }
                }
                if (selecting || kind != 0) {
                    val all = currentList.isNotEmpty() && currentList.all { it.uri in selected }
                    Text(
                        if (all) "Seçimi kaldır" else "Bu türün tümünü seç (${currentList.size})",
                        Modifier.padding(horizontal = 20.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF3D7BFF))
                            .clickable {
                                val uris = currentList.map { it.uri }.toSet()
                                selected = if (all) selected - uris else selected + uris
                            }.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        val key = album
        val filtered = (if (searching && query.isNotBlank()) shown.filter { aiMatch(it, query) } else shown).filter { KINDS[kind].second(it) }
        Box(Modifier.fillMaxSize()) {
            when {
                key == "map" -> PlacesMap(media, onBack = { album = null }) { album = "places" }
                key != null -> {
                    val back = { if (videoMode) onExit() else album = if (key == "places") "map" else null }
                    BackHandler(enabled = !selecting && !searching) { back() }
                    Grid(filtered, selected, { Header(albumTitle(key, media), { back() }, "${shown.size} öge") },
                        ::toggle, ::toggleDay, if (key == "trash") "Çöp kutusu boş." else "Burada bir şey yok.") { open = shown.indexOf(it) }
                }
                else -> HorizontalPager(state = tabPager, modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.Top, userScrollEnabled = !selecting) { page ->
                    if (page == 0) Grid(filtered, selected, { Column { Header("Fotoğraflar", null); if (!selecting && !searching && kind == 0) AnilarKarti(live) { anilar = true } } }, ::toggle, ::toggleDay, "Henüz fotoğraf yok.", onPullDown = {
                        // Ana ekranda yukarıdan aşağı çekilince gizli albüm parmak izi ile açılır
                        if (selected.isEmpty()) { if (Vault.unlocked) album = "vault" else Vault.request?.invoke() }
                    }) {
                        open = live.indexOf(it)
                    } else Albums(media, { Header("Albümler", null, yan = 0.dp) }) {
                        if (it == "map" && android.os.Build.VERSION.SDK_INT >= 29 &&
                            context.checkSelfPermission(android.Manifest.permission.ACCESS_MEDIA_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                            askLocation.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
                        album = it
                    }
                }
            }
        }
        if (selecting) {
            val trash = key == "trash"
            Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth().glass(strong = true).padding(vertical = 10.dp)) {
                if (key == "vault") {
                    ActionItem("Gizlilikten çıkar", Modifier.weight(1f), { PictureIcon(it) }) {
                        Vault.show(context, chosen.map { it.uri }); selected = emptySet()
                    }
                } else if (trash) {
                    ActionItem("Geri yükle", Modifier.weight(1f), { RestoreIcon(it) }) {
                        run(MediaStore.createTrashRequest(resolver, chosen.map { it.uri }, false))
                    }
                    ActionItem("Kalıcı sil", Modifier.weight(1f), { TrashIcon(it) }) {
                        run(MediaStore.createDeleteRequest(resolver, chosen.map { it.uri }))
                    }
                } else {
                    ActionItem("Gönder", Modifier.weight(1f), { ShareIcon(it) }) {
                        val send = Intent(Intent.ACTION_SEND_MULTIPLE)
                            .setType(if (chosen.all { it.video }) "video/*" else if (chosen.none { it.video }) "image/*" else "*/*")
                            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(chosen.map { it.uri }))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, "Gönder"))
                    }
                    ActionItem("Oluştur", Modifier.weight(1f), { LineIcon(Line.GRID, it, 24.dp) }) { olustur = true }
                    val allFav = chosen.isNotEmpty() && chosen.all { it.favorite }
                    ActionItem(if (allFav) "Favoriden çıkar" else "Favori", Modifier.weight(1f), { HeartIcon(it, allFav) }) {
                        run(MediaStore.createFavoriteRequest(resolver, chosen.map { it.uri }, !allFav))
                    }
                    ActionItem("Albüme ekle", Modifier.weight(1f), { AlbumAddIcon(it) }) { adding = true }
                    ActionItem("Gizle", Modifier.weight(1f), { PictureIcon(it) }) {
                        Vault.hide(context, chosen.map { it.uri }); selected = emptySet()
                    }
                    ActionItem("Sil", Modifier.weight(1f), { TrashIcon(it) }) {
                        run(MediaStore.createTrashRequest(resolver, chosen.map { it.uri }, true))
                    }
                }
            }
        } else if (key == null) {
            val altCam = rememberSiviCam()
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).width(250.dp).glass(RoundedCornerShape(32.dp)).padding(6.dp).siviCam(altCam, tab, Color.White, true, false)) {
                NavItem("Fotoğraflar", tab == 0, Modifier.weight(1f).camYer(altCam, 0), { PictureIcon(it) }) { tabScope.launch { tabPager.animateScrollToPage(0) } }
                NavItem("Albümler", tab == 1, Modifier.weight(1f).camYer(altCam, 1), { StackIcon(it) }) { tabScope.launch { tabPager.animateScrollToPage(1) } }
            }
        }
    }

    if (olustur) {
        val fotolar = chosen.filter { !it.video }
        androidx.compose.ui.window.Dialog(onDismissRequest = { olustur = false }) {
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(30.dp), strong = true).padding(20.dp)) {
                Text("Oluştur", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                listOf(Triple(Line.GRID, "Kolaj", "2–$KOLAJ_EN_COK fotoğrafı tek karede birleştir"), Triple(Line.FILE, "PDF", "Her fotoğraf bir sayfa")).forEachIndexed { i, (simge, ad, alt) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable {
                        if (i == 0 && fotolar.size !in 2..KOLAJ_EN_COK) android.widget.Toast.makeText(context, "Kolaj için 2 ile $KOLAJ_EN_COK arasında fotoğraf seç", android.widget.Toast.LENGTH_SHORT).show()
                        else { olustur = false; if (i == 0) kolaj = fotolar else pdfPaylas(context, fotolar.map { it.uri }) }
                    }.padding(vertical = 14.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(simge, Color.White, 26.dp)
                        Column(Modifier.padding(start = 14.dp)) { Text(ad, fontSize = 17.sp, fontWeight = FontWeight.SemiBold); Text(alt, color = MUTED, fontSize = 13.sp) }
                    }
                }
            }
        }
    }

    if (viewMenu) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { viewMenu = false; ViewPrefs.save(context) }) {
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(30.dp), strong = true).padding(20.dp)) {
                Text("Görünüm", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Izgara sütunları", Modifier.padding(top = 16.dp, bottom = 8.dp), color = MUTED, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (2..6).forEach { n -> GlassChip("$n", ViewPrefs.columns == n) { ViewPrefs.columns = n } } }
                Text("Sıralama", Modifier.padding(top = 16.dp, bottom = 8.dp), color = MUTED, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SORT_NAMES.forEachIndexed { i, s -> GlassChip(s, ViewPrefs.sort == i) { ViewPrefs.sort = i } }
                }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Gün başlıkları", Modifier.weight(1f)); Switch(ViewPrefs.days, { ViewPrefs.days = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Yuvarlak köşeli küçük resimler", Modifier.weight(1f)); Switch(ViewPrefs.rounded, { ViewPrefs.rounded = it })
                }
                TextButton(onClick = { viewMenu = false; ViewPrefs.save(context) }, Modifier.align(Alignment.End)) { Text("Tamam") }
            }
        }
    }
    if (adding) {
        val folders = remember(media) {
            live.map { it.folder to it.album }.distinct()
                .filter { it.first.startsWith("DCIM/", true) || it.first.startsWith("Pictures/", true) }
                .sortedBy { it.second.lowercase() }
        }
        var newName by remember { mutableStateOf("") }
        fun copy(folder: String) {
            adding = false
            val items = chosen
            scope.launch {
                val n = withContext(Dispatchers.IO) { copyToFolder(context, items, folder) }
                Toast.makeText(context, "$n öge albüme eklendi.", Toast.LENGTH_SHORT).show()
                selected = emptySet()
                reload++
            }
        }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Albüme ekle") },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(newName, { newName = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Yeni albüm adı") })
                        TextButton(
                            enabled = newName.isNotBlank() && '/' !in newName,
                            onClick = { copy("Pictures/${newName.trim()}") }
                        ) { Text("Oluştur") }
                    }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(folders.size) { i ->
                            val (folder, name) = folders[i]
                            Column(Modifier.fillMaxWidth().clickable { copy(folder) }.padding(vertical = 10.dp)) {
                                Text(name, fontWeight = FontWeight.Bold)
                                Text(folder, fontSize = 12.sp, color = MUTED)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Vazgeç") } }
        )
    }
}

private val MUTED = Color(0xFF9C9CA6)

private val KINDS: List<Pair<String, (Media) -> Boolean>> = listOf(
    "Tümü" to { _ -> true },
    "Fotoğraf" to { m -> !m.video && !isScreenshot(m) && !m.name.endsWith(".gif", true) },
    "Video" to { m -> m.video },
    "Ekran görüntüsü" to { m -> isScreenshot(m) },
    "GIF" to { m -> m.name.endsWith(".gif", true) },
    "WhatsApp" to { m -> m.folder.contains("whatsapp", true) || m.album.contains("whatsapp", true) },
    "Büyük dosyalar" to { m -> m.size > 20L * 1024 * 1024 }
)
private val ACCENT = Color(0xFF9FB4FF)

/** Albüm anahtarları: all, fav, camera, video, shots, trash ya da b:<klasör id>. */
private fun listFor(key: String, media: List<Media>): List<Media> {
    val live = media.filter { !it.trashed && !Vault.hides(it) }
    return when (key) {
        "all" -> live
        "fav" -> live.filter { it.favorite }
        "camera" -> live.filter { it.folder.equals("DCIM/Camera", ignoreCase = true) }
        "video" -> live.filter { it.video }
        "shots" -> live.filter { isScreenshot(it) }
        "vault" -> media.filter { !it.trashed && Vault.hides(it) }
        "trash" -> media.filter { it.trashed }
        "places" -> live.filter { it.id in Places.selection }
        else -> {
            val id = key.removePrefix("b:").toLongOrNull()
            live.filter { it.albumId == id }
        }
    }
}

private fun isScreenshot(m: Media) =
    m.folder.contains("Screenshots", ignoreCase = true) || m.folder.contains("ScreenRecord", ignoreCase = true)

private fun albumTitle(key: String, media: List<Media>) = when (key) {
    "all" -> "Tüm fotoğraflar"
    "fav" -> "Favoriler"
    "camera" -> "Kamera"
    "video" -> "Videolar"
    "shots" -> "Ekran görüntüleri"
    "trash" -> "Çöp kutusu"
    "vault" -> "Gizli"
    "places" -> Places.selectionTitle
    "map" -> "Yerler"
    else -> media.firstOrNull { "b:${it.albumId}" == key }?.album ?: ""
}

/** "Bugün", "Dün", bu yılsa "15 Aralık", eskiyse "15 Aralık 2025". */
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

private fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun Grid(
    list: List<Media>, selected: Set<Uri>, header: @Composable () -> Unit,
    onToggle: (Media) -> Unit, onToggleDay: (List<Media>) -> Unit, empty: String, onPullDown: (() -> Unit)? = null, onOpen: (Media) -> Unit
) {
    val groups = remember(list, ViewPrefs.days, ViewPrefs.sort) {
        if (ViewPrefs.days && ViewPrefs.sort <= 1) list.groupBy { dayTitle(it.date) } else mapOf("" to list)
    }
    val gap = if (ViewPrefs.rounded) 3.dp else 2.dp
    val selecting = selected.isNotEmpty()
    val state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val byKey = remember(list) { list.associateBy { it.uri.toString() } }
    val curSelected by rememberUpdatedState(selected)
    val curToggle by rememberUpdatedState(onToggle)
    val curSelecting by rememberUpdatedState(selecting)
    val curByKey by rememberUpdatedState(byKey)
    val indexByUri = remember(list) { list.withIndex().associate { (i, m) -> m.uri to i } }
    val curIndex by rememberUpdatedState(indexByUri)
    val curList by rememberUpdatedState(list)
    val vc = LocalViewConfiguration.current
    // Parmağın altındaki fotoğrafı bulur (yalnızca görünür hücreler kontrol edilir).
    fun hit(p: Offset): Media? {
        for (info in state.layoutInfo.visibleItemsInfo) {
            val k = info.key as? String ?: continue
            val m = curByKey[k] ?: continue
            if (p.x >= info.offset.x && p.x < info.offset.x + info.size.width &&
                p.y >= info.offset.y && p.y < info.offset.y + info.size.height) return m
        }
        return null
    }
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Fixed(ViewPrefs.columns),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
        contentPadding = PaddingValues(start = if (ViewPrefs.rounded) 4.dp else 0.dp, end = if (ViewPrefs.rounded) 4.dp else 0.dp, bottom = 110.dp),
        modifier = Modifier.then(if (onPullDown != null) Modifier.pullDown({ state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }) { onPullDown?.invoke() } else Modifier).pointerInput(Unit) {
            // Tek bir dokunuş hareketi: parmağın geçtiği fotoğraflar seçilir veya seçimi kaldırılır.
            // Seçim kapalıyken uzun basmak gerekir; seçim açıkken düz kaydırmak yeter.
            // Parmak kalkana kadar aynı hareket sürer, seçim modu açılsa bile sürükleme kesilmez.
            // Sürükleme, başlangıç fotoğrafıyla parmağın şu anki fotoğrafı arasındaki tüm fotoğrafları (ızgara sırasıyla) seçer.
            // Parmak geri çıkınca aralık dışında kalanlar eski hâline döner.
            var anchor = -1
            var want = true
            var base: Set<Uri> = emptySet()
            val applied = HashSet<Uri>()
            var from = 0
            var to = -1
            var lastPos = Offset.Zero
            var auto: Job? = null
            fun setTo(m: Media, target: Boolean) {
                if ((m.uri in applied) != target) {
                    curToggle(m)
                    if (target) applied.add(m.uri) else applied.remove(m.uri)
                }
            }
            fun applyRange(current: Int) {
                val ordered = curList
                val lo = minOf(anchor, current)
                val hi = maxOf(anchor, current)
                for (i in from..to) if (i < lo || i > hi) setTo(ordered[i], ordered[i].uri in base)
                for (i in lo..hi) setTo(ordered[i], want)
                from = lo
                to = hi
            }
            fun startAt(p: Offset) {
                val first = hit(p) ?: return
                anchor = curIndex[first.uri] ?: return
                base = curSelected.toSet()
                applied.clear()
                applied.addAll(base)
                want = first.uri !in base
                from = 0
                to = -1
                applyRange(anchor)
            }
            fun endDrag() {
                auto?.cancel()
                auto = null
                anchor = -1
                applied.clear()
            }
            fun dragTo(p: Offset) {
                lastPos = p
                if (anchor < 0) return
                hit(p)?.let { curIndex[it.uri] }?.let { applyRange(it) }
                val h = state.layoutInfo.viewportSize.height
                val edge = 140f
                if ((p.y < edge || p.y > h - edge) && auto == null) {
                    auto = scope.launch {
                        // Parmak kenarda durdukça liste kayar, seçim de onunla genişler
                        while (true) {
                            val viewport = state.layoutInfo.viewportSize.height
                            val y = lastPos.y
                            if (y >= edge && y <= viewport - edge) break
                            state.scrollBy(if (y < edge) -24f else 24f)
                            hit(lastPos)?.let { curIndex[it.uri] }?.let { applyRange(it) }
                            delay(16)
                        }
                        auto = null
                    }
                }
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val selectingNow = curSelecting
                val deadline = System.currentTimeMillis() + vc.longPressTimeoutMillis
                var dragging = false
                while (true) {
                    val event = if (dragging || selectingNow) awaitPointerEvent() else {
                        withTimeoutOrNull((deadline - System.currentTimeMillis()).coerceAtLeast(1L)) { awaitPointerEvent() }
                    }
                    if (event == null) {
                        // Uzun basma süresi doldu: sürükleme başlar
                        dragging = true
                        startAt(down.position)
                        continue
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (!dragging) {
                        if ((change.position - down.position).getDistance() <= vc.touchSlop) continue
                        // Uzun basmadan kayma: sayfa kaydırılır, seçim yapılmaz
                        if (!selectingNow) break
                        dragging = true
                        startAt(down.position)
                    }
                    change.consume()
                    dragTo(change.position)
                }
                endDrag()
            }
        }
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Text(empty, Modifier.padding(24.dp), color = MUTED)
        }
        groups.forEach { (day, entries) ->
            if (day.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                val sources = entries.map { it.album }.distinct()
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 24.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(day, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    if (!selecting && sources.size <= 2) {
                        Text("  |  ", color = MUTED, fontSize = 18.sp)
                        Text(sources.joinToString(", "), Modifier.weight(1f), color = MUTED, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else Spacer(Modifier.weight(1f))
                    if (selecting) {
                        val all = entries.all { it.uri in selected }
                        Text(
                            if (all) "Seçimi kaldır" else "Tümünü seç",
                            Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF26262C))
                                .clickable { onToggleDay(entries) }.padding(horizontal = 16.dp, vertical = 8.dp),
                            fontSize = 15.sp
                        )
                    }
                }
            }
            items(entries, key = { it.uri.toString() }) { m ->
                val on = m.uri in selected
                Box(
                    // Uzun basmayı öğe değil, üstteki sürükleme hareketi yakalar; öğe basışı tüketmez.
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(if (ViewPrefs.rounded) 8.dp else 0.dp)).combinedClickable(onClick = {
                        if (selecting) onToggle(m) else onOpen(m)
                    }, onLongClick = {
                        // Uzun basınca seçimi yukarıdaki hareket yapar; burada ek bir dokunuş sayılmaz (seçim geri alınmasın)
                    })
                ) {
                    Thumb(m)
                    if (m.video) {
                        Text(
                            "▶ " + duration(m.duration),
                            Modifier.align(Alignment.BottomStart).padding(6.dp),
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 6f))
                        )
                    }
                    if (m.favorite && !selecting) {
                        Text("♥", Modifier.align(Alignment.BottomEnd).padding(6.dp), color = Color.White, fontSize = 14.sp)
                    }
                    if (selecting) {
                        if (on) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                        Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) { CheckCircle(on) }
                    }
                }
            }
        }
    }
}

private data class AlbumCard(val key: String, val title: String, val items: List<Media>, val cover: Media?)

@Composable
private fun Albums(media: List<Media>, header: @Composable () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val sections = remember(media, Vault.ids.size, Places.version) {
        val live = media.filter { !it.trashed && !Vault.hides(it) }
        val main = listOf("all", "fav", "map", "camera", "video", "shots").mapNotNull { key ->
            // Yerler: konumlu fotoğraflar (henüz taranmadıysa kapak son fotoğraf)
            val items = if (key == "map") Places.located(context, media).map { it.first } else listFor(key, media)
            if (items.isEmpty() && key !in setOf("all", "fav", "map")) null
            else AlbumCard(key, albumTitle(key, media), items, items.firstOrNull() ?: if (key == "map") live.firstOrNull { !it.video } else null)
        }
        val buckets = live.groupBy { it.albumId }.values
            .filter { list -> list.first().folder != "DCIM/Camera" && !isScreenshot(list.first()) }
            .map { AlbumCard("b:${it.first().albumId}", it.first().album, it, it.first()) }
        // Kullanıcının oluşturduğu albümler ile uygulama albümleri ayrı
        val mine = buckets.filter {
            val f = it.cover?.folder.orEmpty()
            f.startsWith("Pictures/Gallery/owner", ignoreCase = true) ||
                (f.startsWith("DCIM/", ignoreCase = true) && f.count { c -> c == '/' } == 1) ||
                (f.startsWith("Pictures/", ignoreCase = true) && f.count { c -> c == '/' } == 1)
        }.sortedByDescending { it.cover?.date }
        val others = (buckets - mine.toSet()).sortedByDescending { it.items.size }
        listOf("" to main, "Albümler" to (mine + others)).filter { it.second.isNotEmpty() }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(bottom = 16.dp)) { header() } }
        sections.forEach { (header, cards) ->
            if (header.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color(0xFF26262C))
                    Text(header, Modifier.padding(start = 4.dp, bottom = 8.dp), color = ACCENT, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            items(cards, key = { it.key }) { card ->
                Column(Modifier.clickable { onOpen(card.key) }.padding(bottom = 10.dp)) {
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1C1C22))) {
                        card.cover?.let { Thumb(it) }
                        val badge = when (card.key) { "fav" -> Line.HEART_ON; "trash" -> Line.TRASH; "map" -> Line.LOCATION; else -> if (card.cover?.video == true) Line.PLAY else null }
                        if (badge != null) Box(Modifier.align(Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(Color(0x66000000)).padding(5.dp)) {
                            LineIcon(badge, Color.White, 16.dp)
                        }
                    }
                    Text(
                        card.title, Modifier.padding(top = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text("${card.items.size}", color = MUTED, fontSize = 14.sp)
                }
            }
        }
        // Çöp kutusu en altta, kendi satırında
        item(span = { GridItemSpan(maxLineSpan) }) {
            val trashCount = listFor("trash", media).size
            Row(
                Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp).clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1C1C22)).clickable { onOpen("trash") }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF26262C)), contentAlignment = Alignment.Center) {
                    LineIcon(Line.TRASH, Color.White, 26.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Çöp kutusu", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("$trashCount öge", color = MUTED, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun NavItem(title: String, selected: Boolean, modifier: Modifier, icon: @Composable (Color) -> Unit, onClick: () -> Unit) {
    val color = if (selected) Color.White else MUTED
    Column(
        modifier.clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon(color)
        Text(title, color = color, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun PictureIcon(color: Color) {
    Canvas(Modifier.size(26.dp)) {
        val w = size.width
        drawRoundRect(color, Offset(w * 0.08f, w * 0.16f), Size(w * 0.84f, w * 0.68f), CornerRadius(w * 0.1f), style = Stroke(w * 0.08f))
        drawPath(Path().apply {
            moveTo(w * 0.18f, w * 0.74f); lineTo(w * 0.4f, w * 0.46f); lineTo(w * 0.56f, w * 0.62f)
            lineTo(w * 0.66f, w * 0.52f); lineTo(w * 0.82f, w * 0.74f); close()
        }, color)
    }
}

@Composable
private fun StackIcon(color: Color) {
    Canvas(Modifier.size(26.dp)) {
        val w = size.width
        drawRoundRect(color.copy(alpha = 0.6f), Offset(w * 0.2f, w * 0.1f), Size(w * 0.6f, w * 0.12f), CornerRadius(w * 0.05f))
        drawRoundRect(color, Offset(w * 0.08f, w * 0.28f), Size(w * 0.84f, w * 0.6f), CornerRadius(w * 0.12f))
    }
}

@Composable
private fun Thumb(item: Media) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { thumbnail(context, item.uri) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF222222))) {
        image?.let {
            Image(it.asImageBitmap(), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun Viewer(list: List<Media>, start: Int, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(initialPage = start) { list.size }
    var info by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var wallpaperAsk by remember { mutableStateOf(false) }
    var wallpaperFlags by remember { mutableStateOf<Int?>(null) }
    val item = list[pager.currentPage.coerceIn(0, list.lastIndex)]
    if (editing) { AiEditor(item) { saved -> editing = false; if (saved) onDeleted() }; return }

    // Onayları Android kendisi sorar
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) onDeleted()
    }
    fun run(request: PendingIntent) =
        confirm.launch(IntentSenderRequest.Builder(request.intentSender).build())
    val resolver = context.contentResolver

    var chrome by remember { mutableStateOf(true) }
    // Kırpma ekranı: yerleşim seçilene kadar görüntüleyicinin yerini alır
    wallpaperFlags?.let { flags ->
        WallpaperCrop(
            item.uri, flags,
            onCancel = { wallpaperFlags = null },
            onApply = { bmp -> wallpaperFlags = null; setWallpaper(context, bmp, flags) },
        )
        return
    }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(onTap = { chrome = !chrome })
        }) { page ->
            val m = list[page]
            if (!m.video) {
                Zoomable(m)
            } else if (pager.settledPage == page && !m.trashed) {
                key(m.uri) { VideoPlayer(m) }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Thumb(m)
                    Text("▶", fontSize = 72.sp)
                }
            }
        }
        if (chrome) Column(Modifier.align(Alignment.TopCenter).padding(12.dp).fillMaxWidth().glass(RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(item.name, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(SimpleDateFormat("d MMMM yyyy HH:mm", turkish).format(Date(item.date)) + " · " + item.album, fontSize = 12.sp, color = Color(0xFFBFC3CA), maxLines = 1)
        }
        if (chrome) Row(Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().glass(strong = true).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (item.trashed) {
                ViewerAction("Geri yükle", VIEW_TEXT, { RestoreIcon(it) }) { run(MediaStore.createTrashRequest(resolver, listOf(item.uri), false)) }
                ViewerAction("Kalıcı sil", VIEW_RED, { TrashIcon(it) }) { run(MediaStore.createDeleteRequest(resolver, listOf(item.uri))) }
            } else {
                ViewerAction("Paylaş", VIEW_TEXT, { ShareIcon(it) }) {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType(if (item.video) "video/*" else "image/*")
                        .putExtra(Intent.EXTRA_STREAM, item.uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, "Paylaş"))
                }
                ViewerAction("Favori", VIEW_TEXT, { HeartIcon(it, item.favorite) }) {
                    run(MediaStore.createFavoriteRequest(resolver, listOf(item.uri), !item.favorite))
                }
                if (!item.video) ViewerAction("Düzenle", VIEW_TEXT, { LineIcon(Line.SPARKLE, it, 24.dp) }) { editing = true }
                ViewerAction("Sil", VIEW_RED, { TrashIcon(it) }) { run(MediaStore.createTrashRequest(resolver, listOf(item.uri), true)) }
                // Sağdaki açılır menü: duvar kağıdı, konumsuz paylaşma ve bilgi
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    ViewerButton(Modifier.fillMaxWidth(), "Daha", VIEW_TEXT, { LineIcon(Line.DOTS, it, 22.dp) }) { moreMenu = true }
                    DropdownMenu(
                        expanded = moreMenu,
                        onDismissRequest = { moreMenu = false },
                        containerColor = Color(0xFF1C1C1E),
                    ) {
                        if (!item.video) DropdownMenuItem(
                            text = { Text("Duvar kağıdı olarak ayarla", color = VIEW_TEXT) },
                            leadingIcon = { PictureIcon(VIEW_TEXT) },
                            onClick = { moreMenu = false; wallpaperAsk = true },
                        )
                        if (!item.video) DropdownMenuItem(
                            text = { Text("Konumsuz paylaş", color = VIEW_TEXT) },
                            leadingIcon = { LineIcon(Line.SHIELD, VIEW_TEXT, 24.dp) },
                            onClick = { moreMenu = false; konumsuzPaylas(context, item.uri) },
                        )
                        DropdownMenuItem(
                            text = { Text("Bilgi", color = VIEW_TEXT) },
                            leadingIcon = { LineIcon(Line.INFO, VIEW_TEXT, 24.dp) },
                            onClick = { moreMenu = false; info = true },
                        )
                    }
                }
            }
        }
    }

    if (wallpaperAsk) {
        AlertDialog(
            onDismissRequest = { wallpaperAsk = false },
            confirmButton = { TextButton(onClick = { wallpaperAsk = false }) { Text("Vazgeç") } },
            title = { Text("Duvar kağıdı nereye?") },
            text = {
                Column {
                    listOf(
                        "Ana ekran" to android.app.WallpaperManager.FLAG_SYSTEM,
                        "Kilit ekranı" to android.app.WallpaperManager.FLAG_LOCK,
                        "İkisine birden" to (android.app.WallpaperManager.FLAG_SYSTEM or android.app.WallpaperManager.FLAG_LOCK),
                    ).forEach { (label, flags) ->
                        TextButton(
                            onClick = { wallpaperAsk = false; wallpaperFlags = flags },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(label, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            }
        )
    }

    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            confirmButton = { TextButton(onClick = { info = false }) { Text("Tamam") } },
            title = { Text(item.name) },
            text = {
                Text(
                    "Tarih: ${SimpleDateFormat("d MMMM yyyy HH:mm", turkish).format(Date(item.date))}\n" +
                        "Klasör: ${item.folder}\nBoyut: ${Formatter.formatFileSize(context, item.size)}"
                )
            }
        )
    }
}

@Composable
private fun Zoomable(item: Media) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { fullImage(context, item.uri) }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    // İki parmakla döndürme: yalnızca ekranda çevirir, dosyayı değiştirmez; fotoğraf değişince sıfırlanır
    var angle by remember(item.uri) { mutableFloatStateOf(0f) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    Box(
        Modifier.fillMaxSize().onSizeChanged { box = it }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    // Tek parmak kaydırma, yakınlaştırılmamışken sayfa değiştirir
                    if (event.changes.size > 1) {
                        // İki parmağın birleştiren çizginin açısındaki değişim (derece)
                        val a = event.changes[0]; val b = event.changes[1]
                        val simdi = atan2(b.position.y - a.position.y, b.position.x - a.position.x)
                        val once = atan2(b.previousPosition.y - a.previousPosition.y, b.previousPosition.x - a.previousPosition.x)
                        var fark = Math.toDegrees((simdi - once).toDouble()).toFloat()
                        if (fark > 180f) fark -= 360f
                        if (fark < -180f) fark += 360f
                        angle += fark
                    }
                    if (event.changes.size > 1 || scale > 1f) {
                        scale = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                        offset = if (scale == 1f) Offset.Zero else offset + event.calculatePan()
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    ) {
        image?.let { img ->
            // Döndürülmüş fotoğraf ekrana sığsın diye küçültülür
            val fit = fitForRotation(img.width, img.height, box, angle)
            Image(
                img.asImageBitmap(), item.name,
                Modifier.fillMaxSize().graphicsLayer(
                    scaleX = scale * fit, scaleY = scale * fit, rotationZ = angle,
                    translationX = offset.x, translationY = offset.y
                ),
                contentScale = ContentScale.Fit
            )
        }
    }
}

/** Fotoğrafı [angle] derece döndürünce kutuya sığması için ölçek (en fazla 1). */
private fun fitForRotation(iw: Int, ih: Int, box: IntSize, angle: Float): Float {
    if (box.width == 0 || box.height == 0 || iw == 0 || ih == 0) return 1f
    val bw = box.width.toFloat(); val bh = box.height.toFloat()
    val ia = iw.toFloat() / ih; val ba = bw / bh
    val w = if (ia > ba) bw else bh * ia
    val h = if (ia > ba) bw / ia else bh
    val r = Math.toRadians(angle.toDouble())
    val c = abs(cos(r)).toFloat(); val s = abs(sin(r)).toFloat()
    return minOf(1f, bw / (w * c + h * s), bh / (w * s + h * c))
}

/** Fotoğraf görüntüleyicisinin alt yazıları: okunur, göz yormayan tonlar. */
private val VIEW_TEXT = Color(0xFFE5E5EA)
private val VIEW_RED = Color(0xFFFF7B72)


/** Fotoğraf altındaki büyük işlem kutusu: ikon ve yazı birlikte, eşit genişlikte. */
@Composable
private fun RowScope.ViewerAction(label: String, color: Color, icon: @Composable (Color) -> Unit, onClick: () -> Unit) =
    ViewerButton(Modifier.weight(1f), label, color, icon, onClick)

@Composable
private fun ViewerButton(modifier: Modifier, label: String, color: Color, icon: @Composable (Color) -> Unit, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { icon(color) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Duvar kağıdını ekran oranında kırpar: sürükle ve yakınlaştır, sonra uygula. */
@Composable
private fun WallpaperCrop(uri: Uri, flags: Int, onCancel: () -> Unit, onApply: (android.graphics.Bitmap) -> Unit) {
    val context = LocalContext.current
    BackHandler { onCancel() }
    val src by produceState<android.graphics.Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { decodeWallpaper(context, uri) }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged { box = it }.pointerInput(src, box) {
                detectTransformGestures { _, delta, gesture, _ ->
                    val img = src ?: return@detectTransformGestures
                    zoom = (zoom * gesture).coerceIn(1f, 5f)
                    pan = clampPan(img.width, img.height, box.width.toFloat(), box.height.toFloat(), zoom, pan + delta)
                }
            }
        ) {
            src?.let { img ->
                val s = coverScale(img.width, img.height, size.width, size.height, zoom)
                val left = (size.width - img.width * s) / 2f + pan.x
                val top = (size.height - img.height * s) / 2f + pan.y
                drawImage(
                    img.asImageBitmap(),
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize((img.width * s).roundToInt(), (img.height * s).roundToInt()),
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Vazgeç") }
            Button(
                onClick = {
                    val img = src ?: return@Button
                    val w = box.width; val h = box.height
                    if (w <= 0 || h <= 0) return@Button
                    // Ekranda gördüğün kısmın aynısını ekran çözünürlüğünde çiz
                    val s = coverScale(img.width, img.height, w.toFloat(), h.toFloat(), zoom)
                    val m = android.graphics.Matrix().apply {
                        setScale(s, s)
                        postTranslate((w - img.width * s) / 2f + pan.x, (h - img.height * s) / 2f + pan.y)
                    }
                    val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                    android.graphics.Canvas(out).drawBitmap(img, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                    onApply(out)
                },
                enabled = src != null,
                modifier = Modifier.weight(1f),
            ) { Text("Uygula") }
        }
    }
}

/** Görüntünün ekranı tamamen kaplayacak ölçeği (kırpma) ve yakınlığı. */
private fun coverScale(iw: Int, ih: Int, w: Float, h: Float, zoom: Float): Float = maxOf(w / iw, h / ih) * zoom

/** Kaydırmayı görüntü ekran dışına taşmayacak sınırda tutar. */
private fun clampPan(iw: Int, ih: Int, w: Float, h: Float, zoom: Float, pan: Offset): Offset {
    val s = coverScale(iw, ih, w, h, zoom)
    val mx = maxOf(0f, (iw * s - w) / 2f)
    val my = maxOf(0f, (ih * s - h) / 2f)
    return Offset(pan.x.coerceIn(-mx, mx), pan.y.coerceIn(-my, my))
}

/** Duvar kağıdı için görseli, en uzun kenarı 2400 pikseli geçmeyecek şekilde çözer. */
private fun decodeWallpaper(context: Context, uri: Uri): android.graphics.Bitmap? = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    val largest = maxOf(bounds.outWidth, bounds.outHeight, 1)
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = maxOf(1, largest / 2400) }
    context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

/** Kırpılmış görüntüyü seçilen yere (ana ekran, kilit ekranı veya ikisi) uygular. */
private fun setWallpaper(context: Context, bmp: android.graphics.Bitmap, flags: Int) {
    val main = android.os.Handler(android.os.Looper.getMainLooper())
    val both = android.app.WallpaperManager.FLAG_SYSTEM or android.app.WallpaperManager.FLAG_LOCK
    Thread {
        val msg = runCatching {
            val wm = android.app.WallpaperManager.getInstance(context)
            if (flags == both) {
                runCatching { wm.setBitmap(bmp, null, true, both) }.getOrElse {
                    wm.setBitmap(bmp, null, true, android.app.WallpaperManager.FLAG_SYSTEM)
                }
            } else {
                wm.setBitmap(bmp, null, true, flags)
            }
            "Duvar kağıdı ayarlandı"
        }.getOrElse { "Duvar kağıdı ayarlanamadı" }
        main.post { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    }.start()
}
