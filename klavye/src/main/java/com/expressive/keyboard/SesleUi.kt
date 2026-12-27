package com.expressive.keyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

internal class SesGorunum(val id: String, val ad: String, val renk: Color, val isik: Float, val tek: Boolean, val kalin: Float)

internal val SES_GORUNUM = listOf(
    SesGorunum("INCI", "İnci", Color(0xFFF1EEE6), 0f, false, 1f),
    SesGorunum("OKYANUS", "Okyanus", Color(0xFF45CBEA), .34f, false, .8f),
    SesGorunum("KEHRIBAR", "Kehribar", Color(0xFFF7BE4A), .30f, false, .8f),
    SesGorunum("NEON", "Neon", Color(0xFF3DDC97), .12f, true, .55f),
    SesGorunum("SADE", "Sade", Color(0xFFE6E6E6), 0f, true, 1.7f)
)
private val ZEMIN = Color(0xFF1D1E20)
private val DUGME = Color(0xFF3F4447)
private val YAZI = Color(0xFFEDEDED)

/** Konuşurken noktalardan oluşan dalga; [seviye] 0..1. */
@Composable
internal fun SesDalgasi(gorunum: String, seviye: () -> Float, duruyor: Boolean, isleniyor: Boolean, modifier: Modifier) {
    val g = SES_GORUNUM.firstOrNull { it.id == gorunum } ?: SES_GORUNUM[0]
    var zaman by remember { mutableFloatStateOf(0f) }
    var yumusak by remember { mutableFloatStateOf(.15f) }
    val hiz = if (isleniyor) 2.4f else 1f
    LaunchedEffect(duruyor, isleniyor) {
        var once = 0L
        while (!duruyor) withInfiniteAnimationFrameNanos { n ->
            if (once != 0L) {
                val dt = ((n - once) / 1e9f).coerceAtMost(.05f)
                val hedef = if (isleniyor) .3f else .16f + .84f * seviye().coerceIn(0f, 1f)
                yumusak += (hedef - yumusak) * (1f - exp(-dt * 9f))
                zaman += dt * hiz * (1f + yumusak)
            }
            once = n
        }
    }
    Canvas(modifier) {
        val adim = 4.dp.toPx()
        val sutun = (size.width / adim).toInt().coerceAtLeast(1)
        val satir = (size.height / adim).toInt().coerceAtLeast(3).let { if (it % 2 == 0) it - 1 else it }
        val orta = satir / 2
        val x0 = (size.width - (sutun - 1) * adim) / 2f
        if (g.isik > 0f) for (m in listOf(.16f, .84f)) drawCircle(
            Brush.radialGradient(listOf(g.renk.copy(alpha = g.isik * (.5f + yumusak * .5f)), Color.Transparent), Offset(size.width * m, center.y), size.height * 1.3f),
            size.height * 1.3f, Offset(size.width * m, center.y)
        )
        for (s in 0 until sutun) {
            val x = if (sutun == 1) .5f else s / (sutun - 1f)
            val zarf = sin(PI.toFloat() * x).coerceAtLeast(0f).pow(.45f)
            val boy = orta * yumusak * zarf
            val y1 = sin(x * 7.2f + zaman * 3.1f) * boy
            val y2 = if (g.tek) y1 else sin(x * 5.3f - zaman * 2.3f + 1.4f) * boy
            for (r in 0 until satir) {
                val y = (r - orta).toFloat()
                val g1 = exp(-(y - y1) * (y - y1) / (.55f * g.kalin))
                val g2 = if (g.tek) 0f else exp(-(y - y2) * (y - y2) / (.55f * g.kalin))
                val ara = if (!g.tek && y > minOf(y1, y2) && y < maxOf(y1, y2)) .28f else 0f
                val guc = (maxOf(g1, g2, ara) * zarf).coerceIn(0f, 1f)
                val a = .07f + .93f * guc
                drawCircle(g.renk.copy(alpha = if (duruyor) a * .5f else a), adim * (.15f + .25f * guc), Offset(x0 + s * adim, center.y + y * adim))
            }
        }
    }
}

