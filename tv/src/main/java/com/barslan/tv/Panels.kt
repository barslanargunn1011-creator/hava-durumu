package com.barslan.tv

import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

/** Sağ üstte açılan panel (profil, bildirimler). */
@Composable
fun SidePanel(onDismiss: () -> Unit, width: androidx.compose.ui.unit.Dp = 460.dp, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        TvTheme {
            Box(Modifier.fillMaxSize().padding(top = 24.dp, end = 36.dp), contentAlignment = Alignment.TopEnd) {
                Column(
                    Modifier.width(width).glass(RoundedCornerShape(36.dp)).background(Color(0x99353A55)).padding(22.dp),
                ) { content() }
            }
        }
    }
}

/** Panellerde ilk öğeye odak verir. */
@Composable
fun rememberAutoFocus(): FocusRequester {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { fr.requestFocus() }
    }
    return fr
}

@Composable
fun PanelRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    focusRequester: FocusRequester? = null,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    TvBox(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), focusScale = 1.02f, focusRequester = focusRequester, onClick = onClick) { _ ->
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).glass(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp).camIkon())
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                subtitle?.let { Text(it, fontSize = 14.sp, color = Dim) }
            }
            trailing()
        }
    }
}

@Composable
private fun Dot(color: Color) = Box(Modifier.size(12.dp).background(color, CircleShape))

@Composable
private fun PanelDivider() {
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(Color(0x33FFFFFF)))
}

// ---------------- Profil (3. görsel) ----------------

@Composable
fun ProfilePanel(s: LauncherState) {
    val ctx = LocalContext.current
    var ram by remember { mutableStateOf(Device.ram(ctx)) }
    val first = rememberAutoFocus()
    SidePanel(onDismiss = { s.showProfile = false }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(64.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(greeting(java.util.Date()), fontSize = 14.sp, color = Dim)
                Text(s.name.ifBlank { "Profil" }, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
        }
        PanelDivider()
        val airscreen = Device.installed(ctx, Device.AIRSCREEN)
        PanelRow(
            Icons.Rounded.Tv, "AirPlay",
            if (airscreen) "AirScreen ile hazır" else "Bu TV'de mevcut değil",
            focusRequester = first,
            trailing = { Dot(if (airscreen) Green else Color(0xFFD0D0DA)) },
        ) { if (airscreen) s.launchPkg(Device.AIRSCREEN) else s.toast("AirPlay için Play Store'dan AirScreen kurabilirsin") }
        Spacer(Modifier.height(6.dp))
        val cast = Device.chromecastReady(ctx)
        PanelRow(
            Icons.Rounded.Cast, "Chromecast",
            if (cast) "Yayın için hazır" else "Bu TV'de yok",
            trailing = { Dot(if (cast) Green else Color(0xFFD0D0DA)) },
        ) { s.toast(if (cast) "Telefondan yayın simgesine dokunup bu TV'yi seç" else "Chromecast desteği bulunamadı") }
        Spacer(Modifier.height(6.dp))
        TvBox(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), focusScale = 1.02f, onClick = {
            s.closeBackgroundApps()
            ram = Device.ram(ctx)
        }) { _ ->
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).glass(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Memory, null, tint = Color.White, modifier = Modifier.size(24.dp).camIkon())
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("RAM %${ram.first}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Bar(ram.first / 100f, Gold, Modifier.padding(top = 6.dp).width(170.dp))
                }
                Box(Modifier.background(Gold, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 8.dp)) {
                    Text("Boşalt", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF5A3D00))
                }
            }
        }
        PanelDivider()
        PanelRow(Icons.Rounded.Settings, "Ayarlar", trailing = {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Dim)
        }) {
            s.showProfile = false
            s.screen = Screen.Settings
        }
    }
}

// ---------------- Bildirimler ----------------

