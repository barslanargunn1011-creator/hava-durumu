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
import android.os.UserHandle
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
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOST_ID = 4096
private const val REQ_CONFIG = 77

class Home : ComponentActivity() {
    lateinit var host: AppWidgetHost
    val tick = mutableIntStateOf(0)
    val homeTap = mutableIntStateOf(0)
    private var pendingId = -1
    private var pendingPage = 0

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

    fun addWidget(info: AppWidgetProviderInfo, page: Int) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        pendingPage = page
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

    private fun place(id: Int) {
        val p = Prefs(this)
        p.widgets = p.widgets + (id to pendingPage)
        tick.intValue++
    }

    fun addBuiltin(id: Int, page: Int) {
        val p = Prefs(this)
        p.widgets = p.widgets + (id to page)
        tick.intValue++
    }

    fun removeWidget(id: Int) {
        if (id >= 0) runCatching { host.deleteAppWidgetId(id) }
        val p = Prefs(this)
        p.widgets = p.widgets.filter { it.first != id }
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

private data class Slot(val id: Int, val cx: Int, val cy: Int)

private fun Rect.toAndroid() = android.graphics.Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

@Composable
fun HomeScreen(a: Home) {
    val tick = a.tick.intValue
    val p = remember(tick) { Prefs(a) }
    val cols = p.cols
    val iconDp = (54f * p.iconScale / 100f).dp
    val labels = p.labels
    val classic = p.classic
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
    val badgePkgs = remember(notifs, p.badges) { if (p.badges) notifs.map { it.pkg }.toSet() else emptySet() }

    var homeKeys by remember(tick) { mutableStateOf(p.home) }
    var dockKeys by remember(tick) { mutableStateOf(p.dock) }
    val widgets = remember(tick) { p.widgets }
    LaunchedEffect(apps) {
        if (dockKeys.isEmpty() && apps.isNotEmpty()) {
            dockKeys = Apps.defaultDock(a, apps)
            p.dock = dockKeys
        }
    }

    var drawer by remember { mutableStateOf(false) }
    var edit by remember(tick) { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Pair<App, Rect>?>(null) }
    var menuFromDrawer by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    val byKey = remember(apps) { apps.associateBy { it.key } }
    val dock = dockKeys.mapNotNull { byKey[it] }
    val homeList = remember(apps, homeKeys, dockKeys, classic) {
        if (classic) {
            val set = homeKeys.toHashSet()
            val dset = dockKeys.toHashSet()
            homeKeys.mapNotNull { byKey[it] }.filter { it.key !in dset } + apps.filter { it.key !in set && it.key !in dset }
        } else homeKeys.mapNotNull { byKey[it] }
    }

    fun saveHome(l: List<String>) { homeKeys = l; p.home = l }
    fun saveDock(l: List<String>) { dockKeys = l; p.dock = l }

    fun tapInEdit(key: String) {
        val s = selected
        if (s == null) { selected = key; return }
        if (s == key) { selected = null; return }
        val h = homeList.map { it.key }.toMutableList()
        val d = dockKeys.toMutableList()
        val hi = h.indexOf(s); val hj = h.indexOf(key); val di = d.indexOf(s); val dj = d.indexOf(key)
        when {
            hi >= 0 && hj >= 0 -> { h[hi] = key; h[hj] = s }
            di >= 0 && dj >= 0 -> { d[di] = key; d[dj] = s }
            hi >= 0 && dj >= 0 -> { h[hi] = key; d[dj] = s }
            di >= 0 && hj >= 0 -> { d[di] = key; h[hj] = s }
        }
        saveHome(h); saveDock(d)
        selected = null
    }

    fun open(app: App, r: Rect) {
        if (edit) tapInEdit(app.key) else Apps.launch(a, app, view, r.toAndroid())
    }

    fun longPress(app: App, r: Rect, fromDrawer: Boolean) {
        if (edit) return
        menuFromDrawer = fromDrawer
        menu = app to r
    }

    BackHandler(enabled = drawer || menu != null || edit || picker) {
        when {
            menu != null -> menu = null
            picker -> picker = false
            drawer -> drawer = false
            else -> { edit = false; selected = null }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val topPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val botPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val cellW = (maxWidth - 16.dp) / cols
        val cellH = iconDp + if (labels) 38.dp else 20.dp
        val dockH = iconDp + 26.dp
        val gridH = maxHeight - topPad - botPad - dockH - 40.dp
        val totalRows = max(1, (gridH / cellH).toInt())

        val mgr = remember { AppWidgetManager.getInstance(a) }
        fun span(id: Int): Pair<Int, Int>? {
            if (id < 0) return BUILTINS.firstOrNull { it.id == id }?.let { min(it.cx, cols) to it.cy }
            val info = runCatching { mgr.getAppWidgetInfo(id) }.getOrNull() ?: return null
            val dm = a.resources.displayMetrics.density
            var cx = ceil((info.minWidth / dm) / cellW.value).toInt()
            var cy = ceil((info.minHeight / dm) / cellH.value).toInt()
            if (Build.VERSION.SDK_INT >= 31) {
                if (info.targetCellWidth > 0) cx = info.targetCellWidth
                if (info.targetCellHeight > 0) cy = info.targetCellHeight
            }
            return cx.coerceIn(1, cols) to cy.coerceIn(1, 4)
        }
        val rowsByPage = remember(widgets, cols, cellH) {
            val out = HashMap<Int, MutableList<MutableList<Slot>>>()
            for ((id, pg) in widgets) {
                val s = span(id) ?: continue
                val rows = out.getOrPut(pg) { mutableListOf() }
                val last = rows.lastOrNull()
                if (last != null && last.sumOf { it.cx } + s.first <= cols && last.all { it.cy == s.second }) {
                    last += Slot(id, s.first, s.second)
                } else rows += mutableListOf(Slot(id, s.first, s.second))
            }
            out
        }
        fun usedRows(pg: Int) = rowsByPage[pg]?.sumOf { r -> r.maxOf { it.cy } } ?: 0

        val pages = remember(homeList, rowsByPage, totalRows, cols, edit) {
            val maxW = widgets.maxOfOrNull { it.second } ?: 0
            val out = mutableListOf<List<App>>()
            var idx = 0
            var pg = 0
            while ((pg <= maxW || idx < homeList.size) && pg < 40) {
                val n = (totalRows - usedRows(pg)).coerceAtLeast(0) * cols
                out += homeList.subList(idx, min(homeList.size, idx + n))
                idx += n
                pg++
            }
            if (out.isEmpty()) out += emptyList<App>()
            if (edit) out += emptyList<App>()
            out
        }
        val pager = rememberPagerState { pages.size }

        LaunchedEffect(a.homeTap.intValue) {
            drawer = false; menu = null; picker = false; edit = false; selected = null
            if (pager.currentPage != 0) pager.animateScrollToPage(0)
        }

        val latestDrawer by rememberUpdatedState(drawer)
        Column(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onLongPress = {
                        scope.launch {
                            delay(60)
                            if (menu == null && !latestDrawer) edit = true
                        }
                    })
                }
                .pointerInput(Unit) {
                    var total = 0f
                    var startX = 0f
                    detectVerticalDragGestures(
                        onDragStart = { o -> total = 0f; startX = o.x },
                        onDragEnd = {
                            if (total < -140f) drawer = true
                            else if (total > 140f) expandShade(a, startX > size.width * 0.6f)
                        },
                        onVerticalDrag = { ch, d -> total += d; ch.consume() }
                    )
                }
                .padding(top = topPad, bottom = botPad)
        ) {
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { page ->
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    rowsByPage[page]?.forEach { row ->
                        val rh = row.maxOf { it.cy }
                        Row(Modifier.height(cellH * rh)) {
                            row.forEach { s ->
                                Box(Modifier.width(cellW * s.cx).fillMaxHeight().padding(6.dp)) {
                                    if (s.id < 0) BuiltinWidget(s.id, Modifier.fillMaxSize())
                                    else HostedWidget(a, s.id, cellW * s.cx - 12.dp, cellH * rh - 12.dp)
                                    if (edit) {
                                        Box(
                                            Modifier.align(Alignment.TopStart).size(24.dp).clip(CircleShape)
                                                .background(Color(0xE6FFFFFF)).noRippleClick { a.removeWidget(s.id) },
                                            contentAlignment = Alignment.Center
                                        ) { Glyph("close", 12.dp, Color(0xFF1C1C1E)) }
                                    }
                                }
                            }
                        }
                    }
                    pages.getOrElse(page) { emptyList() }.chunked(cols).forEach { r ->
                        Row(Modifier.height(cellH)) {
                            r.forEach { app ->
                                AppIcon(
                                    app, iconDp, labels, Color.White, app.pkg in badgePkgs, edit, selected == app.key,
                                    Modifier.width(cellW), onClick = { open(app, it) }, onLong = { longPress(app, it, false) }
                                )
                            }
                        }
                    }
                }
            }
            // Sayfa noktaları
            Row(Modifier.fillMaxWidth().height(20.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (pages.size > 1) repeat(pages.size) { i ->
                    val cur = pager.currentPage == i
                    Box(
                        Modifier.padding(horizontal = 3.dp).height(5.dp).width(if (cur) 14.dp else 5.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = if (cur) 0.95f else 0.45f))
                    )
                }
            }
            // Dock
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).height(dockH)
                    .clip(RoundedCornerShape(30.dp)).background(Color.White.copy(alpha = 0.16f)),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
            ) {
                dock.forEach { app ->
                    AppIcon(
                        app, iconDp, false, Color.White, app.pkg in badgePkgs, edit, selected == app.key,
                        Modifier, onClick = { open(app, it) }, onLong = { longPress(app, it, false) }
                    )
                }
            }
        }

        // Düzenleme çubuğu (HyperOS)
        AnimatedVisibility(
            edit && !picker, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()
        ) {
            Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA000000))))
                    .navigationBarsPadding().padding(top = 30.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (selected == null) "Yerini değiştirmek için bir simgeye, sonra hedefine dokun" else "Şimdi hedef simgeye dokun",
                    color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(bottom = 14.dp)
                )
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    EditButton("Duvar kağıdı") {
                        runCatching { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Duvar kağıdı")) }
                    }
                    EditButton("Widget'lar") { picker = true }
                    EditButton("Ayarlar") { a.startActivity(Intent(a, SettingsActivity::class.java)) }
                    EditButton("Bitti") { edit = false; selected = null }
                }
            }
        }

        AnimatedVisibility(drawer, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
            Drawer(
                apps, p.recent.mapNotNull { byKey[it] }.take(cols), cols, iconDp, badgePkgs,
                onLaunch = { app, r -> drawer = false; Apps.launch(a, app, view, r.toAndroid()) },
                onLong = { app, r -> longPress(app, r, true) },
                onClose = { drawer = false }
            )
        }

        if (picker) WidgetPicker(a, pager.currentPage, cols) { picker = false }

        val m = menu
        AnimatedVisibility(m != null, enter = fadeIn() + scaleIn(initialScale = 0.96f), exit = fadeOut() + scaleOut(targetScale = 0.96f)) {
            if (m != null) {
                val (app, r) = m
                val inDock = app.key in dockKeys
                val onHome = app.key in homeKeys || classic
                IconMenu(
                    a, app, r, with(density) { maxWidth.toPx() }, with(density) { maxHeight.toPx() },
                    actions = buildList {
                        if (menuFromDrawer && !classic && !onHome) add("Ana ekrana ekle")
                        if (!menuFromDrawer && !classic && !inDock) add("Ana ekrandan kaldır")
                        if (!inDock && dockKeys.size < 5) add("Dock'a ekle")
                        if (inDock) add("Dock'tan çıkar")
                        add("Uygulama bilgisi")
                        if (!app.system) add("Kaldır")
                        if (!menuFromDrawer) add("Ana ekranı düzenle")
                    },
                    onDismiss = { menu = null }
                ) { action ->
                    menu = null
                    when (action) {
                        "Ana ekrana ekle" -> { saveHome(homeKeys + app.key); drawer = false }
                        "Ana ekrandan kaldır" -> saveHome(homeKeys - app.key)
                        "Dock'a ekle" -> {
                            saveDock(dockKeys + app.key)
                            if (classic) saveHome(homeList.map { it.key } - app.key)
                        }
                        "Dock'tan çıkar" -> {
                            saveDock(dockKeys - app.key)
                            if (classic) saveHome(homeList.map { it.key } + app.key)
                        }
                        "Uygulama bilgisi" -> Apps.info(a, app.pkg)
                        "Kaldır" -> Apps.uninstall(a, app.pkg)
                        "Ana ekranı düzenle" -> edit = true
                    }
                }
            }
        }
    }
}

