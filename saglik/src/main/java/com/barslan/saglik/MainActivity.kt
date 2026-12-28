package com.barslan.saglik

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

private val Pink = Color(0xFFFF2D55)
private val TR = Locale("tr")
private val tnum = TextStyle(fontFeatureSettings = "tnum")

class MainActivity : ComponentActivity(), SensorEventListener {
    private var version by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        HealthRemind.ensure(this)
        val need = buildList {
            if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
        Steps.schedule(this)
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Pink) else lightColorScheme(primary = Pink)) { Screen(dark, version) }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        listen(); version++
    }

    private fun listen() {
        val sm = getSystemService(SensorManager::class.java) ?: return
        val s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        runCatching { sm.registerListener(this, s, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onResume() { super.onResume(); listen(); version++ }
    override fun onPause() { super.onPause(); getSystemService(SensorManager::class.java)?.unregisterListener(this) }

    override fun onSensorChanged(e: SensorEvent) {
        val raw = e.values[0].toLong()
        Thread { Steps.record(this, raw); runOnUiThread { version++ } }.start()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}

@Composable
private fun Screen(dark: Boolean, version: Int) {
    val c = LocalContext.current
    val bg = if (dark) Color.Black else Color(0xFFF2F2F7)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val ink = if (dark) Color.White else Color.Black
    val muted = Color(0xFF8E8E93)
    var settingsVer by remember { mutableIntStateOf(0) }
    val days = remember(version, settingsVer) { Steps.days(c) }
    val goal = remember(settingsVer) { Steps.goal(c) }
    val today = LocalDate.now()
    val steps = days[today] ?: 0
    var showSettings by remember { mutableStateOf(false) }
    val hasSensor = remember { Steps.hasSensor(c) }
    val granted = Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    Column(Modifier.fillMaxSize().background(bg)) {
            IsimSeridi("Sağlık", today.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE", TR)), 0xFFD9143F, 0xFFFF4D72, Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
                SeritDugme({ showSettings = true }) { Canvas(Modifier.size(20.dp)) { val u = size.width / 24f; val k = Stroke(2 * u, cap = StrokeCap.Round)
                    fun yol(x1: Float, x2: Float, y: Float) = drawLine(Color.White, Offset(x1 * u, y * u), Offset(x2 * u, y * u), 2 * u, StrokeCap.Round)
                    yol(4f, 12f, 7f); yol(18f, 20f, 7f); yol(4f, 6f, 17f); yol(12f, 20f, 17f); drawCircle(Color.White, 2.6f * u, Offset(15 * u, 7 * u), style = k); drawCircle(Color.White, 2.6f * u, Offset(9 * u, 17 * u), style = k) } }
            }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 40.dp)) {
        if (!hasSensor || !granted) item {
            Box(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(card).padding(16.dp)) {
                Text(if (!hasSensor) "Bu telefonda adım sayacı sensörü bulunamadı." else "Adımları sayabilmem için \"Fiziksel aktivite\" iznini ver.",
                    color = ink)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                    val frac = steps.toFloat() / goal
                    Canvas(Modifier.fillMaxSize()) {
                        val sw = 22.dp.toPx(); val tl = Offset(sw / 2, sw / 2); val sz = Size(size.width - sw, size.height - sw)
                        drawArc(Pink.copy(alpha = 0.2f), 0f, 360f, false, tl, sz, style = Stroke(sw))
                        drawArc(Pink, -90f, 360f * frac.coerceIn(0f, 1f), false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                        if (frac > 1f) drawArc(Color(0xFFFF9F0A), -90f, 360f * (frac - 1f).coerceIn(0f, 1f), false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(String.format(TR, "%,d", steps), color = ink, fontSize = 44.sp, fontWeight = FontWeight.Bold, style = tnum)
                        Text("/ ${String.format(TR, "%,d", goal)} adım", color = muted, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat(String.format(TR, "%.2f", Steps.km(c, steps)), "km", ink, muted)
                    Stat("${Steps.kcal(c, steps).toInt()}", "kcal", ink, muted)
                    Stat("${(steps / 100)}", "dk yürüyüş", ink, muted)
                }
                if (steps >= goal) Text("🎉 Günlük hedefe ulaştın!", color = Pink, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            }
        }
        item { Head("Su", muted) }
        item {
            // Hatırlatma ayarları: su (2 saatte bir) ve pazar akşamı haftalık özet
            var wOn by remember { mutableStateOf(HealthRemind.waterOn(c)) }
            var weekOn by remember { mutableStateOf(HealthRemind.weeklyOn(c)) }
            var askOn by remember { mutableStateOf(HealthRemind.askOn(c)) }
            val notifOk = remember(version) { NotificationManagerCompat.from(c).areNotificationsEnabled() }
            Column {
            if (!notifOk) Text(
                "Bildirimler kapalı, hatırlatmalar gelmez. Açmak için dokun.", color = Pink, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(card)
                    .clickable {
                        runCatching {
                            c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
                        }
                    }.padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Text(
                if (askOn) "Her akşam 21:00'de \"Su içtin mi?\" diye sor: açık" else "Her akşam 21:00'de \"Su içtin mi?\" diye sor: kapalı",
                color = muted, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(card)
                    .clickable { askOn = !askOn; HealthRemind.setAskOn(c, askOn) }.padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (wOn) "Su hatırlatması: açık" else "Su hatırlatması: kapalı", color = muted, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(card)
                        .clickable { wOn = !wOn; HealthRemind.setWaterOn(c, wOn) }.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                Text(
                    if (weekOn) "Haftalık özet: açık" else "Haftalık özet: kapalı", color = muted, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(card)
                        .clickable { weekOn = !weekOn; HealthRemind.setWeeklyOn(c, weekOn) }.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            }
        }
        item {
            var cups by remember(version) { mutableIntStateOf(Water.today(c)) }
            var wgoal by remember { mutableIntStateOf(Water.goal(c)) }
            val wdays = remember(cups) { Water.days(c) }
            val Blue = Color(0xFF0A84FF)
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(card).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$cups / $wgoal bardak", color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(String.format(TR, "%.2f L · hedef %.1f L", cups * 0.25, wgoal * 0.25), color = muted, fontSize = 13.sp)
                    }
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(Blue.copy(alpha = 0.15f)).clickable { Water.add(c, -1); cups = Water.today(c) },
                        contentAlignment = Alignment.Center) { Text("−", color = Blue, fontSize = 24.sp) }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(Blue).clickable { Water.add(c, 1); cups = Water.today(c) },
                        contentAlignment = Alignment.Center) { Text("+", color = Color.White, fontSize = 24.sp) }
                }
                // Bardak sırası
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(wgoal.coerceAtMost(12)) { i ->
                        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(if (i < cups) Blue else Blue.copy(alpha = 0.15f)))
                    }
                }
                val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                    week.forEach { d ->
                        val v = wdays[d] ?: 0
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$v", color = if (v >= wgoal) Blue else muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(d.dayOfWeek.getDisplayName(JTextStyle.SHORT, TR).take(3), color = if (d == today) Blue else muted, fontSize = 11.sp)
                        }
                    }
                }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Günlük hedef", color = muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("−", color = Blue, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { Water.setGoal(c, wgoal - 1); wgoal = Water.goal(c) }.padding(horizontal = 12.dp))
                    Text("$wgoal", color = ink, fontSize = 15.sp)
                    Text("+", color = Blue, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { Water.setGoal(c, wgoal + 1); wgoal = Water.goal(c) }.padding(horizontal = 12.dp))
                }
            }
        }
        item { Head("Son 7 gün", muted) }
        item {
            val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
            val vals = week.map { days[it] ?: 0 }
            val max = (vals.maxOrNull() ?: 0).coerceAtLeast(goal).toFloat()
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(card).padding(16.dp)) {
                Text("Ortalama ${String.format(TR, "%,d", vals.sum() / 7)} adım · hedefe ulaşılan gün ${vals.count { it >= goal }}",
                    color = muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    week.forEachIndexed { i, d ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            val f = vals[i] / max
                            Canvas(Modifier.width(22.dp).height(120.dp)) {
                                val h = size.height * f.coerceIn(0.02f, 1f)
                                drawRoundRect(if (vals[i] >= goal) Pink else Pink.copy(alpha = 0.45f), Offset(0f, size.height - h), Size(size.width, h), CornerRadius(8f, 8f))
                                val gy = size.height * (1 - goal / max)
                                drawLine(muted.copy(alpha = 0.6f), Offset(-6f, gy), Offset(size.width + 6f, gy), 2f)
                            }
                            Text(d.dayOfWeek.getDisplayName(JTextStyle.SHORT, TR).take(3), color = if (d == today) Pink else muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        item { Head("Aylar", muted) }
        item {
            val months = (0..5).map { YearMonth.now().minusMonths(it.toLong()) }
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(card)) {
                months.forEach { ym ->
                    val list = days.filterKeys { YearMonth.from(it) == ym }.values
                    if (list.isEmpty() && ym != YearMonth.now()) return@forEach
                    val total = list.sum()
                    Row(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(ym.month.getDisplayName(JTextStyle.FULL, TR).replaceFirstChar { it.uppercase() } + " ${ym.year}", color = ink, modifier = Modifier.weight(1f))
                        Text(String.format(TR, "%,d adım · ort. %,d", total, if (list.isEmpty()) 0 else total / list.size), color = muted, fontSize = 14.sp, style = tnum)
                    }
                }
            }
        }
        item {
            val best = days.maxByOrNull { it.value }
            if (best != null && best.value > 0) Text("En iyi gün: ${best.key.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", TR))} · ${String.format(TR, "%,d", best.value)} adım",
                color = muted, fontSize = 13.sp, modifier = Modifier.padding(20.dp))
            Text("Adımlar telefonun kendi sayacından okunur; internet ve hesap gerekmez. Xiaomi'de doğru sayım için uygulamaya pil kısıtlaması koyma.",
                color = muted, fontSize = 12.sp, textAlign = TextAlign.Start, modifier = Modifier.padding(horizontal = 20.dp))
        }
    } }
    if (showSettings) SettingsDialog { showSettings = false; settingsVer++ }
}

