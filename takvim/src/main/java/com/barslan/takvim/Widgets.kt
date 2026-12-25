package com.barslan.takvim

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try { refreshWidgets(c.applicationContext); Ticker.scheduleTick(c.applicationContext); SyncJob.schedule(c.applicationContext) }
            finally { pending.finish() }
        }.start()
    }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) = onUpdate(c, m, intArrayOf(id))
}

class TodayWidget : BaseWidget()
class TodayMiniWidget : BaseWidget()
class MatchMiniWidget : BaseWidget()
class MonthWidget : BaseWidget()
class UpNextWidget : BaseWidget()
class LargeWidget : BaseWidget()
class MatchWidget : BaseWidget()
class AnalogWidget : BaseWidget()
class DigitalWidget : BaseWidget()
class WorldWidget : BaseWidget()

private fun ids(c: Context, cls: Class<*>) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, cls))

private fun openApp(c: Context, what: String): PendingIntent = PendingIntent.getActivity(
    c, what.hashCode(),
    Intent(c, MainActivity::class.java).putExtra("open", what).setData(Uri.parse("takvim://$what"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
)

private fun openClock(c: Context): PendingIntent {
    val i = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return PendingIntent.getActivity(c, 77, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

private fun rid(c: Context, name: String) = c.resources.getIdentifier(name, "id", c.packageName)

private val dayFmt = DateTimeFormatter.ofPattern("d MMM EEE", TR)

fun refreshWidgets(c: Context) {
    val m = AppWidgetManager.getInstance(c)
    val today = LocalDate.now()
    val logo = Fixtures.logo(c, 96)

    ids(c, TodayMiniWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_mini_today)
        val up = Agenda.upcoming(c, LocalDateTime.now(), days = 2, limit = 1).firstOrNull()
        v.setTextViewText(R.id.m_label, today.format(dayFmt) + (up?.let { (d, x) ->
            (if (d == today) "" else " · Yarın") + (x.start?.let { s -> " · %02d:%02d".format(s.hour, s.minute) } ?: "")
        } ?: ""))
        v.setTextViewText(R.id.m_main, up?.second?.title ?: "Etkinlik yok")
        v.setOnClickPendingIntent(R.id.m_root, openApp(c, "day/$today"))
        m.updateAppWidget(list, v)
    }
    ids(c, MatchMiniWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val open = openApp(c, "matches")
        for (id in list) {
            val v = RemoteViews(c.packageName, R.layout.w_mini_match)
            v.setTextViewText(R.id.m_label, "Beşiktaş")
            v.setTextViewText(R.id.m_main, "Fikstür bekleniyor")
            v.setEmptyView(R.id.stack, R.id.m_bos)
            v.setOnClickPendingIntent(R.id.m_bos, open)
            Kaydir.bagla(c, v, id, MacKartlari::class.java, open, altBosluk = 0) // altında ad yok, kart bütün yüksekliği kullanır
            m.updateAppWidget(id, v)
        }
        Kaydir.yenile(c, list)
    }
    ids(c, TodayWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_today)
        header(c, v, today, logo)
        upcomingRows(c, v, 2, logo)
        v.setOnClickPendingIntent(R.id.root, openApp(c, "day/$today"))
        m.updateAppWidget(list, v)
    }
    ids(c, MonthWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_month)
        v.setTextViewText(R.id.mtitle, monthName(today.monthValue).uppercase(TR))
        monthGrid(c, v, "m", today, logo, tall = false)
        v.setOnClickPendingIntent(R.id.root, openApp(c, "month"))
        m.updateAppWidget(list, v)
    }
    ids(c, UpNextWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_upnext)
        header(c, v, today, logo)
        upcomingRows(c, v, 3, logo)
        v.setTextViewText(R.id.mtitle, monthName(today.monthValue).uppercase(TR))
        monthGrid(c, v, "m", today, logo, tall = false)
        v.setOnClickPendingIntent(R.id.root, openApp(c, "day/$today"))
        m.updateAppWidget(list, v)
    }
    ids(c, LargeWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_large)
        v.setTextViewText(R.id.mtitle, "${monthName(today.monthValue)} ${today.year}")
        val nm = Agenda.nextMatch(c)
        v.setTextViewText(R.id.next, if (Store.showMatches(c) && nm != null) "Sıradaki maç: ${nm.date.format(dayFmt)}" else "")
        monthGrid(c, v, "m", today, logo, tall = true)
        upcomingRows(c, v, 2, logo)
        v.setOnClickPendingIntent(R.id.root, openApp(c, "month"))
        m.updateAppWidget(list, v)
    }
    ids(c, MatchWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_match)
        v.setImageViewResource(R.id.logo, R.drawable.bjk_logo_koyu) // bu kart hep siyah
        val nm = Agenda.nextMatch(c)
        if (nm == null) {
            v.setTextViewText(R.id.comp, "BEŞİKTAŞ")
            v.setTextViewText(R.id.vs, "Sıradaki maç")
            v.setTextViewText(R.id.opp, "Fikstür bekleniyor")
            v.setTextViewText(R.id.whenText, "Uygulamayı açınca güncellenir")
            v.setTextViewText(R.id.count, "")
        } else {
            v.setTextViewText(R.id.comp, nm.competition.uppercase(TR))
            v.setTextViewText(R.id.vs, if (nm.bjkHome) "Beşiktaş – (iç saha)" else "(deplasman) – Beşiktaş")
            v.setTextViewText(R.id.opp, pretty(nm.opponent))
            v.setTextViewText(R.id.whenText, nm.whenText)
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, nm.date)
            v.setTextViewText(R.id.count, when {
                days <= 0L -> "BUGÜN ⚽"
                days == 1L -> "YARIN"
                else -> "$days GÜN"
            })
        }
        v.setOnClickPendingIntent(R.id.root, openApp(c, "matches"))
        m.updateAppWidget(list, v)
    }
    ids(c, AnalogWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_analog)
        v.setOnClickPendingIntent(R.id.root, openClock(c))
        m.updateAppWidget(list, v)
    }
    ids(c, DigitalWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_digital)
        val nm = if (Store.showMatches(c)) Agenda.matchOn(c, today) else null
        if (nm != null) {
            v.setViewVisibility(R.id.logo, View.VISIBLE)
            v.setImageViewBitmap(R.id.logo, logo)
            v.setTextViewText(R.id.next, "Maç günü · ${nm.label} ${nm.timeText}")
        } else {
            v.setViewVisibility(R.id.logo, View.GONE)
            val up = Agenda.upcoming(c, LocalDateTime.now(), days = 2, limit = 1).firstOrNull()
            v.setTextViewText(R.id.next, up?.let { (d, x) ->
                (if (d == today) "" else "Yarın · ") + x.title + (x.start?.let { s -> " · %02d:%02d".format(s.hour, s.minute) } ?: "")
            } ?: "Bugün başka etkinlik yok")
        }
        v.setOnClickPendingIntent(R.id.root, openApp(c, "day/$today"))
        v.setOnClickPendingIntent(R.id.time, openClock(c))
        m.updateAppWidget(list, v)
    }
    ids(c, WorldWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_world)
        val here = ZonedDateTime.now()
        listOf("Europe/Istanbul", "Europe/London", "America/New_York", "Asia/Tokyo").forEachIndexed { i, tz ->
            val there = here.withZoneSameInstant(ZoneId.of(tz))
            val diff = (there.offset.totalSeconds - here.offset.totalSeconds) / 3600
            val dayWord = when (there.toLocalDate().compareTo(here.toLocalDate())) { 0 -> "Bugün"; in 1..Int.MAX_VALUE -> "Yarın"; else -> "Dün" }
            v.setTextViewText(rid(c, "wo$i"), if (diff == 0) dayWord else "$dayWord, ${if (diff > 0) "+" else ""}$diff sa")
            if (Build.VERSION.SDK_INT >= 31) {
                val night = there.hour < 6 || there.hour >= 18
                runCatching {
                    v.setIcon(rid(c, "wc$i"), "setDial", Icon.createWithResource(c, if (night) R.drawable.clock_dial_dark else R.drawable.clock_dial_day))
                    v.setIcon(rid(c, "wc$i"), "setHourHand", Icon.createWithResource(c, if (night) R.drawable.clock_hour_w else R.drawable.clock_hour))
                    v.setIcon(rid(c, "wc$i"), "setMinuteHand", Icon.createWithResource(c, if (night) R.drawable.clock_minute_w else R.drawable.clock_minute))
                }
            }
        }
        v.setOnClickPendingIntent(R.id.root, openClock(c))
        m.updateAppWidget(list, v)
    }
}

