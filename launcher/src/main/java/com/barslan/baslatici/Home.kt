@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.barslan.baslatici

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.UserHandle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOST_ID = 4096
private const val REQ_CONFIG = 77
const val BREAK = "#"

class Home : ComponentActivity() {
    lateinit var host: AppWidgetHost
    val tick = mutableIntStateOf(0)
    val homeTap = mutableIntStateOf(0)
    var insertAt = 0
    private var pendingId = -1

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) { Apps.version.value++ }
        override fun onPackageAdded(packageName: String?, user: UserHandle?) { Apps.version.value++ }
        override fun onPackageChanged(packageName: String?, user: UserHandle?) { Apps.version.value++ }
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) { Apps.version.value++ }
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) { Apps.version.value++ }
    }

    private val bind = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) configure(pendingId) else runCatching { host.deleteAppWidgetId(pendingId) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        host = AppWidgetHost(this, HOST_ID)
        runCatching { getSystemService(LauncherApps::class.java).registerCallback(callback) }
        LiveService.start(this)
        setContent { HomeScreen(this) }
    }

    override fun onStart() {
        super.onStart()
        runCatching { host.startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { host.stopListening() }
    }

    override fun onResume() {
        super.onResume()
        tick.intValue++
        LiveService.start(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homeTap.intValue++
    }

    override fun onDestroy() {
        runCatching { getSystemService(LauncherApps::class.java).unregisterCallback(callback) }
        super.onDestroy()
    }

    fun addWidget(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        val ok = runCatching { AppWidgetManager.getInstance(this).bindAppWidgetIdIfAllowed(id, info.provider) }.getOrDefault(false)
        if (ok) configure(id) else {
            bind.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            )
        }
    }

    private fun configure(id: Int) {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        if (info?.configure != null) {
            runCatching { host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null) }
                .onFailure { place(id) }
        } else place(id)
    }

    fun place(id: Int) {
        val p = Prefs(this)
        val l = p.home.toMutableList()
        l.add(insertAt.coerceIn(0, l.size), "w:$id")
        p.home = l
        tick.intValue++
    }

    fun removeWidget(id: Int) {
        if (id >= 0) runCatching { host.deleteAppWidgetId(id) }
        val p = Prefs(this)
        p.home = p.home - "w:$id"
        tick.intValue++
    }

    @Deprecated("Widget yapılandırma sonucu")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CONFIG) {
            if (resultCode == RESULT_OK) place(pendingId) else runCatching { host.deleteAppWidgetId(pendingId) }
        }
    }
}

/* ---------------- Ana ekran öğeleri ---------------- */

sealed class Item { abstract val key: String }
class AppItem(val app: App) : Item() { override val key: String = app.key }
class FolderItem(val folder: Folder, val apps: List<App>) : Item() { override val key: String = "folder:" + folder.id }
class WidgetItem(val id: Int) : Item() { override val key: String = "w:$id" }

private class Placed(val item: Item, val page: Int, val x: Int, val y: Int, val w: Int, val h: Int)

/** Sürükle-bırak durumu. */
class DragCtl {
    var item by mutableStateOf<Item?>(null)
    var from by mutableStateOf("")
    var pos by mutableStateOf(Offset.Zero)
    var moved by mutableStateOf(false)
    private var dist = 0f
    var onStart: (Item, String, Rect) -> Unit = { _, _, _ -> }
    var onMoved: () -> Unit = {}
    var onDrop: () -> Unit = {}

    fun start(i: Item, f: String, r: Rect, o: Offset) {
        item = i; from = f; pos = r.topLeft + o; moved = false; dist = 0f
        onStart(i, f, r)
    }

    fun move(d: Offset) {
        pos += d
        dist += d.getDistance()
        if (!moved && dist > 28f) {
            moved = true
            onMoved()
        }
    }

    fun end() {
        if (item == null) return
        if (moved) onDrop()
        item = null
        moved = false
    }
}

fun Modifier.dragSource(ctl: DragCtl, item: Item, from: String, rect: () -> Rect, onTap: () -> Unit): Modifier = composed {
    val tapS = rememberUpdatedState(onTap)
    val itemS = rememberUpdatedState(item)
    val fromS = rememberUpdatedState(from)
    val rectS = rememberUpdatedState(rect)
    val pressAt = remember { longArrayOf(0L) }
    this
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = { pressAt[0] = SystemClock.uptimeMillis() },
                onTap = { if (SystemClock.uptimeMillis() - pressAt[0] < 420) tapS.value() }
            )
        }
        .pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { o -> ctl.start(itemS.value, fromS.value, rectS.value(), o) },
                onDrag = { ch, d -> ch.consume(); ctl.move(d) },
                onDragEnd = { ctl.end() },
                onDragCancel = { ctl.end() }
            )
        }
}

private fun folderName(apps: List<App>): String {
    val cats = apps.map {
        when (it.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> "Sosyal"
            ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Eğlence"
            ApplicationInfo.CATEGORY_IMAGE -> "Fotoğraf"
            ApplicationInfo.CATEGORY_GAME -> "Oyunlar"
            ApplicationInfo.CATEGORY_NEWS -> "Haberler"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Verimlilik"
            ApplicationInfo.CATEGORY_MAPS -> "Haritalar"
            else -> ""
        }
    }
    return cats.firstOrNull { c -> c.isNotBlank() && cats.count { it == c } == cats.size } ?: "Klasör"
}

