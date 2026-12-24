package com.barslan.dosyalar

import android.content.Context
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val MUTED = Color(0xFF9C9CA6)
private val BLUE = Color(0xFF3D7BFF)

/**
 * Akıllı koleksiyonlar. Önce dosya adına, sonra (dizin hazırsa) belgenin içindeki belirgin ifadelere bakılır.
 * Kelimeler sadeleştirilmiş yazılır (fold). Sıra önemli: faturada "T.C. kimlik no" da geçer, o yüzden fatura önce gelir.
 */
enum class Coll(val title: String, val icon: Line, val color: Color, val names: List<String>, val phrases: List<String>) {
    BILL("Faturalar", Line.FILE, Color(0xFFFFB86B), listOf("fatura", "invoice", "bill", "amount due", "ekstre", "e arsiv"),
        listOf("son odeme tarihi", "fatura no", "fatura tarihi", "odenecek tutar", "fatura tutari", "e arsiv fatura", "invoice number", "amount due")),
    TICKET("Biletler", Line.CALENDAR, Color(0xFF7CC4FF), listOf("bilet", "ticket", "boarding", "rezervasyon", "pnr", "itinerary"),
        listOf("boarding pass", "binis karti", "pnr no", "pnr kodu", "e bilet", "koltuk no", "bilet no", "ucus no")),
    RECEIPT("Fişler ve dekontlar", Line.LIST, Color(0xFF5FD6A4), listOf("dekont", "makbuz", "receipt", "fis", "slip"),
        listOf("dekont no", "islem dekontu", "e dekont", "fis no", "alici iban", "mali degeri yoktur", "receipt number")),
    WARRANTY("Garanti belgeleri", Line.SHIELD, Color(0xFFA99BFF), listOf("garanti", "warranty"),
        listOf("garanti belgesi", "garanti suresi", "warranty card", "garanti sartlari")),
    CONTRACT("Sözleşmeler", Line.COMPOSE, Color(0xFFD2A98A), listOf("sozlesme", "contract", "agreement", "kontrat", "taahhutname"),
        listOf("kira sozlesmesi", "is sozlesmesi", "hizmet sozlesmesi", "isbu sozlesme", "sozlesmenin konusu", "this agreement")),
    CERTIFICATE("Sertifikalar", Line.STAR, Color(0xFFFFCC00), listOf("sertifika", "certificate", "diploma", "katilim belgesi", "transkript", "transcript"),
        listOf("katilim belgesi", "basari belgesi", "sertifika no", "certificate of", "diploma no")),
    RESUME("Özgeçmişler", Line.PERSON, Color(0xFFFF8FA3), listOf("cv", "ozgecmis", "resume", "curriculum"),
        listOf("ozgecmis", "curriculum vitae", "is deneyimi", "is deneyimleri")),
    ID("Kimlikler", Line.LOCK, Color(0xFF8FA8FF), listOf("kimlik", "ehliyet", "pasaport", "passport", "nufus", "ruhsat", "ikametgah", "id card", "surucu belgesi"),
        listOf("kimlik karti", "surucu belgesi", "identity card", "republic of turkey", "pasaport no", "nufus cuzdani", "yerlesim yeri")),
    NOTE("Notlar", Line.COPY, Color(0xFFAEB7C4), listOf("not", "notlar", "notlari", "notes", "note", "ders notu", "ozet"), emptyList());
}

/** Faturaların alt türleri. */
enum class BillKind(val title: String, val keys: List<String>) {
    POWER("Elektrik", listOf("elektrik", "electricity", "ck bogazici", "enerjisa", "bedas", "ayedas", "kwh", "gediz", "uedas", "tedas")),
    WATER("Su", listOf("iski", "aski", "izsu", "buski", "su faturasi", "su ve kanalizasyon", "water bill")),
    GAS("Doğalgaz", listOf("dogalgaz", "dogal gaz", "igdas", "baskentgaz", "natural gas")),
    PHONE("Telefon ve internet", listOf("turkcell", "vodafone", "turk telekom", "turktelekom", "superonline", "turknet", "internet", "phone", "gsm")),
    CARD("Banka ve kart", listOf("ekstre", "kredi karti", "hesap ozeti", "statement")),
    OTHER("Diğer", emptyList())
}

/** Yalnız harf ve rakam kalsın, kelimeler tek boşlukla ayrılsın; başta ve sonda boşluk olsun. */
private fun words(folded: String) = " " + folded.replace(Regex("[^a-z0-9]+"), " ").trim() + " "

/** Uzun kelimeler ek alabilir ("fatura" → "faturasi"); kısalar ("cv", "fis", "not") tam eşleşmeli. */
private fun has(text: String, key: String) = if (key.length >= 5) text.contains(" $key") else text.contains(" $key ")

class Sorted(val file: File, val time: Long, val size: Long, val coll: Coll, val bill: BillKind?)

