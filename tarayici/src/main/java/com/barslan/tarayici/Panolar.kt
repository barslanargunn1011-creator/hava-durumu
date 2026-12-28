package com.barslan.tarayici

import android.app.DownloadManager
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.URLEncoder
import kotlin.concurrent.thread

@Composable
private fun Satir(ic: ImageVector, ad: String, tik: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = tik).padding(horizontal = 24.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(ic, null, tint = Yazi); Text(ad, Modifier.padding(start = 18.dp), color = Yazi, fontSize = 17.sp) }
@Composable
private fun Anahtar(ad: String, not: String, acik: Boolean, degis: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { degis(!acik) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(ad, color = Yazi, fontSize = 16.sp); if (not.isNotEmpty()) Text(not, color = Soluk, fontSize = 13.sp, lineHeight = 17.sp) }; Switch(acik, degis) }
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Secenek(ad: String, l: List<String>, i: Int, sec: (Int) -> Unit) = Column(Modifier.padding(vertical = 8.dp)) {
    Text(ad, color = Yazi, fontSize = 16.sp)
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        l.forEachIndexed { k, t -> Text(t, Modifier.clip(RoundedCornerShape(50)).background(if (k == i) Color(0xFF1F6FEB) else Kutu).clickable { sec(k) }.padding(horizontal = 16.dp, vertical = 10.dp), color = if (k == i) Color.White else Yazi, fontSize = 15.sp) }
    }
}
@Composable
private fun Bolum(ad: String, ic: @Composable ColumnScope.() -> Unit) {
    Text(ad, Modifier.padding(start = 24.dp, top = 20.dp, bottom = 8.dp), color = Mavi, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Column(Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Kart).padding(horizontal = 16.dp, vertical = 8.dp), content = ic)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Alttan(kapat: () -> Unit, ic: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(kapat, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Zemin) { Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), content = ic) }