@Composable
private fun Yuvarlak(simge: ImageVector, ad: String, zemin: Color, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(zemin).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(simge, ad, tint = YAZI, modifier = Modifier.size(20.dp))
    }
}

/** Üst satırın yerine geçen kayıt çubuğu: küçült, vazgeç, dalga, duraklat, bitir. */
@Composable
internal fun SesCubugu(voice: VoiceInput?, isleniyor: Boolean, actions: KeyboardActions, font: FontFamily?) {
    val a = Sesle.ayar(LocalContext.current)
    val duruyor = voice?.duraklatildi == true
    val soz = voice?.gorunen.orEmpty()
    Row(
        Modifier.fillMaxWidth().height(42.dp).clip(CircleShape).background(ZEMIN).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Yuvarlak(if (Sesle.kucuk) Icons.Rounded.KeyboardDoubleArrowUp else Icons.Rounded.KeyboardDoubleArrowDown, if (Sesle.kucuk) "Tuşları göster" else "Tuşları gizle", DUGME) { Sesle.kucuk = !Sesle.kucuk }
        Yuvarlak(Icons.Rounded.Close, "Vazgeç", Color.Transparent) { actions.cancelVoice() }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val yaziVar = duruyor || soz.isNotBlank() || isleniyor
            SesDalgasi(a.gorunum, { ((voice?.rms ?: 0f) / 10f) }, duruyor, isleniyor, Modifier.fillMaxSize().padding(vertical = 3.dp).then(if (yaziVar) Modifier.alpha(.32f) else Modifier))
            if (yaziVar) Text(
                when { soz.isNotBlank() -> soz; duruyor -> "Duraklatıldı"; else -> "Yazıya çeviriyorum…" },
                color = YAZI, fontFamily = font, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                textAlign = TextAlign.Center, overflow = TextOverflow.StartEllipsis, modifier = Modifier.fillMaxWidth()
            )
        }
        if (!isleniyor) {
            if (voice?.whisperMode != true) Yuvarlak(if (duruyor) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (duruyor) "Sürdür" else "Duraklat", Color.Transparent) { actions.sesDuraklat() }
            Yuvarlak(Icons.Rounded.Check, "Bitir", DUGME) { actions.toggleVoice() }
        }
    }
}

