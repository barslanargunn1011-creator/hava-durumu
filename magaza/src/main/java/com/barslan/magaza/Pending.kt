package com.barslan.magaza

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

/**
 * Sabit bildirim: bekleyen güncellemeler ve mağazaya yeni eklenen uygulamalar.
 * Her kurulumdan sonra sayı azalır, hepsi bitince kendiliğinden kalkar.
 * Android 14+ sabit bildirimin de kaydırılmasına izin veriyor; kaydırılırsa hemen geri gelir.
 */
object Pending {
    private const val ID = 9
    private const val OLD_ID = 7 // eski "güncelleme hazırlanıyor" bildirimi
    private const val CHANNEL = "bekleyen"
    const val GONE = "com.barslan.magaza.BEKLEYEN_KAYDIRILDI"
    const val ALL = "com.barslan.magaza.BEKLEYEN_HEPSI"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun act(c: Context, action: String, code: Int) =
        PendingIntent.getBroadcast(c, code, Intent(c, PendingReceiver::class.java).setAction(action), FLAGS)

    @Synchronized
    fun update(c: Context) { runCatching {
        if (Store.remote.isEmpty()) Store.loadCached(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.cancel(OLD_ID)
        val ups = Store.updates(c)
        val fresh = Store.newApps(c)
        val all = ups + fresh
        if (all.isEmpty()) { nm.cancel(ID); return }
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Bekleyen güncellemeler", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(true) })
        val title = listOfNotNull(
            if (ups.isNotEmpty()) "${ups.size} güncelleme" else null,
            if (fresh.isNotEmpty()) "${fresh.size} yeni uygulama" else null
        ).joinToString(" ve ") + (if (ups.isNotEmpty()) " bekliyor" else "")
        val names = (ups.map { it.name } + fresh.map { "${it.name} (yeni)" }).joinToString(", ")
        val open = PendingIntent.getActivity(c, 90, Intent(c, MainActivity::class.java).putExtra("tab", if (ups.isEmpty()) 0 else 1)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), FLAGS)
        val b = Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title).setContentText(names).setStyle(Notification.BigTextStyle().bigText(names))
            .setNumber(all.size).setContentIntent(open).setDeleteIntent(act(c, GONE, 91))
            .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true).setShowWhen(false)
        if (ups.isNotEmpty()) b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,
            if (ups.size == 1) "Güncelle" else "Tümünü güncelle",
            // Kurma izni yoksa önce uygulama açılıp izin istenmeli
            if (Store.hasPermission(c)) act(c, ALL, 92) else open).build())
        nm.notify(ID, b.build())
    } }
}

class PendingReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Pending.ALL) {
            if (Store.remote.isEmpty()) Store.loadCached(c)
            // Prizma Store en sona: kendini güncelleyince kapanır
            Store.download(c.applicationContext, Store.updates(c).sortedBy { it.pkg == c.packageName })
        }
        Pending.update(c)
    }
}

/** Telefonun kendi yükleyicisiyle kurulan ya da silinen uygulamalar da sayıya hemen yansısın. */
class StoreApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REPLACED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val pkg = i.data?.schemeSpecificPart ?: return
                if (CATALOG.none { it.pkg == pkg }) return
                // Güncelleme sırasında gelen "silindi" ve "eklendi" yerine yalnızca "değişti" dikkate alınır
                if (i.action != Intent.ACTION_PACKAGE_REPLACED && i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                Store.packageChanged(applicationContext, pkg, i.action != Intent.ACTION_PACKAGE_REMOVED)
            }
        }, f)
    }
}
