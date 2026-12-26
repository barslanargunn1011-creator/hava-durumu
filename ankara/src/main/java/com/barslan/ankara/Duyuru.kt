package com.barslan.ankara

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** EGO'nun yayınladığı duyuru; metni olduğu gibi gösterilir. */
data class Duyuru(val id: String, val baslik: String, val tarih: String, val metin: String) {
    /** Kısıtlamanın kalktığını bildiren duyuru. */
    val bitti get() = Regex("normal g[üu]zerg|sona er|yeniden (?:hizmet|sefer)", RegexOption.IGNORE_CASE).containsMatchIn(baslik)
    val gun: LocalDate? get() = Regex("(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})").find(tarih)?.destructured?.let { (g, a, y) -> runCatching { LocalDate.of(y.toInt(), a.toInt(), g.toInt()) }.getOrNull() }
}

/** Duyuruda adı geçen hatlar. Sayılar yalnızca gerçek hat listesinde varsa ve metin hatlardan söz ediyorsa sayılır. */
fun duyuruHatlari(t: String, bilinen: Set<String>): List<String> {
    val l = LinkedHashSet<String>()
    Regex("(?<![\\p{L}\\d])[MAB][1-4](?![\\p{L}\\d])").findAll(t).forEach { l += it.value }
    if (t.contains("ankaray", true)) l += "A1"
    if (Regex("ba[şs]kentray", RegexOption.IGNORE_CASE).containsMatchIn(t)) l += "B1"
    if (Regex("hat(?!ır|ıra)", RegexOption.IGNORE_CASE).containsMatchIn(t))
        Regex("(?<![\\d.,:/])\\d{3}(?:-\\d{1,2})?(?![\\d.,:/]?\\d)(?!\\s*(?:metre|TL|lira|m\\b))").findAll(t).forEach { if (it.value in bilinen) l += it.value }
    return l.toList()
}

object Duyurular {
    var liste by mutableStateOf<List<Pair<Duyuru, List<String>>>?>(null); private set
    var hata by mutableStateOf(false); private set
    private var zaman = 0L

    suspend fun yenile(zorla: Boolean = false) {
        if (!zorla && System.currentTimeMillis() - zaman < 15 * 60_000) return
        val x = denet { Ego.duyurular() }; hata = x == null
        if (x == null) return
        val h = denet { Ego.hatlar() }.orEmpty().map { it.kod }.toSet()
        liste = x.map { it to duyuruHatlari(it.baslik + " " + it.metin, h) }; zaman = System.currentTimeMillis()
    }

    /** Hattı ilgilendiren, hâlâ geçerli görünen duyurular: son iki hafta ve "normal güzergâhına döndü" haberinden sonrası. */
    fun hattin(kod: String): List<Duyuru> {
        val sinir = LocalDate.now().minusDays(14)
        return liste.orEmpty().filter { hatAdi(kod) in it.second }.map { it.first }.takeWhile { !it.bitti }.filter { d -> d.gun?.let { it >= sinir } ?: true }
    }
    /** Önce favori hatları ilgilendirenler; EGO'nun sırası korunur. */
    fun sirali() = Depo.hatlar.map { hatAdi(it.first) }.toSet().let { f -> liste.orEmpty().sortedBy { x -> if (x.second.any { it in f }) 0 else 1 } }
}

