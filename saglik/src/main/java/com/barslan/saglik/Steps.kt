package com.barslan.saglik

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

/**
 * Adım sayacı: telefonun donanım sayacını (açılıştan beri toplam) okur,
 * farkları güne yazar. Yeniden başlatmada sayaç sıfırlanır; bu da hesaba katılır.
 */
object Steps {
    private fun p(c: Context) = c.getSharedPreferences("saglik", Context.MODE_PRIVATE)

    fun hasSensor(c: Context) = c.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    /** Gün -> adım */
    @Synchronized
    fun days(c: Context): Map<LocalDate, Int> = runCatching {
        val o = JSONObject(p(c).getString("days", "{}") ?: "{}")
        o.keys().asSequence().associate { LocalDate.parse(it) to o.getInt(it) }
    }.getOrDefault(emptyMap())

    fun today(c: Context): Int = days(c)[LocalDate.now()] ?: 0

    /** Yeni ham sayaç değerini işler. */
    @Synchronized
    fun record(c: Context, raw: Long) {
        val sp = p(c)
        val last = sp.getLong("lastRaw", -1)
        val d = days(c).toMutableMap()
        val today = LocalDate.now()
        if (last >= 0) {
            val delta = if (raw >= last) raw - last else raw   // yeniden başlatıldıysa sayaç sıfırdan başlar
            if (delta in 1..60000) d[today] = (d[today] ?: 0) + delta.toInt()
        }
        // 400 günden eskileri at
        val cut = today.minusDays(400)
        val o = JSONObject(); d.filterKeys { it.isAfter(cut) }.forEach { (k, v) -> o.put(k.toString(), v) }
        sp.edit().putLong("lastRaw", raw).putString("days", o.toString()).commit()
        refreshWidget(c)
    }

    /** Kapanmadan önce: sonraki açılışta sayaç sıfırdan başlayacak. */
    fun markShutdown(c: Context) = p(c).edit().putLong("lastRaw", 0).commit()

    /** Sensörü kısa süre dinleyip son değeri kaydeder. */
    fun sample(c: Context, done: () -> Unit = {}) {
        val sm = c.getSystemService(SensorManager::class.java)
        val s = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sm == null || s == null) { done(); return }
        val h = Handler(Looper.getMainLooper())
        var finished = false
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (finished) return
                finished = true
                sm.unregisterListener(this)
                Thread { record(c, e.values[0].toLong()); h.post(done) }.start()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        runCatching { sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL) }.onFailure { done(); return }
        h.postDelayed({ if (!finished) { finished = true; sm.unregisterListener(l); done() } }, 8000)
    }

    fun schedule(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java) ?: return
        if (js.getPendingJob(77) != null) return
        js.schedule(JobInfo.Builder(77, ComponentName(c, StepJob::class.java))
            .setPeriodic(15 * 60_000L).setPersisted(true).build())
    }

    // ---- Ayarlar ----
    fun goal(c: Context) = p(c).getInt("goal", 8000)
    fun height(c: Context) = p(c).getInt("height", 175)
    fun weight(c: Context) = p(c).getInt("weight", 75)
    fun setGoal(c: Context, v: Int) { p(c).edit().putInt("goal", v).apply(); refreshWidget(c) }
    fun setHeight(c: Context, v: Int) = p(c).edit().putInt("height", v).apply()
    fun setWeight(c: Context, v: Int) = p(c).edit().putInt("weight", v).apply()

    /** Adım uzunluğu ≈ boy × 0,415 */
    fun km(c: Context, steps: Int) = steps * height(c) * 0.415 / 100_000.0
    /** Yürüyüş için kaba kalori: kilo × km × 0,75 */
    fun kcal(c: Context, steps: Int) = weight(c) * km(c, steps) * 0.75

    fun refreshWidget(c: Context) {
        val m = AppWidgetManager.getInstance(c)
        val ids = m.getAppWidgetIds(ComponentName(c, StepsWidget::class.java))
        if (ids.isEmpty()) return
        val steps = today(c); val goal = goal(c)
        val v = RemoteViews(c.packageName, R.layout.w_steps)
        v.setImageViewBitmap(R.id.ring, ring(steps.toFloat() / goal))
        v.setTextViewText(R.id.steps, String.format(Locale("tr"), "%,d", steps))
        v.setTextViewText(R.id.sub, String.format(Locale("tr"), "%.1f km · %d kcal", km(c, steps), kcal(c, steps).toInt()))
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        m.updateAppWidget(ids, v)
    }

    private fun ring(frac: Float): Bitmap {
        val n = 300; val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val cv = Canvas(b)
        val sw = 26f; val r = RectF(sw, sw, n - sw, n - sw)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND }
        p.color = 0x33FF2D55; cv.drawArc(r, 0f, 360f, false, p)
        p.color = 0xFFFF2D55.toInt(); cv.drawArc(r, -90f, 360f * frac.coerceIn(0f, 1f), false, p)
        if (frac > 1f) { p.color = 0xFFFF9F0A.toInt(); cv.drawArc(r, -90f, 360f * (frac - 1f).coerceIn(0f, 1f), false, p) }
        return b
    }
}

class StepJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Steps.sample(this) { jobFinished(params, false) }
        return true
    }
    override fun onStopJob(params: JobParameters) = true
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_SHUTDOWN) { Steps.markShutdown(c); return }
        Steps.schedule(c)
        if (i.action == Intent.ACTION_BOOT_COMPLETED) Steps.markShutdown(c)
        Steps.refreshWidget(c)
    }
}

class StepsWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        Steps.refreshWidget(c)
        Steps.schedule(c)
    }
}
