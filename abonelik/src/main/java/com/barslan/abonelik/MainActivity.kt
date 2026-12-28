package com.barslan.abonelik

import android.Manifest
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

val Ink = Color(0xFF16192B)
val Muted = Color(0xFF66708A)
val Accent = Color(0xFF5B6CFF)
val Danger = Color(0xFFE5484D)
val Ok = Color(0xFF1F9D61)
val PALETTE = listOf(
    Color(0xFF5B6CFF), Color(0xFFE5484D), Color(0xFF1DB954), Color(0xFFFF9F1C),
    Color(0xFF9B5CFF), Color(0xFF00A3BF), Color(0xFFEC4899), Color(0xFF6B7280)
)

class MainActivity : ComponentActivity() {
    private var openId by mutableStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Reminders.schedule(this)
        openId = intent.getLongExtra("sub", 0L)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Accent)) { App(openId) { openId = 0L } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openId = intent.getLongExtra("sub", 0L)
    }
}

@Composable
fun App(openId: Long, consumed: () -> Unit) {
    val c = LocalContext.current
    var subs by remember { mutableStateOf(Store.subs(c)) }
    var st by remember { mutableStateOf(Store.settings(c)) }
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Sub?>(null) }
    var detailId by remember { mutableStateOf<Long?>(null) }
    var exps by remember { mutableStateOf(Store.expenses(c)) }
    var expEdit by remember { mutableStateOf<Expense?>(null) }
    var cards by remember { mutableStateOf(CardStore.all(c)) }
    var cardEdit by remember { mutableStateOf<PayCardInfo?>(null) }
    var cardId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(openId) { if (openId != 0L) { detailId = openId; consumed() } }

    fun save(list: List<Sub>) { Store.saveSubs(c, list); subs = Store.subs(c) }
    fun saveSt(s: Settings) { Store.saveSettings(c, s); st = Store.settings(c); Reminders.schedule(c) }
    fun saveCards(list: List<PayCardInfo>) { CardStore.save(c, list); cards = CardStore.all(c) }
    fun saveCard(k: PayCardInfo, debt: Double, remind: Int) {
        val prev = cards.firstOrNull { it.id == k.id }
        val old = if (k.subId == 0L) null else subs.firstOrNull { it.id == k.subId }
        val done = if (k.kind == CardKind.KREDI) {
            val s = billFor(k, old, prev?.dueDay != k.dueDay, debt, remind, System.currentTimeMillis())
            save(if (old == null) subs + s else subs.map { if (it.id == s.id) s else it })
            k.copy(subId = s.id)
        } else {
            // Kredi kartı değilse ödeme takibi de olmaz
            if (old != null) save(subs.filter { it.id != old.id })
            k.copy(subId = 0L)
        }
        saveCards(if (prev == null) cards + done else cards.map { if (it.id == done.id) done else it })
    }
    val ops = Ops(
        paid = { s, d, amt -> save(subs.map { if (it.id == s.id) it.copy(paid = it.paid + (d.toEpochDay() to (amt ?: it.amount))) else it }) },
        unpaid = { s, d -> save(subs.map { if (it.id == s.id) it.copy(paid = it.paid - d.toEpochDay()) else it }) },
        open = { detailId = it.id }
    )

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE6ECFF), Color(0xFFF3EEFF), Color(0xFFF7F8FC))))
    ) {
        val detail = detailId?.let { id -> subs.firstOrNull { it.id == id } }
        val card = cardId?.let { id -> cards.firstOrNull { it.id == id } }
        fun billOf(k: PayCardInfo) = if (k.subId == 0L) null else subs.firstOrNull { it.id == k.subId }
        when {
            cardEdit != null -> CardEditor(cardEdit!!, billOf(cardEdit!!), st, onCancel = { cardEdit = null }) { k, debt, remind ->
                saveCard(k, debt, remind); cardEdit = null
            }
            expEdit != null -> {
                val e = expEdit!!
                val isNew = exps.none { it.id == e.id }
                ExpenseEditor(e, isNew, st, onCancel = { expEdit = null },
                    onDelete = { Store.saveExpenses(c, exps.filter { it.id != e.id }); exps = Store.expenses(c); expEdit = null }) { n ->
                    Store.saveExpenses(c, if (isNew) exps + n else exps.map { if (it.id == n.id) n else it })
                    exps = Store.expenses(c); expEdit = null
                }
            }
            editing != null -> Editor(editing!!, st, onCancel = { editing = null }) { s ->
                save(if (subs.any { it.id == s.id }) subs.map { if (it.id == s.id) s else it } else subs + s)
                editing = null
            }
            detail != null -> Detail(detail, st, ops,
                onBack = { detailId = null },
                onEdit = { editing = detail },
                onSave = { s -> save(subs.map { if (it.id == s.id) s else it }) },
                onDelete = { save(subs.filter { it.id != detail.id }); detailId = null })
            card != null -> CardDetail(card, billOf(card), ops,
                onBack = { cardId = null },
                onEdit = { cardEdit = card },
                onDebt = { d -> save(subs.map { if (it.id == card.subId) it.copy(amount = d) else it }) },
                onDelete = {
                    if (card.subId != 0L) save(subs.filter { it.id != card.subId })
                    saveCards(cards.filter { it.id != card.id }); cardId = null
                })
            else -> {
                when (tab) {
                    0 -> Summary(subs, st, ops, monthSpend(exps, st, YearMonth.now()))
                    1 -> SubList(subs.filter { !it.bill }, st, ops, "Abonelikler", onAdd = { editing = newSub(bill = false, st) })
                    2 -> BillScreen(subs.filter { it.bill }, st, ops) { editing = newSub(bill = true, st) }
                    3 -> CardsScreen(cards, subs, st, onOpen = { cardId = it.id }) { cardEdit = newCard(st) }
                    4 -> Payments(subs, st, ops)
                    5 -> ExpensesScreen(exps, subs, st) { expEdit = it }
                    else -> SettingsScreen(st, ::saveSt) { subs = Store.subs(c); st = Store.settings(c); exps = Store.expenses(c); cards = CardStore.all(c) }
                }
                if (tab in 0..3 || tab == 5) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 92.dp)
                            .size(58.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(Accent)
                            .clickable { if (tab == 5) expEdit = newExpense(st) else if (tab == 3) cardEdit = newCard(st) else editing = newSub(bill = tab == 2, st) },
                        contentAlignment = Alignment.Center
                    ) { Text("+", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light) }
                }
                PillNav(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
            }
        }
        BackHandler(enabled = cardEdit != null || cardId != null || expEdit != null || editing != null || detailId != null || tab != 0) {
            when {
                cardEdit != null -> cardEdit = null
                expEdit != null -> expEdit = null
                editing != null -> editing = null
                detailId != null -> detailId = null
                cardId != null -> cardId = null
                else -> tab = 0
            }
        }
    }
}