@Composable
fun HomeScreen(a: Home) {
    val tick = a.tick.intValue
    val p = remember(tick) { Prefs(a) }
    val cols = p.cols
    val rows = p.rows
    val labels = p.labels
    val themed = p.themed
    val apps by Apps.list.collectAsState()
    val ver by Apps.version.collectAsState()
    LaunchedEffect(themed, ver) { Apps.load(a, themed) }
    LaunchedEffect(Unit) {
        while (true) {
            Weather.refresh(a)
            delay(15 * 60_000L)
        }
    }
    val notifs by Bus.notifs.collectAsState()
    val counts = remember(notifs, p.badges) {
        if (!p.badges) emptyMap() else notifs.groupBy { it.pkg }.mapValues { (_, l) -> l.sumOf { it.num } }
    }

    var order by remember(tick) { mutableStateOf(p.home) }
    var dockKeys by remember(tick) { mutableStateOf(p.dock) }
    var folders by remember(tick) { mutableStateOf(p.folders) }
    LaunchedEffect(apps) {
        if (dockKeys.isEmpty() && apps.isNotEmpty()) {
            dockKeys = Apps.defaultDock(a, apps)
            p.dock = dockKeys
        }
    }

    var edit by remember(tick) { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Pair<Item, Rect>?>(null) }
    var menuFrom by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val drag = remember { DragCtl() }

    val byKey = remember(apps) { apps.associateBy { it.key } }
    val inFolder = remember(folders) { folders.flatMap { it.apps }.toHashSet() }
    val fmap = remember(folders) { folders.associateBy { "folder:" + it.id } }

    // Görünen sıra: kayıtlı sıra + henüz yerleşmemiş uygulamalar (her şey ana ekranda, çekmece yok)
    val ordKeys = remember(apps, order, dockKeys, folders) {
        val dset = dockKeys.toHashSet()
        val seen = HashSet<String>()
        val out = mutableListOf<String>()
        for (k in order) {
            val ok = when {
                k == BREAK -> true
                k.startsWith("w:") -> true
                k.startsWith("folder:") -> fmap[k]?.apps?.any { it in byKey } == true
                else -> k in byKey && k !in dset && k !in inFolder
            }
            if (ok && (k == BREAK || seen.add(k))) out += k
        }
        if (apps.isNotEmpty()) apps.forEach { if (it.key !in seen && it.key !in dset && it.key !in inFolder) out += it.key }
        else out.addAll(order.filter { it !in seen && it != BREAK })
        out
    }

    fun itemOf(k: String): Item? = when {
        k.startsWith("w:") -> k.removePrefix("w:").toIntOrNull()?.let { WidgetItem(it) }
        k.startsWith("folder:") -> fmap[k]?.let { f -> FolderItem(f, f.apps.mapNotNull { byKey[it] }) }
        else -> byKey[k]?.let { AppItem(it) }
    }

    fun save(o: List<String>, d: List<String>, f: List<Folder>) {
        // Tek uygulama kalan klasörü dağıt, boşu sil
        var oo = o.toMutableList()
        val ff = mutableListOf<Folder>()
        for (fd in f) {
            val alive = fd.apps.distinct()
            when {
                alive.size >= 2 -> ff += fd.copy(apps = alive)
                alive.size == 1 -> {
                    val i = oo.indexOf("folder:" + fd.id)
                    if (i >= 0) oo[i] = alive[0] else oo.add(alive[0])
                }
                else -> oo.remove("folder:" + fd.id)
            }
        }
        // Sayfa sonlarını toparla
        val clean = mutableListOf<String>()
        for (k in oo) if (!(k == BREAK && (clean.isEmpty() || clean.last() == BREAK))) clean += k
        while (clean.lastOrNull() == BREAK) clean.removeAt(clean.size - 1)
        order = clean; dockKeys = d; folders = ff
        p.home = clean; p.dock = d; p.folders = ff
    }

    BackHandler(enabled = menu != null || edit || picker || openFolder != null) {
        when {
            menu != null -> menu = null
            picker -> picker = false
            openFolder != null -> openFolder = null
            else -> edit = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val topPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val botPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val cellW = (maxWidth - 12.dp) / cols
        val iconBase = min(cellW * 0.76f, 64.dp)
        val iconDp = iconBase * (p.iconScale / 100f)
        val dockH = iconDp + 26.dp
        val gridH = maxHeight - topPad - botPad - dockH - 12.dp - 20.dp - 8.dp
        val cellH = gridH / rows

        val mgr = remember { AppWidgetManager.getInstance(a) }
        fun spanOf(it: Item): Pair<Int, Int> = when (it) {
            is AppItem -> 1 to 1
            is FolderItem -> if (it.folder.size == 0) 1 to 1 else 2 to 2
            is WidgetItem -> {
                val id = it.id
                if (id < 0) BUILTINS.firstOrNull { b -> b.id == id }?.let { b -> b.cx to b.cy } ?: (2 to 1)
                else {
                    val info = runCatching { mgr.getAppWidgetInfo(id) }.getOrNull()
                    if (info == null) 2 to 1 else {
                        val dm = a.resources.displayMetrics.density
                        var cx = ceil((info.minWidth / dm) / cellW.value).toInt()
                        var cy = ceil((info.minHeight / dm) / cellH.value).toInt()
                        if (Build.VERSION.SDK_INT >= 31) {
                            if (info.targetCellWidth > 0) cx = info.targetCellWidth
                            if (info.targetCellHeight > 0) cy = info.targetCellHeight
                        }
                        cx to cy
                    }
                }
            }
        }.let { (w, h) -> w.coerceIn(1, cols) to h.coerceIn(1, rows) }

        // Izgara yerleşimi: sırayla, ilk boş yere; sığmazsa yeni sayfa
        val layout = remember(ordKeys, cols, rows, cellW, cellH, folders, apps) {
            val out = mutableListOf<Placed>()
            var page = 0
            var grid = Array(rows) { BooleanArray(cols) }
            var any = false
            fun fits(x: Int, y: Int, w: Int, h: Int): Boolean {
                if (x + w > cols || y + h > rows) return false
                for (yy in y until y + h) for (xx in x until x + w) if (grid[yy][xx]) return false
                return true
            }
            for (k in ordKeys) {
                if (k == BREAK) {
                    if (any) { page++; grid = Array(rows) { BooleanArray(cols) }; any = false }
                    continue
                }
                val item = itemOf(k) ?: continue
                val (w, h) = spanOf(item)
                var spot: Pair<Int, Int>? = null
                loop@ for (y in 0 until rows) for (x in 0 until cols) if (fits(x, y, w, h)) { spot = x to y; break@loop }
                if (spot == null) {
                    page++; grid = Array(rows) { BooleanArray(cols) }; spot = 0 to 0
                }
                val (x, y) = spot
                for (yy in y until y + h) for (xx in x until x + w) grid[yy][xx] = true
                any = true
                out += Placed(item, page, x, y, w, h)
            }
            out
        }
        val basePages = (layout.maxOfOrNull { it.page } ?: 0) + 1
        val pageCount = basePages + if (edit || drag.moved) 1 else 0
        val pager = rememberPagerState { pageCount }
        var gridOrigin by remember { mutableStateOf(Offset.Zero) }
        var dockRect by remember { mutableStateOf(Rect.Zero) }
        val dockSlots = remember { HashMap<String, Rect>() }
        val pxW = with(density) { cellW.toPx() }
        val pxH = with(density) { cellH.toPx() }
        val pxIcon = with(density) { iconDp.toPx() }
        val pxTop = with(density) { 6.dp.toPx() }

        fun rectOf(pl: Placed) = Rect(
            Offset(gridOrigin.x + pl.x * pxW, gridOrigin.y + pl.y * pxH),
            Size(pl.w * pxW, pl.h * pxH)
        )

        /** Bırakma noktasının altındaki öğe; "inner" = simgenin tam üstü (klasör yapma). */
        fun targetAt(pos: Offset): Triple<Placed, Boolean, Boolean>? {
            val dragging = drag.item?.key
            val pl = layout.firstOrNull { it.page == pager.currentPage && it.item.key != dragging && rectOf(it).contains(pos) } ?: return null
            val r = rectOf(pl)
            val inner = when (pl.item) {
                is AppItem, is FolderItem -> {
                    val icon = if (pl.w == 1) Rect(Offset(r.center.x - pxIcon / 2, r.top + pxTop), Size(pxIcon, pxIcon)) else r
                    icon.inflate(-pxIcon * 0.12f).contains(pos)
                }
                else -> false
            }
            return Triple(pl, inner, pos.x > r.center.x)
        }

        drag.onStart = { item, from, r ->
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            if (!edit && item !is WidgetItem) { menuFrom = from; menu = item to r }
            if (edit && item is WidgetItem) { /* düzenlemede widget sürüklenir */ }
        }
        drag.onMoved = {
            menu = null
            if (drag.from == "home" || drag.from == "dock") a.insertAt = 0
        }
        drag.onDrop = {
            val item = drag.item
            if (item != null) {
                val k = item.key
                val pos = drag.pos
                val o = ordKeys.toMutableList()
                val d = dockKeys.toMutableList()
                var f = folders.toList()
                val overDock = dockRect.contains(pos)
                val dockHit = if (overDock) dockSlots.entries.firstOrNull { it.value.contains(pos) && it.key != k }?.key else null
                val t = if (overDock) null else targetAt(pos)
                val canDock = item is AppItem
                if (!(overDock && !canDock)) {
                    o.remove(k); d.remove(k)
                    f = f.map { fd -> if (k in fd.apps) fd.copy(apps = fd.apps - k) else fd }
                    when {
                        overDock -> {
                            if (dockHit != null) {
                                val i = d.indexOf(dockHit)
                                if (d.size >= 5) { d[i] = k; o.add(dockHit) } else d.add(if (pos.x > (dockSlots[dockHit]?.center?.x ?: 0f)) i + 1 else i, k)
                            } else if (d.size < 5) d.add(k) else o.add(k)
                        }
                        t != null && t.second && item is AppItem && t.first.item is AppItem -> {
                            val target = (t.first.item as AppItem).app
                            val id = System.currentTimeMillis().toString(36)
                            val i = o.indexOf(target.key)
                            f = f + Folder(id, folderName(listOf(target, item.app)), listOf(target.key, k), 1)
                            if (i >= 0) o[i] = "folder:$id" else o.add("folder:$id")
                        }
                        t != null && t.second && item is AppItem && t.first.item is FolderItem -> {
                            val fid = (t.first.item as FolderItem).folder.id
                            f = f.map { fd -> if (fd.id == fid) fd.copy(apps = fd.apps + k) else fd }
                        }
                        t != null -> {
                            val i = o.indexOf(t.first.item.key)
                            o.add(if (t.third) i + 1 else i, k)
                        }
                        else -> {
                            val pg = pager.currentPage
                            val last = layout.lastOrNull { it.page == pg && it.item.key != k }
                            if (last != null) o.add(o.indexOf(last.item.key) + 1, k)
                            else {
                                // Yeni (boş) sayfa
                                val prevLast = layout.lastOrNull { it.page < pg && it.item.key != k }
                                val at = if (prevLast != null) o.indexOf(prevLast.item.key) + 1 else o.size
                                o.add(at, k); o.add(at, BREAK)
                            }
                        }
                    }
                    save(o, d, f)
                }
                if (openFolder != null && drag.from.startsWith("folder:")) openFolder = null
            }
        }

        LaunchedEffect(a.homeTap.intValue) {
            menu = null; picker = false; edit = false; openFolder = null
            if (pager.currentPage != 0) pager.animateScrollToPage(0)
        }

        // Sürüklerken kenara gelince sayfa değiştir
        val dragging = drag.item != null && drag.moved
        LaunchedEffect(dragging) {
            if (!dragging) return@LaunchedEffect
            val edge = with(density) { 28.dp.toPx() }
            val wpx = with(density) { maxWidth.toPx() }
            var hold = 0
            while (true) {
                delay(100)
                val x = drag.pos.x
                val dir = if (x < edge) -1 else if (x > wpx - edge) 1 else 0
                if (dir != 0) {
                    hold++
                    if (hold >= 6) {
                        hold = 0
                        val to = (pager.currentPage + dir).coerceIn(0, pageCount - 1)
                        if (to != pager.currentPage) pager.animateScrollToPage(to)
                    }
                } else hold = 0
            }
        }

        val hover = if (dragging) targetAt(drag.pos) else null

        Column(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = {
                            scope.launch {
                                delay(60)
                                if (menu == null && drag.item == null) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    edit = true
                                }
                            }
                        },
                        onDoubleTap = {
                            if (Prefs(a).dblTap && !edit) {
                                if (!LockA11y.lock()) LockA11y.ask(a)
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    var total = 0f
                    var startX = 0f
                    detectVerticalDragGestures(
                        onDragStart = { o -> total = 0f; startX = o.x },
                        onDragEnd = { if (total > 140f) expandShade(a, startX > size.width * 0.6f) },
                        onVerticalDrag = { ch, dd -> total += dd; ch.consume() }
                    )
                }
                .padding(top = topPad + 4.dp, bottom = botPad)
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().height(gridH).padding(horizontal = 6.dp)
                    .onGloballyPositioned { gridOrigin = it.boundsInWindow().topLeft },
                beyondViewportPageCount = if (dragging) 6 else 1
            ) { page ->
                Box(Modifier.fillMaxSize()) {
                    layout.filter { it.page == page }.forEach { pl ->
                        val isDragged = drag.item?.key == pl.item.key && drag.moved
                        val hl = hover?.first === pl
                        val rectFn = { rectOf(pl).translate(Offset((page - pager.currentPage) * 0f, 0f)) }
                        Box(
                            Modifier.offset(cellW * pl.x, cellH * pl.y).size(cellW * pl.w, cellH * pl.h)
                                .graphicsLayer { alpha = if (isDragged) 0.25f else 1f }
                        ) {
                            when (val it = pl.item) {
                                is AppItem -> IconCell(
                                    it.app.label, iconDp, labels, counts[it.app.pkg] ?: 0, edit, hl && hover?.second == true,
                                    Modifier.fillMaxSize().dragSource(drag, it, "home", rectFn) {
                                        if (!edit) Apps.launch(a, it.app, view, rectFn().toAndroid())
                                    }
                                ) { m -> Image(it.app.icon, it.app.label, m) }
                                is FolderItem -> if (it.folder.size == 0) {
                                    IconCell(
                                        it.folder.name, iconDp, labels, it.apps.sumOf { ap -> counts[ap.pkg] ?: 0 }, edit, hl && hover?.second == true,
                                        Modifier.fillMaxSize().dragSource(drag, it, "home", rectFn) { if (!edit) openFolder = it.folder.id }
                                    ) { m -> FolderThumb(it.apps, m) }
                                } else {
                                    BigFolder(
                                        it, labels, edit, hl && hover?.second == true, counts,
                                        Modifier.fillMaxSize().dragSource(drag, it, "home", rectFn) { if (!edit) openFolder = it.folder.id },
                                        onApp = { ap -> if (!edit) Apps.launch(a, ap, view, null) },
                                        onOpen = { if (!edit) openFolder = it.folder.id }
                                    )
                                }
                                is WidgetItem -> {
                                    val wm = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 6.dp)
                                    Box(if (it.id < 0) wm.dragSource(drag, it, "home", rectFn) { } else wm) {
                                        if (it.id < 0 && pl.w == 1 && pl.h == 1) {
                                            IconCell(
                                                "%" + Bus.battery.collectAsState().value.level, iconDp, labels, 0, edit, false, Modifier.fillMaxSize()
                                            ) { m -> BuiltinWidget(it.id, m) }
                                        } else if (it.id < 0) BuiltinWidget(it.id, Modifier.fillMaxSize())
                                        else HostedWidget(a, it.id, cellW * pl.w - 12.dp, cellH * pl.h - 12.dp)
                                        if (edit) {
                                            Box(
                                                Modifier.align(Alignment.TopStart).offset((-4).dp, (-4).dp).size(24.dp).clip(CircleShape)
                                                    .background(Color(0xF2FFFFFF)).border(0.5.dp, Color(0x22000000), CircleShape)
                                                    .noRippleClick { a.removeWidget(it.id) },
                                                contentAlignment = Alignment.Center
                                            ) { Glyph("close", 11.dp, Color(0xFF1C1C1E)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Bırakma yeri göstergesi
                    if (hover != null && hover.first.page == page && !hover.second) {
                        val pl = hover.first
                        Box(
                            Modifier.offset(cellW * pl.x + if (hover.third) cellW * pl.w - 3.dp else (-1).dp, cellH * pl.y + 8.dp)
                                .size(4.dp, cellH * pl.h - 16.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f))
                        )
                    }
                }
            }
            // Sayfa noktaları
            Row(Modifier.fillMaxWidth().height(20.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (pageCount > 1) repeat(pageCount) { i ->
                    val cur = pager.currentPage == i
                    Box(
                        Modifier.padding(horizontal = 4.dp).size(if (cur) 7.dp else 6.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = if (cur) 0.95f else 0.4f))
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            // Dock (HyperOS cam görünüm)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(dockH)
                    .clip(RoundedCornerShape(34.dp)).background(Color.White.copy(alpha = 0.18f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(34.dp))
                    .onGloballyPositioned { dockRect = it.boundsInWindow() },
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
            ) {
                dockKeys.mapNotNull { byKey[it] }.forEach { app ->
                    val item = AppItem(app)
                    var r by remember(app.key) { mutableStateOf(Rect.Zero) }
                    DisposableEffect(app.key) { onDispose { dockSlots.remove(app.key) } }
                    val isDragged = drag.item?.key == app.key && drag.moved
                    Box(
                        Modifier.size(iconDp + 8.dp)
                            .onGloballyPositioned { r = it.boundsInWindow(); dockSlots[app.key] = r }
                            .graphicsLayer { alpha = if (isDragged) 0.25f else 1f }
                            .dragSource(drag, item, "dock", { r }) { if (!edit) Apps.launch(a, app, view, r.toAndroid()) },
                        contentAlignment = Alignment.Center
                    ) {
                        Wiggle(edit) {
                            Image(app.icon, app.label, Modifier.size(iconDp).shadow(3.dp, SquircleShape, clip = false))
                        }
                        Badge(counts[app.pkg] ?: 0, Modifier.align(Alignment.TopEnd))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // Düzenleme çubuğu (HyperOS)
        AnimatedVisibility(
            edit && !picker && !dragging, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()
        ) {
            Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                    .navigationBarsPadding().padding(top = 30.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Simgeleri basılı tutup sürükle · üst üste bırakınca klasör olur",
                    color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(bottom = 14.dp)
                )
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    EditButton("Duvar kağıdı") {
                        runCatching { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Duvar kağıdı")) }
                    }
                    EditButton("Widget'lar") {
                        val pg = pager.currentPage
                        val first = layout.firstOrNull { it.page == pg }
                        save(ordKeys, dockKeys, folders)
                        a.insertAt = if (first != null) ordKeys.indexOf(first.item.key).coerceAtLeast(0) else ordKeys.size
                        picker = true
                    }
                    EditButton("Ayarlar") { a.startActivity(Intent(a, SettingsActivity::class.java)) }
                    EditButton("Bitti") { edit = false }
                }
            }
        }

        // Açık klasör
        val of = openFolder?.let { id -> folders.firstOrNull { it.id == id } }
        AnimatedVisibility(of != null, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
            if (of != null) {
                FolderView(
                    of, of.apps.mapNotNull { byKey[it] }, iconDp, counts, drag,
                    hidden = dragging && drag.from == "folder:" + of.id,
                    onLaunch = { ap, r -> Apps.launch(a, ap, view, r.toAndroid()) },
                    onRename = { name -> save(ordKeys, dockKeys, folders.map { if (it.id == of.id) it.copy(name = name) else it }) },
                    onClose = { openFolder = null }
                )
            }
        }

        if (picker) WidgetPicker(a, cols) { picker = false }

        // Uzun basma menüsü
        val m = menu
        AnimatedVisibility(m != null, enter = fadeIn() + scaleIn(initialScale = 0.96f), exit = fadeOut() + scaleOut(targetScale = 0.96f)) {
            if (m != null) {
                val (item, r) = m
                when (item) {
                    is AppItem -> {
                        val app = item.app
                        val inDock = app.key in dockKeys
                        IconMenu(
                            a, app.label, app.icon, app.pkg, r, with(density) { maxWidth.toPx() }, with(density) { maxHeight.toPx() },
                            actions = buildList {
                                if (!inDock && dockKeys.size < 5) add("Dock'a ekle")
                                if (inDock) add("Dock'tan çıkar")
                                if (menuFrom.startsWith("folder:")) add("Klasörden çıkar")
                                add("Uygulama bilgisi")
                                if (!app.system) add("Kaldır")
                                add("Ana ekranı düzenle")
                            },
                            onDismiss = { menu = null }
                        ) { action ->
                            menu = null
                            when (action) {
                                "Dock'a ekle" -> save(ordKeys - app.key, dockKeys + app.key, folders.map { it.copy(apps = it.apps - app.key) })
                                "Dock'tan çıkar" -> save(ordKeys + app.key, dockKeys - app.key, folders)
                                "Klasörden çıkar" -> {
                                    save(ordKeys + app.key, dockKeys, folders.map { it.copy(apps = it.apps - app.key) })
                                }
                                "Uygulama bilgisi" -> Apps.info(a, app.pkg)
                                "Kaldır" -> Apps.uninstall(a, app.pkg)
                                "Ana ekranı düzenle" -> { openFolder = null; edit = true }
                            }
                        }
                    }
                    is FolderItem -> {
                        val fd = item.folder
                        IconMenu(
                            a, fd.name, null, null, r, with(density) { maxWidth.toPx() }, with(density) { maxHeight.toPx() },
                            actions = listOf(
                                "Aç", if (fd.size == 0) "Büyük klasör yap" else "Küçük klasör yap",
                                if (fd.size == 2) "İri simgeli görünüm" else if (fd.size == 1) "3×3 görünüm" else null,
                                "Klasörü dağıt", "Ana ekranı düzenle"
                            ).filterNotNull(),
                            onDismiss = { menu = null }
                        ) { action ->
                            menu = null
                            fun setSize(s: Int) = save(ordKeys, dockKeys, folders.map { if (it.id == fd.id) it.copy(size = s) else it })
                            when (action) {
                                "Aç" -> openFolder = fd.id
                                "Büyük klasör yap" -> setSize(1)
                                "Küçük klasör yap" -> setSize(0)
                                "3×3 görünüm" -> setSize(2)
                                "İri simgeli görünüm" -> setSize(1)
                                "Klasörü dağıt" -> {
                                    val o = ordKeys.toMutableList()
                                    val i = o.indexOf(item.key)
                                    if (i >= 0) { o.removeAt(i); o.addAll(i, fd.apps) } else o.addAll(fd.apps)
                                    save(o, dockKeys, folders.filter { it.id != fd.id })
                                }
                                "Ana ekranı düzenle" -> edit = true
                            }
                        }
                    }
                    else -> {}
                }
            }
        }

        // Sürüklenen simge parmağın altında
        val di = drag.item
        if (di != null && drag.moved) {
            val size = when (di) {
                is WidgetItem -> with(density) { (cellW * 2).toPx() }
                is FolderItem -> if (di.folder.size == 0) pxIcon else with(density) { (cellW * 2 - 24.dp).toPx() }
                else -> pxIcon
            }
            Box(
                Modifier.offset { IntOffset((drag.pos.x - size / 2).roundToInt(), (drag.pos.y - size / 2).roundToInt()) }
                    .size(with(density) { size.toDp() })
                    .graphicsLayer { scaleX = 1.1f; scaleY = 1.1f; alpha = 0.95f }
            ) {
                when (di) {
                    is AppItem -> Image(di.app.icon, null, Modifier.fillMaxSize().shadow(10.dp, SquircleShape, clip = false))
                    is FolderItem -> FolderThumb(di.apps, Modifier.fillMaxSize().shadow(10.dp, RoundedCornerShape(26.dp), clip = false))
                    is WidgetItem -> Box(Modifier.fillMaxSize().clip(WidgetShape).background(Color.White.copy(alpha = 0.35f)))
                }
            }
        }
    }
}

private fun Rect.toAndroid() = android.graphics.Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

@Composable
private fun Wiggle(on: Boolean, content: @Composable () -> Unit) {
    val r = if (on) {
        val t = rememberInfiniteTransition(label = "w")
        t.animateFloat(-2f, 2f, infiniteRepeatable(tween(140, easing = LinearEasing), RepeatMode.Reverse), label = "r").value
    } else 0f
    Box(Modifier.graphicsLayer { rotationZ = r }) { content() }
}

@Composable
fun Badge(n: Int, modifier: Modifier) {
    if (n <= 0) return
    Box(
        modifier.offset(4.dp, (-4).dp).defaultMinSize(minWidth = 20.dp).height(20.dp).clip(CircleShape)
            .background(Color(0xFFFF3B30)).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(if (n > 99) "99+" else n.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp)
    }
}

private val LabelStyle = TextStyle(shadow = SoftShadow, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)

@Composable
private fun IconCell(
    label: String, iconDp: Dp, showLabel: Boolean, badge: Int, edit: Boolean, mergeHover: Boolean,
    modifier: Modifier, image: @Composable (Modifier) -> Unit
) {
    Column(modifier.padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Wiggle(edit) {
                image(
                    Modifier.size(iconDp)
                        .graphicsLayer { val s = if (mergeHover) 1.12f else 1f; scaleX = s; scaleY = s }
                        .shadow(3.dp, SquircleShape, clip = false)
                )
            }
            if (mergeHover) Box(Modifier.matchParentSize().graphicsLayer { scaleX = 1.22f; scaleY = 1.22f }.border(2.dp, Color.White.copy(alpha = 0.9f), SquircleShape))
            Badge(badge, Modifier.align(Alignment.TopEnd))
        }
        if (showLabel) {
            Text(
                label, style = LabelStyle, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 15.sp,
                modifier = Modifier.padding(top = 7.dp, start = 2.dp, end = 2.dp)
            )
        }
    }
}

/** Küçük klasör: cam kare içinde 3×3 minik simge. */
@Composable
fun FolderThumb(apps: List<App>, modifier: Modifier) {
    BoxWithConstraints(modifier.clip(SquircleShape).background(Color.White.copy(alpha = 0.32f)).border(0.6.dp, Color.White.copy(alpha = 0.35f), SquircleShape)) {
        val pad = maxWidth * 0.13f
        val gap = maxWidth * 0.045f
        val s = (maxWidth - pad * 2 - gap * 2) / 3
        Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(gap)) {
            apps.take(9).chunked(3).forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    r.forEach { Image(it.icon, null, Modifier.size(s)) }
                }
            }
        }
    }
}

/** HyperOS büyük klasör (2×2): iri simgelere dokununca uygulama açılır, köşedeki minikler klasörü açar. */
@Composable
private fun BigFolder(
    f: FolderItem, showLabel: Boolean, edit: Boolean, mergeHover: Boolean, counts: Map<String, Int>,
    modifier: Modifier, onApp: (App) -> Unit, onOpen: () -> Unit
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 2.dp), contentAlignment = Alignment.Center) {
            val side = min(maxWidth, maxHeight)
            val n = if (f.folder.size == 2) 3 else 2
            val pad = side * 0.075f
            val gap = side * 0.055f
            val cell = (side - pad * 2 - gap * (n - 1)) / n
            val big = n * n - 1
            val shown = if (f.apps.size <= n * n) f.apps.take(n * n) else f.apps.take(big)
            val rest = if (f.apps.size <= n * n) emptyList() else f.apps.drop(big)
            Wiggle(edit) {
                Box(
                    Modifier.size(side).graphicsLayer { val s = if (mergeHover) 1.05f else 1f; scaleX = s; scaleY = s }
                        .clip(RoundedCornerShape(side * 0.16f)).background(Color.White.copy(alpha = 0.3f))
                        .border(if (mergeHover) 2.dp else 0.6.dp, Color.White.copy(alpha = if (mergeHover) 0.9f else 0.35f), RoundedCornerShape(side * 0.16f))
                        .padding(pad)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        (0 until n).forEach { rr ->
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                (0 until n).forEach { cc ->
                                    val idx = rr * n + cc
                                    Box(Modifier.size(cell)) {
                                        if (idx < shown.size && !(idx == n * n - 1 && rest.isNotEmpty())) {
                                            val ap = shown[idx]
                                            Image(ap.icon, ap.label, Modifier.fillMaxSize().shadow(2.dp, SquircleShape, clip = false).noRippleClick { onApp(ap) })
                                            Badge(counts[ap.pkg] ?: 0, Modifier.align(Alignment.TopEnd).graphicsLayer { scaleX = 0.8f; scaleY = 0.8f })
                                        } else if (rest.isNotEmpty() && idx == n * n - 1) {
                                            val mg = cell * 0.1f
                                            val ms = (cell - mg) / 2
                                            Column(Modifier.fillMaxSize().noRippleClick(onOpen), verticalArrangement = Arrangement.spacedBy(mg)) {
                                                rest.take(4).chunked(2).forEach { r2 ->
                                                    Row(horizontalArrangement = Arrangement.spacedBy(mg)) {
                                                        r2.forEach { Image(it.icon, null, Modifier.size(ms)) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showLabel) Text(f.folder.name, style = LabelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp))
    }
}

/** Açık klasör (HyperOS 4): bulanık koyu arka plan, büyük başlık, cam panel. */
@Composable
private fun FolderView(
    f: Folder, apps: List<App>, iconDp: Dp, counts: Map<String, Int>, drag: DragCtl, hidden: Boolean,
    onLaunch: (App, Rect) -> Unit, onRename: (String) -> Unit, onClose: () -> Unit
) {
    var name by remember(f.id) { mutableStateOf(f.name) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = if (hidden) 0f else 1f }
            .background(Color(0x99000000)).noRippleClick { if (name != f.name) onRename(name); onClose() }
    ) {
        Column(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicTextField(
                name, { name = it }, singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 18.dp)
            )
            LazyVerticalGrid(
                GridCells.Fixed(4),
                Modifier.fillMaxWidth(0.9f).heightIn(max = 520.dp).clip(RoundedCornerShape(34.dp))
                    .background(Color.White.copy(alpha = 0.2f)).border(0.6.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(34.dp))
                    .noRippleClick { },
                contentPadding = PaddingValues(10.dp)
            ) {
                items(apps, key = { it.key }) { ap ->
                    var r by remember { mutableStateOf(Rect.Zero) }
                    val isDragged = drag.item?.key == ap.key && drag.moved
                    IconCell(
                        ap.label, iconDp, true, counts[ap.pkg] ?: 0, false, false,
                        Modifier.padding(bottom = 12.dp).onGloballyPositioned { r = it.boundsInWindow() }
                            .graphicsLayer { alpha = if (isDragged) 0f else 1f }
                            .dragSource(drag, AppItem(ap), "folder:" + f.id, { r }) { onLaunch(ap, r) }
                    ) { m -> Image(ap.icon, ap.label, m) }
                }
            }
        }
    }
}

@Composable
private fun EditButton(label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.noRippleClick(onClick)) {
        Box(Modifier.size(52.dp).glass(CircleShape, 0.28f), contentAlignment = Alignment.Center) {
            when (label) {
                "Bitti" -> Text("✓", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                "Widget'lar" -> Glyph("plus", 22.dp)
                "Ayarlar" -> Text("⚙", color = Color.White, fontSize = 22.sp)
                else -> Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(Color(0xFF7FD3FF), Color(0xFFB59CFF)))))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun HostedWidget(a: Home, id: Int, w: Dp, h: Dp) {
    val info = remember(id) { runCatching { AppWidgetManager.getInstance(a).getAppWidgetInfo(id) }.getOrNull() } ?: return
    AndroidView(
        factory = { _ -> a.host.createView(a, id, info).apply { setPadding(0, 0, 0, 0) } },
        modifier = Modifier.fillMaxSize().clip(WidgetShape),
        update = { v ->
            @Suppress("DEPRECATION")
            v.updateAppWidgetSize(null, w.value.toInt(), h.value.toInt(), w.value.toInt(), h.value.toInt())
        }
    )
}

@Composable
private fun IconMenu(
    a: Home, title: String, icon: ImageBitmap?, pkg: String?, anchor: Rect, screenW: Float, screenH: Float, actions: List<String>,
    onDismiss: () -> Unit, onAction: (String) -> Unit
) {
    val density = LocalDensity.current
    val shortcuts = remember(pkg) { if (pkg == null) emptyList() else Apps.shortcuts(a, pkg).map { it to Apps.shortcutIcon(a, it) } }
    val menuW = with(density) { 236.dp.toPx() }
    val margin = with(density) { 12.dp.toPx() }
    val x = (anchor.left + anchor.width / 2 - menuW / 2).coerceIn(margin, (screenW - menuW - margin).coerceAtLeast(margin))
    val below = anchor.center.y < screenH * 0.55f
    Box(Modifier.fillMaxSize().background(Color(0x40000000)).noRippleClick(onDismiss)) {
        Column(
            Modifier
                .align(if (below) Alignment.TopStart else Alignment.BottomStart)
                .then(
                    if (below) Modifier.offset { IntOffset(x.roundToInt(), (anchor.bottom + 12f).roundToInt()) }
                    else Modifier.offset { IntOffset(x.roundToInt(), -(screenH - anchor.top + 12f).roundToInt()) }
                )
                .width(236.dp)
                .shadow(16.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF7FFFFFF))
                .noRippleClick { }
                .padding(vertical = 6.dp)
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Image(icon, null, Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, color = Color(0xFF1C1C1E), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (shortcuts.isNotEmpty()) {
                MenuDivider()
                shortcuts.forEach { (s, ic) ->
                    MenuRow(s.shortLabel?.toString().orEmpty(), ic) { onDismiss(); Apps.startShortcut(a, s) }
                }
            }
            MenuDivider()
            actions.forEach { act ->
                MenuRow(act, null, if (act == "Kaldır") Color(0xFFFF3B30) else Color(0xFF1C1C1E)) { onAction(act) }
            }
        }
    }
}

@Composable
private fun MenuDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(0.6.dp).background(Color(0x1F000000)))
}

@Composable
private fun MenuRow(text: String, icon: ImageBitmap?, color: Color = Color(0xFF1C1C1E), onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().noRippleClick(onClick).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Image(icon, null, Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(text, color = color, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WidgetPicker(a: Home, cols: Int, onClose: () -> Unit) {
    val providers = remember {
        runCatching { AppWidgetManager.getInstance(a).installedProviders }.getOrDefault(emptyList())
            .groupBy { it.provider.packageName }.toList()
            .sortedBy { Apps.labelFor(a, it.first).lowercase(TR) }
    }
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).noRippleClick(onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Color(0xFFF2F3F6)).noRippleClick { }
        ) {
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Widget ekle", color = Color(0xFF1C1C1E), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0x14000000)).noRippleClick(onClose), contentAlignment = Alignment.Center) {
                    Glyph("close", 14.dp, Color(0xFF3A3A3C))
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
                item { Text("HyperOS widget'ları", color = Color(0xFF8A8A8E), fontSize = 13.sp, modifier = Modifier.padding(4.dp, 4.dp, 4.dp, 10.dp)) }
                items(BUILTINS) { b ->
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                        val w = maxWidth * (b.cx / 4f)
                        Column(Modifier.noRippleClick { a.place(b.id); onClose() }) {
                            Box(
                                Modifier.width(w).height((if (b.cy == 1) (if (b.cx == 1) 90 else 110) else 210).dp).clip(WidgetShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFF5C7EA8), Color(0xFF9C8FC4))))
                                    .padding(10.dp)
                            ) { BuiltinWidget(b.id, Modifier.fillMaxSize()) }
                            Text("${b.name}  ·  ${b.cx}×${b.cy}", color = Color(0xFF3A3A3C), fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
                        }
                    }
                }
                providers.forEach { (pkg, list) ->
                    item(key = "h$pkg") {
                        Row(Modifier.padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Apps.iconFor(a, pkg)?.let { Image(it.asImageBitmap(), null, Modifier.size(24.dp)) }
                            Spacer(Modifier.width(8.dp))
                            Text(Apps.labelFor(a, pkg), color = Color(0xFF1C1C1E), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    items(list, key = { it.provider.flattenToString() }) { info -> ProviderRow(a, info, cols) { a.addWidget(info); onClose() } }
                }
            }
        }
    }
}

@Composable
private fun ProviderRow(a: Home, info: AppWidgetProviderInfo, cols: Int, onClick: () -> Unit) {
    val dpi = a.resources.displayMetrics.densityDpi
    val preview = remember(info.provider) {
        runCatching {
            val d = info.loadPreviewImage(a, dpi) ?: info.loadIcon(a, dpi)
            val w = d.intrinsicWidth.coerceAtLeast(1)
            val h = d.intrinsicHeight.coerceAtLeast(1)
            val s = kotlin.math.min(1f, 360f / max(w, h))
            d.toBitmap((w * s).toInt(), (h * s).toInt()).asImageBitmap()
        }.getOrNull()
    }
    val dm = a.resources.displayMetrics.density
    val cx = if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0) info.targetCellWidth else ceil(info.minWidth / dm / 80f).toInt().coerceIn(1, cols)
    val cy = if (Build.VERSION.SDK_INT >= 31 && info.targetCellHeight > 0) info.targetCellHeight else ceil(info.minHeight / dm / 110f).toInt().coerceIn(1, 4)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(18.dp)).background(Color.White)
            .noRippleClick(onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFE9EBF0)), contentAlignment = Alignment.Center) {
            if (preview != null) Image(preview, null, Modifier.fillMaxSize().padding(4.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(info.loadLabel(a.packageManager) ?: "", color = Color(0xFF1C1C1E), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("$cx×$cy", color = Color(0xFF8A8A8E), fontSize = 13.sp)
        }
    }
}
