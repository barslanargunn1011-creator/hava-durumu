package com.barslan.baslatici

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date

/** Başlatıcının kendi HyperOS tarzı widget'ları (negatif kimlikle saklanır). */
data class Builtin(val id: Int, val name: String, val cx: Int, val cy: Int)

val BUILTINS = listOf(
    Builtin(-1, "Saat ve hava", 4, 1),
    Builtin(-2, "Hava durumu", 2, 1),
    Builtin(-7, "Hava durumu (büyük)", 4, 2),
    Builtin(-8, "Canlı skor", 2, 1),
    Builtin(-4, "Canlı skor (geniş)", 4, 1),
    Builtin(-3, "Pil", 1, 1),
    Builtin(-6, "Takvim", 2, 2),
    Builtin(-5, "Müzik", 4, 1)
)

fun openWeatherApp(ctx: Context) {
    if (!Apps.openPackage(ctx, "com.barslan.havadurumu")) Apps.openPackage(ctx, "com.miui.weather2")
}

fun openScoreApp(ctx: Context) {
    if (!Apps.openPackage(ctx, "com.barslan.maclar")) Apps.openPackage(ctx, "com.mobilefootie.wc2010")
}

fun openClock(ctx: Context) = runCatching {
    ctx.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun BuiltinWidget(id: Int, modifier: Modifier) {
    val ctx = LocalContext.current
    val now by rememberNow()
    val weather by Bus.weather.collectAsState()
    val live by Bus.live.collectAsState()
    val bat by Bus.battery.collectAsState()
    val media by Bus.media.collectAsState()
    when (id) {
        -1 -> ClockWeather(now, weather, modifier)
        -2 -> WeatherGlass(weather, modifier.noRippleClick { openWeatherApp(ctx) })
        -7 -> WeatherWide(weather, now, modifier.noRippleClick { openWeatherApp(ctx) })
        -3 -> BatteryIcon(bat, modifier)
        -6 -> CalendarWidget(now, modifier)
        -4, -8 -> {
            val l = live
            if (l != null && id == -8) {
                ScoreSmall(l, Prefs(ctx), modifier.noRippleClick { openScoreApp(ctx) })
            } else if (l != null) {
                LiveCard(l, modifier, compact = true) { openScoreApp(ctx) }
            } else {
                Column(
                    modifier.clip(WidgetShape).background(Color(0xE617191F)).noRippleClick {
                        if (Prefs(ctx).teamId.isBlank()) {
                            ctx.startActivity(Intent(ctx, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } else openScoreApp(ctx)
                    }.padding(14.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    val p = Prefs(ctx)
                    Text("Canlı skor", color = Color(0xFF9A9CA3), fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (p.teamId.isBlank()) "Takımını seç" else p.teamName,
                        color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
                    )
                    Text(
                        if (p.teamId.isBlank()) "Ayarlar › Canlı skor" else "Bugün maç yok",
                        color = Color(0xFF9A9CA3), fontSize = 12.sp
                    )
                }
            }
        }
        -5 -> {
            val m = media
            if (m != null) MediaCard(m, modifier, dark = false) else {
                Row(
                    modifier.clip(WidgetShape).background(Color.White.copy(alpha = 0.9f)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFFF5E7E), Color(0xFFFF9A5A)))))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Müzik", color = Color(0xFF1C1C1E), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (Bus.listenerOn.collectAsState().value) "Şu an çalan yok" else "Bildirim erişimi gerekli",
                            color = Color(0xFF8A8A8E), fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockWeather(now: Long, w: WeatherNow?, modifier: Modifier) {
    val ctx = LocalContext.current
    val shadow = TextStyle(shadow = SoftShadow, color = Color.White)
    Row(modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).noRippleClick { openClock(ctx) }) {
            Text(hm(now), style = shadow.copy(fontSize = 54.sp, fontWeight = FontWeight.Light, lineHeight = 58.sp))
            Text(dateLong(now), style = shadow.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium))
        }
        if (w != null) {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.noRippleClick { openWeatherApp(ctx) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherGlyph(w.code, w.day, 34.dp)
                    Spacer(Modifier.width(4.dp))
                    Text("${w.temp}°", style = shadow.copy(fontSize = 34.sp, fontWeight = FontWeight.Light))
                }
                Text(w.city.substringBefore(" ·"), style = shadow.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium))
                Text(weatherText(w.code), style = shadow.copy(fontSize = 12.sp))
            }
        }
    }
}

