package com.barslan.tarayici

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Adres kutusu, sekme sayısı ve menü. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Cubuk(m: Motor, s: Sekme, ac: (String) -> Unit) {
    val a = m.veri.ayar; val renk = if (s.gizli) Color.White else Yazi; val kart = if (s.gizli) MorKutu else Kart; val golge = if (s.gizli || gece) 0.dp else 3.dp
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).height(48.dp).shadow(golge, CircleShape).clip(CircleShape).background(kart)
            .pointerInput(Unit) { var x = 0f; detectHorizontalDragGestures({ x = 0f }, { if (x > 140) m.yan(-1) else if (x < -140) m.yan(1) }) { _, d -> x += d } }
            .combinedClickable(onLongClickLabel = "Adresi kopyala", onLongClick = { if (!s.ev) m.kopyala(s.url) }) { ac("adres") }, verticalAlignment = Alignment.CenterVertically) {
            if (!s.ev) Dugme(Icons.Outlined.Home, "Ana sayfa", renk, m = Modifier.width(44.dp)) { m.eve(s) }
            val kapali = !s.ev && a.kapaliMi(s.host); val r = if (s.gizli) Color(0xFF9CC2FF) else Mavi
            Row(Modifier.fillMaxHeight().clip(CircleShape).clickable { ac(if (s.ev) "ayar" else "kalkan") }.padding(start = if (s.ev) 14.dp else 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (kapali) Icons.Outlined.RemoveModerator else Icons.Outlined.Shield, "Koruma", Modifier.size(22.dp), tint = if (kapali) renk.copy(alpha = 0.5f) else r)
                if (!s.ev && !kapali && s.engel > 0) Text("${s.engel}", Modifier.padding(start = 3.dp), color = r, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            if (!s.ev && s.url.startsWith("http:")) Icon(Icons.Outlined.NoEncryption, "Güvenli değil", Modifier.padding(end = 6.dp).size(18.dp), tint = Kirmizi)
            Text(if (s.ev) "Ara ya da adres yaz" else s.host.removePrefix("www.").ifEmpty { s.url }, Modifier.weight(1f), color = if (s.ev) renk.copy(alpha = 0.65f) else renk, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (s.videolar.isNotEmpty()) Dugme(Icons.Outlined.Download, "Videoyu indir", Kirmizi, m = Modifier.width(40.dp)) { ac("video") }
            if (m.vpnDurum == "Açık") Text("VPN", Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF1F6FEB)).padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (s.ev) Dugme(Icons.Outlined.Mic, "Sesle ara", renk) { m.act.konus() }
            else Dugme(if (s.ilerleme < 100) Icons.Outlined.Close else Icons.Outlined.Refresh, if (s.ilerleme < 100) "Durdur" else "Yenile", renk) { if (s.ilerleme < 100) s.web?.stopLoading() else m.yenile() }
        }
        Box(Modifier.size(48.dp).shadow(golge, CircleShape).clip(CircleShape).background(kart).clickable { m.cek(s); ac("sekmeler") }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(23.dp).border(2.dp, renk, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) { Text("${m.sekmeler.count { it.gizli == s.gizli }}", color = renk, fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold) }
        }
        Box(Modifier.size(48.dp).shadow(golge, CircleShape).clip(CircleShape).background(kart).clickable { ac("menu") }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.MoreHoriz, "Menü", Modifier.size(25.dp), tint = renk) }
    }
}