@Composable
fun Menu(m: Motor, s: Sekme, ac: (String) -> Unit, kapat: () -> Unit) {
    val act = m.act; val im = m.imler(s.gizli).firstOrNull { it.url == s.url }; var zeka by remember { mutableStateOf(false) }
    Alttan(kapat) {
        if (!s.ev) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Dugme(Icons.Outlined.ArrowBack, "Geri") { kapat(); m.geri() }
            Dugme(Icons.Outlined.ArrowForward, "İleri", acik = s.ileri) { s.web?.goForward(); kapat() }
            Dugme(if (im == null) Icons.Outlined.StarBorder else Icons.Outlined.Star, "Yer imi", if (im == null) Yazi else Color(0xFFE09A00)) { m.imDegis(s.gizli) { v -> if (im == null) listOf(Yer(s.baslik.ifBlank { s.host }, Temiz.link(s.url))) + v else v - im }; m.mesaj(if (im == null) (if (s.gizli) "Gizli yer imlerine eklendi" else "Yer imlerine eklendi") else "Yer imi silindi"); kapat() }
            Dugme(Icons.Outlined.Share, "Paylaş") { kapat(); act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Temiz.link(s.url)), null)) }
            Dugme(Icons.Outlined.Home, "Ana sayfa") { m.eve(); kapat() }
        }
        Satir(Icons.Outlined.Add, "Yeni sekme") { m.yeni(); kapat() }
        Satir(Icons.Outlined.VisibilityOff, "Yeni gizli sekme") { m.yeni(gizli = true); kapat() }
        if (m.kapanan.isNotEmpty()) Satir(Icons.Outlined.Restore, "Kapatılan sekmeyi geri aç") { m.geriAc(); kapat() }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Satir(Icons.Outlined.History, "Geçmiş") { ac("gecmis") }
        Satir(Icons.Outlined.Download, "İndirilenler") { kapat(); runCatching { act.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }.onFailure { m.mesaj("Dosya Yöneticisi'nde Download klasörüne bak") } }
        Satir(Icons.Outlined.StarBorder, "Yer imleri") { ac("imler") }
        if (!s.ev) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Satir(Icons.Outlined.AutoAwesome, "Yapay zekâya sor") { zeka = !zeka }
            if (zeka) Column(Modifier.padding(start = 28.dp)) { listOf("Sayfayı özetle" to "Bu sayfayı Türkçe, kısa ve anlaşılır özetle.", "Basitçe anlat" to "Bu sayfada anlatılanı hiç bilmeyen birine anlatır gibi Türkçe açıkla.", "Doğru mu, kontrol et" to "Bu sayfadaki iddiaları kontrol et; hangileri doğru, hangileri şüpheli, Türkçe yaz.").forEach { (ad, i) -> Satir(Icons.Outlined.ChevronRight, ad) { kapat(); m.zekaya(i) } }
                Text("Sayfanın yazısı, seçtiğin yapay zekâ uygulamasına gönderilir.", Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), color = Soluk, fontSize = 13.sp) }
            Satir(Icons.Outlined.ContentCopy, "Linki kopyala") { m.kopyala(s.url); kapat() }
            Satir(Icons.Outlined.Search, "Sayfada bul") { ac("bul") }
            Satir(Icons.Outlined.MenuBook, "Okuma modu") { ac("oku") }
            Satir(Icons.Outlined.Translate, "Türkçeye çevir") { kapat(); m.git("https://translate.google.com/translate?sl=auto&tl=tr&u=" + URLEncoder.encode(s.url, "UTF-8"), s) }
            Satir(Icons.Outlined.VideoFile, "Bu sayfadaki videoyu indir") { m.videoTara(s); ac("video") }
            Satir(Icons.Outlined.PictureAsPdf, "PDF kaydet ya da yazdır") { kapat(); m.pdf() }
            Satir(Icons.Outlined.AddToHomeScreen, "Telefonun ana ekranına ekle") { kapat(); if (!anaEkrana(act, s.baslik.ifBlank { s.host }, s.url)) m.mesaj("Ana ekran buna izin vermedi") }
            Satir(Icons.Outlined.Home, "Favorilere ekle") { m.degis { it.copy(kisa = it.kisa + Yer(s.baslik.ifBlank { s.host }.take(24), s.url)) }; m.mesaj("Favorilere eklendi"); kapat() }
        }
        Satir(Icons.Outlined.DesktopWindows, if (m.veri.ayar.masaustu) "Mobil siteye dön" else "Masaüstü sitesi") { m.ayarla { it.copy(masaustu = !it.masaustu) }; if (!s.ev) m.yenile(); kapat() }
        Satir(Icons.Outlined.DarkMode, if (m.veri.ayar.karanlik) "Karanlık sayfayı kapat" else "Karanlık sayfa") { m.ayarla { it.copy(karanlik = !it.karanlik) }; kapat() }
        Satir(Icons.Outlined.VpnKey, "VPN: " + (if (m.veri.ayar.vpn == 0) "kurulmadı" else m.vpnDurum.lowercase(TR))) { if (m.veri.ayar.vpn == 0) ac("ayar") else { if (m.vpnDurum == "Açık") m.vpnKapat() else m.vpnAc(); kapat() } }
        Satir(Icons.Outlined.Settings, "Ayarlar") { ac("ayar") }
    }
}

/** Brave'deki gibi bu siteye özel koruma. */
@Composable
fun Kalkan(m: Motor, s: Sekme, ac: (String) -> Unit, kapat: () -> Unit) {
    val a = m.veri.ayar; val h = Koruma.kok(s.host); val acik = !a.kapaliMi(s.host)
    val degis = { f: (Ayar) -> Ayar -> m.ayarla(f); m.yenile() }
    Alttan(kapat) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Koruma ${if (acik) "açık" else "kapalı"}", color = Yazi, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text(h, color = Soluk, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Switch(acik, { on -> degis { it.copy(kapali = if (on) it.kapali.filterNot { k -> s.host == k || s.host.endsWith(".$k") }.toSet() else it.kapali + h) } })
            }
            if (acik) {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AcikMavi).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${s.engel}", color = Mavi, fontSize = 34.sp, fontWeight = FontWeight.Bold); Column(Modifier.padding(start = 14.dp)) { Text("reklam ve izleyici engellendi", color = Yazi, fontSize = 15.sp); if (s.cerez) Text("Çerez penceresi reddedildi ya da gizlendi", color = Yazi, fontSize = 14.sp) }
                }
                Anahtar("Bu sitede scriptleri engelle", "Çoğu site scriptsiz düzgün çalışmaz.", !a.jsVar(s.host)) { on -> if (a.script) m.mesaj("Scriptler ayarlardan her sitede kapalı") else degis { it.copy(scriptsiz = if (on) it.scriptsiz + h else it.scriptsiz.filterNot { k -> s.host == k || s.host.endsWith(".$k") }.toSet()) } }
            } else Text("Bu sitede reklamlar, izleyiciler ve çerez pencereleri görünür.", Modifier.padding(vertical = 14.dp), color = Soluk, fontSize = 15.sp)
            Text("Site bozuk görünüyorsa korumayı kapatıp dene.", Modifier.padding(vertical = 6.dp), color = Soluk, fontSize = 14.sp)
            TextButton({ ac("ayar") }) { Text("Genel koruma ayarları") }
        }
    }
}