@Composable
private fun WeatherSmall(w: WeatherNow?, modifier: Modifier) {
    val cols = weatherColors(w?.code ?: 0, w?.day ?: true)
    Column(modifier.clip(WidgetShape).background(Brush.verticalGradient(cols)).padding(14.dp)) {
        Text(w?.city?.substringBefore(" ·") ?: "Hava", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (w != null) "${w.temp}°" else "--°", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Light, lineHeight = 48.sp)
        Spacer(Modifier.weight(1f))
        if (w != null) {
            WeatherGlyph(w.code, w.day, 24.dp)
            Text(weatherText(w.code), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("En yüksek ${w.max}° En düşük ${w.min}°", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun WeatherWide(w: WeatherNow?, now: Long, modifier: Modifier) {
    val cols = weatherColors(w?.code ?: 0, w?.day ?: true)
    Row(modifier.clip(WidgetShape).background(Brush.linearGradient(cols)).padding(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(w?.city?.substringBefore(" ·") ?: "Hava", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(if (w != null) "${w.temp}°" else "--°", color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Light, lineHeight = 58.sp)
            Spacer(Modifier.weight(1f))
            Text(dateLong(now), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
        }
        if (w != null) {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxHeight()) {
                WeatherGlyph(w.code, w.day, 56.dp)
                Spacer(Modifier.weight(1f))
                Text(weatherText(w.code), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("↑${w.max}°  ↓${w.min}°", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun BatteryWidget(b: Battery, modifier: Modifier) {
    Column(
        modifier.clip(WidgetShape).background(Color.White.copy(alpha = 0.92f)).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (b.charging) "Şarj oluyor" else "Pil", color = Color(0xFF1C1C1E), fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start)
        )
        Spacer(Modifier.weight(1f))
        Box(contentAlignment = Alignment.Center) {
            BatteryRing(b.level, false, 84.dp, 9.dp, Color(0x1A000000))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (b.charging) Glyph("bolt", 14.dp, Color(0xFF34C759))
                Text("%${b.level}", color = Color(0xFF1C1C1E), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun CalendarWidget(now: Long, modifier: Modifier) {
    val d = Date(now)
    Column(modifier.clip(WidgetShape).background(Color.White.copy(alpha = 0.94f)).padding(14.dp)) {
        Text(SimpleDateFormat("EEEE", TR).format(d), color = Color(0xFFFF3B30), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(SimpleDateFormat("d", TR).format(d), color = Color(0xFF1C1C1E), fontSize = 52.sp, fontWeight = FontWeight.Light, lineHeight = 56.sp)
        Spacer(Modifier.weight(1f))
        Text(SimpleDateFormat("MMMM yyyy", TR).format(d), color = Color(0xFF8A8A8E), fontSize = 12.sp)
        val alarm = nextAlarm(LocalContext.current)
        if (alarm != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph("alarm", 12.dp, Color(0xFFFF9500))
                Spacer(Modifier.width(4.dp))
                Text(hm(alarm), color = Color(0xFFFF9500), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color.Transparent))
        }
    }
}


@Composable
private fun WeatherGlass(w: WeatherNow?, modifier: Modifier) {
    Column(
        modifier.clip(WidgetShape).background(Color(0x40000000)).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (w != null) WeatherGlyph(w.code, w.day, 34.dp)
            Spacer(Modifier.width(6.dp))
            Text(if (w != null) "${w.temp}°" else "--°", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            w?.city?.substringBefore(" ·") ?: "Hava durumu", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ScoreSmall(l: Live, p: Prefs, modifier: Modifier) {
    val myHome = l.home.equals(p.teamName, true) || p.teamName.contains(l.home, true) || l.home.contains(p.teamName, true)
    val myLogo = if (myHome) l.homeLogo else l.awayLogo
    val opp = if (myHome) l.away else l.home
    Column(modifier.clip(WidgetShape).background(Color(0xF2141414)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NetImage(myLogo, Modifier.size(30.dp))
            Spacer(Modifier.weight(1f))
            if (l.state == "in") {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF2DD36F)))
                Spacer(Modifier.width(4.dp))
                Text(l.clock, color = Color(0xFF2DD36F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Glyph("ball", 18.dp, Color(0xFF141414))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            (if (myHome) "Ev · " else "Deplasman · ") + opp, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(
            when (l.state) {
                "pre" -> (if (isToday(l.time)) "Bugün" else dateShort(l.time)) + "  " + l.clock
                else -> "${l.homeScore} - ${l.awayScore}" + if (l.state == "post") "  · MS" else ""
            },
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
        )
    }
}

@Composable
private fun BatteryIcon(b: Battery, modifier: Modifier) {
    Box(modifier.clip(SquircleShape).background(Color.White), contentAlignment = Alignment.Center) {
        BatteryRing(b.level, b.charging, 40.dp, 5.dp, Color(0x1A000000))
        if (!b.charging) Text("${b.level}", color = Color(0xFF1C1C1E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
