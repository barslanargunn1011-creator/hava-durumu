package com.barslan.maclar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

open class MatchWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        drawWidgets(context)
        refreshNow(context)
    }
}

class MatchSmallWidget : MatchWidget()
class MatchSquareWidget : MatchWidget()
class MatchTallWidget : MatchWidget()

private val turkish = Locale("tr", "TR")
private val netRule = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

/** Maç verisini çekip widget'ları güncelleyen iş. Maç sürüyorsa 2 dakikada bir tekrar çalışır. */
class MatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val team = savedTeam(applicationContext) ?: return Result.success()
        val cached = savedMatches(applicationContext)
        val lastFull = applicationContext.getSharedPreferences("app", Context.MODE_PRIVATE).getLong("full", 0)
        // Tam fikstür saatte bir, canlı skor her çalışmada
        val base = if (cached.isEmpty() || System.currentTimeMillis() - lastFull > 3600_000) {
            runCatching { matches(team) }.getOrNull()?.takeIf { it.isNotEmpty() }?.also {
                applicationContext.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putLong("full", System.currentTimeMillis()).apply()
            } ?: cached
        } else cached
        val list = runCatching { refreshLive(team, base) }.getOrDefault(base)
        saveMatches(applicationContext, list)
        drawWidgets(applicationContext)
        val now = System.currentTimeMillis()
        val busy = list.any { it.state == "in" || (it.state == "pre" && it.time in now..(now + 20 * 60_000)) }
        if (busy) WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            "live", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<MatchWorker>().setInitialDelay(2, TimeUnit.MINUTES).setConstraints(netRule).build()
        )
        return Result.success()
    }
}

fun refreshNow(context: Context) {
    val wm = WorkManager.getInstance(context)
    wm.enqueueUniqueWork("now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<MatchWorker>().setConstraints(netRule).build())
    wm.enqueueUniquePeriodicWork(
        "periodic", ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<MatchWorker>(15, TimeUnit.MINUTES).setConstraints(netRule).build()
    )
}

fun forceFull(context: Context) =
    context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putLong("full", 0).apply()

/** Gösterilecek ana maç: canlı > son 12 saatte biten > sıradaki > son oynanan. */
fun pickMain(list: List<Match>): Match? {
    val now = System.currentTimeMillis()
    return list.firstOrNull { it.state == "in" }
        ?: list.lastOrNull { it.state == "post" && now - it.time < 12 * 3600_000 }
        ?: list.firstOrNull { it.state == "pre" && it.time > now - 3 * 3600_000 }
        ?: list.lastOrNull { it.state == "post" }
}

fun whenText(m: Match): String {
    val zone = ZoneId.systemDefault()
    val t = Instant.ofEpochMilli(m.time).atZone(zone)
    val today = LocalDate.now(zone)
    val hour = t.format(DateTimeFormatter.ofPattern("HH:mm"))
    return when (t.toLocalDate()) {
        today -> "Bugün $hour"
        today.plusDays(1) -> "Yarın $hour"
        today.minusDays(1) -> "Dün $hour"
        else -> t.format(DateTimeFormatter.ofPattern(if (t.year == today.year) "d MMMM EEE" else "d MMM yyyy", turkish)) + "  $hour"
    }
}

/** Skor ev sahibi önce yazılır. */
fun scoreText(m: Match) = if (m.home) "${m.myScore} - ${m.oppScore}" else "${m.oppScore} - ${m.myScore}"

fun resultLetter(m: Match): String {
    val a = m.myScore.toIntOrNull() ?: return ""
    val b = m.oppScore.toIntOrNull() ?: return ""
    return when { a > b -> "G"; a < b -> "M"; else -> "B" }
}

private fun now() = System.currentTimeMillis()

suspend fun drawWidgetsAsync(context: Context) = drawWidgetsInternal(context)

fun drawWidgets(context: Context) {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { drawWidgetsInternal(context) } }
}

