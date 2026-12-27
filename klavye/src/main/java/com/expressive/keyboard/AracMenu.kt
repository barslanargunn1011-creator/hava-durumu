package com.expressive.keyboard

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/** Klavyeden ayarların belirli bir sayfasını açmak için. */
internal object AyarAc {
    var sayfa by mutableStateOf<SettingsPage?>(null)
}

/** Dokununca başka bir panel ya da ekran açan araçlar (sağında ok görünür). */
private val ACAN = setOf("theme", "clipboard", "emoji", "gif", "settings", "size", "kisayol", "sesle")

/** 4 kare panelindeki ve sabitlenen araç satırındaki düğmelerin işi; ikisi de buradan geçer. */
internal fun aracCalistir(id: String, state: KeyboardState, actions: KeyboardActions, settings: KeyboardSettings, context: Context, isolated: Boolean) {
    fun ayar(p: SettingsPage) { AyarAc.sayfa = p; actions.openSettings() }
    // aç/kapat türünden düğmelerden sonra tuşlara dönülür
    fun degistir(yap: () -> Unit) {
        if (isolated) return
        actions.keyTick()
        yap()
        if (state.panel == ActivePanel.MENU) actions.togglePanel(ActivePanel.MENU)
    }
    when {
        id == "theme" -> ayar(SettingsPage.THEMES)
        id == "size" -> ayar(SettingsPage.SIZE)
        id == "kisayol" -> ayar(SettingsPage.KISAYOL)
        id == "sesle" -> ayar(SettingsPage.SES)
        id == "settings" -> actions.openSettings()
        id == "translate" -> actions.togglePanel(ActivePanel.TRANSLATE)
        id == "gif" -> actions.togglePanel(ActivePanel.GIF)
        id == "emoji" -> actions.togglePanel(ActivePanel.EMOJI)
        id == "clipboard" ->
            if (settings.clipboardQuickPaste && state.panel != ActivePanel.CLIPBOARD) actions.quickPasteClipboard()
            else actions.togglePanel(ActivePanel.CLIPBOARD)
        id == "undo" -> actions.editKey("undo")
        id == "redo" -> actions.editKey("redo")
        id == "hide" -> actions.hideKeyboard()
        id == "one_handed" -> degistir { KeyboardPrefs.edit(context) { putString("one_handed", if (settings.oneHanded == "OFF") "RIGHT" else "OFF") } }
        id == "floating" -> degistir { KeyboardPrefs.edit(context) { putBoolean("floating_keyboard", !settings.floating) } }
        id == "edit_bar" -> degistir { KeyboardPrefs.edit(context) { putBoolean("edit_bar", !settings.editBar) } }
        id == "incognito" -> degistir {
            KeyboardPrefs.edit(context) { putBoolean("incognito", !settings.incognito) }
            Toast.makeText(context, tr(if (settings.incognito) "Инкогнито выключено" else "Инкогнито: слова и буфер не запоминаются"), Toast.LENGTH_SHORT).show()
        }
        id.startsWith("pin:") -> {
            val rest = id.removePrefix("pin:")
            actions.runPluginAction(rest.substringBeforeLast('#'), rest.substringAfterLast('#').toIntOrNull() ?: return)
        }
        id.startsWith("btn:") -> {
            val rest = id.removePrefix("btn:")
            actions.runScriptButton(rest.substringBefore(':'), rest.substringAfter(':'))
        }
    }
}

internal fun aracAcik(id: String, settings: KeyboardSettings): Boolean = when (id) {
    "one_handed" -> settings.oneHanded != "OFF"
    "floating" -> settings.floating
    "incognito" -> settings.incognito
    "edit_bar" -> settings.editBar
    else -> false
}

