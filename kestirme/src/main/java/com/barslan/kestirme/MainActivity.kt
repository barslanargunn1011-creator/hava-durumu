package com.barslan.kestirme

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon as Simge
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SIMGELER: List<ImageVector> = listOf(Icons.Outlined.DirectionsCar, Icons.Outlined.Bedtime, Icons.Outlined.Home, Icons.Outlined.Tv, Icons.Outlined.Headphones, Icons.Outlined.WbSunny,
    Icons.Outlined.BatteryAlert, Icons.Outlined.Work, Icons.Outlined.MusicNote, Icons.Outlined.FitnessCenter, Icons.Outlined.Bolt, Icons.Outlined.NotificationsOff)
val RENK = listOf(0xFF1F5FD0, 0xFF5B45C9, 0xFF0B7A63, 0xFFA84A12, 0xFFB3265E, 0xFF0A6A85).map { Color(it) }
val ZEMIN = Brush.verticalGradient(listOf(Color(0xFFD3E0FF), Color(0xFFE6EEF6), Color(0xFFEFF3F8)))

class MainActivity : ComponentActivity() {
    private var tik by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Depo.yukle(this); Kurucu.kur(this)
        setContent {
            MaterialTheme(lightColorScheme(primary = Yesil)) {
                var duzenle by remember { mutableStateOf<Kestirme?>(null) }
                val d = duzenle
                if (d == null) Ana { duzenle = it } else key(d.id) { Duzenle(d, tik) { duzenle = null } }
            }
        }
    }
    override fun onResume() { super.onResume(); tik++ }
}

@Composable
private fun Ana(duzenle: (Kestirme) -> Unit) {
    val c = LocalContext.current
    var sekme by remember { mutableIntStateOf(0) }
    val (dokun, oto) = Depo.liste.toList().partition { it.tetik == Tetik.DOKUN }
    Box(Modifier.fillMaxSize().background(ZEMIN)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (sekme == 0) "Kestirmeler" else "Hazır olanlar", Modifier.weight(1f), color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Yuvarlak(Icons.Outlined.Add, "Yeni kestirme") { duzenle(Kestirme(System.currentTimeMillis(), "", 10, 0)) }
            }
            if (sekme == 0) {
                if (dokun.isNotEmpty()) Baslik("Tek dokunuş")
                Izgara(dokun, { Calistirici.calistir(c, it) }, duzenle)
                if (oto.isNotEmpty()) {
                    Baslik("Kendiliğinden çalışanlar")
                    Kart { oto.forEachIndexed { i, k ->
                        if (i > 0) Cizgi()
                        Row(Modifier.fillMaxWidth().clickable { duzenle(k) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(tetikYazisi(k), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                Text(ozet(k), color = Muted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Switch(k.acik, { Depo.kaydet(c, k.copy(acik = it)) })
                        }
                    } }
                }
                if (Depo.liste.isEmpty()) Text("Artıya dokunup ilk kestirmeni yap ya da Hazır olanlar'dan seç.", Modifier.padding(top = 30.dp), color = Muted, fontSize = 17.sp)
            } else {
                Text("Birine dokun, istediğin gibi değiştir, kaydet.", Modifier.padding(top = 6.dp, bottom = 14.dp), color = Muted, fontSize = 16.sp)
                Izgara(HAZIR, { duzenle(it.copy(id = System.currentTimeMillis())) }, null)
            }
            Spacer(Modifier.height(120.dp))
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp).shadow(12.dp, RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp)).background(Color.White).padding(6.dp)) {
            listOf("Kestirmeler", "Hazır olanlar").forEachIndexed { i, t ->
                Box(Modifier.height(50.dp).clip(RoundedCornerShape(25.dp)).background(if (i == sekme) Yesil else Color.Transparent).clickable(role = Role.Tab) { sekme = i }.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                    Text(t, color = if (i == sekme) Color.White else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun Izgara(l: List<Kestirme>, tikla: (Kestirme) -> Unit, ayar: ((Kestirme) -> Unit)?) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    l.chunked(2).forEach { s ->
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            s.forEach { k ->
                Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 116.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.72f)).border(1.dp, Color.White, RoundedCornerShape(26.dp)).clickable { tikla(k) }.padding(start = 16.dp, bottom = 14.dp, end = 6.dp)) {
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(SIMGELER[k.simge.coerceIn(SIMGELER.indices)], null, Modifier.size(32.dp), tint = RENK[k.renk.coerceIn(RENK.indices)])
                        Spacer(Modifier.weight(1f))
                        if (ayar != null) Box(Modifier.size(48.dp).clip(CircleShape).clickable { ayar(k) }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.MoreHoriz, "${k.ad} düzenle", Modifier.size(26.dp), tint = Muted) }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(k.ad, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    if (ayar == null) Text(if (k.tetik == Tetik.DOKUN) ozet(k) else tetikYazisi(k), Modifier.padding(end = 8.dp), color = Muted, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (s.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun Baslik(t: String) = Text(t, Modifier.padding(start = 6.dp, top = 20.dp, bottom = 10.dp), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)

@Composable
fun Yuvarlak(i: ImageVector, ad: String, tikla: () -> Unit) = Box(Modifier.size(50.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)).clickable(onClick = tikla), contentAlignment = Alignment.Center) { Icon(i, ad, Modifier.size(28.dp), tint = Yesil) }

/** Kestirmeyi ana ekrana simge olarak ekler. */
fun anaEkrana(c: android.content.Context, k: Kestirme) {
    val sm = c.getSystemService(ShortcutManager::class.java)
    if (!sm.isRequestPinShortcutSupported) return
    runCatching {
        sm.requestPinShortcut(ShortcutInfo.Builder(c, "k${k.id}").setShortLabel(k.ad.ifBlank { "Kestirme" }).setIcon(Simge.createWithResource(c, R.mipmap.ic_launcher))
            .setIntent(Intent(c, CalistirActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("id", k.id)).build(), null)
    }
}