/** Gün adı + büyük tarih + maç günü rozeti. */
private fun header(c: Context, v: RemoteViews, today: LocalDate, logo: Bitmap) {
    v.setTextViewText(R.id.dayname, dayName(today.dayOfWeek).uppercase(TR))
    v.setTextViewText(R.id.daynum, today.dayOfMonth.toString())
    val match = Agenda.matchOn(c, today)
    if (match != null) {
        v.setViewVisibility(R.id.logo, View.VISIBLE)
        v.setImageViewBitmap(R.id.logo, logo)
        v.setViewVisibility(R.id.matchday, View.VISIBLE)
    } else {
        v.setViewVisibility(R.id.logo, View.GONE)
        v.setViewVisibility(R.id.matchday, View.GONE)
    }
}

/** Sıradaki etkinlik satırları (renk çubuğu + başlık + saat). */
private fun upcomingRows(c: Context, v: RemoteViews, count: Int, logo: Bitmap) {
    val now = LocalDateTime.now()
    val list = Agenda.upcoming(c, now, days = 7, limit = count)
    for (i in 0 until count) {
        val row = rid(c, "u$i")
        val item = list.getOrNull(i)
        if (item == null) { v.setViewVisibility(row, View.GONE); continue }
        val (d, x) = item
        v.setViewVisibility(row, View.VISIBLE)
        v.setInt(rid(c, "ub$i"), "setColorFilter", if (x.match != null) Color.parseColor("#8E8E93") else x.color.toInt())
        v.setTextViewText(rid(c, "ut$i"), x.title)
        val whenText = when {
            d == now.toLocalDate() -> x.subtitle.ifBlank { "Bugün" }
            d == now.toLocalDate().plusDays(1) -> "Yarın · ${x.subtitle}"
            else -> "${d.format(dayFmt)} · ${x.subtitle}"
        }
        v.setTextViewText(rid(c, "us$i"), whenText)
        val lid = rid(c, "ul$i")
        if (x.match != null) { v.setViewVisibility(lid, View.VISIBLE); v.setImageViewBitmap(lid, logo) }
        else v.setViewVisibility(lid, View.GONE)
    }
    val empty = rid(c, "empty")
    if (empty != 0) {
        v.setViewVisibility(empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
        v.setTextViewText(empty, "Yaklaşan etkinlik yok")
    }
}

/** 6×7 ay ızgarası: bugün kırmızı daire, maç günlerinde BJK logosu, etkinliklerde nokta. */
private fun monthGrid(c: Context, v: RemoteViews, p: String, today: LocalDate, logo: Bitmap, tall: Boolean) {
    val start = gridStart(today)
    val weeks = weeksIn(today)
    val ink = c.getColor(R.color.w_ink)
    val muted = c.getColor(R.color.w_muted)
    val small = Bitmap.createScaledBitmap(logo, 48, 48 * logo.height / logo.width.coerceAtLeast(1), true)
    for (r in 0 until 6) v.setViewVisibility(rid(c, "${p}r$r"), if (r < weeks) View.VISIBLE else View.GONE)
    for (i in 0 until 42) {
        val d = start.plusDays(i.toLong())
        val t = rid(c, "${p}t$i"); val l = rid(c, "${p}l$i"); val dot = rid(c, "${p}d$i")
        val inMonth = d.month == today.month
        val match = inMonth && Agenda.matchOn(c, d) != null
        v.setTextViewText(t, if (inMonth) d.dayOfMonth.toString() else "")
        val isToday = d == today
        v.setTextColor(t, when { isToday -> Color.WHITE; d.dayOfWeek.value >= 6 -> muted; else -> ink })
        v.setInt(t, "setBackgroundResource", if (isToday) R.drawable.today_circle else 0)
        if (match) {
            v.setViewVisibility(l, View.VISIBLE)
            v.setImageViewBitmap(l, small)
            // Küçük ızgarada logo tarihin yerini alır (bugün değilse)
            if (!tall && !isToday) v.setViewVisibility(t, View.INVISIBLE) else v.setViewVisibility(t, View.VISIBLE)
        } else {
            v.setViewVisibility(l, View.GONE)
            v.setViewVisibility(t, View.VISIBLE)
        }
        if (dot != 0) v.setViewVisibility(dot, if (inMonth && !match && Agenda.hasAnything(c, d)) View.VISIBLE else View.GONE)
        if (inMonth) v.setOnClickPendingIntent(rid(c, "${p}c$i"), openApp(c, "day/$d"))
    }
}

/** Adı [width] dp'ye sığdırır: tek satıra rahat sığmıyorsa kelime arasından ikiye böler. Dönen: metin ve punto (dp). */
private fun fitName(name: String, width: Float): Pair<String, Float> {
    val p = android.graphics.Paint().apply { typeface = android.graphics.Typeface.DEFAULT_BOLD; textSize = 100f }
    fun fits(s: String, max: Float) = (width * 0.96f / (p.measureText(s) / 100f)).coerceIn(8f, max)
    val one = fits(name, 14f)
    val words = name.split(" ")
    if (one >= 11f || words.size < 2) return name to one
    val two = (1 until words.size).map { words.take(it).joinToString(" ") + "\n" + words.drop(it).joinToString(" ") }
        .map { t -> t to t.split("\n").minOf { fits(it, 11.5f) } }.maxByOrNull { it.second }!!
    return if (two.second > one) two else name to one
}


/** Sıradaki maç widget'ının kartları: kaydırdıkça bir sonraki maç. */
/** Turnuvanın resmî adı, iki satır: üstte sponsor/kurum, altta ad (2026-27 sezonu). */
private fun tamAd(n: String) = when (n) {
    "Türkiye Kupası" -> "Ziraat\nTürkiye Kupası"
    "Süper Lig" -> "Trendyol\nSüper Lig"
    "Avrupa Ligi", "Şampiyonlar Ligi", "Konferans Ligi" -> "UEFA\n$n"
    else -> n
}

class MacKartlari : android.widget.RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : KaydirFactory(applicationContext) {
        private val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        private var maclar = emptyList<Match>()
        override fun yukle(): Int { maclar = Agenda.nextMatches(c, 6); return maclar.size }
        override fun kart(i: Int): RemoteViews {
            val x = maclar[i]
            val day = when {
                x.range.isNotEmpty() -> x.range
                x.date == LocalDate.now() -> "Bugün"
                x.date == LocalDate.now().plusDays(1) -> "Yarın"
                else -> x.date.format(dayFmt)
            }
            return RemoteViews(c.packageName, R.layout.w_kart_mac).apply {
                setTextViewText(R.id.k_label, day + if (x.timeKnown) " ${x.timeText}" else "")
                setTextViewText(R.id.k_comp, tamAd(x.competition))
                // 54 dp: ev/uçak ikonu, noktalar ve boşluklar
                val w = AppWidgetManager.getInstance(c).getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 138
                val (name, size) = fitName(pretty(x.opponent), (w - 54f).coerceAtLeast(40f))
                setTextViewText(R.id.k_main, name)
                setTextViewTextSize(R.id.k_main, android.util.TypedValue.COMPLEX_UNIT_DIP, size)
                setImageViewResource(R.id.k_yer, if (x.bjkHome) R.drawable.ic_ev else R.drawable.ic_deplasman)
                setContentDescription(R.id.k_yer, if (x.bjkHome) "İç saha" else "Deplasman")
                setImageViewBitmap(R.id.dots, Kaydir.noktalar(c, maclar.size, i, Color.WHITE))
                setOnClickFillInIntent(R.id.k_root, Intent())
            }
        }
    }
}