/** Sayfada bulunan videolar ve kaliteleri. */
@Composable
fun Videolar(m: Motor, s: Sekme, kapat: () -> Unit) {
    var kal by remember { mutableStateOf<List<Hls.Kalite>?>(null) }; var not by remember { mutableStateOf("") }; val boy = remember { mutableStateMapOf<String, String>() }
    val l = s.videolar.toList(); val vpn = m.vpnDurum == "Açık"
    LaunchedEffect(l.size) {
        if (vpn) return@LaunchedEffect
        val k = m.istek(s)
        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            l.filter { !it.hls }.take(10).forEach { v -> runCatching { val c = k.ac(v.url, 0, 1); val t = c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: c.contentLengthLong; c.disconnect(); if (t > 1000) boy[v.url] = android.text.format.Formatter.formatShortFileSize(m.act, t) } }
            var koru = false; var canli = false
            val metin = l.filter { it.hls }.take(8).mapNotNull { v -> runCatching { v.url to k.metin(v.url) }.getOrNull() }; val ana = metin.filter { Hls.anaMi(it.second) }.flatMap { Hls.kaliteler(it.second, it.first) }
            val duz = if (ana.isNotEmpty()) emptyList() else metin.mapNotNull { (u, t) -> val x = Hls.liste(t, u); if (x.korumali) { koru = true; null } else if (x.canli) { canli = true; null } else if (x.parcalar.isEmpty()) null else Hls.Kalite("Video (${(x.sure / 60).toInt()} dk ${(x.sure % 60).toInt()} sn)", u, null, 0) }
            (ana + duz) to (if (koru) "Bu video korumalı, indirilemiyor." else if (canli) "Canlı yayınlar indirilemiyor." else "")
        }
        kal = r.first; not = r.second
    }
    Alttan(kapat) {
        Text("Videoyu indir", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), color = Yazi, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        val yt = s.host.endsWith("youtube.com") || s.host.endsWith("netflix.com")
        if (vpn) Text("Video indirme VPN'den geçmez ve IP adresini gösterir. Önce VPN'i kapat.", Modifier.padding(24.dp), color = Soluk)
        else {
            kal?.forEach { k -> Satir(Icons.Outlined.Download, if (k.ad.endsWith("p")) "${k.ad} MP4" else k.ad) { kapat(); m.videoIndir(s, k) } }
            l.filter { !it.hls }.forEach { v -> Satir(Icons.Outlined.Download, (Uri.parse(v.url).lastPathSegment?.take(34) ?: "Video") + (boy[v.url]?.let { " · $it" } ?: "")) { kapat(); m.indir(s, v.url, mime = if (v.url.contains(".webm")) "video/webm" else "video/mp4", cd = null) } }
            if (l.any { it.hls } && kal == null) Text("Kaliteler okunuyor…", Modifier.padding(horizontal = 24.dp, vertical = 10.dp), color = Soluk)
            if (not.isNotEmpty()) Text(not, Modifier.padding(horizontal = 24.dp, vertical = 10.dp), color = Soluk)
            if (l.isEmpty() || (kal?.isEmpty() == true && l.none { !it.hls } && not.isEmpty())) Text(if (yt) "Bu sitenin videoları korumalı, indirilemiyor." else "İndirilebilecek video bulunamadı. Videoyu başlatıp yeniden dene.", Modifier.padding(24.dp), color = Soluk)
            Text("Yalnızca indirme hakkın olan videoları indir.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Soluk, fontSize = 13.sp)
        }
    }
}

