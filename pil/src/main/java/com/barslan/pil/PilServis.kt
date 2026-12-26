package com.barslan.pil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.widget.RemoteViews

private fun ac(c: Context) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

/** Pil yüzdesini izler: seçilen sınırda haber verir, widget'ı yeniler, geçmişi yazar. */
class PilServis : Service() {
    private var sonYuzde = -1
    private var sonTakili = false
    private var haberVerildi = false
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private val alici = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val p = pilOku(c, i)
            if (!p.takili) { haberVerildi = false; nm.cancel(2) }
            if (p.takili && !haberVerildi && Ayar.uyari(c) && p.yuzde >= Ayar.sinir(c)) {
                haberVerildi = true
                nm.notify(2, Notification.Builder(c, "sinir").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Pil %${p.yuzde} oldu")
                    .setContentText("Şarjdan çıkarabilirsin").setContentIntent(ac(c)).setAutoCancel(true).build())
            }
            if (p.yuzde != sonYuzde || p.takili != sonTakili) {
                sonYuzde = p.yuzde; sonTakili = p.takili
                Gecmis.ekle(c, p); nm.notify(1, sabit(p)); widgetYenile(c, p)
            }
        }
    }

    private fun sabit(p: Pil) = Notification.Builder(this, "izle").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Pil %${p.yuzde}")
        .setContentText(if (p.takili) "Şarj oluyor, ${p.derece.toInt()} °C" else "${p.derece.toInt()} °C").setContentIntent(ac(this)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).build()

    override fun onCreate() {
        super.onCreate()
        nm.createNotificationChannel(NotificationChannel("izle", "Pili izliyor", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel("sinir", "Şarj sınırı uyarısı", NotificationManager.IMPORTANCE_HIGH))
        val n = sabit(pilOku(this))
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        registerReceiver(alici, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { runCatching { unregisterReceiver(alici) }; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun ayarla(c: Context) {
            val i = Intent(c, PilServis::class.java)
            runCatching { if (Ayar.uyari(c)) c.startForegroundService(i) else c.stopService(i) }
        }
    }
}

class Baslatici : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = PilServis.ayarla(c) }

fun widgetYenile(c: Context, p: Pil = pilOku(c)) {
    val m = AppWidgetManager.getInstance(c)
    val ids = m.getAppWidgetIds(ComponentName(c, PilWidget::class.java))
    if (ids.isEmpty()) return
    val v = RemoteViews(c.packageName, R.layout.w_mini)
    v.setTextViewText(R.id.m_yuzde, "%${p.yuzde}")
    v.setTextViewText(R.id.m_kalan, if (p.kalanDk > 0 || p.dolu) p.kalan else if (p.takili) "Şarj oluyor" else "${p.derece.toInt()} °C")
    v.setProgressBar(R.id.m_cubuk, 100, p.yuzde, false)
    v.setOnClickPendingIntent(R.id.m_root, ac(c))
    m.updateAppWidget(ids, v)
}

class PilWidget : AppWidgetProvider() { override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = widgetYenile(c) }
