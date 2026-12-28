package com.barslan.tarayici

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.SystemClock
import android.util.Rational
import androidx.core.content.ContextCompat
import androidx.webkit.JavaScriptReplyProxy

/** Sayfada sesli oynayan video; [kanal] videonun bulunduğu çerçeveye komut gönderir. */
class Oynayan(val no: String, val en: Int, val boy: Int, val oynuyor: Boolean, val kanal: JavaScriptReplyProxy)

/** Başka uygulamaya geçince videoyu köşedeki küçük pencerede sürdürür. */
class Kucuk(private val act: MainActivity, private val m: Motor) {
    private val var_ = act.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    private val alici = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val o = m.sekme.video ?: return; komut(o, if (o.oynuyor) "dur" else "oynat") } }

    init { ContextCompat.registerReceiver(act, alici, IntentFilter(DUGME), ContextCompat.RECEIVER_NOT_EXPORTED) }
    fun birak() { runCatching { act.unregisterReceiver(alici) } }

    private fun uygun() = var_ && m.veri.ayar.kucuk && !m.sekme.ev && m.sekme.video?.oynuyor == true

    @SuppressLint("RequiresFeature")
    private fun komut(o: Oynayan, k: String) { runCatching { o.kanal.postMessage(k) } }

    private fun ayar(): PictureInPictureParams {
        val o = m.sekme.video; val oynuyor = o?.oynuyor == true
        // Android en çok 2,39:1 oranına izin veriyor
        val oran = if (o != null && o.en > 0 && o.boy > 0) (o.en.toFloat() / o.boy).coerceIn(0.42f, 2.38f) else 16f / 9
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational((oran * 1000).toInt(), 1000)).setActions(listOf(RemoteAction(
            Icon.createWithResource(act, if (oynuyor) R.drawable.p_dur else R.drawable.p_oynat), if (oynuyor) "Duraklat" else "Oynat", if (oynuyor) "Duraklat" else "Oynat",
            PendingIntent.getBroadcast(act, 7, Intent(DUGME).setPackage(act.packageName), PendingIntent.FLAG_IMMUTABLE))))
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(uygun()).setSeamlessResizeEnabled(true)
        return b.build()
    }

    /** Video durumu, sekme ya da ayar değişince çağrılır. */
    fun yenile() { if (var_) runCatching { act.setPictureInPictureParams(ayar()) } }

    fun gir(): Boolean = uygun() && runCatching { act.enterPictureInPictureMode(ayar()) }.getOrDefault(false)

    /** Pencerede sayfanın yalnızca videosu kalsın. Pencereye geçerken WebView tam ekrandan kendiliğinden çıkabiliyor, o zaman da çağrılır. */
    fun daralt() { if (!m.kucuk) return; val s = m.sekme; val o = s.video ?: return; s.web?.evaluateJavascript("window.__bkucukIzin=1", null); komut(o, "ac") }

    private var cikis = 0L

    fun degisti(acik: Boolean) {
        m.kucuk = acik; if (!acik) cikis = SystemClock.elapsedRealtime(); val s = m.sekme; val o = s.video
        if (acik) {
            // Tam ekrandaki video zaten pencereyi dolduruyor
            if (m.tam == null) daralt()
        } else {
            s.web?.evaluateJavascript("window.__bkucukIzin=0", null)
            if (o != null) komut(o, "kapa")
        }
    }

    /** Pencere çarpıyla kapatılınca ya da ekran kilitlenince video arkada sürmesin. Kapanışta iki olayın sırası telefona göre değişiyor. */
    fun gizlendi() { if (m.kucuk || SystemClock.elapsedRealtime() - cikis < 1500) m.sekme.video?.let { if (it.oynuyor) komut(it, "dur") } }

    companion object { private const val DUGME = "com.barslan.tarayici.KUCUK_DUGME" }
}