/** Ana sayfanın üstündeki gökyüzü; saate göre değişir, altta zemine karışır. */
@Composable
fun Gokyuzu(m: Modifier) {
    val saat = remember { LocalDateTime.now().hour }; val zemin = Zemin; val koyu = gece
    val r = when {
        koyu -> listOf(0xFF1C2B4A, 0xFF253A5E, 0xFF0F1B30, 0xFFE9EEF9)
        saat in 6..9 -> listOf(0xFFA9CBF7, 0xFFFFDDBE, 0xFF7A9CCB, 0xFFFFF1CF)
        saat in 10..16 -> listOf(0xFF8EC1FF, 0xFFD5EAFF, 0xFF6D9FDC, 0xFFFFF8DC)
        saat in 17..19 -> listOf(0xFF9AA6EC, 0xFFFFC7A3, 0xFF6F78B8, 0xFFFFE3AE)
        else -> listOf(0xFFA5B6EA, 0xFFDDE2FA, 0xFF7E8DC4, 0xFFFFFFFF)
    }.map { Color(it) }
    Canvas(m) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(r[0], r[1])))
        if (koyu) listOf(0.08f to 0.30f, 0.21f to 0.16f, 0.34f to 0.36f, 0.47f to 0.20f, 0.60f to 0.34f, 0.90f to 0.24f, 0.95f to 0.42f, 0.13f to 0.46f).forEach { (x, y) -> drawCircle(Color.White.copy(alpha = 0.55f), 1.1.dp.toPx(), Offset(w * x, h * y)) }
        val g = Offset(w * 0.76f, h * 0.42f)
        drawCircle(Brush.radialGradient(listOf(r[3].copy(alpha = if (koyu) 0.25f else 0.8f), Color.Transparent), g, h * 0.36f), h * 0.36f, g); drawCircle(r[3], h * 0.065f, g)
        // Üç sıra dağ, uzaktan yakına
        fun dag(t: Float, a: Float, vararg y: Float) { val p = Path(); p.moveTo(0f, h); p.lineTo(0f, h * y[0]); val adim = w / (y.size - 1)
            for (i in 1 until y.size) { val x = adim * i; p.cubicTo(x - adim * 0.55f, h * y[i - 1], x - adim * 0.45f, h * y[i], x, h * y[i]) }; p.lineTo(w, h); p.close(); drawPath(p, r[2].copy(alpha = a * t)) }
        dag(1f, 0.28f, 0.60f, 0.49f, 0.58f, 0.46f, 0.57f, 0.52f, 0.60f); dag(1f, 0.36f, 0.62f, 0.66f, 0.56f, 0.65f, 0.58f, 0.67f, 0.61f); dag(1f, 0.45f, 0.74f, 0.67f, 0.73f, 0.68f, 0.74f, 0.69f)
        drawRect(Brush.verticalGradient(listOf(zemin.copy(alpha = 0f), zemin.copy(alpha = 0.75f), zemin), startY = h * 0.45f, endY = h * 0.92f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnaSayfa(m: Motor, s: Sekme, ac: (String) -> Unit) {
    val v = m.veri; val a = v.ayar; var ekle by remember { mutableStateOf(false) }; var sil by remember { mutableStateOf<Yer?>(null) }
    val renk = if (s.gizli) Color.White else Yazi; val soluk = renk.copy(alpha = 0.68f); val kart = if (s.gizli) MorKutu else Kart; val vurgu = if (s.gizli) Color(0xFF9CC2FF) else Mavi; val cizgi = if (s.gizli) Color.White.copy(alpha = 0.12f) else Cizgi
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(if (s.gizli) 40.dp else 66.dp))
        if (s.gizli) Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(44.dp), tint = Color.White)
        Text(if (s.gizli) "Gizli sekme" else "Tarayıcı", color = renk, fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.2).sp)
        Text(if (s.gizli) "Geçmişe yazılmaz; son gizli sekme kapanınca çerezler silinir. İnternet sağlayıcın ve girdiğin siteler seni yine görebilir." else if (v.engellenen == 0L) "Reklamsız ve izleyicisiz" else "${sayi(v.engellenen)} reklam ve izleyici engellendi",
            Modifier.padding(top = 2.dp), color = soluk, fontSize = 15.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth().height(58.dp).shadow(if (s.gizli || gece) 0.dp else 4.dp, CircleShape).clip(CircleShape).background(kart).border(1.dp, cizgi, CircleShape).clickable { ac("adres") }.padding(start = 18.dp, end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, null, Modifier.size(23.dp), tint = renk)
            val ornek = remember { listOf("hava durumu", "100 dolar", "son depremler", "namaz vakitleri", "250 + %20", "5 mil kaç km").random() }
            Text("Ör. $ornek", Modifier.weight(1f).padding(horizontal = 10.dp), color = soluk, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(44.dp).clip(CircleShape).background(vurgu.copy(alpha = 0.14f)).clickable { ac("zeka") }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.AutoAwesome, "Yapay zekâya sor", Modifier.size(22.dp), tint = vurgu) }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.height(44.dp).clip(CircleShape).background(Color(0xFF1F6FEB)).clickable { ac("adres") }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Text("Ara", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Durum(Icons.Outlined.Shield, "Reklam engelleme", a.engel != Koruma.KAPALI, renk, Modifier.weight(1f)) { ac("ayar") }
            VerticalDivider(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), color = cizgi)
            Durum(Icons.Outlined.Cookie, "Çerez reddetme", a.cerez, renk, Modifier.weight(1f)) { ac("ayar") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Favoriler", Modifier.weight(1f), color = renk, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Yer imleri", Modifier.clip(CircleShape).clickable { ac("imler") }.padding(horizontal = 10.dp, vertical = 12.dp), color = vurgu, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        (v.kisa + null).chunked(5).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                r.forEach { y ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = { if (y != null) sil = y }) { if (y == null) ekle = true else m.git(y.url) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (y != null) Box(Modifier.border(1.dp, cizgi, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(if (s.gizli) Color.White else Kart)) { SiteIkon(y.ad, y.url, 52, indir = a.vpn == 0) }
                        else Box(Modifier.size(52.dp).border(1.dp, cizgi, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(kart), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, null, tint = renk) }
                        Text(y?.ad ?: "Ekle", Modifier.padding(top = 5.dp, start = 2.dp, end = 2.dp), color = renk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(5 - r.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (!s.gizli && a.kartlar) {
            Spacer(Modifier.height(8.dp)); if (a.vpn == 0) Kartlar(m, ac)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Kutucuk(Icons.Outlined.Newspaper, "Haberler", Modifier.weight(1f)) { ac("haber") }; Kutucuk(Icons.Outlined.Calculate, "Araçlar", Modifier.weight(1f)) { ac("arac") }
                Kutucuk(Icons.Outlined.WarningAmber, "Afet", Modifier.weight(1f)) { ac("afet") }; Kutucuk(Icons.Outlined.Description, "R. Gazete", Modifier.weight(1f)) { ac("gazete") }
            }
        }
        if (!s.gizli) v.gecmis.firstOrNull()?.let { y ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(20.dp)).background(Kart).border(1.dp, Cizgi, RoundedCornerShape(20.dp)).clickable { m.git(y.url) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                SiteIkon(y.ad, y.url, 42); Column(Modifier.weight(1f).padding(start = 12.dp)) { Text("Kaldığın yer", color = Soluk, fontSize = 13.sp); Text(y.ad, color = Yazi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
    if (ekle) {
        var ad by remember { mutableStateOf("") }; var u by remember { mutableStateOf("") }
        AlertDialog({ ekle = false }, { TextButton({ if (u.isNotBlank()) { val x = m.adres(u, false); m.degis { it.copy(kisa = it.kisa + Yer(ad.ifBlank { Uri.parse(x).host?.removePrefix("www.") ?: u }, x)) } }; ekle = false }) { Text("Ekle") } }, dismissButton = { TextButton({ ekle = false }) { Text("Vazgeç") } },
            title = { Text("Favori ekle") }, text = { Column { OutlinedTextField(ad, { ad = it }, label = { Text("Ad") }, singleLine = true); Spacer(Modifier.height(8.dp)); OutlinedTextField(u, { u = it }, label = { Text("Adres") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)) } })
    }
    sil?.let { y -> AlertDialog({ sil = null }, { TextButton({ m.degis { it.copy(kisa = it.kisa - y) }; sil = null }) { Text("Kaldır") } }, dismissButton = { TextButton({ sil = null }) { Text("Vazgeç") } }, text = { Text("${y.ad} favorilerden kaldırılsın mı?") }) }
}

@Composable
private fun Durum(ic: ImageVector, ad: String, acik: Boolean, renk: Color, m: Modifier, tik: () -> Unit) = Row(m.clip(RoundedCornerShape(16.dp)).clickable(onClick = tik).padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(ic, null, Modifier.size(25.dp), tint = renk)
    Column(Modifier.padding(start = 9.dp)) { Text(ad, color = renk, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) { Text(if (acik) "Açık" else "Kapalı", color = renk.copy(alpha = 0.68f), fontSize = 13.sp, lineHeight = 16.sp); Box(Modifier.padding(start = 5.dp).size(7.dp).clip(CircleShape).background(if (acik) Color(0xFF2FAE6B) else Color(0xFFD9423B))) } }
}

@Composable
private fun Kutucuk(ic: ImageVector, ad: String, m: Modifier, tik: () -> Unit) = Column(m.clip(RoundedCornerShape(18.dp)).background(Kart).border(1.dp, Cizgi, RoundedCornerShape(18.dp)).clickable(onClick = tik).padding(vertical = 13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(ic, null, Modifier.size(25.dp), tint = Mavi); Text(ad, Modifier.padding(top = 6.dp), color = Yazi, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }

fun havaIkon(k: Int, gunduz: Boolean) = when (k) { 0, 1 -> if (gunduz) Icons.Outlined.WbSunny else Icons.Outlined.NightsStay; 2 -> Icons.Outlined.WbCloudy; 3 -> Icons.Outlined.Cloud; 45, 48 -> Icons.Outlined.Dehaze; in 71..77, 85, 86 -> Icons.Outlined.AcUnit; in 95..99 -> Icons.Outlined.Thunderstorm; else -> Icons.Outlined.WaterDrop }

/** Hava, sıradaki namaz vakti ve sıradaki maç. */
@Composable
private fun Kartlar(m: Motor, ac: (String) -> Unit) {
    val c = m.act.applicationContext; val il = ilBul(m.veri.ayar.il)
    var hava by remember(il.ad) { mutableStateOf<HavaDurumu?>(null) }; var namaz by remember(il.ad) { mutableStateOf<Namaz?>(null) }; var mac by remember { mutableStateOf<Mac?>(null) }; var z by remember { mutableStateOf(LocalDateTime.now(ISTANBUL)) }
    LaunchedEffect(il.ad) { while (true) { z = LocalDateTime.now(ISTANBUL); Bilgi.hava(c, il)?.let { hava = it }; Bilgi.namaz(c, il)?.let { namaz = it }; kotlinx.coroutines.delay(60_000) } }
    LaunchedEffect(Unit) { Bilgi.maclar(c)?.let { mac = siradakiMac(it) } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val h = hava; BilgiKart(if (h == null) Icons.Outlined.Cloud else havaIkon(h.kod, h.gunduz), h?.let { "${it.derece}°" } ?: "–", il.ad, Color(0xFF2B7DE9), Modifier.weight(1f)) { ac("hava") }
        val n = namaz?.siradaki(z); BilgiKart(Icons.Outlined.Schedule, n?.first ?: "Namaz", n?.second?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "–", Color(0xFF1E9E63), Modifier.weight(1f)) { ac("namaz") }
        val k = mac; val bjk = k != null && ("Beşiktaş" in k.ev || "Beşiktaş" in k.dep)
        BilgiKart(Icons.Outlined.SportsSoccer, if (bjk) (if ("Beşiktaş" in k!!.ev) k.dep else k.ev) else "Fikstür", if (bjk) k!!.zaman.format(DateTimeFormatter.ofPattern(if (k.saatli) "d MMM HH:mm" else "d MMM", TR)) else "Süper Lig", Color(0xFFE0703A), Modifier.weight(1f)) { ac("mac") }
    }
}
@Composable
private fun BilgiKart(ic: ImageVector, ust: String, alt: String, r: Color, m: Modifier, tik: () -> Unit) = Column(m.clip(RoundedCornerShape(20.dp)).background(Kart).background(Brush.verticalGradient(listOf(r.copy(alpha = if (gece) 0.30f else 0.24f), r.copy(alpha = if (gece) 0.18f else 0.11f)))).clickable(onClick = tik).padding(horizontal = 8.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(ic, null, Modifier.size(25.dp), tint = if (gece) androidx.compose.ui.graphics.lerp(r, Color.White, 0.35f) else r)
    Text(ust, Modifier.padding(top = 6.dp), color = Yazi, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(alt, color = if (gece) Soluk else Color(0xFF4A5362), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