class Ops(val paid: (Sub, LocalDate, Double?) -> Unit, val unpaid: (Sub, LocalDate) -> Unit, val open: (Sub) -> Unit)

fun newSub(bill: Boolean, st: Settings) = Sub(
    id = System.currentTimeMillis(), name = "", amount = 0.0, start = LocalDate.now().toEpochDay(),
    bill = bill, category = if (bill) "Fatura" else "Diğer", owner = st.members.first(), color = (0..7).random()
)

fun newCard(st: Settings) = PayCardInfo(id = System.currentTimeMillis(), owner = st.members.first())

// ---------- ortak parçalar ----------

@Composable
fun Glass(modifier: Modifier = Modifier, pad: Int = 16, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.74f))
            .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
            .padding(pad.dp),
        content = content
    )
}

@Composable
fun Hero(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().shadow(14.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Accent, Color(0xFF8B5CF6), Color(0xFFEC4899))))
            .padding(20.dp),
        content = content
    )
}

@Composable
fun HeroBtn(text: String, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun HeroStat(k: String, v: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(k, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Text(v, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(end = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(50))
            .background(if (selected) Accent else Color.White.copy(alpha = 0.8f))
            .border(1.dp, if (selected) Accent else Color(0x1F16192B), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    ) { Text(text, color = if (selected) Color.White else Ink, fontSize = 13.sp) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(options: List<String>, selected: String, onPick: (String) -> Unit) {
    FlowRow { options.forEach { Chip(it, it == selected) { onPick(it) } } }
}

@Composable
fun Header(title: String, sub: String? = null, onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.8f)).clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) { Text("‹", fontSize = 26.sp, color = Ink) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, fontSize = 13.sp, color = Muted)
        }
        trailing()
    }
}

