package com.barslan.mesai

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

val Ink = Color(0xFF14202B)
val Muted = Color(0xFF5F6E80)
val Accent = Color(0xFF0B8A7B)
val Blue = Color(0xFF1E78D6)
val Orange = Color(0xFFE07A12)
val Danger = Color(0xFFD93A40)
val Violet = Color(0xFF7A5AE0)
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF0B8A7B), Color(0xFF0B6F9E), Color(0xFF2F62C9)))
val PageBrush = Brush.verticalGradient(listOf(Color(0xFFDDF5F0), Color(0xFFE6EFFC), Color(0xFFF6F8FB)))
fun leaveColor(code: String) = when (code) { "Y" -> Blue; "R" -> Violet; "U" -> Danger; "M" -> Color(0xFF3D8B40); else -> Color(0xFF8A6D1D) }

@Composable
fun Glass(modifier: Modifier = Modifier, pad: Int = 16, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.76f))
        .border(1.dp, Color.White, RoundedCornerShape(24.dp)).padding(pad.dp), content = content)

@Composable
fun Page(title: String, sub: String? = null, onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}, serit: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        if (serit != null) Box(Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) { serit() }
        else Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Round(Icons.Outlined.ArrowBackIosNew, "Geri", onBack); Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = if (onBack == null) 32.sp else 24.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub != null) Text(sub, fontSize = 15.sp, color = Muted)
            }
            trailing()
        }
        content()
        Spacer(Modifier.height(136.dp))
    }
}

@Composable
fun Round(icon: ImageVector, desc: String, onClick: () -> Unit) = Box(
    Modifier.size(50.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)).clickable(onClick = onClick), contentAlignment = Alignment.Center
) { Icon(icon, desc, Modifier.size(28.dp), tint = Ink) }

@Composable
fun Section(t: String) = Text(t, color = Ink, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.padding(start = 24.dp, top = 22.dp, bottom = 8.dp))
@Composable
fun Label(t: String) = Text(t, color = Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
@Composable
fun Hint(t: String, m: Modifier = Modifier) = Text(t, m, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)

@Composable
fun Info(k: String, v: String, color: Color = Ink, bold: Boolean = false, icon: ImageVector? = null, iconColor: Color = Accent) =
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { IconTile(icon, iconColor, 40); Spacer(Modifier.width(12.dp)) }
        Text(k, Modifier.weight(1f), color = if (bold || icon != null) Ink else Muted, fontSize = if (bold) 17.sp else 15.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(v, Modifier.padding(start = 10.dp), color = color, fontSize = if (bold) 20.sp else 16.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold)
    }

@Composable
fun Chip(text: String, selected: Boolean, color: Color = Accent, onClick: () -> Unit) = Box(
    Modifier.padding(end = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(50)).background(if (selected) color else Color.White.copy(alpha = 0.9f))
        .border(1.dp, if (selected) color else Color(0x2214202B), RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp)
) { Text(text, color = if (selected) Color.White else Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(options: List<String>, selected: Int, color: Color = Accent, onPick: (Int) -> Unit) = FlowRow {
    options.forEachIndexed { i, o -> Chip(o, i == selected, color) { onPick(i) } }
}

@Composable
fun BigBtn(text: String, color: Color = Accent, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) = Row(
    modifier.clip(RoundedCornerShape(18.dp)).background(color).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 16.dp),
    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
) {
    if (icon != null) { Icon(icon, null, Modifier.size(24.dp), tint = Color.White); Spacer(Modifier.width(6.dp)) }
    Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
}

@Composable
fun SmallBtn(text: String, color: Color = Accent, onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)
) { Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }

@Composable
fun NumField(label: String, value: Double, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (Double) -> Unit) {
    var t by remember { mutableStateOf(num(value)) }
    OutlinedTextField(t, { t = it; onChange(parseNum(it) ?: 0.0) }, modifier, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(16.dp),
        isError = t.isNotBlank() && parseNum(t) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

fun pickDate(c: Context, v: Long, set: (Long) -> Unit) {
    val d = if (v == 0L) LocalDate.now() else LocalDate.ofEpochDay(v)
    DatePickerDialog(c, { _, y, m, day -> set(LocalDate.of(y, m + 1, day).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
}

@Composable
fun DateRow(label: String, value: Long, onPick: (Long) -> Unit) {
    val c = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable { pickDate(c, value, onPick) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp)
        Text(if (value == 0L) "Seç" else LocalDate.ofEpochDay(value).format(trFmt), color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@Composable
fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp); Switch(on, onChange)
}

@Composable
fun Stepper(text: String, minus: () -> Unit, plus: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Round(Icons.Outlined.Remove, "Azalt", minus)
    Text(text, Modifier.weight(1f), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    Round(Icons.Outlined.Add, "Artır", plus)
}

/** Renkli cam karo üstünde beyaz çizgi ikon. */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: Int = 60) = Box(
    Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.32f).dp))
        .background(Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(color, Color.White, 0.22f), color)))
        .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape((size * 0.32f).dp)), contentAlignment = Alignment.Center
) { Icon(icon, null, Modifier.size((size * 0.6f).dp), tint = Color.White) }

class Tile(val icon: ImageVector, val color: Color, val title: String, val sub: String, val key: String)

@Composable
fun Tiles(items: List<Tile>, open: (String) -> Unit) = Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items.chunked(2).forEach { r ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            r.forEach { t ->
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.76f))
                    .border(1.dp, Color.White, RoundedCornerShape(22.dp)).clickable { open(t.key) }.padding(14.dp)) {
                    IconTile(t.icon, t.color); Spacer(Modifier.height(10.dp))
                    Text(t.title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp); Hint(t.sub)
                }
            }
            if (r.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun Confirm(text: String, action: String, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(onDismissRequest = onNo, text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text(action, color = Danger) } }, dismissButton = { TextButton(onNo) { Text("Vazgeç") } })

private val NAV = listOf("Takvim" to Icons.Outlined.CalendarMonth, "İzin" to Icons.Outlined.BeachAccess, "Rapor" to Icons.Outlined.BarChart,
    "Hesapla" to Icons.Outlined.Calculate, "Ayarlar" to Icons.Outlined.Settings)

/** Alt menü: ekran boyunca, büyük ikon ve altında her zaman adı. */
@Composable
fun PillNav(tab: Int, modifier: Modifier, onTab: (Int) -> Unit) = Row(
    modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 10.dp).fillMaxWidth().shadow(16.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp))
        .background(Color.White.copy(alpha = 0.97f)).padding(6.dp), verticalAlignment = Alignment.CenterVertically
) {
    NAV.forEachIndexed { i, (t, ic) ->
        val sel = i == tab
        Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).then(if (sel) Modifier.background(HeroBrush) else Modifier).clickable { onTab(i) }
            .padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(ic, null, Modifier.size(32.dp), tint = if (sel) Color.White else Ink)
            Text(t, Modifier.padding(top = 2.dp), color = if (sel) Color.White else Ink, fontSize = 13.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        }
    }
}