@Composable
fun NotificationsPanel(s: LauncherState) {
    val ctx = LocalContext.current
    val items by TvListener.items.collectAsState()
    val enabled = TvListener.enabled(ctx)
    val first = rememberAutoFocus()
    SidePanel(onDismiss = { s.showNotifications = false }, width = 520.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bildirimler", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (enabled && items.any { it.clearable }) {
                TvBox(shape = RoundedCornerShape(18.dp), onClick = { TvListener.dismissAll() }) { _ ->
                    Text("Tümünü temizle", fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (!enabled) {
            Text("Bildirimleri görmek için ana ekrana bildirim erişimi ver.", fontSize = 16.sp, color = Dim)
            Spacer(Modifier.height(12.dp))
            PanelRow(Icons.Rounded.Settings, "Bildirim erişimini aç", focusRequester = first) {
                s.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            Spacer(Modifier.height(10.dp))
            Text("TV'de bu ekran yoksa bilgisayardan:\n${TvListener.adbCommand(ctx)}", fontSize = 12.sp, color = Faint)
        } else if (items.isEmpty()) {
            Text("Yeni bildirim yok.", fontSize = 16.sp, color = Dim)
            // Odak paneli kapatabilsin diye görünmez olmayan bir öğe
            TvBox(Modifier.padding(top = 12.dp), focusRequester = first, onClick = { s.showNotifications = false }) { _ ->
                Text("Kapat", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            }
        } else {
            LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(4.dp)) {
                items(items, key = { it.key }) { n ->
                    val fr = if (n == items.first()) first else null
                    TvBox(
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), focusScale = 1.02f, focusRequester = fr,
                        onLongClick = { TvListener.dismiss(n) },
                        onClick = {
                            runCatching { n.intent?.send() }
                            if (n.clearable) TvListener.dismiss(n)
                            s.showNotifications = false
                        },
                    ) { _ ->
                        Column(Modifier.padding(14.dp)) {
                            Row {
                                Text(n.app, fontSize = 13.sp, color = Dim, modifier = Modifier.weight(1f))
                                Text(DateUtils.getRelativeTimeSpanString(n.time).toString(), fontSize = 12.sp, color = Faint)
                            }
                            if (n.title.isNotBlank()) Text(n.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (n.text.isNotBlank()) Text(n.text, fontSize = 14.sp, color = Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Text("OK: aç · Basılı tut: sil", fontSize = 12.sp, color = Faint, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

// ---------------- Uygulama menüsü ----------------

@Composable
fun AppMenu(s: LauncherState, app: TvApp) {
    val ctx = LocalContext.current
    val row = s.rowOf(app.pkg)
    val close = { s.menuFor = null }
    val armed = rememberMenuArmed()
    val options = buildList<Pair<String, () -> Unit>> {
        if (row != null) {
            add("Sola taşı" to { s.move(app.pkg, -1) })
            add("Sağa taşı" to { s.move(app.pkg, 1) })
        }
        // Tüm uygulamalar ekranında ana ekrana ekleme seçenekleri gösterilmez.
        if (s.screen != Screen.AllApps) {
            if (row != Row.Main) add("Uygulamalar sırasına ekle" to { s.addTo(Row.Main, app.pkg); close() })
            if (row != Row.Other) add("Diğer uygulamalara ekle" to { s.addTo(Row.Other, app.pkg); close() })
        }
        if (row != null) add("Ana ekrandan kaldır" to { s.removeFromRows(app.pkg); close() })
        if (s.pin.isNotEmpty()) {
            add((if (app.pkg in s.locked) "Kilidi aç" else "PIN ile kilitle") to { s.withPin { s.toggleLock(app.pkg) }; close() })
        }
        // Gizleme yalnızca tüm uygulamalar ekranında: gizlenen uygulama oradan ve ana ekrandan çıkar.
        if (s.screen == Screen.AllApps) {
            if (app.pkg in s.hidden) add("Göster" to { s.unhide(app.pkg); close() })
            else add("Gizle" to { s.hide(app.pkg); close() })
        }
        add("Uygulama bilgisi" to { Apps.openInfo(ctx, app.pkg); close() })
        add("Kaldır (sil)" to { s.withPin { Apps.uninstall(ctx, app.pkg) }; close() })
    }
    val first = rememberAutoFocus()
    Dialog(onDismissRequest = close) {
        TvTheme {
            Column(Modifier.width(380.dp).glass(RoundedCornerShape(30.dp)).background(Color(0xCC2C3048)).padding(18.dp)) {
                Text(app.label, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
                options.forEachIndexed { i, (label, action) ->
                    TvBox(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp), shape = RoundedCornerShape(16.dp), focusScale = 1.02f,
                        focusRequester = if (i == 0) first else null, onClick = { if (armed) action() },
                    ) { _ -> Text(label, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) }
                }
            }
        }
    }
}

// ---------------- Kısayol sırası menüsü ----------------

@Composable
fun ShortcutMenu(s: LauncherState, key: String) {
    val close = { s.shortcutMenu = null }
    val idx = s.shortcutOrder.indexOf(key)
    val options = buildList<Pair<String, () -> Unit>> {
        if (idx > 0) add("Sola taşı" to { s.moveShortcut(key, -1) })
        if (idx in 0 until s.shortcutOrder.size - 1) add("Sağa taşı" to { s.moveShortcut(key, 1) })
        add("Varsayılan sıraya dön" to { s.resetShortcutOrder(); close() })
    }
    val first = rememberAutoFocus()
    val armed = rememberMenuArmed()
    Dialog(onDismissRequest = close) {
        TvTheme {
            Column(Modifier.width(380.dp).glass(RoundedCornerShape(30.dp)).background(Color(0xCC2C3048)).padding(18.dp)) {
                Text(SHORTCUT_LABELS[key].orEmpty(), fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
                options.forEachIndexed { i, (label, action) ->
                    TvBox(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp), shape = RoundedCornerShape(16.dp), focusScale = 1.02f,
                        focusRequester = if (i == 0) first else null, onClick = { if (armed) action() },
                    ) { _ -> Text(label, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) }
                }
            }
        }
    }
}

// ---------------- + : uygulama seçici ----------------

@Composable
fun AppPicker(s: LauncherState) {
    var tab by remember { mutableStateOf(Row.Main) }
    val first = rememberAutoFocus()
    val list = s.apps.filterNot { Apps.isLiveTvApp(it) || it.pkg in s.hidden }
    Dialog(onDismissRequest = { s.showPicker = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        TvTheme {
            Column(Modifier.width(620.dp).heightIn(max = 600.dp).glass(RoundedCornerShape(32.dp)).background(Color(0xCC2C3048)).padding(22.dp)) {
                Text("Ana ekrana uygulama seç", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (r in Row.values()) {
                        val count = if (r == Row.Main) s.main.size else s.other.size
                        val name = if (r == Row.Main) "Uygulamalar" else "Diğer uygulamalar"
                        TvBox(
                            shape = RoundedCornerShape(20.dp), focusRequester = if (r == Row.Main) first else null,
                            onFocusChange = { if (it) tab = r }, onClick = { tab = r },
                        ) { _ ->
                            Text(
                                "$name  $count/${Prefs.MAX}", fontSize = 15.sp,
                                fontWeight = if (tab == r) FontWeight.Bold else FontWeight.Normal,
                                color = if (tab == r) Color.White else Dim,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(4.dp)) {
                    items(list, key = { it.pkg }) { app ->
                        LaunchedEffect(app.pkg) { s.loadArt(app) }
                        val selected = (if (tab == Row.Main) s.main else s.other).contains(app.pkg)
                        val elsewhere = !selected && s.rowOf(app.pkg) != null
                        TvBox(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), focusScale = 1.02f, onClick = {
                            if (selected) s.removeFromRows(app.pkg) else s.addTo(tab, app.pkg)
                        }) { _ ->
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                s.art[app.pkg]?.icon?.let { Image(it, null, Modifier.size(36.dp)) } ?: Spacer(Modifier.size(36.dp))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(app.label, fontSize = 17.sp)
                                    if (elsewhere) Text("Diğer sırada", fontSize = 12.sp, color = Faint)
                                }
                                Icon(
                                    if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                                    tint = if (selected) Accent else Faint,
                                    modifier = Modifier.size(22.dp).camIkon(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Tüm uygulamalar ----------------

@Composable
fun AllAppsScreen(s: LauncherState) {
    val first = rememberAutoFocus()
    val visible = s.apps.filter { s.showHidden || it.pkg !in s.hidden }
    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 30.dp)) {
        Text("Tüm uygulamalar (${visible.size})", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("OK: aç · Basılı tut: ana ekrana ekle, taşı, kaldır, gizle", fontSize = 14.sp, color = Faint, modifier = Modifier.padding(bottom = 12.dp))
        LazyVerticalGrid(
            GridCells.Fixed(6),
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(8.dp),
        ) {
            items(visible, key = { it.pkg }) { app ->
                LaunchedEffect(app.pkg) { s.loadArt(app) }
                AppTile(
                    app, s.art[app.pkg], 136.dp, focusRequester = if (app == visible.firstOrNull()) first else null,
                    locked = app.pkg in s.locked, onLongClick = { s.menuFor = app },
                ) { s.launch(app) }
            }
        }
        // Gizlenenleri geri göstermek / yeniden gizlemek için sağ altta düğme.
        if (s.hidden.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.End) {
                TvBox(shape = RoundedCornerShape(16.dp), focusScale = 1.03f, onClick = { s.showHidden = !s.showHidden }) { _ ->
                    Text(
                        if (s.showHidden) "Gizlenenleri gizle" else "Gizlenenleri göster (${s.hidden.size})",
                        fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

// ---------------- PIN ----------------

@Composable
fun PinDialog(title: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    fun type(c: String) {
        if (code.length < 4) code += c
        if (code.length == 4) {
            onDone(code)
            code = ""
        }
    }
    val first = rememberAutoFocus()
    Dialog(onDismissRequest = onDismiss) {
        TvTheme {
            Column(
                Modifier.width(360.dp).glass(RoundedCornerShape(30.dp)).background(Color(0xDD2C3048)).padding(22.dp)
                    .onPreviewKeyEvent { e ->
                        val k = e.nativeKeyEvent
                        if (k.action == KeyEvent.ACTION_UP && k.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
                            type("${k.keyCode - KeyEvent.KEYCODE_0}"); true
                        } else false
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { i -> Box(Modifier.size(16.dp).background(if (i < code.length) Color.White else Color(0x44FFFFFF), CircleShape)) }
                }
                val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Sil", "0", "İptal")
                keys.chunked(3).forEach { rowKeys ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                        rowKeys.forEach { k ->
                            TvBox(
                                Modifier.size(84.dp, 56.dp), shape = RoundedCornerShape(16.dp),
                                focusRequester = if (k == "1") first else null,
                                onClick = {
                                    when (k) {
                                        "Sil" -> code = code.dropLast(1)
                                        "İptal" -> onDismiss()
                                        else -> type(k)
                                    }
                                },
                            ) { _ -> Text(k, fontSize = if (k.length > 1) 15.sp else 22.sp, modifier = Modifier.align(Alignment.Center)) }
                        }
                    }
                }
            }
        }
    }
}
