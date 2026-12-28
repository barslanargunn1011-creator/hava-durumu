package com.barslan.ankara

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Tutamac(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
    Box(Modifier.size(42.dp, 5.dp).clip(CircleShape).background(LocalPal.current.muted.copy(alpha = .45f)))
}

val PANEL_SEKLI = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)

/** Tam ekran harita ve üstünde yukarı çekilen panel. [oran]: kapalıyken panelin ekrandaki payı. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanelliHarita(oran: Float, harita: @Composable (Dp) -> Unit, ust: @Composable BoxScope.() -> Unit, panel: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boy = maxHeight; val kapali = boy * oran
        BottomSheetScaffold(scaffoldState = rememberBottomSheetScaffoldState(), sheetPeekHeight = kapali, sheetShape = PANEL_SEKLI, sheetContainerColor = p.bg.copy(alpha = .97f), sheetContentColor = p.ink,
            sheetTonalElevation = 0.dp, sheetShadowElevation = 14.dp, containerColor = Color.Transparent, sheetDragHandle = { Tutamac() },
            sheetContent = { Column(Modifier.fillMaxWidth().height(boy * .88f), content = panel) }) {
            Box(Modifier.fillMaxSize()) { harita(kapali); ust() }
        }
    }
}

/** Hatlar düğmesi ve yanındaki üç sekme. */
@Composable
fun AltCubuk(sekme: Int, modifier: Modifier = Modifier, hatlar: () -> Unit, sec: (Int) -> Unit) {
    val p = LocalPal.current; val cam = rememberSiviCam()
    Row(modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp).fillMaxWidth().height(66.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(66.dp).glass(p, CircleShape).background(p.bg.copy(alpha = .85f)).clickable(onClickLabel = "Hatlar", onClick = hatlar), contentAlignment = Alignment.Center) { Canvas(Modifier.size(32.dp)) { aracOn(Tur.OTOBUS) } }
        Row(Modifier.weight(1f).fillMaxHeight().glass(p, CircleShape).background(p.bg.copy(alpha = .7f)).padding(6.dp).siviCam(cam, sekme, p.accent, p.dark)) {
            listOf(Line.HOME to "Ana sayfa", Line.HEART to "Favoriler", Line.SEARCH to "Ara").forEachIndexed { i, (s, ad) ->
                val on = i == sekme
                Column(Modifier.weight(1f).fillMaxHeight().camYer(cam, i).clip(CircleShape).clickable { sec(i) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    LineIcon(s, if (on) p.accent else p.muted, 21.dp); Text(ad, Modifier.padding(top = 3.dp), color = if (on) p.accent else p.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