/** Boşluk basılıyken tuşların üstünü örten yönlendirme. Dokunuş boşluk tuşunda kalır. */
@Composable
internal fun SesPerdesi(palette: KeyPalette, font: FontFamily) {
    @Composable
    fun Hap(simge: ImageVector, ad: String, secili: Boolean, m: Modifier) = Row(
        m.clip(CircleShape).background(if (secili) palette.accent else ZEMIN).padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val r = if (secili) palette.onAccent else YAZI
        Icon(simge, null, tint = r, modifier = Modifier.size(18.dp))
        Text(ad, color = r, fontFamily = font, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
    Box(Modifier.fillMaxSize().background(palette.background.copy(alpha = .9f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Column(Modifier.align(Alignment.TopCenter).padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Hap(Icons.Rounded.LockOpen, "Eller serbest", false, Modifier)
            repeat(3) { Icon(Icons.Rounded.KeyboardArrowUp, null, tint = palette.muted.copy(alpha = 1f - it * .28f), modifier = Modifier.size(22.dp)) }
        }
        Hap(Icons.Rounded.Close, "Vazgeç", Sesle.bolge == "IPTAL", Modifier.align(Alignment.BottomStart))
        Box(Modifier.align(Alignment.BottomCenter).size(46.dp).clip(CircleShape).background(palette.accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Mic, null, tint = palette.onAccent, modifier = Modifier.size(24.dp))
        }
        Hap(Icons.Rounded.Pause, "Duraklat", Sesle.bolge == "DURAKLAT", Modifier.align(Alignment.BottomEnd))
    }
}

private val DILLER = listOf("en" to "İngilizce", "de" to "Almanca", "fr" to "Fransızca", "es" to "İspanyolca", "it" to "İtalyanca", "ru" to "Rusça", "ar" to "Arapça", "tr" to "Türkçe")
private fun dilAdi(id: String) = DILLER.firstOrNull { it.first == id }?.second ?: id

/** Dikteden sonra çıkan hızlı işlemler. */
@Composable
internal fun SesIslemCubugu(actions: KeyboardActions, settings: KeyboardSettings, palette: KeyPalette, font: FontFamily) {
    val s = Sesle.sonuc ?: return
    val a = Sesle.ayar(LocalContext.current)
    val liste = buildList {
        add("ORIJINAL" to "Orijinal")
        if (!settings.cevrimdisi) {
            add("CEVIR" to dilAdi(a.hedef))
            add("DUZELT" to "Düzelt")
            if (AiFix.hasLlm(AiKeys.of(settings))) {
                add("KISALT" to "Kısalt")
                add("RESMI" to "Resmî")
                a.istemler.forEachIndexed { i, (ad, _) -> add("ISTEM:$i" to ad) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).clickable { Sesle.sonuc = null }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "Kapat", tint = palette.muted, modifier = Modifier.size(18.dp))
        }
        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            items(liste) { (id, ad) ->
                val sec = s.secili == id
                Box(
                    Modifier.height(34.dp).clip(CircleShape).background(if (sec) palette.accent else palette.func)
                        .clickable(enabled = !s.mesgul) { actions.sesIslem(id) }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (sec && s.mesgul) "$ad…" else ad, color = if (sec) palette.onAccent else palette.onFunc, fontFamily = font, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun SesPage(settings: KeyboardSettings, onNavigate: (SettingsPage) -> Unit) {
    val context = LocalContext.current
    val a = Sesle.ayar(context)
    fun yaz(y: Sesle.Ayar) = Sesle.yaz(context, y)
    var sayac by remember { mutableStateOf(Sesle.sayac(context)) }
    var yazi by remember { mutableStateOf<String?>(null) }
    var cift by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var gecmisAcik by remember { mutableStateOf(false) }
    val anahtarVar = AiFix.hasLlm(AiKeys.of(settings))

    SettingsSection("Özet") {
        GroupItem {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                val dk = sayac.kazanc.toInt()
                for ((d, ad) in listOf(
                    "${sayac.kelime}" to "kelime", "${sayac.oturum}" to "dikte", "${sayac.hiz}" to "kelime/dk",
                    (if (dk >= 60) "${dk / 60} sa ${dk % 60} dk" else "$dk dk") to "kazanılan"
                )) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Text(ad, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        ActionItem(Icons.Rounded.History, "Dikte geçmişi", "Son 50 dikte, yalnızca bu telefonda", onClick = { gecmisAcik = true })
    }
    SettingsSection("Konuşma") {
        ToggleItem(Icons.Rounded.SpaceBar, "Boşluğa basılı tutup konuş", "Bırakınca yazar. Yukarı kaydır: eller serbest, sola: vazgeç, sağa: duraklat", settings.spaceLongAction == "VOICE") { v ->
            KeyboardPrefs.edit(context) { putString("space_long_action", if (v) "VOICE" else "PICKER"); putBoolean("space_long_press", true) }
        }
        ToggleItem(Icons.Rounded.Mic, "Susunca durma", "Mikrofona dokununca ✓ diyene kadar dinler; uzun sessizlikte kendi biter", a.surekli) { yaz(a.copy(surekli = it)) }
    }
    SettingsSection("Dalga görünümü") {
        GroupItem {
            Box(Modifier.fillMaxWidth().padding(16.dp).height(44.dp).clip(CircleShape).background(ZEMIN).padding(horizontal = 16.dp, vertical = 4.dp)) {
                var t by remember { mutableFloatStateOf(0f) }
                LaunchedEffect(Unit) { while (true) withInfiniteAnimationFrameNanos { t = (it / 1_000_000L % 100_000L) / 1000f } }
                SesDalgasi(a.gorunum, { abs(sin(t * 1.7f)) * .8f }, false, false, Modifier.fillMaxSize())
            }
        }
        ChoiceItem(Icons.Rounded.GraphicEq, "Görünüm", null, SES_GORUNUM.map { it.id to it.ad }, a.gorunum) { yaz(a.copy(gorunum = it)) }
    }
    SettingsSection("Metin") {
        ToggleItem(Icons.Rounded.CleaningServices, "Dolgu seslerini sil", "“ııı”, “eee”, “hmm” yazılmaz; soru cümlesine ? konur", a.temizle) { yaz(a.copy(temizle = it)) }
        ToggleItem(Icons.Rounded.FormatQuote, "Sesli noktalama", "“virgül”, “soru işareti”, “yeni satır” deyince işareti koyar", a.noktalama) { yaz(a.copy(noktalama = it)) }
        ToggleItem(Icons.AutoMirrored.Rounded.Send, "Sesle gönder", "Sonunda “mesajı gönder” deyince mesajı yollar. Uygulama klavyeden göndermeye izin vermeli", a.gonder) { yaz(a.copy(gonder = it)) }
        if (a.gonder) ActionItem(Icons.Rounded.RecordVoiceOver, "Gönderme sözleri", a.ifadeler, onClick = { yazi = "ifadeler" })
        ActionItem(Icons.Rounded.ShortText, "Kısayollar", "Kısayolun adını söyle, uzun metin yazılsın", onClick = { onNavigate(SettingsPage.KISAYOL) })
        ActionItem(Icons.Rounded.FindReplace, "Düzeltme ekle", "Hep yanlış anlaşılan sözün doğrusu", onClick = { cift = "duzeltme" to -1 })
        a.duzeltmeler.forEach { (k, v) -> CiftSatiri(k, v) { yaz(a.copy(duzeltmeler = a.duzeltmeler - k)) } }
    }
    SettingsSection("Çeviri ve hızlı işlemler") {
        ToggleItem(Icons.Rounded.AutoAwesome, "Dikteden sonra hızlı işlemler", "Klavyenin üstünde Orijinal, çeviri, Düzelt düğmeleri", a.islemler) { yaz(a.copy(islemler = it)) }
        ChoiceItem(Icons.Rounded.Translate, "Çeviri düğmesinin dili", dilAdi(a.hedef), DILLER, a.hedef) { yaz(a.copy(hedef = it)) }
        ChoiceItem(Icons.Rounded.Language, "Söylediğimi hep çevir", if (a.cevir.isEmpty()) "Kapalı" else dilAdi(a.cevir), listOf("" to "Kapalı") + DILLER, a.cevir) { yaz(a.copy(cevir = it)) }
    }
    SettingsSection("Yapay zekâ") {
        ActionItem(Icons.Rounded.Key, "Yapay zekâ anahtarı", if (anahtarVar) "Hazır" else "Kısaltma, tarz ve kendi istemlerin için gerekir. Groq ve Gemini’nin ücretsiz anahtarı olur", onClick = { onNavigate(SettingsPage.TYPING) })
        ToggleItem(Icons.Rounded.AutoFixHigh, "Dikteyi yapay zekâ toparlasın", "Söz kesmeleri ve tekrarlar gider, noktalama eklenir. Anahtar ister", settings.aiVoiceCleanup) { v ->
            KeyboardPrefs.edit(context) { putBoolean("ai_voice_cleanup", v) }
        }
        if (settings.aiVoiceCleanup) {
            ActionItem(Icons.Rounded.EditNote, "Yazım tarzı", a.stil.ifBlank { "Her yerde. Örnek: kısa ve sade yaz" }, onClick = { yazi = "stil" })
            ActionItem(Icons.Rounded.Forum, "Mesajlaşmada tarz", a.stilMesaj.ifBlank { "Örnek: samimi, sona nokta koyma" }, onClick = { yazi = "stilMesaj" })
            ActionItem(Icons.Rounded.Email, "E-postada tarz", a.stilEposta.ifBlank { "Örnek: kibar ve tam cümleler" }, onClick = { yazi = "stilEposta" })
        }
        ActionItem(Icons.Rounded.Add, "Kendi istemini ekle", "Hızlı işlemlerde düğme olur. Örnek: Madde madde yaz", onClick = { cift = "istem" to -1 })
        a.istemler.forEachIndexed { i, (ad, t) -> CiftSatiri(ad, t) { yaz(a.copy(istemler = a.istemler.filterIndexed { n, _ -> n != i })) } }
    }
    InfoCard(Icons.Rounded.Info, "Sesi telefonunuzdaki konuşma tanıma hizmeti (çoğunlukla Google) yazıya çevirir. Çeviri ve yapay zekâ kullanırsanız metin o hizmete gider.")

    yazi?.let { k ->
        val (baslik, deger, ipucu) = when (k) {
            "ifadeler" -> Triple("Gönderme sözleri", a.ifadeler, "Virgülle ayırın")
            "stil" -> Triple("Yazım tarzı", a.stil, "kısa ve sade yaz")
            "stilMesaj" -> Triple("Mesajlaşmada tarz", a.stilMesaj, "samimi, sona nokta koyma")
            else -> Triple("E-postada tarz", a.stilEposta, "kibar ve tam cümleler")
        }
        TextInputDialog(baslik, deger, ipucu, onDismiss = { yazi = null }) { v ->
            yaz(when (k) { "ifadeler" -> a.copy(ifadeler = v.trim()); "stil" -> a.copy(stil = v.trim()); "stilMesaj" -> a.copy(stilMesaj = v.trim()); else -> a.copy(stilEposta = v.trim()) })
            yazi = null
        }
    }
    cift?.let { (tur, _) ->
        val duz = tur == "duzeltme"
        var k by remember { mutableStateOf("") }
        var v by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cift = null },
            title = { Text(if (duz) "Düzeltme" else "Kendi istemin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(k, { k = it }, Modifier.fillMaxWidth(), label = { Text(if (duz) "Yanlış yazılan" else "Düğme adı") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                    OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), label = { Text(if (duz) "Doğrusu" else "Ne yapsın?") }, maxLines = 4, shape = RoundedCornerShape(16.dp))
                }
            },
            confirmButton = {
                Button(enabled = k.isNotBlank() && v.isNotBlank(), onClick = {
                    yaz(if (duz) a.copy(duzeltmeler = a.duzeltmeler + (k.trim() to v.trim())) else a.copy(istemler = a.istemler + (k.trim() to v.trim())))
                    cift = null
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { cift = null }) { Text("Vazgeç") } }
        )
    }
    if (gecmisAcik) {
        val l = remember { Sesle.gecmis(context) }
        AlertDialog(
            onDismissRequest = { gecmisAcik = false },
            title = { Text("Dikte geçmişi") },
            text = {
                if (l.isEmpty()) Text("Henüz dikte yok.")
                else LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(l) { m ->
                        Text(m, Modifier.fillMaxWidth().clickable {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("dikte", m))
                            Toast.makeText(context, "Kopyalandı", Toast.LENGTH_SHORT).show()
                        }.padding(vertical = 10.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { gecmisAcik = false }) { Text("Kapat") } },
            dismissButton = { if (l.isNotEmpty()) TextButton(onClick = { Sesle.sil(context); sayac = Sesle.sayac(context); gecmisAcik = false }) { Text("Geçmişi ve özeti sil") } }
        )
    }
}

@Composable
private fun CiftSatiri(k: String, v: String, sil: () -> Unit) =
    ActionItem(Icons.Rounded.SubdirectoryArrowRight, k, v, onClick = {}, trailing = {
        Icon(Icons.Rounded.Close, "Sil", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clip(CircleShape).clickable(onClick = sil).padding(8.dp))
    })