@Composable
fun UzunBas(m: Motor, s: Sekme, u: Uzun) {
    val kapat = { m.uzun = null }
    Alttan(kapat) {
        (u.link ?: u.resim)?.let { Text(it, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Soluk, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        u.link?.let { l ->
            Satir(Icons.Outlined.Add, "Yeni sekmede aç") { kapat(); m.yeni(l, s.gizli, false, s.id); m.mesaj("Arka planda açıldı") }
            if (!s.gizli) Satir(Icons.Outlined.VisibilityOff, "Gizli sekmede aç") { kapat(); m.yeni(l, true) }
            Satir(Icons.Outlined.ContentCopy, "Bağlantıyı kopyala") { m.kopyala(l); kapat() }
            Satir(Icons.Outlined.Share, "Bağlantıyı paylaş") { kapat(); m.act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Temiz.link(l)), null)) }
            Satir(Icons.Outlined.Download, "Bağlantıyı indir") { kapat(); m.indir(s, l) }
        }
        u.resim?.let { r ->
            Satir(Icons.Outlined.Image, "Resmi yeni sekmede aç") { kapat(); m.yeni(r, s.gizli, true, s.id) }
            Satir(Icons.Outlined.Download, "Resmi indir") { kapat(); m.indir(s, r) }
        }
    }
}