@Composable
private fun Stat(v: String, label: String, ink: Color, muted: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, style = tnum)
        Text(label, color = muted, fontSize = 12.sp)
    }
}

@Composable
private fun Head(t: String, muted: Color) =
    Text(t.uppercase(TR), color = muted, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 6.dp))

@Composable
private fun SettingsDialog(onDone: () -> Unit) {
    val c = LocalContext.current
    var goal by remember { mutableStateOf(Steps.goal(c).toString()) }
    var height by remember { mutableStateOf(Steps.height(c).toString()) }
    var weight by remember { mutableStateOf(Steps.weight(c).toString()) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Ayarlar") },
        text = {
            Column {
                OutlinedTextField(goal, { goal = it.filter(Char::isDigit).take(6) }, label = { Text("Günlük adım hedefi") }, singleLine = true)
                OutlinedTextField(height, { height = it.filter(Char::isDigit).take(3) }, label = { Text("Boy (cm)") }, singleLine = true)
                OutlinedTextField(weight, { weight = it.filter(Char::isDigit).take(3) }, label = { Text("Kilo (kg)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton({
                goal.toIntOrNull()?.takeIf { it in 500..100000 }?.let { Steps.setGoal(c, it) }
                height.toIntOrNull()?.takeIf { it in 100..230 }?.let { Steps.setHeight(c, it) }
                weight.toIntOrNull()?.takeIf { it in 25..300 }?.let { Steps.setWeight(c, it) }
                onDone()
            }) { Text("Kaydet") }
        }
    )
}
