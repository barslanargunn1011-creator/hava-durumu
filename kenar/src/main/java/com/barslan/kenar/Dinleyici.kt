package com.barslan.kenar

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

fun uygulamaAdi(c: Context, pkg: String): String = runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

/** Yeni bildirimleri görür. Bildirimler hiçbir yere kaydedilmez, telefondan çıkmaz. */
class Dinleyici : NotificationListenerService() {
    private val son = HashMap<String, Long>()
    private var arama: String? = null

    override fun onNotificationPosted(s: StatusBarNotification, sira: RankingMap) {
        val n = s.notification
        val cagri = n.category == Notification.CATEGORY_CALL && n.fullScreenIntent != null
        if (s.packageName == packageName || !Ayar.acik(this, "acik")) return
        if (!cagri && (s.isOngoing || !s.isClearable || n.flags and Notification.FLAG_GROUP_SUMMARY != 0)) return
        val r = Ranking()
        if (sira.getRanking(s.key, r) && !cagri && (!r.matchesInterruptionFilter() || r.importance < NotificationManager.IMPORTANCE_DEFAULT)) return
        Ayar.ekle(this, s.packageName)
        if (Ayar.kapali(this, s.packageName)) return
        // Aynı bildirimin güncellemeleri ışığı yeniden yakmasın
        val simdi = System.currentTimeMillis()
        if (cagri && arama == s.key) return
        if (!cagri && (n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 && son.containsKey(s.key) || simdi - (son[s.key] ?: 0) < 3000)) return
        if (son.size > 200) son.clear()
        son[s.key] = simdi

        val renk = if (cagri) RENKLER[1] else Ayar.renk(this, s.packageName)
        val acik = getSystemService(PowerManager::class.java).isInteractive
        val kilitli = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        when {
            cagri -> { arama = s.key; Katman.goster(this, renk, 60_000) }   // arama ekranını Telefon açar; ışık onun üstünde durur
            acik && !kilitli -> if (Ayar.acik(this, "ekranAcik")) Katman.goster(this, renk, Ayar.sure(this) * 1000L)
            !acik && Ayar.acik(this, "ekranKapali") -> {
                val gizli = !Ayar.icerik(this) || n.visibility == Notification.VISIBILITY_SECRET
                runCatching {
                    startActivity(Intent(this, KilitActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("renk", renk).putExtra("pkg", s.packageName)
                        .putExtra("baslik", if (gizli) uygulamaAdi(this, s.packageName) else n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: uygulamaAdi(this, s.packageName))
                        .putExtra("metin", if (gizli) "Yeni bildirim" else n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()))
                }
            }
        }
    }

    override fun onNotificationRemoved(s: StatusBarNotification) { if (s.key == arama) { arama = null; Katman.gizle() } }
    override fun onListenerDisconnected() { Katman.gizle() }
}