/** 4 kareye dokununca tuşların yerine açılan panel: ikişerli düğmeler, sayfalar ve düzenleme kalemi (Gboard düzeni). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AracMenuPanel(state: KeyboardState, actions: KeyboardActions, settings: KeyboardSettings, palette: KeyPalette, font: FontFamily) {
    val context = LocalContext.current
    val isolated = LocalKeyboardIsolated.current
    val catalog = rememberToolbarCatalog()
    val byId = remember(catalog) { catalog.associateBy { it.id } }
    val sirali = remember(catalog, settings.toolbarOrder, settings.toolbarHidden, settings.cevrimdisi) {
        Toolbar.arrange(catalog.map { it.id }, settings.toolbarOrderList, Toolbar.gizli(settings))
    }
    var duzenle by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp)) {
        if (duzenle) {
            DuzenleIzgara(sirali, byId, actions, settings, palette, font, Modifier.weight(1f).fillMaxWidth())
            AltSatir(palette, 0, 0, true) { actions.keyTick(); duzenle = false }
        } else {
            val sayfalar = sirali.chunked(6)
            val pager = rememberPagerState { sayfalar.size }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (sayfalar.isEmpty()) Text(
                    "Bütün düğmeler kaldırıldı. Eklemek için kaleme dokunun.", Modifier.align(Alignment.Center),
                    color = palette.muted, fontFamily = font, fontSize = 15.sp
                )
                HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 14.dp) { s ->
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sayfa = sayfalar.getOrNull(s).orEmpty()
                        for (r in 0 until 3) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (c in 0 until 2) {
                                val def = sayfa.getOrNull(r * 2 + c)?.let { byId[it] }
                                if (def == null) Spacer(Modifier.weight(1f))
                                else Dugme(
                                    def, palette, font, aracAcik(def.id, settings), def.id in ACAN,
                                    Modifier.weight(1f).fillMaxSize()
                                ) { aracCalistir(def.id, state, actions, settings, context, isolated) }
                            }
                        }
                    }
                }
            }
            AltSatir(palette, sayfalar.size, pager.currentPage, false) { if (!isolated) { actions.keyTick(); duzenle = true } }
        }
    }
}

@Composable
private fun Dugme(
    def: ToolDef, palette: KeyPalette, font: FontFamily, acik: Boolean, ok: Boolean, modifier: Modifier, tikla: (() -> Unit)?
) {
    val zemin = if (acik) palette.accent else palette.letter
    val yazi = if (acik) palette.onAccent else palette.onLetter
    Row(
        modifier.clip(CircleShape).background(zemin).then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier)
            .padding(start = 18.dp, end = if (tikla == null) 42.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Simge(def, yazi)
        Spacer(Modifier.width(14.dp))
        Text(def.title, Modifier.weight(1f), color = yazi, fontFamily = font, fontSize = 15.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (ok) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = yazi.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Simge(def: ToolDef, renk: Color) {
    val ic: @Composable () -> Unit = {
        if (def.icon != null) Icon(def.icon, null, tint = renk, modifier = Modifier.size(24.dp))
        else Text(def.spec.orEmpty().take(2), color = renk, fontSize = 18.sp, maxLines = 1)
    }
    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
        if (def.slot != null) SlotIcon(def.slot, renk, 24.dp) { ic() } else ic()
    }
}

/** Altta sayfa noktaları ve sağda kalem (düzenlerken onay). */
@Composable
private fun AltSatir(palette: KeyPalette, sayfa: Int, simdiki: Int, duzenle: Boolean, tikla: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(46.dp).padding(top = 8.dp)) {
        if (sayfa > 1) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(sayfa) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(palette.onLetter.copy(alpha = if (i == simdiki) 0.85f else 0.3f))) }
        }
        if (duzenle) Text(
            "Taşımak için basılı tutup sürükle", Modifier.align(Alignment.CenterStart).padding(start = 6.dp),
            color = palette.muted, fontSize = 13.sp
        )
        Box(
            Modifier.align(Alignment.CenterEnd).width(72.dp).height(34.dp).clip(CircleShape)
                .then(if (duzenle) Modifier.background(palette.accent) else Modifier.border(1.dp, palette.onLetter.copy(alpha = 0.55f), CircleShape))
                .clickable(onClick = tikla),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (duzenle) Icons.Rounded.Check else Icons.Rounded.Edit, if (duzenle) "Bitti" else "Düğmeleri düzenle",
                tint = if (duzenle) palette.onAccent else palette.onLetter.copy(alpha = 0.75f), modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Düzenleme: sürükleyerek taşıma, eksiyle kaldırma; kaldırılanlar altta, artıyla geri gelir. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DuzenleIzgara(
    gorunen: List<String>, byId: Map<String, ToolDef>, actions: KeyboardActions, settings: KeyboardSettings,
    palette: KeyPalette, font: FontFamily, modifier: Modifier
) {
    val context = LocalContext.current
    val izgara = rememberLazyGridState()
    val kapsam = rememberCoroutineScope()
    var sira by remember(gorunen) { mutableStateOf(gorunen) }
    var tasinan by remember { mutableStateOf<String?>(null) }
    /** Parmağın ızgaradaki yeri ve tuttuğu düğmenin merkezine uzaklığı. */
    var parmak by remember { mutableStateOf(Offset.Zero) }
    var tutus by remember { mutableStateOf(Offset.Zero) }
    val gizli = settings.toolbarHiddenSet
    val gizliSimdi by rememberUpdatedState(gizli)
    val kaldirilan = byId.keys.filter { it in gizli }

    fun merkez(id: String): Offset? = izgara.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }?.let {
        Offset(it.offset.x + it.size.width / 2f, it.offset.y + it.size.height / 2f)
    }
    fun altinda(p: Offset): String? = izgara.layoutInfo.visibleItemsInfo.firstOrNull {
        val k = it.key as? String
        k != null && k in sira && p.x >= it.offset.x && p.x <= it.offset.x + it.size.width && p.y >= it.offset.y && p.y <= it.offset.y + it.size.height
    }?.key as? String

    LazyVerticalGrid(
        GridCells.Fixed(2),
        modifier.pointerInput(gorunen) {
            detectDragGesturesAfterLongPress(
                onDragStart = { p ->
                    altinda(p)?.let { id ->
                        tasinan = id
                        parmak = p
                        tutus = p - (merkez(id) ?: p)
                        actions.keyTick()
                    }
                },
                onDrag = { ch, d ->
                    val id = tasinan ?: return@detectDragGesturesAfterLongPress
                    ch.consume()
                    parmak += d
                    val hedef = altinda(parmak)
                    if (hedef != null && hedef != id) {
                        val yeni = sira.toMutableList()
                        val yer = yeni.indexOf(hedef)
                        yeni.remove(id)
                        yeni.add(yer.coerceAtMost(yeni.size), id)
                        sira = yeni
                        actions.keyTick()
                    }
                    // kenara gelince liste kayar
                    val sinir = 28.dp.toPx()
                    val kay = when {
                        parmak.y < sinir -> -14f
                        parmak.y > size.height - sinir -> 14f
                        else -> 0f
                    }
                    if (kay != 0f) kapsam.launch { izgara.scrollBy(kay) }
                },
                onDragEnd = {
                    if (tasinan != null) Toolbar.save(context, sira, gizliSimdi)
                    tasinan = null
                },
                onDragCancel = { tasinan = null; sira = gorunen }
            )
        },
        state = izgara,
        // taşırken liste parmağı kapmasın; kenardaki kaymayı yukarısı yapıyor
        userScrollEnabled = tasinan == null,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(sira, key = { it }) { id ->
            val def = byId[id] ?: return@items
            val tutulan = tasinan == id
            Box(
                Modifier.then(if (tutulan) Modifier else Modifier.animateItem()).zIndex(if (tutulan) 1f else 0f).graphicsLayer {
                    if (tutulan) merkez(id)?.let { m ->
                        translationX = parmak.x - tutus.x - m.x
                        translationY = parmak.y - tutus.y - m.y
                        scaleX = 1.05f
                        scaleY = 1.05f
                    }
                }
            ) {
                Dugme(def, palette, font, false, false, Modifier.fillMaxWidth().height(50.dp), null)
                Isaret(Icons.Rounded.Remove, "Kaldır", palette, Modifier.align(Alignment.CenterEnd)) {
                    actions.keyTick()
                    Toolbar.save(context, sira - id, gizli + id)
                    Toolbar.setHidden(context, gizli + id)
                }
            }
        }
        if (kaldirilan.isNotEmpty()) {
            item(key = "#baslik", span = { GridItemSpan(2) }) {
                Text("Kaldırılanlar", Modifier.padding(start = 6.dp, top = 6.dp), color = palette.muted, fontFamily = font, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            items(kaldirilan, key = { "g:$it" }) { id ->
                val def = byId[id] ?: return@items
                Box(Modifier.animateItem()) {
                    Dugme(def, palette, font, false, false, Modifier.fillMaxWidth().height(50.dp).alpha(0.55f), null)
                    Isaret(Icons.Rounded.Add, "Ekle", palette, Modifier.align(Alignment.CenterEnd)) {
                        actions.keyTick()
                        Toolbar.save(context, sira + id, gizli - id)
                        Toolbar.setHidden(context, gizli - id)
                    }
                }
            }
        }
    }
}

@Composable
private fun Isaret(ikon: androidx.compose.ui.graphics.vector.ImageVector, ad: String, palette: KeyPalette, modifier: Modifier, tikla: () -> Unit) {
    Box(modifier.size(46.dp).clip(CircleShape).clickable(onClick = tikla), contentAlignment = Alignment.Center) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(palette.accent), contentAlignment = Alignment.Center) {
            Icon(ikon, ad, tint = palette.onAccent, modifier = Modifier.size(16.dp))
        }
    }
}

/** Üst çubuktaki dört kare. */
@Composable
internal fun DortKare(renk: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(2) { Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(2.5.dp)).background(renk)) }
            }
        }
    }
}
