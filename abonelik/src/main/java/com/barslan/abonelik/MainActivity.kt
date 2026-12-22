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

    LaunchedEffect(openId) { if (openId != 0L) { detailId = openId; consumed() } }

    fun save(list: List<Sub>) { Store.saveSubs(c, list); subs = Store.subs(c) }
    fun saveSt(s: Settings) { Store.saveSettings(c, s); st = Store.settings(c); Reminders.schedule(c) }
    val ops = Ops(
        paid = { s, d, amt -> save(subs.map { if (it.id == s.id) it.copy(paid = it.paid + (d.toEpochDay() to (amt ?: it.amount))) else it }) },
        unpaid = { s, d -> save(subs.map { if (it.id == s.id) it.copy(paid = it.paid - d.toEpochDay()) else it }) },
        open = { detailId = it.id }
    )

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE6ECFF), Color(0xFFF3EEFF), Color(0xFFF7F8FC))))
    ) {
        val detail = detailId?.let { id -> subs.firstOrNull { it.id == id } }
        when {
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
            else -> {
                when (tab) {
                    0 -> Summary(subs, st, ops, monthSpend(exps, st, YearMonth.now()))
                    1 -> SubList(subs.filter { !it.bill }, st, ops, "Abonelikler")
                    2 -> SubList(subs.filter { it.bill }, st, ops, "Faturalar")
                    3 -> Payments(subs, st, ops)
                    4 -> ExpensesScreen(exps, subs, st) { expEdit = it }
                    else -> SettingsScreen(st, ::saveSt) { subs = Store.subs(c); st = Store.settings(c); exps = Store.expenses(c) }
                }
                if (tab in 0..2 || tab == 4) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 92.dp)
                            .size(58.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(Accent)
                            .clickable { if (tab == 4) expEdit = newExpense(st) else editing = newSub(bill = tab == 2, st) },
                        contentAlignment = Alignment.Center
                    ) { Text("+", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light) }
                }
                PillNav(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
            }
        }
        BackHandler(enabled = expEdit != null || editing != null || detailId != null || tab != 0) {
            when {
                expEdit != null -> expEdit = null
                editing != null -> editing = null
                detailId != null -> detailId = null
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
    val items = listOf("Özet", "Abonelik", "Fatura", "Ödemeler", "Harcama", "Ayarlar")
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
                    .clickable { onTab(i) }.padding(horizontal = if (sel) 12.dp else 10.dp, vertical = 9.dp),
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
        item { Header("Abonelikler", today.format(trFmt)) }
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
fun SubList(list: List<Sub>, st: Settings, ops: Ops, title: String) {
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
            Glass(Modifier.padding(horizontal = 16.dp), pad = 12) {
                if (active.isEmpty()) Text(
                    if (title == "Faturalar") "Henüz fatura yok. + ile elektrik, su, doğalgaz, internet… ekle." else "Henüz abonelik yok. + ile ekle.",
                    color = Muted, modifier = Modifier.padding(8.dp)
                )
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
fun Payments(subs: List<Sub>, st: Settings, ops: Ops) {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val today = LocalDate.now()
    val rows = subs.filter { it.active || it.paid.isNotEmpty() }
        .flatMap { s -> s.dues(ym.atDay(1), ym.atEndOfMonth()).map { s to it } }
        .sortedBy { it.second }
    val total = rows.sumOf { (s, d) -> st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency) }
    val paid = rows.filter { it.first.isPaid(it.second) }.sumOf { (s, d) -> st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency) }
    val title = ym.month.getDisplayName(java.time.format.TextStyle.FULL, Locale("tr")).replaceFirstChar { it.uppercase() } + " " + ym.year

    LazyColumn(contentPadding = PaddingValues(bottom = 170.dp)) {
        item { Header("Ödemeler", "Ay ay ödeme kontrolü") }
        item {
            Hero(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeroBtn("‹") { ym = ym.minusMonths(1) }
                    Text(title, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    HeroBtn("›") { ym = ym.plusMonths(1) }
                }
                Spacer(Modifier.height(14.dp))
                Text(if (total - paid > 0) "Kalan ${money(total - paid)}" else "Bu ay hepsi ödendi", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { if (total > 0) (paid / total).toFloat().coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), color = Color.White, trackColor = Color.White.copy(alpha = 0.3f)
                )
                Spacer(Modifier.height(12.dp))
                Row {
                    HeroStat("Toplam", money(total), Modifier.weight(1f))
                    HeroStat("Ödendi", money(paid), Modifier.weight(1f))
                    HeroStat("Kalan", money(total - paid), Modifier.weight(1f))
                }
            }
        }
        item {
            Glass(Modifier.padding(16.dp), pad = 12) {
                if (rows.isEmpty()) Text("Bu ay ödeme yok.", color = Muted, modifier = Modifier.padding(8.dp))
                rows.forEach { (s, d) ->
                    val isPaid = s.isPaid(d)
                    Row(Modifier.fillMaxWidth().clickable { ops.open(s) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(if (isPaid) Ok else Color.Transparent)
                                .border(2.dp, if (isPaid) Ok else if (d.isBefore(today)) Danger else Color(0x4016192B), CircleShape)
                                .clickable { if (isPaid) ops.unpaid(s, d) else ops.paid(s, d, null) },
                            contentAlignment = Alignment.Center
                        ) { if (isPaid) Text("✓", color = Color.White, fontSize = 14.sp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = Ink, fontWeight = FontWeight.SemiBold)
                            Text("${d.format(trShort)} · ${s.owner}" + if (!isPaid && d.isBefore(today)) " · gecikti" else "",
                                color = if (!isPaid && d.isBefore(today)) Danger else Muted, fontSize = 12.sp)
                        }
                        Text(money(s.paid[d.toEpochDay()] ?: s.amount, s.currency), color = if (isPaid) Ok else Ink, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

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
                    FlowRow(Modifier.padding(top = 8.dp)) { Cycle.values().forEach { cy -> Chip(cy.label, s.cycle == cy) { s = s.copy(cycle = cy) } } }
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

@Composable
fun SettingsScreen(st: Settings, save: (Settings) -> Unit, reloaded: () -> Unit) {
    val c = LocalContext.current
    var budget by remember(st) { mutableStateOf(fmtNum(st.budget)) }
    var spendBudget by remember(st) { mutableStateOf(fmtNum(st.spendBudget)) }
    var usd by remember(st) { mutableStateOf(fmtNum(st.usd)) }
    var eur by remember(st) { mutableStateOf(fmtNum(st.eur)) }
    var gbp by remember(st) { mutableStateOf(fmtNum(st.gbp)) }
    var member by remember { mutableStateOf("") }
    var importOpen by remember { mutableStateOf(false) }

    fun commit() = save(st.copy(
        budget = parseNum(budget) ?: 0.0, spendBudget = parseNum(spendBudget) ?: 0.0, usd = parseNum(usd) ?: st.usd, eur = parseNum(eur) ?: st.eur, gbp = parseNum(gbp) ?: st.gbp
    ))

    LazyColumn(contentPadding = PaddingValues(bottom = 170.dp)) {
        item { Header("Ayarlar") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Label("Aylık bütçe (₺, 0 = kapalı)")
                Glass {
                    OutlinedTextField(budget, { budget = it }, singleLine = true, label = { Text("Bütçe") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
                Label("Aylık harcama bütçesi (₺, 0 = kapalı)")
                Glass {
                    OutlinedTextField(spendBudget, { spendBudget = it }, singleLine = true, label = { Text("Harcama bütçesi") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
                Label("Döviz kurları (₺) — kendin güncelle")
                Glass {
                    Row {
                        OutlinedTextField(usd, { usd = it }, singleLine = true, label = { Text("USD") }, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(eur, { eur = it }, singleLine = true, label = { Text("EUR") }, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(gbp, { gbp = it }, singleLine = true, label = { Text("GBP") }, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Wide("Kaydet", Accent) { commit(); Toast.makeText(c, "Kaydedildi", Toast.LENGTH_SHORT).show() }

                Label("Hatırlatma saati")
                Chips(listOf(8, 9, 10, 12, 14, 18, 20).map { "%02d:00".format(it) }, "%02d:00".format(st.hour)) {
                    save(st.copy(hour = it.take(2).toInt()))
                }

                Label("Aile üyeleri")
                Glass {
                    st.members.forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(m, color = Ink, modifier = Modifier.weight(1f))
                            if (st.members.size > 1) SmallBtn("Kaldır", Danger) { save(st.copy(members = st.members - m)) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(member, { member = it }, singleLine = true, label = { Text("Yeni kişi (Annem, Eşim…)") }, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        SmallBtn("Ekle") {
                            val n = member.trim()
                            if (n.isNotEmpty() && n !in st.members) save(st.copy(members = st.members + n))
                            member = ""
                        }
                    }
                }

                Label("Yedek")
                Wide("Yedeği paylaş (JSON)", Accent) {
                    val text = Store.exportAll(c)
                    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Abonelikler yedeği").putExtra(Intent.EXTRA_TEXT, text), "Yedeği gönder"))
                }
                Wide("Yedeği panoya kopyala", Accent) {
                    c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("yedek", Store.exportAll(c)))
                    Toast.makeText(c, "Kopyalandı", Toast.LENGTH_SHORT).show()
                }
                Wide("Yedekten geri yükle", Color(0xFFFF9F1C)) { importOpen = true }
                Wide("Bildirimi şimdi dene", Muted) { Reminders.check(c) }
                Text("Veriler yalnızca telefonda saklanır. İnternet, hesap ve reklam yok.", color = Muted, fontSize = 12.sp,
                    modifier = Modifier.padding(8.dp))
            }
        }
    }
    if (importOpen) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importOpen = false },
            title = { Text("Yedekten geri yükle") },
            text = {
                Column {
                    Text("Yedek metnini yapıştır. Mevcut kayıtların yerine geçer.", fontSize = 13.sp, color = Muted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().height(160.dp))
                }
            },
            confirmButton = {
                TextButton({
                    val ok = Store.importAll(c, text)
                    Toast.makeText(c, if (ok) "Geri yüklendi" else "Yedek okunamadı", Toast.LENGTH_SHORT).show()
                    if (ok) { importOpen = false; reloaded() }
                }) { Text("Geri yükle") }
            },
            dismissButton = { TextButton({ importOpen = false }) { Text("Vazgeç") } }
        )
    }
}