private suspend fun drawWidgetsInternal(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val team = savedTeam(context)
    val list = savedMatches(context)
    val main = pickMain(list)
    val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val teamLogo = team?.let { logo(context, it.logo) }
    val leagueLogo = main?.let { logo(context, it.leagueLogo) }
    val oppLogo = main?.let { logo(context, it.opponentLogo) }
    for ((type, layout) in listOf(MatchSmallWidget::class.java to R.layout.widget_match_small, MatchSquareWidget::class.java to R.layout.widget_match_square, MatchTallWidget::class.java to R.layout.widget_match_tall)) {
        val ids = manager.getAppWidgetIds(ComponentName(context, type))
        if (ids.isEmpty()) continue
        val v = RemoteViews(context.packageName, layout)
        v.setOnClickPendingIntent(R.id.root, main?.let {
            // Maça dokununca doğrudan maç merkezi açılır
            PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java).putExtra("slug", it.slug).putExtra("event", it.id)
                .setData(android.net.Uri.parse("maclar://mac/${it.id}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } ?: open)
        if (team == null || main == null) {
            v.setTextViewText(R.id.opponent, if (team == null) "Takım seç" else team.short.ifBlank { team.name })
            v.setTextViewText(R.id.time, if (team == null) "Dokun ve takımını seç" else "Maç bilgisi yükleniyor")
            v.setViewVisibility(R.id.side, View.GONE)
            v.setViewVisibility(R.id.live, View.GONE)
            teamLogo?.let { v.setImageViewBitmap(R.id.oppLogo, it) }
            if (layout != R.layout.widget_match_small) v.setViewVisibility(R.id.extra, View.GONE)
            manager.updateAppWidget(ids, v)
            continue
        }
        v.setViewVisibility(R.id.side, View.VISIBLE)
        v.setImageViewResource(R.id.side, if (main.home) R.drawable.ic_home else R.drawable.ic_away)
        v.setTextViewText(R.id.opponent, main.opponent)
        oppLogo?.let { v.setImageViewBitmap(R.id.oppLogo, it) }
        leagueLogo?.let { v.setImageViewBitmap(R.id.leagueLogo, it) }
        when (main.state) {
            "in" -> {
                v.setViewVisibility(R.id.live, View.VISIBLE)
                v.setTextViewText(R.id.live, "● " + main.clock.ifBlank { "Canlı" })
                v.setTextViewText(R.id.time, scoreText(main))
                v.setTextColor(R.id.time, 0xFFFFFFFF.toInt())
            }
            "post" -> {
                v.setViewVisibility(R.id.live, View.VISIBLE)
                v.setTextViewText(R.id.live, "MS  " + resultLetter(main))
                v.setTextViewText(R.id.time, scoreText(main))
                v.setTextColor(R.id.time, 0xFFFFFFFF.toInt())
            }
            else -> {
                v.setViewVisibility(R.id.live, View.GONE)
                v.setTextViewText(R.id.time, whenText(main))
                v.setTextColor(R.id.time, 0xFFD6D6DC.toInt())
            }
        }
        if (layout != R.layout.widget_match_small) {
            teamLogo?.let { v.setImageViewBitmap(R.id.teamLogo, it) }
            v.setTextViewText(R.id.league, main.leagueName)
            // Alt satır: ana maç sıradakiyse son sonuç, değilse sıradaki maç
            val now = System.currentTimeMillis()
            val extra = if (main.state == "pre") list.lastOrNull { it.state == "post" }?.let { "Son: ${it.opponent} ${scoreText(it)} ${resultLetter(it)}" }
            else list.firstOrNull { it.state == "pre" && it.time > now && it.id != main.id }?.let { "Sonraki: ${it.opponent} · ${whenText(it)}" }
            v.setViewVisibility(R.id.extra, if (extra == null) View.GONE else View.VISIBLE)
            v.setTextViewText(R.id.extra, extra.orEmpty())
            val tv = trTv(main.slug, team.name, main.opponent).ifBlank { main.tv }
            v.setViewVisibility(R.id.tv, if (tv.isBlank() || main.state == "post") View.GONE else View.VISIBLE)
            v.setTextViewText(R.id.tv, "📺 $tv")
        }
        if (layout == R.layout.widget_match_tall) {
            // Sonraki 4 maç: ev/deplasman, rakip, tarih
            val rest = list.filter { it.state == "pre" && it.time > now() && it.id != main.id }.take(4)
            listOf(R.id.l0, R.id.l1, R.id.l2, R.id.l3).forEachIndexed { i, id ->
                val m = rest.getOrNull(i)
                v.setViewVisibility(id, if (m == null) View.GONE else View.VISIBLE)
                if (m != null) v.setTextViewText(id, (if (m.home) "🏠 " else "✈️ ") + m.opponent + "  ·  " + whenText(m))
            }
        }
        manager.updateAppWidget(ids, v)
    }
}