@Composable
private fun Etiketler(l: List<String>) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    l.take(5).forEach { MiniEtiket(if (it[0].isLetter()) "$it-D" else it) }
    if (l.size > 5) Text("+${l.size - 5}", color = LocalPal.current.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

/** Ana sayfadaki tek satır; duyuru yoksa hiç görünmez. */
@Composable
fun DuyuruSeridi(modifier: Modifier = Modifier, ac: () -> Unit) {
    val p = LocalPal.current
    LaunchedEffect(Unit) { Duyurular.yenile() }
    val fav = Depo.hatlar.map { hatAdi(it.first) }.toSet()
    val (d, h) = Duyurular.sirali().firstOrNull { (d, h) -> h.any { k -> Duyurular.hattin(k).any { it.id == d.id } } && (fav.isEmpty() || h.any { it in fav } || h.any { it[0].isLetter() }) } ?: return
    Row(modifier.fillMaxWidth().glass(p, RoundedCornerShape(24.dp)).clickable(onClick = ac).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFFFFB52E).copy(alpha = .22f)), contentAlignment = Alignment.Center) { LineIcon(Line.WARNING, if (p.dark) Color(0xFFFFB52E) else Color(0xFFB36B00), 20.dp) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(d.baslik, color = p.ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(top = 6.dp)) { Etiketler(h) }
        }
        LineIcon(Line.NEXT, p.muted, 16.dp)
    }
}

@Composable
fun DuyuruKarti(d: Duyuru, hatlar: List<String>, acikBasla: Boolean = false) {
    val p = LocalPal.current; var acik by remember(d.id) { mutableStateOf(acikBasla) }
    val ray = hatlar.firstOrNull()?.get(0)?.isLetter() ?: d.baslik.contains("metro", true)
    var metin by remember(d.id) { mutableStateOf(d.metin) }; var alindi by remember(d.id) { mutableStateOf(d.metin.isNotEmpty()) }
    LaunchedEffect(acik) { if (acik && !alindi) { metin = denet { Ego.duyuruMetni(d) }.orEmpty(); alindi = true } }
    Column(Modifier.fillMaxWidth().glass(p).clickable { acik = !acik }) {
        if (hatlar.isNotEmpty()) Image(painterResource(if (ray) R.drawable.duyuru_ray else R.drawable.duyuru_yol), null, Modifier.fillMaxWidth().height(if (acik) 118.dp else 84.dp), contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hatlar.isNotEmpty()) Etiketler(hatlar)
            Text(d.baslik, color = p.ink, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
            if (acik && !alindi) Hint("Yükleniyor") else if (acik) Text(metin.ifEmpty { "EGO bu duyuru için ayrıntı vermiyor." }, color = p.ink, fontSize = 15.sp, lineHeight = 21.sp)
            Row { Hint("EGO duyurusu" + if (d.tarih.isNotEmpty()) " · ${d.tarih}" else "", Modifier.weight(1f)); Text(if (acik) "Kapat" else "Devamı", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun DuyuruEkrani(geri: () -> Unit) {
    val p = LocalPal.current; var tur by remember { mutableIntStateOf(0) }
    LaunchedEffect(tur) { Duyurular.yenile(tur > 0) }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.width(12.dp)); Title("Hat durumu", Modifier.weight(1f)); RoundIcon(Line.REFRESH) { tur++ } } }
        val l = Duyurular.liste
        if (Depo.hatlar.isNotEmpty() && l != null) item {
            Column(Modifier.fillMaxWidth().glass(p).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Depo.hatlar.forEach { (k, _) ->
                    val var_ = Duyurular.hattin(k).isNotEmpty()
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HatEtiketi(k); Spacer(Modifier.width(12.dp)); Box(Modifier.size(9.dp).clip(CircleShape).background(if (var_) Color(0xFFFFB52E) else p.green)); Spacer(Modifier.width(8.dp))
                        Text(if (var_) "Duyuru var" else "EGO duyurusu yok", color = p.ink, fontSize = 15.sp)
                    }
                }
            }
        }
        if (Duyurular.hata) item { BosKart("EGO duyuruları alınamadı.", "Yeniden dene") { tur++ } }
        else if (l == null) item { Bekle("Duyurular yükleniyor") }
        else if (l.isEmpty()) item { BosKart("EGO'nun şu anda yayında duyurusu yok.") }
        items(Duyurular.sirali(), key = { it.first.id }) { (d, h) -> DuyuruKarti(d, h) }
        item { Hint("Yalnızca EGO'nun yayınladığı duyurular gösterilir; anlık arızalar burada görünmeyebilir.", Modifier.padding(horizontal = 6.dp)) }
    }
}