@Composable
private fun EditButton(label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.noRippleClick(onClick)) {
        Box(
            Modifier.size(52.dp).glass(CircleShape, 0.28f),
            contentAlignment = Alignment.Center
        ) {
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
fun AppIcon(
    app: App, iconDp: Dp, label: Boolean, labelColor: Color, badge: Boolean, edit: Boolean, selected: Boolean,
    modifier: Modifier, onClick: (Rect) -> Unit, onLong: (Rect) -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else if (selected) 1.1f else 1f, label = "s")
    val wig = if (edit) {
        val t = rememberInfiniteTransition(label = "w")
        t.animateFloat(-2.2f, 2.2f, infiniteRepeatable(tween(150, easing = LinearEasing), RepeatMode.Reverse), label = "r").value
    } else 0f
    Column(
        modifier
            .combinedClickable(interactionSource = src, indication = null, onLongClick = { onLong(bounds) }, onClick = { onClick(bounds) })
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Image(
                app.icon, app.label,
                Modifier.size(iconDp)
                    .onGloballyPositioned { bounds = it.boundsInWindow() }
                    .graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = wig }
                    .shadow(3.dp, SquircleShape, clip = false)
            )
            if (selected) {
                Box(Modifier.matchParentSize().graphicsLayer { scaleX = 1.16f; scaleY = 1.16f }.border(2.dp, Color.White, SquircleShape))
            }
            if (badge) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(11.dp).clip(CircleShape)
                        .background(Color(0xFFFF3B30)).border(1.5.dp, Color.White, CircleShape)
                )
            }
        }
        if (label) {
            Text(
                app.label, color = labelColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = if (labelColor == Color.White) TextStyle(shadow = SoftShadow) else TextStyle.Default,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp)
            )
        }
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
    a: Home, app: App, anchor: Rect, screenW: Float, screenH: Float, actions: List<String>,
    onDismiss: () -> Unit, onAction: (String) -> Unit
) {
    val density = LocalDensity.current
    val shortcuts = remember(app.key) {
        Apps.shortcuts(a, app.pkg).map { it to Apps.shortcutIcon(a, it) }
    }
    val menuW = with(density) { 236.dp.toPx() }
    val x = (anchor.left + anchor.width / 2 - menuW / 2).coerceIn(with(density) { 12.dp.toPx() }, screenW - menuW - with(density) { 12.dp.toPx() })
    val below = anchor.center.y < screenH * 0.55f
    Box(Modifier.fillMaxSize().background(Color(0x40000000)).noRippleClick(onDismiss)) {
        Column(
            Modifier
                .align(if (below) Alignment.TopStart else Alignment.BottomStart)
                .then(
                    if (below) Modifier.offset { IntOffset(x.roundToInt(), (anchor.bottom + 24f).roundToInt()) }
                    else Modifier.offset { IntOffset(x.roundToInt(), -(screenH - anchor.top + 16f).roundToInt()) }
                )
                .width(236.dp)
                .shadow(16.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF7FFFFFF))
                .noRippleClick { }
                .padding(vertical = 6.dp)
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(app.icon, null, Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text(app.label, color = Color(0xFF1C1C1E), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (shortcuts.isNotEmpty()) {
                Divider()
                shortcuts.forEach { (s, icon) ->
                    MenuRow(s.shortLabel?.toString().orEmpty(), icon) { onDismiss(); Apps.startShortcut(a, s) }
                }
            }
            Divider()
            actions.forEach { act ->
                MenuRow(act, null, if (act == "Kaldır") Color(0xFFFF3B30) else Color(0xFF1C1C1E)) { onAction(act) }
            }
        }
    }
}

@Composable
private fun Divider() {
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

private val CATS = listOf("Tümü", "Sosyal", "Eğlence", "Fotoğraf", "Oyun", "Haber", "Araçlar")

private fun catOf(app: App): String = when (app.category) {
    ApplicationInfo.CATEGORY_SOCIAL -> "Sosyal"
    ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Eğlence"
    ApplicationInfo.CATEGORY_IMAGE -> "Fotoğraf"
    ApplicationInfo.CATEGORY_GAME -> "Oyun"
    ApplicationInfo.CATEGORY_NEWS -> "Haber"
    else -> "Araçlar"
}

@Composable
private fun Drawer(
    apps: List<App>, recent: List<App>, cols: Int, iconDp: Dp, badges: Set<String>,
    onLaunch: (App, Rect) -> Unit, onLong: (App, Rect) -> Unit, onClose: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Tümü") }
    val cats = remember(apps) { CATS.filter { c -> c == "Tümü" || apps.any { catOf(it) == c } } }
    val shown = remember(apps, q, cat) {
        val ql = q.trim().lowercase(TR)
        apps.filter { (ql.isEmpty() || it.label.lowercase(TR).contains(ql)) && (cat == "Tümü" || ql.isNotEmpty() || catOf(it) == cat) }
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xF5F3F4F7)).noRippleClick { }.statusBarsPadding().navigationBarsPadding()
    ) {
        Column(
            Modifier.fillMaxWidth().pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 120f) onClose() }) { ch, d ->
                    total += d; ch.consume()
                }
            }
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(36.dp, 4.dp).clip(CircleShape).background(Color(0x33000000)))
            Row(
                Modifier.padding(16.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Color(0x14000000))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Glyph("search", 18.dp, Color(0xFF8A8A8E))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text("Uygulama ara", color = Color(0xFF8A8A8E), fontSize = 16.sp)
                    BasicTextField(
                        q, { q = it }, singleLine = true,
                        textStyle = TextStyle(color = Color(0xFF1C1C1E), fontSize = 16.sp),
                        cursorBrush = SolidColor(Color(0xFF0D84FF)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { shown.firstOrNull()?.let { onLaunch(it, Rect.Zero) } }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (q.isNotEmpty()) Box(Modifier.size(28.dp).noRippleClick { q = "" }, contentAlignment = Alignment.Center) {
                    Glyph("close", 14.dp, Color(0xFF8A8A8E))
                }
            }
            if (q.isEmpty()) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(cats) { c ->
                        val on = c == cat
                        Text(
                            c, color = if (on) Color.White else Color(0xFF3A3A3C), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clip(CircleShape).background(if (on) Color(0xFF0D84FF) else Color(0x12000000))
                                .noRippleClick { cat = c }.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
        LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp)) {
            if (q.isEmpty() && cat == "Tümü" && recent.isNotEmpty()) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text("Son kullanılanlar", color = Color(0xFF8A8A8E), fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp, top = 6.dp))
                }
                items(recent, key = { "r" + it.key }) { app ->
                    AppIcon(app, iconDp, true, Color(0xFF1C1C1E), app.pkg in badges, false, false, Modifier.padding(bottom = 10.dp),
                        onClick = { onLaunch(app, it) }, onLong = { onLong(app, it) })
                }
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text("Tüm uygulamalar", color = Color(0xFF8A8A8E), fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp, top = 6.dp))
                }
            }
            items(shown, key = { it.key }) { app ->
                AppIcon(app, iconDp, true, Color(0xFF1C1C1E), app.pkg in badges, false, false, Modifier.padding(bottom = 10.dp),
                    onClick = { onLaunch(app, it) }, onLong = { onLong(app, it) })
            }
        }
    }
}

@Composable
private fun WidgetPicker(a: Home, page: Int, cols: Int, onClose: () -> Unit) {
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
                        Column(Modifier.noRippleClick { a.addBuiltin(b.id, page); onClose() }) {
                            Box(
                                Modifier.width(w).height((if (b.cy == 1) 86 else 160).dp).clip(WidgetShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFF5C7EA8), Color(0xFF9C8FC4))))
                                    .padding(8.dp)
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
                    items(list, key = { it.provider.flattenToString() }) { info -> ProviderRow(a, info, cols) { a.addWidget(info, page); onClose() } }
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
            val s = min(1f, 360f / max(w, h))
            d.toBitmap((w * s).toInt(), (h * s).toInt()).asImageBitmap()
        }.getOrNull()
    }
    val dm = a.resources.displayMetrics.density
    val cx = if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0) info.targetCellWidth else ceil(info.minWidth / dm / 80f).toInt().coerceIn(1, cols)
    val cy = if (Build.VERSION.SDK_INT >= 31 && info.targetCellHeight > 0) info.targetCellHeight else ceil(info.minHeight / dm / 96f).toInt().coerceIn(1, 4)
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
