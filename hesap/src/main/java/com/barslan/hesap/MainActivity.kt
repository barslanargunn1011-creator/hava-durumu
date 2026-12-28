package com.barslan.hesap

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import org.json.JSONArray
import java.math.BigDecimal
import java.math.MathContext

private val OpC = Color(0xFFFF9F0A)
private val NumC = Color(0xFF333333)
private val FnC = Color(0xFF5C5C5F)
private val SciC = Color(0xFF1F1F21)
private val tnum = TextStyle(fontFeatureSettings = "tnum")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = OpC)) { CalcApp() } }
    }
}

object Hist {
    private fun p(c: Context) = c.getSharedPreferences("hesap", Context.MODE_PRIVATE)
    fun load(c: Context): List<Pair<String, String>> = runCatching {
        val a = JSONArray(p(c).getString("hist", "[]"))
        (0 until a.length()).map { a.getJSONArray(it).let { x -> x.getString(0) to x.getString(1) } }
    }.getOrDefault(emptyList())
    fun save(c: Context, l: List<Pair<String, String>>) {
        p(c).edit().putString("hist", JSONArray(l.take(200).map { JSONArray(listOf(it.first, it.second)) }).toString()).apply()
        refreshCalcWidgets(c)
    }
    fun deg(c: Context) = p(c).getBoolean("deg", true)
    fun setDeg(c: Context, v: Boolean) = p(c).edit().putBoolean("deg", v).apply()
    fun sci(c: Context) = p(c).getBoolean("sci", false)
    fun setSci(c: Context, v: Boolean) = p(c).edit().putBoolean("sci", v).apply()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalcApp() {
    val c = LocalContext.current
    val view = LocalView.current
    var expr by rememberSaveable { mutableStateOf("") }
    var done by rememberSaveable { mutableStateOf(false) }   // "=" sonrası
    var deg by remember { mutableStateOf(Hist.deg(c)) }
    var sciToggle by remember { mutableStateOf(Hist.sci(c)) }
    var hist by remember { mutableStateOf(Hist.load(c)) }
    var page by remember { mutableIntStateOf(0) }   // 0 hesap, 1 geçmiş, 2 çevirici, 3 kredi
    val land = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sci = land || sciToggle

    val live = remember(expr, deg) { Calc(deg).eval(expr) }
    val hasOp = expr.any { it in "+−×÷^%!(√" } || Regex("[a-z]").containsMatchIn(expr)

    fun tap() { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    fun input(k: String) {
        tap()
        val ops = "+−×÷^"
        if (done) {
            done = false
            if (k.first() in ops || k == "%" || k == "!") { /* sonuçla devam */ } else expr = ""
        }
        when (k) {
            "AC" -> expr = ""
            "⌫" -> expr = when {
                expr.endsWith("sin(") || expr.endsWith("cos(") || expr.endsWith("tan(") || expr.endsWith("log(") -> expr.dropLast(4)
                expr.endsWith("asin(") || expr.endsWith("acos(") || expr.endsWith("atan(") -> expr.dropLast(5)
                expr.endsWith("ln(") -> expr.dropLast(3)
                else -> expr.dropLast(1)
            }
            "±" -> {
                // son sayının işaretini değiştir
                val m = Regex("(\\(−)?[0-9,]+$").find(expr)
                expr = if (m == null) expr + "(−" else if (m.value.startsWith("(−")) expr.removeRange(m.range).plus(m.value.drop(2))
                else expr.removeRange(m.range).plus("(−" + m.value)
            }
            "," -> {
                val lastNum = Regex("[0-9,]*$").find(expr)?.value ?: ""
                if (!lastNum.contains(',')) expr += if (lastNum.isEmpty()) "0," else ","
            }
            "=" -> {
                val v = live
                if (v != null && expr.isNotBlank()) {
                    val r = fmt(v)
                    hist = (listOf(prettyExpr(expr) to r) + hist).take(200); Hist.save(c, hist)
                    expr = rawNum(v); done = true
                }
            }
            else -> {
                if (k.length == 1 && k[0] in ops) {
                    if (expr.isEmpty()) { if (k == "−") expr = "−"; return }
                    if (expr.last() in ops) expr = expr.dropLast(1)
                    expr += k
                } else expr += k
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (page) {
            1 -> { HistoryPage(hist, onPick = { expr = it.replace(".", ""); done = true; page = 0 }, onClear = { hist = emptyList(); Hist.save(c, hist) }) { page = 0 }; BackHandler { page = 0 } }
            2 -> { ConverterPage(live) { page = 0 }; BackHandler { page = 0 } }
            3 -> { ParaSayfasi { page = 0 }; BackHandler { page = 0 } }
            else -> Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = if (land) 12.dp else 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("☰ Geçmiş") { page = 1 }
                    Spacer(Modifier.width(8.dp))
                    Pill("⇄ Döviz / Birim") { page = 2 }
                    if (land) { Spacer(Modifier.width(8.dp)); Pill("Kredi, taksit, KDV") { page = 3 } }
                    Spacer(Modifier.weight(1f))
                    if (sci) Pill(if (deg) "DEG" else "RAD") { deg = !deg; Hist.setDeg(c, deg) }
                    if (!land) { Spacer(Modifier.width(8.dp)); Pill(if (sciToggle) "Basit" else "Bilimsel") { sciToggle = !sciToggle; Hist.setSci(c, sciToggle) } }
                }
                if (!land) Row(Modifier.padding(top = 8.dp)) { Pill("Kredi, taksit, KDV") { page = 3 } }
                // Ekran
                Column(Modifier.fillMaxWidth().weight(1f).combinedClickable(onClick = {}, onLongClick = {
                    val t = live?.let { fmt(it) } ?: return@combinedClickable
                    c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("sonuç", t))
                    Toast.makeText(c, "Kopyalandı: $t", Toast.LENGTH_SHORT).show()
                }), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.End) {
                    val shown = if (expr.isEmpty()) "0" else prettyExpr(expr)
                    if (!done && hasOp) {
                        Text(shown, color = Color(0xFFA5A5A5), fontSize = 28.sp, textAlign = TextAlign.End, maxLines = 2, style = tnum,
                            modifier = Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = true))
                        Text(live?.let { "= " + fmt(it) } ?: " ", color = Color.White, fontSize = fit(live?.let { fmt(it) } ?: "", land, 64),
                            fontWeight = FontWeight.Light, maxLines = 1, style = tnum)
                    } else {
                        Text(shown, color = Color.White, fontSize = fit(shown, land, 88), fontWeight = FontWeight.Light, maxLines = 1, style = tnum,
                            modifier = Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = true))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Keypad(sci, land, clearLabel = if (expr.isEmpty() || done) "AC" else "⌫", onKey = ::input)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private fun fit(t: String, land: Boolean, base: Int): TextUnit {
    val n = t.length.coerceAtLeast(1)
    val max = if (land) base * 0.55f else base.toFloat()
    val lim = if (land) 22 else 9
    return (if (n <= lim) max else (max * lim / n).coerceAtLeast(26f)).sp
}

@Composable
fun Pill(t: String, onClick: () -> Unit) {
    Text(t, color = OpC, fontSize = 14.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF1C1C1E)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
fun Keypad(sci: Boolean, land: Boolean, clearLabel: String, onKey: (String) -> Unit) {
    val basic = listOf(
        listOf(clearLabel, "±", "%", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"),
        listOf("(", "0", ",", "=")
    )
    val extra = listOf(
        listOf("sin(", "cos(", "tan(", ")"),
        listOf("asin(", "acos(", "atan(", "^"),
        listOf("ln(", "log(", "√", "!"),
        listOf("π", "e", "^2", "1÷"),
        listOf("(", ")", "^3", "10^")
    )
    val gap = if (land) 6.dp else 12.dp
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (r in 0 until 5) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (sci) extra[r].forEach { k ->
                    Key(label(k), SciC, Color.White, Modifier.weight(1f), land, small = true) { onKey(k) }
                }
                basic[r].forEach { k ->
                    val bg = when {
                        k in listOf("÷", "×", "−", "+", "=") -> OpC
                        r == 0 -> FnC
                        else -> NumC
                    }
                    Key(k, bg, Color.White, Modifier.weight(1f), land, small = sci) { onKey(k) }
                }
            }
        }
    }
}

private fun label(k: String) = when (k) {
    "sin(" -> "sin"; "cos(" -> "cos"; "tan(" -> "tan"; "asin(" -> "sin⁻¹"; "acos(" -> "cos⁻¹"; "atan(" -> "tan⁻¹"
    "ln(" -> "ln"; "log(" -> "log"; "^2" -> "x²"; "^3" -> "x³"; "1÷" -> "1/x"; "10^" -> "10ˣ"; "^" -> "xʸ"; "!" -> "x!"
    else -> k
}

@Composable
fun Key(t: String, bg: Color, fg: Color, modifier: Modifier, land: Boolean, small: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val a by animateFloatAsState(if (pressed) 0.55f else 1f, label = "k")
    val h = if (land) 44.dp else if (small) 64.dp else 80.dp
    Box(
        modifier.height(h).graphicsLayer { alpha = a }.clip(if (land || small) RoundedCornerShape(40.dp) else CircleShape).background(bg)
            .clickable(src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(t, color = fg, fontSize = if (land) 18.sp else if (small) 22.sp else if (t.length > 2) 26.sp else 34.sp,
            fontWeight = if (bg == OpC) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
fun HistoryPage(hist: List<Pair<String, String>>, onPick: (String) -> Unit, onClear: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill("‹ Geri", onBack)
            Spacer(Modifier.weight(1f))
            if (hist.isNotEmpty()) Pill("Temizle", onClear)
        }
        Text("Geçmiş", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
        if (hist.isEmpty()) Text("Henüz işlem yok.", color = Color(0xFF8E8E93))
        LazyColumn {
            items(hist) { (e, r) ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(r) }.padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.End) {
                    Text(e, color = Color(0xFF8E8E93), fontSize = 17.sp, style = tnum)
                    Text("= $r", color = Color.White, fontSize = 26.sp, style = tnum)
                }
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color(0xFF38383A)))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConverterPage(start: Double?, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var rates by remember { mutableStateOf(Fx.cached(context)) }
    LaunchedEffect(Unit) { rates = Fx.refresh(context) }
    // İlk sekme Döviz: kurlar internetten (son alınanlar saklanır)
    val groups = listOf("Döviz" to Fx.units(rates)) + UNIT_GROUPS
    var g by remember { mutableIntStateOf(0) }
    val units = groups[g].second
    var from by remember(g) { mutableIntStateOf(if (g == 0) 1.coerceAtMost(units.size - 1) else if (g == 1) 3 else 0) }
    var to by remember(g) { mutableIntStateOf(if (g == 0) 0 else if (g == 1) 2 else 1.coerceAtMost(units.size - 1)) }
    val fromI = from.coerceIn(0, units.size - 1); val toI = to.coerceIn(0, units.size - 1)
    var text by remember { mutableStateOf(start?.let { fmt(it).replace(".", "") } ?: "1") }
    val v = text.replace(".", "").replace(',', '.').toDoubleOrNull()
    val result = v?.let { units[toI].fromBase(units[fromI].toBase(it)) }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
        Pill("‹ Geri", onBack)
        Text("Çevirici", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
        FlowRow {
            groups.forEachIndexed { i, (n, _) ->
                Text(n, color = if (i == g) Color.Black else Color.White, fontSize = 14.sp,
                    modifier = Modifier.padding(end = 6.dp, bottom = 6.dp).clip(RoundedCornerShape(50)).background(if (i == g) OpC else Color(0xFF1C1C1E))
                        .clickable { g = i }.padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF1C1C1E)).padding(16.dp)) {
            UnitPick(units, fromI) { from = it }
            OutlinedTextField(text, { text = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '-' } }, singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 30.sp), modifier = Modifier.fillMaxWidth(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                Pill("⇅ Yer değiştir") { val t = fromI; from = toI; to = t }
            }
            UnitPick(units, toI) { to = it }
            Text(result?.let { fmt(it) + " " + units[toI].sym } ?: "—", color = OpC, fontSize = 34.sp, fontWeight = FontWeight.Light, style = tnum)
            if (g == 0) Text(if (units.size <= 1) "Kurlar alınamadı, internet bağlantısını kontrol et." else
                "Satış kuru · " + java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("tr")).format(java.util.Date(Fx.stamp(context))),
                color = Color(0xFF8E8E93), fontSize = 12.sp)
        }
    }
}

@Composable
fun UnitPick(units: List<Birim>, sel: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text("${units[sel].name} (${units[sel].sym}) ▾", color = Color(0xFFA5A5A5), fontSize = 16.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = true }.padding(vertical = 8.dp))
        DropdownMenu(open, { open = false }) {
            units.forEachIndexed { i, u -> DropdownMenuItem({ Text("${u.name} (${u.sym})") }, { onPick(i); open = false }) }
        }
    }
}

/** Sonucu ifadeye geri yazmak için düz sayı (bilimsel gösterim yok). */
private fun rawNum(v: Double): String =
    BigDecimal(v).round(MathContext(15)).stripTrailingZeros().toPlainString().replace('.', ',').replace("-", "−")