fun sortCollections(c: Context, root: File): List<Sorted> {
    val heads = TextIndex.heads(c)
    val types = Kind.DOC.exts + Kind.IMAGE.exts + setOf("md", "rtf")
    return userFiles(root).filter { it.extension.lowercase() in types }.mapNotNull { f ->
        val name = words(fold(f.nameWithoutExtension))
        val text = heads[f.path]?.let(::words).orEmpty()
        val coll = Coll.entries.firstOrNull { k -> k.names.any { has(name, it) } }
            ?: (if (text.isEmpty()) null else Coll.entries.firstOrNull { k -> k.phrases.any { has(text, it) } })
            ?: return@mapNotNull null
        val bill = if (coll != Coll.BILL) null else BillKind.entries.firstOrNull { b -> b.keys.any { has(name, it) } }
            ?: BillKind.entries.firstOrNull { b -> b.keys.any { has(text, it) } } ?: BillKind.OTHER
        Sorted(f, f.lastModified(), f.length(), coll, bill)
    }.sortedByDescending { it.time }.toList()
}

/** Dosyanın küçük resmi; yoksa tür simgesi. */
@Composable
fun FileThumb(f: File, size: Dp) {
    val kind = kindOf(f)
    val bitmap by produceState<Bitmap?>(null, f.path) {
        if (kind == Kind.IMAGE || kind == Kind.VIDEO) value = withContext(Dispatchers.IO) { thumbnail(f, kind) }
    }
    val b = bitmap
    if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
    else KindIcon(kind, size)
}

/** Yeni ekranların ortak dosya satırı. [mark] doluysa sağda seçim işareti çıkar. */
@Composable
fun SimpleFileRow(f: File, detail: String, mark: String? = null, selectable: Boolean = false, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp).clip(RoundedCornerShape(20.dp))
        .background(if (mark != null) Color(0x553D7BFF) else Color(0x1AFFFFFF)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        FileThumb(f, 46.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(f.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, color = MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        trailing?.invoke()
        if (selectable) Box(Modifier.size(26.dp).clip(CircleShape)
            .then(if (mark != null) Modifier.background(BLUE) else Modifier.border(2.dp, MUTED, CircleShape)), contentAlignment = Alignment.Center) {
            if (mark != null) Text(mark, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) BLUE.copy(alpha = 0.35f) else Color(0x1AFFFFFF))
        .border(1.2.dp, if (on) BLUE else Color.Transparent, RoundedCornerShape(18.dp)).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White, fontSize = 14.sp)
}

private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale("tr", "TR"))
fun fileDetail(c: Context, time: Long, size: Long): String = synchronized(dateFormat) { dateFormat.format(Date(time)) } + "  |  " + Formatter.formatShortFileSize(c, size)

/** Dizin çalışırken gösterilen küçük bilgi satırı. */
@Composable
fun IndexStatus() {
    if (TextIndex.remaining > 0) Text("PDF ve fotoğrafların içi okunuyor · ${TextIndex.remaining} dosya kaldı",
        Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = MUTED, fontSize = 12.sp)
}

@Composable
fun CollectionsScreen(root: File, selected: Coll?, onSelect: (Coll?) -> Unit, onOpen: (File) -> Unit, onFolder: (File) -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    var all by remember { mutableStateOf<List<Sorted>?>(null) }
    var bill by remember(selected) { mutableStateOf<BillKind?>(null) }
    val up = { if (selected != null) onSelect(null) else onBack() }
    BackHandler { up() }
    LaunchedEffect(TextIndex.version) { all = withContext(Dispatchers.IO) { runCatching { sortCollections(c, root) }.getOrDefault(emptyList()) } }
    val groups = remember(all) { all.orEmpty().groupBy { it.coll } }

    Column(Modifier.fillMaxSize()) {
        Header(selected?.title ?: "Akıllı koleksiyonlar",
            if (selected == null) "Belgelerin adına ve içindeki yazıya göre kendiliğinden ayrılır. Dosyaların yeri değişmez." else "${groups[selected].orEmpty().size} dosya", up)
        IndexStatus()
        if (all == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (selected == null) LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(Coll.entries.chunked(2)) { pair ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { k ->
                        Column(Modifier.weight(1f).glass(RoundedCornerShape(24.dp), elevation = 6.dp).clickable { onSelect(k) }.padding(16.dp)) {
                            LineIcon(k.icon, k.color, 40.dp)
                            Text(k.title, Modifier.padding(top = 10.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${groups[k].orEmpty().size} dosya", color = MUTED, fontSize = 13.sp)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            val files = groups[selected].orEmpty()
            if (selected == Coll.BILL) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Tümü", bill == null) { bill = null }
                BillKind.entries.forEach { b -> val n = files.count { it.bill == b }; if (n > 0) Chip("${b.title} ($n)", bill == b) { bill = b } }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (all != null && files.isEmpty()) item { Text("Bu koleksiyonda henüz dosya yok.", Modifier.padding(24.dp), color = MUTED) }
                items(files.filter { bill == null || it.bill == bill }, key = { it.file.path }) { s ->
                    SimpleFileRow(s.file, fileDetail(c, s.time, s.size), trailing = {
                        IconButton(onClick = { shareFile(c, s.file) }) { ShareIcon(MUTED, 20.dp) }
                        IconButton(onClick = { onFolder(s.file.parentFile ?: root) }) { LineIcon(Line.FOLDER, MUTED, 26.dp) }
                    }) { onOpen(s.file) }
                }
            }
        }
    }
}