@Composable
fun Ayarlar(m: Motor, kapat: () -> Unit) {
    val a = m.veri.ayar; val act = m.act; val d = { f: (Ayar) -> Ayar -> m.ayarla(f) }
    var temiz by remember { mutableStateOf(false) }; var tik by remember { mutableIntStateOf(0) }
    Sayfa("Ayarlar", kapat) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Bolum("Koruma") {
                Secenek("Reklam ve izleyici engeli", listOf("Kapalı", "Standart", "Sıkı"), a.engel) { i -> d { it.copy(engel = i) } }
                Text("Sıkı daha çok şey engeller, bazı siteler bozulabilir.", color = Soluk, fontSize = 13.sp)
                Anahtar("Çerez pencerelerini reddet", "Reddetme düğmesi yoksa kabul etmeden gizler.", a.cerez) { v -> d { it.copy(cerez = v) } }
                Anahtar("Üçüncü taraf çerezlerini engelle", "Siteler arası izlemeyi keser.", a.ucuncu) { v -> d { it.copy(ucuncu = v) } }
                Anahtar("Bağlantıları HTTPS'e yükselt", "Desteklemeyen siteler HTTP ile açılır.", a.https) { v -> d { it.copy(https = v, sadeceHttps = v && it.sadeceHttps) } }
                if (a.https) Anahtar("Yalnızca HTTPS", "Şifresiz siteler hiç açılmaz.", a.sadeceHttps) { v -> d { it.copy(sadeceHttps = v) } }
                Anahtar("Linklerdeki takip kodlarını sil", "utm, fbclid, gclid gibi ekler.", a.takip) { v -> d { it.copy(takip = v) } }
                Anahtar("Scriptleri engelle", "Bütün sitelerde. Çoğu site düzgün çalışmaz.", a.script) { v -> if (!v) d { it.copy(script = false) } else m.soru = Soru("Scriptler kapanınca çoğu site bozulur: girişler, videolar ve menüler çalışmaz. Yine de engellensin mi?", "Engelle") { e -> if (e) d { it.copy(script = true) } } }
                Anahtar("Sitelere \"beni izleme\" de", "GPC isteği. Uymak sitenin elindedir.", a.gpc) { v -> d { it.copy(gpc = v) } }
                Anahtar("Zararlı siteleri uyar", "Google Güvenli Tarama.", a.guvenli) { v -> d { it.copy(guvenli = v) } }
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(key(tik) { if (Koruma.yukleniyor) "Liste iniyor…" else "Listede ${sayi(Koruma.sayi.toLong())} adres var" }, Modifier.weight(1f), color = Soluk, fontSize = 14.sp)
                    TextButton({ m.mesaj("Liste iniyor"); thread { val ok = Koruma.guncelle(act.applicationContext, m.ayar); m.ana.post { tik++; m.mesaj(if (ok) "Liste güncellendi" else "Liste indirilemedi") } } }) { Text("Güncelle") }
                }
            }
            Bolum("Sosyal medya engeli") {
                Text("Başka sitelerdeki bu düğme ve gömülü içerikler yüklenmez.", color = Soluk, fontSize = 13.sp)
                listOf("facebook" to "Facebook ve Instagram", "x" to "X (Twitter)", "linkedin" to "LinkedIn", "google" to "Google ile giriş düğmeleri").forEach { (k, ad) -> Anahtar(ad, "", k in a.sosyal) { v -> d { it.copy(sosyal = if (v) it.sosyal + k else it.sosyal - k) } } }
            }
            Bolum("VPN") {
                Secenek("Bağlantı", listOf("Yok", "Tor (Orbot)", "Kendi sunucum"), a.vpn) { i -> d { it.copy(vpn = i) }; if (i == 0) { m.vpnKapat(); m.vpnDurum = "" } else m.vpnAc() }
                if (a.vpn != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Durum: ${m.vpnDurum}", Modifier.weight(1f), color = if (m.vpnDurum == "Açık") Yesil else Yazi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); TextButton({ if (m.vpnDurum == "Açık") m.vpnKapat() else m.vpnAc() }) { Text(if (m.vpnDurum == "Açık") "Kapat" else "Bağlan") } }
                    Anahtar("Açılışta kendiliğinden bağlan", "Bağlanamazsa sayfalar açılmaz, IP adresin görünmez.", a.vpnOto) { v -> d { it.copy(vpnOto = v) } }
                }
                if (a.vpn == 1) {
                    Text("Trafiğin Tor ağından geçer, siteler IP adresini göremez. Ücretsizdir ama yavaştır, bazı siteler doğrulama ister. Orbot'u bir kez açıp başlatman gerekir.", color = Soluk, fontSize = 13.sp, lineHeight = 18.sp)
                    if (!m.orbot) TextButton({ runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=org.torproject.android"))) }.onFailure { kapat(); m.yeni("https://orbot.app") } }) { Text("Orbot'u yükle") }
                    else TextButton({ act.packageManager.getLaunchIntentForPackage("org.torproject.android")?.let { act.startActivity(it) } }) { Text("Orbot'u aç") }
                }
                if (a.vpn == 2) {
                    var t by remember { mutableStateOf(a.sunucu) }
                    OutlinedTextField(t, { t = it; d { x -> x.copy(sunucu = it.trim()) } }, Modifier.fillMaxWidth(), label = { Text("https://sunucu:port ya da socks://…") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    Text("Yalnızca güvendiğin sunucuyu yaz. Bedava vekil sunucular trafiğini izleyebilir.", Modifier.padding(vertical = 6.dp), color = Soluk, fontSize = 13.sp)
                }
            }
            Bolum("DNS") {
                var t by remember { mutableStateOf(a.dnsKendi) }; var sonuc by remember { mutableStateOf("") }; var sil by remember { mutableStateOf(false) }
                val hazir = if (a.dnsKendi.isEmpty()) HAZIR_DNS else listOf("Kendi DNS'im" to a.dnsKendi) + HAZIR_DNS
                Anahtar("Özel DNS", if (a.dnsAcik) "Açık: " + (hazir.firstOrNull { it.second == a.dns }?.first ?: a.dns) else "Kapalı, telefonun DNS'i kullanılıyor", a.dnsAcik) { v ->
                    m.dnsAyar { x -> x.copy(dnsAcik = v, dns = if (v && x.dns.isEmpty()) x.dnsKendi.ifEmpty { HAZIR_DNS[0].second } else x.dns) } }
                if (a.dnsAcik) Secenek("DNS sunucusu", hazir.map { it.first }, hazir.indexOfFirst { it.second == a.dns }) { i -> sonuc = ""; m.dnsAyar { it.copy(dns = hazir[i].second) } }
                OutlinedTextField(t, { t = it; sonuc = "" }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Kendi DNS adresin") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Text("Örnek: 1.1.1.1, dns.adguard-dns.com ya da https://dns.google/dns-query", Modifier.padding(top = 6.dp), color = Soluk, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ sonuc = "Deneniyor…"; m.dnsDene(t) { sonuc = it } }, enabled = t.isNotBlank()) { Text("Dene") }
                    TextButton({ val y = t.trim(); if (Cozucu.gecerli(y)) { m.dnsAyar { it.copy(dnsAcik = true, dns = y, dnsKendi = y) }; t = y; sonuc = "Kaydedildi ve açıldı" } else sonuc = "Adres yanlış yazılmış" }, enabled = t.isNotBlank()) { Text("Kaydet") }
                    if (a.dnsKendi.isNotEmpty()) TextButton({ sil = true }) { Text("Sil", color = Kirmizi) }
                }
                if (sonuc.isNotEmpty()) Text(sonuc, color = Yazi, fontSize = 14.sp)
                Text("Yalnızca bu tarayıcıda geçerlidir. VPN açıkken DNS'i VPN belirler.", color = Soluk, fontSize = 13.sp)
                if (sil) AlertDialog({ sil = false }, { TextButton({ m.dnsAyar { x -> if (x.dns == x.dnsKendi) x.copy(dnsAcik = false, dns = "", dnsKendi = "") else x.copy(dnsKendi = "") }; t = ""; sonuc = ""; sil = false }) { Text("Sil", color = Kirmizi) } },
                    dismissButton = { TextButton({ sil = false }) { Text("Vazgeç") } }, text = { Text("Kayıtlı DNS adresin silinsin mi?\n${a.dnsKendi}") })
            }
            Bolum("Arama") {
                Secenek("Arama motoru", MOTORLAR.map { it.first }, a.motor) { i -> d { it.copy(motor = i) } }
                Anahtar("Google doğrulama isterse DuckDuckGo'da aç", "Resim seçme sayfası çıkınca arama kendiliğinden oraya geçer.", a.gecis) { v -> d { it.copy(gecis = v) } }
                Anahtar("Yazarken öneri göster", "Yazdıkların arama motoruna gider; kur, hava ve sözlük yanıtları da böyle gelir. Gizli sekmede ve VPN açıkken kapalıdır.", a.oneri) { v -> d { it.copy(oneri = v) } }
                Secenek("Gizli sekmede", MOTORLAR.map { it.first }, a.gizliMotor) { i -> d { it.copy(gizliMotor = i) } }
            }
            Bolum("Görünüm") {
                Secenek("Tema", listOf("Sistem", "Gündüz", "Gece"), a.tema) { i -> d { it.copy(tema = i) } }
                Secenek("Adres çubuğu", listOf("Üstte", "Altta"), if (a.altta) 1 else 0) { i -> d { it.copy(altta = i == 1) } }
                Anahtar("Ana sayfada bilgi kartları", "Hava, namaz, maç, haberler ve araçlar.", a.kartlar) { v -> d { it.copy(kartlar = v) } }
                Row(Modifier.fillMaxWidth().clickable { if (!AramaWidget.ekle(m.act)) m.mesaj("Ana ekrana uzun basıp Widget'lardan Tarayıcı'yı seç") }.padding(vertical = 14.dp)) { Text("Ana ekrana arama çubuğu ekle", color = Yazi, fontSize = 16.sp) }
                var iller by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().clickable { iller = true }.padding(vertical = 14.dp)) { Text("İl (hava ve namaz için)", Modifier.weight(1f), color = Yazi, fontSize = 16.sp); Text(a.il, color = Mavi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                if (iller) IlListesi(m) { iller = false }
                Anahtar("Küçük pencerede video", "Başka uygulamaya geçince oynayan video köşede sürer.", a.kucuk) { v -> d { it.copy(kucuk = v) } }
                Anahtar("Veri ve pil tasarrufu", "Resimler ve kendiliğinden başlayan videolar yüklenmez.", a.tasarruf) { v -> d { it.copy(tasarruf = v) } }
                Anahtar("Karanlık sayfa", "Açık renkli siteleri koyulaştırır.", a.karanlik) { v -> d { it.copy(karanlik = v) } }
                Anahtar("Her sitede yakınlaştırabil", "Yakınlaştırmayı engelleyen sitelerde de.", a.zum) { v -> d { it.copy(zum = v) } }
                Anahtar("Masaüstü sitesi", "", a.masaustu) { v -> d { it.copy(masaustu = v) } }
                Text("Yazı boyutu: %${a.yazi}", Modifier.padding(top = 8.dp), color = Yazi, fontSize = 16.sp)
                Slider(a.yazi.toFloat(), { v -> d { it.copy(yazi = (v / 10).toInt() * 10) } }, valueRange = 70f..200f, steps = 12)
            }
            Bolum("Siteler") {
                Anahtar("Açılır pencereleri engelle", "", a.pencere) { v -> d { it.copy(pencere = v) } }
                Anahtar("Videolar kendiliğinden başlasın", "", a.otoOynat) { v -> d { it.copy(otoOynat = v) } }
                Anahtar("Siteler başka uygulama açabilsin", "Her seferinde sorulur.", a.uygulama) { v -> d { it.copy(uygulama = v) } }
                if (a.kapali.isNotEmpty()) { Text("Korumanın kapalı olduğu siteler", Modifier.padding(top = 8.dp), color = Soluk, fontSize = 14.sp); a.kapali.forEach { k -> Row(verticalAlignment = Alignment.CenterVertically) { Text(k, Modifier.weight(1f), color = Yazi); TextButton({ d { it.copy(kapali = it.kapali - k) } }) { Text("Aç") } } } }
            }
            Bolum("Gizlilik") {
                Anahtar("Gizli sekmeleri kilitle", "Uygulamadan çıkınca parmak izi ya da ekran kilidi ister.", a.kilit) { v -> d { it.copy(kilit = v) }; if (v) m.gizliAcik = true }
                Anahtar("Geçmişi tut", "", a.gecmisTut) { v -> d { it.copy(gecmisTut = v) } }
                Anahtar("Çıkınca temizle", "Uygulama yeniden açılınca geçmiş, çerezler ve sekmeler silinmiş olur. Sitelerdeki oturumların kapanır.", a.cikinca) { v -> d { it.copy(cikinca = v) } }
                TextButton({ temiz = true }) { Text("Tarama verilerini sil", color = Kirmizi) }
            }
            Bolum("Uygulama") {
                TextButton({ act.imAc.launch("*/*") }) { Text("Yer imlerini dosyadan al (Chrome, Brave, Firefox)") }
                if (m.veri.imler.isNotEmpty()) TextButton({ val ok = indirilenlereYaz(act, "yer-imleri.html", "text/html", ImDosya.yaz(m.veri.imler).toByteArray()); m.mesaj(if (ok) "Download klasörüne kaydedildi: yer-imleri.html" else "Kaydedilemedi") }) { Text("Yer imlerini dosyaya kaydet") }
                val rol = act.getSystemService(RoleManager::class.java)
                TextButton({ runCatching { if (rol.isRoleAvailable(RoleManager.ROLE_BROWSER) && !rol.isRoleHeld(RoleManager.ROLE_BROWSER)) @Suppress("DEPRECATION") act.startActivityForResult(rol.createRequestRoleIntent(RoleManager.ROLE_BROWSER), 7) else act.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } }) { Text("Varsayılan tarayıcı yap") }
                TextButton({ runCatching { act.startActivity(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:com.barslan.sifre"))) }.onFailure { m.mesaj("Ayarlardan otomatik doldurma hizmetini Şifreler yap") } }) { Text("Şifreleri Şifreler uygulaması doldursun") }
            }
            Text("Engel listeleri: StevenBlack hosts (MIT)" + if (a.engel == Koruma.SIKI) ", HaGeZi (GPL-3.0)" else "", Modifier.padding(24.dp), color = Soluk, fontSize = 13.sp)
        }
    }
    if (temiz) {
        var g by remember { mutableStateOf(true) }; var c by remember { mutableStateOf(true) }; var o by remember { mutableStateOf(true) }
        AlertDialog({ temiz = false }, { TextButton({ m.temizle(g, c, o); temiz = false; m.mesaj("Silindi") }) { Text("Sil", color = Kirmizi) } }, dismissButton = { TextButton({ temiz = false }) { Text("Vazgeç") } }, title = { Text("Tarama verilerini sil") },
            text = { Column { listOf(Triple("Geçmiş", g) { g = !g }, Triple("Çerezler ve site verileri (oturumlar kapanır)", c) { c = !c }, Triple("Önbellek", o) { o = !o }).forEach { (ad, v, f) -> Row(Modifier.fillMaxWidth().clickable(onClick = f), verticalAlignment = Alignment.CenterVertically) { Checkbox(v, { f() }); Text(ad) } } } })
    }
}
