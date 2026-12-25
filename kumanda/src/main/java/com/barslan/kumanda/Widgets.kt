package com.barslan.kumanda

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import android.widget.Toast

/** Bildirim panelindeki düğme: kumandayı açar. */
class Tile : TileService() {
    override fun onClick() {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}

/** Ana ekran aracı: her düğme TV'ye tek tuş gönderir. */
abstract class KeyWidget(private val layout: Int, private val keys: Map<Int, Int>) : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(c.packageName, layout)
        keys.forEach { (id, code) -> v.setOnClickPendingIntent(id, PendingIntent.getBroadcast(c, code, Intent(c, KeyReceiver::class.java).putExtra("code", code), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) }
        m.updateAppWidget(ids, v)
    }
}
class KareWidget : KeyWidget(R.layout.widget_kare, mapOf(R.id.k_power to 26, R.id.k_play to 85, R.id.k_voldown to 25, R.id.k_volup to 24))
class MiniWidget : KeyWidget(R.layout.widget_mini, mapOf(R.id.k_power to 26, R.id.k_voldown to 25, R.id.k_volup to 24))
class UzunWidget : KeyWidget(R.layout.widget_uzun, mapOf(R.id.k_back to 4, R.id.k_up to 19, R.id.k_home to 3, R.id.k_left to 21, R.id.k_ok to 23, R.id.k_right to 22, R.id.k_voldown to 25, R.id.k_down to 20, R.id.k_volup to 24))
class GenisWidget : KeyWidget(R.layout.widget_genis, mapOf(R.id.k_power to 26, R.id.k_home to 3, R.id.k_back to 4, R.id.k_play to 85, R.id.k_voldown to 25, R.id.k_mute to 164, R.id.k_volup to 24, R.id.k_ok to 23))

class KeyReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val code = i.getIntExtra("code", 0); if (code == 0) return
        Remote.init(c)
        if (Remote.current == null) { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        val p = goAsync()
        Remote.quick(code) { err -> Handler(Looper.getMainLooper()).post { if (err != null) Toast.makeText(c.applicationContext, err, Toast.LENGTH_SHORT).show(); p.finish() } }
    }
}
