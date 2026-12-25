package com.barslan.abonelik

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

private val Warn = Color(0xFFFF9F1C)

/** Kart numarası görünürken ekran görüntüsü ve son uygulamalar önizlemesi kapatılır. */
@Composable
private fun SecureScreen(on: Boolean) {
    val a = LocalContext.current as? Activity
    DisposableEffect(on) {
        if (on) a?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (on) a?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private fun copyNumber(c: Context, n: String) {
    val clip = ClipData.newPlainText("kart", n)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    Toast.makeText(c, "Kart numarası kopyalandı", Toast.LENGTH_SHORT).show()
}

/** Kart yüzü: kurumun renginde, logosu, numarası ve son kullanma tarihiyle. */
@Composable
private fun CardFace(k: PayCardInfo, number: String?, modifier: Modifier = Modifier) {
    val col = issuerOf(k.issuer)?.color ?: Accent
    Column(
        modifier.fillMaxWidth().aspectRatio(1.62f).shadow(12.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(lerp(col, Color.White, 0.10f), lerp(col, Color.Black, 0.42f)))).padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandLogo(k.issuer, 42.dp) { IconTile(Icons.Rounded.CreditCard, lerp(col, Color.White, 0.25f), 42) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(k.issuer, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(k.product.ifBlank { k.kind.label }, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (k.network.isNotEmpty()) Text(k.network, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(Modifier.weight(1f))
        Text(
            number?.let { groupDigits(it) } ?: "••••  ••••  ••••  ${k.last4.ifEmpty { "••••" }}",
            color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, maxLines = 1
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(k.holder.uppercase(Locale("tr")), Modifier.weight(1f), color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (k.expText.isNotEmpty()) Text("SKT ${k.expText}", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
        }
    }
}

/** Son ödeme durumu: gecikti, kaç gün kaldı ya da ödendi. */
private fun dueStatus(s: Sub, today: LocalDate): Pair<String, Color>? {
    val late = s.overdue(today)
    if (late.isNotEmpty()) return "Gecikti · ${late.first().format(trShort)}" to Danger
    val n = s.nextDue(today) ?: return null
    if (s.isPaid(n)) return "Ödendi · ${n.format(trShort)}" to Ok
    val left = n.toEpochDay() - today.toEpochDay()
    return "Son ödeme ${n.format(trShort)} · ${daysText(n, today)}" to if (left <= 7) Warn else Muted
}

@Composable
fun CardsScreen(cards: List<PayCardInfo>, subs: List<Sub>, st: Settings, onOpen: (PayCardInfo) -> Unit, onAdd: () -> Unit) {
    var owner by remember { mutableStateOf("Hepsi") }
    val today = LocalDate.now()
    val shown = cards.filter { owner == "Hepsi" || it.owner == owner }
    fun bill(k: PayCardInfo) = if (k.subId == 0L) null else subs.firstOrNull { it.id == k.subId && it.active }
    /** Bu dönem ödenmemiş borç. */
    fun debt(k: PayCardInfo): Double {
        val s = bill(k) ?: return 0.0
        val n = s.nextDue(today)
        return if (s.overdue(today).isEmpty() && n != null && s.isPaid(n)) 0.0 else s.amount
    }
    val credit = shown.filter { it.kind == CardKind.KREDI }
        .sortedBy { k -> bill(k)?.let { s -> s.overdue(today).firstOrNull() ?: s.nextDue(today) }?.toEpochDay() ?: Long.MAX_VALUE }
    val total = credit.sumOf { debt(it) }
    val limit = credit.sumOf { it.limit }
    val next = credit.mapNotNull { k -> bill(k)?.let { s -> s.nextDue(today)?.takeIf { !s.isPaid(it) } } }.minOrNull()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 170.dp)) {
        Header("Kartlar", "${shown.size} kayıtlı kart")
        Hero(Modifier.padding(horizontal = 16.dp)) {
            Text("Ödenecek kart borcu", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Text(money(total), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Row {
                HeroStat("Toplam limit", if (limit > 0) money(limit) else "–", Modifier.weight(1f))
                HeroStat("Kredi kartı", "${credit.size}", Modifier.weight(0.7f))
                HeroStat("En yakın ödeme", next?.format(trShort) ?: "–", Modifier.weight(1f))
            }
        }
        if (st.members.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 14.dp)) {
            (listOf("Hepsi") + st.members).forEach { Chip(it, owner == it) { owner = it } }
        }
        if (shown.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            EmptyState(Icons.Rounded.CreditCard, Accent, "Henüz kart yok",
                "Kredi, banka ve dijital kartlarını ekle; son ödeme günü yaklaşınca haber verelim.", "Kart ekle", onAdd)
        }
        CardKind.values().forEach { kind ->
            val list = if (kind == CardKind.KREDI) credit else shown.filter { it.kind == kind }.sortedBy { it.title }
            if (list.isNotEmpty()) {
                GroupTitle(when (kind) { CardKind.KREDI -> "Kredi kartları"; CardKind.BANKA -> "Banka kartları"; CardKind.DIJITAL -> "Dijital kartlar" }, list.size)
                Glass(Modifier.padding(horizontal = 16.dp), pad = 6) {
                    list.forEachIndexed { i, k ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(1.dp).background(Color(0x1416192B)))
                        CardRow(k, bill(k), today) { onOpen(k) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardRow(k: PayCardInfo, s: Sub?, today: LocalDate, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        BrandLogo(k.issuer, 44.dp) { IconTile(Icons.Rounded.CreditCard, issuerOf(k.issuer)?.color ?: Accent, 44) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(k.title, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s != null && s.amount > 0) Text(money(s.amount), color = Ink, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Text(listOf(if (k.last4.isEmpty()) "" else "•• ${k.last4}", k.network, k.owner).filter { it.isNotEmpty() }.joinToString(" · "), color = Muted, fontSize = 12.sp, maxLines = 1)
            val left = k.monthsLeft()
            val due = s?.let { dueStatus(it, today) }
            if (due != null) { Spacer(Modifier.height(4.dp)); StatusPill(due.first, due.second) }
            if (left != null && left <= 2) { Spacer(Modifier.height(4.dp)); StatusPill(if (left < 0) "Kartın süresi doldu" else "Kartın süresi doluyor · ${k.expText}", Danger) }
        }
    }
}

@Composable
fun CardDetail(k: PayCardInfo, s: Sub?, ops: Ops, onBack: () -> Unit, onEdit: () -> Unit, onDebt: (Double) -> Unit, onDelete: () -> Unit) {
    val c = LocalContext.current
    val today = LocalDate.now()
    var number by remember(k.id) { mutableStateOf<String?>(null) }
    var askDebt by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    SecureScreen(number != null)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
        Header(k.issuer, k.kind.label + " · " + k.owner, onBack) { SmallBtn("Düzenle", onClick = onEdit) }
        CardFace(k, number, Modifier.padding(horizontal = 16.dp))
        if (k.secret.isNotEmpty()) Row(Modifier.padding(start = 16.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun reveal(): String? = CardCrypt.open(k.secret).also {
                if (it == null) Toast.makeText(c, "Numara bu telefonda açılamadı, Düzenle'den yeniden gir", Toast.LENGTH_LONG).show()
            }
            SmallBtn(if (number == null) "Numarayı göster" else "Numarayı gizle") { number = if (number == null) reveal() else null }
            SmallBtn("Kopyala") { reveal()?.let { copyNumber(c, it) } }
        }
        Spacer(Modifier.height(14.dp))
        if (s != null) {
            val unpaid = s.overdue(today).firstOrNull() ?: s.nextDue(today)?.takeIf { !s.isPaid(it) }
            Glass(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dönem borcu", color = Muted, fontSize = 13.sp)
                        Text(money(s.amount), color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                    SmallBtn("Borcu güncelle") { askDebt = true }
                }
                dueStatus(s, today)?.let { Spacer(Modifier.height(8.dp)); StatusPill(it.first, it.second) }
                if (k.limit > 0) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { (s.amount / k.limit).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), color = Accent, trackColor = Color(0x1416192B))
                    Spacer(Modifier.height(4.dp))
                    Text("Limit ${money(k.limit)} · kalan ${money(k.limit - s.amount)}", color = Muted, fontSize = 12.sp)
                }
                if (unpaid != null) {
                    Spacer(Modifier.height(14.dp))
                    Wide("${unpaid.format(trShort)} ödemesini ödendi işaretle", Ok) { ops.paid(s, unpaid, null) }
                }
                Text("Ödeme geçmişi ›", Modifier.clickable { ops.open(s) }.padding(vertical = 6.dp), color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
        }
        Glass(Modifier.padding(horizontal = 16.dp)) {
            if (k.statementDay > 0) Info("Hesap kesim", nextMonthDay(k.statementDay, today).let { "${it.format(trShort)} · her ayın ${k.statementDay}. günü" })
            if (k.dueDay > 0) Info("Son ödeme", "Her ayın ${k.dueDay}. günü")
            if (k.minPay > 0) Info("Asgari ödeme", money(k.minPay))
            if (k.expText.isNotEmpty()) Info("Son kullanma", k.expText)
            if (k.holder.isNotBlank()) Info("Kart sahibi", k.holder)
            if (s != null) Info("Hatırlatma", if (s.remindDays == 0) "Ödeme günü" else "${s.remindDays} gün önce")
            if (k.note.isNotBlank()) Info("Not", k.note)
            Text("Kart numarası telefonda şifreli saklanır, hiçbir yere gönderilmez.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Box(Modifier.padding(16.dp)) { Wide("Kartı sil", Danger) { askDelete = true } }
    }
    if (askDebt && s != null) {
        var v by remember { mutableStateOf(fmtNum(s.amount)) }
        AlertDialog(
            onDismissRequest = { askDebt = false },
            title = { Text("Dönem borcu") },
            text = {
                OutlinedTextField(v, { v = it }, label = { Text("Ekstre tutarı (₺)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            },
            confirmButton = { TextButton({ onDebt(parseNum(v) ?: 0.0); askDebt = false }) { Text("Kaydet") } },
            dismissButton = { TextButton({ askDebt = false }) { Text("Vazgeç") } }
        )
    }
    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("${k.billName} silinsin mi?") },
        text = { Text("Kart ve ödeme geçmişi silinir. Geri alınamaz.") },
        confirmButton = { TextButton({ askDelete = false; onDelete() }) { Text("Sil", color = Danger) } },
        dismissButton = { TextButton({ askDelete = false }) { Text("Vazgeç") } }
    )
}

/** Rakamları dörtlü gruplar halinde gösterir; imleç yeri buna göre çevrilir. */
private object CardNumberLook : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val n = text.length
        val out = groupDigits(text.text)
        return TransformedText(AnnotatedString(out), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = (offset + if (offset == 0) 0 else (offset - 1) / 4).coerceAtMost(out.length)
            override fun transformedToOriginal(offset: Int) = (offset - offset / 5).coerceIn(0, n)
        })
    }
}

@Composable
fun CardEditor(orig: PayCardInfo, bill: Sub?, st: Settings, onCancel: () -> Unit, onSave: (PayCardInfo, Double, Int) -> Unit) {
    val c = LocalContext.current
    SecureScreen(true)
    val isNew = orig.issuer.isEmpty()
    var k by remember { mutableStateOf(orig) }
    val oldNumber = remember { CardCrypt.open(orig.secret) ?: orig.last4 }
    var number by remember { mutableStateOf(oldNumber) }
    var exp by remember { mutableStateOf(orig.expText.filter(Char::isDigit)) }
    var limit by remember { mutableStateOf(fmtNum(orig.limit)) }
    var debt by remember { mutableStateOf(fmtNum(bill?.amount ?: 0.0)) }
    var minPay by remember { mutableStateOf(fmtNum(orig.minPay)) }
    var cut by remember { mutableStateOf(if (orig.statementDay > 0) "${orig.statementDay}" else "") }
    var due by remember { mutableStateOf(if (orig.dueDay > 0) "${orig.dueDay}" else "") }
    var remind by remember { mutableIntStateOf(bill?.remindDays ?: 3) }
    var query by remember { mutableStateOf("") }
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    val digits = KeyboardOptions(keyboardType = KeyboardType.Number)

    fun submit() {
        fun say(t: String) = Toast.makeText(c, t, Toast.LENGTH_SHORT).show()
        val dueDay = due.toIntOrNull() ?: 0
        val cutDay = cut.toIntOrNull() ?: 0
        val month = exp.take(2).toIntOrNull() ?: 0
        if (k.issuer.isBlank()) return say("Banka ya da uygulama seç")
        if (number.length !in listOf(0, 4) && number.length !in 15..19) return say("Kart numarasını tam gir ya da yalnız son 4 haneyi yaz")
        if (number.length >= 15 && !luhnOk(number)) return say("Kart numarası hatalı, kontrol et")
        if (exp.isNotEmpty() && (exp.length != 4 || month !in 1..12)) return say("Son kullanma tarihini AA/YY olarak gir")
        if (k.kind == CardKind.KREDI && dueDay !in 1..31) return say("Son ödeme gününü gir (1-31)")
        if (cutDay !in 0..31) return say("Hesap kesim günü 1-31 olmalı")
        // Numara değişmediyse eski şifreli hali kalır: başka telefonda çözülemeyen numara da silinmiş olmaz
        val secret = when {
            number == oldNumber -> orig.secret
            number.length >= 15 -> runCatching { CardCrypt.seal(number) }.getOrNull() ?: return say("Numara şifrelenemedi, yalnız son 4 haneyi yaz")
            else -> ""
        }
        val credit = k.kind == CardKind.KREDI
        onSave(
            k.copy(
                issuer = k.issuer.trim(), product = k.product.trim(), holder = k.holder.trim(), note = k.note.trim(),
                secret = secret, last4 = number.takeLast(4),
                network = if (number.length >= 15) networkOf(number) else k.network,
                expMonth = month, expYear = if (exp.length == 4) 2000 + exp.drop(2).toInt() else 0,
                limit = if (credit) parseNum(limit) ?: 0.0 else 0.0, minPay = if (credit) parseNum(minPay) ?: 0.0 else 0.0,
                statementDay = if (credit) cutDay else 0, dueDay = if (credit) dueDay else 0
            ),
            parseNum(debt) ?: 0.0, remind
        )
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header(if (isNew) "Yeni kart" else "Kartı düzenle", onBack = onCancel) { SmallBtn("Kaydet") { submit() } }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            Label("Kart türü")
            Chips(CardKind.values().map { it.label }, k.kind.label) { t -> k = k.copy(kind = CardKind.values().first { it.label == t }) }
            Label("Banka ya da uygulama")
            OutlinedTextField(query, { query = it }, label = { Text("Ara (Garanti, Papara…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            val tr = Locale("tr")
            val list = (if (k.kind == CardKind.DIJITAL) DIGITALS + BANKS else BANKS + DIGITALS)
                .filter { query.isBlank() || it.name.lowercase(tr).contains(query.trim().lowercase(tr)) }
            if (list.isEmpty()) SmallBtn("\"${query.trim()}\" adıyla ekle") { k = k.copy(issuer = query.trim(), product = "") }
            else LazyHorizontalGrid(
                GridCells.Fixed(if (list.size > 3) 2 else 1), Modifier.fillMaxWidth().height(if (list.size > 3) 232.dp else 112.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(list.size, key = { list[it].name }) { i ->
                    val b = list[i]
                    val on = k.issuer == b.name
                    Column(
                        Modifier.width(100.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp))
                            .background(if (on) Accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f))
                            .border(if (on) 2.dp else 1.dp, if (on) Accent else Color(0x1416192B), RoundedCornerShape(22.dp))
                            .clickable { if (!on) k = k.copy(issuer = b.name, product = "") }.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        BrandLogo(b.name, 44.dp) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(b.color), contentAlignment = Alignment.Center) {
                                Text(b.name.take(1).uppercase(tr), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                        }
                        Text(b.name, Modifier.padding(top = 6.dp), color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                            lineHeight = 13.sp, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (k.issuer.isNotEmpty()) {
                Label("Kart")
                Glass {
                    Text(k.issuer, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    issuerOf(k.issuer)?.products?.takeIf { it.isNotEmpty() }?.let { p -> Chips(p, k.product) { k = k.copy(product = it) } }
                    OutlinedTextField(k.product, { k = k.copy(product = it) }, label = { Text("Kart adı (Bonus, World…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(number, { number = it.filter(Char::isDigit).take(19) }, singleLine = true,
                        label = { Text("Kart numarası ya da son 4 hane") }, visualTransformation = CardNumberLook,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row {
                        OutlinedTextField(exp, { exp = it.filter(Char::isDigit).take(4) }, singleLine = true, label = { Text("SKT (AAYY)") },
                            keyboardOptions = digits, modifier = Modifier.weight(0.8f))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(k.holder, { k = k.copy(holder = it) }, singleLine = true, label = { Text("Kart sahibi") }, modifier = Modifier.weight(1.2f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Numara telefonda şifreli saklanır. CVV ve şifreni hiçbir yere yazma.", color = Muted, fontSize = 12.sp)
                }
            }
            if (k.kind == CardKind.KREDI) {
                Label("Ekstre ve ödeme")
                Glass {
                    Row {
                        OutlinedTextField(cut, { v ->
                            cut = v.filter(Char::isDigit).take(2)
                            // Türkiye'de son ödeme genelde kesimden 10 gün sonra: boşsa öneri olarak doldurulur
                            val d = cut.toIntOrNull()
                            if (isNew && d != null && d in 1..31) due = "${if (d + 10 > 30) d - 20 else d + 10}"
                        }, singleLine = true, label = { Text("Kesim günü") }, keyboardOptions = digits, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(due, { due = it.filter(Char::isDigit).take(2) }, singleLine = true, label = { Text("Son ödeme günü") },
                            keyboardOptions = digits, modifier = Modifier.weight(1f))
                    }
                    due.toIntOrNull()?.takeIf { it in 1..31 }?.let {
                        Text("Sonraki son ödeme: ${nextMonthDay(it).format(trFmt)}", color = Accent, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(debt, { debt = it }, singleLine = true, label = { Text("Dönem borcu (₺)") }, keyboardOptions = decimal, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row {
                        OutlinedTextField(minPay, { minPay = it }, singleLine = true, label = { Text("Asgari (₺)") }, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(limit, { limit = it }, singleLine = true, label = { Text("Limit (₺)") }, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                    }
                }
                Label("Son ödemeyi hatırlat")
                val opts = listOf(0 to "Ödeme günü", 1 to "1 gün önce", 2 to "2 gün önce", 3 to "3 gün önce", 7 to "1 hafta önce")
                Chips(opts.map { it.second }, opts.firstOrNull { it.first == remind }?.second ?: "") { t -> remind = opts.first { it.second == t }.first }
            }
            Label("Kimin")
            Chips(st.members, k.owner) { k = k.copy(owner = it) }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(k.note, { k = k.copy(note = it) }, label = { Text("Not") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Wide("Kartı kaydet", Accent) { submit() }
        }
    }
}

/** Kredi kartının bağlı faturasını hazırlar; ödeme günü değişmediyse eski dönemler korunur. */
fun billFor(k: PayCardInfo, old: Sub?, dueChanged: Boolean, debt: Double, remind: Int, id: Long): Sub {
    val base = old ?: Sub(id = id, name = "", amount = 0.0, start = nextMonthDay(k.dueDay).toEpochDay(), bill = true, category = "Kredi kartı")
    return base.copy(
        name = k.billName, amount = debt, owner = k.owner, remindDays = remind, active = true, endDate = 0L,
        start = if (old == null || dueChanged) nextMonthDay(k.dueDay).toEpochDay() else old.start
    )
}