@Composable
fun PillNav(tab: Int, modifier: Modifier, onTab: (Int) -> Unit) {
    val items = listOf("Özet", "Abonelik", "Fatura", "Kartlar", "Ödemeler", "Harcama", "Ayarlar")
    val grad = Brush.horizontalGradient(listOf(Accent, Color(0xFF8B5CF6)))
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 8.dp).padding(bottom = 14.dp).shadow(16.dp, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.95f)).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, t ->
            val sel = i == tab
            Row(
                Modifier.clip(RoundedCornerShape(50)).then(if (sel) Modifier.background(grad) else Modifier)
                    .clickable { onTab(i) }.padding(horizontal = if (sel) 11.dp else 8.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(NAV_ICONS[i], t, Modifier.size(20.dp), tint = if (sel) Color.White else Muted)
                if (sel) Text(t, Modifier.padding(start = 6.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun Dot(s: Sub, size: Int = 40) = BrandLogo(s.name, size.dp) { Letter(s, size) }

@Composable
private fun Letter(s: Sub, size: Int) {
    IconTile(subIcon(s), PALETTE[s.color % PALETTE.size], size)
}

@Composable
fun SubRow(s: Sub, st: Settings, ops: Ops, right: String? = null, sub: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable { ops.open(s) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(s)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub ?: "${s.cycleText} · ${s.owner}", color = Muted, fontSize = 12.sp, maxLines = 1)
        }
        if (action != null) action() else Column(horizontalAlignment = Alignment.End) {
            Text(right ?: money(s.amount, s.currency), color = Ink, fontWeight = FontWeight.SemiBold)
            if (s.currency != "TRY") Text("≈ " + money(st.toTry(s.amount, s.currency)), color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun SmallBtn(text: String, color: Color = Accent, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) { Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

fun daysText(d: LocalDate, today: LocalDate = LocalDate.now()): String {
    val n = d.toEpochDay() - today.toEpochDay()
    return when {
        n == 0L -> "Bugün"
        n == 1L -> "Yarın"
        n < 0 -> "${-n} gün gecikti"
        else -> "$n gün sonra"
    }
}

// ---------- Özet ----------

@Composable
fun Summary(subs: List<Sub>, st: Settings, ops: Ops, spent: Double = 0.0) {
    val today = LocalDate.now()
    val active = subs.filter { it.active }
    val monthly = active.sumOf { st.toTry(it.monthly, it.currency) }
    val monthSubs = active.filter { !it.bill }.sumOf { st.toTry(it.monthly, it.currency) }
    val ym = YearMonth.now()
    val thisMonth = active.flatMap { s -> s.dues(ym.atDay(1), ym.atEndOfMonth()).map { s to it } }
    val paidThisMonth = thisMonth.filter { it.first.isPaid(it.second) }.sumOf { (s, d) -> st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency) }
    val dueThisMonth = thisMonth.sumOf { (s, d) -> st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency) }
    val late = active.flatMap { s -> s.overdue(today).map { s to it } }.sortedBy { it.second }
    val upcoming = active.flatMap { s -> s.dues(today, today.plusDays(30)).filter { !s.isPaid(it) }.map { s to it } }.sortedBy { it.second }
    val trials = active.filter { it.trialEnd != 0L && it.trialEnd >= today.toEpochDay() }.sortedBy { it.trialEnd }
    val saved = subs.filter { !it.active && !it.bill }.sumOf { st.toTry(it.monthly, it.currency) }

    LazyColumn(contentPadding = PaddingValues(bottom = 170.dp)) {
        item {
            val ozet = when { late.isNotEmpty() -> "${late.size} gecikmiş ödeme"; upcoming.isNotEmpty() -> upcoming.first().let { (s, d) -> "Sıradaki: ${s.name}, ${daysText(d)}" }; else -> today.format(trFmt) }
            IsimSeridi("Ödemeler", ozet, 0xFF4B49D1, 0xFF7E78F2, Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp))
        }
        item {
            Hero(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Payments, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Aylık toplam gider", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                }
                Text(money(monthly), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("Yıllık ${money(monthly * 12)} · Abonelikler ${money(monthSubs)} · Faturalar ${money(monthly - monthSubs)}", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                Spacer(Modifier.height(16.dp))
                Text("${ym.month.getDisplayName(java.time.format.TextStyle.FULL, Locale("tr")).replaceFirstChar { it.uppercase() }}: ${money(paidThisMonth)} ödendi / ${money(dueThisMonth)}", color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { if (dueThisMonth > 0) (paidThisMonth / dueThisMonth).toFloat().coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), color = Color.White, trackColor = Color.White.copy(alpha = 0.3f)
                )
                if (spent > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text("Bu ayki harcamalar: ${money(spent)} · toplam çıkış ${money(dueThisMonth + spent)}", color = Color.White, fontSize = 13.sp)
                }
                if (st.budget > 0) {
                    Spacer(Modifier.height(12.dp))
                    val r = (monthly / st.budget).toFloat()
                    Text(
                        if (r > 1f) "Bütçe aşıldı: ${money(monthly - st.budget)} fazla" else "Bütçe: ${money(st.budget)} · kalan ${money(st.budget - monthly)}",
                        color = if (r > 1f) Color(0xFFFFD6D6) else Color.White, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { r.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (r > 1f) Color(0xFFFFD6D6) else Color(0xFFFFE08A), trackColor = Color.White.copy(alpha = 0.3f)
                    )
                }
            }
        }
        if (late.isNotEmpty()) {
            item { Section("Geciken ödemeler (${late.size})", Danger) }
            item {
                Glass(Modifier.padding(horizontal = 16.dp), pad = 12) {
                    late.forEach { (s, d) ->
                        SubRow(s, st, ops, sub = "${d.format(trShort)} · ${daysText(d, today)} · ${money(s.amount, s.currency)}") {
                            SmallBtn("Ödendi", Ok) { ops.paid(s, d, null) }
                        }
                    }
                }
            }
        }
        item { Section("Önümüzdeki 30 gün") }
        item {
            Glass(Modifier.padding(horizontal = 16.dp), pad = 12) {
                if (upcoming.isEmpty()) Text("Yaklaşan ödeme yok. + ile abonelik ya da fatura ekle.", color = Muted, modifier = Modifier.padding(8.dp))
                upcoming.take(15).forEach { (s, d) ->
                    SubRow(s, st, ops, sub = "${d.format(trShort)} · ${daysText(d, today)} · ${s.owner}")
                }
                if (upcoming.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Toplam: ${money(upcoming.sumOf { st.toTry(it.first.amount, it.first.currency) })}", color = Muted, fontSize = 12.sp)
                }
            }
        }
        if (trials.isNotEmpty()) {
            item { Section("Ücretsiz denemeler") }
            item {
                Glass(Modifier.padding(horizontal = 16.dp), pad = 12) {
                    trials.forEach { s ->
                        val d = LocalDate.ofEpochDay(s.trialEnd)
                        SubRow(s, st, ops, sub = "Deneme ${d.format(trShort)} bitiyor · ${daysText(d, today)}")
                    }
                }
            }
        }
        if (active.isNotEmpty()) {
            item { Section("Kategoriye göre (aylık)") }
            item { Breakdown(active.groupBy { it.category }.mapValues { e -> e.value.sumOf { st.toTry(it.monthly, it.currency) } }, monthly) }
            if (st.members.size > 1) {
                item { Section("Kişiye göre (aylık)") }
                item { Breakdown(active.groupBy { it.owner }.mapValues { e -> e.value.sumOf { st.toTry(it.monthly, it.currency) } }, monthly) }
            }
        }
        if (saved > 0) {
            item {
                Glass(Modifier.padding(16.dp)) {
                    Text("İptal ettiklerinle ayda ${money(saved)}, yılda ${money(saved * 12)} tasarruf ediyorsun.", color = Ok, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun Section(t: String, color: Color = Ink) {
    Text(t, color = color, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 8.dp))
}

@Composable
fun Breakdown(map: Map<String, Double>, total: Double) {
    Glass(Modifier.padding(horizontal = 16.dp)) {
        map.entries.sortedByDescending { it.value }.forEachIndexed { i, (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(k, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(money(v), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0x1416192B))) {
                Box(Modifier.fillMaxWidth(if (total > 0) (v / total).toFloat().coerceIn(0.02f, 1f) else 0f).fillMaxHeight()
                    .clip(RoundedCornerShape(50)).background(PALETTE[i % PALETTE.size]))
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

// ---------- Liste ----------

@Composable
fun SubList(list: List<Sub>, st: Settings, ops: Ops, title: String, onAdd: () -> Unit = {}) {
    var owner by remember { mutableStateOf("Hepsi") }
    var sort by remember { mutableStateOf("Tarih") }
    val today = LocalDate.now()
    val shown = list.filter { owner == "Hepsi" || it.owner == owner }
    val active = shown.filter { it.active }.let { l ->
        when (sort) {
            "Tutar" -> l.sortedByDescending { st.toTry(it.monthly, it.currency) }
            "Ad" -> l.sortedBy { it.name.lowercase(Locale("tr")) }
            else -> l.sortedBy { it.nextDue(today)?.toEpochDay() ?: Long.MAX_VALUE }
        }
    }
    val passive = shown.filter { !it.active }
    LazyColumn(contentPadding = PaddingValues(bottom = 170.dp)) {
        item {
            Header(title, "${active.size} aktif · aylık ${money(active.sumOf { st.toTry(it.monthly, it.currency) })}")
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (st.members.size > 1) Chips(listOf("Hepsi") + st.members, owner) { owner = it }
                Chips(listOf("Tarih", "Tutar", "Ad"), sort) { sort = it }
            }
        }
        item {
            if (active.isEmpty()) EmptyState(NAV_ICONS[1], Accent, "Henüz abonelik yok", "Netflix, Spotify, iCloud… tek dokunuşla ekle.", "Abonelik ekle", onAdd)
            if (active.isNotEmpty()) Glass(Modifier.padding(horizontal = 16.dp), pad = 12) {
                active.forEach { s ->
                    val n = s.nextDue(today)
                    val late = s.overdue(today).isNotEmpty()
                    SubRow(s, st, ops, sub = when {
                        late -> "Gecikmiş ödeme var · ${s.owner}"
                        n == null -> "Bitti · ${s.owner}"
                        else -> "${n.format(trShort)} · ${daysText(n, today)} · ${s.cycleText}"
                    })
                }
            }
        }
        if (passive.isNotEmpty()) {
            item { Section("İptal edilenler") }
            item {
                Glass(Modifier.padding(horizontal = 16.dp), pad = 12) {
                    passive.forEach { s -> SubRow(s, st, ops, sub = "İptal edildi · ${s.owner}") }
                }
            }
        }
    }
}

// ---------- Detay ----------

@Composable
fun Detail(s: Sub, st: Settings, ops: Ops, onBack: () -> Unit, onEdit: () -> Unit, onSave: (Sub) -> Unit, onDelete: () -> Unit) {
    val c = LocalContext.current
    val today = LocalDate.now()
    var askDelete by remember { mutableStateOf(false) }
    var askAmount by remember { mutableStateOf<LocalDate?>(null) }
    val next = s.nextDue(today)
    val history = s.dues(LocalDate.ofEpochDay(maxOf(s.start, s.created - 400)), today.plusDays(if (s.bill) 0 else 1)).reversed().take(24)
    val totalPaid = s.paid.values.sum()

    fun pay(d: LocalDate) { if (s.bill) askAmount = d else ops.paid(s, d, null) }

    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item { Header(s.name, s.category + " · " + s.owner, onBack) { SmallBtn("Düzenle", onClick = onEdit) } }
        item {
            Glass(Modifier.padding(horizontal = 16.dp), pad = 20) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(s, 56)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(money(s.amount, s.currency), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(s.cycleText + if (s.currency != "TRY") " · ≈ ${money(st.toTry(s.amount, s.currency))}" else "", color = Muted, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Info("Durum", if (s.active) "Aktif" else "İptal edildi")
                if (s.active && next != null) Info("Sonraki ödeme", "${next.format(trFmt)} (${daysText(next, today)})")
                Info("Başlangıç", s.startDate.format(trFmt))
                if (s.endDate != 0L) Info("Bitiş", LocalDate.ofEpochDay(s.endDate).format(trFmt))
                if (s.trialEnd != 0L) Info("Deneme bitişi", LocalDate.ofEpochDay(s.trialEnd).format(trFmt))
                Info("Aylık karşılığı", money(st.toTry(s.monthly, s.currency)))
                Info("Yıllık karşılığı", money(st.toTry(s.monthly * 12, s.currency)))
                Info("Hatırlatma", if (s.remindDays == 0) "Ödeme günü" else "${s.remindDays} gün önce")
                Info("Kayıtlı toplam ödeme", money(totalPaid, s.currency))
                if (s.note.isNotBlank()) Info("Not", s.note)
            }
        }
        if (s.active && next != null && !s.isPaid(next)) {
            item {
                Box(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ok).clickable { pay(next) }.padding(16.dp),
                    contentAlignment = Alignment.Center) {
                    Text("${next.format(trShort)} ödemesini ödendi işaretle", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item { Section("Ödeme geçmişi") }
        item {
            Glass(Modifier.padding(horizontal = 16.dp), pad = 12) {
                if (history.isEmpty()) Text("Henüz vadesi gelen dönem yok.", color = Muted, modifier = Modifier.padding(8.dp))
                history.forEach { d ->
                    val paid = s.isPaid(d)
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.format(trFmt), color = Ink)
                            Text(
                                if (paid) "Ödendi · ${money(s.paid[d.toEpochDay()] ?: s.amount, s.currency)}"
                                else if (d.isBefore(today)) "Ödenmedi" else daysText(d, today),
                                color = if (paid) Ok else if (d.isBefore(today)) Danger else Muted, fontSize = 12.sp
                            )
                        }
                        if (paid) SmallBtn("Geri al", Muted) { ops.unpaid(s, d) } else SmallBtn("Ödendi", Ok) { pay(d) }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp)) {
                if (s.cancelUrl.isNotBlank()) {
                    Wide("İptal sayfasını aç", Accent) {
                        val u = if (s.cancelUrl.startsWith("http")) s.cancelUrl else "https://${s.cancelUrl}"
                        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                    }
                }
                if (s.active) Wide(if (s.bill) "Takibi durdur" else "İptal edildi olarak işaretle", Color(0xFFFF9F1C)) {
                    onSave(s.copy(active = false, endDate = if (s.endDate == 0L) today.toEpochDay() else s.endDate))
                } else Wide("Yeniden aktifleştir", Ok) { onSave(s.copy(active = true, endDate = 0L)) }
                Wide("Sil", Danger) { askDelete = true }
            }
        }
    }
    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("${s.name} silinsin mi?") },
        text = { Text("Ödeme geçmişi de silinir. Geri alınamaz.") },
        confirmButton = { TextButton({ askDelete = false; onDelete() }) { Text("Sil", color = Danger) } },
        dismissButton = { TextButton({ askDelete = false }) { Text("Vazgeç") } }
    )
    askAmount?.let { d ->
        var v by remember(d) { mutableStateOf(fmtNum(s.amount)) }
        AlertDialog(
            onDismissRequest = { askAmount = null },
            title = { Text("${d.format(trShort)} faturası") },
            text = {
                OutlinedTextField(v, { v = it }, label = { Text("Ödenen tutar (${s.currency})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            },
            confirmButton = {
                TextButton({
                    val amt = parseNum(v) ?: s.amount
                    ops.paid(s, d, amt)
                    askAmount = null
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton({ askAmount = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
fun Info(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(k, color = Muted, fontSize = 14.sp, modifier = Modifier.width(140.dp))
        Text(v, color = Ink, fontSize = 14.sp)
    }
}

@Composable
fun Wide(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = 0.12f))
            .clickable(onClick = onClick).padding(15.dp), contentAlignment = Alignment.Center
    ) { Text(text, color = color, fontWeight = FontWeight.SemiBold) }
}

fun fmtNum(d: Double): String = if (d == 0.0) "" else if (d % 1.0 == 0.0) d.toLong().toString() else String.format(Locale.US, "%.2f", d).replace('.', ',')
fun parseNum(s: String): Double? = s.trim().replace(" ", "").let {
    // "1.234,56" ve "1234.56" ikisi de kabul edilir
    if (it.contains(',')) it.replace(".", "").replace(',', '.') else it
}.toDoubleOrNull()

// ---------- Ödemeler (aylık kontrol) ----------

@Composable
fun Stat(k: String, v: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(k, color = Muted, fontSize = 12.sp)
        Text(v, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

// ---------- Ekle / düzenle ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Editor(orig: Sub, st: Settings, onCancel: () -> Unit, onSave: (Sub) -> Unit) {
    val c = LocalContext.current
    var s by remember { mutableStateOf(orig) }
    var amount by remember { mutableStateOf(fmtNum(orig.amount)) }
    var every by remember { mutableStateOf(orig.every.toString()) }
    val isNew = orig.name.isEmpty()

    fun pickDate(initial: Long, set: (Long) -> Unit) {
        val d = LocalDate.ofEpochDay(if (initial == 0L) LocalDate.now().toEpochDay() else initial)
        DatePickerDialog(c, { _, y, m, day -> set(LocalDate.of(y, m + 1, day).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header(if (isNew) (if (s.bill) "Yeni fatura" else "Yeni abonelik") else "Düzenle", onBack = onCancel) {
            SmallBtn("Kaydet") {
                val a = parseNum(amount)
                when {
                    s.name.isBlank() -> Toast.makeText(c, "Ad gir", Toast.LENGTH_SHORT).show()
                    a == null -> Toast.makeText(c, "Tutar gir", Toast.LENGTH_SHORT).show()
                    else -> onSave(s.copy(name = s.name.trim(), amount = a, every = every.toIntOrNull()?.coerceIn(1, 120) ?: 1))
                }
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            if (isNew) {
                Label(if (s.bill) "Fatura türü" else "Hızlı seç")
                if (s.bill) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    BILL_TYPES.forEach { t -> Chip(t, s.name == t || s.name.startsWith("$t · ")) { s = s.copy(name = t) } }
                }
                // Seçilen türün şirketleri (logolu): Elektrik → Enerjisa, CK…; İnternet → Türk Telekom, Superonline, TurkNet…
                val billType = if (s.bill) BILL_TYPES.firstOrNull { s.name == it || s.name.startsWith("$it · ") } else null
                val companies = billType?.let { BILL_COMPANIES[it] }.orEmpty()
                if (companies.isNotEmpty()) {
                    Label("Şirket")
                    androidx.compose.foundation.lazy.grid.LazyHorizontalGrid(
                        androidx.compose.foundation.lazy.grid.GridCells.Fixed(2), Modifier.fillMaxWidth().height(232.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(companies.size) { i ->
                            val n = companies[i]
                            val full = "$billType · $n"
                            val on = s.name == full
                            Column(Modifier.width(104.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp))
                                .background(if (on) Accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f))
                                .border(if (on) 2.dp else 1.dp, if (on) Accent else Color(0x1416192B), RoundedCornerShape(22.dp))
                                .clickable { s = s.copy(name = full) }.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                BrandLogo(n, 44.dp) {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(PALETTE[i % PALETTE.size]), contentAlignment = Alignment.Center) {
                                        Text(n.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    }
                                }
                                Text(n, Modifier.padding(top = 6.dp), color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                    lineHeight = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (!s.bill) {
                    // Logolu kartlar: iki sıra, yana kaydırılır
                    androidx.compose.foundation.lazy.grid.LazyHorizontalGrid(
                        androidx.compose.foundation.lazy.grid.GridCells.Fixed(2), Modifier.fillMaxWidth().height(232.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(PRESETS.size) { i ->
                            val (n, cat) = PRESETS[i]
                            val on = s.name == n
                            Column(Modifier.width(96.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp))
                                .background(if (on) Accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f))
                                .border(if (on) 2.dp else 1.dp, if (on) Accent else Color(0x1416192B), RoundedCornerShape(22.dp))
                                .clickable { s = s.copy(name = n, category = cat) }.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                BrandLogo(n, 44.dp) {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(PALETTE[i % PALETTE.size]), contentAlignment = Alignment.Center) {
                                        Text(n.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    }
                                }
                                Text(n, Modifier.padding(top = 6.dp), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                    lineHeight = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Glass {
                OutlinedTextField(s.name, { s = s.copy(name = it) }, label = { Text("Ad") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(amount, { amount = it }, label = { Text(if (s.bill) "Tahmini tutar" else "Tutar") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Chips(CURRENCIES, s.currency) { s = s.copy(currency = it) }
            }
            Label("Ödeme sıklığı")
            Glass {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(every, { every = it.filter(Char::isDigit).take(3) }, label = { Text("Her") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(90.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f).padding(top = 8.dp)) { CycleSegments(s.cycle) { s = s.copy(cycle = it) } }
                }
                Spacer(Modifier.height(6.dp))
                DateRow("İlk / son ödeme günü", s.start) { pickDate(s.start) { v -> s = s.copy(start = v) } }
                Text("Sonraki ödemeler bu güne göre hesaplanır.", color = Muted, fontSize = 12.sp)
            }
            if (!s.bill) {
                Label("Kategori")
                Chips(CATEGORIES, s.category) { s = s.copy(category = it) }
            }
            Label("Kimin")
            Chips(st.members, s.owner) { s = s.copy(owner = it) }
            Label("Hatırlat")
            Chips(listOf("Ödeme günü", "1 gün önce", "2 gün önce", "3 gün önce", "1 hafta önce"),
                when (s.remindDays) { 0 -> "Ödeme günü"; 1 -> "1 gün önce"; 2 -> "2 gün önce"; 3 -> "3 gün önce"; else -> "1 hafta önce" }) {
                s = s.copy(remindDays = when (it) { "Ödeme günü" -> 0; "1 gün önce" -> 1; "2 gün önce" -> 2; "3 gün önce" -> 3; else -> 7 })
            }
            Label("Tarihler (isteğe bağlı)")
            Glass {
                if (!s.bill) DateRow("Ücretsiz deneme bitişi", s.trialEnd, onClear = { s = s.copy(trialEnd = 0L) }) { pickDate(s.trialEnd) { v -> s = s.copy(trialEnd = v) } }
                DateRow("Bitiş tarihi", s.endDate, onClear = { s = s.copy(endDate = 0L) }) { pickDate(s.endDate) { v -> s = s.copy(endDate = v) } }
            }
            Label("Renk")
            Row { PALETTE.forEachIndexed { i, col ->
                Box(Modifier.padding(end = 10.dp).size(34.dp).clip(CircleShape).background(col)
                    .border(3.dp, if (s.color == i) Ink else Color.Transparent, CircleShape).clickable { s = s.copy(color = i) })
            } }
            Spacer(Modifier.height(12.dp))
            Glass {
                OutlinedTextField(s.cancelUrl, { s = s.copy(cancelUrl = it) }, label = { Text("İptal / hesap sayfası adresi") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(s.note, { s = s.copy(note = it) }, label = { Text("Not (kart, hesap e-postası…)") }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun Label(t: String) = Text(t, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 8.dp))

@Composable
fun DateRow(label: String, value: Long, onClear: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink, modifier = Modifier.weight(1f))
        Text(if (value == 0L) "Seç" else LocalDate.ofEpochDay(value).format(trFmt), color = Accent, fontWeight = FontWeight.SemiBold)
        if (onClear != null && value != 0L) { Spacer(Modifier.width(8.dp)); SmallBtn("×", Muted, onClear) }
    }
}

// ---------- Ayarlar ----------

